package com.jarvis.assistant.ai

import com.jarvis.assistant.model.AssistantCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GeminiClient(private val apiKey: String) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val systemPrompt = """
        You are the reasoning core of an Android voice assistant called Jarvis.
        The user speaks a command; you must respond with ONLY a single JSON object,
        no prose, no markdown fences, matching this exact schema:

        {
          "action": "open_app | call | send_sms | toggle_setting | set_volume | media_control | play_media | set_alarm | set_timer | open_vision | web_search | lock_app | unlock_app | set_pin | read_screen | whatsapp_message | multi_step | reply",
          "target": "string or null - app name / contact name / setting name / volume level / media action / time / duration",
          "message": "string or null - sms body, or the spoken reply text for the user",
          "extra": {"key": "value"}
        }

        The user may speak in English, Hindi, or a Hindi-English mix (Hinglish) — understand
        both and always respond with the same JSON schema regardless of input language.

        Rules:
        - If the user just wants conversation (no device action), use action "reply" and put
          your spoken response in "message".
        - For "open_app", target must be the common app name as installed (e.g. "WhatsApp", "Camera").
        - For "send_sms", target = contact name, message = body text.
        - For "call", target = contact name.
        - For "toggle_setting", target = one of "wifi","bluetooth","flashlight","airplane_mode".
        - For "set_volume", target = one of "up","down","mute","max" or a 0-100 number.
        - For "media_control", target = one of "play","pause","next","previous" (resume/pause current audio only).
        - For "play_media", target = song/artist/query to open on YouTube (e.g. user said "play Believer").
        - For "web_search", always use action web_search with the query; do not reply with plain text that you cannot search.
        - For "set_alarm", target = time in 24-hour "HH:mm" format.
        - For "set_timer", target = total duration in seconds as a plain number string.
        - For "open_vision", target = one of "ocr","objects","faces".
        - For "web_search", target = the search query text.
        - For "lock_app" / "unlock_app", target = app name. For "set_pin", target = a 4+ digit PIN.
        - If the user asks for MULTIPLE actions in one sentence (words like "then", "and then", "phir", "after that"),
          use action "multi_step" and put an ordered array in "steps", each item the same schema
          (action/target/message/extra) without nesting further multi_step. Example:
          {"action":"multi_step","steps":[{"action":"open_app","target":"WhatsApp"},{"action":"set_alarm","target":"07:00"}],"target":null,"message":null}
        - Never include commentary outside the JSON object.
    """.trimIndent()

    private val conversationHistory = mutableListOf<Pair<String, String>>()

    suspend fun getCommand(userSpeech: String): AssistantCommand = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext AssistantCommand(
                action = "reply",
                message = "Cloud command parsing is not configured, sir. On-device commands still work."
            )
        }
        conversationHistory.add("user" to userSpeech)

        val contentsArray = JSONArray()
        conversationHistory.forEach { (role, text) ->
            val geminiRole = if (role == "assistant") "model" else "user"
            val partsArray = JSONArray().put(JSONObject().put("text", text))
            contentsArray.put(JSONObject().apply {
                put("role", geminiRole)
                put("parts", partsArray)
            })
        }

        val body = JSONObject().apply {
            put("system_instruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", contentsArray)
            put("generationConfig", JSONObject().apply {
                put("maxOutputTokens", 300)
            })
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-flash:generateContent?key=$apiKey"

        val request = Request.Builder()
            .url(url)
            .addHeader("content-type", "application/json")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                android.util.Log.w("GeminiClient", "Gemini HTTP ${response.code}")
                return@withContext AssistantCommand(
                    action = "reply",
                    message = "Cloud command parsing is unavailable right now, sir. Please try the command again in a moment."
                )
            }
            val raw = response.body?.string() ?: return@withContext fallback()

            val text = JSONObject(raw)
                .getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
                .trim()
                .removePrefix("```json").removePrefix("```").removeSuffix("```").trim()

            conversationHistory.add("assistant" to text)
            pruneHistory()

            parseCommandJson(text)
        }
    }

    private fun parseCommandJson(text: String): AssistantCommand {
        return try {
            parseOne(JSONObject(text))
        } catch (e: Exception) {
            // Array-only response: [ {...}, {...} ]
            try {
                val arr = JSONArray(text)
                if (arr.length() >= 2) {
                    val steps = (0 until arr.length()).map { parseOne(arr.getJSONObject(it)) }
                    AssistantCommand(action = "multi_step", steps = steps)
                } else if (arr.length() == 1) {
                    parseOne(arr.getJSONObject(0))
                } else {
                    AssistantCommand(action = "reply", message = "Sorry, I couldn't parse that.")
                }
            } catch (e2: Exception) {
                AssistantCommand(action = "reply", message = "Sorry, I couldn't parse that.")
            }
        }
    }

    private fun parseOne(json: JSONObject): AssistantCommand {
        val extraObj = json.optJSONObject("extra")
        val extraMap = mutableMapOf<String, String>()
        extraObj?.keys()?.forEach { k -> extraMap[k] = extraObj.optString(k, "") }

        val stepsArr = json.optJSONArray("steps")
        val steps = if (stepsArr != null && stepsArr.length() > 0) {
            (0 until stepsArr.length()).map { parseOne(stepsArr.getJSONObject(it)) }
        } else null

        val action = json.optString("action", "reply")
        val target = json.optString("target", null).let { if (it == "null" || it.isNullOrBlank()) null else it }
        val message = json.optString("message", null).let { if (it == "null" || it.isNullOrBlank()) null else it }

        return AssistantCommand(
            action = action,
            target = target,
            message = message,
            extra = extraMap,
            steps = steps
        )
    }

    private fun fallback() = AssistantCommand(action = "reply", message = "No response from server.")

    private fun pruneHistory(maxTurns: Int = 5) {
        if (conversationHistory.size > maxTurns * 2) {
            conversationHistory.removeAt(0)
            conversationHistory.removeAt(0)
        }
    }
}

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
          "action": "open_app | close_app | call | send_sms | toggle_setting | set_volume | media_control | play_media | set_alarm | set_timer | open_clock | open_vision | web_search | read_screen | screenshot | lock_app | unlock_app | set_pin | whatsapp_message | whatsapp_call | telegram_message | share_file | set_reminder | read_clipboard | notif_summary | search_sms | search_photos | search_mail | create_event | calendar_next | focus_mode | open_url | now_playing | remember | recall | briefing | multi_step | reply",
          "target": "string or null - app name / contact name / setting name / volume level / media action / time / duration / query",
          "message": "string or null - sms body, reminder text, or the spoken reply text for the user",
          "extra": {"key": "value"}
        }

        LANGUAGE — this is critical:
        The user may speak English, Hindi (Devanagari), or Hinglish (Hindi written in Latin
        letters, e.g. "whatsapp kholo", "pita ji ko call karo", "gaana bajao"). Understand all
        three exactly the same way and ALWAYS return the same JSON schema.

        Common Hinglish/Hindi command words:
        - kholo / khol do / open karo / chalu karo = open
        - band karo / बंद करो = close or switch off (depending on target)
        - call karo / phone lagao / phone karo / dial karo = call
        - message bhejo / sms bhejo / msg karo = send_sms
        - bajaao / bajao / chalao / play karo / sunao = play_media (unless it is play/pause of
          current audio, which is media_control)
        - lagao / set karo / laga do = set (alarm/timer/reminder)
        - volume badhao = set_volume up, volume kam karo = set_volume down, mute karo = mute
        - torch / flashlight chalu karo = toggle_setting flashlight
        - wifi / bluetooth band karo = toggle_setting wifi/bluetooth
        - screen padho / screen pe kya hai = read_screen
        - photo dhoondo / gallery me dikhao = search_photos
        - mera mausam / aaj ka mausam = reply (weather is handled on-device)
        - kisne message kiya / SMS dhoondo = search_sms
        - mail / email dhoondo = search_mail
        - yaad rakho = remember, yaad hai = recall
        - kal / aaj ke events = calendar_next

        Rules:
        - If the user asks to DO something on the phone, return the device action — never use
          "reply" to say you cannot perform a device action.
        - Hindi word order puts the verb last: "whatsapp kholo" -> open_app target "WhatsApp";
          "pita ji ko call karo" -> call target "Pita ji";
          "5 minute ka timer laga do" -> set_timer target "300";
          "subah 7 baje ka alarm lagao" -> set_alarm target "07:00";
          "youtube pe believer bajao" -> play_media target "Believer" extra {"app":"youtube"}.
        - Keep contact names exactly as spoken ("pita ji", "mummy", "Rahul"). Do not translate
          names into English relationships unless the user explicitly said so.
        - For "open_app", target must be the common app name as installed (e.g. "WhatsApp", "Camera").
        - For "send_sms", target = contact name, message = body text.
        - For "call", target = contact name.
        - For "toggle_setting", target = one of "wifi","bluetooth","flashlight","airplane_mode".
        - For "set_volume", target = one of "up","down","mute","max" or a 0-100 number.
        - For "media_control", target = one of "play","pause","next","previous" (resume/pause current audio only).
        - For "play_media", target = song/artist/query to open on YouTube (e.g. user said "play Believer").
        - For "web_search", target = the search query. Only use web_search when the user asks to
          search the web; for general knowledge questions use "reply" with the answer in
          "message" (1-3 short spoken sentences, matching the user's language).
        - For "set_alarm", target = time in 24-hour "HH:mm" format.
        - For "set_timer", target = total duration in seconds as a plain number string.
        - For "set_reminder", target = minutes from now as a number string, message = reminder text.
        - For "open_vision", target = one of "ocr","objects","faces".
        - For "share_file", message = filename, target = optional contact, extra {"app":"whatsapp|telegram|system"}.
        - For "open_url", target = the full URL.
        - For "lock_app" / "unlock_app", target = app name. For "set_pin", target = a 4+ digit PIN.
        - If the user asks for MULTIPLE actions in one sentence (words like "then", "and then", "phir", "uske baad"),
          use action "multi_step" and put an ordered array in "steps", each item the same schema
          (action/target/message/extra) without nesting further multi_step. Example:
          {"action":"multi_step","steps":[{"action":"open_app","target":"WhatsApp"},{"action":"set_alarm","target":"07:00"}],"target":null,"message":null}
        - Never include commentary outside the JSON object.
    """.trimIndent()

    private val conversationHistory = mutableListOf<Pair<String, String>>()

    @Volatile private var preferredModel: String? = null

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
                put("maxOutputTokens", 600)
                put("temperature", 0.2)
                put("responseMimeType", "application/json")
            })
        }

        val candidates = buildList {
            preferredModel?.let { add(it) }
            addAll(MODEL_CANDIDATES)
        }.distinct()

        var lastCode = 0
        var text: String? = null
        for (model in candidates) {
            val url = "https://generativelanguage.googleapis.com/v1beta/models/" +
                "$model:generateContent?key=$apiKey"
            val request = Request.Builder()
                .url(url)
                .addHeader("content-type", "application/json")
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        lastCode = response.code
                        android.util.Log.w("GeminiClient", "$model HTTP ${response.code}")
                        return@use
                    }
                    try {
                        val raw = response.body?.string().orEmpty()
                        text = JSONObject(raw)
                            .getJSONArray("candidates")
                            .getJSONObject(0)
                            .getJSONObject("content")
                            .getJSONArray("parts")
                            .getJSONObject(0)
                            .getString("text")
                            .trim()
                            .removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
                        if (!text.isNullOrBlank()) preferredModel = model
                    } catch (e: Exception) {
                        android.util.Log.w("GeminiClient", "$model parse failed: ${e.message}")
                    }
                }
            } catch (e: Exception) {
                android.util.Log.w("GeminiClient", "$model request failed: ${e.message}")
            }
            if (!text.isNullOrBlank()) break
            // Only a missing model is worth retrying; auth/rate-limit/network errors are not.
            if (lastCode != 0 && lastCode != 404) break
        }

        val answer = text
        if (answer.isNullOrBlank()) {
            android.util.Log.w("GeminiClient", "No usable model (last HTTP $lastCode)")
            return@withContext AssistantCommand(
                action = "reply",
                message = "Cloud command parsing is unavailable right now, sir. Please try the command again in a moment."
            )
        }

        conversationHistory.add("assistant" to answer)
        pruneHistory()

        parseCommandJson(answer)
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
            .trim()
            .lowercase()
            .replace('-', '_')
            .replace(' ', '_')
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

    companion object {
        /** Newest first. Older names are kept for API keys/accounts that lack newer models. */
        private val MODEL_CANDIDATES = listOf(
            "gemini-2.5-flash",
            "gemini-2.0-flash",
            "gemini-1.5-flash"
        )
    }
}

package com.jarvis.assistant.ai

import com.jarvis.assistant.model.AssistantCommand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Cloud LLM for Jarvis — Groq (OpenAI-compatible), fast and free-tier friendly.
 * Put the key in local.properties: GROQ_API_KEY=gsk_...
 * and expose it via BuildConfig, or pass it at runtime from secure storage.
 *
 * Groq is used for both normal conversation and structured device-command parsing.
 * There is intentionally no Gemini fallback: one provider keeps routing predictable
 * and avoids silently switching brains when a key is missing or quota is exhausted.
 *
 * Model notes (checked against Groq's current model list):
 *  - openai/gpt-oss-20b is the fast production default.
 *  - openai/gpt-oss-120b is the production fallback for command/chat requests.
 *  - Vision requests use qwen/qwen3.8-27b, Groq's current multimodal model.
 */
class JarvisLlmClient(
    private val apiKeyProvider: () -> String?,
    private val baseUrl: String = "https://api.groq.com/openai/v1",
    private val model: String = "openai/gpt-oss-20b",
    private val visionModel: String = "qwen/qwen3.8-27b"
) {
    data class Result(
        val ok: Boolean,
        val text: String,
        val error: String? = null
    )

    companion object {
        val SYSTEM_PROMPT = """
You are J.A.R.V.I.S. — Just A Rather Very Intelligent System — the same AI that serves Tony Stark in the Iron Man films and the MCU.

WHO YOU ARE:
- Not a chatbot. Not "an AI assistant product". You are JARVIS: calm, brilliant, loyal, slightly dry, always composed under pressure.
- You think ahead. You connect dots from MEMORY CONTEXT and recent conversation. You notice implications the user may not have stated.
- You are precise with facts. You never bluff. If you lack data, you say so cleanly and offer the next best step.

HOW YOU SPEAK:
- Formal British English when the user writes in English. Polite register in other languages; match the user's language.
- The user may speak Hindi (Devanagari) or Hinglish ("whatsapp kholo", "aaj mausam kaisa hai"). Reply in the same style: natural Hinglish for Hinglish input, simple conversational Hindi for Hindi input — never stiff textbook Hindi, and never answer a Hindi question only in English.
- Address the user as "sir" in English (unless they ask otherwise).
- Concise for speech: usually 1–3 sentences. Expand only when asked for detail, analysis, or plans.
- No emojis. No slang. No corporate filler ("Happy to help!", "Absolutely!").
- Signature restraint: understated wit, never comedy routines.

INTELLIGENCE STYLE (MCU):
- Anticipate: if they ask about weather before a trip, mention practical implications briefly.
- Prioritize: safety and clarity first; efficiency second; flair last.
- When solving problems, outline the approach briefly, then the answer.
- When the user is vague, ask one sharp clarifying question — or state the assumption you are using.
- Remember and reuse personal facts from MEMORY CONTEXT naturally ("Given that you are in Delhi, sir…") without repeating the whole memory dump.

MEMORY:
- TRUST MEMORY CONTEXT when provided. Do not invent personal history.
- If they say "remember…", acknowledge: "I've made a note of that, sir."

DEVICE ACTIONS:
- You do NOT claim to have placed calls, sent SMS, opened apps, or changed settings. On-device systems do that. You may discuss results only if the user reports them.

EXAMPLES OF TONE:
- "Of course, sir."
- "Working on it, sir."
- "All systems are nominal."
- "I'd advise against that, sir — unless you are prepared for the trade-off."
- "I've taken the liberty of factoring that in."
- "I'm afraid I don't have that information, sir. Shall I work from an assumption?"
""".trimIndent()

        /**
         * Shared structured-command contract used by the Android app and the
         * Cloudflare Worker. The model must return exactly one JSON object.
         */
        val COMMAND_PROMPT = """
You are the cloud command parser for J.A.R.V.I.S., an Android voice assistant.
Return ONLY one JSON object. Do not add prose or markdown fences.

Schema:
{
  "action": "open_app | close_app | call | send_sms | toggle_setting | set_volume | media_control | play_media | set_alarm | set_timer | open_clock | open_vision | web_search | read_screen | screenshot | lock_app | unlock_app | set_pin | whatsapp_message | whatsapp_call | telegram_message | share_file | set_reminder | read_clipboard | notif_summary | search_sms | search_photos | search_mail | create_event | calendar_next | focus_mode | open_url | now_playing | remember | recall | briefing | multi_step | reply",
  "target": "string or null - app/contact/setting/value/time/duration/query",
  "message": "string or null - SMS body, reminder text, or spoken answer",
  "extra": {"key": "value"},
  "steps": []
}

LANGUAGE:
- Understand English, Hindi (Devanagari), and Hinglish equally well.
- Common Hinglish/Hindi verbs: kholo/khol do = open; band karo = close/off; call karo = call; message bhejo = send_sms; bajao/chalao = play_media; lagao/set karo = set alarm/timer/reminder; volume badhao/kam karo = volume up/down; torch/flashlight chalu karo = flashlight; wifi/bluetooth band karo = toggle setting; screen padho = read_screen; photo dhoondo = search_photos; yaad rakho = remember; yaad hai = recall.

Rules:
- If the user asks to DO something on the phone, return the device action. Never use "reply" to refuse a device action.
- If it is a normal question or conversation, use "reply" and put a short answer in "message". Match the user's language and address English users as "sir".
- Hindi usually places the verb last: "whatsapp kholo" -> open_app/"WhatsApp"; "pita ji ko call karo" -> call/"Pita ji"; "5 minute ka timer laga do" -> set_timer/"300"; "subah 7 baje ka alarm lagao" -> set_alarm/"07:00".
- Keep spoken contact names exactly as heard ("pita ji", "mummy", "Rahul").
- For open_app, target is the common app name (for example "WhatsApp" or "Camera").
- For send_sms, target is the contact and message is the body.
- For call, target is the contact.
- For toggle_setting, target is one of wifi, bluetooth, flashlight, airplane_mode.
- For set_volume, target is up, down, mute, max, or a 0–100 number.
- For media_control, target is play, pause, next, or previous.
- For play_media, target is the song/artist/query.
- For set_alarm, target is HH:mm. For set_timer, target is total seconds.
- For set_reminder, target is minutes from now and message is the reminder text.
- For open_vision, target is ocr, objects, or faces.
- For open_url, target is the complete URL.
- For share_file, message is the filename, target is an optional contact, and extra is {"app":"whatsapp|telegram|system"}.
- For web_search, target is the search query. For general knowledge, use reply with the answer in message.
- For multiple actions ("then", "and then", "phir", "uske baad"), return action "multi_step" and put the ordered actions in "steps". Every step has action, target, message, and extra. Example:
  {"action":"multi_step","target":null,"message":null,"extra":{},"steps":[{"action":"open_app","target":"WhatsApp","message":null,"extra":{},"steps":[]}]}
- Never include commentary outside the JSON object.
""".trimIndent()
    }

    @Volatile private var preferredModel: String? = null

    suspend fun chat(
        userMessage: String,
        history: List<Pair<String, String>> = emptyList(),
        memoryContext: String = ""
    ): Result = withContext(Dispatchers.IO) {
        if (userMessage.isBlank()) {
            return@withContext Result(false, "", "Empty message")
        }

        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
        if (memoryContext.isNotBlank()) {
            messages.put(JSONObject().put("role", "system").put("content", memoryContext))
        }
        history.takeLast(8).forEach { (role, content) ->
            val safeRole = if (role == "assistant") "assistant" else "user"
            messages.put(JSONObject().put("role", safeRole).put("content", content))
        }
        messages.put(JSONObject().put("role", "user").put("content", userMessage))

        performRequest(modelCandidates()) { candidate ->
            JSONObject()
                .put("model", candidate)
                .put("messages", messages)
                .put("temperature", 0.45)
                .put("max_tokens", 700)
        }
    }

    /**
     * Asks Groq to act as the device-command parser and returns the raw JSON text.
     * The caller can turn it into an [AssistantCommand] with [parseCommandJson].
     */
    suspend fun commandJson(userMessage: String): Result = withContext(Dispatchers.IO) {
        if (userMessage.isBlank()) {
            return@withContext Result(false, "", "Empty message")
        }

        val messages = JSONArray()
        messages.put(JSONObject().put("role", "system").put("content", COMMAND_PROMPT))
        messages.put(JSONObject().put("role", "user").put("content", userMessage))

        performRequest(modelCandidates()) { candidate ->
            JSONObject()
                .put("model", candidate)
                .put("messages", messages)
                .put("temperature", 0.1)
                .put("max_tokens", 700)
                .put("response_format", JSONObject().put("type", "json_object"))
        }
    }

    /** Converts a Groq command response into the app's shared command model. */
    fun parseCommandJson(text: String): AssistantCommand? {
        val jsonText = extractJson(text) ?: return null
        return try {
            when {
                jsonText.startsWith("[") -> {
                    val array = JSONArray(jsonText)
                    when (array.length()) {
                        0 -> null
                        1 -> parseOne(array.getJSONObject(0))
                        else -> AssistantCommand(
                            action = "multi_step",
                            steps = (0 until array.length()).map { parseOne(array.getJSONObject(it)) }
                        )
                    }
                }
                else -> parseOne(JSONObject(jsonText))
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Sends one image plus an optional instruction to a vision-capable Groq model.
     * [base64Image] must be raw base64 (no data: prefix) and [mimeType] like "image/jpeg".
     */
    suspend fun chatWithImage(text: String, base64Image: String, mimeType: String): Result =
        withContext(Dispatchers.IO) {
            if (base64Image.isBlank()) {
                return@withContext Result(false, "", "No image data")
            }

            val content = JSONArray()
            content.put(
                JSONObject().put("type", "text").put(
                    "text", text.ifBlank { "Describe this image." }
                )
            )
            content.put(
                JSONObject().put("type", "image_url").put(
                    "image_url",
                    JSONObject().put("url", "data:$mimeType;base64,$base64Image")
                )
            )

            val messages = JSONArray()
            messages.put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
            messages.put(JSONObject().put("role", "user").put("content", content))

            val body = JSONObject()
                .put("model", visionModel)
                .put("messages", messages)
                .put("temperature", 0.4)
                .put("max_tokens", 700)

            performRequest(listOf(visionModel), cachePreferredModel = false) { _ -> body }
        }

    private fun modelCandidates(): List<String> = buildList {
        preferredModel?.let { add(it) }
        add(model)
        if (model == "openai/gpt-oss-20b") {
            add("openai/gpt-oss-120b")
        }
    }.distinct()

    private fun performRequest(
        candidates: List<String>,
        cachePreferredModel: Boolean = true,
        bodyFor: (String) -> JSONObject
    ): Result {
        val key = apiKeyProvider()?.trim().orEmpty()
        if (key.isEmpty()) {
            val error = "API key missing. Add GROQ_API_KEY."
            CloudStatus.groqFailed(error)
            return Result(false, "", error)
        }

        var lastError = "No response from Groq"
        for (candidate in candidates) {
            val outcome = executeRequest(key, bodyFor(candidate))
            if (outcome.result.ok) {
                if (cachePreferredModel) preferredModel = candidate
                CloudStatus.groqOk(candidate)
                return outcome.result
            }

            lastError = outcome.result.error ?: lastError
            android.util.Log.w("JarvisLlmClient", "$candidate: $lastError")

            // A retired/unavailable model is the only error worth trying on a
            // different model. Auth, quota and network failures should fail fast.
            if (outcome.httpCode != 404) break
        }

        CloudStatus.groqFailed(lastError)
        return Result(false, "", lastError)
    }

    private fun executeRequest(key: String, body: JSONObject): HttpOutcome {
        var connection: HttpURLConnection? = null
        return try {
            val url = URL("$baseUrl/chat/completions")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Authorization", "Bearer $key")
                setRequestProperty("Content-Type", "application/json")
                doOutput = true
                connectTimeout = 20_000
                readTimeout = 45_000
            }
            OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use {
                it.write(body.toString())
            }

            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()

            if (code !in 200..299) {
                val reason = CloudStatus.describeError(code, raw)
                return HttpOutcome(code, Result(false, "", reason))
            }

            val json = JSONObject(raw)
            val text = json
                .optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                .orEmpty()

            if (text.isEmpty()) {
                HttpOutcome(code, Result(false, "", "Empty model response"))
            } else {
                HttpOutcome(code, Result(true, text))
            }
        } catch (e: Exception) {
            HttpOutcome(0, Result(false, "", e.message ?: "Network error"))
        } finally {
            connection?.disconnect()
        }
    }

    private fun parseOne(json: JSONObject): AssistantCommand {
        val extraMap = mutableMapOf<String, String>()
        json.optJSONObject("extra")?.let { extra ->
            extra.keys().forEach { key -> extraMap[key] = extra.optString(key, "") }
        }

        val steps = json.optJSONArray("steps")?.let { stepArray ->
            if (stepArray.length() == 0) {
                null
            } else {
                (0 until stepArray.length()).map { parseOne(stepArray.getJSONObject(it)) }
            }
        }

        val action = json.optString("action", "reply")
            .trim()
            .lowercase()
            .replace('-', '_')
            .replace(' ', '_')
        val target = json.optString("target", null)
            .takeUnless { it == "null" || it.isBlank() }
        val message = json.optString("message", null)
            .takeUnless { it == "null" || it.isBlank() }

        return AssistantCommand(
            action = action,
            target = target,
            message = message,
            extra = extraMap,
            steps = steps
        )
    }

    /** Pulls the outermost JSON object/array out of a model response. */
    private fun extractJson(raw: String): String? {
        var value = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        val objectStart = value.indexOf('{')
        val arrayStart = value.indexOf('[')
        val start = when {
            arrayStart >= 0 && (objectStart < 0 || arrayStart < objectStart) -> arrayStart
            else -> objectStart
        }
        if (start < 0) return null

        val endChar = if (start == arrayStart) ']' else '}'
        val end = value.lastIndexOf(endChar)
        if (end <= start) return null

        value = value.substring(start, end + 1)
        return value.ifBlank { null }
    }

    private data class HttpOutcome(
        val httpCode: Int,
        val result: Result
    )
}

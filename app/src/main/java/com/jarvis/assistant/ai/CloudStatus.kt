package com.jarvis.assistant.ai

/**
 * Last known state of the Groq cloud provider.
 *
 * "Cloud command parsing is unavailable" was a dead end for the user: it did not say
 * whether the API key was missing, rejected, rate-limited, or whether the model name had
 * been retired. The client records a short reason here so the failure can be diagnosed
 * without adb or logcat.
 */
object CloudStatus {

    @Volatile private var groq: String = "not checked"

    fun groqOk(model: String) {
        groq = "ok ($model)"
    }

    fun groqFailed(reason: String) {
        groq = reason.take(200)
    }

    fun groqLine(): String = "Groq: $groq"

    fun summary(): String = groqLine()

    /** Extracts a provider error code/message from an error body, without leaking the key. */
    fun describeError(httpCode: Int, body: String): String {
        val message = try {
            org.json.JSONObject(body)
                .optJSONObject("error")
                ?.optString("message")
                .orEmpty()
        } catch (_: Exception) {
            ""
        }
        return if (message.isBlank()) {
            "HTTP $httpCode"
        } else {
            "HTTP $httpCode — ${message.take(140)}"
        }
    }
}

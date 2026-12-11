package com.jarvis.assistant.util

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists recently announced incoming calls (phone + WhatsApp) so the
 * Incoming Calls screen can show what Jarvis announced and when.
 *
 * Stored in SharedPreferences as a small JSON array — no DB needed for a
 * rolling list of the last [MAX_ENTRIES] announcements.
 */
class CallHistoryStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("jarvis_call_log", Context.MODE_PRIVATE)

    data class Entry(
        val message: String,
        val caller: String,
        val type: String,
        val timestamp: Long
    )

    fun record(message: String) {
        val entry = parse(message, System.currentTimeMillis())
        val arr = load()

        // Drop an immediate duplicate (same announcement within 10 seconds).
        val last = arr.optJSONObject(arr.length() - 1)
        if (last != null &&
            last.optString("message") == entry.message &&
            entry.timestamp - last.optLong("time") < 10_000L
        ) return

        arr.put(JSONObject().apply {
            put("message", entry.message)
            put("caller", entry.caller)
            put("type", entry.type)
            put("time", entry.timestamp)
        })
        while (arr.length() > MAX_ENTRIES) arr.remove(0)
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    /** Newest first. */
    fun recent(limit: Int = 25): List<Entry> {
        val arr = load()
        val out = ArrayList<Entry>(minOf(limit, arr.length()))
        for (i in arr.length() - 1 downTo 0) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                Entry(
                    message = o.optString("message"),
                    caller = o.optString("caller", "Unknown"),
                    type = o.optString("type", "Phone"),
                    timestamp = o.optLong("time")
                )
            )
            if (out.size >= limit) break
        }
        return out
    }

    fun clear() = prefs.edit().remove(KEY).apply()

    private fun load(): JSONArray = try {
        JSONArray(prefs.getString(KEY, "[]") ?: "[]")
    } catch (_: Exception) {
        JSONArray()
    }

    private fun parse(message: String, ts: Long): Entry {
        val lower = message.lowercase()
        val type = when {
            "whatsapp video" in lower -> "WhatsApp Video"
            "whatsapp voice" in lower -> "WhatsApp Voice"
            else -> "Phone"
        }
        val caller = message.substringAfter("from ", "Unknown")
            .trim()
            .removeSuffix(".")
            .ifBlank { "Unknown" }
        return Entry(message, caller, type, ts)
    }

    companion object {
        private const val KEY = "entries"
        private const val MAX_ENTRIES = 50
    }
}

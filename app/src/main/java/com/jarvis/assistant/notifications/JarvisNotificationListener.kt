package com.jarvis.assistant.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Listens for incoming call notifications from messaging apps and announces
 * who is calling + voice vs video via [CallAnnouncementBridge].
 *
 * Supported packages:
 *  - WhatsApp / WhatsApp Business
 *  - Telegram / Telegram X
 *  - Instagram
 *  - Snapchat
 */
class JarvisNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        instance = this
        Log.d(TAG, "connected")
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        try {
            maybeAnnounceCall(sbn)
        } catch (e: Exception) {
            Log.w(TAG, "onNotificationPosted: ${e.message}")
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {}

    private fun maybeAnnounceCall(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        val app = APP_CATALOG[pkg] ?: return

        val settings = com.jarvis.assistant.util.SettingsManager(this)
        if (!settings.getAnnounceAppCalls()) return

        val n = sbn.notification ?: return
        val extras = n.extras
        val title = extras?.getCharSequence("android.title")?.toString()?.trim().orEmpty()
        val text = extras?.getCharSequence("android.text")?.toString()?.trim().orEmpty()
        val big = extras?.getCharSequence("android.bigText")?.toString()?.trim().orEmpty()
        val sub = extras?.getCharSequence("android.subText")?.toString()?.trim().orEmpty()
        val all = "$title $text $big $sub".lowercase()

        // Ignore non-call / ended states.
        if (containsAny(all, "missed", "ended", "declined", "finished", "ongoing",
                "tapped to return", "call back", "callback", "left a message")) return

        val categoryCall = n.category == Notification.CATEGORY_CALL
        val looksLikeCall = categoryCall ||
            containsAny(all, "incoming", "calling", "ringing", "voice call", "video call",
                "is calling", "wants to video", "video chat", "audio call", "incoming call")
        if (!looksLikeCall) return

        val isVideo = containsAny(all, "video")
        // Per-type toggles (WhatsApp has finer controls; others use master + type)
        when {
            app.id == "whatsapp" || app.id == "whatsapp_business" -> {
                if (isVideo && !settings.getAnnounceWhatsAppVideoCalls()) return
                if (!isVideo && !settings.getAnnounceWhatsAppVoiceCalls()) return
            }
            else -> {
                if (isVideo && !settings.getAnnounceVideoCalls()) return
                if (!isVideo && !settings.getAnnounceVoiceCalls()) return
            }
        }

        val callType = when {
            isVideo -> "${app.label} video call"
            else -> "${app.label} voice call"
        }
        val caller = extractCaller(title, text, app)

        val key = "${sbn.key}|$caller|$isVideo|${sbn.postTime / 5000L}"
        val now = System.currentTimeMillis()
        synchronized(seenCallKeys) {
            val it = seenCallKeys.entries.iterator()
            while (it.hasNext()) {
                if (now - it.next().value > 60_000L) it.remove()
            }
            if (seenCallKeys.containsKey(key)) return
            seenCallKeys[key] = now
        }

        val msg = "Incoming $callType from $caller."
        Log.i(TAG, "announce: $msg")
        CallAnnouncementBridge.announce(msg)
    }

    private fun extractCaller(title: String, text: String, app: AppInfo): String {
        val badTitles = setOf(
            app.label.lowercase(),
            "whatsapp", "whatsapp business", "telegram", "telegram x",
            "instagram", "snapchat", "incoming call", "video call", "voice call"
        )
        if (title.isNotBlank() && title.lowercase() !in badTitles &&
            !title.equals(app.label, true)
        ) {
            return title
        }
        // Some apps put the name in the text body: "Ashu is calling"
        val m = Regex("""(?i)^(.+?)\s+(?:is calling|wants to|calling)""").find(text)
        if (m != null) {
            val name = m.groupValues[1].trim()
            if (name.isNotBlank() && name.lowercase() !in badTitles) return name
        }
        return "unknown caller"
    }

    private fun containsAny(text: String, vararg needles: String): Boolean =
        needles.any { text.contains(it) }

    fun summarizeActive(limit: Int = 8, appFilter: String? = null): String {
        val active = try {
            activeNotifications ?: emptyArray()
        } catch (e: Exception) {
            return "I couldn't read notifications, sir."
        }
        if (active.isEmpty()) return "No active notifications, sir."
        val filter = appFilter?.lowercase()?.trim()
        val lines = active.mapNotNull { sbn ->
            if (sbn.packageName == packageName) return@mapNotNull null
            val pkg = sbn.packageName.lowercase()
            if (filter != null) {
                val ok = when {
                    "whatsapp" in filter -> "whatsapp" in pkg
                    "telegram" in filter -> "telegram" in pkg
                    "instagram" in filter || "insta" in filter -> "instagram" in pkg
                    "snap" in filter -> "snapchat" in pkg
                    "gmail" in filter || "mail" in filter || "email" in filter ->
                        "gm" in pkg || "mail" in pkg || "email" in pkg
                    "sms" in filter || "message" in filter ->
                        "messaging" in pkg || "mms" in pkg || "sms" in pkg || pkg.contains("message")
                    else -> filter in pkg || pkg.contains(filter)
                }
                if (!ok) return@mapNotNull null
            }
            val extras = sbn.notification?.extras ?: return@mapNotNull null
            val title = extras.getCharSequence("android.title")?.toString()?.trim().orEmpty()
            val text = extras.getCharSequence("android.text")?.toString()?.trim().orEmpty()
            val big = extras.getCharSequence("android.bigText")?.toString()?.trim().orEmpty()
            val bodyText = when {
                big.isNotBlank() -> big
                text.isNotBlank() -> text
                else -> ""
            }
            if (title.isBlank() && bodyText.isBlank()) return@mapNotNull null
            val line = if (bodyText.isNotBlank()) "$title: $bodyText" else title
            line.take(120)
        }.take(limit)
        if (lines.isEmpty()) return "No matching notifications, sir."
        return "You have ${lines.size} notifications, sir. " + lines.joinToString(". ")
    }

    private data class AppInfo(val id: String, val label: String)

    companion object {
        private const val TAG = "JarvisNotifListener"

        private val APP_CATALOG = mapOf(
            "com.whatsapp" to AppInfo("whatsapp", "WhatsApp"),
            "com.whatsapp.w4b" to AppInfo("whatsapp_business", "WhatsApp Business"),
            "org.telegram.messenger" to AppInfo("telegram", "Telegram"),
            "org.telegram.messenger.web" to AppInfo("telegram", "Telegram"),
            "org.thunderdog.challegram" to AppInfo("telegram", "Telegram X"),
            "com.instagram.android" to AppInfo("instagram", "Instagram"),
            "com.snapchat.android" to AppInfo("snapchat", "Snapchat")
        )

        private val seenCallKeys = mutableMapOf<String, Long>()

        @Volatile
        var instance: JarvisNotificationListener? = null

        fun summaryOrHelp(limit: Int = 8, appFilter: String? = null): String {
            val inst = instance
            return if (inst != null) {
                inst.summarizeActive(limit, appFilter)
            } else {
                "Notification access is off, sir. Enable Jarvis under Settings → Notification access."
            }
        }
    }
}

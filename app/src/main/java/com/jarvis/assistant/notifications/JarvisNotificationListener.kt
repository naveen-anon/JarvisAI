package com.jarvis.assistant.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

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
        val isWhatsApp = pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b"
        if (!isWhatsApp) return

        val n = sbn.notification ?: return
        val extras = n.extras
        val title = extras?.getCharSequence("android.title")?.toString()?.trim().orEmpty()
        val text = extras?.getCharSequence("android.text")?.toString()?.trim().orEmpty()
        val big = extras?.getCharSequence("android.bigText")?.toString()?.trim().orEmpty()
        val all = "$title $text $big".lowercase()

        // Ignore non-call / ended states.
        if (containsAny(all, "missed", "ended", "declined", "finished", "ongoing", "tapped to return")) return

        val categoryCall = n.category == Notification.CATEGORY_CALL
        val looksLikeCall = categoryCall ||
            containsAny(all, "incoming", "calling", "ringing", "voice call", "video call")
        if (!looksLikeCall) return

        val isVideo = containsAny(all, "video")
        val settings = com.jarvis.assistant.util.SettingsManager(this)
        if (isVideo && !settings.getAnnounceWhatsAppVideoCalls()) return
        if (!isVideo && !settings.getAnnounceWhatsAppVoiceCalls()) return
        val callType = if (isVideo) "WhatsApp video call" else "WhatsApp voice call"
        val caller = when {
            title.isNotBlank() && !title.equals("WhatsApp", true) && !title.equals("WhatsApp Business", true) -> title
            else -> "unknown caller"
        }

        val key = "${sbn.key}|$caller|$isVideo|${sbn.postTime / 5000L}"
        val now = System.currentTimeMillis()
        synchronized(seenCallKeys) {
            // prune old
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
            val appLabel = friendlyApp(sbn.packageName)
            val body = listOf(title, bodyText).filter { it.isNotBlank() }.joinToString(": ")
            val short = if (body.length > 160) body.take(160) + "…" else body
            "$appLabel — $short"
        }.distinct().take(limit)
        if (lines.isEmpty()) {
            return if (filter != null) "No $filter notifications right now, sir."
            else "Nothing important in the notification shade, sir."
        }
        return "Here's what you missed, sir: " + lines.joinToString("; ")
    }

    private fun friendlyApp(pkg: String): String {
        val p = pkg.lowercase()
        return when {
            "whatsapp" in p && "w4b" in p -> "WhatsApp Business"
            "whatsapp" in p -> "WhatsApp"
            "telegram" in p -> "Telegram"
            "instagram" in p -> "Instagram"
            "gm" in p || p.endsWith(".gm") -> "Gmail"
            "youtube" in p -> "YouTube"
            else -> pkg.substringAfterLast('.')
        }
    }

    companion object {
        private const val TAG = "JarvisNotif"
        @Volatile var instance: JarvisNotificationListener? = null
        private val seenCallKeys = LinkedHashMap<String, Long>()

        fun summaryOrHelp(limit: Int = 8, appFilter: String? = null): String {
            val i = instance
            return if (i == null) {
                "Notification access is off, sir. Enable Jarvis under Settings → Notification access."
            } else i.summarizeActive(limit, appFilter)
        }
    }
}

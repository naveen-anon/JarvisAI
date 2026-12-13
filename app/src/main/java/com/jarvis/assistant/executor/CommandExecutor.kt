package com.jarvis.assistant.executor

import android.Manifest
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.telephony.SmsManager
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import com.jarvis.assistant.model.ActionType
import com.jarvis.assistant.model.AssistantCommand
import com.jarvis.assistant.security.AppLockManager
import com.jarvis.assistant.vision.VisionActivity
import com.jarvis.assistant.util.ContactResolver
import com.jarvis.assistant.util.MessagingHelper
import com.jarvis.assistant.accessibility.JarvisAccessibilityService

class CommandExecutor(private val context: Context) {

    private val lockManager = AppLockManager(context)

    fun execute(cmd: AssistantCommand): String {
        // Stark L6 — confirm gate
        try {
            val held = com.jarvis.assistant.executor.RiskConfirmGate.takeIfConfirm(
                listOfNotNull(cmd.message, cmd.target, cmd.action).joinToString(" ")
            )
            // actual confirm speech is handled in service; here gate risky new commands
        } catch (_: Exception) {}
        if (!riskBypass && com.jarvis.assistant.executor.RiskConfirmGate.isRisky(cmd)) {
            try { com.jarvis.assistant.ui.HudController.thinking() } catch (_: Exception) {}
            return com.jarvis.assistant.executor.RiskConfirmGate.hold(cmd)
        }

        return when (ActionType.fromKey(cmd.action)) {
            ActionType.OPEN_APP -> openApp(cmd.target)
            ActionType.CLOSE_APP -> closeApp(cmd.target)
            ActionType.CLEAR_RECENTS -> clearRecents()
            ActionType.UNINSTALL_APP -> uninstallApp(cmd.target)
            ActionType.INSTALL_APP -> installApp(cmd.target)
            ActionType.APP_CALL -> appCall(cmd.target, cmd.message)
            ActionType.CALL -> callContact(cmd.target)
            ActionType.SEND_SMS -> sendSms(cmd.target, cmd.message)
            ActionType.TOGGLE_SETTING -> toggleSetting(cmd.target)
            ActionType.SET_VOLUME -> setVolume(cmd.target)
            ActionType.MEDIA_CONTROL -> mediaControl(cmd.target)
            ActionType.SET_ALARM -> setAlarm(cmd.target)
            ActionType.SET_TIMER -> setTimer(cmd.target)
            ActionType.OPEN_CLOCK -> openClock(cmd.target, cmd.message)
            ActionType.STOPWATCH -> openClock("stopwatch", cmd.target ?: "start")
            ActionType.OPEN_VISION -> openVision(cmd.target)
            ActionType.SHOW_ARMOR -> showArmor(cmd.target)
            ActionType.WEB_SEARCH -> webSearch(cmd.target)
            ActionType.PLAY_MEDIA -> playMedia(cmd.target, cmd.message)
            ActionType.LOCK_APP -> lockApp(cmd.target)
            ActionType.UNLOCK_APP -> unlockApp(cmd.target)
            ActionType.UNLOCK_PHONE -> unlockPhone()
            ActionType.SET_PIN -> setPin(cmd.target)
            ActionType.WHATSAPP_CALL -> whatsappCall(cmd.target, cmd.message?.contains("video") == true)
            ActionType.WHATSAPP_MESSAGE -> whatsappMessage(cmd.target, cmd.message)
            ActionType.TELEGRAM_MESSAGE -> telegramMessage(cmd.target, cmd.message)
            ActionType.SHARE_FILE -> shareFile(
                contact = cmd.target,
                fileName = cmd.message,
                appHint = cmd.extra["app"]
            )
            ActionType.SCREENSHOT -> runScreenshotAnalyze()
            ActionType.ANALYZE_SCREEN -> runScreenshotAnalyze()
            ActionType.READ_SCREEN -> readScreenRaw()
            
            ActionType.SET_REMINDER -> {
                val mins = cmd.target?.toIntOrNull() ?: 10
                val msg = cmd.message ?: "Reminder"
                com.jarvis.assistant.util.ReminderScheduler(context).scheduleInMinutes(mins, msg)
            }
            ActionType.READ_CLIPBOARD -> com.jarvis.assistant.util.ClipboardHelper(context).readAloudFriendly()
            ActionType.OPEN_CLIPBOARD_LINK -> com.jarvis.assistant.util.ClipboardHelper(context).openIfUrl()
            ActionType.NOTIF_SUMMARY -> com.jarvis.assistant.notifications.JarvisNotificationListener.summaryOrHelp()
            ActionType.SEARCH_SMS -> com.jarvis.assistant.util.PersonalContextHelper(context).searchSms(cmd.target)
            ActionType.SEARCH_PHOTOS -> com.jarvis.assistant.util.PersonalContextHelper(context).searchPhotos(cmd.target)
            ActionType.SEARCH_MAIL -> com.jarvis.assistant.util.PersonalContextHelper(context).searchMail(cmd.target)
            ActionType.AGENT_TASK -> runAgentTask(cmd.target ?: cmd.message)
            ActionType.CREATE_EVENT -> com.jarvis.assistant.util.SiriExtrasHelper(context).createEventFromSpeech(cmd.target ?: cmd.message)
            ActionType.REWRITE_TEXT -> com.jarvis.assistant.util.SiriExtrasHelper(context).rewriteText(cmd.target, cmd.message)
            ActionType.NOW_PLAYING -> com.jarvis.assistant.util.SiriExtrasHelper(context).nowPlaying()
            ActionType.SHARE_SCREEN -> com.jarvis.assistant.util.SiriExtrasHelper(context).shareScreenText()
            ActionType.SCREEN_SAVE_PHONE -> com.jarvis.assistant.util.SiriExtrasHelper(context).addPhoneFromScreen()
            ActionType.SCREEN_EMAIL -> com.jarvis.assistant.util.SiriExtrasHelper(context).emailFromScreen()
            ActionType.SCREEN_OPEN_LINK -> com.jarvis.assistant.util.SiriExtrasHelper(context).openLinkFromScreen()
            ActionType.PROACTIVE_TIP -> com.jarvis.assistant.util.SiriExtrasHelper(context).proactiveTip()
            ActionType.CALENDAR_NEXT -> com.jarvis.assistant.util.CalendarHelper(context).formatBrief(2)

            
            ActionType.FOCUS_MODE -> {
                val h = com.jarvis.assistant.util.FocusModeHelper(context)
                when (cmd.target?.lowercase()) {
                    "on", "enable", "start" -> h.enableDnd()
                    "off", "disable", "stop" -> h.disableDnd()
                    else -> h.status()
                }
            }

                                    ActionType.EQUIP_SUIT -> runEquipSuit(cmd)
            ActionType.SCREEN_ACT -> runScreenAct(cmd)
            ActionType.OPEN_URL -> openUrl(cmd.target)
            ActionType.MULTI_STEP -> executeMultiStep(cmd)
                        ActionType.REMEMBER -> runRemember(cmd)
            ActionType.RECALL -> runRecall()
                        ActionType.DEBRIEF -> runDebrief()
            ActionType.BRIEFING -> runBriefing()
            ActionType.REPLY -> cmd.message ?: ""
            ActionType.PC_CONNECT -> "PC connect is handled by the assistant service, not here."
            ActionType.UNKNOWN -> "I didn't understand that command."
        }
    }


    private fun appCall(app: String?, kind: String?): String {
        if (app.isNullOrBlank()) return "Which app should I use for the call, sir?"
        val a = app.trim().lowercase()
        val video = (kind ?: "voice").lowercase().contains("video")
        val pm = context.packageManager
        val packages = when {
            "business" in a -> listOf("com.whatsapp.w4b", "com.whatsapp")
            "whatsapp" in a -> listOf("com.whatsapp", "com.whatsapp.w4b")
            "telegram" in a -> listOf("org.telegram.messenger", "org.telegram.messenger.web")
            "instagram" in a || "insta" in a -> listOf("com.instagram.android")
            "facebook" in a || "messenger" in a || a == "fb" ->
                listOf("com.facebook.orca", "com.facebook.mlite", "com.facebook.katana")
            "discord" in a -> listOf("com.discord")
            "signal" in a -> listOf("org.thoughtcrime.securesms")
            "snap" in a -> listOf("com.snapchat.android")
            else -> emptyList()
        }
        if (packages.isEmpty()) return openApp(app)
        val label = a.replaceFirstChar { it.uppercase() }
        for (pkg in packages) {
            val launch = pm.getLaunchIntentForPackage(pkg) ?: continue
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                com.jarvis.assistant.security.AppLockManager(context).markSessionUnlocked(pkg)
            } catch (_: Exception) {}
            if (startIntent(launch)) {
                val mode = if (video) "video call" else "voice call"
                return "Opening $label for a $mode. Select the contact in the app, sir."
            }
        }
        return "$label does not appear to be installed, sir."
    }


    private fun whatsappCall(name: String?, video: Boolean): String {
        if (name.isNullOrBlank()) return "Whom should I call on WhatsApp, sir?"
        val number = lookupContactNumber(name)
            ?: return if (!hasPermission(Manifest.permission.READ_CONTACTS) &&
                name.filter { it.isDigit() }.length < 5
            ) {
                "Contacts permission is off, sir. Enable it in Jarvis → Settings → Phone permissions."
            } else {
                "I couldn't find a number for $name, sir."
            }
        val digits = number.filter { it.isDigit() }
        if (digits.length < 8) return "Number for $name looks invalid, sir."
        val phone = if (digits.length == 10) "91$digits" else digits
        return try {
            val uri = android.net.Uri.parse("https://wa.me/$phone")
            val i = Intent(Intent.ACTION_VIEW, uri).apply {
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (i.resolveActivity(context.packageManager) == null) {
                i.setPackage("com.whatsapp.w4b")
            }
            if (i.resolveActivity(context.packageManager) == null) {
                i.setPackage(null)
            }
            try {
                com.jarvis.assistant.security.AppLockManager(context).markSessionUnlocked("com.whatsapp")
                com.jarvis.assistant.security.AppLockManager(context).markSessionUnlocked("com.whatsapp.w4b")
            } catch (_: Exception) {}
            if (!startIntent(i)) return "Couldn't open WhatsApp for $name, sir."
            "Opening WhatsApp with $name."
        } catch (_: Exception) {
            "Couldn't open WhatsApp for $name."
        }
    }




    private fun runAgentTask(task: String?): String {
        if (task.isNullOrBlank()) return "What should the agent do, sir?"
        val helper = com.jarvis.assistant.util.PersonalContextHelper(context)
        return helper.runAgentTask(task) { step ->
            // Re-enter offline brain for each step (open app, call, etc.)
            try {
                val brain = com.jarvis.assistant.brain.OfflineBrain(context, this) { _ -> "" }
                brain.handle(step) ?: execute(
                    com.jarvis.assistant.model.AssistantCommand("web_search", step)
                )
            } catch (e: Exception) {
                "Failed: ${e.message}"
            }
        }
    }

    private fun clearRecents(): String {
        val svc = com.jarvis.assistant.accessibility.JarvisAccessibilityService.instance
            ?: return "Recent apps clear ke liye Accessibility on karo — Settings → Accessibility → Jarvis."
        return try {
            svc.clearRecentsApps()
        } catch (e: Exception) {
            "Couldn't clear recent apps: ${e.message}"
        }
    }

    private fun closeApp(appName: String?): String {
        // Leave current app by showing Home (visible). No force-stop / App Info.
        val label = appName?.trim().orEmpty().ifBlank { "app" }
        val ql = label.lowercase()
        val spoken = if (
            ql in listOf("all", "everything", "saari apps", "sab apps") ||
            ql.contains("all apps") || ql.contains("sab kuch")
        ) {
            "Home screen, sir."
        } else {
            "$label se home pe aa gaye, sir."
        }
        return goHomeVisible(spoken)
    }

    private fun goHomeVisible(spoken: String): String {
        return try {
            val home = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (!startIntent(home)) return "Couldn't open the home screen, sir."
            spoken
        } catch (_: Exception) {
            "Couldn't open home screen."
        }
    }

    private fun uninstallApp(appName: String?): String {
        if (appName.isNullOrBlank()) return "Which application should I uninstall, sir?"
        val pkg = resolvePackageName(appName.trim())
            ?: return "I couldn't find ${appName.trim()} installed."
        if (pkg == context.packageName) {
            return "I can't uninstall myself, sir."
        }
        return try {
            val intent = Intent(Intent.ACTION_DELETE).apply {
                data = android.net.Uri.parse("package:$pkg")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (!startIntent(intent)) return "Couldn't open the uninstall screen, sir."
            val label = try {
                val ai = context.packageManager.getApplicationInfo(pkg, 0)
                context.packageManager.getApplicationLabel(ai).toString()
            } catch (_: Exception) {
                appName.trim()
            }
            "Uninstall screen open kar diya for $label. Confirm dabana hoga, sir."
        } catch (e: Exception) {
            "Couldn't start uninstall: ${e.message}"
        }
    }

    private fun installApp(appName: String?): String {
        if (appName.isNullOrBlank()) return "Which application should I install from Play Store, sir?"
        val name = appName.trim()
        // If already installed, just open it
        val existing = resolvePackageName(name)
        if (existing != null) {
            return openApp(name)
        }
        return try {
            // Prefer Play Store search / details
            val marketSearch = Intent(Intent.ACTION_VIEW).apply {
                data = android.net.Uri.parse(
                    "market://search?q=" + android.net.Uri.encode(name) + "&c=apps"
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                setPackage("com.android.vending")
            }
            if (marketSearch.resolveActivity(context.packageManager) != null) {
                if (startIntent(marketSearch)) {
                    return "Play Store open hai for $name. Install wahan se karo, sir."
                }
            }
            val web = Intent(Intent.ACTION_VIEW).apply {
                data = android.net.Uri.parse(
                    "https://play.google.com/store/search?q=" +
                        android.net.Uri.encode(name) + "&c=apps"
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (!startIntent(web)) return "Couldn't open Play Store, sir."
            "Play Store search open hai for $name. Install wahan se, sir."
        } catch (e: Exception) {
            "Couldn't open Play Store: ${e.message}"
        }
    }

    private fun openApp(appName: String?): String {
        if (appName.isNullOrBlank()) return "Which application should I open, sir?"
        val q = appName.trim().lowercase()
            .removeSuffix(" app")
            .removeSuffix(" application")
            .trim()
        val pm = context.packageManager

        val aliases = linkedMapOf(
            "whatsapp business" to listOf("com.whatsapp.w4b"),
            "wa business" to listOf("com.whatsapp.w4b"),
            "business whatsapp" to listOf("com.whatsapp.w4b"),
            "whatsapp" to listOf("com.whatsapp"),
            "telegram" to listOf("org.telegram.messenger", "org.telegram.messenger.web"),
            "chrome" to listOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.sec.android.app.sbrowser", "com.opera.browser", "org.mozilla.firefox", "com.android.browser"),
            "google chrome" to listOf("com.android.chrome", "com.chrome.beta"),
            "browser" to listOf("com.android.chrome", "com.sec.android.app.sbrowser", "com.android.browser"),
            "youtube" to listOf("com.google.android.youtube"),
            "gmail" to listOf("com.google.android.gm"),
            "maps" to listOf("com.google.android.apps.maps"),
            "google maps" to listOf("com.google.android.apps.maps"),
            "settings" to listOf("com.android.settings"),
            "dialer" to listOf(
                "com.google.android.dialer",
                "com.android.dialer",
                "com.samsung.android.dialer",
                "com.oneplus.dialer",
                "com.coloros.phone"
            ),
            "phone" to listOf(
                "com.google.android.dialer",
                "com.android.dialer",
                "com.samsung.android.dialer",
                "com.oneplus.dialer",
                "com.coloros.phone"
            ),
            "clock" to listOf(
                "com.google.android.deskclock",
                "com.android.deskclock",
                "com.sec.android.app.clockpackage",
                "com.oneplus.deskclock",
                "com.coloros.alarmclock",
                "com.miui.clock"
            ),
            "grok" to listOf("ai.x.grok", "com.x.grok", "com.x.ai", "ai.x.android", "com.twitter.android"),
            "x ai" to listOf("ai.x.grok", "com.x.grok", "com.x.ai"),
            "instagram" to listOf("com.instagram.android"),
            "spotify" to listOf("com.spotify.music"),
            "paytm" to listOf("net.one97.paytm"),
            "phonepe" to listOf("com.phonepe.app"),
            "gpay" to listOf("com.google.android.apps.nbu.paisa.user"),
            "google pay" to listOf("com.google.android.apps.nbu.paisa.user")
        )

        for ((key, packages) in aliases.entries.sortedByDescending { it.key.length }.map { it.key to it.value }) {
            if (
                q == key ||
                q == key.replace(" ", "") ||
                (key.contains(" ") && (q == key || q.contains(key))) ||
                (!key.contains(" ") && q == key)
            ) {
                for (pkg in packages) {
                    if (startApp(pkg)) {
                        return "Opening $appName."
                    }
                }
            }
        }

        // Browser fallback if Chrome package missing / restricted
        if (q.contains("chrome") || q.contains("browser")) {
            val view = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.google.com")).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
            if (startIntent(view)) return "Opening browser."
        }

        val apps = pm.getInstalledApplications(0)
        val labeled = apps.map { app -> pm.getApplicationLabel(app).toString() to app }
        val exact = labeled.firstOrNull { it.first.equals(q, ignoreCase = true) }
        val wantBusiness = q.contains("business")
        val containsList = labeled.filter { it.first.contains(q, ignoreCase = true) }
        val contains = if (wantBusiness) {
            containsList.filter {
                it.first.contains("business", ignoreCase = true) ||
                    it.second.packageName.contains("w4b")
            }.maxByOrNull { it.first.length } ?: containsList.maxByOrNull { it.first.length }
        } else {
            containsList
                .filter { !it.first.contains("business", ignoreCase = true) || q.contains("business") }
                .maxByOrNull { it.first.length }
        }
        val match = exact?.second ?: contains?.second
        if (match != null) {
            val label = pm.getApplicationLabel(match).toString()
            return if (startApp(match.packageName)) {
                "Opening $label."
            } else {
                launchFailedMessage(label)
            }
        }
        return "I couldn't find $appName installed."
    }

    /**
     * Launches [pkg] reliably from a background service.
     *
     * Android 10+ can silently block `startActivity()` from a background service
     * (returning normally but never showing the app), which is why Jarvis sometimes
     * said "Opening X" without opening anything. We route through the Accessibility
     * Service when it is connected (system-bound services are exempt), then fall back
     * to a normal start and report an honest result.
     */
    private fun startApp(pkg: String): Boolean {
        val launch = try {
            context.packageManager.getLaunchIntentForPackage(pkg)
        } catch (_: Exception) {
            null
        } ?: return false
        // Mark before launching: AppLock's accessibility hook can fire as soon as the
        // target window appears, and would otherwise race this call with a PIN screen.
        try {
            AppLockManager(context).markSessionUnlocked(pkg)
        } catch (_: Exception) {}
        return startIntent(launch)
    }

    /** Start any intent, preferring the system-bound Accessibility Service. */
    private fun startIntent(intent: Intent): Boolean =
        com.jarvis.assistant.util.SafeLauncher.start(context, intent)

    private fun launchFailedMessage(label: String): String = when {
        !Settings.canDrawOverlays(context) ->
            "I couldn't open $label, sir. Allow \"Display over other apps\" in Jarvis " +
                "Settings so I can launch apps from the background."
        com.jarvis.assistant.accessibility.JarvisAccessibilityService.instance == null ->
            "$label didn't launch, sir. Enable Jarvis in Accessibility settings so I can " +
                "open apps reliably while running in the background."
        else ->
            "I sent the launch for $label, sir, but Android kept it in the background. " +
                "Tap the app icon directly if it doesn't appear."
    }

    /**
     * Places a real call when CALL_PHONE is granted, otherwise falls back to the
     * dialer with the number pre-filled. Never throws a SecurityException into the
     * speech pipeline (which used to surface as a generic cloud/API error).
     */
    private fun callContact(name: String?): String {
        if (name.isNullOrBlank()) return "Whom shall I call, sir?"

        val hit = ContactResolver(context).resolve(name)
        if (hit == null) {
            return when {
                !hasPermission(Manifest.permission.READ_CONTACTS) ->
                    "Contacts permission is off, sir. Open Jarvis → Settings → Phone permissions, then ask me again."
                name.filter { it.isDigit() }.length >= 5 ->
                    placeCall(name.trim(), name.trim())
                else ->
                    "I couldn't find a contact named \"$name\", sir. Try the exact saved name, or say the number."
            }
        }
        return placeCall(hit.number, hit.displayName)
    }

    private fun placeCall(number: String, label: String): String {
        val tel = "tel:" + Uri.encode(number)
        if (hasPermission(Manifest.permission.CALL_PHONE)) {
            // TelecomManager places the call through the system without needing to
            // start the dialer Activity, so Android's background-activity restrictions
            // cannot silently swallow it.
            try {
                val telecom = context.getSystemService(android.telecom.TelecomManager::class.java)
                if (telecom != null) {
                    telecom.placeCall(Uri.parse(tel), android.os.Bundle())
                    return "Calling $label, sir."
                }
            } catch (_: SecurityException) {
                // Permission can be revoked between the check and the call — fall through.
            } catch (_: Exception) {
                // No SIM / OEM telecom quirk — try ACTION_CALL next.
            }
            try {
                if (startIntent(Intent(Intent.ACTION_CALL, Uri.parse(tel)))) {
                    return "Calling $label, sir."
                }
            } catch (_: SecurityException) {
                // Permission can be revoked between the check and the call — fall through.
            } catch (_: Exception) {
                // Some OEM dialers reject ACTION_CALL; the dialer fallback still works.
            }
        }
        return try {
            if (!startIntent(Intent(Intent.ACTION_DIAL, Uri.parse(tel)))) {
                return "I couldn't open the dialer for $label, sir."
            }
            if (hasPermission(Manifest.permission.CALL_PHONE)) {
                "I've opened the dialer for $label, sir. Tap the call button."
            } else {
                "I've opened the dialer for $label, sir. Allow Phone permission in Settings for one-word calling."
            }
        } catch (_: Exception) {
            "I couldn't start the call for $label, sir. Check that a dialer app is installed."
        }
    }

    private fun sendSms(name: String?, message: String?): String {
        if (name.isNullOrBlank()) return "Whom should I message, sir?"
        val body = message?.trim().orEmpty()

        val hit = ContactResolver(context).resolve(name)
        val number = hit?.number ?: if (name.filter { it.isDigit() }.length >= 5) name.trim() else null
        if (number == null) {
            return if (!hasPermission(Manifest.permission.READ_CONTACTS))
                "Contacts permission is off, sir. Enable it in Jarvis → Settings → Phone permissions."
            else
                "I couldn't find a contact named \"$name\", sir."
        }

        if (body.isNotBlank() && hasPermission(Manifest.permission.SEND_SMS)) {
            try {
                val sms = if (android.os.Build.VERSION.SDK_INT >= 31) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
                val parts = sms.divideMessage(body)
                if (parts.size > 1) {
                    sms.sendMultipartTextMessage(number, null, parts, null, null)
                } else {
                    sms.sendTextMessage(number, null, body, null, null)
                }
                return "Message sent to ${hit?.displayName ?: name}, sir."
            } catch (_: SecurityException) {
                // Permission race or carrier restriction — use the compose fallback.
            } catch (_: Exception) {
                // Fall through to the SMS composer so the message is never lost.
            }
        }

        return try {
            val uri = Uri.parse("smsto:" + Uri.encode(number)).buildUpon()
                .appendQueryParameter("sms_body", body)
                .build()
            context.startActivity(Intent(Intent.ACTION_SENDTO, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            if (hasPermission(Manifest.permission.SEND_SMS)) {
                "I've opened the message for ${hit?.displayName ?: name}, sir. Tap Send."
            } else {
                "I've prepared the message for ${hit?.displayName ?: name}, sir. Allow SMS permission for silent sending."
            }
        } catch (_: Exception) {
            "I couldn't open the messaging app, sir."
        }
    }

    private fun lookupContactNumber(name: String): String? =
        ContactResolver(context).resolve(name)?.number

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    /**
     * Android 10+ blocks apps from directly flipping Wi-Fi/Bluetooth for the user
     * (Settings.Global write access was locked down). The compliant approach is to
     * deep-link into the relevant Settings panel, or use the Quick Settings Tile API
     * for a one-tap toggle from the notification shade. Flashlight is the one thing
     * we CAN toggle directly via CameraManager.
     */
    private fun toggleSetting(setting: String?): String {
        return when (setting?.lowercase()) {
            "wifi" -> {
                startIntent(Intent(Settings.Panel.ACTION_WIFI))
                "Opening Wi-Fi panel"
            }
            "bluetooth" -> {
                startIntent(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                "Opening Bluetooth settings"
            }
            "flashlight_on", "flashlight on", "torch on" -> setFlashlight(true)
            "flashlight_off", "flashlight off", "torch off" -> setFlashlight(false)
            "flashlight", "torch" -> toggleFlashlight()
            "airplane_mode" -> {
                startIntent(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
                "Opening airplane mode settings"
            }
            else -> "Unknown setting: $setting"
        }
    }

    private var torchOn = false
    private var torchCameraId: String? = null

    private fun flashlightCameraId(): String? {
        torchCameraId?.let { return it }
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val id = try {
            cameraManager.cameraIdList.firstOrNull { camId ->
                cameraManager.getCameraCharacteristics(camId)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: cameraManager.cameraIdList.firstOrNull()
        } catch (_: Exception) {
            null
        }
        torchCameraId = id
        return id
    }

    private fun setFlashlight(on: Boolean): String {
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        val camId = flashlightCameraId() ?: return "No suitable camera flash module detected, sir."
        return try {
            cameraManager.setTorchMode(camId, on)
            torchOn = on
            if (on) "Flashlight activated, sir." else "Flashlight deactivated, sir."
        } catch (_: Exception) {
            "I couldn't control the flashlight, sir — the camera may be busy."
        }
    }

    private fun toggleFlashlight(): String = setFlashlight(!torchOn)

    /** Volume control on the music stream (what "volume up/down/mute" means for most users). */
    private fun setVolume(target: String?): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val stream = AudioManager.STREAM_MUSIC
        val max = am.getStreamMaxVolume(stream)

        return when (val t = target?.lowercase()?.trim()) {
            null, "" -> "To what level?"
            "up", "increase", "raise", "badhao", "badhaiye" ->
                { am.adjustStreamVolume(stream, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); "Volume up" }
            "down", "decrease", "lower", "kam karo", "kam karo do" ->
                { am.adjustStreamVolume(stream, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); "Volume down" }
            "mute", "silent", "band karo" ->
                { am.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, AudioManager.FLAG_SHOW_UI); "Muted" }
            "max", "maximum", "full" ->
                { am.setStreamVolume(stream, max, AudioManager.FLAG_SHOW_UI); "Volume at maximum" }
            else -> {
                val pct = t.toIntOrNull()
                if (pct != null) {
                    val level = (pct.coerceIn(0, 100) * max) / 100
                    am.setStreamVolume(stream, level, AudioManager.FLAG_SHOW_UI)
                    "Volume set to $pct%"
                } else "I didn't catch what volume level you want."
            }
        }
    }

    /**
     * Sends a media key event system-wide so whatever app is currently playing audio
     * (Spotify, YouTube Music, etc.) responds — no need to know which app is active.
     */
    private fun mediaControl(target: String?): String {
        val keyCode = when (target?.lowercase()?.trim()) {
            "play", "resume", "chalao" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause", "ruko", "roko" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "next", "skip", "agla" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "back", "pichla" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> null
        } ?: return "I didn't understand that music command."

        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))

        return when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY -> "Playing"
            KeyEvent.KEYCODE_MEDIA_PAUSE -> "Paused"
            KeyEvent.KEYCODE_MEDIA_NEXT -> "Next track"
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "Previous track"
            else -> "Stopped"
        }
    }

    /** Deep-links into the default Clock app to create an alarm — no special permission needed. */
private fun setAlarm(target: String?): String {
        // "2 minutes" style → treat as timer
        val asTimer = target?.trim()?.let { raw ->
            val m = Regex("""(?i)(\d+)\s*(min|minute|minutes|m)\b""").find(raw)
            m?.groupValues?.get(1)?.toIntOrNull()?.times(60)
        }
        if (asTimer != null && asTimer > 0) {
            return setTimer(asTimer.toString())
        }

        val parsed = parseHourMinute(target)
        if (parsed == null) {
            // No clock time — open Jarvis alarm UI
            return openClock("alarm", null)
        }
        val (hour, minute) = parsed
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val h12 = if (hour % 12 == 0) 12 else hour % 12
        val ampm = if (hour < 12) "AM" else "PM"
        val display = "$h12:" + minute.toString().padStart(2, '0') + " $ampm"
        try {
            if (intent.resolveActivity(context.packageManager) != null) {
                if (startIntent(intent)) return "Alarm set for $display."
            }
        } catch (_: Exception) { }
        // No system clock app — Jarvis window
        return openClock("alarm", null)
    }


    private fun openClock(mode: String?, action: String?): String {
        val m = (mode ?: "alarm").lowercase()
        val i = Intent(context, com.jarvis.assistant.ui.clock.ClockActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(com.jarvis.assistant.ui.clock.ClockActivity.EXTRA_MODE, m)
            when {
                m == "timer" -> {
                    val sec = action?.toIntOrNull() ?: 0
                    if (sec > 0) putExtra(com.jarvis.assistant.ui.clock.ClockActivity.EXTRA_SECONDS, sec)
                    putExtra(com.jarvis.assistant.ui.clock.ClockActivity.EXTRA_AUTO_START, sec > 0)
                }
                m == "stopwatch" -> {
                    val auto = action.isNullOrBlank() || action == "start"
                    putExtra(com.jarvis.assistant.ui.clock.ClockActivity.EXTRA_AUTO_START, auto)
                }
            }
        }
        return try {
            if (!startIntent(i)) return "Couldn't open clock."
            when (m) {
                "timer" -> "Timer ready, sir."
                "stopwatch" -> "Stopwatch ready, sir."
                else -> "Clock open, sir."
            }
        } catch (_: Exception) {
            "Couldn't open clock."
        }
    }

    private fun setTimer(target: String?): String {
        val seconds = target?.toIntOrNull() ?: return "How long should the timer be, sir?"
        // 1) System clock if available
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            putExtra(AlarmClock.EXTRA_MESSAGE, "Jarvis")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            if (intent.resolveActivity(context.packageManager) != null) {
                if (startIntent(intent)) return "Timer started for ${formatDuration(seconds)}."
            }
        } catch (_: Exception) {}
        // 2) In-app Jarvis clock window
        return openClock("timer", seconds.toString())
    }

    private fun parseHourMinute(target: String?): Pair<Int, Int>? {
        if (target.isNullOrBlank()) return null
        val parts = target.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h to m
    }

    private fun formatDuration(totalSeconds: Int): String {
        val m = totalSeconds / 60
        val s = totalSeconds % 60
        return when {
            m > 0 && s > 0 -> "$m minute${if (m != 1) "s" else ""} $s seconds"
            m > 0 -> "$m minute${if (m != 1) "s" else ""}"
            else -> "$s seconds"
        }
    }

    /** Phase 4 — launches the camera vision screen in a given mode: "ocr" | "objects" | "faces". */
    private fun openVision(mode: String?): String {
        val intent = Intent(context, VisionActivity::class.java).apply {
            putExtra(VisionActivity.EXTRA_MODE, mode ?: "ocr")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!startIntent(intent)) return "Couldn't open the camera, sir."
        return when (mode) {
            "objects" -> "Opening object detection."
            "faces" -> "Opening face detection."
            else -> "Opening the text scanner."
        }
    }

    /** Phase 5 — "web search". Opens a browser search rather than trying to scrape results
     *  itself, since Jarvis has no in-app browsing/rendering surface. */
    private fun webSearch(query: String?): String {
        if (query.isNullOrBlank()) return "What should I search for, sir?"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(
            "https://www.google.com/search?q=" + Uri.encode(query.trim())
        ))
        return if (startIntent(intent)) {
            "Searching for $query."
        } else {
            "Couldn't open web search, sir."
        }
    }



    /**
     * Personal design: play on the app the user asked for.
     * message = optional app hint: spotify | youtube music | youtube
     */
    private fun playMedia(query: String?, appHint: String?): String {
        if (query.isNullOrBlank()) return "What should I play, sir?"
        val q = query.trim()
        val hint = (appHint ?: "").lowercase()
        val pm = context.packageManager

        fun tryStart(i: Intent): Boolean {
            if (i.resolveActivity(pm) == null) return false
            return startIntent(i)
        }

        val youtubeInstalled = try {
            pm.getLaunchIntentForPackage("com.google.android.youtube") != null
        } catch (_: Exception) {
            false
        }

        /** Resolve the first matching video and open it directly, so it actually plays. */
        fun playYouTubeDirect(): Boolean {
            if (!youtubeInstalled) return false
            val id = firstYouTubeVideoId(
                "https://www.youtube.com/results?search_query=" + Uri.encode(q) +
                    "&sp=EgIQAQ%253D%253D"
            ) ?: return false
            val direct = Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:$id")).apply {
                setPackage("com.google.android.youtube")
            }
            if (tryStart(direct)) return true
            val web = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/watch?v=$id")
            ).apply { setPackage("com.google.android.youtube") }
            return tryStart(web)
        }

        when {
            "spotify" in hint -> {
                val deep = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(q)))
                if (tryStart(deep)) return "Opening Spotify search for $q — tap the song to play, sir."
                val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com/search/" + Uri.encode(q)))
                if (tryStart(web)) return "Opening Spotify search for $q — tap the song to play, sir."
                return "Spotify doesn't appear to be installed, sir."
            }
            "youtube music" in hint || "yt music" in hint -> {
                val id = firstYouTubeVideoId(
                    "https://music.youtube.com/search?q=" + Uri.encode(q)
                )
                if (id != null) {
                    val watch = Intent(
                        Intent.ACTION_VIEW,
                        Uri.parse("https://music.youtube.com/watch?v=$id")
                    ).apply { setPackage("com.google.android.apps.youtube.music") }
                    if (tryStart(watch)) return "Playing $q on YouTube Music."
                }
                val i = Intent(Intent.ACTION_SEARCH).apply {
                    setPackage("com.google.android.apps.youtube.music")
                    putExtra("query", q)
                }
                if (tryStart(i)) return "Opening YouTube Music for $q — tap the song to play, sir."
                val v = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://music.youtube.com/search?q=" + Uri.encode(q))
                ).apply { setPackage("com.google.android.apps.youtube.music") }
                if (tryStart(v)) return "Opening YouTube Music for $q — tap the song to play, sir."
                return "YouTube Music doesn't appear to be installed, sir."
            }
            "youtube" in hint && "music" !in hint -> {
                if (playYouTubeDirect()) return "Playing $q on YouTube."
                val search = Intent(Intent.ACTION_SEARCH).apply {
                    setPackage("com.google.android.youtube")
                    putExtra("query", q)
                }
                if (tryStart(search)) return "Searching YouTube for $q — tap the first result to play, sir."
                return "I couldn't open YouTube, sir."
            }
        }

        // No / unknown hint: try to actually start playback on YouTube first, since
        // "open the search results" made Jarvis look like it ignored the request.
        if (playYouTubeDirect()) return "Playing $q on YouTube."

        // Fall back to a system play-from-search handler (often Spotify / YT Music)
        val globalPlay = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
            putExtra(SearchManager.QUERY, q)
            putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/audio")
        }
        if (tryStart(globalPlay)) return "Playing $q."

        if (pm.getLaunchIntentForPackage("com.spotify.music") != null) {
            val i = Intent(Intent.ACTION_VIEW, Uri.parse("spotify:search:" + Uri.encode(q)))
            if (tryStart(i)) return "Opening Spotify search for $q — tap the song to play, sir."
        }

        val ytMusic = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.apps.youtube.music")
            putExtra("query", q)
        }
        if (tryStart(ytMusic)) return "Opening YouTube Music for $q — tap the song to play, sir."

        val yt = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", q)
        }
        if (tryStart(yt)) return "Searching YouTube for $q — tap the first result to play, sir."

        val web = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q))
        )
        if (tryStart(web)) return "Opening YouTube for $q."
        return "Couldn't start playback, sir."
    }

    /**
     * Reads the first video id from a YouTube / YouTube Music results page.
     * Runs off the main thread because [CommandExecutor.execute] may be called there.
     * Returns null on any network/parse failure so callers can fall back to a search UI.
     */
    private fun firstYouTubeVideoId(resultsUrl: String): String? {
        return try {
            kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    kotlinx.coroutines.withTimeoutOrNull(3500L) {
                        val conn = java.net.URL(resultsUrl).openConnection() as java.net.HttpURLConnection
                        conn.connectTimeout = 2500
                        conn.readTimeout = 2500
                        conn.setRequestProperty(
                            "User-Agent",
                            "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 " +
                                "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"
                        )
                        conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
                        try {
                            if (conn.responseCode !in 200..299) return@withTimeoutOrNull null
                            val body = conn.inputStream.bufferedReader().use { it.readText() }
                            Regex("\"videoId\":\"([A-Za-z0-9_-]{11})\"")
                                .find(body)?.groupValues?.get(1)
                        } finally {
                            conn.disconnect()
                        }
                    }
                } catch (_: Exception) {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }


    /** Phase 5 — "App lock by voice". Requires a PIN to already be set (see setPin). */
    /**
     * WhatsApp gives no official API for a regular app to silently send a message —
     * only the user tapping Send inside WhatsApp itself can do that (by design, to
     * prevent spam). This opens WhatsApp's chat with the contact and the message already
     * typed in, then the Accessibility Service (if enabled) auto-taps Send for a
     * hands-free flow.
     */
    private fun whatsappMessage(target: String?, message: String?): String {
        if (target.isNullOrBlank()) return "Send a WhatsApp message to whom?"
        // Guard against Hinglish particles mis-parsed as a contact ("pe", "par", "ko"…)
        val particle = target.trim().lowercase()
        if (particle in setOf("pe", "par", "se", "ko", "ke", "ki", "ka", "mein", "me", "mai",
                "to", "tak", "bhi", "hi", "na", "ne", "ye", "yeh", "wo", "woh")) {
            return "I couldn't understand the contact name, sir. Try \"Ashu ko WhatsApp pe message bhejo\"."
        }
        if (message.isNullOrBlank()) return "What should the message say?"
        val rawNumber = lookupContactNumber(target) ?: return if (
            !hasPermission(Manifest.permission.READ_CONTACTS) &&
            target.filter { it.isDigit() }.length < 5
        ) {
            "Contacts permission is off, sir. Enable it in Jarvis → Settings → Phone permissions."
        } else {
            "No number found for $target, sir. Try the exact name saved in Contacts."
        }

        val digits = rawNumber.filter { it.isDigit() }
        val intlNumber = if (digits.length == 10) "91$digits" else digits

        val uri = Uri.parse("https://wa.me/$intlNumber?text=${Uri.encode(message)}")
        return try {
            if (!startIntent(Intent(Intent.ACTION_VIEW, uri).apply {
                    setPackage("com.whatsapp")
                })
            ) return "I couldn't open WhatsApp, sir. Please confirm it is installed."

            JarvisAccessibilityService.instance?.autoTapSend()
            if (JarvisAccessibilityService.instance != null) "Message prepared and sent to $target on WhatsApp, sir."
            else "Opening WhatsApp for $target, sir. Tap Send to confirm, or enable the Accessibility Service for automatic delivery."
        } catch (e: Exception) {
            try {
                if (!startIntent(Intent(Intent.ACTION_VIEW, uri))) {
                    return "I was unable to open WhatsApp, sir. Please confirm it is installed."
                }
                JarvisAccessibilityService.instance?.autoTapSend()
                if (JarvisAccessibilityService.instance != null) "Message prepared and sent to $target on WhatsApp, sir."
                else "Opening WhatsApp for $target, sir. Tap Send to confirm, or enable the Accessibility Service for automatic delivery."
            } catch (e2: Exception) {
                "I was unable to open WhatsApp, sir. Please confirm it is installed."
            }
        }
    }

    /**
     * Share a file from device storage to WhatsApp / Telegram / system share sheet.
     * Requires All-files access for discovery. Uses FileProvider for a safe content:// URI.
     */
    private fun shareFile(contact: String?, fileName: String?, appHint: String?): String {
        if (fileName.isNullOrBlank()) {
            return "Which file should I share, sir? Say the full name with extension, like report.pdf or photo.jpg."
        }
        if (!com.jarvis.assistant.util.FileFinder.hasStorageAccess()) {
            return "I need All files access to find files, sir. Enable it in system Settings for Jarvis, then try again."
        }
        val file = com.jarvis.assistant.util.FileFinder.findFile(fileName.trim())
            ?: return "I couldn't find \"$fileName\" on this device, sir. Check Downloads or say the exact name."

        val uri = try {
            androidx.core.content.FileProvider.getUriForFile(
                context,
                context.packageName + ".fileprovider",
                file
            )
        } catch (e: Exception) {
            android.util.Log.e("CommandExecutor", "FileProvider failed", e)
            return "Couldn't prepare that file for sharing, sir."
        }

        val mime = android.webkit.MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(file.extension.lowercase())
            ?: "*/*"

        val hint = (appHint ?: "").lowercase()
        val preferWhatsApp = "whatsapp" in hint || "wa" == hint
        val preferTelegram = "telegram" in hint || "tg" == hint

        // If a contact was given + WhatsApp preferred, open wa.me is not enough for files —
        // we use ACTION_SEND with WhatsApp package so the chat picker lands on the right app.
        return try {
            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = mime
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                putExtra(android.content.Intent.EXTRA_TEXT, contact?.let { "Shared via Jarvis for $it" } ?: "Shared via Jarvis")
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                when {
                    preferWhatsApp -> setPackage("com.whatsapp")
                    preferTelegram -> setPackage("org.telegram.messenger")
                }
            }
            if (!startIntent(send)) {
                // Fallback: system share sheet (or WhatsApp Business)
                send.setPackage(null)
                if (preferWhatsApp) {
                    send.setPackage("com.whatsapp.w4b")
                    if (startIntent(send)) {
                        return "Opening WhatsApp Business to share ${file.name}" +
                            (contact?.let { " with $it" } ?: "") + ", sir. Pick the chat and send."
                    }
                    send.setPackage(null)
                }
                if (!startIntent(android.content.Intent.createChooser(send, "Share via Jarvis"))) {
                    return "Couldn't open a share target for ${file.name}, sir."
                }
                return "Opening share sheet for ${file.name}, sir."
            }
            val appLabel = when {
                preferWhatsApp -> "WhatsApp"
                preferTelegram -> "Telegram"
                else -> "the share sheet"
            }
            "Opening $appLabel to share ${file.name}" +
                (contact?.let { " with $it" } ?: "") +
                ", sir. Select the chat and tap Send."
        } catch (e: Exception) {
            android.util.Log.e("CommandExecutor", "shareFile failed", e)
            "I couldn't share that file, sir."
        }
    }

    /**
     * Telegram gives no official API for silently sending either — same
     * restriction as WhatsApp. Opens Telegram's chat with the message
     * pre-filled, then Accessibility Service auto-taps Send if enabled.
     */
    private fun telegramMessage(target: String?, message: String?): String {
        if (target.isNullOrBlank()) return "Send a Telegram message to whom?"
        if (message.isNullOrBlank()) return "What should the message say?"

        val messagingHelper = MessagingHelper(context)
        val sent = messagingHelper.sendTelegram(target, message)

        return if (sent) {
            JarvisAccessibilityService.instance?.autoTapSend()
            if (JarvisAccessibilityService.instance != null) "Message prepared and sent to $target on Telegram, sir."
            else "Opening Telegram for $target, sir. Tap Send to confirm, or enable the Accessibility Service for automatic delivery."
        } else {
            "I was unable to open Telegram, sir. Please confirm it is installed."
        }
    }


    /** Launches MainActivity with a flag telling it to trigger the real
     *  unlock flow there (biometric prompt needs a live Activity, which a
     *  background service/executor doesn't have). */
    private fun triggerUnlock(): String {
        val intent = Intent(context, com.jarvis.assistant.MainActivity::class.java).apply {
            putExtra(com.jarvis.assistant.security.UnlockHelper.EXTRA_TRIGGER_UNLOCK, true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        }
        startIntent(intent)
        return "One moment, sir."
    }

    private fun lockApp(appName: String?): String {
        if (appName.isNullOrBlank()) return "Which application should I lock, sir?"
        if (!lockManager.hasPin()) {
            return "A security PIN has not been configured yet, sir. Please say \"set my pin to\" followed by four digits."
        }
        val packageName = resolvePackageName(appName) ?: return "I couldn't find $appName installed."
        lockManager.lockApp(packageName)
        return "$appName is now locked, sir. Your PIN will be required to open it."
    }


    /**
     * Best-effort unlock: wake screen + request keyguard dismiss.
     * Cannot bypass PIN/pattern/biometric — Android forbids that.
     * Opens MainActivity and asks system to dismiss keyguard (user may still need biometric/PIN).
     */
    private fun unlockPhone(): String {
        return try {
            val intent = Intent(context, com.jarvis.assistant.MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(com.jarvis.assistant.security.UnlockHelper.EXTRA_TRIGGER_UNLOCK, true)
            }
            startIntent(intent)
            // Also try to turn screen on via activity flags handled in MainActivity/UnlockHelper
            "Bringing Jarvis forward. Confirm with your fingerprint or PIN if the system asks, sir."
        } catch (e: Exception) {
            "I couldn't start the unlock flow: ${e.message}"
        }
    }

    private fun unlockApp(appName: String?): String {
        if (appName.isNullOrBlank()) return "Which app should I unlock?"
        val packageName = resolvePackageName(appName) ?: return "I couldn't find $appName installed."
        lockManager.unlockApp(packageName)
        return "$appName is unlocked."
    }

    private fun setPin(pin: String?): String {
        if (pin.isNullOrBlank() || !pin.all { it.isDigit() } || pin.length < 4) {
            return "PINs need to be at least 4 digits."
        }
        lockManager.setPin(pin)
        return "PIN set. You can now lock apps by voice."
    }

    private fun resolvePackageName(appName: String): String? {
        val pm = context.packageManager
        val apps = pm.getInstalledApplications(0)
        val match = apps.firstOrNull {
            pm.getApplicationLabel(it).toString().equals(appName, ignoreCase = true)
        } ?: apps.firstOrNull {
            pm.getApplicationLabel(it).toString().contains(appName, ignoreCase = true)
        }
        return match?.packageName
    }

    /** Opens Hall of Armor (holo grid) or a specific mark detail. */
    private fun showArmor(target: String?): String {
        return "Armor archive was removed, sir."
    }
    private fun summarizeScreen(): String {
        val svc = com.jarvis.assistant.accessibility.JarvisAccessibilityService.instance
            ?: return "Enable Accessibility for Jarvis first, sir — Settings → Accessibility → Jarvis."
        val raw = svc.getScreenText()
        if (raw.isBlank() || raw.startsWith("No screen") || raw.startsWith("Screen appears")) return raw
        val cleaned = raw.replace(Regex("\\s+"), " ").trim()
        val short = if (cleaned.length > 600) cleaned.take(600).trimEnd() + "…" else cleaned
        return "On your screen I can see: $short"
    }

    private fun readScreenRaw(): String {
        val svc = com.jarvis.assistant.accessibility.JarvisAccessibilityService.instance
            ?: return "Accessibility is off, sir. Enable Jarvis under Settings → Accessibility."
        val text = svc.getScreenText()
        if (text.isBlank() || text.startsWith("No screen") || text.startsWith("Screen appears")) return text
        return if (text.length > 900) text.take(900) + "… (truncated)" else text
    }


    private fun executeMultiStep(cmd: AssistantCommand): String {
        try { com.jarvis.assistant.ui.HudController.executing() } catch (_: Exception) {}
        val steps = cmd.steps
        if (steps.isNullOrEmpty()) {
            return cmd.message?.takeIf { it.isNotBlank() } ?: "No steps to execute."
        }
        val out = mutableListOf<String>()
        for (step in steps) {
            try {
                val r = execute(step)
                if (r.isNotBlank()) out.add(r)
            } catch (e: Exception) {
                out.add("Step failed: ${e.message}")
                break
            }
        }
        return out.joinToString(" ").ifBlank { "Done." }
    }


    private fun runBriefing(): String {
        return try {
            val text = kotlinx.coroutines.runBlocking {
                com.jarvis.assistant.util.BriefingHelper(context).build(includeWeather = true)
            }.text
            text
        } catch (e: Exception) {
            "Briefing unavailable right now, sir."
        }
    }


    private fun runScreenshotAnalyze(): String {
        return try {
            val result = kotlinx.coroutines.runBlocking {
                com.jarvis.assistant.util.ScreenshotHelper.captureAndAnalyze()
            }
            result.summary
        } catch (e: Exception) {
            "Could not analyze the screen, sir."
        }
    }


    private fun runRemember(cmd: AssistantCommand): String {
        val mem = com.jarvis.assistant.memory.JarvisMemory(context)
        val target = cmd.target?.lowercase().orEmpty()
        val msg = cmd.message?.trim().orEmpty()
        return when {
            target == "name" && msg.isNotBlank() -> {
                mem.setUserName(msg)
                "Understood. I will address you as $msg."
            }
            target == "note" && msg.isNotBlank() -> {
                mem.addNote(msg)
                "Noted."
            }
            msg.lowercase().startsWith("call me ") -> {
                val n = msg.substringAfter(" ").substringAfter(" ").trim()
                mem.setUserName(n)
                "Understood. I will address you as $n."
            }
            msg.isNotBlank() -> {
                mem.addNote(msg)
                "I will remember that."
            }
            else -> "What should I remember?"
        }
    }

    private fun runRecall(): String {
        val mem = com.jarvis.assistant.memory.JarvisMemory(context)
        val name = mem.getUserName()
        val notes = mem.listNotes(5)
        val parts = mutableListOf<String>()
        if (name.isNotBlank()) parts += "You asked me to call you $name."
        else parts += "You have not set a preferred name yet."
        parts += "Preferred chat app is ${mem.getPreferredChatApp()}."
        if (notes.isNotEmpty()) parts += "Recent notes: " + notes.joinToString("; ")
        else parts += "No additional notes stored."
        return parts.joinToString(" ")
    }


    private fun runScreenAct(cmd: AssistantCommand): String {
        try { com.jarvis.assistant.ui.HudController.executing() } catch (_: Exception) {}
        val text = com.jarvis.assistant.util.ScreenActHelper.captureText()
        val plan = com.jarvis.assistant.util.ScreenActHelper.plan(context, text, cmd.message)
        if (plan.action != null) {
            val follow = plan.action!!
            val type = try {
                com.jarvis.assistant.model.ActionType.fromKey(follow.action)
            } catch (_: Exception) {
                null
            }
            when (type) {
                com.jarvis.assistant.model.ActionType.OPEN_URL -> openUrl(follow.target)
                com.jarvis.assistant.model.ActionType.CALL -> dialNumber(follow.target)
                else -> { /* report only */ }
            }
        }
        try {
            if (plan.action != null) com.jarvis.assistant.ui.HudController.done()
            else com.jarvis.assistant.ui.HudController.done()
        } catch (_: Exception) {}
        return plan.spoken
    }

    private fun openUrl(url: String?): String {
        if (url.isNullOrBlank()) return "Which link should I open?"
        return if (com.jarvis.assistant.util.ScreenActHelper.openUrl(context, url)) {
            "Opening link."
        } else {
            "I could not open that link."
        }
    }

    private fun dialNumber(number: String?): String {
        if (number.isNullOrBlank()) return "Which number should I call?"
        return try {
            val intent = android.content.Intent(android.content.Intent.ACTION_DIAL).apply {
                data = android.net.Uri.parse("tel:$number")
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (!startIntent(intent)) return "I could not start the dialer, sir."
            "Dialing $number."
        } catch (e: Exception) {
            "I could not start the dialer."
        }
    }


    private fun runEquipSuit(cmd: AssistantCommand): String {
        return "Armor suits were removed from Jarvis, sir."
    }


    @Volatile private var riskBypass: Boolean = false

    fun executeConfirmed(cmd: AssistantCommand): String {
        riskBypass = true
        try {
            return execute(cmd)
        } finally {
            riskBypass = false
        }
    }


    private fun runDebrief(): String {
        return try {
            com.jarvis.assistant.util.EveningDebrief(context).buildDebrief()
        } catch (e: Exception) {
            "Debrief unavailable."
        }
    }

}

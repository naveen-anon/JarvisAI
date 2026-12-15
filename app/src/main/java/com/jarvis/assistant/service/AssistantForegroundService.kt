package com.jarvis.assistant.service

import com.jarvis.assistant.BuildConfig

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.jarvis.assistant.R
import com.jarvis.assistant.brain.BrainState
import com.jarvis.assistant.brain.OfflineBrain
import com.jarvis.assistant.executor.CommandExecutor
import com.jarvis.assistant.network.PcBridgeServer
import com.jarvis.assistant.util.FileFinder
import com.jarvis.assistant.util.LocationHelper
import com.jarvis.assistant.util.NetworkStatusManager
import com.jarvis.assistant.util.WeatherClient
import com.jarvis.assistant.util.PersistentMemory
import com.jarvis.assistant.util.SettingsManager
import com.jarvis.assistant.voice.SpeechToText
import com.jarvis.assistant.voice.TextToSpeechHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import com.jarvis.assistant.ai.JarvisLlmClient

/**
 * Always-alive foreground service. Wake-word detection (Porcupine) should call
 * startListeningCycle() on wake, rather than this service polling continuously —
 * continuous SpeechRecognizer usage will drain battery fast and Android will kill it.
 *
 * Command routing is offline-first: OfflineBrain tries to answer locally (app
 * control, settings, time/date/battery, math, notes, small talk — all on-device).
 * Groq is only ever contacted when the offline brain doesn't recognize the
 * command AND NetworkStatusManager confirms there's an actual internet path.
 */
class AssistantForegroundService : Service() {

    private lateinit var stt: SpeechToText
    private lateinit var clapDetector: com.jarvis.assistant.voice.ClapDetector
    private var callAnnouncer: com.jarvis.assistant.util.IncomingCallAnnouncer? = null
    private lateinit var tts: TextToSpeechHelper
    private lateinit var executor: CommandExecutor
    private lateinit var groq: JarvisLlmClient
    private lateinit var offlineBrain: OfflineBrain
    private lateinit var networkStatus: NetworkStatusManager
    private lateinit var weatherClient: WeatherClient
    private lateinit var locationHelper: LocationHelper
    private lateinit var pcBridge: PcBridgeServer
    private lateinit var voiceAuth: com.jarvis.assistant.voice.VoiceAuthManager
    private lateinit var porcupine: com.jarvis.assistant.voice.PorcupineWakeWord
    private var openWake: com.jarvis.assistant.voice.OpenWakeWordEngine? = null
    private var voiceSessionVerified = false
    private val scope = CoroutineScope(Dispatchers.Main)
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var proactive: com.jarvis.assistant.util.ProactiveAlertManager? = null
    private val proactiveTick = object : Runnable {
        override fun run() {
            proactive?.tick()
            mainHandler.postDelayed(this, 5 * 60_000L)
        }
    }

    private val callAnnouncementListener = object : com.jarvis.assistant.notifications.CallAnnouncementBridge.Listener {
        override fun onIncomingCall(message: String) {
            mainHandler.post { announceIncomingCall(message) }
        }
    }

    var listener: AssistantListener? = null
    private var lastListenCycleMs = 0L
    @Volatile private var listenCycleRunning = false
    @Volatile private var wakePaused = false
    private var screenReceiver: android.content.BroadcastReceiver? = null
    @Volatile private var wakeArming = false
    private var resumeWakeRunnable: Runnable? = null
    @Volatile private var lastCallAnnounceMs = 0L
    @Volatile private var lastCallAnnounceMsg: String? = null

    interface AssistantListener {
        fun onStateChanged(state: BrainState)
        fun onTranscript(text: String)
        fun onResponse(text: String, fromCloud: Boolean)
    }

    companion object {
        const val CHANNEL_ID = "jarvis_channel"
        const val NOTIF_ID = 101
        /** Sent by the calibration screen so it can use the mic exclusively. */
        const val ACTION_WAKE_PAUSE = "com.jarvis.assistant.ACTION_WAKE_PAUSE"
        const val ACTION_WAKE_RESUME = "com.jarvis.assistant.ACTION_WAKE_RESUME"
        private const val QUIET_POLL_MS = 500L
        private const val MAX_QUIET_RETRIES = 24
        private const val ECHO_GRACE_MS = 900L
    }

    /** True while any TTS engine is talking or fetching cloud audio. */
    private fun isTtsSpeaking(): Boolean = try {
        if (::tts.isInitialized) tts.isSpeaking() else false
    } catch (_: Exception) {
        false
    }

    override fun onCreate() {
        super.onCreate()
        stt = SpeechToText(this)
        // Hard stop any residual continuous STT from previous process death
        try { stt.stopContinuous() } catch (_: Exception) {}
        clapDetector = com.jarvis.assistant.voice.ClapDetector()
        val smBoot = com.jarvis.assistant.util.SettingsManager(this)
        registerScreenReceiver()
        // Mic must NOT open until clap / Porcupine wake / explicit Listen button.
        // Clap wake is OFF by default so AudioRecord does not hold the mic at boot.
        // Clap wake disabled — continuous mic not allowed in background
        android.util.Log.i("JarvisService", "Clap wake skipped (no background mic)")
        try { clapDetector.stop() } catch (_: Exception) {}
        tts = TextToSpeechHelper(this)
        callAnnouncer = com.jarvis.assistant.util.IncomingCallAnnouncer(this) { msg ->
            mainHandler.post { announceIncomingCall(msg) }
        }
        try { callAnnouncer?.start() } catch (_: Exception) {}
        executor = CommandExecutor(this)
        groq = JarvisLlmClient(apiKeyProvider = { BuildConfig.GROQ_API_KEY })
        networkStatus = NetworkStatusManager(this)
        weatherClient = WeatherClient(BuildConfig.OPENWEATHER_API_KEY)
        locationHelper = LocationHelper(this)
        pcBridge = PcBridgeServer(this) { speech -> processSpeech(speech) }
        voiceAuth = com.jarvis.assistant.voice.VoiceAuthManager(this)
        porcupine = com.jarvis.assistant.voice.PorcupineWakeWord(this)
        offlineBrain = OfflineBrain(this, executor) { turnOn ->
            if (turnOn) pcBridge.start() else pcBridge.stop()
        }
        createNotificationChannel()
        scheduleDailySummary()
        proactive = com.jarvis.assistant.util.ProactiveAlertManager(this) { msg ->
            mainHandler.post {
                try { try { com.jarvis.assistant.ui.HudController.speaking() } catch (_: Exception) {}
                    tts.speak(msg) } catch (_: Exception) {}
            }
        }
        proactive?.start()
        mainHandler.postDelayed(proactiveTick, 60_000L)
        try { com.jarvis.assistant.notifications.CallAnnouncementBridge.addListener(callAnnouncementListener) } catch (_: Exception) {}
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!startForegroundSafely()) {
            stopSelf()
            return START_NOT_STICKY
        }
        val action = intent?.action
        if (action == ACTION_WAKE_PAUSE) {
            wakePaused = true
            cancelPendingWakeResume()
            releaseAllMics()
            com.jarvis.assistant.util.SettingsManager(this).setWakeStatus("Paused (calibration running)")
            return START_STICKY
        }
        if (action == ACTION_WAKE_RESUME) {
            wakePaused = false
            resumeWakeSoon(500L)
            return START_STICKY
        }
        if (action == com.jarvis.assistant.widget.JarvisWidgetActionReceiver.ACTION_START_LISTENING) {
            // Explicit user action (widget/notification) — open command mic.
            startListeningCycle()
        } else {
            // Normal service (re)start: arm wake word only if not already listening.
            if (!listenCycleRunning) {
                resumeWakeSoon(600L)
            }
        }
        return START_STICKY
    }


    private fun isScreenInteractive(): Boolean = try {
        (getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager).isInteractive
    } catch (_: Exception) {
        true
    }

    /** "Wake only when screen on": release the wake mic at screen-off, re-arm at screen-on. */
    private fun registerScreenReceiver() {
        if (screenReceiver != null) return
        val r = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: android.content.Context?, intent: Intent?) {
                val sm = com.jarvis.assistant.util.SettingsManager(this@AssistantForegroundService)
                if (!sm.getWakeScreenOnly()) return
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        cancelPendingWakeResume()
                        if (!listenCycleRunning) releaseAllMics()
                        sm.setWakeStatus("Paused — screen is off (mic released)")
                        updateNotification("Wake paused — screen off")
                    }
                    Intent.ACTION_SCREEN_ON -> resumeWakeSoon(400L)
                }
            }
        }
        val f = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        try {
            androidx.core.content.ContextCompat.registerReceiver(
                this, r, f, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
            )
            screenReceiver = r
        } catch (e: Exception) {
            android.util.Log.w("JarvisService", "screen receiver failed: ${e.message}")
        }
    }

    private fun wakeStamp(): String =
        java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault()).format(java.util.Date())

    /**
     * Android 14 refuses a microphone foreground service when RECORD_AUDIO is not granted
     * (SecurityException) — that used to kill the service silently so wake never armed.
     */
    private fun startForegroundSafely(): Boolean {
        return try {
            val n = buildNotification("J.A.R.V.I.S. online — say Hey Jarvis")
            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(
                    NOTIF_ID, n,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIF_ID, n)
            }
            true
        } catch (e: Exception) {
            android.util.Log.e("JarvisService", "startForeground failed: ${e.message}", e)
            try {
                com.jarvis.assistant.util.SettingsManager(this).setWakeStatus(
                    "Service could not start (" + e.javaClass.simpleName +
                        ") — allow the Microphone permission for Jarvis"
                )
            } catch (_: Exception) {}
            false
        }
    }

    /** Stop every continuous mic owner (OpenWakeWord, Porcupine, Google STT continuous). */
    private fun releaseAllMics() {
        try { openWake?.stop() } catch (_: Exception) {}
        try { porcupine.stop() } catch (_: Exception) {}
        try { stt.stopContinuous() } catch (_: Exception) {}
        try { clapDetector.stop() } catch (_: Exception) {}
    }

    private fun cancelPendingWakeResume() {
        resumeWakeRunnable?.let { mainHandler.removeCallbacks(it) }
        resumeWakeRunnable = null
        wakeArming = false
    }

    /**
     * Pure on-device keyword spotting only.
     * - OpenWakeWord: "Hey Jarvis"
     * - Porcupine:    "Jarvis" (if AccessKey present)
     * NO continuous Google STT in background.
     * On detection → startListeningCycle() (one-shot command listen).
     */
    private fun startWakeWordListening() {
        if (listenCycleRunning) {
            android.util.Log.d("JarvisService", "Skip wake arm — command cycle active")
            return
        }
        if (isTtsSpeaking()) {
            android.util.Log.d("JarvisService", "Skip wake arm — TTS still speaking")
            resumeWakeSoon(700L)
            return
        }
        if (wakePaused) {
            android.util.Log.d("JarvisService", "Wake paused — not arming")
            return
        }
        val sm = com.jarvis.assistant.util.SettingsManager(this)
        if (sm.getWakeScreenOnly() && !isScreenInteractive()) {
            sm.setWakeStatus("Paused — screen is off (mic released)")
            updateNotification("Wake paused — screen off")
            return
        }
        if (androidx.core.content.ContextCompat.checkSelfPermission(
                this, android.Manifest.permission.RECORD_AUDIO
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            android.util.Log.w("JarvisService", "RECORD_AUDIO missing — wake cannot arm")
            sm.setWakeStatus("Microphone permission missing — allow it in Android app settings")
            updateNotification("Mic permission needed — open Jarvis")
            return
        }
        if (!sm.getBackgroundListen() && !sm.getWakeWordEnabled()) {
            android.util.Log.i("JarvisService", "Wake off in settings")
            sm.setWakeStatus("Wake word is OFF in settings")
            updateNotification("Wake word off — tap Listen")
            return
        }
        // Always kill continuous STT — we never want it for background wake.
        try { stt.stopContinuous() } catch (_: Exception) {}
        try { porcupine.stop() } catch (_: Exception) {}
        try { openWake?.stop() } catch (_: Exception) {}
        try { Thread.sleep(250) } catch (_: Exception) {}

        val onWake: () -> Unit = onWake@{
            mainHandler.post {
                if (listenCycleRunning) return@post
                if (isTtsSpeaking()) {
                    android.util.Log.i("JarvisService", "Wake ignored — TTS still speaking")
                    return@post
                }
                val now = System.currentTimeMillis()
                // Guard against duplicate wake callbacks / echoes.
                if (now - lastListenCycleMs < 2500L) return@post
                android.util.Log.i("JarvisService", "Wake word detected → listening cycle")
                openWake?.lastFiredScore?.let { sc ->
                    if (sc > 0f) {
                        sm.setWakeLastFire(
                            String.format(java.util.Locale.US, "Last wake: score %.2f at %s", sc, wakeStamp())
                        )
                    }
                }
                cancelPendingWakeResume()
                // Stop wake engines immediately so only command STT owns the mic.
                try { openWake?.stop() } catch (_: Exception) {}
                try { porcupine.stop() } catch (_: Exception) {}
                // Wake-word activation is Siri-style: chime, orb, and start listening
                // immediately instead of speaking a "Yes sir" acknowledgement.
                startListeningCycle(speakAck = false)
            }
        }

        // 1) Prefer OpenWakeWord (free, offline, "Hey Jarvis")
        try {
            if (openWake == null) {
                openWake = com.jarvis.assistant.voice.OpenWakeWordEngine(this)
            }
            val started = openWake?.start(onWake, sm.getWakeThreshold()) == true
            if (started) {
                android.util.Log.i("JarvisService", "OpenWakeWord armed — say \"Hey Jarvis\"")
                sm.setWakeStatus(
                    "ARMED — say \"Hey Jarvis\" (since " + wakeStamp() +
                        ", threshold " + sm.getWakeThreshold() + ")"
                )
                updateNotification("J.A.R.V.I.S. online — say Hey Jarvis")
                return
            }
            android.util.Log.w("JarvisService", "OpenWakeWord failed to start")
            sm.setWakeStatus("OpenWakeWord failed: " + (openWake?.lastError ?: "unknown error"))
        } catch (t: Throwable) {
            android.util.Log.e("JarvisService", "OpenWakeWord error: ${t.message}")
            sm.setWakeStatus("OpenWakeWord error: " + t.javaClass.simpleName)
        }

        // 2) Fallback: Porcupine (needs AccessKey, built-in "JARVIS")
        try {
            if (porcupine.isAvailable) {
                val started = porcupine.start(
                    onWake = onWake,
                    onError = { err ->
                        android.util.Log.e("JarvisService", "Porcupine error: $err")
                    }
                )
                if (started) {
                    android.util.Log.i("JarvisService", "Porcupine armed — say \"Jarvis\"")
                    sm.setWakeStatus("ARMED (Porcupine) — say \"Jarvis\" since " + wakeStamp())
                    updateNotification("J.A.R.V.I.S. online — say Jarvis")
                    return
                }
            } else {
                android.util.Log.w("JarvisService", "Porcupine key missing")
            }
        } catch (e: Exception) {
            android.util.Log.e("JarvisService", "Porcupine error: ${e.message}")
        }

        // 3) Optional Google STT fallback. This is slower and uses more battery than
        // OpenWakeWord, but it keeps "Hey Jarvis" working on devices where the ONNX
        // model/native library cannot load. Can be disabled in Settings → Wake Word.
        if (sm.getSttContinuousWake()) {
            try {
                stt.listenContinuous { trailing ->
                    mainHandler.post {
                        if (listenCycleRunning) return@post
                        if (isTtsSpeaking()) return@post
                        val now = System.currentTimeMillis()
                        if (now - lastListenCycleMs < 2500L) return@post
                        lastListenCycleMs = now
                        cancelPendingWakeResume()
                        try { openWake?.stop() } catch (_: Exception) {}
                        try { porcupine.stop() } catch (_: Exception) {}
                        try { stt.stopContinuous() } catch (_: Exception) {}
                        val command = trailing.trim()
                        if (command.length >= 3) {
                            android.util.Log.i("JarvisService", "STT wake trailing command: [$command]")
                            handleUserSpeech(command)
                        } else {
                            startListeningCycle(speakAck = false)
                        }
                    }
                }
                android.util.Log.i("JarvisService", "STT fallback armed — say \"Hey Jarvis\"")
                sm.setWakeStatus("ARMED (Google STT fallback) — say \"Hey Jarvis\"")
                updateNotification("J.A.R.V.I.S. online — say Hey Jarvis")
                return
            } catch (t: Throwable) {
                android.util.Log.e("JarvisService", "STT wake fallback failed: ${t.message}")
            }
        }

        // No engine (and STT fallback disabled/failed) — stay idle.
        android.util.Log.e(
            "JarvisService",
            "No wake engine available. Use notification Listen button or widget."
        )
        updateNotification("J.A.R.V.I.S. online — tap Listen (wake engines offline)")
        sm.setWakeStatus(
            "No wake engine running" +
                (openWake?.lastError?.let { " — $it" } ?: "") + ". Tap Listen to talk."
        )
    }

    /** @deprecated Continuous STT wake is disabled. Kept only for emergency manual recovery. */
    private fun startSttWakeFallback() {
        android.util.Log.w("JarvisService", "STT continuous wake is disabled by design")
        try { stt.stopContinuous() } catch (_: Exception) {}
    }







    /** Text chat — same offline-first pipeline as voice. */
    fun submitText(text: String) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return
        handleUserSpeech(trimmed)
    }


    private fun forceReleaseCommandMic() {
        try { stt.stopContinuous() } catch (_: Exception) {}
        try { openWake?.stop() } catch (_: Exception) {}
        try { porcupine.stop() } catch (_: Exception) {}
        listenCycleRunning = false
        // The Siri activation card stays up through thinking/speaking and is closed
        // by scheduleWakeArm() once TTS has actually gone quiet.
    }

    /** Short Siri-like confirmation tone for wake-word activation (no spoken "Yes sir"). */
    private fun playWakeChime() {
        try {
            val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 62)
            tone.startTone(android.media.ToneGenerator.TONE_PROP_ACK, 150)
            mainHandler.postDelayed({
                try { tone.release() } catch (_: Exception) {}
            }, 650L)
        } catch (_: Exception) {
        }
    }

    private fun resumeWakeSoon(delayMs: Long = 1800L) {
        scheduleWakeArm(delayMs)
    }

    /**
     * Arm the wake engine only once TTS has gone quiet, so the reply audio can never
     * be picked up as a fresh "Hey Jarvis". Overlapping requests collapse into one
     * pending arm via [resumeWakeRunnable].
     */
    private fun scheduleWakeArm(
        delayMs: Long,
        quietAttempt: Int = 0,
        echoGraceApplied: Boolean = false
    ) {
        resumeWakeRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = object : Runnable {
            override fun run() {
                resumeWakeRunnable = null
                if (listenCycleRunning || wakeArming) return
                if (isTtsSpeaking() && quietAttempt < MAX_QUIET_RETRIES) {
                    scheduleWakeArm(QUIET_POLL_MS, quietAttempt + 1, echoGraceApplied)
                    return
                }
                // TTS just went quiet during this arm request — wait a moment longer so
                // the speaker tail / room echo cannot be mistaken for "Hey Jarvis".
                if (!echoGraceApplied && quietAttempt > 0) {
                    scheduleWakeArm(ECHO_GRACE_MS, quietAttempt, echoGraceApplied = true)
                    return
                }
                wakeArming = true
                try {
                    // Reply has finished (TTS is quiet) — close the Siri activation card.
                    if (com.jarvis.assistant.ui.SiriWakeOverlay.isShowing()) {
                        try { com.jarvis.assistant.ui.HudController.done() } catch (_: Exception) {}
                        try { com.jarvis.assistant.ui.SiriWakeOverlay.hide() } catch (_: Exception) {}
                    }
                    // Critical: Google STT must be fully stopped before OpenWakeWord takes AudioRecord
                    forceReleaseCommandMic()
                    // Small gap so AudioRecord is free
                    mainHandler.postDelayed({
                        if (listenCycleRunning) {
                            // A user tap / new command started meanwhile — stay quiet.
                            wakeArming = false
                            return@postDelayed
                        }
                        try {
                            startWakeWordListening()
                            android.util.Log.i("JarvisService", "Hey Jarvis wake armed")
                        } catch (e: Exception) {
                            android.util.Log.w("JarvisService", "resume wake: " + e.message)
                        } finally {
                            wakeArming = false
                        }
                    }, 350L)
                } catch (e: Exception) {
                    wakeArming = false
                    android.util.Log.w("JarvisService", "resume wake: " + e.message)
                }
            }
        }
        resumeWakeRunnable = runnable
        mainHandler.postDelayed(runnable, delayMs)
    }





    /**
     * Siri-style: after answering, keep a short follow-up window so the user can
     * speak the next command without saying "Hey Jarvis" again.
     */
    private fun startFollowUpListen() {
        mainHandler.postDelayed({
            if (listenCycleRunning) return@postDelayed
            try { openWake?.stop() } catch (_: Exception) {}
            try { porcupine.stop() } catch (_: Exception) {}
            try { stt.stopContinuous() } catch (_: Exception) {}
            listenCycleRunning = true
            lastListenCycleMs = System.currentTimeMillis()
            try { com.jarvis.assistant.ui.HudController.listening() } catch (_: Exception) {}
            try { com.jarvis.assistant.ui.SiriWakeOverlay.show(this@AssistantForegroundService) } catch (_: Exception) {}
            listener?.onStateChanged(BrainState.LISTENING)
            try {
                stt.listenOnce(
                    onResult = { speech ->
                        listenCycleRunning = false
                        try { stt.stopContinuous() } catch (_: Exception) {}
                        val s = speech.trim()
                        val cancel = s.equals("stop", true) || s.equals("cancel", true) ||
                            s.equals("never mind", true) || s.equals("nevermind", true) ||
                            s.equals("bas", true) || s.equals("cancel karo", true)
                        if (s.isNotBlank() && !cancel) {
                            handleUserSpeech(s)
                        } else {
                            try { com.jarvis.assistant.ui.HudController.idle() } catch (_: Exception) {}
                            try { com.jarvis.assistant.ui.SiriWakeOverlay.hide() } catch (_: Exception) {}
                            listener?.onStateChanged(BrainState.IDLE)
                            resumeWakeSoon(600L)
                        }
                    },
                    onError = { _ ->
                        listenCycleRunning = false
                        try { stt.stopContinuous() } catch (_: Exception) {}
                        try { com.jarvis.assistant.ui.HudController.idle() } catch (_: Exception) {}
                        try { com.jarvis.assistant.ui.SiriWakeOverlay.hide() } catch (_: Exception) {}
                        listener?.onStateChanged(BrainState.IDLE)
                        resumeWakeSoon(600L)
                    }
                )
            } catch (_: Exception) {
                listenCycleRunning = false
                resumeWakeSoon(600L)
            }
        }, 2200L) // after reply TTS starts
    }

    fun startListeningCycle(speakAck: Boolean = true) {
        val now = System.currentTimeMillis()
        // Allow re-tap after 1.5s (old 8s gate blocked reactor retries)
        if (listenCycleRunning && now - lastListenCycleMs < 1500L) {
            android.util.Log.d("JarvisService", "listen cycle busy")
            return
        }
        lastListenCycleMs = now
        listenCycleRunning = true
        // A delayed wake re-arm must not race this explicit listen cycle.
        cancelPendingWakeResume()

        // Hold wake engines OFF for entire command window
        try { openWake?.stop() } catch (_: Exception) {}
        try { porcupine.stop() } catch (_: Exception) {}
        try { stt.stopContinuous() } catch (_: Exception) {}
        // Note: do not removeCallbacksAndMessages(null) — that kills proactive timers.

        try { com.jarvis.assistant.ui.HudController.listening() } catch (_: Exception) {}
        try { com.jarvis.assistant.ui.SiriWakeOverlay.show(this) } catch (_: Exception) {}
        listener?.onStateChanged(BrainState.LISTENING)

        // Siri-style confirmation. A wake-word activation gets a short chime and the
        // mic opens almost immediately; an explicit tap keeps the familiar "Yes sir"
        // acknowledgement.
        if (speakAck) {
            val ack = try {
                val sm = SettingsManager(this)
                val name = sm.getUserName().trim().lowercase()
                when {
                    name in listOf("ma'am", "madam", "mam", "miss", "mrs", "ms") -> "Yes ma'am"
                    name.endsWith("a") || name in listOf("priya", "neha", "anjali", "riya", "shreya", "kavya") -> "Yes ma'am"
                    else -> "Yes sir"
                }
            } catch (_: Exception) {
                "Yes sir"
            }
            try { openWake?.stop() } catch (_: Exception) {}
            try { porcupine.stop() } catch (_: Exception) {}
            try { tts.speak(ack) } catch (_: Exception) {}
        } else {
            playWakeChime()
        }

        // Safety timeout — enough for compound commands like
        // "open whatsapp and call mom"
        mainHandler.postDelayed({
            if (listenCycleRunning && System.currentTimeMillis() - lastListenCycleMs >= 35000L) {
                listenCycleRunning = false
                try { stt.stopContinuous() } catch (_: Exception) {}
                try { com.jarvis.assistant.ui.HudController.idle() } catch (_: Exception) {}
                try { com.jarvis.assistant.ui.SiriWakeOverlay.hide() } catch (_: Exception) {}
                listener?.onStateChanged(BrainState.IDLE)
                android.util.Log.w("JarvisService", "listen cycle timed out — reset")
                resumeWakeSoon(800L)
            }
        }, 35000L)

        // A wake-word activation often catches the user already mid-command. If the
        // command window hears nothing, ask once instead of dropping the activation —
        // otherwise it looks like JARVIS woke up but ignored the command.
        var reprompted = false

        fun beginStt(attempt: Int = 0) {
            try {
                try { openWake?.stop() } catch (_: Exception) {}
                try { porcupine.stop() } catch (_: Exception) {}
                stt.listenOnce(
                    onResult = { speech ->
                        listenCycleRunning = false
                        try { stt.stopContinuous() } catch (_: Exception) {}
                        val s = speech.trim()
                        val echo = s.equals("yes sir", true) ||
                            s.equals("yes ma'am", true) ||
                            s.equals("yes mam", true) ||
                            s.equals("yes", true) ||
                            s.equals("listening", true)
                        android.util.Log.i("JarvisService", "STT result: [$s] echo=$echo")
                        if (s.isNotBlank() && !echo) {
                            handleUserSpeech(s)
                        } else {
                            try { com.jarvis.assistant.ui.HudController.idle() } catch (_: Exception) {}
                            try { com.jarvis.assistant.ui.SiriWakeOverlay.hide() } catch (_: Exception) {}
                            listener?.onStateChanged(BrainState.IDLE)
                            resumeWakeSoon(1200L)
                        }
                    },
                    onError = { code ->
                        // Busy/audio/server errors are usually the wake engine still
                        // releasing the microphone (common right after the app was
                        // closed) — retry those quickly. "No match"/"speech timeout"
                        // mean the command was genuinely missed.
                        val transient = code == android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                            code == android.speech.SpeechRecognizer.ERROR_CLIENT ||
                            code == android.speech.SpeechRecognizer.ERROR_AUDIO ||
                            code == android.speech.SpeechRecognizer.ERROR_NETWORK ||
                            code == android.speech.SpeechRecognizer.ERROR_SERVER
                        if (transient && attempt < 2 && listenCycleRunning) {
                            val delay = 700L * (attempt + 1)
                            android.util.Log.w(
                                "JarvisService",
                                "STT error $code — retry ${attempt + 1}/2 in ${delay}ms"
                            )
                            mainHandler.postDelayed({ beginStt(attempt + 1) }, delay)
                        } else if (!speakAck && !reprompted && listenCycleRunning) {
                            reprompted = true
                            android.util.Log.i(
                                "JarvisService",
                                "No command after wake (error $code) — prompting once"
                            )
                            try { tts.speak("I'm listening, sir.") } catch (_: Exception) {}
                            val wait = object : Runnable {
                                override fun run() {
                                    if (!listenCycleRunning) return
                                    if (isTtsSpeaking()) {
                                        mainHandler.postDelayed(this, QUIET_POLL_MS)
                                        return
                                    }
                                    beginStt(0)
                                }
                            }
                            mainHandler.postDelayed(wait, 900L)
                        } else {
                            listenCycleRunning = false
                            try { stt.stopContinuous() } catch (_: Exception) {}
                            try { com.jarvis.assistant.ui.HudController.idle() } catch (_: Exception) {}
                            try { com.jarvis.assistant.ui.SiriWakeOverlay.hide() } catch (_: Exception) {}
                            listener?.onStateChanged(BrainState.IDLE)
                            android.util.Log.w("JarvisService", "STT onError final ($code)")
                            resumeWakeSoon(1200L)
                        }
                    },
                    retry = attempt > 0
                )
            } catch (e: Exception) {
                listenCycleRunning = false
                android.util.Log.e("JarvisService", "listenOnce failed: ${e.message}")
                listener?.onStateChanged(BrainState.IDLE)
                resumeWakeSoon(1200L)
            }
        }

        // Wait for the ack TTS to finish (cloud TTS can start late) before opening the
        // STT window. Wake-word activation has no spoken ack, so it opens almost at once —
        // but give the wake engine a moment to release the microphone first.
        fun beginSttWhenQuiet(attempt: Int = 0) {
            mainHandler.postDelayed({
                if (!listenCycleRunning) return@postDelayed
                if (isTtsSpeaking() && attempt < MAX_QUIET_RETRIES) {
                    beginSttWhenQuiet(attempt + 1)
                } else {
                    beginStt(0)
                }
            }, if (attempt == 0) (if (speakAck) 1600L else 420L) else QUIET_POLL_MS)
        }
        beginSttWhenQuiet()
    }


    private fun handleUserSpeech(speech: String) {
        // Strip leading wake phrases if user repeated them with the command
        val cleaned = speech
            .replace(Regex("""^(hey|hi|hello|ok|okay|wake\s*up)\s+jarvis[,.\s]*""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^jarvis[,.\s]+""", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { speech.trim() }

        try {
            SettingsManager(this).setLastCommandStatus("Heard: \"$cleaned\" (thinking…)")
        } catch (_: Exception) {}

        listener?.onTranscript(cleaned)
        try { com.jarvis.assistant.ui.HudController.thinking() } catch (_: Exception) {}
        listener?.onStateChanged(BrainState.THINKING)

        scope.launch {
            val (resultText, fromCloud) = processSpeech(cleaned)

            try {
                SettingsManager(this@AssistantForegroundService).setLastCommandStatus(
                    "Heard: \"$cleaned\" → $resultText"
                )
            } catch (_: Exception) {}

            listener?.onStateChanged(BrainState.SPEAKING)
            try { com.jarvis.assistant.ui.HudController.speaking() } catch (_: Exception) {}
            listener?.onResponse(resultText, fromCloud)

            // A full code listing read aloud is useless and slow — speak a short line
            // instead when the reply is a code block or unusually long, while the full
            // text still reaches the screen via onResponse() above.
            val speechText = if (resultText.contains("```") || resultText.length > 400) {
                "I've displayed the full details on screen for your review, sir."
            } else {
                resultText
            }
            // Silence the wake engine while the reply is spoken. It is re-armed below
            // once TTS goes quiet, so JARVIS can't hear its own reply.
            cancelPendingWakeResume()
            try { openWake?.stop() } catch (_: Exception) {}
            try { porcupine.stop() } catch (_: Exception) {}
            // Speak, then wait for TTS to actually finish before re-arming wake.
            // (isSpeaking() is async for ElevenLabs/local engines.)
            tts.speak(speechText)
            listener?.onStateChanged(BrainState.IDLE)
            // Command done → command mic off; wake word re-arms only after speech is quiet.
            forceReleaseCommandMic()
            resumeWakeSoon(900L)
        }
    }

    /**
     * Shared reasoning pipeline used both by on-device voice input and by the PC bridge
     * (Phase 5). Order: weather (needs network+location, handled specially since it doesn't
     * fit the pure offline/cloud split) → file lookup (if a filename was mentioned) →
     * offline brain → Groq cloud command parser.
     */
    
    /** MCU-style context: long-term memory + current utterance for smarter cloud replies. */
    private fun buildJarvisContext(currentSpeech: String): String {
        val mem = PersistentMemory(this).buildMemoryContext(
            SettingsManager(this).getUserName()
        )
        return buildString {
            append(mem)
            append("\n\nCurrent user utterance: ")
            append(currentSpeech)
            append("\nRespond as JARVIS: anticipate needs, be precise, stay in character.")
        }
    }

    
    private suspend fun buildMorningBriefing(): String {
        val sb = StringBuilder()
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        val hello = when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
        val name = try {
            SettingsManager(this).getUserName().let {
                if (it.isBlank() || it == "User") "sir" else it
            }
        } catch (_: Exception) {
            "sir"
        }
        sb.append("$hello, $name. ")

        val time = java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
            .format(java.util.Date())
        sb.append("The time is $time. ")

        try {
            val bm = getSystemService(android.content.Context.BATTERY_SERVICE) as android.os.BatteryManager
            val bat = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
            sb.append("Power levels are at $bat percent. ")
        } catch (_: Exception) {
        }

        val online = try {
            networkStatus.isOnline()
        } catch (_: Exception) {
            false
        }
        sb.append(if (online) "Network is online. " else "Network is offline. ")

        // Calendar (next events)
        try {
            val cal = com.jarvis.assistant.util.CalendarHelper(this).formatBrief(2)
            if (!cal.contains("permission is not granted") && !cal.contains("No upcoming")) {
                sb.append("Calendar: ").append(cal).append(" ")
            } else if (cal.contains("No upcoming")) {
                sb.append("No upcoming calendar events. ")
            }
        } catch (_: Exception) {
        }

        // Notifications summary (short)
        try {
            val notifs = com.jarvis.assistant.notifications.JarvisNotificationListener.summaryOrHelp(5)
            if (!notifs.contains("Notification access is off") && !notifs.contains("No active")) {
                // Keep briefing shorter
                val short = if (notifs.length > 350) notifs.take(350) + "…" else notifs
                sb.append(short).append(" ")
            } else if (notifs.contains("Notification access is off")) {
                sb.append("Notification access is off. ")
            }
        } catch (_: Exception) {
        }

        if (online) {
            try {
                val loc = locationHelper.getCurrentLocation()
                if (loc != null) {
                    val w = weatherClient.getWeather(loc.lat, loc.lon)
                    if (w != null) {
                        sb.append("Weather in ${loc.cityName}: ${w.tempCelsius} degrees, ${w.condition}. ")
                    }
                }
            } catch (_: Exception) {
            }
            try {
                val headlines = com.jarvis.assistant.util.NewsClient().topHeadlines(3)
                if (headlines.isNotEmpty()) {
                    sb.append("Top headlines: ")
                    sb.append(headlines.mapIndexed { i, h -> "${i + 1}. $h" }.joinToString(" "))
                    sb.append(" ")
                }
            } catch (_: Exception) {
            }
        } else {
            sb.append("Weather and news unavailable offline. ")
        }

        sb.append("All systems are nominal. How may I assist you?")
        return sb.toString()
    }


    private suspend fun processSpeech(speech: String): Pair<String, Boolean> {

        // Multi-command: split and run each segment through offline brain + executor path once
        try {
            val segments = com.jarvis.assistant.util.CommandChainSplitter.split(speech)
            if (segments != null && segments.size >= 2 && segments.size <= 5) {
                val replies = mutableListOf<String>()
                for ((i, seg) in segments.withIndex()) {
                    val one = try {
                        withContext(Dispatchers.IO) { offlineBrain.handle(seg) } ?: "Done."
                    } catch (_: Exception) {
                        "Step failed."
                    }
                    // Skip special tokens
                    val clean = when (one) {
                        "REQUEST_BRIEFING" -> try {
                            com.jarvis.assistant.util.BriefingHelper(this@AssistantForegroundService)
                                .build(includeWeather = networkStatus.isOnline()).text
                        } catch (_: Exception) { "Briefing unavailable." }
                        else -> one
                    }
                    replies += clean
                    if (i < segments.lastIndex) kotlinx.coroutines.delay(650)
                }
                val summary = buildString {
                    append("Executed ${segments.size} steps, sir. ")
                    replies.forEachIndexed { i, r ->
                        append("Step ${i + 1}: ")
                        append(r.trim().trimEnd('.'))
                        append(". ")
                    }
                }
                return summary.trim() to false
            }
        } catch (_: Exception) { }

        // Voice authentication — checked at most once per service session (not per command),
        // so it's a one-time gate rather than repeated friction. A successful check is also
        // remembered for a short window so closing the app and re-activating with the wake
        // word does not drop the first command while the mic is briefly busy.
        if (voiceAuth.isEnabled() && voiceAuth.isEnrolled() && !voiceSessionVerified) {
            if (voiceAuth.recentlyVerified()) {
                voiceSessionVerified = true
            } else {
                val sample = withContext(Dispatchers.IO) { voiceAuth.captureSample() }
                when {
                    sample == null -> {
                        // Could not record (mic still held by STT / silence). Do not throw the
                        // user's command away over a failed sample — log and continue.
                        android.util.Log.w(
                            "JarvisService",
                            "Voice auth sample unavailable — proceeding without re-check"
                        )
                        voiceSessionVerified = true
                    }
                    !voiceAuth.verify(sample) -> {
                        return "Voice authentication failed, sir. The command was not executed. Please try again." to false
                    }
                    else -> {
                        voiceSessionVerified = true
                        voiceAuth.markVerified()
                    }
                }
            }
        }

        weatherReplyIfAsked(speech)?.let {
            offlineBrain.recordInteraction()
            return it to false
        }

        // Checked before the offline brain so a filename like "upi_osint.py" isn't
        // misread as a "check <contact>"-style command.
        fileCommandReplyIfAsked(speech)?.let {
            offlineBrain.recordInteraction()
            return it to true
        }

        val offlineReply = withContext(Dispatchers.IO) {
            try {
                offlineBrain.handle(speech)
            } catch (e: SecurityException) {
                "I don't have permission to do that. Please grant it in the app's settings."
            } catch (e: Exception) {
                "Something went wrong running that command."
            }
        }

        val result = if (offlineReply == "REQUEST_BRIEFING") {
            try {
                val b = com.jarvis.assistant.util.BriefingHelper(this).build(includeWeather = networkStatus.isOnline())
                b.text to true
            } catch (_: Exception) {
                buildMorningBriefing() to true
            }
        } else if (offlineReply != null) {
            offlineReply to false
        } else if (networkStatus.isOnline()) {
            // Groq is the only cloud parser. It returns either a structured device
            // action or a "reply" action containing the conversational answer.
            val commandResult = try {
                groq.commandJson(buildJarvisContext(cloudCommandText(speech)))
            } catch (e: Exception) {
                JarvisLlmClient.Result(
                    ok = false,
                    text = "",
                    error = e.message ?: "Cloud request failed"
                )
            }
            val command = if (commandResult.ok) {
                groq.parseCommandJson(commandResult.text)
            } else {
                null
            }

            val isDeviceAction = command != null &&
                command.action.isNotBlank() &&
                !command.action.equals("reply", ignoreCase = true) &&
                !command.action.equals("unknown", ignoreCase = true)

            if (isDeviceAction && command != null) {
                try { com.jarvis.assistant.ui.HudController.executing() } catch (_: Exception) {}
                executor.execute(command) to true
            } else {
                val error = commandResult.error.orEmpty()
                val text = when {
                    command?.message?.isNotBlank() == true -> command.message
                    BuildConfig.GROQ_API_KEY.isBlank() ->
                        "Cloud intelligence is not configured, sir. On-device commands still work."
                    error.contains("429", ignoreCase = true) || error.contains("rate", ignoreCase = true) ->
                        "I'm under heavy cloud load at the moment, sir. Please try again shortly."
                    commandResult.ok -> {
                        // The structured response was malformed or had no spoken answer.
                        // Recover with Groq chat only; there is deliberately no second provider.
                        val chat = try {
                            groq.chat(
                                speech,
                                history = emptyList(),
                                memoryContext = buildJarvisContext(speech)
                            )
                        } catch (_: Exception) {
                            null
                        }
                        if (chat != null && chat.ok && chat.text.isNotBlank()) {
                            chat.text
                        } else {
                            "I didn't find a matching on-device command, sir. Try phrasing it as " +
                                "\"call Pita ji\", \"open WhatsApp\", or \"set a timer for 5 minutes\"."
                        }
                    }
                    else ->
                        "I couldn't reach the cloud brain just now, sir. Please try again in a moment."
                }
                text to true
            }
        } else {
            "I'm currently offline and lack a local protocol for that request, sir." to false
        }

        offlineBrain.recordInteraction()
        return result
    }

    /**
     * Cloud parsers do better when Hindi is paired with a normalised English hint
     * ("whatsapp kholo" → "open whatsapp"), so send both when they differ.
     */
    private fun cloudCommandText(raw: String): String {
        val normalized = try {
            com.jarvis.assistant.util.SpeechNormalizer.normalize(raw)
        } catch (_: Exception) {
            raw
        }
        return if (normalized.isNotBlank() && !normalized.equals(raw, ignoreCase = true)) {
            "Original (Hindi/Hinglish or English): $raw\nNormalized device-command hint: $normalized"
        } else {
            raw
        }
    }

    /**
     * If the user mentioned a filename (e.g. "upi_osint.py padho" or "fix errors in main.py"),
     * finds it on shared storage, reads it, and hands it to the cloud LLM along with the
     * user's original phrasing. Returns null if no filename was mentioned so the normal
     * pipeline continues untouched.
     */
    private suspend fun fileCommandReplyIfAsked(speech: String): String? {
        val fileName = FileFinder.extractFileName(speech) ?: return null

        if (!FileFinder.hasStorageAccess()) {
            return "I need storage access to read files, sir. Please grant \"All files access\" " +
                "for Jarvis in Settings, then try again."
        }
        if (!networkStatus.isOnline()) {
            return "I found that you mean a file, sir, but reading it needs the cloud brain and I'm offline right now."
        }

        val file = withContext(Dispatchers.IO) { FileFinder.findFile(fileName) }
            ?: return "I couldn't find a file named \"$fileName\" on this device, sir."

        val content = withContext(Dispatchers.IO) { FileFinder.readTextCapped(file) }
            ?: return "I found \"$fileName\" but couldn't read it, sir — it may not be a text file."

        val combined = buildString {
            append("The user said: \"").append(speech).append("\"\n\n")
            append("Attached file \"").append(fileName).append("\" (path: ").append(file.absolutePath).append("):\n\n")
            append("```\n").append(content).append("\n```\n\n")
            append("Respond to their request about this file.")
        }

        val result = try {
            groq.chat(combined)
        } catch (e: Exception) {
            null
        }

        return if (result != null && result.ok && result.text.isNotBlank()) {
            result.text
        } else {
            "I found the file but couldn't process it right now, sir."
        }
    }

    /** Phase 5 — "Live weather aur location". Returns null if the speech isn't a weather question. */
    private suspend fun weatherReplyIfAsked(speech: String): String? {
        val lower = com.jarvis.assistant.util.SpeechNormalizer.normalize(speech)
        val isWeatherQuestion = listOf("weather", "temperature", "mausam", "kitni garmi", "kitni thand")
            .any { lower.contains(it) }
        if (!isWeatherQuestion) return null

        if (!networkStatus.isOnline()) return "I need an internet connection to check the weather."

        val location = locationHelper.getCurrentLocation()
            ?: return "I couldn't get your current location. Make sure location permission is granted."
        val weather = weatherClient.getWeather(location.lat, location.lon)
            ?: return "I couldn't reach the weather service just now."

        return "It's ${weather.tempCelsius}°C and ${weather.condition} in ${location.cityName}."
    }

    /**
     * Speaks incoming call/VoIP announcements (phone/WhatsApp) without opening command STT.
     * Mic is kept off; wake word is re-armed after speech.
     */
    /** True only while a phone call is actually still ringing (not answered, not ended). */
    private fun isStillRinging(): Boolean = try {
        (getSystemService(TELEPHONY_SERVICE) as? android.telephony.TelephonyManager)
            ?.callState == android.telephony.TelephonyManager.CALL_STATE_RINGING
    } catch (_: Exception) {
        true // can't check -> don't block the announcement over it
    }

    private fun announceIncomingCall(message: String, retriesLeft: Int = 6) {
        val now = System.currentTimeMillis()
        if (message == lastCallAnnounceMsg && now - lastCallAnnounceMs < 5000L) return
        if (now - lastCallAnnounceMs < 1500L) return

        // Saying "incoming call" once the user has already answered (or the call
        // ended/went to voicemail) is worse than staying silent — re-check live
        // state right before we commit to speaking, not just when the ring event
        // first fired.
        if (!isStillRinging()) {
            android.util.Log.i("JarvisService", "Call announce skipped (no longer ringing): $message")
            return
        }

        // Do not interrupt an active command capture — but retry shortly instead
        // of dropping it forever, so a brief listen-cycle doesn't eat the whole
        // announcement.
        if (listenCycleRunning) {
            if (retriesLeft <= 0) {
                android.util.Log.i("JarvisService", "Call announce dropped (busy too long): $message")
                return
            }
            android.util.Log.i("JarvisService", "Call announce deferred (listening), retry in 900ms: $message")
            mainHandler.postDelayed({ announceIncomingCall(message, retriesLeft - 1) }, 900L)
            return
        }

        lastCallAnnounceMs = now
        lastCallAnnounceMsg = message

        try { updateNotification(message) } catch (_: Exception) {}
        try { com.jarvis.assistant.util.CallHistoryStore(this).record(message) } catch (_: Exception) {}
        cancelPendingWakeResume()
        forceReleaseCommandMic()
        try { com.jarvis.assistant.ui.HudController.speaking() } catch (_: Exception) {}
        listener?.onStateChanged(BrainState.SPEAKING)
        listener?.onResponse(message, false)
        try {
            // Re-validated again right at speak time: covers the case where the
            // TTS engine itself was still cold-initializing and queued this
            // message internally (see TextToSpeechHelper's `pending` path) — by
            // the time it's actually ready to play, the call may have been
            // answered already.
            tts.speak(message) { isStillRinging() }
        } catch (_: Exception) {}
        listener?.onStateChanged(BrainState.IDLE)
        resumeWakeSoon(900L)
    }

    private fun updateNotification(text: String) {
        try {
            val nm = getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            nm.notify(NOTIF_ID, buildNotification(text))
        } catch (e: Exception) {
            android.util.Log.w("JarvisService", "updateNotification: ${e.message}")
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Jarvis Assistant", NotificationManager.IMPORTANCE_DEFAULT
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    /** Phase 5 — "Daily activity summary", scheduled once for ~8 PM every day. */
    private fun scheduleDailySummary() {
        val alarmManager = getSystemService(ALARM_SERVICE) as AlarmManager
        val receiverIntent = Intent(this, DailySummaryReceiver::class.java).apply {
            action = DailySummaryReceiver.ACTION_DAILY_SUMMARY
        }
        val pendingIntent = PendingIntent.getBroadcast(
            this, 0, receiverIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val triggerTime = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 20)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            if (before(Calendar.getInstance())) add(Calendar.DAY_OF_YEAR, 1)
        }

        try {
            alarmManager.setInexactRepeating(
                AlarmManager.RTC,
                triggerTime.timeInMillis,
                AlarmManager.INTERVAL_DAY,
                pendingIntent
            )
        } catch (e: SecurityException) {
            // SCHEDULE_EXACT_ALARM not granted on some OEMs — daily summary just won't fire;
            // "my routine" by voice still works on demand regardless.
        }
    }

    private fun buildNotification(text: String): android.app.Notification {
        val listenIntent = Intent(this, com.jarvis.assistant.widget.JarvisWidgetActionReceiver::class.java).apply {
            action = com.jarvis.assistant.widget.JarvisWidgetActionReceiver.ACTION_START_LISTENING
        }
        val listenPendingIntent = PendingIntent.getBroadcast(
            this, 0, listenIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openApp = Intent(this, com.jarvis.assistant.MainActivity::class.java)
        val openPi = PendingIntent.getActivity(
            this, 2, openApp, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("J.A.R.V.I.S")
            .setContentText(text.ifBlank { "Standing by · tap Listen" })
            .setSmallIcon(R.drawable.ic_mic)
            .setColor(0xFF38D6FF.toInt())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openPi)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(text.ifBlank { "Standing by. Use Listen for voice commands without unlocking." })
            )
            .addAction(R.drawable.ic_mic, "Listen", listenPendingIntent)
            .build()
    }

    inner class LocalBinder : Binder() {
        fun getService(): AssistantForegroundService = this@AssistantForegroundService
    }
    private val binder = LocalBinder()
    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        try { screenReceiver?.let { unregisterReceiver(it) } } catch (_: Exception) {}
        screenReceiver = null
        try { com.jarvis.assistant.ui.SiriWakeOverlay.hide() } catch (_: Exception) {}
        try { openWake?.stop() } catch (_: Exception) {}
        try { callAnnouncer?.stop() } catch (_: Exception) {}
        try { com.jarvis.assistant.notifications.CallAnnouncementBridge.removeListener(callAnnouncementListener) } catch (_: Exception) {}
        mainHandler.removeCallbacksAndMessages(null)
        proactive?.stop()
        proactive = null
        if (::porcupine.isInitialized) porcupine.stop()
        stt.stopContinuous()
        stt.destroy()
        tts.shutdown()
        if (pcBridge.isRunning) pcBridge.stop()
        super.onDestroy()
    }
}

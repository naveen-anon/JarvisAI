package com.jarvis.assistant

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.jarvis.assistant.brain.BrainState
import com.jarvis.assistant.security.UnlockHelper
import com.jarvis.assistant.service.AssistantForegroundService
import com.jarvis.assistant.ui.HudState
import com.jarvis.assistant.ui.compose.JarvisHudActions
import com.jarvis.assistant.ui.compose.JarvisHudScreen
import com.jarvis.assistant.ui.compose.JarvisHudUiState
import com.jarvis.assistant.util.LocationHelper
import com.jarvis.assistant.util.NetworkStatusManager
import com.jarvis.assistant.util.PerformanceMonitor
import com.jarvis.assistant.util.SystemStatusManager
import com.jarvis.assistant.util.WeatherClient


class MainActivity : AppCompatActivity(),
    AssistantForegroundService.AssistantListener,
    com.jarvis.assistant.ui.HudController.Listener {

    private var service: AssistantForegroundService? = null
    private var bound = false
    private var pendingListen = false

    private lateinit var systemStatus: SystemStatusManager
    private lateinit var locationHelper: LocationHelper
    private lateinit var weatherClient: WeatherClient
    private lateinit var networkStatus: NetworkStatusManager
    private lateinit var perfMonitor: PerformanceMonitor
    private lateinit var settings: com.jarvis.assistant.util.SettingsManager

    private val perfHandler = Handler(Looper.getMainLooper())
    private val feedbackHandler = Handler(Looper.getMainLooper())
    private var feedbackCheckPosted = false

    private val activityScope = CoroutineScope(Dispatchers.Main)

    private var uiState by mutableStateOf(JarvisHudUiState())

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val micGranted = result[Manifest.permission.RECORD_AUDIO] == true ||
            androidx.core.content.ContextCompat.checkSelfPermission(
                this, Manifest.permission.RECORD_AUDIO
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            startAssistantService()
        } else {
            Toast.makeText(
                this,
                "Microphone permission chahiye — bina iske wake word kaam nahi karega.",
                Toast.LENGTH_LONG
            ).show()
        }
        val phoneDenied = listOf(
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.SEND_SMS
        ).any { result[it] == false }
        if (phoneDenied) {
            Toast.makeText(
                this,
                "Phone/Contacts/SMS permission denied — call & message commands won't work. Enable them in Settings → Phone permissions.",
                Toast.LENGTH_LONG
            ).show()
        }
        fetchLocationAndWeather()
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as AssistantForegroundService.LocalBinder).getService()
            service?.listener = this@MainActivity
            if (pendingListen) {
                pendingListen = false
                service?.startListeningCycle()
            }
            bound = true
        }
        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            bound = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showLastCrashIfAny()

        settings = com.jarvis.assistant.util.SettingsManager(this)
        settings.getFirstLaunchTime()

        setContent {
            JarvisHudScreen(
                ui = uiState,
                actions = JarvisHudActions(
                    onTalk = { ensureListening() },
                    onReactorTap = { ensureListening() },
                    onChat = {
                        startActivity(Intent(this, com.jarvis.assistant.chat.ChatActivity::class.java))
                    },
                    onSettings = {
                        startActivity(Intent(this, com.jarvis.assistant.settings.SettingsActivity::class.java))
                    },
                    onBriefing = {
                        startActivity(Intent(this, com.jarvis.assistant.ui.briefing.BriefingActivity::class.java))
                    },
                    onSystem = {
                        startActivity(Intent(this, com.jarvis.assistant.ui.SystemCoreActivity::class.java))
                    },
                    onVision = {
                        try {
                            startActivity(Intent(this, com.jarvis.assistant.vision.VisionActivity::class.java))
                        } catch (_: Exception) {
                            startActivity(Intent(android.provider.MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                        }
                    },
                    onSecurity = {
                        try {
                            startActivity(Intent(this, com.jarvis.assistant.ui.security.SecurityReportActivity::class.java))
                        } catch (_: Exception) {
                            try {
                                startActivity(Intent(this, com.jarvis.assistant.settings.SettingsActivity::class.java))
                            } catch (_: Exception) {}
                        }
                    },
                    onStats = {
                        try {
                            startActivity(Intent(this, com.jarvis.assistant.settings.StatsActivity::class.java))
                        } catch (_: Exception) {
                            try {
                                startActivity(Intent(this, com.jarvis.assistant.settings.SettingsActivity::class.java))
                            } catch (_: Exception) {}
                        }
                    },
                    onClock = {
                        try {
                            startActivity(
                                Intent(this, com.jarvis.assistant.ui.clock.ClockActivity::class.java)
                                    .putExtra(com.jarvis.assistant.ui.clock.ClockActivity.EXTRA_MODE, "alarm")
                            )
                        } catch (e: Exception) {
                            android.widget.Toast.makeText(
                                this, "Clock error: ${e.message}", android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    onPassword = {
                        startActivity(Intent(this, com.jarvis.assistant.ui.password.PasswordManagerActivity::class.java))
                    },
                    onNavHome = { },
                    onNavChat = {
                        startActivity(Intent(this, com.jarvis.assistant.chat.ChatActivity::class.java))
                    },
                    onNavMic = { ensureListening() },
                    onNavVision = {
                        try {
                            startActivity(Intent(this, com.jarvis.assistant.vision.VisionActivity::class.java))
                        } catch (_: Exception) {}
                    },
                    onNavMore = {
                        startActivity(Intent(this, com.jarvis.assistant.ui.SystemCoreActivity::class.java))
                    }
                )
            )
        }

        systemStatus = SystemStatusManager(
            context = this,
            onClockUpdate = { time -> uiState = uiState.copy(clock = time) },
            onBatteryUpdate = { pct -> uiState = uiState.copy(battery = "BATT: $pct%") }
        )
        systemStatus.start()

        networkStatus = NetworkStatusManager(this)
        perfMonitor = PerformanceMonitor(this)
        startPerfLoop()

        locationHelper = LocationHelper(this)
        weatherClient = WeatherClient(apiKey = BuildConfig.OPENWEATHER_API_KEY)

        val startupPermissions = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            // Needed for voice calling / messaging commands. Without these, a call
            // command silently falls through to the cloud (and used to show an API error).
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_SMS,
            Manifest.permission.READ_PHONE_STATE
        )
        // Android 13+: without this the foreground-service notification is hidden.
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            startupPermissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissionLauncher.launch(startupPermissions.toTypedArray())

        scheduleFeedbackPromptCheck()
        handleUnlockIntentIfPresent(intent)
        maybePromptLaunchPermissions()
    }

    /**
     * Android 10+ can silently block app launches made by a background service. The
     * "Display over other apps" grant (or the accessibility service) lifts that limit,
     * so nudge for it once in a while — otherwise "open YouTube" answers but nothing
     * appears after the app is closed.
     */
    private fun maybePromptLaunchPermissions() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M) return
        val now = System.currentTimeMillis()
        val promptEvery = 2L * 24 * 60 * 60 * 1000
        if (now - settings.getLaunchPermissionPromptAt() < promptEvery) return
        val overlayOk = android.provider.Settings.canDrawOverlays(this)
        if (overlayOk || accessibilityServiceEnabled()) return
        perfHandler.postDelayed({
            if (isFinishing || isDestroyed) return@postDelayed
            AlertDialog.Builder(this)
                .setTitle("Let JARVIS open apps for you")
                .setMessage(
                    "Android can block app launches while JARVIS is in the background, " +
                        "so \"open YouTube\" may answer without anything opening.\n\n" +
                        "Allow \"Display over other apps\" (or enable the JARVIS " +
                        "accessibility service in Settings) to fix this."
                )
                .setPositiveButton("Open settings") { _, _ ->
                    settings.setLaunchPermissionPromptAt(System.currentTimeMillis())
                    try {
                        startActivity(
                            Intent(
                                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                android.net.Uri.parse("package:$packageName")
                            )
                        )
                    } catch (_: Exception) {
                        Toast.makeText(
                            this,
                            "Allow \"Display over other apps\" for Jarvis in system settings.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
                .setNegativeButton("Later") { _, _ ->
                    settings.setLaunchPermissionPromptAt(System.currentTimeMillis())
                }
                .setCancelable(true)
                .show()
        }, 2500L)
    }

    private fun accessibilityServiceEnabled(): Boolean = try {
        val am = getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        am.getEnabledAccessibilityServiceList(
            android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK
        ).any { it.resolveInfo?.serviceInfo?.packageName == packageName }
    } catch (_: Exception) {
        false
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleUnlockIntentIfPresent(intent)
    }

    private fun handleUnlockIntentIfPresent(intent: Intent) {
        if (!intent.getBooleanExtra(UnlockHelper.EXTRA_TRIGGER_UNLOCK, false)) return
        intent.removeExtra(UnlockHelper.EXTRA_TRIGGER_UNLOCK)
        UnlockHelper(this).requestUnlock { statusMessage ->
            uiState = uiState.copy(response = statusMessage)
        }
    }

    private fun startPerfLoop() {
        val runnable = object : Runnable {
            override fun run() {
                uiState = uiState.copy(
                    network = networkStatus.getSignalLabel(),
                    ram = "RAM: ${perfMonitor.getRamUsagePercent()}%"
                )
                perfHandler.postDelayed(this, 3000)
            }
        }
        perfHandler.post(runnable)
    }

    private fun fetchLocationAndWeather() {
        activityScope.launch {
            val loc = locationHelper.getCurrentLocation()
            if (loc != null) {
                uiState = uiState.copy(location = loc.cityName.uppercase())
                val weather = weatherClient.getWeather(loc.lat, loc.lon)
                if (weather != null) {
                    uiState = uiState.copy(
                        weather = "${weather.tempCelsius}°C ${weather.condition.uppercase()}"
                    )
                } else {
                    uiState = uiState.copy(weather = "—")
                }
            } else {
                uiState = uiState.copy(location = "—")
            }
        }
    }

    private fun startAssistantService() {
        val intent = Intent(this, AssistantForegroundService::class.java)
        startForegroundService(intent)
        bindService(intent, connection, Context.BIND_AUTO_CREATE)
    }

    override fun onStateChanged(state: BrainState) {
        val hud = when (state) {
            BrainState.IDLE -> HudState.IDLE
            BrainState.LISTENING -> HudState.LISTENING
            BrainState.THINKING -> HudState.THINKING
            BrainState.EXECUTING -> HudState.THINKING
            BrainState.SPEAKING -> HudState.SPEAKING
            BrainState.ERROR -> HudState.IDLE
        }
        val label = when (state) {
            BrainState.IDLE -> "STANDING BY"
            BrainState.LISTENING -> "LISTENING..."
            BrainState.THINKING -> "PROCESSING..."
            BrainState.EXECUTING -> "EXECUTING..."
            BrainState.SPEAKING -> "RESPONDING..."
            BrainState.ERROR -> "DIDN'T CATCH THAT"
        }
        uiState = uiState.copy(
            hudState = hud,
            stateLabel = label,
            waveformActive = state == BrainState.LISTENING
        )
    }

    override fun onTranscript(text: String) { }

    override fun onResponse(text: String, fromCloud: Boolean) {
        val prefix = if (fromCloud) "" else "[OFFLINE] "
        uiState = uiState.copy(response = prefix + text)
    }

    override fun onHudState(state: HudState) {
        runOnUiThread {
            uiState = uiState.copy(
                hudState = state,
                stateLabel = com.jarvis.assistant.ui.HudController.labelOf(state)
            )
        }
    }

    override fun onResume() {
        com.jarvis.assistant.ui.SiriWakeOverlay.setAppVisible(true)
        com.jarvis.assistant.ui.HudController.addListener(this)
        super.onResume()
        if (::settings.isInitialized) scheduleFeedbackPromptCheck()
    }

    override fun onPause() {
        com.jarvis.assistant.ui.SiriWakeOverlay.setAppVisible(false)
        com.jarvis.assistant.ui.HudController.removeListener(this)
        super.onPause()
    }

    override fun onDestroy() {
        com.jarvis.assistant.ui.HudController.removeListener(this)
        if (::systemStatus.isInitialized) systemStatus.stop()
        perfHandler.removeCallbacksAndMessages(null)
        feedbackHandler.removeCallbacksAndMessages(null)
        if (bound) {
            service?.listener = null
            unbindService(connection)
        }
        super.onDestroy()
    }

    private fun showLastCrashIfAny() {
        try {
            val prefs = getSharedPreferences("jarvis_crash", MODE_PRIVATE)
            val last = prefs.getString("last_crash", null) ?: return
            prefs.edit().remove("last_crash").apply()
            Toast.makeText(this, "Last crash:\n${last.take(200)}", Toast.LENGTH_LONG).show()
        } catch (_: Exception) {}
    }

    private fun scheduleFeedbackPromptCheck() {
        if (!::settings.isInitialized) return
        val delayMs = 3L * 24 * 60 * 60 * 1000
        val elapsed = System.currentTimeMillis() - settings.getFirstLaunchTime()
        val remaining = delayMs - elapsed
        if (remaining <= 0) {
            showFeedbackPrompt()
        } else if (!feedbackCheckPosted) {
            feedbackCheckPosted = true
            feedbackHandler.postDelayed({
                feedbackCheckPosted = false
                if (!isFinishing) showFeedbackPrompt()
            }, remaining)
        }
    }

    private fun showFeedbackPrompt() {
        if (isFinishing || settings.hasGivenFeedback()) return
        AlertDialog.Builder(this)
            .setTitle("Enjoying Jarvis so far?")
            .setMessage("We'd love a quick bit of feedback — takes less than a minute and goes straight to the developer.")
            .setPositiveButton("Give Feedback") { _, _ ->
                startActivity(Intent(this, com.jarvis.assistant.settings.FeedbackActivity::class.java))
            }
            .setNegativeButton("Maybe Later", null)
            .setCancelable(true)
            .show()
    }

    private fun ensureListening() {
        try {
            val i = Intent(this, AssistantForegroundService::class.java)
            startForegroundService(i)
        } catch (_: Exception) {
            try {
                startService(Intent(this, AssistantForegroundService::class.java))
            } catch (_: Exception) {}
        }
        val s = service
        if (s != null) {
            s.startListeningCycle()
        } else {
            // Not bound yet — bind then listen on connect
            pendingListen = true
            try {
                bindService(
                    Intent(this, AssistantForegroundService::class.java),
                    connection,
                    BIND_AUTO_CREATE
                )
            } catch (_: Exception) {}
        }
    }

}

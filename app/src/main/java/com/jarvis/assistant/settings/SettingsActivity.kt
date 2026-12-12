package com.jarvis.assistant.settings

import com.jarvis.assistant.security.AppLockManager

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.jarvis.assistant.R
import com.jarvis.assistant.util.PersistentMemory
import com.jarvis.assistant.util.SettingsManager
import com.jarvis.assistant.voice.TextToSpeechHelper
import com.jarvis.assistant.voice.VoiceAuthManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : AppCompatActivity() {

    private lateinit var settings: SettingsManager
    private lateinit var memory: PersistentMemory
    private lateinit var tts: TextToSpeechHelper
    private lateinit var voiceAuth: VoiceAuthManager
    private lateinit var voiceTypeLabel: TextView
    private lateinit var noteText: TextView
    private lateinit var voiceAuthStatus: TextView
    private var overlayButton: Button? = null
    private var overlayNote: TextView? = null
    private var wakeStatusView: TextView? = null
    private var batteryButton: Button? = null
    private val voiceChipRefs = mutableMapOf<String, LinearLayout>()
    private val scope = CoroutineScope(Dispatchers.Main)

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) runEnrollment() else toast("Microphone permission is needed to enroll your voice.") }

    private var phonePermissionsText: TextView? = null
    private val phonePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        phonePermissionsText?.text = phonePermissionSummary()
        toast("Phone permissions updated.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = SettingsManager(this)
        memory = PersistentMemory(this)
        tts = TextToSpeechHelper(this)
        voiceAuth = VoiceAuthManager(this)
        setContentView(FrameLayout(this).apply {
            setBackgroundResource(R.drawable.glass_screen_bg)
            addView(buildUi())
        })
    }

    private val cyan = Color.parseColor("#38D6FF")
    private val cyanDim = Color.parseColor("#7C5CFF")
    private val hudText = Color.parseColor("#F2FBFF")
    private val hudTextDim = Color.parseColor("#A9BCC6")
    private val bg = Color.parseColor("#05060B")

    /** Density-independent px for the few places that size views directly. */
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun hudButton(label: String, filled: Boolean = false, iconRes: Int? = null, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 15f
        setTextColor(if (filled) Color.WHITE else cyan)
        background = ContextCompat.getDrawable(
            this@SettingsActivity,
            if (filled) R.drawable.glass_button_filled else R.drawable.glass_button_bg
        )
        if (iconRes != null) {
            setCompoundDrawablesWithIntrinsicBounds(iconRes, 0, 0, 0)
            compoundDrawablePadding = 20
        }
        setPadding(32, 28, 32, 28)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = 16
        layoutParams = lp
        setOnClickListener { onClick() }
    }

    private fun linkRow(iconRes: Int, title: String, subtitle: String, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        isFocusable = true
        background = ContextCompat.getDrawable(this@SettingsActivity, R.drawable.glass_button_bg)
        setPadding(28, 24, 28, 24)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = 14
        layoutParams = lp
        addView(ImageView(this@SettingsActivity).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val size = 88
            layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = 24 }
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setStroke(2, cyanDim)
                setColor(Color.parseColor("#14FFFFFF"))
            }
            setPadding(20, 20, 20, 20)
        })

        addView(LinearLayout(this@SettingsActivity).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            addView(TextView(this@SettingsActivity).apply {
                text = title
                setTextColor(cyan)
                textSize = 15f
                typeface = Typeface.DEFAULT
            })
            addView(TextView(this@SettingsActivity).apply {
                text = subtitle
                setTextColor(hudTextDim)
                textSize = 12f
            })
        })

        addView(TextView(this@SettingsActivity).apply {
            text = "\u203A"
            setTextColor(cyanDim)
            textSize = 22f
        })

        setOnClickListener { onClick() }
    }

    private fun sectionCard(builder: LinearLayout.() -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = ContextCompat.getDrawable(this@SettingsActivity, R.drawable.glass_card_bg)
        setPadding(36, 32, 36, 32)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = 32
        layoutParams = lp
        builder()
    }

    private fun sectionTitle(text: String, iconRes: Int = 0) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(TextView(this@SettingsActivity).apply {
            layoutParams = LinearLayout.LayoutParams(6, 36)
            background = ContextCompat.getDrawable(this@SettingsActivity, R.drawable.hud_accent_bar)
        })
        if (iconRes != 0) {
            addView(ImageView(this@SettingsActivity).apply {
                setImageResource(iconRes)
                layoutParams = LinearLayout.LayoutParams(32, 32).apply { marginStart = 12; marginEnd = 4 }
            })
        }
        addView(TextView(this@SettingsActivity).apply {
            this.text = "  ${text.uppercase()}"
            setTextColor(cyan)
            textSize = 14f
            typeface = Typeface.DEFAULT
            letterSpacing = 0.05f
        })
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = 16
        layoutParams = lp
    }

    private fun bodyText(text: String) = TextView(this).apply {
        this.text = text
        setTextColor(hudText)
        textSize = 13f
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.bottomMargin = 12
        layoutParams = lp
    }

    private fun hudEditText(initial: String) = EditText(this).apply {
        setText(initial)
        setTextColor(Color.WHITE)
        setHintTextColor(hudTextDim)
        background = ContextCompat.getDrawable(this@SettingsActivity, R.drawable.glass_button_bg)
        setPadding(28, 20, 28, 20)
    }

    // Voice type selector card — icon + label, highlighted border when selected
    private fun voiceTypeChip(type: String, iconRes: Int, selected: Boolean, onClick: () -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        isClickable = true
        isFocusable = true
        setPadding(16, 32, 16, 32)
        background = GradientDrawable().apply {
            cornerRadius = 28f
            setColor(if (selected) Color.parseColor("#2E38D6FF") else Color.TRANSPARENT)
            setStroke(3, if (selected) cyan else Color.parseColor("#33FFFFFF"))
        }
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        lp.marginEnd = 12
        layoutParams = lp

        addView(ImageView(this@SettingsActivity).apply {
            setImageResource(iconRes)
            layoutParams = LinearLayout.LayoutParams(48, 48)
        })
        addView(TextView(this@SettingsActivity).apply {
            text = type.uppercase()
            setTextColor(if (selected) cyan else hudTextDim)
            textSize = 12f
            typeface = Typeface.DEFAULT
            gravity = Gravity.CENTER
            val tlp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            tlp.topMargin = 8
            layoutParams = tlp
        })

        setOnClickListener { onClick() }
    }

    private fun buildUi(): ScrollView {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 56, 40, 80)
        }

        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@SettingsActivity).apply {
                text = "‹"
                contentDescription = "Back"
                setTextColor(Color.parseColor("#E6FFFFFF"))
                textSize = 24f
                gravity = Gravity.CENTER
                background = ContextCompat.getDrawable(this@SettingsActivity, R.drawable.bg_back_circle)
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
                isClickable = true
                setOnClickListener { finish() }
            })
            addView(LinearLayout(this@SettingsActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = 36 }
                addView(TextView(this@SettingsActivity).apply {
                    text = "Settings"
                    setTextColor(Color.parseColor("#F2FBFF"))
                    textSize = 21f
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@SettingsActivity).apply {
                    text = "J.A.R.V.I.S · preferences"
                    setTextColor(Color.parseColor("#99FFFFFF"))
                    textSize = 11.5f
                    setPadding(0, 8, 0, 0)
                })
            })
        })

        // Usage stats + feedback as icon link-rows
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = 28
            layoutParams = lp
            addView(linkRow(R.drawable.ic_stats, "USAGE STATS", "View system usage and activity") {
                startActivity(Intent(this@SettingsActivity, StatsActivity::class.java))
            })
            addView(linkRow(R.drawable.ic_feedback, "SEND FEEDBACK", "Help improve J.A.R.V.I.S") {
                startActivity(Intent(this@SettingsActivity, FeedbackActivity::class.java))
            })
            addView(linkRow(R.drawable.ic_feedback, "APP ICON", "Pick any of 21 launcher icons") {
                startActivity(Intent(this@SettingsActivity, IconPickerActivity::class.java))
            })
        })

        // Voice Type selector removed — only male/JARVIS voice is used
        settings.setVoiceType("male")

        root.addView(sectionCard {
            addView(sectionTitle("Wake Word", R.drawable.ic_mic))
            addView(bodyText(
                "With wake word ON, Jarvis keeps a low-power on-device listener armed so " +
                "\"Hey Jarvis\" works in the background. The full command mic opens only " +
                "after the wake word and closes as soon as the reply finishes. With it OFF, " +
                "the background mic is not used — tap the reactor, widget, or notification " +
                "to talk."
            ))
            lateinit var wakeToggle: Button
            fun label() = "WAKE WORD: " + if (settings.getWakeWordEnabled()) "ON" else "OFF"
            wakeToggle = hudButton(label(), filled = settings.getWakeWordEnabled()) {
                val now = !settings.getWakeWordEnabled()
                settings.setWakeWordEnabled(now)
                settings.setBackgroundListen(now)
                wakeToggle.text = label()
                toast(
                    when {
                        !now -> "Background mic off. Tap to talk."
                        overlayGranted() -> "Say \"Hey Jarvis\" to wake me."
                        else -> "Wake word on. Enable Siri Wake Overlay below for the floating orb."
                    }
                )
                try {
                    val i = Intent(this@SettingsActivity, com.jarvis.assistant.service.AssistantForegroundService::class.java)
                    startForegroundService(i)
                } catch (_: Exception) {}
            }
            addView(wakeToggle)

            lateinit var sttFallbackBtn: Button
            fun sttLabel() = "STT WAKE FALLBACK: " + if (settings.getSttContinuousWake()) "ON" else "OFF"
            sttFallbackBtn = hudButton(sttLabel()) {
                settings.setSttContinuousWake(!settings.getSttContinuousWake())
                sttFallbackBtn.text = sttLabel()
                toast(
                    if (settings.getSttContinuousWake())
                        "Google STT fallback enabled — used only if the offline wake engine can't start."
                    else
                        "Google STT fallback disabled."
                )
                restartWake()
            }
            addView(sttFallbackBtn)

            val statusView = bodyText("Status: " + settings.getWakeStatus())
            wakeStatusView = statusView
            addView(statusView)

            lateinit var sensBtn: Button
            sensBtn = hudButton(sensitivityLabel()) {
                val t = settings.getWakeThreshold()
                // HIGH (0.20) -> MEDIUM (0.30) -> LOW (0.45) -> HIGH ...
                val next = when {
                    t <= 0.22f -> 0.30f
                    t <= 0.35f -> 0.45f
                    else -> 0.20f
                }
                settings.setWakeThreshold(next)
                sensBtn.text = sensitivityLabel()
                toast("Sensitivity updated. Say \"Hey Jarvis\" to test.")
                restartWake()
            }
            addView(sensBtn)

            addView(hudButton("CALIBRATE WAKE WORD (noise vs your voice)") {
                startActivity(Intent(this@SettingsActivity, WakeCalibrationActivity::class.java))
            })

            lateinit var screenOnlyBtn: Button
            screenOnlyBtn = hudButton(screenOnlyLabel()) {
                settings.setWakeScreenOnly(!settings.getWakeScreenOnly())
                screenOnlyBtn.text = screenOnlyLabel()
                toast(
                    if (settings.getWakeScreenOnly()) "Mic will be released while the screen is off."
                    else "Wake word keeps listening with the screen off."
                )
                restartWake()
            }
            addView(screenOnlyBtn)

            addView(hudButton("RESTART WAKE WORD") {
                toast("Restarting wake word…")
                restartWake()
            })

            val batBtn = hudButton(batteryLabel()) {
                if (batteryUnrestricted()) {
                    toast("Battery is already unrestricted for Jarvis.")
                } else {
                    try {
                        startActivity(
                            Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                android.net.Uri.parse("package:$packageName")
                            )
                        )
                    } catch (_: Exception) {
                        try {
                            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        } catch (_: Exception) {
                            toast("Set Jarvis to \"Unrestricted\" in system battery settings.")
                        }
                    }
                }
            }
            batteryButton = batBtn
            addView(batBtn)

            val overlayBtn = hudButton(
                if (overlayGranted()) "SIRI WAKE OVERLAY: ON" else "ENABLE SIRI WAKE OVERLAY"
            ) {
                if (overlayGranted()) {
                    toast("Siri-style wake animation is ready.")
                } else {
                    try {
                        startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                android.net.Uri.parse("package:$packageName")
                            )
                        )
                    } catch (_: Exception) {
                        toast("Allow \"Display over other apps\" for Jarvis in system settings.")
                    }
                }
            }
            overlayButton = overlayBtn
            addView(overlayBtn)
            val overlayHelp = bodyText(overlayNoteText())
            overlayNote = overlayHelp
            addView(overlayHelp)
            addView(bodyText("Note: Android shows a mic indicator while the wake word listener is armed."))
        })

        root.addView(sectionCard {
            addView(sectionTitle("Voice & Language"))
            addView(bodyText(
                "Speech recognition uses the selected language. AUTO works best for " +
                "Hindi-English mix (\"WhatsApp kholo\", \"call Pita ji\"). If a command " +
                "isn't recognised, Jarvis automatically retries in the other language."
            ))
            lateinit var languageBtn: Button
            languageBtn = hudButton(languageLabel()) {
                languageBtn.text = cycleLanguage()
                toast("Speech language updated. The next command uses it.")
            }
            addView(languageBtn)

            addView(hudButton("PHONE PERMISSIONS (CALL / CONTACTS / SMS)") {
                requestPhonePermissions()
            })
            val permView = bodyText(phonePermissionSummary())
            phonePermissionsText = permView
            addView(permView)

            addView(hudButton("ACCESSIBILITY SERVICE (RELIABLE APP LAUNCH)") {
                try {
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                } catch (_: Exception) {
                    toast("Open system Settings → Accessibility → Jarvis.")
                }
            })
            addView(bodyText(
                "Turn on Jarvis under Accessibility. Android otherwise blocks background " +
                "app launches, which made Jarvis say \"Opening…\" without opening anything. " +
                "It also powers Recents clearing and WhatsApp auto-send."
            ))
        })

        root.addView(sectionCard {
            addView(sectionTitle("Voice Speed"))
            val speedLabel = bodyText("${settings.getVoiceSpeed()}x")
            addView(speedLabel)
            addView(SeekBar(this@SettingsActivity).apply {
                max = 20
                progress = ((settings.getVoiceSpeed() - 0.3f) * 10).toInt().coerceIn(0, 20)
                progressTintList = android.content.res.ColorStateList.valueOf(cyan)
                thumbTintList = android.content.res.ColorStateList.valueOf(cyan)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, value: Int, fromUser: Boolean) {
                        val speed = 0.3f + value / 10f
                        settings.setVoiceSpeed(speed)
                        speedLabel.text = "${"%.1f".format(speed)}x"
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) { tts.speak("Voice speed test.") }
                })
            })
        })

        root.addView(sectionCard {
            addView(sectionTitle("Your Name"))
            val nameInput = hudEditText(settings.getUserName())
            addView(nameInput)
            addView(hudButton("SAVE NAME") {
                val name = nameInput.text.toString().trim()
                if (name.isNotBlank()) { settings.setUserName(name); toast("Saved.") }
            })
        })

        root.addView(sectionCard {
            addView(sectionTitle("Remembered Note"))
            noteText = bodyText(memory.recall("last_note") ?: "(nothing remembered yet)")
            addView(noteText)
            addView(hudButton("CLEAR NOTE") {
                memory.forget("last_note")
                noteText.text = "(nothing remembered yet)"
            })
        })

        root.addView(sectionCard {
            addView(sectionTitle("Voice Authentication", R.drawable.ic_mic))
            addView(bodyText(
                "Approximate on-device voice matching — not a bank-grade biometric, but good " +
                "enough to reject an obviously different voice. Checked once per app session, " +
                "not on every command."
            ))
            voiceAuthStatus = bodyText(voiceAuthStatusText())
            addView(voiceAuthStatus)

            addView(hudButton("ENROLL MY VOICE", filled = true, iconRes = R.drawable.ic_mic) {
                if (ContextCompat.checkSelfPermission(this@SettingsActivity, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED
                ) {
                    runEnrollment()
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            })

            lateinit var voiceAuthToggle: Button
            voiceAuthToggle = hudButton(
                if (voiceAuth.isEnabled()) "DISABLE VOICE LOCK" else "ENABLE VOICE LOCK"
            ) {
                if (!voiceAuth.isEnrolled()) {
                    toast("Enroll your voice first.")
                } else {
                    val nowEnabled = !voiceAuth.isEnabled()
                    voiceAuth.setEnabled(nowEnabled)
                    voiceAuthStatus.text = voiceAuthStatusText()
                }
            }
            addView(voiceAuthToggle)

            addView(hudButton("RESET VOICE ENROLLMENT") {
                voiceAuth.resetEnrollment()
                voiceAuthStatus.text = voiceAuthStatusText()
                voiceAuthToggle.text = "ENABLE VOICE LOCK"
                toast("Voice enrollment cleared.")
            })
        })

        root.addView(sectionCard {
            
            addView(sectionTitle("Jarvis App Lock", R.drawable.ic_lock))
            addView(bodyText(
                "PIN protects apps you lock by voice (\"lock WhatsApp\"). " +
                "Stored as a hash only — not your phone lock screen PIN."
            ))
            val pinStatus = bodyText(
                if (AppLockManager(this@SettingsActivity).hasPin()) "PIN is set."
                else "No PIN set yet — lock commands need a PIN first."
            )
            addView(pinStatus)
            addView(hudButton("SET PASSWORD") {
                showGlassInputDialog(
                    title = "Jarvis App Password",
                    message = "Min 4 characters. Stored as hash only.",
                    hint = "Password",
                    password = true,
                    positive = "Save"
                ) { s ->
                    if (s.length >= 4) {
                        AppLockManager(this@SettingsActivity).setCredential(
                            AppLockManager.LockType.PASSWORD, s
                        )
                        toast("Password saved.")
                    } else toast("Min 4 characters.")
                }
            })
            addView(hudButton("SET PATTERN PATH") {
                showGlassInputDialog(
                    title = "Pattern (dots 0-8)",
                    message = "3x3 grid: 0 1 2 / 3 4 5 / 6 7 8. Example: 0-3-6-7-8",
                    hint = "0-1-2-5-8",
                    password = true,
                    positive = "Save"
                ) { s ->
                    val v = s.trim()
                    if (v.length >= 5 && v.contains("-")) {
                        AppLockManager(this@SettingsActivity).setCredential(
                            AppLockManager.LockType.PATTERN, v
                        )
                        toast("Pattern saved.")
                    } else toast("Use form like 0-1-2-5-8")
                }
            })
            addView(hudButton("SET / CHANGE APP PIN") {
                showJarvisPinDialog(pinStatus)
            })
            addView(hudButton("CLEAR APP PIN") {
                val prefs = getSharedPreferences("jarvis_app_lock", MODE_PRIVATE)
                prefs.edit().remove("pin_hash").apply()
                pinStatus.text = "No PIN set yet — lock commands need a PIN first."
                toast("App PIN cleared.")
            })

            addView(sectionTitle("Lock Screen", R.drawable.ic_lock))
            addView(bodyText(
                "Android no longer allows regular apps to set or change your device's lock " +
                "screen PIN/pattern directly (a security restriction since Android 8) — only " +
                "this shortcut into system settings is possible. For an in-app lock instead, " +
                "use \"lock [app name]\" by voice, which is Jarvis's own PIN-gated app lock."
            ))
            addView(hudButton("OPEN LOCK SCREEN SETTINGS") {
                try {
                    startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                } catch (e: Exception) {
                    toast("Couldn't open security settings on this device.")
                }
            })
        })

        root.addView(hudButton("CLOSE", iconRes = R.drawable.ic_back) { finish() }.apply {
            val lp = layoutParams as LinearLayout.LayoutParams
            lp.topMargin = 48
            layoutParams = lp
        })

        return ScrollView(this).apply {
            addView(root)
        }
    }

    private fun voiceAuthStatusText(): String = when {
        !voiceAuth.isEnrolled() -> "Not enrolled yet."
        voiceAuth.isEnabled() -> "Enrolled — voice lock is ON."
        else -> "Enrolled — voice lock is OFF."
    }

    private fun runEnrollment() {
        toast("Enrolling — say a short phrase 3 times when prompted.")
        scope.launch {
            val samples = mutableListOf<ShortArray>()
            repeat(3) { i ->
                toast("Sample ${i + 1} of 3 — speak now…")
                val sample = withContext(Dispatchers.IO) { voiceAuth.captureSample(1800) }
                if (sample != null) samples.add(sample)
            }
            if (samples.size < 2) {
                toast("Didn't capture enough audio — try again somewhere quieter.")
                return@launch
            }
            voiceAuth.enrollFromSamples(samples)
            voiceAuth.setEnabled(true)
            voiceAuthStatus.text = voiceAuthStatusText()
            toast("Voice enrolled and voice lock enabled.")
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun phonePermissionSummary(): String {
        fun mark(p: String) = if (hasPermission(p)) "✓" else "✗"
        return "Phone ${mark(Manifest.permission.CALL_PHONE)}   " +
            "Contacts ${mark(Manifest.permission.READ_CONTACTS)}   " +
            "SMS ${mark(Manifest.permission.SEND_SMS)}   " +
            "Read SMS ${mark(Manifest.permission.READ_SMS)}\n" +
            "Allow all four so \"call Pita ji\" and message commands run on-device."
    }

    private fun requestPhonePermissions() {
        val wanted = listOf(
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.SEND_SMS,
            Manifest.permission.READ_SMS,
            Manifest.permission.READ_PHONE_STATE
        )
        val missing = wanted.filter { !hasPermission(it) }
        if (missing.isEmpty()) {
            toast("Phone, contacts and SMS permissions are already granted.")
            phonePermissionsText?.text = phonePermissionSummary()
            return
        }
        phonePermissionLauncher.launch(missing.toTypedArray())
    }

    private fun languageLabel(): String = when (settings.getAssistantLanguage().lowercase()) {
        "hi", "hi-in", "hindi" -> "SPEECH LANGUAGE: HINDI"
        "en", "en-in", "english" -> "SPEECH LANGUAGE: ENGLISH (INDIA)"
        "en-gb" -> "SPEECH LANGUAGE: ENGLISH (UK)"
        "hinglish" -> "SPEECH LANGUAGE: HINGLISH"
        else -> "SPEECH LANGUAGE: AUTO (HINGLISH)"
    }

    private fun cycleLanguage(): String {
        val next = when (settings.getAssistantLanguage().lowercase()) {
            "auto", "" -> "en"
            "en", "en-in", "english" -> "hi"
            "hi", "hi-in", "hindi" -> "en-GB"
            "en-gb" -> "hinglish"
            else -> "auto"
        }
        settings.setAssistantLanguage(next)
        return languageLabel()
    }

    private fun overlayGranted(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)

    private fun overlayNoteText(): String = if (overlayGranted()) {
        "\"Hey Jarvis\" now shows the Siri-style orb over any app while it listens, " +
            "thinks and replies."
    } else {
        "Allow \"Display over other apps\" so the Siri-style orb can appear when you " +
            "say \"Hey Jarvis\" outside the app."
    }

    private fun sensitivityLabel(): String {
        val t = settings.getWakeThreshold()
        val name = when {
            kotlin.math.abs(t - 0.20f) < 0.011f -> "HIGH"
            kotlin.math.abs(t - 0.30f) < 0.011f -> "MEDIUM"
            kotlin.math.abs(t - 0.45f) < 0.011f -> "LOW"
            else -> "CUSTOM " + String.format(java.util.Locale.US, "%.2f", t)
        }
        return "WAKE SENSITIVITY: $name"
    }

    private fun screenOnlyLabel(): String =
        "WAKE ONLY WHEN SCREEN ON: " + if (settings.getWakeScreenOnly()) "ON" else "OFF"

    private fun batteryUnrestricted(): Boolean = try {
        (getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager)
            .isIgnoringBatteryOptimizations(packageName)
    } catch (_: Exception) {
        false
    }

    private fun batteryLabel(): String =
        if (batteryUnrestricted()) "BATTERY: UNRESTRICTED ✓" else "ALLOW BACKGROUND (BATTERY)"

    /** Re-arms the wake engine with the current settings, then refreshes the status line. */
    private fun restartWake() {
        try {
            startForegroundService(
                Intent(this, com.jarvis.assistant.service.AssistantForegroundService::class.java)
            )
        } catch (_: Exception) {}
        wakeStatusView?.text = "Status: restarting…"
        window.decorView.postDelayed({ refreshWakeUi() }, 2500)
    }

    private fun refreshWakeUi() {
        val lastFire = settings.getWakeLastFire()
        wakeStatusView?.text = "Status: " + settings.getWakeStatus() +
            (if (lastFire.isNotBlank()) "\n" + lastFire else "")
        batteryButton?.text = batteryLabel()
    }

    private fun refreshOverlayUi() {
        overlayButton?.text =
            if (overlayGranted()) "SIRI WAKE OVERLAY: ON" else "ENABLE SIRI WAKE OVERLAY"
        overlayNote?.text = overlayNoteText()
    }

    override fun onResume() {
        super.onResume()
        refreshWakeUi()
        refreshOverlayUi()
        phonePermissionsText?.text = phonePermissionSummary()
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }

    private fun showJarvisPinDialog(pinStatus: TextView) {
        showGlassInputDialog(
            title = "Jarvis App PIN",
            message = "Min 4 digits. Hash only — not phone lock PIN.",
            hint = "••••",
            password = false,
            positive = "SAVE"
        ) { pin ->
            if (pin.length < 4) toast("PIN must be at least 4 digits.")
            else {
                AppLockManager(this).setPin(pin)
                pinStatus.text = "PIN is set."
                toast("App PIN saved.")
            }
        }
    }



    private fun showGlassInputDialog(
        title: String,
        message: String? = null,
        hint: String,
        password: Boolean,
        positive: String = "Save",
        onSave: (String) -> Unit
    ) {
        val pad = (20 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, pad / 2)
            background = GradientDrawable().apply {
                cornerRadius = 28f
                setColor(0xE00A0B14.toInt())
                setStroke(2, 0x5538D6FF.toInt())
            }
        }
        if (!message.isNullOrBlank()) {
            root.addView(TextView(this).apply {
                text = message
                setTextColor(0xFFA9BCC6.toInt())
                textSize = 12f
                typeface = Typeface.DEFAULT
                setPadding(0, 0, 0, pad / 2)
            })
        }
        val input = EditText(this).apply {
            this.hint = hint
            setHintTextColor(0xFFA9BCC6.toInt())
            setTextColor(0xFFF2FBFF.toInt())
            textSize = 16f
            typeface = Typeface.DEFAULT
            inputType = if (password)
                android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            else
                android.text.InputType.TYPE_CLASS_NUMBER or android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
            background = GradientDrawable().apply {
                cornerRadius = 20f
                setColor(0x14FFFFFF.toInt())
                setStroke(2, 0x3338D6FF.toInt())
            }
            setPadding(pad, pad * 2 / 3, pad, pad * 2 / 3)
        }
        root.addView(input)

        val dlg = android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(title)
            .setView(root)
            .setPositiveButton(positive) { _, _ -> onSave(input.text?.toString().orEmpty()) }
            .setNegativeButton("Cancel", null)
            .create()

        dlg.setOnShowListener {
            dlg.window?.setBackgroundDrawable(GradientDrawable().apply {
                cornerRadius = 32f
                setColor(0xF00A0B14.toInt())
                setStroke(2, 0x8838D6FF.toInt())
            })
            dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE)?.setTextColor(0xFF38D6FF.toInt())
            dlg.getButton(android.app.AlertDialog.BUTTON_NEGATIVE)?.setTextColor(0xFFA9BCC6.toInt())
            dlg.findViewById<TextView>(android.R.id.title)?.apply {
                setTextColor(0xFF38D6FF.toInt())
                typeface = Typeface.DEFAULT
            }
        }
        dlg.show()
    }

}

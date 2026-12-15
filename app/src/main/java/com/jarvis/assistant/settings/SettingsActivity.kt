package com.jarvis.assistant.settings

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
import com.jarvis.assistant.voice.ElevenLabsTtsClient
import com.jarvis.assistant.voice.TextToSpeechHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class SettingsActivity : AppCompatActivity() {

    private lateinit var settings: SettingsManager
    private lateinit var memory: PersistentMemory
    private lateinit var tts: TextToSpeechHelper
    private lateinit var voiceTypeLabel: TextView
    private lateinit var noteText: TextView
    private var overlayButton: Button? = null
    private var overlayNote: TextView? = null
    private var wakeStatusView: TextView? = null
    private var lastCommandView: TextView? = null
    private var batteryButton: Button? = null
    private val voiceChipRefs = mutableMapOf<String, LinearLayout>()
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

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
            addView(linkRow(R.drawable.ic_feedback, "APP ICON", "Pick any of 51 launcher icons") {
                startActivity(Intent(this@SettingsActivity, IconPickerActivity::class.java))
            })
            addView(linkRow(R.drawable.ic_lock, "EXTRA FEATURES", "Voice lock, app lock & lock screen") {
                startActivity(Intent(this@SettingsActivity, ExtraFeaturesActivity::class.java))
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

            val lastCmdView = bodyText("Last command: " + settings.getLastCommandStatus())
            lastCommandView = lastCmdView
            addView(lastCmdView)

            lateinit var sensBtn: Button
            sensBtn = hudButton(sensitivityLabel()) {
                val t = settings.getWakeThreshold()
                // HIGH (0.20) → MEDIUM (0.30) → BALANCED (0.40) → LOW (0.50) → HIGH …
                val next = when {
                    t <= 0.22f -> 0.30f
                    t <= 0.35f -> 0.40f
                    t <= 0.45f -> 0.50f
                    else -> 0.20f
                }
                settings.setWakeThreshold(next)
                sensBtn.text = sensitivityLabel()
                toast(
                    if (next >= 0.49f) "Low sensitivity — fewer false wakes, say \"Hey Jarvis\" clearly."
                    else "Sensitivity updated. Say \"Hey Jarvis\" to test."
                )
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
            addView(sectionTitle("Voice Output", R.drawable.ic_mic))
            val ttsStatusView = bodyText(tts.engineStatus())
            addView(ttsStatusView)
            addView(hudButton("TEST VOICE") {
                ttsStatusView.text = "Speaking…"
                tts.speak("Jarvis voice online, sir.")
                uiScope.launch {
                    delay(1500)
                    ttsStatusView.text = tts.engineStatus()
                }
            })
            addView(bodyText(
                "Press TEST VOICE. If nothing is audible, read the status above: " +
                    "\"Android TTS: ready\" means the phone voice engine is fine, and the " +
                    "language shown is the one being spoken. If it says \"not ready\", " +
                    "open the phone's Text-to-speech output settings and enable the " +
                    "Google Speech Services engine."
            ))
        })

        root.addView(sectionCard {
            addView(sectionTitle("ElevenLabs Male Voice", R.drawable.ic_mic))
            val elevenConfigured = tts.elevenLabs.isConfigured
            val activeVoiceText = bodyText(elevenVoiceSummaryText())
            addView(activeVoiceText)

            lateinit var cloudToggleBtn: Button
            fun cloudLabel() = "ELEVENLABS CLOUD VOICE: " + if (settings.getPreferCloudVoice()) "ON" else "OFF"
            cloudToggleBtn = hudButton(cloudLabel(), filled = settings.getPreferCloudVoice()) {
                val next = !settings.getPreferCloudVoice()
                settings.setPreferCloudVoice(next)
                cloudToggleBtn.text = cloudLabel()
                activeVoiceText.text = elevenVoiceSummaryText()
                toast(if (next) "ElevenLabs male cloud voice enabled." else "Using offline male TTS.")
            }
            addView(cloudToggleBtn)

            val voiceListContainer = LinearLayout(this@SettingsActivity).apply {
                orientation = LinearLayout.VERTICAL
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.topMargin = 16
                layoutParams = lp
            }
            addView(voiceListContainer)

            fun renderMaleVoices(voices: List<ElevenLabsTtsClient.ElevenVoice>) {
                voiceListContainer.removeAllViews()
                val activeId = tts.elevenLabs.getActiveVoiceId()
                voices.forEach { voice ->
                    val selected = voice.id == activeId
                    val row = LinearLayout(this@SettingsActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        isClickable = true
                        isFocusable = true
                        setPadding(24, 20, 24, 20)
                        background = GradientDrawable().apply {
                            cornerRadius = 20f
                            setColor(if (selected) Color.parseColor("#2E38D6FF") else Color.parseColor("#10FFFFFF"))
                            setStroke(2, if (selected) cyan else Color.parseColor("#33FFFFFF"))
                        }
                        val lp = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        )
                        lp.bottomMargin = 10
                        layoutParams = lp

                        addView(LinearLayout(this@SettingsActivity).apply {
                            orientation = LinearLayout.VERTICAL
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                            addView(TextView(this@SettingsActivity).apply {
                                text = voice.name
                                setTextColor(if (selected) cyan else hudText)
                                textSize = 14f
                                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                            })
                            if (voice.description.isNotEmpty()) {
                                addView(TextView(this@SettingsActivity).apply {
                                    text = voice.description
                                    setTextColor(hudTextDim)
                                    textSize = 11.5f
                                })
                            }
                        })

                        addView(TextView(this@SettingsActivity).apply {
                            text = if (selected) "ACTIVE ✓" else "SELECT"
                            setTextColor(if (selected) cyan else hudTextDim)
                            textSize = 11.5f
                            typeface = Typeface.DEFAULT_BOLD
                        })

                        setOnClickListener {
                            settings.setVoiceType("male")
                            settings.setElevenVoiceId(voice.id)
                            activeVoiceText.text = elevenVoiceSummaryText()
                            renderMaleVoices(voices)
                            toast("Male voice set to ${voice.name}")
                            tts.speak("Voice updated to ${voice.name}, sir.")
                        }
                    }
                    voiceListContainer.addView(row)
                }
            }

            renderMaleVoices(ElevenLabsTtsClient.PRESET_MALE_VOICES)

            if (elevenConfigured) {
                lateinit var loadBtn: Button
                loadBtn = hudButton("LOAD MY ELEVENLABS MALE VOICES") {
                    loadBtn.isEnabled = false
                    loadBtn.text = "LOADING MALE VOICES…"
                    uiScope.launch {
                        val fetched = tts.elevenLabs.fetchAccountMaleVoices(forceRefresh = true)
                        loadBtn.isEnabled = true
                        loadBtn.text = "REFRESH ELEVENLABS MALE VOICES"
                        if (fetched.isEmpty()) {
                            toast("Could not load account voices — showing built-in male presets.")
                        } else {
                            val merged = (fetched + ElevenLabsTtsClient.PRESET_MALE_VOICES)
                                .distinctBy { it.id }
                            renderMaleVoices(merged)
                            activeVoiceText.text = elevenVoiceSummaryText()
                            toast("Loaded ${fetched.size} male voices from your ElevenLabs account.")
                        }
                    }
                }
                addView(loadBtn)
            }

            addView(hudButton("TEST MALE VOICE", filled = true) {
                tts.speak("At your service, sir. All systems are online.")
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

        root.addView(hudButton("CLOSE", iconRes = R.drawable.ic_back) { finish() }.apply {
            val lp = layoutParams as LinearLayout.LayoutParams
            lp.topMargin = 48
            layoutParams = lp
        })

        return ScrollView(this).apply {
            addView(root)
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
            kotlin.math.abs(t - 0.40f) < 0.011f -> "BALANCED"
            kotlin.math.abs(t - 0.50f) < 0.011f -> "LOW"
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
        lastCommandView?.text = "Last command: " + settings.getLastCommandStatus()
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

    private fun elevenVoiceSummaryText(): String {
        val keyStatus = if (tts.elevenLabs.isConfigured) {
            "ElevenLabs API key: Active"
        } else {
            "ElevenLabs API key: Not set in build (using offline male TTS)"
        }
        return "$keyStatus\nActive male voice: ${tts.elevenLabs.getActiveVoiceLabel()}"
    }

    override fun onDestroy() {
        uiScope.cancel()
        tts.shutdown()
        super.onDestroy()
    }

}

package com.jarvis.assistant.settings

import com.jarvis.assistant.security.AppLockManager

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.jarvis.assistant.R
import com.jarvis.assistant.voice.VoiceAuthManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * "Extra Features" — pulled out of the main Settings screen so Settings stays
 * focused on core voice/wake/language controls. Covers: Voice Authentication
 * (biometric-ish voice lock), Jarvis App Lock (PIN/password/pattern for
 * voice-locked apps), and the system Lock Screen shortcut.
 *
 * Grouping note: if you'd rather split these differently (e.g. Lock Screen on
 * its own, or Voice Auth back in main Settings), this file is self-contained —
 * just move the relevant sectionCard { } block.
 */
class ExtraFeaturesActivity : AppCompatActivity() {

    private lateinit var voiceAuth: VoiceAuthManager
    private lateinit var voiceAuthStatus: TextView
    private val scope = CoroutineScope(Dispatchers.Main)

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) runEnrollment() else toast("Microphone permission is needed to enroll your voice.") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun hudButton(label: String, filled: Boolean = false, iconRes: Int? = null, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 15f
        setTextColor(if (filled) Color.WHITE else cyan)
        background = ContextCompat.getDrawable(
            this@ExtraFeaturesActivity,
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

    private fun sectionCard(builder: LinearLayout.() -> Unit) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = ContextCompat.getDrawable(this@ExtraFeaturesActivity, R.drawable.glass_card_bg)
        setPadding(36, 32, 36, 32)
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        lp.topMargin = 32
        layoutParams = lp
        builder()
    }

    private fun sectionTitle(text: String, iconRes: Int = 0) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        addView(TextView(this@ExtraFeaturesActivity).apply {
            layoutParams = LinearLayout.LayoutParams(6, 36)
            background = ContextCompat.getDrawable(this@ExtraFeaturesActivity, R.drawable.hud_accent_bar)
        })
        if (iconRes != 0) {
            addView(android.widget.ImageView(this@ExtraFeaturesActivity).apply {
                setImageResource(iconRes)
                layoutParams = LinearLayout.LayoutParams(32, 32).apply { marginStart = 12; marginEnd = 4 }
            })
        }
        addView(TextView(this@ExtraFeaturesActivity).apply {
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

    private fun buildUi(): ScrollView {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 56, 40, 80)
        }

        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(this@ExtraFeaturesActivity).apply {
                text = "‹"
                contentDescription = "Back"
                setTextColor(Color.parseColor("#E6FFFFFF"))
                textSize = 24f
                gravity = Gravity.CENTER
                background = ContextCompat.getDrawable(this@ExtraFeaturesActivity, R.drawable.bg_back_circle)
                layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
                isClickable = true
                setOnClickListener { finish() }
            })
            addView(LinearLayout(this@ExtraFeaturesActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = 36 }
                addView(TextView(this@ExtraFeaturesActivity).apply {
                    text = "Extra Features"
                    setTextColor(Color.parseColor("#F2FBFF"))
                    textSize = 21f
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@ExtraFeaturesActivity).apply {
                    text = "J.A.R.V.I.S · voice lock & app lock"
                    setTextColor(Color.parseColor("#99FFFFFF"))
                    textSize = 11.5f
                    setPadding(0, 8, 0, 0)
                })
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
                if (ContextCompat.checkSelfPermission(this@ExtraFeaturesActivity, Manifest.permission.RECORD_AUDIO)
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
                if (AppLockManager(this@ExtraFeaturesActivity).hasPin()) "PIN is set."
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
                        AppLockManager(this@ExtraFeaturesActivity).setCredential(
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
                        AppLockManager(this@ExtraFeaturesActivity).setCredential(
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
                    startActivity(android.content.Intent(Settings.ACTION_SECURITY_SETTINGS))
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

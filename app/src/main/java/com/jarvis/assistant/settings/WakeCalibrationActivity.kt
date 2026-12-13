package com.jarvis.assistant.settings

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.jarvis.assistant.R
import com.jarvis.assistant.service.AssistantForegroundService
import com.jarvis.assistant.util.SettingsManager
import com.jarvis.assistant.voice.WakeCalibrator
import java.util.Locale

/**
 * Two-step calibration: (1) measure background noise / normal talking, (2) measure the
 * user's real "Hey Jarvis". The wake threshold is then set between the two.
 */
class WakeCalibrationActivity : AppCompatActivity() {

    private val cyan = Color.parseColor("#38D6FF")
    private val hudText = Color.parseColor("#F2FBFF")
    private val hudTextDim = Color.parseColor("#A9BCC6")

    private lateinit var settings: SettingsManager
    private lateinit var calibrator: WakeCalibrator
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var noiseResult: TextView
    private lateinit var voiceResult: TextView
    private lateinit var summary: TextView
    private lateinit var stepNoise: Button
    private lateinit var stepVoice: Button

    private var noisePeak = -1f
    private var voicePeak = -1f
    private var busy = false

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = SettingsManager(this)
        calibrator = WakeCalibrator(this)
        sendToService(AssistantForegroundService.ACTION_WAKE_PAUSE)
        setContentView(FrameLayout(this).apply {
            setBackgroundResource(R.drawable.glass_screen_bg)
            addView(buildUi())
        })
    }

    private fun sendToService(action: String) {
        try {
            startForegroundService(Intent(this, AssistantForegroundService::class.java).apply {
                this.action = action
            })
        } catch (_: Exception) {}
    }

    private fun text(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(10) }
    }

    private fun button(label: String, onClick: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(hudText)
        textSize = 13f
        background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(0x2238D6FF)
            setStroke(2, cyan)
        }
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
        ).apply { topMargin = dp(16) }
        setOnClickListener { onClick() }
    }

    private fun buildUi(): ScrollView {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(36), dp(20), dp(40))
        }
        root.addView(text("Wake Word Calibration", 21f, hudText, true))
        root.addView(text(
            "Two quick tests so Jarvis learns YOUR voice vs. background noise. " +
                "Wake word is paused while this screen is open.",
            12.5f, hudTextDim
        ))

        root.addView(text("STEP 1 — NOISE", 13f, cyan, true).apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = dp(26)
        })
        root.addView(text(
            "Stay normal for 8 seconds: talk, TV, fan — anything EXCEPT saying \"Hey Jarvis\".",
            12.5f, hudTextDim
        ))
        stepNoise = button("START NOISE TEST (8 s)") { runStep(true) }
        root.addView(stepNoise)
        noiseResult = text("Not measured yet", 13f, hudText)
        root.addView(noiseResult)

        root.addView(text("STEP 2 — YOUR VOICE", 13f, cyan, true).apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = dp(26)
        })
        root.addView(text(
            "Press start, then say \"Hey Jarvis\" 3 times with short pauses, like you normally would.",
            12.5f, hudTextDim
        ))
        stepVoice = button("START VOICE TEST (10 s)") { runStep(false) }
        root.addView(stepVoice)
        voiceResult = text("Not measured yet", 13f, hudText)
        root.addView(voiceResult)

        summary = text("", 13.5f, cyan, true).apply {
            (layoutParams as LinearLayout.LayoutParams).topMargin = dp(26)
        }
        root.addView(summary)

        root.addView(button("RESET TO DEFAULT (0.40)") {
            settings.setWakeThreshold(0.40f)
            summary.text = "Threshold reset to 0.40 (balanced)."
        })
        root.addView(button("DONE") { finish() })

        return ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
    }

    private fun runStep(isNoise: Boolean) {
        if (busy) return
        busy = true
        stepNoise.isEnabled = false
        stepVoice.isEnabled = false
        val target = if (isNoise) noiseResult else voiceResult
        target.text = "Starting microphone…"
        // Small delay so the service has released the mic first.
        handler.postDelayed({
            target.text = if (isNoise) "Listening… stay normal (8 s)" else "Listening… say \"Hey Jarvis\" now (10 s)"
            calibrator.measure(if (isNoise) 8000L else 10000L) { peak, events, error ->
                busy = false
                stepNoise.isEnabled = true
                stepVoice.isEnabled = true
                if (error != null) {
                    target.text = "Engine error: $error"
                    summary.text = "Wake engine could not start, so wake word cannot work. Send this error to the developer."
                    return@measure
                }
                if (isNoise) noisePeak = peak else voicePeak = peak
                target.text = String.format(
                    Locale.US, "Highest score: %.2f  (%d events)", peak, events
                ) + if (events == 0) "\nNo audio events at all — check mic permission / mic in use by another app." else ""
                evaluate()
            }
        }, 1200L)
    }

    private fun evaluate() {
        if (noisePeak < 0f || voicePeak < 0f) {
            summary.text = "Do both steps to finish calibration."
            return
        }
        val noise = maxOf(noisePeak, WakeCalibrator.FLOOR)
        val voice = voicePeak
        if (voice >= noise + 0.08f && voice >= 0.15f) {
            val t = ((noise + voice) / 2f).coerceIn(0.12f, 0.60f)
            settings.setWakeThreshold(t)
            summary.text = String.format(
                Locale.US,
                "✓ Saved threshold %.2f\n(noise %.2f, your voice %.2f)", t, noise, voice
            )
        } else {
            summary.text = String.format(
                Locale.US,
                "Your voice (%.2f) is too close to noise (%.2f), so this model can't separate them reliably. " +
                    "Try again closer to the mic, or use tap-to-talk / the Porcupine key for wake.",
                voice, noise
            )
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        calibrator.stop()
        sendToService(AssistantForegroundService.ACTION_WAKE_RESUME)
        super.onDestroy()
    }
}

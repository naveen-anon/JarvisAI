package com.jarvis.assistant.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.rementia.openwakeword.lib.WakeWordEngine
import com.rementia.openwakeword.lib.model.DetectionMode
import com.rementia.openwakeword.lib.model.WakeWordModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Runs the wake-word model with a very low threshold for a few seconds and reports the
 * highest score it produced. Used by WakeCalibrationActivity to learn the user's voice vs
 * background noise instead of guessing a fixed threshold.
 */
class WakeCalibrator(private val context: Context) {

    private var engine: WakeWordEngine? = null
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var peak = 0f
    @Volatile private var events = 0

    /** [onDone] runs on the main thread: (highest score, number of score events, error or null). */
    fun measure(durationMs: Long, onDone: (Float, Int, String?) -> Unit) {
        stop()
        peak = 0f
        events = 0
        try {
            val eng = WakeWordEngine(
                context = context.applicationContext,
                models = listOf(
                    WakeWordModel(name = "Hey Jarvis", modelPath = "hey_jarvis.onnx", threshold = FLOOR)
                ),
                detectionMode = DetectionMode.SINGLE_BEST,
                detectionCooldownMs = 100L
            )
            engine = eng
            eng.start()
            job = scope.launch {
                eng.detections
                    .catch { e -> Log.e(TAG, "calibration flow error", e) }
                    .collect { d ->
                        events += 1
                        if (d.score > peak) peak = d.score
                    }
            }
            handler.postDelayed({
                val p = peak
                val n = events
                stop()
                onDone(p, n, null)
            }, durationMs)
        } catch (t: Throwable) {
            stop()
            onDone(0f, 0, (t.javaClass.simpleName + ": " + (t.message ?: "")).take(100))
        }
    }

    fun stop() {
        handler.removeCallbacksAndMessages(null)
        try { job?.cancel() } catch (_: Throwable) {}
        job = null
        try { engine?.stop() } catch (_: Throwable) {}
        try { engine?.release() } catch (_: Throwable) {}
        engine = null
    }

    companion object {
        private const val TAG = "WakeCalibrator"
        const val FLOOR = 0.05f
    }
}

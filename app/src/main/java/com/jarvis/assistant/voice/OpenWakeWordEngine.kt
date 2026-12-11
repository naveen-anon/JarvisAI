package com.jarvis.assistant.voice

import android.content.Context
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

class OpenWakeWordEngine(private val context: Context) {

    private var engine: WakeWordEngine? = null
    private var collectJob: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile private var running = false
    @Volatile private var lastFireMs = 0L

    /** Score of the detection that last fired onWake (0 if none yet). */
    @Volatile
    var lastFiredScore: Float = 0f
        private set

    /** Short reason of the last failed start (shown in Settings -> Wake Word status). */
    @Volatile
    var lastError: String? = null
        private set

    /**
     * @param threshold detection score needed to fire. Lower = more sensitive
     * (easier to trigger, more false wakes). Typical range 0.20 - 0.45.
     */
    fun start(onWake: () -> Unit, threshold: Float = DEFAULT_SCORE): Boolean {
        val minScore = threshold.coerceIn(0.10f, 0.80f)
        return try {
            stop()
            lastError = null
            val models = listOf(
                WakeWordModel(
                    name = "Hey Jarvis",
                    modelPath = "hey_jarvis.onnx",
                    threshold = minScore
                )
            )
            val eng = WakeWordEngine(
                context = context.applicationContext,
                models = models,
                detectionMode = DetectionMode.SINGLE_BEST,
                detectionCooldownMs = COOLDOWN_MS
            )
            engine = eng
            eng.start()
            running = true
            lastFireMs = 0L
            collectJob = scope.launch {
                eng.detections
                    .catch { e -> Log.e(TAG, "detections error", e) }
                    .collect { det ->
                        val now = System.currentTimeMillis()
                        if (det.score < minScore) {
                            Log.d(TAG, "ignored low score=${det.score}")
                            return@collect
                        }
                        if (now - lastFireMs < COOLDOWN_MS) {
                            Log.d(TAG, "ignored debounce score=${det.score}")
                            return@collect
                        }
                        lastFireMs = now
                        lastFiredScore = det.score
                        Log.i(TAG, "wake detected: " + det.model.name + " score=" + det.score)
                        onWake()
                    }
            }
            Log.i(TAG, "started — say Hey Jarvis (threshold=$minScore)")
            true
        } catch (t: Throwable) {
            // Throwable on purpose: a missing native lib (UnsatisfiedLinkError) or ONNX
            // runtime error is an Error, not an Exception, and would otherwise kill the service.
            lastError = (t.javaClass.simpleName + ": " + (t.message ?: "")).take(120)
            Log.e(TAG, "start failed: " + t.message, t)
            running = false
            try { engine?.stop() } catch (_: Throwable) {}
            try { engine?.release() } catch (_: Throwable) {}
            engine = null
            false
        }
    }

    fun isRunning(): Boolean = running && engine != null

    fun stop() {
        running = false
        try { collectJob?.cancel() } catch (_: Throwable) {}
        collectJob = null
        try { engine?.stop() } catch (_: Throwable) {}
        try { engine?.release() } catch (_: Throwable) {}
        engine = null
    }

    companion object {
        private const val TAG = "OpenWakeWord"
        const val DEFAULT_SCORE = 0.30f
        private const val COOLDOWN_MS = 2500L
    }
}

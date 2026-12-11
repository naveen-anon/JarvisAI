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

    fun start(onWake: () -> Unit): Boolean {
        return try {
            stop()
            val models = listOf(
                WakeWordModel(
                    name = "Hey Jarvis",
                    modelPath = "hey_jarvis.onnx",
                    // Higher = stricter. 0.45 rejects most TV/noise false positives.
                    threshold = MIN_SCORE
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
                        // Second gate: model threshold + own score check + debounce.
                        if (det.score < MIN_SCORE) {
                            Log.d(TAG, "ignored low score=${det.score}")
                            return@collect
                        }
                        if (now - lastFireMs < COOLDOWN_MS) {
                            Log.d(TAG, "ignored debounce score=${det.score}")
                            return@collect
                        }
                        lastFireMs = now
                        Log.i(TAG, "wake detected: " + det.model.name + " score=" + det.score)
                        onWake()
                    }
            }
            Log.i(TAG, "started — say Hey Jarvis (threshold=$MIN_SCORE)")
            true
        } catch (e: Exception) {
            Log.e(TAG, "start failed: " + e.message, e)
            running = false
            // Don't leak a half-started engine holding the mic.
            try { engine?.stop() } catch (_: Exception) {}
            try { engine?.release() } catch (_: Exception) {}
            engine = null
            false
        }
    }

    fun isRunning(): Boolean = running && engine != null

    fun stop() {
        running = false
        try { collectJob?.cancel() } catch (_: Exception) {}
        collectJob = null
        try { engine?.stop() } catch (_: Exception) {}
        try { engine?.release() } catch (_: Exception) {}
        engine = null
    }

    companion object {
        private const val TAG = "OpenWakeWord"
        private const val MIN_SCORE = 0.45f
        private const val COOLDOWN_MS = 2500L
    }
}

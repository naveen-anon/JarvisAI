package com.jarvis.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.jarvis.assistant.util.SettingsManager
import java.util.Locale

/**
 * Google speech recognition wrapper with:
 *  - language selection from Settings (Auto / English / Hindi),
 *  - automatic retry in the other language when a command is not recognised,
 *  - Android 14+ on-device language switching,
 *  - a continuous "Hey Jarvis" fallback for devices where the offline wake engine
 *    cannot start (opt-in through Settings).
 */
class SpeechToText(private val context: Context) {

    private var recognizer: SpeechRecognizer? = null
    private var isListeningContinuously = false
    private var lastWakeMs = 0L
    private val mainHandler = Handler(Looper.getMainLooper())

    // Greeting phrases that always count as a wake word.
    private val greetingWakeWords = listOf(
        "hey jarvis", "ok jarvis", "okay jarvis", "hi jarvis",
        "hello jarvis", "hey jarwis", "jarvis ji", "are you there jarvis",
        "हे जार्विस", "अरे जार्विस", "सुनो जार्विस", "जार्विस जी"
    )

    // Bare names only count at the *start* of an utterance ("Jarvis, play music").
    // A bare "jarvis" in the middle of a sentence is just someone talking about JARVIS
    // and must not open the command mic — that caused random wake-ups.
    private val bareWakeWords = listOf(
        "jarvis", "jarwis", "jaarvis", "jarviz", "jarves", "jarvus", "jervis", "jarvish",
        "जार्विस", "जारविस", "जर्विस", "जार्वीस"
    )

    fun listenOnce(
        onResult: (String) -> Unit,
        onError: (errorCode: Int) -> Unit,
        retry: Boolean = false
    ) {
        stopInternal()
        recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer?.setRecognitionListener(simpleListener(onResult, onError))
        val language = if (retry) fallbackLanguage() else primaryLanguage()
        Log.d(TAG, "listenOnce language=$language retry=$retry")
        try {
            recognizer?.startListening(buildIntent(forWakeWord = false, language = language))
        } catch (e: Exception) {
            Log.e(TAG, "startListening failed", e)
            onError(SpeechRecognizer.ERROR_CLIENT)
        }
    }

    fun listenContinuous(onWakeWordDetected: (trailingCommand: String) -> Unit) {
        if (isListeningContinuously) return
        isListeningContinuously = true
        startContinuousSession(onWakeWordDetected)
    }

    fun isListening(): Boolean = isListeningContinuously

    private fun startContinuousSession(onWakeWordDetected: (String) -> Unit) {
        if (!isListeningContinuously) return
        recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            private var triggeredThisSession = false

            override fun onPartialResults(partialResults: Bundle?) {
                if (triggeredThisSession) return
                val heard = normalizeHeard(bestTranscript(partialResults))
                if (heard.isBlank()) return
                tryFireWake(heard, onWakeWordDetected) { triggeredThisSession = true }
            }

            override fun onResults(results: Bundle?) {
                if (!triggeredThisSession) {
                    val heard = normalizeHeard(bestTranscript(results))
                    Log.d(TAG, "Continuous final: $heard")
                    tryFireWake(heard, onWakeWordDetected) { triggeredThisSession = true }
                }
                if (triggeredThisSession) {
                    // The service now owns the mic for the command window. Do not
                    // restart continuous recognition and fight it for the mic.
                    return
                }
                restartContinuous(onWakeWordDetected)
            }

            override fun onError(error: Int) {
                Log.d(TAG, "Recognizer error: $error")
                if (triggeredThisSession) return
                // ERROR_RECOGNIZER_BUSY (8) needs a longer pause; no-match/timeout
                // can restart quickly.
                val delay = when (error) {
                    8 -> 1200L
                    6, 7 -> 220L
                    else -> 500L
                }
                restartContinuous(onWakeWordDetected, delay)
            }

            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        try {
            recognizer?.startListening(buildIntent(forWakeWord = true, language = primaryLanguage()))
        } catch (e: Exception) {
            Log.e(TAG, "continuous startListening failed", e)
            restartContinuous(onWakeWordDetected, 1200L)
        }
    }

    private fun tryFireWake(
        heard: String,
        onWakeWordDetected: (String) -> Unit,
        onFired: () -> Unit
    ) {
        val now = System.currentTimeMillis()
        if (now - lastWakeMs < 2200) return
        val match = findWakeWord(heard) ?: return
        lastWakeMs = now
        onFired()
        val trailing = extractTrailing(heard, match)
        Log.d(TAG, "Wake matched=$match trailing=$trailing")
        mainHandler.post { onWakeWordDetected(trailing) }
    }

    private fun findWakeWord(heard: String): String? {
        for (w in greetingWakeWords.sortedByDescending { it.length }) {
            if (matchesWake(heard, w)) return w
        }
        for (w in bareWakeWords.sortedByDescending { it.length }) {
            if (heard == w || heard.startsWith("$w ")) return w
        }
        return null
    }

    private fun matchesWake(heard: String, wake: String): Boolean {
        if (heard == wake) return true
        // Whole-word match avoids firing on "jarvison" / random substrings.
        val pattern = Regex("(?:^|\\s)" + Regex.escape(wake) + "(?:\\s|$)")
        return pattern.containsMatchIn(heard)
    }

    private fun normalizeHeard(raw: String): String =
        raw.lowercase()
            .replace(Regex("[.?!,;:\"“”]"), " ")
            .replace("jarv is", "jarvis")
            .replace("jar vis", "jarvis")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun extractTrailing(heard: String, wake: String): String {
        val idx = heard.indexOf(wake)
        if (idx < 0) return ""
        return heard.substring(idx + wake.length).trim().trimStart(',', '.', ' ')
    }

    private fun restartContinuous(onWakeWordDetected: (String) -> Unit, delayMs: Long = 280L) {
        recognizer?.destroy()
        recognizer = null
        if (!isListeningContinuously) return
        mainHandler.postDelayed({
            if (isListeningContinuously) startContinuousSession(onWakeWordDetected)
        }, delayMs)
    }

    fun stopContinuous() {
        isListeningContinuously = false
        mainHandler.removeCallbacksAndMessages(null)
        stopInternal()
    }

    private fun stopInternal() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
        }
        recognizer = null
    }

    private fun simpleListener(
        onResult: (String) -> Unit,
        onError: (Int) -> Unit
    ) =
        object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                onResult(bestTranscript(results))
            }
            override fun onError(error: Int) {
                Log.d(TAG, "Command recognizer error: $error")
                onError(error)
            }
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        }

    private fun bestTranscript(results: Bundle?): String {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: return ""
        if (matches.isEmpty()) return ""
        val boost = listOf(
            "jarvis", "screen", "analyze", "analyse", "weather", "mausam",
            "remember", "macro", "whatsapp", "call", "brief", "morning",
            "chrome", "bluetooth", "flashlight", "volume", "alarm",
            "message", "contact", "open", "play", "set", "timer",
            "कॉल", "फोन", "मैसेज", "खोलो", "अलार्म", "टाइमर", "जार्विस",
            "volume", "बजाओ", "चलाओ", "बंद", "चालू"
        )
        return matches.filter { it.isNotBlank() }.maxByOrNull { m ->
            val lower = m.lowercase()
            var score = m.length
            boost.forEach { if (lower.contains(it)) score += 40 }
            score
        } ?: matches.first()
    }

    private fun buildIntent(forWakeWord: Boolean, language: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
        // Android 14+ can switch between the primary language and the device's
        // other installed languages mid-utterance. This is what makes mixed
        // Hindi/English ("whatsapp kholo") work in a single recognizer session.
        if (Build.VERSION.SDK_INT >= 34) {
            putExtra("android.speech.extra.ENABLE_LANGUAGE_SWITCH", true)
            putExtra("android.speech.extra.ENABLE_LANGUAGE_DETECTION", true)
        }
        if (forWakeWord) {
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 300L)
        } else {
            // Long silence window so compound commands are not cut early
            // e.g. "open whatsapp and call mom"
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 5000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3200L)
            // Min speech before end-of-utterance can fire (not a forced 6s wait)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1200L)
        }
    }

    private fun primaryLanguage(): String {
        val pref = try {
            SettingsManager(context).getAssistantLanguage().lowercase(Locale.ROOT)
        } catch (_: Exception) {
            "auto"
        }
        return when {
            pref.startsWith("hi") || pref.contains("hindi") -> "hi-IN"
            pref.startsWith("en-gb") || pref == "en-gb" -> "en-GB"
            pref.startsWith("en") || pref.contains("english") -> "en-IN"
            pref.contains("hinglish") -> "en-IN"
            else -> "en-IN" // auto: Hinglish is recognised best by en-IN
        }
    }

    private fun fallbackLanguage(): String =
        if (primaryLanguage().startsWith("hi")) "en-IN" else "hi-IN"

    fun destroy() {
        isListeningContinuously = false
        mainHandler.removeCallbacksAndMessages(null)
        stopInternal()
    }

    companion object {
        private const val TAG = "SpeechToText"
    }
}

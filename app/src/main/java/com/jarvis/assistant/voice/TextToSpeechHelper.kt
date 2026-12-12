package com.jarvis.assistant.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.jarvis.assistant.util.SettingsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/**
 * JARVIS TTS priority:
 *  1. ElevenLabs  → real human / cinematic voice (when online + API key)
 *  2. Piper       → high-quality on-device neural (Northern English Male)
 *  3. Android TTS → always-available fallback
 *
 * Never goes fully mute if the device has any TTS engine.
 */
class TextToSpeechHelper(context: Context) {

    private val app = context.applicationContext
    private val settings = SettingsManager(app)
    private val piper = PiperTtsEngine(app)
    private val eleven = ElevenLabsTtsClient(app)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var androidTts: TextToSpeech? = null
    private val androidReady = AtomicBoolean(false)
    private var pending: String? = null
    private var pendingValidityCheck: (() -> Boolean)? = null

    init {
        androidTts = TextToSpeech(app) { status ->
            if (status == TextToSpeech.SUCCESS) {
                androidReady.set(true)
                configureAndroidVoice()
                pending?.let { t ->
                    val check = pendingValidityCheck
                    pending = null
                    pendingValidityCheck = null
                    if (check == null || check()) {
                        speak(t, check)
                    } else {
                        Log.i(TAG, "Dropped queued speech — no longer valid by the time TTS was ready")
                    }
                }
                Log.i(TAG, "Android TTS ready (fallback)")
            } else {
                Log.e(TAG, "Android TTS init failed: $status")
            }
        }
        androidTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {}
            override fun onError(utteranceId: String?) {
                Log.e(TAG, "Android TTS utterance error")
            }
        })

        if (eleven.isConfigured) Log.i(TAG, "ElevenLabs ready (real human voice)")
        else Log.w(TAG, "ElevenLabs not configured — set ELEVENLABS_API_KEY")

        if (piper.isReady) Log.i(TAG, "Piper available")
        else Log.w(TAG, "Piper not ready — will use Android TTS as offline fallback")
    }

    /**
     * Speak [text] using the best available engine.
     * Safe to call from any thread.
     *
     * [isStillValid], if given, is re-checked right before audio actually starts —
     * including after any queuing delay (cold TTS init, cloud network round-trip).
     * If it returns false by then, the speech is silently dropped instead of
     * playing something that's no longer relevant (e.g. announcing a phone call
     * that's already been answered or has ended by the time we were ready to speak).
     */
    fun speak(text: String, isStillValid: (() -> Boolean)? = null) {
        val cleaned = text
            .replace("...", ", ")
            .replace(" — ", ", ")
            .replace(" – ", ", ")
            .trim()
        if (cleaned.isEmpty()) return

        // 1) Prefer ElevenLabs for real human voice when enabled + key present
        val preferCloud = settings.getPreferCloudVoice()
        if (preferCloud && eleven.isConfigured) {
            scope.launch {
                try {
                    if (isStillValid != null && !isStillValid()) {
                        Log.i(TAG, "Skipped ElevenLabs speak — no longer valid")
                        return@launch
                    }
                    stopLocalEngines()
                    val ok = eleven.speak(cleaned)
                    if (ok) {
                        Log.i(TAG, "Spoke via ElevenLabs (human voice)")
                        return@launch
                    }
                    Log.w(TAG, "ElevenLabs failed — falling back")
                    speakOffline(cleaned, isStillValid)
                } catch (e: Exception) {
                    Log.e(TAG, "ElevenLabs error: ${e.message}")
                    speakOffline(cleaned, isStillValid)
                }
            }
            return
        }

        // 2 & 3) Offline path
        speakOffline(cleaned, isStillValid)
    }

    private fun speakOffline(text: String, isStillValid: (() -> Boolean)? = null) {
        if (isStillValid != null && !isStillValid()) {
            Log.i(TAG, "Skipped offline speak — no longer valid")
            return
        }
        // Prefer Piper when native stack is ready
        if (piper.isReady) {
            try {
                piper.stop()
                val ok = piper.speak(text)
                if (ok) {
                    Log.i(TAG, "Spoke via Piper")
                    return
                }
                Log.w(TAG, "Piper speak failed — falling back to Android TTS")
            } catch (e: Exception) {
                Log.e(TAG, "Piper error: ${e.message}")
            }
        }

        speakAndroid(text, isStillValid)
    }

    private fun speakAndroid(text: String, isStillValid: (() -> Boolean)? = null) {
        val tts = androidTts
        if (tts == null || !androidReady.get()) {
            pending = text
            pendingValidityCheck = isStillValid
            Log.w(TAG, "Android TTS not ready — queued")
            return
        }
        if (isStillValid != null && !isStillValid()) {
            Log.i(TAG, "Skipped Android TTS speak — no longer valid")
            return
        }
        try {
            configureAndroidVoice()
            tts.stop()
            val id = UUID.randomUUID().toString()
            val r = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
            if (r == TextToSpeech.ERROR) Log.e(TAG, "Android speak ERROR")
            else Log.i(TAG, "Spoke via Android TTS")
        } catch (e: Exception) {
            Log.e(TAG, "Android speak failed: ${e.message}")
        }
    }

    private fun configureAndroidVoice() {
        val tts = androidTts ?: return
        try {
            val pref = try {
                settings.getAssistantLanguage().lowercase(Locale.ROOT)
            } catch (_: Exception) {
                "auto"
            }
            val wantsHindi = pref.startsWith("hi") ||
                pref.contains("hindi") ||
                pref.contains("hinglish")
            val voices = try { tts.voices } catch (_: Exception) { null }

            var appliedHindi = false
            if (wantsHindi) {
                val hindi = voices?.firstOrNull {
                    it.locale.language == "hi" && !it.isNetworkConnectionRequired
                } ?: voices?.firstOrNull { it.locale.language == "hi" }
                if (hindi != null) {
                    tts.voice = hindi
                    tts.language = hindi.locale
                    appliedHindi = true
                } else {
                    val status = tts.setLanguage(Locale("hi", "IN"))
                    appliedHindi = status != TextToSpeech.LANG_MISSING_DATA &&
                        status != TextToSpeech.LANG_NOT_SUPPORTED
                }
            }

            if (!appliedHindi) {
                // Default JARVIS voice: UK English, prefer a male-ish system voice.
                tts.language = Locale.UK
                if (voices != null) {
                    val male = voices.firstOrNull { v ->
                        val n = v.name.lowercase()
                        (n.contains("male") || n.contains("gb") || n.contains("uk") || n.contains("en-gb")) &&
                            !n.contains("female") &&
                            v.locale.language == "en"
                    } ?: voices.firstOrNull {
                        it.locale.language == "en" && !it.name.lowercase().contains("female")
                    }
                    if (male != null) tts.voice = male
                }
            }
            val speed = settings.getVoiceSpeed().coerceIn(0.7f, 1.4f)
            val pitch = settings.getVoicePitch().coerceIn(0.8f, 1.2f)
            tts.setSpeechRate(speed)
            tts.setPitch(pitch)
        } catch (e: Exception) {
            Log.w(TAG, "configureAndroidVoice: ${e.message}")
        }
    }

    private fun stopLocalEngines() {
        try { piper.stop() } catch (_: Exception) {}
        try { androidTts?.stop() } catch (_: Exception) {}
        try { eleven.stop() } catch (_: Exception) {}
    }

    /** True while any engine (cloud request, Piper, or Android TTS) is producing speech. */
    fun isSpeaking(): Boolean {
        if (eleven.isPlaying()) return true
        if (piper.isSpeaking()) return true
        return try {
            androidTts?.isSpeaking == true
        } catch (_: Exception) {
            false
        }
    }

    fun stop() {
        stopLocalEngines()
    }

    fun shutdown() {
        stop()
        try { piper.release() } catch (_: Exception) {}
        try {
            androidTts?.shutdown()
        } catch (_: Exception) {}
        androidTts = null
        androidReady.set(false)
    }

    companion object {
        private const val TAG = "JarvisTTS"
    }
}

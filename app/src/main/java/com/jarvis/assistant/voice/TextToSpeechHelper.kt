package com.jarvis.assistant.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.jarvis.assistant.util.SettingsManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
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
 * Every tier reports failure honestly: if an engine cannot actually produce
 * audio (stub native lib, failed playback, missing language data) the helper
 * falls through to the next tier instead of pretending it spoke. That is what
 * used to leave JARVIS completely mute.
 */
class TextToSpeechHelper(context: Context) {

    private val app = context.applicationContext
    private val settings = SettingsManager(app)
    private val piper = PiperTtsEngine(app)
    private val eleven = ElevenLabsTtsClient(app)

    val elevenLabs: ElevenLabsTtsClient get() = eleven

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var androidTts: TextToSpeech? = null
    private val androidReady = AtomicBoolean(false)
    private var pending: String? = null
    private var pendingValidityCheck: (() -> Boolean)? = null

    /** Engine that produced the last successful utterance ("none" until then). */
    @Volatile var lastEngine: String = "none"
        private set

    /** Human-readable reason the last utterance failed (empty = no error). */
    @Volatile var lastError: String = ""
        private set

    /** Locale currently applied to the Android engine, e.g. "en-GB". */
    @Volatile var appliedLanguage: String = ""
        private set

    private var initAttempts = 0

    init {
        initAndroidTts()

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
                        lastEngine = "ElevenLabs"
                        lastError = ""
                        Log.i(TAG, "Spoke via ElevenLabs (human voice)")
                        return@launch
                    }
                    lastError = "ElevenLabs could not play audio"
                    Log.w(TAG, "ElevenLabs failed — falling back")
                    speakOffline(cleaned, isStillValid)
                } catch (e: Exception) {
                    lastError = "ElevenLabs error: ${e.message}"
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
                    lastEngine = "Piper"
                    lastError = ""
                    Log.i(TAG, "Spoke via Piper")
                    return
                }
                lastError = "Piper produced no audio"
                Log.w(TAG, "Piper speak failed — falling back to Android TTS")
            } catch (e: Exception) {
                lastError = "Piper error: ${e.message}"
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
            lastError = "Android TTS not ready yet"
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
            if (r == TextToSpeech.ERROR) {
                // A bad voice/locale combination can make the engine refuse the
                // utterance. Retry once with the engine's own default voice.
                Log.e(TAG, "Android speak ERROR — retrying with default voice")
                try { tts.voice = null } catch (_: Exception) {}
                val r2 = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
                if (r2 == TextToSpeech.ERROR) {
                    lastError = "Android TTS refused the utterance (ERROR)"
                    Log.e(TAG, "Android speak ERROR (retry also failed)")
                } else {
                    lastEngine = "Android TTS"
                    lastError = ""
                    Log.i(TAG, "Spoke via Android TTS (default voice)")
                }
            } else {
                lastEngine = "Android TTS"
                lastError = ""
                Log.i(TAG, "Spoke via Android TTS")
            }
        } catch (e: Exception) {
            lastError = "Android TTS failed: ${e.message}"
            Log.e(TAG, "Android speak failed: ${e.message}")
        }
    }

    /** Creates (or re-creates) the Android TTS engine and retries if it fails. */
    private fun initAndroidTts() {
        try {
            androidTts?.shutdown()
        } catch (_: Exception) {}
        androidReady.set(false)
        try {
            androidTts = TextToSpeech(app) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    androidReady.set(true)
                    initAttempts = 0
                    configureAndroidVoice()
                    flushPending()
                    Log.i(TAG, "Android TTS ready (fallback)")
                } else {
                    lastError = "Android TTS init failed ($status)"
                    Log.e(TAG, "Android TTS init failed: $status")
                    retryAndroidInit()
                }
            }
            androidTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) {}
                override fun onError(utteranceId: String?) {
                    Log.e(TAG, "Android TTS utterance error")
                }
            })
        } catch (e: Exception) {
            lastError = "Android TTS init exception: ${e.message}"
            Log.e(TAG, "Android TTS init exception: ${e.message}")
            retryAndroidInit()
        }
    }

    /** Some engines fail to bind on the first try (engine still warming up). */
    private fun retryAndroidInit() {
        if (initAttempts >= 3) return
        initAttempts++
        val attempt = initAttempts
        scope.launch {
            delay(1200L * attempt)
            if (!androidReady.get()) {
                Log.w(TAG, "Retrying Android TTS init (attempt $attempt)")
                initAndroidTts()
            }
        }
    }

    /** Speaks the queued utterance once the engine finally became ready. */
    private fun flushPending() {
        val text = pending ?: return
        val check = pendingValidityCheck
        pending = null
        pendingValidityCheck = null
        if (check == null || check()) {
            speak(text, check)
        } else {
            Log.i(TAG, "Dropped queued speech — no longer valid by the time TTS was ready")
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

            // Try the preferred language first, then always keep English fallbacks
            // so a missing language pack can never leave JARVIS mute.
            val candidates = if (wantsHindi) {
                listOf(
                    Locale("hi", "IN"),
                    Locale("en", "GB"),
                    Locale("en", "US"),
                    Locale("en", "IN"),
                    Locale.ENGLISH
                )
            } else {
                listOf(
                    Locale.UK,
                    Locale.US,
                    Locale("en", "IN"),
                    Locale.ENGLISH
                )
            }

            val applied = applyLanguage(tts, voices, candidates)
            if (applied == null) {
                // Nothing matched — leave the engine on its own default language
                // instead of forcing an unsupported locale (which mutes output).
                appliedLanguage = ""
                lastError = "No TTS locale available (tried ${candidates.joinToString { it.toLanguageTag() }})"
                Log.e(TAG, lastError)
                try { tts.voice = null } catch (_: Exception) {}
            }

            val speed = settings.getVoiceSpeed().coerceIn(0.7f, 1.4f)
            val pitch = settings.getVoicePitch().coerceIn(0.8f, 1.2f)
            tts.setSpeechRate(speed)
            tts.setPitch(pitch)
        } catch (e: Exception) {
            Log.w(TAG, "configureAndroidVoice: ${e.message}")
        }
    }

    /**
     * Applies the first locale the engine actually supports and picks a male
     * voice for it. Returns the applied locale, or null when none worked.
     */
    private fun applyLanguage(
        tts: TextToSpeech,
        voices: Set<android.speech.tts.Voice>?,
        candidates: List<Locale>
    ): Locale? {
        for (locale in candidates) {
            val status = try {
                tts.setLanguage(locale)
            } catch (_: Exception) {
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (status == TextToSpeech.LANG_MISSING_DATA || status == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w(TAG, "TTS locale ${locale.toLanguageTag()} unavailable (status=$status)")
                continue
            }
            appliedLanguage = locale.toLanguageTag()
            Log.i(TAG, "TTS language set to ${locale.toLanguageTag()} (status=$status)")

            val male = pickMaleVoice(
                voices = voices,
                language = locale.language,
                preferredCountry = locale.country,
                maleTokens = maleTokensFor(locale.language)
            )
            if (male != null) {
                try {
                    tts.voice = male
                    Log.i(TAG, "TTS voice: ${male.name} (${male.locale.toLanguageTag()})")
                } catch (e: Exception) {
                    Log.w(TAG, "Could not apply voice ${male.name}: ${e.message}")
                }
            } else {
                // No male voice for this locale — use the engine default for it.
                try { tts.voice = null } catch (_: Exception) {}
                Log.i(TAG, "TTS default voice for ${locale.toLanguageTag()}")
            }
            return locale
        }
        return null
    }

    private fun maleTokensFor(language: String): List<String> =
        if (language.equals("hi", ignoreCase = true)) HINDI_MALE_TOKENS else ENGLISH_MALE_TOKENS

    private fun isLikelyFemaleVoice(voice: android.speech.tts.Voice): Boolean {
        val n = voice.name.lowercase(Locale.ROOT)
        val features = try {
            voice.features?.joinToString(" ")?.lowercase(Locale.ROOT).orEmpty()
        } catch (_: Exception) {
            ""
        }
        if (n.contains("female") || features.contains("female")) return true
        return FEMALE_VOICE_TOKENS.any { token -> n.contains(token) }
    }

    private fun pickMaleVoice(
        voices: Set<android.speech.tts.Voice>?,
        language: String,
        preferredCountry: String,
        maleTokens: List<String>
    ): android.speech.tts.Voice? {
        if (voices.isNullOrEmpty()) return null
        val candidates = voices.filter {
            it.locale.language.equals(language, ignoreCase = true) && !isLikelyFemaleVoice(it)
        }
        if (candidates.isEmpty()) return null
        return candidates.maxByOrNull { v ->
            val n = v.name.lowercase(Locale.ROOT)
            val features = try {
                v.features?.joinToString(" ")?.lowercase(Locale.ROOT).orEmpty()
            } catch (_: Exception) {
                ""
            }
            var score = 0
            // Prefer on-device voices strongly: a network voice that can't be
            // reached (offline, no data) plays nothing at all.
            if (!v.isNetworkConnectionRequired) score += 60
            if (v.locale.country.equals(preferredCountry, ignoreCase = true)) score += 15
            if (n.contains("male") || features.contains("male")) score += 30
            if (maleTokens.any { n.contains(it) }) score += 40
            score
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

    /** Short status line for the Settings screen (diagnostics for mute reports). */
    fun engineStatus(): String {
        val sb = StringBuilder()
        sb.append("ElevenLabs: ")
        sb.append(if (eleven.isConfigured) "configured" else "not configured")
        sb.append("   •   Piper: ")
        sb.append(if (piper.isReady) "ready" else "not ready")
        sb.append("   •   Android TTS: ")
        sb.append(
            if (androidReady.get()) "ready (${appliedLanguage.ifEmpty { "default" }})"
            else "not ready"
        )
        sb.append("\nLast engine: ")
        sb.append(if (lastEngine == "none") "—" else lastEngine)
        if (lastError.isNotEmpty()) {
            sb.append("\nLast error: ")
            sb.append(lastError)
        }
        return sb.toString()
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
        private val ENGLISH_MALE_TOKENS = listOf("-gbb-", "-gbd-", "-rjs-", "-end-", "-ene-", "-iom-", "-iol-", "-tpd-", "-aub-", "-aud-")
        private val HINDI_MALE_TOKENS = listOf("-hid-", "-hie-")
        private val FEMALE_VOICE_TOKENS = listOf("-gba-", "-gbc-", "-fis-", "-hia-", "-hic-", "-ena-", "-enc-", "-sfg-", "-tpf-", "-tpc-", "-iob-", "-tpe-")
    }
}

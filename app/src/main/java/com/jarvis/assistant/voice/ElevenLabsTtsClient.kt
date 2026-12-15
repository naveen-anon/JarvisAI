package com.jarvis.assistant.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import com.jarvis.assistant.BuildConfig
import com.jarvis.assistant.util.SettingsManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Cloud TTS via ElevenLabs — natural / cinematic Jarvis-style male voice.
 *
 * Free tier: https://elevenlabs.io → API key in local.properties as ELEVENLABS_API_KEY
 * Optional: ELEVENLABS_VOICE_ID (dashboard → Voices → copy ID)
 *
 * Strictly uses male voices (either selected in Settings, a non-female
 * BuildConfig override, or a male voice fetched from the account's /v1/voices).
 */
class ElevenLabsTtsClient(private val context: Context) {

    data class ElevenVoice(
        val id: String,
        val name: String,
        val description: String = "",
        val gender: String = "male"
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    @Volatile private var player: MediaPlayer? = null
    /** True from the moment a request starts until its audio begins playing. */
    private val pending = AtomicBoolean(false)

    @Volatile private var cachedAccountVoices: List<ElevenVoice>? = null
    @Volatile private var verifiedBuildVoiceId: String? = null
    @Volatile private var buildVoiceIsFemale: Boolean = false

    val isConfigured: Boolean
        get() = BuildConfig.ELEVENLABS_API_KEY.trim().isNotEmpty()

    private val apiKey: String
        get() = BuildConfig.ELEVENLABS_API_KEY.trim()

    private val settings = SettingsManager(context)

    /**
     * Resolve the active male voice ID:
     *  1. User-selected male voice in Settings (`settings.getElevenVoiceId()`).
     *  2. `BuildConfig.ELEVENLABS_VOICE_ID` only if it is not a known/detected female voice.
     *  3. Best available male voice from the account or [DEFAULT_VOICE_ID] (Daniel, UK male).
     */
    suspend fun resolveVoiceId(): String {
        val selected = settings.getElevenVoiceId().trim()
        if (selected.isNotEmpty()) {
            if (!isKnownFemaleVoiceId(selected)) {
                return selected
            }
            // Clear stale/female selection so JARVIS never uses a female voice
            settings.setElevenVoiceId("")
        }

        val override = BuildConfig.ELEVENLABS_VOICE_ID.trim()
        if (override.isNotEmpty() && !isKnownFemaleVoiceId(override)) {
            if (verifiedBuildVoiceId != override && isConfigured) {
                val all = fetchAllAccountVoicesInternal()
                if (all.isNotEmpty()) {
                    val males = filterMaleVoices(all)
                    if (males.isNotEmpty()) {
                        cachedAccountVoices = males
                    }
                    val match = all.firstOrNull { it.id == override }
                    verifiedBuildVoiceId = override
                    buildVoiceIsFemale = match?.gender?.equals("female", ignoreCase = true) == true
                    if (buildVoiceIsFemale) {
                        Log.w(TAG, "Ignoring female ELEVENLABS_VOICE_ID override ($override); switching to male voice")
                    }
                }
            }
            if (!buildVoiceIsFemale) {
                return override
            }
        }

        val cachedMale = cachedAccountVoices?.firstOrNull()
        if (cachedMale != null) return cachedMale.id

        return DEFAULT_VOICE_ID
    }

    /** Currently active non-female ElevenLabs voice ID for UI/status display. */
    fun getActiveVoiceId(): String {
        val selected = settings.getElevenVoiceId().trim()
        if (selected.isNotEmpty() && !isKnownFemaleVoiceId(selected)) return selected
        val override = BuildConfig.ELEVENLABS_VOICE_ID.trim()
        if (override.isNotEmpty() && !isKnownFemaleVoiceId(override) && !buildVoiceIsFemale) {
            return override
        }
        return cachedAccountVoices?.firstOrNull()?.id ?: DEFAULT_VOICE_ID
    }

    /** Display label for the currently active ElevenLabs voice model. */
    fun getActiveVoiceLabel(): String {
        val id = getActiveVoiceId()
        val known = (cachedAccountVoices.orEmpty() + PRESET_MALE_VOICES).firstOrNull { it.id == id }
        return if (known != null) "${known.name} (${known.id.take(8)}…)" else "Voice ID: $id"
    }

    /**
     * Fetch available male voices from the configured ElevenLabs account (`GET /v1/voices`).
     * Filters out any voice labeled female or matching known female voice IDs.
     */
    suspend fun fetchAccountMaleVoices(forceRefresh: Boolean = false): List<ElevenVoice> =
        withContext(Dispatchers.IO) {
            if (!isConfigured) return@withContext emptyList()
            if (!forceRefresh) {
                cachedAccountVoices?.let { if (it.isNotEmpty()) return@withContext it }
            }
            val all = fetchAllAccountVoicesInternal()
            val males = filterMaleVoices(all)
            if (males.isNotEmpty()) {
                cachedAccountVoices = males
            }
            males
        }

    private fun fetchAllAccountVoicesInternal(): List<ElevenVoice> {
        if (!isConfigured) return emptyList()
        return try {
            val request = Request.Builder()
                .url("$BASE_URL/voices")
                .addHeader("xi-api-key", apiKey)
                .addHeader("Accept", "application/json")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "ElevenLabs /voices HTTP ${response.code}")
                    return emptyList()
                }
                val raw = response.body?.string().orEmpty()
                if (raw.isEmpty()) return emptyList()
                val arr = JSONObject(raw).optJSONArray("voices") ?: return emptyList()
                val out = ArrayList<ElevenVoice>(arr.length())
                for (i in 0 until arr.length()) {
                    val v = arr.optJSONObject(i) ?: continue
                    val id = v.optString("voice_id").trim()
                    val name = v.optString("name").trim()
                    if (id.isEmpty() || name.isEmpty()) continue
                    val labels = v.optJSONObject("labels")
                    val gender = labels?.optString("gender", "")?.trim().orEmpty()
                    val accent = labels?.optString("accent", "")?.trim().orEmpty()
                    val desc = labels?.optString("description", "")?.trim().orEmpty()
                    val summary = listOf(accent, desc).filter { it.isNotEmpty() }.joinToString(" · ")
                    out.add(ElevenVoice(id = id, name = name, description = summary, gender = gender))
                }
                out
            }
        } catch (e: Exception) {
            Log.w(TAG, "fetchAllAccountVoicesInternal failed: ${e.message}")
            emptyList()
        }
    }

    private fun filterMaleVoices(all: List<ElevenVoice>): List<ElevenVoice> {
        if (all.isEmpty()) return emptyList()
        val presetIds = PRESET_MALE_VOICES.map { it.id }.toSet()
        val explicitMales = all.filter { v ->
            !isKnownFemaleVoiceId(v.id) &&
                !v.gender.equals("female", ignoreCase = true) &&
                (v.gender.equals("male", ignoreCase = true) || v.id in presetIds)
        }
        val pool = if (explicitMales.isNotEmpty()) {
            explicitMales
        } else {
            all.filter { !isKnownFemaleVoiceId(it.id) && !it.gender.equals("female", ignoreCase = true) }
        }
        // Prefer British / JARVIS-style male voices first
        return pool.sortedByDescending { v ->
            var score = 0
            if (v.id == DEFAULT_VOICE_ID) score += 20
            if (v.id in presetIds) score += 10
            if (v.description.contains("british", ignoreCase = true)) score += 8
            if (v.description.contains("deep", ignoreCase = true) ||
                v.description.contains("baritone", ignoreCase = true)
            ) score += 4
            score
        }
    }

    /**
     * Synthesize [text] and play. Returns true if audio started successfully.
     * Call from a background coroutine; playback is started on completion.
     */
    suspend fun speak(text: String): Boolean = withContext(Dispatchers.IO) {
        if (!isConfigured || text.isBlank()) return@withContext false
        val cleaned = text
            .replace("...", ", ")
            .replace(" — ", ", ")
            .replace(" – ", ", ")
            .trim()
        if (cleaned.isEmpty()) return@withContext false
        // Free tier: keep requests short
        val clipped = if (cleaned.length > 2500) cleaned.take(2500) else cleaned

        // Treat the network/synthesis window as "speaking" too, otherwise the wake
        // engine could re-arm during the request and hear the reply when it starts.
        pending.set(true)
        try {
            val primaryId = resolveVoiceId()
            val firstAttempt = synthesizeWithVoice(primaryId, clipped)
            if (firstAttempt.started) return@withContext true

            // If the configured voice ID was rejected (e.g. retired legacy voice on a 2026
            // free account, or invalid override), query /v1/voices for an active male voice
            // and retry once so we don't silently drop to robotic fallback.
            if (firstAttempt.httpCode in 400..499 && firstAttempt.httpCode != 401 && firstAttempt.httpCode != 429) {
                val accountMales = fetchAccountMaleVoices(forceRefresh = true)
                val fallback = accountMales.firstOrNull { it.id != primaryId }
                    ?: PRESET_MALE_VOICES.firstOrNull { it.id != primaryId }
                if (fallback != null) {
                    Log.i(TAG, "Retrying ElevenLabs with male voice ${fallback.name} (${fallback.id})")
                    val retry = synthesizeWithVoice(fallback.id, clipped)
                    if (retry.started) {
                        settings.setElevenVoiceId(fallback.id)
                        return@withContext true
                    }
                }
            }
            false
        } catch (e: Exception) {
            Log.e(TAG, "ElevenLabs speak failed: ${e.message}", e)
            false
        } finally {
            pending.set(false)
        }
    }

    private data class SynthResult(val started: Boolean, val httpCode: Int = 0)

    private suspend fun synthesizeWithVoice(vid: String, clipped: String): SynthResult {
        val bodyJson = JSONObject().apply {
            put("text", clipped)
            put("model_id", "eleven_multilingual_v2")
            put("voice_settings", JSONObject().apply {
                put("stability", 0.45)
                put("similarity_boost", 0.80)
                put("style", 0.15)
                put("use_speaker_boost", true)
            })
        }
        val request = Request.Builder()
            .url("$BASE_URL/text-to-speech/$vid")
            .addHeader("xi-api-key", apiKey)
            .addHeader("Accept", "audio/mpeg")
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA))
            .build()

        return client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                val err = response.body?.string()?.take(200) ?: ""
                Log.e(TAG, "ElevenLabs HTTP ${response.code} for voice $vid: $err")
                return SynthResult(false, response.code)
            }
            val bytes = response.body?.bytes() ?: return SynthResult(false, response.code)
            if (bytes.isEmpty()) return SynthResult(false, response.code)

            val cache = File(context.cacheDir, "jarvis_tts_el.mp3")
            cache.writeBytes(bytes)

            val started = withContext(Dispatchers.Main) {
                playFile(cache)
            }
            if (!started) {
                Log.e(TAG, "ElevenLabs audio could not be played — falling back to offline TTS")
                return SynthResult(false, response.code)
            }
            SynthResult(true, response.code)
        }
    }

    /** Plays the synthesized file. Returns false when playback did not start. */
    private fun playFile(file: File): Boolean {
        stop()
        return try {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener {
                try {
                    it.release()
                } catch (_: Exception) {
                }
                if (player === it) player = null
            }
            mp.setOnErrorListener { m, _, _ ->
                try {
                    m.release()
                } catch (_: Exception) {
                }
                if (player === m) player = null
                true
            }
            mp.prepare()
            player = mp
            mp.start()
            true
        } catch (e: Exception) {
            Log.e(TAG, "MediaPlayer failed: ${e.message}")
            player = null
            false
        }
    }

    /** True while a request is in flight or synthesized audio is still playing. */
    fun isPlaying(): Boolean = pending.get() || try {
        player?.isPlaying == true
    } catch (_: Exception) {
        false
    }

    fun stop() {
        try {
            player?.stop()
        } catch (_: Exception) {
        }
        try {
            player?.release()
        } catch (_: Exception) {
        }
        player = null
    }

    companion object {
        private const val TAG = "ElevenLabsTTS"
        private const val BASE_URL = "https://api.elevenlabs.io/v1"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

        /** Default JARVIS-style British male voice (Daniel). */
        const val DEFAULT_VOICE_ID = "onwK4e9ZLuTAKqWW03F9"

        /** Curated male ElevenLabs voices suitable for JARVIS. */
        val PRESET_MALE_VOICES: List<ElevenVoice> = listOf(
            ElevenVoice("onwK4e9ZLuTAKqWW03F9", "Daniel", "British · Steady & refined (Default)", "male"),
            ElevenVoice("6WwXjDDEMyNmFG95zycZ", "Eldrin", "British · Crisp baritone", "male"),
            ElevenVoice("JBFqnCBsd6RMkjVDRZzb", "George", "British · Warm storyteller", "male"),
            ElevenVoice("nPczCjzI2devNBz1zQrb", "Brian", "Deep · Resonant male", "male"),
            ElevenVoice("pNInz6obpgDQGcFmaJgB", "Adam", "Deep · Classic male", "male"),
            ElevenVoice("iP95p4xoKVk53GoZ742B", "Chris", "Natural · Conversational male", "male"),
            ElevenVoice("ErXwobaYiN019PkySvjV", "Antoni", "Calm · Well-rounded male", "male"),
            ElevenVoice("TxGEqnHWrfWFTfGW9XjX", "Josh", "Young · Deep male", "male")
        )

        /** Well-known premade female ElevenLabs voice IDs that must never be used. */
        private val KNOWN_FEMALE_VOICE_IDS = setOf(
            "21m00Tcm4TlvDq8ikWAM", // Rachel
            "AZnzlk1XvdvUeBnXmlld", // Domi
            "EXAVITQu4vr4xnSDxMaL", // Bella / Sarah
            "MF3mGyEYCl7XYWbV9V6O", // Elli
            "XB0fDUnXU5powFXDhCwa", // Charlotte
            "XrExE9yKIg1WjnnlVkGX", // Matilda
            "FGY2WhTYpPnrIDTdsKH5", // Laura
            "Xb7hH8MSUJpSbSDYk0k2", // Alice
            "pFZP5JQG7iQjIQuC4Bku", // Lily
            "cgSgspJ2msm6clMCkdW9", // Jessica
            "LcfcDJNUP1GQjkzn1xUU", // Emily
            "oWAxZDx7w5VEj9dCyTzz", // Grace
            "jBpfuIE2acCO8z3wKNLl", // Gigi
            "jsCqWAovK2LkecY7zXl4", // Freya
            "zrHiDhphv9ZnVXBqCLjz", // Mimi
            "piTKgcLEGmPE4e6mEKli", // Nicole
            "ThT5KcBeYPX3keUQqHPh", // Dorothy
            "z9fAnlkpzviPz146aGWa", // Glinda
            "pMsXgVXv3BLzUgSXRplE"  // Serena
        )

        fun isKnownFemaleVoiceId(id: String): Boolean = id.trim() in KNOWN_FEMALE_VOICE_IDS
    }
}

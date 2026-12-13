package com.jarvis.assistant.util

import android.content.Context

/**
 * Manages user preferences — voice, language, theme, background listen, etc.
 */
class SettingsManager(context: Context) {

    private val prefs = context.getSharedPreferences("jarvis_settings", Context.MODE_PRIVATE)

    // Voice
    fun getVoiceSpeed(): Float = prefs.getFloat("voice_speed", 1.0f)
    fun setVoiceSpeed(speed: Float) = prefs.edit().putFloat("voice_speed", speed).apply()

    fun getVoicePitch(): Float = prefs.getFloat("voice_pitch", 1.0f)
    fun setVoicePitch(pitch: Float) = prefs.edit().putFloat("voice_pitch", pitch).apply()

    fun getVoiceType(): String = prefs.getString("voice_type", "male") ?: "male"
    fun setVoiceType(type: String) = prefs.edit().putString("voice_type", type).apply()

    /** ElevenLabs premade male voice id selected in Settings (empty = default male). */
    fun getElevenVoiceId(): String = prefs.getString("eleven_voice_id", "") ?: ""
    fun setElevenVoiceId(id: String) = prefs.edit().putString("eleven_voice_id", id).apply()

    /** Last time we nudged the user to grant "Display over other apps" / accessibility. */
    fun getLaunchPermissionPromptAt(): Long = prefs.getLong("launch_perm_prompt_at", 0L)
    fun setLaunchPermissionPromptAt(ms: Long) =
        prefs.edit().putLong("launch_perm_prompt_at", ms).apply()

    /** Prefer ElevenLabs real human voice when online + API key set (default true). */
    fun getPreferCloudVoice(): Boolean = prefs.getBoolean("prefer_cloud_voice", true)
    fun setPreferCloudVoice(enabled: Boolean) =
        prefs.edit().putBoolean("prefer_cloud_voice", enabled).apply()

    // Language: "auto" | "en" | "hi" | "en-GB"
    fun getAssistantLanguage(): String = prefs.getString("assistant_lang", "auto") ?: "auto"
    fun setAssistantLanguage(lang: String) = prefs.edit().putString("assistant_lang", lang).apply()

    // UI
    fun getArcReactorColor(): String = prefs.getString("reactor_color", "#00E5FF") ?: "#00D4FF"
    fun setArcReactorColor(color: String) = prefs.edit().putString("reactor_color", color).apply()

    fun getGlowIntensity(): Float = prefs.getFloat("glow_intensity", 1.0f)
    fun setGlowIntensity(intensity: Float) = prefs.edit().putFloat("glow_intensity", intensity).apply()

    fun getTheme(): String = prefs.getString("theme", "dark") ?: "dark"
    fun setTheme(theme: String) = prefs.edit().putString("theme", theme).apply()

    // Behavior
    fun getSmartSuggestionsEnabled(): Boolean = prefs.getBoolean("smart_suggestions", true)
    fun setSmartSuggestionsEnabled(enabled: Boolean) =
        prefs.edit().putBoolean("smart_suggestions", enabled).apply()

    fun getMemoryRetentionDays(): Int = prefs.getInt("memory_days", 30)
    fun setMemoryRetentionDays(days: Int) = prefs.edit().putInt("memory_days", days).apply()

    fun getLastLocationUpdate(): Long = prefs.getLong("last_location_update", 0)
    fun setLastLocationUpdate(time: Long) = prefs.edit().putLong("last_location_update", time).apply()

    fun getLastWeatherUpdate(): Long = prefs.getLong("last_weather_update", 0)
    fun setLastWeatherUpdate(time: Long) = prefs.edit().putLong("last_weather_update", time).apply()

    fun getUserName(): String = prefs.getString("user_name", "User") ?: "User"
    fun setUserName(name: String) = prefs.edit().putString("user_name", name).apply()

    fun getUseShortAnswers(): Boolean = prefs.getBoolean("short_answers", false)
    fun setUseShortAnswers(use: Boolean) = prefs.edit().putBoolean("short_answers", use).apply()

    fun clear() = prefs.edit().clear().apply()

    fun getFirstLaunchTime(): Long {
        val t = prefs.getLong("first_launch_time", 0L)
        return if (t == 0L) {
            val now = System.currentTimeMillis()
            prefs.edit().putLong("first_launch_time", now).apply()
            now
        } else t
    }

    fun hasGivenFeedback(): Boolean = prefs.getBoolean("feedback_given", false)
    fun markFeedbackGiven() = prefs.edit().putBoolean("feedback_given", true).apply()

    // Background wake-word listening (must stay INSIDE the class)
    
    /** On-device / wake-word master switch (OpenWakeWord / Porcupine). */
    fun getWakeWordEnabled(): Boolean = prefs.getBoolean("wake_word", true)
    fun setWakeWordEnabled(v: Boolean) = prefs.edit().putBoolean("wake_word", v).apply()

    /** Wake-word score needed to fire (lower = more sensitive). HIGH 0.20 / MEDIUM 0.30 / LOW 0.45. */
    fun getWakeThreshold(): Float {
        // Older builds defaulted to 0.30, which false-triggered on TV/music/noise.
        // Raise that untouched default once to 0.40 (stricter → fewer false wakes).
        if (!prefs.getBoolean("wake_threshold_v2", false)) {
            val stored = prefs.getFloat("wake_threshold", 0.30f)
            val migrated = if (stored <= 0.31f) 0.40f else stored
            prefs.edit()
                .putFloat("wake_threshold", migrated)
                .putBoolean("wake_threshold_v2", true)
                .apply()
            return migrated
        }
        return prefs.getFloat("wake_threshold", 0.40f)
    }
    fun setWakeThreshold(v: Float) = prefs.edit().putFloat("wake_threshold", v).apply()

    /** Last thing JARVIS heard and replied — shown in Settings for quick diagnostics. */
    fun getLastCommandStatus(): String =
        prefs.getString("last_command_status", "No commands yet") ?: "No commands yet"
    fun setLastCommandStatus(s: String) {
        val clipped = if (s.length > 240) s.take(240) + "…" else s
        prefs.edit().putString("last_command_status", clipped).apply()
    }

    /** Human-readable wake engine state, written by the service, shown in Settings. */
    fun getWakeStatus(): String = prefs.getString("wake_status", "Not started yet") ?: "Not started yet"
    fun setWakeStatus(s: String) = prefs.edit().putString("wake_status", s).apply()

    /** When true the wake mic is released while the screen is off (no background listening). */
    fun getWakeScreenOnly(): Boolean = prefs.getBoolean("wake_screen_only", false)
    fun setWakeScreenOnly(v: Boolean) = prefs.edit().putBoolean("wake_screen_only", v).apply()

    /** Score + time of the most recent real wake trigger (helps spot false wakes). */
    fun getWakeLastFire(): String = prefs.getString("wake_last_fire", "") ?: ""
    fun setWakeLastFire(s: String) = prefs.edit().putString("wake_last_fire", s).apply()

    fun getBackgroundListen(): Boolean = prefs.getBoolean("background_listen", true)
    
    /** Google STT continuous "hey jarvis" — higher battery + more false wakes; off by default. */
    fun getSttContinuousWake(): Boolean = prefs.getBoolean("stt_continuous_wake", false)
    fun setSttContinuousWake(enabled: Boolean) =
        prefs.edit().putBoolean("stt_continuous_wake", enabled).apply()

    fun setBackgroundListen(enabled: Boolean) =
        prefs.edit().putBoolean("background_listen", enabled).apply()

    fun getActiveSuitId(): String = prefs.getString("active_suit_id", "mark_1") ?: "mark_1"
    fun setActiveSuitId(id: String) = prefs.edit().putString("active_suit_id", id).apply()
    fun getSystemMode(): String = prefs.getString("system_mode", "BALANCED") ?: "BALANCED"
    fun setSystemMode(mode: String) = prefs.edit().putString("system_mode", mode).apply()
    fun getSuitPrimaryColor(): String = prefs.getString("suit_primary", "#C41E3A") ?: "#C41E3A"
    fun setSuitPrimaryColor(color: String) = prefs.edit().putString("suit_primary", color).apply()
    fun getSuitSecondaryColor(): String = prefs.getString("suit_secondary", "#F5C518") ?: "#F5C518"
    fun setSuitSecondaryColor(color: String) = prefs.edit().putString("suit_secondary", color).apply()


    // Incoming call announcements (phone + WhatsApp)
    fun getAnnouncePhoneCalls(): Boolean = prefs.getBoolean("announce_phone_calls", true)
    fun setAnnouncePhoneCalls(enabled: Boolean) =
        prefs.edit().putBoolean("announce_phone_calls", enabled).apply()

    fun getAnnounceWhatsAppVoiceCalls(): Boolean = prefs.getBoolean("announce_wa_voice", true)
    fun setAnnounceWhatsAppVoiceCalls(enabled: Boolean) =
        prefs.edit().putBoolean("announce_wa_voice", enabled).apply()

    fun getAnnounceWhatsAppVideoCalls(): Boolean = prefs.getBoolean("announce_wa_video", true)
    fun setAnnounceWhatsAppVideoCalls(enabled: Boolean) =
        prefs.edit().putBoolean("announce_wa_video", enabled).apply()

    /** Master switch for app call announcements (WA / Telegram / Instagram / Snapchat). */
    fun getAnnounceAppCalls(): Boolean = prefs.getBoolean("announce_app_calls", true)
    fun setAnnounceAppCalls(enabled: Boolean) =
        prefs.edit().putBoolean("announce_app_calls", enabled).apply()

    /** Voice-call announce for Telegram / Instagram / Snapchat (WhatsApp has its own toggles). */
    fun getAnnounceVoiceCalls(): Boolean = prefs.getBoolean("announce_voice_calls", true)
    fun setAnnounceVoiceCalls(enabled: Boolean) =
        prefs.edit().putBoolean("announce_voice_calls", enabled).apply()

    /** Video-call announce for Telegram / Instagram / Snapchat. */
    fun getAnnounceVideoCalls(): Boolean = prefs.getBoolean("announce_video_calls", true)
    fun setAnnounceVideoCalls(enabled: Boolean) =
        prefs.edit().putBoolean("announce_video_calls", enabled).apply()

    fun getProactiveAlertsEnabled(): Boolean = prefs.getBoolean("proactive_alerts", true)
    fun setProactiveAlertsEnabled(enabled: Boolean) = prefs.edit().putBoolean("proactive_alerts", enabled).apply()
    fun getBatteryAlertThreshold(): Int = prefs.getInt("battery_alert_threshold", 20)
    fun setBatteryAlertThreshold(pct: Int) = prefs.edit().putInt("battery_alert_threshold", pct.coerceIn(5, 50)).apply()
    fun getCalendarAlertMinutes(): Int = prefs.getInt("calendar_alert_minutes", 15)
    fun setCalendarAlertMinutes(mins: Int) = prefs.edit().putInt("calendar_alert_minutes", mins.coerceIn(5, 60)).apply()


    fun getClapWakeEnabled(): Boolean = prefs.getBoolean("clap_wake", false)
    fun setClapWakeEnabled(v: Boolean) = prefs.edit().putBoolean("clap_wake", v).apply()
    fun getClapSensitivity(): Float = prefs.getFloat("clap_sensitivity", 1.6f)
    fun setClapSensitivity(v: Float) = prefs.edit().putFloat("clap_sensitivity", v).apply()


    fun setProactiveEnabled(enabled: Boolean) = prefs.edit().putBoolean("proactive_enabled", enabled).apply()
    fun getProactiveEnabled(): Boolean = prefs.getBoolean("proactive_enabled", true)

    fun setBriefSpeech(brief: Boolean) = prefs.edit().putBoolean("brief_speech", brief).apply()
    fun getBriefSpeech(): Boolean = prefs.getBoolean("brief_speech", false)


    fun getQuietHoursEnabled(): Boolean = prefs.getBoolean("quiet_hours_enabled", true)
    fun setQuietHoursEnabled(v: Boolean) = prefs.edit().putBoolean("quiet_hours_enabled", v).apply()
    fun getQuietStartHour(): Int = prefs.getInt("quiet_start_hour", 22)
    fun getQuietEndHour(): Int = prefs.getInt("quiet_end_hour", 7)
    fun setQuietHours(startHour: Int, endHour: Int) {
        prefs.edit().putInt("quiet_start_hour", startHour.coerceIn(0, 23))
            .putInt("quiet_end_hour", endHour.coerceIn(0, 23)).apply()
    }


    /** Dangerous: keeps Google STT mic open. Always default false. */
    fun getContinuousMicWake(): Boolean = prefs.getBoolean("continuous_mic_wake", false)
    fun setContinuousMicWake(v: Boolean) = prefs.edit().putBoolean("continuous_mic_wake", v).apply()

}

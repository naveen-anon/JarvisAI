package com.jarvis.assistant.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.jarvis.assistant.R

/**
 * Switchable launcher icons. Each icon is an <activity-alias> in the manifest
 * pointing at MainActivity; exactly one alias is enabled at a time.
 */
object AppIconManager {

    data class AppIcon(val id: String, val name: String, val alias: String, val previewRes: Int)

    private const val DEFAULT_ALIAS = "com.jarvis.assistant.IconAliasDefault"

    /** Default (original) icon — shown first in the picker. */
    val DEFAULT = AppIcon("default", "Original", DEFAULT_ALIAS, R.mipmap.ic_launcher)

    val PACK: List<AppIcon> = listOf(
        AppIcon("01", "Cyber Helmet", "com.jarvis.assistant.IconAlias01", R.drawable.ic_pack_prev_01),
        AppIcon("02", "Chrome J", "com.jarvis.assistant.IconAlias02", R.drawable.ic_pack_prev_02),
        AppIcon("03", "Voice Mic", "com.jarvis.assistant.IconAlias03", R.drawable.ic_pack_prev_03),
        AppIcon("04", "Robo Buddy", "com.jarvis.assistant.IconAlias04", R.drawable.ic_pack_prev_04),
        AppIcon("05", "Neural Brain", "com.jarvis.assistant.IconAlias05", R.drawable.ic_pack_prev_05),
        AppIcon("06", "Shadow Hacker", "com.jarvis.assistant.IconAlias06", R.drawable.ic_pack_prev_06),
        AppIcon("07", "Orbit J", "com.jarvis.assistant.IconAlias07", R.drawable.ic_pack_prev_07),
        AppIcon("08", "Fingerprint", "com.jarvis.assistant.IconAlias08", R.drawable.ic_pack_prev_08),
        AppIcon("09", "Royal Crown", "com.jarvis.assistant.IconAlias09", R.drawable.ic_pack_prev_09),
        AppIcon("10", "Neon J", "com.jarvis.assistant.IconAlias10", R.drawable.ic_pack_prev_10),
        AppIcon("11", "Cyber Helmet Pro", "com.jarvis.assistant.IconAlias11", R.drawable.ic_pack_prev_11),
        AppIcon("12", "Chrome J Pro", "com.jarvis.assistant.IconAlias12", R.drawable.ic_pack_prev_12),
        AppIcon("13", "Voice Mic Pro", "com.jarvis.assistant.IconAlias13", R.drawable.ic_pack_prev_13),
        AppIcon("14", "Stark Helmet", "com.jarvis.assistant.IconAlias14", R.drawable.ic_pack_prev_14),
        AppIcon("15", "Robo Buddy Pro", "com.jarvis.assistant.IconAlias15", R.drawable.ic_pack_prev_15),
        AppIcon("16", "Neural Brain Pro", "com.jarvis.assistant.IconAlias16", R.drawable.ic_pack_prev_16),
        AppIcon("17", "Shadow Hacker Pro", "com.jarvis.assistant.IconAlias17", R.drawable.ic_pack_prev_17),
        AppIcon("18", "Orbit J Pro", "com.jarvis.assistant.IconAlias18", R.drawable.ic_pack_prev_18),
        AppIcon("19", "Sound Wave", "com.jarvis.assistant.IconAlias19", R.drawable.ic_pack_prev_19),
        AppIcon("20", "Laurel Crown", "com.jarvis.assistant.IconAlias20", R.drawable.ic_pack_prev_20),
    )

    val ALL: List<AppIcon> = listOf(DEFAULT) + PACK

    private fun component(context: Context, alias: String) = ComponentName(context.packageName, alias)

    private fun isEnabled(context: Context, icon: AppIcon): Boolean {
        val state = context.packageManager.getComponentEnabledSetting(component(context, icon.alias))
        return when (state) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> icon.alias == DEFAULT_ALIAS
            else -> false
        }
    }

    fun current(context: Context): AppIcon =
        ALL.firstOrNull { isEnabled(context, it) } ?: DEFAULT

    /** Enables the chosen alias first, then disables the rest, so the app never vanishes from the launcher. */
    fun apply(context: Context, icon: AppIcon) {
        val pm = context.packageManager
        pm.setComponentEnabledSetting(
            component(context, icon.alias),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        ALL.filter { it.alias != icon.alias }.forEach {
            pm.setComponentEnabledSetting(
                component(context, it.alias),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
    }
}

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
        AppIcon("21", "Atom Orbit", "com.jarvis.assistant.IconAlias21", R.drawable.ic_pack_prev_21),
        AppIcon("22", "Neural Split", "com.jarvis.assistant.IconAlias22", R.drawable.ic_pack_prev_22),
        AppIcon("23", "Iron Helmet", "com.jarvis.assistant.IconAlias23", R.drawable.ic_pack_prev_23),
        AppIcon("24", "Cyber Cube", "com.jarvis.assistant.IconAlias24", R.drawable.ic_pack_prev_24),
        AppIcon("25", "Sound Sphere", "com.jarvis.assistant.IconAlias25", R.drawable.ic_pack_prev_25),
        AppIcon("26", "Shield Grid", "com.jarvis.assistant.IconAlias26", R.drawable.ic_pack_prev_26),
        AppIcon("27", "Cyber Eye", "com.jarvis.assistant.IconAlias27", R.drawable.ic_pack_prev_27),
        AppIcon("28", "World Link", "com.jarvis.assistant.IconAlias28", R.drawable.ic_pack_prev_28),
        AppIcon("29", "Radar Core", "com.jarvis.assistant.IconAlias29", R.drawable.ic_pack_prev_29),
        AppIcon("30", "Robo Pal", "com.jarvis.assistant.IconAlias30", R.drawable.ic_pack_prev_30),
        AppIcon("31", "Liquid Vortex", "com.jarvis.assistant.IconAlias31", R.drawable.ic_pack_prev_31),
        AppIcon("32", "Chrome Ring", "com.jarvis.assistant.IconAlias32", R.drawable.ic_pack_prev_32),
        AppIcon("33", "Circuit Profile", "com.jarvis.assistant.IconAlias33", R.drawable.ic_pack_prev_33),
        AppIcon("34", "Comet Blade", "com.jarvis.assistant.IconAlias34", R.drawable.ic_pack_prev_34),
        AppIcon("35", "Holo Pedestal", "com.jarvis.assistant.IconAlias35", R.drawable.ic_pack_prev_35),
        AppIcon("36", "Crystal Prism", "com.jarvis.assistant.IconAlias36", R.drawable.ic_pack_prev_36),
        AppIcon("37", "Saturn Orbit", "com.jarvis.assistant.IconAlias37", R.drawable.ic_pack_prev_37),
        AppIcon("38", "Phantom Hood", "com.jarvis.assistant.IconAlias38", R.drawable.ic_pack_prev_38),
        AppIcon("39", "Fingerprint ID", "com.jarvis.assistant.IconAlias39", R.drawable.ic_pack_prev_39),
        AppIcon("40", "Royal Crest", "com.jarvis.assistant.IconAlias40", R.drawable.ic_pack_prev_40),
        AppIcon("41", "Cyber Muse", "com.jarvis.assistant.IconAlias41", R.drawable.ic_pack_prev_41),
        AppIcon("42", "Swift Comet", "com.jarvis.assistant.IconAlias42", R.drawable.ic_pack_prev_42),
        AppIcon("43", "Globe Array", "com.jarvis.assistant.IconAlias43", R.drawable.ic_pack_prev_43),
        AppIcon("44", "Robo Assist", "com.jarvis.assistant.IconAlias44", R.drawable.ic_pack_prev_44),
        AppIcon("45", "Night Hood", "com.jarvis.assistant.IconAlias45", R.drawable.ic_pack_prev_45),
        AppIcon("46", "Voice Pulse", "com.jarvis.assistant.IconAlias46", R.drawable.ic_pack_prev_46),
        AppIcon("47", "Lockshield", "com.jarvis.assistant.IconAlias47", R.drawable.ic_pack_prev_47),
        AppIcon("48", "Mind Circuit", "com.jarvis.assistant.IconAlias48", R.drawable.ic_pack_prev_48),
        AppIcon("49", "Ringed World", "com.jarvis.assistant.IconAlias49", R.drawable.ic_pack_prev_49),
        AppIcon("50", "Winged Crown", "com.jarvis.assistant.IconAlias50", R.drawable.ic_pack_prev_50),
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

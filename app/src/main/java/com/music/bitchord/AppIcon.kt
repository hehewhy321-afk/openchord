package com.music.bitchord

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * Selectable home-screen launcher icons sourced from `assets/logos`.
 * `.LauncherDefault` is the Iridescent Glass Cassette icon and stays enabled
 * on fresh installs. Switching enables the chosen `<activity-alias>` and
 * disables the others cleanly.
 */
enum class AppIcon(val alias: String, val iconRes: Int, val labelRes: Int, val previewRes: Int? = null) {
    Default("LauncherDefault", R.mipmap.ic_launcher, R.string.app_icon_default, R.drawable.ic_icon_preview_default),
    Futuristic("LauncherFuturistic", R.mipmap.ic_launcher_futuristic, R.string.app_icon_futuristic, R.drawable.ic_icon_preview_futuristic),
    Glossy("LauncherGlossy", R.mipmap.ic_launcher_glossy, R.string.app_icon_glossy, R.drawable.ic_icon_preview_glossy),
    Crystal("LauncherCrystal", R.mipmap.ic_launcher_crystal, R.string.app_icon_crystal, R.drawable.ic_icon_preview_crystal),
    Retro("LauncherRetro", R.mipmap.ic_launcher_retro, R.string.app_icon_retro, R.drawable.ic_icon_preview_retro),
    ;

    private fun component(context: Context) =
        ComponentName(context.packageName, "com.music.bitchord.$alias")

    companion object {
        fun current(context: Context): AppIcon {
            val pm = context.packageManager
            for (icon in entries) {
                if (icon == Default) continue
                val state = pm.getComponentEnabledSetting(icon.component(context))
                if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) return icon
            }
            return Default
        }

        /**
         * Ensures at least the default OpenChord launcher alias is enabled when
         * upgrading from a build where every known alias ended up disabled.
         */
        fun ensureDefaultEnabled(context: Context) {
            val pm = context.packageManager
            val anyAlternateEnabled = entries.any { icon ->
                icon != Default &&
                    pm.getComponentEnabledSetting(icon.component(context)) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }
            val defaultComponent = Default.component(context)
            if (!anyAlternateEnabled &&
                pm.getComponentEnabledSetting(defaultComponent) ==
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            ) {
                pm.setComponentEnabledSetting(
                    defaultComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }

        /** Enables [icon]'s alias and disables every other launcher alias. */
        fun apply(context: Context, icon: AppIcon) {
            val pm = context.packageManager
            // Enable the target first so the launcher always sees an active entry.
            val target = icon.component(context)
            if (pm.getComponentEnabledSetting(target) != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                pm.setComponentEnabledSetting(
                    target,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
            for (other in entries) {
                if (other == icon) continue
                val comp = other.component(context)
                if (pm.getComponentEnabledSetting(comp) != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                    pm.setComponentEnabledSetting(
                        comp,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP,
                    )
                }
            }
        }
    }
}

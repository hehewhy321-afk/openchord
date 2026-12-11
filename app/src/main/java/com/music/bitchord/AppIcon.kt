package com.music.bitchord

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The home-screen icon. Only the main OpenChord launcher icon is offered;
 * `.LauncherDefault` stays as an `<activity-alias>` in the manifest so upgrades
 * from older versions that had an alternate alias enabled migrate cleanly back
 * to the default icon via [ensureDefaultEnabled].
 */
enum class AppIcon(val alias: String, val iconRes: Int, val labelRes: Int, val previewRes: Int? = null) {
    Default("LauncherDefault", R.mipmap.ic_launcher, R.string.app_icon_default);

    private fun component(context: Context) =
        ComponentName(context.packageName, "com.music.bitchord.$alias")

    companion object {
        fun current(@Suppress("UNUSED_PARAMETER") context: Context): AppIcon = Default

        /**
         * Re-enables the default OpenChord launcher alias when upgrading from a
         * build where the user had previously switched to a legacy alternate icon
         * (which explicitly disabled `.LauncherDefault` in PackageManager).
         */
        fun ensureDefaultEnabled(context: Context) {
            val pm = context.packageManager
            val defaultComponent = Default.component(context)
            if (pm.getComponentEnabledSetting(defaultComponent) ==
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            ) {
                pm.setComponentEnabledSetting(
                    defaultComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }

        /** Ensures [icon] is enabled in PackageManager. */
        fun apply(context: Context, icon: AppIcon) {
            val pm = context.packageManager
            val target = icon.component(context)
            if (pm.getComponentEnabledSetting(target) ==
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            ) {
                pm.setComponentEnabledSetting(
                    target,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }
}

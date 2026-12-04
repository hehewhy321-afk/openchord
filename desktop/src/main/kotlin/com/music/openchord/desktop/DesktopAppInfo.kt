package com.music.openchord.desktop

import java.util.Properties

/** Metadata for the OpenChord desktop application. */
object DesktopAppInfo {
    const val APP_NAME: String = "OpenChord"
    private const val FALLBACK_VERSION = "0.0.0"

    /** Returns the configured application version from the generated desktop resource. */
    fun versionName(): String {
        val stream = DesktopAppInfo::class.java.getResourceAsStream("/openchord-version.properties")
            ?: return FALLBACK_VERSION
        return stream.use { input ->
            Properties().apply { load(input) }
                .getProperty("versionName")
                ?.takeIf { it.isNotBlank() }
                ?: FALLBACK_VERSION
        }
    }
}

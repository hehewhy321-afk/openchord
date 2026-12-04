package com.music.openchord.desktop.platform

import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** Writes [content] to a sibling temp file and atomically replaces [file]. */
internal fun writeTextAtomically(file: Path, content: String) {
    val parent = file.parent
    if (parent != null) Files.createDirectories(parent)
    val tmp = file.resolveSibling("${file.fileName}.tmp")
    Files.writeString(tmp, content)
    try {
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    } catch (_: AtomicMoveNotSupportedException) {
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING)
    }
}

/**
 * Resolves platform-standard configuration, data, and cache directories for OpenChord Desktop.
 */
object DesktopPaths {
    private const val APP_DIR_NAME = "OpenChord"

    /**
     * Resolved storage directories for the desktop application.
     */
    data class Directories(
        val configDir: Path,
        val dataDir: Path,
        val cacheDir: Path,
    ) {
        /** Ensures all three directories exist on disk and returns `this`. */
        fun ensureCreated(): Directories = apply {
            Files.createDirectories(configDir)
            Files.createDirectories(dataDir)
            Files.createDirectories(cacheDir)
        }

        /** Default path for Android-compatible desktop settings JSON. */
        fun settingsFile(): Path = configDir.resolve("settings.json")
    }

    /**
     * Resolves directories purely from the given OS name, environment map, and user home directory.
     */
    fun resolve(
        osName: String = System.getProperty("os.name").orEmpty(),
        env: Map<String, String> = System.getenv(),
        userHome: String = System.getProperty("user.home").orEmpty(),
    ): Directories {
        val isWindows = osName.contains("windows", ignoreCase = true)
        return if (isWindows) {
            val appData = env["APPDATA"]?.takeIf { it.isNotBlank() }?.let(Path::of)
                ?: Path.of(userHome, "AppData", "Roaming")
            val localAppData = env["LOCALAPPDATA"]?.takeIf { it.isNotBlank() }?.let(Path::of)
                ?: Path.of(userHome, "AppData", "Local")
            Directories(
                configDir = appData.resolve(APP_DIR_NAME),
                dataDir = localAppData.resolve(APP_DIR_NAME),
                cacheDir = localAppData.resolve(APP_DIR_NAME).resolve("Cache"),
            )
        } else {
            val configHome = env["XDG_CONFIG_HOME"]?.takeIf { it.isNotBlank() }?.let(Path::of)
                ?: Path.of(userHome, ".config")
            val dataHome = env["XDG_DATA_HOME"]?.takeIf { it.isNotBlank() }?.let(Path::of)
                ?: Path.of(userHome, ".local", "share")
            val cacheHome = env["XDG_CACHE_HOME"]?.takeIf { it.isNotBlank() }?.let(Path::of)
                ?: Path.of(userHome, ".cache")
            Directories(
                configDir = configHome.resolve(APP_DIR_NAME),
                dataDir = dataHome.resolve(APP_DIR_NAME),
                cacheDir = cacheHome.resolve(APP_DIR_NAME),
            )
        }
    }

    /** Resolves directories for the current host OS and environment. */
    fun current(): Directories = resolve()
}

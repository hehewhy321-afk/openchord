package com.music.openchord.desktop.os

/**
 * Transport actions dispatched from OS media key and MPRIS integrations.
 */
data class MediaTransportCallbacks(
    val onPlay: () -> Unit,
    val onPause: () -> Unit,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onStop: () -> Unit = {},
    val onSeekOffsetUs: (Long) -> Unit = {},
)

/**
 * Abstraction for platform-specific OS media key and now-playing integrations.
 */
interface MediaKeysBridge : AutoCloseable {
    /** Starts listening for OS media transport events and publishing playback state. */
    fun start(callbacks: MediaTransportCallbacks)

    /** Publishes current track metadata and playback state to the OS integration. */
    fun updateNowPlaying(
        title: String,
        artist: String,
        album: String?,
        artUrl: String?,
        trackId: String,
        durationUs: Long,
        isPlaying: Boolean,
    )

    /** Publishes the current playback position in microseconds. */
    fun updatePosition(positionUs: Long)

    /** Releases any OS handles, bus registrations, or background threads. */
    override fun close()
}

/**
 * Inert [MediaKeysBridge] used on platforms without a native integration.
 */
object NoOpMediaKeysBridge : MediaKeysBridge {
    override fun start(callbacks: MediaTransportCallbacks) = Unit

    override fun updateNowPlaying(
        title: String,
        artist: String,
        album: String?,
        artUrl: String?,
        trackId: String,
        durationUs: Long,
        isPlaying: Boolean,
    ) = Unit

    override fun updatePosition(positionUs: Long) = Unit

    override fun close() = Unit
}

/**
 * Factory selecting the appropriate [MediaKeysBridge] for the host operating system.
 */
object PlatformMediaKeysBridge {
    /** Returns the platform bridge for [osName]. */
    fun create(osName: String = System.getProperty("os.name").orEmpty()): MediaKeysBridge =
        when {
            osName.contains("linux", ignoreCase = true) -> MprisService(osName = osName)
            osName.contains("windows", ignoreCase = true) -> SmtcBridge(osName = osName)
            else -> NoOpMediaKeysBridge
        }
}

package com.music.openchord.desktop.os

import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.types.Variant
import java.awt.GraphicsEnvironment

/**
 * D-Bus root MPRIS2 interface (`org.mpris.MediaPlayer2`).
 */
@DBusInterfaceName(MprisService.ROOT_INTERFACE)
interface MprisMediaPlayer2 : DBusInterface {
    @Suppress("FunctionName")
    fun Raise()

    @Suppress("FunctionName")
    fun Quit()
}

/**
 * D-Bus player MPRIS2 interface (`org.mpris.MediaPlayer2.Player`).
 */
@DBusInterfaceName(MprisService.PLAYER_INTERFACE)
interface MprisMediaPlayer2Player : DBusInterface {
    @Suppress("FunctionName")
    fun Next()

    @Suppress("FunctionName")
    fun Previous()

    @Suppress("FunctionName")
    fun Pause()

    @Suppress("FunctionName")
    fun PlayPause()

    @Suppress("FunctionName")
    fun Stop()

    @Suppress("FunctionName")
    fun Play()

    @Suppress("FunctionName")
    fun Seek(offsetUs: Long)

    @Suppress("FunctionName")
    fun SetPosition(trackId: DBusPath, positionUs: Long)

    @Suppress("FunctionName")
    fun OpenUri(uri: String)
}

/**
 * Linux MPRIS2 D-Bus media player service exported at `/org/mpris/MediaPlayer2`
 * under bus name `org.mpris.MediaPlayer2.openchord`.
 *
 * Gracefully degrades to a no-op when running on non-Linux hosts, in headless environments,
 * or when no D-Bus session bus is available.
 */
class MprisService(
    private val osName: String = System.getProperty("os.name").orEmpty(),
    private val isHeadless: () -> Boolean = { GraphicsEnvironment.isHeadless() },
) : MediaKeysBridge {

    internal val exportedObject: MprisExportedObject = MprisExportedObject()

    @Volatile
    private var connection: DBusConnection? = null

    override fun start(callbacks: MediaTransportCallbacks) {
        exportedObject.updateCallbacks(callbacks)
        if (!osName.contains("linux", ignoreCase = true) || isHeadless()) {
            return
        }
        if (connection != null) {
            return
        }
        try {
            val dbus = DBusConnectionBuilder.forSessionBus().build()
            dbus.exportObject(OBJECT_PATH, exportedObject)
            dbus.requestBusName(BUS_NAME)
            connection = dbus
        } catch (_: Throwable) {
            runCatching { connection?.disconnect() }
            connection = null
        }
    }

    override fun updateNowPlaying(
        title: String,
        artist: String,
        album: String?,
        artUrl: String?,
        trackId: String,
        durationUs: Long,
        isPlaying: Boolean,
    ) {
        val status = if (isPlaying) "Playing" else "Paused"
        val metadata = buildMetadataMap(
            title = title,
            artist = artist,
            album = album,
            artUrl = artUrl,
            trackId = trackId,
            durationUs = durationUs,
        )
        exportedObject.updateState(playbackStatus = status, metadata = metadata)

        val changed = linkedMapOf<String, Variant<*>>(
            "PlaybackStatus" to Variant(status),
            "Metadata" to Variant(metadata, "a{sv}"),
        )
        emitPropertiesChanged(PLAYER_INTERFACE, changed)
    }

    override fun updatePosition(positionUs: Long) {
        exportedObject.updatePosition(positionUs.coerceAtLeast(0L))
    }

    override fun close() {
        val active = connection
        connection = null
        if (active != null) {
            runCatching { active.unExportObject(OBJECT_PATH) }
            runCatching { active.releaseBusName(BUS_NAME) }
            runCatching { active.disconnect() }
        }
        exportedObject.updateCallbacks(null)
    }

    private fun emitPropertiesChanged(
        interfaceName: String,
        changed: Map<String, Variant<*>>,
    ) {
        val dbus = connection ?: return
        runCatching {
            dbus.sendMessage(
                Properties.PropertiesChanged(
                    OBJECT_PATH,
                    interfaceName,
                    changed,
                    emptyList(),
                ),
            )
        }
    }

    /**
     * Exported D-Bus object implementing `org.mpris.MediaPlayer2`,
     * `org.mpris.MediaPlayer2.Player`, and `org.freedesktop.DBus.Properties`.
     */
    internal class MprisExportedObject : MprisMediaPlayer2, MprisMediaPlayer2Player, Properties {
        private val lock = Any()

        @Volatile
        private var callbacks: MediaTransportCallbacks? = null

        private var playbackStatus: String = "Stopped"
        private var positionUs: Long = 0L
        private var metadata: Map<String, Variant<*>> = emptyMap()

        fun updateCallbacks(callbacks: MediaTransportCallbacks?) {
            this.callbacks = callbacks
        }

        fun updateState(playbackStatus: String, metadata: Map<String, Variant<*>>) {
            synchronized(lock) {
                this.playbackStatus = playbackStatus
                this.metadata = metadata
            }
        }

        fun updatePosition(positionUs: Long) {
            synchronized(lock) {
                this.positionUs = positionUs
            }
        }

        override fun getObjectPath(): String = OBJECT_PATH

        override fun isRemote(): Boolean = false

        override fun Raise() = Unit

        override fun Quit() = Unit

        override fun Next() {
            callbacks?.onNext?.invoke()
        }

        override fun Previous() {
            callbacks?.onPrevious?.invoke()
        }

        override fun Pause() {
            callbacks?.onPause?.invoke()
        }

        override fun PlayPause() {
            callbacks?.onPlayPause?.invoke()
        }

        override fun Stop() {
            callbacks?.onStop?.invoke()
        }

        override fun Play() {
            callbacks?.onPlay?.invoke()
        }

        override fun Seek(offsetUs: Long) {
            callbacks?.onSeekOffsetUs?.invoke(offsetUs)
        }

        override fun SetPosition(trackId: DBusPath, positionUs: Long) {
            val delta = synchronized(lock) { positionUs - this.positionUs }
            callbacks?.onSeekOffsetUs?.invoke(delta)
        }

        override fun OpenUri(uri: String) = Unit

        @Suppress("UNCHECKED_CAST")
        override fun <A> Get(interfaceName: String, propertyName: String): A =
            GetAll(interfaceName)[propertyName]?.value as A

        override fun <A> Set(interfaceName: String, propertyName: String, value: A) = Unit

        override fun GetAll(interfaceName: String): Map<String, Variant<*>> =
            when (interfaceName) {
                ROOT_INTERFACE -> buildRootProperties()
                PLAYER_INTERFACE -> synchronized(lock) {
                    buildPlayerProperties(
                        playbackStatus = playbackStatus,
                        positionUs = positionUs,
                        metadata = metadata,
                    )
                }
                else -> emptyMap()
            }
    }

    companion object {
        const val BUS_NAME: String = "org.mpris.MediaPlayer2.openchord"
        const val OBJECT_PATH: String = "/org/mpris/MediaPlayer2"
        const val ROOT_INTERFACE: String = "org.mpris.MediaPlayer2"
        const val PLAYER_INTERFACE: String = "org.mpris.MediaPlayer2.Player"

        /** Sanitizes [trackId] into a valid D-Bus object path segment. */
        internal fun sanitizeTrackId(trackId: String): String =
            trackId
                .replace(Regex("[^A-Za-z0-9_]"), "_")
                .trim('_')
                .ifEmpty { "unknown" }

        /** Builds an MPRIS2 `Metadata` property dictionary (`a{sv}`). */
        internal fun buildMetadataMap(
            title: String,
            artist: String,
            album: String?,
            artUrl: String?,
            trackId: String,
            durationUs: Long,
        ): Map<String, Variant<*>> = buildMap {
            val safeTrackPath = "/org/mpris/MediaPlayer2/Track/${sanitizeTrackId(trackId)}"
            put("mpris:trackid", Variant(DBusPath(safeTrackPath)))
            put("mpris:length", Variant(durationUs.coerceAtLeast(0L)))
            put("xesam:title", Variant(title))
            put("xesam:artist", Variant(listOf(artist), "as"))
            if (!album.isNullOrBlank()) {
                put("xesam:album", Variant(album))
            }
            if (!artUrl.isNullOrBlank()) {
                put("mpris:artUrl", Variant(artUrl))
            }
        }

        /** Builds properties for `org.mpris.MediaPlayer2`. */
        internal fun buildRootProperties(): Map<String, Variant<*>> = mapOf(
            "CanQuit" to Variant(false),
            "CanRaise" to Variant(false),
            "HasTrackList" to Variant(false),
            "Identity" to Variant("OpenChord"),
            "DesktopEntry" to Variant("openchord"),
            "SupportedUriSchemes" to Variant(emptyList<String>(), "as"),
            "SupportedMimeTypes" to Variant(emptyList<String>(), "as"),
        )

        /** Builds properties for `org.mpris.MediaPlayer2.Player`. */
        internal fun buildPlayerProperties(
            playbackStatus: String,
            positionUs: Long,
            metadata: Map<String, Variant<*>>,
        ): Map<String, Variant<*>> = mapOf(
            "PlaybackStatus" to Variant(playbackStatus),
            "LoopStatus" to Variant("None"),
            "Rate" to Variant(1.0),
            "Shuffle" to Variant(false),
            "Metadata" to Variant(metadata, "a{sv}"),
            "Volume" to Variant(1.0),
            "Position" to Variant(positionUs.coerceAtLeast(0L)),
            "MinimumRate" to Variant(1.0),
            "MaximumRate" to Variant(1.0),
            "CanGoNext" to Variant(true),
            "CanGoPrevious" to Variant(true),
            "CanPlay" to Variant(true),
            "CanPause" to Variant(true),
            "CanSeek" to Variant(true),
            "CanControl" to Variant(true),
        )
    }
}

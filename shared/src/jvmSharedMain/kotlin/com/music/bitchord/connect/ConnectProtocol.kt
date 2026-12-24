package com.music.bitchord.connect

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * OpenChord Connect: the phone and desktop apps on the same network, one
 * playing and the other acting as its remote. Wire-compatible with BitChord
 * Connect v1 (`shared/src/connect/protocol.ts`).
 *
 * The phone listens (a WebSocket at [PATH] on [DEFAULT_PORT], advertised as
 * [SERVICE_TYPE]) and the desktop dials, because phones have no inbound
 * firewall while PCs on hotspots/USB tethers usually do.
 */
object ConnectProtocol {
    const val VERSION = 1
    const val SERVICE_TYPE = "_openchord._tcp"
    const val LEGACY_SERVICE_TYPE = "_bitchord._tcp"
    const val DEFAULT_PORT = 47231
    const val PATH = "/connect"

    /** Tracks either side sends ahead of the playing one; a queue past it is cut. */
    const val QUEUE_AHEAD = 150
    /** And behind it, so "previous" has somewhere to go. */
    const val QUEUE_BEHIND = 20

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        classDiscriminator = "t"
    }

    object RepeatMode {
        const val OFF = "off"
        const val ALL = "all"
        const val ONE = "one"
    }
}

/** A peer device this installation paired with, and the key the two share. */
@Serializable
data class PairedDevice(
    val id: String,
    val name: String,
    val platform: String,
    val form: String,
    /** Base64 of [ConnectCrypto.pairingKey]. */
    val key: String,
    val pairedAt: Long,
    /** Optional last-known address for fast reconnect (desktop side). */
    val lastHost: String? = null,
    val lastPort: Int? = null,
)

@Serializable
sealed interface ConnectMessage

@Serializable
@SerialName("hello")
data class Hello(
    val v: Int = ConnectProtocol.VERSION,
    val id: String,
    val name: String,
    /** android, windows, macos, linux. */
    val platform: String,
    /** phone, tablet, laptop, desktop. */
    val form: String,
    val app: String = "",
    /** Base64, [ConnectCrypto.NONCE_BYTES] bytes. */
    val nonce: String,
    /** Listener only: whether it holds a pairing key for the dialler. */
    val known: Boolean? = null,
) : ConnectMessage

@Serializable
@SerialName("pair")
data class PairOffer(
    /** Base64 X9.62 uncompressed P-256 point. */
    val pub: String,
) : ConnectMessage

@Serializable
@SerialName("ready")
data class Ready(val name: String? = null) : ConnectMessage

@Serializable
@SerialName("error")
data class ConnectError(
    /** declined, busy, version, unplayable, unpaired. */
    val code: String,
    val message: String? = null,
) : ConnectMessage

@Serializable
@SerialName("ping")
data class Ping(val at: Long) : ConnectMessage

@Serializable
@SerialName("pong")
data class Pong(val at: Long) : ConnectMessage

/** A track either side can play: [id] is a YouTube video id when the peer plays it. */
@Serializable
data class ConnectTrack(
    val id: String,
    val title: String,
    val artist: String = "",
    val artistId: String? = null,
    val album: String? = null,
    val albumId: String? = null,
    val durationMs: Long? = null,
    val thumbnail: String? = null,
    val explicit: Boolean = false,
    val video: Boolean = false,
)

@Serializable
@SerialName("state")
data class State(
    /** Something is loaded and this device is the one playing it. */
    val active: Boolean,
    val playing: Boolean,
    val buffering: Boolean = false,
    /** It played the last track and stopped. */
    val ended: Boolean = false,
    val track: ConnectTrack? = null,
    /** As of the moment the frame was sent. */
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    /** 0..1. */
    val volume: Float = 1f,
    /** off, all, one. */
    val repeat: String = ConnectProtocol.RepeatMode.OFF,
    val shuffle: Boolean = false,
    /** How fast the track's own clock runs (1 normally, varies during automix). */
    val rate: Float = 1f,
) : ConnectMessage

@Serializable
@SerialName("queue")
data class Queue(
    /** A window of the queue: [index] is the playing track's place in it. */
    val tracks: List<ConnectTrack>,
    val index: Int,
) : ConnectMessage

/** "Play this here": the sender stops being the speaker and becomes the remote. */
@Serializable
@SerialName("load")
data class Load(
    val tracks: List<ConnectTrack>,
    val index: Int,
    val positionMs: Long,
    val playing: Boolean,
    val repeat: String = ConnectProtocol.RepeatMode.OFF,
    val shuffle: Boolean = false,
) : ConnectMessage

@Serializable
@SerialName("control")
data class Control(
    /**
     * play, pause, toggle, seek, next, previous, jump, volume, mute, repeat, shuffle, autoplay, stop;
     * sync: change nothing, only report State and Queue now.
     */
    val action: String,
    val positionMs: Long? = null,
    /** jump: the track to move to, by id, as the last [Queue] listed it. */
    val id: String? = null,
    /** jump: its place in that [Queue], to tell repeats of one track apart. */
    val index: Int? = null,
    /** volume: 0..1. */
    val volume: Float? = null,
    /** mute: true or false. */
    val muted: Boolean? = null,
    /** repeat: off, all, one. */
    val repeat: String? = null,
    /** shuffle: on or off. */
    val shuffle: Boolean? = null,
    /** autoplay: on or off. */
    val autoplay: Boolean? = null,
) : ConnectMessage

/** The sender has taken the music back; the receiver stops being the speaker. */
@Serializable
@SerialName("release")
data class Release(val stop: Boolean = true) : ConnectMessage

@Serializable
@SerialName("device")
data class DeviceInfo(val name: String) : ConnectMessage

/** Ask for the other side's addons; answered with [Addons]. */
@Serializable
@SerialName("addonsRequest")
data object AddonsRequest : ConnectMessage

@Serializable
data class ConnectAddon(
    /** The addon's base URL, which can carry its user's token: only ever sent sealed. */
    val url: String,
    val name: String,
    /** addon, module: a module only the phone can run. */
    val kind: String = "addon",
)

@Serializable
@SerialName("addons")
data class Addons(val addons: List<ConnectAddon>) : ConnectMessage

/** A song liked or unliked on one device, so the other's star follows at once. */
@Serializable
@SerialName("favorite")
data class Favorite(val id: String, val liked: Boolean) : ConnectMessage

@Serializable
@SerialName("lyricsRequest")
data class LyricsRequest(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val album: String? = null,
) : ConnectMessage

@Serializable
@SerialName("lyrics")
data class LyricsAnswer(
    val id: String,
    val found: Boolean,
    val source: String? = null,
    val label: String? = null,
    val lines: List<WireLyricLine> = emptyList(),
) : ConnectMessage

@Serializable
data class WireSyllable(val startMs: Long, val endMs: Long, val startChar: Int, val endChar: Int)

@Serializable
data class WireLyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val syllables: List<WireSyllable> = emptyList(),
)

@Serializable
data class WireLyricLine(
    val timeMs: Long,
    val text: String,
    val words: List<WireLyricWord> = emptyList(),
    val sungUntilMs: Long? = null,
    val background: WireLyricLine? = null,
    /** start or end. */
    val alignment: String = "start",
)

/** "3:45" or "1:02:03" to milliseconds. */
fun parseConnectDurationMs(text: String): Long? {
    val parts = text.trim().split(':').map { it.toLongOrNull() ?: return null }
    if (parts.isEmpty() || parts.size > 3) return null
    return parts.fold(0L) { acc, n -> acc * 60 + n } * 1000
}

fun formatConnectDuration(ms: Long): String {
    val total = (ms.coerceAtLeast(0L)) / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** A YouTube video id: the only kind of track a peer can play by itself. */
fun isPortableConnectTrackId(id: String): Boolean = Regex("^[A-Za-z0-9_-]{11}$").matches(id)

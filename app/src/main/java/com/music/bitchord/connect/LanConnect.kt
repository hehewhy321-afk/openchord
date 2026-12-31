package com.music.bitchord.connect

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import android.widget.Toast
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.music.bitchord.BuildConfig
import com.music.bitchord.R
import com.music.bitchord.data.LikeState
import com.music.bitchord.data.lyrics.LyricAlignment
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.playback.PlaybackService
import com.music.bitchord.playback.QueueShuffle
import com.music.bitchord.playback.cast.CastController
import com.music.bitchord.playback.cast.RemoteSpeaker
import com.music.bitchord.playback.playSongs
import com.music.bitchord.playback.toSong
import com.music.bitchord.playback.toggleAutoplay
import com.music.bitchord.playback.toggleShuffle
import com.music.bitchord.wear.WearBridge
import io.ktor.server.application.install
import io.ktor.server.cio.CIO
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.routing.routing
import io.ktor.server.websocket.DefaultWebSocketServerSession
import io.ktor.server.websocket.WebSockets
import io.ktor.server.websocket.pingPeriod
import io.ktor.server.websocket.timeout
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readBytes
import io.ktor.websocket.readText
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.security.interfaces.ECPublicKey
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * OpenChord Connect on Android: advertises `_openchord._tcp`, listens on port
 * `47231` (or fallback ephemeral port) at `/connect`, pairs via P-256 ECDH with
 * 6-digit code confirmation, and supports encrypted remote control + queue
 * handoff with OpenChord Desktop (and BitChord-PC).
 */
object LanConnect {
    private const val TAG = "OpenChordConnect"
    private const val PUBLISH_TICK_MS = 250L
    private const val DRIFT_MS = 250L
    private const val FOLLOW_DELAY_MS = 400L

    data class Peer(
        val id: String,
        val name: String,
        val platform: String,
        val form: String,
        val state: State? = null,
        val stateAt: Long = 0L,
        val queue: Queue? = null,
        val addons: List<ConnectAddon>? = null,
    ) {
        fun positionNow(): Long {
            val s = state ?: return 0L
            if (!s.playing || s.buffering) return s.positionMs
            val ran = SystemClock.elapsedRealtime() - stateAt
            return (s.positionMs + ran).let { if (s.durationMs > 0) it.coerceAtMost(s.durationMs) else it }
        }
    }

    data class PairingRequest(val name: String, val platform: String, val form: String, val code: String)

    private val _peers = MutableStateFlow<List<Peer>>(emptyList())
    val peers: StateFlow<List<Peer>> = _peers.asStateFlow()

    private val _pairing = MutableStateFlow<PairingRequest?>(null)
    val pairing: StateFlow<PairingRequest?> = _pairing.asStateFlow()

    private val _paired = MutableStateFlow<List<PairedDevice>>(emptyList())
    val paired: StateFlow<List<PairedDevice>> = _paired.asStateFlow()

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _name = MutableStateFlow("")
    val name: StateFlow<String> = _name.asStateFlow()

    private val _speakerPeer = MutableStateFlow<String?>(null)
    val speakerPeer: StateFlow<String?> = _speakerPeer.asStateFlow()

    private val _speakerVolume = MutableStateFlow<Float?>(null)
    val speakerVolume: StateFlow<Float?> = _speakerVolume.asStateFlow()

    private val _serverPort = MutableStateFlow<Int?>(null)
    val serverPort: StateFlow<Int?> = _serverPort.asStateFlow()

    private val _dismissedHandoffs = MutableStateFlow<Set<String>>(emptySet())
    val dismissedHandoffs: StateFlow<Set<String>> = _dismissedHandoffs.asStateFlow()

    fun dismissHandoff(key: String) {
        _dismissedHandoffs.update { it + key }
    }

    /** Takes playback over from a connected PC peer at its exact interpolated position. */
    fun takeOverFromPeer(peerId: String): Boolean {
        val peer = _peers.value.firstOrNull { it.id == peerId } ?: return false
        val state = peer.state ?: return false
        val activeTrack = state.track
        val tracks = peer.queue?.tracks?.filter { isPortableConnectTrackId(it.id) }?.takeIf { it.isNotEmpty() }
            ?: activeTrack?.takeIf { isPortableConnectTrackId(it.id) }?.let { listOf(it) }
            ?: return false
        val idx = when {
            peer.queue != null && peer.queue.index in tracks.indices && (activeTrack == null || tracks[peer.queue.index].id == activeTrack.id) -> peer.queue.index
            activeTrack != null -> tracks.indexOfFirst { it.id == activeTrack.id }.takeIf { it >= 0 } ?: 0
            else -> 0
        }
        val posMs = peer.positionNow().coerceAtLeast(0L)
        val songs = tracks.map { it.toSong() }
        if (speaker?.active == true) speaker?.stop(resumeHere = false)
        if (CastController.state.value.casting) CastController.disconnect(resumeHere = false)
        if (WearBridge.watchOutput.value.active) WearBridge.leaveWatchOutput()
        withController { c ->
            scope.launch(Dispatchers.Main) {
                c.repeatMode = repeatToPlayer(state.repeat)
                c.playSongs(songs, idx.coerceIn(songs.indices))
                c.seekTo(c.currentMediaItemIndex, posMs)
                c.play()
                publishNow()
            }
        }
        sessions[peerId]?.send(Release(stop = true))
        toast(app.getString(R.string.connect_now_playing_here, peer.name))
        return true
    }

    private lateinit var app: Context
    private var store: ConnectStore? = null
    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, error ->
            Log.w(TAG, "connect background error: ${error.message}")
        },
    )
    private val main = Handler(Looper.getMainLooper())

    private var server: EmbeddedServer<*, *>? = null
    private var port = 0
    private var nsdListener: NsdManager.RegistrationListener? = null
    private val sessions = ConcurrentHashMap<String, Session>()
    private var pairingDecision: CompletableDeferred<Boolean>? = null
    private var mutedBefore = false
    private var volumeBeforeMute = 1f

    private var speaker: PcSpeaker? = null

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        store = ConnectStore.open(app)
        val s = store
        if (s == null) {
            Log.w(TAG, "no secure storage for pairing keys; Connect stays off")
            return
        }
        _name.value = s.customName ?: ConnectStore.systemName(app)
        _paired.value = s.paired()
        if (s.enabled) start()
    }

    fun setEnabled(on: Boolean) {
        val s = store ?: return
        s.enabled = on
        if (on) start() else stop()
    }

    fun rename(name: String?) {
        val s = store ?: return
        s.customName = name
        _name.value = s.customName ?: ConnectStore.systemName(app)
        sessions.values.forEach { it.send(DeviceInfo(_name.value)) }
        if (_enabled.value) {
            unregisterNsd()
            registerNsd()
        }
    }

    fun forget(id: String) {
        val s = store ?: return
        s.forget(id)
        _paired.value = s.paired()
        sessions[id]?.close("forgotten")
    }

    fun acceptPairing() = decidePairing(true)
    fun declinePairing() = decidePairing(false)

    private fun decidePairing(accept: Boolean) {
        pairingDecision?.complete(accept)
    }

    fun createSpeaker(
        localPlayer: () -> ExoPlayer?,
        onChanged: () -> Unit,
    ): RemoteSpeaker = PcSpeaker(
        localPlayer = localPlayer,
        send = { peer, message -> sessions[peer]?.send(message) != null },
        notPortable = { peer ->
            val name = _peers.value.firstOrNull { it.id == peer }?.name ?: "PC"
            toast(app.getString(R.string.connect_track_not_portable, name))
        },
        onChanged = {
            val active = speaker?.takeIf { it.active }
            _speakerPeer.value = active?.peerId
            _speakerVolume.value = active?.let { it.deviceVolume / 100f }
            onChanged()
        },
    ).also { speaker = it }

    fun releaseSpeaker() {
        speaker?.takeIf { it.active }?.stop(resumeHere = false)
        speaker = null
        _speakerPeer.value = null
        _speakerVolume.value = null
    }

    fun selectPeer(id: String) {
        if (speaker?.peerId == id && speaker?.active == true) return
        if (CastController.state.value.casting) CastController.disconnect(resumeHere = false)
        if (WearBridge.watchOutput.value.active) WearBridge.leaveWatchOutput()
        val s = speaker
        if (s == null) {
            withController { main.post { speaker?.start(id) } }
            return
        }
        s.start(id)
    }

    fun leavePeer(resumeHere: Boolean = true) {
        speaker?.takeIf { it.active }?.stop(resumeHere)
    }

    fun setPeerVolume(fraction: Float) {
        speaker?.takeIf { it.active }?.setVolume(fraction)
    }

    private suspend fun answerLyrics(from: String, request: LyricsRequest) {
        if (!isPortableConnectTrackId(request.id)) return
        val result = runCatching {
            LyricsRepository.lyrics(
                videoId = request.id,
                title = request.title,
                artist = request.artist,
                durationMs = request.durationMs,
                album = request.album,
                sources = AppSettings.lyricsSources.value,
                order = AppSettings.lyricsSourceOrder.value,
                prioritizeSyllableSync = AppSettings.prioritizeSyllableSync.value,
            )
        }.getOrNull()
        val answer = if (result == null || result.lines.isEmpty()) {
            LyricsAnswer(request.id, found = false)
        } else {
            LyricsAnswer(
                id = request.id,
                found = true,
                source = DESKTOP_SOURCE_IDS[result.source],
                label = result.source.label,
                lines = result.lines.map { it.toWire() },
            )
        }
        sessions[from]?.send(answer)
    }

    private val DESKTOP_SOURCE_IDS = mapOf(
        LyricsSource.LRC_RED to "lrc-red",
        LyricsSource.BINI_LYRICS to "bini",
        LyricsSource.BETTER_LYRICS to "better-lyrics",
        LyricsSource.BETTER_LYRICS_PORTATO to "better-lyrics-portato",
        LyricsSource.LYRICS_PLUS to "lyrics-plus",
        LyricsSource.UNISON to "unison",
        LyricsSource.YOUTUBE_TRANSCRIPT to "youtube-captions",
        LyricsSource.YOUTUBE_MUSIC to "youtube-music",
        LyricsSource.KUGOU to "kugou",
        LyricsSource.LRCLIB to "lrclib",
        LyricsSource.GENIUS to "genius",
    )

    private fun LyricLine.toWire(): WireLyricLine = WireLyricLine(
        timeMs = timeMs,
        text = text,
        words = words.map { word ->
            WireLyricWord(
                word.startMs,
                word.endMs,
                word.text,
                word.syllables.map { WireSyllable(it.startMs, it.endMs, it.startChar, it.endChar) },
            )
        },
        sungUntilMs = sungUntilMs,
        background = background?.toWire(),
        alignment = if (alignment == LyricAlignment.End) "end" else "start",
    )

    fun announceLike(videoId: String, status: LikeStatus) {
        if (!isPortableConnectTrackId(videoId)) return
        val message = Favorite(videoId, status == LikeStatus.LIKE)
        sessions.values.forEach { it.send(message) }
    }

    private fun localAddons(): List<ConnectAddon> =
        SourceRegistry.configs.value
            .filter { it.baseUrl.isNotBlank() }
            .mapNotNull { config ->
                val kind = when (config.kind) {
                    SourceKind.ADDON -> "addon"
                    SourceKind.CUSTOM_MODULE, SourceKind.MODULE -> "module"
                    else -> return@mapNotNull null
                }
                val name = config.label.ifBlank { runCatching { URI(config.baseUrl).host }.getOrNull().orEmpty() }
                ConnectAddon(url = config.baseUrl, name = name.ifBlank { config.kind.label }, kind = kind)
            }

    fun hasAddon(url: String): Boolean = SourceRegistry.duplicateOf(url) != null

    fun installAddon(addon: ConnectAddon) {
        scope.launch {
            if (SourceRegistry.duplicateOf(addon.url) != null) {
                return@launch toast(app.getString(R.string.connect_addon_already, addon.name))
            }
            SourceRegistry.identify(addon.url)
                .onSuccess { config ->
                    withContext(Dispatchers.Main) { SourceRegistry.add(config) }
                    toast(app.getString(R.string.connect_addon_added, addon.name))
                }
                .onFailure { toast(app.getString(R.string.connect_addon_failed, addon.name)) }
        }
    }

    // ---- Server ---------------------------------------------------------------------

    private fun isPortAvailable(candidate: Int): Boolean =
        runCatching {
            ServerSocket().use { socket ->
                socket.reuseAddress = false
                socket.bind(java.net.InetSocketAddress(InetAddress.getByName("0.0.0.0"), candidate), 1)
                true
            }
        }.getOrDefault(false)

    private fun start() {
        if (server != null) return
        _enabled.value = true
        scope.launch {
            val candidates = buildList {
                if (isPortAvailable(ConnectProtocol.DEFAULT_PORT)) {
                    add(ConnectProtocol.DEFAULT_PORT)
                }
                add(0)
            }
            val started = candidates.firstNotNullOfOrNull { candidate ->
                runCatching {
                    embeddedServer(CIO, port = candidate, host = "0.0.0.0") {
                        install(WebSockets) {
                            pingPeriod = 10.seconds
                            timeout = 25.seconds
                            maxFrameSize = 2L * 1024 * 1024
                        }
                        routing {
                            webSocket(ConnectProtocol.PATH) {
                                runCatching { handle(this) }
                                    .onFailure {
                                        if (it is CancellationException) throw it
                                        Log.d(TAG, "session ended: ${it.message}")
                                    }
                            }
                        }
                    }.also { it.start(wait = false) }
                }.onFailure { Log.w(TAG, "port $candidate: ${it.message}") }.getOrNull()
            }
            if (started == null) {
                _enabled.value = false
                _serverPort.value = null
                return@launch
            }
            server = started
            port = started.engine.resolvedConnectors().firstOrNull()?.port ?: ConnectProtocol.DEFAULT_PORT
            _serverPort.value = port
            Log.i(TAG, "listening on $port")
            withContext(Dispatchers.Main) { registerNsd() }
        }
    }

    private fun stop() {
        _enabled.value = false
        _serverPort.value = null
        unregisterNsd()
        sessions.values.forEach { it.close("off") }
        val s = server
        server = null
        scope.launch { s?.stop(500, 1500) }
        main.post { leavePeer(resumeHere = false) }
    }

    private fun registerNsd() {
        if (nsdListener != null || port == 0) return
        val nsd = app.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        val info = NsdServiceInfo().apply {
            serviceName = _name.value.ifBlank { "OpenChord" }
            serviceType = ConnectProtocol.SERVICE_TYPE
            setPort(this@LanConnect.port)
            setAttribute("id", store?.deviceId)
            setAttribute("v", ConnectProtocol.VERSION.toString())
            setAttribute("platform", "android")
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                Log.i(TAG, "advertised as ${info.serviceName}")
            }
            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) {
                Log.w(TAG, "mDNS registration failed: $error")
                if (nsdListener === this) nsdListener = null
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) = Unit
        }
        nsdListener = listener
        runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
            .onFailure { nsdListener = null; Log.w(TAG, "mDNS: ${it.message}") }
    }

    private fun unregisterNsd() {
        val listener = nsdListener ?: return
        nsdListener = null
        val nsd = app.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
        runCatching { nsd.unregisterService(listener) }
    }

    // ---- Handshake & session ---------------------------------------------------------

    private suspend fun handle(ws: DefaultWebSocketServerSession) {
        val s = store ?: return ws.close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "off"))
        val hello = (ws.incoming.receive() as? Frame.Text)?.let { decode(it.readText()) } as? Hello
            ?: return ws.close(CloseReason(CloseReason.Codes.PROTOCOL_ERROR, "hello"))
        if (hello.v != ConnectProtocol.VERSION) {
            ws.sendText(ConnectError("version", "OpenChord ${BuildConfig.VERSION_NAME} speaks Connect v${ConnectProtocol.VERSION}"))
            return ws.close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "version"))
        }
        val clientNonce = Base64.decode(hello.nonce, Base64.NO_WRAP)
        val serverNonce = ConnectCrypto.nonce()
        val known = s.keyOf(hello.id)
        ws.sendText(
            Hello(
                id = s.deviceId,
                name = _name.value,
                platform = "android",
                form = form(),
                app = BuildConfig.VERSION_NAME,
                nonce = Base64.encodeToString(serverNonce, Base64.NO_WRAP),
                known = known != null,
            ),
        )

        when (val next = ws.incoming.receive()) {
            is Frame.Binary -> {
                val key = known ?: run {
                    ws.sendText(ConnectError("unpaired"))
                    return ws.close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "unpaired"))
                }
                val channel = channelFor(key, clientNonce, serverNonce)
                val ready = channel.open(next.readBytes())?.let { decode(it.decodeToString()) } as? Ready
                if (ready == null) {
                    ws.sendText(ConnectError("unpaired"))
                    return ws.close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "unpaired"))
                }
                val session = Session(hello, ws, channel)
                session.send(Ready(_name.value))
                session.run(ready = true)
            }
            is Frame.Text -> {
                val offer = decode(next.readText()) as? PairOffer
                    ?: return ws.close(CloseReason(CloseReason.Codes.PROTOCOL_ERROR, "pair"))
                val key = pair(ws, s, hello, clientNonce, serverNonce, offer) ?: return
                val session = Session(hello, ws, channelFor(key, clientNonce, serverNonce))
                session.send(Ready(_name.value))
                session.run(ready = false)
            }
            else -> Unit
        }
    }

    private fun channelFor(key: ByteArray, clientNonce: ByteArray, serverNonce: ByteArray): ConnectCrypto.Channel {
        val (c2s, s2c) = ConnectCrypto.sessionKeys(key, clientNonce, serverNonce)
        return ConnectCrypto.Channel(sendKey = s2c, receiveKey = c2s)
    }

    private suspend fun pair(
        ws: DefaultWebSocketServerSession,
        s: ConnectStore,
        hello: Hello,
        clientNonce: ByteArray,
        serverNonce: ByteArray,
        offer: PairOffer,
    ): ByteArray? {
        if (pairingDecision != null) {
            ws.sendText(ConnectError("busy"))
            ws.close(CloseReason(CloseReason.Codes.TRY_AGAIN_LATER, "busy"))
            return null
        }
        val decision = CompletableDeferred<Boolean>()
        pairingDecision = decision
        try {
            val own = ConnectCrypto.generateKeyPair()
            val ownPub = ConnectCrypto.encodePublic(own.public as ECPublicKey)
            val clientPub = Base64.decode(offer.pub, Base64.NO_WRAP)
            val peer = runCatching { ConnectCrypto.decodePublic(clientPub, own.public as ECPublicKey) }.getOrNull()
                ?: run { ws.close(CloseReason(CloseReason.Codes.PROTOCOL_ERROR, "key")); return null }
            ws.sendText(PairOffer(Base64.encodeToString(ownPub, Base64.NO_WRAP)))
            val shared = ConnectCrypto.agree(own, peer)
            val transcript = ConnectCrypto.transcript(hello.id, s.deviceId, clientNonce, serverNonce, clientPub, ownPub)
            _pairing.value = PairingRequest(hello.name, hello.platform, hello.form, ConnectCrypto.pairingCode(shared, transcript))
            val accepted = withTimeoutOrNull(90_000) { decision.await() } == true
            if (!accepted) {
                ws.sendText(ConnectError("declined"))
                ws.close(CloseReason(CloseReason.Codes.NORMAL, "declined"))
                return null
            }
            val key = ConnectCrypto.pairingKey(shared, transcript)
            s.remember(
                PairedDevice(
                    id = hello.id,
                    name = hello.name,
                    platform = hello.platform,
                    form = hello.form,
                    key = Base64.encodeToString(key, Base64.NO_WRAP),
                    pairedAt = System.currentTimeMillis(),
                ),
            )
            _paired.value = s.paired()
            return key
        } finally {
            _pairing.value = null
            pairingDecision = null
        }
    }

    private class Session(
        val hello: Hello,
        val ws: DefaultWebSocketServerSession,
        private val channel: ConnectCrypto.Channel,
    ) {
        val id: String get() = hello.id
        private val outbox = Channel<ConnectMessage>(Channel.UNLIMITED)
        private var writer: Job? = null

        fun send(message: ConnectMessage) {
            outbox.trySend(message)
        }

        fun close(reason: String) {
            scope.launch { runCatching { ws.close(CloseReason(CloseReason.Codes.NORMAL, reason)) } }
        }

        suspend fun run(ready: Boolean) {
            writer = scope.launch {
                for (message in outbox) {
                    val plain = ConnectProtocol.json.encodeToString(ConnectMessage.serializer(), message).toByteArray()
                    runCatching { ws.send(Frame.Binary(true, channel.seal(plain))) }.onFailure { return@launch }
                }
            }
            var registered = false
            if (ready) {
                registered = true
                sessions.put(id, this)?.takeIf { it !== this }?.close("replaced")
                onMain { addPeer(hello) }
            }
            try {
                for (frame in ws.incoming) {
                    if (frame !is Frame.Binary) continue
                    val plain = channel.open(frame.readBytes()) ?: run {
                        if (!registered) ws.sendText(ConnectError("unpaired"))
                        return
                    }
                    val message = decode(plain.decodeToString()) ?: continue
                    if (!registered) {
                        if (message !is Ready) continue
                        registered = true
                        sessions.put(id, this)?.takeIf { it !== this }?.close("replaced")
                        onMain { addPeer(hello) }
                        continue
                    }
                    onMain { dispatch(id, message) }
                }
            } finally {
                writer?.cancel()
                outbox.close()
                if (registered && sessions.remove(id, this)) onMain { removePeer(id) }
            }
        }
    }

    // ---- Messages --------------------------------------------------------------------

    private fun addPeer(hello: Hello) {
        val name = store?.find(hello.id)?.name ?: hello.name
        _peers.update { list -> list.filterNot { it.id == hello.id } + Peer(hello.id, name, hello.platform, hello.form) }
        sessions[hello.id]?.send(AddonsRequest)
        sessions[hello.id]?.send(Control("sync"))
        startPublishing()
    }

    private fun followPeerSoon(id: String) {
        main.postDelayed({ followPeer(id) }, FOLLOW_DELAY_MS)
    }

    private fun followPeer(id: String) {
        val peer = _peers.value.firstOrNull { it.id == id } ?: return
        val state = peer.state?.takeIf { it.active && it.playing } ?: return
        if (speaker?.active == true) return
        if (CastController.state.value.casting || WearBridge.watchOutput.value.active) return
        if (com.music.bitchord.data.listentogether.ListenTogether.state.value.inParty) return
        val s = speaker
        if (s == null) {
            withController {
                main.post {
                    val now = _peers.value.firstOrNull { it.id == id }
                    val st = now?.state?.takeIf { it.active && it.playing } ?: return@post
                    if (speaker?.active != true) speaker?.attach(id, st, now.queue)
                }
            }
            return
        }
        s.attach(id, state, peer.queue)
    }

    private fun removePeer(id: String) {
        _peers.update { list -> list.filterNot { it.id == id } }
        if (speaker?.peerId == id && speaker?.active == true) speaker?.onPeerGone()
        if (_peers.value.isEmpty()) stopPublishing()
    }

    private fun updatePeer(id: String, change: (Peer) -> Peer) {
        _peers.update { list -> list.map { if (it.id == id) change(it) else it } }
    }

    private fun dispatch(from: String, message: ConnectMessage) {
        when (message) {
            is State -> {
                val before = _peers.value.firstOrNull { it.id == from }?.state
                updatePeer(from) { it.copy(state = message, stateAt = SystemClock.elapsedRealtime()) }
                speaker?.takeIf { it.peerId == from }?.onState(message)
                val wasPlaying = before?.active == true && before.playing
                if (message.active && message.playing && !wasPlaying) followPeerSoon(from)
            }
            is Queue -> {
                updatePeer(from) { it.copy(queue = message) }
                speaker?.takeIf { it.peerId == from }?.onQueue(message)
            }
            is Load -> receiveLoad(from, message)
            is Control -> receiveControl(message)
            is Release -> {
                if (speaker?.peerId != from || speaker?.active != true) withController { it.pause() }
            }
            is DeviceInfo -> {
                store?.rename(from, message.name)
                _paired.value = store?.paired().orEmpty()
                updatePeer(from) { it.copy(name = message.name) }
            }
            AddonsRequest -> sessions[from]?.send(Addons(localAddons()))
            is Addons -> updatePeer(from) { it.copy(addons = message.addons) }
            is ConnectError -> speaker?.takeIf { it.peerId == from }?.onError(message)
            is Ping -> sessions[from]?.send(Pong(message.at))
            is LyricsRequest -> scope.launch { answerLyrics(from, message) }
            is Favorite -> if (isPortableConnectTrackId(message.id)) {
                LikeState.set(message.id, if (message.liked) LikeStatus.LIKE else LikeStatus.INDIFFERENT)
            }
            else -> Unit
        }
    }

    private fun receiveLoad(from: String, load: Load) {
        if (speaker?.active == true) speaker?.stop(resumeHere = false)
        if (CastController.state.value.casting) CastController.disconnect(resumeHere = false)
        if (WearBridge.watchOutput.value.active) WearBridge.leaveWatchOutput()
        val songs = load.tracks.map { it.toSong() }
        if (songs.isEmpty()) return
        val name = _peers.value.firstOrNull { it.id == from }?.name
        withController { c ->
            scope.launch(Dispatchers.Main) {
                c.repeatMode = repeatToPlayer(load.repeat)
                c.playSongs(songs, load.index.coerceIn(songs.indices))
                c.seekTo(c.currentMediaItemIndex, load.positionMs.coerceAtLeast(0L))
                if (!load.playing) c.pause()
                publishNow()
                if (name != null) toast(app.getString(R.string.connect_now_playing_here, name))
            }
        }
    }

    private fun receiveControl(control: Control) {
        if (control.action == "volume") {
            control.volume?.let(::setLocalVolume)
            publishNow()
            return
        }
        if (control.action == "mute") {
            val wantMute = control.muted ?: !mutedBefore
            if (wantMute && !mutedBefore) {
                volumeBeforeMute = localVolume()
                mutedBefore = true
                setLocalVolume(0f)
            } else if (!wantMute && mutedBefore) {
                mutedBefore = false
                setLocalVolume(volumeBeforeMute)
            }
            publishNow()
            return
        }
        if (control.action == "autoplay") {
            val on = control.autoplay ?: return
            if (AppSettings.autoplay.value != on) withController { it.toggleAutoplay() }
            return
        }
        withController { c ->
            when (control.action) {
                "play" -> {
                    if (c.playbackState == Player.STATE_IDLE) c.prepare()
                    if (c.playbackState == Player.STATE_ENDED) c.seekTo(0L)
                    c.play()
                }
                "pause", "stop" -> c.pause()
                "toggle" -> if (c.isPlaying) c.pause() else c.play()
                "seek" -> control.positionMs?.let { c.seekTo(it.coerceAtLeast(0L)) }
                "next" -> c.seekToNextMediaItem()
                "previous" -> c.seekToPrevious()
                "repeat" -> c.repeatMode = repeatToPlayer(control.repeat)
                "shuffle" -> control.shuffle?.let { on ->
                    if (QueueShuffle.enabled.value != on) c.toggleShuffle()
                }
                "jump" -> {
                    val wanted = control.index?.let { windowStart + it }
                    val at = when {
                        wanted != null && wanted in 0 until c.mediaItemCount &&
                            c.getMediaItemAt(wanted).mediaId == control.id -> wanted
                        else -> (0 until c.mediaItemCount).firstOrNull { c.getMediaItemAt(it).mediaId == control.id }
                    }
                    if (at != null) {
                        c.seekTo(at, 0L)
                        c.play()
                    }
                }
            }
            main.postDelayed(::publishNow, 150)
        }
    }

    // ---- Publishing -----------------------------------------------------------------

    private var controller: MediaController? = null
    private var connecting = false
    private val waiting = mutableListOf<(MediaController) -> Unit>()
    private var publisher: Job? = null
    private var lastSent: State? = null
    private var lastSentAt = 0L
    private var lastQueueIds: List<String>? = null
    private var windowStart = 0
    private var autoplayWatch: Job? = null

    private fun withController(block: (MediaController) -> Unit) {
        controller?.takeIf { it.isConnected }?.let { return block(it) }
        waiting += block
        if (connecting) return
        connecting = true
        scope.launch(Dispatchers.Main) {
            val c = runCatching {
                MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java)))
                    .setApplicationLooper(Looper.getMainLooper())
                    .buildAsync()
                    .await()
            }.getOrNull()
            connecting = false
            controller = c
            c?.addListener(playerEvents)
            val pending = waiting.toList()
            waiting.clear()
            if (c != null) pending.forEach { it(c) }
        }
    }

    private val playerEvents = object : Player.Listener {
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) = publishSoon()
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = publishSoon()
        override fun onIsPlayingChanged(isPlaying: Boolean) = publishSoon()
        override fun onPlaybackStateChanged(playbackState: Int) = publishSoon()
    }

    private var publishQueued = false

    private fun publishSoon() {
        if (publishQueued || sessions.isEmpty()) return
        publishQueued = true
        main.postDelayed({
            publishQueued = false
            publish(force = true)
        }, 40)
    }

    private fun startPublishing() {
        if (publisher?.isActive == true) return
        lastSent = null
        lastQueueIds = null
        withController { }
        publisher = scope.launch(Dispatchers.Main) {
            var tick = 0
            while (isActive) {
                publish(force = false, queue = tick++ % 4 == 0)
                delay(PUBLISH_TICK_MS)
            }
        }
        autoplayWatch?.cancel()
        autoplayWatch = scope.launch(Dispatchers.Main) {
            var first = true
            AppSettings.autoplay.collect { on ->
                if (first) first = false
                else sessions.values.forEach { it.send(Control("autoplay", autoplay = on)) }
            }
        }
    }

    private fun stopPublishing() {
        publisher?.cancel()
        publisher = null
        autoplayWatch?.cancel()
        autoplayWatch = null
        if (speaker?.active != true) {
            controller?.removeListener(playerEvents)
            controller?.release()
            controller = null
        }
    }

    private fun publishNow() = publish(force = true)

    private fun publish(force: Boolean, queue: Boolean = true) {
        val c = controller?.takeIf { it.isConnected } ?: return
        if (sessions.isEmpty()) return
        val remote = speaker?.active == true || CastController.state.value.casting || WearBridge.watchOutput.value.active
        val item = c.currentMediaItem
        val now = SystemClock.elapsedRealtime()
        val state = State(
            active = !remote && item != null,
            playing = !remote && c.playWhenReady && c.playbackState != Player.STATE_ENDED,
            buffering = c.playbackState == Player.STATE_BUFFERING,
            ended = c.playbackState == Player.STATE_ENDED,
            track = item?.toSong()?.toConnect(),
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = c.duration.takeIf { it != C.TIME_UNSET }?.coerceAtLeast(0L) ?: 0L,
            volume = localVolume(),
            repeat = repeatFromPlayer(c.repeatMode),
            shuffle = QueueShuffle.enabled.value,
            rate = c.playbackParameters.speed,
        )
        val previous = lastSent
        val expected = previous?.let {
            if (it.playing && !it.buffering) it.positionMs + ((now - lastSentAt) * it.rate).toLong() else it.positionMs
        }
        val changed = previous == null ||
            previous.copy(positionMs = 0, durationMs = 0) != state.copy(positionMs = 0, durationMs = 0) ||
            abs((expected ?: 0) - state.positionMs) > DRIFT_MS ||
            previous.durationMs != state.durationMs ||
            now - lastSentAt > 15_000
        if (force || changed) {
            lastSent = state
            lastSentAt = now
            sessions.values.forEach { it.send(state) }
        }

        if (!queue && !force) return
        val count = c.mediaItemCount
        val current = c.currentMediaItemIndex
        if (count == 0 || current < 0 || remote) {
            if (lastQueueIds != emptyList<String>() && !remote) {
                lastQueueIds = emptyList()
                sessions.values.forEach { it.send(Queue(emptyList(), 0)) }
            }
            return
        }
        val start = (current - ConnectProtocol.QUEUE_BEHIND).coerceAtLeast(0)
        val end = (current + ConnectProtocol.QUEUE_AHEAD).coerceAtMost(count - 1)
        val items = (start..end).map { c.getMediaItemAt(it) }
        val ids = items.map { it.mediaId } + "@${current - start}"
        if (ids != lastQueueIds || force) {
            lastQueueIds = ids
            windowStart = start
            val q = Queue(items.map { it.toSong().toConnect() }, current - start)
            sessions.values.forEach { it.send(q) }
        }
    }

    private fun localVolume(): Float {
        val audio = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return 1f
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }

    private fun setLocalVolume(fraction: Float) {
        val audio = app.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, (fraction.coerceIn(0f, 1f) * max).roundToInt(), 0)
    }

    private fun form(): String =
        if (app.resources.configuration.smallestScreenWidthDp >= 600) "tablet" else "phone"

    private fun decode(text: String): ConnectMessage? =
        runCatching { ConnectProtocol.json.decodeFromString(ConnectMessage.serializer(), text) }
            .onFailure { Log.d(TAG, "unreadable frame: ${it.message}") }
            .getOrNull()

    private suspend fun DefaultWebSocketServerSession.sendText(message: ConnectMessage) {
        send(Frame.Text(ConnectProtocol.json.encodeToString(ConnectMessage.serializer(), message)))
    }

    private fun onMain(block: () -> Unit) {
        main.post(block)
    }

    internal fun toast(message: String) {
        main.post { Toast.makeText(app, message, Toast.LENGTH_SHORT).show() }
    }
}

internal fun repeatFromPlayer(mode: Int): String = when (mode) {
    Player.REPEAT_MODE_ALL -> ConnectProtocol.RepeatMode.ALL
    Player.REPEAT_MODE_ONE -> ConnectProtocol.RepeatMode.ONE
    else -> ConnectProtocol.RepeatMode.OFF
}

internal fun repeatToPlayer(mode: String?): Int = when (mode) {
    ConnectProtocol.RepeatMode.ALL -> Player.REPEAT_MODE_ALL
    ConnectProtocol.RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    else -> Player.REPEAT_MODE_OFF
}

internal fun Song.toConnect() = ConnectTrack(
    id = videoId,
    title = title,
    artist = artist,
    artistId = artistId,
    album = albumName,
    albumId = albumId,
    durationMs = durationText?.let(::parseConnectDurationMs),
    thumbnail = thumbnailUrl,
    explicit = isExplicit == true,
    video = isVideo,
)

internal fun ConnectTrack.toSong() = Song(
    videoId = id,
    title = title,
    artist = artist,
    thumbnailUrl = thumbnail,
    durationText = durationMs?.let(::formatConnectDuration),
    artistId = artistId,
    albumId = albumId,
    albumName = album,
    isVideo = video,
    isExplicit = explicit,
)

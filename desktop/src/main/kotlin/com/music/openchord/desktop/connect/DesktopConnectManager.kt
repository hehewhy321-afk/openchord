package com.music.openchord.desktop.connect

import com.music.bitchord.connect.Addons
import com.music.bitchord.connect.AddonsRequest
import com.music.bitchord.connect.ConnectCrypto
import com.music.bitchord.connect.ConnectError
import com.music.bitchord.connect.ConnectMessage
import com.music.bitchord.connect.ConnectProtocol
import com.music.bitchord.connect.ConnectTrack
import com.music.bitchord.connect.Control
import com.music.bitchord.connect.DeviceInfo
import com.music.bitchord.connect.Favorite
import com.music.bitchord.connect.Hello
import com.music.bitchord.connect.Load
import com.music.bitchord.connect.PairOffer
import com.music.bitchord.connect.PairedDevice
import com.music.bitchord.connect.Ping
import com.music.bitchord.connect.Pong
import com.music.bitchord.connect.Queue
import com.music.bitchord.connect.Ready
import com.music.bitchord.connect.Release
import com.music.bitchord.connect.State
import com.music.bitchord.connect.formatConnectDuration
import com.music.bitchord.connect.isPortableConnectTrackId
import com.music.bitchord.connect.parseConnectDurationMs
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.player.RepeatModes
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readBytes
import io.ktor.websocket.readText
import java.security.interfaces.ECPublicKey
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DesktopConnectedPeer(
    val id: String,
    val name: String,
    val platform: String,
    val form: String,
    val host: String,
    val port: Int,
    val state: State? = null,
    val stateAtMs: Long = 0L,
    val queue: Queue? = null,
)

data class DesktopPairingPrompt(
    val host: String,
    val port: Int,
    val phoneName: String,
    val code: String,
)

data class DesktopPlaybackSnapshot(
    val active: Boolean,
    val playing: Boolean,
    val buffering: Boolean,
    val ended: Boolean,
    val currentSong: Song?,
    val queue: List<Song>,
    val currentIndex: Int,
    val positionMs: Long,
    val durationMs: Long,
    val volume: Float,
    val repeatMode: Int,
    val shuffle: Boolean,
)

interface DesktopPlaybackAdapter {
    fun snapshot(): DesktopPlaybackSnapshot
    fun play()
    fun pause()
    fun next()
    fun previous()
    fun seekToMs(ms: Long)
    fun setVolume(fraction: Float)
    fun setMuted(muted: Boolean)
    fun setRepeatMode(mode: Int)
    fun setShuffle(enabled: Boolean)
    fun setAutoplay(enabled: Boolean)
    fun playQueue(songs: List<Song>, startIndex: Int, startPositionMs: Long, autoPlay: Boolean)
    fun jumpToIndex(index: Int, id: String?)
    fun onPeerFavorite(videoId: String, liked: Boolean) {}
}

/**
 * Desktop client half of OpenChord Connect: discovers phones via mDNS, dials
 * `/connect` over WebSocket, handles P-256 ECDH pairing & encrypted AES-256-GCM
 * sessions, auto-reconnects to paired phones, and supports full handoff.
 */
class DesktopConnectManager(
    val store: DesktopConnectStore,
    private val adapter: DesktopPlaybackAdapter,
    private val scope: CoroutineScope,
    private val appVersion: String = "1.12.1",
) {
    val discovery = DesktopConnectDiscovery(scope)

    private val _pcName = MutableStateFlow(store.name)
    val pcName: StateFlow<String> = _pcName.asStateFlow()

    private val _paired = MutableStateFlow(store.paired())
    val paired: StateFlow<List<PairedDevice>> = _paired.asStateFlow()

    private val _peers = MutableStateFlow<List<DesktopConnectedPeer>>(emptyList())
    val peers: StateFlow<List<DesktopConnectedPeer>> = _peers.asStateFlow()

    private val _dismissedHandoffs = MutableStateFlow<Set<String>>(emptySet())
    val dismissedHandoffs: StateFlow<Set<String>> = _dismissedHandoffs.asStateFlow()

    fun dismissHandoff(key: String) {
        _dismissedHandoffs.update { it + key }
    }

    private val _pairingPrompt = MutableStateFlow<DesktopPairingPrompt?>(null)
    val pairingPrompt: StateFlow<DesktopPairingPrompt?> = _pairingPrompt.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val sessions = ConcurrentHashMap<String, PeerSession>()
    private val dialingEndpoints = ConcurrentHashMap.newKeySet<String>()
    private var lastNonZeroVolume = 1f
    private var muted = false
    private var started = false
    private var publishJob: Job? = null
    private var reconnectJob: Job? = null
    private var discoveryJob: Job? = null
    private var lastSentState: State? = null
    private var lastSentAtMs = 0L
    private var lastQueueKey: String? = null

    private val wsClient: HttpClient by lazy {
        HttpClient(OkHttp) {
            engine {
                config {
                    pingInterval(15, TimeUnit.SECONDS)
                    connectTimeout(6, TimeUnit.SECONDS)
                }
            }
            install(WebSockets)
        }
    }

    fun start(enableDiscovery: Boolean = true) {
        if (started) return
        started = true
        if (enableDiscovery) {
            discovery.start()
            discoveryJob = scope.launch {
                discovery.discovered.collect { phones ->
                    for (phone in phones) {
                        val isPaired = store.find(phone.id) != null
                        if (isPaired && !sessions.containsKey(phone.id)) {
                            connect(phone.host, phone.port, isAutoReconnect = true)
                        }
                    }
                }
            }
            reconnectJob = scope.launch(Dispatchers.IO) {
                while (isActive) {
                    for (device in store.paired()) {
                        val host = device.lastHost
                        val port = device.lastPort ?: ConnectProtocol.DEFAULT_PORT
                        if (!host.isNullOrBlank() && !sessions.containsKey(device.id)) {
                            connect(host, port, isAutoReconnect = true)
                        }
                    }
                    delay(RECONNECT_INTERVAL_MS)
                }
            }
        }
        startPublishing()
    }

    fun stop() {
        started = false
        discoveryJob?.cancel()
        discoveryJob = null
        reconnectJob?.cancel()
        reconnectJob = null
        publishJob?.cancel()
        publishJob = null
        discovery.stop()
        sessions.values.forEach { it.close() }
        sessions.clear()
        _peers.value = emptyList()
        _pairingPrompt.value = null
    }

    fun renamePc(newName: String?) {
        val updated = store.renamePc(newName)
        _pcName.value = updated
        sessions.values.forEach { it.send(DeviceInfo(updated)) }
    }

    fun forget(peerId: String) {
        store.forget(peerId)
        _paired.value = store.paired()
        sessions.remove(peerId)?.close()
        _peers.update { it.filterNot { p -> p.id == peerId } }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun connect(host: String, port: Int = ConnectProtocol.DEFAULT_PORT, isAutoReconnect: Boolean = false) {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty() || port !in 1..65535) {
            if (!isAutoReconnect) _statusMessage.value = "Enter a valid IP address and port."
            return
        }
        val key = "$cleanHost:$port"
        if (!dialingEndpoints.add(key)) return
        scope.launch(Dispatchers.IO) {
            try {
                if (!isAutoReconnect) _statusMessage.value = "Connecting to $cleanHost:$port..."
                wsClient.webSocket(urlString = "ws://$cleanHost:$port${ConnectProtocol.PATH}") {
                    runHandshakeAndSession(this, cleanHost, port, isAutoReconnect)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isAutoReconnect) {
                    _statusMessage.value = "Could not connect to $cleanHost:$port (${e.message ?: "unreachable"})"
                }
            } finally {
                dialingEndpoints.remove(key)
                if (_pairingPrompt.value?.host == cleanHost && _pairingPrompt.value?.port == port) {
                    _pairingPrompt.value = null
                }
            }
        }
    }

    fun sendControl(peerId: String, control: Control): Boolean =
        sessions[peerId]?.send(control) == true

    fun handOffToPhone(peerId: String): Boolean {
        val session = sessions[peerId] ?: return false
        val snap = adapter.snapshot()
        val tracks = snap.queue.filter { isPortableConnectTrackId(it.videoId) }.map { it.toConnectTrack() }
        if (tracks.isEmpty()) {
            _statusMessage.value = "Current track can't be handed off to phone."
            return false
        }
        val currentId = snap.currentSong?.videoId
        val targetIndex = tracks.indexOfFirst { it.id == currentId }.takeIf { it >= 0 } ?: 0
        val ok = session.send(
            Load(
                tracks = tracks,
                index = targetIndex,
                positionMs = snap.positionMs.coerceAtLeast(0L),
                playing = snap.playing,
                repeat = repeatModeToWire(snap.repeatMode),
                shuffle = snap.shuffle,
            ),
        )
        if (ok) {
            adapter.pause()
            _statusMessage.value = "Handed playback to ${_peers.value.firstOrNull { it.id == peerId }?.name ?: "phone"}."
        }
        return ok
    }

    fun takeOverFromPhone(peerId: String): Boolean {
        val peer = _peers.value.firstOrNull { it.id == peerId } ?: return false
        val queue = peer.queue
        val state = peer.state
        val activeTrack = state?.track
        val tracks = queue?.tracks?.takeIf { it.isNotEmpty() }
            ?: activeTrack?.let { listOf(it) }
            ?: return false
        val idx = when {
            queue != null && queue.index in tracks.indices -> queue.index
            activeTrack != null -> tracks.indexOfFirst { it.id == activeTrack.id }.takeIf { it >= 0 } ?: 0
            else -> 0
        }
        val songs = tracks.map { it.toSong() }
        val duration = (state?.durationMs?.takeIf { it > 0L } ?: activeTrack?.durationMs ?: 0L)
        val rawPos = if (state != null && state.playing && !state.buffering && peer.stateAtMs > 0L) {
            state.positionMs + (System.currentTimeMillis() - peer.stateAtMs).coerceAtLeast(0L)
        } else {
            state?.positionMs ?: 0L
        }
        val targetPosMs = rawPos.coerceAtLeast(0L).let { if (duration > 0L) it.coerceAtMost(duration) else it }
        adapter.setRepeatMode(wireToRepeatMode(state?.repeat))
        state?.shuffle?.let(adapter::setShuffle)
        adapter.playQueue(songs, idx, targetPosMs, autoPlay = true)
        sessions[peerId]?.send(Release(stop = true))
        _statusMessage.value = "Playing from ${peer.name} here."
        return true
    }

    private suspend fun runHandshakeAndSession(
        ws: DefaultClientWebSocketSession,
        host: String,
        port: Int,
        isAutoReconnect: Boolean,
    ) {
        val clientNonce = ConnectCrypto.nonce()
        val hello = Hello(
            id = store.deviceId,
            name = _pcName.value,
            platform = DesktopConnectStore.desktopPlatform(),
            form = "desktop",
            app = appVersion,
            nonce = Base64.getEncoder().encodeToString(clientNonce),
        )
        ws.send(Frame.Text(ConnectProtocol.json.encodeToString(ConnectMessage.serializer(), hello)))

        val reply = (ws.incoming.receive() as? Frame.Text)
            ?.let { decode(it.readText()) } as? Hello
            ?: return
        if (reply.v != ConnectProtocol.VERSION) {
            _statusMessage.value = "Phone uses an incompatible Connect version (${reply.v})."
            ws.close(CloseReason(CloseReason.Codes.CANNOT_ACCEPT, "version"))
            return
        }
        val serverNonce = Base64.getDecoder().decode(reply.nonce)
        val storedKey = store.keyOf(reply.id)
        val channel: ConnectCrypto.Channel
        val pairKey: ByteArray

        if (storedKey != null && reply.known == true) {
            pairKey = storedKey
            val (c2s, s2c) = ConnectCrypto.sessionKeys(pairKey, clientNonce, serverNonce)
            channel = ConnectCrypto.Channel(sendKey = c2s, receiveKey = s2c)
            val readyBytes = ConnectProtocol.json.encodeToString(ConnectMessage.serializer(), Ready(_pcName.value)).toByteArray()
            ws.send(Frame.Binary(true, channel.seal(readyBytes)))
            val ackFrame = ws.incoming.receive()
            if (ackFrame is Frame.Text) {
                val err = decode(ackFrame.readText()) as? ConnectError
                if (err?.code == "unpaired") {
                    store.forget(reply.id)
                    _paired.value = store.paired()
                }
                return
            }
            if (ackFrame !is Frame.Binary) return
            val ack = channel.open(ackFrame.readBytes())?.let { decode(it.decodeToString()) } as? Ready ?: return
            val ackName = ack.name
            if (ackName != null && ackName != reply.name) {
                store.renamePeer(reply.id, ackName)
            }
        } else {
            val own = ConnectCrypto.generateKeyPair()
            val ownPub = ConnectCrypto.encodePublic(own.public as ECPublicKey)
            ws.send(
                Frame.Text(
                    ConnectProtocol.json.encodeToString(
                        ConnectMessage.serializer(),
                        PairOffer(Base64.getEncoder().encodeToString(ownPub)),
                    ),
                ),
            )
            val answer = ws.incoming.receive()
            if (answer is Frame.Text) {
                val msg = decode(answer.readText())
                if (msg is ConnectError) {
                    _statusMessage.value = msg.message ?: "Phone declined pairing (${msg.code})."
                    return
                }
                val offer = msg as? PairOffer ?: return
                val serverPub = Base64.getDecoder().decode(offer.pub)
                val peerKey = runCatching { ConnectCrypto.decodePublic(serverPub, own.public as ECPublicKey) }.getOrNull()
                    ?: return
                val shared = ConnectCrypto.agree(own, peerKey)
                val transcript = ConnectCrypto.transcript(store.deviceId, reply.id, clientNonce, serverNonce, ownPub, serverPub)
                val code = ConnectCrypto.pairingCode(shared, transcript)
                _pairingPrompt.value = DesktopPairingPrompt(host, port, reply.name, code)
                _statusMessage.value = "Confirm code ${code.chunked(3).joinToString(" ")} on ${reply.name}."

                pairKey = ConnectCrypto.pairingKey(shared, transcript)
                val (c2s, s2c) = ConnectCrypto.sessionKeys(pairKey, clientNonce, serverNonce)
                channel = ConnectCrypto.Channel(sendKey = c2s, receiveKey = s2c)

                val confirmed = ws.incoming.receive()
                _pairingPrompt.value = null
                if (confirmed is Frame.Text) {
                    val err = decode(confirmed.readText()) as? ConnectError
                    _statusMessage.value = err?.message ?: "Pairing ${err?.code ?: "cancelled"}."
                    return
                }
                if (confirmed !is Frame.Binary) return
                val ack = channel.open(confirmed.readBytes())?.let { decode(it.decodeToString()) } as? Ready ?: return
                store.remember(
                    PairedDevice(
                        id = reply.id,
                        name = ack.name ?: reply.name,
                        platform = reply.platform,
                        form = reply.form,
                        key = Base64.getEncoder().encodeToString(pairKey),
                        pairedAt = System.currentTimeMillis(),
                        lastHost = host,
                        lastPort = port,
                    ),
                )
                _paired.value = store.paired()
                val readyBytes = ConnectProtocol.json.encodeToString(ConnectMessage.serializer(), Ready(_pcName.value)).toByteArray()
                ws.send(Frame.Binary(true, channel.seal(readyBytes)))
            } else {
                return
            }
        }

        store.updateEndpoint(reply.id, host, port)
        _paired.value = store.paired()

        val session = PeerSession(reply.id, ws, channel, scope)
        sessions.put(reply.id, session)?.close()
        _peers.update { list ->
            list.filterNot { it.id == reply.id } + DesktopConnectedPeer(
                id = reply.id,
                name = store.find(reply.id)?.name ?: reply.name,
                platform = reply.platform,
                form = reply.form,
                host = host,
                port = port,
            )
        }
        if (!isAutoReconnect) {
            _statusMessage.value = "Connected to ${store.find(reply.id)?.name ?: reply.name}."
        }
        session.startWriter()
        publishNow(session)
        try {
            for (frame in ws.incoming) {
                if (frame !is Frame.Binary) continue
                val plain = channel.open(frame.readBytes()) ?: return
                val msg = decode(plain.decodeToString()) ?: continue
                handleMessage(reply.id, msg)
            }
        } finally {
            session.close()
            if (sessions.remove(reply.id, session)) {
                _peers.update { it.filterNot { p -> p.id == reply.id } }
            }
        }
    }

    private fun handleMessage(peerId: String, msg: ConnectMessage) {
        when (msg) {
            is State -> {
                _peers.update { list ->
                    list.map {
                        if (it.id == peerId) it.copy(state = msg, stateAtMs = System.currentTimeMillis()) else it
                    }
                }
                // BitChord-PC v1.12 fix: pause Desktop when the phone takes over playback.
                if (msg.active && msg.playing && adapter.snapshot().playing) {
                    adapter.pause()
                }
            }
            is Queue -> {
                _peers.update { list ->
                    list.map { if (it.id == peerId) it.copy(queue = msg) else it }
                }
            }
            is Load -> {
                val songs = msg.tracks.map { it.toSong() }
                if (songs.isNotEmpty()) {
                    adapter.setRepeatMode(wireToRepeatMode(msg.repeat))
                    adapter.setShuffle(msg.shuffle)
                    adapter.playQueue(
                        songs = songs,
                        startIndex = msg.index.coerceIn(songs.indices),
                        startPositionMs = msg.positionMs.coerceAtLeast(0L),
                        autoPlay = msg.playing,
                    )
                    publishNowAll(force = true)
                }
            }
            is Control -> {
                when (msg.action) {
                    "play" -> adapter.play()
                    "pause", "stop" -> adapter.pause()
                    "toggle" -> {
                        if (adapter.snapshot().playing) adapter.pause() else adapter.play()
                    }
                    "next" -> adapter.next()
                    "previous" -> adapter.previous()
                    "seek" -> msg.positionMs?.let { adapter.seekToMs(it.coerceAtLeast(0L)) }
                    "volume" -> msg.volume?.let {
                        val v = it.coerceIn(0f, 1f)
                        if (v > 0.01f) {
                            lastNonZeroVolume = v
                            muted = false
                        }
                        adapter.setVolume(v)
                    }
                    "mute" -> {
                        val wantMute = msg.muted ?: !muted
                        if (wantMute && !muted) {
                            val current = adapter.snapshot().volume
                            if (current > 0.01f) lastNonZeroVolume = current
                            muted = true
                            adapter.setMuted(true)
                        } else if (!wantMute && muted) {
                            muted = false
                            adapter.setMuted(false)
                            adapter.setVolume(lastNonZeroVolume.coerceAtLeast(0.25f))
                        }
                    }
                    "repeat" -> adapter.setRepeatMode(wireToRepeatMode(msg.repeat))
                    "shuffle" -> msg.shuffle?.let(adapter::setShuffle)
                    "autoplay" -> msg.autoplay?.let(adapter::setAutoplay)
                    "jump" -> msg.index?.let { adapter.jumpToIndex(it, msg.id) }
                }
                publishNowAll(force = true)
            }
            is Release -> {
                if (msg.stop) adapter.pause()
            }
            is DeviceInfo -> {
                store.renamePeer(peerId, msg.name)
                _paired.value = store.paired()
                _peers.update { list -> list.map { if (it.id == peerId) it.copy(name = msg.name) else it } }
            }
            AddonsRequest -> sessions[peerId]?.send(Addons(emptyList()))
            is Favorite -> if (isPortableConnectTrackId(msg.id)) adapter.onPeerFavorite(msg.id, msg.liked)
            is Ping -> sessions[peerId]?.send(Pong(msg.at))
            else -> Unit
        }
    }

    private fun startPublishing() {
        if (publishJob?.isActive == true) return
        publishJob = scope.launch(Dispatchers.IO) {
            var tick = 0
            while (isActive) {
                if (sessions.isNotEmpty()) {
                    publishNowAll(force = false, sendQueue = tick++ % 4 == 0)
                }
                delay(PUBLISH_TICK_MS)
            }
        }
    }

    private fun publishNow(session: PeerSession) {
        val snap = adapter.snapshot()
        session.send(snap.toWireState())
        val (queue, _) = snap.toWireQueueWindow()
        session.send(queue)
    }

    private fun publishNowAll(force: Boolean, sendQueue: Boolean = true) {
        if (sessions.isEmpty()) return
        val snap = adapter.snapshot()
        val state = snap.toWireState()
        val now = System.currentTimeMillis()
        val prev = lastSentState
        val expected = prev?.let {
            if (it.playing && !it.buffering) it.positionMs + (now - lastSentAtMs) else it.positionMs
        }
        val stateChanged = force || prev == null ||
            prev.copy(positionMs = 0, durationMs = 0) != state.copy(positionMs = 0, durationMs = 0) ||
            abs((expected ?: 0L) - state.positionMs) > DRIFT_MS ||
            prev.durationMs != state.durationMs ||
            now - lastSentAtMs > 15_000L
        if (stateChanged) {
            lastSentState = state
            lastSentAtMs = now
            sessions.values.forEach { it.send(state) }
        }
        if (sendQueue || force) {
            val (queue, key) = snap.toWireQueueWindow()
            if (force || key != lastQueueKey) {
                lastQueueKey = key
                sessions.values.forEach { it.send(queue) }
            }
        }
    }

    private fun DesktopPlaybackSnapshot.toWireState(): State = State(
        active = active && currentSong != null,
        playing = playing && !ended,
        buffering = buffering,
        ended = ended,
        track = currentSong?.toConnectTrack(),
        positionMs = positionMs.coerceAtLeast(0L),
        durationMs = durationMs.coerceAtLeast(0L),
        volume = volume.coerceIn(0f, 1f),
        repeat = repeatModeToWire(repeatMode),
        shuffle = shuffle,
        rate = 1f,
    )

    private fun DesktopPlaybackSnapshot.toWireQueueWindow(): Pair<Queue, String> {
        if (queue.isEmpty() || currentIndex !in queue.indices) {
            return Queue(emptyList(), 0) to ""
        }
        val start = (currentIndex - ConnectProtocol.QUEUE_BEHIND).coerceAtLeast(0)
        val end = (currentIndex + ConnectProtocol.QUEUE_AHEAD).coerceAtMost(queue.lastIndex)
        val slice = queue.subList(start, end + 1).map { it.toConnectTrack() }
        val rel = currentIndex - start
        val key = slice.joinToString(",") { it.id } + "@$rel"
        return Queue(slice, rel) to key
    }

    private fun decode(text: String): ConnectMessage? =
        runCatching { ConnectProtocol.json.decodeFromString(ConnectMessage.serializer(), text) }.getOrNull()

    private class PeerSession(
        val id: String,
        private val ws: DefaultClientWebSocketSession,
        private val channel: ConnectCrypto.Channel,
        private val scope: CoroutineScope,
    ) {
        private val outbox = Channel<ConnectMessage>(Channel.UNLIMITED)
        private var writer: Job? = null

        fun startWriter() {
            writer = scope.launch(Dispatchers.IO) {
                for (msg in outbox) {
                    val plain = ConnectProtocol.json.encodeToString(ConnectMessage.serializer(), msg).toByteArray()
                    runCatching { ws.send(Frame.Binary(true, channel.seal(plain))) }.onFailure { return@launch }
                }
            }
        }

        fun send(msg: ConnectMessage): Boolean = outbox.trySend(msg).isSuccess

        fun close() {
            writer?.cancel()
            outbox.close()
            scope.launch(Dispatchers.IO) { runCatching { ws.close() } }
        }
    }

    private companion object {
        const val PUBLISH_TICK_MS = 250L
        const val DRIFT_MS = 250L
        const val RECONNECT_INTERVAL_MS = 12_000L
    }
}

private fun repeatModeToWire(mode: Int): String = when (mode) {
    RepeatModes.ALL -> ConnectProtocol.RepeatMode.ALL
    RepeatModes.ONE -> ConnectProtocol.RepeatMode.ONE
    else -> ConnectProtocol.RepeatMode.OFF
}

private fun wireToRepeatMode(mode: String?): Int = when (mode) {
    ConnectProtocol.RepeatMode.ALL -> RepeatModes.ALL
    ConnectProtocol.RepeatMode.ONE -> RepeatModes.ONE
    else -> RepeatModes.OFF
}

private fun Song.toConnectTrack() = ConnectTrack(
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

private fun ConnectTrack.toSong() = Song(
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

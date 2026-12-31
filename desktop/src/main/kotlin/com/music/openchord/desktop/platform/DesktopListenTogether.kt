package com.music.openchord.desktop.platform

import com.music.bitchord.data.listentogether.ApiError
import com.music.bitchord.data.listentogether.JoinRequest
import com.music.bitchord.data.listentogether.PartyKaraokeSync
import com.music.bitchord.data.listentogether.PartyMember
import com.music.bitchord.data.listentogether.PartyMembership
import com.music.bitchord.data.listentogether.PartyPlayback
import com.music.bitchord.data.listentogether.PartyQueue
import com.music.bitchord.data.listentogether.PartyReaction
import com.music.bitchord.data.listentogether.PartySnapshot
import com.music.bitchord.data.listentogether.PartyTrack
import com.music.bitchord.data.listentogether.ServerClock
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.player.PartyUi
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import java.io.Closeable
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

enum class ListenTogetherConnectionState {
    OFFLINE,
    CONNECTING,
    LIVE,
}

class ListenTogetherException(
    val code: String,
    message: String,
    val statusCode: Int? = null,
) : Exception(message)

interface PartyWebSocketSession {
    suspend fun send(text: String)
    suspend fun receiveOrNull(): String?
    suspend fun close()
}

interface PartyTransport : Closeable {
    suspend fun createParty(httpBase: String, request: JoinRequest): PartyMembership

    suspend fun joinParty(
        httpBase: String,
        code: String,
        request: JoinRequest,
        rejoinToken: String? = null,
    ): PartyMembership

    suspend fun leaveParty(httpBase: String, code: String, token: String)

    suspend fun openWebSocket(
        wsBase: String,
        code: String,
        token: String,
        onConnected: suspend (PartyWebSocketSession) -> Unit,
    )
}

/**
 * Ktor OkHttp + WebSockets transport matching OpenChord's `backend/` Listen Together protocol.
 */
class KtorPartyTransport : PartyTransport {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    private val clientLazy = lazy {
        HttpClient(OkHttp) {
            engine {
                config {
                    readTimeout(0, TimeUnit.MILLISECONDS)
                    connectTimeout(15, TimeUnit.SECONDS)
                    pingInterval(20, TimeUnit.SECONDS)
                    retryOnConnectionFailure(true)
                }
            }
            install(ContentNegotiation) { json(json) }
            install(WebSockets)
            expectSuccess = false
        }
    }
    private val client: HttpClient
        get() = clientLazy.value

    override suspend fun createParty(httpBase: String, request: JoinRequest): PartyMembership {
        val response = client.post("$httpBase/api/parties") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }
        if (!response.status.isSuccess()) throw response.toPartyException()
        return response.body()
    }

    override suspend fun joinParty(
        httpBase: String,
        code: String,
        request: JoinRequest,
        rejoinToken: String?,
    ): PartyMembership {
        val response = client.post("$httpBase/api/parties/$code/join") {
            contentType(ContentType.Application.Json)
            if (rejoinToken != null) header("Authorization", "Bearer $rejoinToken")
            setBody(request)
        }
        if (!response.status.isSuccess()) throw response.toPartyException()
        return response.body()
    }

    override suspend fun leaveParty(httpBase: String, code: String, token: String) {
        client.post("$httpBase/api/parties/$code/leave") {
            header("Authorization", "Bearer $token")
        }
    }

    override suspend fun openWebSocket(
        wsBase: String,
        code: String,
        token: String,
        onConnected: suspend (PartyWebSocketSession) -> Unit,
    ) {
        client.webSocket(
            urlString = "$wsBase/ws/parties/$code",
            request = { header("Authorization", "Bearer $token") },
        ) {
            val wsSession = this
            val wrapped = object : PartyWebSocketSession {
                override suspend fun send(text: String) {
                    wsSession.send(Frame.Text(text))
                }

                override suspend fun receiveOrNull(): String? {
                    for (frame in wsSession.incoming) {
                        if (frame is Frame.Text) return frame.readText()
                    }
                    return null
                }

                override suspend fun close() {
                    runCatching { wsSession.incoming.cancel() }
                }
            }
            onConnected(wrapped)
        }
    }

    override fun close() {
        if (clientLazy.isInitialized()) {
            client.close()
        }
    }

    private suspend fun HttpResponse.toPartyException(): ListenTogetherException {
        val bodyText = runCatching { bodyAsText() }.getOrDefault("")
        val parsed = runCatching { json.decodeFromString(ApiError.serializer(), bodyText) }.getOrNull()
        return ListenTogetherException(
            code = parsed?.code.orEmpty().ifBlank { "http_${status.value}" },
            message = parsed?.message?.takeIf { it.isNotBlank() } ?: "Party server answered ${status.value}",
            statusCode = status.value,
        )
    }
}

/**
 * Desktop Listen Together party client implementing room creation, joining, leaving,
 * server-clock synchronization, and playback state control frames over Ktor WebSockets.
 */
class DesktopListenTogetherClient(
    private val transport: PartyTransport = KtorPartyTransport(),
    initialServerUrl: String = DEFAULT_SERVER_URL,
    private val deviceId: String = UUID.randomUUID().toString(),
    private val userIdProvider: () -> String = { "desktop-$deviceId" },
    externalScope: CoroutineScope? = null,
) : Closeable {

    private val ownedScope: CoroutineScope? =
        if (externalScope == null) CoroutineScope(SupervisorJob() + Dispatchers.IO) else null
    private val scope: CoroutineScope = externalScope ?: ownedScope!!

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }
    private val clock = ServerClock()
    private val switchMutex = Mutex()

    private val _serverUrl = MutableStateFlow(normalizeServerUrl(initialServerUrl))
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

    private val _roomCode = MutableStateFlow<String?>(null)
    val roomCode: StateFlow<String?> = _roomCode.asStateFlow()

    private val _party = MutableStateFlow(PartyUi())
    val party: StateFlow<PartyUi> = _party.asStateFlow()

    private val _connectionState = MutableStateFlow(ListenTogetherConnectionState.OFFLINE)
    val connectionState: StateFlow<ListenTogetherConnectionState> = _connectionState.asStateFlow()

    private val _playback = MutableStateFlow(PartyPlayback())
    val playback: StateFlow<PartyPlayback> = _playback.asStateFlow()

    private val _queue = MutableStateFlow(PartyQueue())
    val queue: StateFlow<PartyQueue> = _queue.asStateFlow()

    private val _reactions = MutableSharedFlow<PartyReaction>(
        replay = 0,
        extraBufferCapacity = 32,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val reactions: SharedFlow<PartyReaction> = _reactions.asSharedFlow()

    private val _karaokeSync = MutableStateFlow<PartyKaraokeSync?>(null)
    val karaokeSync: StateFlow<PartyKaraokeSync?> = _karaokeSync.asStateFlow()

    private val _clockSynced = MutableStateFlow(false)
    val clockSynced: StateFlow<Boolean> = _clockSynced.asStateFlow()

    private val _roundTripMs = MutableStateFlow(0L)
    val roundTripMs: StateFlow<Long> = _roundTripMs.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    @Volatile
    private var hostOnlyControl: Boolean = false

    @Volatile
    private var activeToken: String? = null

    @Volatile
    private var activeHttpBase: String? = null

    @Volatile
    private var activeSession: PartyWebSocketSession? = null

    @Volatile
    private var socketJob: Job? = null

    fun setServerUrl(url: String) {
        val normalized = normalizeServerUrl(url)
        if (normalized.isNotBlank()) {
            _serverUrl.value = normalized
        }
    }

    suspend fun createRoom(
        displayName: String = defaultDisplayName(),
        maxMembers: Int = 5,
        autoplayEnabled: Boolean = false,
    ): Result<String> = switchMutex.withLock {
        runCatching {
            val base = resolveHttpBase(_serverUrl.value)
            require(base.isNotBlank()) { "Set a Listen Together server URL first" }
            val cleanName = displayName.trim().ifBlank { defaultDisplayName() }.take(80)
            val request = JoinRequest(
                userId = userIdProvider().trim().ifBlank { "desktop-$deviceId" }.take(128),
                deviceId = deviceId.take(128),
                displayName = cleanName,
                maxMembers = maxMembers.coerceIn(2, 10),
                autoplayEnabled = autoplayEnabled,
            )
            val membership = transport.createParty(base, request)
            commitMembershipLocked(base, membership)
            membership.code
        }.onFailure { err ->
            _lastError.value = err.message ?: "Could not create Listen Together room"
        }
    }

    suspend fun joinRoom(
        code: String,
        displayName: String = defaultDisplayName(),
    ): Result<String> = switchMutex.withLock {
        runCatching {
            val base = resolveHttpBase(_serverUrl.value)
            require(base.isNotBlank()) { "Set a Listen Together server URL first" }
            val cleaned = code.filter { it.isLetterOrDigit() }.uppercase()
            if (cleaned.length != CODE_LENGTH) {
                throw ListenTogetherException("bad_code", "A party code is 6 letters or digits.")
            }
            val cleanName = displayName.trim().ifBlank { defaultDisplayName() }.take(80)
            val request = JoinRequest(
                userId = userIdProvider().trim().ifBlank { "desktop-$deviceId" }.take(128),
                deviceId = deviceId.take(128),
                displayName = cleanName,
            )
            val membership = transport.joinParty(base, cleaned, request)
            commitMembershipLocked(base, membership)
            membership.code
        }.onFailure { err ->
            _lastError.value = err.message ?: "Could not join Listen Together room"
        }
    }

    suspend fun leaveRoom() = switchMutex.withLock {
        val code = _roomCode.value
        val heldToken = activeToken
        val base = activeHttpBase
        stopSessionLocked()
        clearPartyStateLocked()
        if (!code.isNullOrBlank() && !heldToken.isNullOrBlank() && !base.isNullOrBlank()) {
            runCatching { transport.leaveParty(base, code, heldToken) }
        }
    }

    suspend fun syncTrack(
        track: PartyTrack,
        positionMs: Long = 0L,
        isPlaying: Boolean = true,
    ): Result<Unit> = sendControl("setTrack") {
        put("track", json.encodeToJsonElement(PartyTrack.serializer(), track))
        put("positionMs", positionMs.coerceAtLeast(0L))
        put("isPlaying", isPlaying)
    }

    suspend fun publishTrackState(
        song: Song,
        positionMs: Long,
        isPlaying: Boolean,
    ): Result<Unit> = syncTrack(
        track = PartyTrack(
            videoId = song.videoId,
            title = song.title,
            artist = song.artist,
            thumbnailUrl = song.thumbnailUrl,
        ),
        positionMs = positionMs,
        isPlaying = isPlaying,
    )

    suspend fun play(positionMs: Long? = null): Result<Unit> = sendControl("play") {
        positionMs?.let { put("positionMs", it.coerceAtLeast(0L)) }
    }

    suspend fun pause(positionMs: Long? = null): Result<Unit> = sendControl("pause") {
        positionMs?.let { put("positionMs", it.coerceAtLeast(0L)) }
    }

    suspend fun seek(positionMs: Long): Result<Unit> = sendControl("seek") {
        put("positionMs", positionMs.coerceAtLeast(0L))
    }

    fun partyPositionMs(): Long? {
        val pb = _playback.value
        val track = pb.track ?: return null
        if (!pb.isPlaying) return pb.positionMs
        val serverNow = clock.serverNowMs() ?: return pb.effectivePositionMs
        val elapsed = (serverNow - pb.anchorMs).coerceAtLeast(0L)
        val pos = pb.positionMs + elapsed
        val duration = track.durationMs
        return if (duration != null) minOf(pos, duration) else pos
    }

    override fun close() {
        socketJob?.cancel()
        socketJob = null
        activeSession = null
        runCatching { transport.close() }
        ownedScope?.cancel()
    }

    suspend fun toggleQueueVote(videoId: String): Result<Unit> = sendControl("queueVote") {
        put("videoId", videoId)
    }

    suspend fun sendReaction(emoji: String): Result<Unit> = runCatching {
        val clean = emoji.trim()
        if (clean.isEmpty()) return@runCatching
        val session = activeSession ?: throw IllegalStateException("Not connected to a Listen Together room")
        val frame = buildJsonObject {
            put("type", "reaction")
            put("emoji", clean)
            put("id", UUID.randomUUID().toString())
        }
        session.send(frame.toString())
    }

    suspend fun publishKaraokeSync(
        enabled: Boolean,
        vocalLevel: Float,
        lineIndex: Int,
        positionMs: Long,
        trackVideoId: String,
    ): Result<Unit> = runCatching {
        val session = activeSession ?: return@runCatching
        val frame = buildJsonObject {
            put("type", "karaokeSync")
            put("enabled", enabled)
            put("vocalLevel", vocalLevel.coerceIn(0f, 1f))
            put("lineIndex", lineIndex)
            put("positionMs", positionMs.coerceAtLeast(0L))
            put("trackVideoId", trackVideoId)
        }
        session.send(frame.toString())
    }

    private suspend fun sendControl(
        action: String,
        body: JsonObjectBuilder.() -> Unit,
    ): Result<Unit> = runCatching {
        val session = activeSession ?: throw IllegalStateException("Not connected to a Listen Together room")
        val frame = buildJsonObject {
            put("type", "control")
            put("action", action)
            body()
        }
        session.send(frame.toString())
    }

    private suspend fun commitMembershipLocked(httpBase: String, membership: PartyMembership) {
        stopSessionLocked()
        activeHttpBase = httpBase
        activeToken = membership.token
        clock.reset()
        hostOnlyControl = membership.party.hostOnlyControl
        _clockSynced.value = false
        _roundTripMs.value = 0L
        _lastError.value = null
        _playback.value = membership.party.playback
        _queue.value = membership.party.queue
        _karaokeSync.value = membership.party.playback.karaoke
        _roomCode.value = membership.code
        _connectionState.value = ListenTogetherConnectionState.CONNECTING
        _party.value = buildPartyUi(
            code = membership.code,
            you = membership.you,
            members = membership.party.members,
            hostOnly = membership.party.hostOnlyControl,
        )
        socketJob = scope.launch { runSocketLoop(httpBase, membership.code, membership.token) }
    }

    private suspend fun stopSessionLocked() {
        socketJob?.cancel()
        socketJob = null
        val oldSession = activeSession
        activeSession = null
        if (oldSession != null) {
            runCatching { oldSession.close() }
        }
    }

    private fun clearPartyStateLocked() {
        clock.reset()
        hostOnlyControl = false
        activeToken = null
        activeHttpBase = null
        _roomCode.value = null
        _party.value = PartyUi()
        _playback.value = PartyPlayback()
        _queue.value = PartyQueue()
        _karaokeSync.value = null
        _connectionState.value = ListenTogetherConnectionState.OFFLINE
        _clockSynced.value = false
        _roundTripMs.value = 0L
    }

    private suspend fun runSocketLoop(httpBase: String, code: String, token: String) {
        val wsBase = httpBase
            .replaceFirst("https://", "wss://", ignoreCase = true)
            .replaceFirst("http://", "ws://", ignoreCase = true)
        var backoffMs = 1_000L

        while (currentCoroutineContext().isActive && _roomCode.value == code && activeToken == token) {
            try {
                _connectionState.value = ListenTogetherConnectionState.CONNECTING
                transport.openWebSocket(wsBase, code, token) { session ->
                    activeSession = session
                    backoffMs = 1_000L
                    _connectionState.value = ListenTogetherConnectionState.LIVE
                    _lastError.value = null

                    val pingJob = scope.launch { pingLoop(session) }
                    val reportJob = scope.launch { reportLoop(session) }
                    try {
                        while (currentCoroutineContext().isActive) {
                            val text = session.receiveOrNull() ?: break
                            onIncomingFrame(text, session)
                        }
                    } finally {
                        pingJob.cancel()
                        reportJob.cancel()
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (err: Throwable) {
                _lastError.value = err.message
            } finally {
                activeSession = null
            }

            if (!currentCoroutineContext().isActive || _roomCode.value != code || activeToken != token) {
                return
            }
            _connectionState.value = ListenTogetherConnectionState.CONNECTING
            clock.reset()
            _clockSynced.value = false
            delay(backoffMs / 2 + Random.nextLong(backoffMs + 1))
            backoffMs = (backoffMs * 2).coerceAtMost(30_000L)
        }
    }

    private suspend fun pingLoop(session: PartyWebSocketSession) {
        repeat(4) {
            sendPing(session)
            delay(300L)
        }
        while (currentCoroutineContext().isActive) {
            delay(PING_INTERVAL_MS)
            sendPing(session)
        }
    }

    private suspend fun sendPing(session: PartyWebSocketSession) {
        val frame = buildJsonObject {
            put("type", "ping")
            put("clientMs", clock.nowMs())
        }
        runCatching { session.send(frame.toString()) }
    }

    private suspend fun reportLoop(session: PartyWebSocketSession) {
        while (currentCoroutineContext().isActive) {
            delay(REPORT_INTERVAL_MS)
            val pos = partyPositionMs() ?: continue
            val frame = buildJsonObject {
                put("type", "report")
                put("positionMs", pos)
                put("isPlaying", _playback.value.isPlaying)
            }
            runCatching { session.send(frame.toString()) }
        }
    }

    private fun onIncomingFrame(text: String, session: PartyWebSocketSession) {
        val received = clock.nowMs()
        val frame = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        when (frame["type"]?.jsonPrimitive?.contentOrNull) {
            "welcome" -> {
                val party = frame["party"]?.let {
                    runCatching { json.decodeFromJsonElement(PartySnapshot.serializer(), it) }.getOrNull()
                } ?: return
                val you = frame["you"]?.let {
                    runCatching { json.decodeFromJsonElement(PartyMember.serializer(), it) }.getOrNull()
                }
                hostOnlyControl = party.hostOnlyControl
                _roomCode.value = party.code
                _playback.value = party.playback
                _queue.value = party.queue
                _karaokeSync.value = party.playback.karaoke
                _connectionState.value = ListenTogetherConnectionState.LIVE
                _lastError.value = null
                _party.update { current ->
                    buildPartyUi(
                        code = party.code,
                        you = you ?: current.you,
                        members = party.members,
                        hostOnly = party.hostOnlyControl,
                    )
                }
            }

            "pong" -> {
                val sentAt = frame["clientMs"]?.jsonPrimitive?.longOrNull ?: return
                val serverMs = frame["serverMs"]?.jsonPrimitive?.longOrNull ?: return
                clock.record(sentAt, serverMs, received)
                _clockSynced.value = clock.synced
                _roundTripMs.value = clock.roundTripMs
            }

            "state" -> {
                val pb = frame["playback"]?.let {
                    runCatching { json.decodeFromJsonElement(PartyPlayback.serializer(), it) }.getOrNull()
                } ?: return
                if (pb.seq < _playback.value.seq) return
                _playback.value = pb
                _karaokeSync.value = pb.karaoke
                _party.update { current ->
                    buildPartyUi(current.code, current.you, current.members, hostOnlyControl)
                }
                if (pb.queueSeq != _queue.value.seq) {
                    scope.launch {
                        runCatching { session.send(buildJsonObject { put("type", "syncQueue") }.toString()) }
                    }
                }
            }

            "queue" -> {
                val q = frame["queue"]?.let {
                    runCatching { json.decodeFromJsonElement(PartyQueue.serializer(), it) }.getOrNull()
                } ?: return
                if (q.seq < _queue.value.seq) return
                _queue.value = q
                _party.update { current ->
                    buildPartyUi(current.code, current.you, current.members, hostOnlyControl)
                }
            }

            "reaction" -> {
                val emoji = frame["emoji"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return
                val event = PartyReaction(
                    id = frame["id"]?.jsonPrimitive?.contentOrNull.orEmpty().ifBlank { "${received}-${Random.nextInt()}" },
                    emoji = emoji,
                    by = frame["by"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    memberId = frame["memberId"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    atMs = frame["atMs"]?.jsonPrimitive?.longOrNull ?: received,
                )
                _reactions.tryEmit(event)
            }

            "karaokeSync" -> {
                val ks = frame["karaoke"]?.let {
                    runCatching { json.decodeFromJsonElement(PartyKaraokeSync.serializer(), it) }.getOrNull()
                } ?: return
                _karaokeSync.value = ks
                _party.update { current ->
                    buildPartyUi(current.code, current.you, current.members, hostOnlyControl)
                }
            }

            "members" -> {
                val members = frame["members"]?.let {
                    runCatching {
                        json.decodeFromJsonElement(ListSerializer(PartyMember.serializer()), it)
                    }.getOrNull()
                } ?: return
                val nextHostOnly = frame["hostOnlyControl"]?.jsonPrimitive?.booleanOrNull ?: hostOnlyControl
                hostOnlyControl = nextHostOnly
                _party.update { current ->
                    val updatedYou = current.you
                        ?.let { mine -> members.firstOrNull { it.memberId == mine.memberId } }
                        ?: current.you
                    buildPartyUi(
                        code = current.code,
                        you = updatedYou,
                        members = members,
                        hostOnly = nextHostOnly,
                    )
                }
            }

            "error" -> {
                val reason = frame["error"]?.jsonPrimitive?.contentOrNull
                val message = frame["message"]?.jsonPrimitive?.contentOrNull
                _lastError.value = message ?: reason
                if (reason == "bad_token" || reason == "no_such_party") {
                    scope.launch { leaveRoom() }
                }
            }

            "bye" -> {
                scope.launch { leaveRoom() }
            }
        }
    }

    private fun buildPartyUi(
        code: String?,
        you: PartyMember?,
        members: List<PartyMember>,
        hostOnly: Boolean,
    ): PartyUi {
        val inParty = !code.isNullOrBlank()
        val myId = you?.memberId
        val queueItems = _queue.value.items
        val votesMap = queueItems.associate { it.videoId to it.votes }.filterValues { it > 0 }
        val myVotes = if (myId != null) {
            queueItems.filter { myId in it.votedBy }.map { it.videoId }.toSet()
        } else {
            emptySet()
        }
        return PartyUi(
            inParty = inParty,
            controlsLocked = inParty && hostOnly && you?.isHost != true,
            members = members,
            you = you,
            code = code,
            karaokeSync = _karaokeSync.value,
            queueVotes = votesMap,
            myVotes = myVotes,
        )
    }

    private fun resolveHttpBase(server: String): String {
        val normalized = normalizeServerUrl(server)
        return normalized.ifBlank { DEFAULT_SERVER_URL }
    }

    private fun normalizeServerUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    private fun defaultDisplayName(): String =
        System.getProperty("user.name")?.trim()?.takeIf { it.isNotBlank() } ?: "Desktop Listener"

    companion object {
        const val DEFAULT_SERVER_URL = "https://bitchord-listen-together.onrender.com"
        const val CODE_LENGTH = 6
        private const val PING_INTERVAL_MS = 15_000L
        private const val REPORT_INTERVAL_MS = 10_000L
    }
}

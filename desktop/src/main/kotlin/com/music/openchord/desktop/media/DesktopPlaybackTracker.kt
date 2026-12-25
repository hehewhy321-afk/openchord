package com.music.openchord.desktop.media

import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.innertube.StreamResolver
import java.io.Closeable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Registers plays against the signed-in account's YouTube Music history on Desktop,
 * matching Android's `PlaybackTracker` sequence:
 *  - `videostatsPlaybackUrl` once a track becomes audible
 *  - `atrUrl` after `atrAfterSeconds`
 *  - `videostatsWatchtimeUrl` every 30s and once more with `final=1` when finished/changed
 */
class DesktopPlaybackTracker(
    private val isSignedIn: () -> Boolean = { Innertube.cookie != null },
    private val fetchSignatureTimestamp: suspend (String) -> Int? = { StreamResolver.signatureTimestamp(it) },
    private val fetchTracking: suspend (String, Int?) -> Innertube.PlaybackTracking? = { id, sts ->
        Innertube.playbackTracking(id, sts)
    },
    private val generateCpn: () -> String = { Innertube.newCpn() },
    private val sendPlayback: suspend (String, String) -> Int = { url, cpn -> Innertube.pingPlayback(url, cpn) },
    private val sendAtr: suspend (String, String) -> Int = { url, cpn -> Innertube.pingAtr(url, cpn) },
    private val sendWatchtime: suspend (String, String, Long, Boolean) -> Int = { url, cpn, sec, final ->
        Innertube.pingWatchtime(url, cpn, sec, final)
    },
    private val retryDelayMs: Long = OPEN_RETRY_DELAY_MS,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    externalScope: CoroutineScope? = null,
) : Closeable {
    private class Session(
        var videoId: String,
        val cpn: String,
        val tracking: Innertube.PlaybackTracking,
    ) {
        var reportedSeconds: Long = 0L
        var flushingTo: Long = 0L
        var atrSent: Boolean = false
    }

    private val ownedScope: CoroutineScope? =
        if (externalScope == null) CoroutineScope(SupervisorJob() + dispatcher) else null
    private val scope: CoroutineScope = externalScope ?: ownedScope!!

    private val _registeredPlays = MutableStateFlow(0)
    val registeredPlays: StateFlow<Int> = _registeredPlays.asStateFlow()

    private val lock = Mutex()
    @Volatile
    private var session: Session? = null
    @Volatile
    private var opening: String? = null

    fun onPlaying(videoId: String) {
        if (!VIDEO_ID_REGEX.matches(videoId)) return
        if (!isSignedIn()) return
        if (session?.videoId == videoId || opening == videoId) return
        opening = videoId
        scope.launch {
            try {
                openWithRetries(videoId)
            } finally {
                if (opening == videoId) opening = null
            }
        }
    }

    fun onVersionSwapped(fromVideoId: String, toVideoId: String) {
        session?.takeIf { it.videoId == fromVideoId }?.videoId = toVideoId
        if (opening == fromVideoId) opening = toVideoId
    }

    fun onProgress(videoId: String, positionSeconds: Long) {
        val current = session ?: return
        if (current.videoId != videoId) return
        if (!current.atrSent && positionSeconds >= current.tracking.atrAfterSeconds) {
            current.atrSent = true
            val atrUrl = current.tracking.atrUrl
            if (atrUrl != null) {
                scope.launch {
                    runCatching { sendAtr(atrUrl, current.cpn) }
                        .onFailure { TrackLog.w(TAG, "desktop atr ping failed for $videoId: ${it.message}") }
                }
            }
        }
        if (positionSeconds - maxOf(current.reportedSeconds, current.flushingTo) < REPORT_INTERVAL_SECONDS) return
        scope.launch {
            runCatching { flush(current, positionSeconds, final = false) }
                .onFailure { TrackLog.w(TAG, "desktop watchtime ping failed for $videoId: ${it.message}") }
        }
    }

    fun onTrackChanged(positionSeconds: Long) {
        val closing = session ?: return
        session = null
        scope.launch {
            runCatching { flush(closing, positionSeconds, final = true) }
                .onFailure { TrackLog.w(TAG, "desktop final watchtime failed for ${closing.videoId}: ${it.message}") }
        }
    }

    fun onPlaybackFinished(positionSeconds: Long) {
        val closing = session ?: return
        session = null
        scope.launch {
            withContext(NonCancellable) {
                runCatching { flush(closing, positionSeconds, final = true) }
                    .onFailure { TrackLog.w(TAG, "desktop closing watchtime failed for ${closing.videoId}: ${it.message}") }
            }
        }
    }

    private suspend fun openWithRetries(videoId: String) {
        repeat(OPEN_ATTEMPTS) { attempt ->
            if (opening != videoId) return
            val settled = try {
                open(videoId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                TrackLog.w(TAG, "desktop history open failed for $videoId (${attempt + 1}/$OPEN_ATTEMPTS): ${e.message}")
                false
            }
            if (settled) return
            if (attempt < OPEN_ATTEMPTS - 1 && retryDelayMs > 0L) delay(retryDelayMs)
        }
    }

    private suspend fun open(videoId: String): Boolean = lock.withLock {
        val sts = fetchSignatureTimestamp(videoId) ?: return@withLock false
        val tracking = fetchTracking(videoId, sts) ?: return@withLock true
        val fresh = Session(videoId = videoId, cpn = generateCpn(), tracking = tracking)
        sendPlayback(tracking.playbackUrl, fresh.cpn)
        session = fresh
        _registeredPlays.value += 1
        true
    }

    private suspend fun flush(target: Session, positionSeconds: Long, final: Boolean) {
        val url = target.tracking.watchtimeUrl ?: return
        if (!final && positionSeconds <= target.reportedSeconds) return
        target.flushingTo = maxOf(target.flushingTo, positionSeconds)
        lock.withLock {
            sendWatchtime(url, target.cpn, positionSeconds, final)
            target.reportedSeconds = maxOf(target.reportedSeconds, positionSeconds)
        }
    }

    override fun close() {
        session = null
        opening = null
        ownedScope?.cancel()
    }

    companion object {
        private const val TAG = "OpenChordDesktop"
        private const val REPORT_INTERVAL_SECONDS = 30L
        private const val OPEN_ATTEMPTS = 3
        private const val OPEN_RETRY_DELAY_MS = 2_000L
        private val VIDEO_ID_REGEX = Regex("""[A-Za-z0-9_-]{11}""")
    }
}

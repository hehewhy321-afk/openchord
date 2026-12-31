package com.music.bitchord.connect

import kotlin.math.abs

/** Snapshot of a connected peer used to evaluate cross-device auto-resume handoff. */
data class ConnectPeerSnapshot(
    val id: String,
    val name: String,
    val platform: String,
    val form: String,
    val state: State?,
    val queue: Queue?,
    val interpolatedPositionMs: Long,
)

/** A pending "Continue 'Song' from 1:42 on PC/Phone?" handoff suggestion. */
data class ConnectHandoffCandidate(
    val peerId: String,
    val peerName: String,
    val peerPlatform: String,
    val peerForm: String,
    val track: ConnectTrack,
    val queueTracks: List<ConnectTrack>,
    val queueIndex: Int,
    val positionMs: Long,
    val durationMs: Long,
    val peerPlaying: Boolean,
    val repeat: String,
    val shuffle: Boolean,
) {
    val dismissalKey: String
        get() = "$peerId:${track.id}:${positionMs / 15_000L}"

    fun promptHeadline(localDeviceLabel: String): String {
        val ts = formatConnectDuration(positionMs.coerceAtLeast(0L))
        return "Continue '${track.title}' from $ts on $localDeviceLabel?"
    }

    fun promptSubtitle(): String =
        if (peerPlaying) "Playing on $peerName" else "Paused on $peerName"
}

/**
 * Selects the best connected peer track to offer for Spotify Connect–style
 * queue + timestamp auto-resume handoff.
 */
fun selectConnectHandoffCandidate(
    peers: List<ConnectPeerSnapshot>,
    localIsPlaying: Boolean,
    localCurrentTrackId: String?,
    localPositionMs: Long,
    dismissedKeys: Set<String>,
    activeRemoteSpeakerPeerId: String? = null,
): ConnectHandoffCandidate? {
    if (localIsPlaying || peers.isEmpty()) return null

    val ranked = peers.mapNotNull { peer ->
        if (peer.id == activeRemoteSpeakerPeerId) return@mapNotNull null
        val state = peer.state ?: return@mapNotNull null
        val track = state.track ?: return@mapNotNull null
        if (!isPortableConnectTrackId(track.id) || state.ended) return@mapNotNull null

        val dur = (state.durationMs.takeIf { it > 0L } ?: track.durationMs ?: 0L).coerceAtLeast(0L)
        val pos = peer.interpolatedPositionMs.coerceAtLeast(0L).let {
            if (dur > 0L) it.coerceAtMost(dur) else it
        }
        val hasResumableState = state.active || state.playing || pos > 0L
        if (!hasResumableState) return@mapNotNull null

        if (localCurrentTrackId == track.id && abs(localPositionMs - pos) < 5_000L) {
            return@mapNotNull null
        }

        val queueTracks = peer.queue?.tracks
            ?.filter { isPortableConnectTrackId(it.id) }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(track)
        val queueIndex = when {
            peer.queue != null && peer.queue.index in queueTracks.indices && queueTracks[peer.queue.index].id == track.id -> peer.queue.index
            else -> queueTracks.indexOfFirst { it.id == track.id }.takeIf { it >= 0 } ?: 0
        }

        val candidate = ConnectHandoffCandidate(
            peerId = peer.id,
            peerName = peer.name,
            peerPlatform = peer.platform,
            peerForm = peer.form,
            track = track,
            queueTracks = queueTracks,
            queueIndex = queueIndex,
            positionMs = pos,
            durationMs = dur,
            peerPlaying = state.playing,
            repeat = state.repeat,
            shuffle = state.shuffle,
        )
        if (candidate.dismissalKey in dismissedKeys) return@mapNotNull null

        val score = (if (state.playing) 100 else 0) + (if (state.active) 40 else 0) + (if (pos > 0L) 10 else 0)
        score to candidate
    }

    return ranked.maxByOrNull { it.first }?.second
}

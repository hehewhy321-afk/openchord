package com.music.bitchord.connect

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConnectHandoffTest {

    private val track = ConnectTrack(
        id = "dQw4w9WgXcQ",
        title = "Never Gonna Give You Up",
        artist = "Rick Astley",
        durationMs = 213_000L,
    )

    private fun peer(
        playing: Boolean = false,
        active: Boolean = true,
        posMs: Long = 102_000L,
        ended: Boolean = false,
        id: String = "pc-1",
    ) = ConnectPeerSnapshot(
        id = id,
        name = "Studio PC",
        platform = "windows",
        form = "desktop",
        state = State(
            active = active,
            playing = playing,
            ended = ended,
            track = track,
            positionMs = posMs,
            durationMs = 213_000L,
        ),
        queue = Queue(tracks = listOf(track), index = 0),
        interpolatedPositionMs = posMs,
    )

    @Test
    fun promptsForPausedPeerWhenLocalIsIdle() {
        val candidate = selectConnectHandoffCandidate(
            peers = listOf(peer(playing = false, posMs = 102_000L)),
            localIsPlaying = false,
            localCurrentTrackId = null,
            localPositionMs = 0L,
            dismissedKeys = emptySet(),
        )
        assertNotNull(candidate)
        assertEquals(102_000L, candidate.positionMs)
        assertTrue(candidate.promptHeadline("Phone").contains("1:42"))
        assertTrue(candidate.promptSubtitle().contains("Paused"))
    }

    @Test
    fun suppressedWhileLocalIsPlayingOrSamePositionOrDismissed() {
        val p = peer(playing = false, posMs = 102_000L)
        assertNull(
            selectConnectHandoffCandidate(listOf(p), localIsPlaying = true, null, 0L, emptySet()),
        )
        assertNull(
            selectConnectHandoffCandidate(listOf(p), localIsPlaying = false, track.id, 100_000L, emptySet()),
        )
        val first = selectConnectHandoffCandidate(listOf(p), false, null, 0L, emptySet())!!
        assertNull(
            selectConnectHandoffCandidate(listOf(p), false, null, 0L, setOf(first.dismissalKey)),
        )
        assertNull(
            selectConnectHandoffCandidate(listOf(p), false, null, 0L, emptySet(), activeRemoteSpeakerPeerId = "pc-1"),
        )
    }

    @Test
    fun prioritizesActivelyPlayingPeer() {
        val paused = peer(playing = false, posMs = 30_000L, id = "pc-paused")
        val playing = peer(playing = true, posMs = 60_000L, id = "pc-playing")
        val chosen = selectConnectHandoffCandidate(listOf(paused, playing), false, null, 0L, emptySet())
        assertEquals("pc-playing", chosen?.peerId)
    }
}

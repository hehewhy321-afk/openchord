package com.music.openchord.desktop.media

import com.music.bitchord.data.innertube.Innertube
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopPlaybackTrackerTest {

    @Test(timeout = 10_000L)
    fun `registers playback sends atr and periodic watchtime and flushes final on track change`() = runBlocking {
        val events = CopyOnWriteArrayList<String>()
        val tracker = DesktopPlaybackTracker(
            isSignedIn = { true },
            fetchSignatureTimestamp = { 20001 },
            fetchTracking = { _, _ ->
                Innertube.PlaybackTracking(
                    playbackUrl = "https://s.youtube.com/playback",
                    watchtimeUrl = "https://s.youtube.com/watchtime",
                    atrUrl = "https://s.youtube.com/atr",
                    atrAfterSeconds = 5L,
                )
            },
            generateCpn = { "cpn-1234" },
            sendPlayback = { url, cpn ->
                events += "playback:$url:$cpn"
                204
            },
            sendAtr = { url, cpn ->
                events += "atr:$url:$cpn"
                204
            },
            sendWatchtime = { _, cpn, sec, final ->
                events += "watch:$sec:$final:$cpn"
                204
            },
            retryDelayMs = 0L,
        )
        try {
            tracker.onPlaying("dQw4w9WgXcQ")
            withTimeout(5_000L) {
                tracker.registeredPlays.first { it == 1 }
            }
            assertTrue(events.contains("playback:https://s.youtube.com/playback:cpn-1234"))

            // Below ATR threshold
            tracker.onProgress("dQw4w9WgXcQ", 3L)
            kotlinx.coroutines.delay(50L)
            assertTrue(events.none { it.startsWith("atr:") })

            // Cross ATR threshold
            tracker.onProgress("dQw4w9WgXcQ", 6L)
            withTimeout(5_000L) {
                while (events.none { it.startsWith("atr:") }) kotlinx.coroutines.delay(15L)
            }
            assertEquals(1, events.count { it.startsWith("atr:") })

            // 30s watchtime cadence
            tracker.onProgress("dQw4w9WgXcQ", 31L)
            withTimeout(5_000L) {
                while (!events.contains("watch:31:false:cpn-1234")) kotlinx.coroutines.delay(15L)
            }

            // Final flush on track change
            tracker.onTrackChanged(95L)
            withTimeout(5_000L) {
                while (!events.contains("watch:95:true:cpn-1234")) kotlinx.coroutines.delay(15L)
            }
        } finally {
            tracker.close()
        }
    }

    @Test(timeout = 10_000L)
    fun `ignores non-youtube ids`() = runBlocking {
        val events = CopyOnWriteArrayList<String>()
        val tracker = DesktopPlaybackTracker(
            isSignedIn = { true },
            fetchSignatureTimestamp = { 20001 },
            fetchTracking = { _, _ ->
                events += "fetch"
                null
            },
            retryDelayMs = 0L,
        )
        try {
            tracker.onPlaying("local:/song.mp3")
            tracker.onPlaying("short")
            kotlinx.coroutines.delay(80L)
            assertTrue(events.isEmpty())
        } finally {
            tracker.close()
        }
    }
}

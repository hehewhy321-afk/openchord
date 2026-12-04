package com.music.openchord.desktop.media

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.LyricsProviderState
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopLyricsControllerTest {

    private fun song(id: String, durationText: String = "3:30") = Song(
        videoId = id,
        title = "Title $id",
        artist = "Artist $id",
        thumbnailUrl = null,
        durationText = durationText,
    )

    private fun lines(text: String) = listOf(LyricLine(timeMs = 1_000L, text = text))

    @Test(timeout = 10_000L)
    fun `loadForSong updates lyrics source providerStates and clears unavailable on success`(): Unit = runBlocking {
        val expectedLines = lines("Hello world")
        val result = LyricsRepository.Result(LyricsSource.LRCLIB, expectedLines)
        val controller = DesktopLyricsController(
            fetchFromProviders = { request ->
                request.onSourceStarted(LyricsSource.LRC_RED)
                request.onSourceResult(LyricsSource.LRC_RED, null)
                request.onSourceStarted(LyricsSource.LRCLIB)
                request.onSourceResult(LyricsSource.LRCLIB, result)
                LyricsFetchOutcome(selected = result)
            },
        )
        try {
            controller.loadForSong(song("s1"))
            withTimeout(2_000) {
                while (controller.lyrics.value == null) delay(10)
            }

            assertEquals(expectedLines, controller.lyrics.value)
            assertEquals(LyricsSource.LRCLIB, controller.source.value)
            assertFalse(controller.unavailable.value)
            assertEquals(LyricsProviderState.NOT_FOUND, controller.providerStates.value[LyricsSource.LRC_RED])
            assertEquals(LyricsProviderState.FOUND, controller.providerStates.value[LyricsSource.LRCLIB])
        } finally {
            controller.close()
        }
    }

    @Test(timeout = 10_000L)
    fun `loadForSong marks unavailable when all providers miss`(): Unit = runBlocking {
        val controller = DesktopLyricsController(
            fetchFromProviders = { request ->
                request.onSourceStarted(LyricsSource.LRCLIB)
                request.onSourceResult(LyricsSource.LRCLIB, null)
                LyricsFetchOutcome(selected = null)
            },
        )
        try {
            controller.loadForSong(song("missing"))
            withTimeout(2_000) {
                while (!controller.unavailable.value) delay(10)
            }

            assertNull(controller.lyrics.value)
            assertNull(controller.source.value)
            assertTrue(controller.unavailable.value)
            assertEquals(LyricsProviderState.NOT_FOUND, controller.providerStates.value[LyricsSource.LRCLIB])
        } finally {
            controller.close()
        }
    }

    @Test(timeout = 10_000L)
    fun `loadForSong cancels stale song load when a newer song is requested`(): Unit = runBlocking {
        val firstStarted = CompletableDeferred<Unit>()
        val firstCancelled = CompletableDeferred<Unit>()
        val song2Lines = lines("Second song lyrics")

        val controller = DesktopLyricsController(
            fetchFromProviders = { request ->
                if (request.song.videoId == "s1") {
                    firstStarted.complete(Unit)
                    try {
                        delay(60_000L)
                    } finally {
                        firstCancelled.complete(Unit)
                    }
                    LyricsFetchOutcome(selected = LyricsRepository.Result(LyricsSource.GENIUS, lines("Stale")))
                } else {
                    val res = LyricsRepository.Result(LyricsSource.BETTER_LYRICS, song2Lines)
                    request.onSourceStarted(LyricsSource.BETTER_LYRICS)
                    request.onSourceResult(LyricsSource.BETTER_LYRICS, res)
                    LyricsFetchOutcome(selected = res)
                }
            },
        )
        try {
            controller.loadForSong(song("s1"))
            withTimeout(2_000) { firstStarted.await() }

            controller.loadForSong(song("s2"))
            withTimeout(2_000) {
                firstCancelled.await()
                while (controller.lyrics.value == null) delay(10)
            }

            assertEquals(song2Lines, controller.lyrics.value)
            assertEquals(LyricsSource.BETTER_LYRICS, controller.source.value)
            assertFalse(controller.unavailable.value)
        } finally {
            controller.close()
        }
    }

    @Test(timeout = 10_000L)
    fun `loadForSong caches song results across song switches`(): Unit = runBlocking {
        val fetchCount = AtomicInteger(0)
        val s1Lines = lines("Song One")
        val s2Lines = lines("Song Two")

        val controller = DesktopLyricsController(
            fetchFromProviders = { request ->
                fetchCount.incrementAndGet()
                val res = when (request.song.videoId) {
                    "s1" -> LyricsRepository.Result(LyricsSource.LRC_RED, s1Lines)
                    else -> LyricsRepository.Result(LyricsSource.LRCLIB, s2Lines)
                }
                request.onSourceStarted(res.source)
                request.onSourceResult(res.source, res)
                LyricsFetchOutcome(selected = res)
            },
        )
        try {
            controller.loadForSong(song("s1"))
            withTimeout(2_000) {
                while (controller.source.value != LyricsSource.LRC_RED) delay(10)
            }
            assertEquals(1, fetchCount.get())

            controller.loadForSong(song("s2"))
            withTimeout(2_000) {
                while (controller.source.value != LyricsSource.LRCLIB) delay(10)
            }
            assertEquals(2, fetchCount.get())

            // Returning to s1 uses cached result with no extra fetch
            controller.loadForSong(song("s1"))
            withTimeout(2_000) {
                while (controller.source.value != LyricsSource.LRC_RED) delay(10)
            }
            assertEquals(s1Lines, controller.lyrics.value)
            assertEquals(2, fetchCount.get())
        } finally {
            controller.close()
        }
    }

    @Test(timeout = 10_000L)
    fun `selectProvider switches cached hit immediately, ignores miss, and fetches untouched source`(): Unit = runBlocking {
        val fetchCalls = mutableListOf<Set<LyricsSource>>()
        val lrcRedLines = lines("From LRC_RED")
        val betterLines = lines("From BETTER_LYRICS")
        val lrclibLines = lines("From LRCLIB")

        val controller = DesktopLyricsController(
            fetchFromProviders = { request ->
                fetchCalls += request.sources
                if (request.sources == setOf(LyricsSource.LRCLIB)) {
                    val res = LyricsRepository.Result(LyricsSource.LRCLIB, lrclibLines)
                    request.onSourceStarted(LyricsSource.LRCLIB)
                    request.onSourceResult(LyricsSource.LRCLIB, res)
                    LyricsFetchOutcome(selected = res)
                } else {
                    val lrcRedRes = LyricsRepository.Result(LyricsSource.LRC_RED, lrcRedLines)
                    val betterRes = LyricsRepository.Result(LyricsSource.BETTER_LYRICS, betterLines)
                    request.onSourceStarted(LyricsSource.LRC_RED)
                    request.onSourceResult(LyricsSource.LRC_RED, lrcRedRes)
                    request.onSourceStarted(LyricsSource.BETTER_LYRICS)
                    request.onSourceResult(LyricsSource.BETTER_LYRICS, betterRes)
                    request.onSourceStarted(LyricsSource.KUGOU)
                    request.onSourceResult(LyricsSource.KUGOU, null)
                    LyricsFetchOutcome(selected = lrcRedRes)
                }
            },
        )
        try {
            controller.loadForSong(song("s1"))
            withTimeout(2_000) {
                while (controller.source.value != LyricsSource.LRC_RED) delay(10)
            }
            assertEquals(1, fetchCalls.size)

            // Cached FOUND provider switches synchronously without network call
            controller.selectProvider(LyricsSource.BETTER_LYRICS)
            assertEquals(LyricsSource.BETTER_LYRICS, controller.source.value)
            assertEquals(betterLines, controller.lyrics.value)
            assertEquals(1, fetchCalls.size)

            // NOT_FOUND provider is inert
            controller.selectProvider(LyricsSource.KUGOU)
            assertEquals(LyricsSource.BETTER_LYRICS, controller.source.value)
            assertEquals(1, fetchCalls.size)

            // Untouched provider fetches on demand and activates upon completion
            controller.selectProvider(LyricsSource.LRCLIB)
            withTimeout(2_000) {
                while (controller.source.value != LyricsSource.LRCLIB) delay(10)
            }
            assertEquals(lrclibLines, controller.lyrics.value)
            assertEquals(2, fetchCalls.size)
            assertEquals(setOf(LyricsSource.LRCLIB), fetchCalls.last())
        } finally {
            controller.close()
        }
    }
}

package com.music.openchord.desktop.platform

import com.music.bitchord.data.LikeState
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URI
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class DesktopLikesAndDownloadsTest {

    private lateinit var tempDir: Path

    @Before
    fun setUp() {
        LikeState.clear()
        tempDir = Files.createTempDirectory("openchord-likes-dl-test")
    }

    @After
    fun tearDown() {
        LikeState.clear()
        tempDir.toFile().deleteRecursively()
    }

    private fun sampleSong(id: String, title: String = "Track $id") = Song(
        videoId = id,
        title = title,
        artist = "Artist $id",
        thumbnailUrl = "https://example.com/$id.jpg",
        durationText = "3:21",
        albumName = "Album $id",
    )

    @Test
    fun `offline likes persist across restarts, keep pending on error, and flush when online`() = runBlocking {
        val likesFile = tempDir.resolve("likes.json")
        val song1 = sampleSong("vid1", "Midnight Signal")
        val song2 = sampleSong("vid2", "Daybreak")

        val store1 = DesktopLikesStore(likesFile)
        store1.recordRating(song1.videoId, LikeStatus.LIKE, song1, queueForAccountSync = true)
        store1.recordRating(song2.videoId, LikeStatus.INDIFFERENT, song2, queueForAccountSync = true)

        assertEquals(LikeStatus.LIKE, store1.localRatingOf("vid1"))
        assertEquals(listOf("vid1"), store1.likedSongs.value.map { it.videoId })
        assertEquals(LikeStatus.LIKE, LikeState.overrides.value["vid1"])
        assertEquals(LikeStatus.INDIFFERENT, LikeState.overrides.value["vid2"])

        // Simulate app restart while offline / signed out.
        LikeState.clear()
        val store2 = DesktopLikesStore(likesFile)
        assertEquals(LikeStatus.LIKE, store2.localRatingOf("vid1"))
        assertEquals(LikeStatus.INDIFFERENT, store2.localRatingOf("vid2"))
        assertEquals(listOf("vid1"), store2.likedSongs.value.map { it.videoId })
        assertEquals(
            mapOf("vid1" to LikeStatus.LIKE, "vid2" to LikeStatus.INDIFFERENT),
            store2.pendingSync.value,
        )
        assertEquals(LikeStatus.LIKE, LikeState.overrides.value["vid1"])

        // When signed out, flush does nothing.
        val notSignedIn = store2.flushPending(
            canSyncRemote = { false },
            rateRemote = { _, _ -> error("Should not be called when cannot sync") },
        )
        assertEquals(0, notSignedIn)
        assertEquals(2, store2.pendingSync.value.size)

        // When online call fails, ratings stay locally and remain pending.
        val failedSync = store2.flushPending(
            canSyncRemote = { true },
            rateRemote = { _, _ -> Result.failure(RuntimeException("network timeout")) },
        )
        assertEquals(0, failedSync)
        assertEquals(2, store2.pendingSync.value.size)
        assertEquals(LikeStatus.LIKE, store2.localRatingOf("vid1"))

        // When online call succeeds, pending items flush and unlikes trigger callback.
        val sent = mutableListOf<Pair<String, LikeStatus>>()
        val unliked = mutableListOf<String>()
        val succeeded = store2.flushPending(
            canSyncRemote = { true },
            rateRemote = { id, status ->
                sent += id to status
                Result.success(Unit)
            },
            onUnlikedRemote = { id -> unliked += id },
        )
        assertEquals(2, succeeded)
        assertEquals(listOf("vid1" to LikeStatus.LIKE, "vid2" to LikeStatus.INDIFFERENT), sent)
        assertEquals(listOf("vid2"), unliked)
        assertTrue(store2.pendingSync.value.isEmpty())

        // Persisted flush state survives another reload.
        val store3 = DesktopLikesStore(likesFile)
        assertTrue(store3.pendingSync.value.isEmpty())
        assertEquals(listOf("vid1"), store3.likedSongs.value.map { it.videoId })
    }

    @Test
    fun `markSynced and clearSyncedOnAccountChange retain only pending ratings`() {
        val likesFile = tempDir.resolve("likes-account.json")
        val store = DesktopLikesStore(likesFile)
        val syncedSong = sampleSong("synced1")
        val pendingSong = sampleSong("pending1")

        store.recordRating(syncedSong.videoId, LikeStatus.LIKE, syncedSong, queueForAccountSync = false)
        store.recordRating(pendingSong.videoId, LikeStatus.LIKE, pendingSong, queueForAccountSync = true)

        // Mismatched status should not clear pending.
        store.markSynced("pending1", LikeStatus.INDIFFERENT)
        assertEquals(LikeStatus.LIKE, store.pendingSync.value["pending1"])

        store.clearSyncedOnAccountChange()

        assertNull(store.localRatingOf("synced1"))
        assertEquals(LikeStatus.LIKE, store.localRatingOf("pending1"))
        assertEquals(listOf("pending1"), store.likedSongs.value.map { it.videoId })
        assertNull(LikeState.overrides.value["synced1"])
        assertEquals(LikeStatus.LIKE, LikeState.overrides.value["pending1"])
    }

    @Test(timeout = 10_000L)
    fun `downloadSong writes via part file, cleans up part on HTTP error, and deletes cleanly`() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val payload = "FAKE-WEBM-AUDIO-BYTES-1234567890".toByteArray()
        server.createContext("/good") { ex ->
            assertEquals("Bearer test-token", ex.requestHeaders.getFirst("Authorization"))
            ex.responseHeaders.add("Content-Length", payload.size.toString())
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.createContext("/error") { ex ->
            val err = "Not found".toByteArray()
            ex.sendResponseHeaders(404, err.size.toLong())
            ex.responseBody.use { it.write(err) }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val downloadsDir = tempDir.resolve("downloads")
            val indexFile = tempDir.resolve("downloads-index.json")

            val manager = DesktopDownloadsManager(
                downloadsDir = downloadsDir,
                indexFile = indexFile,
                resolver = { song ->
                    when (song.videoId) {
                        "good1" -> ResolvedDownload(
                            url = "$baseUrl/good",
                            headers = mapOf("Authorization" to "Bearer test-token"),
                            extension = "webm",
                        )
                        "bad1" -> ResolvedDownload(
                            url = "$baseUrl/error",
                            headers = emptyMap(),
                            extension = "m4a",
                        )
                        else -> null
                    }
                },
            )

            // Successful download
            val goodSong = sampleSong("good1", "Good Track")
            val success = manager.downloadSong(goodSong)
            assertTrue(success.isSuccess)
            val entry = success.getOrThrow()
            val expectedFile = downloadsDir.resolve("good1.webm")
            assertEquals(expectedFile.toAbsolutePath().toString(), entry.filePath)
            assertTrue(Files.isRegularFile(expectedFile))
            assertFalse(Files.exists(downloadsDir.resolve("good1.webm.part")))
            assertEquals(payload.toList(), Files.readAllBytes(expectedFile).toList())
            assertTrue(manager.downloadedIds.value.contains("good1"))
            val uri = manager.localFileUriFor("good1")
            assertNotNull(uri)
            assertEquals(expectedFile.toAbsolutePath(), Path.of(URI.create(uri!!)))
            assertTrue(manager.activeProgress.value.isEmpty())

            // Reload index from disk
            val reloaded = DesktopDownloadsManager(
                downloadsDir = downloadsDir,
                indexFile = indexFile,
                resolver = { null },
            )
            assertTrue(reloaded.downloadedIds.value.contains("good1"))
            assertNotNull(reloaded.localFileUriFor("good1"))

            // HTTP 404 failure cleans up .part file and never marks downloaded
            val badSong = sampleSong("bad1", "Bad Track")
            val failure = manager.downloadSong(badSong)
            assertTrue(failure.isFailure)
            assertFalse(Files.exists(downloadsDir.resolve("bad1.m4a")))
            assertFalse(Files.exists(downloadsDir.resolve("bad1.m4a.part")))
            assertFalse(manager.downloadedIds.value.contains("bad1"))
            assertNull(manager.localFileUriFor("bad1"))
            assertTrue(manager.activeProgress.value.isEmpty())

            // Delete download removes file and index entry
            manager.deleteDownload("good1")
            assertFalse(Files.exists(expectedFile))
            assertFalse(manager.downloadedIds.value.contains("good1"))
            assertNull(manager.localFileUriFor("good1"))

            val reloadedAfterDelete = DesktopDownloadsManager(
                downloadsDir = downloadsDir,
                indexFile = indexFile,
                resolver = { null },
            )
            assertFalse(reloadedAfterDelete.downloadedIds.value.contains("good1"))
        } finally {
            server.stop(0)
        }
    }

    @Test(timeout = 10_000L)
    fun `downloadSong removes part file when cancelled mid-transfer`() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/slow") { ex ->
            ex.sendResponseHeaders(200, 1024 * 1024L)
            ex.responseBody.use { out ->
                out.write(ByteArray(1024))
                out.flush()
                started.complete(Unit)
                try {
                    Thread.sleep(5_000)
                } catch (_: InterruptedException) {
                }
            }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val downloadsDir = tempDir.resolve("dl-cancel")
            val indexFile = tempDir.resolve("dl-cancel.json")
            val manager = DesktopDownloadsManager(
                downloadsDir = downloadsDir,
                indexFile = indexFile,
                resolver = { ResolvedDownload("$baseUrl/slow", extension = "m4a") },
            )

            val job = async(Dispatchers.IO) {
                manager.downloadSong(sampleSong("slow1"))
            }
            withTimeout(3_000) {
                started.await()
                while (!Files.exists(downloadsDir.resolve("slow1.m4a.part"))) {
                    delay(10)
                }
            }
            job.cancel(CancellationException("user cancelled"))
            runCatching { job.await() }

            assertFalse(Files.exists(downloadsDir.resolve("slow1.m4a")))
            assertFalse(Files.exists(downloadsDir.resolve("slow1.m4a.part")))
            assertFalse(manager.downloadedIds.value.contains("slow1"))
            assertTrue(manager.activeProgress.value.isEmpty())
        } finally {
            server.stop(0)
        }
    }

    @Test(timeout = 10_000L)
    fun `syncLikedSongs skips already downloaded tracks and respects bounded concurrency`() = runBlocking {
        val activeCount = AtomicInteger(0)
        val maxObserved = AtomicInteger(0)
        val resolvedIds = CopyOnWriteArrayList<String>()

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/track") { ex ->
            val current = activeCount.incrementAndGet()
            maxObserved.accumulateAndGet(current, ::maxOf)
            try {
                Thread.sleep(80)
                val body = "AUDIO-${ex.requestURI.query}".toByteArray()
                ex.sendResponseHeaders(200, body.size.toLong())
                ex.responseBody.use { it.write(body) }
            } finally {
                activeCount.decrementAndGet()
            }
        }
        server.start()
        try {
            val baseUrl = "http://127.0.0.1:${server.address.port}"
            val downloadsDir = tempDir.resolve("dl-sync")
            val indexFile = tempDir.resolve("dl-sync.json")
            val manager = DesktopDownloadsManager(
                downloadsDir = downloadsDir,
                indexFile = indexFile,
                maxConcurrent = 2,
                resolver = { song ->
                    resolvedIds += song.videoId
                    if (song.videoId == "fail1") {
                        null
                    } else {
                        ResolvedDownload("$baseUrl/track?id=${song.videoId}", extension = "webm")
                    }
                },
            )

            val t1 = sampleSong("t1")
            assertTrue(manager.downloadSong(t1).isSuccess)
            resolvedIds.clear()

            val t2 = sampleSong("t2")
            val t3 = sampleSong("t3")
            val t4 = sampleSong("t4")
            val fail1 = sampleSong("fail1")

            manager.syncLikedSongs(listOf(t1, t2, t3, fail1, t4))

            assertFalse("Already downloaded track t1 should be skipped", "t1" in resolvedIds)
            assertEquals(setOf("t1", "t2", "t3", "t4"), manager.downloadedIds.value)
            assertTrue("Concurrency $maxObserved should be <= 2", maxObserved.get() in 1..2)
        } finally {
            server.stop(0)
        }
    }

    @Test(timeout = 10_000L)
    fun `googlevideo download uses bounded 512KiB Range chunks and retries 403 via re-resolve`() = runBlocking {
        val totalSize = 1_100_000 // > 2 chunks of 512 KiB
        val fullPayload = ByteArray(totalSize) { idx -> ((idx * 31 + 7) and 0xFF).toByte() }
        val requestedRanges = CopyOnWriteArrayList<String>()
        val resolveCount = AtomicInteger(0)

        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/videoplayback") { ex ->
            val rangeHeader = ex.requestHeaders.getFirst("Range")
            if (rangeHeader != null) {
                requestedRanges += rangeHeader
            }
            val query = ex.requestURI.query.orEmpty()
            // Fail on the second chunk of the first URL with HTTP 403
            if (query.contains("attempt=1") && rangeHeader != null && !rangeHeader.startsWith("bytes=0-")) {
                val err = "Forbidden".toByteArray()
                ex.sendResponseHeaders(403, err.size.toLong())
                ex.responseBody.use { it.write(err) }
                return@createContext
            }

            val spec = rangeHeader?.removePrefix("bytes=").orEmpty()
            val start = spec.substringBefore('-').toIntOrNull() ?: 0
            val rawEnd = spec.substringAfter('-', "").toIntOrNull() ?: (totalSize - 1)
            val end = minOf(rawEnd, totalSize - 1)
            val slice = fullPayload.copyOfRange(start, end + 1)
            ex.responseHeaders.add("Content-Range", "bytes $start-$end/$totalSize")
            ex.responseHeaders.add("Content-Length", slice.size.toString())
            ex.sendResponseHeaders(206, slice.size.toLong())
            ex.responseBody.use { it.write(slice) }
        }
        server.start()
        try {
            val port = server.address.port
            val client = okhttp3.OkHttpClient.Builder()
                .addInterceptor { chain ->
                    val req = chain.request()
                    val redirected = req.url.newBuilder()
                        .scheme("http")
                        .host("127.0.0.1")
                        .port(port)
                        .build()
                    chain.proceed(req.newBuilder().url(redirected).build())
                }
                .build()

            val downloadsDir = tempDir.resolve("gv-dl")
            val indexFile = tempDir.resolve("gv-index.json")
            val manager = DesktopDownloadsManager(
                downloadsDir = downloadsDir,
                indexFile = indexFile,
                client = client,
                resolver = { song ->
                    val attempt = resolveCount.incrementAndGet()
                    ResolvedDownload(
                        url = "https://rr1---sn-test.googlevideo.com/videoplayback?id=${song.videoId}&clen=$totalSize&attempt=$attempt",
                        headers = mapOf("User-Agent" to "OpenChord-Test"),
                        extension = "m4a",
                    )
                },
            )

            val result = manager.downloadSong(sampleSong("gv1", "Range Track"))
            assertTrue(result.isSuccess)
            assertEquals(2, resolveCount.get())
            val outFile = downloadsDir.resolve("gv1.m4a")
            assertTrue(Files.isRegularFile(outFile))
            assertEquals(fullPayload.toList(), Files.readAllBytes(outFile).toList())
            assertTrue("Expected at least 3 Range requests", requestedRanges.size >= 3)
            for (range in requestedRanges) {
                val bounds = range.removePrefix("bytes=").split('-')
                val len = bounds[1].toLong() - bounds[0].toLong() + 1L
                assertTrue("Range chunk $range exceeded 512 KiB", len <= 512L * 1024L)
            }

            manager.removeDownload("gv1")
            assertFalse(Files.exists(outFile))
            assertFalse(manager.downloadedIds.value.contains("gv1"))
        } finally {
            server.stop(0)
        }
    }
}

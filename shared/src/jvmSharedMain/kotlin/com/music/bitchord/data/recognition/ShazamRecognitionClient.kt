// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.data.recognition

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID
import kotlin.random.Random

object ShazamRecognitionClient {
    private const val MIN_REQUEST_INTERVAL_MS = 1200L
    private val json = Json { ignoreUnknownKeys = true }
    private val client by lazy {
        HttpClient(OkHttp) {
            install(HttpTimeout) {
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 35_000
                requestTimeoutMillis = 65_000
            }
        }
    }
    private val mutex = Mutex()
    private var lastRequestAtMs = 0L
    private val cache = RecognitionResultCache()

    private val userAgents = listOf(
        "Dalvik/2.1.0 (Linux; U; Android 13; Pixel 7 Build/TQ3A)",
        "Dalvik/2.1.0 (Linux; U; Android 12; SM-G991B Build/SP1A)",
        "Dalvik/2.1.0 (Linux; U; Android 14; Pixel 8 Build/UQ1A)",
    )
    private val timezones = listOf("Europe/London", "Europe/Paris", "America/New_York", "America/Los_Angeles", "Asia/Tokyo")
    private val youtubeIdRegex = Regex("""(?:youtu\.be/|v=|shorts/|embed/)([A-Za-z0-9_-]{11})""")

    suspend fun recognize(
        signature: String,
        sampleDurationMs: Long,
        hl: String = "en",
        gl: String = "US",
    ): Result<RecognitionResult> {
        cache.get(signature)?.let { return Result.success(it) }

        repeat(3) { attempt ->
            mutex.withLock {
                val now = System.currentTimeMillis()
                val elapsed = now - lastRequestAtMs
                if (elapsed in 0 until MIN_REQUEST_INTERVAL_MS) {
                    delay(MIN_REQUEST_INTERVAL_MS - elapsed)
                }
                lastRequestAtMs = System.currentTimeMillis()
            }
            try {
                val result = performRecognition(signature, sampleDurationMs, hl, gl)
                cache.put(signature, result)
                return Result.success(result)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (attempt == 2 || e is NoRecognitionMatchException) {
                    return Result.failure(e)
                }
                delay(1000L * (attempt + 1))
            }
        }
        return Result.failure(IllegalStateException("Recognition failed"))
    }

    private suspend fun performRecognition(
        signature: String,
        sampleDurationMs: Long,
        hl: String,
        gl: String,
    ): RecognitionResult {
        val timestampSec = System.currentTimeMillis() / 1000L
        val body = buildJsonObject {
            put(
                "geolocation",
                buildJsonObject {
                    put("altitude", Random.nextDouble(100.0, 500.0))
                    put("latitude", Random.nextDouble(-90.0, 90.0))
                    put("longitude", Random.nextDouble(-180.0, 180.0))
                },
            )
            put(
                "signature",
                buildJsonObject {
                    put("samplems", sampleDurationMs)
                    put("timestamp", timestampSec)
                    put("uri", signature)
                },
            )
            put("timestamp", timestampSec)
            put("timezone", timezones.random())
        }.toString()

        val resolvedHl = hl.substringBefore('-').ifBlank { "en" }
        val resolvedGl = gl.ifBlank { "US" }
        val deviceId = UUID.randomUUID().toString().uppercase()
        val sessionId = UUID.randomUUID().toString()
        val url = "https://amp.shazam.com/discovery/v5/$resolvedHl/$resolvedGl/android/-/tag/$deviceId/$sessionId" +
            "?sync=true&webv3=true&sampling=true&connected=&shazamapiversion=v3&sharehub=true&video=v3"

        val response = client.post(url) {
            header("User-Agent", userAgents.random())
            header("Content-Language", "${resolvedHl}_$resolvedGl")
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        val responseText = response.bodyAsText()
        if (!response.status.isSuccess()) {
            when (response.status.value) {
                404 -> throw NoRecognitionMatchException("No matching song found")
                429 -> throw RecognitionUserException("Too many recognition requests. Please try again shortly.")
                in 500..599 -> throw RecognitionUserException("Recognition service is temporarily unavailable.")
                else -> throw IllegalStateException("Shazam request failed with HTTP ${response.status.value}")
            }
        }
        return parseResult(responseText)
            ?: throw NoRecognitionMatchException("No matching song found")
    }

    internal fun parseResult(responseText: String, nowMs: Long = System.currentTimeMillis()): RecognitionResult? {
        val root = json.parseToJsonElement(responseText).jsonObject
        val track = root["track"]?.jsonObject ?: return null
        val sections = track["sections"]?.jsonArray.orEmpty().map { it.jsonObject }
        val metadata = sections
            .firstOrNull { it["type"]?.jsonPrimitive?.contentOrNull == "SONG" }
            ?.get("metadata")
            ?.jsonArray
            .orEmpty()
            .mapNotNull { item ->
                val obj = item.jsonObject
                (obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null) to obj["text"]?.jsonPrimitive?.contentOrNull
            }.toMap()

        val youtubeVideoId = track["hub"]
            ?.jsonObject
            ?.get("options")
            ?.jsonArray
            .orEmpty()
            .firstOrNull {
                it.jsonObject["type"]?.jsonPrimitive?.contentOrNull?.contains("video", ignoreCase = true) == true
            }?.jsonObject
            ?.get("actions")
            ?.jsonArray
            ?.firstOrNull()
            ?.jsonObject
            ?.get("uri")
            ?.jsonPrimitive
            ?.contentOrNull
            ?.let(::extractYoutubeVideoId)

        val spotifyUrl = track["hub"]
            ?.jsonObject
            ?.get("providers")
            ?.jsonArray
            .orEmpty()
            .firstOrNull {
                it.jsonObject["caption"]?.jsonPrimitive?.contentOrNull?.contains("spotify", ignoreCase = true) == true
            }?.jsonObject
            ?.get("actions")
            ?.jsonArray
            ?.firstOrNull()
            ?.jsonObject
            ?.get("uri")
            ?.jsonPrimitive
            ?.contentOrNull

        val appleUrl = track["hub"]
            ?.jsonObject
            ?.get("options")
            ?.jsonArray
            .orEmpty()
            .firstOrNull {
                it.jsonObject["providername"]?.jsonPrimitive?.contentOrNull?.contains("apple", ignoreCase = true) == true
            }?.jsonObject
            ?.get("actions")
            ?.jsonArray
            ?.firstOrNull()
            ?.jsonObject
            ?.get("uri")
            ?.jsonPrimitive
            ?.contentOrNull

        val title = track["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (title.isBlank()) return null

        return RecognitionResult(
            trackId = track["key"]?.jsonPrimitive?.contentOrNull ?: root["tagid"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            title = title,
            artist = track["subtitle"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            album = metadata["Album"],
            coverArtUrl = track["images"]?.jsonObject?.get("coverart")?.jsonPrimitive?.contentOrNull,
            coverArtHqUrl = track["images"]?.jsonObject?.get("coverarthq")?.jsonPrimitive?.contentOrNull,
            genre = track["genres"]?.jsonObject?.get("primary")?.jsonPrimitive?.contentOrNull,
            releaseDate = metadata["Released"],
            label = metadata["Label"],
            shazamUrl = track["url"]?.jsonPrimitive?.contentOrNull,
            appleMusicUrl = appleUrl,
            spotifyUrl = spotifyUrl,
            isrc = track["isrc"]?.jsonPrimitive?.contentOrNull,
            youtubeVideoId = youtubeVideoId,
            recognizedAtMs = nowMs,
        )
    }

    internal fun extractYoutubeVideoId(uri: String): String? =
        youtubeIdRegex.find(uri)?.groupValues?.getOrNull(1)

    suspend fun resolvePlayableSong(
        result: RecognitionResult,
        repository: YtMusicRepository,
    ): Song? {
        result.toFallbackSong()?.let { direct ->
            return direct
        }
        val query = listOf(result.title, result.artist).filter { it.isNotBlank() }.joinToString(" ")
        if (query.isBlank()) return null

        val normTitle = result.title.normalizedKey()
        val normArtist = result.artist.normalizedKey()

        suspend fun searchFilter(filter: SearchFilter): Song? {
            val rows = repository.search(query, filter).getOrNull().orEmpty()
            val songs = rows.mapNotNull { row ->
                when (row) {
                    is SearchResult.TopTrack -> row.song
                    is SearchResult.Track -> row.song
                    else -> null
                }
            }
            return songs.firstOrNull { candidate ->
                val t = candidate.title.normalizedKey()
                val a = candidate.artist.normalizedKey()
                t == normTitle && (a.contains(normArtist) || normArtist.contains(a))
            } ?: songs.firstOrNull()
        }

        return searchFilter(SearchFilter.SONGS)
            ?: searchFilter(SearchFilter.VIDEOS)
            ?: searchFilter(SearchFilter.ALL)
    }

    private fun String.normalizedKey(): String = lowercase().filter { it.isLetterOrDigit() }
}

private class RecognitionResultCache {
    private val mutex = Mutex()
    private val entries = LinkedHashMap<String, Pair<Long, RecognitionResult>>()
    private val ttlMs = 5 * 60_000L

    suspend fun get(signature: String): RecognitionResult? = mutex.withLock {
        val now = System.currentTimeMillis()
        val entry = entries[signature] ?: return@withLock null
        if (now - entry.first >= ttlMs) {
            entries.remove(signature)
            null
        } else {
            entry.second
        }
    }

    suspend fun put(signature: String, result: RecognitionResult) = mutex.withLock {
        val now = System.currentTimeMillis()
        entries.entries.removeAll { now - it.value.first >= ttlMs }
        entries[signature] = now to result
        while (entries.size > MAX_ENTRIES) {
            entries.remove(entries.keys.first())
        }
    }

    private companion object {
        const val MAX_ENTRIES = 32
    }
}

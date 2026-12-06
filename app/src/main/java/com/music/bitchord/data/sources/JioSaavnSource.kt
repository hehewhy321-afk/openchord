package com.music.bitchord.data.sources

import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.jiosaavn.JioSaavnService
import com.music.bitchord.data.jiosaavn.prioritizeExplicit
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.builtin.JioSaavnClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "BitChord"

class JioSaavnSource(
    override val config: SourceConfig,
) : MusicSource, SourceRegistry.ConfigBacked {

    override val configId: String get() = config.id
    override val kind: SourceKind get() = SourceKind.JIOSAAVN
    override val displayName: String get() = config.label.ifBlank { SourceKind.JIOSAAVN.label }

    /** Always Ok since the API endpoints don't need authentication to search. */
    override suspend fun health(): SourceHealth = SourceHealth.Ok()

    /** [waitForAll] and [request] are moot: one endpoint, one catalogue, no tiers to ask at. */
    override suspend fun search(
        query: String,
        limit: Int,
        waitForAll: Boolean,
        request: StreamRequest?,
        target: TrackMatcher.Target?,
    ): List<Song> {
        TrackLog.d(TAG, "▶ JioSaavn searchSongs() query=\"$query\" limit=$limit")
        val results = prioritizeExplicit(JioSaavnService.searchSongs(query))
        TrackLog.d(TAG, "  ✓ JioSaavn returned ${results.size} tracks" + results.take(5)
            .joinToString(prefix = ": ", separator = "; ") { "'${it.title}' by '${
                it.moreInfo.artistMap.primaryArtists.joinToString(", ") { a -> a.name }
            }' ${it.moreInfo.duration}s id=${it.id} album='${it.moreInfo.album}' " +
                "explicit=${it.explicitContent}" }.takeIf { results.isNotEmpty() }.orEmpty())
        return results.take(limit).map { raw ->
            val primaryArtists = raw.moreInfo.artistMap.primaryArtists.joinToString(", ") { it.name }
            val artistName = primaryArtists.ifBlank { "Unknown Artist" }
            
            // Generate higher quality thumbnail link (e.g. 500x500)
            val thumbnail = raw.image
                .replace(Regex("150x150|50x50"), "500x500")
                .replace(Regex("^http://"), "https://")

            Song(
                videoId = SourceRegistry.trackKey(config.id, raw.id),
                title = raw.title,
                artist = artistName,
                // Keep the release identity JioSaavn already gave us. Its
                // catalogue contains different recordings under the same
                // title and artist (notably the two "Brown Rang" rows), so
                // dropping this left duration to choose between them.
                albumName = raw.moreInfo.album.ifBlank { null },
                thumbnailUrl = thumbnail,
                // JioSaavn provides duration in seconds, but Song expects durationText ("M:SS")
                // Alternatively, Song.durationMillis() will parse durationText. Let's just 
                // format it since BitChord uses string duration.
                durationText = raw.moreInfo.duration.toIntOrNull()?.let { seconds ->
                    val m = seconds / 60
                    val s = seconds % 60
                    String.format("%d:%02d", m, s)
                },
                sourceQuality = "HIGH",
                isExplicit = raw.isExplicit,
            )
        }
    }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? {
        TrackLog.d(TAG, "▶ JioSaavn getStreamUrl() trackId=$trackId request=$request pick=${config.pickedQuality}")
        val qualityPick = config.pickedQuality ?: JioSaavnClient.OPTION_320
        val sharedStream = withContext(Dispatchers.IO) {
            AndroidBuiltInClients.jioSaavn.streamForTrackId(trackId, qualityPick)
        }
        val url: String
        val kbps: Int?
        if (sharedStream != null && sharedStream.url.isNotBlank()) {
            url = sharedStream.url
            kbps = sharedStream.kbps
        } else {
            val legacy = JioSaavnService.getStreamUrl(trackId)
            if (legacy == null || legacy.url.isBlank()) {
                TrackLog.w(TAG, "  ✗ JioSaavn had no stream URL for $trackId")
                return null
            }
            url = legacy.url
            kbps = legacy.kbps
        }
        // Only reject 96 kbps automatically when the user didn't explicitly choose 96 kbps.
        if (qualityPick != JioSaavnClient.OPTION_96 && kbps != null && kbps <= MIN_USABLE_KBPS) {
            TrackLog.w(
                TAG,
                "  ✗ JioSaavn only offered ${kbps}kbps for $trackId; not worth playing",
            )
            return null
        }
        TrackLog.d(TAG, "  ✓ JioSaavn ${kbps ?: "?"}kbps ${url.take(96)}")
        return SourceStream(
            url = url,
            format = StreamFormat(codec = "mp4", kbps = kbps),
        )
    }

    private companion object {
        /**
         * The lowest rendition worth taking over YouTube.
         *
         * JioSaavn files a track at 48, 96, 160 or 320. The first two are below
         * what YouTube already serves, so taking one is a downgrade dressed as
         * an upgrade.
         */
        const val MIN_USABLE_KBPS = 96
    }
}

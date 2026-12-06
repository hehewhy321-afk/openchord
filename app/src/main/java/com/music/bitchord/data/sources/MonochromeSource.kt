package com.music.bitchord.data.sources

import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.builtin.ModuleAccountState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "BitChord"

/**
 * Android [MusicSource] backed by shared [com.music.bitchord.data.sources.builtin.MonochromeClient].
 */
class MonochromeSource(
    override val config: SourceConfig,
) : MusicSource, SourceRegistry.ConfigBacked {

    override val configId: String get() = config.id
    override val kind: SourceKind get() = SourceKind.MONOCHROME
    override val displayName: String get() = config.label.ifBlank { SourceKind.MONOCHROME.label }

    override suspend fun health(): SourceHealth = withContext(Dispatchers.IO) {
        when (val state = AndroidBuiltInClients.monochrome.verifyAccount()) {
            is ModuleAccountState.SignedIn -> SourceHealth.Ok(state.label)
            is ModuleAccountState.Expired -> SourceHealth.Unreachable(state.reason)
            ModuleAccountState.SignedOut -> SourceHealth.Unreachable("Monochrome server unreachable")
        }
    }

    override suspend fun search(
        query: String,
        limit: Int,
        waitForAll: Boolean,
        request: StreamRequest?,
        target: TrackMatcher.Target?,
    ): List<Song> = withContext(Dispatchers.IO) {
        TrackLog.d(TAG, "▶ Monochrome search query=\"$query\" limit=$limit")
        val tracks = AndroidBuiltInClients.monochrome.searchTracks(query, limit)
        tracks.map { track ->
            track.toSong(
                videoId = SourceRegistry.trackKey(config.id, track.id),
                sourceQuality = "LOSSLESS",
                sourceHiRes = true,
            )
        }
    }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? = withContext(Dispatchers.IO) {
        TrackLog.d(TAG, "▶ Monochrome stream trackId=$trackId request=$request")
        val resolved = AndroidBuiltInClients.monochrome.streamForTrackId(trackId) ?: return@withContext null
        SourceStream(
            url = resolved.url,
            format = resolved.format,
            headers = resolved.headers,
            sourceConfigId = config.id,
            delivery = resolved.delivery,
        )
    }
}

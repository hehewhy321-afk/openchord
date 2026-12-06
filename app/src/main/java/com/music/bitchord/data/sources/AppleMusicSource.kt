package com.music.bitchord.data.sources

import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.builtin.AppleMusicClient
import com.music.bitchord.data.sources.builtin.ModuleAccountState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG = "BitChord"

/**
 * Android [MusicSource] backed by shared [AppleMusicClient] (AAC 256 / HE-AAC 64 HLS + Widevine DRM).
 */
class AppleMusicSource(
    override val config: SourceConfig,
) : MusicSource, SourceRegistry.ConfigBacked {

    override val configId: String get() = config.id
    override val kind: SourceKind get() = SourceKind.APPLE_MUSIC
    override val displayName: String get() = config.label.ifBlank { SourceKind.APPLE_MUSIC.label }

    override suspend fun health(): SourceHealth = withContext(Dispatchers.IO) {
        when (val state = AndroidBuiltInClients.appleMusic.verifyAccount()) {
            is ModuleAccountState.SignedIn -> SourceHealth.Ok(state.label)
            is ModuleAccountState.Expired -> SourceHealth.Rejected(state.reason)
            ModuleAccountState.SignedOut -> SourceHealth.Rejected("Sign in to Apple Music to enable playback")
        }
    }

    override suspend fun search(
        query: String,
        limit: Int,
        waitForAll: Boolean,
        request: StreamRequest?,
        target: TrackMatcher.Target?,
    ): List<Song> = withContext(Dispatchers.IO) {
        val client = AndroidBuiltInClients.appleMusic
        if (client.accountState() !is ModuleAccountState.SignedIn) return@withContext emptyList()
        val region = config.pickedRegion
            ?.takeIf { it.isNotBlank() && it != AppleMusicClient.REGION_AUTO }
            ?: client.storefront
            ?: "us"
        TrackLog.d(TAG, "▶ AppleMusic search query=\"$query\" region=$region limit=$limit")
        val tracks = client.searchTracks(query = query, regionPick = region, limit = limit)
        tracks.map { track ->
            track.toSong(
                videoId = SourceRegistry.trackKey(config.id, track.id),
                sourceQuality = if (config.pickedQuality == AppleMusicClient.OPTION_HE_64) "MEDIUM" else "HIGH",
            )
        }
    }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? = withContext(Dispatchers.IO) {
        val client = AndroidBuiltInClients.appleMusic
        if (client.accountState() !is ModuleAccountState.SignedIn) return@withContext null
        val quality = config.pickedQuality ?: AppleMusicClient.OPTION_AAC_256
        TrackLog.d(TAG, "▶ AppleMusic stream trackId=$trackId quality=$quality")
        val resolved = client.streamForTrackId(trackId, quality) ?: return@withContext null
        SourceStream(
            url = resolved.url,
            format = resolved.format,
            headers = resolved.headers,
            sourceConfigId = config.id,
            delivery = resolved.delivery,
            widevine = resolved.widevine,
        )
    }
}

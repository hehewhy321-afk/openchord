package com.music.openchord.desktop.platform

import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.sources.builtin.BuiltInTrackQuery
import com.music.bitchord.data.sources.builtin.KtorModuleHttpClient
import com.music.bitchord.data.sources.builtin.ModuleHttpClient
import com.music.bitchord.data.sources.builtin.ModuleKeyValueStore
import com.music.bitchord.data.sources.builtin.SharedResolvedTrack
import com.music.bitchord.data.sources.builtin.SharedSourceManager

/**
 * [ModuleKeyValueStore] backed by [DesktopSettingsStore]'s persisted JSON prefs.
 */
class DesktopSettingsModuleStore(
    private val prefix: String,
    private val settings: DesktopSettingsStore,
) : ModuleKeyValueStore {
    override fun get(key: String): String? = settings.getRawString("$prefix.$key")

    override fun set(key: String, value: String?) {
        settings.setRawString("$prefix.$key", value)
    }
}

/**
 * Desktop runtime host for [SharedSourceManager], bridging built-in sources
 * (Monochrome, Apple Music, JioSaavn) and sandboxed QuickJS JVM modules into
 * [DesktopStreamHooks], [com.music.openchord.desktop.DesktopViewModel], and
 * [com.music.openchord.desktop.ui.DesktopSettingsScreen].
 */
object DesktopSourceRuntime {

    private const val TAG = "DesktopSources"

    @Volatile
    private var attachedSettings: DesktopSettingsStore? = null

    @Volatile
    var manager: SharedSourceManager = SharedSourceManager()
        private set

    fun attach(
        settings: DesktopSettingsStore,
        http: ModuleHttpClient = KtorModuleHttpClient,
        deferLoad: Boolean = false,
    ): SharedSourceManager {
        if (attachedSettings === settings && http === KtorModuleHttpClient) {
            if (!deferLoad) {
                hydrate(settings)
            }
            return manager
        }
        val created = createManager(settings, http, deferLoad = deferLoad)
        attachedSettings = settings
        manager = created
        return created
    }

    fun hydrate(settings: DesktopSettingsStore) {
        manager.loadFromJson(settings.getRawString(DesktopSettingsStore.KEY_SOURCE_MODULES))
    }

    fun createManager(
        settings: DesktopSettingsStore,
        http: ModuleHttpClient = KtorModuleHttpClient,
        deferLoad: Boolean = false,
    ): SharedSourceManager {
        lateinit var mgr: SharedSourceManager
        mgr = SharedSourceManager(
            monochromeStore = DesktopSettingsModuleStore("mod_monochrome", settings),
            appleMusicStore = DesktopSettingsModuleStore("mod_applemusic", settings),
            jioSaavnStore = DesktopSettingsModuleStore("mod_jiosaavn", settings),
            http = http,
            onPersist = {
                settings.setRawString(DesktopSettingsStore.KEY_SOURCE_MODULES, mgr.exportToJson())
            },
        )
        if (!deferLoad) {
            mgr.loadFromJson(settings.getRawString(DesktopSettingsStore.KEY_SOURCE_MODULES))
        }
        return mgr
    }

    fun queryFromSong(song: Song): BuiltInTrackQuery = BuiltInTrackQuery.fromSong(song)

    /**
     * Resolves a higher-priority source (Monochrome, JioSaavn, JS module) before
     * falling back to YouTube. Widevine DRM HLS (Apple Music) is skipped for mpv
     * playback on desktop while remaining configurable and testable in Settings.
     */
    suspend fun resolveForSong(
        song: Song,
        maxKbps: Int = StreamResolver.maxKbps(),
        sourceManager: SharedSourceManager = manager,
        allowDrmHls: Boolean = false,
    ): SharedResolvedTrack? {
        val query = queryFromSong(song)
        return runCatching {
            sourceManager.resolveForPlayback(
                query = query,
                maxKbps = maxKbps,
                allowDrmHls = allowDrmHls,
            )
        }.onFailure { err ->
            TrackLog.w(TAG, "Source resolution error for '${song.title}': ${err.message}")
        }.getOrNull()
    }
}

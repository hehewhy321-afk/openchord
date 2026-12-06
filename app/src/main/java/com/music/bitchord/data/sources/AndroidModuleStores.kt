package com.music.bitchord.data.sources

import android.content.SharedPreferences
import com.music.bitchord.data.sources.builtin.AppleMusicClient
import com.music.bitchord.data.sources.builtin.InMemoryModuleStore
import com.music.bitchord.data.sources.builtin.JioSaavnClient
import com.music.bitchord.data.sources.builtin.ModuleKeyValueStore
import com.music.bitchord.data.sources.builtin.MonochromeClient

/**
 * SharedPreferences-backed key-value storage for built-in source modules on Android,
 * falling back to an in-memory map in JVM unit tests before [SourceRegistry.init] runs.
 */
class PrefsModuleKeyValueStore(
    private val prefix: String,
    private val prefsProvider: () -> SharedPreferences?,
) : ModuleKeyValueStore {
    private val fallback = InMemoryModuleStore()

    override fun get(key: String): String? {
        val prefs = prefsProvider() ?: return fallback.get(key)
        return prefs.getString("$prefix.$key", null)
    }

    override fun set(key: String, value: String?) {
        val prefs = prefsProvider()
        if (prefs == null) {
            fallback.set(key, value)
            return
        }
        prefs.edit().apply {
            if (value == null) remove("$prefix.$key") else putString("$prefix.$key", value)
        }.apply()
    }
}

/**
 * Singleton built-in Ktor-backed source clients shared between Android's [MusicSource]
 * implementations and the Modules UI (server editor, Apple Music WebView sign-in,
 * quality/region options, and live Health Check runner).
 */
object AndroidBuiltInClients {
    @Volatile
    private var prefs: SharedPreferences? = null

    private val monochromeStore = PrefsModuleKeyValueStore("mod_monochrome") { prefs }
    private val appleMusicStore = PrefsModuleKeyValueStore("mod_applemusic") { prefs }
    private val jioSaavnStore = PrefsModuleKeyValueStore("mod_jiosaavn") { prefs }

    val monochrome: MonochromeClient = MonochromeClient(storage = monochromeStore)
    val appleMusic: AppleMusicClient = AppleMusicClient(storage = appleMusicStore)
    val jioSaavn: JioSaavnClient = JioSaavnClient(storage = jioSaavnStore)

    fun attachPrefs(sharedPreferences: SharedPreferences) {
        prefs = sharedPreferences
        monochrome.reloadServers()
    }
}

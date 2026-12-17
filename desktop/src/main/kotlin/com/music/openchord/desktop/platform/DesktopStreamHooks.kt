package com.music.openchord.desktop.platform

import com.music.bitchord.data.MonotonicClock
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.YouTubeAddressFamily
import com.music.bitchord.data.innertube.InnerTubeXResolver
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.innertube.potoken.PoTokenGenerator
import com.music.openchord.desktop.DesktopAppInfo
import com.music.openchord.desktop.auth.DesktopPoTokenMinter
import com.music.openchord.desktop.auth.JavaFxRuntime
import java.net.Inet4Address
import java.net.NetworkInterface
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * JSON-backed [InnerTubeXResolver.ConfigStore] persisting remote player config metadata across runs.
 */
class FileBackedInnerTubeConfigStore(private val file: Path) : InnerTubeXResolver.ConfigStore {

    @Serializable
    private data class Snapshot(
        val strings: Map<String, String> = emptyMap(),
        val longs: Map<String, Long> = emptyMap(),
    )

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }
    private val strings = LinkedHashMap<String, String>()
    private val longs = LinkedHashMap<String, Long>()

    init {
        load()
    }

    override fun getString(key: String): String? = synchronized(lock) { strings[key] }

    override fun getLong(key: String): Long? = synchronized(lock) { longs[key] }

    override fun putString(key: String, value: String) {
        synchronized(lock) {
            strings[key] = value
            persistLocked()
        }
    }

    override fun putLong(key: String, value: Long) {
        synchronized(lock) {
            longs[key] = value
            persistLocked()
        }
    }

    private fun load() {
        synchronized(lock) {
            strings.clear()
            longs.clear()
            if (!Files.isRegularFile(file)) return
            val text = runCatching { Files.readString(file) }.getOrNull().orEmpty()
            if (text.isBlank()) return
            val decoded = runCatching { json.decodeFromString(Snapshot.serializer(), text) }.getOrNull() ?: return
            strings.putAll(decoded.strings)
            longs.putAll(decoded.longs)
        }
    }

    private fun persistLocked() {
        val payload = json.encodeToString(
            Snapshot.serializer(),
            Snapshot(strings = strings.toMap(), longs = longs.toMap()),
        )
        writeTextAtomically(file, payload)
    }
}

/**
 * Lightweight cached network identity for [YouTubeAddressFamily.networkKey] on desktop.
 * Distinguishes active interfaces/subnets without enumerating NICs on every DNS lookup.
 */
internal object DesktopNetworkKey {
    private const val CACHE_TTL_MS = 15_000L

    @Volatile
    private var cachedKey: String = YouTubeAddressFamily.UNKNOWN_NETWORK

    @Volatile
    private var cachedAtMs: Long = Long.MIN_VALUE

    fun current(): String {
        val now = MonotonicClock.nowMs()
        val existing = cachedKey
        if (cachedAtMs != Long.MIN_VALUE && now - cachedAtMs < CACHE_TTL_MS) {
            return existing
        }
        val computed = computeKey()
        cachedKey = computed
        cachedAtMs = now
        return computed
    }

    internal fun resetForTest() {
        cachedKey = YouTubeAddressFamily.UNKNOWN_NETWORK
        cachedAtMs = Long.MIN_VALUE
    }

    private fun computeKey(): String {
        val signature = runCatching {
            val entries = NetworkInterface.getNetworkInterfaces()
                ?.asSequence()
                ?.filter { nic -> nic.isUp && !nic.isLoopback && !nic.isVirtual }
                ?.mapNotNull { nic ->
                    val addrs = nic.interfaceAddresses
                        .mapNotNull { ia ->
                            val addr = ia.address
                            if (addr.isLoopbackAddress || addr.isLinkLocalAddress) return@mapNotNull null
                            val family = if (addr is Inet4Address) "4" else "6"
                            "$family/${ia.networkPrefixLength}"
                        }
                        .distinct()
                        .sorted()
                    if (addrs.isEmpty()) null else "${nic.name}:${addrs.joinToString(",")}"
                }
                ?.sorted()
                ?.toList()
                .orEmpty()
            if (entries.isEmpty()) return@runCatching null
            entries.joinToString("|")
        }.getOrNull() ?: return YouTubeAddressFamily.UNKNOWN_NETWORK

        return runCatching {
            MessageDigest.getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it) }
                .take(16)
        }.getOrDefault(YouTubeAddressFamily.UNKNOWN_NETWORK)
    }
}

/**
 * Installs desktop platform hooks required by `:shared` stream resolution, logging, and InnerTubeX.
 */
object DesktopStreamHooks {
    private val originNanos = System.nanoTime()

    /**
     * Wires [MonotonicClock], [TrackLog], [YouTubeAddressFamily], [StreamResolver], [Innertube],
     * and initializes [InnerTubeXResolver] with a JavaFX WebView [PoTokenGenerator].
     */
    fun install(
        dirs: DesktopPaths.Directories,
        settings: DesktopSettingsStore,
        debugLogging: Boolean = false,
    ) {
        dirs.ensureCreated()
        MonotonicClock.nowMs = { (System.nanoTime() - originNanos) / 1_000_000L }

        val ipv4File = dirs.dataDir.resolve("youtube_ipv4_networks.txt")
        YouTubeAddressFamily.install(
            object : YouTubeAddressFamily.Store {
                override fun read(): String? =
                    if (Files.isRegularFile(ipv4File)) runCatching { Files.readString(ipv4File) }.getOrNull()
                    else null

                override fun write(value: String) {
                    writeTextAtomically(ipv4File, value)
                }
            },
        )
        YouTubeAddressFamily.networkKey = DesktopNetworkKey::current

        TrackLog.echo = if (debugLogging) {
            { level, tag, message, error ->
                System.err.println("[$level/$tag] $message")
                error?.printStackTrace(System.err)
            }
        } else {
            null
        }
        DesktopSourceRuntime.attach(settings)
        TrackLog.sourcesLine = { "${DesktopSourceRuntime.manager.activeSourcesLine()} (desktop)" }
        TrackLog.headerLines = {
            listOf(
                "build: ${DesktopAppInfo.APP_NAME} ${DesktopAppInfo.versionName()}",
                "os: ${System.getProperty("os.name").orEmpty()} ${System.getProperty("os.version").orEmpty()} (${System.getProperty("os.arch").orEmpty()})",
                "jvm: ${System.getProperty("java.version").orEmpty()}",
            )
        }

        StreamResolver.maxKbps = { settings.effectiveAudioQuality.maxKbps }
        StreamResolver.premiumAudio = { settings.youtubePremiumAudio.value }
        Innertube.appLanguage = { settings.appLanguage.value.takeIf { it.isNotBlank() } }
        InnerTubeXResolver.debugLogging = debugLogging

        val configStore = FileBackedInnerTubeConfigStore(dirs.dataDir.resolve("innertubex_config.json"))
        val poTokenGenerator = PoTokenGenerator(
            createMinter = { DesktopPoTokenMinter.create() },
            available = { JavaFxRuntime.isSupported() },
        )
        InnerTubeXResolver.init(
            filesDir = dirs.dataDir.toFile(),
            store = configStore,
            poTokenProvider = poTokenGenerator.asTokenProvider(),
        )
    }
}

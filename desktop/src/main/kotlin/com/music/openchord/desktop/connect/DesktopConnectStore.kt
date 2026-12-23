package com.music.openchord.desktop.connect

import com.music.bitchord.connect.ConnectCrypto
import com.music.bitchord.connect.ConnectProtocol
import com.music.bitchord.connect.PairedDevice
import java.net.InetAddress
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class DesktopConnectStateFile(
    val deviceId: String = "",
    val name: String = "",
    val paired: List<PairedDevice> = emptyList(),
)

/**
 * Persists this PC's OpenChord Connect identity and paired phones in JSON under
 * `DesktopAppDirs.dataDir/connect_paired.json`.
 */
class DesktopConnectStore(private val file: Path) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    @Volatile
    private var state: DesktopConnectStateFile = loadInitial()

    val deviceId: String get() = state.deviceId
    val name: String get() = state.name

    @Synchronized
    private fun loadInitial(): DesktopConnectStateFile {
        val loaded = runCatching {
            if (Files.exists(file)) {
                json.decodeFromString(DesktopConnectStateFile.serializer(), Files.readString(file))
            } else {
                null
            }
        }.getOrNull()
        val id = loaded?.deviceId?.takeIf { it.isNotBlank() } ?: ConnectCrypto.randomId()
        val nm = loaded?.name?.takeIf { it.isNotBlank() } ?: defaultPcName()
        val next = DesktopConnectStateFile(
            deviceId = id,
            name = nm,
            paired = loaded?.paired.orEmpty(),
        )
        if (loaded == null || loaded.deviceId.isBlank() || loaded.name.isBlank()) {
            persist(next)
        }
        return next
    }

    @Synchronized
    fun renamePc(newName: String?): String {
        val cleaned = newName?.trim()?.take(60)?.takeIf { it.isNotEmpty() } ?: defaultPcName()
        state = state.copy(name = cleaned)
        persist(state)
        return cleaned
    }

    @Synchronized
    fun paired(): List<PairedDevice> = state.paired

    @Synchronized
    fun find(id: String): PairedDevice? = state.paired.firstOrNull { it.id == id }

    @Synchronized
    fun keyOf(id: String): ByteArray? = find(id)?.let {
        runCatching { Base64.getDecoder().decode(it.key) }.getOrNull()
    }

    @Synchronized
    fun remember(device: PairedDevice) {
        val updated = state.paired.filterNot { it.id == device.id } + device
        state = state.copy(paired = updated)
        persist(state)
    }

    @Synchronized
    fun updateEndpoint(id: String, host: String, port: Int) {
        val existing = find(id) ?: return
        if (existing.lastHost == host && existing.lastPort == port) return
        val updated = state.paired.map {
            if (it.id == id) it.copy(lastHost = host, lastPort = port) else it
        }
        state = state.copy(paired = updated)
        persist(state)
    }

    @Synchronized
    fun renamePeer(id: String, newName: String) {
        val cleaned = newName.trim().take(60)
        if (cleaned.isEmpty()) return
        val updated = state.paired.map { if (it.id == id) it.copy(name = cleaned) else it }
        state = state.copy(paired = updated)
        persist(state)
    }

    @Synchronized
    fun forget(id: String) {
        state = state.copy(paired = state.paired.filterNot { it.id == id })
        persist(state)
    }

    @Synchronized
    private fun persist(next: DesktopConnectStateFile) {
        runCatching {
            file.parent?.let { Files.createDirectories(it) }
            Files.writeString(file, json.encodeToString(DesktopConnectStateFile.serializer(), next))
        }
    }

    companion object {
        fun defaultPcName(): String = runCatching {
            InetAddress.getLocalHost().hostName?.trim()?.takeIf { it.isNotBlank() }
        }.getOrNull() ?: "OpenChord PC"

        fun desktopPlatform(): String {
            val os = System.getProperty("os.name").orEmpty().lowercase()
            return when {
                os.contains("win") -> "windows"
                os.contains("mac") || os.contains("darwin") -> "macos"
                else -> "linux"
            }
        }
    }
}

package com.music.openchord.desktop.connect

import com.music.bitchord.connect.ConnectProtocol
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap
import javax.jmdns.JmDNS
import javax.jmdns.ServiceEvent
import javax.jmdns.ServiceInfo
import javax.jmdns.ServiceListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DiscoveredPhone(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val serviceType: String,
)

/**
 * Pure-Java mDNS/DNS-SD discovery across every active non-loopback IPv4
 * interface. Each interface is initialized in isolation so one failing virtual
 * or disconnected adapter never terminates discovery for the others.
 */
class DesktopConnectDiscovery(
    private val scope: CoroutineScope,
) {
    private val _discovered = MutableStateFlow<List<DiscoveredPhone>>(emptyList())
    val discovered: StateFlow<List<DiscoveredPhone>> = _discovered.asStateFlow()

    private val instances = ConcurrentHashMap<String, JmDNS>()
    private val foundByKey = ConcurrentHashMap<String, DiscoveredPhone>()
    private var scanJob: Job? = null

    private val serviceTypes = listOf(
        "${ConnectProtocol.SERVICE_TYPE}.local.",
        "${ConnectProtocol.LEGACY_SERVICE_TYPE}.local.",
    )

    fun start() {
        if (scanJob?.isActive == true) return
        scanJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                refreshInterfaces()
                delay(RESCAN_INTERVAL_MS)
            }
        }
    }

    fun stop() {
        scanJob?.cancel()
        scanJob = null
        instances.values.forEach { jmdns -> runCatching { jmdns.close() } }
        instances.clear()
        foundByKey.clear()
        _discovered.value = emptyList()
    }

    private fun refreshInterfaces() {
        val addresses = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { iface ->
                    runCatching { iface.isUp && !iface.isLoopback && iface.supportsMulticast() }.getOrDefault(false)
                }
                .flatMap { iface ->
                    runCatching { iface.inetAddresses.toList() }.getOrDefault(emptyList())
                        .filterIsInstance<Inet4Address>()
                        .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                }
        }.getOrDefault(emptyList())

        val activeKeys = addresses.map { it.hostAddress }.toSet()
        instances.keys.filter { it !in activeKeys }.forEach { stale ->
            instances.remove(stale)?.let { runCatching { it.close() } }
        }

        for (addr in addresses) {
            val host = addr.hostAddress
            if (instances.containsKey(host)) continue
            runCatching {
                val jmdns = JmDNS.create(addr, "OpenChord-${host.replace('.', '-')}")
                instances[host] = jmdns
                val listener = object : ServiceListener {
                    override fun serviceAdded(event: ServiceEvent) {
                        runCatching { jmdns.requestServiceInfo(event.type, event.name, true) }
                    }

                    override fun serviceRemoved(event: ServiceEvent) {
                        val key = "${event.type}|${event.name}"
                        if (foundByKey.remove(key) != null) publish()
                    }

                    override fun serviceResolved(event: ServiceEvent) {
                        recordResolved(event.type, event.name, event.info)
                    }
                }
                serviceTypes.forEach { type ->
                    runCatching { jmdns.addServiceListener(type, listener) }
                }
            }
        }
    }

    private fun recordResolved(type: String, serviceName: String, info: ServiceInfo) {
        val host = info.inet4Addresses.firstOrNull()?.hostAddress ?: return
        val port = info.port.takeIf { it > 0 } ?: ConnectProtocol.DEFAULT_PORT
        val id = info.getPropertyString("id")?.takeIf { it.isNotBlank() } ?: "$host:$port"
        val display = serviceName.substringBefore('.').ifBlank { host }
        val key = "$type|$serviceName"
        foundByKey[key] = DiscoveredPhone(
            id = id,
            name = display,
            host = host,
            port = port,
            serviceType = type,
        )
        publish()
    }

    private fun publish() {
        val deduped = foundByKey.values
            .distinctBy { it.id }
            .sortedBy { it.name.lowercase() }
        _discovered.value = deduped
    }

    private companion object {
        const val RESCAN_INTERVAL_MS = 15_000L
    }
}

package com.music.openchord.desktop.media

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.music.bitchord.data.Http
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.Song
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.util.Base64
import java.util.EnumSet
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Element

private val REMOTE_AUDIO_EXTENSIONS = setOf(
    "mp3", "m4a", "flac", "ogg", "opus", "aac", "wav", "wma", "aif", "aiff", "webm", "wv", "alac",
)

private val REMOTE_IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

private val PREFERRED_COVER_STEMS = listOf("cover", "folder", "front", "albumart", "album", "artwork")

internal fun isRemoteAudioFile(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase(Locale.ROOT) in REMOTE_AUDIO_EXTENSIONS

internal fun isRemoteImageFile(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase(Locale.ROOT) in REMOTE_IMAGE_EXTENSIONS

internal fun splitRemoteArtistTitle(base: String): Pair<String?, String?> =
    if (" - " in base) {
        val parts = base.split(" - ", limit = 2)
        parts[0].trim().takeIf { it.isNotBlank() } to parts[1].trim().takeIf { it.isNotBlank() }
    } else {
        null to base.trim().takeIf { it.isNotBlank() }
    }

internal fun pickPreferredCoverUrl(siblingUrls: List<String>): String? {
    if (siblingUrls.isEmpty()) return null
    return siblingUrls.sortedWith(
        compareBy(
            { url ->
                val stem = runCatching {
                    URLDecoder.decode(url.trimEnd('/').substringAfterLast('/'), "UTF-8")
                }.getOrDefault(url.trimEnd('/').substringAfterLast('/'))
                    .substringBeforeLast('.')
                    .lowercase(Locale.ROOT)
                PREFERRED_COVER_STEMS.indexOfFirst { stem.startsWith(it) }.takeIf { it >= 0 } ?: Int.MAX_VALUE
            },
            { it.lowercase(Locale.ROOT) },
        ),
    ).first()
}

internal fun mimeTypeForFileName(fileName: String): String =
    when (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "mp3" -> "audio/mpeg"
        "flac" -> "audio/flac"
        "m4a", "alac" -> "audio/mp4"
        "aac" -> "audio/aac"
        "ogg", "opus" -> "audio/ogg"
        "wav" -> "audio/wav"
        "webm" -> "audio/webm"
        "wma" -> "audio/x-ms-wma"
        "aif", "aiff" -> "audio/aiff"
        else -> "application/octet-stream"
    }

/**
 * Desktop WebDAV client supporting Depth-1 PROPFIND directory traversal,
 * hardened multistatus XML parsing, and HTTP Basic authentication.
 */
object DesktopWebDavClient {

    const val BROWSE_ID = "local:webdav"

    data class WebDavEntry(
        val url: String,
        val displayName: String,
        val isCollection: Boolean,
        val contentType: String? = null,
    )

    private val PROPFIND_BODY = """<?xml version="1.0" encoding="utf-8"?>
<d:propfind xmlns:d="DAV:">
  <d:prop>
    <d:displayname/>
    <d:resourcetype/>
    <d:getcontenttype/>
  </d:prop>
</d:propfind>
""".trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType())

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun isConfigured(url: String): Boolean {
        val normalized = normalizeUrl(url)
        if (!normalized.startsWith("http://", ignoreCase = true) &&
            !normalized.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        return runCatching { URI(normalized).host?.takeIf { it.isNotBlank() } }.getOrNull() != null
    }

    fun basicAuthHeader(username: String, password: String): String {
        if (username.isBlank() && password.isBlank()) return ""
        val credentials = "$username:$password"
        val encoded = Base64.getEncoder().encodeToString(credentials.toByteArray(StandardCharsets.UTF_8))
        return "Basic $encoded"
    }

    suspend fun testConnection(
        url: String,
        username: String = "",
        password: String = "",
        client: OkHttpClient = Http.transportClient,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val target = normalizeUrl(url)
            require(isConfigured(target)) { "Enter a valid http(s) WebDAV URL" }
            val request = propfindRequest(target, depth = "0", username = username, password = password)
            client.newCall(request).execute().use { response ->
                if (response.code !in 200..299 && response.code != 207) {
                    throw IOException("WebDAV server answered HTTP ${response.code}")
                }
            }
        }
    }

    suspend fun listAudioTracks(
        url: String,
        username: String = "",
        password: String = "",
        maxFiles: Int = 10_000,
        client: OkHttpClient = Http.transportClient,
    ): Result<List<Song>> = withContext(Dispatchers.IO) {
        runCatching {
            val root = normalizeUrl(url)
            require(isConfigured(root)) { "WebDAV is not configured" }
            val foundAudio = LinkedHashMap<String, WebDavEntry>()
            val foundImages = LinkedHashMap<String, WebDavEntry>()
            val dirs = ArrayDeque<String>()
            dirs.add(root)
            val visited = HashSet<String>()

            while (dirs.isNotEmpty() && foundAudio.size < maxFiles) {
                val dir = dirs.removeFirst()
                if (!visited.add(dir.lowercase(Locale.ROOT))) continue
                val entries = propfind(dir, username, password, client)
                for (entry in entries) {
                    if (entry.isCollection) {
                        if (!visited.contains(entry.url.lowercase(Locale.ROOT))) {
                            dirs.add(entry.url)
                        }
                    } else {
                        val name = entry.displayName.ifBlank { entry.url }
                        when {
                            isRemoteAudioFile(name) -> foundAudio.putIfAbsent(entry.url, entry)
                            isRemoteImageFile(name) -> foundImages.putIfAbsent(entry.url, entry)
                        }
                    }
                }
            }

            val artByDir = foundImages.values.groupBy { dirKey(it.url) }
            foundAudio.values.map { entry ->
                val album = parentFolderName(entry.url)
                val decodedFileName = decodedName(entry.url)
                val baseName = entry.displayName
                    .ifBlank { decodedFileName }
                    .substringBeforeLast('.')
                    .ifBlank { decodedFileName }
                val (artist, title) = splitRemoteArtistTitle(baseName)
                val cover = pickPreferredCoverUrl(artByDir[dirKey(entry.url)].orEmpty().map { it.url })
                Song(
                    videoId = "webdav:${entry.url}",
                    title = title ?: baseName,
                    artist = artist ?: "Unknown Artist",
                    thumbnailUrl = cover,
                    albumName = album,
                    localUri = entry.url,
                    playbackSource = "WebDAV",
                    playbackSourceType = PlaybackSourceType.BROWSE,
                    playbackSourceId = BROWSE_ID,
                )
            }
        }
    }

    fun parseMultistatus(xml: String, dirUrl: String): List<WebDavEntry> {
        if (xml.isBlank()) return emptyList()
        val doc = runCatching {
            hardenedXmlFactory().newDocumentBuilder().parse(xml.byteInputStream(StandardCharsets.UTF_8))
        }.getOrNull() ?: return emptyList()
        val responses = doc.getElementsByTagNameNS("*", "response")
        val out = ArrayList<WebDavEntry>(responses.length)
        for (i in 0 until responses.length) {
            val node = responses.item(i) as? Element ?: continue
            val href = node.getElementsByTagNameNS("*", "href").item(0)?.textContent?.trim().orEmpty()
            if (href.isEmpty()) continue
            val resolvedUrl = resolveHref(dirUrl, href)
            if (isSameUrl(resolvedUrl, dirUrl)) continue
            val displayName = node.getElementsByTagNameNS("*", "displayname")
                .item(0)?.textContent?.trim().orEmpty()
                .ifBlank { decodedName(resolvedUrl) }
            val resourceType = node.getElementsByTagNameNS("*", "resourcetype").item(0) as? Element
            val isCollection = resourceType
                ?.getElementsByTagNameNS("*", "collection")?.length?.let { it > 0 } == true
            val contentType = node.getElementsByTagNameNS("*", "getcontenttype")
                .item(0)?.textContent?.trim()?.takeIf { it.isNotBlank() }
            out += WebDavEntry(
                url = resolvedUrl,
                displayName = displayName,
                isCollection = isCollection,
                contentType = contentType,
            )
        }
        return out
    }

    private fun propfind(
        dirUrl: String,
        username: String,
        password: String,
        client: OkHttpClient,
    ): List<WebDavEntry> {
        val request = propfindRequest(dirUrl, depth = "1", username = username, password = password)
        client.newCall(request).execute().use { response ->
            if (response.code != 207 && response.code !in 200..299) {
                throw IOException("WebDAV PROPFIND failed with HTTP ${response.code}")
            }
            val body = response.body.string()
            if (body.isBlank()) return emptyList()
            return parseMultistatus(body, dirUrl)
        }
    }

    private fun propfindRequest(
        url: String,
        depth: String,
        username: String,
        password: String,
    ): Request {
        val builder = Request.Builder()
            .url(url)
            .header("Depth", depth)
            .method("PROPFIND", PROPFIND_BODY)
        val auth = basicAuthHeader(username, password)
        if (auth.isNotBlank()) {
            builder.header("Authorization", auth)
        }
        return builder.build()
    }

    private fun hardenedXmlFactory(): DocumentBuilderFactory =
        DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isXIncludeAware = false
            isExpandEntityReferences = false
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            runCatching { setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) }
        }

    private fun resolveHref(baseUrl: String, href: String): String {
        val trimmed = href.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        val base = normalizeUrl(baseUrl)
        val schemeEnd = base.indexOf("://")
        if (schemeEnd < 0) return trimmed
        val pathStart = base.indexOf('/', schemeEnd + 3)
        val schemeHost = if (pathStart < 0) base else base.substring(0, pathStart)
        return if (trimmed.startsWith("/")) "$schemeHost$trimmed" else "$base/$trimmed"
    }

    private fun isSameUrl(a: String, b: String): Boolean =
        a.trim().trimEnd('/').equals(b.trim().trimEnd('/'), ignoreCase = true)

    private fun decodedName(url: String): String = runCatching {
        URLDecoder.decode(url.trimEnd('/').substringAfterLast('/'), "UTF-8")
    }.getOrDefault(url.trimEnd('/').substringAfterLast('/'))

    private fun dirKey(fileUrl: String): String = runCatching {
        val uri = URI(fileUrl)
        "${uri.host.orEmpty()}${uri.path.orEmpty().trimEnd('/').substringBeforeLast('/', "")}"
    }.getOrDefault(fileUrl.substringBeforeLast('/'))

    private fun parentFolderName(fileUrl: String): String? = runCatching {
        val path = URI(fileUrl).path.orEmpty().trimEnd('/')
        val parent = path.substringBeforeLast('/', "").substringAfterLast('/').trim()
        URLDecoder.decode(parent, "UTF-8").takeIf { it.isNotBlank() }
    }.getOrNull()
}

/**
 * Random-access byte source backed by an SMB share file (or an in-memory source in tests).
 */
interface SmbReadableSource : Closeable {
    val size: Long
    fun readAt(offset: Long, buffer: ByteArray, length: Int): Int
}

/**
 * Localhost-only HTTP byte-range proxy allowing `mpv` to seek and stream SMB tracks
 * without exposing SMB credentials or paths outside random per-session tokens.
 */
class SmbStreamProxy : Closeable {

    private data class RegisteredTarget(
        val fileName: String,
        val contentType: String,
        val sourceFactory: () -> SmbReadableSource,
    )

    private val lock = Any()
    private val random = SecureRandom()
    private val targets = ConcurrentHashMap<String, RegisteredTarget>()

    @Volatile
    private var server: HttpServer? = null

    @Volatile
    private var executor: ExecutorService? = null

    val port: Int
        get() = server?.address?.port ?: 0

    val isRunning: Boolean
        get() = server != null

    fun start() {
        synchronized(lock) {
            if (server != null) return
            val createdServer = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
            val createdExecutor = Executors.newCachedThreadPool { runnable ->
                Thread(runnable, "smb-stream-proxy").apply { isDaemon = true }
            }
            createdServer.executor = createdExecutor
            createdServer.createContext("/") { exchange ->
                handleExchange(exchange)
            }
            createdServer.start()
            server = createdServer
            executor = createdExecutor
        }
    }

    fun stop() {
        synchronized(lock) {
            server?.stop(0)
            server = null
            executor?.shutdownNow()
            executor = null
            targets.clear()
        }
    }

    override fun close() {
        stop()
    }

    fun registerReadableTarget(
        fileName: String,
        contentType: String = mimeTypeForFileName(fileName),
        sourceFactory: () -> SmbReadableSource,
    ): String {
        start()
        val token = generateToken()
        targets[token] = RegisteredTarget(
            fileName = fileName,
            contentType = contentType,
            sourceFactory = sourceFactory,
        )
        val encodedName = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
        return "http://127.0.0.1:$port/stream/$token/$encodedName"
    }

    fun registerTarget(
        host: String,
        port: Int = 445,
        share: String,
        path: String,
        username: String = "",
        password: String = "",
        contentType: String? = null,
    ): String {
        val fileName = path.substringAfterLast('/').substringAfterLast('\\').ifBlank { "audio" }
        return registerReadableTarget(
            fileName = fileName,
            contentType = contentType ?: mimeTypeForFileName(fileName),
        ) {
            DesktopSmbClient.openReadableSource(
                host = host,
                port = port,
                share = share,
                path = path,
                username = username,
                password = password,
            )
        }
    }

    fun unregisterTarget(token: String) {
        targets.remove(token)
    }

    private fun generateToken(): String {
        val bytes = ByteArray(24)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun handleExchange(exchange: HttpExchange) {
        try {
            val remote = exchange.remoteAddress?.address
            if (remote == null || !remote.isLoopbackAddress) {
                sendError(exchange, 403, "Forbidden")
                return
            }

            val method = exchange.requestMethod.uppercase(Locale.ROOT)
            if (method != "GET" && method != "HEAD") {
                exchange.responseHeaders.set("Allow", "GET, HEAD")
                sendError(exchange, 405, "Method Not Allowed")
                return
            }

            val rawPath = exchange.requestURI.rawPath.orEmpty()
            val lowered = rawPath.lowercase(Locale.ROOT)
            if (".." in rawPath || "\\" in rawPath || "%2e" in lowered || "%5c" in lowered || "%00" in lowered) {
                sendError(exchange, 403, "Forbidden")
                return
            }
            if (!rawPath.startsWith("/stream/")) {
                sendError(exchange, 404, "Not Found")
                return
            }

            val tail = rawPath.removePrefix("/stream/")
            val segments = tail.split('/').filter { it.isNotEmpty() }
            if (segments.isEmpty() || segments.size > 2) {
                sendError(exchange, 403, "Forbidden")
                return
            }
            val token = segments[0]
            if (!TOKEN_REGEX.matches(token)) {
                sendError(exchange, 403, "Forbidden")
                return
            }

            val target = targets[token]
            if (target == null) {
                sendError(exchange, 404, "Not Found")
                return
            }

            target.sourceFactory().use { source ->
                serveSource(exchange, method, target, source)
            }
        } catch (_: Throwable) {
            runCatching { sendError(exchange, 500, "Internal Server Error") }
        } finally {
            runCatching { exchange.close() }
        }
    }

    private fun serveSource(
        exchange: HttpExchange,
        method: String,
        target: RegisteredTarget,
        source: SmbReadableSource,
    ) {
        val totalSize = source.size
        exchange.responseHeaders.set("Accept-Ranges", "bytes")
        exchange.responseHeaders.set("Content-Type", target.contentType)
        exchange.responseHeaders.set("Cache-Control", "no-store")

        val rangeHeader = exchange.requestHeaders.getFirst("Range")
        if (rangeHeader.isNullOrBlank()) {
            if (totalSize < 0L) {
                if (method == "HEAD") {
                    exchange.sendResponseHeaders(200, -1)
                    return
                }
                exchange.sendResponseHeaders(200, 0)
                streamRange(source, start = 0L, length = Long.MAX_VALUE, exchange = exchange)
            } else {
                if (method == "HEAD") {
                    exchange.responseHeaders.set("Content-Length", totalSize.toString())
                    exchange.sendResponseHeaders(200, -1)
                    return
                }
                exchange.sendResponseHeaders(200, totalSize)
                streamRange(source, start = 0L, length = totalSize, exchange = exchange)
            }
            return
        }

        if (totalSize <= 0L) {
            exchange.responseHeaders.set("Content-Range", "bytes */0")
            sendError(exchange, 416, "Range Not Satisfiable")
            return
        }

        val parsed = parseByteRange(rangeHeader, totalSize)
        if (parsed == null) {
            exchange.responseHeaders.set("Content-Range", "bytes */$totalSize")
            sendError(exchange, 416, "Range Not Satisfiable")
            return
        }

        val (start, end) = parsed
        val contentLength = end - start + 1L
        exchange.responseHeaders.set("Content-Range", "bytes $start-$end/$totalSize")
        if (method == "HEAD") {
            exchange.responseHeaders.set("Content-Length", contentLength.toString())
            exchange.sendResponseHeaders(206, -1)
            return
        }
        exchange.sendResponseHeaders(206, contentLength)
        streamRange(source, start = start, length = contentLength, exchange = exchange)
    }

    private fun streamRange(
        source: SmbReadableSource,
        start: Long,
        length: Long,
        exchange: HttpExchange,
    ) {
        val buffer = ByteArray(64 * 1024)
        var offset = start
        var remaining = length
        val out = exchange.responseBody
        while (remaining > 0L) {
            val toRead = minOf(buffer.size.toLong(), remaining).toInt()
            val read = source.readAt(offset, buffer, toRead)
            if (read <= 0) break
            out.write(buffer, 0, read)
            offset += read
            remaining -= read
        }
        out.flush()
    }

    private fun parseByteRange(header: String, totalSize: Long): Pair<Long, Long>? {
        val trimmed = header.trim()
        if (!trimmed.startsWith("bytes=", ignoreCase = true)) return null
        val spec = trimmed.substring(6).substringBefore(',').trim()
        val dash = spec.indexOf('-')
        if (dash < 0) return null
        val startPart = spec.substring(0, dash).trim()
        val endPart = spec.substring(dash + 1).trim()
        if (startPart.isEmpty() && endPart.isEmpty()) return null

        return if (startPart.isEmpty()) {
            val suffix = endPart.toLongOrNull()?.takeIf { it > 0L } ?: return null
            val start = (totalSize - suffix).coerceAtLeast(0L)
            start to (totalSize - 1L)
        } else {
            val start = startPart.toLongOrNull()?.takeIf { it >= 0L } ?: return null
            if (start >= totalSize) return null
            val end = if (endPart.isEmpty()) {
                totalSize - 1L
            } else {
                val parsedEnd = endPart.toLongOrNull() ?: return null
                minOf(parsedEnd, totalSize - 1L)
            }
            if (start > end) return null
            start to end
        }
    }

    private fun sendError(exchange: HttpExchange, status: Int, message: String) {
        val bytes = message.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", "text/plain; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }

    companion object {
        private val TOKEN_REGEX = Regex("^[A-Za-z0-9_-]{16,128}$")
    }
}

/**
 * Desktop SMB2/3 share browser and stream source opener built on `smbj:0.15.0`.
 */
object DesktopSmbClient {

    const val BROWSE_ID = "local:smb"
    const val DEFAULT_PORT = 445

    data class SmbEntry(
        val path: String,
        val isDirectory: Boolean,
        val size: Long,
    )

    fun splitHostPort(raw: String): Pair<String, Int> {
        val authority = raw.trim()
            .removePrefix("smb://")
            .removePrefix("\\\\")
            .substringBefore('/')
            .substringBefore('\\')
        if (authority.startsWith("[")) {
            val host = authority.substringAfter('[').substringBefore(']').lowercase(Locale.ROOT)
            val port = authority.substringAfter("]:", "").toIntOrNull()
            return host to validPort(port)
        }
        val port = authority.substringAfterLast(':', "").takeIf { ':' in authority }?.toIntOrNull()
        val host = authority.substringBeforeLast(':').lowercase(Locale.ROOT).trim()
        return host to validPort(port)
    }

    fun smbPath(displayPath: String): String =
        displayPath.replace('/', '\\').trim('\\')

    suspend fun testConnection(
        host: String,
        share: String,
        basePath: String = "",
        username: String = "",
        password: String = "",
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (cleanHost, port) = splitHostPort(host)
            val cleanShare = share.trim().trim('/')
            require(cleanHost.isNotBlank() && cleanShare.isNotBlank()) { "Enter an SMB host and share name" }
            withShare(cleanHost, port, cleanShare, username, password) { diskShare ->
                diskShare.list(smbPath(basePath))
            }
            Unit
        }
    }

    suspend fun listAudioTracks(
        host: String,
        share: String,
        basePath: String = "",
        username: String = "",
        password: String = "",
        proxy: SmbStreamProxy? = null,
        maxFiles: Int = 10_000,
    ): Result<List<Song>> = withContext(Dispatchers.IO) {
        runCatching {
            val (cleanHost, port) = splitHostPort(host)
            val cleanShare = share.trim().trim('/')
            val cleanBase = basePath.trim().trim('/').replace('\\', '/')
            require(cleanHost.isNotBlank() && cleanShare.isNotBlank()) { "SMB is not configured" }

            val audio = ArrayList<SmbEntry>()
            val images = ArrayList<SmbEntry>()
            withShare(cleanHost, port, cleanShare, username, password) { diskShare ->
                val stack = ArrayDeque<String>()
                stack.add(cleanBase)
                val visited = HashSet<String>()
                while (stack.isNotEmpty() && audio.size < maxFiles) {
                    val dir = stack.removeFirst()
                    if (!visited.add(dir.lowercase(Locale.ROOT))) continue
                    for (child in listDir(diskShare, dir)) {
                        val childPath = if (dir.isBlank()) child.path else "$dir/${child.path}"
                        if (child.isDirectory) {
                            if (!visited.contains(childPath.lowercase(Locale.ROOT))) {
                                stack.add(childPath)
                            }
                        } else {
                            val name = child.path.substringAfterLast('\\').substringAfterLast('/')
                            when {
                                isRemoteAudioFile(name) -> audio += SmbEntry(childPath, false, child.size)
                                isRemoteImageFile(name) -> images += SmbEntry(childPath, false, child.size)
                            }
                        }
                    }
                }
            }

            audio.map { entry ->
                val fileName = entry.path.substringAfterLast('/').substringAfterLast('\\')
                val baseName = fileName.substringBeforeLast('.').ifBlank { fileName }
                val (artist, title) = splitRemoteArtistTitle(baseName)
                val album = entry.path.trimEnd('/').substringBeforeLast('/', "").substringAfterLast('/').takeIf {
                    it.isNotBlank()
                }
                val streamUrl = proxy?.registerTarget(
                    host = host,
                    port = port,
                    share = cleanShare,
                    path = entry.path,
                    username = username,
                    password = password,
                ) ?: "smb://$cleanHost/$cleanShare/${entry.path.trimStart('/')}"

                Song(
                    videoId = "smb:$cleanHost/$cleanShare/${entry.path.trimStart('/')}",
                    title = title ?: baseName,
                    artist = artist ?: "Unknown Artist",
                    thumbnailUrl = null,
                    albumName = album,
                    localUri = streamUrl,
                    playbackSource = "SMB",
                    playbackSourceType = PlaybackSourceType.BROWSE,
                    playbackSourceId = BROWSE_ID,
                )
            }
        }
    }

    internal fun openReadableSource(
        host: String,
        port: Int,
        share: String,
        path: String,
        username: String,
        password: String,
    ): SmbReadableSource {
        val (cleanHost, resolvedPort) = splitHostPort(host).let { (h, p) ->
            h to if (port in 1..65535) port else p
        }
        val config = buildSmbConfig()
        val client = SMBClient(config)
        return try {
            val connection = client.connect(cleanHost, resolvedPort)
            val session = connection.authenticate(authFor(username, password))
            val diskShare = session.connectShare(share.trim().trim('/')) as? DiskShare
                ?: throw IOException("\"$share\" is not a file share")
            val file = diskShare.openFile(
                smbPath(path),
                EnumSet.of(AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null,
            )
            val fileLength = runCatching { file.fileInformation.standardInformation.endOfFile }.getOrDefault(-1L)
            object : SmbReadableSource {
                override val size: Long = fileLength

                override fun readAt(offset: Long, buffer: ByteArray, length: Int): Int {
                    if (fileLength >= 0L && offset >= fileLength) return -1
                    return file.read(buffer, offset, 0, length)
                }

                override fun close() {
                    runCatching { file.close() }
                    runCatching { diskShare.close() }
                    runCatching { session.close() }
                    runCatching { connection.close() }
                    runCatching { client.close() }
                }
            }
        } catch (t: Throwable) {
            runCatching { client.close() }
            throw t
        }
    }

    private fun <T> withShare(
        host: String,
        port: Int,
        share: String,
        username: String,
        password: String,
        block: (DiskShare) -> T,
    ): T {
        val client = SMBClient(buildSmbConfig())
        try {
            client.connect(host, port).use { connection ->
                connection.authenticate(authFor(username, password)).use { session ->
                    val diskShare = session.connectShare(share) as? DiskShare
                        ?: throw IOException("\"$share\" is not a file share")
                    return diskShare.use(block)
                }
            }
        } finally {
            runCatching { client.close() }
        }
    }

    private fun listDir(diskShare: DiskShare, dir: String): List<SmbEntry> =
        diskShare.list(smbPath(dir)).mapNotNull { info ->
            val name = info.fileName
            if (name == "." || name == "..") return@mapNotNull null
            val isDir = (info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value) != 0L
            SmbEntry(path = name, isDirectory = isDir, size = info.endOfFile)
        }

    private fun buildSmbConfig(): SmbConfig =
        SmbConfig.builder()
            .withTimeout(20, TimeUnit.SECONDS)
            .withReadTimeout(30, TimeUnit.SECONDS)
            .withWriteTimeout(30, TimeUnit.SECONDS)
            .withTransactTimeout(30, TimeUnit.SECONDS)
            .build()

    // Guest avoids smbj#872 NPE on anonymous() against Samba servers.
    private fun authFor(username: String, password: String): AuthenticationContext =
        if (username.isBlank() && password.isBlank()) {
            AuthenticationContext.guest()
        } else {
            AuthenticationContext(username, password.toCharArray(), "")
        }

    private fun validPort(port: Int?): Int =
        if (port != null && port in 1..65535) port else DEFAULT_PORT
}

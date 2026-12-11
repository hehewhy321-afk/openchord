package com.music.openchord.desktop.auth

import com.music.bitchord.data.innertube.Innertube
import com.music.openchord.desktop.platform.writeTextAtomically
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.PosixFilePermission
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val API_SID_COOKIE_NAMES = setOf("SAPISID", "__Secure-3PAPISID", "__Secure-1PAPISID")
private val LEADING_COOKIE_PREFIX = Regex("""^\s*cookie\s*:\s*""", RegexOption.IGNORE_CASE)
private val CURL_COOKIE_HEADER_REGEX = Regex(
    """(?:^|\s)(?:-H|--header)\s+(['"])\s*cookie\s*:\s*([\s\S]*?)\1""",
    setOf(RegexOption.IGNORE_CASE),
)
private val CURL_COOKIE_FLAG_REGEX = Regex(
    """(?:^|\s)(?:-b|--cookie)\s+(['"])([\s\S]*?)\1""",
)
private val MULTILINE_COOKIE_HEADER_REGEX = Regex(
    """(?im)^\s*cookie\s*:\s*(.+)$""",
)
private val HTTP_HEADER_LINE_REGEX = Regex(
    """^\s*[A-Za-z0-9-]{2,}\s*:\s*\S""",
)
private val OWNER_ONLY_PERMS = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)

/**
 * Normalizes a raw `Cookie` header string, multi-line HTTP headers, or a browser DevTools
 * "Copy as cURL" snippet (`-H 'cookie: ...'` or `-b '...'`) by extracting the cookie payload,
 * stripping any leading `Cookie:` prefix, collapsing line breaks, and trimming cookie pairs.
 */
fun normalizeCookieHeader(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val extracted = extractCookiePayload(trimmed)
    val collapsed = extracted.replace('\r', ' ').replace('\n', ' ').trim()
    if (collapsed.isEmpty()) return ""
    val withoutPrefix = collapsed.replaceFirst(LEADING_COOKIE_PREFIX, "").trim()
    return withoutPrefix.split(';')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString("; ")
}

private fun extractCookiePayload(raw: String): String {
    if (raw.startsWith("curl ", ignoreCase = true) || raw.contains(" -H ", ignoreCase = true) || raw.contains("--header", ignoreCase = true)) {
        CURL_COOKIE_HEADER_REGEX.find(raw)?.let { return it.groupValues[2] }
        CURL_COOKIE_FLAG_REGEX.find(raw)?.let { return it.groupValues[2] }
    }
    if (raw.contains('\n') || raw.contains('\r')) {
        val headerMatches = MULTILINE_COOKIE_HEADER_REGEX.findAll(raw).toList()
        if (headerMatches.isNotEmpty()) {
            val hasOtherHttpHeaders = raw.lineSequence().any { line ->
                val trimmedLine = line.trimStart()
                trimmedLine.isNotEmpty() &&
                    !LEADING_COOKIE_PREFIX.containsMatchIn(trimmedLine) &&
                    HTTP_HEADER_LINE_REGEX.containsMatchIn(trimmedLine)
            }
            if (hasOtherHttpHeaders) {
                return headerMatches.joinToString("; ") { it.groupValues[1].trim() }
            }
        }
    }
    return raw
}

/**
 * Returns `true` iff [cookie] contains a non-empty YouTube/Google signing cookie
 * (`SAPISID`, `__Secure-3PAPISID`, or `__Secure-1PAPISID`) matched by exact cookie name.
 */
fun hasRequiredYoutubeAuthCookies(cookie: String): Boolean {
    val normalized = normalizeCookieHeader(cookie)
    if (normalized.isEmpty()) return false
    return normalized.split(';').any { entry ->
        val name = entry.substringBefore('=').trim()
        val value = entry.substringAfter('=', "").trim()
        name in API_SID_COOKIE_NAMES && value.isNotEmpty()
    }
}

/** Persisted desktop YouTube Music account session. */
@Serializable
data class DesktopAccountSession(
    val accountId: String,
    val name: String,
    val email: String? = null,
    val handle: String? = null,
    val cookie: String,
    val pageId: String? = null,
    val dataSyncId: String? = null,
    val authUser: String? = null,
)

/**
 * File-backed multi-account YouTube Music credential store for Desktop.
 * Writes `auth.json` atomically and restricts permissions to POSIX `0600` on Linux/macOS.
 */
class DesktopAuthStore(
    private val file: Path,
    deferLoad: Boolean = false,
) {

    @Serializable
    private data class AuthSnapshot(
        val activeAccountId: String? = null,
        val sessions: List<DesktopAccountSession> = emptyList(),
    )

    private val lock = Any()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    private val _sessions = MutableStateFlow<List<DesktopAccountSession>>(emptyList())
    val sessions: StateFlow<List<DesktopAccountSession>> = _sessions.asStateFlow()

    private val _activeSession = MutableStateFlow<DesktopAccountSession?>(null)
    val activeSession: StateFlow<DesktopAccountSession?> = _activeSession.asStateFlow()

    private val _signedIn = MutableStateFlow(false)
    val signedIn: StateFlow<Boolean> = _signedIn.asStateFlow()

    private var activeAccountId: String? = null
    private var loaded: Boolean = !deferLoad

    init {
        if (!deferLoad) {
            load()
        }
    }

    /** Loads persisted credentials from disk once (safe to call from background IO thread). */
    fun hydrate() {
        synchronized(lock) {
            ensureLoadedLocked()
        }
    }

    internal val isHydrated: Boolean
        get() = synchronized(lock) { loaded }

    /** Adds or updates [session], activates it, and persists the updated account list. */
    fun saveAndActivate(session: DesktopAccountSession) {
        synchronized(lock) {
            ensureLoadedLocked()
            val normalized = session.copy(cookie = normalizeCookieHeader(session.cookie))
            val current = _sessions.value.toMutableList()
            val idx = current.indexOfFirst { it.accountId == normalized.accountId }
            if (idx >= 0) {
                current[idx] = normalized
            } else {
                current.add(normalized)
            }
            activeAccountId = normalized.accountId
            publishAndPersistLocked(current)
        }
    }

    /** Switches the active session to [accountId]; returns `false` if no such account exists. */
    fun switchAccount(accountId: String): Boolean = synchronized(lock) {
        ensureLoadedLocked()
        if (_sessions.value.none { it.accountId == accountId }) return false
        activeAccountId = accountId
        publishAndPersistLocked(_sessions.value)
        true
    }

    /** Removes [accountId] and falls back to the first remaining session if it was active. */
    fun removeAccount(accountId: String): DesktopAccountSession? = synchronized(lock) {
        ensureLoadedLocked()
        val remaining = _sessions.value.filterNot { it.accountId == accountId }
        if (activeAccountId == accountId) {
            activeAccountId = remaining.firstOrNull()?.accountId
        }
        publishAndPersistLocked(remaining)
        _activeSession.value
    }

    /** Clears all stored desktop sessions and resets the active signed-in state. */
    fun signOut() {
        synchronized(lock) {
            ensureLoadedLocked()
            activeAccountId = null
            publishAndPersistLocked(emptyList())
        }
    }

    /**
     * Synchronizes [Innertube.cookie] and channel selection (`pageId`, `dataSyncId`, `authUser`)
     * with the current active session, or clears both when signed out.
     */
    fun applyToInnertube() {
        val active = synchronized(lock) {
            ensureLoadedLocked()
            _activeSession.value
        }
        if (active != null && hasRequiredYoutubeAuthCookies(active.cookie)) {
            // Setting cookie clears channelOverride when changed, so selectChannel must come after.
            Innertube.cookie = active.cookie
            Innertube.selectChannel(
                pageId = active.pageId,
                dataSyncId = active.dataSyncId,
                authUser = active.authUser,
            )
        } else {
            Innertube.selectChannel(null, null, null)
            Innertube.cookie = null
        }
    }

    private fun ensureLoadedLocked() {
        if (loaded) return
        load()
    }

    private fun load() {
        synchronized(lock) {
            loaded = true
            if (!Files.isRegularFile(file)) {
                updateFlowsLocked(emptyList())
                return
            }
            val text = runCatching { Files.readString(file) }.getOrNull().orEmpty()
            if (text.isBlank()) {
                updateFlowsLocked(emptyList())
                return
            }
            val snapshot = runCatching { json.decodeFromString(AuthSnapshot.serializer(), text) }.getOrNull()
            if (snapshot == null) {
                updateFlowsLocked(emptyList())
                return
            }
            activeAccountId = snapshot.activeAccountId
            updateFlowsLocked(snapshot.sessions)
        }
    }

    private fun publishAndPersistLocked(list: List<DesktopAccountSession>) {
        updateFlowsLocked(list)
        val payload = json.encodeToString(
            AuthSnapshot.serializer(),
            AuthSnapshot(activeAccountId = activeAccountId, sessions = list),
        )
        writeRestrictedAtomically(file, payload)
    }

    private fun updateFlowsLocked(list: List<DesktopAccountSession>) {
        val resolvedActive = activeAccountId?.let { id -> list.firstOrNull { it.accountId == id } }
            ?: list.firstOrNull()
        activeAccountId = resolvedActive?.accountId
        _sessions.value = list
        _activeSession.value = resolvedActive
        _signedIn.value = resolvedActive?.cookie?.let(::hasRequiredYoutubeAuthCookies) == true
    }

    private fun writeRestrictedAtomically(target: Path, content: String) {
        val supportsPosix = FileSystems.getDefault().supportedFileAttributeViews().contains("posix")
        writeTextAtomically(target, content)
        if (supportsPosix && Files.exists(target)) {
            runCatching { Files.setPosixFilePermissions(target, OWNER_ONLY_PERMS) }
        }
    }
}

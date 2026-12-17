package com.music.openchord.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.playlist.ImportedTrack
import com.music.bitchord.data.playlist.ParsedPlaylist
import com.music.bitchord.data.playlist.PlaylistFileImporter
import com.music.bitchord.data.spotify.SpotifyImportTrack
import com.music.bitchord.data.spotify.SpotifyImporter
import com.music.bitchord.ui.components.coverCornerShape
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.openchord.desktop.ImportedPlaylistResult
import com.music.openchord.desktop.os.DesktopFilePicker
import java.nio.file.Files
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DesktopPlaylistImportMode(val label: String) {
    FILE("Playlist File / Text"),
    SPOTIFY("Spotify Playlist"),
}

private val DESKTOP_IMPORT_LANGUAGES = listOf(
    "Tamil",
    "Telugu",
    "Kannada",
    "Malayalam",
    "Hindi",
    "English",
    "Multilingual",
    "No Preference",
    "Manual / Other",
)

private val PLAYLIST_FILE_EXTENSIONS = listOf(
    "csv",
    "tsv",
    "m3u",
    "m3u8",
    "pls",
    "xspf",
    "txt",
    "json",
)

private sealed interface MissedTrackItem {
    val key: String
    val title: String
    val subtitle: String

    data class FileTrack(val index: Int, val track: ImportedTrack) : MissedTrackItem {
        override val key: String = "file:$index:${track.title}:${track.artist}"
        override val title: String = track.title
        override val subtitle: String = listOfNotNull(
            track.artist.takeIf { it.isNotBlank() },
            track.album?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
    }

    data class SpotifyTrack(val index: Int, val track: SpotifyImportTrack) : MissedTrackItem {
        override val key: String = "spotify:$index:${track.title}:${track.artist}"
        override val title: String = track.title
        override val subtitle: String = track.artist
    }
}

/**
 * Desktop Playlist Import dialog supporting:
 * - Multi-format file & text import (`CSV`, `TSV`, `M3U/M3U8`, `PLS`, `XSPF`, `JSON`, `TXT`)
 * - Public Spotify playlist URL / URI import
 * - Missing-track recovery via 1-click "Auto-find & add missing (N)" and per-track "Find & Add" picker
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopPlaylistImportDialog(
    initialMode: DesktopPlaylistImportMode,
    signedIn: Boolean,
    onCreatePlaylist: suspend (title: String, privacy: PlaylistPrivacy, songs: List<Song>) -> Result<ImportedPlaylistResult>,
    onAppendSongsToPlaylist: suspend (playlistId: String, songs: List<Song>) -> Result<Int>,
    onOpenImportedPlaylist: (playlistId: String, title: String) -> Unit,
    onShowMessage: (String) -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var mode by remember(initialMode) { mutableStateOf(initialMode) }

    // File / Text state
    var selectedFileName by remember { mutableStateOf<String?>(null) }
    var rawPlaylistText by remember { mutableStateOf("") }
    var customPlaylistTitle by remember { mutableStateOf("") }
    var titleEditedManually by remember { mutableStateOf(false) }

    // Spotify state
    var spotifyUrl by remember { mutableStateOf("") }

    // Shared matching options
    var selectedLanguage by remember { mutableStateOf("No Preference") }
    var customLanguage by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf(PlaylistPrivacy.PRIVATE) }

    // Progress & errors
    var working by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var progressDone by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(0) }

    // Post-import state
    var createdResult by remember { mutableStateOf<ImportedPlaylistResult?>(null) }
    var missedItems by remember { mutableStateOf<List<MissedTrackItem>>(emptyList()) }
    var savedTrackCount by remember { mutableIntStateOf(0) }
    var recoveredTrackCount by remember { mutableIntStateOf(0) }

    // Manual candidate picker state
    var activeFinderKey by remember { mutableStateOf<String?>(null) }
    var finderQuery by remember { mutableStateOf("") }
    var finderLoading by remember { mutableStateOf(false) }
    var finderError by remember { mutableStateOf<String?>(null) }
    var finderCandidates by remember { mutableStateOf<List<Song>>(emptyList()) }

    val parsedFilePlaylist: ParsedPlaylist? = remember(rawPlaylistText, selectedFileName) {
        if (rawPlaylistText.isBlank()) null
        else runCatching { PlaylistFileImporter.parse(rawPlaylistText, selectedFileName) }.getOrNull()
    }

    val effectiveLanguage: String? = remember(selectedLanguage, customLanguage) {
        if (selectedLanguage == "Manual / Other") {
            customLanguage.trim().ifBlank { null }
        } else {
            selectedLanguage
        }
    }

    fun pickPlaylistFile() {
        if (working) return
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                DesktopFilePicker.pickOpenFile(
                    title = "Select Playlist File (CSV, TSV, M3U, PLS, XSPF, TXT, JSON)",
                    extensions = PLAYLIST_FILE_EXTENSIONS,
                )
            } ?: return@launch
            val readResult = withContext(Dispatchers.IO) {
                runCatching { Files.readString(path) }
            }
            readResult.fold(
                onSuccess = { content ->
                    val name = path.fileName?.toString()
                    selectedFileName = name
                    rawPlaylistText = content
                    errorMessage = null
                    statusMessage = null
                    val parsed = runCatching { PlaylistFileImporter.parse(content, name) }.getOrNull()
                    if (parsed != null && (!titleEditedManually || customPlaylistTitle.isBlank())) {
                        customPlaylistTitle = parsed.title
                        titleEditedManually = false
                    }
                },
                onFailure = { err ->
                    errorMessage = err.message ?: "Failed to read selected file"
                },
            )
        }
    }

    fun startImport() {
        if (working) return
        errorMessage = null
        statusMessage = null
        progressDone = 0
        progressTotal = 0

        if (mode == DesktopPlaylistImportMode.FILE) {
            val parsed = runCatching {
                PlaylistFileImporter.parse(rawPlaylistText, selectedFileName)
            }.getOrElse { err ->
                errorMessage = err.message ?: "Could not parse playlist content"
                return
            }
            if (parsed.tracks.isEmpty()) {
                errorMessage = "No tracks detected in this playlist."
                return
            }
            val finalTitle = customPlaylistTitle.trim().ifBlank { parsed.title }.ifBlank { "Imported Playlist" }
            working = true
            progressTotal = parsed.tracks.size
            statusMessage = "Matching ${parsed.tracks.size} track(s)..."
            scope.launch {
                try {
                    val (songs, missed) = PlaylistFileImporter.resolveToSongs(
                        tracks = parsed.tracks,
                        language = effectiveLanguage,
                    ) { done, total ->
                        progressDone = done
                        progressTotal = total
                        statusMessage = "Matched $done of $total tracks..."
                    }
                    if (songs.isEmpty()) {
                        errorMessage = "No tracks could be matched on YouTube Music."
                        statusMessage = null
                    } else {
                        val saved = onCreatePlaylist(finalTitle, privacy, songs).getOrThrow()
                        createdResult = saved
                        savedTrackCount = saved.addedCount
                        recoveredTrackCount = 0
                        missedItems = missed.mapIndexed { idx, tr -> MissedTrackItem.FileTrack(idx, tr) }
                        onShowMessage(
                            "Imported ${saved.addedCount} track(s) into \"${saved.title}\"" +
                                if (saved.isLocal) " (Local)" else "",
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    errorMessage = e.message ?: "Playlist import failed"
                    statusMessage = null
                } finally {
                    working = false
                }
            }
        } else {
            val playlistId = SpotifyImporter.extractPlaylistId(spotifyUrl)
            if (playlistId == null) {
                errorMessage = "Enter a valid public Spotify playlist URL or spotify:playlist:... URI."
                return
            }
            working = true
            statusMessage = "Fetching Spotify playlist..."
            scope.launch {
                try {
                    val (fetchedTitle, tracks) = SpotifyImporter.fetchPlaylistTracks(playlistId)
                    val finalTitle = customPlaylistTitle.trim().ifBlank { fetchedTitle }.ifBlank { "Imported Spotify Playlist" }
                    progressTotal = tracks.size
                    statusMessage = "Matching ${tracks.size} track(s)..."
                    val (songs, missed) = SpotifyImporter.resolveToSongs(
                        tracks = tracks,
                        language = effectiveLanguage,
                    ) { done, total ->
                        progressDone = done
                        progressTotal = total
                        statusMessage = "Matched $done of $total tracks..."
                    }
                    if (songs.isEmpty()) {
                        errorMessage = "No tracks could be matched on YouTube Music."
                        statusMessage = null
                    } else {
                        val saved = onCreatePlaylist(finalTitle, privacy, songs).getOrThrow()
                        createdResult = saved
                        savedTrackCount = saved.addedCount
                        recoveredTrackCount = 0
                        missedItems = missed.mapIndexed { idx, tr -> MissedTrackItem.SpotifyTrack(idx, tr) }
                        onShowMessage(
                            "Imported ${saved.addedCount} track(s) into \"${saved.title}\"" +
                                if (saved.isLocal) " (Local)" else "",
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    errorMessage = e.message ?: "Spotify import failed"
                    statusMessage = null
                } finally {
                    working = false
                }
            }
        }
    }

    fun runAutoFindMissing() {
        val target = createdResult ?: return
        if (working || missedItems.isEmpty()) return
        working = true
        errorMessage = null
        progressDone = 0
        progressTotal = missedItems.size
        statusMessage = "Deep-searching ${missedItems.size} missing track(s)..."
        scope.launch {
            try {
                val snapshot = missedItems
                val fileEntries = snapshot.filterIsInstance<MissedTrackItem.FileTrack>()
                val spotifyEntries = snapshot.filterIsInstance<MissedTrackItem.SpotifyTrack>()

                val foundSongs = mutableListOf<Song>()
                val remaining = mutableListOf<MissedTrackItem>()

                if (fileEntries.isNotEmpty()) {
                    val (found, stillMissed) = PlaylistFileImporter.autoFindMissingTracks(
                        tracks = fileEntries.map { it.track },
                        language = effectiveLanguage,
                    ) { done, total ->
                        progressDone = done
                        progressTotal = total
                        statusMessage = "Auto-finding missing tracks ($done/$total)..."
                    }
                    foundSongs += found
                    remaining += stillMissed.mapIndexed { idx, tr -> MissedTrackItem.FileTrack(idx, tr) }
                }
                if (spotifyEntries.isNotEmpty()) {
                    val (found, stillMissed) = SpotifyImporter.autoFindMissingTracks(
                        tracks = spotifyEntries.map { it.track },
                        language = effectiveLanguage,
                    ) { done, total ->
                        progressDone = done
                        progressTotal = total
                        statusMessage = "Auto-finding missing tracks ($done/$total)..."
                    }
                    foundSongs += found
                    remaining += stillMissed.mapIndexed { idx, tr -> MissedTrackItem.SpotifyTrack(idx, tr) }
                }

                if (foundSongs.isNotEmpty()) {
                    val added = onAppendSongsToPlaylist(target.playlistId, foundSongs).getOrThrow()
                    savedTrackCount += added
                    recoveredTrackCount += added
                    missedItems = remaining
                    statusMessage = "Recovered $added track(s) into \"${target.title}\"."
                    onShowMessage("Added $added recovered track(s) to \"${target.title}\"")
                } else {
                    statusMessage = "No additional automatic matches found. Try manual Find & Add below."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = e.message ?: "Auto-find failed"
            } finally {
                working = false
            }
        }
    }

    fun searchCandidatesForItem(item: MissedTrackItem, queryOverride: String? = null) {
        val queryToUse = (queryOverride ?: "${item.title} ${item.subtitle}").trim()
        if (queryToUse.isBlank()) return
        finderLoading = true
        finderError = null
        scope.launch {
            try {
                val results = when (item) {
                    is MissedTrackItem.FileTrack -> PlaylistFileImporter.searchCandidates(
                        track = item.track,
                        customQuery = queryOverride?.trim()?.takeIf { it.isNotEmpty() },
                        language = effectiveLanguage,
                        limit = 8,
                    )
                    is MissedTrackItem.SpotifyTrack -> SpotifyImporter.searchCandidates(
                        track = item.track,
                        customQuery = queryOverride?.trim()?.takeIf { it.isNotEmpty() },
                        language = effectiveLanguage,
                        limit = 8,
                    )
                }
                finderCandidates = results
                if (results.isEmpty()) {
                    finderError = "No candidates found for \"$queryToUse\"."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                finderError = e.message ?: "Search failed"
            } finally {
                finderLoading = false
            }
        }
    }

    fun addCandidateForItem(item: MissedTrackItem, candidate: Song) {
        val target = createdResult ?: return
        if (working) return
        working = true
        errorMessage = null
        scope.launch {
            try {
                val added = onAppendSongsToPlaylist(target.playlistId, listOf(candidate)).getOrThrow()
                savedTrackCount += added
                recoveredTrackCount += added
                missedItems = missedItems.filterNot { it.key == item.key }
                if (activeFinderKey == item.key) {
                    activeFinderKey = null
                    finderCandidates = emptyList()
                }
                onShowMessage("Added \"${candidate.title}\" to \"${target.title}\"")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = e.message ?: "Could not add track"
            } finally {
                working = false
            }
        }
    }

    Dialog(
        onDismissRequest = {
            if (!working) {
                onTextInputFocusChanged(false)
                onDismiss()
            }
        },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .widthIn(min = 520.dp, max = 700.dp)
                .heightIn(max = 680.dp)
                .padding(20.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp)),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (createdResult != null) "Playlist Import Summary" else "Import Playlist",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (signedIn) {
                                "Saves to YouTube Music (falls back to Local Playlists if needed)"
                            } else {
                                "Signed out — saves locally to your Library Playlists"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = {
                            if (!working) {
                                onTextInputFocusChanged(false)
                                onDismiss()
                            }
                        },
                        enabled = !working,
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                Spacer(Modifier.height(12.dp))

                val result = createdResult
                if (result == null) {
                    // Mode switcher
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DesktopPlaylistImportMode.entries.forEach { tabMode ->
                            FilterChip(
                                selected = mode == tabMode,
                                onClick = {
                                    if (!working) {
                                        mode = tabMode
                                        errorMessage = null
                                        statusMessage = null
                                    }
                                },
                                enabled = !working,
                                label = { Text(tabMode.label) },
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (mode == DesktopPlaylistImportMode.FILE) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = ::pickPlaylistFile,
                                    enabled = !working,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.UploadFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Choose File…")
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = selectedFileName ?: "CSV, TSV, M3U/M3U8, PLS, XSPF, TXT, or JSON",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (selectedFileName != null) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (parsedFilePlaylist != null) {
                                        Text(
                                            text = "Detected: ${parsedFilePlaylist.format.displayName} · ${parsedFilePlaylist.tracks.size} track(s)",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = rawPlaylistText,
                                onValueChange = { next ->
                                    rawPlaylistText = next
                                    errorMessage = null
                                    val parsed = runCatching {
                                        PlaylistFileImporter.parse(next, selectedFileName)
                                    }.getOrNull()
                                    if (parsed != null && !titleEditedManually && customPlaylistTitle.isBlank()) {
                                        customPlaylistTitle = parsed.title
                                    }
                                },
                                enabled = !working,
                                label = { Text("Paste playlist contents (or pick a file above)") },
                                placeholder = {
                                    Text("Artist - Title\n#EXTINF:210,Artist - Title\nTitle,Artist,Album")
                                },
                                minLines = 4,
                                maxLines = 7,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                            )
                        } else {
                            OutlinedTextField(
                                value = spotifyUrl,
                                onValueChange = {
                                    spotifyUrl = it
                                    errorMessage = null
                                },
                                enabled = !working,
                                singleLine = true,
                                label = { Text("Public Spotify Playlist URL or URI") },
                                placeholder = { Text("https://open.spotify.com/playlist/...") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                            )
                        }

                        OutlinedTextField(
                            value = customPlaylistTitle,
                            onValueChange = {
                                customPlaylistTitle = it
                                titleEditedManually = it.isNotBlank()
                            },
                            enabled = !working,
                            singleLine = true,
                            label = {
                                Text(
                                    if (mode == DesktopPlaylistImportMode.SPOTIFY) {
                                        "Playlist name (optional — defaults to Spotify title)"
                                    } else {
                                        "Playlist name"
                                    },
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                        )

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Language preference (helps disambiguate covers & regional titles)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                DESKTOP_IMPORT_LANGUAGES.forEach { lang ->
                                    FilterChip(
                                        selected = selectedLanguage == lang,
                                        onClick = { if (!working) selectedLanguage = lang },
                                        enabled = !working,
                                        label = { Text(lang) },
                                    )
                                }
                            }
                            if (selectedLanguage == "Manual / Other") {
                                OutlinedTextField(
                                    value = customLanguage,
                                    onValueChange = { customLanguage = it },
                                    enabled = !working,
                                    singleLine = true,
                                    label = { Text("Custom language (e.g. Japanese, Korean)") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                                )
                            }
                        }

                        if (signedIn) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "YouTube Music visibility",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PlaylistPrivacy.entries.forEach { option ->
                                        FilterChip(
                                            selected = privacy == option,
                                            onClick = { if (!working) privacy = option },
                                            enabled = !working,
                                            label = { Text(option.label) },
                                        )
                                    }
                                }
                            }
                        }

                        if (working && progressTotal > 0) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LinearProgressIndicator(
                                    progress = { (progressDone.toFloat() / progressTotal.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        } else if (working) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }

                        statusMessage?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        errorMessage?.let { err ->
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = {
                                onTextInputFocusChanged(false)
                                onDismiss()
                            },
                            enabled = !working,
                        ) {
                            Text("Cancel")
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = ::startImport,
                            enabled = !working && if (mode == DesktopPlaylistImportMode.FILE) {
                                rawPlaylistText.isNotBlank()
                            } else {
                                spotifyUrl.isNotBlank()
                            },
                        ) {
                            Text(if (working) "Importing..." else "Import Playlist")
                        }
                    }
                } else {
                    // Post-import view (created playlist + missed track recovery)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "\"${result.title}\" saved ($savedTrackCount track(s))",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = buildString {
                                        append(if (result.isLocal) "Saved locally in Library" else "Saved to YouTube Music")
                                        if (recoveredTrackCount > 0) append(" · +$recoveredTrackCount recovered")
                                        if (missedItems.isNotEmpty()) append(" · ${missedItems.size} unmatched")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    if (working && progressTotal > 0) {
                        LinearProgressIndicator(
                            progress = { (progressDone.toFloat() / progressTotal.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                    } else if (working) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(6.dp))
                    }

                    statusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                    errorMessage?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.height(6.dp))
                    }

                    if (missedItems.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "All tracks matched and added to your playlist!",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    } else {
                        Button(
                            onClick = ::runAutoFindMissing,
                            enabled = !working,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Auto-find & add missing (${missedItems.size})")
                        }

                        Spacer(Modifier.height(10.dp))

                        Column(
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .verticalScroll(rememberScrollState())
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            missedItems.forEach { item ->
                                val isFinderOpen = activeFinderKey == item.key
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                if (item.subtitle.isNotBlank()) {
                                                    Text(
                                                        text = item.subtitle,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    if (isFinderOpen) {
                                                        activeFinderKey = null
                                                        finderCandidates = emptyList()
                                                        finderError = null
                                                    } else {
                                                        activeFinderKey = item.key
                                                        val defaultQuery = listOf(item.title, item.subtitle)
                                                            .filter { it.isNotBlank() }
                                                            .joinToString(" ")
                                                        finderQuery = defaultQuery
                                                        finderCandidates = emptyList()
                                                        finderError = null
                                                        searchCandidatesForItem(item, defaultQuery)
                                                    }
                                                },
                                                enabled = !working,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Search,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(if (isFinderOpen) "Hide" else "Find & Add")
                                            }
                                        }

                                        if (isFinderOpen) {
                                            Spacer(Modifier.height(10.dp))
                                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                            Spacer(Modifier.height(10.dp))

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                OutlinedTextField(
                                                    value = finderQuery,
                                                    onValueChange = { finderQuery = it },
                                                    singleLine = true,
                                                    label = { Text("Search query") },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                                                )
                                                Button(
                                                    onClick = { searchCandidatesForItem(item, finderQuery) },
                                                    enabled = !finderLoading && finderQuery.isNotBlank(),
                                                ) {
                                                    Text("Search")
                                                }
                                            }

                                            Spacer(Modifier.height(8.dp))

                                            when {
                                                finderLoading -> {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                                        horizontalArrangement = Arrangement.Center,
                                                        verticalAlignment = Alignment.CenterVertically,
                                                    ) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(18.dp),
                                                            strokeWidth = 2.dp,
                                                        )
                                                        Spacer(Modifier.width(8.dp))
                                                        Text("Searching candidates...", style = MaterialTheme.typography.bodySmall)
                                                    }
                                                }
                                                finderError != null -> {
                                                    Text(
                                                        text = finderError.orEmpty(),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                                else -> {
                                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        finderCandidates.forEach { candidate ->
                                                            CandidateRow(
                                                                song = candidate,
                                                                enabled = !working,
                                                                onAdd = { addCandidateForItem(item, candidate) },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = {
                                onTextInputFocusChanged(false)
                                onOpenImportedPlaylist(result.playlistId, result.title)
                                onDismiss()
                            },
                            enabled = !working,
                        ) {
                            Text("Open Playlist")
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onTextInputFocusChanged(false)
                                onDismiss()
                            },
                            enabled = !working,
                        ) {
                            Text("Done")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CandidateRow(
    song: Song,
    enabled: Boolean,
    onAdd: () -> Unit,
) {
    val artShape = coverCornerShape(6.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .clickable(enabled = enabled, onClick = onAdd)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(artShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (!song.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = song.artworkAt(ROW_ART_PX),
                    contentDescription = song.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = BitChordIcons.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOfNotNull(
                    song.artist.takeIf { it.isNotBlank() },
                    song.durationText?.takeIf { it.isNotBlank() },
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        OutlinedButton(
            onClick = onAdd,
            enabled = enabled,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text("Add")
        }
    }
}

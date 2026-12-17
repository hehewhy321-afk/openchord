package com.music.bitchord.ui.components

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.playlist.ImportedTrack
import com.music.bitchord.data.playlist.ParsedPlaylist
import com.music.bitchord.data.playlist.PlaylistFileImporter
import com.music.bitchord.ui.MainViewModel
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val IMPORT_LANGUAGES = listOf(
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

private val PLAYLIST_DOCUMENT_MIME_TYPES = arrayOf(
    "*/*",
    "text/*",
    "text/csv",
    "text/tab-separated-values",
    "text/plain",
    "application/json",
    "application/xml",
    "application/xspf+xml",
    "audio/x-mpegurl",
    "audio/mpegurl",
    "application/vnd.apple.mpegurl",
    "audio/x-scpls",
)

internal fun resolveEffectiveLanguage(selectedLanguage: String, customLanguageInput: String): String? =
    if (selectedLanguage == "Manual / Other") {
        customLanguageInput.trim().ifBlank { null }
    } else {
        selectedLanguage
    }

/**
 * Pick a playlist file (CSV, TSV, M3U/M3U8, PLS, XSPF, JSON, TXT) or paste its
 * contents, match its tracks on YouTube Music, and recover any unmatched songs
 * with one-tap auto-find or per-track candidate search.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun PlaylistFileImportAlert(
    hazeState: HazeState,
    signedIn: Boolean,
    onCreatePlaylist: suspend (title: String, privacy: PlaylistPrivacy, songs: List<Song>) -> MainViewModel.ImportedPlaylistResult,
    onAppendSongs: suspend (playlistId: String, songs: List<Song>) -> Result<Int>,
    onPlaylistCreated: (MainViewModel.ImportedPlaylistResult, initialSongCount: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pickedFileName by remember { mutableStateOf<String?>(null) }
    var fileContent by remember { mutableStateOf<String?>(null) }
    var pastedText by remember { mutableStateOf("") }
    var parsedPlaylist by remember { mutableStateOf<ParsedPlaylist?>(null) }
    var playlistTitle by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf(PlaylistPrivacy.PRIVATE) }
    var selectedLanguage by remember { mutableStateOf("No Preference") }
    var customLanguageInput by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var unmatched by remember { mutableStateOf<List<ImportedTrack>?>(null) }
    var createdPlaylist by remember { mutableStateOf<MainViewModel.ImportedPlaylistResult?>(null) }
    var recoveredCount by remember { mutableIntStateOf(0) }

    fun applyParsedContent(content: String, fileName: String?) {
        val parsed = runCatching { PlaylistFileImporter.parse(content, fileName) }.getOrNull()
        parsedPlaylist = parsed
        if (parsed != null && parsed.tracks.isNotEmpty()) {
            playlistTitle = parsed.title
            if (failed) {
                status = null
                failed = false
            }
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    var displayName: String? = null
                    context.contentResolver.query(
                        uri,
                        arrayOf(OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) displayName = cursor.getString(idx)
                        }
                    }
                    val resolvedName = displayName ?: uri.lastPathSegment?.substringAfterLast('/')
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Could not read file")
                    resolvedName to text
                }
            }.onSuccess { (name, text) ->
                pickedFileName = name
                fileContent = text
                pastedText = ""
                applyParsedContent(text, name)
                if (parsedPlaylist == null || parsedPlaylist?.tracks.isNullOrEmpty()) {
                    status = context.getString(R.string.playlist_import_empty_parse)
                    failed = true
                }
            }.onFailure { err ->
                status = context.getString(R.string.spotify_import_failed, err.message.orEmpty())
                failed = true
            }
        }
    }

    val effectiveLanguage = resolveEffectiveLanguage(selectedLanguage, customLanguageInput)

    suspend fun ensurePlaylistAndAppend(songs: List<Song>): Result<Int> {
        val existing = createdPlaylist
        return if (existing == null) {
            val title = playlistTitle.trim().ifBlank { parsedPlaylist?.title ?: context.getString(R.string.new_playlist) }
            val created = onCreatePlaylist(title, privacy, songs)
            createdPlaylist = created
            onPlaylistCreated(created, songs.size)
            Result.success(songs.size)
        } else {
            onAppendSongs(existing.browseId, songs)
        }
    }

    fun startImport() {
        val parsed = parsedPlaylist
        if (parsed == null || parsed.tracks.isEmpty()) {
            status = context.getString(R.string.playlist_import_empty_parse)
            failed = true
            return
        }
        val finalTitle = playlistTitle.trim().ifBlank { parsed.title }
        working = true
        failed = false
        status = context.getString(R.string.spotify_import_matching, 0, parsed.tracks.size)
        scope.launch {
            try {
                val (songs, missed) = PlaylistFileImporter.resolveToSongs(
                    parsed.tracks,
                    effectiveLanguage,
                ) { done, total ->
                    status = context.getString(R.string.spotify_import_matching, done, total)
                }
                if (songs.isEmpty() && missed.isEmpty()) {
                    error(context.getString(R.string.playlist_import_none))
                }
                if (songs.isNotEmpty()) {
                    val created = onCreatePlaylist(finalTitle, privacy, songs)
                    createdPlaylist = created
                    onPlaylistCreated(created, songs.size)
                    if (missed.isEmpty()) {
                        working = false
                        onDismiss()
                        return@launch
                    }
                    status = null
                    unmatched = missed
                } else {
                    createdPlaylist = null
                    status = context.getString(R.string.playlist_import_zero_initial)
                    unmatched = missed
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = context.getString(R.string.spotify_import_failed, e.message.orEmpty())
                failed = true
            }
            working = false
        }
    }

    fun autoFindMissing() {
        val currentMissed = unmatched.orEmpty()
        if (currentMissed.isEmpty() || working) return
        working = true
        failed = false
        status = context.getString(R.string.playlist_import_auto_finding, 0, currentMissed.size)
        scope.launch {
            try {
                val (foundSongs, stillMissed) = PlaylistFileImporter.autoFindMissingTracks(
                    currentMissed,
                    effectiveLanguage,
                ) { done, total ->
                    status = context.getString(R.string.playlist_import_auto_finding, done, total)
                }
                if (foundSongs.isNotEmpty()) {
                    ensurePlaylistAndAppend(foundSongs).fold(
                        onSuccess = { added ->
                            val count = if (added > 0) added else foundSongs.size
                            recoveredCount += count
                            unmatched = stillMissed
                            status = if (count == 1) {
                                context.getString(R.string.playlist_import_recovered_one)
                            } else {
                                context.getString(R.string.playlist_import_recovered, count)
                            }
                        },
                        onFailure = { err ->
                            failed = true
                            status = context.getString(R.string.spotify_import_failed, err.message.orEmpty())
                        },
                    )
                } else {
                    status = context.getString(R.string.playlist_import_none_recovered)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
                status = context.getString(R.string.spotify_import_failed, e.message.orEmpty())
            }
            working = false
        }
    }

    AlertScaffold(hazeState = hazeState, onDismiss = { if (!working) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 19.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.playlist_import_title),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )

            val missed = unmatched
            if (missed != null) {
                MissingTracksRecoverySection(
                    missingTracks = missed,
                    trackTitle = { it.title },
                    trackArtist = { it.artist },
                    working = working,
                    status = status,
                    failed = failed,
                    recoveredCount = recoveredCount,
                    onAutoFindAll = ::autoFindMissing,
                    onSearchCandidates = { track, customQuery ->
                        PlaylistFileImporter.searchCandidates(
                            track = track,
                            customQuery = customQuery,
                            language = effectiveLanguage,
                        )
                    },
                    onPickCandidate = { track, song ->
                        ensurePlaylistAndAppend(listOf(song)).map {
                            recoveredCount += 1
                            unmatched = unmatched?.filterNot { it === track }
                            failed = false
                            status = context.getString(R.string.playlist_import_added_song, song.title)
                        }
                    },
                )
            } else {
                Text(
                    text = status ?: stringResource(
                        if (signedIn) R.string.playlist_import_description
                        else R.string.playlist_import_description_local,
                    ),
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                    color = when {
                        status == null -> MaterialTheme.colorScheme.onSurface
                        failed -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.primary
                    },
                    textAlign = TextAlign.Center,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(enabled = !working) {
                                documentPicker.launch(PLAYLIST_DOCUMENT_MIME_TYPES)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = pickedFileName ?: stringResource(R.string.playlist_import_choose_file),
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (fileContent != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(11.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .clickable(enabled = !working) {
                                    pickedFileName = null
                                    fileContent = null
                                    parsedPlaylist = null
                                    playlistTitle = ""
                                    status = null
                                    failed = false
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.clear),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (fileContent == null) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 84.dp, max = 132.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    ) {
                        if (pastedText.isEmpty()) {
                            Text(
                                text = stringResource(R.string.playlist_import_paste_hint),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            value = pastedText,
                            onValueChange = { next ->
                                pastedText = next
                                if (next.isBlank()) {
                                    parsedPlaylist = null
                                    playlistTitle = ""
                                } else {
                                    applyParsedContent(next, null)
                                }
                            },
                            enabled = !working,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onBackground,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                parsedPlaylist?.takeIf { it.tracks.isNotEmpty() }?.let { parsed ->
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(
                                R.string.playlist_import_detected,
                                parsed.format.displayName,
                                parsed.tracks.size,
                            ),
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.W600),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Text(
                        text = stringResource(R.string.playlist_import_title_label),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp, bottom = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    PillTextField(
                        value = playlistTitle,
                        onValueChange = { playlistTitle = it },
                        placeholder = stringResource(R.string.playlist_import_title_hint),
                        enabled = !working,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    )
                }

                ImportLanguageSelector(
                    selectedLanguage = selectedLanguage,
                    onSelectLanguage = { selectedLanguage = it },
                    customLanguageInput = customLanguageInput,
                    onCustomLanguageChange = { customLanguageInput = it },
                    enabled = !working,
                )

                if (signedIn) {
                    ImportPrivacySelector(
                        privacy = privacy,
                        onSelectPrivacy = { privacy = it },
                        enabled = !working,
                    )
                }
            }
        }
        AlertRule()
        if (unmatched != null) {
            AlertAction(
                label = stringResource(R.string.done),
                emphasised = true,
                onClick = onDismiss,
                enabled = !working,
            )
        } else {
            val canImport = (parsedPlaylist?.tracks?.isNotEmpty() == true) && !working
            AlertAction(
                label = stringResource(R.string.spotify_import_button),
                emphasised = true,
                onClick = ::startImport,
                enabled = canImport,
            )
            AlertRule()
            AlertAction(
                label = stringResource(R.string.cancel),
                emphasised = false,
                onClick = onDismiss,
                enabled = !working,
            )
        }
    }
}

@Composable
internal fun ImportLanguageSelector(
    selectedLanguage: String,
    onSelectLanguage: (String) -> Unit,
    customLanguageInput: String,
    onCustomLanguageChange: (String) -> Unit,
    enabled: Boolean,
) {
    Text(
        text = stringResource(R.string.spotify_import_language_preference),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        IMPORT_LANGUAGES.forEach { lang ->
            val selected = lang == selectedLanguage
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(percent = 50))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                    )
                    .clickable(enabled = enabled) {
                        onSelectLanguage(lang)
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = lang,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (selectedLanguage == "Manual / Other") {
        Spacer(Modifier.height(8.dp))
        PillTextField(
            value = customLanguageInput,
            onValueChange = onCustomLanguageChange,
            placeholder = stringResource(R.string.spotify_import_language_hint),
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
        )
    }
}

@Composable
internal fun ImportPrivacySelector(
    privacy: PlaylistPrivacy,
    onSelectPrivacy: (PlaylistPrivacy) -> Unit,
    enabled: Boolean,
) {
    Text(
        text = stringResource(R.string.who_can_see_it),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PlaylistPrivacy.entries.forEach { option ->
            val selected = option == privacy
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(percent = 50))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                    )
                    .clickable(enabled = enabled) { onSelectPrivacy(option) }
                    .padding(vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun <T> MissingTracksRecoverySection(
    missingTracks: List<T>,
    trackTitle: (T) -> String,
    trackArtist: (T) -> String,
    working: Boolean,
    status: String?,
    failed: Boolean,
    recoveredCount: Int,
    onAutoFindAll: () -> Unit,
    onSearchCandidates: suspend (track: T, customQuery: String?) -> List<Song>,
    onPickCandidate: suspend (track: T, song: Song) -> Result<Unit>,
) {
    val scope = rememberCoroutineScope()
    var expandedTrack by remember { mutableStateOf<T?>(null) }

    val summaryText = when {
        missingTracks.isEmpty() -> stringResource(R.string.playlist_import_all_recovered)
        status != null -> status
        else -> stringResource(R.string.spotify_import_unmatched, missingTracks.size)
    }

    Text(
        text = summaryText,
        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
        color = when {
            missingTracks.isEmpty() -> MaterialTheme.colorScheme.primary
            failed -> MaterialTheme.colorScheme.error
            status != null || recoveredCount > 0 -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.onSurface
        },
        textAlign = TextAlign.Center,
    )

    if (missingTracks.isNotEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(11.dp))
                .background(
                    MaterialTheme.colorScheme.primary.copy(alpha = if (working) 0.45f else 1f),
                )
                .clickable(enabled = !working, onClick = onAutoFindAll)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (working && status != null) {
                    status
                } else {
                    stringResource(R.string.playlist_import_auto_find, missingTracks.size)
                },
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            missingTracks.forEach { track ->
                val isExpanded = expandedTrack === track
                val title = trackTitle(track)
                val artist = trackArtist(track)

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.W500,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (artist.isNotBlank()) {
                                Text(
                                    text = artist,
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(percent = 50))
                                .background(MaterialTheme.colorScheme.surface)
                                .clickable(enabled = !working) {
                                    expandedTrack = if (isExpanded) null else track
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = stringResource(
                                    if (isExpanded) R.string.playlist_import_hide else R.string.playlist_import_find,
                                ),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    if (isExpanded) {
                        var query by remember(track) {
                            mutableStateOf(listOf(title, artist).filter { it.isNotBlank() }.joinToString(" "))
                        }
                        var searching by remember(track) { mutableStateOf(true) }
                        var candidates by remember(track) { mutableStateOf<List<Song>>(emptyList()) }
                        var searchError by remember(track) { mutableStateOf<String?>(null) }
                        var addingId by remember(track) { mutableStateOf<String?>(null) }

                        fun runCandidateSearch(custom: String?) {
                            searching = true
                            searchError = null
                            scope.launch {
                                try {
                                    candidates = onSearchCandidates(track, custom)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    searchError = e.message.orEmpty()
                                }
                                searching = false
                            }
                        }

                        LaunchedEffect(track) {
                            runCandidateSearch(null)
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                PillTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    placeholder = stringResource(R.string.playlist_import_search_hint),
                                    enabled = !searching && addingId == null,
                                    modifier = Modifier.weight(1f),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = {
                                        runCandidateSearch(query.trim().ifBlank { null })
                                    }),
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.primary)
                                        .clickable(enabled = !searching && addingId == null) {
                                            runCandidateSearch(query.trim().ifBlank { null })
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = stringResource(R.string.search),
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                }
                            }

                            when {
                                searching -> Text(
                                    text = stringResource(R.string.playlist_import_searching),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                searchError != null -> Text(
                                    text = searchError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.error,
                                )
                                candidates.isEmpty() -> Text(
                                    text = stringResource(R.string.playlist_import_no_candidates),
                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                else -> candidates.forEach { song ->
                                    val isAddingThis = addingId == song.videoId
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(enabled = addingId == null && !working) {
                                                addingId = song.videoId
                                                scope.launch {
                                                    onPickCandidate(track, song).fold(
                                                        onSuccess = { expandedTrack = null },
                                                        onFailure = { err -> searchError = err.message.orEmpty() },
                                                    )
                                                    addingId = null
                                                }
                                            }
                                            .padding(vertical = 4.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = song.title,
                                                style = MaterialTheme.typography.bodySmall.copy(
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.W500,
                                                ),
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val subtitle = buildString {
                                                append(song.artist)
                                                if (!song.durationText.isNullOrBlank()) {
                                                    if (isNotEmpty()) append(" · ")
                                                    append(song.durationText)
                                                }
                                            }
                                            if (subtitle.isNotBlank()) {
                                                Text(
                                                    text = subtitle,
                                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(percent = 50))
                                                .background(
                                                    MaterialTheme.colorScheme.primary.copy(
                                                        alpha = if (isAddingThis) 0.5f else 0.14f,
                                                    ),
                                                )
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = stringResource(R.string.playlist_import_add),
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.W600,
                                                ),
                                                color = MaterialTheme.colorScheme.primary,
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
}

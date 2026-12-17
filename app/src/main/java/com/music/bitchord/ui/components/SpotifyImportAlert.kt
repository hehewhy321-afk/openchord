package com.music.bitchord.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.SpotifyImportTrack
import com.music.bitchord.data.spotify.SpotifyImporter
import com.music.bitchord.ui.MainViewModel
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Paste a Spotify playlist link, match its songs on YouTube Music, keep the result.
 *
 * The same frosted card as the addon editor, rather than a Material dialog.
 * The "who can see it" row exists only for [signedIn]: it is a YouTube Music
 * setting, and a playlist kept on this device has no audience to choose.
 * Songs that matched nothing are listed once the playlist is made, instead of
 * being dropped without a word, with one-tap auto-find and manual candidate search.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun SpotifyImportAlert(
    hazeState: HazeState,
    signedIn: Boolean,
    onCreatePlaylist: suspend (title: String, privacy: PlaylistPrivacy, songs: List<Song>) -> MainViewModel.ImportedPlaylistResult,
    onAppendSongs: suspend (playlistId: String, songs: List<Song>) -> Result<Int>,
    onPlaylistCreated: (MainViewModel.ImportedPlaylistResult, initialSongCount: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf(PlaylistPrivacy.PRIVATE) }
    var selectedLanguage by remember { mutableStateOf("No Preference") }
    var customLanguageInput by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var unmatched by remember { mutableStateOf<List<SpotifyImportTrack>?>(null) }
    var playlistName by remember { mutableStateOf("") }
    var createdPlaylist by remember { mutableStateOf<MainViewModel.ImportedPlaylistResult?>(null) }
    var recoveredCount by remember { mutableIntStateOf(0) }

    val effectiveLanguage = resolveEffectiveLanguage(selectedLanguage, customLanguageInput)

    suspend fun ensurePlaylistAndAppend(songs: List<Song>): Result<Int> {
        val existing = createdPlaylist
        return if (existing == null) {
            val title = playlistName.ifBlank { context.getString(R.string.new_playlist) }
            val created = onCreatePlaylist(title, privacy, songs)
            createdPlaylist = created
            onPlaylistCreated(created, songs.size)
            Result.success(songs.size)
        } else {
            onAppendSongs(existing.browseId, songs)
        }
    }

    fun start() {
        val id = SpotifyImporter.extractPlaylistId(link)
        if (id == null) {
            status = context.getString(R.string.spotify_import_invalid)
            failed = true
            return
        }
        working = true
        failed = false
        status = context.getString(R.string.spotify_import_fetching)
        scope.launch {
            try {
                val (name, tracks) = SpotifyImporter.fetchPlaylistTracks(id)
                playlistName = name
                val (songs, missed) = SpotifyImporter.resolveToSongs(tracks, effectiveLanguage) { done, total ->
                    status = context.getString(R.string.spotify_import_matching, done, total)
                }
                if (songs.isEmpty() && missed.isEmpty()) {
                    error(context.getString(R.string.spotify_import_none))
                }
                if (songs.isNotEmpty()) {
                    val created = onCreatePlaylist(name, privacy, songs)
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
                val (foundSongs, stillMissed) = SpotifyImporter.autoFindMissingTracks(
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
                text = stringResource(R.string.spotify_import_title),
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
                        SpotifyImporter.searchCandidates(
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
                        if (signedIn) R.string.spotify_import_description
                        else R.string.spotify_import_description_local,
                    ),
                    modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                    color = when {
                        status == null -> MaterialTheme.colorScheme.onSurface
                        failed -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.primary
                    },
                    textAlign = TextAlign.Center,
                )
                PillTextField(
                    value = link,
                    onValueChange = {
                        link = it
                        if (failed) {
                            status = null
                            failed = false
                        }
                    },
                    placeholder = stringResource(R.string.spotify_import_hint),
                    enabled = !working,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (link.isNotBlank() && !working) start() }),
                )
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
            AlertAction(
                label = stringResource(R.string.spotify_import_button),
                emphasised = true,
                onClick = ::start,
                enabled = link.isNotBlank() && !working,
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

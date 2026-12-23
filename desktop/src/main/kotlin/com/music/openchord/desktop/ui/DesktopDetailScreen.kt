package com.music.openchord.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import com.music.bitchord.ui.components.ShelfRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.bitchord.connect.parseConnectDurationMs
import com.music.bitchord.data.appearance.PlaylistStyle
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.HEADER_ART_PX
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.LocalMinimalPlayerMode
import com.music.bitchord.ui.components.LocalPlaylistStyle
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.coverCornerShape
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.icons.OpenChordLikeFilled
import com.music.bitchord.ui.icons.OpenChordLikeIcon
import com.music.bitchord.ui.icons.OpenChordLikeOutlined
import com.music.bitchord.ui.screens.MoodGenrePlaylistsScreen
import com.music.openchord.desktop.DesktopDetailPage
import com.music.openchord.desktop.platform.DesktopLocalPlaylist

private enum class DetailTrackSort(val label: String) {
    DEFAULT("Default"),
    TITLE("Title"),
    ARTIST("Artist"),
    DURATION("Duration"),
}

/**
 * Detail view for Album, Playlist, Mix, Artist, Mood/Genre category, or Library shelf grid.
 */
@Composable
fun DesktopDetailScreen(
    page: DesktopDetailPage,
    currentSong: Song?,
    isPlaying: Boolean,
    likedOverrides: Map<String, LikeStatus>,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onShuffleAll: (List<Song>) -> Unit,
    onAddAllToQueue: (List<Song>) -> Unit,
    onPlaySongAt: (List<Song>, Int) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onToggleLike: (Song) -> Unit,
    onLoadMore: () -> Unit,
    onShelfItemClick: (ShelfItem, HomeShelf?) -> Unit,
    downloadedIds: Set<String> = emptySet(),
    downloadProgress: Map<String, Float> = emptyMap(),
    onDownloadAll: (List<Song>) -> Unit = {},
    onDownloadSong: (Song) -> Unit = {},
    onCancelDownload: (String) -> Unit = {},
    onRemoveDownload: (String) -> Unit = {},
    onRenameLocalPlaylist: (String, String) -> Unit = { _, _ -> },
    onDeleteLocalPlaylist: (String) -> Unit = {},
    onRemoveFromLocalPlaylist: (String, Song) -> Unit = { _, _ -> },
    onTextInputFocusChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val minimalMode = LocalMinimalPlayerMode.current
    val isLocalPlaylist = DesktopLocalPlaylist.isLocalBrowseId(page.browseId)
    var renameDialogOpen by remember(page.browseId) { mutableStateOf(false) }
    var deleteDialogOpen by remember(page.browseId) { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxSize()) {
        if (!minimalMode) {
            DetailTopBar(
                title = page.title,
                typeLabel = detailTypeLabel(page),
                onBack = onBack,
            )
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
        }

        val moodShelves = page.moodShelves
        val gridItems = page.gridItems
        when {
            moodShelves != null -> {
                val listState = rememberLazyListState()
                MoodGenrePlaylistsScreen(
                    title = page.title,
                    state = moodShelves,
                    listState = listState,
                    onItemClick = { item -> onShelfItemClick(item, null) },
                    onRetry = onRetry,
                    contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }

            gridItems != null -> {
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    val cols = ((maxWidth - PAGE_GUTTER * 2) / 176.dp).toInt().coerceIn(2, 6)
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(cols),
                        contentPadding = PaddingValues(horizontal = PAGE_GUTTER, vertical = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(gridItems, key = { it.browseId ?: it.videoId ?: it.title }) { item ->
                            ShelfCardTile(
                                item = item,
                                onClick = { onShelfItemClick(item, null) },
                            )
                        }
                    }
                }
            }

            else -> {
                val listState = rememberLazyListState()
                DetailSongsBody(
                    page = page,
                    listState = listState,
                    currentSong = currentSong,
                    isPlaying = isPlaying,
                    likedOverrides = likedOverrides,
                    downloadedIds = downloadedIds,
                    downloadProgress = downloadProgress,
                    onRetry = onRetry,
                    onPlayAll = onPlayAll,
                    onShuffleAll = onShuffleAll,
                    onAddAllToQueue = onAddAllToQueue,
                    onDownloadAll = onDownloadAll,
                    onPlaySongAt = onPlaySongAt,
                    onPlayNext = onPlayNext,
                    onAddToQueue = onAddToQueue,
                    onToggleLike = onToggleLike,
                    onDownloadSong = onDownloadSong,
                    onCancelDownload = onCancelDownload,
                    onRemoveDownload = onRemoveDownload,
                    isLocalPlaylist = isLocalPlaylist,
                    onOpenRename = { renameDialogOpen = true },
                    onOpenDelete = { deleteDialogOpen = true },
                    onRemoveFromLocalPlaylist = { song -> onRemoveFromLocalPlaylist(page.browseId, song) },
                    onTextInputFocusChanged = onTextInputFocusChanged,
                    onLoadMore = onLoadMore,
                    onShelfItemClick = onShelfItemClick,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }

    if (renameDialogOpen) {
        var draftTitle by remember(page.title) { mutableStateOf(page.title) }
        AlertDialog(
            onDismissRequest = {
                onTextInputFocusChanged(false)
                renameDialogOpen = false
            },
            title = { Text("Rename Playlist") },
            text = {
                OutlinedTextField(
                    value = draftTitle,
                    onValueChange = { draftTitle = it },
                    singleLine = true,
                    label = { Text("Playlist name") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = draftTitle.trim()
                        if (trimmed.isNotEmpty()) {
                            onRenameLocalPlaylist(page.browseId, trimmed)
                        }
                        onTextInputFocusChanged(false)
                        renameDialogOpen = false
                    },
                    enabled = draftTitle.trim().isNotEmpty(),
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        onTextInputFocusChanged(false)
                        renameDialogOpen = false
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    if (deleteDialogOpen) {
        AlertDialog(
            onDismissRequest = { deleteDialogOpen = false },
            title = { Text("Delete Local Playlist?") },
            text = {
                Text("\"${page.title}\" will be removed from your local playlists on this device.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        deleteDialogOpen = false
                        onDeleteLocalPlaylist(page.browseId)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteDialogOpen = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun DetailTopBar(
    title: String,
    typeLabel: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = typeLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DetailSongsBody(
    page: DesktopDetailPage,
    listState: LazyListState,
    currentSong: Song?,
    isPlaying: Boolean,
    likedOverrides: Map<String, LikeStatus>,
    downloadedIds: Set<String>,
    downloadProgress: Map<String, Float>,
    onRetry: () -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onShuffleAll: (List<Song>) -> Unit,
    onAddAllToQueue: (List<Song>) -> Unit,
    onDownloadAll: (List<Song>) -> Unit,
    onPlaySongAt: (List<Song>, Int) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onToggleLike: (Song) -> Unit,
    onDownloadSong: (Song) -> Unit,
    onCancelDownload: (String) -> Unit,
    onRemoveDownload: (String) -> Unit,
    isLocalPlaylist: Boolean = false,
    onOpenRename: () -> Unit = {},
    onOpenDelete: () -> Unit = {},
    onRemoveFromLocalPlaylist: (Song) -> Unit = {},
    onTextInputFocusChanged: (Boolean) -> Unit = {},
    onLoadMore: () -> Unit,
    onShelfItemClick: (ShelfItem, HomeShelf?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val loadedSongs = (page.songs as? UiState.Success)?.data.orEmpty()
    var filterQuery by remember(page.browseId) { mutableStateOf("") }
    var sortOrder by remember(page.browseId) { mutableStateOf(DetailTrackSort.DEFAULT) }
    val displayedSongs = remember(loadedSongs, filterQuery, sortOrder) {
        val needle = filterQuery.trim().lowercase()
        val filtered = if (needle.isEmpty()) {
            loadedSongs
        } else {
            loadedSongs.filter { song ->
                song.title.lowercase().contains(needle) ||
                    song.artist.lowercase().contains(needle)
            }
        }
        when (sortOrder) {
            DetailTrackSort.DEFAULT -> filtered
            DetailTrackSort.TITLE -> filtered.sortedBy { it.title.lowercase() }
            DetailTrackSort.ARTIST -> filtered.sortedBy { it.artist.lowercase() }
            DetailTrackSort.DURATION -> filtered.sortedBy { it.durationText?.let(::parseConnectDurationMs) ?: Long.MAX_VALUE }
        }
    }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = PAGE_GUTTER, vertical = 18.dp),
        modifier = modifier,
    ) {
        item(key = "header") {
            DetailHeader(
                page = page,
                songs = displayedSongs.ifEmpty { loadedSongs },
                downloadedIds = downloadedIds,
                isLocalPlaylist = isLocalPlaylist,
                onPlayAll = { onPlayAll(displayedSongs) },
                onShuffleAll = { onShuffleAll(displayedSongs) },
                onAddAllToQueue = { onAddAllToQueue(displayedSongs) },
                onDownloadAll = { onDownloadAll(loadedSongs) },
                onOpenRename = onOpenRename,
                onOpenDelete = onOpenDelete,
            )
            if (loadedSongs.size > 1) {
                Spacer(Modifier.height(14.dp))
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        placeholder = { Text("Filter tracks…") },
                        singleLine = true,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        trailingIcon = if (filterQuery.isNotEmpty()) {
                            {
                                IconButton(onClick = { filterQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear filter",
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        } else null,
                        modifier = Modifier
                            .widthIn(min = 220.dp, max = 340.dp)
                            .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DetailTrackSort.entries.forEach { option ->
                            FilterChip(
                                selected = sortOrder == option,
                                onClick = { sortOrder = option },
                                label = { Text(option.label) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        when (val state = page.songs) {
            UiState.Loading -> {
                item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            is UiState.Error -> {
                item(key = "error") {
                    MessageState(
                        message = state.message,
                        actionLabel = "Retry",
                        onAction = onRetry,
                    )
                }
            }

            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    item(key = "empty") {
                        MessageState(
                            message = if (isLocalPlaylist) {
                                "No tracks in this playlist yet."
                            } else {
                                "No tracks here"
                            },
                        )
                    }
                } else if (displayedSongs.isEmpty()) {
                    item(key = "empty-filtered") {
                        MessageState(
                            message = "No tracks match \"$filterQuery\"",
                            actionLabel = "Clear Filter",
                            onAction = { filterQuery = "" },
                        )
                    }
                }
                itemsIndexed(
                    items = displayedSongs,
                    key = { index, song -> "${index}:${song.videoId}" },
                ) { index, song ->
                    val isCurrent = currentSong?.videoId == song.videoId
                    val isLiked = likedOverrides[song.videoId] == LikeStatus.LIKE
                    val isDeviceLocal = song.localPath != null || song.videoId.startsWith("local:")
                    DetailTrackRow(
                        index = index + 1,
                        song = song,
                        showArtwork = page.type != BrowseType.ALBUM,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && isPlaying,
                        isLiked = isLiked,
                        canDownload = !isDeviceLocal,
                        isDownloaded = song.videoId in downloadedIds,
                        downloadProgress = downloadProgress[song.videoId],
                        onPlay = { onPlaySongAt(displayedSongs, index) },
                        onPlayNext = { onPlayNext(song) },
                        onAddToQueue = { onAddToQueue(song) },
                        onToggleLike = { onToggleLike(song) },
                        onDownload = { onDownloadSong(song) },
                        onCancelDownload = { onCancelDownload(song.videoId) },
                        onRemoveDownload = { onRemoveDownload(song.videoId) },
                        canRemoveFromPlaylist = isLocalPlaylist,
                        onRemoveFromPlaylist = { onRemoveFromLocalPlaylist(song) },
                    )
                    if (index < displayedSongs.lastIndex) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
                        )
                    }
                }

                if (page.continuation != null) {
                    item(key = "load-more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            OutlinedButton(
                                onClick = onLoadMore,
                                enabled = !page.loadingMore,
                            ) {
                                if (page.loadingMore) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Loading…")
                                } else {
                                    Text("Load More")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (page.sections.isNotEmpty()) {
            page.sections.forEach { shelf ->
                item(key = "section:${shelf.title}") {
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = shelf.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(10.dp))
                    ShelfRow(
                        contentPadding = PaddingValues(0.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(shelf.items, key = { it.browseId ?: it.videoId ?: it.title }) { item ->
                            ShelfCardTile(
                                item = item,
                                onClick = { onShelfItemClick(item, shelf) },
                                modifier = Modifier.width(156.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailHeader(
    page: DesktopDetailPage,
    songs: List<Song>,
    downloadedIds: Set<String>,
    isLocalPlaylist: Boolean = false,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit,
    onAddAllToQueue: () -> Unit,
    onDownloadAll: () -> Unit,
    onOpenRename: () -> Unit = {},
    onOpenDelete: () -> Unit = {},
) {
    val playlistStyle = LocalPlaylistStyle.current
    val artShape = if (page.type == BrowseType.ARTIST) CircleShape else coverCornerShape(14.dp)
    val downloadableSongs = remember(songs) {
        songs.filterNot { it.localPath != null || it.videoId.startsWith("local:") }
    }
    val allDownloaded = downloadableSongs.isNotEmpty() && downloadableSongs.all { it.videoId in downloadedIds }

    val actionsBlock: @Composable () -> Unit = {
        if (songs.isNotEmpty() || isLocalPlaylist) {
            FlowRow(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (songs.isNotEmpty()) {
                    Button(onClick = onPlayAll) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Play All")
                    }
                    OutlinedButton(onClick = onShuffleAll) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Shuffle")
                    }
                    OutlinedButton(onClick = onAddAllToQueue) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Add to Queue")
                    }
                    if (downloadableSongs.isNotEmpty()) {
                        OutlinedButton(
                            onClick = onDownloadAll,
                            enabled = !allDownloaded,
                        ) {
                            Icon(
                                imageVector = if (allDownloaded) Icons.Rounded.DownloadDone else BitChordIcons.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (allDownloaded) "Downloaded" else "Download All")
                        }
                    }
                }
                if (isLocalPlaylist) {
                    OutlinedButton(onClick = onOpenRename) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Rename")
                    }
                    OutlinedButton(onClick = onOpenDelete) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Delete")
                    }
                }
            }
        }
    }

    val headerMeta: @Composable (Modifier) -> Unit = { metaModifier ->
        Column(
            modifier = metaModifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = page.title,
                style = if (playlistStyle == PlaylistStyle.MINIMAL) {
                    MaterialTheme.typography.titleLarge
                } else {
                    MaterialTheme.typography.headlineMedium
                },
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            page.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            page.description?.takeIf { it.isNotBlank() && playlistStyle != PlaylistStyle.MINIMAL }?.let { desc ->
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            actionsBlock()
        }
    }

    val coverSize = when (playlistStyle) {
        PlaylistStyle.MINIMAL -> 88.dp
        PlaylistStyle.FLOW -> 168.dp
        PlaylistStyle.CLASSIC -> 156.dp
    }

    val artworkBox: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(coverSize)
                .clip(artShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outline, artShape),
            contentAlignment = Alignment.Center,
        ) {
            if (page.thumbnailUrl != null) {
                AsyncImage(
                    model = page.thumbnailUrl.artworkAt(HEADER_ART_PX),
                    contentDescription = page.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = BitChordIcons.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(if (playlistStyle == PlaylistStyle.MINIMAL) 30.dp else 44.dp),
                )
            }
        }
    }

    when (playlistStyle) {
        PlaylistStyle.FLOW -> {
            Surface(
                shape = coverCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (page.thumbnailUrl != null) {
                        AsyncImage(
                            model = page.thumbnailUrl.artworkAt(HEADER_ART_PX),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .matchParentSize()
                                .alpha(0.18f),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                                    ),
                                ),
                            ),
                    )
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                        if (maxWidth < 560.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                artworkBox()
                                headerMeta(Modifier.fillMaxWidth())
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                artworkBox()
                                headerMeta(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        PlaylistStyle.MINIMAL -> {
            Surface(
                shape = coverCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth().widthIn(max = 1040.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    artworkBox()
                    headerMeta(Modifier.weight(1f))
                }
            }
        }

        PlaylistStyle.CLASSIC -> {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                if (maxWidth < 560.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        artworkBox()
                        headerMeta(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        artworkBox()
                        headerMeta(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailTrackRow(
    index: Int,
    song: Song,
    showArtwork: Boolean,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    canDownload: Boolean,
    isDownloaded: Boolean,
    downloadProgress: Float?,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
    canRemoveFromPlaylist: Boolean = false,
    onRemoveFromPlaylist: () -> Unit = {},
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val rowArtShape = coverCornerShape(6.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (isCurrent) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.background,
            )
            .clickable(onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showArtwork) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(rowArtShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (song.thumbnailUrl != null) {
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
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        } else {
            Text(
                text = if (isCurrent && isPlaying) "▶" else index.toString(),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                color = if (isCurrent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(28.dp),
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isCurrent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        song.durationText?.takeIf { it.isNotBlank() }?.let { duration ->
            Text(
                text = duration,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (canDownload) {
            when {
                downloadProgress != null -> {
                    IconButton(onClick = onCancelDownload, modifier = Modifier.size(32.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                progress = { downloadProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Cancel Download",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                    }
                }
                isDownloaded -> {
                    IconButton(onClick = onRemoveDownload, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DownloadDone,
                            contentDescription = "Remove Download",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                else -> {
                    IconButton(onClick = onDownload, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = BitChordIcons.Download,
                            contentDescription = "Download Track",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        IconButton(onClick = onToggleLike, modifier = Modifier.size(32.dp)) {
            OpenChordLikeIcon(
                isLiked = isLiked,
                contentDescription = if (isLiked) "Unlike" else "Like",
                tint = if (isLiked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }

        Box {
            IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track actions",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Play") },
                    leadingIcon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onPlay()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Play Next") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Add to Queue") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null) },
                    onClick = {
                        menuExpanded = false
                        onAddToQueue()
                    },
                )
                if (canDownload) {
                    when {
                        downloadProgress != null -> DropdownMenuItem(
                            text = { Text("Cancel Download") },
                            leadingIcon = { Icon(Icons.Rounded.Close, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onCancelDownload()
                            },
                        )
                        isDownloaded -> DropdownMenuItem(
                            text = { Text("Remove Download") },
                            leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onRemoveDownload()
                            },
                        )
                        else -> DropdownMenuItem(
                            text = { Text("Download") },
                            leadingIcon = { Icon(BitChordIcons.Download, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onDownload()
                            },
                        )
                    }
                }
                DropdownMenuItem(
                    text = { Text(if (isLiked) "Remove Like" else "Like") },
                    leadingIcon = {
                        Icon(
                            if (isLiked) OpenChordLikeFilled else OpenChordLikeOutlined,
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onToggleLike()
                    },
                )
                if (canRemoveFromPlaylist) {
                    DropdownMenuItem(
                        text = { Text("Remove from playlist") },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = null,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onRemoveFromPlaylist()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ShelfCardTile(
    item: ShelfItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = coverCornerShape(10.dp)
    Column(
        modifier = modifier
            .clip(cardShape)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (item.thumbnailUrl != null) {
                AsyncImage(
                    model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = BitChordIcons.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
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
}

private fun detailTypeLabel(page: DesktopDetailPage): String = when {
    page.moodShelves != null -> "Mood & Genre"
    page.gridItems != null -> "Collection"
    page.type == BrowseType.ALBUM -> "Album"
    page.type == BrowseType.ARTIST -> "Artist"
    page.type == BrowseType.PLAYLIST ->
        if (page.browseId.startsWith("RD") || page.title.contains("Mix", ignoreCase = true)) "Mix" else "Playlist"
    else -> "Browse"
}

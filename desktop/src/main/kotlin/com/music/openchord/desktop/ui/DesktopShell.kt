package com.music.openchord.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.toSong
import com.music.bitchord.ui.LocalPullToRefreshEnabled
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.screens.HomeScreen
import com.music.bitchord.ui.screens.SearchScreen
import com.music.openchord.desktop.DesktopAppInfo
import com.music.openchord.desktop.DesktopTab
import com.music.openchord.desktop.DesktopViewModel

private val DesktopDarkColors = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    secondary = Color(0xFFFA2D48),
    onSecondary = Color.White,
    background = Color(0xFF0A0A0C),
    onBackground = Color.White,
    surface = Color(0xFF111114),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1C1C21),
    onSurfaceVariant = Color(0xFF9A9AA3),
    outline = Color(0xFF2C2C32),
    error = Color(0xFFFF5A5F),
    onError = Color.White,
)

/**
 * Root Compose Desktop shell providing dark theme, disabled pull-to-refresh,
 * left navigation rail (Home / Search), missing-mpv & error banners, shared screens,
 * snackbar messages, and the bottom [DesktopPlayerBar].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesktopShell(
    viewModel: DesktopViewModel,
    searchFocusRequester: FocusRequester,
    searchFocusRequestCount: Int,
    onSearchFieldFocusChanged: (Boolean) -> Unit,
) {
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val homeRefreshing by viewModel.homeRefreshing.collectAsStateWithLifecycle()
    val homeLoadingMore by viewModel.homeLoadingMore.collectAsStateWithLifecycle()

    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val searchLoadingMore by viewModel.searchLoadingMore.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val typeaheadResults by viewModel.typeaheadResults.collectAsStateWithLifecycle()
    val searchScrollReset by viewModel.searchScrollReset.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()

    val currentSong by viewModel.currentSong.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val likedOverrides by viewModel.likedOverrides.collectAsStateWithLifecycle()
    val mpvMissing by viewModel.mpvMissing.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val homeListState = rememberLazyListState()
    val searchListState = rememberLazyListState()
    val homePullState = rememberPullToRefreshState()

    var pendingSearchFocus by remember { mutableStateOf(false) }
    LaunchedEffect(searchFocusRequestCount) {
        if (searchFocusRequestCount > 0) {
            pendingSearchFocus = true
        }
    }
    LaunchedEffect(activeTab, pendingSearchFocus) {
        if (activeTab == DesktopTab.SEARCH && pendingSearchFocus) {
            runCatching { searchFocusRequester.requestFocus() }
            pendingSearchFocus = false
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    MaterialTheme(colorScheme = DesktopDarkColors) {
        CompositionLocalProvider(LocalPullToRefreshEnabled provides false) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (mpvMissing) {
                        StatusBanner(
                            message = "mpv binary not found. Install mpv on PATH or place mpv in app/bin to enable playback.",
                            isError = true,
                            onDismiss = null,
                        )
                    } else if (!errorBanner.isNullOrBlank()) {
                        StatusBanner(
                            message = errorBanner!!,
                            isError = false,
                            onDismiss = viewModel::dismissError,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            Text(
                                text = DesktopAppInfo.APP_NAME,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                            )
                            NavigationRailItem(
                                selected = activeTab == DesktopTab.HOME,
                                onClick = {
                                    onSearchFieldFocusChanged(false)
                                    viewModel.selectTab(DesktopTab.HOME)
                                },
                                icon = {
                                    Icon(
                                        imageVector = BitChordIcons.Home,
                                        contentDescription = "Home",
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                label = { Text("Home") },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                            NavigationRailItem(
                                selected = activeTab == DesktopTab.SEARCH,
                                onClick = {
                                    viewModel.selectTab(DesktopTab.SEARCH)
                                    pendingSearchFocus = true
                                },
                                icon = {
                                    Icon(
                                        imageVector = BitChordIcons.TabSearch,
                                        contentDescription = "Search",
                                        modifier = Modifier.size(22.dp),
                                    )
                                },
                                label = { Text("Search") },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimary,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                            )
                        }

                        VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.background),
                        ) {
                            when (activeTab) {
                                DesktopTab.HOME -> {
                                    HomeScreen(
                                        state = homeState,
                                        listState = homeListState,
                                        onItemClick = { item, shelfTitle ->
                                            val shelves = (homeState as? UiState.Success)?.data.orEmpty()
                                            val shelf = shelves.firstOrNull { it.title == shelfTitle }
                                            if (item.videoId != null && shelf != null) {
                                                viewModel.playShelfItem(item, shelf)
                                            } else {
                                                viewModel.showMessage(
                                                    "\"${item.title}\" detail pages arrive in Milestone 2",
                                                )
                                            }
                                        },
                                        onRetry = viewModel::loadHome,
                                        refreshing = homeRefreshing,
                                        onRefresh = viewModel::refreshHome,
                                        pullState = homePullState,
                                        contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
                                        title = null,
                                        signedIn = true,
                                        onSignIn = null,
                                        onLoadMore = viewModel::loadMoreHome,
                                        loadingMore = homeLoadingMore,
                                        currentSong = currentSong,
                                        isPlaying = playbackState.isPlaying,
                                    )
                                }

                                DesktopTab.SEARCH -> {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        SearchField(
                                            query = query,
                                            onQueryChange = viewModel::onQueryChange,
                                            onSubmit = viewModel::submitSearch,
                                            focusRequester = searchFocusRequester,
                                            modifier = Modifier
                                                .padding(
                                                    start = PAGE_GUTTER,
                                                    end = PAGE_GUTTER,
                                                    top = 14.dp,
                                                    bottom = 8.dp,
                                                )
                                                .onFocusChanged { focusState ->
                                                    onSearchFieldFocusChanged(focusState.hasFocus)
                                                },
                                        )
                                        SearchScreen(
                                            query = query,
                                            onQueryChange = viewModel::onQueryChange,
                                            filter = filter,
                                            currentSong = currentSong,
                                            isPlaying = playbackState.isPlaying,
                                            onFilterChange = viewModel::onFilterChange,
                                            results = searchResults,
                                            loadingMore = searchLoadingMore,
                                            onLoadMore = viewModel::loadMoreSearchResults,
                                            listState = searchListState,
                                            scrollResetTrigger = searchScrollReset,
                                            focusRequested = false,
                                            onFocusHandled = {},
                                            onSongClick = { songs, index ->
                                                songs.getOrNull(index)?.let { clicked ->
                                                    viewModel.recordSearchEntity(
                                                        SearchHistoryEntity(
                                                            id = clicked.videoId,
                                                            title = clicked.title,
                                                            subtitle = clicked.artist,
                                                            artworkUrl = clicked.thumbnailUrl,
                                                            entityType = EntityType.TRACK,
                                                        ),
                                                    )
                                                }
                                                viewModel.playQueue(
                                                    songs.map {
                                                        it.copy(
                                                            playbackSource = "Search",
                                                            playbackSourceType = PlaybackSourceType.SEARCH,
                                                        )
                                                    },
                                                    index,
                                                )
                                            },
                                            onSongLongPress = { song -> viewModel.enqueueNext(song) },
                                            onSongSwipe = { song -> viewModel.enqueueNext(song) },
                                            onTopResultPlay = { song ->
                                                viewModel.recordSearchEntity(
                                                    SearchHistoryEntity(
                                                        id = song.videoId,
                                                        title = song.title,
                                                        subtitle = song.artist,
                                                        artworkUrl = song.thumbnailUrl,
                                                        entityType = EntityType.TRACK,
                                                    ),
                                                )
                                                viewModel.playSong(song)
                                            },
                                            onTopResultPlaylist = {
                                                viewModel.showMessage("Playlists arrive in Milestone 2")
                                            },
                                            onBrowseClick = { item ->
                                                viewModel.showMessage(
                                                    "\"${item.title}\" detail pages arrive in Milestone 2",
                                                )
                                            },
                                            history = searchHistory,
                                            suggestions = suggestions,
                                            typeaheadResults = typeaheadResults,
                                            onSubmit = viewModel::submitSearch,
                                            onSuggestionClick = viewModel::searchFor,
                                            onHistoryClick = { entity ->
                                                val song = entity.toSong()
                                                if (song != null) {
                                                    viewModel.playSong(song)
                                                } else {
                                                    viewModel.searchFor(entity.title)
                                                }
                                            },
                                            onHistoryRemove = viewModel::removeSearchHistory,
                                            onHistoryClear = viewModel::clearSearchHistory,
                                            contentPadding = PaddingValues(bottom = 16.dp),
                                            topPadding = 0.dp,
                                            showField = false,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    val isLiked = currentSong?.videoId?.let { likedOverrides[it] == LikeStatus.LIKE } == true
                    DesktopPlayerBar(
                        currentSong = currentSong,
                        playbackState = playbackState,
                        isLiked = isLiked,
                        onToggleLike = { currentSong?.let(viewModel::toggleLike) },
                        onPrevious = viewModel::previous,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onNext = viewModel::next,
                        onSeekMs = viewModel::seekToMs,
                        onVolumeChange = viewModel::setVolume,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusBanner(
    message: String,
    isError: Boolean,
    onDismiss: (() -> Unit)?,
) {
    val containerColor = if (isError) {
        MaterialTheme.colorScheme.error.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (isError) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor,
                modifier = Modifier.weight(1f),
            )
            if (onDismiss != null) {
                TextButton(onClick = onDismiss) {
                    Text("Dismiss", color = contentColor)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss",
                        tint = contentColor,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

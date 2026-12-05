package com.music.openchord.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.Account
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.toSong
import com.music.bitchord.ui.LocalPullToRefreshEnabled
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.opendeck.AppearancePickerRequest
import com.music.bitchord.ui.player.NowPlayingScreen
import com.music.bitchord.ui.player.RepeatModes
import com.music.bitchord.ui.screens.ExploreScreen
import com.music.bitchord.ui.screens.HomeScreen
import com.music.bitchord.ui.screens.LibraryLink
import com.music.bitchord.ui.screens.LibraryScreen
import com.music.bitchord.ui.screens.MixesScreen
import com.music.bitchord.ui.screens.SearchScreen
import com.music.openchord.desktop.DesktopAppIcon
import com.music.openchord.desktop.DesktopAppInfo
import com.music.openchord.desktop.DesktopTab
import com.music.openchord.desktop.DesktopViewModel
import com.music.openchord.desktop.auth.DesktopAccountSession
import com.music.openchord.desktop.auth.DesktopSignInDialog
import com.music.openchord.desktop.os.DesktopFilePicker
import com.music.openchord.desktop.os.TrayController
import com.music.openchord.desktop.platform.DesktopUpdateInfo
import java.awt.Desktop
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
 * left navigation rail (Home, Explore, Mixes, Library, Search, Local, Appearance, Account),
 * detail stack, full-screen [NowPlayingScreen], sign-in & appearance dialogs,
 * missing-mpv & error banners, snackbar messages, and the bottom [DesktopPlayerBar].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DesktopShell(
    viewModel: DesktopViewModel,
    searchFocusRequester: FocusRequester,
    searchFocusRequestCount: Int,
    onTextInputFocusChanged: (Boolean) -> Unit,
) {
    val activeTab by viewModel.activeTab.collectAsStateWithLifecycle()
    val detailStack by viewModel.detailStack.collectAsStateWithLifecycle()

    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val account by viewModel.account.collectAsStateWithLifecycle()
    val accountSessions by viewModel.accountSessions.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()

    val homeState by viewModel.homeState.collectAsStateWithLifecycle()
    val homeRefreshing by viewModel.homeRefreshing.collectAsStateWithLifecycle()
    val homeLoadingMore by viewModel.homeLoadingMore.collectAsStateWithLifecycle()

    val exploreState by viewModel.exploreState.collectAsStateWithLifecycle()
    val exploreRefreshing by viewModel.exploreRefreshing.collectAsStateWithLifecycle()

    val mixesState by viewModel.mixesState.collectAsStateWithLifecycle()
    val mixesRefreshing by viewModel.mixesRefreshing.collectAsStateWithLifecycle()

    val libraryState by viewModel.libraryState.collectAsStateWithLifecycle()
    val libraryRefreshing by viewModel.libraryRefreshing.collectAsStateWithLifecycle()

    val localFolders by viewModel.localFolders.collectAsStateWithLifecycle()
    val localSongs by viewModel.localSongs.collectAsStateWithLifecycle()
    val localScanning by viewModel.localScanning.collectAsStateWithLifecycle()

    val webdavUrl by viewModel.settings.webdavUrl.collectAsStateWithLifecycle()
    val webdavUsername by viewModel.settings.webdavUsername.collectAsStateWithLifecycle()
    val webdavPassword by viewModel.settings.webdavPassword.collectAsStateWithLifecycle()
    val webdavSongs by viewModel.webdavSongs.collectAsStateWithLifecycle()
    val webdavLoading by viewModel.webdavLoading.collectAsStateWithLifecycle()
    val webdavError by viewModel.webdavError.collectAsStateWithLifecycle()

    val smbHost by viewModel.settings.smbHost.collectAsStateWithLifecycle()
    val smbShare by viewModel.settings.smbShare.collectAsStateWithLifecycle()
    val smbBasePath by viewModel.settings.smbBasePath.collectAsStateWithLifecycle()
    val smbUsername by viewModel.settings.smbUsername.collectAsStateWithLifecycle()
    val smbPassword by viewModel.settings.smbPassword.collectAsStateWithLifecycle()
    val smbSongs by viewModel.smbSongs.collectAsStateWithLifecycle()
    val smbLoading by viewModel.smbLoading.collectAsStateWithLifecycle()
    val smbError by viewModel.smbError.collectAsStateWithLifecycle()

    val party by viewModel.party.collectAsStateWithLifecycle()
    val partyConnectionState by viewModel.partyConnectionState.collectAsStateWithLifecycle()
    val partyServerUrl by viewModel.partyServerUrl.collectAsStateWithLifecycle()
    val partyLastError by viewModel.partyLastError.collectAsStateWithLifecycle()
    val partyClockSynced by viewModel.partyClockSynced.collectAsStateWithLifecycle()
    val partyRoundTripMs by viewModel.partyRoundTripMs.collectAsStateWithLifecycle()
    val listenTogetherDialogOpen by viewModel.listenTogetherDialogOpen.collectAsStateWithLifecycle()

    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val checkingForUpdates by viewModel.checkingForUpdates.collectAsStateWithLifecycle()
    val updateBannerDismissed by viewModel.updateBannerDismissed.collectAsStateWithLifecycle()

    val downloadedSongs by viewModel.downloadedSongs.collectAsStateWithLifecycle()
    val downloadedIds by viewModel.downloadedIds.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val likedSongs by viewModel.likedSongs.collectAsStateWithLifecycle()
    val pendingLikesCount by viewModel.pendingLikesCount.collectAsStateWithLifecycle()
    val downloadLikedSongs by viewModel.settings.downloadLikedSongs.collectAsStateWithLifecycle()

    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val searchLoadingMore by viewModel.searchLoadingMore.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val typeaheadResults by viewModel.typeaheadResults.collectAsStateWithLifecycle()
    val searchScrollReset by viewModel.searchScrollReset.collectAsStateWithLifecycle()
    val searchHistory by viewModel.searchHistory.collectAsStateWithLifecycle()

    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val currentIndex by viewModel.currentIndex.collectAsStateWithLifecycle()
    val currentSong by viewModel.currentSong.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val likedOverrides by viewModel.likedOverrides.collectAsStateWithLifecycle()
    val shuffleEnabled by viewModel.settings.shuffleEnabled.collectAsStateWithLifecycle()
    val repeatMode by viewModel.settings.repeatMode.collectAsStateWithLifecycle()
    val autoplayEnabled by viewModel.settings.autoplay.collectAsStateWithLifecycle()

    val lyrics by viewModel.lyrics.collectAsStateWithLifecycle()
    val lyricsSource by viewModel.lyricsSource.collectAsStateWithLifecycle()
    val lyricsProviderStates by viewModel.lyricsProviderStates.collectAsStateWithLifecycle()
    val lyricsUnavailable by viewModel.lyricsUnavailable.collectAsStateWithLifecycle()

    val playerExpanded by viewModel.playerExpanded.collectAsStateWithLifecycle()
    val signInOpen by viewModel.signInOpen.collectAsStateWithLifecycle()
    val appearanceOpen by viewModel.appearanceOpen.collectAsStateWithLifecycle()
    val mpvMissing by viewModel.mpvMissing.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val homeListState = rememberLazyListState()
    val exploreListState = rememberLazyListState()
    val mixesListState = rememberLazyListState()
    val libraryListState = rememberLazyListState()
    val searchListState = rememberLazyListState()

    val homePullState = rememberPullToRefreshState()
    val explorePullState = rememberPullToRefreshState()
    val mixesPullState = rememberPullToRefreshState()
    val libraryPullState = rememberPullToRefreshState()

    var accountDialogOpen by remember { mutableStateOf(false) }
    var playerMenuOpen by remember { mutableStateOf(false) }
    var lyricsOffsetOpen by remember { mutableStateOf(false) }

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

    val railItemColors = NavigationRailItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.onPrimary,
        selectedTextColor = MaterialTheme.colorScheme.onSurface,
        indicatorColor = MaterialTheme.colorScheme.primary,
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    MaterialTheme(colorScheme = DesktopDarkColors) {
        CompositionLocalProvider(LocalPullToRefreshEnabled provides false) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val windowWidth = maxWidth
                val windowHeight = maxHeight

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
                        } else if (availableUpdate != null && !updateBannerDismissed) {
                            UpdateAvailableBanner(
                                update = availableUpdate!!,
                                onDownload = { openDesktopBrowserUrl(availableUpdate!!.assetUrl ?: availableUpdate!!.releaseUrl) },
                                onDismiss = viewModel::dismissUpdateBanner,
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
                                val appLogo = remember { DesktopAppIcon.bitmap() }
                                Column(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (appLogo != null) {
                                        Image(
                                            bitmap = appLogo,
                                            contentDescription = DesktopAppInfo.APP_NAME,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(8.dp)),
                                        )
                                    }
                                    Text(
                                        text = DesktopAppInfo.APP_NAME,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }

                                val navItems = listOf(
                                    Triple(DesktopTab.HOME, "Home", BitChordIcons.Home),
                                    Triple(DesktopTab.EXPLORE, "Explore", BitChordIcons.TabExplore),
                                    Triple(DesktopTab.MIXES, "Mixes", BitChordIcons.TabRadio),
                                    Triple(DesktopTab.LIBRARY, "Library", BitChordIcons.TabLibrary),
                                    Triple(DesktopTab.DOWNLOADS, "Downloads", BitChordIcons.Download),
                                    Triple(DesktopTab.SEARCH, "Search", BitChordIcons.TabSearch),
                                    Triple(DesktopTab.LOCAL, "Local", Icons.Rounded.Folder),
                                    Triple(DesktopTab.SOURCES, "Sources", Icons.Rounded.Cloud),
                                )
                                navItems.forEach { (tab, label, icon) ->
                                    NavigationRailItem(
                                        selected = detailStack.isEmpty() && activeTab == tab,
                                        onClick = {
                                            viewModel.clearDetail()
                                            if (tab == DesktopTab.SEARCH) {
                                                viewModel.selectTab(DesktopTab.SEARCH)
                                                pendingSearchFocus = true
                                            } else {
                                                onTextInputFocusChanged(false)
                                                viewModel.selectTab(tab)
                                            }
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = label,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        },
                                        label = { Text(label) },
                                        colors = railItemColors,
                                    )
                                }

                                Spacer(Modifier.weight(1f))

                                NavigationRailItem(
                                    selected = detailStack.isEmpty() && activeTab == DesktopTab.SETTINGS,
                                    onClick = {
                                        viewModel.clearDetail()
                                        onTextInputFocusChanged(false)
                                        viewModel.selectTab(DesktopTab.SETTINGS)
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Settings,
                                            contentDescription = "Settings",
                                            modifier = Modifier.size(22.dp),
                                        )
                                    },
                                    label = { Text("Settings") },
                                    colors = railItemColors,
                                )

                                NavigationRailItem(
                                    selected = appearanceOpen,
                                    onClick = viewModel::openAppearance,
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Rounded.Palette,
                                            contentDescription = "Appearance",
                                            modifier = Modifier.size(22.dp),
                                        )
                                    },
                                    label = { Text("Theme") },
                                    colors = railItemColors,
                                )

                                val accountLabel = if (signedIn) {
                                    (account?.name ?: activeSession?.name ?: "Account")
                                        .substringBefore(' ')
                                        .take(10)
                                } else {
                                    "Sign In"
                                }
                                NavigationRailItem(
                                    selected = signInOpen || accountDialogOpen,
                                    onClick = {
                                        if (signedIn) accountDialogOpen = true
                                        else viewModel.openSignIn()
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Rounded.AccountCircle,
                                            contentDescription = "Account",
                                            modifier = Modifier.size(22.dp),
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = accountLabel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    colors = railItemColors,
                                )
                                Spacer(Modifier.height(8.dp))
                            }

                            VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.background),
                            ) {
                                val topDetail = detailStack.lastOrNull()
                                if (topDetail != null) {
                                    DesktopDetailScreen(
                                        page = topDetail,
                                        currentSong = currentSong,
                                        isPlaying = playbackState.isPlaying,
                                        likedOverrides = likedOverrides,
                                        onBack = { viewModel.popDetail() },
                                        onRetry = viewModel::retryTopDetail,
                                        onPlayAll = { songs -> viewModel.playQueue(songs, startIndex = 0) },
                                        onShuffleAll = { songs ->
                                            if (songs.isNotEmpty()) {
                                                viewModel.playQueue(songs.shuffled(), startIndex = 0)
                                            }
                                        },
                                        onAddAllToQueue = { songs ->
                                            viewModel.addAllToQueue(songs)
                                            viewModel.showMessage("Added ${songs.size} tracks to queue")
                                        },
                                        onPlaySongAt = { songs, idx -> viewModel.playQueue(songs, idx) },
                                        onPlayNext = viewModel::enqueueNext,
                                        onAddToQueue = viewModel::addToQueue,
                                        onToggleLike = viewModel::toggleLike,
                                        onLoadMore = viewModel::loadMoreDetail,
                                        onShelfItemClick = { item, shelf -> viewModel.openShelfItem(item, shelf) },
                                    )
                                } else {
                                    when (activeTab) {
                                        DesktopTab.HOME -> {
                                            HomeScreen(
                                                state = homeState,
                                                listState = homeListState,
                                                onItemClick = { item, shelfTitle ->
                                                    val shelves = (homeState as? UiState.Success)?.data.orEmpty()
                                                    val shelf = shelves.firstOrNull { it.title == shelfTitle }
                                                    viewModel.openShelfItem(item, shelf)
                                                },
                                                onRetry = viewModel::loadHome,
                                                refreshing = homeRefreshing,
                                                onRefresh = viewModel::refreshHome,
                                                pullState = homePullState,
                                                contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
                                                title = null,
                                                signedIn = signedIn,
                                                onSignIn = viewModel::openSignIn,
                                                onLoadMore = viewModel::loadMoreHome,
                                                loadingMore = homeLoadingMore,
                                                currentSong = currentSong,
                                                isPlaying = playbackState.isPlaying,
                                                listenerName = account?.name ?: activeSession?.name,
                                            )
                                        }

                                        DesktopTab.EXPLORE -> {
                                            ExploreScreen(
                                                state = exploreState,
                                                listState = exploreListState,
                                                onCategoryClick = viewModel::openMoodGenre,
                                                onRetry = viewModel::loadExplore,
                                                refreshing = exploreRefreshing,
                                                onRefresh = viewModel::refreshExplore,
                                                pullState = explorePullState,
                                                contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
                                                showTitle = false,
                                            )
                                        }

                                        DesktopTab.MIXES -> {
                                            MixesScreen(
                                                title = null,
                                                state = mixesState,
                                                signedIn = signedIn,
                                                listState = mixesListState,
                                                onItemClick = { item -> viewModel.openShelfItem(item) },
                                                onRetry = viewModel::loadMixes,
                                                onSignIn = viewModel::openSignIn,
                                                refreshing = mixesRefreshing,
                                                onRefresh = viewModel::refreshMixes,
                                                pullState = mixesPullState,
                                                contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
                                                onItemLongPress = { item -> viewModel.openShelfItem(item) },
                                            )
                                        }

                                        DesktopTab.LIBRARY -> {
                                            val links = remember(signedIn) {
                                                buildList {
                                                    if (signedIn) {
                                                        add(
                                                            LibraryLink(
                                                                item = ShelfItem(
                                                                    title = "Liked Music",
                                                                    subtitle = "",
                                                                    thumbnailUrl = null,
                                                                    videoId = null,
                                                                    browseId = YtMusicRepository.LIKED_MUSIC,
                                                                ),
                                                                icon = BitChordIcons.HeartFilled,
                                                            ),
                                                        )
                                                    }
                                                    add(
                                                        LibraryLink(
                                                            item = ShelfItem(
                                                                title = "Downloads",
                                                                subtitle = "",
                                                                thumbnailUrl = null,
                                                                videoId = null,
                                                                browseId = DOWNLOADS_LINK_BROWSE_ID,
                                                            ),
                                                            icon = BitChordIcons.Download,
                                                        ),
                                                    )
                                                    add(
                                                        LibraryLink(
                                                            item = ShelfItem(
                                                                title = "Local Music",
                                                                subtitle = "",
                                                                thumbnailUrl = null,
                                                                videoId = null,
                                                                browseId = LOCAL_LINK_BROWSE_ID,
                                                            ),
                                                            icon = Icons.Rounded.Folder,
                                                        ),
                                                    )
                                                    add(
                                                        LibraryLink(
                                                            item = ShelfItem(
                                                                title = "Network & Party",
                                                                subtitle = "",
                                                                thumbnailUrl = null,
                                                                videoId = null,
                                                                browseId = SOURCES_LINK_BROWSE_ID,
                                                            ),
                                                            icon = Icons.Rounded.Cloud,
                                                        ),
                                                    )
                                                }
                                            }
                                            LibraryScreen(
                                                signedIn = signedIn,
                                                state = libraryState,
                                                listState = libraryListState,
                                                onShelfItemClick = { item ->
                                                    when (item.browseId) {
                                                        LOCAL_LINK_BROWSE_ID -> viewModel.selectTab(DesktopTab.LOCAL)
                                                        DOWNLOADS_LINK_BROWSE_ID -> viewModel.selectTab(DesktopTab.DOWNLOADS)
                                                        SOURCES_LINK_BROWSE_ID -> viewModel.selectTab(DesktopTab.SOURCES)
                                                        else -> viewModel.openShelfItem(item)
                                                    }
                                                },
                                                onShelfItemLongPress = { item -> viewModel.openShelfItem(item) },
                                                onNewPlaylist = {
                                                    viewModel.showMessage("Creating playlists on desktop arrives in Milestone 3")
                                                },
                                                onShowAll = viewModel::openLibraryShelfGrid,
                                                replay = {},
                                                onSignIn = viewModel::openSignIn,
                                                onRetry = viewModel::loadLibrary,
                                                refreshing = libraryRefreshing,
                                                onRefresh = viewModel::refreshLibrary,
                                                pullState = libraryPullState,
                                                contentPadding = PaddingValues(top = 12.dp, bottom = 16.dp),
                                                links = links,
                                                deviceItems = emptyList(),
                                                showTitle = false,
                                            )
                                        }

                                        DesktopTab.DOWNLOADS -> {
                                            DesktopDownloadsScreen(
                                                songs = downloadedSongs,
                                                likedSongs = likedSongs,
                                                activeProgress = downloadProgress,
                                                downloadLikedSongs = downloadLikedSongs,
                                                pendingLikesCount = pendingLikesCount,
                                                currentSong = currentSong,
                                                isPlaying = playbackState.isPlaying,
                                                likedOverrides = likedOverrides,
                                                onToggleDownloadLikedSongs = viewModel::setDownloadLikedSongs,
                                                onSyncLikedNow = viewModel::syncLikedSongs,
                                                onRetryPendingSync = viewModel::retryPendingLikesSync,
                                                onPlayAll = { list -> viewModel.playQueue(list, 0) },
                                                onShuffleAll = { list ->
                                                    if (list.isNotEmpty()) viewModel.playQueue(list.shuffled(), 0)
                                                },
                                                onPlayAt = { list, idx -> viewModel.playQueue(list, idx) },
                                                onPlayNext = viewModel::enqueueNext,
                                                onAddToQueue = viewModel::addToQueue,
                                                onToggleLike = viewModel::toggleLike,
                                                onDeleteDownload = viewModel::deleteDownload,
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
                                                            onTextInputFocusChanged(focusState.hasFocus)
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
                                                    onTopResultPlaylist = { song -> viewModel.enqueueNext(song) },
                                                    onBrowseClick = viewModel::openBrowseItem,
                                                    onBrowseLongPress = viewModel::openBrowseItem,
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

                                        DesktopTab.LOCAL -> {
                                            DesktopLocalScreen(
                                                folders = localFolders,
                                                songs = localSongs,
                                                scanning = localScanning,
                                                currentSong = currentSong,
                                                isPlaying = playbackState.isPlaying,
                                                likedOverrides = likedOverrides,
                                                onAddFolder = viewModel::addLocalFolder,
                                                onRemoveFolder = viewModel::removeLocalFolder,
                                                onRescan = viewModel::scanLocalLibrary,
                                                onPlayAll = { list -> viewModel.playQueue(list, 0) },
                                                onShuffleAll = { list ->
                                                    if (list.isNotEmpty()) viewModel.playQueue(list.shuffled(), 0)
                                                },
                                                onPlayAt = { list, idx -> viewModel.playQueue(list, idx) },
                                                onPlayNext = viewModel::enqueueNext,
                                                onAddToQueue = viewModel::addToQueue,
                                                onToggleLike = viewModel::toggleLike,
                                                onTextInputFocusChanged = onTextInputFocusChanged,
                                            )
                                        }

                                        DesktopTab.SOURCES -> {
                                            DesktopSourcesScreen(
                                                webdavUrl = webdavUrl,
                                                webdavUsername = webdavUsername,
                                                webdavPassword = webdavPassword,
                                                webdavSongs = webdavSongs,
                                                webdavLoading = webdavLoading,
                                                webdavError = webdavError,
                                                smbHost = smbHost,
                                                smbShare = smbShare,
                                                smbBasePath = smbBasePath,
                                                smbUsername = smbUsername,
                                                smbPassword = smbPassword,
                                                smbSongs = smbSongs,
                                                smbLoading = smbLoading,
                                                smbError = smbError,
                                                party = party,
                                                partyConnectionState = partyConnectionState,
                                                partyServerUrl = partyServerUrl,
                                                partyLastError = partyLastError,
                                                partyClockSynced = partyClockSynced,
                                                partyRoundTripMs = partyRoundTripMs,
                                                currentSong = currentSong,
                                                isPlaying = playbackState.isPlaying,
                                                likedOverrides = likedOverrides,
                                                onSaveWebDav = viewModel::saveWebDavConfig,
                                                onTestWebDav = viewModel::testWebDavConnection,
                                                onRefreshWebDav = viewModel::refreshWebDavSources,
                                                onSaveSmb = viewModel::saveSmbConfig,
                                                onTestSmb = viewModel::testSmbConnection,
                                                onRefreshSmb = viewModel::refreshSmbSources,
                                                onSavePartyServerUrl = viewModel::setListenTogetherServerUrl,
                                                onCreateParty = viewModel::createListenTogetherRoom,
                                                onJoinParty = viewModel::joinListenTogetherRoom,
                                                onLeaveParty = viewModel::leaveListenTogetherRoom,
                                                onPlayAll = { list -> viewModel.playQueue(list, 0) },
                                                onShuffleAll = { list ->
                                                    if (list.isNotEmpty()) viewModel.playQueue(list.shuffled(), 0)
                                                },
                                                onPlayAt = { list, idx -> viewModel.playQueue(list, idx) },
                                                onPlayNext = viewModel::enqueueNext,
                                                onAddToQueue = viewModel::addToQueue,
                                                onToggleLike = viewModel::toggleLike,
                                                onTextInputFocusChanged = onTextInputFocusChanged,
                                            )
                                        }

                                        DesktopTab.SETTINGS -> {
                                            DesktopSettingsScreen(
                                                settings = viewModel.settings,
                                                downloadedCount = downloadedSongs.size,
                                                pendingLikesCount = pendingLikesCount,
                                                signedIn = signedIn,
                                                traySupported = remember { TrayController.isSupported() },
                                                onOpenAppearance = viewModel::openAppearance,
                                                onOpenDownloads = { viewModel.selectTab(DesktopTab.DOWNLOADS) },
                                                onToggleDownloadLikedSongs = viewModel::setDownloadLikedSongs,
                                                onRetryPendingSync = viewModel::retryPendingLikesSync,
                                                onEqualizerEnabledChange = viewModel::setEqualizerEnabled,
                                                onEqualizerBandChange = viewModel::setEqualizerBand,
                                                onEqualizerPresetSelect = viewModel::setEqualizerPreset,
                                                onMinimizeToTrayChange = viewModel::setMinimizeToTray,
                                                onAddLocalFolder = viewModel::addLocalFolder,
                                                onRemoveLocalFolder = viewModel::removeLocalFolder,
                                                onRescanLocalLibrary = viewModel::scanLocalLibrary,
                                                onExportBackup = viewModel::exportBackup,
                                                onImportBackup = viewModel::importBackup,
                                                onShowMessage = viewModel::showMessage,
                                                onTextInputFocusChanged = onTextInputFocusChanged,
                                                availableUpdate = availableUpdate,
                                                checkingForUpdates = checkingForUpdates,
                                                onDiscordRpcEnabledChange = viewModel::setDiscordRpcEnabled,
                                                onCheckForUpdates = { viewModel.checkForUpdates(userInitiated = true) },
                                                onOpenUpdateUrl = ::openDesktopBrowserUrl,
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
                            onExpandPlayer = viewModel::expandPlayer,
                            onOpenAppearance = viewModel::openAppearance,
                        )
                    }
                }

                // Full-screen Now Playing overlay
                val playingSong = currentSong
                AnimatedVisibility(
                    visible = playerExpanded && playingSong != null,
                    enter = slideInVertically(initialOffsetY = { it / 4 }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it / 4 }) + fadeOut(),
                ) {
                    if (playingSong != null) {
                        val isLiked = likedOverrides[playingSong.videoId] == LikeStatus.LIKE
                        val hasPrevious = currentIndex > 0
                        val hasNext = (currentIndex in 0 until queue.lastIndex) ||
                            (repeatMode == RepeatModes.ALL && queue.size > 1)

                        NowPlayingScreen(
                            song = playingSong,
                            isPlaying = playbackState.isPlaying,
                            isLoading = playbackState.isLoading,
                            position = viewModel.playbackPosition,
                            durationMs = playbackState.durationMs,
                            audioVersionSwitching = false,
                            qualityUpgraded = false,
                            queue = queue,
                            queueIndex = currentIndex.coerceAtLeast(0),
                            hasPrevious = hasPrevious,
                            hasNext = hasNext,
                            repeatMode = repeatMode,
                            shuffleEnabled = shuffleEnabled,
                            autoplayEnabled = autoplayEnabled,
                            signedIn = signedIn,
                            accountName = account?.name ?: activeSession?.name,
                            likeStatus = if (isLiked) LikeStatus.LIKE else LikeStatus.INDIFFERENT,
                            onToggleLike = { viewModel.toggleLike(playingSong) },
                            onPlayPause = viewModel::togglePlayPause,
                            onNext = viewModel::next,
                            onPrevious = viewModel::previous,
                            previousRestarts = { playbackState.positionMs > 3_000L || currentIndex <= 0 },
                            currentPlaybackSong = { viewModel.currentSong.value },
                            onBlockedControl = {},
                            onSeek = viewModel::seekToMs,
                            onSeekFraction = viewModel::seekFraction,
                            onToggleShuffle = viewModel::toggleShuffle,
                            onCycleRepeat = viewModel::cycleRepeatMode,
                            onToggleAutoplay = viewModel::toggleAutoplay,
                            onJumpTo = viewModel::jumpToQueueIndex,
                            onRemoveFromQueue = viewModel::removeQueueItem,
                            onMoveInQueue = viewModel::moveQueueItem,
                            onClearQueue = viewModel::clearQueue,
                            onOpenMenu = { playerMenuOpen = true },
                            onOpenAlbum = { albumId ->
                                viewModel.collapsePlayer()
                                viewModel.openBrowse(
                                    browseId = albumId,
                                    title = playingSong.albumName ?: playingSong.title,
                                    subtitle = playingSong.artist,
                                    thumbnailUrl = playingSong.thumbnailUrl,
                                    type = BrowseType.ALBUM,
                                )
                            },
                            onOpenArtist = { artistId, artistName ->
                                viewModel.collapsePlayer()
                                viewModel.openArtist(artistId, artistName)
                            },
                            onOpenPlaybackSource = {
                                val srcId = playingSong.playbackSourceId
                                viewModel.collapsePlayer()
                                if (!srcId.isNullOrBlank()) {
                                    viewModel.openBrowse(
                                        browseId = srcId,
                                        title = playingSong.playbackSource ?: playingSong.title,
                                    )
                                }
                            },
                            onListenTogether = viewModel::openListenTogether,
                            lyrics = lyrics,
                            lyricsSource = lyricsSource,
                            lyricsProviderStates = lyricsProviderStates,
                            onSelectLyricsProvider = viewModel::selectLyricsProvider,
                            lyricsUnavailable = lyricsUnavailable,
                            lyricsOffsetOpen = lyricsOffsetOpen,
                            onDismissLyricsOffset = { lyricsOffsetOpen = false },
                            windowWidth = windowWidth,
                            windowHeight = windowHeight,
                            menuOpen = { playerMenuOpen },
                            onRequestCollapse = viewModel::collapsePlayer,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                if (playerMenuOpen && playingSong != null) {
                    val isDownloaded = playingSong.videoId in downloadedIds
                    val isDeviceLocal = playingSong.localPath != null || playingSong.videoId.startsWith("local:")
                    DesktopNowPlayingMenuDialog(
                        song = playingSong,
                        isDownloaded = isDownloaded,
                        canDownload = !isDeviceLocal,
                        onDownload = {
                            playerMenuOpen = false
                            if (isDownloaded) {
                                viewModel.deleteDownload(playingSong.videoId)
                            } else {
                                viewModel.downloadSong(playingSong)
                            }
                        },
                        onOpenAppearance = {
                            playerMenuOpen = false
                            viewModel.openAppearance()
                        },
                        onOpenLyricsOffset = {
                            playerMenuOpen = false
                            lyricsOffsetOpen = true
                        },
                        onOpenArtist = {
                            playerMenuOpen = false
                            viewModel.collapsePlayer()
                            viewModel.openArtist(playingSong.artistId, playingSong.artist)
                        },
                        onOpenAlbum = playingSong.albumId?.let { albumId ->
                            {
                                playerMenuOpen = false
                                viewModel.collapsePlayer()
                                viewModel.openBrowse(
                                    browseId = albumId,
                                    title = playingSong.albumName ?: playingSong.title,
                                    subtitle = playingSong.artist,
                                    thumbnailUrl = playingSong.thumbnailUrl,
                                    type = BrowseType.ALBUM,
                                )
                            }
                        },
                        onCollapsePlayer = {
                            playerMenuOpen = false
                            viewModel.collapsePlayer()
                        },
                        onDismiss = { playerMenuOpen = false },
                    )
                }

                if (signInOpen) {
                    DesktopSignInDialog(
                        onCookieCaptured = viewModel::completeSignIn,
                        onDismiss = viewModel::closeSignIn,
                    )
                }

                if (appearanceOpen || (!playerExpanded && AppearancePickerRequest.open)) {
                    DesktopAppearanceDialog(
                        settings = viewModel.settings,
                        onDismiss = {
                            viewModel.closeAppearance()
                            AppearancePickerRequest.open = false
                        },
                    )
                }

                if (accountDialogOpen) {
                    DesktopAccountDialog(
                        account = account,
                        sessions = accountSessions,
                        activeSession = activeSession,
                        onSwitchAccount = { id ->
                            accountDialogOpen = false
                            viewModel.switchAccount(id)
                        },
                        onAddAccount = {
                            accountDialogOpen = false
                            viewModel.openSignIn()
                        },
                        onSignOut = {
                            accountDialogOpen = false
                            viewModel.signOut()
                        },
                        onDismiss = { accountDialogOpen = false },
                    )
                }

                if (listenTogetherDialogOpen) {
                    DesktopListenTogetherDialog(
                        party = party,
                        connectionState = partyConnectionState,
                        serverUrl = partyServerUrl,
                        lastError = partyLastError,
                        clockSynced = partyClockSynced,
                        roundTripMs = partyRoundTripMs,
                        onSaveServerUrl = viewModel::setListenTogetherServerUrl,
                        onCreateRoom = viewModel::createListenTogetherRoom,
                        onJoinRoom = viewModel::joinListenTogetherRoom,
                        onLeaveRoom = viewModel::leaveListenTogetherRoom,
                        onTextInputFocusChanged = onTextInputFocusChanged,
                        onDismiss = viewModel::closeListenTogether,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopLocalScreen(
    folders: List<String>,
    songs: List<Song>,
    scanning: Boolean,
    currentSong: Song?,
    isPlaying: Boolean,
    likedOverrides: Map<String, LikeStatus>,
    onAddFolder: (String) -> Unit,
    onRemoveFolder: (String) -> Unit,
    onRescan: () -> Unit,
    onPlayAll: (List<Song>) -> Unit,
    onShuffleAll: (List<Song>) -> Unit,
    onPlayAt: (List<Song>, Int) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onToggleLike: (Song) -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
) {
    var folderInput by remember { mutableStateOf("") }
    val uiScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = PAGE_GUTTER, vertical = 16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Local Music",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "${songs.size} tracks across ${folders.size} folder(s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (songs.isNotEmpty()) {
                    Button(onClick = { onPlayAll(songs) }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Play All")
                    }
                    OutlinedButton(onClick = { onShuffleAll(songs) }) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Shuffle")
                    }
                }
                OutlinedButton(onClick = onRescan, enabled = !scanning && folders.isNotEmpty()) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (scanning) "Scanning…" else "Rescan")
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = folderInput,
                onValueChange = { folderInput = it },
                singleLine = true,
                label = { Text("Add folder path") },
                placeholder = { Text("e.g. D:\\Music or /home/user/Music") },
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
            )
            Button(
                onClick = {
                    val trimmed = folderInput.trim()
                    if (trimmed.isNotEmpty()) {
                        onAddFolder(trimmed)
                        folderInput = ""
                    }
                },
                enabled = folderInput.isNotBlank(),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add")
            }
            OutlinedButton(
                onClick = {
                    uiScope.launch {
                        val picked = withContext(Dispatchers.IO) {
                            DesktopFilePicker.pickDirectory("Choose Local Music Folder")
                        }
                        if (picked != null) {
                            onAddFolder(picked.toAbsolutePath().toString())
                        }
                    }
                },
            ) {
                Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Browse…")
            }
        }

        if (folders.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                folders.forEach { folder ->
                    InputChip(
                        selected = false,
                        onClick = {},
                        label = {
                            Text(
                                text = folder,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Remove folder",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onRemoveFolder(folder) },
                            )
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        when {
            scanning && songs.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            folders.isEmpty() -> {
                MessageState(
                    message = "Add a music folder above to scan local MP3, FLAC, Opus, OGG, M4A, AAC, WAV, WV, or ALAC files.",
                )
            }

            songs.isEmpty() -> {
                MessageState(
                    message = "No supported audio files found in the configured folders.",
                    actionLabel = "Rescan",
                    onAction = onRescan,
                )
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    itemsIndexed(songs, key = { index, song -> "${index}:${song.videoId}" }) { index, song ->
                        val isCurrent = currentSong?.videoId == song.videoId
                        val isLiked = likedOverrides[song.videoId] == LikeStatus.LIKE
                        LocalTrackRow(
                            song = song,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            isLiked = isLiked,
                            onPlay = { onPlayAt(songs, index) },
                            onPlayNext = { onPlayNext(song) },
                            onAddToQueue = { onAddToQueue(song) },
                            onToggleLike = { onToggleLike(song) },
                        )
                        if (index < songs.lastIndex) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalTrackRow(
    song: Song,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onToggleLike: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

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
        Icon(
            imageVector = if (isCurrent && isPlaying) Icons.Rounded.PlayArrow else BitChordIcons.MusicNote,
            contentDescription = null,
            tint = if (isCurrent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = song.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isCurrent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOfNotNull(
                song.artist.takeIf { it.isNotBlank() },
                song.albumName?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onToggleLike, modifier = Modifier.size(32.dp)) {
            Icon(
                imageVector = if (isLiked) BitChordIcons.HeartFilled else BitChordIcons.Heart,
                contentDescription = if (isLiked) "Unlike" else "Like",
                tint = if (isLiked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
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
            }
        }
    }
}

@Composable
private fun DesktopNowPlayingMenuDialog(
    song: Song,
    isDownloaded: Boolean,
    canDownload: Boolean,
    onDownload: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenLyricsOffset: () -> Unit,
    onOpenArtist: () -> Unit,
    onOpenAlbum: (() -> Unit)?,
    onCollapsePlayer: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = song.title,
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
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (canDownload) {
                    MenuDialogRow(
                        label = if (isDownloaded) "Remove Download" else "Download Track",
                        icon = if (isDownloaded) Icons.Rounded.Delete else BitChordIcons.Download,
                        onClick = onDownload,
                    )
                }
                MenuDialogRow("Appearance & Skins", Icons.Rounded.Palette, onOpenAppearance)
                MenuDialogRow("Lyrics Timing Offset", Icons.AutoMirrored.Rounded.PlaylistAdd, onOpenLyricsOffset)
                MenuDialogRow("Go to Artist", Icons.Rounded.AccountCircle, onOpenArtist)
                if (onOpenAlbum != null) {
                    MenuDialogRow("Go to Album", Icons.Rounded.Folder, onOpenAlbum)
                }
                MenuDialogRow("Minimize Player", Icons.Rounded.Close, onCollapsePlayer)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun MenuDialogRow(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun DesktopAccountDialog(
    account: Account?,
    sessions: List<DesktopAccountSession>,
    activeSession: DesktopAccountSession?,
    onSwitchAccount: (String) -> Unit,
    onAddAccount: () -> Unit,
    onSignOut: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("YouTube Music Account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val displayName = account?.name ?: activeSession?.name ?: "Signed In"
                val displayEmail = account?.email?.takeIf { it.isNotBlank() } ?: activeSession?.email
                Text(
                    text = displayName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!displayEmail.isNullOrBlank()) {
                    Text(
                        text = displayEmail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (sessions.size > 1) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Text(
                        text = "Switch Account",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    sessions.forEach { session ->
                        val isActive = session.accountId == activeSession?.accountId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    width = 1.dp,
                                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = RoundedCornerShape(8.dp),
                                )
                                .clickable { onSwitchAccount(session.accountId) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(session.name, style = MaterialTheme.typography.bodyMedium)
                                session.email?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (isActive) {
                                Icon(Icons.Rounded.Check, contentDescription = "Active", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onSignOut) {
                    Text("Sign Out", color = MaterialTheme.colorScheme.error)
                }
                OutlinedButton(onClick = onAddAccount) {
                    Text("Add Account")
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Done")
            }
        },
    )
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

private fun openDesktopBrowserUrl(rawUrl: String) {
    val uri = runCatching { URI(rawUrl) }.getOrNull() ?: return
    runCatching {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().browse(uri)
        }
    }
}

@Composable
private fun UpdateAvailableBanner(
    update: DesktopUpdateInfo,
    onDownload: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "OpenChord v${update.version} is available${update.assetName?.let { " ($it)" }.orEmpty()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDownload) {
                Text("Download", color = MaterialTheme.colorScheme.secondary)
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss update banner",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

private const val LOCAL_LINK_BROWSE_ID = "desktop:local"
private const val DOWNLOADS_LINK_BROWSE_ID = "desktop:downloads"
private const val SOURCES_LINK_BROWSE_ID = "desktop:sources"

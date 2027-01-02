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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.heightIn
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.appearance.LyricsWordAnimation
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.Account
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.toSong
import com.music.bitchord.data.model.withoutVideos
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.LocalPullToRefreshEnabled
import com.music.bitchord.ui.LyricsProviderState
import com.music.bitchord.ui.components.DesktopShelfRowChrome
import com.music.bitchord.ui.components.LocalAnimationSpeed
import com.music.bitchord.ui.components.LocalBlurQuality
import com.music.bitchord.ui.components.LocalBlurStrengthDp
import com.music.bitchord.ui.components.LocalCoverCornerRadiusDp
import com.music.bitchord.ui.components.LocalElementBlurEnabled
import com.music.bitchord.ui.components.LocalHomeStyle
import com.music.bitchord.ui.components.LocalIsDesktopLayout
import com.music.bitchord.ui.components.LocalLyricsWordAnimation
import com.music.bitchord.ui.components.LocalMinimalPlayerMode
import com.music.bitchord.ui.components.LocalPlayerSliderStyle
import com.music.bitchord.ui.components.LocalPlaylistStyle
import com.music.bitchord.ui.components.LocalShelfRowChrome
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.components.VideoThumbnails
import com.music.bitchord.ui.components.coverCornerShape
import com.music.bitchord.ui.connect.ConnectHandoffBanner
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.vibe.VibePromptSheetContent
import com.music.bitchord.ui.icons.OpenChordLikeFilled
import com.music.bitchord.ui.icons.OpenChordLikeIcon
import com.music.bitchord.ui.icons.OpenChordLikeOutlined
import com.music.bitchord.ui.opendeck.AppearancePickerRequest
import com.music.bitchord.ui.player.ManualMixSheet
import com.music.bitchord.ui.player.NowPlayingScreen
import com.music.bitchord.ui.player.RepeatModes
import com.music.bitchord.ui.player.SyncedLyricsPanel
import com.music.bitchord.ui.player.ThinSlider
import com.music.bitchord.ui.screens.ExploreScreen
import com.music.bitchord.ui.screens.HomeScreen
import com.music.bitchord.ui.screens.LibraryLink
import com.music.bitchord.ui.screens.LibraryScreen
import com.music.bitchord.ui.screens.MixesScreen
import com.music.bitchord.ui.screens.NewScreen
import com.music.bitchord.ui.screens.SearchScreen
import com.music.openchord.desktop.DesktopAppIcon
import com.music.openchord.desktop.DesktopAppInfo
import com.music.openchord.desktop.DesktopTab
import com.music.openchord.desktop.DesktopViewModel
import com.music.openchord.desktop.audio.DesktopVideoStatus
import com.music.openchord.desktop.audio.MpvVideoSurface
import com.music.openchord.desktop.audio.PlaybackStateSnapshot
import com.music.openchord.desktop.auth.DesktopAccountSession
import com.music.openchord.desktop.auth.DesktopSignInDialog
import com.music.openchord.desktop.os.DesktopFilePicker
import com.music.openchord.desktop.os.TrayController
import com.music.openchord.desktop.platform.DesktopLocalPlaylist
import com.music.openchord.desktop.platform.DesktopLyricsPreset
import com.music.openchord.desktop.platform.DesktopReplayEntity
import com.music.openchord.desktop.platform.DesktopReplaySnapshot
import com.music.openchord.desktop.platform.DesktopReplayTrack
import com.music.openchord.desktop.platform.DesktopUpdateInfo
import java.awt.Desktop
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun mapDesktopLyricsPresetToWordAnimation(preset: DesktopLyricsPreset): LyricsWordAnimation = when (preset) {
    DesktopLyricsPreset.AUTO,
    DesktopLyricsPreset.SPRING_BUMP,
    -> LyricsWordAnimation.SPRING_BUMP
    DesktopLyricsPreset.KINETIC_WAVE -> LyricsWordAnimation.KINETIC_WAVE
    DesktopLyricsPreset.WORD_BY_WORD,
    DesktopLyricsPreset.KARAOKE_POP,
    -> LyricsWordAnimation.KARAOKE_POP
    DesktopLyricsPreset.GLASS_FLOAT -> LyricsWordAnimation.GLASS_FLOAT
    DesktopLyricsPreset.LEGACY,
    DesktopLyricsPreset.PLAIN,
    -> LyricsWordAnimation.DEFAULT
}

internal fun filterVisibleHomeState(
    state: UiState<List<HomeShelf>>,
    hideRecents: Boolean,
    hideHomeVideos: Boolean,
    hideTopPicks: Boolean,
    hideHomeMoods: Boolean,
): UiState<List<HomeShelf>> {
    val loaded = state as? UiState.Success ?: return state
    if (!hideRecents && !hideHomeVideos && !hideTopPicks && !hideHomeMoods) return state
    var shelves = loaded.data
    if (hideRecents) {
        shelves = shelves.filterNot {
            it.title.equals(YtMusicRepository.RECENT_TITLE, ignoreCase = true) ||
                it.title.equals("Recents", ignoreCase = true)
        }
    }
    if (hideHomeVideos) {
        shelves = shelves.withoutVideos()
    }
    if (hideTopPicks) {
        shelves = shelves.filterNot {
            it.title.equals("Top Picks", ignoreCase = true) ||
                it.title.equals("Top Picks for You", ignoreCase = true)
        }
    }
    if (hideHomeMoods) {
        shelves = shelves.filterNot {
            it.title.contains("Mood", ignoreCase = true)
        }
    }
    return UiState.Success(shelves)
}

/**
 * Root Compose Desktop shell providing adaptive light/dark/system theming, pull-to-refresh,
 * scrollable left navigation rail, inline Home search, detail stack, full-screen [NowPlayingScreen],
 * Video + Lyrics split mode, border light effects, minimal mode, sign-in & appearance dialogs,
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
    val homeRecentlyPlayedLoading by viewModel.homeRecentlyPlayedLoading.collectAsStateWithLifecycle()
    val topPicks by viewModel.topPicks.collectAsStateWithLifecycle()
    val topPicksLoading by viewModel.topPicksLoading.collectAsStateWithLifecycle()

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
    val vibePromptOpen by viewModel.vibePromptOpen.collectAsStateWithLifecycle()
    val vibePromptInput by viewModel.vibePromptInput.collectAsStateWithLifecycle()
    val vibePromptLoading by viewModel.vibePromptLoading.collectAsStateWithLifecycle()
    val vibePromptProgress by viewModel.vibePromptProgress.collectAsStateWithLifecycle()
    val vibePromptError by viewModel.vibePromptError.collectAsStateWithLifecycle()
    val vibePromptResult by viewModel.vibePromptResult.collectAsStateWithLifecycle()
    val connectHandoff by viewModel.connectHandoff.collectAsStateWithLifecycle()

    val availableUpdate by viewModel.availableUpdate.collectAsStateWithLifecycle()
    val checkingForUpdates by viewModel.checkingForUpdates.collectAsStateWithLifecycle()
    val updateBannerDismissed by viewModel.updateBannerDismissed.collectAsStateWithLifecycle()

    val downloadedSongs by viewModel.downloadedSongs.collectAsStateWithLifecycle()
    val downloadedIds by viewModel.downloadedIds.collectAsStateWithLifecycle()
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val likedSongs by viewModel.likedSongs.collectAsStateWithLifecycle()
    val replaySnapshot by viewModel.replaySnapshot.collectAsStateWithLifecycle()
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
    val videoModeEnabled by viewModel.videoModeEnabled.collectAsStateWithLifecycle()
    val audioEnergy by viewModel.audioEnergy.collectAsStateWithLifecycle()

    val themeMode by viewModel.settings.themeMode.collectAsStateWithLifecycle()
    val minimalPlayerMode by viewModel.settings.minimalPlayerMode.collectAsStateWithLifecycle()
    val floatingLyricsEnabled by viewModel.settings.floatingLyricsEnabled.collectAsStateWithLifecycle()
    val borderEffect by viewModel.settings.borderEffect.collectAsStateWithLifecycle()
    val borderEffectThicknessDp by viewModel.settings.borderEffectThicknessDp.collectAsStateWithLifecycle()
    val borderEffectIntensity by viewModel.settings.borderEffectIntensity.collectAsStateWithLifecycle()
    val borderSyncSensitivity by viewModel.settings.borderSyncSensitivity.collectAsStateWithLifecycle()
    val borderCustomColorArgb by viewModel.settings.borderCustomColorArgb.collectAsStateWithLifecycle()
    val coverCornerRadiusDp by viewModel.settings.coverCornerRadiusDp.collectAsStateWithLifecycle()
    val blurStrengthDp by viewModel.settings.blurStrengthDp.collectAsStateWithLifecycle()
    val blurQuality by viewModel.settings.blurQuality.collectAsStateWithLifecycle()
    val elementBlur by viewModel.settings.elementBlur.collectAsStateWithLifecycle()
    val animationSpeed by viewModel.settings.animationSpeed.collectAsStateWithLifecycle()
    val homeStyle by viewModel.settings.homeStyle.collectAsStateWithLifecycle()
    val playlistStyle by viewModel.settings.playlistStyle.collectAsStateWithLifecycle()
    val playerSliderStyle by viewModel.settings.playerSliderStyle.collectAsStateWithLifecycle()
    val desktopLyricsPreset by viewModel.settings.desktopLyricsPreset.collectAsStateWithLifecycle()
    val hideRecents by viewModel.settings.hideRecents.collectAsStateWithLifecycle()
    val hideHomeVideos by viewModel.settings.hideHomeVideos.collectAsStateWithLifecycle()
    val hideTopPicks by viewModel.settings.hideTopPicks.collectAsStateWithLifecycle()
    val hideHomeMoods by viewModel.settings.hideHomeMoods.collectAsStateWithLifecycle()
    val squareVideoThumbnails by viewModel.settings.squareVideoThumbnails.collectAsStateWithLifecycle()
    val showPlayerDownloadButton by viewModel.settings.showPlayerDownloadButton.collectAsStateWithLifecycle()
    val smartFadeEnabled by viewModel.settings.smartFadeEnabled.collectAsStateWithLifecycle()

    SideEffect {
        VideoThumbnails.square = squareVideoThumbnails
    }

    val visibleHomeState = remember(homeState, hideRecents, hideHomeVideos, hideTopPicks, hideHomeMoods) {
        filterVisibleHomeState(
            state = homeState,
            hideRecents = hideRecents,
            hideHomeVideos = hideHomeVideos,
            hideTopPicks = hideTopPicks,
            hideHomeMoods = hideHomeMoods,
        )
    }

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
    var posterStudioOpen by remember { mutableStateOf(false) }
    var lyricVideoStudioOpen by remember { mutableStateOf(false) }
    var desktopReleaseNotesOpen by remember { mutableStateOf(false) }
    var manualMixPair by remember { mutableStateOf<Pair<Song, Song>?>(null) }
    var videoLyricsSplit by remember { mutableStateOf(true) }
    var playlistImportMode by remember { mutableStateOf<DesktopPlaylistImportMode?>(null) }
    var devicesDialogOpen by remember { mutableStateOf(false) }
    val emptyPeersFlow = remember { MutableStateFlow(emptyList<com.music.openchord.desktop.connect.DesktopConnectedPeer>()) }
    val connectedPeers by (viewModel.connectManager?.peers ?: emptyPeersFlow).collectAsStateWithLifecycle()

    var pendingSearchFocus by remember { mutableStateOf(false) }
    LaunchedEffect(searchFocusRequestCount) {
        if (searchFocusRequestCount > 0) {
            pendingSearchFocus = true
        }
    }
    LaunchedEffect(activeTab, pendingSearchFocus) {
        if ((activeTab == DesktopTab.HOME || activeTab == DesktopTab.SEARCH) && pendingSearchFocus) {
            runCatching { searchFocusRequester.requestFocus() }
            pendingSearchFocus = false
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    val colorScheme = desktopColorScheme(themeMode)
    val wordAnimation = remember(desktopLyricsPreset) {
        mapDesktopLyricsPresetToWordAnimation(desktopLyricsPreset)
    }

    MaterialTheme(colorScheme = colorScheme) {
        val railItemColors = NavigationRailItemDefaults.colors(
            selectedIconColor = MaterialTheme.colorScheme.onPrimary,
            selectedTextColor = MaterialTheme.colorScheme.onSurface,
            indicatorColor = MaterialTheme.colorScheme.primary,
            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CompositionLocalProvider(
            LocalPullToRefreshEnabled provides true,
            LocalCoverCornerRadiusDp provides coverCornerRadiusDp,
            LocalBlurStrengthDp provides blurStrengthDp,
            LocalBlurQuality provides blurQuality,
            LocalElementBlurEnabled provides elementBlur,
            LocalAnimationSpeed provides animationSpeed,
            LocalHomeStyle provides homeStyle,
            LocalPlaylistStyle provides playlistStyle,
            LocalPlayerSliderStyle provides playerSliderStyle,
            LocalMinimalPlayerMode provides minimalPlayerMode,
            LocalLyricsWordAnimation provides wordAnimation,
            LocalIsDesktopLayout provides true,
            LocalShelfRowChrome provides DesktopShelfRowChrome,
        ) {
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
                        if (!minimalPlayerMode) {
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
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                        ) {
                            if (!minimalPlayerMode) {
                                val appLogo = remember { DesktopAppIcon.bitmap() }
                                val discoverItems = listOf(
                                    Triple(DesktopTab.HOME, "Home", BitChordIcons.Home),
                                    Triple(DesktopTab.EXPLORE, "New", BitChordIcons.TabExplore),
                                    Triple(DesktopTab.MIXES, "Mixes", BitChordIcons.TabRadio),
                                )
                                val libraryItems = listOf(
                                    Triple(DesktopTab.LIBRARY, "Library", BitChordIcons.TabLibrary),
                                    Triple(DesktopTab.REPLAY, "Replay", Icons.Rounded.BarChart),
                                    Triple(DesktopTab.DOWNLOADS, "Downloads", BitChordIcons.Download),
                                    Triple(DesktopTab.LOCAL, "Local", Icons.Rounded.Folder),
                                )
                                val extraItems = listOf(
                                    Triple(DesktopTab.SOURCES, "Sources", Icons.Rounded.Cloud),
                                    Triple(DesktopTab.SETTINGS, "Settings", Icons.Rounded.Settings),
                                )
                                val accountLabel = if (signedIn) {
                                    (account?.name ?: activeSession?.name ?: "Account")
                                        .substringBefore(' ')
                                        .take(14)
                                } else {
                                    "Sign In"
                                }
                                val selectNavTab: (DesktopTab) -> Unit = { tab ->
                                    viewModel.clearDetail()
                                    onTextInputFocusChanged(false)
                                    viewModel.selectTab(tab)
                                }
                                val openAccountModal: () -> Unit = {
                                    if (signedIn) accountDialogOpen = true
                                    else viewModel.openSignIn()
                                }

                                if (windowWidth >= 900.dp) {
                                    // Apple Music-inspired translucent grouped sidebar
                                    val sidebarSurface = MaterialTheme.colorScheme.surface
                                    Column(
                                        modifier = Modifier
                                            .width(216.dp)
                                            .fillMaxHeight()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(
                                                        sidebarSurface.copy(alpha = 0.92f),
                                                        sidebarSurface.copy(alpha = 0.80f),
                                                    ),
                                                ),
                                            )
                                            .padding(horizontal = 12.dp, vertical = 14.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 6.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            if (appLogo != null) {
                                                Image(
                                                    bitmap = appLogo,
                                                    contentDescription = DesktopAppInfo.APP_NAME,
                                                    modifier = Modifier
                                                        .size(36.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .border(
                                                            1.dp,
                                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                                            RoundedCornerShape(10.dp),
                                                        ),
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = DesktopAppInfo.APP_NAME,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                )
                                                Surface(
                                                    onClick = { desktopReleaseNotesOpen = true },
                                                    shape = RoundedCornerShape(999.dp),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                                ) {
                                                    Text(
                                                        text = "v${DesktopAppInfo.versionName()}",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp),
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(Modifier.height(14.dp))

                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .verticalScroll(rememberScrollState()),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            DesktopSidebarSectionLabel("DISCOVER")
                                            discoverItems.forEach { (tab, label, icon) ->
                                                DesktopSidebarItem(
                                                    label = label,
                                                    icon = icon,
                                                    selected = detailStack.isEmpty() && activeTab == tab,
                                                    onClick = { selectNavTab(tab) },
                                                )
                                            }
                                            Spacer(Modifier.height(10.dp))
                                            DesktopSidebarSectionLabel("LIBRARY")
                                            libraryItems.forEach { (tab, label, icon) ->
                                                DesktopSidebarItem(
                                                    label = label,
                                                    icon = icon,
                                                    selected = detailStack.isEmpty() && activeTab == tab,
                                                    onClick = { selectNavTab(tab) },
                                                )
                                            }
                                            Spacer(Modifier.height(10.dp))
                                            DesktopSidebarSectionLabel("EXTRAS")
                                            extraItems.forEach { (tab, label, icon) ->
                                                DesktopSidebarItem(
                                                    label = label,
                                                    icon = icon,
                                                    selected = detailStack.isEmpty() && activeTab == tab,
                                                    onClick = { selectNavTab(tab) },
                                                )
                                            }
                                        }

                                        HorizontalDivider(
                                            modifier = Modifier.padding(vertical = 8.dp),
                                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                        )

                                        Surface(
                                            onClick = openAccountModal,
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (signInOpen || accountDialogOpen) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.AccountCircle,
                                                    contentDescription = "Account",
                                                    tint = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                                Text(
                                                    text = accountLabel,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    NavigationRail(
                                        modifier = Modifier.fillMaxHeight(),
                                        containerColor = MaterialTheme.colorScheme.surface,
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .verticalScroll(rememberScrollState()),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                if (appLogo != null) {
                                                    Image(
                                                        bitmap = appLogo,
                                                        contentDescription = DesktopAppInfo.APP_NAME,
                                                        modifier = Modifier
                                                            .size(34.dp)
                                                            .clip(RoundedCornerShape(9.dp)),
                                                    )
                                                }
                                                Text(
                                                    text = "v${DesktopAppInfo.versionName()}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .clickable { desktopReleaseNotesOpen = true }
                                                        .padding(horizontal = 4.dp, vertical = 1.dp),
                                                )
                                            }

                                            (discoverItems + libraryItems + listOf(Triple(DesktopTab.SOURCES, "Sources", Icons.Rounded.Cloud))).forEach { (tab, label, icon) ->
                                                NavigationRailItem(
                                                    selected = detailStack.isEmpty() && activeTab == tab,
                                                    onClick = { selectNavTab(tab) },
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
                                        }

                                        HorizontalDivider(
                                            modifier = Modifier
                                                .width(48.dp)
                                                .padding(vertical = 4.dp),
                                            color = MaterialTheme.colorScheme.outline,
                                        )

                                        NavigationRailItem(
                                            selected = detailStack.isEmpty() && activeTab == DesktopTab.SETTINGS,
                                            onClick = { selectNavTab(DesktopTab.SETTINGS) },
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
                                            selected = signInOpen || accountDialogOpen,
                                            onClick = openAccountModal,
                                            icon = {
                                                Icon(
                                                    imageVector = Icons.Rounded.AccountCircle,
                                                    contentDescription = "Account",
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = accountLabel.take(10),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            },
                                            colors = railItemColors,
                                        )
                                        Spacer(Modifier.height(8.dp))
                                    }
                                }

                                VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                            }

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
                                        downloadedIds = downloadedIds,
                                        downloadProgress = downloadProgress,
                                        onDownloadAll = { songs ->
                                            val pending = songs.filterNot {
                                                it.localPath != null ||
                                                    it.videoId.startsWith("local:") ||
                                                    it.videoId in downloadedIds
                                            }
                                            pending.forEach(viewModel::downloadSong)
                                            if (pending.isNotEmpty()) {
                                                viewModel.showMessage("Queued ${pending.size} track(s) for download")
                                            }
                                        },
                                        onDownloadSong = viewModel::downloadSong,
                                        onCancelDownload = viewModel::cancelDownload,
                                        onRemoveDownload = viewModel::removeDownload,
                                        onRenameLocalPlaylist = viewModel::renameLocalPlaylist,
                                        onDeleteLocalPlaylist = viewModel::deleteLocalPlaylist,
                                        onRemoveFromLocalPlaylist = viewModel::removeSongFromLocalPlaylist,
                                        onTextInputFocusChanged = onTextInputFocusChanged,
                                    )
                                } else {
                                    when (activeTab) {
                                        DesktopTab.HOME -> {
                                            val showingInlineSearch = query.isNotBlank() || searchResults != null
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                if (!minimalPlayerMode) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(
                                                                start = PAGE_GUTTER,
                                                                end = PAGE_GUTTER,
                                                                top = 12.dp,
                                                                bottom = 6.dp,
                                                            ),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        SearchField(
                                                            query = query,
                                                            onQueryChange = viewModel::updateSearchQuery,
                                                            onSubmit = viewModel::submitSearch,
                                                            focusRequester = searchFocusRequester,
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .onFocusChanged { focusState ->
                                                                    onTextInputFocusChanged(focusState.hasFocus)
                                                                },
                                                        )
                                                        if (!showingInlineSearch) {
                                                            DesktopRefreshButton(
                                                                refreshing = homeRefreshing,
                                                                onRefresh = viewModel::refreshHome,
                                                                contentDescription = "Refresh Home",
                                                            )
                                                        }
                                                    }
                                                }
                                                if (showingInlineSearch) {
                                                    DesktopSearchBody(
                                                        viewModel = viewModel,
                                                        query = query,
                                                        filter = filter,
                                                        currentSong = currentSong,
                                                        isPlaying = playbackState.isPlaying,
                                                        searchResults = searchResults,
                                                        searchLoadingMore = searchLoadingMore,
                                                        searchListState = searchListState,
                                                        searchScrollReset = searchScrollReset,
                                                        searchHistory = searchHistory,
                                                        suggestions = suggestions,
                                                        typeaheadResults = typeaheadResults,
                                                        exploreState = exploreState,
                                                        onCategoryClick = viewModel::openMoodGenre,
                                                        onRetryExplore = viewModel::loadExplore,
                                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                                    )
                                                } else {
                                                    HomeScreen(
                                                        state = visibleHomeState,
                                                        listState = homeListState,
                                                        onItemClick = { item, shelfTitle ->
                                                            val shelves = (visibleHomeState as? UiState.Success)?.data.orEmpty()
                                                            val shelf = shelves.firstOrNull { it.title == shelfTitle }
                                                            viewModel.openShelfItem(item, shelf)
                                                        },
                                                        onRetry = viewModel::loadHome,
                                                        refreshing = homeRefreshing,
                                                        onRefresh = viewModel::refreshHome,
                                                        pullState = homePullState,
                                                        contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
                                                        title = null,
                                                        signedIn = signedIn,
                                                        onSignIn = viewModel::openSignIn,
                                                        onLoadMore = viewModel::loadMoreHome,
                                                        loadingMore = homeLoadingMore,
                                                        recentlyPlayedLoading = homeRecentlyPlayedLoading && !hideRecents,
                                                        currentSong = currentSong,
                                                        isPlaying = playbackState.isPlaying,
                                                        topPicks = topPicks,
                                                        topPicksLoading = topPicksLoading,
                                                        listenerName = account?.name ?: activeSession?.name,
                                                        onTopPickClick = viewModel::openTopPick.takeUnless { hideTopPicks },
                                                        onMoodClick = viewModel::playMood.takeUnless { hideHomeMoods },
                                                        onMoodsShowAll = { viewModel.selectTab(DesktopTab.EXPLORE) },
                                                        artworkMotion = true,
                                                        onOpenVibePrompt = { viewModel.openVibePrompt() },
                                                        onQuickVibePrompt = { viewModel.openVibePrompt(it) },
                                                        modifier = Modifier.weight(1f).fillMaxWidth(),
                                                    )
                                                }
                                            }
                                        }

                                        DesktopTab.EXPLORE -> {
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                if (!minimalPlayerMode) {
                                                    DesktopFeedHeader(
                                                        title = "New",
                                                        refreshing = homeRefreshing,
                                                        onRefresh = viewModel::refreshHome,
                                                        refreshContentDescription = "Refresh New",
                                                    )
                                                }
                                                NewScreen(
                                                    state = visibleHomeState,
                                                    listState = exploreListState,
                                                    onItemClick = { item, shelf -> viewModel.openShelfItem(item, shelf) },
                                                    onRetry = viewModel::loadHome,
                                                    refreshing = homeRefreshing,
                                                    onRefresh = viewModel::refreshHome,
                                                    pullState = explorePullState,
                                                    contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
                                                    showTitle = false,
                                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                                )
                                            }
                                        }

                                        DesktopTab.MIXES -> {
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                if (!minimalPlayerMode) {
                                                    DesktopFeedHeader(
                                                        title = "Mixes",
                                                        refreshing = mixesRefreshing,
                                                        onRefresh = viewModel::refreshMixes,
                                                        refreshContentDescription = "Refresh Mixes",
                                                    )
                                                }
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
                                                    contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
                                                    onItemLongPress = { item -> viewModel.openShelfItem(item) },
                                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                                )
                                            }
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
                                                                icon = OpenChordLikeFilled,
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
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                if (!minimalPlayerMode) {
                                                    DesktopFeedHeader(
                                                        title = "Library",
                                                        refreshing = libraryRefreshing,
                                                        onRefresh = viewModel::refreshLibrary,
                                                        refreshContentDescription = "Refresh Library",
                                                    )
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
                                                    onImportSpotifyPlaylist = {
                                                        playlistImportMode = DesktopPlaylistImportMode.SPOTIFY
                                                    },
                                                    onImportPlaylistFile = {
                                                        playlistImportMode = DesktopPlaylistImportMode.FILE
                                                    },
                                                    onShowAll = viewModel::openLibraryShelfGrid,
                                                    replay = {
                                                        if (replaySnapshot.uniqueTrackCount > 0) {
                                                            LibraryReplaySummaryCard(
                                                                snapshot = replaySnapshot,
                                                                onOpenReplay = { viewModel.selectTab(DesktopTab.REPLAY) },
                                                                modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
                                                            )
                                                        }
                                                    },
                                                    onSignIn = viewModel::openSignIn,
                                                    onRetry = viewModel::loadLibrary,
                                                    refreshing = libraryRefreshing,
                                                    onRefresh = viewModel::refreshLibrary,
                                                    pullState = libraryPullState,
                                                    contentPadding = PaddingValues(top = 6.dp, bottom = 16.dp),
                                                    links = links,
                                                    deviceItems = emptyList(),
                                                    showTitle = false,
                                                    modifier = Modifier.weight(1f).fillMaxWidth(),
                                                )
                                            }
                                        }

                                        DesktopTab.REPLAY -> {
                                            DesktopReplayScreen(
                                                snapshot = replaySnapshot,
                                                currentSong = currentSong,
                                                isPlaying = playbackState.isPlaying,
                                                likedOverrides = likedOverrides,
                                                signedIn = signedIn,
                                                onPlayAll = { list -> viewModel.playQueue(list, 0) },
                                                onShuffleAll = { list ->
                                                    if (list.isNotEmpty()) viewModel.playQueue(list.shuffled(), 0)
                                                },
                                                onPlayAt = { list, idx -> viewModel.playQueue(list, idx) },
                                                onPlayNext = viewModel::enqueueNext,
                                                onAddToQueue = viewModel::addToQueue,
                                                onToggleLike = viewModel::toggleLike,
                                                onOpenArtist = { artist ->
                                                    val id = artist.id
                                                    if (!id.isNullOrBlank()) {
                                                        viewModel.openArtist(id, artist.name)
                                                    } else {
                                                        viewModel.updateSearchQuery(artist.name)
                                                        viewModel.submitSearch()
                                                        viewModel.selectTab(DesktopTab.SEARCH)
                                                    }
                                                },
                                                onOpenAlbum = { album ->
                                                    val id = album.id
                                                    if (!id.isNullOrBlank()) {
                                                        viewModel.openBrowse(
                                                            browseId = id,
                                                            title = album.name,
                                                            subtitle = album.subtitle,
                                                            thumbnailUrl = album.thumbnailUrl,
                                                            type = BrowseType.ALBUM,
                                                        )
                                                    } else {
                                                        val q = listOfNotNull(album.name, album.subtitle).joinToString(" ")
                                                        viewModel.updateSearchQuery(q)
                                                        viewModel.submitSearch()
                                                        viewModel.selectTab(DesktopTab.SEARCH)
                                                    }
                                                },
                                                onImportBackup = viewModel::importBackup,
                                                onOpenSignIn = viewModel::openSignIn,
                                                onShowMessage = viewModel::showMessage,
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
                                                onCancelDownload = viewModel::cancelDownload,
                                                onRemoveDownload = viewModel::removeDownload,
                                                onTextInputFocusChanged = onTextInputFocusChanged,
                                            )
                                        }

                                        DesktopTab.SEARCH -> {
                                            Column(modifier = Modifier.fillMaxSize()) {
                                                if (!minimalPlayerMode) {
                                                    SearchField(
                                                        query = query,
                                                        onQueryChange = viewModel::updateSearchQuery,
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
                                                }
                                                DesktopSearchBody(
                                                    viewModel = viewModel,
                                                    query = query,
                                                    filter = filter,
                                                    currentSong = currentSong,
                                                    isPlaying = playbackState.isPlaying,
                                                    searchResults = searchResults,
                                                    searchLoadingMore = searchLoadingMore,
                                                    searchListState = searchListState,
                                                    searchScrollReset = searchScrollReset,
                                                    searchHistory = searchHistory,
                                                    suggestions = suggestions,
                                                    typeaheadResults = typeaheadResults,
                                                    exploreState = exploreState,
                                                    onCategoryClick = viewModel::openMoodGenre,
                                                    onRetryExplore = viewModel::loadExplore,
                                                    modifier = Modifier.weight(1f).fillMaxWidth(),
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
                                                accountName = account?.name ?: activeSession?.name,
                                                onOpenSignIn = {
                                                    if (signedIn) accountDialogOpen = true
                                                    else viewModel.openSignIn()
                                                },
                                                replaySnapshot = replaySnapshot,
                                                onOpenReplay = { viewModel.selectTab(DesktopTab.REPLAY) },
                                                sourceManager = viewModel.sourceManager,
                                                audioLabController = viewModel.audioLabController,
                                                currentVolume = playbackState.volume,
                                                connectedPeerCount = connectedPeers.size,
                                                onOpenDevices = { devicesDialogOpen = true },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = connectHandoff != null && !minimalPlayerMode,
                            enter = fadeIn() + slideInVertically { it / 2 },
                            exit = fadeOut() + slideOutVertically { it / 2 },
                        ) {
                            connectHandoff?.let { candidate ->
                                ConnectHandoffBanner(
                                    candidate = candidate,
                                    localDeviceLabel = "PC",
                                    onContinue = viewModel::acceptConnectHandoff,
                                    onDismiss = viewModel::dismissConnectHandoff,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                )
                            }
                        }

                        if (!minimalPlayerMode) {
                            val isLiked = currentSong?.videoId?.let { likedOverrides[it] == LikeStatus.LIKE } == true
                            val isDownloaded = currentSong?.videoId in downloadedIds
                            val isDeviceLocal = currentSong?.localPath != null ||
                                currentSong?.videoId?.startsWith("local:") == true
                            val activeProgress = currentSong?.videoId?.let { downloadProgress[it] }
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
                                onOpenAppearance = {
                                    viewModel.collapsePlayer()
                                    viewModel.clearDetail()
                                    viewModel.selectTab(DesktopTab.SETTINGS)
                                },
                                videoModeEnabled = videoModeEnabled,
                                canSwitchAudioVideo = viewModel.canSwitchAudioVideo(currentSong),
                                onToggleVideoMode = {
                                    val turningOn = !videoModeEnabled
                                    viewModel.toggleVideoMode()
                                    if (turningOn) viewModel.expandPlayer()
                                },
                                onToggleAudioVideoVersion = {
                                    currentSong?.let { song ->
                                        val switchingToVideo = !song.isVideo
                                        viewModel.toggleAudioVideoVersion(song)
                                        if (switchingToVideo) viewModel.expandPlayer()
                                    }
                                },
                                isDownloaded = isDownloaded,
                                downloadProgress = activeProgress,
                                canDownload = currentSong != null && !isDeviceLocal,
                                onToggleDownload = {
                                    val song = currentSong ?: return@DesktopPlayerBar
                                    when {
                                        activeProgress != null -> viewModel.cancelDownload(song.videoId)
                                        isDownloaded -> viewModel.removeDownload(song.videoId)
                                        else -> viewModel.downloadSong(song)
                                    }
                                },
                                minimalPlayerMode = minimalPlayerMode,
                                onToggleMinimalMode = {
                                    viewModel.settings.setMinimalPlayerMode(!minimalPlayerMode)
                                },
                                floatingLyricsEnabled = floatingLyricsEnabled,
                                onToggleFloatingLyrics = {
                                    viewModel.settings.setFloatingLyricsEnabled(!floatingLyricsEnabled)
                                },
                                connectedPeerCount = connectedPeers.size,
                                onOpenDevices = { devicesDialogOpen = true },
                                showDownloadButton = showPlayerDownloadButton,
                                mixingActive = smartFadeEnabled && playbackState.isPlaying,
                            )
                        }
                    }
                }

                // Full-screen Now Playing overlay (Video + Lyrics split mode or NowPlayingScreen)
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
                            (repeatMode == RepeatModes.ALL && queue.size > 1) ||
                            (autoplayEnabled && currentSong != null && repeatMode != RepeatModes.ALL)

                        if (videoModeEnabled) {
                            DesktopVideoNowPlaying(
                                viewModel = viewModel,
                                song = playingSong,
                                playbackState = playbackState,
                                isLiked = isLiked,
                                shuffleEnabled = shuffleEnabled,
                                repeatMode = repeatMode,
                                minimalPlayerMode = minimalPlayerMode,
                                lyricsSplit = videoLyricsSplit,
                                lyrics = lyrics,
                                lyricsSource = lyricsSource,
                                lyricsProviderStates = lyricsProviderStates,
                                lyricsUnavailable = lyricsUnavailable,
                                onToggleLyricsSplit = { videoLyricsSplit = !videoLyricsSplit },
                                onExitMinimalMode = { viewModel.settings.setMinimalPlayerMode(false) },
                                onToggleMinimalMode = { viewModel.settings.setMinimalPlayerMode(!minimalPlayerMode) },
                                onOpenMenu = { playerMenuOpen = true },
                                onCollapse = viewModel::collapsePlayer,
                            )
                        } else {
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
                                onOpenManualMix = queue.getOrNull(currentIndex + 1)?.let { nextSong ->
                                    { manualMixPair = playingSong to nextSong }
                                },
                                onRequestCollapse = viewModel::collapsePlayer,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }

                if (minimalPlayerMode && !(playerExpanded && playingSong != null && videoModeEnabled)) {
                    MinimalModeExitPill(
                        onExit = { viewModel.settings.setMinimalPlayerMode(false) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(14.dp),
                    )
                }

                if (playerMenuOpen && playingSong != null) {
                    val isDownloaded = playingSong.videoId in downloadedIds
                    val isDeviceLocal = playingSong.localPath != null || playingSong.videoId.startsWith("local:")
                    DesktopNowPlayingMenuDialog(
                        song = playingSong,
                        isDownloaded = isDownloaded,
                        canDownload = !isDeviceLocal,
                        canSwitchAudioVideo = viewModel.canSwitchAudioVideo(playingSong),
                        videoModeEnabled = videoModeEnabled,
                        floatingLyricsEnabled = floatingLyricsEnabled,
                        onToggleFloatingLyrics = {
                            viewModel.settings.setFloatingLyricsEnabled(!floatingLyricsEnabled)
                            playerMenuOpen = false
                        },
                        onSwitchAudioVideo = {
                            playerMenuOpen = false
                            viewModel.toggleAudioVideoVersion(playingSong)
                        },
                        onToggleVideoMode = {
                            playerMenuOpen = false
                            viewModel.toggleVideoMode()
                        },
                        onDownload = {
                            playerMenuOpen = false
                            if (isDownloaded) {
                                viewModel.removeDownload(playingSong.videoId)
                            } else {
                                viewModel.downloadSong(playingSong)
                            }
                        },
                        onOpenAppearance = {
                            playerMenuOpen = false
                            viewModel.collapsePlayer()
                            viewModel.clearDetail()
                            viewModel.selectTab(DesktopTab.SETTINGS)
                        },
                        onOpenLyricsOffset = {
                            playerMenuOpen = false
                            lyricsOffsetOpen = true
                        },
                        onOpenPosterStudio = {
                            playerMenuOpen = false
                            posterStudioOpen = true
                        },
                        onOpenLyricVideoStudio = {
                            playerMenuOpen = false
                            lyricVideoStudioOpen = true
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

                if (posterStudioOpen && playingSong != null) {
                    val studioSongs = remember(playingSong, queue, replaySnapshot.recentTracks) {
                        buildList {
                            add(playingSong)
                            addAll(queue)
                            addAll(replaySnapshot.recentTracks.map(DesktopReplayTrack::toSong))
                        }.distinctBy { it.videoId }.take(24)
                    }
                    DesktopPosterStudioDialog(
                        initialSong = playingSong,
                        candidateSongs = studioSongs,
                        onShowMessage = viewModel::showMessage,
                        onDismiss = { posterStudioOpen = false },
                    )
                }

                if (lyricVideoStudioOpen && playingSong != null) {
                    DesktopLyricVideoStudioDialog(
                        song = playingSong,
                        lines = lyrics.orEmpty(),
                        initialMotionStyle = viewModel.settings.lyricMotionStyle.collectAsStateWithLifecycle().value,
                        initialOffsetMs = viewModel.settings.lyricsOffsetMs.collectAsStateWithLifecycle().value,
                        onShowMessage = viewModel::showMessage,
                        onDismiss = { lyricVideoStudioOpen = false },
                    )
                }

                if (signInOpen) {
                    DesktopSignInDialog(
                        onCookieCaptured = { cookie -> viewModel.completeSignIn(cookie) },
                        onSessionCaptured = { cookie, pageId, dataSyncId, authUser ->
                            viewModel.completeSignIn(
                                rawCookie = cookie,
                                pageId = pageId,
                                dataSyncId = dataSyncId,
                                authUser = authUser,
                            )
                        },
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

                if (devicesDialogOpen) {
                    viewModel.connectManager?.let { connect ->
                        DesktopDevicesDialog(
                            connect = connect,
                            onDismiss = { devicesDialogOpen = false },
                        )
                    }
                }

                playlistImportMode?.let { mode ->
                    DesktopPlaylistImportDialog(
                        initialMode = mode,
                        signedIn = signedIn,
                        onCreatePlaylist = viewModel::createImportedPlaylist,
                        onAppendSongsToPlaylist = viewModel::appendSongsToImportedPlaylist,
                        onOpenImportedPlaylist = { playlistId, title ->
                            val browseId = if (
                                DesktopLocalPlaylist.isLocalBrowseId(playlistId) ||
                                playlistId.startsWith("VL")
                            ) {
                                playlistId
                            } else {
                                "VL$playlistId"
                            }
                            viewModel.openBrowse(
                                browseId = browseId,
                                title = title,
                                type = BrowseType.PLAYLIST,
                            )
                        },
                        onShowMessage = viewModel::showMessage,
                        onTextInputFocusChanged = onTextInputFocusChanged,
                        onDismiss = { playlistImportMode = null },
                    )
                }

                if (vibePromptOpen) {
                    AlertDialog(
                        onDismissRequest = viewModel::closeVibePrompt,
                        confirmButton = {},
                        text = {
                            VibePromptSheetContent(
                                prompt = vibePromptInput,
                                onPromptChange = viewModel::setVibePromptInput,
                                loading = vibePromptLoading,
                                progressText = vibePromptProgress,
                                error = vibePromptError,
                                result = vibePromptResult,
                                onGenerate = viewModel::generateVibeMix,
                                onPlayAll = viewModel::playVibeMix,
                                onQueueAll = viewModel::queueVibeMix,
                                onSavePlaylist = viewModel::saveVibeMixAsPlaylist,
                                onTrackClick = { songs, idx ->
                                    viewModel.playQueue(songs, idx, startPositionMs = 0L, autoPlay = true)
                                    viewModel.closeVibePrompt()
                                },
                                onClose = viewModel::closeVibePrompt,
                            )
                        },
                    )
                }

                manualMixPair?.let { (outSong, inSong) ->
                    ManualMixSheet(
                        outSong = outSong,
                        inSong = inSong,
                        onApplied = { recipe ->
                            viewModel.showMessage("Saved ${recipe.preset.label} mix (${recipe.bars} bars)")
                        },
                        onDismiss = { manualMixPair = null },
                    )
                }

                if (desktopReleaseNotesOpen) {
                    AlertDialog(
                        onDismissRequest = { desktopReleaseNotesOpen = false },
                        title = { Text("OpenChord Desktop v${DesktopAppInfo.versionName()}") },
                        text = {
                            Column(
                                modifier = Modifier
                                    .heightIn(max = 360.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "What's New",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "• Apple-Style Sidebar & Floating Glass Player Bar: Translucent grouped sidebar, clickable version pill, New discovery tab, and merged Search browse categories.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    text = "• Manual AutoMix Studio & Mixing Ripple: Craft Spotify-style dual-waveform transitions with 6 presets and EQ/volume/FX curves directly from the queue Mix pill.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    text = "• 18 Lyric Motion Styles, Poster Studio & Lyric Video Studio: Live animated lyrics, shareable posters, and dynamic-duration MP4 lyric videos.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    text = "• Liquid Download Button, 3D Artwork Tilt & Wioland Lossless: One-tap player download morph, depth tilt, and Wioland/Wiochord Lossless in Source Catalog.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    text = "• OpenChord Connect & Audio Lab: Encrypted Phone ↔ PC handoff plus full parametric EQ, AutoEQ, and live DSP.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(
                                onClick = {
                                    desktopReleaseNotesOpen = false
                                    viewModel.checkForUpdates(userInitiated = true)
                                },
                            ) {
                                Text("Check for Updates")
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { desktopReleaseNotesOpen = false }) {
                                Text("Close")
                            }
                        },
                    )
                }

                DesktopBorderLightOverlay(
                    effect = borderEffect,
                    intensity = borderEffectIntensity,
                    thicknessDp = borderEffectThicknessDp,
                    syncEnergy = audioEnergy * borderSyncSensitivity,
                    customColorArgb = borderCustomColorArgb,
                    isPlaying = playbackState.isPlaying,
                )
            }
        }
    }
}

@Composable
private fun DesktopSidebarSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.sp,
            letterSpacing = 0.8.sp,
        ),
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
private fun DesktopSidebarItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    } else {
        Color.Transparent
    }
    val fg = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.84f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onSurface else fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DesktopFeedHeader(
    title: String,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    refreshContentDescription: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        DesktopRefreshButton(
            refreshing = refreshing,
            onRefresh = onRefresh,
            contentDescription = refreshContentDescription,
        )
    }
}

@Composable
private fun DesktopRefreshButton(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    contentDescription: String,
) {
    IconButton(
        onClick = onRefresh,
        enabled = !refreshing,
        modifier = Modifier.size(36.dp),
    ) {
        if (refreshing) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DesktopSearchBody(
    viewModel: DesktopViewModel,
    query: String,
    filter: com.music.bitchord.data.model.SearchFilter,
    currentSong: Song?,
    isPlaying: Boolean,
    searchResults: UiState<List<com.music.bitchord.data.model.SearchResult>>?,
    searchLoadingMore: Boolean,
    searchListState: androidx.compose.foundation.lazy.LazyListState,
    searchScrollReset: Int,
    searchHistory: List<SearchHistoryEntity>,
    suggestions: List<String>,
    typeaheadResults: List<com.music.bitchord.data.model.SearchResult>,
    exploreState: UiState<List<com.music.bitchord.data.model.MoodGenreSection>>? = null,
    onCategoryClick: ((com.music.bitchord.data.model.MoodGenre) -> Unit)? = null,
    onRetryExplore: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    SearchScreen(
        query = query,
        onQueryChange = viewModel::updateSearchQuery,
        filter = filter,
        currentSong = currentSong,
        isPlaying = isPlaying,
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
        exploreState = exploreState,
        onCategoryClick = onCategoryClick,
        onRetryExplore = onRetryExplore,
        contentPadding = PaddingValues(bottom = 16.dp),
        topPadding = 0.dp,
        showField = false,
        modifier = modifier,
    )
}

@Composable
private fun MinimalModeExitPill(
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onExit,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
        ),
        shadowElevation = 4.dp,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.FullscreenExit,
                contentDescription = "Exit Minimal Mode",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = "Exit Minimal (Esc)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun DesktopVideoNowPlaying(
    viewModel: DesktopViewModel,
    song: Song,
    playbackState: PlaybackStateSnapshot,
    isLiked: Boolean,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    minimalPlayerMode: Boolean,
    lyricsSplit: Boolean,
    lyrics: List<LyricLine>?,
    lyricsSource: LyricsSource?,
    lyricsProviderStates: Map<LyricsSource, LyricsProviderState>,
    lyricsUnavailable: Boolean,
    onToggleLyricsSplit: () -> Unit,
    onExitMinimalMode: () -> Unit,
    onToggleMinimalMode: () -> Unit,
    onOpenMenu: () -> Unit,
    onCollapse: () -> Unit,
) {
    val videoState by viewModel.videoController.state.collectAsStateWithLifecycle()

    Surface(
        color = Color.Black,
        modifier = Modifier.fillMaxSize(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar strictly outside MpvVideoSurface bounds
            if (minimalPlayerMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MinimalModeExitPill(onExit = onExitMinimalMode)
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    IconButton(onClick = onCollapse) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Collapse Player",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val statusSuffix = when (videoState.status) {
                            DesktopVideoStatus.RESOLVING -> " · Loading video…"
                            DesktopVideoStatus.PLAYING -> videoState.resolutionLabel?.let { " · $it" } ?: " · Video"
                            DesktopVideoStatus.UNAVAILABLE -> " · Video unavailable"
                            DesktopVideoStatus.ERROR -> " · Video error"
                            DesktopVideoStatus.IDLE -> ""
                        }
                        Text(
                            text = song.artist + statusSuffix,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (videoState.status == DesktopVideoStatus.ERROR ||
                        videoState.status == DesktopVideoStatus.UNAVAILABLE
                    ) {
                        OutlinedButton(
                            onClick = viewModel.videoController::retryCurrentVideo,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Retry Video")
                        }
                    }
                    FilterChip(
                        selected = lyricsSplit,
                        onClick = onToggleLyricsSplit,
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Lyrics,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(if (lyricsSplit) "Video + Lyrics" else "Lyrics") },
                    )
                    if (viewModel.canSwitchAudioVideo(song)) {
                        OutlinedButton(
                            onClick = { viewModel.toggleAudioVideoVersion(song) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Audiotrack,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (song.isVideo) "Audio Only" else "Music Video")
                        }
                    }
                    IconButton(onClick = viewModel::toggleVideoMode) {
                        Icon(
                            imageVector = Icons.Rounded.OndemandVideo,
                            contentDescription = "Exit Video View",
                            tint = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    IconButton(onClick = onToggleMinimalMode) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = "Minimal Mode",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onOpenMenu) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Player Menu",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                if ((videoState.status == DesktopVideoStatus.ERROR ||
                        videoState.status == DesktopVideoStatus.UNAVAILABLE) &&
                    !videoState.message.isNullOrBlank()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = videoState.message!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        TextButton(onClick = viewModel.videoController::retryCurrentVideo) {
                            Text("Retry")
                        }
                    }
                }
            }

            // Middle: MpvVideoSurface adjacent to LyricsPanel (ZERO Compose overlays inside MpvVideoSurface bounds)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .weight(if (lyricsSplit) 0.58f else 1f)
                        .fillMaxHeight()
                        .background(Color.Black),
                ) {
                    MpvVideoSurface(
                        engine = viewModel.engine,
                        videoController = viewModel.videoController,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                if (lyricsSplit) {
                    VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
                    DesktopVideoLyricsPane(
                        song = song,
                        lyrics = lyrics,
                        lyricsSource = lyricsSource,
                        lyricsProviderStates = lyricsProviderStates,
                        lyricsUnavailable = lyricsUnavailable,
                        isPlaying = playbackState.isPlaying,
                        playbackPosition = viewModel.playbackPosition,
                        onSeekToMs = viewModel::seekToMs,
                        onSelectProvider = viewModel::selectLyricsProvider,
                        modifier = Modifier
                            .weight(0.42f)
                            .fillMaxHeight(),
                    )
                }
            }

            // Bottom controls outside MpvVideoSurface bounds
            if (!minimalPlayerMode) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconButton(onClick = viewModel::toggleShuffle, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            tint = if (shuffleEnabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = viewModel::previous, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous")
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center,
                    ) {
                        IconButton(onClick = viewModel::togglePlayPause, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else BitChordIcons.Play,
                                contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                                tint = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                    IconButton(onClick = viewModel::next, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next")
                    }
                    IconButton(onClick = viewModel::cycleRepeatMode, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = if (repeatMode == RepeatModes.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat",
                            tint = if (repeatMode != RepeatModes.OFF) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    val durationMs = playbackState.durationMs.coerceAtLeast(0L)
                    val fraction = if (durationMs > 0L) {
                        (playbackState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    var scrubbing by remember { mutableStateOf(false) }
                    var scrubFraction by remember { mutableFloatStateOf(0f) }
                    val shownFraction = if (scrubbing) scrubFraction else fraction
                    val shownMs = if (scrubbing && durationMs > 0L) (scrubFraction * durationMs).toLong() else playbackState.positionMs

                    Text(
                        text = formatVideoTimeMs(shownMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ThinSlider(
                        value = shownFraction,
                        onValueChange = { next ->
                            scrubbing = true
                            scrubFraction = next.coerceIn(0f, 1f)
                        },
                        onValueChangeFinished = {
                            if (durationMs > 0L) viewModel.seekToMs((scrubFraction * durationMs).toLong())
                            scrubbing = false
                        },
                        enabled = durationMs > 0L,
                        isPlaying = playbackState.isPlaying,
                        idleHeight = 5.dp,
                        activeHeight = 9.dp,
                        touchHeight = 24.dp,
                        activeColor = MaterialTheme.colorScheme.primary,
                        inactiveColor = MaterialTheme.colorScheme.surfaceVariant,
                        thumbColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f).height(24.dp),
                    )
                    Text(
                        text = formatVideoTimeMs(durationMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    IconButton(onClick = { viewModel.toggleLike(song) }, modifier = Modifier.size(34.dp)) {
                        OpenChordLikeIcon(
                            isLiked = isLiked,
                            contentDescription = if (isLiked) "Unlike" else "Like",
                            tint = if (isLiked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    val vol = playbackState.volume.coerceIn(0f, 1f)
                    IconButton(
                        onClick = { viewModel.setVolume(if (vol > 0.01f) 0f else 0.75f) },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = if (vol <= 0.01f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (vol <= 0.01f) "Unmute" else "Mute",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopVideoLyricsPane(
    song: Song,
    lyrics: List<LyricLine>?,
    lyricsSource: LyricsSource?,
    lyricsProviderStates: Map<LyricsSource, LyricsProviderState>,
    lyricsUnavailable: Boolean,
    isPlaying: Boolean,
    playbackPosition: PlaybackPosition,
    onSeekToMs: (Long) -> Unit,
    onSelectProvider: (LyricsSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lines = lyrics.orEmpty()

    Column(
        modifier = modifier
            .background(Color(0xFF0E1017))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Lyrics",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
            lyricsSource?.let { source ->
                Text(
                    text = source.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.65f),
                )
            }
        }

        if (lyricsProviderStates.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                lyricsProviderStates.keys.forEach { provider ->
                    FilterChip(
                        selected = lyricsSource == provider,
                        onClick = { onSelectProvider(provider) },
                        label = { Text(provider.label, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }
        }

        HorizontalDivider(color = Color.White.copy(alpha = 0.14f))

        when {
            lyrics == null && !lyricsUnavailable -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            }

            lines.isEmpty() || lyricsUnavailable -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "Lyrics unavailable for this track",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.7f),
                    )
                }
            }

            else -> {
                SyncedLyricsPanel(
                    lines = lines,
                    trackKey = song.videoId,
                    position = playbackPosition,
                    looking = true,
                    isPlaying = isPlaying,
                    onSeekToLine = onSeekToMs,
                    centerFocus = true,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

private fun formatVideoTimeMs(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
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
    val artShape = coverCornerShape(6.dp)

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
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(artShape)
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
                    imageVector = if (isCurrent && isPlaying) Icons.Rounded.PlayArrow else BitChordIcons.MusicNote,
                    contentDescription = null,
                    tint = if (isCurrent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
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
        song.durationText?.takeIf { it.isNotBlank() }?.let { duration ->
            Text(
                text = duration,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
    canSwitchAudioVideo: Boolean,
    videoModeEnabled: Boolean,
    floatingLyricsEnabled: Boolean,
    onToggleFloatingLyrics: () -> Unit,
    onSwitchAudioVideo: () -> Unit,
    onToggleVideoMode: () -> Unit,
    onDownload: () -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenLyricsOffset: () -> Unit,
    onOpenPosterStudio: () -> Unit,
    onOpenLyricVideoStudio: () -> Unit,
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
                if (song.isVideo || videoModeEnabled) {
                    MenuDialogRow(
                        label = if (videoModeEnabled) "Hide Video Surface" else "Show Video Surface",
                        icon = Icons.Rounded.OndemandVideo,
                        onClick = onToggleVideoMode,
                    )
                }
                if (canSwitchAudioVideo) {
                    MenuDialogRow(
                        label = if (song.isVideo) "Switch to Audio-Only" else "Switch to Music Video",
                        icon = Icons.Rounded.Audiotrack,
                        onClick = onSwitchAudioVideo,
                    )
                }
                if (canDownload) {
                    MenuDialogRow(
                        label = if (isDownloaded) "Remove Download" else "Download Track",
                        icon = if (isDownloaded) Icons.Rounded.Delete else BitChordIcons.Download,
                        onClick = onDownload,
                    )
                }
                MenuDialogRow("Appearance & Skins", Icons.Rounded.Palette, onOpenAppearance)
                MenuDialogRow(
                    label = if (floatingLyricsEnabled) "Floating Lyrics: On" else "Floating Lyrics: Off",
                    icon = Icons.Rounded.PictureInPictureAlt,
                    onClick = onToggleFloatingLyrics,
                )
                MenuDialogRow("Sound & Lyric Offset", Icons.AutoMirrored.Rounded.PlaylistAdd, onOpenLyricsOffset)
                MenuDialogRow("Poster Studio", Icons.Rounded.Palette, onOpenPosterStudio)
                MenuDialogRow("Lyric Video Studio", Icons.Rounded.OndemandVideo, onOpenLyricVideoStudio)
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

private enum class ReplayFilterTab(val label: String) {
    TOP_TRACKS("Top Tracks"),
    RECENT("Recently Played"),
    ARTISTS("Top Artists"),
    ALBUMS("Top Albums"),
}

@Composable
private fun LibraryReplaySummaryCard(
    snapshot: DesktopReplaySnapshot,
    onOpenReplay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenReplay),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.BarChart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Replay & Imported History",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${snapshot.uniqueTrackCount} tracks · ${snapshot.totalPlays} plays · ${formatListenDuration(snapshot.totalMs)} (${snapshot.monthCount} month(s))",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(onClick = onOpenReplay) {
                Text("Open Replay")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopReplayScreen(
    snapshot: DesktopReplaySnapshot,
    currentSong: Song?,
    isPlaying: Boolean,
    likedOverrides: Map<String, LikeStatus>,
    signedIn: Boolean,
    onPlayAll: (List<Song>) -> Unit,
    onShuffleAll: (List<Song>) -> Unit,
    onPlayAt: (List<Song>, Int) -> Unit,
    onPlayNext: (Song) -> Unit,
    onAddToQueue: (Song) -> Unit,
    onToggleLike: (Song) -> Unit,
    onOpenArtist: (DesktopReplayEntity) -> Unit,
    onOpenAlbum: (DesktopReplayEntity) -> Unit,
    onImportBackup: (java.nio.file.Path) -> Result<com.music.openchord.desktop.platform.DesktopBackupSummary>,
    onOpenSignIn: () -> Unit,
    onShowMessage: (String) -> Unit,
) {
    var selectedTab by remember { mutableStateOf(ReplayFilterTab.TOP_TRACKS) }
    val uiScope = rememberCoroutineScope()
    val topSongs = remember(snapshot.topTracks) { snapshot.topTracks.map(DesktopReplayTrack::toSong) }
    val recentSongs = remember(snapshot.recentTracks) { snapshot.recentTracks.map(DesktopReplayTrack::toSong) }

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
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Replay & Listening History",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = if (snapshot.uniqueTrackCount > 0) {
                        "${snapshot.uniqueTrackCount} tracks · ${snapshot.topArtists.size} artists · ${snapshot.topAlbums.size} albums · ${formatListenDuration(snapshot.totalMs)}"
                    } else {
                        "Your mobile backup stats, top songs, artists, and recent plays appear here"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (topSongs.isNotEmpty()) {
                    Button(onClick = { onPlayAll(topSongs) }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Play Top")
                    }
                    OutlinedButton(onClick = { onShuffleAll(topSongs) }) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Shuffle")
                    }
                }
                OutlinedButton(
                    onClick = {
                        uiScope.launch {
                            val source = withContext(Dispatchers.IO) {
                                DesktopFilePicker.pickOpenFile(
                                    title = "Import OpenChord Mobile Backup",
                                    extensions = listOf("json"),
                                )
                            }
                            if (source != null) {
                                withContext(Dispatchers.IO) { onImportBackup(source) }.fold(
                                    onSuccess = { summary ->
                                        onShowMessage(
                                            "Imported ${summary.tracks} tracks across ${summary.months} month(s) and ${summary.settings} setting(s)",
                                        )
                                    },
                                    onFailure = { err ->
                                        onShowMessage(err.message ?: "Backup import failed")
                                    },
                                )
                            }
                        }
                    },
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import Backup…")
                }
            }
        }

        if (!signedIn) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Tip: Local mobile backups restore songs, stats, and preferences. Sign in to YouTube Music to sync your cloud playlists and liked songs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onOpenSignIn) {
                        Text("Sign In")
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (snapshot.uniqueTrackCount == 0) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                MessageState(
                    message = "No listening history or mobile backup data yet. Export a JSON backup from OpenChord Mobile and click 'Import Backup…' above, or listen to tracks here.",
                )
            }
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReplaySummaryPill(label = "Listen Time", value = formatListenDuration(snapshot.totalMs))
                ReplaySummaryPill(label = "Plays", value = snapshot.totalPlays.toString())
                ReplaySummaryPill(label = "Tracks", value = snapshot.uniqueTrackCount.toString())
                ReplaySummaryPill(label = "Artists", value = snapshot.topArtists.size.toString())
                ReplaySummaryPill(label = "Months", value = snapshot.monthCount.toString())
            }

            Spacer(Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ReplayFilterTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        leadingIcon = {
                            Icon(
                                imageVector = when (tab) {
                                    ReplayFilterTab.TOP_TRACKS -> Icons.Rounded.BarChart
                                    ReplayFilterTab.RECENT -> Icons.Rounded.History
                                    ReplayFilterTab.ARTISTS -> Icons.Rounded.Person
                                    ReplayFilterTab.ALBUMS -> Icons.Rounded.Album
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text(tab.label) },
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp),
            ) {
                when (selectedTab) {
                    ReplayFilterTab.TOP_TRACKS, ReplayFilterTab.RECENT -> {
                        val tracks = if (selectedTab == ReplayFilterTab.TOP_TRACKS) snapshot.topTracks else snapshot.recentTracks
                        val songList = if (selectedTab == ReplayFilterTab.TOP_TRACKS) topSongs else recentSongs
                        itemsIndexed(tracks, key = { idx, t -> "${selectedTab.name}:$idx:${t.videoId}" }) { index, entry ->
                            val song = songList[index]
                            val isCurrent = currentSong?.videoId == song.videoId
                            val isLiked = likedOverrides[song.videoId] == LikeStatus.LIKE
                            ReplayTrackRow(
                                rank = index + 1,
                                track = entry,
                                song = song,
                                isCurrent = isCurrent,
                                isPlaying = isCurrent && isPlaying,
                                isLiked = isLiked,
                                onPlay = { onPlayAt(songList, index) },
                                onPlayNext = { onPlayNext(song) },
                                onAddToQueue = { onAddToQueue(song) },
                                onToggleLike = { onToggleLike(song) },
                            )
                            if (index < tracks.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                )
                            }
                        }
                    }

                    ReplayFilterTab.ARTISTS, ReplayFilterTab.ALBUMS -> {
                        val entities = if (selectedTab == ReplayFilterTab.ARTISTS) snapshot.topArtists else snapshot.topAlbums
                        itemsIndexed(entities, key = { idx, e -> "${selectedTab.name}:$idx:${e.name}" }) { index, entity ->
                            ReplayEntityRow(
                                rank = index + 1,
                                entity = entity,
                                isArtist = selectedTab == ReplayFilterTab.ARTISTS,
                                onClick = {
                                    if (selectedTab == ReplayFilterTab.ARTISTS) onOpenArtist(entity)
                                    else onOpenAlbum(entity)
                                },
                            )
                            if (index < entities.lastIndex) {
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
}

@Composable
private fun ReplaySummaryPill(
    label: String,
    value: String,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReplayTrackRow(
    rank: Int,
    track: DesktopReplayTrack,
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
    val artShape = coverCornerShape(6.dp)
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
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(26.dp),
        )
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(artShape)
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
                    imageVector = if (isCurrent && isPlaying) Icons.Rounded.PlayArrow else BitChordIcons.MusicNote,
                    contentDescription = null,
                    tint = if (isCurrent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                color = if (isCurrent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val sub = listOfNotNull(
                track.artist.takeIf { it.isNotBlank() },
                track.albumName?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            Text(
                text = sub.ifBlank { track.videoId },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = "${track.plays}x · ${formatListenDuration(track.totalMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box {
            IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Play Now") },
                    onClick = {
                        menuExpanded = false
                        onPlay()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Play Next") },
                    onClick = {
                        menuExpanded = false
                        onPlayNext()
                    },
                )
                DropdownMenuItem(
                    text = { Text("Add to Queue") },
                    onClick = {
                        menuExpanded = false
                        onAddToQueue()
                    },
                )
                DropdownMenuItem(
                    text = { Text(if (isLiked) "Unlike" else "Like") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isLiked) OpenChordLikeFilled else OpenChordLikeOutlined,
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onToggleLike()
                    },
                )
            }
        }
    }
}

@Composable
private fun ReplayEntityRow(
    rank: Int,
    entity: DesktopReplayEntity,
    isArtist: Boolean,
    onClick: () -> Unit,
) {
    val artShape = if (isArtist) CircleShape else coverCornerShape(6.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = rank.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(26.dp),
        )
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(artShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (entity.thumbnailUrl != null) {
                AsyncImage(
                    model = entity.thumbnailUrl,
                    contentDescription = entity.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = if (isArtist) Icons.Rounded.Person else Icons.Rounded.Album,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entity.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            entity.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = "${entity.plays}x · ${formatListenDuration(entity.totalMs)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun formatListenDuration(totalMs: Long): String {
    val totalMinutes = (totalMs.coerceAtLeast(0L) / 60_000L)
    val hours = totalMinutes / 60L
    val mins = totalMinutes % 60L
    return when {
        hours > 0L -> "${hours}h ${mins}m"
        totalMinutes > 0L -> "${totalMinutes}m"
        else -> "${(totalMs.coerceAtLeast(0L) / 1000L)}s"
    }
}

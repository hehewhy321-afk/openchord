package com.music.openchord.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.appearance.LyricsWordAnimation
import com.music.bitchord.data.appearance.AudioVisualizerStyle
import com.music.bitchord.data.appearance.PlayerSliderStyle
import com.music.bitchord.ui.player.VisualizerStyleSelectorRow
import com.music.bitchord.data.scrobbling.ResonanceManager
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.AutomixPerformanceMode
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.EqualizerPreset
import com.music.bitchord.playback.audiolab.AudioLabController
import com.music.bitchord.ui.audiolab.AudioLabFlowHost
import com.music.bitchord.ui.audiolab.AudioLabHostBridge
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.data.lyrics.LyricMotionStyle
import com.music.bitchord.ui.player.LyricMotionStylePickerDialog
import com.music.bitchord.ui.player.LyricMotionStylePickerSurface
import com.music.bitchord.ui.player.LyricsWordAnimationEffects
import com.music.bitchord.ui.player.PlayerSliderStyleCard
import com.music.bitchord.ui.player.FloatingLyricsPreferences
import com.music.bitchord.ui.player.MAX_LYRICS_OFFSET_MS
import com.music.bitchord.ui.player.MIN_LYRICS_OFFSET_MS
import com.music.bitchord.data.sources.builtin.SharedSourceManager
import com.music.openchord.desktop.DesktopAppInfo
import com.music.openchord.desktop.os.DesktopFilePicker
import com.music.openchord.desktop.platform.DesktopBackup
import com.music.openchord.desktop.platform.DesktopBackupSummary
import com.music.openchord.desktop.platform.DesktopBorderEffect
import com.music.openchord.desktop.platform.DesktopDownloadQuality
import com.music.openchord.desktop.platform.DesktopLocalMusicSort
import com.music.openchord.desktop.platform.DesktopLyricsPreset
import com.music.openchord.desktop.platform.DesktopReplaySnapshot
import com.music.openchord.desktop.platform.DesktopSettingsStore
import com.music.openchord.desktop.platform.DesktopSourceRuntime
import com.music.openchord.desktop.platform.DesktopThemeMode
import com.music.openchord.desktop.platform.DesktopUpdateInfo
import java.nio.file.Path
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SettingsCategory(
    val label: String,
    val subtitle: String,
    val icon: ImageVector,
) {
    APPEARANCE("Appearance", "Themes, borders & Mochy Studio", Icons.Rounded.Palette),
    PLAYBACK("Playback", "Quality, automix, EQ & mpv", Icons.Rounded.GraphicEq),
    SOURCES("Sources", "Monochrome, Apple, JioSaavn & JS", Icons.Rounded.Extension),
    AUDIO_LAB("Audio Lab", "Parametric EQ, AutoEQ, 3D Sims & FX", Icons.Rounded.Equalizer),
    LYRICS("Lyrics", "Synced motion, glow & canvas", Icons.Rounded.Lyrics),
    DOWNLOADS("Library & Offline", "Downloads & local folders", Icons.Rounded.Folder),
    ACCOUNTS("Integrations", "YouTube, Discord & scrobbling", Icons.Rounded.Sync),
    CONTENT("System & Data", "Content filters, backups & updates", Icons.Rounded.Tune),
    FAQ("FAQ & Guide", "Setup, features & use cases", Icons.Rounded.Info),
}

/**
 * Responsive Desktop Settings screen with two-pane navigation rail, pill search bar,
 * segmented selectors, interactive live lyrics animation preview, and Mochy Customise Studio.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopSettingsScreen(
    settings: DesktopSettingsStore,
    downloadedCount: Int,
    pendingLikesCount: Int,
    signedIn: Boolean,
    traySupported: Boolean,
    onOpenAppearance: () -> Unit,
    onOpenDownloads: () -> Unit,
    onToggleDownloadLikedSongs: (Boolean) -> Unit,
    onRetryPendingSync: () -> Unit,
    onEqualizerEnabledChange: (Boolean) -> Unit,
    onEqualizerBandChange: (Int, Float) -> Unit,
    onEqualizerPresetSelect: (EqualizerPreset) -> Unit,
    onMinimizeToTrayChange: (Boolean) -> Unit,
    onAddLocalFolder: (String) -> Unit,
    onRemoveLocalFolder: (String) -> Unit,
    onRescanLocalLibrary: () -> Unit,
    onExportBackup: (Path) -> Result<Int>,
    onImportBackup: (Path) -> Result<DesktopBackupSummary>,
    onShowMessage: (String) -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
    availableUpdate: DesktopUpdateInfo? = null,
    checkingForUpdates: Boolean = false,
    onDiscordRpcEnabledChange: (Boolean) -> Unit = settings::setDiscordRpcEnabled,
    onCheckForUpdates: () -> Unit = {},
    onOpenUpdateUrl: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    onThemeModeChange: (DesktopThemeMode) -> Unit = settings::setThemeMode,
    onMinimalPlayerModeChange: (Boolean) -> Unit = settings::setMinimalPlayerMode,
    onBorderEffectChange: (DesktopBorderEffect) -> Unit = settings::setBorderEffect,
    accountName: String? = null,
    onOpenSignIn: () -> Unit = {},
    replaySnapshot: DesktopReplaySnapshot = DesktopReplaySnapshot(),
    onOpenReplay: () -> Unit = {},
    sourceManager: SharedSourceManager = DesktopSourceRuntime.manager,
    audioLabController: AudioLabController? = null,
    currentVolume: Float = 0.7f,
    connectedPeerCount: Int = 0,
    onOpenDevices: () -> Unit = {},
) {
    var selectedCategory by remember { mutableStateOf(SettingsCategory.APPEARANCE) }
    var searchQuery by remember { mutableStateOf("") }
    var releaseNotesOpen by remember { mutableStateOf(false) }
    val normalizedQuery = searchQuery.trim().lowercase(Locale.ROOT)
    val isSearching = normalizedQuery.isNotEmpty()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 760.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar with header & pill search input
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.65f))
                    .padding(horizontal = PAGE_GUTTER, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 20.dp)) {
                            Text(
                                text = "Settings",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = if (isSearching) {
                                    "Showing matches for \"$searchQuery\""
                                } else {
                                    "${selectedCategory.label} · ${selectedCategory.subtitle}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        SettingsPillSearchBar(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            onTextInputFocusChanged = onTextInputFocusChanged,
                            modifier = Modifier.widthIn(min = 280.dp, max = 380.dp),
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        SettingsPillSearchBar(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            onTextInputFocusChanged = onTextInputFocusChanged,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (!isSearching) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SettingsCategory.entries.forEach { category ->
                                    FilterChip(
                                        selected = selectedCategory == category,
                                        onClick = { selectedCategory = category },
                                        leadingIcon = {
                                            Icon(category.icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                        },
                                        label = { Text(category.label) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (isWide && !isSearching) {
                    Column(
                        modifier = Modifier
                            .width(256.dp)
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.20f))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            SettingsCategory.entries.forEach { category ->
                                val selected = selectedCategory == category
                                val bgColor by animateColorAsState(
                                    targetValue = if (selected) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    } else {
                                        Color.Transparent
                                    },
                                    animationSpec = tween(160),
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(bgColor)
                                        .then(
                                            if (selected) {
                                                Modifier.border(
                                                    1.dp,
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                                                    RoundedCornerShape(12.dp),
                                                )
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .clickable(role = Role.Tab) { selectedCategory = category }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .height(22.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            ),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            .background(
                                                if (selected) {
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = category.icon,
                                            contentDescription = null,
                                            tint = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = category.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.onSurface
                                            } else {
                                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.82f)
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = category.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { releaseNotesOpen = true }
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    RoundedCornerShape(12.dp),
                                ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (availableUpdate != null) {
                                                MaterialTheme.colorScheme.secondary
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                        ),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "OpenChord v${DesktopAppInfo.versionName()}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = availableUpdate?.let { "v${it.version} ready" } ?: "Desktop Edition",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                }

                if (!isSearching && selectedCategory == SettingsCategory.AUDIO_LAB && audioLabController != null) {
                    val wifiQuality by settings.audioQualityWifi.collectAsStateWithLifecycle()
                    val crossfadeSeconds by settings.crossfadeSeconds.collectAsStateWithLifecycle()
                    val smartFadeEnabled by settings.smartFadeEnabled.collectAsStateWithLifecycle()
                    val loudnessNorm by settings.loudnessNormalization.collectAsStateWithLifecycle()
                    val qualities = AudioQuality.entries
                    val qualityIdx = qualities.indexOf(wifiQuality).coerceAtLeast(0)
                    val qualityRes = when (wifiQuality) {
                        AudioQuality.LOW -> 0.15f
                        AudioQuality.MEDIUM -> 0.45f
                        AudioQuality.HIGH -> 0.72f
                        AudioQuality.LOSSLESS -> 1f
                    }
                    val transIdx = when {
                        smartFadeEnabled -> 2
                        crossfadeSeconds > 0f -> 1
                        else -> 0
                    }
                    val desktopHost = AudioLabHostBridge(
                        qualitySummary = wifiQuality.label,
                        qualityResolution = qualityRes,
                        transitionSummary = when (transIdx) {
                            2 -> "Automix"
                            1 -> "Crossfade ${crossfadeSeconds.toInt()}s"
                            else -> "Off"
                        },
                        transitionActive = transIdx != 0,
                        audioPassSummary = "mpv Audio",
                        usbDacPlugged = false,
                        bitPerfectBypassActive = false,
                        normalizationEnabled = loudnessNorm,
                        onNormalizationChange = settings::setLoudnessNormalization,
                        currentVolume = currentVolume,
                        atmosDecoderLabel = "mpv FFmpeg",
                        atmosSpatializerLabel = "lavfi DSP",
                        qualityOptions = qualities.map { it.label },
                        selectedQualityIndex = qualityIdx,
                        onSelectQualityIndex = { idx -> qualities.getOrNull(idx)?.let(settings::setAudioQualityWifi) },
                        qualityFootnote = "Controls desktop streaming quality ceiling for mpv playback.",
                        transitionOptions = listOf("Off", "Crossfade", "Automix"),
                        selectedTransitionIndex = transIdx,
                        onSelectTransitionIndex = { idx ->
                            when (idx) {
                                0 -> {
                                    settings.setSmartFadeEnabled(false)
                                    settings.setCrossfadeSeconds(0f)
                                }
                                1 -> {
                                    settings.setSmartFadeEnabled(false)
                                    if (crossfadeSeconds <= 0f) settings.setCrossfadeSeconds(4f)
                                }
                                else -> settings.setSmartFadeEnabled(true)
                            }
                        },
                        crossfadeSeconds = crossfadeSeconds.coerceAtLeast(1f),
                        onCrossfadeSecondsChange = { sec -> settings.setCrossfadeSeconds(sec.coerceIn(0f, 12f)) },
                        gaplessEnabled = true,
                        onGaplessChange = {},
                        audioPassEnabled = false,
                        onAudioPassChange = { onShowMessage("Select an exclusive output device in mpv Audio Device settings.") },
                        audioPassRouteDetail = "mpv lavfi DSP pipeline",
                        audioPassFootnote = "All Mochy Audio Lab effects compile into an ordered real-time mpv lavfi filtergraph.",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(topStart = 16.dp)),
                    ) {
                        AudioLabFlowHost(
                            controller = audioLabController,
                            host = desktopHost,
                            onExit = { selectedCategory = SettingsCategory.PLAYBACK },
                        )
                    }
                } else Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = PAGE_GUTTER, vertical = 18.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 940.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        val showAppearance = shouldShowSection(
                            isSearching, normalizedQuery, selectedCategory, SettingsCategory.APPEARANCE,
                            "appearance theme dark light system minimal zen border light neon prism aurora mochy studio deck skin font typography blur corner radius slider progress bar scrubber seekbar wavy equalizer neon glow segmented dot matrix dual ribbon stepped vu",
                        )
                        val showPlayback = shouldShowSection(
                            isSearching, normalizedQuery, selectedCategory, SettingsCategory.PLAYBACK,
                            "playback audio quality streaming wifi cellular premium crossfade automix smart fade skip silence sleep timer spatial loudness normalize direct source equalizer eq mpv audio lab reverb 8d 3d sims mixer autoeq parametric pitch speed volume curve",
                        )
                        val showLyrics = shouldShowSection(
                            isSearching, normalizedQuery, selectedCategory, SettingsCategory.LYRICS,
                            "lyrics synced syllable glow blur preset motion wave karaoke offset translation canvas spotify word by word spring bump",
                        )
                        val showSources = shouldShowSection(
                            isSearching, normalizedQuery, selectedCategory, SettingsCategory.SOURCES,
                            "sources modules monochrome apple music jiosaavn flac lossless js plugin spine catalog health check server priority",
                        )
                        val showDownloads = shouldShowSection(
                            isSearching, normalizedQuery, selectedCategory, SettingsCategory.DOWNLOADS,
                            "downloads offline liked songs quality lossless cache limit local music folders rescan sort filter",
                        )
                        val showAccounts = shouldShowSection(
                            isSearching, normalizedQuery, selectedCategory, SettingsCategory.ACCOUNTS,
                            "accounts youtube login sign in devices connect phone pc pair handoff discord rich presence details audio quality activity lastfm last.fm scrobble listenbrainz resonance api key server token",
                        )
                        val showContent = shouldShowSection(
                            isSearching, normalizedQuery, selectedCategory, SettingsCategory.CONTENT,
                            "content prefer music only hide recents videos top picks moods square thumbnails reduce animation blur blend nerd stats best part listen together backup export import restore mobile data updates",
                        )
                        val showFaq = shouldShowSection(
                            isSearching, normalizedQuery, selectedCategory, SettingsCategory.FAQ,
                            "faq help guide setup how to use case wioland automix manual mix offline canvas playlist folder custom artwork tilt 3d studio poster lyric video connect lock screen vibe mix dj equalizer audio lab",
                        )

                        if (isSearching && !showAppearance && !showPlayback && !showSources && !showLyrics && !showDownloads && !showAccounts && !showContent && !showFaq) {
                            SettingsSectionCard(
                                icon = Icons.Rounded.Search,
                                title = "No matching settings",
                                subtitle = "Try another keyword",
                            ) {
                                Text(
                                    text = "No settings matched \"$searchQuery\". Try searching for theme, crossfade, border, lyrics, backup, login, or mpv.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        if (showAppearance) {
                            AppearanceAndStudioSection(
                                settings = settings,
                                traySupported = traySupported,
                                onOpenAppearance = onOpenAppearance,
                                onMinimizeToTrayChange = onMinimizeToTrayChange,
                                onThemeModeChange = onThemeModeChange,
                                onMinimalPlayerModeChange = onMinimalPlayerModeChange,
                                onBorderEffectChange = onBorderEffectChange,
                                onShowMessage = onShowMessage,
                            )
                        }

                        if (showPlayback) {
                            PlaybackAndAudioSection(
                                settings = settings,
                                onEqualizerEnabledChange = onEqualizerEnabledChange,
                                onEqualizerBandChange = onEqualizerBandChange,
                                onEqualizerPresetSelect = onEqualizerPresetSelect,
                                onShowMessage = onShowMessage,
                                onTextInputFocusChanged = onTextInputFocusChanged,
                                onOpenAudioLab = if (audioLabController != null) {
                                    {
                                        searchQuery = ""
                                        selectedCategory = SettingsCategory.AUDIO_LAB
                                    }
                                } else null,
                            )
                        }

                        if (showSources) {
                            DesktopSourcesSection(
                                sourceManager = sourceManager,
                                onShowMessage = onShowMessage,
                                onTextInputFocusChanged = onTextInputFocusChanged,
                            )
                        }

                        if (showLyrics) {
                            LyricsAndVisualsSection(
                                settings = settings,
                                onTextInputFocusChanged = onTextInputFocusChanged,
                            )
                        }

                        if (showDownloads) {
                            DownloadsAndLocalSection(
                                settings = settings,
                                downloadedCount = downloadedCount,
                                pendingLikesCount = pendingLikesCount,
                                signedIn = signedIn,
                                onOpenDownloads = onOpenDownloads,
                                onToggleDownloadLikedSongs = onToggleDownloadLikedSongs,
                                onRetryPendingSync = onRetryPendingSync,
                                onAddLocalFolder = onAddLocalFolder,
                                onRemoveLocalFolder = onRemoveLocalFolder,
                                onRescanLocalLibrary = onRescanLocalLibrary,
                            )
                        }

                        if (showAccounts) {
                            AccountsScrobbleDiscordSection(
                                settings = settings,
                                signedIn = signedIn,
                                accountName = accountName,
                                connectedPeerCount = connectedPeerCount,
                                onOpenDevices = onOpenDevices,
                                onOpenSignIn = onOpenSignIn,
                                onDiscordRpcEnabledChange = onDiscordRpcEnabledChange,
                                onShowMessage = onShowMessage,
                                onTextInputFocusChanged = onTextInputFocusChanged,
                            )
                        }

                        if (showContent) {
                            ContentBackupUpdatesSection(
                                settings = settings,
                                availableUpdate = availableUpdate,
                                checkingForUpdates = checkingForUpdates,
                                replaySnapshot = replaySnapshot,
                                onOpenReplay = onOpenReplay,
                                onExportBackup = onExportBackup,
                                onImportBackup = onImportBackup,
                                onShowMessage = onShowMessage,
                                onCheckForUpdates = onCheckForUpdates,
                                onOpenUpdateUrl = onOpenUpdateUrl,
                            )
                        }

                        if (showFaq) {
                            DesktopFaqSection()
                        }

                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }

    if (releaseNotesOpen) {
        AlertDialog(
            onDismissRequest = { releaseNotesOpen = false },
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
                        text = "• Apple-Style Desktop Shell & Floating Glass Player Bar: Translucent grouped sidebar with clickable version release notes, New discovery tab, and merged Search browse categories.",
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
                        text = "• Liquid Download Button, 3D Artwork Tilt & Wioland Lossless: One-tap player download state morph, subtle cover tilt, and Wioland/Wiochord Lossless in Source Catalog.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "• OpenChord Connect, Playlist Search/Sort & Multi-Format Import: Pair Phone ↔ PC, filter & sort tracks, and import CSV/M3U/PLS/XSPF/JSON/TXT playlists.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "• Mochy Audio Lab & Sources: Full parametric EQ, AutoEQ presets, DSP effects, and pluggable lossless sources.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        releaseNotesOpen = false
                        onCheckForUpdates()
                    },
                ) {
                    Text("Check for Updates")
                }
            },
            confirmButton = {
                TextButton(onClick = { releaseNotesOpen = false }) {
                    Text("Close")
                }
            },
        )
    }
}

@Composable
private fun SettingsPillSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier
            .height(42.dp)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(24.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (query.isEmpty()) {
                    Text(
                        text = "Search settings…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                )
            }
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun <T> SegmentedOptionSelector(
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = modifier
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        )
                        .clickable { onSelect(option) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = labelOf(option),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun shouldShowSection(
    isSearching: Boolean,
    query: String,
    selectedCategory: SettingsCategory,
    sectionCategory: SettingsCategory,
    keywords: String,
): Boolean {
    if (!isSearching) return selectedCategory == sectionCategory
    return keywords.contains(query) || sectionCategory.label.lowercase(Locale.ROOT).contains(query)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppearanceAndStudioSection(
    settings: DesktopSettingsStore,
    traySupported: Boolean,
    onOpenAppearance: () -> Unit,
    onMinimizeToTrayChange: (Boolean) -> Unit,
    onThemeModeChange: (DesktopThemeMode) -> Unit,
    onMinimalPlayerModeChange: (Boolean) -> Unit,
    onBorderEffectChange: (DesktopBorderEffect) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val themeMode by settings.themeMode.collectAsStateWithLifecycle()
    val minimalPlayerMode by settings.minimalPlayerMode.collectAsStateWithLifecycle()
    val borderEffect by settings.borderEffect.collectAsStateWithLifecycle()
    val minimizeToTray by settings.minimizeToTray.collectAsStateWithLifecycle()
    val deckLayout by settings.deckLayout.collectAsStateWithLifecycle()
    val playerSliderStyle by settings.playerSliderStyle.collectAsStateWithLifecycle()
    val visualizerStyle by settings.visualizerStyle.collectAsStateWithLifecycle()
    val artwork3dTilt by settings.artwork3dTilt.collectAsStateWithLifecycle()
    val showPlayerDownloadButton by settings.showPlayerDownloadButton.collectAsStateWithLifecycle()
    val showResumeBanner by settings.showResumeBanner.collectAsStateWithLifecycle()
    var inlineStudioExpanded by remember { mutableStateOf(false) }

    // Mochy Customise Studio hero card
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.08f),
                            Color.Transparent,
                        ),
                    ),
                )
                .padding(18.dp),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.widthIn(max = 520.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "Mochy Customise Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Active deck: ${deckLayout.displayName} · 9 hardware decks, 7 modern styles, custom fonts & skins",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { inlineStudioExpanded = !inlineStudioExpanded }) {
                        Text(if (inlineStudioExpanded) "Hide Inline" else "Customize Inline")
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = if (inlineStudioExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Button(onClick = onOpenAppearance) {
                        Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Studio")
                    }
                }
            }
        }
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Palette,
        title = "Theme, Window Behavior & Border Lights",
        subtitle = "Switch light/dark appearance, fullscreen zen mode, tray close behavior, and reactive edge lights",
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.widthIn(max = 360.dp)) {
                Text("Desktop Theme Mode", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Applies across navigation, settings, and Windows title bar",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SegmentedOptionSelector(
                options = DesktopThemeMode.entries,
                selected = themeMode,
                labelOf = { it.label },
                onSelect = onThemeModeChange,
            )
        }

        SettingsRowDivider()

        SettingsSwitchRow(
            title = "Minimal / Zen Fullscreen Mode",
            subtitle = "Hide chrome and navigation for distraction-free playback (F11 or Ctrl+Shift+M)",
            checked = minimalPlayerMode,
            onCheckedChange = onMinimalPlayerModeChange,
        )

        SettingsRowDivider()

        Text("Reactive Border Light Effect", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DesktopBorderEffect.entries.forEach { effect ->
                FilterChip(
                    selected = borderEffect == effect,
                    onClick = { onBorderEffectChange(effect) },
                    label = { Text(effect.displayName) },
                )
            }
        }

        SettingsRowDivider()

        SettingsSwitchRow(
            title = "Minimize to System Tray on Close",
            subtitle = if (traySupported) {
                "Keep OpenChord running in the tray when closing the window"
            } else {
                "System tray is unavailable in this desktop session"
            },
            checked = minimizeToTray,
            onCheckedChange = onMinimizeToTrayChange,
            enabled = traySupported,
        )

        SettingsRowDivider()

        SettingsSwitchRow(
            title = "3D Artwork Tilt",
            subtitle = "Add subtle depth tilt and sheen to album artwork in Now Playing",
            checked = artwork3dTilt,
            onCheckedChange = settings::setArtwork3dTilt,
        )
        SettingsSwitchRow(
            title = "Download button in player",
            subtitle = "Show the interactive liquid-glass download button beside Like",
            checked = showPlayerDownloadButton,
            onCheckedChange = settings::setShowPlayerDownloadButton,
        )
        SettingsSwitchRow(
            title = "Resume album & playlist banner",
            subtitle = "Offer quick resume when returning to an album or playlist",
            checked = showResumeBanner,
            onCheckedChange = settings::setShowResumeBanner,
        )
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Tune,
        title = "Player Slider & Progress Bar Style",
        subtitle = "Active: ${playerSliderStyle.displayName} · Live animated progress bars across player layouts",
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val cols = when {
                maxWidth >= 760.dp -> 4
                maxWidth >= 460.dp -> 2
                else -> 1
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PlayerSliderStyle.entries.chunked(cols).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        rowItems.forEach { style ->
                            PlayerSliderStyleCard(
                                style = style,
                                selected = playerSliderStyle == style,
                                onClick = { settings.setPlayerSliderStyle(style) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        repeat(cols - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Tune,
        title = "Live Audio Visualizer",
        subtitle = "Active: ${visualizerStyle.displayName} · ${visualizerStyle.subtitle}",
    ) {
        VisualizerStyleSelectorRow(
            selected = visualizerStyle,
            onSelect = settings::setVisualizerStyle,
        )
    }

    AnimatedVisibility(visible = inlineStudioExpanded) {
        SettingsSectionCard(
            icon = Icons.Rounded.Tune,
            title = "Inline Customise Studio",
            subtitle = "Fine-tune player decks, fonts, blur, corner rounding, and border lighting",
        ) {
            DesktopAppearanceStudioContent(
                settings = settings,
                onShowMessage = onShowMessage,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaybackAndAudioSection(
    settings: DesktopSettingsStore,
    onEqualizerEnabledChange: (Boolean) -> Unit,
    onEqualizerBandChange: (Int, Float) -> Unit,
    onEqualizerPresetSelect: (EqualizerPreset) -> Unit,
    onShowMessage: (String) -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
    onOpenAudioLab: (() -> Unit)? = null,
) {
    val audioLabState by settings.audioLabState.collectAsStateWithLifecycle()
    val audioQualityWifi by settings.audioQualityWifi.collectAsStateWithLifecycle()
    val audioQualityCellular by settings.audioQualityCellular.collectAsStateWithLifecycle()
    val youtubePremiumAudio by settings.youtubePremiumAudio.collectAsStateWithLifecycle()
    val directSourceStream by settings.directSourceStream.collectAsStateWithLifecycle()
    val autoplay by settings.autoplay.collectAsStateWithLifecycle()
    val dontRepeatSuggestions by settings.dontRepeatSuggestions.collectAsStateWithLifecycle()
    val crossfadeSeconds by settings.crossfadeSeconds.collectAsStateWithLifecycle()
    val smartFadeEnabled by settings.smartFadeEnabled.collectAsStateWithLifecycle()
    val automixPerformanceMode by settings.automixPerformanceMode.collectAsStateWithLifecycle()
    val skipSilence by settings.skipSilence.collectAsStateWithLifecycle()
    val sleepTimerFadeOut by settings.sleepTimerFadeOut.collectAsStateWithLifecycle()
    val loudnessNormalization by settings.loudnessNormalization.collectAsStateWithLifecycle()
    val loudnessOffOnSpeaker by settings.loudnessOffOnSpeaker.collectAsStateWithLifecycle()
    val spatialAudio by settings.spatialAudio.collectAsStateWithLifecycle()
    val smartVersionAlignment by settings.smartVersionAlignment.collectAsStateWithLifecycle()
    val equalizerEnabled by settings.equalizerEnabled.collectAsStateWithLifecycle()
    val equalizerBands by settings.equalizerBands.collectAsStateWithLifecycle()
    val equalizerPreset by settings.equalizerPreset.collectAsStateWithLifecycle()
    val soundStyle by settings.soundStyle.collectAsStateWithLifecycle()
    val soundPitchSemitones by settings.soundPitchSemitones.collectAsStateWithLifecycle()
    val soundOctave by settings.soundOctave.collectAsStateWithLifecycle()
    val soundRoom by settings.soundRoom.collectAsStateWithLifecycle()
    val playbackSpeed by settings.playbackSpeed.collectAsStateWithLifecycle()
    val mpvPathOverride by settings.mpvPathOverride.collectAsStateWithLifecycle()

    var mpvInput by remember(mpvPathOverride) { mutableStateOf(mpvPathOverride.orEmpty()) }
    val uiScope = rememberCoroutineScope()

    if (onOpenAudioLab != null) {
        SettingsSectionCard(
            icon = Icons.Rounded.Equalizer,
            title = "Mochy Audio Lab",
            subtitle = if (audioLabState.shapesSound || !audioLabState.playback.isNormal || audioLabState.volume.enabled) {
                "Parametric EQ, AutoEQ, 3D Sims, Mixer & Audio FX active on mpv"
            } else {
                "Parametric EQ, 21 Presets, AutoEQ, 3D Sims, Mixer, Reverb, 8D, Spatial & Volume Curve"
            },
            trailing = {
                FilledTonalButton(onClick = onOpenAudioLab) {
                    Icon(Icons.Rounded.Equalizer, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Audio Lab")
                }
            },
        ) {
            Text(
                text = "Shapes real-time desktop audio via an ordered mpv lavfi DSP graph with nonlinear volume curve and independent pitch/speed control.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Headphones,
        title = "Streaming & Queue Behavior",
        subtitle = "Preferred audio ceilings and automatic queue continuation",
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Unmetered / Wi-Fi Quality", style = MaterialTheme.typography.titleSmall)
            SegmentedOptionSelector(
                options = AudioQuality.entries,
                selected = audioQualityWifi,
                labelOf = { it.label },
                onSelect = settings::setAudioQualityWifi,
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Metered Network Quality", style = MaterialTheme.typography.titleSmall)
            SegmentedOptionSelector(
                options = AudioQuality.entries,
                selected = audioQualityCellular,
                labelOf = { it.label },
                onSelect = settings::setAudioQualityCellular,
            )
        }

        SettingsRowDivider()

        SettingsSwitchRow(
            title = "YouTube Premium Audio",
            subtitle = "Prefer signed-in ~256 kbps Opus stream when your account holds Premium",
            checked = youtubePremiumAudio,
            onCheckedChange = settings::setYoutubePremiumAudio,
        )
        SettingsSwitchRow(
            title = "Direct Source Stream",
            subtitle = "Start tracks straight from higher-ranked lossless sources when available",
            checked = directSourceStream,
            onCheckedChange = settings::setDirectSourceStream,
        )
        SettingsSwitchRow(
            title = "Autoplay",
            subtitle = "Continue playback automatically when the current queue finishes",
            checked = autoplay,
            onCheckedChange = settings::setAutoplay,
        )
        SettingsSwitchRow(
            title = "Don't Repeat Suggestions",
            subtitle = "Avoid re-suggesting tracks already played in this session",
            checked = dontRepeatSuggestions,
            onCheckedChange = settings::setDontRepeatSuggestions,
        )
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Speed,
        title = "Transitions, Normalization & Effects",
        subtitle = "Crossfade curves, Smart Fade automix, loudness leveling, and version alignment",
    ) {
        SettingsSliderRow(
            label = "Crossfade Duration",
            valueText = when {
                smartFadeEnabled -> "Auto"
                crossfadeSeconds < 0.5f -> "Off"
                else -> "${crossfadeSeconds.toInt()} s"
            },
            value = crossfadeSeconds,
            valueRange = 0f..DesktopSettingsStore.MAX_CROSSFADE_SECONDS,
            onValueChange = { settings.setCrossfadeSeconds(it.toInt().toFloat()) },
            enabled = !smartFadeEnabled,
        )
        if (smartFadeEnabled) {
            Text(
                text = "Managed by Smart Fade (Automix) — turn Smart Fade off to adjust manual crossfade length.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
            )
        }

        SettingsSwitchRow(
            title = "Smart Fade (Automix)",
            subtitle = "Analyze track tempo and energy for beat-matched transitions",
            checked = smartFadeEnabled,
            onCheckedChange = settings::setSmartFadeEnabled,
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Automix Analysis Budget", style = MaterialTheme.typography.titleSmall)
            SegmentedOptionSelector(
                options = AutomixPerformanceMode.entries,
                selected = automixPerformanceMode,
                labelOf = { formatEnumLabel(it.name) },
                onSelect = settings::setAutomixPerformanceMode,
            )
        }

        SettingsRowDivider()

        SettingsSwitchRow(
            title = "Skip Silence",
            subtitle = "Trim long silent intros and outros during playback",
            checked = skipSilence,
            onCheckedChange = settings::setSkipSilence,
        )
        SettingsSwitchRow(
            title = "Sleep Timer Fade Out",
            subtitle = "Smoothly fade volume down before pausing on timer end",
            checked = sleepTimerFadeOut,
            onCheckedChange = settings::setSleepTimerFadeOut,
        )
        SettingsSwitchRow(
            title = "Loudness Normalization",
            subtitle = "Level track loudness across albums and eras",
            checked = loudnessNormalization,
            onCheckedChange = settings::setLoudnessNormalization,
        )
        SettingsSwitchRow(
            title = "Disable Normalization on Speakers",
            subtitle = "Preserve full headroom when playing through built-in speakers",
            checked = loudnessOffOnSpeaker,
            onCheckedChange = settings::setLoudnessOffOnSpeaker,
        )
        SettingsSwitchRow(
            title = "Spatial Audio Widening",
            subtitle = "Gentle stereo cross-feed and spatial stage enhancement",
            checked = spatialAudio,
            onCheckedChange = settings::setSpatialAudio,
        )
        SettingsSwitchRow(
            title = "Smart Version Alignment",
            subtitle = "Match playback timestamp when toggling between music video and audio",
            checked = smartVersionAlignment,
            onCheckedChange = settings::setSmartVersionAlignment,
        )
    }

    val soundActive = com.music.bitchord.playback.soundEffectsActive(
        speed = playbackSpeed,
        style = soundStyle,
        semitones = soundPitchSemitones,
        octave = soundOctave,
        room = soundRoom,
    )
    SettingsSectionCard(
        icon = Icons.Rounded.Tune,
        title = "Sound Effects",
        subtitle = "Real-time tonal style, pitch, octave & room ambience synced with the player sheet",
        trailing = {
            OutlinedButton(
                onClick = { settings.resetSoundEffects() },
                enabled = soundActive,
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset")
            }
        },
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Style", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                com.music.bitchord.playback.SoundStyle.entries.forEach { entry ->
                    FilterChip(
                        selected = soundStyle == entry,
                        onClick = { settings.setSoundStyle(entry) },
                        label = { Text(entry.displayName) },
                    )
                }
            }
        }
        SettingsSliderRow(
            label = "Speed",
            valueText = "${"%.2f".format(Locale.ROOT, playbackSpeed)}×",
            value = playbackSpeed,
            valueRange = com.music.bitchord.playback.SOUND_SPEED_MIN..com.music.bitchord.playback.SOUND_SPEED_MAX,
            onValueChange = { raw ->
                val snapped = ((raw / com.music.bitchord.playback.SOUND_SPEED_STEP).roundToInt() *
                    com.music.bitchord.playback.SOUND_SPEED_STEP)
                settings.setPlaybackSpeed(com.music.bitchord.playback.clampSoundSpeed(snapped))
            },
        )
        SettingsSliderRow(
            label = "Pitch",
            valueText = when {
                soundPitchSemitones > 0 -> "+$soundPitchSemitones st"
                soundPitchSemitones < 0 -> "$soundPitchSemitones st"
                else -> "Original"
            },
            value = soundPitchSemitones.toFloat(),
            valueRange = -com.music.bitchord.playback.SOUND_PITCH_SEMITONES.toFloat()..
                com.music.bitchord.playback.SOUND_PITCH_SEMITONES.toFloat(),
            onValueChange = { settings.setSoundPitchSemitones(it.roundToInt()) },
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Octave", style = MaterialTheme.typography.titleSmall)
            SegmentedOptionSelector(
                options = com.music.bitchord.playback.SoundOctave.entries,
                selected = soundOctave,
                labelOf = { it.displayName },
                onSelect = settings::setSoundOctave,
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Room", style = MaterialTheme.typography.titleSmall)
            SegmentedOptionSelector(
                options = com.music.bitchord.playback.SoundRoom.entries,
                selected = soundRoom,
                labelOf = { it.displayName },
                onSelect = settings::setSoundRoom,
            )
        }
    }

    SettingsSectionCard(
        icon = Icons.Rounded.GraphicEq,
        title = "7-Band Equalizer",
        subtitle = "Drives mpv lavfi parametric filters (${EqLayout.MANUAL_BANDS_HZ.joinToString(" / ") { formatHz(it) }})",
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onEqualizerPresetSelect(EqualizerPreset.FLAT) },
                    enabled = equalizerPreset != EqualizerPreset.FLAT,
                ) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Flat")
                }
                Switch(
                    checked = equalizerEnabled,
                    onCheckedChange = onEqualizerEnabledChange,
                )
            }
        },
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            EqualizerPreset.entries.filter { it != EqualizerPreset.CUSTOM }.forEach { preset ->
                FilterChip(
                    selected = equalizerPreset == preset,
                    onClick = { onEqualizerPresetSelect(preset) },
                    label = { Text(formatEnumLabel(preset.name)) },
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            EqLayout.MANUAL_BANDS_HZ.forEachIndexed { index, freqHz ->
                val bandDb = equalizerBands.getOrElse(index) { 0f }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = formatHz(freqHz),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(60.dp),
                    )
                    Slider(
                        value = bandDb.coerceIn(-EqLayout.MANUAL_RANGE_DB, EqLayout.MANUAL_RANGE_DB),
                        onValueChange = { onEqualizerBandChange(index, it) },
                        valueRange = -EqLayout.MANUAL_RANGE_DB..EqLayout.MANUAL_RANGE_DB,
                        enabled = equalizerEnabled,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatDb(bandDb),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.width(64.dp),
                    )
                }
            }
        }
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Tune,
        title = "Audio & Video Engine (mpv)",
        subtitle = "Optional path override to an external mpv executable (leave blank to use bundled mpv)",
    ) {
        OutlinedTextField(
            value = mpvInput,
            onValueChange = { mpvInput = it },
            singleLine = true,
            label = { Text("mpv executable path") },
            placeholder = { Text("Auto-detect (bundled / PATH)") },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = {
                    uiScope.launch {
                        val picked = withContext(Dispatchers.IO) {
                            DesktopFilePicker.pickOpenFile(title = "Select mpv executable")
                        }
                        if (picked != null) {
                            val resolved = picked.toAbsolutePath().toString()
                            mpvInput = resolved
                            settings.setMpvPathOverride(resolved)
                            onShowMessage("Saved mpv path override (takes effect on next mpv launch)")
                        }
                    }
                },
            ) {
                Text("Browse…")
            }
            Button(
                onClick = {
                    settings.setMpvPathOverride(mpvInput)
                    onShowMessage("Saved mpv path override")
                },
            ) {
                Text("Save")
            }
            if (mpvPathOverride != null) {
                OutlinedButton(
                    onClick = {
                        mpvInput = ""
                        settings.setMpvPathOverride(null)
                        onShowMessage("Cleared mpv path override")
                    },
                ) {
                    Text("Clear")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LyricsAndVisualsSection(
    settings: DesktopSettingsStore,
    onTextInputFocusChanged: (Boolean) -> Unit,
) {
    val syncedLyrics by settings.syncedLyrics.collectAsStateWithLifecycle()
    val prioritizeSyllableSync by settings.prioritizeSyllableSync.collectAsStateWithLifecycle()
    val desktopLyricsPreset by settings.desktopLyricsPreset.collectAsStateWithLifecycle()
    val lyricsBlur by settings.lyricsBlur.collectAsStateWithLifecycle()
    val lyricsGlow by settings.lyricsGlow.collectAsStateWithLifecycle()
    val lyricsTinted by settings.lyricsTinted.collectAsStateWithLifecycle()
    val lyricsOffsetMs by settings.lyricsOffsetMs.collectAsStateWithLifecycle()
    val translationLanguage by settings.translationLanguage.collectAsStateWithLifecycle()
    val animatedCanvas by settings.animatedCanvas.collectAsStateWithLifecycle()
    val spotifyCanvasAutoHide by settings.spotifyCanvasAutoHide.collectAsStateWithLifecycle()
    val floatingLyricsEnabled by settings.floatingLyricsEnabled.collectAsStateWithLifecycle()
    val floatingLyricsAutoOnMinimize by settings.floatingLyricsAutoOnMinimize.collectAsStateWithLifecycle()
    val floatingLyricsLocked by settings.floatingLyricsLocked.collectAsStateWithLifecycle()
    val floatingLyricsFontSize by settings.floatingLyricsFontSize.collectAsStateWithLifecycle()
    val floatingLyricsOpacity by settings.floatingLyricsOpacity.collectAsStateWithLifecycle()
    val floatingLyricsWidthScale by settings.floatingLyricsWidthScale.collectAsStateWithLifecycle()
    val floatingLyricsCornerDp by settings.floatingLyricsCornerDp.collectAsStateWithLifecycle()
    val floatingLyricsShowThumbnail by settings.floatingLyricsShowThumbnail.collectAsStateWithLifecycle()
    val floatingLyricsShowControls by settings.floatingLyricsShowControls.collectAsStateWithLifecycle()

    var langInput by remember(translationLanguage) { mutableStateOf(translationLanguage) }
    val lyricMotion18 by settings.lyricMotionStyle.collectAsStateWithLifecycle()
    var showLyricMotionPicker by remember { mutableStateOf(false) }

    if (showLyricMotionPicker) {
        LyricMotionStylePickerDialog(
            surface = LyricMotionStylePickerSurface.Settings,
            selected = lyricMotion18,
            onSelect = settings::setLyricMotionStyle,
            onDismiss = { showLyricMotionPicker = false },
        )
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Animation,
        title = "Lyric Motion Style (18 Styles)",
        subtitle = "Active: ${lyricMotion18.displayName} — live word & character animations across player and floating lyrics",
    ) {
        Button(onClick = { showLyricMotionPicker = true }) {
            Text("Choose Lyric Motion Style")
        }
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Lyrics,
        title = "Synced Lyrics & Word Motion",
        subtitle = "Word-by-word karaoke physics, optical glow, timing offset, and live motion preview",
    ) {
        LiveLyricsMotionPreview(
            preset = desktopLyricsPreset,
            glow = lyricsGlow,
            blurInactive = lyricsBlur,
            tinted = lyricsTinted,
        )

        SettingsSwitchRow(
            title = "Time-Synced Lyrics",
            subtitle = "Fetch word- and line-synced lyrics across configured providers",
            checked = syncedLyrics,
            onCheckedChange = settings::setSyncedLyrics,
        )
        SettingsSwitchRow(
            title = "Prioritize Syllable Sync",
            subtitle = "Prefer word-by-word timing providers whenever available",
            checked = prioritizeSyllableSync,
            onCheckedChange = settings::setPrioritizeSyllableSync,
        )

        SettingsRowDivider()

        Text("Lyrics Animation Preset", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DesktopLyricsPreset.entries.forEach { preset ->
                FilterChip(
                    selected = desktopLyricsPreset == preset,
                    onClick = { settings.setDesktopLyricsPreset(preset) },
                    label = { Text(preset.displayName) },
                )
            }
        }
        Text(
            text = desktopLyricsPreset.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        SettingsRowDivider()

        SettingsSwitchRow(
            title = "Optical Glow",
            subtitle = "Bloom highlight behind active sung words",
            checked = lyricsGlow,
            onCheckedChange = settings::setLyricsGlow,
        )
        SettingsSwitchRow(
            title = "Tinted Lyrics",
            subtitle = "Blend album palette tint into active lyrics",
            checked = lyricsTinted,
            onCheckedChange = settings::setLyricsTinted,
        )
        SettingsSwitchRow(
            title = "Blur Inactive Lines",
            subtitle = "Softly defocus lines that are not currently active",
            checked = lyricsBlur,
            onCheckedChange = settings::setLyricsBlur,
        )

        SettingsSliderRow(
            label = "Global Lyrics Timing Offset",
            valueText = "${if (lyricsOffsetMs > 0) "+" else ""}$lyricsOffsetMs ms",
            value = lyricsOffsetMs.toFloat(),
            valueRange = MIN_LYRICS_OFFSET_MS.toFloat()..MAX_LYRICS_OFFSET_MS.toFloat(),
            onValueChange = { settings.setLyricsOffsetMs(it.toInt()) },
        )

        OutlinedTextField(
            value = langInput,
            onValueChange = {
                langInput = it
                settings.setTranslationLanguage(it.trim())
            },
            singleLine = true,
            label = { Text("Lyrics translation language code (optional)") },
            placeholder = { Text("Blank = system language (e.g. en, es, ja)") },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
        )
    }

    SettingsSectionCard(
        icon = Icons.Rounded.AutoAwesome,
        title = "Animated Canvas & Artwork",
        subtitle = "Motion artwork behavior during full-screen Now Playing",
    ) {
        SettingsSwitchRow(
            title = "Animated Canvas Artwork",
            subtitle = "Show looping motion artwork when available",
            checked = animatedCanvas,
            onCheckedChange = settings::setAnimatedCanvas,
        )
        SettingsSwitchRow(
            title = "Auto-Hide Controls Over Canvas",
            subtitle = "Fade lower player chrome after motion artwork settles",
            checked = spotifyCanvasAutoHide,
            onCheckedChange = settings::setSpotifyCanvasAutoHide,
        )
    }

    SettingsSectionCard(
        icon = Icons.Rounded.PictureInPictureAlt,
        title = "Floating Lyrics",
        subtitle = "Mochy-style always-on-top synced lyrics pill when minimized or playing",
    ) {
        SettingsSwitchRow(
            title = "Enable Floating Lyrics",
            subtitle = "Show a floating synced lyrics pill over other desktop windows",
            checked = floatingLyricsEnabled,
            onCheckedChange = settings::setFloatingLyricsEnabled,
        )
        SettingsSwitchRow(
            title = "Auto-Show on Minimize",
            subtitle = "Show automatically when minimized or hidden to the system tray",
            checked = floatingLyricsAutoOnMinimize,
            onCheckedChange = settings::setFloatingLyricsAutoOnMinimize,
        )
        SettingsSwitchRow(
            title = "Lock Position",
            subtitle = "Pin the floating lyrics pill in place and disable dragging",
            checked = floatingLyricsLocked,
            onCheckedChange = settings::setFloatingLyricsLocked,
        )
        SettingsSwitchRow(
            title = "Show Album Thumbnail",
            subtitle = "Display the circular artwork disc and progress ring beside the bubble",
            checked = floatingLyricsShowThumbnail,
            onCheckedChange = settings::setFloatingLyricsShowThumbnail,
        )
        SettingsSwitchRow(
            title = "Show Quick Controls",
            subtitle = "Reveal transport, lock, restore, and close actions on tap or hover",
            checked = floatingLyricsShowControls,
            onCheckedChange = settings::setFloatingLyricsShowControls,
        )
        SettingsSliderRow(
            label = "Font Size",
            valueText = "${floatingLyricsFontSize.roundToInt()} sp",
            value = floatingLyricsFontSize,
            valueRange = FloatingLyricsPreferences.MIN_FONT_SIZE_SP..FloatingLyricsPreferences.MAX_FONT_SIZE_SP,
            onValueChange = settings::setFloatingLyricsFontSize,
        )
        SettingsSliderRow(
            label = "Bubble Opacity",
            valueText = "${(floatingLyricsOpacity * 100f).roundToInt()}%",
            value = floatingLyricsOpacity,
            valueRange = FloatingLyricsPreferences.MIN_OPACITY..FloatingLyricsPreferences.MAX_OPACITY,
            onValueChange = settings::setFloatingLyricsOpacity,
        )
        SettingsSliderRow(
            label = "Bubble Width",
            valueText = "${(floatingLyricsWidthScale * 100f).roundToInt()}%",
            value = floatingLyricsWidthScale,
            valueRange = FloatingLyricsPreferences.MIN_WIDTH_SCALE..FloatingLyricsPreferences.MAX_WIDTH_SCALE,
            onValueChange = settings::setFloatingLyricsWidthScale,
        )
        SettingsSliderRow(
            label = "Corner Radius",
            valueText = "${floatingLyricsCornerDp} dp",
            value = floatingLyricsCornerDp.toFloat(),
            valueRange = FloatingLyricsPreferences.MIN_CORNER_DP.toFloat()..FloatingLyricsPreferences.MAX_CORNER_DP.toFloat(),
            onValueChange = { settings.setFloatingLyricsCornerDp(it.roundToInt()) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LiveLyricsMotionPreview(
    preset: DesktopLyricsPreset,
    glow: Boolean,
    blurInactive: Boolean,
    tinted: Boolean,
) {
    val words = remember { listOf("Feel", "the", "rhythm", "glow", "alive", "tonight") }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(preset) {
        val start = System.nanoTime()
        while (isActive) {
            elapsedMs = ((System.nanoTime() - start) / 1_000_000L) % 3_200L
            delay(32L)
        }
    }

    val wordAnim = remember(preset) { mapDesktopLyricsPresetToWordAnimation(preset) }
    val lineScale = remember(wordAnim) {
        LyricsWordAnimationEffects.lineScale(
            mode = wordAnim,
            isActive = true,
            pressed = false,
            pressedScale = 0.98f,
            inactiveScale = 0.94f,
            reducedMotion = false,
        )
    }
    val inactiveBlur = if (blurInactive) {
        LyricsWordAnimationEffects.inactiveBlurDp(wordAnim, 1.5.dp, reducedMotion = false)
    } else {
        0.dp
    }
    val activeAccent = if (tinted) MaterialTheme.colorScheme.primary else Color.White

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0E1017),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "LIVE PREVIEW · ${preset.displayName.uppercase(Locale.ROOT)}",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.55f),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.graphicsLayer {
                    scaleX = lineScale
                    scaleY = lineScale
                },
            ) {
                words.forEachIndexed { idx, word ->
                    val wordStart = idx * 460L
                    val wordDuration = 420L
                    val progress = ((elapsedMs - wordStart).toFloat() / wordDuration).coerceIn(0f, 1f)
                    val lift = if (elapsedMs in wordStart..(wordStart + wordDuration)) {
                        kotlin.math.sin(progress * kotlin.math.PI.toFloat())
                    } else {
                        0f
                    }
                    val scale = LyricsWordAnimationEffects.wordScale(
                        mode = wordAnim,
                        wordLift = lift,
                        wordIndex = idx,
                        positionMs = elapsedMs,
                        reducedMotion = false,
                    )
                    val isLit = elapsedMs >= wordStart
                    Text(
                        text = word,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            glow && lift > 0.2f -> activeAccent
                            isLit -> Color.White
                            else -> Color.White.copy(alpha = 0.42f)
                        },
                        modifier = Modifier.graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationY = -lift * 3.5f * LyricsWordAnimationEffects.wordLiftMultiplier(
                                mode = wordAnim,
                                wordIndex = idx,
                                positionMs = elapsedMs,
                                reducedMotion = false,
                            )
                        },
                    )
                }
            }
            Text(
                text = "Waiting for the next chorus to drop",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.48f),
                modifier = if (inactiveBlur > 0.dp) Modifier.blur(inactiveBlur) else Modifier.alpha(0.75f),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadsAndLocalSection(
    settings: DesktopSettingsStore,
    downloadedCount: Int,
    pendingLikesCount: Int,
    signedIn: Boolean,
    onOpenDownloads: () -> Unit,
    onToggleDownloadLikedSongs: (Boolean) -> Unit,
    onRetryPendingSync: () -> Unit,
    onAddLocalFolder: (String) -> Unit,
    onRemoveLocalFolder: (String) -> Unit,
    onRescanLocalLibrary: () -> Unit,
) {
    val downloadLikedSongs by settings.downloadLikedSongs.collectAsStateWithLifecycle()
    val downloadQuality by settings.downloadQuality.collectAsStateWithLifecycle()
    val syncDownloadedPlaylists by settings.syncDownloadedPlaylists.collectAsStateWithLifecycle()
    val audioCacheLimitMb by settings.audioCacheLimitMb.collectAsStateWithLifecycle()
    val localFolders by settings.localFolders.collectAsStateWithLifecycle()
    val filterNonMusicAudio by settings.filterNonMusicAudio.collectAsStateWithLifecycle()
    val localMusicSort by settings.localMusicSort.collectAsStateWithLifecycle()
    val uiScope = rememberCoroutineScope()

    SettingsSectionCard(
        icon = Icons.Rounded.Download,
        title = "Downloads & Storage",
        subtitle = "$downloadedCount offline track(s) · $pendingLikesCount pending sync",
        trailing = {
            OutlinedButton(onClick = onOpenDownloads) {
                Icon(BitChordIcons.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Downloads")
            }
        },
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Download Quality", style = MaterialTheme.typography.titleSmall)
            SegmentedOptionSelector(
                options = DesktopDownloadQuality.entries,
                selected = downloadQuality,
                labelOf = { it.label },
                onSelect = settings::setDownloadQuality,
            )
        }

        SettingsRowDivider()

        SettingsSwitchRow(
            title = "Download Liked Songs",
            subtitle = "Keep liked tracks cached offline for instant playback",
            checked = downloadLikedSongs,
            onCheckedChange = onToggleDownloadLikedSongs,
        )
        SettingsSwitchRow(
            title = "Sync Downloaded Playlists",
            subtitle = "Automatically download newly added tracks in saved playlists",
            checked = syncDownloadedPlaylists,
            onCheckedChange = settings::setSyncDownloadedPlaylists,
        )

        SettingsSliderRow(
            label = "Audio Cache Limit",
            valueText = if (audioCacheLimitMb == 0) "Unlimited" else "$audioCacheLimitMb MB",
            value = audioCacheLimitMb.toFloat(),
            valueRange = 0f..4096f,
            onValueChange = { raw ->
                val snapped = (raw.toInt() / 128) * 128
                settings.setAudioCacheLimitMb(snapped)
            },
        )

        if (pendingLikesCount > 0 && signedIn) {
            OutlinedButton(onClick = onRetryPendingSync) {
                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Retry Pending Likes")
            }
        }
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Folder,
        title = "Local Music Library",
        subtitle = "Scan MP3, FLAC, Opus, M4A, WAV & ALAC directories with embedded cover art",
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        uiScope.launch {
                            val picked = withContext(Dispatchers.IO) {
                                DesktopFilePicker.pickDirectory("Choose Local Music Folder")
                            }
                            if (picked != null) {
                                onAddLocalFolder(picked.toAbsolutePath().toString())
                            }
                        }
                    },
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Folder…")
                }
                OutlinedButton(
                    onClick = onRescanLocalLibrary,
                    enabled = localFolders.isNotEmpty(),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Rescan")
                }
            }
        },
    ) {
        if (localFolders.isEmpty()) {
            Text(
                text = "No local folders configured yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                localFolders.forEach { folder ->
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
                                    .clickable { onRemoveLocalFolder(folder) },
                            )
                        },
                    )
                }
            }
        }

        SettingsRowDivider()

        SettingsSwitchRow(
            title = "Filter Non-Music Audio",
            subtitle = "Hide short clips, voice recordings, and notification sounds",
            checked = filterNonMusicAudio,
            onCheckedChange = settings::setFilterNonMusicAudio,
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Local Music Sort", style = MaterialTheme.typography.titleSmall)
            SegmentedOptionSelector(
                options = DesktopLocalMusicSort.entries,
                selected = localMusicSort,
                labelOf = { it.label },
                onSelect = settings::setLocalMusicSort,
            )
        }
    }
}

@Composable
private fun AccountsScrobbleDiscordSection(
    settings: DesktopSettingsStore,
    signedIn: Boolean,
    accountName: String?,
    connectedPeerCount: Int,
    onOpenDevices: () -> Unit,
    onOpenSignIn: () -> Unit,
    onDiscordRpcEnabledChange: (Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    onTextInputFocusChanged: (Boolean) -> Unit,
) {
    val discordRpcEnabled by settings.discordRpcEnabled.collectAsStateWithLifecycle()
    val discordUseDetails by settings.discordUseDetails.collectAsStateWithLifecycle()
    val discordShowAudioQuality by settings.discordShowAudioQuality.collectAsStateWithLifecycle()
    val discordActivityName by settings.discordActivityName.collectAsStateWithLifecycle()

    val lastfmEnabled by settings.lastfmEnabled.collectAsStateWithLifecycle()
    val lastfmScrobbleEnabled by settings.lastfmScrobbleEnabled.collectAsStateWithLifecycle()
    val lastfmNowPlaying by settings.lastfmNowPlaying.collectAsStateWithLifecycle()
    val lastfmPrimaryArtistOnly by settings.lastfmPrimaryArtistOnly.collectAsStateWithLifecycle()
    val scrobbleMinDuration by settings.scrobbleMinDuration.collectAsStateWithLifecycle()
    val scrobbleDelayPercent by settings.scrobbleDelayPercent.collectAsStateWithLifecycle()

    val listenBrainzEnabled by settings.listenBrainzEnabled.collectAsStateWithLifecycle()
    val listenBrainzToken by settings.listenBrainzToken.collectAsStateWithLifecycle()
    val listenBrainzPrimaryArtistOnly by settings.listenBrainzPrimaryArtistOnly.collectAsStateWithLifecycle()

    val resonanceEnabled by settings.resonanceEnabled.collectAsStateWithLifecycle()
    val resonanceServer by settings.resonanceServer.collectAsStateWithLifecycle()
    val resonanceUsername by settings.resonanceUsername.collectAsStateWithLifecycle()
    val resonanceApiKey by settings.resonanceApiKey.collectAsStateWithLifecycle()
    val resonancePrimaryArtistOnly by settings.resonancePrimaryArtistOnly.collectAsStateWithLifecycle()
    val resonanceThresholdPercent by settings.resonanceThresholdPercent.collectAsStateWithLifecycle()

    var discordNameInput by remember(discordActivityName) { mutableStateOf(discordActivityName) }
    var lbTokenInput by remember(listenBrainzToken) { mutableStateOf(listenBrainzToken) }
    var resServerInput by remember(resonanceServer) { mutableStateOf(resonanceServer) }
    var resUserInput by remember(resonanceUsername) { mutableStateOf(resonanceUsername) }
    var resKeyInput by remember(resonanceApiKey) { mutableStateOf(resonanceApiKey) }
    var checkingResonance by remember { mutableStateOf(false) }
    val scrobbleScope = rememberCoroutineScope()

    SettingsSectionCard(
        icon = Icons.Rounded.Devices,
        title = "Devices & OpenChord Connect",
        subtitle = if (connectedPeerCount > 0) {
            "$connectedPeerCount phone${if (connectedPeerCount == 1) "" else "s"} connected on your local network"
        } else {
            "Pair your phone on the same Wi-Fi, hotspot, or USB tether to control playback and hand off tracks"
        },
        trailing = {
            Button(onClick = onOpenDevices) {
                Text("Open Devices")
            }
        },
    ) {}

    SettingsSectionCard(
        icon = Icons.Rounded.AccountCircle,
        title = "YouTube Music Account",
        subtitle = if (signedIn) {
            "Signed in as ${accountName ?: "YouTube Music"} — personalized feeds, playlists, and likes active"
        } else {
            "Sign in with browser or DevTools cookie/cURL to sync your library, playlists, and liked songs"
        },
        trailing = {
            Button(onClick = onOpenSignIn) {
                Text(if (signedIn) "Add / Switch Account" else "Sign In")
            }
        },
    ) {
        Text(
            text = if (signedIn) {
                "Your active session is persisted locally and applied automatically to home shelves, library playlists, mixes, and likes."
            } else {
                "If embedded Google login prompts for passkeys, use the 'Paste Cookie / cURL' tab inside the sign-in dialog."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Sync,
        title = "Discord Rich Presence",
        subtitle = "Broadcast your live track on the local Discord desktop client",
        trailing = {
            Switch(
                checked = discordRpcEnabled,
                onCheckedChange = onDiscordRpcEnabledChange,
            )
        },
    ) {
        SettingsSwitchRow(
            title = "Show Track Title on Top Line",
            subtitle = "Display song title instead of artist on the bold status line",
            checked = discordUseDetails,
            onCheckedChange = settings::setDiscordUseDetails,
        )
        SettingsSwitchRow(
            title = "Show Audio Quality Badge",
            subtitle = "Include Lossless / Hi-Res details in Discord presence",
            checked = discordShowAudioQuality,
            onCheckedChange = settings::setDiscordShowAudioQuality,
        )
        OutlinedTextField(
            value = discordNameInput,
            onValueChange = {
                discordNameInput = it
                settings.setDiscordActivityName(it)
            },
            singleLine = true,
            label = { Text("Custom Discord activity name") },
            placeholder = { Text("Default: OpenChord") },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
        )
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Sync,
        title = "Last.fm Scrobbling",
        subtitle = "Track scrobble rules and Now Playing updates",
        trailing = {
            Switch(
                checked = lastfmEnabled,
                onCheckedChange = settings::setLastfmEnabled,
            )
        },
    ) {
        SettingsSwitchRow(
            title = "Submit Scrobbles",
            subtitle = "Record completed plays to Last.fm",
            checked = lastfmScrobbleEnabled,
            onCheckedChange = settings::setLastfmScrobbleEnabled,
        )
        SettingsSwitchRow(
            title = "Send Now Playing",
            subtitle = "Broadcast current track while listening",
            checked = lastfmNowPlaying,
            onCheckedChange = settings::setLastfmNowPlaying,
        )
        SettingsSwitchRow(
            title = "Primary Artist Only",
            subtitle = "Strip featured artists from scrobble metadata",
            checked = lastfmPrimaryArtistOnly,
            onCheckedChange = settings::setLastfmPrimaryArtistOnly,
        )
        SettingsSliderRow(
            label = "Minimum Track Duration",
            valueText = "$scrobbleMinDuration s",
            value = scrobbleMinDuration.toFloat(),
            valueRange = DesktopSettingsStore.MIN_SCROBBLE_DURATION_SEC.toFloat()..DesktopSettingsStore.MAX_SCROBBLE_DURATION_SEC.toFloat(),
            onValueChange = { settings.setScrobbleMinDuration(it.toInt()) },
        )
        SettingsSliderRow(
            label = "Scrobble Threshold",
            valueText = "${(scrobbleDelayPercent * 100).toInt()}%",
            value = scrobbleDelayPercent,
            valueRange = DesktopSettingsStore.MIN_SCROBBLE_DELAY_PERCENT..DesktopSettingsStore.MAX_SCROBBLE_DELAY_PERCENT,
            onValueChange = settings::setScrobbleDelayPercent,
        )
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Sync,
        title = "ListenBrainz",
        subtitle = "Open listening history scrobbling via user token",
        trailing = {
            Switch(
                checked = listenBrainzEnabled,
                onCheckedChange = settings::setListenBrainzEnabled,
            )
        },
    ) {
        SettingsSwitchRow(
            title = "Primary Artist Only",
            subtitle = "Send only the lead artist credit to ListenBrainz",
            checked = listenBrainzPrimaryArtistOnly,
            onCheckedChange = settings::setListenBrainzPrimaryArtistOnly,
        )
        OutlinedTextField(
            value = lbTokenInput,
            onValueChange = {
                lbTokenInput = it
                settings.setListenBrainzToken(it)
            },
            singleLine = true,
            label = { Text("ListenBrainz User Token") },
            placeholder = { Text("Paste user token") },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
        )
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Sync,
        title = "Resonance Scrobbling",
        subtitle = "Self-hosted Resonance server scrobbling (/api/v1/users/{name}/listens)",
        trailing = {
            Switch(
                checked = resonanceEnabled,
                onCheckedChange = settings::setResonanceEnabled,
            )
        },
    ) {
        SettingsSwitchRow(
            title = "Primary Artist Only",
            subtitle = "Send only the lead artist credit to Resonance",
            checked = resonancePrimaryArtistOnly,
            onCheckedChange = settings::setResonancePrimaryArtistOnly,
        )
        SettingsSliderRow(
            label = "Scrobble Threshold",
            valueText = "$resonanceThresholdPercent%",
            value = resonanceThresholdPercent.toFloat(),
            valueRange = 10f..100f,
            onValueChange = { settings.setResonanceThresholdPercent(it.roundToInt()) },
        )
        OutlinedTextField(
            value = resServerInput,
            onValueChange = {
                resServerInput = it
                settings.setResonanceServer(it)
            },
            singleLine = true,
            label = { Text("Server URL") },
            placeholder = { Text("https://resonance.env.pm") },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
        )
        OutlinedTextField(
            value = resUserInput,
            onValueChange = {
                resUserInput = it
                settings.setResonanceUsername(it)
            },
            singleLine = true,
            label = { Text("Username") },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
        )
        OutlinedTextField(
            value = resKeyInput,
            onValueChange = {
                resKeyInput = it
                settings.setResonanceApiKey(it)
            },
            singleLine = true,
            label = { Text("API Key") },
            placeholder = { Text("Bearer API key") },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
        )
        OutlinedButton(
            enabled = !checkingResonance && ResonanceManager.isConfigured(resServerInput, resUserInput, resKeyInput),
            onClick = {
                checkingResonance = true
                scrobbleScope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        ResonanceManager.checkCredentials(resServerInput, resUserInput, resKeyInput)
                    }
                    checkingResonance = false
                    onShowMessage(
                        if (ok) "Resonance connection verified!" else "Resonance rejected those credentials or server URL.",
                    )
                }
            },
        ) {
            if (checkingResonance) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(6.dp))
            }
            Text(if (checkingResonance) "Checking…" else "Test Connection")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContentBackupUpdatesSection(
    settings: DesktopSettingsStore,
    availableUpdate: DesktopUpdateInfo?,
    checkingForUpdates: Boolean,
    replaySnapshot: DesktopReplaySnapshot,
    onOpenReplay: () -> Unit,
    onExportBackup: (Path) -> Result<Int>,
    onImportBackup: (Path) -> Result<DesktopBackupSummary>,
    onShowMessage: (String) -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateUrl: (String) -> Unit,
) {
    val preferMusicOnly by settings.preferMusicOnly.collectAsStateWithLifecycle()
    val hideRecents by settings.hideRecents.collectAsStateWithLifecycle()
    val hideHomeVideos by settings.hideHomeVideos.collectAsStateWithLifecycle()
    val hideTopPicks by settings.hideTopPicks.collectAsStateWithLifecycle()
    val hideHomeMoods by settings.hideHomeMoods.collectAsStateWithLifecycle()
    val squareVideoThumbnails by settings.squareVideoThumbnails.collectAsStateWithLifecycle()

    val reduceAnimation by settings.reduceAnimation.collectAsStateWithLifecycle()
    val reduceDynamicBlur by settings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val disableBlendEffects by settings.disableBlendEffects.collectAsStateWithLifecycle()
    val showNerdStats by settings.showNerdStats.collectAsStateWithLifecycle()
    val showBestPart by settings.showBestPart.collectAsStateWithLifecycle()
    val showListenTogetherButton by settings.showListenTogetherButton.collectAsStateWithLifecycle()

    val uiScope = rememberCoroutineScope()

    SettingsSectionCard(
        icon = Icons.Rounded.Backup,
        title = "Backup & Mobile Data Restore",
        subtitle = if (replaySnapshot.uniqueTrackCount > 0) {
            "${replaySnapshot.uniqueTrackCount} tracks · ${replaySnapshot.topArtists.size} artists · ${replaySnapshot.monthCount} month(s) stored"
        } else {
            "Import Android ${DesktopBackup.suggestedName()} snapshots to restore tracks, stats, and preferences"
        },
        trailing = if (replaySnapshot.uniqueTrackCount > 0) {
            {
                OutlinedButton(onClick = onOpenReplay) {
                    Icon(Icons.Rounded.BarChart, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("View History")
                }
            }
        } else {
            null
        },
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
                onClick = {
                    uiScope.launch {
                        val source = withContext(Dispatchers.IO) {
                            DesktopFilePicker.pickOpenFile(
                                title = "Import OpenChord Backup",
                                extensions = listOf("json"),
                            )
                        }
                        if (source != null) {
                            withContext(Dispatchers.IO) { onImportBackup(source) }.fold(
                                onSuccess = { summary ->
                                    onShowMessage(
                                        "Imported ${summary.tracks} tracks, ${summary.settings} setting(s), and ${summary.months} month(s)",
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
                Text("Import Mobile Backup…")
            }
            OutlinedButton(
                onClick = {
                    uiScope.launch {
                        val target = withContext(Dispatchers.IO) {
                            DesktopFilePicker.pickSaveFile(
                                title = "Export OpenChord Backup",
                                defaultName = DesktopBackup.suggestedName(),
                                extensions = listOf("json"),
                            )
                        }
                        if (target != null) {
                            val normalized = if (target.fileName.toString().endsWith(".json", ignoreCase = true)) {
                                target
                            } else {
                                target.resolveSibling("${target.fileName}.json")
                            }
                            withContext(Dispatchers.IO) { onExportBackup(normalized) }.fold(
                                onSuccess = { months ->
                                    onShowMessage("Exported backup ($months month(s)) to ${normalized.fileName}")
                                },
                                onFailure = { err ->
                                    onShowMessage(err.message ?: "Backup export failed")
                                },
                            )
                        }
                    }
                },
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export Backup…")
            }
        }
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Tune,
        title = "Home & Content Filters",
        subtitle = "Customize which shelves appear on Home and how tracks/artwork display",
    ) {
        SettingsSwitchRow(
            title = "Prefer Music-Only Audio",
            subtitle = "Automatically resolve music videos to their catalogue audio track",
            checked = preferMusicOnly,
            onCheckedChange = settings::setPreferMusicOnly,
        )
        SettingsSwitchRow(
            title = "Hide Recents on Home",
            subtitle = "Remove the Recents shelf from the Home feed",
            checked = hideRecents,
            onCheckedChange = settings::setHideRecents,
        )
        SettingsSwitchRow(
            title = "Hide Music Videos on Home",
            subtitle = "Filter video rows out of Home shelves",
            checked = hideHomeVideos,
            onCheckedChange = settings::setHideHomeVideos,
        )
        SettingsSwitchRow(
            title = "Hide Top Picks on Home",
            subtitle = "Hide the Top Picks for You shelf",
            checked = hideTopPicks,
            onCheckedChange = settings::setHideTopPicks,
        )
        SettingsSwitchRow(
            title = "Hide Moods on Home",
            subtitle = "Hide the Find Your Mood shelf on Home",
            checked = hideHomeMoods,
            onCheckedChange = settings::setHideHomeMoods,
        )
        SettingsSwitchRow(
            title = "Square Video Thumbnails",
            subtitle = "Crop 16:9 video thumbnails to 1:1 album sleeves",
            checked = squareVideoThumbnails,
            onCheckedChange = settings::setSquareVideoThumbnails,
        )
    }

    SettingsSectionCard(
        icon = Icons.Rounded.Speed,
        title = "Player Diagnostics & Performance",
        subtitle = "GPU blur/animation controls and telemetry pills",
    ) {
        SettingsSwitchRow(
            title = "Reduce Animation",
            subtitle = "Freeze drifting player mesh gradients for lower GPU usage",
            checked = reduceAnimation,
            onCheckedChange = settings::setReduceAnimation,
        )
        SettingsSwitchRow(
            title = "Reduce Dynamic Blur",
            subtitle = "Use solid surfaces instead of dynamic blur passes",
            checked = reduceDynamicBlur,
            onCheckedChange = settings::setReduceDynamicBlur,
        )
        SettingsSwitchRow(
            title = "Disable Blend Effects",
            subtitle = "Draw player glyphs in crisp plain white without artwork blending",
            checked = disableBlendEffects,
            onCheckedChange = settings::setDisableBlendEffects,
        )
        SettingsSwitchRow(
            title = "Show Nerd Stats",
            subtitle = "Display codec, bitrate, and sample rate telemetry in Now Playing",
            checked = showNerdStats,
            onCheckedChange = settings::setShowNerdStats,
        )
        SettingsSwitchRow(
            title = "Show Best Part Button",
            subtitle = "Offer quick jump to the most replayed part of a track",
            checked = showBestPart,
            onCheckedChange = settings::setShowBestPart,
        )
        SettingsSwitchRow(
            title = "Show Listen Together Pill",
            subtitle = "Surface Listen Together room controls inside the player",
            checked = showListenTogetherButton,
            onCheckedChange = settings::setShowListenTogetherButton,
        )
    }

    SettingsSectionCard(
        icon = Icons.Rounded.SystemUpdate,
        title = "Application Updates",
        subtitle = if (availableUpdate != null) {
            "OpenChord v${availableUpdate.version} is available${availableUpdate.assetName?.let { " · $it" }.orEmpty()}"
        } else {
            "Current version: OpenChord Desktop v${DesktopAppInfo.versionName()}"
        },
        trailing = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (availableUpdate != null) {
                    Button(onClick = { onOpenUpdateUrl(availableUpdate.assetUrl ?: availableUpdate.releaseUrl) }) {
                        Icon(Icons.Rounded.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Download v${availableUpdate.version}")
                    }
                }
                OutlinedButton(
                    onClick = onCheckForUpdates,
                    enabled = !checkingForUpdates,
                ) {
                    if (checkingForUpdates) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(if (checkingForUpdates) "Checking…" else "Check for Updates")
                }
            }
        },
    ) {}
}

@Composable
private fun SettingsSectionCard(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(16.dp)),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.13f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
private fun SettingsSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    enabled: Boolean = true,
) {
    Column(modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.48f)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private data class DesktopFaqEntry(
    val question: String,
    val answer: String,
    val category: String,
)

private val desktopFaqEntries = listOf(
    DesktopFaqEntry(
        category = "Sources & Audio",
        question = "How do I add Wioland & Wiochord Lossless or other Hi-Res sources?",
        answer = "Open Settings → Sources → Module Catalog and enable Monochrome, Apple Music, JioSaavn, or Wioland & Wiochord Lossless. Drag sources to set fallback priority and run Health Check.",
    ),
    DesktopFaqEntry(
        category = "Sources & Audio",
        question = "How do I use Mochy Audio Lab on Desktop?",
        answer = "Open Settings → Audio Lab to shape real-time mpv lavfi DSP with Parametric EQ, 21 presets, AutoEQ headphone curves, 3D Stage, Reverb, 8D Audio, and nonlinear volume curve.",
    ),
    DesktopFaqEntry(
        category = "Playback & AutoMix",
        question = "How does Manual Spotify-style AutoMix Studio work?",
        answer = "Open Now Playing → Queue → Mix (or Playlist → Mix on Android) to edit bars, Volume/EQ/Effects curves, and 6 DJ presets (Auto, Fade, Rise, Blend, Drop, Overlap). Note: Crossfade is greyed out automatically while Smart Fade (Automix) manages transitions.",
    ),
    DesktopFaqEntry(
        category = "Downloads & Storage",
        question = "Where do downloads go and how do playlist folders & offline Canvas work?",
        answer = "Android exports save to Music/OpenChord/ (and Music/OpenChord/<Playlist Name>/ when 'Organize exports by playlist folder' is enabled). Toggle 'Download Canvas animations' in Settings → Downloads & Storage → Storage on Android to keep looping Canvas clips offline.",
    ),
    DesktopFaqEntry(
        category = "Customization",
        question = "How do I customize artwork, icons, 3D tilt, and the download button?",
        answer = "Use Song/Album/Playlist ⋮ → Custom artwork / Canvas on Android to attach photos, GIFs, or looping videos. Toggle '3D Artwork Tilt' and 'Download button in player' in Settings → Appearance. Android also includes 5 glass launcher icons in Settings → Appearance → App Icon.",
    ),
    DesktopFaqEntry(
        category = "Lyrics & Studios",
        question = "Where are the 18 Lyric Motion Styles, Poster Studio, and Lyric Video Studio?",
        answer = "Tap the 3rd floating button in Lyrics (beside Translate & Romanize) to pick from 18 motion styles. Launch Poster Studio or Lyric Video Studio from Player ⋮ (or Share Lyrics → Make a lyric video on Android) to export high-res PNGs or dynamic-duration MP4s.",
    ),
    DesktopFaqEntry(
        category = "Discovery & Sync",
        question = "What are the New tab, merged Search, Connect handoff, and Vibe Mix DJ?",
        answer = "The New tab showcases a spotlight carousel, 16:9 videos, and Best New Songs, while Search merges Browse Categories right under compact recent history. Pair Phone ↔ PC via Devices / Connect to PC for encrypted handoff ('Continue from 1:42?'), and launch Vibe Mix DJ from Home to generate mood prompt mixes locally.",
    ),
    DesktopFaqEntry(
        category = "Sign-In & Troubleshooting",
        question = "How does Desktop YouTube Music sign-in work?",
        answer = "OpenChord launches your installed Chromium browser (Chrome, Edge, Brave, or Chromium) in an isolated temp profile so Passkeys and 2FA work natively. DevTools cURL / cookie paste is also available as a fallback. Full FAQ lives in FAQ.md on GitHub.",
    ),
)

@Composable
private fun DesktopFaqSection() {
    var expandedIndex by remember { mutableStateOf<Int?>(0) }
    SettingsSectionCard(
        icon = Icons.Rounded.Info,
        title = "FAQ & Feature Setup Guide",
        subtitle = "Setup steps, use cases & tips for every OpenChord feature",
    ) {
        desktopFaqEntries.forEachIndexed { idx, entry ->
            val open = expandedIndex == idx
            Surface(
                onClick = { expandedIndex = if (open) null else idx },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (open) 0.55f else 0.30f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = if (open) 0.6f else 0.35f),
                        RoundedCornerShape(12.dp),
                    ),
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = entry.category.uppercase(Locale.ROOT),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = entry.question,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Icon(
                            imageVector = if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (open) "Collapse" else "Expand",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AnimatedVisibility(visible = open) {
                        Text(
                            text = entry.answer,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatHz(hz: Float): String =
    if (hz >= 1000f) {
        val k = hz / 1000f
        if (k % 1f == 0f) "${k.toInt()} kHz" else "${"%.1f".format(Locale.ROOT, k)} kHz"
    } else {
        "${hz.toInt()} Hz"
    }

private fun formatDb(db: Float): String {
    val rounded = "%.1f".format(Locale.ROOT, db)
    return if (db > 0.05f) "+$rounded dB" else "$rounded dB"
}

private fun formatEnumLabel(raw: String): String =
    raw.lowercase(Locale.ROOT)
        .split('_')
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

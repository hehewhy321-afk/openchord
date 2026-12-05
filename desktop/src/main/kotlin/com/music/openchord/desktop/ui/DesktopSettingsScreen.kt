package com.music.openchord.desktop.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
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
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.AutomixPerformanceMode
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.EqualizerPreset
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.player.MAX_LYRICS_OFFSET_MS
import com.music.bitchord.ui.player.MIN_LYRICS_OFFSET_MS
import com.music.openchord.desktop.DesktopAppInfo
import com.music.openchord.desktop.os.DesktopFilePicker
import com.music.openchord.desktop.platform.DesktopBackup
import com.music.openchord.desktop.platform.DesktopBackupSummary
import com.music.openchord.desktop.platform.DesktopBorderEffect
import com.music.openchord.desktop.platform.DesktopDownloadQuality
import com.music.openchord.desktop.platform.DesktopLocalMusicSort
import com.music.openchord.desktop.platform.DesktopLyricsPreset
import com.music.openchord.desktop.platform.DesktopSettingsStore
import com.music.openchord.desktop.platform.DesktopThemeMode
import com.music.openchord.desktop.platform.DesktopUpdateInfo
import java.nio.file.Path
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class SettingsCategory(
    val label: String,
    val icon: ImageVector,
) {
    APPEARANCE("Appearance & Studio", Icons.Rounded.Palette),
    PLAYBACK("Playback & Audio", Icons.Rounded.GraphicEq),
    LYRICS("Lyrics & Visuals", Icons.Rounded.Lyrics),
    DOWNLOADS("Downloads & Local", Icons.Rounded.Folder),
    ACCOUNTS("Scrobble & Discord", Icons.Rounded.Sync),
    CONTENT("Content, Backup & Updates", Icons.Rounded.Tune),
}

/**
 * Responsive Desktop Settings screen with category rail, search bar, embedded Mochy
 * Customise Studio, and full Android-parity configuration sections.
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
) {
    var selectedCategory by remember { mutableStateOf(SettingsCategory.APPEARANCE) }
    var searchQuery by remember { mutableStateOf("") }
    val normalizedQuery = searchQuery.trim().lowercase(Locale.ROOT)
    val isSearching = normalizedQuery.isNotEmpty()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 720.dp

        Column(modifier = Modifier.fillMaxSize()) {
            // Header + Search Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PAGE_GUTTER, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Settings",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Mochy Studio, playback, lyrics, downloads, scrobbling, and backups",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    placeholder = { Text("Search settings (theme, crossfade, border, last.fm, mpv…)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 920.dp)
                        .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                )

                if (!isWide && !isSearching) {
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

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (isWide && !isSearching) {
                    Column(
                        modifier = Modifier
                            .width(236.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        SettingsCategory.entries.forEach { category ->
                            val selected = selectedCategory == category
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        } else {
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                                        },
                                    )
                                    .clickable(role = Role.Tab) { selectedCategory = category }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = category.icon,
                                    contentDescription = null,
                                    tint = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = category.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outline)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = PAGE_GUTTER, vertical = 16.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 920.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        val showAppearance = shouldShowSection(
                            isSearching, normalizedQuery, selectedCategory, SettingsCategory.APPEARANCE,
                            "appearance theme dark light system minimal zen border light neon prism aurora mochy studio deck skin font typography blur corner radius",
                        )
                        val showPlayback = shouldShowSection(
                            isSearching, normalizedQuery, selectedCategory, SettingsCategory.PLAYBACK,
                            "playback audio quality streaming wifi cellular premium crossfade automix smart fade skip silence sleep timer spatial loudness normalize direct source equalizer eq mpv",
                        )
                        val showLyrics = shouldShowSection(
                            isSearching, normalizedQuery, selectedCategory, SettingsCategory.LYRICS,
                            "lyrics synced syllable glow blur preset motion wave karaoke offset translation canvas spotify",
                        )
                        val showDownloads = shouldShowSection(
                            isSearching, normalizedQuery, selectedCategory, SettingsCategory.DOWNLOADS,
                            "downloads offline liked songs quality lossless cache limit local music folders rescan sort filter",
                        )
                        val showAccounts = shouldShowSection(
                            isSearching, normalizedQuery, selectedCategory, SettingsCategory.ACCOUNTS,
                            "accounts youtube discord rich presence details audio quality activity lastfm last.fm scrobble listenbrainz token",
                        )
                        val showContent = shouldShowSection(
                            isSearching, normalizedQuery, selectedCategory, SettingsCategory.CONTENT,
                            "content prefer music only hide recents videos top picks moods square thumbnails reduce animation blur blend nerd stats best part listen together backup export import restore updates",
                        )

                        if (isSearching && !showAppearance && !showPlayback && !showLyrics && !showDownloads && !showAccounts && !showContent) {
                            SettingsSectionCard(title = "No matching settings") {
                                Text(
                                    text = "No settings matched \"$searchQuery\". Try searching for theme, crossfade, border, lyrics, last.fm, or mpv.",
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
                                onDiscordRpcEnabledChange = onDiscordRpcEnabledChange,
                                onTextInputFocusChanged = onTextInputFocusChanged,
                            )
                        }

                        if (showContent) {
                            ContentBackupUpdatesSection(
                                settings = settings,
                                availableUpdate = availableUpdate,
                                checkingForUpdates = checkingForUpdates,
                                onExportBackup = onExportBackup,
                                onImportBackup = onImportBackup,
                                onShowMessage = onShowMessage,
                                onCheckForUpdates = onCheckForUpdates,
                                onOpenUpdateUrl = onOpenUpdateUrl,
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                    }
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

    SettingsSectionCard(title = "Theme, Behavior & Window Effects") {
        Text("Desktop Theme Mode", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DesktopThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = themeMode == mode,
                    onClick = { onThemeModeChange(mode) },
                    label = { Text(mode.label) },
                )
            }
        }

        SettingsSwitchRow(
            title = "Minimal / Zen Mode",
            subtitle = "Streamlined distraction-free Now Playing presentation",
            checked = minimalPlayerMode,
            onCheckedChange = onMinimalPlayerModeChange,
        )

        Text("Quick Border Light Preset", style = MaterialTheme.typography.titleSmall)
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

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

        SettingsSwitchRow(
            title = "Minimize to System Tray on Close",
            subtitle = if (traySupported) {
                "Keep OpenChord playing in the tray when the window is closed"
            } else {
                "System tray is unavailable in this desktop session"
            },
            checked = minimizeToTray,
            onCheckedChange = onMinimizeToTrayChange,
            enabled = traySupported,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            OutlinedButton(onClick = onOpenAppearance) {
                Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Studio Modal")
            }
        }
    }

    SettingsSectionCard(title = "Mochy Customise Studio") {
        DesktopAppearanceStudioContent(
            settings = settings,
            onShowMessage = onShowMessage,
        )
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
) {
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
    val mpvPathOverride by settings.mpvPathOverride.collectAsStateWithLifecycle()

    var mpvInput by remember(mpvPathOverride) { mutableStateOf(mpvPathOverride.orEmpty()) }
    val uiScope = rememberCoroutineScope()

    SettingsSectionCard(title = "Streaming & Queue Behavior") {
        Text("Streaming Quality (Unmetered / Wi-Fi)", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AudioQuality.entries.forEach { quality ->
                FilterChip(
                    selected = audioQualityWifi == quality,
                    onClick = { settings.setAudioQualityWifi(quality) },
                    label = { Text(quality.label) },
                )
            }
        }

        Text("Streaming Quality (Metered)", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AudioQuality.entries.forEach { quality ->
                FilterChip(
                    selected = audioQualityCellular == quality,
                    onClick = { settings.setAudioQualityCellular(quality) },
                    label = { Text(quality.label) },
                )
            }
        }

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

    SettingsSectionCard(title = "Transitions, Normalization & Audio Effects") {
        SettingsSliderRow(
            label = "Crossfade Duration",
            valueText = if (crossfadeSeconds < 0.5f) "Off" else "${crossfadeSeconds.toInt()} s",
            value = crossfadeSeconds,
            valueRange = 0f..DesktopSettingsStore.MAX_CROSSFADE_SECONDS,
            onValueChange = { settings.setCrossfadeSeconds(it.toInt().toFloat()) },
        )

        SettingsSwitchRow(
            title = "Smart Fade (Automix)",
            subtitle = "Analyze track tempo and energy for beat-matched transitions",
            checked = smartFadeEnabled,
            onCheckedChange = settings::setSmartFadeEnabled,
        )

        Text("Automix Analysis Budget", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AutomixPerformanceMode.entries.forEach { mode ->
                FilterChip(
                    selected = automixPerformanceMode == mode,
                    onClick = { settings.setAutomixPerformanceMode(mode) },
                    label = { Text(formatEnumLabel(mode.name)) },
                )
            }
        }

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

    SettingsSectionCard(title = "7-Band Equalizer") {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.widthIn(max = 520.dp)) {
                Text("Equalizer (${formatEnumLabel(equalizerPreset.name)})", style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Drives mpv lavfi 7-band equalizer (${EqLayout.MANUAL_BANDS_HZ.joinToString(" / ") { formatHz(it) }})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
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
        }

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

    SettingsSectionCard(title = "Audio Engine (mpv)") {
        Text(
            text = "Optional path override to an mpv executable. Leave blank to auto-detect from PATH or app/bin.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OutlinedTextField(
            value = mpvInput,
            onValueChange = { mpvInput = it },
            singleLine = true,
            label = { Text("mpv executable path") },
            placeholder = { Text("Auto-detect") },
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

    var langInput by remember(translationLanguage) { mutableStateOf(translationLanguage) }

    SettingsSectionCard(title = "Synced Lyrics & Motion") {
        SettingsSwitchRow(
            title = "Time-Synced Lyrics",
            subtitle = "Fetch karaoke and line-synced lyrics from configured providers",
            checked = syncedLyrics,
            onCheckedChange = settings::setSyncedLyrics,
        )
        SettingsSwitchRow(
            title = "Prioritize Syllable Sync",
            subtitle = "Keep checking providers for word-by-word timing when only line sync arrived",
            checked = prioritizeSyllableSync,
            onCheckedChange = settings::setPrioritizeSyllableSync,
        )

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

    SettingsSectionCard(title = "Animated Canvas & Artwork") {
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

    SettingsSectionCard(title = "Downloads & Storage") {
        Text("Download Quality", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DesktopDownloadQuality.entries.forEach { quality ->
                FilterChip(
                    selected = downloadQuality == quality,
                    onClick = { settings.setDownloadQuality(quality) },
                    label = { Text(quality.label) },
                )
            }
        }

        SettingsSwitchRow(
            title = "Download Liked Songs",
            subtitle = "$downloadedCount offline track(s) · $pendingLikesCount pending sync",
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

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = onOpenDownloads) {
                Icon(BitChordIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Open Downloads")
            }
            if (pendingLikesCount > 0 && signedIn) {
                OutlinedButton(onClick = onRetryPendingSync) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Retry Pending Likes")
                }
            }
        }
    }

    SettingsSectionCard(title = "Local Music Library") {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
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
                Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add Folder…")
            }
            OutlinedButton(
                onClick = onRescanLocalLibrary,
                enabled = localFolders.isNotEmpty(),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Rescan")
            }
        }

        if (localFolders.isEmpty()) {
            Text(
                text = "No local folders configured.",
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

        SettingsSwitchRow(
            title = "Filter Non-Music Audio",
            subtitle = "Hide short clips, voice recordings, and notification sounds",
            checked = filterNonMusicAudio,
            onCheckedChange = settings::setFilterNonMusicAudio,
        )

        Text("Local Music Sort", style = MaterialTheme.typography.titleSmall)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            DesktopLocalMusicSort.entries.forEach { sort ->
                FilterChip(
                    selected = localMusicSort == sort,
                    onClick = { settings.setLocalMusicSort(sort) },
                    label = { Text(sort.label) },
                )
            }
        }
    }
}

@Composable
private fun AccountsScrobbleDiscordSection(
    settings: DesktopSettingsStore,
    signedIn: Boolean,
    onDiscordRpcEnabledChange: (Boolean) -> Unit,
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

    var discordNameInput by remember(discordActivityName) { mutableStateOf(discordActivityName) }
    var lbTokenInput by remember(listenBrainzToken) { mutableStateOf(listenBrainzToken) }

    SettingsSectionCard(title = "YouTube Music Account") {
        Text(
            text = if (signedIn) {
                "Signed in to YouTube Music. Manage accounts from the Account button in the navigation rail."
            } else {
                "Not signed in. Sign in from the Account button in the navigation rail to sync library and likes."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    SettingsSectionCard(title = "Discord Rich Presence") {
        SettingsSwitchRow(
            title = "Enable Discord Rich Presence",
            subtitle = "Share the currently playing track on your local Discord client",
            checked = discordRpcEnabled,
            onCheckedChange = onDiscordRpcEnabledChange,
        )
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

    SettingsSectionCard(title = "Last.fm Scrobbling") {
        SettingsSwitchRow(
            title = "Enable Last.fm",
            subtitle = "Connect scrobbling rules for Last.fm",
            checked = lastfmEnabled,
            onCheckedChange = settings::setLastfmEnabled,
        )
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

    SettingsSectionCard(title = "ListenBrainz") {
        SettingsSwitchRow(
            title = "Enable ListenBrainz",
            subtitle = "Submit listens to ListenBrainz using your user token",
            checked = listenBrainzEnabled,
            onCheckedChange = settings::setListenBrainzEnabled,
        )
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContentBackupUpdatesSection(
    settings: DesktopSettingsStore,
    availableUpdate: DesktopUpdateInfo?,
    checkingForUpdates: Boolean,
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

    SettingsSectionCard(title = "Content Preferences") {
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

    SettingsSectionCard(title = "Player Diagnostics & Performance") {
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

    SettingsSectionCard(title = "Backup & Restore") {
        Text(
            text = "Export or import Android-compatible ${DesktopBackup.suggestedName()} files including settings and monthly listening history.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Button(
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
            OutlinedButton(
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
                                    onShowMessage("Imported ${summary.settings} setting(s) and ${summary.months} month(s) of stats")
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

    SettingsSectionCard(title = "Application Updates") {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.widthIn(max = 520.dp)) {
                Text(
                    text = "OpenChord Desktop v${DesktopAppInfo.versionName()}",
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = if (availableUpdate != null) {
                        "Update v${availableUpdate.version} available${availableUpdate.assetName?.let { " · $it" }.orEmpty()}"
                    } else {
                        "Check GitHub Releases for newer desktop installers"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (availableUpdate != null) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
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
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(14.dp)),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            content()
        }
    }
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
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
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
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth(),
        )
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

package com.music.openchord.desktop.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.PlayerTheme
import com.music.bitchord.playback.EqLayout
import com.music.bitchord.playback.EqualizerPreset
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.openchord.desktop.DesktopAppInfo
import com.music.openchord.desktop.os.DesktopFilePicker
import com.music.openchord.desktop.platform.DesktopBackup
import com.music.openchord.desktop.platform.DesktopBackupSummary
import com.music.openchord.desktop.platform.DesktopSettingsStore
import com.music.openchord.desktop.platform.DesktopUpdateInfo
import java.nio.file.Path
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full Desktop Settings screen covering Appearance, Playback & 7-band EQ,
 * Downloads & Offline Likes, Local Music Folders, Android-compatible Backup
 * Export/Import, Minimize-to-Tray, and `mpv` executable override.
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
) {
    val playerTheme by settings.playerTheme.collectAsStateWithLifecycle()
    val audioQualityWifi by settings.audioQualityWifi.collectAsStateWithLifecycle()
    val autoplay by settings.autoplay.collectAsStateWithLifecycle()
    val equalizerEnabled by settings.equalizerEnabled.collectAsStateWithLifecycle()
    val equalizerBands by settings.equalizerBands.collectAsStateWithLifecycle()
    val equalizerPreset by settings.equalizerPreset.collectAsStateWithLifecycle()
    val downloadLikedSongs by settings.downloadLikedSongs.collectAsStateWithLifecycle()
    val minimizeToTray by settings.minimizeToTray.collectAsStateWithLifecycle()
    val discordRpcEnabled by settings.discordRpcEnabled.collectAsStateWithLifecycle()
    val localFolders by settings.localFolders.collectAsStateWithLifecycle()
    val mpvPathOverride by settings.mpvPathOverride.collectAsStateWithLifecycle()

    var mpvInput by remember(mpvPathOverride) { mutableStateOf(mpvPathOverride.orEmpty()) }
    val uiScope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = PAGE_GUTTER, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Playback, 7-band equalizer, downloads, local folders, and Android-compatible backups",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ── Appearance & System Tray ────────────────────────────────────────
        SettingsSectionCard(title = "Appearance & Behavior") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Player Appearance & Skins", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Configure OpenDeck layouts, custom skins, colors, and lyrics styling",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(onClick = onOpenAppearance) {
                    Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Customize")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PlayerTheme.entries.forEach { theme ->
                    FilterChip(
                        selected = playerTheme == theme,
                        onClick = { settings.setPlayerTheme(theme) },
                        label = { Text(theme.name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Minimize to System Tray on Close", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (traySupported) {
                            "Keep OpenChord playing in the tray when the window is closed"
                        } else {
                            "System tray is unavailable in this desktop session"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = minimizeToTray,
                    onCheckedChange = onMinimizeToTrayChange,
                    enabled = traySupported,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Discord Rich Presence", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Share the currently playing track on your local Discord client",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = discordRpcEnabled,
                    onCheckedChange = onDiscordRpcEnabledChange,
                )
            }
        }

        // ── Playback & Equalizer ────────────────────────────────────────────
        SettingsSectionCard(title = "Playback & 7-Band Equalizer") {
            Text("Streaming Quality", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AudioQuality.entries.forEach { quality ->
                    FilterChip(
                        selected = audioQualityWifi == quality,
                        onClick = { settings.setAudioQualityWifi(quality) },
                        label = { Text(quality.name.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() }) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Autoplay", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Continue playback automatically when the current queue finishes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = autoplay,
                    onCheckedChange = { settings.setAutoplay(it) },
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Equalizer (${formatPresetLabel(equalizerPreset)})", style = MaterialTheme.typography.titleSmall)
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
                        label = { Text(formatPresetLabel(preset)) },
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

        // ── Downloads & Offline Likes ───────────────────────────────────────
        SettingsSectionCard(title = "Downloads & Offline Likes") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Download Liked Songs", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "$downloadedCount offline track(s) · $pendingLikesCount pending sync",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = downloadLikedSongs,
                    onCheckedChange = onToggleDownloadLikedSongs,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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

        // ── Local Music Folders ─────────────────────────────────────────────
        SettingsSectionCard(title = "Local Music Folders") {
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
        }

        // ── Backup & Restore ────────────────────────────────────────────────
        SettingsSectionCard(title = "Backup & Restore") {
            Text(
                text = "Export or import Android-compatible ${DesktopBackup.suggestedName()} files including settings and monthly listening history.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                                        onShowMessage("Exported backup (${months} month(s)) to ${normalized.fileName}")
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

        // ── Audio Engine (mpv) ──────────────────────────────────────────────
        SettingsSectionCard(title = "Audio Engine (mpv)") {
            Text(
                text = "Optional path override to an mpv executable. Leave blank to auto-detect from PATH or app/bin.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = mpvInput,
                    onValueChange = { mpvInput = it },
                    singleLine = true,
                    label = { Text("mpv executable path") },
                    placeholder = { Text("Auto-detect") },
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { onTextInputFocusChanged(it.hasFocus) },
                )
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

        // ── Updates ─────────────────────────────────────────────────────────
        SettingsSectionCard(title = "Application Updates") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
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
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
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

private fun formatPresetLabel(preset: EqualizerPreset): String =
    preset.name
        .lowercase(Locale.ROOT)
        .split('_')
        .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }

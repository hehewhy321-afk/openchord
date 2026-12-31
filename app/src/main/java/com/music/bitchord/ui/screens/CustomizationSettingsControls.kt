// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.screens

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.RoundedCorner
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.appearance.BlurQuality
import com.music.bitchord.data.appearance.CustomizationDefaults
import com.music.bitchord.data.appearance.HomeStyle
import com.music.bitchord.data.appearance.LyricsMotionStyle
import com.music.bitchord.data.appearance.PlayerAppearanceLayout
import com.music.bitchord.data.appearance.AudioVisualizerStyle
import com.music.bitchord.data.appearance.PlayerSliderStyle
import com.music.bitchord.ui.player.VisualizerStyleSelectorRow
import com.music.bitchord.data.appearance.PlaylistStyle
import com.music.bitchord.data.appearance.SongSwipeAction
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.player.PlayerSliderStyleCard
import com.music.bitchord.ui.theme.FontManager
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Quick-pick strip right inside Settings for Mochy-Music player styles + Classic + OpenDeck studio. */
@Composable
internal fun PlayerStyleQuickStrip(
    activeLayout: PlayerAppearanceLayout,
    onSelectLayout: (PlayerAppearanceLayout) -> Unit,
    onOpenStudio: () -> Unit,
) {
    val options = rememberPlayerStyleQuickOptions()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { layout ->
            val selected = activeLayout == layout
            FilterChipPill(
                label = layout.displayName,
                selected = selected,
                onClick = { onSelectLayout(layout) },
            )
        }
        FilterChipPill(
            label = if (activeLayout.isDeckLayout) "Hardware: ${activeLayout.displayName}" else "All Styles & Decks…",
            selected = activeLayout.isDeckLayout,
            onClick = onOpenStudio,
        )
    }
}

private fun rememberPlayerStyleQuickOptions(): List<PlayerAppearanceLayout> =
    listOf(PlayerAppearanceLayout.CLASSIC) + PlayerAppearanceLayout.modernEntries

@Composable
internal fun CoverRoundingCustomizationRow() {
    val radius by AppSettings.coverCornerRadiusDp.collectAsStateWithLifecycle()
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ROW_INSET, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(radius.dp))
                    .background(primary.copy(alpha = 0.16f))
                    .border(1.5.dp, primary, RoundedCornerShape(radius.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.RoundedCorner,
                    contentDescription = null,
                    tint = primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Cover Rounding",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "${radius.roundToInt()} dp corner radius across covers & cards",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (radius != CustomizationDefaults.COVER_CORNER_RADIUS_DP) {
                TextButton(
                    onClick = { AppSettings.setCoverCornerRadiusDp(CustomizationDefaults.COVER_CORNER_RADIUS_DP) },
                ) {
                    Text("Reset")
                }
            }
        }
        Slider(
            value = radius,
            onValueChange = AppSettings::setCoverCornerRadiusDp,
            valueRange = CustomizationDefaults.MIN_COVER_CORNER_RADIUS_DP..CustomizationDefaults.MAX_COVER_CORNER_RADIUS_DP,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = ROW_INSET, end = ROW_INSET, bottom = 8.dp),
        )
    }
}

@Composable
internal fun PlayerSliderStyleCustomizationRow() {
    val selected by AppSettings.playerSliderStyle.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        CustomizationHeaderRow(
            icon = Icons.Rounded.Tune,
            title = "Player Slider Style",
            subtitle = selected.subtitle,
            value = selected.displayName,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = ROW_INSET),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PlayerSliderStyle.entries.forEach { style ->
                PlayerSliderStyleCard(
                    style = style,
                    selected = style == selected,
                    onClick = { AppSettings.setPlayerSliderStyle(style) },
                    modifier = Modifier.width(156.dp),
                )
            }
        }
    }
}

@Composable
internal fun VisualizerStyleCustomizationRow() {
    val selected by AppSettings.visualizerStyle.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        CustomizationHeaderRow(
            icon = Icons.Rounded.Tune,
            title = "Live Audio Visualizer",
            subtitle = selected.subtitle,
            value = selected.displayName,
        )
        Spacer(Modifier.height(10.dp))
        VisualizerStyleSelectorRow(
            selected = selected,
            onSelect = AppSettings::setVisualizerStyle,
            modifier = Modifier.padding(horizontal = ROW_INSET),
        )
    }
}

@Composable
internal fun HomeStyleCustomizationRow() {
    val selected by AppSettings.homeStyle.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        CustomizationHeaderRow(
            icon = Icons.Rounded.Home,
            title = "Home Style",
            subtitle = selected.subtitle,
            value = selected.displayName,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = ROW_INSET),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HomeStyle.entries.forEach { style ->
                val isSelected = style == selected
                MiniStylePreviewCard(
                    title = style.displayName,
                    selected = isSelected,
                    onClick = { AppSettings.setHomeStyle(style) },
                ) { accent, muted ->
                    when (style) {
                        HomeStyle.LISTEN_NOW -> {
                            repeat(3) { row ->
                                val y = size.height * (0.20f + row * 0.25f)
                                drawRoundRect(accent, Offset(size.width * 0.14f, y), Size(size.width * 0.16f, size.height * 0.16f), CornerRadius(3f))
                                drawRoundRect(muted, Offset(size.width * 0.36f, y + 4f), Size(size.width * 0.48f, size.height * 0.08f), CornerRadius(3f))
                            }
                        }
                        HomeStyle.MOCHY_HERO -> {
                            drawRoundRect(accent, Offset(size.width * 0.12f, size.height * 0.14f), Size(size.width * 0.76f, size.height * 0.44f), CornerRadius(6f))
                            drawRoundRect(muted, Offset(size.width * 0.12f, size.height * 0.66f), Size(size.width * 0.34f, size.height * 0.20f), CornerRadius(4f))
                            drawRoundRect(muted, Offset(size.width * 0.54f, size.height * 0.66f), Size(size.width * 0.34f, size.height * 0.20f), CornerRadius(4f))
                        }
                        HomeStyle.HOP_IN -> {
                            for (r in 0..1) for (c in 0..1) {
                                val x = size.width * (0.12f + c * 0.40f)
                                val y = size.height * (0.16f + r * 0.26f)
                                drawRoundRect(accent, Offset(x, y), Size(size.width * 0.36f, size.height * 0.18f), CornerRadius(4f))
                            }
                            drawRoundRect(muted, Offset(size.width * 0.12f, size.height * 0.72f), Size(size.width * 0.76f, size.height * 0.14f), CornerRadius(4f))
                        }
                        HomeStyle.SPEED_DIAL -> {
                            val cellW = size.width * 0.22f
                            val cellH = size.height * 0.20f
                            val gapX = size.width * 0.05f
                            val gapY = size.height * 0.06f
                            for (r in 0..2) for (c in 0..2) {
                                val x = size.width * 0.12f + c * (cellW + gapX)
                                val y = size.height * 0.15f + r * (cellH + gapY)
                                drawRoundRect(if (r == 0 && c == 0) accent else muted, Offset(x, y), Size(cellW, cellH), CornerRadius(4f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlaylistStyleCustomizationRow() {
    val selected by AppSettings.playlistStyle.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        CustomizationHeaderRow(
            icon = Icons.Rounded.QueueMusic,
            title = "Playlist & Album Style",
            subtitle = selected.subtitle,
            value = selected.displayName,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = ROW_INSET),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PlaylistStyle.entries.forEach { style ->
                val isSelected = style == selected
                MiniStylePreviewCard(
                    title = style.displayName,
                    selected = isSelected,
                    onClick = { AppSettings.setPlaylistStyle(style) },
                ) { accent, muted ->
                    when (style) {
                        PlaylistStyle.CLASSIC -> {
                            drawRoundRect(accent, Offset(size.width * 0.26f, size.height * 0.14f), Size(size.width * 0.48f, size.height * 0.44f), CornerRadius(6f))
                            drawRoundRect(muted, Offset(size.width * 0.20f, size.height * 0.68f), Size(size.width * 0.60f, size.height * 0.10f), CornerRadius(3f))
                        }
                        PlaylistStyle.FLOW -> {
                            drawRect(accent.copy(alpha = 0.65f), Offset.Zero, Size(size.width, size.height * 0.56f))
                            drawRoundRect(Color.White.copy(alpha = 0.78f), Offset(size.width * 0.22f, size.height * 0.66f), Size(size.width * 0.56f, size.height * 0.10f), CornerRadius(3f))
                        }
                        PlaylistStyle.MINIMAL -> {
                            drawCircle(accent, radius = size.minDimension * 0.22f, center = Offset(size.width * 0.50f, size.height * 0.34f))
                            drawRoundRect(muted, Offset(size.width * 0.24f, size.height * 0.66f), Size(size.width * 0.52f, size.height * 0.10f), CornerRadius(3f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BlurControlsSectionRows() {
    val blurStrength by AppSettings.blurStrengthDp.collectAsStateWithLifecycle()
    val blurQuality by AppSettings.blurQuality.collectAsStateWithLifecycle()
    val elementBlur by AppSettings.elementBlur.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxWidth()) {
        CustomizationHeaderRow(
            icon = Icons.Rounded.BlurOn,
            title = "Blur Strength & Quality",
            subtitle = "${blurStrength.roundToInt()} dp glass radius · ${blurQuality.displayName}",
            value = "${blurStrength.roundToInt()} dp",
        )
        Slider(
            value = blurStrength,
            onValueChange = AppSettings::setBlurStrengthDp,
            valueRange = CustomizationDefaults.MIN_BLUR_STRENGTH_DP..CustomizationDefaults.MAX_BLUR_STRENGTH_DP,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ROW_INSET),
        )
        SegmentedControl(
            options = BlurQuality.entries.map { it.displayName },
            selectedIndex = BlurQuality.entries.indexOf(blurQuality),
            onSelect = { AppSettings.setBlurQuality(BlurQuality.entries[it]) },
            modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 10.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { AppSettings.setElementBlur(!elementBlur) }
                .padding(horizontal = ROW_INSET, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Element Blur",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Frost panels and soften unfocused synced lyric lines",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            IosSwitch(
                checked = elementBlur,
                onCheckedChange = AppSettings::setElementBlur,
            )
        }
    }
}

@Composable
internal fun AnimationSpeedCustomizationRow() {
    val speed by AppSettings.animationSpeed.collectAsStateWithLifecycle()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = ROW_INSET, end = ROW_INSET, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Speed,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Animation Speed",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "${String.format("%.2f", speed)}x motion speed across lyrics and transitions",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (speed != CustomizationDefaults.ANIMATION_SPEED) {
                TextButton(
                    onClick = { AppSettings.setAnimationSpeed(CustomizationDefaults.ANIMATION_SPEED) },
                ) {
                    Text("1.0x")
                }
            }
        }
        Slider(
            value = speed,
            onValueChange = AppSettings::setAnimationSpeed,
            valueRange = CustomizationDefaults.MIN_ANIMATION_SPEED..CustomizationDefaults.MAX_ANIMATION_SPEED,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = ROW_INSET, end = ROW_INSET, bottom = 8.dp),
        )
    }
}

@Composable
internal fun LyricsAnimationCustomizationRow() {
    val motionStyle by AppSettings.lyricsMotionStyle.collectAsStateWithLifecycle()
    val lyricsGlow by AppSettings.lyricsGlow.collectAsStateWithLifecycle()
    val lyricsTinted by AppSettings.lyricsTinted.collectAsStateWithLifecycle()
    val textScale by AppSettings.lyricsTextScale.collectAsStateWithLifecycle()
    val lineSpacingScale by AppSettings.lyricsLineSpacingScale.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        CustomizationHeaderRow(
            icon = Icons.Rounded.Lyrics,
            title = "Lyrics Animation & Sizing",
            subtitle = motionStyle.subtitle,
            value = motionStyle.displayName,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = ROW_INSET),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LyricsMotionStyle.entries.forEach { style ->
                FilterChipPill(
                    label = style.displayName,
                    selected = style == motionStyle,
                    onClick = { AppSettings.setLyricsMotionStyle(style) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { AppSettings.setLyricsGlow(!lyricsGlow) }
                .padding(horizontal = ROW_INSET, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Optical Lyric Glow", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
                Text("Soft halo behind active karaoke words", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IosSwitch(checked = lyricsGlow, onCheckedChange = AppSettings::setLyricsGlow)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { AppSettings.setLyricsTinted(!lyricsTinted) }
                .padding(horizontal = ROW_INSET, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Album-Tinted Lyrics Wash", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
                Text("Blend track accent tones into the lyrics stage", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IosSwitch(checked = lyricsTinted, onCheckedChange = AppSettings::setLyricsTinted)
        }
        Column(modifier = Modifier.padding(horizontal = ROW_INSET)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Lyrics Text Size", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                Text("${(textScale * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Slider(
                value = textScale,
                onValueChange = AppSettings::setLyricsTextScale,
                valueRange = CustomizationDefaults.MIN_LYRICS_TEXT_SCALE..CustomizationDefaults.MAX_LYRICS_TEXT_SCALE,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Line Spacing", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                Text("${(lineSpacingScale * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Slider(
                value = lineSpacingScale,
                onValueChange = AppSettings::setLyricsLineSpacingScale,
                valueRange = CustomizationDefaults.MIN_LYRICS_LINE_SPACING_SCALE..CustomizationDefaults.MAX_LYRICS_LINE_SPACING_SCALE,
            )
        }
    }
}

@Composable
internal fun GesturesCustomizationRow() {
    val swipeRight by AppSettings.swipeRightAction.collectAsStateWithLifecycle()
    val swipeDownAnywhere by AppSettings.swipeDownAnywhereToClose.collectAsStateWithLifecycle()
    val hideNavBar by AppSettings.hideNavBarInPlayer.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
    ) {
        CustomizationHeaderRow(
            icon = Icons.Rounded.Swipe,
            title = "Gestures & Player Bars",
            subtitle = "Song row swipe action & player close gesture",
            value = swipeRight.displayName,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Song row swipe action",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = ROW_INSET),
        )
        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = ROW_INSET),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SongSwipeAction.entries.forEach { action ->
                FilterChipPill(
                    label = action.displayName,
                    selected = action == swipeRight,
                    onClick = { AppSettings.setSwipeRightAction(action) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { AppSettings.setSwipeDownAnywhereToClose(!swipeDownAnywhere) }
                .padding(horizontal = ROW_INSET, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Swipe down anywhere to close player", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
                Text("Allow dragging down outside the top handle", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IosSwitch(checked = swipeDownAnywhere, onCheckedChange = AppSettings::setSwipeDownAnywhereToClose)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { AppSettings.setHideNavBarInPlayer(!hideNavBar) }
                .padding(horizontal = ROW_INSET, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Immersive Player Bar", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
                Text("Minimize bottom gesture chrome in Modern Players", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IosSwitch(checked = hideNavBar, onCheckedChange = AppSettings::setHideNavBarInPlayer)
        }
    }
}

@Composable
internal fun CustomFontImportBanner() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val customFontName by AppSettings.customFontName.collectAsStateWithLifecycle()
    val customFontPath by AppSettings.customFontPath.collectAsStateWithLifecycle()
    val hasCustom = customFontPath.isNotBlank()

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                when (val result = FontManager.importFont(context, uri)) {
                    is FontManager.ImportResult.Success -> {
                        Toast.makeText(context, "Applied font: ${result.name}", Toast.LENGTH_SHORT).show()
                    }
                    is FontManager.ImportResult.Error -> {
                        Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                try {
                    launcher.launch(arrayOf("*/*"))
                } catch (_: ActivityNotFoundException) {
                    Toast.makeText(context, "No file picker available", Toast.LENGTH_SHORT).show()
                }
            }
            .padding(horizontal = ROW_INSET, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.FileUpload,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (hasCustom) "Imported: $customFontName" else "Import Custom Font (.ttf / .otf)",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = if (hasCustom) "Tap to replace with another .ttf or .otf file" else "Load your own typeface for the whole app",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (hasCustom) {
            IconButton(onClick = AppSettings::clearCustomFont) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove custom font",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CustomizationHeaderRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    value: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ROW_INSET),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
        )
    }
}

@Composable
private fun FilterChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val ink = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    val border = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    Text(
        text = label,
        color = ink,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        modifier = Modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.2.dp, border, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

@Composable
private fun MiniStylePreviewCard(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    drawPreview: androidx.compose.ui.graphics.drawscope.DrawScope.(accent: Color, muted: Color) -> Unit,
) {
    val accent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
    val borderColor = if (selected) accent else MaterialTheme.colorScheme.outlineVariant
    val bg = if (selected) accent.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)

    Column(
        modifier = Modifier
            .width(106.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(if (selected) 1.8.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surface),
        ) {
            drawPreview(accent, muted)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

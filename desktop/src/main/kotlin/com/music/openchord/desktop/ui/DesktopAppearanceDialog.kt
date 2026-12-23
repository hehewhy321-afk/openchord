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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.appearance.BedsideClockFace
import com.music.bitchord.data.appearance.BedsideNightTint
import com.music.bitchord.data.appearance.BlurQuality
import com.music.bitchord.data.appearance.CustomizationDefaults
import com.music.bitchord.data.appearance.DeckColorMode
import com.music.bitchord.data.appearance.DeckSkin
import com.music.bitchord.data.appearance.DeckSkinParseResult
import com.music.bitchord.data.appearance.HomeStyle
import com.music.bitchord.data.appearance.IpodTheme
import com.music.bitchord.data.appearance.IpodWheelColor
import com.music.bitchord.data.appearance.LyricsMotionStyle
import com.music.bitchord.data.appearance.PlayerAppearanceLayout
import com.music.bitchord.data.appearance.PlayerSliderStyle
import com.music.bitchord.data.appearance.PlayerStyleFamily
import com.music.bitchord.data.appearance.PlaylistStyle
import com.music.bitchord.data.settings.PlayerTheme
import com.music.bitchord.ui.opendeck.rememberOpenDeckThemeCatalog
import com.music.bitchord.ui.player.PlayerSliderStyleCard
import com.music.openchord.desktop.os.DesktopFilePicker
import com.music.openchord.desktop.platform.AppFont
import com.music.openchord.desktop.platform.DesktopBorderEffect
import com.music.openchord.desktop.platform.DesktopLyricsPreset
import com.music.openchord.desktop.platform.DesktopSettingsStore
import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DESKTOP_ACCENT_SWATCHES = listOf(
    "Walkman Orange" to 0xFFE8532B.toInt(),
    "Teal Phosphor" to 0xFF228C8F.toInt(),
    "Electric Cyan" to 0xFF00B8D4.toInt(),
    "Signal Red" to 0xFFD63939.toInt(),
    "Cobalt Blue" to 0xFF3A7BD5.toInt(),
    "Honey Gold" to 0xFFE5A93B.toInt(),
    "Ultraviolet" to 0xFF8E63F5.toInt(),
    "Phosphor Green" to 0xFF39C66D.toInt(),
)

/**
 * Responsive modal dialog wrapping [DesktopAppearanceStudioContent].
 */
@Composable
fun DesktopAppearanceDialog(
    settings: DesktopSettingsStore,
    onDismiss: () -> Unit,
) {
    val deckLayout by settings.deckLayout.collectAsStateWithLifecycle()
    val deckColorMode by settings.deckColorMode.collectAsStateWithLifecycle()
    val playerTheme by settings.playerTheme.collectAsStateWithLifecycle()
    var statusMessage by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 820.dp)
                .heightIn(max = 760.dp)
                .padding(16.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp)),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mochy Customise Studio",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${deckLayout.displayName} · ${playerThemeLabel(playerTheme)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = settings::resetAppearanceToClassic,
                        enabled = deckLayout != PlayerAppearanceLayout.CLASSIC || deckColorMode != DeckColorMode.ALBUM_ART,
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset")
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    DesktopAppearanceStudioContent(
                        settings = settings,
                        onShowMessage = { statusMessage = it },
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Button(onClick = onDismiss) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

/**
 * Full Mochy Customise Studio content, embeddable directly inside Settings or [DesktopAppearanceDialog].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopAppearanceStudioContent(
    settings: DesktopSettingsStore,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = true,
    syncEnergy: Float = 0.65f,
    onShowMessage: ((String) -> Unit)? = null,
) {
    val deckLayout by settings.deckLayout.collectAsStateWithLifecycle()
    val deckThemeId by settings.deckThemeId.collectAsStateWithLifecycle()
    val deckColorMode by settings.deckColorMode.collectAsStateWithLifecycle()
    val deckCustomAccent by settings.deckCustomAccent.collectAsStateWithLifecycle()
    val customSkins by settings.deckCustomSkins.collectAsStateWithLifecycle()
    val playerTheme by settings.playerTheme.collectAsStateWithLifecycle()

    val homeStyle by settings.homeStyle.collectAsStateWithLifecycle()
    val playlistStyle by settings.playlistStyle.collectAsStateWithLifecycle()
    val playerSliderStyle by settings.playerSliderStyle.collectAsStateWithLifecycle()
    val coverCornerRadiusDp by settings.coverCornerRadiusDp.collectAsStateWithLifecycle()
    val blurStrengthDp by settings.blurStrengthDp.collectAsStateWithLifecycle()
    val blurQuality by settings.blurQuality.collectAsStateWithLifecycle()
    val elementBlur by settings.elementBlur.collectAsStateWithLifecycle()
    val animationSpeed by settings.animationSpeed.collectAsStateWithLifecycle()
    val liquidGlass by settings.liquidGlass.collectAsStateWithLifecycle()
    val glassPerformance by settings.glassPerformance.collectAsStateWithLifecycle()
    val progressiveBlur by settings.progressiveBlur.collectAsStateWithLifecycle()
    val fullBleedArtwork by settings.fullBleedArtwork.collectAsStateWithLifecycle()
    val portraitCoverArt by settings.portraitCoverArt.collectAsStateWithLifecycle()
    val fullBleedDetailArtwork by settings.fullBleedDetailArtwork.collectAsStateWithLifecycle()

    val appFont by settings.appFont.collectAsStateWithLifecycle()
    val customFontName by settings.customFontName.collectAsStateWithLifecycle()

    val desktopLyricsPreset by settings.desktopLyricsPreset.collectAsStateWithLifecycle()
    val lyricsMotionStyle by settings.lyricsMotionStyle.collectAsStateWithLifecycle()
    val lyricsGlow by settings.lyricsGlow.collectAsStateWithLifecycle()
    val lyricsTinted by settings.lyricsTinted.collectAsStateWithLifecycle()
    val lyricsBlur by settings.lyricsBlur.collectAsStateWithLifecycle()
    val lyricsTextScale by settings.lyricsTextScale.collectAsStateWithLifecycle()
    val lyricsLineSpacingScale by settings.lyricsLineSpacingScale.collectAsStateWithLifecycle()

    val posterVisualizer by settings.posterVisualizer.collectAsStateWithLifecycle()
    val ipodTheme by settings.ipodTheme.collectAsStateWithLifecycle()
    val ipodWheelColor by settings.ipodWheelColor.collectAsStateWithLifecycle()
    val ipodTallScreen by settings.ipodTallScreen.collectAsStateWithLifecycle()
    val bedsideClockFace by settings.bedsideClockFace.collectAsStateWithLifecycle()
    val bedsideNightTint by settings.bedsideNightTint.collectAsStateWithLifecycle()
    val bedsideKeepAwake by settings.bedsideKeepAwake.collectAsStateWithLifecycle()

    val minimalPlayerMode by settings.minimalPlayerMode.collectAsStateWithLifecycle()
    val hideNavBarInPlayer by settings.hideNavBarInPlayer.collectAsStateWithLifecycle()
    val hidePlayerHandle by settings.hidePlayerHandle.collectAsStateWithLifecycle()
    val swipeDownAnywhereToClose by settings.swipeDownAnywhereToClose.collectAsStateWithLifecycle()

    val borderEffect by settings.borderEffect.collectAsStateWithLifecycle()
    val borderThicknessDp by settings.borderEffectThicknessDp.collectAsStateWithLifecycle()
    val borderIntensity by settings.borderEffectIntensity.collectAsStateWithLifecycle()
    val borderSyncSensitivity by settings.borderSyncSensitivity.collectAsStateWithLifecycle()
    val borderCustomColorArgb by settings.borderCustomColorArgb.collectAsStateWithLifecycle()

    val catalog = rememberOpenDeckThemeCatalog()
    val allSkins = remember(catalog.themes, customSkins) {
        (customSkins + catalog.themes).distinctBy { it.id }
    }
    val activeSkin = remember(allSkins, deckThemeId) {
        allSkins.firstOrNull { it.id == deckThemeId } ?: DeckSkin.FallbackCream
    }

    var selectedFamily by remember(deckLayout) { mutableStateOf(deckLayout.family) }
    val uiScope = rememberCoroutineScope()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // 1. Live Interactive Mini Preview
        MochyStudioLivePreview(
            layout = deckLayout,
            skin = activeSkin,
            colorMode = deckColorMode,
            customAccentArgb = deckCustomAccent,
            coverCornerRadiusDp = coverCornerRadiusDp,
            appFont = appFont,
            lyricsPreset = desktopLyricsPreset,
            lyricsMotionStyle = lyricsMotionStyle,
            lyricsTextScale = lyricsTextScale,
            minimalMode = minimalPlayerMode,
            borderEffect = borderEffect,
            borderThicknessDp = borderThicknessDp,
            borderIntensity = borderIntensity,
            borderSyncSensitivity = borderSyncSensitivity,
            borderCustomColorArgb = borderCustomColorArgb,
            isPlaying = isPlaying,
            syncEnergy = syncEnergy,
        )

        // 2. Player Style Family + Layouts
        StudioSectionBlock(title = "Player Style Family") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                PlayerStyleFamily.entries.forEach { family ->
                    FilterChip(
                        selected = selectedFamily == family,
                        onClick = { selectedFamily = family },
                        label = { Text(family.label) },
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            when (selectedFamily) {
                PlayerStyleFamily.CLASSIC -> {
                    StudioChoiceCard(
                        title = PlayerAppearanceLayout.CLASSIC.displayName,
                        subtitle = PlayerAppearanceLayout.CLASSIC.subtitle,
                        selected = deckLayout == PlayerAppearanceLayout.CLASSIC,
                        onClick = { settings.setDeckLayout(PlayerAppearanceLayout.CLASSIC) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                PlayerStyleFamily.MODERN -> {
                    StudioResponsiveGrid(
                        items = PlayerAppearanceLayout.modernEntries,
                        itemContent = { layout, itemMod ->
                            StudioChoiceCard(
                                title = layout.displayName,
                                subtitle = layout.subtitle,
                                selected = deckLayout == layout,
                                onClick = { settings.setDeckLayout(layout) },
                                modifier = itemMod,
                            )
                        },
                    )
                }

                PlayerStyleFamily.HARDWARE_DECK -> {
                    StudioResponsiveGrid(
                        items = PlayerAppearanceLayout.deckEntries,
                        itemContent = { layout, itemMod ->
                            StudioChoiceCard(
                                title = layout.displayName,
                                subtitle = layout.subtitle,
                                selected = deckLayout == layout,
                                onClick = { settings.setDeckLayout(layout) },
                                modifier = itemMod,
                            )
                        },
                    )
                }
            }
        }

        // Contextual Modern Player Controls (Poster, iPod Classic, Bedside)
        if (deckLayout == PlayerAppearanceLayout.POSTER) {
            StudioSectionBlock(title = "Poster Style Options") {
                StudioSwitchRow(
                    title = "Radial Rim Visualizer",
                    subtitle = "Animated circular frequency bars around artwork",
                    checked = posterVisualizer,
                    onCheckedChange = settings::setPosterVisualizer,
                )
            }
        }

        if (deckLayout == PlayerAppearanceLayout.IPOD_CLASSIC) {
            StudioSectionBlock(title = "iPod Classic Options") {
                Text("Shell Finish", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IpodTheme.entries.forEach { theme ->
                        FilterChip(
                            selected = ipodTheme == theme,
                            onClick = { settings.setIpodTheme(theme) },
                            label = { Text(theme.displayName) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Click Wheel Colorway", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IpodWheelColor.entries.forEach { wheel ->
                        FilterChip(
                            selected = ipodWheelColor == wheel,
                            onClick = { settings.setIpodWheelColor(wheel) },
                            label = { Text(wheel.displayName) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                StudioSwitchRow(
                    title = "Tall Screen Layout",
                    subtitle = "Expand LCD viewport height above the click wheel",
                    checked = ipodTallScreen,
                    onCheckedChange = settings::setIpodTallScreen,
                )
            }
        }

        if (deckLayout == PlayerAppearanceLayout.BEDSIDE_CLOCK || deckLayout == PlayerAppearanceLayout.BEDSIDE_TILES) {
            StudioSectionBlock(title = "Bedside Nightstand Options") {
                Text("Clock Face", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BedsideClockFace.entries.forEach { face ->
                        FilterChip(
                            selected = bedsideClockFace == face,
                            onClick = { settings.setBedsideClockFace(face) },
                            label = { Text(face.displayName) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Night Tint", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BedsideNightTint.entries.forEach { tint ->
                        FilterChip(
                            selected = bedsideNightTint == tint,
                            onClick = { settings.setBedsideNightTint(tint) },
                            label = { Text(tint.displayName) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                StudioSwitchRow(
                    title = "Keep Screen Awake",
                    subtitle = "Prevent display dimming while Bedside mode is active",
                    checked = bedsideKeepAwake,
                    onCheckedChange = settings::setBedsideKeepAwake,
                )
            }
        }

        // 3. OpenDeck Hardware Skins & .deckskin.json Import
        StudioSectionBlock(title = "OpenDeck Hardware Skins (${allSkins.size})") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        uiScope.launch {
                            val picked = withContext(Dispatchers.IO) {
                                DesktopFilePicker.pickOpenFile(
                                    title = "Import OpenDeck Skin (.deckskin.json)",
                                    extensions = listOf("json"),
                                )
                            }
                            if (picked != null) {
                                val text = withContext(Dispatchers.IO) {
                                    runCatching { Files.readString(picked) }.getOrNull()
                                }
                                if (text == null) {
                                    onShowMessage?.invoke("Failed to read skin file")
                                } else {
                                    when (val res = settings.importDeckSkinJson(text)) {
                                        is DeckSkinParseResult.Success -> {
                                            settings.setDeckThemeId(res.skin.id)
                                            onShowMessage?.invoke("Imported deck skin: ${res.skin.name}")
                                        }
                                        is DeckSkinParseResult.Error -> {
                                            onShowMessage?.invoke("Invalid deck skin: ${res.reason}")
                                        }
                                    }
                                }
                            }
                        }
                    },
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import .deckskin.json")
                }
            }

            Spacer(Modifier.height(8.dp))

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                allSkins.forEach { skin ->
                    DeckSkinChip(
                        skin = skin,
                        selected = deckThemeId == skin.id,
                        onClick = {
                            settings.setDeckThemeId(skin.id)
                            if (deckLayout == PlayerAppearanceLayout.CLASSIC) {
                                settings.setDeckLayout(
                                    PlayerAppearanceLayout.fromDeckLayoutId(skin.defaultLayout),
                                )
                            }
                        },
                        onDeleteCustom = if (skin.isCustom) {
                            { settings.removeCustomDeckSkin(skin.id) }
                        } else {
                            null
                        },
                    )
                }
            }
        }

        // 4. Color Mode & Custom Accent
        StudioSectionBlock(title = "Backdrop & Accent Color") {
            StudioResponsiveGrid(
                items = PlayerTheme.entries,
                columnsWide = 3,
                itemContent = { theme, itemMod ->
                    StudioChoiceCard(
                        title = playerThemeLabel(theme),
                        subtitle = playerThemeSubtitle(theme),
                        selected = playerTheme == theme,
                        onClick = { settings.setPlayerTheme(theme) },
                        modifier = itemMod,
                    )
                },
            )
            Spacer(Modifier.height(10.dp))
            StudioResponsiveGrid(
                items = DeckColorMode.entries,
                columnsWide = 3,
                itemContent = { mode, itemMod ->
                    StudioChoiceCard(
                        title = deckColorModeLabel(mode),
                        subtitle = deckColorModeSubtitle(mode),
                        selected = deckColorMode == mode,
                        onClick = { settings.setDeckColorMode(mode) },
                        modifier = itemMod,
                    )
                },
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DESKTOP_ACCENT_SWATCHES.forEach { (name, argb) ->
                    val isSwatchSelected = deckColorMode == DeckColorMode.CUSTOM && deckCustomAccent == argb
                    AccentSwatchPill(
                        name = name,
                        argb = argb,
                        selected = isSwatchSelected,
                        onClick = {
                            settings.setDeckCustomAccent(argb)
                            settings.setDeckColorMode(DeckColorMode.CUSTOM)
                        },
                    )
                }
            }
        }

        // 5. Home & Playlist Styles
        StudioSectionBlock(title = "Home & Playlist Styles") {
            Text("Home Feed Style", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            StudioResponsiveGrid(
                items = HomeStyle.entries,
                columnsWide = 3,
                itemContent = { style, itemMod ->
                    StudioChoiceCard(
                        title = style.displayName,
                        subtitle = style.subtitle,
                        selected = homeStyle == style,
                        onClick = { settings.setHomeStyle(style) },
                        modifier = itemMod,
                    )
                },
            )
            Spacer(Modifier.height(12.dp))
            Text("Album & Playlist Header", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            StudioResponsiveGrid(
                items = PlaylistStyle.entries,
                columnsWide = 3,
                itemContent = { style, itemMod ->
                    StudioChoiceCard(
                        title = style.displayName,
                        subtitle = style.subtitle,
                        selected = playlistStyle == style,
                        onClick = { settings.setPlaylistStyle(style) },
                        modifier = itemMod,
                    )
                },
            )
            Spacer(Modifier.height(12.dp))
            Text("Player Slider Style", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            StudioResponsiveGrid(
                items = PlayerSliderStyle.entries,
                columnsWide = 4,
                itemContent = { style, itemMod ->
                    PlayerSliderStyleCard(
                        style = style,
                        selected = playerSliderStyle == style,
                        onClick = { settings.setPlayerSliderStyle(style) },
                        modifier = itemMod,
                    )
                },
            )
        }

        // 6. Surfaces, Corners, Blur & Motion
        StudioSectionBlock(title = "Surfaces, Blur & Motion") {
            StudioSliderRow(
                label = "Cover Corner Radius",
                valueText = "${coverCornerRadiusDp.toInt()} dp",
                value = coverCornerRadiusDp,
                valueRange = CustomizationDefaults.MIN_COVER_CORNER_RADIUS_DP..CustomizationDefaults.MAX_COVER_CORNER_RADIUS_DP,
                onValueChange = settings::setCoverCornerRadiusDp,
            )
            StudioSliderRow(
                label = "Blur Strength",
                valueText = "${blurStrengthDp.toInt()} dp",
                value = blurStrengthDp,
                valueRange = CustomizationDefaults.MIN_BLUR_STRENGTH_DP..CustomizationDefaults.MAX_BLUR_STRENGTH_DP,
                onValueChange = settings::setBlurStrengthDp,
            )
            StudioSliderRow(
                label = "Animation Speed",
                valueText = "${"%.2f".format(Locale.ROOT, animationSpeed)}x",
                value = animationSpeed,
                valueRange = CustomizationDefaults.MIN_ANIMATION_SPEED..CustomizationDefaults.MAX_ANIMATION_SPEED,
                onValueChange = settings::setAnimationSpeed,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Blur Quality", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                BlurQuality.entries.forEach { quality ->
                    FilterChip(
                        selected = blurQuality == quality,
                        onClick = { settings.setBlurQuality(quality) },
                        label = { Text(quality.displayName) },
                    )
                }
            }

            StudioSwitchRow(
                title = "Element Blur",
                subtitle = "Live blur behind floating sheets, bars, and unfocused lyrics",
                checked = elementBlur,
                onCheckedChange = settings::setElementBlur,
            )
            StudioSwitchRow(
                title = "Liquid Glass",
                subtitle = "Translucent glass rim and refraction styling on supported surfaces",
                checked = liquidGlass,
                onCheckedChange = settings::setLiquidGlass,
            )
            if (liquidGlass) {
                StudioSwitchRow(
                    title = "Glass Performance Mode",
                    subtitle = "Use lighter frosted glass instead of full refraction",
                    checked = glassPerformance,
                    onCheckedChange = settings::setGlassPerformance,
                )
                StudioSwitchRow(
                    title = "Progressive Blur",
                    subtitle = "Graduated top-bar blur over scrolling content",
                    checked = progressiveBlur,
                    onCheckedChange = settings::setProgressiveBlur,
                )
            }
            StudioSwitchRow(
                title = "Full-Bleed Player Artwork",
                subtitle = "Expand cover art edge-to-edge in Now Playing",
                checked = fullBleedArtwork,
                onCheckedChange = settings::setFullBleedArtwork,
            )
            if (fullBleedArtwork) {
                StudioSwitchRow(
                    title = "4:3 Cover Art",
                    subtitle = "Frame full-bleed cover art in a taller 4:3 portrait ratio",
                    checked = portraitCoverArt,
                    onCheckedChange = settings::setPortraitCoverArt,
                )
            }
            StudioSwitchRow(
                title = "Full-Bleed Detail Header",
                subtitle = "Dissolve album and playlist covers into the page backdrop",
                checked = fullBleedDetailArtwork,
                onCheckedChange = settings::setFullBleedDetailArtwork,
            )
        }

        // 7. Typography / AppFont
        StudioSectionBlock(title = "Typography") {
            StudioResponsiveGrid(
                items = AppFont.entries,
                itemContent = { font, itemMod ->
                    val subtitle = if (font == AppFont.CUSTOM && customFontName.isNotBlank()) {
                        "Active: $customFontName"
                    } else {
                        font.subtitle
                    }
                    StudioChoiceCard(
                        title = font.label,
                        subtitle = subtitle,
                        selected = appFont == font,
                        onClick = { settings.setAppFont(font) },
                        modifier = itemMod,
                    )
                },
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        uiScope.launch {
                            val picked = withContext(Dispatchers.IO) {
                                DesktopFilePicker.pickOpenFile(
                                    title = "Choose Font (.ttf / .otf)",
                                    extensions = listOf("ttf", "otf"),
                                )
                            }
                            if (picked != null) {
                                val fileName = picked.fileName.toString()
                                settings.setCustomFont(picked.toAbsolutePath().toString(), fileName)
                                onShowMessage?.invoke("Selected custom font: $fileName")
                            }
                        }
                    },
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import .ttf / .otf Font…")
                }
                if (customFontName.isNotBlank()) {
                    OutlinedButton(onClick = { settings.setCustomFont("", "") }) {
                        Text("Clear Custom Font")
                    }
                }
            }
        }

        // 8. Lyrics Animation Presets & Fine Controls
        StudioSectionBlock(title = "Lyrics Animation Studio") {
            StudioResponsiveGrid(
                items = DesktopLyricsPreset.entries,
                itemContent = { preset, itemMod ->
                    StudioChoiceCard(
                        title = preset.displayName,
                        subtitle = preset.subtitle,
                        selected = desktopLyricsPreset == preset,
                        onClick = { settings.setDesktopLyricsPreset(preset) },
                        modifier = itemMod,
                    )
                },
            )
            Spacer(Modifier.height(10.dp))
            Text("Motion Engine Override", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            StudioResponsiveGrid(
                items = LyricsMotionStyle.entries,
                itemContent = { style, itemMod ->
                    StudioChoiceCard(
                        title = style.displayName,
                        subtitle = style.subtitle,
                        selected = lyricsMotionStyle == style,
                        onClick = { settings.setLyricsMotionStyle(style) },
                        modifier = itemMod,
                    )
                },
            )
            Spacer(Modifier.height(10.dp))
            StudioSwitchRow(
                title = "Optical Glow",
                subtitle = "Soft bloom around active karaoke words",
                checked = lyricsGlow,
                onCheckedChange = settings::setLyricsGlow,
            )
            StudioSwitchRow(
                title = "Tinted Lyrics",
                subtitle = "Tint active lyrics with album palette colors",
                checked = lyricsTinted,
                onCheckedChange = settings::setLyricsTinted,
            )
            StudioSwitchRow(
                title = "Inactive Line Blur",
                subtitle = "Softly blur unfocused lyric lines",
                checked = lyricsBlur,
                onCheckedChange = settings::setLyricsBlur,
            )
            StudioSliderRow(
                label = "Lyrics Text Scale",
                valueText = "${(lyricsTextScale * 100).toInt()}%",
                value = lyricsTextScale,
                valueRange = CustomizationDefaults.MIN_LYRICS_TEXT_SCALE..CustomizationDefaults.MAX_LYRICS_TEXT_SCALE,
                onValueChange = settings::setLyricsTextScale,
            )
            StudioSliderRow(
                label = "Line Spacing Scale",
                valueText = "${(lyricsLineSpacingScale * 100).toInt()}%",
                value = lyricsLineSpacingScale,
                valueRange = CustomizationDefaults.MIN_LYRICS_LINE_SPACING_SCALE..CustomizationDefaults.MAX_LYRICS_LINE_SPACING_SCALE,
                onValueChange = settings::setLyricsLineSpacingScale,
            )
        }

        // 9. Minimal / Zen Mode & Border Lights
        StudioSectionBlock(title = "Minimal Mode & Border Lights") {
            StudioSwitchRow(
                title = "Minimal / Zen Mode",
                subtitle = "Hide distracting chrome in Now Playing for focused listening",
                checked = minimalPlayerMode,
                onCheckedChange = settings::setMinimalPlayerMode,
            )
            StudioSwitchRow(
                title = "Hide Navigation Hints in Player",
                subtitle = "Keep bottom bar hints hidden inside expanded player",
                checked = hideNavBarInPlayer,
                onCheckedChange = settings::setHideNavBarInPlayer,
            )
            StudioSwitchRow(
                title = "Hide Player Handle",
                subtitle = "Hide the top drag pill inside Now Playing (swipe down still closes)",
                checked = hidePlayerHandle,
                onCheckedChange = settings::setHidePlayerHandle,
            )
            StudioSwitchRow(
                title = "Swipe Down Anywhere to Close",
                subtitle = "Allow dragging anywhere in Now Playing to collapse",
                checked = swipeDownAnywhereToClose,
                onCheckedChange = settings::setSwipeDownAnywhereToClose,
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
            Spacer(Modifier.height(4.dp))

            Text("Window Border Light Effect", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(6.dp))
            StudioResponsiveGrid(
                items = DesktopBorderEffect.entries,
                itemContent = { effect, itemMod ->
                    StudioChoiceCard(
                        title = effect.displayName,
                        subtitle = effect.subtitle,
                        selected = borderEffect == effect,
                        onClick = { settings.setBorderEffect(effect) },
                        modifier = itemMod,
                    )
                },
            )

            if (borderEffect != DesktopBorderEffect.NONE) {
                Spacer(Modifier.height(10.dp))
                StudioSliderRow(
                    label = "Border Thickness",
                    valueText = "${borderThicknessDp.toInt()} dp",
                    value = borderThicknessDp,
                    valueRange = DesktopSettingsStore.MIN_BORDER_THICKNESS_DP..DesktopSettingsStore.MAX_BORDER_THICKNESS_DP,
                    onValueChange = settings::setBorderEffectThicknessDp,
                )
                StudioSliderRow(
                    label = "Glow Intensity",
                    valueText = "${(borderIntensity * 100).toInt()}%",
                    value = borderIntensity,
                    valueRange = 0f..1f,
                    onValueChange = settings::setBorderEffectIntensity,
                )
                if (borderEffect == DesktopBorderEffect.MUSIC_SYNC) {
                    StudioSliderRow(
                        label = "Music-Sync Sensitivity",
                        valueText = "${"%.2f".format(Locale.ROOT, borderSyncSensitivity)}x",
                        value = borderSyncSensitivity,
                        valueRange = DesktopSettingsStore.MIN_BORDER_SYNC_SENSITIVITY..DesktopSettingsStore.MAX_BORDER_SYNC_SENSITIVITY,
                        onValueChange = settings::setBorderSyncSensitivity,
                    )
                }
                Text("Border Color", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = borderCustomColorArgb == null,
                        onClick = { settings.setBorderCustomColorArgb(null) },
                        label = { Text("Theme Accent") },
                    )
                    DESKTOP_ACCENT_SWATCHES.forEach { (name, argb) ->
                        AccentSwatchPill(
                            name = name,
                            argb = argb,
                            selected = borderCustomColorArgb == argb,
                            onClick = { settings.setBorderCustomColorArgb(argb) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MochyStudioLivePreview(
    layout: PlayerAppearanceLayout,
    skin: DeckSkin,
    colorMode: DeckColorMode,
    customAccentArgb: Int?,
    coverCornerRadiusDp: Float,
    appFont: AppFont,
    lyricsPreset: DesktopLyricsPreset,
    lyricsMotionStyle: LyricsMotionStyle,
    lyricsTextScale: Float,
    minimalMode: Boolean,
    borderEffect: DesktopBorderEffect,
    borderThicknessDp: Float,
    borderIntensity: Float,
    borderSyncSensitivity: Float,
    borderCustomColorArgb: Int?,
    isPlaying: Boolean,
    syncEnergy: Float,
) {
    val accentColor = when {
        colorMode == DeckColorMode.CUSTOM && customAccentArgb != null -> Color(customAccentArgb)
        layout.isDeckLayout -> Color(skin.colors.accent)
        else -> MaterialTheme.colorScheme.secondary
    }
    val previewBg = if (layout.isDeckLayout) Color(skin.colors.pageBg) else MaterialTheme.colorScheme.surfaceVariant
    val previewFg = if (layout.isDeckLayout) Color(skin.statusPrimaryInk) else MaterialTheme.colorScheme.onSurface
    val previewSub = if (layout.isDeckLayout) Color(skin.statusMutedInk) else MaterialTheme.colorScheme.onSurfaceVariant
    val previewFont = when (appFont) {
        AppFont.SPACE_MONO -> FontFamily.Monospace
        AppFont.BELLOTA -> FontFamily.Cursive
        else -> FontFamily.SansSerif
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(previewBg, previewBg.copy(alpha = 0.85f)),
                ),
            )
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(coverCornerRadiusDp.coerceIn(0f, 32f).dp))
                    .background(
                        Brush.linearGradient(
                            listOf(accentColor, accentColor.copy(alpha = 0.45f)),
                        ),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp),
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "${layout.displayName} · ${if (minimalMode) "Zen" else "Full"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = accentColor,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = previewFont,
                    )
                }
                Text(
                    text = "Midnight Echoes (Live Preview)",
                    style = MaterialTheme.typography.titleSmall,
                    color = previewFg,
                    fontWeight = FontWeight.Bold,
                    fontFamily = previewFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "♪ Singing along in ${lyricsPreset.displayName} (${lyricsMotionStyle.displayName})",
                    fontSize = (12f * lyricsTextScale.coerceIn(0.75f, 1.35f)).sp,
                    color = previewSub,
                    fontFamily = previewFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(24.dp),
            )
        }

        DesktopBorderLightOverlay(
            effect = borderEffect,
            intensity = borderIntensity,
            thicknessDp = borderThicknessDp,
            syncEnergy = (syncEnergy * borderSyncSensitivity).coerceIn(0f, 1f),
            customColorArgb = borderCustomColorArgb,
            isPlaying = isPlaying,
            cornerRadiusDp = 16f,
            modifier = Modifier.matchParentSize(),
        )
    }
}

@Composable
private fun StudioSectionBlock(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun <T> StudioResponsiveGrid(
    items: List<T>,
    columnsWide: Int = 2,
    itemContent: @Composable (T, Modifier) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cols = if (maxWidth < 480.dp) 1 else columnsWide.coerceAtLeast(1)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items.chunked(cols).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEach { item ->
                        itemContent(item, Modifier.weight(1f))
                    }
                    repeat(cols - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioChoiceCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun StudioSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StudioSliderRow(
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
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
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

@Composable
private fun AccentSwatchPill(
    name: String,
    argb: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            )
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) Color(argb) else MaterialTheme.colorScheme.outline,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(Color(argb)),
        )
        Text(
            text = name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun DeckSkinChip(
    skin: DeckSkin,
    selected: Boolean,
    onClick: () -> Unit,
    onDeleteCustom: (() -> Unit)? = null,
) {
    val bg = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    val borderColor = if (selected) Color(skin.colors.accent) else MaterialTheme.colorScheme.outline
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(width = if (selected) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(Color(skin.colors.panelBg))
                .border(2.dp, Color(skin.colors.accent), CircleShape),
        )
        Text(
            text = skin.name,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onDeleteCustom != null) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = "Remove custom skin",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(14.dp)
                    .clickable(onClick = onDeleteCustom),
            )
        }
    }
}

private fun playerThemeLabel(theme: PlayerTheme): String = when (theme) {
    PlayerTheme.DEFAULT -> "Dynamic Mesh"
    PlayerTheme.LEGACY -> "Legacy Blobs"
    PlayerTheme.SIMPLE -> "Blurred Cover"
    PlayerTheme.GLASSY -> "Simple Glassy"
}

private fun playerThemeSubtitle(theme: PlayerTheme): String = when (theme) {
    PlayerTheme.DEFAULT -> "Artwork mesh backdrop"
    PlayerTheme.LEGACY -> "Drifting color blobs"
    PlayerTheme.SIMPLE -> "Full-screen cover blur"
    PlayerTheme.GLASSY -> "Blurred cover + frosted glass deck"
}

private fun deckColorModeLabel(mode: DeckColorMode): String = when (mode) {
    DeckColorMode.ALBUM_ART -> "Album Art"
    DeckColorMode.THEME -> "Theme"
    DeckColorMode.CUSTOM -> "Custom"
}

private fun deckColorModeSubtitle(mode: DeckColorMode): String = when (mode) {
    DeckColorMode.ALBUM_ART -> "Dynamic palette"
    DeckColorMode.THEME -> "Skin colorway"
    DeckColorMode.CUSTOM -> "User accent"
}

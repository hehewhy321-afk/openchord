// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.appearance.BedsideClockFace
import com.music.bitchord.data.appearance.BedsideNightTint
import com.music.bitchord.data.appearance.DeckColorContrast
import com.music.bitchord.data.appearance.DeckColorMode
import com.music.bitchord.data.appearance.DeckFamilyId
import com.music.bitchord.data.appearance.DeckLayoutId
import com.music.bitchord.data.appearance.DeckSkin
import com.music.bitchord.data.appearance.DeckSkinParseResult
import com.music.bitchord.data.appearance.IpodTheme
import com.music.bitchord.data.appearance.IpodWheelColor
import com.music.bitchord.data.appearance.PlayerAppearanceLayout
import com.music.bitchord.data.appearance.PlayerAppearanceState
import com.music.bitchord.data.appearance.resolveActiveDeckSkin
import com.music.bitchord.ui.player.PlayerPlatform
import com.music.bitchord.ui.player.PlayerSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Global request flag letting Now Playing's `···` menu open the Appearance drawer cleanly. */
@Stable
object AppearancePickerRequest {
    var open by mutableStateOf(false)
}

internal enum class AppearancePickerTab(val label: String) {
    LAYOUT("Layout"),
    THEME("Theme"),
    COLOR("Color"),
}

private enum class ThemeFamilyFilter(
    val label: String,
    val matches: (DeckSkin) -> Boolean,
) {
    ALL("All", { true }),
    WALKMAN("Walkman", { it.family == DeckFamilyId.WALKMAN }),
    SOUNDMAN("SoundMan", { it.family == DeckFamilyId.SOUNDMAN }),
    COMPACT("Compact / Reel", { it.family == DeckFamilyId.COMPACT || it.family == DeckFamilyId.DISCGO }),
    VINYL("Vinyl / HiFi", { it.family == DeckFamilyId.VINYL }),
    FLOPPY("Floppy", { it.family == DeckFamilyId.FLOPPY }),
    MIXTAPE("Mixtape / Shell", { it.family == DeckFamilyId.MIXTAPE }),
}

private data class AccentSwatch(
    val name: String,
    val argb: Int,
)

private val HARDWARE_ACCENT_SWATCHES = listOf(
    AccentSwatch("Walkman Orange", 0xFFE8532B.toInt()),
    AccentSwatch("Teal Phosphor", 0xFF228C8F.toInt()),
    AccentSwatch("Electric Cyan", 0xFF00B8D4.toInt()),
    AccentSwatch("Acid Mint", 0xFF2EC4B6.toInt()),
    AccentSwatch("Signal Red", 0xFFD63939.toInt()),
    AccentSwatch("Neon Pink", 0xFFE94B8B.toInt()),
    AccentSwatch("Cobalt Blue", 0xFF3A7BD5.toInt()),
    AccentSwatch("Honey Gold", 0xFFE5A93B.toInt()),
    AccentSwatch("Amber CRT", 0xFFFF9F1C.toInt()),
    AccentSwatch("Ultraviolet", 0xFF8E63F5.toInt()),
    AccentSwatch("Phosphor Green", 0xFF39C66D.toInt()),
    AccentSwatch("Warm Coral", 0xFFF26A4B.toInt()),
    AccentSwatch("Chalk White", 0xFFF2EFE9.toInt()),
    AccentSwatch("Graphite Silver", 0xFF8C929C.toInt()),
)

private val DECK_LAYOUT_ORDER = listOf(
    DeckLayoutId.CLASSIC,
    DeckLayoutId.SOUND_MAN_III,
    DeckLayoutId.COMPACT_DECK,
    DeckLayoutId.VINYL_DECK,
    DeckLayoutId.FLOPPY_DECK,
    DeckLayoutId.REEL_DECK,
    DeckLayoutId.BOOM_BOX,
    DeckLayoutId.HIFI_RACK,
    DeckLayoutId.DECK_SHELL,
)

/**
 * Shared Appearance customization UI rendered inside Now Playing's [PlayerDrawer]
 * and mirrored inside Settings.
 */
@Composable
fun AppearancePickerSheetBody(
    isOnDarkSheet: Boolean,
    liveAlbumAccentArgb: Int?,
    onResetToClassic: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false,
) {
    val deckLayout by PlayerSettings.deckLayout.collectAsStateWithLifecycle()
    val deckThemeId by PlayerSettings.deckThemeId.collectAsStateWithLifecycle()
    val deckColorMode by PlayerSettings.deckColorMode.collectAsStateWithLifecycle()
    val deckCustomAccent by PlayerSettings.deckCustomAccent.collectAsStateWithLifecycle()
    val customSkins by PlayerSettings.deckCustomSkins.collectAsStateWithLifecycle()
    val catalog = rememberOpenDeckThemeCatalog()

    val resolvedSkin = remember(
        deckLayout,
        deckThemeId,
        deckColorMode,
        deckCustomAccent,
        liveAlbumAccentArgb,
        catalog,
        customSkins,
    ) {
        resolveActiveDeckSkin(
            appearance = PlayerAppearanceState(
                layout = if (deckLayout == PlayerAppearanceLayout.CLASSIC) {
                    PlayerAppearanceLayout.CLASSIC_WALKMAN
                } else {
                    deckLayout
                },
                themeId = deckThemeId,
                colorMode = deckColorMode,
                customAccentArgb = deckCustomAccent,
            ),
            catalogThemes = catalog.themes,
            customSkins = customSkins,
            albumArtAccentArgb = liveAlbumAccentArgb,
        )
    }

    var selectedTab by rememberSaveable { mutableStateOf(AppearancePickerTab.LAYOUT) }
    var importError by remember { mutableStateOf<String?>(null) }
    var showPasteDialog by remember { mutableStateOf(false) }

    val primaryText = if (isOnDarkSheet) Color.White else MaterialTheme.colorScheme.onSurface
    val mutedText = if (isOnDarkSheet) Color.White.copy(alpha = 0.68f) else MaterialTheme.colorScheme.onSurfaceVariant
    val cardBg = if (isOnDarkSheet) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f)
    val selectedCardBg = if (isOnDarkSheet) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    val cardBorder = if (isOnDarkSheet) Color.White.copy(alpha = 0.14f) else MaterialTheme.colorScheme.outlineVariant
    val accentColor = Color(resolvedSkin.colors.accent)
    val activeBorder = if (deckLayout == PlayerAppearanceLayout.CLASSIC) {
        if (isOnDarkSheet) Color.White else MaterialTheme.colorScheme.primary
    } else {
        accentColor
    }

    val handleImportJson: (String) -> Unit = { rawJson ->
        when (val result = PlayerSettings.importDeckSkinJson(rawJson)) {
            is DeckSkinParseResult.Success -> {
                importError = null
                PlayerSettings.setDeckThemeId(result.skin.id)
                if (deckLayout == PlayerAppearanceLayout.CLASSIC) {
                    PlayerSettings.setDeckLayout(PlayerAppearanceLayout.fromDeckLayoutId(result.skin.defaultLayout))
                }
                PlayerPlatform.host.showMessage("Imported skin: ${result.skin.name}")
            }
            is DeckSkinParseResult.Error -> {
                importError = result.reason
            }
        }
    }

    val filePicker = rememberDeckSkinFilePicker(
        onJsonLoaded = handleImportJson,
        onError = { err -> importError = err },
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (scrollable) 16.dp else 4.dp),
    ) {
        // Active status strip + always-available Reset to Classic button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                val activeTitle = when {
                    deckLayout == PlayerAppearanceLayout.CLASSIC -> "OpenChord Classic"
                    deckLayout.isModernStyle -> deckLayout.displayName
                    else -> "${deckLayout.displayName} \u00B7 ${resolvedSkin.name}"
                }
                Text(
                    text = activeTitle,
                    color = primaryText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = when (deckColorMode) {
                        DeckColorMode.ALBUM_ART -> "Color: Album art dynamic"
                        DeckColorMode.THEME -> "Color: Theme colorway"
                        DeckColorMode.CUSTOM -> "Color: Custom accent"
                    },
                    color = mutedText,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(cardBg)
                    .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
                    .clickable(
                        role = Role.Button,
                        enabled = deckLayout != PlayerAppearanceLayout.CLASSIC || deckColorMode != DeckColorMode.ALBUM_ART,
                        onClick = onResetToClassic,
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = "Reset to Classic",
                    tint = if (deckLayout == PlayerAppearanceLayout.CLASSIC && deckColorMode == DeckColorMode.ALBUM_ART) {
                        mutedText.copy(alpha = 0.45f)
                    } else {
                        primaryText
                    },
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Reset to Classic",
                    color = if (deckLayout == PlayerAppearanceLayout.CLASSIC && deckColorMode == DeckColorMode.ALBUM_ART) {
                        mutedText.copy(alpha = 0.45f)
                    } else {
                        primaryText
                    },
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }

        // Native pill tabs (Layout | Theme | Color)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(cardBg)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AppearancePickerTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                val tabFill = if (isSelected) {
                    if (isOnDarkSheet) Color.White.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surface
                } else {
                    Color.Transparent
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(tabFill)
                        .semantics {
                            selected = isSelected
                            contentDescription = "${tab.label} tab"
                        }
                        .clickable(role = Role.Tab) { selectedTab = tab },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab.label,
                        color = if (isSelected) primaryText else mutedText,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Tab content (PlayerDrawer provides outer scroll; Settings ModalBottomSheet sets scrollable = true)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (scrollable) {
                        Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())
                    } else {
                        Modifier
                    },
                )
                .padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (selectedTab) {
                AppearancePickerTab.LAYOUT -> LayoutTabContent(
                    activeLayout = deckLayout,
                    previewSkin = resolvedSkin,
                    primaryText = primaryText,
                    mutedText = mutedText,
                    cardBg = cardBg,
                    selectedCardBg = selectedCardBg,
                    cardBorder = cardBorder,
                    activeBorder = activeBorder,
                    onSelectClassic = { PlayerSettings.setDeckLayout(PlayerAppearanceLayout.CLASSIC) },
                    onSelectModern = { style -> PlayerSettings.setDeckLayout(style) },
                    onSelectDeck = { deckId ->
                        PlayerSettings.setDeckLayout(PlayerAppearanceLayout.fromDeckLayoutId(deckId))
                    },
                )

                AppearancePickerTab.THEME -> ThemeTabContent(
                    activeLayout = deckLayout,
                    selectedThemeId = deckThemeId,
                    builtInThemes = catalog.themes,
                    customSkins = customSkins,
                    importError = importError,
                    primaryText = primaryText,
                    mutedText = mutedText,
                    cardBg = cardBg,
                    selectedCardBg = selectedCardBg,
                    cardBorder = cardBorder,
                    onSelectTheme = { skin ->
                        PlayerSettings.setDeckThemeId(skin.id)
                    },
                    onSwitchToDeck = {
                        val fallbackLayout = catalog.findById(deckThemeId)?.defaultLayout ?: DeckLayoutId.CLASSIC
                        PlayerSettings.setDeckLayout(PlayerAppearanceLayout.fromDeckLayoutId(fallbackLayout))
                    },
                    onDeleteCustomSkin = { skinId ->
                        PlayerSettings.removeCustomDeckSkin(skinId)
                    },
                    onOpenFilePicker = filePicker,
                    onOpenPasteDialog = {
                        importError = null
                        showPasteDialog = true
                    },
                )

                AppearancePickerTab.COLOR -> ColorTabContent(
                    colorMode = deckColorMode,
                    customAccentArgb = deckCustomAccent,
                    liveAlbumAccentArgb = liveAlbumAccentArgb,
                    previewSkin = resolvedSkin,
                    primaryText = primaryText,
                    mutedText = mutedText,
                    cardBg = cardBg,
                    selectedCardBg = selectedCardBg,
                    cardBorder = cardBorder,
                    onSelectColorMode = { mode -> PlayerSettings.setDeckColorMode(mode) },
                    onSelectCustomAccent = { argb ->
                        PlayerSettings.setDeckCustomAccent(argb)
                        PlayerSettings.setDeckColorMode(DeckColorMode.CUSTOM)
                    },
                )
            }
        }
    }

    if (showPasteDialog) {
        PasteDeckSkinDialog(
            errorMessage = importError,
            onDismiss = { showPasteDialog = false },
            onImport = { text ->
                handleImportJson(text)
                if (importError == null) {
                    showPasteDialog = false
                }
            },
        )
    }
}

@Composable
private fun LayoutTabContent(
    activeLayout: PlayerAppearanceLayout,
    previewSkin: DeckSkin,
    primaryText: Color,
    mutedText: Color,
    cardBg: Color,
    selectedCardBg: Color,
    cardBorder: Color,
    activeBorder: Color,
    onSelectClassic: () -> Unit,
    onSelectModern: (PlayerAppearanceLayout) -> Unit,
    onSelectDeck: (DeckLayoutId) -> Unit,
) {
    // Live visual preview card showing active layout + colorway
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        LayoutSilhouettePreview(
            layout = activeLayout,
            skin = previewSkin,
            modifier = Modifier.size(width = 76.dp, height = 96.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "NOW PLAYING PREVIEW",
                color = mutedText,
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 0.8.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = activeLayout.displayName,
                color = primaryText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = when {
                    activeLayout == PlayerAppearanceLayout.CLASSIC ->
                        "Full-bleed dynamic album palette, frosted bars & classic swipe controls."
                    activeLayout.isModernStyle ->
                        "${activeLayout.subtitle} · Mochy-Music inspired style."
                    else ->
                        "${activeLayout.toDeckLayoutId()?.subtitle ?: ""} · Double-tap art for lyrics."
                },
                color = mutedText,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }

    // Default option: BitChord Classic
    val isClassicSelected = activeLayout == PlayerAppearanceLayout.CLASSIC
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (isClassicSelected) selectedCardBg else cardBg)
            .border(
                width = if (isClassicSelected) 1.8.dp else 1.dp,
                color = if (isClassicSelected) activeBorder else cardBorder,
                shape = RoundedCornerShape(16.dp),
            )
            .semantics {
                selected = isClassicSelected
                contentDescription = "OpenChord Classic, default layout"
            }
            .clickable(role = Role.Button, onClick = onSelectClassic)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LayoutSilhouettePreview(
            layout = PlayerAppearanceLayout.CLASSIC,
            skin = previewSkin,
            modifier = Modifier.size(width = 42.dp, height = 52.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "OpenChord Classic",
                    color = primaryText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "DEFAULT",
                    color = primaryText,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(primaryText.copy(alpha = 0.12f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Exact original player with artwork backdrop",
                color = mutedText,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isClassicSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = activeBorder,
            )
        }
    }

    // 2-column grid of all 7 Mochy-Music modern player styles
    Text(
        text = "Modern Player Styles",
        color = mutedText,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 4.dp),
    )
    val modernRows = remember { PlayerAppearanceLayout.modernEntries.chunked(2) }
    for (pair in modernRows) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (style in pair) {
                val isSelected = activeLayout == style
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 126.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) selectedCardBg else cardBg)
                        .border(
                            width = if (isSelected) 1.8.dp else 1.dp,
                            color = if (isSelected) activeBorder else cardBorder,
                            shape = RoundedCornerShape(16.dp),
                        )
                        .clickable(role = Role.Button) { onSelectModern(style) }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        LayoutSilhouettePreview(
                            layout = style,
                            skin = previewSkin,
                            modifier = Modifier.size(width = 44.dp, height = 54.dp),
                        )
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(activeBorder),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = Color.Black,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = style.displayName,
                        color = primaryText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = style.subtitle,
                        color = mutedText,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (pair.size == 1) {
                Spacer(Modifier.weight(1f))
            }
        }
    }

    // Per-style quick options for active Modern Player
    if (activeLayout.isModernStyle) {
        ModernPlayerQuickOptionsCard(
            activeLayout = activeLayout,
            primaryText = primaryText,
            mutedText = mutedText,
            cardBg = cardBg,
            selectedBg = selectedCardBg,
            cardBorder = cardBorder,
            activeBorder = activeBorder,
        )
    }

    // 2-column grid of all 9 OpenDeck hardware layouts
    Text(
        text = "Hardware Decks (OpenDeck)",
        color = mutedText,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(top = 4.dp),
    )

    val rows = remember { DECK_LAYOUT_ORDER.chunked(2) }
    for (pair in rows) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (deck in pair) {
                val isSelected = activeLayout.toDeckLayoutId() == deck
                val accent = Color(previewSkin.colors.accent)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 126.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isSelected) selectedCardBg else cardBg)
                        .border(
                            width = if (isSelected) 1.8.dp else 1.dp,
                            color = if (isSelected) accent else cardBorder,
                            shape = RoundedCornerShape(16.dp),
                        )
                        .semantics {
                            selected = isSelected
                            contentDescription = "${deck.displayName}: ${deck.subtitle}"
                        }
                        .clickable(role = Role.Button) { onSelectDeck(deck) }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        LayoutSilhouettePreview(
                            layout = PlayerAppearanceLayout.fromDeckLayoutId(deck),
                            skin = previewSkin,
                            modifier = Modifier.size(width = 44.dp, height = 54.dp),
                        )
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = Color(DeckColorContrast.contrastInkFor(previewSkin.colors.accent)),
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = deck.displayName,
                        color = primaryText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = deck.subtitle,
                        color = mutedText,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (pair.size == 1) {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ThemeTabContent(
    activeLayout: PlayerAppearanceLayout,
    selectedThemeId: String,
    builtInThemes: List<DeckSkin>,
    customSkins: List<DeckSkin>,
    importError: String?,
    primaryText: Color,
    mutedText: Color,
    cardBg: Color,
    selectedCardBg: Color,
    cardBorder: Color,
    onSelectTheme: (DeckSkin) -> Unit,
    onSwitchToDeck: () -> Unit,
    onDeleteCustomSkin: (String) -> Unit,
    onOpenFilePicker: (() -> Unit)?,
    onOpenPasteDialog: () -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf(ThemeFamilyFilter.ALL) }

    if (activeLayout == PlayerAppearanceLayout.CLASSIC) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(selectedCardBg)
                .border(1.dp, cardBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Using OpenChord Classic. Pick a hardware deck to see these themes.",
                color = primaryText,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onSwitchToDeck,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Use Deck")
            }
        }
    }

    // Import .deckskin.json v1 actions
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onOpenFilePicker != null) {
            OutlinedButton(
                onClick = onOpenFilePicker,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import .deckskin.json", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        OutlinedButton(
            onClick = onOpenPasteDialog,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp),
        ) {
            Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Paste Skin JSON", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }

    if (!importError.isNullOrBlank()) {
        Text(
            text = importError,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f))
                .padding(10.dp),
        )
    }

    // Family filter chips
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ThemeFamilyFilter.entries.forEach { item ->
            val selectedFilter = filter == item
            Box(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (selectedFilter) selectedCardBg else cardBg)
                    .border(
                        width = if (selectedFilter) 1.5.dp else 1.dp,
                        color = if (selectedFilter) primaryText.copy(alpha = 0.65f) else cardBorder,
                        shape = RoundedCornerShape(24.dp),
                    )
                    .semantics { selected = selectedFilter }
                    .clickable(role = Role.Button) { filter = item }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (item == ThemeFamilyFilter.ALL) "All (${builtInThemes.size})" else item.label,
                    color = if (selectedFilter) primaryText else mutedText,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }

    if (customSkins.isNotEmpty()) {
        Text(
            text = "Imported Skins (${customSkins.size})",
            color = mutedText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
        customSkins.forEach { skin ->
            ThemeSwatchCard(
                skin = skin,
                isSelected = skin.id == selectedThemeId,
                primaryText = primaryText,
                mutedText = mutedText,
                cardBg = cardBg,
                selectedCardBg = selectedCardBg,
                cardBorder = cardBorder,
                onSelect = { onSelectTheme(skin) },
                onDelete = { onDeleteCustomSkin(skin.id) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    val filtered = remember(builtInThemes, filter) {
        builtInThemes.filter(filter.matches)
    }
    Text(
        text = "Built-in Themes (${filtered.size})",
        color = mutedText,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
    )

    val rows = remember(filtered) { filtered.chunked(2) }
    for (pair in rows) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (skin in pair) {
                ThemeSwatchCard(
                    skin = skin,
                    isSelected = skin.id == selectedThemeId,
                    primaryText = primaryText,
                    mutedText = mutedText,
                    cardBg = cardBg,
                    selectedCardBg = selectedCardBg,
                    cardBorder = cardBorder,
                    onSelect = { onSelectTheme(skin) },
                    modifier = Modifier.weight(1f),
                )
            }
            if (pair.size == 1) {
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ThemeSwatchCard(
    skin: DeckSkin,
    isSelected: Boolean,
    primaryText: Color,
    mutedText: Color,
    cardBg: Color,
    selectedCardBg: Color,
    cardBorder: Color,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    onDelete: (() -> Unit)? = null,
) {
    val accent = Color(skin.colors.accent)
    Column(
        modifier = modifier
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) selectedCardBg else cardBg)
            .border(
                width = if (isSelected) 1.8.dp else 1.dp,
                color = if (isSelected) accent else cardBorder,
                shape = RoundedCornerShape(14.dp),
            )
            .semantics {
                selected = isSelected
                contentDescription = "${skin.name} theme (${skin.family.wireName})"
            }
            .clickable(role = Role.Button, onClick = onSelect)
            .padding(10.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // 5-chip hardware color bar (pageBg, panelBg, bayBg, accent, segActive)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(0.8.dp, Color.Black.copy(alpha = 0.2f), RoundedCornerShape(8.dp)),
        ) {
            Box(Modifier.weight(1.2f).fillMaxSize().background(Color(skin.colors.pageBg)))
            Box(Modifier.weight(1f).fillMaxSize().background(Color(skin.colors.panelBg)))
            Box(Modifier.weight(0.9f).fillMaxSize().background(Color(skin.colors.bayBg)))
            Box(Modifier.weight(1f).fillMaxSize().background(accent))
            Box(
                Modifier.weight(0.7f).fillMaxSize().background(Color(skin.colors.segBg)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(skin.colors.segActive)),
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = skin.name,
                    color = primaryText,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = skin.family.wireName.uppercase(),
                    color = mutedText,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete custom skin ${skin.name}",
                        tint = mutedText,
                        modifier = Modifier.size(18.dp),
                    )
                }
            } else if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = Color(DeckColorContrast.contrastInkFor(skin.colors.accent)),
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ColorTabContent(
    colorMode: DeckColorMode,
    customAccentArgb: Int?,
    liveAlbumAccentArgb: Int?,
    previewSkin: DeckSkin,
    primaryText: Color,
    mutedText: Color,
    cardBg: Color,
    selectedCardBg: Color,
    cardBorder: Color,
    onSelectColorMode: (DeckColorMode) -> Unit,
    onSelectCustomAccent: (Int) -> Unit,
) {
    val effectiveAccent = Color(previewSkin.colors.accent)
    val albumPreviewColor = liveAlbumAccentArgb?.let { Color(it) } ?: effectiveAccent

    // Live contrast-verified accent preview strip
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(effectiveAccent)
                .border(1.2.dp, Color.White.copy(alpha = 0.45f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Palette,
                contentDescription = null,
                tint = Color(previewSkin.accentIconInk),
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Active accent & LEDs",
                color = primaryText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Applied to buttons, labels, 7-seg displays & highlights.",
                color = mutedText,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(previewSkin.accentPillTop))
                .padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            Text(
                text = "LYRICS",
                color = Color(previewSkin.accentPillInk),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    }

    ColorModeCard(
        title = "Album art",
        subtitle = "Follows each song's cover art dynamically",
        swatchColor = albumPreviewColor,
        isDynamicRainbow = liveAlbumAccentArgb == null,
        isSelected = colorMode == DeckColorMode.ALBUM_ART,
        primaryText = primaryText,
        mutedText = mutedText,
        cardBg = cardBg,
        selectedCardBg = selectedCardBg,
        cardBorder = cardBorder,
        onClick = { onSelectColorMode(DeckColorMode.ALBUM_ART) },
    )

    ColorModeCard(
        title = "Theme default",
        subtitle = "Uses ${previewSkin.name}'s original colorway",
        swatchColor = Color(previewSkin.colors.accentDeep),
        isDynamicRainbow = false,
        isSelected = colorMode == DeckColorMode.THEME,
        primaryText = primaryText,
        mutedText = mutedText,
        cardBg = cardBg,
        selectedCardBg = selectedCardBg,
        cardBorder = cardBorder,
        onClick = { onSelectColorMode(DeckColorMode.THEME) },
    )

    ColorModeCard(
        title = "Custom accent",
        subtitle = "Pick a fixed hardware color below",
        swatchColor = Color(customAccentArgb ?: HARDWARE_ACCENT_SWATCHES.first().argb),
        isDynamicRainbow = false,
        isSelected = colorMode == DeckColorMode.CUSTOM,
        primaryText = primaryText,
        mutedText = mutedText,
        cardBg = cardBg,
        selectedCardBg = selectedCardBg,
        cardBorder = cardBorder,
        onClick = {
            if (customAccentArgb == null) {
                onSelectCustomAccent(HARDWARE_ACCENT_SWATCHES.first().argb)
            } else {
                onSelectColorMode(DeckColorMode.CUSTOM)
            }
        },
    )

    // Curated hardware accent swatches
    Text(
        text = "Accent Swatches",
        color = mutedText,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
    )

    val rows = remember { HARDWARE_ACCENT_SWATCHES.chunked(7) }
    for (row in rows) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            for (swatch in row) {
                val chosen = colorMode == DeckColorMode.CUSTOM && customAccentArgb == swatch.argb
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .semantics {
                            selected = chosen
                            contentDescription = "Accent ${swatch.name}"
                        }
                        .clickable(role = Role.Button) { onSelectCustomAccent(swatch.argb) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color(swatch.argb))
                            .border(
                                width = if (chosen) 2.5.dp else 1.dp,
                                color = if (chosen) primaryText else Color.Black.copy(alpha = 0.25f),
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (chosen) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = Color(DeckColorContrast.contrastInkFor(swatch.argb)),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    // Continuous Hue slider bar
    Text(
        text = "Custom Hue",
        color = mutedText,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
    )
    var hueFraction by remember(customAccentArgb) {
        mutableFloatStateOf(argbToHueFraction(customAccentArgb ?: HARDWARE_ACCENT_SWATCHES.first().argb))
    }
    HueSliderBar(
        fraction = hueFraction,
        thumbBorderColor = primaryText,
        onHueChanged = { next ->
            hueFraction = next
            onSelectCustomAccent(hueToHardwareArgb(next))
        },
    )
}

@Composable
private fun ColorModeCard(
    title: String,
    subtitle: String,
    swatchColor: Color,
    isDynamicRainbow: Boolean,
    isSelected: Boolean,
    primaryText: Color,
    mutedText: Color,
    cardBg: Color,
    selectedCardBg: Color,
    cardBorder: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) selectedCardBg else cardBg)
            .border(
                width = if (isSelected) 1.8.dp else 1.dp,
                color = if (isSelected) swatchColor else cardBorder,
                shape = RoundedCornerShape(14.dp),
            )
            .semantics {
                selected = isSelected
                contentDescription = "$title color mode"
            }
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    if (isDynamicRainbow) {
                        Brush.sweepGradient(
                            listOf(
                                Color(0xFFE8532B),
                                Color(0xFFE5A93B),
                                Color(0xFF2EC4B6),
                                Color(0xFF3A7BD5),
                                Color(0xFFE94B8B),
                                Color(0xFFE8532B),
                            ),
                        )
                    } else {
                        Brush.linearGradient(listOf(swatchColor, swatchColor))
                    },
                )
                .border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (isDynamicRainbow) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = primaryText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                color = mutedText,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = primaryText,
            )
        }
    }
}

@Composable
private fun HueSliderBar(
    fraction: Float,
    thumbBorderColor: Color,
    onHueChanged: (Float) -> Unit,
) {
    val spectrum = remember {
        listOf(
            Color(0xFFE5484D),
            Color(0xFFE88B2B),
            Color(0xFFD9C334),
            Color(0xFF3CC265),
            Color(0xFF28B8C7),
            Color(0xFF427BE0),
            Color(0xFF9B5DE5),
            Color(0xFFE5488F),
            Color(0xFFE5484D),
        )
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics {
                contentDescription = "Custom hue slider, ${(fraction * 360f).roundToInt()} degrees"
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    if (size.width > 0) {
                        onHueChanged((offset.x / size.width).coerceIn(0f, 1f))
                    }
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    if (size.width > 0) {
                        onHueChanged((change.position.x / size.width).coerceIn(0f, 1f))
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(11.dp)),
        ) {
            drawRoundRect(
                brush = Brush.horizontalGradient(spectrum),
                cornerRadius = CornerRadius(11.dp.toPx()),
            )
            val thumbX = (size.width * fraction.coerceIn(0f, 1f)).coerceIn(11.dp.toPx(), size.width - 11.dp.toPx())
            drawCircle(
                color = Color(hueToHardwareArgb(fraction)),
                radius = 9.dp.toPx(),
                center = Offset(thumbX, size.height / 2f),
            )
            drawCircle(
                color = thumbBorderColor,
                radius = 9.dp.toPx(),
                center = Offset(thumbX, size.height / 2f),
                style = Stroke(width = 2.2.dp.toPx()),
            )
        }
    }
}

@Composable
private fun PasteDeckSkinDialog(
    errorMessage: String?,
    onDismiss: () -> Unit,
    onImport: (String) -> Unit,
) {
    var draft by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste .deckskin.json (v1)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Paste the contents of an OpenDeck .deckskin.json version 1 file.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("{\"schemaVersion\": 1, ...}") },
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onImport(draft) },
                enabled = draft.isNotBlank(),
                colors = ButtonDefaults.buttonColors(),
            ) {
                Text("Import")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

/** Crisp procedural Canvas thumbnail for BitChord Classic and each OpenDeck hardware layout. */
@Composable
private fun LayoutSilhouettePreview(
    layout: PlayerAppearanceLayout,
    skin: DeckSkin,
    modifier: Modifier = Modifier,
) {
    val pageBg = Color(skin.colors.pageBg)
    val panelBg = Color(skin.colors.panelBg)
    val bayBg = Color(skin.colors.bayBg)
    val accent = Color(skin.colors.accent)
    val segBg = Color(skin.colors.segBg)
    val segActive = Color(skin.colors.segActive)

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .border(0.8.dp, Color.Black.copy(alpha = 0.25f), RoundedCornerShape(8.dp)),
    ) {
        val w = size.width
        val h = size.height

        if (layout == PlayerAppearanceLayout.CLASSIC) {
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(accent.copy(alpha = 0.85f), Color(0xFF19191E)),
                ),
            )
            // Square sleeve + blur bars
            val artPad = w * 0.14f
            val artS = w - artPad * 2f
            drawRoundRect(
                color = Color.White.copy(alpha = 0.22f),
                topLeft = Offset(artPad, h * 0.14f),
                size = Size(artS, artS),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.72f),
                topLeft = Offset(artPad, h * 0.62f),
                size = Size(artS * 0.7f, 3.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.4f),
                topLeft = Offset(artPad, h * 0.78f),
                size = Size(artS, 2.dp.toPx()),
                cornerRadius = CornerRadius(1.dp.toPx()),
            )
            return@Canvas
        }

        if (layout.isModernStyle) {
            when (layout) {
                PlayerAppearanceLayout.TURNTABLE -> {
                    drawRect(Color(0xFF141418))
                    drawCircle(Color(0xFF0A0A0C), radius = w * 0.36f, center = Offset(w * 0.46f, h * 0.46f))
                    drawCircle(accent, radius = w * 0.14f, center = Offset(w * 0.46f, h * 0.46f))
                    drawLine(Color(0xFFE5E7EB), Offset(w * 0.84f, h * 0.16f), Offset(w * 0.62f, h * 0.56f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                }
                PlayerAppearanceLayout.POSTER -> {
                    drawRect(brush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.8f), Color(0xFF141419))))
                    drawCircle(Color.White.copy(alpha = 0.88f), radius = w * 0.38f, center = Offset(w * 0.25f, h * 0.22f))
                    drawRoundRect(Color.White, Offset(w * 0.12f, h * 0.60f), Size(w * 0.65f, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
                    drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(w * 0.12f, h * 0.72f), Size(w * 0.48f, 3.dp.toPx()), CornerRadius(1.5.dp.toPx()))
                }
                PlayerAppearanceLayout.TIMELINE -> {
                    drawRect(Color(0xFF121216))
                    drawRect(accent.copy(alpha = 0.75f), size = Size(w, h * 0.48f))
                    drawLine(Color.White, Offset(0f, h * 0.48f), Offset(w, h * 0.48f), strokeWidth = 1.5.dp.toPx())
                    drawRoundRect(Color.White, Offset(w * 0.14f, h * 0.34f), Size(w * 0.44f, 5.dp.toPx()), CornerRadius(2.dp.toPx()))
                    drawRoundRect(Color.White.copy(alpha = 0.6f), Offset(w * 0.14f, h * 0.54f), Size(w * 0.44f, 5.dp.toPx()), CornerRadius(2.dp.toPx()))
                }
                PlayerAppearanceLayout.LYRICS_STAGE -> {
                    drawRect(brush = Brush.verticalGradient(listOf(accent.copy(alpha = 0.5f), Color(0xFF111116))))
                    drawRoundRect(Color.White.copy(alpha = 0.4f), Offset(w * 0.14f, h * 0.26f), Size(w * 0.62f, 3.dp.toPx()), CornerRadius(1.5.dp.toPx()))
                    drawRoundRect(Color.White, Offset(w * 0.14f, h * 0.42f), Size(w * 0.74f, 4.5.dp.toPx()), CornerRadius(2.dp.toPx()))
                    drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(w * 0.14f, h * 0.58f), Size(w * 0.54f, 3.dp.toPx()), CornerRadius(1.5.dp.toPx()))
                }
                PlayerAppearanceLayout.BEDSIDE_CLOCK -> {
                    drawRect(Color.Black)
                    drawRoundRect(Color(0xFFFF9843), Offset(w * 0.18f, h * 0.36f), Size(w * 0.26f, h * 0.22f), CornerRadius(3.dp.toPx()))
                    drawRoundRect(Color(0xFFFF9843), Offset(w * 0.54f, h * 0.36f), Size(w * 0.26f, h * 0.22f), CornerRadius(3.dp.toPx()))
                }
                PlayerAppearanceLayout.BEDSIDE_TILES -> {
                    drawRect(Color.Black)
                    drawRoundRect(Color(0xFF1A1A1F), Offset(w * 0.10f, h * 0.12f), Size(w * 0.80f, h * 0.36f), CornerRadius(5.dp.toPx()))
                    drawRoundRect(Color(0xFF1A1A1F), Offset(w * 0.10f, h * 0.54f), Size(w * 0.80f, h * 0.34f), CornerRadius(5.dp.toPx()))
                    drawCircle(accent, radius = w * 0.10f, center = Offset(w * 0.26f, h * 0.30f))
                }
                PlayerAppearanceLayout.IPOD_CLASSIC -> {
                    drawRect(Color(0xFFD8DCE0))
                    drawRoundRect(Color(0xFF1A1B1F), Offset(w * 0.12f, h * 0.10f), Size(w * 0.76f, h * 0.34f), CornerRadius(3.dp.toPx()))
                    drawRoundRect(Color(0xFFF3F4F6), Offset(w * 0.16f, h * 0.14f), Size(w * 0.68f, h * 0.26f), CornerRadius(2.dp.toPx()))
                    drawCircle(Color(0xFFF3F4F6), radius = w * 0.26f, center = Offset(w * 0.50f, h * 0.68f))
                    drawCircle(Color(0xFFD1D5DB), radius = w * 0.09f, center = Offset(w * 0.50f, h * 0.68f))
                }
                else -> Unit
            }
            return@Canvas
        }

        drawRect(color = pageBg)
        val deck = layout.toDeckLayoutId() ?: DeckLayoutId.CLASSIC

        when (deck) {
            DeckLayoutId.CLASSIC -> {
                // Speaker grille top + cassette bay + key column right
                drawRoundRect(panelBg, Offset(w * 0.10f, h * 0.14f), Size(w * 0.80f, h * 0.28f), CornerRadius(3.dp.toPx()))
                drawRoundRect(bayBg, Offset(w * 0.10f, h * 0.46f), Size(w * 0.56f, h * 0.40f), CornerRadius(3.dp.toPx()))
                drawRoundRect(accent, Offset(w * 0.70f, h * 0.46f), Size(w * 0.20f, h * 0.40f), CornerRadius(2.dp.toPx()))
            }
            DeckLayoutId.SOUND_MAN_III -> {
                // Twin mini meters top + centered cassette + striped key bar
                drawRoundRect(segBg, Offset(w * 0.12f, h * 0.14f), Size(w * 0.36f, h * 0.16f), CornerRadius(2.dp.toPx()))
                drawRoundRect(segBg, Offset(w * 0.52f, h * 0.14f), Size(w * 0.36f, h * 0.16f), CornerRadius(2.dp.toPx()))
                drawRoundRect(bayBg, Offset(w * 0.14f, h * 0.36f), Size(w * 0.72f, h * 0.42f), CornerRadius(4.dp.toPx()))
                drawRoundRect(accent, Offset(w * 0.14f, h * 0.82f), Size(w * 0.72f, h * 0.08f), CornerRadius(3.dp.toPx()))
            }
            DeckLayoutId.COMPACT_DECK -> {
                // Top loading CD circular disc window + LED trackbar
                drawRoundRect(panelBg, Offset(w * 0.08f, h * 0.10f), Size(w * 0.84f, h * 0.78f), CornerRadius(5.dp.toPx()))
                drawCircle(bayBg, radius = w * 0.30f, center = Offset(w * 0.50f, h * 0.42f))
                drawCircle(accent, radius = w * 0.12f, center = Offset(w * 0.50f, h * 0.42f))
                drawRoundRect(segBg, Offset(w * 0.14f, h * 0.76f), Size(w * 0.72f, h * 0.09f), CornerRadius(2.dp.toPx()))
            }
            DeckLayoutId.VINYL_DECK -> {
                // Dark turntable platter + center label + angled tonearm
                drawRoundRect(panelBg, Offset(w * 0.08f, h * 0.12f), Size(w * 0.84f, h * 0.76f), CornerRadius(4.dp.toPx()))
                drawCircle(Color(0xFF1A1918), radius = w * 0.30f, center = Offset(w * 0.44f, h * 0.48f))
                drawCircle(accent, radius = w * 0.11f, center = Offset(w * 0.44f, h * 0.48f))
                drawLine(Color(0xFFD5D2CB), Offset(w * 0.80f, h * 0.24f), Offset(w * 0.62f, h * 0.56f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
            DeckLayoutId.FLOPPY_DECK -> {
                // Amber/green CRT screen top + 3.5" floppy diskette slot bottom
                drawRoundRect(segBg, Offset(w * 0.12f, h * 0.12f), Size(w * 0.76f, h * 0.28f), CornerRadius(3.dp.toPx()))
                drawLine(segActive, Offset(w * 0.18f, h * 0.24f), Offset(w * 0.68f, h * 0.24f), strokeWidth = 2.dp.toPx())
                drawRoundRect(panelBg, Offset(w * 0.16f, h * 0.46f), Size(w * 0.68f, h * 0.42f), CornerRadius(3.dp.toPx()))
                drawRect(Color(0xFF9CA3AF), Offset(w * 0.30f, h * 0.46f), Size(w * 0.40f, h * 0.14f))
            }
            DeckLayoutId.REEL_DECK -> {
                // Twin upper studio reels + VU bridge below
                drawRoundRect(panelBg, Offset(w * 0.08f, h * 0.10f), Size(w * 0.84f, h * 0.80f), CornerRadius(4.dp.toPx()))
                drawCircle(bayBg, radius = w * 0.19f, center = Offset(w * 0.31f, h * 0.36f))
                drawCircle(bayBg, radius = w * 0.19f, center = Offset(w * 0.69f, h * 0.36f))
                drawCircle(accent, radius = w * 0.06f, center = Offset(w * 0.31f, h * 0.36f))
                drawCircle(accent, radius = w * 0.06f, center = Offset(w * 0.69f, h * 0.36f))
                drawRoundRect(segBg, Offset(w * 0.14f, h * 0.64f), Size(w * 0.72f, h * 0.16f), CornerRadius(2.dp.toPx()))
            }
            DeckLayoutId.BOOM_BOX -> {
                // Carrying handle + twin side woofers + center bay
                drawRoundRect(bayBg, Offset(w * 0.24f, h * 0.12f), Size(w * 0.52f, h * 0.08f), CornerRadius(2.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                drawRoundRect(panelBg, Offset(w * 0.06f, h * 0.24f), Size(w * 0.88f, h * 0.58f), CornerRadius(4.dp.toPx()))
                drawCircle(Color(0xFF1D1B1A), radius = w * 0.15f, center = Offset(w * 0.22f, h * 0.52f))
                drawCircle(Color(0xFF1D1B1A), radius = w * 0.15f, center = Offset(w * 0.78f, h * 0.52f))
                drawRoundRect(bayBg, Offset(w * 0.39f, h * 0.38f), Size(w * 0.22f, h * 0.30f), CornerRadius(2.dp.toPx()))
            }
            DeckLayoutId.HIFI_RACK -> {
                // Three stacked brushed metallic component modules + glowing VFD bar
                drawRoundRect(panelBg, Offset(w * 0.08f, h * 0.12f), Size(w * 0.84f, h * 0.22f), CornerRadius(2.dp.toPx()))
                drawRoundRect(segBg, Offset(w * 0.14f, h * 0.17f), Size(w * 0.72f, h * 0.11f), CornerRadius(1.dp.toPx()))
                drawRoundRect(panelBg, Offset(w * 0.08f, h * 0.38f), Size(w * 0.84f, h * 0.22f), CornerRadius(2.dp.toPx()))
                drawRoundRect(bayBg, Offset(w * 0.16f, h * 0.44f), Size(w * 0.68f, h * 0.10f), CornerRadius(2.dp.toPx()))
                drawRoundRect(panelBg, Offset(w * 0.08f, h * 0.64f), Size(w * 0.84f, h * 0.24f), CornerRadius(2.dp.toPx()))
                drawCircle(accent, radius = w * 0.07f, center = Offset(w * 0.78f, h * 0.76f))
            }
            DeckLayoutId.DECK_SHELL -> {
                // Monochrome CLI terminal frame
                drawRoundRect(segBg, Offset(w * 0.10f, h * 0.14f), Size(w * 0.80f, h * 0.72f), CornerRadius(3.dp.toPx()))
                drawLine(segActive, Offset(w * 0.18f, h * 0.28f), Offset(w * 0.55f, h * 0.28f), strokeWidth = 2.dp.toPx())
                drawLine(segActive.copy(alpha = 0.6f), Offset(w * 0.18f, h * 0.42f), Offset(w * 0.78f, h * 0.42f), strokeWidth = 1.5.dp.toPx())
                drawRoundRect(accent, Offset(w * 0.18f, h * 0.62f), Size(w * 0.64f, h * 0.12f), CornerRadius(2.dp.toPx()))
            }
        }
    }
}

private fun hueToHardwareArgb(fraction: Float): Int {
    val hueDeg = (fraction.coerceIn(0f, 1f) * 360f)
    return Color.hsv(hue = hueDeg, saturation = 0.76f, value = 0.88f).toArgb()
}

private fun argbToHueFraction(argb: Int): Float {
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val delta = max - min
    if (delta < 1e-4f) return 0.05f
    val hue = when (max) {
        r -> ((g - b) / delta) % 6f
        g -> ((b - r) / delta) + 2f
        else -> ((r - g) / delta) + 4f
    } * 60f
    val normalized = ((hue + 360f) % 360f) / 360f
    return normalized.coerceIn(0f, 1f)
}

@Composable
private fun ModernPlayerQuickOptionsCard(
    activeLayout: PlayerAppearanceLayout,
    primaryText: Color,
    mutedText: Color,
    cardBg: Color,
    selectedBg: Color,
    cardBorder: Color,
    activeBorder: Color,
) {
    val showPosterViz by PlayerSettings.posterVisualizer.collectAsStateWithLifecycle()
    val ipodTheme by PlayerSettings.ipodTheme.collectAsStateWithLifecycle()
    val ipodWheelColor by PlayerSettings.ipodWheelColor.collectAsStateWithLifecycle()
    val ipodTall by PlayerSettings.ipodTallScreen.collectAsStateWithLifecycle()
    val bedsideFace by PlayerSettings.bedsideClockFace.collectAsStateWithLifecycle()
    val bedsideTint by PlayerSettings.bedsideNightTint.collectAsStateWithLifecycle()

    if (activeLayout != PlayerAppearanceLayout.POSTER &&
        activeLayout != PlayerAppearanceLayout.IPOD_CLASSIC &&
        activeLayout != PlayerAppearanceLayout.BEDSIDE_CLOCK &&
        activeLayout != PlayerAppearanceLayout.BEDSIDE_TILES
    ) return

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(1.dp, cardBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "${activeLayout.displayName} Options",
            color = primaryText,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
        )
        when (activeLayout) {
            PlayerAppearanceLayout.POSTER -> {
                QuickOptionChipRow(
                    title = "Visualizer rim",
                    options = listOf("Off" to false, "On" to true),
                    selected = showPosterViz,
                    onSelect = { PlayerSettings.setPosterVisualizer(it) },
                    primaryText = primaryText,
                    mutedText = mutedText,
                    cardBg = cardBg,
                    selectedBg = selectedBg,
                    activeBorder = activeBorder,
                )
            }
            PlayerAppearanceLayout.IPOD_CLASSIC -> {
                QuickOptionChipRow(
                    title = "Body Finish",
                    options = IpodTheme.entries.map { it.displayName to it },
                    selected = ipodTheme,
                    onSelect = { PlayerSettings.setIpodTheme(it) },
                    primaryText = primaryText,
                    mutedText = mutedText,
                    cardBg = cardBg,
                    selectedBg = selectedBg,
                    activeBorder = activeBorder,
                )
                QuickOptionChipRow(
                    title = "Click Wheel",
                    options = IpodWheelColor.entries.map { it.displayName to it },
                    selected = ipodWheelColor,
                    onSelect = { PlayerSettings.setIpodWheelColor(it) },
                    primaryText = primaryText,
                    mutedText = mutedText,
                    cardBg = cardBg,
                    selectedBg = selectedBg,
                    activeBorder = activeBorder,
                )
                QuickOptionChipRow(
                    title = "LCD Ratio",
                    options = listOf("Classic" to false, "Tall Screen" to true),
                    selected = ipodTall,
                    onSelect = { PlayerSettings.setIpodTallScreen(it) },
                    primaryText = primaryText,
                    mutedText = mutedText,
                    cardBg = cardBg,
                    selectedBg = selectedBg,
                    activeBorder = activeBorder,
                )
            }
            PlayerAppearanceLayout.BEDSIDE_CLOCK, PlayerAppearanceLayout.BEDSIDE_TILES -> {
                if (activeLayout == PlayerAppearanceLayout.BEDSIDE_CLOCK) {
                    QuickOptionChipRow(
                        title = "Clock Face",
                        options = BedsideClockFace.entries.map { it.displayName to it },
                        selected = bedsideFace,
                        onSelect = { PlayerSettings.setBedsideClockFace(it) },
                        primaryText = primaryText,
                        mutedText = mutedText,
                        cardBg = cardBg,
                        selectedBg = selectedBg,
                        activeBorder = activeBorder,
                    )
                }
                QuickOptionChipRow(
                    title = "Night Tint",
                    options = BedsideNightTint.entries.map { it.displayName to it },
                    selected = bedsideTint,
                    onSelect = { PlayerSettings.setBedsideNightTint(it) },
                    primaryText = primaryText,
                    mutedText = mutedText,
                    cardBg = cardBg,
                    selectedBg = selectedBg,
                    activeBorder = activeBorder,
                )
            }
            else -> Unit
        }
    }
}

@Composable
private fun <T> QuickOptionChipRow(
    title: String,
    options: List<Pair<String, T>>,
    selected: T,
    onSelect: (T) -> Unit,
    primaryText: Color,
    mutedText: Color,
    cardBg: Color,
    selectedBg: Color,
    activeBorder: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text = title, color = mutedText, style = MaterialTheme.typography.labelSmall)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (label, value) ->
                val isSelected = value == selected
                Text(
                    text = label,
                    color = if (isSelected) primaryText else mutedText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) selectedBg else cardBg)
                        .border(1.dp, if (isSelected) activeBorder else Color.Transparent, RoundedCornerShape(10.dp))
                        .clickable { onSelect(value) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

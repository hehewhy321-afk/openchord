package com.music.openchord.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.appearance.DeckColorMode
import com.music.bitchord.data.appearance.DeckSkin
import com.music.bitchord.data.appearance.LyricsMotionStyle
import com.music.bitchord.data.appearance.PlayerAppearanceLayout
import com.music.bitchord.data.settings.PlayerTheme
import com.music.bitchord.ui.opendeck.rememberOpenDeckThemeCatalog
import com.music.openchord.desktop.platform.DesktopSettingsStore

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
 * Desktop modal dialog for configuring Now Playing appearance:
 * [PlayerAppearanceLayout] (Classic, Modern styles, and OpenDeck hardware decks/skins),
 * [PlayerTheme], [DeckColorMode] (+ custom accent swatches), and [LyricsMotionStyle].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopAppearanceDialog(
    settings: DesktopSettingsStore,
    onDismiss: () -> Unit,
) {
    val deckLayout by settings.deckLayout.collectAsStateWithLifecycle()
    val deckThemeId by settings.deckThemeId.collectAsStateWithLifecycle()
    val deckColorMode by settings.deckColorMode.collectAsStateWithLifecycle()
    val deckCustomAccent by settings.deckCustomAccent.collectAsStateWithLifecycle()
    val customSkins by settings.deckCustomSkins.collectAsStateWithLifecycle()
    val playerTheme by settings.playerTheme.collectAsStateWithLifecycle()
    val lyricsMotionStyle by settings.lyricsMotionStyle.collectAsStateWithLifecycle()

    val catalog = rememberOpenDeckThemeCatalog()
    val allSkins = remember(catalog.themes, customSkins) {
        (customSkins + catalog.themes).distinctBy { it.id }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .widthIn(min = 540.dp, max = 720.dp)
                .heightIn(max = 680.dp)
                .padding(24.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp)),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Player Appearance",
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
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Reset to Classic")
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

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    // 1. Classic layout
                    SectionBlock(title = "Player Layout") {
                        ChoiceCard(
                            title = PlayerAppearanceLayout.CLASSIC.displayName,
                            subtitle = PlayerAppearanceLayout.CLASSIC.subtitle,
                            selected = deckLayout == PlayerAppearanceLayout.CLASSIC,
                            onClick = { settings.setDeckLayout(PlayerAppearanceLayout.CLASSIC) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    // 2. Modern player styles
                    SectionBlock(title = "Modern Player Styles") {
                        LayoutGrid(
                            items = PlayerAppearanceLayout.modernEntries,
                            selectedLayout = deckLayout,
                            onSelect = settings::setDeckLayout,
                        )
                    }

                    // 3. OpenDeck hardware layouts
                    SectionBlock(title = "Hardware Decks (OpenDeck)") {
                        LayoutGrid(
                            items = PlayerAppearanceLayout.deckEntries,
                            selectedLayout = deckLayout,
                            onSelect = settings::setDeckLayout,
                        )
                    }

                    // 4. OpenDeck hardware skins
                    SectionBlock(title = "OpenDeck Hardware Skins") {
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
                                )
                            }
                        }
                    }

                    // 5. Player Theme
                    SectionBlock(title = "Backdrop Theme") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PlayerTheme.entries.forEach { theme ->
                                ChoiceCard(
                                    title = playerThemeLabel(theme),
                                    subtitle = playerThemeSubtitle(theme),
                                    selected = playerTheme == theme,
                                    onClick = { settings.setPlayerTheme(theme) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // 6. Deck Color Mode & Custom Accent
                    SectionBlock(title = "Color Mode") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DeckColorMode.entries.forEach { mode ->
                                ChoiceCard(
                                    title = deckColorModeLabel(mode),
                                    subtitle = deckColorModeSubtitle(mode),
                                    selected = deckColorMode == mode,
                                    onClick = { settings.setDeckColorMode(mode) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DESKTOP_ACCENT_SWATCHES.forEach { (name, argb) ->
                                val isSwatchSelected =
                                    deckColorMode == DeckColorMode.CUSTOM && deckCustomAccent == argb
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSwatchSelected) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                        )
                                        .border(
                                            width = if (isSwatchSelected) 1.5.dp else 1.dp,
                                            color = if (isSwatchSelected) Color(argb) else MaterialTheme.colorScheme.outline,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .clickable(role = Role.Button) {
                                            settings.setDeckCustomAccent(argb)
                                            settings.setDeckColorMode(DeckColorMode.CUSTOM)
                                        }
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
                        }
                    }

                    // 7. Lyrics Motion Style
                    SectionBlock(title = "Lyrics Motion Style") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LyricsMotionStyle.entries.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    pair.forEach { style ->
                                        ChoiceCard(
                                            title = style.displayName,
                                            subtitle = style.subtitle,
                                            selected = lyricsMotionStyle == style,
                                            onClick = { settings.setLyricsMotionStyle(style) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                // Footer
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

@Composable
private fun SectionBlock(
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
private fun LayoutGrid(
    items: List<PlayerAppearanceLayout>,
    selectedLayout: PlayerAppearanceLayout,
    onSelect: (PlayerAppearanceLayout) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                pair.forEach { layout ->
                    ChoiceCard(
                        title = layout.displayName,
                        subtitle = layout.subtitle,
                        selected = selectedLayout == layout,
                        onClick = { onSelect(layout) },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ChoiceCard(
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
private fun DeckSkinChip(
    skin: DeckSkin,
    selected: Boolean,
    onClick: () -> Unit,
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
    }
}

private fun playerThemeLabel(theme: PlayerTheme): String = when (theme) {
    PlayerTheme.DEFAULT -> "Dynamic Mesh"
    PlayerTheme.LEGACY -> "Legacy Blobs"
    PlayerTheme.SIMPLE -> "Blurred Cover"
}

private fun playerThemeSubtitle(theme: PlayerTheme): String = when (theme) {
    PlayerTheme.DEFAULT -> "Artwork mesh backdrop"
    PlayerTheme.LEGACY -> "Drifting color blobs"
    PlayerTheme.SIMPLE -> "Full-screen cover blur"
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

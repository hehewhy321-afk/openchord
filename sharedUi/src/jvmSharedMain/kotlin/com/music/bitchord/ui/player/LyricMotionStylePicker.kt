// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricMotionStyle
import com.music.bitchord.data.lyrics.LyricWord
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.lyric_motion_beat_shake
import com.music.bitchord.sharedui.resources.lyric_motion_blur
import com.music.bitchord.sharedui.resources.lyric_motion_bounce
import com.music.bitchord.sharedui.resources.lyric_motion_code_editor
import com.music.bitchord.sharedui.resources.lyric_motion_done
import com.music.bitchord.sharedui.resources.lyric_motion_flip
import com.music.bitchord.sharedui.resources.lyric_motion_float
import com.music.bitchord.sharedui.resources.lyric_motion_glitch
import com.music.bitchord.sharedui.resources.lyric_motion_karaoke_sweep
import com.music.bitchord.sharedui.resources.lyric_motion_particles
import com.music.bitchord.sharedui.resources.lyric_motion_preview_text
import com.music.bitchord.sharedui.resources.lyric_motion_rotate
import com.music.bitchord.sharedui.resources.lyric_motion_save
import com.music.bitchord.sharedui.resources.lyric_motion_split_letters
import com.music.bitchord.sharedui.resources.lyric_motion_style
import com.music.bitchord.sharedui.resources.lyric_motion_style_subtitle
import com.music.bitchord.sharedui.resources.lyric_motion_typewriter
import com.music.bitchord.sharedui.resources.lyric_motion_underline
import com.music.bitchord.sharedui.resources.lyric_motion_wave
import com.music.bitchord.sharedui.resources.lyric_motion_word_color
import com.music.bitchord.sharedui.resources.lyric_motion_word_rise
import com.music.bitchord.sharedui.resources.lyric_motion_word_scale
import com.music.bitchord.sharedui.resources.lyric_motion_zoom
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The name each of the 18 motion styles is offered under, in picker order. */
internal val LyricMotionStyle.labelRes: StringResource
    get() = when (this) {
        LyricMotionStyle.KaraokeSweep -> Res.string.lyric_motion_karaoke_sweep
        LyricMotionStyle.WordRise -> Res.string.lyric_motion_word_rise
        LyricMotionStyle.Wave -> Res.string.lyric_motion_wave
        LyricMotionStyle.Zoom -> Res.string.lyric_motion_zoom
        LyricMotionStyle.Blur -> Res.string.lyric_motion_blur
        LyricMotionStyle.Glitch -> Res.string.lyric_motion_glitch
        LyricMotionStyle.Bounce -> Res.string.lyric_motion_bounce
        LyricMotionStyle.Typewriter -> Res.string.lyric_motion_typewriter
        LyricMotionStyle.Flip -> Res.string.lyric_motion_flip
        LyricMotionStyle.Rotate -> Res.string.lyric_motion_rotate
        LyricMotionStyle.WordScale -> Res.string.lyric_motion_word_scale
        LyricMotionStyle.WordColor -> Res.string.lyric_motion_word_color
        LyricMotionStyle.Underline -> Res.string.lyric_motion_underline
        LyricMotionStyle.Float -> Res.string.lyric_motion_float
        LyricMotionStyle.Particles -> Res.string.lyric_motion_particles
        LyricMotionStyle.BeatShake -> Res.string.lyric_motion_beat_shake
        LyricMotionStyle.SplitLetters -> Res.string.lyric_motion_split_letters
        LyricMotionStyle.CodeEditor -> Res.string.lyric_motion_code_editor
    }

enum class LyricMotionStylePickerSurface {
    PortraitPlayer,
    FloatingLyrics,
    Settings,
    LyricVideo,
}

internal data class LyricMotionStylePickerSession(
    val surface: LyricMotionStylePickerSurface,
    val selected: LyricMotionStyle,
    val pending: LyricMotionStyle = selected,
    val open: Boolean = true,
) {
    fun select(style: LyricMotionStyle) = copy(pending = style)
    fun save(): Pair<LyricMotionStyle, LyricMotionStylePickerSession> =
        pending to copy(selected = pending, open = false)
    fun cancel() = copy(pending = selected, open = false)
}

/** The 34dp frosted glass circular button beside Translate & Romanize in the Lyrics panel. */
@Composable
fun LyricMotionStyleButton(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    discSize: Dp = 34.dp,
    iconSize: Dp = 19.dp,
    themeAware: Boolean = false,
    surface: LyricMotionStylePickerSurface = LyricMotionStylePickerSurface.PortraitPlayer,
    onOpenRequest: (() -> Unit)? = null,
) {
    val settings = PlayerSettings
    val selected by settings.lyricMotionStyle.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    var open by rememberSaveable(surface.name) { mutableStateOf(false) }
    val active = selected != LyricMotionStyle.KaraokeSweep
    val chrome = LocalPlayerChrome.current
    val discAlpha by animateFloatAsState(
        targetValue = if (active) 0.34f else 0.18f,
        label = "lyricMotionDisc",
    )
    val description = stringResource(Res.string.lyric_motion_style)
    Box(
        modifier = modifier
            .size(discSize)
            .clip(CircleShape)
            .additiveChrome(chrome)
            .background(
                if (themeAware) MaterialTheme.colorScheme.onSurface.copy(alpha = discAlpha)
                else Color.White.copy(alpha = discAlpha),
            )
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptics.play(Haptic.Select)
                if (onOpenRequest != null) onOpenRequest() else open = true
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.Animation,
            contentDescription = null,
            tint = if (themeAware) {
                MaterialTheme.colorScheme.onSurface.copy(alpha = if (!enabled) 0.42f else if (active) 1f else 0.78f)
            } else when {
                !enabled -> chromeWhite(0.42f)
                active -> Color.White.copy(alpha = if (chrome) CHROME_FULL_ALPHA else 1f)
                else -> chromeWhite(0.78f)
            },
            modifier = Modifier.size(iconSize),
        )
    }
    if (open && onOpenRequest == null) {
        LyricMotionStylePickerDialog(
            surface = surface,
            selected = selected,
            onSelect = { settings.setLyricMotionStyle(it) },
            onDismiss = { open = false },
        )
    }
}

/** Live-animated 18-style grid picker dialog shared across player, lyrics, settings, and studio. */
@Composable
fun LyricMotionStylePickerDialog(
    surface: LyricMotionStylePickerSurface,
    selected: LyricMotionStyle,
    onSelect: (LyricMotionStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptics = rememberHaptics()
    val previewText = stringResource(Res.string.lyric_motion_preview_text)
    val clock = rememberPreviewClock()
    val previewLine = remember(previewText) { buildPreviewLine(previewText) }
    val codeLine = remember { buildCodePreviewLine() }
    var session by rememberSaveable(
        "lyric-motion-picker-${surface.name}",
        selected,
        saver = listSaver(
            save = { state ->
                with(state.value) {
                    listOf(surface.name, selected.name, pending.name, open.toString())
                }
            },
            restore = {
                mutableStateOf(
                    LyricMotionStylePickerSession(
                        surface = LyricMotionStylePickerSurface.valueOf(it[0]),
                        selected = LyricMotionStyle.fromName(it[1]),
                        pending = LyricMotionStyle.fromName(it[2]),
                        open = it[3].toBoolean(),
                    ),
                )
            },
        ),
    ) { mutableStateOf(LyricMotionStylePickerSession(surface, selected)) }
    val pending = session.pending
    val shape = RoundedCornerShape(28.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = shape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                tonalElevation = 6.dp,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .heightIn(max = 700.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), shape),
            ) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(Res.string.lyric_motion_style),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(Res.string.lyric_motion_style_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = onDismiss,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(Res.string.lyric_motion_done),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 148.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f, fill = false).heightIn(max = 510.dp),
                    ) {
                        items(LyricMotionStyle.entries, key = { it.name }) { style ->
                            MotionStyleCell(
                                style = style,
                                line = if (style == LyricMotionStyle.CodeEditor) codeLine else previewLine,
                                clock = clock,
                                selected = style == pending,
                                onSelect = {
                                    haptics.play(Haptic.Select)
                                    session = session.select(style)
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.onSurface)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    val (style, saved) = session.save()
                                    session = saved
                                    onSelect(style)
                                    onDismiss()
                                },
                            )
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(Res.string.lyric_motion_save),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.surface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MotionStyleCell(
    style: LyricMotionStyle,
    line: LyricLine,
    clock: MutableLongState,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .clickable(role = Role.RadioButton, onClick = onSelect)
            .padding(10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(
                    if (style == LyricMotionStyle.CodeEditor) {
                        Brush.verticalGradient(listOf(Color(0xFF0D1117), Color(0xFF161B22)))
                    } else {
                        Brush.verticalGradient(listOf(Color(0xFF23232B), Color(0xFF111114)))
                    },
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (style == LyricMotionStyle.CodeEditor) {
                Row(
                    modifier = Modifier.align(Alignment.TopStart),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    for (dot in listOf(Color(0xFFFF5F57), Color(0xFFFEBC2E), Color(0xFF28C840))) {
                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(dot))
                    }
                }
            }
            SweptLyricLine(
                line = line,
                clock = clock,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Bold,
                ),
                dimAlpha = 0.45f,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                feather = true,
                motionStyleOverride = style,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = if (style == LyricMotionStyle.CodeEditor) 12.dp else 0.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(style.labelRes),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier.size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun rememberPreviewClock(): MutableLongState {
    val clock = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        var startNanos = -1L
        var lastWriteMs = -1L
        while (true) {
            withFrameNanos { frameNanos ->
                if (startNanos < 0L) startNanos = frameNanos
                val elapsedMs = (frameNanos - startNanos) / 1_000_000L
                if (elapsedMs - lastWriteMs >= 33L) {
                    lastWriteMs = elapsedMs
                    clock.longValue = elapsedMs % PREVIEW_PERIOD_MS
                }
            }
        }
    }
    return clock
}

private fun buildPreviewLine(text: String): LyricLine {
    val pieces = text.split(Regex("\\s+")).filter { it.isNotEmpty() }.ifEmpty { listOf(text) }
    val span = PREVIEW_SUNG_MS / pieces.size.coerceAtLeast(1)
    return LyricLine(
        timeMs = 0L,
        text = pieces.joinToString(" "),
        words = pieces.mapIndexed { index, piece ->
            LyricWord(index * span, (index + 1) * span, piece)
        },
        sungUntilMs = PREVIEW_SUNG_MS,
    )
}

private fun buildCodePreviewLine(): LyricLine = LyricLine(
    timeMs = 0L,
    text = "fn chord() { play(); }",
    words = listOf(
        LyricWord(0L, 450L, "fn"),
        LyricWord(450L, 1_250L, "chord()"),
        LyricWord(1_250L, 1_550L, "{"),
        LyricWord(1_550L, 2_350L, "play();"),
        LyricWord(2_350L, PREVIEW_SUNG_MS, "}"),
    ),
    sungUntilMs = PREVIEW_SUNG_MS,
)

private const val PREVIEW_SUNG_MS = 2_700L
private const val PREVIEW_PERIOD_MS = 3_600L

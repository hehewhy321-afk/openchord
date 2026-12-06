package com.music.bitchord.ui.audiolab

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.music.bitchord.playback.audiolab.AudioLabController
import com.music.bitchord.playback.audiolab.AudioTap
import com.music.bitchord.playback.audiolab.LabEqPresets
import com.music.bitchord.playback.audiolab.LabEqSettings
import kotlin.math.roundToInt
import kotlin.math.sin

private val HubCard = Color(0xFF222225)
private val Sketch = Color(0xFF6A6A70)

/**
 * Platform-supplied host state for the Audio Lab hub and sub-pages (Audio Quality,
 * Transition, Audio Pass, Dolby Atmos device diagnostics, and Normalization hook).
 */
@Stable
data class AudioLabHostBridge(
    val qualitySummary: String = "Lossless",
    val qualityResolution: Float = 0.85f,
    val transitionSummary: String = "Off",
    val transitionActive: Boolean = false,
    val audioPassSummary: String = "Standard",
    val usbDacPlugged: Boolean = false,
    val bitPerfectBypassActive: Boolean = false,
    val normalizationEnabled: Boolean = false,
    val onNormalizationChange: (Boolean) -> Unit = {},
    val currentVolume: Float = 0.7f,
    val atmosDecoderLabel: String = "Bundled",
    val atmosSpatializerLabel: String = "Software",
    val qualityOptions: List<String> = listOf("Auto", "High", "Lossless", "Hi-Res"),
    val selectedQualityIndex: Int = 2,
    val onSelectQualityIndex: (Int) -> Unit = {},
    val qualityFootnote: String = "Higher quality uses more bandwidth and storage.",
    val transitionOptions: List<String> = listOf("Off", "Crossfade", "Automix"),
    val selectedTransitionIndex: Int = 0,
    val onSelectTransitionIndex: (Int) -> Unit = {},
    val crossfadeSeconds: Float = 4f,
    val onCrossfadeSecondsChange: (Float) -> Unit = {},
    val gaplessEnabled: Boolean = true,
    val onGaplessChange: (Boolean) -> Unit = {},
    val audioPassEnabled: Boolean = false,
    val onAudioPassChange: (Boolean) -> Unit = {},
    val audioPassRouteDetail: String = "System audio mixer",
    val audioPassFootnote: String = "Exclusive USB DAC / Bit-Perfect pass bypasses software DSP stages for unmodified sample delivery.",
)

enum class AudioLabSubPage {
    Hub,
    Equalizer,
    AudioFx,
    Stage,
    Mixer,
    AudioQuality,
    Transition,
    AudioPass,
}

/**
 * Self-contained Audio Lab navigation host usable as a full screen on Android
 * or inside Desktop settings/overlay with back-stack navigation and animated transitions.
 */
@Composable
fun AudioLabFlowHost(
    controller: AudioLabController,
    host: AudioLabHostBridge,
    onExit: () -> Unit,
    initialPage: AudioLabSubPage = AudioLabSubPage.Hub,
) {
    val stack = remember { mutableStateListOf(initialPage) }
    val current = stack.lastOrNull() ?: AudioLabSubPage.Hub

    fun push(page: AudioLabSubPage) {
        if (stack.lastOrNull() != page) stack.add(page)
    }

    fun pop() {
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
        } else {
            onExit()
        }
    }

    AudioLabBackHandler(enabled = true) { pop() }

    AnimatedContent(
        targetState = current,
        transitionSpec = {
            val goingDeeper = targetState.ordinal > initialState.ordinal
            if (goingDeeper) {
                (slideInHorizontally(tween(240)) { it / 5 } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(220)) { -it / 8 } + fadeOut(tween(180)))
            } else {
                (slideInHorizontally(tween(240)) { -it / 5 } + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(220)) { it / 8 } + fadeOut(tween(180)))
            }
        },
        label = "audioLabFlow",
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        when (page) {
            AudioLabSubPage.Hub -> AudioLabHubScreen(
                controller = controller,
                host = host,
                onOpenEqualizer = { push(AudioLabSubPage.Equalizer) },
                onOpenFx = { push(AudioLabSubPage.AudioFx) },
                onOpenQuality = { push(AudioLabSubPage.AudioQuality) },
                onOpenTransition = { push(AudioLabSubPage.Transition) },
                onOpenAudioPass = { push(AudioLabSubPage.AudioPass) },
                onBack = { pop() },
            )
            AudioLabSubPage.Equalizer -> EqualizerLabScreen(
                controller = controller,
                onBack = { pop() },
            )
            AudioLabSubPage.AudioFx -> AudioFxLabScreen(
                controller = controller,
                host = host,
                onOpenStage = { push(AudioLabSubPage.Stage) },
                onOpenMixer = { push(AudioLabSubPage.Mixer) },
                onBack = { pop() },
            )
            AudioLabSubPage.Stage -> StageLabScreen(
                controller = controller,
                onBack = { pop() },
            )
            AudioLabSubPage.Mixer -> MixerLabScreen(
                controller = controller,
                onBack = { pop() },
            )
            AudioLabSubPage.AudioQuality -> AudioQualityLabScreen(
                host = host,
                onBack = { pop() },
            )
            AudioLabSubPage.Transition -> TransitionLabScreen(
                host = host,
                onBack = { pop() },
            )
            AudioLabSubPage.AudioPass -> AudioPassLabScreen(
                host = host,
                onBack = { pop() },
            )
        }
    }
}

@Composable
fun AudioLabHubScreen(
    controller: AudioLabController,
    host: AudioLabHostBridge,
    onOpenEqualizer: () -> Unit,
    onOpenFx: () -> Unit,
    onOpenQuality: () -> Unit,
    onOpenTransition: () -> Unit,
    onOpenAudioPass: () -> Unit,
    onBack: () -> Unit,
) {
    ListenToAudio()
    val state by controller.state.collectAsState()
    val eq = state.eq
    val effects = activeEffectsOf(state)

    AudioLabPage(
        title = LabTitle("Audio", "Lab"),
        onBack = onBack,
    ) {
        if (host.bitPerfectBypassActive) {
            LabCard(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFF2D46B)))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Bit-Perfect USB DAC pass-through is active — software EQ & FX are cleanly bypassed.",
                        fontFamily = labFontFamily(),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = LabColors.Secondary,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        val equalizer: @Composable (Modifier) -> Unit = { modifier ->
            BigHubCard(
                title = "Equalizer",
                status = equalizerStatus(eq, state.eqPresets.associate { it.id to it.name }),
                on = eq.enabled,
                onClick = onOpenEqualizer,
                modifier = modifier,
            ) { EqualizerSketch(eq) }
        }
        val effect: @Composable (Modifier) -> Unit = { modifier ->
            BigHubCard(
                title = "Audio Effect",
                status = effectsStatus(effects),
                on = effects.isNotEmpty(),
                onClick = onOpenFx,
                modifier = modifier,
            ) { FxSketch(active = effects.isNotEmpty()) }
        }
        val qualityCard: @Composable (Modifier) -> Unit = { modifier ->
            SmallHubCard(
                title = "Audio Quality",
                status = host.qualitySummary,
                onClick = onOpenQuality,
                modifier = modifier,
            ) { QualitySketch(host.qualityResolution) }
        }
        val transition: @Composable (Modifier) -> Unit = { modifier ->
            SmallHubCard(
                title = "Transition",
                status = host.transitionSummary,
                onClick = onOpenTransition,
                modifier = modifier,
            ) { TransitionSketch(active = host.transitionActive) }
        }
        val pass: @Composable (Modifier) -> Unit = { modifier ->
            SmallHubCard(
                title = "Audio Pass",
                status = host.audioPassSummary,
                onClick = onOpenAudioPass,
                modifier = modifier,
            ) { PassSketch(plugged = host.usbDacPlugged) }
        }

        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 560.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.height(IntrinsicSize.Min),
                    ) {
                        equalizer(Modifier.weight(1f).fillMaxHeight())
                        effect(Modifier.weight(1f).fillMaxHeight())
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.height(IntrinsicSize.Min),
                    ) {
                        qualityCard(Modifier.weight(1f).fillMaxHeight())
                        transition(Modifier.weight(1f).fillMaxHeight())
                        pass(Modifier.weight(1f).fillMaxHeight())
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    equalizer(Modifier)
                    effect(Modifier)
                    qualityCard(Modifier)
                    transition(Modifier)
                    pass(Modifier)
                }
            }
        }
    }
}

// ---- Hub Sub-Pages (Quality, Transition, Audio Pass) ----------------------------------------

@Composable
fun AudioQualityLabScreen(
    host: AudioLabHostBridge,
    onBack: () -> Unit,
) {
    AudioLabPage(
        title = LabTitle("Audio", "Quality", firstSize = 40.sp, secondSize = 68.sp, firstDim = true),
        onBack = onBack,
    ) {
        LabCard(padding = 16.dp) {
            LabSectionLabel("STREAMING & PLAYBACK QUALITY")
            Spacer(Modifier.height(6.dp))
            LabChips(
                chips = host.qualityOptions.mapIndexed { i, label -> LabChip(i.toString(), label) },
                selectedKey = host.selectedQualityIndex.toString(),
                onSelect = { key -> key.toIntOrNull()?.let(host.onSelectQualityIndex) },
            )
            Spacer(Modifier.height(12.dp))
            Text(
                host.qualityFootnote,
                fontFamily = labFontFamily(),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = LabColors.Secondary,
            )
        }
    }
}

@Composable
fun TransitionLabScreen(
    host: AudioLabHostBridge,
    onBack: () -> Unit,
) {
    AudioLabPage(
        title = LabTitle("Track", "Transition", firstSize = 36.sp, secondSize = 60.sp, firstDim = true),
        onBack = onBack,
    ) {
        LabCard(padding = 16.dp) {
            LabSectionLabel("TRANSITION MODE")
            Spacer(Modifier.height(6.dp))
            LabSegmented(
                options = host.transitionOptions,
                selectedIndex = host.selectedTransitionIndex.coerceIn(0, (host.transitionOptions.size - 1).coerceAtLeast(0)),
                onSelect = host.onSelectTransitionIndex,
                height = 42.dp,
            )
            Spacer(Modifier.height(12.dp))
            LabPanel {
                LabToggleRow(
                    title = "Gapless playback",
                    checked = host.gaplessEnabled,
                    onCheckedChange = host.onGaplessChange,
                )
                LabCollapsible(host.transitionActive) {
                    LabSlider(
                        "Crossfade duration",
                        "${host.crossfadeSeconds.roundToInt()} s",
                        host.crossfadeSeconds,
                        { v -> host.onCrossfadeSecondsChange(v.roundToInt().toFloat()) },
                        1f..12f,
                    )
                }
            }
        }
    }
}

@Composable
fun AudioPassLabScreen(
    host: AudioLabHostBridge,
    onBack: () -> Unit,
) {
    AudioLabPage(
        title = LabTitle("Audio", "Pass", firstSize = 40.sp, secondSize = 74.sp, firstDim = true),
        onBack = onBack,
    ) {
        LabCard(padding = 16.dp) {
            LabToggleRow(
                title = "Exclusive / Bit-Perfect Output",
                checked = host.audioPassEnabled,
                onCheckedChange = host.onAudioPassChange,
            )
            Spacer(Modifier.height(10.dp))
            LabPanel {
                Text(
                    "ACTIVE ROUTE",
                    fontFamily = labFontFamily(),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 10.sp,
                    letterSpacing = 1.2.sp,
                    color = LabColors.Faint,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    host.audioPassRouteDetail,
                    fontFamily = labFontFamily(),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = Color.White,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    host.audioPassFootnote,
                    fontFamily = labFontFamily(),
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = LabColors.Secondary,
                )
            }
        }
    }
}

// ---- Hub Cards & Sketches -------------------------------------------------------------------

private fun effectsStatus(effects: List<ActiveEffect>): String {
    val names = effects.map { it.label.uppercase() }
    return when {
        names.isEmpty() -> "ALL OFF"
        names.size <= 2 -> names.joinToString(", ")
        else -> "${names.take(2).joinToString(", ")} AND ${names.size - 2} MORE"
    }
}

private fun equalizerStatus(eq: LabEqSettings, userPresets: Map<String, String>): String {
    if (!eq.enabled) return "OFF"
    val curve = eq.presetId?.let { id ->
        LabEqPresets.BuiltIn.firstOrNull { it.id == id }?.name ?: userPresets[id]
    } ?: "Custom"
    val correction = eq.correction?.takeIf { eq.correctionEnabled }?.model
    return (if (correction != null) "$curve · $correction" else curve).uppercase()
}

@Composable
private fun BigHubCard(
    title: String,
    status: String,
    on: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sketch: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 128.dp)
            .pressBounce(interaction, pressedScale = 0.97f)
            .clip(RoundedCornerShape(26.dp))
            .background(HubCard)
            .clickable(interaction, null, onClick = onClick),
    ) {
        Box(Modifier.matchParentSize()) { sketch() }
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 18.dp)) {
            StatusLine(status, on, Modifier.fillMaxWidth(0.66f))
            Spacer(Modifier.height(30.dp))
            Text(
                title,
                fontFamily = labFontFamily(),
                fontWeight = FontWeight.Bold,
                fontSize = 30.sp,
                letterSpacing = (-0.03).em,
                color = Color.White,
            )
        }
    }
}

@Composable
private fun SmallHubCard(
    title: String,
    status: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sketch: @Composable BoxScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .pressBounce(interaction, pressedScale = 0.97f)
            .clip(RoundedCornerShape(20.dp))
            .background(HubCard)
            .clickable(interaction, null, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.matchParentSize()) { sketch() }
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp).fillMaxWidth(0.62f)) {
            Text(title, fontFamily = labFontFamily(), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
            Text(
                status.uppercase(),
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                color = Color(0xFF8A8A8E),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StatusLine(status: String, on: Boolean, modifier: Modifier = Modifier) {
    val dot by animateColorAsState(
        if (on) Color(0xFF8BE07A) else Color(0xFF5C5C63),
        tween(300),
        label = "hubDot",
    )
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(8.dp))
        Text(
            status,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = Color(0xFF8A8A8E),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun sketchTime(moving: () -> Boolean = { true }): State<Float> {
    val onScreen = rememberOnScreen()
    val held = rememberPicturesHeld(onScreen)
    return rememberLabTime(held, moving)
}

@Composable
private fun BoxScope.EqualizerSketch(eq: LabEqSettings) {
    fun band(from: Double, to: Double): Float {
        if (!eq.enabled) return 0f
        val inBand = eq.nodes.filter { it.enabled && it.frequency >= from && it.frequency < to }
        return if (inBand.isEmpty()) 0f else (inBand.sumOf { it.gain } / inBand.size).toFloat()
    }
    val low by animateFloatAsState(band(0.0, 250.0), spring(dampingRatio = 0.6f, stiffness = 140f), label = "low")
    val mid by animateFloatAsState(band(250.0, 4000.0), spring(dampingRatio = 0.6f, stiffness = 140f), label = "mid")
    val high by animateFloatAsState(band(4000.0, 30_000.0), spring(dampingRatio = 0.6f, stiffness = 140f), label = "high")
    val level = remember { LevelFollower() }
    val time = sketchTime { eq.enabled && AudioTap.isLive }
    val last = remember { floatArrayOf(-1f) }
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        if (t != last[0]) {
            level.update(0.016f)
            last[0] = t
        }
        val panel = size.height * 1.05f
        val origin = Offset(size.width - panel * 0.78f, size.height * 0.05f)
        rotate(-14f, Offset(origin.x + panel / 2, origin.y + panel / 2)) {
            drawRoundRect(Sketch, origin, Size(panel, panel), CornerRadius(panel * 0.2f), style = Stroke(3.5.dp.toPx()))
            listOf(low, mid, high).forEachIndexed { i, gain ->
                val x = origin.x + panel * (0.25f + i * 0.22f)
                val top = origin.y + panel * 0.16f
                val bottom = origin.y + panel * 0.84f
                drawLine(Sketch, Offset(x, top), Offset(x, bottom), 4.dp.toPx(), StrokeCap.Round)
                val bob = level.punch * 4.dp.toPx() * sin(t * 9f + i * 2f)
                val y = (top + bottom) / 2 - (gain / 12f) * (bottom - top) / 2 + bob
                drawCircle(HubCard, 11.dp.toPx(), Offset(x, y))
                drawCircle(
                    if (eq.enabled) Color(0xFF9A9AA0) else Sketch,
                    11.dp.toPx(),
                    Offset(x, y),
                    style = Stroke(4.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun BoxScope.FxSketch(active: Boolean) {
    val measurer = rememberTextMeasurer()
    val fontFamily = labFontFamily()
    val glow by animateFloatAsState(if (active) 1f else 0f, tween(500), label = "fxGlow")
    val time = sketchTime { active }
    Canvas(Modifier.fillMaxSize()) {
        val style = TextStyle(
            fontFamily = fontFamily,
            fontWeight = FontWeight.Light,
            fontStyle = FontStyle.Italic,
            fontSize = (size.height / density * 1.05f).sp,
            drawStyle = Stroke(width = 1.6.dp.toPx()),
        )
        val layout = measurer.measure("FX", style)
        val topLeft = Offset(
            size.width - layout.size.width * 0.86f,
            (size.height - layout.size.height) / 2f + size.height * 0.08f,
        )
        drawText(layout, color = Sketch, topLeft = topLeft)
        if (glow > 0.01f) {
            val sweep = (time.value * 0.35f) % 1f
            val x = topLeft.x + layout.size.width * (sweep * 1.6f - 0.3f)
            drawText(
                layout,
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = 0.85f * glow), Color.Transparent),
                    startX = x - 60.dp.toPx(),
                    endX = x + 60.dp.toPx(),
                ),
                topLeft = topLeft,
            )
        }
    }
}

@Composable
private fun BoxScope.QualitySketch(fine: Float) {
    val resolution by animateFloatAsState(fine.coerceIn(0f, 1f), tween(600), label = "qRes")
    Canvas(Modifier.fillMaxHeight().width(120.dp).align(Alignment.CenterEnd).padding(end = 14.dp)) {
        val step = (5f - 3.6f * resolution).dp.toPx()
        val levels = (3 + 12 * resolution).roundToInt()
        var x = 0f
        while (x < size.width) {
            val p = x / size.width
            val a = (0.35f + 0.35f * sin(p * 23f) + 0.3f * sin(p * 57f + 1f)).coerceIn(0f, 1f) * (1f - p * 0.6f)
            val q = (a * levels).roundToInt() / levels.toFloat()
            val half = q * size.height * 0.32f
            drawLine(
                Sketch,
                Offset(x, size.height / 2 - half),
                Offset(x, size.height / 2 + half),
                (step * 0.55f).coerceAtLeast(1.dp.toPx()),
            )
            x += step
        }
    }
}

@Composable
private fun BoxScope.PassSketch(plugged: Boolean) {
    val on by animateFloatAsState(if (plugged) 1f else 0.4f, tween(400), label = "plug")
    Canvas(
        Modifier
            .fillMaxHeight()
            .width(72.dp)
            .align(Alignment.CenterEnd)
            .padding(end = 14.dp, top = 20.dp, bottom = 20.dp),
    ) {
        val mid = size.height / 2f
        val color = Sketch.copy(alpha = on)
        val head = Size(size.width * 0.18f, size.height * 0.36f)
        drawRoundRect(color, Offset(0f, mid - head.height / 2f), head, CornerRadius(1.5.dp.toPx()), style = Stroke(1.6.dp.toPx()))
        val body = Size(size.width * 0.42f, size.height * 0.62f)
        drawRoundRect(color, Offset(head.width, mid - body.height / 2f), body, CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
        drawLine(color, Offset(head.width + body.width, mid), Offset(size.width, mid), 2.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
private fun BoxScope.TransitionSketch(active: Boolean) {
    val on by animateFloatAsState(if (active) 1f else 0.4f, tween(400), label = "trans")
    Canvas(
        Modifier
            .fillMaxHeight()
            .width(56.dp)
            .align(Alignment.CenterEnd)
            .padding(end = 14.dp, top = 18.dp, bottom = 18.dp),
    ) {
        val w = size.width
        val h = size.height
        val out = Path().apply { moveTo(0f, 0f); cubicTo(w * 0.5f, 0f, w * 0.5f, h, w, h) }
        val inn = Path().apply { moveTo(0f, h); cubicTo(w * 0.5f, h, w * 0.5f, 0f, w, 0f) }
        drawPath(out, Sketch.copy(alpha = on), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        drawPath(inn, Sketch.copy(alpha = on), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

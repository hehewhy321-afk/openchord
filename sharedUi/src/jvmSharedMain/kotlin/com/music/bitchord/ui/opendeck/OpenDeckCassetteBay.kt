// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import com.music.bitchord.data.appearance.DeckColorContrast
import com.music.bitchord.data.appearance.DeckLabelStyle
import com.music.bitchord.data.appearance.DeckSkin
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.components.LocalIsDesktopLayout
import com.music.bitchord.ui.player.fitAspectBox
import com.music.bitchord.ui.player.playerCoverRequest
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Recessed bay housing either the spinning audio cassette or the flipped CD/cassette jewel case.
 *
 * Single tap flips between cassette and jewel case; double tap opens BitChord's word-synced lyrics.
 */
@Composable
internal fun DeckBay(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    artworkUrl: String?,
    sourceBadge: String,
    position: PlaybackPosition,
    durationMs: Long,
    reelAngleRad: () -> Float,
    showCase: Boolean,
    ejected: Boolean,
    reduceMotion: Boolean,
    onToggleFlip: () -> Unit,
    onOpenLyrics: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bayBg = skin.colors.bayBg.toComposeColor()
    val bayDark = lerp(bayBg, Color.Black, 0.30f)
    val bayRadius = OpenDeckMetrics.deckBayRadius
    val density = LocalDensity.current

    val flipDeg by animateFloatAsState(
        targetValue = if (showCase) 180f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(460, easing = FastOutSlowInEasing),
        label = "bayFlip",
    )
    val ejectOffset by animateDpAsState(
        targetValue = if (ejected) (-18).dp else 0.dp,
        animationSpec = if (reduceMotion) snap() else tween(260, easing = FastOutSlowInEasing),
        label = "bayEject",
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(bayRadius))
            .background(
                Brush.verticalGradient(
                    listOf(bayDark, bayBg),
                ),
            )
            .border(1.2.dp, Color.Black.copy(alpha = 0.28f), RoundedCornerShape(bayRadius))
            .pointerInput(onToggleFlip, onOpenLyrics) {
                detectTapGestures(
                    onTap = { onToggleFlip() },
                    onDoubleTap = { onOpenLyrics() },
                )
            }
            .semantics {
                contentDescription = if (showCase) {
                    "Jewel case artwork for ${song.title}. Tap to show cassette, double-tap for lyrics."
                } else {
                    "Cassette for ${song.title}. Tap to flip to album cover, double-tap for lyrics."
                }
            }
            .padding(7.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Subtle recessed inner wall ribs at the top/bottom of the bay
        Canvas(modifier = Modifier.fillMaxSize()) {
            val topShadowH = 7.dp.toPx()
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.24f), Color.Transparent),
                    startY = 0f,
                    endY = topShadowH,
                ),
                size = Size(size.width, topShadowH),
            )
            val slotW = size.width * 0.48f
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.16f),
                topLeft = Offset((size.width - slotW) / 2f, size.height - 6.dp.toPx()),
                size = Size(slotW, 3.dp.toPx()),
                cornerRadius = CornerRadius(1.5.dp.toPx()),
            )
        }

        val camDist = with(density) { 12.dp.toPx() * 8f }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(y = ejectOffset)
                .graphicsLayer {
                    rotationY = flipDeg
                    cameraDistance = camDist
                },
            contentAlignment = Alignment.Center,
        ) {
            if (flipDeg <= 90f) {
                CassetteView(
                    skin = skin,
                    fonts = fonts,
                    song = song,
                    artworkUrl = artworkUrl,
                    sourceBadge = sourceBadge,
                    position = position,
                    durationMs = durationMs,
                    reelAngleRad = reelAngleRad,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationY = 180f },
                ) {
                    CaseView(
                        skin = skin,
                        fonts = fonts,
                        song = song,
                        artworkUrl = artworkUrl,
                        durationMs = durationMs,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }

        // Small accessible flip indicator in the bottom-right corner of the bay
        IconButton(
            onClick = onToggleFlip,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(OpenDeckMetrics.minTouchTarget),
        ) {
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.24f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.SwapHoriz,
                    contentDescription = if (showCase) "Show cassette" else "Show album cover",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/** Authentic mechanical audio cassette rendered procedurally with Canvas + OpenDeck fonts. */
@Composable
internal fun CassetteView(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    artworkUrl: String?,
    sourceBadge: String,
    position: PlaybackPosition,
    durationMs: Long,
    reelAngleRad: () -> Float,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val isDesktop = LocalIsDesktopLayout.current
        val portraitBay = maxHeight > maxWidth
        if (portraitBay) {
            val desktopBoxModifier = if (isDesktop) {
                val (fittedW, fittedH) = fitAspectBox(maxWidth.value, maxHeight.value, 1f / 1.56f)
                Modifier.size(fittedW.dp, fittedH.dp)
            } else {
                Modifier
            }
            CassetteBodyHorizontal(
                skin = skin,
                fonts = fonts,
                song = song,
                artworkUrl = artworkUrl,
                sourceBadge = sourceBadge,
                position = position,
                durationMs = durationMs,
                reelAngleRad = reelAngleRad,
                modifier = desktopBoxModifier
                    .layout { measurable, constraints ->
                        val swapped = Constraints(
                            minWidth = constraints.minHeight,
                            maxWidth = constraints.maxHeight,
                            minHeight = constraints.minWidth,
                            maxHeight = constraints.maxWidth,
                        )
                        val placeable = measurable.measure(swapped)
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            val cx = (constraints.maxWidth - placeable.width) / 2
                            val cy = (constraints.maxHeight - placeable.height) / 2
                            placeable.placeWithLayer(cx, cy) {
                                rotationZ = 90f
                            }
                        }
                    },
            )
        } else {
            val horizontalModifier = if (isDesktop) {
                val (fittedW, fittedH) = fitAspectBox(maxWidth.value, maxHeight.value, 1.56f)
                Modifier.size(fittedW.dp, fittedH.dp)
            } else {
                Modifier.fillMaxSize()
            }
            CassetteBodyHorizontal(
                skin = skin,
                fonts = fonts,
                song = song,
                artworkUrl = artworkUrl,
                sourceBadge = sourceBadge,
                position = position,
                durationMs = durationMs,
                reelAngleRad = reelAngleRad,
                modifier = horizontalModifier,
            )
        }
    }
}

@Composable
private fun CassetteBodyHorizontal(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    artworkUrl: String?,
    sourceBadge: String,
    position: PlaybackPosition,
    durationMs: Long,
    reelAngleRad: () -> Float,
    modifier: Modifier = Modifier,
) {
    val shellColor = skin.colors.shellBg.toComposeColor()
    val shellDark = lerp(shellColor, Color.Black, 0.24f)
    val shellHighlight = lerp(shellColor, Color.White, 0.16f)
    val labelColor = skin.colors.labelBg.toComposeColor()
    val stripColor = skin.colors.labelStrip.toComposeColor()
    val stripeColor = skin.colors.labelStripe.toComposeColor()
    val accentColor = skin.colors.accent.toComposeColor()
    val labelInk = Color(DeckColorContrast.contrastInkFor(skin.colors.labelBg))
    val mutedLabelInk = lerp(labelInk, labelColor, 0.35f)
    val durationText = remember(durationMs) { formatDeckDuration(durationMs) }

    Box(
        modifier = modifier
            .shadow(4.dp, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.verticalGradient(listOf(shellHighlight, shellColor, shellDark)),
            )
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
            .border(1.6.dp, Color.Black.copy(alpha = 0.32f), RoundedCornerShape(10.dp)),
    ) {
        // Outer shell molding & 5 screws & bottom tape bridge
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val inset = 5.dp.toPx()

            // Outer recessed perimeter groove
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.18f),
                topLeft = Offset(inset, inset),
                size = Size(w - inset * 2f, h - inset * 2f),
                cornerRadius = CornerRadius(7.dp.toPx()),
                style = Stroke(width = 1.dp.toPx()),
            )

            // 5 metallic Phillips screws (4 corners + bottom bridge center)
            val screwR = 3.2.dp.toPx()
            val screws = listOf(
                Offset(11.dp.toPx(), 11.dp.toPx()),
                Offset(w - 11.dp.toPx(), 11.dp.toPx()),
                Offset(11.dp.toPx(), h - 11.dp.toPx()),
                Offset(w - 11.dp.toPx(), h - 11.dp.toPx()),
                Offset(w / 2f, h - 10.dp.toPx()),
            )
            for (c in screws) {
                drawScrewHead(center = c, radius = screwR)
            }

            // Bottom raised tape bridge trapezoid
            val bridgeH = (h * 0.165f).coerceIn(34.dp.toPx(), 54.dp.toPx())
            val bridgeTop = h - bridgeH - 4.dp.toPx()
            val bridgeInsetBottom = w * 0.14f
            val bridgeInsetTop = w * 0.19f
            val bridgePath = Path().apply {
                moveTo(bridgeInsetBottom, h - 4.dp.toPx())
                lineTo(bridgeInsetTop, bridgeTop)
                lineTo(w - bridgeInsetTop, bridgeTop)
                lineTo(w - bridgeInsetBottom, h - 4.dp.toPx())
                close()
            }
            drawPath(bridgePath, color = shellDark)
            drawPath(
                bridgePath,
                color = Color.Black.copy(alpha = 0.34f),
                style = Stroke(width = 1.dp.toPx()),
            )

            // Alignment capstan/pin holes in bridge
            val holeY = h - bridgeH * 0.42f
            val holeOffsets = listOf(0.28f, 0.38f, 0.62f, 0.72f)
            holeOffsets.forEachIndexed { idx, frac ->
                val r = if (idx == 0 || idx == 3) 3.4.dp.toPx() else 2.2.dp.toPx()
                val center = Offset(w * frac, holeY)
                drawCircle(color = Color(0xFF141210), radius = r, center = center)
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 0.7.dp.toPx()),
                )
            }
        }

        // Main cassette label & central window stacked vertically
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 15.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Cassette Paper Label
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.56f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(labelColor)
                    .border(0.8.dp, Color.Black.copy(alpha = 0.22f), RoundedCornerShape(6.dp)),
            ) {
                // Optional faint halftone cover accent strip on left when style == HALFTONE_COVER
                if (skin.labelStyle == DeckLabelStyle.HALFTONE_COVER && !artworkUrl.isNullOrBlank()) {
                    val context = LocalPlatformContext.current
                    AsyncImage(
                        model = playerCoverRequest(context, artworkUrl).build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alpha = 0.16f,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Stripe ornaments per labelStyle
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val lw = size.width
                    val lh = size.height
                    when (skin.labelStyle) {
                        DeckLabelStyle.STRIPED_CLASSIC -> {
                            // Top double accent stripe
                            drawRect(
                                color = stripeColor,
                                topLeft = Offset(0f, lh * 0.10f),
                                size = Size(lw, 5.5.dp.toPx()),
                            )
                            drawRect(
                                color = accentColor,
                                topLeft = Offset(0f, lh * 0.10f + 7.dp.toPx()),
                                size = Size(lw, 3.dp.toPx()),
                            )
                            // Bottom color band
                            drawRect(
                                color = stripColor,
                                topLeft = Offset(0f, lh - 18.dp.toPx()),
                                size = Size(lw, 18.dp.toPx()),
                            )
                        }
                        DeckLabelStyle.CLEAN_STUDIO -> {
                            drawLine(
                                color = accentColor,
                                start = Offset(8.dp.toPx(), lh * 0.16f),
                                end = Offset(lw - 8.dp.toPx(), lh * 0.16f),
                                strokeWidth = 2.dp.toPx(),
                            )
                            drawRect(
                                color = stripColor.copy(alpha = 0.72f),
                                topLeft = Offset(0f, lh - 16.dp.toPx()),
                                size = Size(lw, 16.dp.toPx()),
                            )
                        }
                        DeckLabelStyle.HALFTONE_COVER -> {
                            drawRect(
                                color = accentColor,
                                topLeft = Offset(0f, 0f),
                                size = Size(lw, 4.dp.toPx()),
                            )
                            drawRect(
                                color = stripColor.copy(alpha = 0.85f),
                                topLeft = Offset(0f, lh - 18.dp.toPx()),
                                size = Size(lw, 18.dp.toPx()),
                            )
                        }
                    }

                    // Clean ruled lines belong directly under the text baselines below
                }

                // Side marker & text content
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "SIDE A  \u00B7  C-90",
                            style = fonts.monoChip(
                                size = 7.5.sp,
                                color = mutedLabelInk,
                                letterSpacing = 0.7.sp,
                            ),
                        )
                        Text(
                            text = "A",
                            style = fonts.wordmarkStyle(
                                color = accentColor,
                                fontSize = 15.sp,
                                letterSpacing = 0.sp,
                            ),
                        )
                    }

                    // Handwritten track & artist lines with crisp baselines underneath
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = song.title.ifBlank { "Untitled Track" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = fonts.handwriting(
                                size = 15.5.sp,
                                color = labelInk,
                                weight = FontWeight.Bold,
                            ),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 1.dp)
                                .height(0.8.dp)
                                .background(mutedLabelInk.copy(alpha = 0.25f)),
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = song.artist.ifBlank { "Unknown Artist" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = fonts.handwriting(
                                size = 11.5.sp,
                                color = mutedLabelInk,
                                weight = FontWeight.Medium,
                            ),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 1.dp)
                                .height(0.8.dp)
                                .background(mutedLabelInk.copy(alpha = 0.20f)),
                        )
                    }

                    // Bottom strip footer with source/quality & duration
                    val stripInk = Color(DeckColorContrast.contrastInkFor(skin.colors.labelStrip))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = sourceBadge.uppercase(),
                            maxLines = 1,
                            style = fonts.monoChip(
                                size = 7.5.sp,
                                color = stripInk,
                                letterSpacing = 0.7.sp,
                            ),
                        )
                        Text(
                            text = durationText,
                            maxLines = 1,
                            style = fonts.monoChip(
                                size = 7.5.sp,
                                color = stripInk,
                                letterSpacing = 0.7.sp,
                            ),
                        )
                    }
                }
            }

            Spacer(Modifier.height(7.dp))

            // Central Tape Reel Window (isolated composable so 1Hz playback progress only redraws window)
            TapeReelWindow(
                skin = skin,
                position = position,
                durationMs = durationMs,
                reelAngleRad = reelAngleRad,
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .weight(0.30f),
            )

            Spacer(Modifier.weight(0.14f))
        }
    }
}

@Composable
private fun TapeReelWindow(
    skin: DeckSkin,
    position: PlaybackPosition,
    durationMs: Long,
    reelAngleRad: () -> Float,
    modifier: Modifier = Modifier,
) {
    val windowBg = lerp(skin.colors.bayBg.toComposeColor(), Color.Black, 0.55f)
    val accent = skin.colors.accent.toComposeColor()
    val isDesktop = LocalIsDesktopLayout.current

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(windowBg)
            .border(1.2.dp, Color.Black.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
    ) {
        val w = size.width
        val h = size.height
        val progress = if (durationMs > 0L) {
            (position.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0.25f
        }

        val hubY = h * 0.5f
        val leftCenter = Offset(w * 0.25f, hubY)
        val rightCenter = Offset(w * 0.75f, hubY)
        val hubR = (h * 0.28f).coerceIn(10.dp.toPx(), 18.dp.toPx())
        val minPackR = hubR * 1.25f
        val maxPackR = if (isDesktop) {
            min(h * 0.44f, (rightCenter.x - leftCenter.x) * 0.24f).coerceAtLeast(minPackR + 4.dp.toPx())
        } else {
            (h * 0.85f).coerceAtLeast(minPackR + 6.dp.toPx())
        }

        // Area-conserving tape pack radii: left depletes, right fills
        val minSq = minPackR * minPackR
        val maxSq = maxPackR * maxPackR
        val leftPackR = sqrt((maxSq - progress * (maxSq - minSq)).toDouble()).toFloat()
        val rightPackR = sqrt((minSq + progress * (maxSq - minSq)).toDouble()).toFloat()

        // Magnetic tape ribbon connecting left & right reels
        drawLine(
            color = Color(0xFF281D18),
            start = Offset(leftCenter.x, hubY + leftPackR * 0.72f),
            end = Offset(rightCenter.x, hubY + rightPackR * 0.72f),
            strokeWidth = 2.dp.toPx(),
        )

        // Tape packs (matte dark ferric oxide brown with concentric wind rings)
        drawTapePack(leftCenter, leftPackR, accent)
        drawTapePack(rightCenter, rightPackR, accent)

        // Center viewing oval gap showing ruler tick marks
        val midW = (rightCenter.x - leftCenter.x) * 0.36f
        val midRect = Rect(
            left = w / 2f - midW / 2f,
            top = h * 0.22f,
            right = w / 2f + midW / 2f,
            bottom = h * 0.78f,
        )
        drawRoundRect(
            color = Color(0xFF141210),
            topLeft = midRect.topLeft,
            size = midRect.size,
            cornerRadius = CornerRadius(4.dp.toPx()),
        )
        for (i in 1..5) {
            val tx = midRect.left + (midRect.width * i / 6f)
            drawLine(
                color = Color.White.copy(alpha = 0.22f),
                start = Offset(tx, midRect.bottom - 5.dp.toPx()),
                end = Offset(tx, midRect.bottom - 1.5.dp.toPx()),
                strokeWidth = 0.8.dp.toPx(),
            )
        }

        // Spinning 6-tooth hubs
        val angleDeg = (reelAngleRad() * 180f / PI.toFloat())
        drawCassetteHub(center = leftCenter, radius = hubR, angleDeg = angleDeg, accent = accent)
        drawCassetteHub(center = rightCenter, radius = hubR, angleDeg = angleDeg, accent = accent)

        // Acrylic window gloss sheen
        drawLine(
            color = Color.White.copy(alpha = 0.14f),
            start = Offset(w * 0.08f, 0f),
            end = Offset(w * 0.34f, h),
            strokeWidth = 8.dp.toPx(),
        )
        drawLine(
            color = Color.White.copy(alpha = 0.08f),
            start = Offset(w * 0.22f, 0f),
            end = Offset(w * 0.48f, h),
            strokeWidth = 4.dp.toPx(),
        )
    }
}

private fun DrawScope.drawTapePack(center: Offset, radius: Float, accent: Color) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF1E1410), Color(0xFF31211A), Color(0xFF160E0B)),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
    drawCircle(
        color = accent.copy(alpha = 0.12f),
        radius = radius * 0.78f,
        center = center,
        style = Stroke(width = 0.7.dp.toPx()),
    )
}

private fun DrawScope.drawCassetteHub(
    center: Offset,
    radius: Float,
    angleDeg: Float,
    accent: Color,
) {
    drawCircle(color = Color(0xFFE7E2D8), radius = radius, center = center)
    drawCircle(color = Color(0xFF191715), radius = radius * 0.62f, center = center)

    rotate(degrees = angleDeg, pivot = center) {
        val teeth = 6
        val toothInner = radius * 0.42f
        val toothOuter = radius * 0.66f
        for (i in 0 until teeth) {
            val rad = (i * 2.0 * PI / teeth)
            val cosR = cos(rad).toFloat()
            val sinR = sin(rad).toFloat()
            drawLine(
                color = if (i == 0) accent else Color(0xFFE7E2D8),
                start = Offset(center.x + toothInner * cosR, center.y + toothInner * sinR),
                end = Offset(center.x + toothOuter * cosR, center.y + toothOuter * sinR),
                strokeWidth = 2.0.dp.toPx(),
                cap = StrokeCap.Butt,
            )
        }
    }
}

private fun DrawScope.drawScrewHead(center: Offset, radius: Float) {
    drawCircle(color = Color(0xFF7B7770), radius = radius, center = center)
    drawCircle(
        color = Color.Black.copy(alpha = 0.45f),
        radius = radius,
        center = center,
        style = Stroke(width = 0.6.dp.toPx()),
    )
    val slot = radius * 0.62f
    drawLine(
        color = Color(0xFF282522),
        start = Offset(center.x - slot, center.y - slot * 0.35f),
        end = Offset(center.x + slot, center.y + slot * 0.35f),
        strokeWidth = 0.85.dp.toPx(),
    )
    drawLine(
        color = Color(0xFF282522),
        start = Offset(center.x + slot * 0.35f, center.y - slot),
        end = Offset(center.x - slot * 0.35f, center.y + slot),
        strokeWidth = 0.85.dp.toPx(),
    )
}

/** Clear acrylic jewel case reverse side showing Coil album art and lined J-card notes. */
@Composable
internal fun CaseView(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    artworkUrl: String?,
    durationMs: Long,
    modifier: Modifier = Modifier,
) {
    val spineColor = skin.colors.caseSpine.toComposeColor()
    val spineInk = Color(DeckColorContrast.contrastInkFor(skin.colors.caseSpine))
    val paperBg = skin.colors.paperBg.toComposeColor()
    val paperRule = skin.colors.paperRule.toComposeColor()
    val paperMargin = skin.colors.paperMargin.toComposeColor()
    val paperInk = Color(DeckColorContrast.contrastInkFor(skin.colors.paperBg))
    val mutedPaperInk = lerp(paperInk, paperBg, 0.36f)
    val context = LocalPlatformContext.current
    val resolvedArt = artworkUrl?.takeIf { it.isNotBlank() } ?: song.thumbnailUrl
    val isDesktop = LocalIsDesktopLayout.current

    if (isDesktop) {
        BoxWithConstraints(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            val (fittedW, fittedH) = fitAspectBox(maxWidth.value, maxHeight.value, 1.12f)
            CaseViewCardBody(
                skin = skin,
                fonts = fonts,
                song = song,
                resolvedArt = resolvedArt,
                durationMs = durationMs,
                spineColor = spineColor,
                spineInk = spineInk,
                paperBg = paperBg,
                paperRule = paperRule,
                paperMargin = paperMargin,
                paperInk = paperInk,
                mutedPaperInk = mutedPaperInk,
                context = context,
                modifier = Modifier.size(fittedW.dp, fittedH.dp),
            )
        }
    } else {
        CaseViewCardBody(
            skin = skin,
            fonts = fonts,
            song = song,
            resolvedArt = resolvedArt,
            durationMs = durationMs,
            spineColor = spineColor,
            spineInk = spineInk,
            paperBg = paperBg,
            paperRule = paperRule,
            paperMargin = paperMargin,
            paperInk = paperInk,
            mutedPaperInk = mutedPaperInk,
            context = context,
            modifier = modifier,
        )
    }
}

@Composable
private fun CaseViewCardBody(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    song: Song,
    resolvedArt: String?,
    durationMs: Long,
    spineColor: Color,
    spineInk: Color,
    paperBg: Color,
    paperRule: Color,
    paperMargin: Color,
    paperInk: Color,
    mutedPaperInk: Color,
    context: coil3.PlatformContext,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .shadow(5.dp, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0x28FFFFFF))
            .border(1.4.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
            .border(0.8.dp, Color.Black.copy(alpha = 0.32f), RoundedCornerShape(8.dp)),
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            // Left ribbed clear hinge + colored spine bar with full-height rotated label
            Box(
                modifier = Modifier
                    .width(22.dp)
                    .fillMaxHeight()
                    .background(spineColor)
                    .border(0.6.dp, Color.Black.copy(alpha = 0.28f))
                    .clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                val spineLabel = song.albumName?.takeIf { it.isNotBlank() }
                    ?: "${song.title} \u00B7 ${song.artist}"
                Text(
                    text = spineLabel,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    style = fonts.monoChip(
                        size = 8.sp,
                        color = spineInk,
                        letterSpacing = 0.9.sp,
                    ),
                    modifier = Modifier
                        .padding(vertical = 12.dp)
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(
                                Constraints(
                                    minWidth = 0,
                                    maxWidth = constraints.maxHeight.coerceAtLeast(0),
                                    minHeight = 0,
                                    maxHeight = constraints.maxWidth.coerceAtLeast(0),
                                ),
                            )
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                val cx = (constraints.maxWidth - placeable.width) / 2
                                val cy = (constraints.maxHeight - placeable.height) / 2
                                placeable.placeWithLayer(cx, cy) {
                                    rotationZ = -90f
                                }
                            }
                        },
                )
            }

            // Cover art + Lined J-card insert
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .background(paperBg)
                    .padding(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    skin.colors.accent.toComposeColor(),
                                    skin.colors.accentDeep.toComposeColor(),
                                ),
                            ),
                        )
                        .border(0.8.dp, Color.Black.copy(alpha = 0.18f), RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Album,
                        contentDescription = null,
                        tint = skin.accentIconInk.toComposeColor().copy(alpha = 0.45f),
                        modifier = Modifier.size(56.dp),
                    )
                    if (!resolvedArt.isNullOrBlank()) {
                        AsyncImage(
                            model = playerCoverRequest(context, resolvedArt).build(),
                            contentDescription = "Album cover for ${song.title}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    // Acrylic jewel case diagonal highlight sheen
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val sheen = Path().apply {
                            moveTo(0f, 0f)
                            lineTo(size.width * 0.52f, 0f)
                            lineTo(size.width * 0.18f, size.height)
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(sheen, color = Color.White.copy(alpha = 0.14f))
                    }
                }

                Spacer(Modifier.height(6.dp))

                // Ruled J-card notes strip
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(paperBg)
                        .border(0.6.dp, Color.Black.copy(alpha = 0.14f), RoundedCornerShape(3.dp)),
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawLine(
                            color = paperMargin,
                            start = Offset(14.dp.toPx(), 0f),
                            end = Offset(14.dp.toPx(), size.height),
                            strokeWidth = 0.9.dp.toPx(),
                        )
                        val rows = 3
                        for (i in 1..rows) {
                            val y = size.height * i / (rows + 0.5f)
                            drawLine(
                                color = paperRule,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 0.7.dp.toPx(),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 20.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = song.title.ifBlank { "Untitled Track" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = fonts.handwriting(size = 14.sp, color = paperInk),
                        )
                        Text(
                            text = song.artist.ifBlank { "Unknown Artist" },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = fonts.uiBody(size = 10.5.sp, color = mutedPaperInk),
                        )
                        Text(
                            text = buildString {
                                val alb = song.albumName?.trim().orEmpty()
                                if (alb.isNotEmpty()) append(alb).append(" \u00B7 ")
                                append(formatDeckDuration(durationMs))
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = fonts.monoChip(
                                size = 8.5.sp,
                                color = mutedPaperInk,
                                letterSpacing = 0.5.sp,
                            ),
                        )
                    }
                }
            }
        }

        // Two frosted white acrylic hinge tabs along the left spine edge
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(start = 18.dp, top = 26.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            repeat(2) {
                Box(
                    modifier = Modifier
                        .size(width = 7.dp, height = 22.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.78f))
                        .border(0.6.dp, Color.Black.copy(alpha = 0.2f), RoundedCornerShape(2.dp)),
                )
            }
        }
    }
}

internal fun formatDeckDuration(durationMs: Long): String {
    if (durationMs <= 0L) return "00:00"
    val totalSecs = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSecs / 60L
    val secs = totalSecs % 60L
    return "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
}

// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.opendeck

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.appearance.DeckSkin
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** Speaker grille panel with perforated dots and twin analog VU meters. */
@Composable
internal fun SpeakerPanel(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    leftLevel: () -> Float,
    rightLevel: () -> Float,
    modifier: Modifier = Modifier,
    height: Dp = OpenDeckMetrics.speakerHeight,
) {
    val radius = skin.cornerRadius.dp
    val speakerBg = skin.colors.speakerBg.toComposeColor()
    val dotColor = skin.colors.speakerDots.toComposeColor()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(radius)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = radius.toPx()
            drawRoundRect(
                color = speakerBg,
                cornerRadius = CornerRadius(r, r),
            )
            drawRoundRect(
                color = Color.Black.copy(alpha = 0.14f),
                topLeft = Offset(0.7.dp.toPx(), 0.7.dp.toPx()),
                size = Size(size.width - 1.4.dp.toPx(), size.height - 1.4.dp.toPx()),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(width = 1.4.dp.toPx()),
            )

            val pitch = 9.3.dp.toPx()
            val dotRadius = (4.3.dp.toPx()) / 2f
            val margin = 14.dp.toPx()
            val cols = floor(((size.width - margin) / pitch).toDouble()).toInt().coerceAtLeast(1)
            val rows = floor(((size.height - margin) / pitch).toDouble()).toInt().coerceAtLeast(1)
            val startX = (size.width - (cols - 1) * pitch) / 2f
            val startY = (size.height - (rows - 1) * pitch) / 2f

            for (row in 0 until rows) {
                val y = startY + row * pitch
                for (col in 0 until cols) {
                    val x = startX + col * pitch
                    drawCircle(
                        color = dotColor,
                        radius = dotRadius,
                        center = Offset(x, y),
                    )
                }
            }
        }

        TwinVuMeters(
            skin = skin,
            fonts = fonts,
            leftLevel = leftLevel,
            rightLevel = rightLevel,
        )
    }
}

@Composable
internal fun TwinVuMeters(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    leftLevel: () -> Float,
    rightLevel: () -> Float,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SingleVuMeter(
            skin = skin,
            fonts = fonts,
            level = leftLevel,
            caption = "LEFT",
        )
        Spacer(Modifier.width(OpenDeckMetrics.vuMeterGap))
        SingleVuMeter(
            skin = skin,
            fonts = fonts,
            level = rightLevel,
            caption = "RIGHT",
        )
    }
}

@Composable
internal fun SingleVuMeter(
    skin: DeckSkin,
    fonts: OpenDeckFonts,
    level: () -> Float,
    caption: String,
    modifier: Modifier = Modifier,
) {
    val textMeasurer = rememberTextMeasurer()
    val casingColor = skin.colors.meterCasing.toComposeColor()
    val faceTop = skin.colors.meterFaceTop.toComposeColor()
    val faceBottom = skin.colors.meterFaceBottom.toComposeColor()
    val vuRed = skin.colors.vuRed.toComposeColor()
    val ink = Color(0xFF231F1C)

    val tickLabels = remember(fonts, vuRed) {
        VuConstants.MAJOR_TICKS_VU.map { vu ->
            val label = if (vu > 0) "+${vu.toInt()}" else "${vu.toInt()}"
            val color = if (vu >= 0) vuRed else ink
            vu to textMeasurer.measure(
                text = label,
                style = fonts.monoChip(size = 4.7.sp, color = color, letterSpacing = 0.sp, weight = FontWeight.Bold),
            )
        }
    }
    val vuLayout = remember(fonts) {
        textMeasurer.measure(
            text = "VU",
            style = fonts.uiBody(size = 8.0.sp, color = ink, weight = FontWeight.Bold),
        )
    }
    val capLayout = remember(fonts, caption) {
        textMeasurer.measure(
            text = caption,
            style = fonts.monoChip(
                size = 5.8.sp,
                color = Color.White.copy(alpha = 0.65f),
                letterSpacing = 1.2.sp,
                weight = FontWeight.Bold,
            ),
        )
    }

    Box(
        modifier = modifier
            .size(OpenDeckMetrics.vuMeterWidth, OpenDeckMetrics.vuMeterHeight)
            .semantics { contentDescription = "VU $caption" },
    ) {
        // Static VU casing, dial face, arcs, tick marks & text labels (never redrawn per frame)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val outerCorner = 6.dp.toPx()
            drawRoundRect(
                color = casingColor,
                cornerRadius = CornerRadius(outerCorner, outerCorner),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.14f),
                topLeft = Offset(0.6.dp.toPx(), 0.6.dp.toPx()),
                size = Size(size.width - 1.2.dp.toPx(), size.height - 1.2.dp.toPx()),
                cornerRadius = CornerRadius(outerCorner, outerCorner),
                style = Stroke(width = 0.8.dp.toPx()),
            )

            val faceLeft = 3.5.dp.toPx()
            val faceTopY = 3.5.dp.toPx()
            val faceW = size.width - 7.dp.toPx()
            val faceH = size.height - 13.5.dp.toPx()
            val faceRect = Rect(faceLeft, faceTopY, faceLeft + faceW, faceTopY + faceH)
            val faceCorner = 3.5.dp.toPx()

            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(faceTop, faceBottom),
                    startY = faceRect.top,
                    endY = faceRect.bottom,
                ),
                topLeft = Offset(faceRect.left, faceRect.top),
                size = Size(faceW, faceH),
                cornerRadius = CornerRadius(faceCorner, faceCorner),
            )

            clipRect(
                left = faceRect.left,
                top = faceRect.top,
                right = faceRect.right,
                bottom = faceRect.bottom,
            ) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.18f), Color.Transparent),
                        startY = faceRect.top,
                        endY = faceRect.top + 4.dp.toPx(),
                    ),
                    topLeft = Offset(faceRect.left, faceRect.top),
                    size = Size(faceW, 4.dp.toPx()),
                )

                val pivot = Offset(faceRect.center.x, faceRect.bottom + 24.dp.toPx())
                val arcR = faceH * 1.26f
                val aStartDeg = (VuConstants.vuToAngleRad(-20.0) * 180.0 / PI - 90.0).toFloat()
                val aZeroDeg = (VuConstants.vuToAngleRad(0.0) * 180.0 / PI - 90.0).toFloat()
                val aEndDeg = (VuConstants.vuToAngleRad(3.0) * 180.0 / PI - 90.0).toFloat()

                drawArc(
                    color = ink,
                    startAngle = aStartDeg,
                    sweepAngle = aZeroDeg - aStartDeg,
                    useCenter = false,
                    topLeft = Offset(pivot.x - arcR, pivot.y - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = Stroke(width = 1.05.dp.toPx()),
                )
                drawArc(
                    color = vuRed,
                    startAngle = aZeroDeg,
                    sweepAngle = aEndDeg - aZeroDeg,
                    useCenter = false,
                    topLeft = Offset(pivot.x - arcR, pivot.y - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = Stroke(width = 2.dp.toPx()),
                )

                for ((vu, textLayout) in tickLabels) {
                    val theta = VuConstants.vuToAngleRad(vu) - PI / 2.0
                    val tickColor = if (vu >= 0.0) vuRed else ink
                    val tickWidth = if (vu > 0.0) 1.15.dp.toPx() else 0.95.dp.toPx()
                    val cosT = cos(theta).toFloat()
                    val sinT = sin(theta).toFloat()
                    drawLine(
                        color = tickColor,
                        start = Offset(
                            pivot.x + (arcR - 2.2.dp.toPx()) * cosT,
                            pivot.y + (arcR - 2.2.dp.toPx()) * sinT,
                        ),
                        end = Offset(
                            pivot.x + (arcR + 2.2.dp.toPx()) * cosT,
                            pivot.y + (arcR + 2.2.dp.toPx()) * sinT,
                        ),
                        strokeWidth = tickWidth,
                    )
                    val labelR = arcR + 6.5.dp.toPx()
                    drawText(
                        textLayoutResult = textLayout,
                        topLeft = Offset(
                            pivot.x + labelR * cosT - textLayout.size.width / 2f,
                            pivot.y + labelR * sinT - textLayout.size.height / 2f,
                        ),
                    )
                }

                drawText(
                    textLayoutResult = vuLayout,
                    topLeft = Offset(
                        faceRect.center.x - vuLayout.size.width / 2f,
                        faceRect.bottom - 14.dp.toPx(),
                    ),
                )
            }

            drawText(
                textLayoutResult = capLayout,
                topLeft = Offset(
                    size.width / 2f - capLayout.size.width / 2f,
                    size.height - 9.0.dp.toPx(),
                ),
            )
        }

        // Dynamic needle + pivot dome overlay only
        Canvas(modifier = Modifier.fillMaxSize()) {
            val faceLeft = 3.5.dp.toPx()
            val faceTopY = 3.5.dp.toPx()
            val faceW = size.width - 7.dp.toPx()
            val faceH = size.height - 13.5.dp.toPx()
            val faceRect = Rect(faceLeft, faceTopY, faceLeft + faceW, faceTopY + faceH)

            clipRect(
                left = faceRect.left,
                top = faceRect.top,
                right = faceRect.right,
                bottom = faceRect.bottom,
            ) {
                val pivot = Offset(faceRect.center.x, faceRect.bottom + 24.dp.toPx())
                val needleTheta = VuConstants.normalizedToAngleRad(level().toDouble()) - PI / 2.0
                val tipLen = faceH * 1.48f
                val tip = Offset(
                    pivot.x + tipLen * cos(needleTheta).toFloat(),
                    pivot.y + tipLen * sin(needleTheta).toFloat(),
                )
                val shadowOffset = Offset(0.8.dp.toPx(), 1.0.dp.toPx())
                drawLine(
                    color = Color.Black.copy(alpha = 0.22f),
                    start = pivot + shadowOffset,
                    end = tip + shadowOffset,
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color(0xFF191614),
                    start = pivot,
                    end = tip,
                    strokeWidth = 1.3.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = Color(0xFF231F1D),
                    radius = 6.5.dp.toPx(),
                    center = Offset(faceRect.center.x, faceRect.bottom),
                )
            }
        }
    }
}

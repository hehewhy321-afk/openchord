package com.music.bitchord.ui.icons

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Signature sculpted OpenChord Like emblem (outlined state).
 * Features twin harmonic arcs meeting in a poised cleft and tapering cleanly to a balanced apex.
 */
val OpenChordLikeOutlined: ImageVector by lazy {
    buildOpenChordLikeVector(name = "openchord_like_outlined", filled = false)
}

/**
 * Signature sculpted OpenChord Like emblem (filled state).
 * Matches [OpenChordLikeOutlined]'s silhouette 1:1 for seamless toggle transitions.
 */
val OpenChordLikeFilled: ImageVector by lazy {
    buildOpenChordLikeVector(name = "openchord_like_filled", filled = true)
}

private fun buildOpenChordLikeVector(name: String, filled: Boolean): ImageVector {
    val ink = SolidColor(Color.White)
    return ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = if (filled) ink else null,
            stroke = ink,
            strokeLineWidth = if (filled) 0.65f else 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            // Poised lower apex -> sweeping left flank -> twin harmonic cleft -> right flank -> apex
            moveTo(12f, 20.4f)
            curveTo(11.6f, 20.1f, 3.0f, 14.7f, 3.0f, 8.75f)
            curveTo(3.0f, 5.45f, 5.55f, 3.55f, 8.35f, 3.85f)
            curveTo(10.05f, 4.03f, 11.3f, 5.05f, 12f, 6.45f)
            curveTo(12.7f, 5.05f, 13.95f, 4.03f, 15.65f, 3.85f)
            curveTo(18.45f, 3.55f, 21.0f, 5.45f, 21.0f, 8.75f)
            curveTo(21.0f, 14.7f, 12.4f, 20.1f, 12f, 20.4f)
            close()
        }
        if (!filled) {
            // Subtle inner harmonic glint along the upper-left lobe for OpenChord signature balance
            path(
                stroke = ink,
                strokeLineWidth = 1.35f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6.15f, 8.85f)
                curveTo(6.2f, 7.15f, 7.35f, 6.05f, 8.85f, 6.1f)
            }
        }
    }.build()
}

/**
 * Returns an animated scale multiplier that pops gently with a spring only when [isLiked]
 * transitions (skipping initial composition so scrolling lists stays completely calm).
 */
@Composable
fun rememberLikePopScale(
    isLiked: Boolean,
    enabled: Boolean = true,
): Float {
    var previous by remember { mutableStateOf(isLiked) }
    val scale = remember { Animatable(1f) }
    LaunchedEffect(isLiked, enabled) {
        if (!enabled) {
            previous = isLiked
            scale.snapTo(1f)
            return@LaunchedEffect
        }
        if (isLiked != previous) {
            previous = isLiked
            if (isLiked) {
                scale.animateTo(1.26f, tween(durationMillis = 85))
                scale.animateTo(
                    1f,
                    spring(
                        dampingRatio = 0.44f,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            } else {
                scale.animateTo(0.86f, tween(durationMillis = 70))
                scale.animateTo(
                    1f,
                    spring(
                        dampingRatio = 0.72f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
        }
    }
    return scale.value
}

/**
 * Renders [OpenChordLikeFilled] or [OpenChordLikeOutlined] with an optional spring pop on toggle.
 */
@Composable
fun OpenChordLikeIcon(
    isLiked: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    animateOnToggle: Boolean = true,
) {
    val popScale = rememberLikePopScale(isLiked = isLiked, enabled = animateOnToggle)
    Icon(
        imageVector = if (isLiked) OpenChordLikeFilled else OpenChordLikeOutlined,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.graphicsLayer {
            scaleX = popScale
            scaleY = popScale
        },
    )
}

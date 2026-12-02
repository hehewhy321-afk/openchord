// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.mochy.player

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.size.Size as CoilSize
import coil3.toBitmap
import com.music.bitchord.ui.mochy.resizeArtworkUrl
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.floor

private const val WarpStepsPerSecond = 30f
private const val WarpWakeMillis = 30L
private const val BackdropZoom = 1.6f

private val sharedWarpShader: Any? by lazy {
    if (Build.VERSION.SDK_INT >= 33) {
        runCatching { RuntimeShader(DirectWarpShaderSource) }.getOrNull()
    } else null
}

private fun boxBlurSmall(src: Bitmap, radius: Int = 4): Bitmap {
    val w = src.width.coerceAtLeast(1)
    val h = src.height.coerceAtLeast(1)
    val soft = src.copy(Bitmap.Config.ARGB_8888, true) ?: return src
    val pix = IntArray(w * h)
    val tmp = IntArray(w * h)
    soft.getPixels(pix, 0, w, 0, 0, w, h)
    repeat(2) {
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var a = 0; var r = 0; var g = 0; var b = 0; var n = 0
                for (dx in -radius..radius) {
                    val xx = (x + dx).coerceIn(0, w - 1)
                    val c = pix[row + xx]
                    a += (c ushr 24) and 0xFF
                    r += (c ushr 16) and 0xFF
                    g += (c ushr 8) and 0xFF
                    b += c and 0xFF
                    n++
                }
                tmp[row + x] = ((a / n) shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
            }
        }
        for (x in 0 until w) {
            for (y in 0 until h) {
                var a = 0; var r = 0; var g = 0; var b = 0; var n = 0
                for (dy in -radius..radius) {
                    val yy = (y + dy).coerceIn(0, h - 1)
                    val c = tmp[yy * w + x]
                    a += (c ushr 24) and 0xFF
                    r += (c ushr 16) and 0xFF
                    g += (c ushr 8) and 0xFF
                    b += c and 0xFF
                    n++
                }
                pix[y * w + x] = ((a / n) shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
            }
        }
    }
    soft.setPixels(pix, 0, w, 0, 0, w, h)
    return soft
}

@Composable
internal fun CoverGradientBackdrop(
    thumbnailUrl: String?,
    width: Dp,
    height: Dp,
    animate: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ownTime = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        while (isActive) {
            withInfiniteAnimationFrameNanos { frameTimeNanos ->
                ownTime.floatValue = ((frameTimeNanos / 1_000_000f) * (100f / 100_000f)).mod(100f)
            }
            delay(WarpWakeMillis)
        }
    }
    val step by remember { derivedStateOf { floor(ownTime.floatValue * WarpStepsPerSecond) } }
    val request = remember(context, thumbnailUrl) {
        ImageRequest.Builder(context)
            .data(thumbnailUrl.resizeArtworkUrl(48, 48))
            .allowHardware(false)
            .crossfade(false)
            .size(CoilSize(48, 48))
            .build()
    }
    val shader = sharedWarpShader

    Box(modifier = modifier.background(Color(0xFF141418))) {
        if (shader != null && Build.VERSION.SDK_INT >= 33) {
            val bitmap by produceState<Bitmap?>(null, request) {
                val raw = runCatching { context.imageLoader.execute(request).image?.toBitmap() }.getOrNull()
                value = raw?.let { boxBlurSmall(it, radius = 4) }
            }
            val directWarp = shader as RuntimeShader
            Spacer(
                modifier = Modifier
                    .requiredSize(width, height)
                    .graphicsLayer()
                    .drawWithCache {
                        val picture = bitmap
                        val brush = ShaderBrush(directWarp)
                        val input = picture?.let {
                            BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                                if (Build.VERSION.SDK_INT >= 33) {
                                    filterMode = BitmapShader.FILTER_MODE_LINEAR
                                }
                                setLocalMatrix(
                                    Matrix().apply {
                                        setScale(size.width / it.width, size.height / it.height)
                                    },
                                )
                            }
                        }
                        onDrawBehind {
                            if (input == null) return@onDrawBehind
                            directWarp.setInputShader("image", input)
                            directWarp.setFloatUniform("resolution", size.width, size.height)
                            directWarp.setFloatUniform("time", step / WarpStepsPerSecond)
                            directWarp.setFloatUniform("zoom", BackdropZoom)
                            drawRect(brush = brush)
                        }
                    },
            )
        } else {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .requiredSize(width, height)
                    .graphicsLayer {
                        scaleX = BackdropZoom
                        scaleY = BackdropZoom
                    },
            )
        }

        Box(
            modifier = Modifier
                .requiredSize(width, height)
                .background(Color.Black.copy(alpha = 0.22f)),
        )
    }
}

private const val DirectWarpShaderSource = """
uniform float2 resolution;
uniform float time;
uniform float zoom;
uniform shader image;

half4 main(float2 fragCoord) {
    float2 centre = resolution * 0.5;
    float2 p = centre + (fragCoord - centre) / zoom;
    float2 uv = p / resolution;
    float t = time * 0.5;

    float2 warpOffset = float2(
        sin(uv.y * 3.0 + t) * 0.05 + cos(uv.x * 2.0 - t * 0.6) * 0.04,
        cos(uv.x * 3.0 + t * 0.7) * 0.05 + sin(uv.y * 2.5 + t * 0.9) * 0.04
    );

    return image.eval(p + warpOffset * resolution);
}
"""

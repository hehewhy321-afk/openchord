package com.music.bitchord.ui.audiolab

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp

actual fun Modifier.audioLabBackdropBlur(radiusPx: Float): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || radiusPx <= 0.4f) return this
    return graphicsLayer {
        renderEffect = RenderEffect.createBlurEffect(radiusPx, radiusPx, Shader.TileMode.DECAL).asComposeRenderEffect()
    }
}

@Composable
actual fun AudioLabBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

@Composable
actual fun rememberLabViewportHeightPx(): Float {
    val h = LocalView.current.height.toFloat()
    return if (h > 0f) h else 2400f
}

@Composable
actual fun audioLabStatusTopPadding(): Dp =
    WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

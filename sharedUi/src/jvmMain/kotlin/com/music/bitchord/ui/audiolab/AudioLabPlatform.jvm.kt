package com.music.bitchord.ui.audiolab

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

actual fun Modifier.audioLabBackdropBlur(radiusPx: Float): Modifier = this

@Composable
actual fun AudioLabBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

@Composable
actual fun rememberLabViewportHeightPx(): Float = 2400f

@Composable
actual fun audioLabStatusTopPadding(): Dp = 0.dp

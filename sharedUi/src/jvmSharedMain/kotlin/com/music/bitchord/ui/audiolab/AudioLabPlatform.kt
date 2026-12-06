package com.music.bitchord.ui.audiolab

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/** Platform blur effect for Audio Lab backdrop (Android 12+ DECAL blur; no-op elsewhere). */
expect fun Modifier.audioLabBackdropBlur(radiusPx: Float): Modifier

/** Platform back handler for sub-pages and collapsible selects. */
@Composable
expect fun AudioLabBackHandler(enabled: Boolean, onBack: () -> Unit)

/** Current viewport height in px used for on-screen visibility tracking of animated canvases. */
@Composable
expect fun rememberLabViewportHeightPx(): Float

/** Status bar top padding inside Audio Lab pages. */
@Composable
expect fun audioLabStatusTopPadding(): Dp

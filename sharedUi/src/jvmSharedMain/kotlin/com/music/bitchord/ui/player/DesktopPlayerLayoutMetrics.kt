// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import androidx.compose.runtime.Immutable
import kotlin.math.min

/**
 * Responsive desktop window tier used exclusively when `LocalIsDesktopLayout.current` is true.
 * Tuned around compact (`~960x640`), standard (`1280x800`), and wide (`1600x960`) windows.
 */
enum class DesktopPlayerTier {
    COMPACT,
    STANDARD,
    WIDE,
}

/**
 * Pure-Kotlin sizing, corner radius, and responsive proportion specification for
 * desktop-only player layouts (both Mochy modern styles and OpenDeck hardware decks).
 */
@Immutable
data class DesktopPlayerLayoutSpec(
    val tier: DesktopPlayerTier,
    val useSplitLayout: Boolean,
    val maxContentWidthDp: Float,
    val maxDeckHeightDp: Float,
    val outerHorizontalPaddingDp: Float,
    val outerVerticalPaddingDp: Float,
    val columnGapDp: Float,
    val heroCoverSizeDp: Float,
    val compactArtSizeDp: Float,
    val heroCornerRadiusDp: Float,
    val cardCornerRadiusDp: Float,
    val turntablePlatterMaxDp: Float,
    val speakerPanelHeightDp: Float,
    val compactDeckControlHeightDp: Float,
    val reelMaxRadiusDp: Float,
    val eqHeightDp: Float,
)

/**
 * Resolves the responsive desktop tier for [widthDp] x [heightDp].
 * Short windows (height < 720dp, e.g. 960x640 or ultrawide short panes) stay in [DesktopPlayerTier.COMPACT]
 * so vertical elements never overflow or clip.
 */
fun resolveDesktopPlayerTier(widthDp: Float, heightDp: Float): DesktopPlayerTier = when {
    widthDp < 1100f || heightDp < 720f -> DesktopPlayerTier.COMPACT
    widthDp >= 1440f && heightDp >= 840f -> DesktopPlayerTier.WIDE
    else -> DesktopPlayerTier.STANDARD
}

/**
 * Computes consistent, non-clipping desktop layout proportions for any window size.
 */
fun computeDesktopPlayerLayoutSpec(
    widthDp: Float,
    heightDp: Float,
    userCoverCornerRadiusDp: Float = 12f,
): DesktopPlayerLayoutSpec {
    val safeW = widthDp.coerceAtLeast(320f)
    val safeH = heightDp.coerceAtLeast(320f)
    val tier = resolveDesktopPlayerTier(safeW, safeH)
    val useSplit = safeW >= 740f
    val cornerScale = (userCoverCornerRadiusDp / 12f).coerceIn(0f, 2f)

    return when (tier) {
        DesktopPlayerTier.COMPACT -> {
            val maxW = min(safeW - 32f, 940f).coerceAtLeast(320f)
            val hero = min(safeW * 0.28f, safeH * 0.44f).coerceIn(190f, 276f)
            DesktopPlayerLayoutSpec(
                tier = tier,
                useSplitLayout = useSplit,
                maxContentWidthDp = maxW,
                maxDeckHeightDp = min(safeH - 16f, 620f),
                outerHorizontalPaddingDp = 18f,
                outerVerticalPaddingDp = 10f,
                columnGapDp = 16f,
                heroCoverSizeDp = hero,
                compactArtSizeDp = 96f,
                heroCornerRadiusDp = (18f * cornerScale).coerceIn(0f, 34f),
                cardCornerRadiusDp = (12f * cornerScale).coerceIn(0f, 24f),
                turntablePlatterMaxDp = min(safeW * 0.44f, safeH * 0.68f).coerceIn(240f, 390f),
                speakerPanelHeightDp = 148f,
                compactDeckControlHeightDp = 136f,
                reelMaxRadiusDp = 92f,
                eqHeightDp = 40f,
            )
        }
        DesktopPlayerTier.STANDARD -> {
            val maxW = min(safeW - 48f, 1140f)
            val hero = min(safeW * 0.27f, safeH * 0.46f).coerceIn(250f, 356f)
            DesktopPlayerLayoutSpec(
                tier = tier,
                useSplitLayout = useSplit,
                maxContentWidthDp = maxW,
                maxDeckHeightDp = min(safeH - 28f, 760f),
                outerHorizontalPaddingDp = 26f,
                outerVerticalPaddingDp = 16f,
                columnGapDp = 24f,
                heroCoverSizeDp = hero,
                compactArtSizeDp = 124f,
                heroCornerRadiusDp = (22f * cornerScale).coerceIn(0f, 40f),
                cardCornerRadiusDp = (14f * cornerScale).coerceIn(0f, 28f),
                turntablePlatterMaxDp = min(safeW * 0.44f, safeH * 0.68f).coerceIn(300f, 480f),
                speakerPanelHeightDp = 192f,
                compactDeckControlHeightDp = 162f,
                reelMaxRadiusDp = 114f,
                eqHeightDp = 48f,
            )
        }
        DesktopPlayerTier.WIDE -> {
            val maxW = min(safeW - 64f, 1320f)
            val hero = min(safeW * 0.26f, safeH * 0.46f).coerceIn(300f, 430f)
            DesktopPlayerLayoutSpec(
                tier = tier,
                useSplitLayout = useSplit,
                maxContentWidthDp = maxW,
                maxDeckHeightDp = min(safeH - 36f, 840f),
                outerHorizontalPaddingDp = 34f,
                outerVerticalPaddingDp = 20f,
                columnGapDp = 32f,
                heroCoverSizeDp = hero,
                compactArtSizeDp = 144f,
                heroCornerRadiusDp = (26f * cornerScale).coerceIn(0f, 44f),
                cardCornerRadiusDp = (16f * cornerScale).coerceIn(0f, 32f),
                turntablePlatterMaxDp = min(safeW * 0.44f, safeH * 0.68f).coerceIn(360f, 540f),
                speakerPanelHeightDp = 224f,
                compactDeckControlHeightDp = 180f,
                reelMaxRadiusDp = 132f,
                eqHeightDp = 54f,
            )
        }
    }
}

/**
 * Computes a non-clipping size fitting inside [availWidthDp] x [availHeightDp] while preserving
 * the exact target [aspectRatio] (width / height).
 */
fun fitAspectBox(
    availWidthDp: Float,
    availHeightDp: Float,
    aspectRatio: Float,
): Pair<Float, Float> {
    val safeW = availWidthDp.coerceAtLeast(1f)
    val safeH = availHeightDp.coerceAtLeast(1f)
    val safeRatio = aspectRatio.coerceAtLeast(0.1f)
    val widthFromHeight = safeH * safeRatio
    return if (widthFromHeight <= safeW) {
        widthFromHeight to safeH
    } else {
        safeW to (safeW / safeRatio)
    }
}

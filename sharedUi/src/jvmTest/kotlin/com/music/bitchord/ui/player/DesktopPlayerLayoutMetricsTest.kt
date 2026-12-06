// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopPlayerLayoutMetricsTest {

    @Test
    fun resolveDesktopPlayerTierClassifiesCompactStandardAndWideWindows() {
        assertEquals(DesktopPlayerTier.COMPACT, resolveDesktopPlayerTier(960f, 640f))
        assertEquals(DesktopPlayerTier.COMPACT, resolveDesktopPlayerTier(1024f, 768f))
        // Wide but short windows remain COMPACT so vertical deck modules never clip.
        assertEquals(DesktopPlayerTier.COMPACT, resolveDesktopPlayerTier(1600f, 680f))
        assertEquals(DesktopPlayerTier.STANDARD, resolveDesktopPlayerTier(1280f, 800f))
        assertEquals(DesktopPlayerTier.WIDE, resolveDesktopPlayerTier(1600f, 960f))
    }

    @Test
    fun computeDesktopPlayerLayoutSpecStaysBoundedAcrossWindowSizes() {
        val compact = computeDesktopPlayerLayoutSpec(960f, 640f)
        val standard = computeDesktopPlayerLayoutSpec(1280f, 800f)
        val wide = computeDesktopPlayerLayoutSpec(1600f, 960f)

        assertTrue(compact.useSplitLayout)
        assertTrue(standard.useSplitLayout)
        assertTrue(wide.useSplitLayout)

        assertTrue(compact.maxContentWidthDp <= 940f)
        assertTrue(compact.maxDeckHeightDp < 640f)
        assertTrue(standard.maxContentWidthDp in 1000f..1140f)
        assertTrue(wide.maxContentWidthDp in 1200f..1320f)

        assertTrue(compact.heroCoverSizeDp < standard.heroCoverSizeDp)
        assertTrue(standard.heroCoverSizeDp < wide.heroCoverSizeDp)
        assertTrue(compact.compactArtSizeDp < standard.compactArtSizeDp)
        assertTrue(standard.compactArtSizeDp < wide.compactArtSizeDp)

        assertTrue(compact.compactDeckControlHeightDp in 120f..190f)
        assertTrue(standard.compactDeckControlHeightDp in 140f..190f)
        assertTrue(wide.compactDeckControlHeightDp in 150f..200f)

        assertTrue(compact.reelMaxRadiusDp >= 88f)
        assertTrue(standard.reelMaxRadiusDp > compact.reelMaxRadiusDp)
        assertTrue(wide.reelMaxRadiusDp > standard.reelMaxRadiusDp)
    }

    @Test
    fun desktopCornerRadiusScalesProportionallyAndClampsSafely() {
        val sharp = computeDesktopPlayerLayoutSpec(1280f, 800f, userCoverCornerRadiusDp = 0f)
        val normal = computeDesktopPlayerLayoutSpec(1280f, 800f, userCoverCornerRadiusDp = 12f)
        val rounded = computeDesktopPlayerLayoutSpec(1280f, 800f, userCoverCornerRadiusDp = 24f)

        assertEquals(0f, sharp.heroCornerRadiusDp)
        assertEquals(0f, sharp.cardCornerRadiusDp)
        assertEquals(22f, normal.heroCornerRadiusDp)
        assertEquals(14f, normal.cardCornerRadiusDp)
        assertTrue(rounded.heroCornerRadiusDp <= 40f)
        assertTrue(rounded.cardCornerRadiusDp <= 28f)
        assertTrue(rounded.heroCornerRadiusDp > normal.heroCornerRadiusDp)
    }

    @Test
    fun fitAspectBoxPreservesAspectRatioWithoutHorizontalOrVerticalOverflow() {
        // Tall narrow bay (like MiniDiscSlotBay on desktop landscape)
        val (w1, h1) = fitAspectBox(availWidthDp = 320f, availHeightDp = 640f, aspectRatio = 1.08f)
        assertTrue(w1 <= 320.01f)
        assertTrue(h1 <= 640.01f)
        assertEquals(1.08f, w1 / h1, 0.01f)

        // Wide short bay (like CaseView overlay on 1600x960)
        val (w2, h2) = fitAspectBox(availWidthDp = 1100f, availHeightDp = 500f, aspectRatio = 1.12f)
        assertTrue(w2 <= 1100.01f)
        assertTrue(h2 <= 500.01f)
        assertEquals(1.12f, w2 / h2, 0.01f)

        // Horizontal cassette inside square bay
        val (w3, h3) = fitAspectBox(availWidthDp = 420f, availHeightDp = 420f, aspectRatio = 1.56f)
        assertTrue(w3 <= 420.01f)
        assertTrue(h3 <= 420.01f)
        assertEquals(1.56f, w3 / h3, 0.01f)
    }

    @Test
    fun narrowDesktopWindowDisablesSplitLayoutGracefully() {
        val narrow = computeDesktopPlayerLayoutSpec(680f, 700f)
        assertEquals(DesktopPlayerTier.COMPACT, narrow.tier)
        assertFalse(narrow.useSplitLayout)
    }
}

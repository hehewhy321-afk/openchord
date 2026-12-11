package com.music.bitchord.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfRowDesktopControlsTest {

    @Test
    fun `shelfPageScrollDistancePx pages by 75 percent of viewport width`() {
        assertEquals(750f, shelfPageScrollDistancePx(viewportWidthPx = 1000), 0.01f)
        assertEquals(1f, shelfPageScrollDistancePx(viewportWidthPx = 1), 0.01f)
        assertEquals(0f, shelfPageScrollDistancePx(viewportWidthPx = 0), 0.01f)
        assertEquals(0f, shelfPageScrollDistancePx(viewportWidthPx = -100), 0.01f)
    }

    @Test
    fun `computeShelfWheelDeltaPx handles horizontal touchpad delta, Shift+wheel, and edge controls without hijacking vertical page scroll`() {
        val step = 72f

        // Touchpad / horizontal wheel delta always translates to horizontal shelf scroll.
        assertEquals(144f, computeShelfWheelDeltaPx(2f, 0f, isShiftPressed = false, overEdgeControl = false, stepPx = step), 0.01f)
        assertEquals(-72f, computeShelfWheelDeltaPx(-1f, 0.5f, isShiftPressed = false, overEdgeControl = false, stepPx = step), 0.01f)

        // Shift + vertical wheel translates vertical wheel into horizontal shelf scroll.
        assertEquals(72f, computeShelfWheelDeltaPx(0f, 1f, isShiftPressed = true, overEdgeControl = false, stepPx = step), 0.01f)
        assertEquals(-108f, computeShelfWheelDeltaPx(0f, -1.5f, isShiftPressed = true, overEdgeControl = false, stepPx = step), 0.01f)

        // Vertical wheel over left/right edge controls also scrolls shelf horizontally.
        assertEquals(72f, computeShelfWheelDeltaPx(0f, 1f, isShiftPressed = false, overEdgeControl = true, stepPx = step), 0.01f)

        // Plain vertical wheel over shelf cards must NOT hijack vertical Home/Explore/Library page scrolling.
        assertEquals(0f, computeShelfWheelDeltaPx(0f, 1f, isShiftPressed = false, overEdgeControl = false, stepPx = step), 0.01f)
    }

    @Test
    fun `shouldStartHorizontalDrag requires crossing touchSlop horizontally and beating vertical delta`() {
        val slop = 8f
        assertFalse("Small click jitter must not start drag", shouldStartHorizontalDrag(totalDx = 4f, totalDy = 1f, touchSlop = slop))
        assertFalse("Exact touchSlop is not past threshold", shouldStartHorizontalDrag(totalDx = 8f, totalDy = 0f, touchSlop = slop))
        assertFalse("Mostly vertical drag must not hijack vertical scrolling", shouldStartHorizontalDrag(totalDx = 12f, totalDy = 20f, touchSlop = slop))
        assertTrue("Horizontal drag past touchSlop should pan", shouldStartHorizontalDrag(totalDx = 14f, totalDy = 3f, touchSlop = slop))
        assertTrue("Negative horizontal drag past touchSlop should pan", shouldStartHorizontalDrag(totalDx = -14f, totalDy = -2f, touchSlop = slop))
    }
}

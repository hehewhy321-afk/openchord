// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.screens

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.TopPick
import com.music.bitchord.data.model.TopPickKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class HomeFannedCardDeckTest {

    @Test
    fun `fanned deck is strictly gated off on desktop layout`() {
        assertTrue(shouldShowAndroidHomeFannedDeck(isDesktopLayout = false))
        assertFalse(shouldShowAndroidHomeFannedDeck(isDesktopLayout = true))
    }

    @Test
    fun `fan card transforms are symmetric with 7 degree steps and downward arc`() {
        val center = computeFanCardTransform(0f, 180f)
        assertEquals(1f, center.scale, 0.001f)
        assertEquals(0f, center.rotationZ, 0.001f)
        assertEquals(0f, center.translationXDp, 0.001f)
        assertEquals(0f, center.translationYDp, 0.001f)
        assertEquals(10f, center.zIndex, 0.001f)

        for (step in 1..3) {
            val left = computeFanCardTransform(-step.toFloat(), 180f)
            val right = computeFanCardTransform(step.toFloat(), 180f)

            assertEquals(-step * 7f, left.rotationZ, 0.001f)
            assertEquals(step * 7f, right.rotationZ, 0.001f)
            assertEquals(left.scale, right.scale, 0.001f)
            assertEquals(-left.translationXDp, right.translationXDp, 0.001f)
            assertEquals(left.translationYDp, right.translationYDp, 0.001f)
            assertEquals(left.zIndex, right.zIndex, 0.001f)
            assertTrue(left.scale < center.scale)
            assertTrue(left.translationYDp > center.translationYDp)
            assertTrue(left.zIndex < center.zIndex)
        }
    }

    @Test
    fun `visible fan slots render at most 7 cards ordered back to front`() {
        val slots = visibleFanSlots(count = 10, centerPosition = 0f, cardSizeDp = 180f)
        assertEquals(7, slots.size)
        // Center card is last in draw order so it sits on top of all flanking cards.
        assertEquals(0, slots.last().itemIndex)
        assertEquals(0f, slots.last().relativeOffset, 0.001f)
        // Draw order is monotonic from outermost |offset| inward.
        val absOffsets = slots.map { abs(it.relativeOffset) }
        assertEquals(absOffsets.sortedDescending(), absOffsets)
    }

    @Test
    fun `circular indexing wraps cleanly across boundaries`() {
        assertEquals(0, resolveCenterDeckIndex(0f, 10))
        assertEquals(9, resolveCenterDeckIndex(-1f, 10))
        assertEquals(0, resolveCenterDeckIndex(10f, 10))
        assertEquals(1, resolveCenterDeckIndex(11.2f, 10))

        // Item 0 should be +1 away when centered on item 9 of 10.
        assertEquals(1f, shortestSignedOffset(itemIndex = 0, centerPosition = 9f, count = 10), 0.001f)
        // Item 9 should be -1 away when centered on item 0 of 10.
        assertEquals(-1f, shortestSignedOffset(itemIndex = 9, centerPosition = 0f, count = 10), 0.001f)
    }

    @Test
    fun `deck builder prioritizes art-backed top picks and deduplicates shelf items`() {
        val picks = listOf(
            TopPick(
                kind = TopPickKind.PERSONAL_STATION,
                images = emptyList(), // branded procedural card without cover URL
            ),
            TopPick(
                kind = TopPickKind.LATEST_RELEASE,
                title = "Rock And Roll Night Club",
                subtitle = "2010 • 10 Tracks",
                artistName = "Mac DeMarco",
                images = listOf("https://example.com/mac.jpg"),
                browseId = "MPRE1",
            ),
        )
        val shelves = listOf(
            HomeShelf(
                title = "Quick picks",
                items = listOf(
                    ShelfItem(
                        title = "Rock And Roll Night Club",
                        subtitle = "Mac DeMarco",
                        thumbnailUrl = "https://example.com/mac.jpg",
                        videoId = null,
                        browseId = "MPRE1", // duplicate of TopPick
                    ),
                    ShelfItem(
                        title = "Flower Boy",
                        subtitle = "Album • Tyler, The Creator • 2017",
                        thumbnailUrl = "https://example.com/fb.jpg",
                        videoId = null,
                        browseId = "MPRE2",
                    ),
                    ShelfItem(
                        title = "Missing Art",
                        subtitle = "Artist",
                        thumbnailUrl = null,
                        videoId = "vid0",
                        browseId = null,
                    ),
                ),
            ),
        )

        val deck = buildHomeDeckItems(topPicks = picks, shelves = shelves)
        assertEquals(2, deck.size)
        assertEquals("Rock And Roll Night Club", deck[0].title)
        assertEquals("Mac DeMarco", deck[0].artistLine)
        assertEquals("2010 • 10 Tracks", deck[0].metadataLine)

        assertEquals("Flower Boy", deck[1].title)
        assertEquals("Tyler, The Creator", deck[1].artistLine)
        assertEquals("Album • 2017", deck[1].metadataLine)
    }
}

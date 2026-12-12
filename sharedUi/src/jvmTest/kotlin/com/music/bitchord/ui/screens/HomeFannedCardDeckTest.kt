// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.screens

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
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
        assertEquals(0, slots.last().itemIndex)
        assertEquals(0f, slots.last().relativeOffset, 0.001f)
        val absOffsets = slots.map { abs(it.relativeOffset) }
        assertEquals(absOffsets.sortedDescending(), absOffsets)
    }

    @Test
    fun `circular indexing and transport song wrapping work across boundaries`() {
        assertEquals(0, resolveCenterDeckIndex(0f, 10))
        assertEquals(9, resolveCenterDeckIndex(-1f, 10))
        assertEquals(0, resolveCenterDeckIndex(10f, 10))
        assertEquals(1, resolveCenterDeckIndex(11.2f, 10))

        assertEquals(1f, shortestSignedOffset(itemIndex = 0, centerPosition = 9f, count = 10), 0.001f)
        assertEquals(-1f, shortestSignedOffset(itemIndex = 9, centerPosition = 0f, count = 10), 0.001f)

        assertEquals(9, adjacentDeckPlaybackIndex(currentIndex = 0, delta = -1, count = 10))
        assertEquals(0, adjacentDeckPlaybackIndex(currentIndex = 9, delta = 1, count = 10))
        assertEquals(4, adjacentDeckPlaybackIndex(currentIndex = 3, delta = 1, count = 10))
    }

    @Test
    fun `deck builder keeps only direct playable songs and excludes albums or playlists`() {
        val shelves = listOf(
            HomeShelf(
                title = "Top albums",
                items = listOf(
                    ShelfItem(
                        title = "Rock And Roll Night Club",
                        subtitle = "Album • Mac DeMarco • 2010",
                        thumbnailUrl = "https://example.com/album.jpg",
                        videoId = null,
                        browseId = "MPRE1",
                    ),
                    ShelfItem(
                        title = "Playlist Mix",
                        subtitle = "Playlist",
                        thumbnailUrl = "https://example.com/pl.jpg",
                        videoId = null,
                        browseId = "VLPL1",
                    ),
                ),
            ),
            HomeShelf(
                title = "Quick picks",
                items = listOf(
                    ShelfItem(
                        title = "Salad Days",
                        subtitle = "Mac DeMarco • 2014",
                        thumbnailUrl = "https://example.com/song1.jpg",
                        videoId = "vid1",
                        browseId = null,
                    ),
                    ShelfItem(
                        title = "Salad Days",
                        subtitle = "Mac DeMarco • 2014",
                        thumbnailUrl = "https://example.com/song1.jpg",
                        videoId = "vid1", // duplicate videoId
                        browseId = null,
                    ),
                    ShelfItem(
                        title = "Missing Art",
                        subtitle = "Artist",
                        thumbnailUrl = null,
                        videoId = "vid0",
                        browseId = null,
                    ),
                    ShelfItem(
                        title = "Chamber of Reflection",
                        subtitle = "Song • Mac DeMarco • 2014",
                        thumbnailUrl = "https://example.com/song2.jpg",
                        videoId = "vid2",
                        browseId = null,
                    ),
                ),
            ),
        )

        val deck = buildHomeDeckItems(shelves = shelves)
        assertEquals(2, deck.size)
        assertEquals("vid1", deck[0].videoId)
        assertEquals("Salad Days", deck[0].title)
        assertEquals("Mac DeMarco", deck[0].artistLine)

        assertEquals("vid2", deck[1].videoId)
        assertEquals("Chamber of Reflection", deck[1].title)
        assertEquals("Mac DeMarco", deck[1].artistLine)
    }
}

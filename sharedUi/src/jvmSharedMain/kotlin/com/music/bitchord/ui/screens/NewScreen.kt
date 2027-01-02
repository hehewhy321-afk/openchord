// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PullToRefresh
import com.music.bitchord.ui.components.feedSkeleton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

private enum class NewFilter(val label: String) {
    ALL("All Fresh"),
    VIDEOS("Music Videos"),
    SONGS("Songs"),
    RELEASES("Albums & Drops"),
}

/**
 * Creative Apple Music-inspired **New** discovery tab featuring:
 * - Interactive freshness filter pills (*All Fresh | Music Videos | Songs | Albums & Drops*)
 * - Signature **Drop Roulette · Surprise Spin** frosted card cycling real playable drops
 * - Editorial **Release Bento** magazine showcase grid
 * - Snapping Spotlight Hero Carousel with glass rim borders & editorial badges
 * - Wide 16:9 New Music Videos & Highlights strip
 * - Best New Songs paged 4-row track list + remaining new releases
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewScreen(
    state: UiState<List<HomeShelf>>,
    listState: LazyListState,
    onItemClick: (ShelfItem, HomeShelf) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)? = null,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: PullToRefreshState,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
) {
    var activeFilter by remember { mutableStateOf(NewFilter.ALL) }
    val loadedShelves = (state as? UiState.Success)?.data?.filter { it.items.isNotEmpty() }.orEmpty()

    val roulettePool = remember(loadedShelves) {
        loadedShelves.flatMap { shelf ->
            shelf.items.map { it to shelf }
        }.distinctBy { it.first.videoId ?: it.first.browseId ?: it.first.title }
    }
    val spotlightItems = remember(loadedShelves, activeFilter) {
        val base = when (activeFilter) {
            NewFilter.ALL -> roulettePool
            NewFilter.VIDEOS -> roulettePool.filter { it.first.isVideo || it.second.title.contains("video", ignoreCase = true) }
            NewFilter.SONGS -> roulettePool.filter { it.first.videoId != null }
            NewFilter.RELEASES -> roulettePool.filter { it.first.browseId != null }
        }.ifEmpty { roulettePool }
        base.take(6)
    }
    val bentoItems = remember(loadedShelves, spotlightItems) {
        roulettePool.filterNot { pair -> spotlightItems.take(2).any { it.first == pair.first } }.take(3)
            .ifEmpty { roulettePool.take(3) }
    }
    val videoShelf = remember(loadedShelves) {
        loadedShelves.firstOrNull { shelf ->
            shelf.title.contains("video", ignoreCase = true) ||
                shelf.items.count { it.isVideo } >= 2
        }
    }
    val songsShelf = remember(loadedShelves, videoShelf) {
        loadedShelves.firstOrNull { shelf ->
            shelf !== videoShelf && shelf.items.count { it.videoId != null } >= 4
        }
    }
    val restShelves = remember(loadedShelves, videoShelf, songsShelf, activeFilter) {
        val candidates = loadedShelves.filter { it !== videoShelf && it !== songsShelf }
        when (activeFilter) {
            NewFilter.ALL -> candidates
            NewFilter.VIDEOS -> loadedShelves.filter { it === videoShelf || it.items.any { item -> item.isVideo } }
            NewFilter.SONGS -> loadedShelves.filter { it === songsShelf || it.items.any { item -> item.videoId != null } }
            NewFilter.RELEASES -> candidates.filter { it.items.any { item -> item.browseId != null } }.ifEmpty { candidates }
        }
    }

    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier,
    ) {
        LazyColumn(
            state = listState,
            contentPadding = contentPadding,
            modifier = Modifier.fillMaxSize(),
        ) {
            if (showTitle) {
                item(key = "new_header") {
                    Text(
                        text = "New",
                        style = MaterialTheme.typography.displayLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(
                            start = PAGE_GUTTER,
                            end = PAGE_GUTTER,
                            top = 8.dp,
                            bottom = 10.dp,
                        ),
                    )
                }
            }

            if (state is UiState.Success && loadedShelves.isNotEmpty()) {
                item(key = "new_filter_pills") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = PAGE_GUTTER, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NewFilter.entries.forEach { filter ->
                            val selected = filter == activeFilter
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        },
                                    )
                                    .border(
                                        width = 0.8.dp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
                                        } else {
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                        },
                                        shape = CircleShape,
                                    )
                                    .clickable { activeFilter = filter },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }

            when (state) {
                is UiState.Loading -> {
                    feedSkeleton()
                }
                is UiState.Error -> {
                    item(key = "new_error") {
                        MessageState(
                            message = state.message,
                            actionLabel = "Retry",
                            onAction = onRetry,
                            modifier = Modifier.fillParentMaxHeight(0.6f),
                        )
                    }
                }
                is UiState.Success -> {
                    if (loadedShelves.isEmpty()) {
                        item(key = "new_empty") {
                            MessageState(
                                message = "Nothing new right now. Pull down to refresh.",
                                actionLabel = "Retry",
                                onAction = onRetry,
                                modifier = Modifier.fillParentMaxHeight(0.6f),
                            )
                        }
                    } else {
                        // 1. Snapping Spotlight Hero Carousel with editorial badges & glass rims
                        if (spotlightItems.isNotEmpty()) {
                            item(key = "new_spotlight") {
                                val heroRowState = rememberLazyListState()
                                LazyRow(
                                    state = heroRowState,
                                    flingBehavior = rememberSnapFlingBehavior(heroRowState),
                                    contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(
                                        items = spotlightItems,
                                        key = { (it, _) -> "hero_${activeFilter.name}_${it.videoId ?: it.browseId ?: it.title}" },
                                    ) { (entry, parentShelf) ->
                                        val badge = when {
                                            entry.isVideo -> "VIDEO"
                                            parentShelf.title.contains("trend", ignoreCase = true) -> "TRENDING"
                                            else -> "NEW DROP"
                                        }
                                        NewSpotlightCard(
                                            eyebrow = parentShelf.title.uppercase(),
                                            badge = badge,
                                            item = entry,
                                            onClick = { onItemClick(entry, parentShelf) },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(22.dp))
                            }
                        }

                        // 2. Signature Drop Roulette · Surprise Spin interactive card
                        if (roulettePool.size >= 2) {
                            item(key = "new_drop_roulette") {
                                DropRouletteCard(
                                    pool = roulettePool,
                                    onPlayDrop = onItemClick,
                                    modifier = Modifier.padding(horizontal = PAGE_GUTTER),
                                )
                                Spacer(Modifier.height(24.dp))
                            }
                        }

                        // 3. Editorial Release Bento Magazine Grid
                        if ((activeFilter == NewFilter.ALL || activeFilter == NewFilter.RELEASES) && bentoItems.size >= 3) {
                            item(key = "new_release_bento") {
                                NewSectionHeader(title = "Release Bento")
                                ReleaseBentoGrid(
                                    items = bentoItems,
                                    onItemClick = onItemClick,
                                    modifier = Modifier.padding(horizontal = PAGE_GUTTER),
                                )
                                Spacer(Modifier.height(24.dp))
                            }
                        }

                        // 4. New Music Videos & Highlights (16:9 widescreen strip)
                        if (videoShelf != null && (activeFilter == NewFilter.ALL || activeFilter == NewFilter.VIDEOS)) {
                            item(key = "new_videos") {
                                NewSectionHeader(title = videoShelf.title)
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    items(
                                        items = videoShelf.items.take(12),
                                        key = { "vid_${it.videoId ?: it.browseId ?: it.title}" },
                                    ) { entry ->
                                        NewVideoCard(
                                            item = entry,
                                            onClick = { onItemClick(entry, videoShelf) },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(26.dp))
                            }
                        }

                        // 5. Best New Songs (paged 4-row horizontal song list)
                        if (songsShelf != null && (activeFilter == NewFilter.ALL || activeFilter == NewFilter.SONGS)) {
                            item(key = "new_songs") {
                                NewSectionHeader(title = songsShelf.title)
                                val pages = remember(songsShelf.items) {
                                    songsShelf.items.filter { it.videoId != null }.take(16).chunked(4)
                                }
                                val songsRowState = rememberLazyListState()
                                LazyRow(
                                    state = songsRowState,
                                    flingBehavior = rememberSnapFlingBehavior(songsRowState),
                                    contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    items(pages.size, key = { "page_$it" }) { pageIdx ->
                                        Column(
                                            modifier = Modifier.width(304.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            pages[pageIdx].forEach { track ->
                                                NewTrackRow(
                                                    item = track,
                                                    onClick = { onItemClick(track, songsShelf) },
                                                    onMoreClick = onItemLongPress?.let { cb -> { cb(track) } },
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(Modifier.height(26.dp))
                            }
                        }

                        // 6. Remaining New Releases & Trending shelves
                        items(
                            items = restShelves,
                            key = { "shelf_${activeFilter.name}_${it.title}" },
                        ) { shelf ->
                            NewSectionHeader(title = shelf.title)
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(
                                    items = shelf.items.take(14),
                                    key = { "card_${shelf.title}_${it.videoId ?: it.browseId ?: it.title}" },
                                ) { entry ->
                                    NewSquareReleaseCard(
                                        item = entry,
                                        onClick = { onItemClick(entry, shelf) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DropRouletteCard(
    pool: List<Pair<ShelfItem, HomeShelf>>,
    onPlayDrop: (ShelfItem, HomeShelf) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedIdx by remember(pool.size) { mutableIntStateOf(0) }
    var spinTargetDeg by remember { mutableFloatStateOf(0f) }
    var spinning by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val spinDeg by animateFloatAsState(
        targetValue = spinTargetDeg,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "rouletteSpinDeg",
    )
    val currentPair = pool.getOrElse(selectedIdx) { pool.first() }
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        primary.copy(alpha = 0.20f),
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                        tertiary.copy(alpha = 0.16f),
                    ),
                ),
            )
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.34f),
                        primary.copy(alpha = 0.36f),
                        Color.White.copy(alpha = 0.12f),
                    ),
                ),
                shape = RoundedCornerShape(20.dp),
            )
            .padding(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "DROP ROULETTE",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = primary,
                    )
                }
                Text(
                    text = "Surprise Spin",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedContent(
                targetState = currentPair,
                label = "rouletteDropContent",
            ) { (item, shelf) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = !spinning) { onPlayDrop(item, shelf) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(60.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    ) {
                        AsyncImage(
                            model = item.thumbnailUrl?.artworkAt(240),
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.subtitle?.takeIf { it.isNotBlank() } ?: shelf.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    onClick = { onPlayDrop(currentPair.first, currentPair.second) },
                    enabled = !spinning,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Play Drop",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
                Surface(
                    onClick = {
                        if (spinning || pool.size < 2) return@Surface
                        spinning = true
                        spinTargetDeg += 720f
                        scope.launch {
                            val finalIdx = generateSequence { Random.nextInt(pool.size) }
                                .first { it != selectedIdx }
                            val ticks = 6
                            repeat(ticks) { step ->
                                selectedIdx = Random.nextInt(pool.size)
                                delay(55L + step * 18L)
                            }
                            selectedIdx = finalIdx
                            spinning = false
                        }
                    },
                    enabled = !spinning,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                    border = BorderStroke(
                        width = 0.9.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Casino,
                            contentDescription = "Spin",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = spinDeg },
                        )
                        Text(
                            text = if (spinning) "Spinning…" else "Spin",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseBentoGrid(
    items: List<Pair<ShelfItem, HomeShelf>>,
    onItemClick: (ShelfItem, HomeShelf) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hero = items[0]
    val topRight = items[1]
    val bottomRight = items[2]

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(212.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Left tall hero tile
        Box(
            modifier = Modifier
                .weight(1.15f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(18.dp))
                .border(0.8.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(18.dp))
                .clickable { onItemClick(hero.first, hero.second) },
        ) {
            AsyncImage(
                model = hero.first.thumbnailUrl?.artworkAt(544),
                contentDescription = hero.first.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.14f),
                            0.55f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.84f),
                        ),
                    ),
            )
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.56f),
                border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.35f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
            ) {
                Text(
                    text = "FEATURED DROP",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = hero.first.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    hero.first.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                        Text(
                            text = sub,
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.24f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Right stacked compact tiles
        Column(
            modifier = Modifier
                .weight(0.95f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            listOf(topRight, bottomRight).forEach { (entry, shelf) ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                        .clickable { onItemClick(entry, shelf) },
                ) {
                    AsyncImage(
                        model = entry.thumbnailUrl?.artworkAt(360),
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.80f),
                                ),
                            ),
                    )
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = entry.title,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            imageVector = Icons.Rounded.Album,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.82f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NewSectionHeader(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun NewSpotlightCard(
    eyebrow: String,
    badge: String,
    item: ShelfItem,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(316.dp)
            .clickable(onClick = onClick),
    ) {
        Text(
            text = eyebrow,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!item.subtitle.isNullOrBlank()) {
            Text(
                text = item.subtitle.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(RoundedCornerShape(16.dp))
                .border(0.8.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                .background(Color(0xFF14151C)),
        ) {
            AsyncImage(
                model = item.thumbnailUrl?.artworkAt(720),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.55f to Color.Black.copy(alpha = 0.16f),
                            1f to Color.Black.copy(alpha = 0.78f),
                        ),
                    ),
            )
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.52f),
                border = BorderStroke(0.6.dp, Color.White.copy(alpha = 0.34f)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp),
            ) {
                Text(
                    text = badge,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                )
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!item.subtitle.isNullOrBlank()) {
                        Text(
                            text = item.subtitle.orEmpty(),
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.24f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun NewVideoCard(
    item: ShelfItem,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(214.dp)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            AsyncImage(
                model = item.thumbnailUrl?.artworkAt(544),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .size(28.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.56f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!item.subtitle.isNullOrBlank()) {
            Text(
                text = item.subtitle.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NewTrackRow(
    item: ShelfItem,
    onClick: () -> Unit,
    onMoreClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = item.thumbnailUrl?.artworkAt(180),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!item.subtitle.isNullOrBlank()) {
                Text(
                    text = item.subtitle.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onMoreClick != null) {
            IconButton(onClick = onMoreClick, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun NewSquareReleaseCard(
    item: ShelfItem,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(152.dp)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = item.thumbnailUrl?.artworkAt(360),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(152.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (!item.subtitle.isNullOrBlank()) {
            Text(
                text = item.subtitle.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

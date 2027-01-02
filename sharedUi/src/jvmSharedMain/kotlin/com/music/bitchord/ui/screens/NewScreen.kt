// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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

/**
 * Apple Music-inspired **New** discovery tab replacing Explore:
 * - Snapping Spotlight / Featured Announcement hero carousel
 * - Wide 16:9 New Music Videos & Highlights strip
 * - Best New Songs paged 4-row track list
 * - Remaining new releases, albums & trending shelves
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
    val loadedShelves = (state as? UiState.Success)?.data?.filter { it.items.isNotEmpty() }.orEmpty()
    val spotlightItems = remember(loadedShelves) {
        loadedShelves.flatMap { shelf ->
            shelf.items.take(2).map { item -> item to shelf }
        }.distinctBy { it.first.videoId ?: it.first.browseId ?: it.first.title }.take(6)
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
    val restShelves = remember(loadedShelves, videoShelf, songsShelf) {
        loadedShelves.filter { it !== videoShelf && it !== songsShelf }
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
                            bottom = 14.dp,
                        ),
                    )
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

                        // 1. Snapping Spotlight Hero Carousel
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
                                        key = { (it, _) -> "hero_${it.videoId ?: it.browseId ?: it.title}" },
                                    ) { (entry, parentShelf) ->
                                        NewSpotlightCard(
                                            eyebrow = parentShelf.title.uppercase(),
                                            item = entry,
                                            onClick = { onItemClick(entry, parentShelf) },
                                        )
                                    }
                                }
                                Spacer(Modifier.height(26.dp))
                            }
                        }

                        // 2. New Music Videos & Highlights (16:9 widescreen strip)
                        if (videoShelf != null) {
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

                        // 3. Best New Songs (paged 4-row horizontal song list)
                        if (songsShelf != null) {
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

                        // 4. Remaining New Releases & Trending shelves
                        items(
                            items = restShelves,
                            key = { "shelf_${it.title}" },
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

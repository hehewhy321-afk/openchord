// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.TopPick
import com.music.bitchord.data.model.TopPickKind
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.spotify_logo
import com.music.bitchord.ui.components.ShimmerBox
import com.music.bitchord.ui.components.contextClick
import com.music.bitchord.ui.components.coverCornerShape
import com.music.bitchord.ui.components.longPressMenuClickable
import com.music.bitchord.ui.icons.BitChordIcons
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

private const val MAX_DECK_ITEMS = 12
private const val FAN_RADIUS = 3
private const val FAN_VISIBLE_CUTOFF = 3.35f
private const val FAN_ROTATION_STEP_DEG = 7f
private val SUBTITLE_TYPE_TOKENS = setOf("song", "single", "album", "ep", "playlist", "chart", "video")

@Immutable
internal data class HomeDeckItem(
    val key: String,
    val title: String,
    val artistLine: String,
    val metadataLine: String,
    val thumbnailUrl: String?,
    val topPick: TopPick? = null,
    val shelfItem: ShelfItem? = null,
    val shelfTitle: String = "",
)

@Immutable
internal data class FanCardTransform(
    val scale: Float,
    val rotationZ: Float,
    val translationXDp: Float,
    val translationYDp: Float,
    val zIndex: Float,
    val alpha: Float,
)

@Immutable
internal data class FanCardSlot(
    val itemIndex: Int,
    val relativeOffset: Float,
    val transform: FanCardTransform,
)

/**
 * Gates the top fanned 3D card deck strictly to non-desktop layouts (Android),
 * keeping the Desktop Home layout untouched.
 */
internal fun shouldShowAndroidHomeFannedDeck(isDesktopLayout: Boolean): Boolean = !isDesktopLayout

/**
 * Builds the deck feed from top Home picks and shelf albums/tracks with artwork,
 * deduplicated so every fanned card is distinct.
 */
internal fun buildHomeDeckItems(
    topPicks: List<TopPick>?,
    shelves: List<HomeShelf>,
    maxItems: Int = MAX_DECK_ITEMS,
): List<HomeDeckItem> {
    if (maxItems <= 0) return emptyList()
    val result = ArrayList<HomeDeckItem>(maxItems)
    val seenKeys = HashSet<String>()

    topPicks.orEmpty().forEachIndexed { index, pick ->
        if (result.size >= maxItems) return result
        val thumb = pick.images.firstOrNull()?.takeIf { it.isNotBlank() } ?: return@forEachIndexed
        val dedupeKey = pick.browseId ?: pick.watch?.playlistId ?: "${pick.kind}:${pick.title}:${pick.artistName}"
        if (!seenKeys.add(dedupeKey)) return@forEachIndexed

        val displayTitle = when {
            pick.title.isNotBlank() -> pick.title
            pick.kind == TopPickKind.ARTIST_AND_SIMILAR && !pick.artistName.isNullOrBlank() ->
                "${pick.artistName} & Similar"
            !pick.artistName.isNullOrBlank() -> pick.artistName!!
            else -> "Top Pick"
        }
        val artistLine = pick.artistName?.takeIf { it.isNotBlank() }
            ?: pick.subtitle.takeIf { it.isNotBlank() }
            ?: "Top Pick"
        val metadataLine = pick.subtitle.takeIf { it.isNotBlank() && it != artistLine }
            ?: topPickMetaLabel(pick.kind)

        result += HomeDeckItem(
            key = "pick:$index:$dedupeKey",
            title = displayTitle,
            artistLine = artistLine,
            metadataLine = metadataLine,
            thumbnailUrl = thumb,
            topPick = pick,
        )
    }

    fun appendShelfItems(includeVideos: Boolean) {
        for (shelf in shelves) {
            for (item in shelf.items) {
                if (result.size >= maxItems) return
                if (!includeVideos && item.isVideo) continue
                val thumb = item.thumbnailUrl?.takeIf { it.isNotBlank() } ?: continue
                val dedupeKey = item.videoId ?: item.browseId ?: "${item.title}:${item.subtitle}"
                if (!seenKeys.add(dedupeKey)) continue
                val (artistLine, metadataLine) = parseShelfDeckLines(item.subtitle, shelf.title)
                result += HomeDeckItem(
                    key = "shelf:$dedupeKey",
                    title = item.title,
                    artistLine = artistLine,
                    metadataLine = metadataLine,
                    thumbnailUrl = thumb,
                    shelfItem = item,
                    shelfTitle = shelf.title,
                )
            }
        }
    }

    appendShelfItems(includeVideos = false)
    if (result.size < minOf(7, maxItems)) {
        appendShelfItems(includeVideos = true)
    }
    return result
}

private fun topPickMetaLabel(kind: TopPickKind): String = when (kind) {
    TopPickKind.LATEST_RELEASE -> "New Release"
    TopPickKind.NEW_RELEASE_MIX -> "New Release Mix"
    TopPickKind.FEATURED_ARTIST -> "Featured Artist"
    TopPickKind.ARTIST_AND_SIMILAR -> "Artist Mix"
    TopPickKind.PERSONAL_STATION -> "Personal Station"
    TopPickKind.DISCOVERY_STATION -> "Discovery Station"
    TopPickKind.MOOD -> "Mood Mix"
}

internal fun parseShelfDeckLines(subtitle: String, shelfTitle: String): Pair<String, String> {
    val parts = subtitle
        .split(" • ", " · ")
        .map { it.trim() }
        .filter { it.isNotBlank() }
    if (parts.isEmpty()) {
        return shelfTitle.ifBlank { "OpenChord" } to ""
    }
    if (parts.size == 1) {
        val single = parts.first()
        val meta = shelfTitle.takeIf { it.isNotBlank() && !it.equals(single, ignoreCase = true) }.orEmpty()
        return single to meta
    }
    val firstLower = parts.first().lowercase()
    return if (firstLower in SUBTITLE_TYPE_TOKENS) {
        val artist = parts[1]
        val rest = (listOf(parts[0]) + parts.drop(2)).joinToString(" • ")
        artist to rest
    } else {
        val artist = parts[0]
        val rest = parts.drop(1).joinToString(" • ")
        artist to rest
    }
}

/**
 * Shortest signed circular distance from [centerPosition] to [itemIndex] in `[0, count)`.
 */
internal fun shortestSignedOffset(itemIndex: Int, centerPosition: Float, count: Int): Float {
    if (count <= 0) return 0f
    val mod = ((itemIndex - centerPosition) % count + count) % count
    return if (mod > count / 2f) mod - count else mod
}

/**
 * Maps an unbounded float carousel position to a canonical `0 until count` index.
 */
internal fun resolveCenterDeckIndex(position: Float, count: Int): Int {
    if (count <= 0) return 0
    val rounded = position.roundToInt()
    return ((rounded % count) + count) % count
}

/**
 * Computes symmetric 3D fan card transforms matching a shallow downward arc
 * (`±7°`, `±14°`, `±21°`, progressive scale down, outward X fan, downward Y drop).
 */
internal fun computeFanCardTransform(relativeOffset: Float, cardSizeDp: Float): FanCardTransform {
    val absD = abs(relativeOffset).coerceAtMost(FAN_VISIBLE_CUTOFF)
    val sign = when {
        relativeOffset < 0f -> -1f
        relativeOffset > 0f -> 1f
        else -> 0f
    }
    val scale = (1f - 0.085f * absD).coerceIn(0.68f, 1f)
    val rotationZ = relativeOffset * FAN_ROTATION_STEP_DEG
    val translationXDp = sign * cardSizeDp * (0.255f * absD - 0.014f * absD * absD)
    val translationYDp = absD * absD * 2.1f + absD * 3.8f
    val zIndex = 10f - absD
    val alpha = if (absD > FAN_RADIUS.toFloat()) {
        (1f - (absD - FAN_RADIUS.toFloat()) / (FAN_VISIBLE_CUTOFF - FAN_RADIUS.toFloat())).coerceIn(0f, 1f)
    } else {
        1f
    }
    return FanCardTransform(
        scale = scale,
        rotationZ = rotationZ,
        translationXDp = translationXDp,
        translationYDp = translationYDp,
        zIndex = zIndex,
        alpha = alpha,
    )
}

/**
 * Returns visible card slots ordered back-to-front so outer wings render behind the center card.
 */
internal fun visibleFanSlots(
    count: Int,
    centerPosition: Float,
    cardSizeDp: Float,
): List<FanCardSlot> {
    if (count <= 0) return emptyList()
    return (0 until count)
        .mapNotNull { index ->
            val offset = shortestSignedOffset(index, centerPosition, count)
            if (abs(offset) > FAN_VISIBLE_CUTOFF) return@mapNotNull null
            FanCardSlot(
                itemIndex = index,
                relativeOffset = offset,
                transform = computeFanCardTransform(offset, cardSizeDp),
            )
        }
        .sortedByDescending { abs(it.relativeOffset) }
}

private fun HomeDeckItem.matchesCurrentSong(song: Song?): Boolean {
    song ?: return false
    val item = shelfItem ?: return false
    if (item.videoId != null && item.videoId == song.videoId) return true
    return item.title == song.title && item.subtitle.contains(song.artist, ignoreCase = true)
}

@Composable
internal fun HomeFannedCardDeck(
    items: List<HomeDeckItem>,
    isLoading: Boolean,
    spotifyConnected: Boolean,
    onConnectSpotify: (() -> Unit)?,
    currentSong: Song?,
    isPlaying: Boolean,
    onCardClick: (HomeDeckItem) -> Unit,
    onCardLongPress: ((HomeDeckItem) -> Unit)?,
    onTransportPlayPause: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        if (isLoading) {
            HomeFannedDeckSkeleton(
                spotifyConnected = spotifyConnected,
                onConnectSpotify = onConnectSpotify,
                modifier = modifier,
            )
        }
        return
    }

    val scope = rememberCoroutineScope()
    val positionAnim = remember { Animatable(0f) }
    val itemCount by rememberUpdatedState(items.size)

    // Keep position normalized around valid range when deck size shrinks.
    LaunchedEffect(items.size) {
        if (items.isNotEmpty() && !positionAnim.isRunning) {
            val clamped = resolveCenterDeckIndex(positionAnim.value, items.size).toFloat()
            if (abs(positionAnim.value - clamped) > 0.001f) {
                positionAnim.snapTo(clamped)
            }
        }
    }

    val centerIndex = resolveCenterDeckIndex(positionAnim.value, items.size)
    val activeItem = items[centerIndex]
    val isCenterCurrent = activeItem.matchesCurrentSong(currentSong)
    val isCenterPlaying = isCenterCurrent && isPlaying

    val stepBy: (Int) -> Unit = { delta ->
        if (items.size > 1) {
            val target = positionAnim.value.roundToInt() + delta
            scope.launch {
                positionAnim.animateTo(
                    targetValue = target.toFloat(),
                    animationSpec = spring(
                        dampingRatio = 0.84f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
        }
    }

    val shuffleDeck: () -> Unit = {
        if (items.size > 1) {
            val offset = Random.nextInt(1, items.size)
            val targetIndex = (centerIndex + offset) % items.size
            val targetPosition = positionAnim.value.roundToInt() + offset
            scope.launch {
                positionAnim.animateTo(
                    targetValue = targetPosition.toFloat(),
                    animationSpec = spring(
                        dampingRatio = 0.84f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
            onCardClick(items[targetIndex])
        } else {
            onCardClick(activeItem)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TopActionPill(
            spotifyConnected = spotifyConnected,
            onClick = if (!spotifyConnected && onConnectSpotify != null) {
                onConnectSpotify
            } else {
                shuffleDeck
            },
        )

        Spacer(Modifier.height(18.dp))

        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val cardSize = ((maxWidth - 24.dp) / 2.02f).coerceIn(148.dp, 200.dp)
            val density = LocalDensity.current
            val dragDistancePerCardPx = with(density) { (cardSize * 0.62f).toPx().coerceAtLeast(1f) }
            val slots = visibleFanSlots(
                count = items.size,
                centerPosition = positionAnim.value,
                cardSizeDp = cardSize.value,
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardSize + 40.dp)
                    .pointerInput(items.size, dragDistancePerCardPx) {
                        if (items.size <= 1) return@pointerInput
                        val velocityTracker = VelocityTracker()
                        detectHorizontalDragGestures(
                            onDragStart = {
                                velocityTracker.resetTracking()
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                val nextPos = positionAnim.value - (dragAmount / dragDistancePerCardPx)
                                scope.launch { positionAnim.snapTo(nextPos) }
                            },
                            onDragCancel = {
                                val target = positionAnim.value.roundToInt().toFloat()
                                scope.launch {
                                    positionAnim.animateTo(
                                        targetValue = target,
                                        animationSpec = spring(
                                            dampingRatio = 0.84f,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    )
                                }
                            },
                            onDragEnd = {
                                val vx = velocityTracker.calculateVelocity().x
                                val projected = positionAnim.value - (vx / dragDistancePerCardPx) * 0.22f
                                val snapped = projected.roundToInt().toFloat()
                                scope.launch {
                                    positionAnim.animateTo(
                                        targetValue = snapped,
                                        animationSpec = spring(
                                            dampingRatio = 0.84f,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    )
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.TopCenter,
            ) {
                slots.forEach { slot ->
                    val item = items[slot.itemIndex]
                    val transform = slot.transform
                    val isCenterSlot = abs(slot.relativeOffset) < 0.35f
                    val cardShape = coverCornerShape(24.dp)
                    val elevationDp = if (isCenterSlot) 16.dp else (12f - abs(slot.relativeOffset) * 2.5f).coerceAtLeast(3f).dp

                    FanCoverCard(
                        item = item,
                        cardSize = cardSize,
                        cardShape = cardShape,
                        elevation = elevationDp,
                        transform = transform,
                        onClick = {
                            if (isCenterSlot) {
                                onCardClick(item)
                            } else if (itemCount > 1) {
                                val target = positionAnim.value + slot.relativeOffset
                                scope.launch {
                                    positionAnim.animateTo(
                                        targetValue = target.roundToInt().toFloat(),
                                        animationSpec = spring(
                                            dampingRatio = 0.84f,
                                            stiffness = Spring.StiffnessMediumLow,
                                        ),
                                    )
                                }
                            }
                        },
                        onLongPress = if (isCenterSlot) {
                            onCardLongPress?.let { { it(item) } }
                        } else {
                            null
                        },
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = activeItem.artistLine,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = activeItem.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (activeItem.metadataLine.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = localizeCardSubtitle(activeItem.metadataLine),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        DeckTransportPill(
            isPlaying = isCenterPlaying,
            canCycle = items.size > 1,
            onPrevious = { stepBy(-1) },
            onPlayPause = {
                if (isCenterCurrent && onTransportPlayPause != null) {
                    onTransportPlayPause()
                } else {
                    onCardClick(activeItem)
                }
            },
            onNext = { stepBy(1) },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FanCoverCard(
    item: HomeDeckItem,
    cardSize: Dp,
    cardShape: RoundedCornerShape,
    elevation: Dp,
    transform: FanCardTransform,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
) {
    val density = LocalDensity.current
    val txPx = with(density) { transform.translationXDp.dp.toPx() }
    val tyPx = with(density) { transform.translationYDp.dp.toPx() }
    val elevationPx = with(density) { elevation.toPx() }

    Box(
        modifier = Modifier
            .zIndex(transform.zIndex)
            .size(cardSize)
            .graphicsLayer {
                transformOrigin = TransformOrigin.Center
                scaleX = transform.scale
                scaleY = transform.scale
                rotationZ = transform.rotationZ
                translationX = txPx
                translationY = tyPx
                alpha = transform.alpha
                shadowElevation = elevationPx
                shape = cardShape
                clip = true
            }
            .background(MaterialTheme.colorScheme.surfaceVariant, cardShape)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), cardShape)
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .contextClick(onLongPress),
    ) {
        AsyncImage(
            model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun TopActionPill(
    spotifyConnected: Boolean,
    onClick: () -> Unit,
) {
    val pillColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f)
    val borderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    Row(
        modifier = Modifier
            .shadow(
                elevation = 8.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.10f),
                spotColor = Color.Black.copy(alpha = 0.14f),
            )
            .clip(CircleShape)
            .background(pillColor)
            .border(1.dp, borderColor, CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (!spotifyConnected) {
            Icon(
                painter = painterResource(Res.drawable.spotify_logo),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Connect Spotify",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                maxLines = 1,
            )
        } else {
            Icon(
                imageVector = BitChordIcons.Shuffle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Shuffle Mix",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DeckTransportPill(
    isPlaying: Boolean,
    canCycle: Boolean,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
) {
    val pillColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
    val borderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    val controlTint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (canCycle) 0.56f else 0.26f)
    val ringColor = MaterialTheme.colorScheme.primary

    Row(
        modifier = Modifier
            .shadow(
                elevation = 10.dp,
                shape = CircleShape,
                ambientColor = Color.Black.copy(alpha = 0.12f),
                spotColor = Color.Black.copy(alpha = 0.16f),
            )
            .clip(CircleShape)
            .background(pillColor)
            .border(1.dp, borderColor, CircleShape)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .clickable(enabled = canCycle, onClick = onPrevious),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.FastRewind,
                contentDescription = "Previous",
                tint = controlTint,
                modifier = Modifier.size(22.dp),
            )
        }

        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 2.dp.toPx()
                drawCircle(
                    color = ringColor,
                    radius = (size.minDimension - strokePx) / 2f,
                    style = Stroke(
                        width = strokePx,
                        pathEffect = PathEffect.dashPathEffect(
                            intervals = floatArrayOf(4.dp.toPx(), 4.dp.toPx()),
                            phase = 0f,
                        ),
                    ),
                )
            }
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = ringColor,
                modifier = Modifier.size(22.dp),
            )
        }

        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .clickable(enabled = canCycle, onClick = onNext),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.FastForward,
                contentDescription = "Next",
                tint = controlTint,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun HomeFannedDeckSkeleton(
    spotifyConnected: Boolean,
    onConnectSpotify: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!spotifyConnected && onConnectSpotify != null) {
            TopActionPill(spotifyConnected = false, onClick = onConnectSpotify)
            Spacer(Modifier.height(18.dp))
        }
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.TopCenter,
        ) {
            val cardSize = ((maxWidth - 24.dp) / 2.02f).coerceIn(148.dp, 200.dp)
            val density = LocalDensity.current
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardSize + 36.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                for (offset in listOf(-2f, 2f, -1f, 1f, 0f)) {
                    val t = computeFanCardTransform(offset, cardSize.value)
                    val txPx = with(density) { t.translationXDp.dp.toPx() }
                    val tyPx = with(density) { t.translationYDp.dp.toPx() }
                    val shape = coverCornerShape(24.dp)
                    ShimmerBox(
                        shape = shape,
                        modifier = Modifier
                            .zIndex(t.zIndex)
                            .size(cardSize)
                            .graphicsLayer {
                                scaleX = t.scale
                                scaleY = t.scale
                                rotationZ = t.rotationZ
                                translationX = txPx
                                translationY = tyPx
                            },
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        ShimmerBox(Modifier.width(110.dp).height(14.dp), RoundedCornerShape(4.dp))
        Spacer(Modifier.height(6.dp))
        ShimmerBox(Modifier.width(190.dp).height(20.dp), RoundedCornerShape(6.dp))
        Spacer(Modifier.height(6.dp))
        ShimmerBox(Modifier.width(130.dp).height(14.dp), RoundedCornerShape(4.dp))
    }
}

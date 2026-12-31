package com.music.bitchord.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropUp
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.data.listentogether.PartyKaraokeSync
import com.music.bitchord.data.listentogether.PartyReaction
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.flow.SharedFlow

val LIVE_JAM_EMOJIS: List<String> = listOf("🔥", "❤️", "🎤", "👏", "🤩", "😭", "🕺", "💯")

private data class FloatingEmojiParticle(
    val key: String,
    val emoji: String,
    val by: String,
    val xFraction: Float,
    val swaySeed: Float,
)

/**
 * Animated floating emoji reaction overlay rendered above album art and lyrics
 * during a Listen Together party.
 */
@Composable
fun LiveJamFloatingReactionsOverlay(
    reactions: SharedFlow<PartyReaction>,
    modifier: Modifier = Modifier,
) {
    val particles = remember { mutableStateListOf<FloatingEmojiParticle>() }

    LaunchedEffect(reactions) {
        reactions.collect { event ->
            if (event.emoji.isBlank()) return@collect
            if (particles.size >= 24) {
                particles.removeAt(0)
            }
            particles.add(
                FloatingEmojiParticle(
                    key = event.id.ifBlank { "${event.atMs}_${Random.nextInt()}" },
                    emoji = event.emoji,
                    by = event.by,
                    xFraction = 0.14f + Random.nextFloat() * 0.72f,
                    swaySeed = Random.nextFloat() * 2f * PI.toFloat(),
                ),
            )
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        particles.forEach { particle ->
            FloatingEmojiItem(
                particle = particle,
                containerWidthPx = w,
                containerHeightPx = h,
                onFinished = { particles.removeAll { it.key == particle.key } },
            )
        }
    }
}

@Composable
private fun FloatingEmojiItem(
    particle: FloatingEmojiParticle,
    containerWidthPx: Float,
    containerHeightPx: Float,
    onFinished: () -> Unit,
) {
    val progress = remember(particle.key) { Animatable(0f) }
    LaunchedEffect(particle.key) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 2600, easing = LinearEasing),
        )
        onFinished()
    }

    val p = progress.value
    val scale = when {
        p < 0.14f -> 0.4f + (p / 0.14f) * 0.85f
        p < 0.24f -> 1.25f - ((p - 0.14f) / 0.10f) * 0.25f
        else -> 1f
    }
    val alpha = when {
        p < 0.12f -> p / 0.12f
        p > 0.72f -> ((1f - p) / 0.28f).coerceIn(0f, 1f)
        else -> 1f
    }
    val swayPx = sin(p * 3f * PI.toFloat() + particle.swaySeed) * 28f
    val xPx = particle.xFraction * containerWidthPx + swayPx
    val yPx = containerHeightPx * (0.86f - p * 0.72f)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.graphicsLayer {
            translationX = xPx - 28f
            translationY = yPx - 28f
            scaleX = scale
            scaleY = scale
            this.alpha = alpha
        },
    ) {
        Text(
            text = particle.emoji,
            fontSize = 30.sp,
        )
        if (particle.by.isNotBlank()) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.56f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = particle.by.take(14),
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Translucent quick-reaction emoji pill row for live jam sessions. */
@Composable
fun LiveJamReactionBar(
    onReact: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Color.Black.copy(alpha = 0.34f))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LIVE_JAM_EMOJIS.forEach { emoji ->
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable { onReact(emoji) },
                contentAlignment = Alignment.Center,
            ) {
                Text(text = emoji, fontSize = 18.sp)
            }
        }
    }
}

/** Compact DJ queue upvote pill for upcoming tracks during a live jam. */
@Composable
fun QueueVoteChip(
    count: Int,
    voted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bg = if (voted) {
        MaterialTheme.colorScheme.secondary.copy(alpha = 0.24f)
    } else {
        Color.White.copy(alpha = 0.12f)
    }
    val fg = if (voted) MaterialTheme.colorScheme.secondary else Color.White.copy(alpha = 0.85f)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = Icons.Rounded.ArrowDropUp,
            contentDescription = if (voted) "Remove vote" else "Upvote track",
            tint = fg,
            modifier = Modifier.size(16.dp),
        )
        if (count > 0) {
            Text(
                text = count.toString(),
                color = fg,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** Glowing status badge displayed when the host is broadcasting karaoke lyrics sync. */
@Composable
fun HostKaraokeSyncBanner(
    sync: PartyKaraokeSync,
    modifier: Modifier = Modifier,
) {
    val pct = (sync.vocalLevel.coerceIn(0f, 1f) * 100f).roundToInt()
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xFFFA2D48).copy(alpha = 0.22f),
        modifier = modifier.border(1.dp, Color(0xFFFA2D48).copy(alpha = 0.45f), RoundedCornerShape(999.dp)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = Color(0xFFFF7A8C),
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "Host Karaoke Sync · Vocals $pct%",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardVoice
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.recognition.RecognitionResult
import com.music.bitchord.data.recognition.RecognitionStatus
import com.music.bitchord.recognition.SongRecognitionService
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.coverCornerShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Full-screen live music & voice identification screen.
 * Supports ambient/sung audio fingerprinting plus one-tap voice query dictation.
 */
internal fun recognitionListeningPrompt(elapsedSec: Int): Pair<String, String> = when {
    elapsedSec < 2 -> "Listening closely…" to "Hold near the music — catching the beat"
    elapsedSec < 4 -> "Locking onto the melody…" to "Separating vocals, bass & rhythm"
    elapsedSec < 6 -> "Reading the sonic print…" to "Matching acoustic peaks in real time"
    elapsedSec < 8 -> "Digging through millions of tracks…" to "Almost there — keep it playing"
    else -> "Fine-tuning the match…" to "Double-checking studio & live cuts"
}

@Composable
fun RecognitionScreen(
    repository: YtMusicRepository,
    contentPadding: PaddingValues,
    onPlaySong: (Song) -> Unit,
    onSearchQuery: (String) -> Unit,
    modifier: Modifier = Modifier,
    autoStart: Boolean = false,
    onAutoStartConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by SongRecognitionService.status.collectAsStateWithLifecycle()
    val audioLevel by SongRecognitionService.audioLevel.collectAsStateWithLifecycle()
    val history by SongRecognitionService.history.collectAsStateWithLifecycle()

    var showPermissionDialog by remember { mutableStateOf(false) }
    var elapsedSec by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        SongRecognitionService.loadHistory(context)
    }

    DisposableEffect(Unit) {
        onDispose {
            SongRecognitionService.cancelListening()
        }
    }

    LaunchedEffect(status) {
        if (status is RecognitionStatus.Listening) {
            elapsedSec = 0
            while (true) {
                delay(1_000L)
                elapsedSec++
            }
        }
    }

    fun startIdentification() {
        scope.launch {
            SongRecognitionService.recognizeFromMicrophone(context, repository)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startIdentification()
        } else {
            showPermissionDialog = true
        }
    }

    val voiceSearchLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                onSearchQuery(spoken)
            }
        }
    }

    fun requestOrStartListening() {
        if (status is RecognitionStatus.Listening) {
            SongRecognitionService.cancelListening()
        } else if (SongRecognitionService.hasRecordPermission(context)) {
            startIdentification()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun launchVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak a song, artist, or lyrics")
        }
        runCatching { voiceSearchLauncher.launch(intent) }
    }

    LaunchedEffect(autoStart) {
        if (autoStart) {
            onAutoStartConsumed()
            if (status !is RecognitionStatus.Listening) {
                requestOrStartListening()
            }
        }
    }

    if (showPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDialog = false },
            title = { Text("Microphone permission needed") },
            text = {
                Text("OpenChord uses your microphone briefly to identify playing songs or transcribe voice searches.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermissionDialog = false
                        val appSettings = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        )
                        runCatching { context.startActivity(appSettings) }
                    },
                ) {
                    Text("Open Settings")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "rec:hero") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PAGE_GUTTER, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Listen & Identify",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    FilledTonalButton(
                        onClick = ::launchVoiceSearch,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardVoice,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Voice Search", maxLines = 1)
                    }
                }

                Spacer(Modifier.height(28.dp))

                RecognitionPulseOrb(
                    status = status,
                    audioLevel = audioLevel,
                    onClick = ::requestOrStartListening,
                )

                Spacer(Modifier.height(22.dp))

                AnimatedContent(
                    targetState = status,
                    label = "recognition_result_panel",
                ) { currentStatus ->
                    when (currentStatus) {
                        RecognitionStatus.Ready -> Text(
                            text = "Tap the orb to identify any song playing around you",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        RecognitionStatus.Listening -> {
                            val prompt = recognitionListeningPrompt(elapsedSec)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                AnimatedContent(
                                    targetState = prompt,
                                    label = "recognition_ux_prompt",
                                ) { (headline, detail) ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = headline,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary,
                                            textAlign = TextAlign.Center,
                                        )
                                        Text(
                                            text = detail,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                                Text(
                                    text = "Tap the orb to stop",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                        RecognitionStatus.Processing -> Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Matching audio fingerprint...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        is RecognitionStatus.Success -> RecognizedMatchCard(
                            result = currentStatus.result,
                            song = currentStatus.resolvedSong,
                            onPlay = {
                                val playable = currentStatus.resolvedSong ?: currentStatus.result.toFallbackSong()
                                if (playable != null) {
                                    onPlaySong(playable)
                                } else {
                                    onSearchQuery("${currentStatus.result.title} ${currentStatus.result.artist}")
                                }
                            },
                            onSearch = {
                                onSearchQuery("${currentStatus.result.title} ${currentStatus.result.artist}")
                            },
                            onRetry = ::requestOrStartListening,
                        )
                        is RecognitionStatus.NoMatch -> RecognitionFeedbackCard(
                            title = "No Match Found",
                            message = currentStatus.message.ifBlank { "Hold your phone closer to the music and try again." },
                            onRetry = ::requestOrStartListening,
                        )
                        is RecognitionStatus.Error -> RecognitionFeedbackCard(
                            title = "Couldn't Identify",
                            message = currentStatus.message,
                            onRetry = ::requestOrStartListening,
                        )
                    }
                }
            }
        }

        if (history.isNotEmpty()) {
            item(key = "rec:history-header") {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Recently Identified",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { SongRecognitionService.clearHistory(context) }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear identified history",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            items(
                items = history,
                key = { "${it.historyTrackId}_${it.recognizedAtMs}" },
            ) { item ->
                RecognitionHistoryRow(
                    item = item,
                    onClick = {
                        val fallback = item.toFallbackSong()
                        if (fallback != null) {
                            onPlaySong(fallback)
                        } else {
                            onSearchQuery("${item.title} ${item.artist}")
                        }
                    },
                    onRemove = {
                        SongRecognitionService.deleteHistoryItem(context, item.historyTrackId, item.recognizedAtMs)
                    },
                )
                HorizontalDivider(
                    modifier = Modifier.padding(start = 78.dp, end = PAGE_GUTTER),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                )
            }
        }
    }
}

@Composable
private fun RecognitionPulseOrb(
    status: RecognitionStatus,
    audioLevel: Float,
    onClick: () -> Unit,
) {
    val isListening = status is RecognitionStatus.Listening
    val isProcessing = status is RecognitionStatus.Processing
    val smoothLevel by animateFloatAsState(
        targetValue = if (isListening) audioLevel.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(110),
        label = "rec_audio_level",
    )
    val transition = rememberInfiniteTransition(label = "rec_orb_pulse")
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "rec_orb_phase",
    )
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary

    Box(
        modifier = Modifier
            .size(220.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val baseRadius = size.minDimension * 0.28f
            val boost = if (isListening) (smoothLevel * 22.dp.toPx()) + 8.dp.toPx() * sin(wavePhase) else 0f

            if (isListening || isProcessing) {
                for (ring in 1..3) {
                    val fraction = ((wavePhase / (2f * PI.toFloat())) + ring / 3f) % 1f
                    val radius = baseRadius + fraction * (size.minDimension * 0.21f) + smoothLevel * 12.dp.toPx()
                    drawCircle(
                        color = primary.copy(alpha = (1f - fraction) * (0.28f + smoothLevel * 0.25f)),
                        radius = radius,
                        center = center,
                        style = Stroke(width = 2.5.dp.toPx()),
                    )
                }
            }

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primary.copy(alpha = if (isListening) 0.34f else 0.16f),
                        secondary.copy(alpha = 0.06f),
                        Color.Transparent,
                    ),
                    center = center,
                    radius = baseRadius + boost + 38.dp.toPx(),
                ),
                radius = baseRadius + boost + 38.dp.toPx(),
                center = center,
            )

            drawCircle(
                color = primary,
                radius = baseRadius + (boost * 0.25f),
                center = center,
            )

            if (isListening) {
                // Live reactive vertical bar arc hint inside the outer perimeter
                val barCount = 16
                for (i in 0 until barCount) {
                    val x = center.x + (i - (barCount - 1) / 2f) * 4.5.dp.toPx()
                    val wave = 0.35f + 0.65f * kotlin.math.abs(sin(wavePhase + i * 0.55f))
                    val halfH = (4f + smoothLevel * 14f * wave).dp.toPx()
                    drawLine(
                        color = Color.White.copy(alpha = 0.25f),
                        start = Offset(x, center.y - halfH),
                        end = Offset(x, center.y + halfH),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = when (status) {
                    is RecognitionStatus.Listening -> Icons.Rounded.Stop
                    is RecognitionStatus.Processing -> Icons.Rounded.MusicNote
                    else -> Icons.Rounded.GraphicEq
                },
                contentDescription = if (isListening) "Stop listening" else "Identify song",
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(44.dp),
            )
        }
    }
}

@Composable
private fun RecognizedMatchCard(
    result: RecognitionResult,
    song: Song?,
    onPlay: () -> Unit,
    onSearch: () -> Unit,
    onRetry: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(22.dp)),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val cover = result.coverArtHqUrl ?: result.coverArtUrl ?: song?.thumbnailUrl
            AsyncImage(
                model = cover,
                contentDescription = result.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(164.dp)
                    .clip(coverCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = result.title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = result.artist,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = listOfNotNull(result.album, result.releaseDate, result.genre)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
            if (meta.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onPlay,
                    modifier = Modifier.weight(1f),
                    shape = CircleShape,
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Play Now")
                }
                OutlinedButton(
                    onClick = onSearch,
                    modifier = Modifier.weight(1f),
                    shape = CircleShape,
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Search")
                }
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onRetry) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Listen Again")
            }
        }
    }
}

@Composable
private fun RecognitionFeedbackCard(
    title: String,
    message: String,
    onRetry: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(onClick = onRetry, shape = CircleShape) {
                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Try Again")
            }
        }
    }
}

@Composable
private fun RecognitionHistoryRow(
    item: RecognitionResult,
    onClick: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = PAGE_GUTTER, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = item.coverArtUrl ?: item.coverArtHqUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = item.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onRemove) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove from history",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

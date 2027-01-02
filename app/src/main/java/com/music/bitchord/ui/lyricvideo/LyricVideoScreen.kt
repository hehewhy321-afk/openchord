// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.lyricvideo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.music.bitchord.data.lyrics.LyricMotionStyle
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.roundToInt

/**
 * OpenChord Lyric Video Studio — matches Image 5 faithfully with live 18-style word-by-word
 * animated preview, aspect ratio selector (1:1, 4:5, 9:16, 16:9), line picker, offset controls,
 * and 5-tab floating dock (Lyrics | Cards | Backdrop | Effects | Export).
 */
@Composable
fun LyricVideoScreen(
    song: Song,
    durationMs: Long,
    positionMs: Long,
    preselectedLineTimes: Set<Long> = emptySet(),
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var loading by remember(song.videoId) { mutableStateOf(true) }
    val effectiveDurationMs = remember(durationMs, song.durationMillis()) {
        durationMs.takeIf { it > 0L } ?: song.durationMillis()
    }
    var state by remember(song.videoId) {
        mutableStateOf(
            LyricVideoState(
                song = song,
                allLines = emptyList(),
                selectedIndices = emptySet(),
                songDurationMs = effectiveDurationMs,
                motionStyle = AppSettings.lyricMotionStyle.value,
                lyricsOffsetMs = AppSettings.lyricsOffsetMs.value,
            ),
        )
    }
    var showOffsetSlider by remember { mutableStateOf(false) }
    val linesListState = rememberLazyListState()
    var coverBitmap by remember(song.videoId) { mutableStateOf<Bitmap?>(null) }
    var backdropBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var activeTab by remember { mutableStateOf(LyricVideoTab.LYRICS) }
    var isPlaying by remember { mutableStateOf(true) }
    var clipTimeMs by remember { mutableLongStateOf(0L) }
    var exporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var lastExportedUri by remember { mutableStateOf<Uri?>(null) }

    val imageLoader = remember(context) { ImageLoader(context) }

    LaunchedEffect(song.videoId) {
        loading = true
        val url = song.artworkAt(720) ?: song.thumbnailUrl
        launch(Dispatchers.IO) {
            if (!url.isNullOrBlank()) {
                val bmp = runCatching {
                    val req = ImageRequest.Builder(context).data(url).allowHardware(false).build()
                    imageLoader.execute(req).image?.toBitmap()
                }.getOrNull()
                if (bmp != null) coverBitmap = bmp
            }
        }
        val rawFetched = runCatching {
            LyricsRepository.lyrics(
                videoId = song.videoId,
                title = song.title,
                artist = song.artist,
                durationMs = effectiveDurationMs,
                album = song.albumName,
                sources = AppSettings.lyricsSources.value,
                order = AppSettings.lyricsSourceOrder.value,
                prioritizeSyllableSync = true,
            )?.lines.orEmpty().filter { it.text.isNotBlank() }
        }.getOrDefault(emptyList())
        val fetched = normalizeLyricLinesForVideo(rawFetched, effectiveDurationMs)

        val initialPicked = if (preselectedLineTimes.isNotEmpty()) {
            fetched.mapIndexedNotNull { idx, line -> idx.takeIf { line.timeMs in preselectedLineTimes } }.toSet()
                .ifEmpty {
                    val startIdx = fetched.indexOfLast { positionMs >= it.timeMs }.coerceAtLeast(0)
                    if (fetched.isNotEmpty()) (startIdx until minOf(startIdx + 4, fetched.size)).toSet() else emptySet()
                }
        } else {
            val startIdx = fetched.indexOfLast { positionMs >= it.timeMs }.coerceAtLeast(0)
            if (fetched.isNotEmpty()) (startIdx until minOf(startIdx + 6, fetched.size)).toSet() else emptySet()
        }
        state = state.copy(
            allLines = fetched,
            selectedIndices = initialPicked,
            songDurationMs = effectiveDurationMs,
        )
        clipTimeMs = 0L
        loading = false
        val firstSelected = initialPicked.minOrNull() ?: 0
        if (fetched.isNotEmpty() && firstSelected > 0) {
            runCatching { linesListState.scrollToItem((firstSelected - 1).coerceAtLeast(0)) }
        }
    }

    LaunchedEffect(state.clipDurationMs) {
        val dur = state.clipDurationMs.coerceAtLeast(1_500L)
        if (clipTimeMs >= dur) clipTimeMs = 0L
    }

    // 60fps deterministic preview clock looping the selected lyric range
    LaunchedEffect(isPlaying, state.clipDurationMs) {
        if (!isPlaying) return@LaunchedEffect
        var lastNanos = -1L
        val dur = state.clipDurationMs.coerceAtLeast(1_500L)
        while (true) {
            withFrameNanos { now ->
                if (lastNanos > 0L) {
                    val deltaMs = ((now - lastNanos) / 1_000_000L).coerceIn(0L, 100L)
                    clipTimeMs = (clipTimeMs + deltaMs) % dur
                }
                lastNanos = now
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
            if (bmp != null) {
                backdropBitmap = bmp
                state = state.copy(backdrop = LyricVideoBackdrop.CUSTOM_PHOTO)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0E))
            .statusBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Live Preview + Top-left back button (compact while picking lyrics so the picker breathes)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(if (activeTab == LyricVideoTab.LYRICS) 0.33f else 0.46f)
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (loading) {
                    CircularProgressIndicator(color = Color.White)
                } else {
                    Canvas(
                        modifier = Modifier
                            .aspectRatio(state.aspect.aspect)
                            .clip(RoundedCornerShape(22.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp)),
                    ) {
                        LyricVideoRenderer.renderFrame(
                            canvas = drawContext.canvas.nativeCanvas,
                            width = size.width.toInt(),
                            height = size.height.toInt(),
                            clipTimeMs = clipTimeMs,
                            state = state,
                            coverBitmap = coverBitmap,
                            backdropBitmap = backdropBitmap,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
            }

            // Playback bar (matching Image 5: Pause button + scrubber + time range)
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable { isPlaying = !isPlaying },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.White,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    val dur = state.clipDurationMs.coerceAtLeast(1_500L)
                    Slider(
                        value = (clipTimeMs.toFloat() / dur).coerceIn(0f, 1f),
                        onValueChange = { clipTimeMs = (it * dur).toLong() },
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "${formatMmSs(clipTimeMs)} / ${formatMmSs(state.clipDurationMs)}",
                        color = Color.White,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                    )
                    Text(
                        "${formatMmSs(state.clipStartMs)} to ${formatMmSs(state.clipEndMs)}",
                        color = Color.White.copy(alpha = 0.60f),
                        fontSize = 14.sp,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Aspect ratio selector: 1:1 | 4:5 | 9:16 | 16:9
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                LyricVideoAspect.entries.forEach { aspect ->
                    val selected = state.aspect == aspect
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) Color.White.copy(alpha = 0.24f) else Color.Transparent)
                            .clickable { state = state.copy(aspect = aspect) }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            aspect.label,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp,
                        )
                    }
                }
            }

            Text(
                text = "Your picked lines as a short video, sung word by word over the song.",
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp),
            )

            // Active tab panel (expands generously in LYRICS tab for easy line picking)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(if (activeTab == LyricVideoTab.LYRICS) 0.56f else 0.42f)
                    .padding(horizontal = 18.dp),
            ) {
                when (activeTab) {
                    LyricVideoTab.LYRICS -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Compact single-row offset bar so the lines list gets maximum vertical space
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .padding(horizontal = 10.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Offset ${String.format(Locale.getDefault(), "%+.1fs", state.lyricsOffsetMs / 1_000f)}",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    modifier = Modifier
                                        .clickable { showOffsetSlider = !showOffsetSlider }
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                )
                                Spacer(Modifier.weight(1f))
                                IconButton(
                                    onClick = {
                                        state = state.copy(lyricsOffsetMs = (state.lyricsOffsetMs - 100).coerceIn(-5_000, 5_000))
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) { Text("−", color = Color.White, fontSize = 20.sp) }
                                TextButton(
                                    onClick = { state = state.copy(lyricsOffsetMs = 0) },
                                    modifier = Modifier.heightIn(min = 32.dp),
                                ) {
                                    Text("Reset", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
                                }
                                IconButton(
                                    onClick = {
                                        state = state.copy(lyricsOffsetMs = (state.lyricsOffsetMs + 100).coerceIn(-5_000, 5_000))
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) { Text("+", color = Color.White, fontSize = 20.sp) }
                            }
                            if (showOffsetSlider) {
                                Slider(
                                    value = ((state.lyricsOffsetMs + 5_000) / 10_000f).coerceIn(0f, 1f),
                                    onValueChange = {
                                        val raw = (it * 10_000f - 5_000f)
                                        val snapped = (raw / 100f).roundToInt() * 100
                                        state = state.copy(lyricsOffsetMs = snapped.coerceIn(-5_000, 5_000))
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text("Lines", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(
                                        "${state.selectedIndices.size} of ${state.allLines.size} · ${formatMmSs(state.clipDurationMs)}",
                                        color = Color.White.copy(alpha = 0.60f),
                                        fontSize = 12.sp,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    TextButton(onClick = {
                                        val nextStart = ((state.selectedIndices.maxOrNull() ?: -1) + 1)
                                        if (nextStart in state.allLines.indices) {
                                            val add = (nextStart until minOf(nextStart + 4, state.allLines.size)).toSet()
                                            state = state.copy(selectedIndices = state.selectedIndices + add)
                                        }
                                    }) { Text("+4 lines", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp) }
                                    TextButton(onClick = {
                                        state = state.copy(selectedIndices = state.allLines.indices.toSet())
                                    }) { Text("All", color = Color.White, fontSize = 12.sp) }
                                    TextButton(onClick = {
                                        state = state.copy(selectedIndices = emptySet())
                                        clipTimeMs = 0L
                                    }) { Text("Clear", color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp) }
                                }
                            }
                            LazyColumn(
                                state = linesListState,
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                itemsIndexed(state.allLines) { index, line ->
                                    val picked = index in state.selectedIndices
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (picked) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.04f))
                                            .clickable {
                                                val next = if (picked) state.selectedIndices - index else state.selectedIndices + index
                                                state = state.copy(selectedIndices = next)
                                                clipTimeMs = 0L
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            formatMmSs(line.timeMs),
                                            color = if (picked) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.36f),
                                            fontSize = 11.sp,
                                            modifier = Modifier.width(38.dp),
                                        )
                                        Text(
                                            line.text,
                                            color = if (picked) Color.White else Color.White.copy(alpha = 0.56f),
                                            fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 14.sp,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(if (picked) Color.White else Color.Transparent)
                                                .border(1.2.dp, if (picked) Color.White else Color.White.copy(alpha = 0.32f), CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (picked) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                    LyricVideoTab.CARDS -> {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            LvChipRow(
                                items = LyricVideoCardStyle.entries.map { it.label },
                                selectedIndex = LyricVideoCardStyle.entries.indexOf(state.cardStyle),
                                onSelect = { idx -> state = state.copy(cardStyle = LyricVideoCardStyle.entries[idx]) },
                            )
                            Spacer(Modifier.height(10.dp))
                            LvToggle("Show OpenChord header pill", state.showHeaderPill) { state = state.copy(showHeaderPill = it) }
                            LvToggle("Center lyrics", state.centeredText) { state = state.copy(centeredText = it) }
                            LvToggle("OpenChord watermark", state.showWatermark) { state = state.copy(showWatermark = it) }
                        }
                    }
                    LyricVideoTab.BACKDROP -> {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            LvChipRow(
                                items = LyricVideoBackdrop.entries.map { it.label },
                                selectedIndex = LyricVideoBackdrop.entries.indexOf(state.backdrop),
                                onSelect = { idx ->
                                    val b = LyricVideoBackdrop.entries[idx]
                                    if (b == LyricVideoBackdrop.CUSTOM_PHOTO && backdropBitmap == null) {
                                        photoPicker.launch("image/*")
                                    } else {
                                        state = state.copy(backdrop = b)
                                    }
                                },
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = { photoPicker.launch("image/*") },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.14f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Image, contentDescription = null, tint = Color.White)
                                Spacer(Modifier.width(8.dp))
                                Text("Choose backdrop photo", color = Color.White)
                            }
                            LvSlider("Blur", state.backdropBlur) { state = state.copy(backdropBlur = it) }
                            LvSlider("Dim", state.backdropDim) { state = state.copy(backdropDim = it) }
                        }
                    }
                    LyricVideoTab.EFFECTS -> {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            Text("Motion Style (18)", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
                            Spacer(Modifier.height(6.dp))
                            LvChipRow(
                                items = LyricMotionStyle.entries.map { it.displayName },
                                selectedIndex = LyricMotionStyle.entries.indexOf(state.motionStyle),
                                onSelect = { idx ->
                                    val chosen = LyricMotionStyle.entries[idx]
                                    state = state.copy(motionStyle = chosen)
                                    AppSettings.setLyricMotionStyle(chosen)
                                },
                            )
                            LvSlider("Motion strength", (state.motionStrength / 1.8f).coerceIn(0f, 1f)) {
                                state = state.copy(motionStrength = it * 1.8f)
                            }
                            LvSlider("Text glow", state.textGlow) { state = state.copy(textGlow = it) }
                            LvSlider("Vignette", state.vignette) { state = state.copy(vignette = it) }
                            LvSlider("Film grain", state.filmGrain) { state = state.copy(filmGrain = it) }
                        }
                    }
                    LyricVideoTab.EXPORT -> {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            LvToggle("1080p Full HD", state.export1080p) { state = state.copy(export1080p = it) }
                            LvToggle("60 fps smooth motion", state.export60fps) { state = state.copy(export60fps = it) }
                            if (exporting) {
                                Spacer(Modifier.height(8.dp))
                                Text("Encoding MP4… ${(exportProgress * 100).toInt()}%", color = Color.White)
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(progress = { exportProgress }, modifier = Modifier.fillMaxWidth())
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(
                                enabled = !exporting && state.pickedLines.isNotEmpty(),
                                onClick = {
                                    scope.launch {
                                        exporting = true
                                        exportProgress = 0f
                                        val res = LyricVideoEncoder.exportVideo(
                                            context = context,
                                            state = state,
                                            coverBitmap = coverBitmap,
                                            backdropBitmap = backdropBitmap,
                                            audioUri = song.localUri?.let { Uri.parse(it) },
                                            onProgress = { exportProgress = it },
                                        )
                                        exporting = false
                                        res.onSuccess { uri ->
                                            lastExportedUri = uri
                                            Toast.makeText(context, "Saved to Movies/OpenChord", Toast.LENGTH_SHORT).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, "Export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Save Video to Gallery", fontWeight = FontWeight.Bold)
                            }
                            lastExportedUri?.let { uri ->
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = { scope.launch { LyricVideoEncoder.shareVideoUri(context, uri, song.title) } },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.16f)),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Share Exported Video", color = Color.White)
                                }
                            }
                        }
                    }
                }
            }

            // 5-tab floating bottom dock matching Image 5: Lyrics | Cards | Backdrop | Effects | Export
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.10f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                val tabs = listOf(
                    LyricVideoTab.LYRICS to Icons.Rounded.MusicNote,
                    LyricVideoTab.CARDS to Icons.Rounded.Style,
                    LyricVideoTab.BACKDROP to Icons.Rounded.Image,
                    LyricVideoTab.EFFECTS to Icons.Rounded.AutoAwesome,
                    LyricVideoTab.EXPORT to Icons.Rounded.FileUpload,
                )
                tabs.forEach { (tab, icon) ->
                    val selected = activeTab == tab
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable { activeTab = tab }
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(icon, contentDescription = tab.label, tint = if (selected) Color.White else Color.White.copy(alpha = 0.62f), modifier = Modifier.size(20.dp))
                        Text(tab.label, color = if (selected) Color.White else Color.White.copy(alpha = 0.62f), fontSize = 11.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun LvChipRow(items: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            Text(
                text = label,
                color = if (selected) Color.Black else Color.White.copy(alpha = 0.85f),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(if (selected) Color.White else Color.White.copy(alpha = 0.12f))
                    .clickable { onSelect(idx) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun LvSlider(label: String, value: Float, onValueChange: (Float) -> Unit) {
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color.White.copy(alpha = 0.82f), fontSize = 13.sp)
        Text("${(value * 100).toInt()}%", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
    }
    Slider(value = value.coerceIn(0f, 1f), onValueChange = onValueChange)
}

@Composable
private fun LvToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

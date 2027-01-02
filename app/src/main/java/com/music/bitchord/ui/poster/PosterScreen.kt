// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.poster

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.ImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** OpenChord Poster Studio — 100% offline shareable song poster & animated MP4 creator. */
@Composable
fun PosterScreen(
    seed: Song,
    recent: List<Song>,
    library: List<Song>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedSongs by remember(seed.videoId) { mutableStateOf(listOf(seed)) }
    var design by remember { mutableStateOf(PosterDesign()) }
    var activeTab by remember { mutableStateOf(PosterTab.BACKDROP) }
    var activeCardId by remember(seed.videoId) { mutableStateOf<String?>(seed.videoId) }
    var transforms by remember(seed.videoId) { mutableStateOf(presetTransforms(PosterArrangement.HERO, listOf(seed))) }
    var backdropPhoto by remember { mutableStateOf<Bitmap?>(null) }
    val covers = remember { mutableStateMapOf<String, Bitmap>() }
    var exporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }

    val imageLoader = remember(context) { ImageLoader(context) }
    LaunchedEffect(selectedSongs) {
        selectedSongs.forEach { song ->
            if (covers[song.videoId] == null) {
                val url = song.artworkAt(720) ?: song.thumbnailUrl
                if (!url.isNullOrBlank()) {
                    val bmp = withContext(Dispatchers.IO) {
                        runCatching {
                            val req = ImageRequest.Builder(context)
                                .data(url)
                                .allowHardware(false)
                                .build()
                            imageLoader.execute(req).image?.toBitmap()
                        }.getOrNull()
                    }
                    if (bmp != null) covers[song.videoId] = bmp
                }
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
                backdropPhoto = bmp
                design = design.copy(backdropStyle = PosterBackdropStyle.CUSTOM_PHOTO)
            }
        }
    }

    val candidates = remember(seed, recent, library) {
        (listOf(seed) + recent + library).distinctBy { it.videoId }.take(40)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0E))
            .statusBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = "Poster Studio",
                    color = Color.White,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable { activeTab = PosterTab.EXPORT },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = "Export", tint = Color.Black)
                }
            }

            // Live Interactive Preview
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.52f)
                    .padding(horizontal = 24.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                val coversSnapshot = covers.toMap()
                Canvas(
                    modifier = Modifier
                        .aspectRatio(design.ratio.aspect)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                        .pointerInput(activeCardId, selectedSongs) {
                            detectTransformGestures { _, pan, zoom, rotation ->
                                val targetId = activeCardId ?: selectedSongs.firstOrNull()?.videoId ?: return@detectTransformGestures
                                val cur = transforms[targetId] ?: PosterCardTransform()
                                transforms = transforms + (
                                    targetId to cur.copy(
                                        offsetX = (cur.offsetX + pan.x / size.width.coerceAtLeast(1)).coerceIn(-0.45f, 0.45f),
                                        offsetY = (cur.offsetY + pan.y / size.height.coerceAtLeast(1)).coerceIn(-0.45f, 0.45f),
                                        scale = (cur.scale * zoom).coerceIn(0.45f, 1.55f),
                                        rotationDeg = (cur.rotationDeg + rotation).coerceIn(-45f, 45f),
                                    )
                                    )
                            }
                        },
                ) {
                    PosterRenderer.render(
                        canvas = drawContext.canvas.nativeCanvas,
                        width = size.width.toInt(),
                        height = size.height.toInt(),
                        design = design,
                        songs = selectedSongs,
                        covers = coversSnapshot,
                        transforms = transforms,
                        backdropPhoto = backdropPhoto,
                        activeCardId = null,
                    )
                }
            }

            // Ratio selector pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PosterRatio.entries.forEach { ratio ->
                    val selected = design.ratio == ratio
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) Color.White.copy(alpha = 0.24f) else Color.Transparent)
                            .clickable { design = design.copy(ratio = ratio) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = ratio.label,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.62f),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 13.sp,
                        )
                    }
                }
            }

            // Active tab panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.40f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 18.dp),
            ) {
                when (activeTab) {
                    PosterTab.BACKDROP -> {
                        PosterChipRow(
                            items = PosterBackdropStyle.entries.map { it.label },
                            selectedIndex = PosterBackdropStyle.entries.indexOf(design.backdropStyle),
                            onSelect = { idx ->
                                val style = PosterBackdropStyle.entries[idx]
                                if (style == PosterBackdropStyle.CUSTOM_PHOTO && backdropPhoto == null) {
                                    photoPicker.launch("image/*")
                                } else {
                                    design = design.copy(backdropStyle = style)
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
                            Text(if (backdropPhoto == null) "Pick custom photo" else "Change backdrop photo", color = Color.White)
                        }
                        PosterSlider("Backdrop blur", design.backdropBlur) { design = design.copy(backdropBlur = it) }
                        PosterSlider("Backdrop dim", design.backdropDim) { design = design.copy(backdropDim = it) }
                    }
                    PosterTab.CARDS -> {
                        Text("Layout preset", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        PosterChipRow(
                            items = PosterArrangement.entries.map { it.label },
                            selectedIndex = PosterArrangement.entries.indexOf(design.arrangement),
                            onSelect = { idx ->
                                val arr = PosterArrangement.entries[idx]
                                design = design.copy(arrangement = arr)
                                transforms = presetTransforms(arr, selectedSongs)
                            },
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(
                            onClick = { transforms = presetTransforms(design.arrangement, selectedSongs) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Reset card layout", color = Color.White)
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Songs on poster (${selectedSongs.size}/5)", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        candidates.forEach { song ->
                            val included = selectedSongs.any { it.videoId == song.videoId }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (included) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                                    .clickable {
                                        val next = if (included) {
                                            if (selectedSongs.size > 1) selectedSongs.filterNot { it.videoId == song.videoId } else selectedSongs
                                        } else if (selectedSongs.size < 5) {
                                            selectedSongs + song
                                        } else {
                                            selectedSongs
                                        }
                                        selectedSongs = next
                                        activeCardId = song.videoId
                                        transforms = presetTransforms(design.arrangement, next)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(song.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                    Text(song.artist, color = Color.White.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                                }
                                if (included) Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    PosterTab.STYLE -> {
                        PosterChipRow(
                            items = PosterCardStyle.entries.map { it.label },
                            selectedIndex = PosterCardStyle.entries.indexOf(design.cardStyle),
                            onSelect = { idx -> design = design.copy(cardStyle = PosterCardStyle.entries[idx]) },
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = design.headerText,
                            onValueChange = { design = design.copy(headerText = it.take(40)) },
                            label = { Text("Header caption (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        PosterSlider("Corner radius", design.cornerRadiusFraction * 4f) {
                            design = design.copy(cornerRadiusFraction = (it / 4f).coerceIn(0.02f, 0.22f))
                        }
                        PosterSlider("Glass opacity", design.glassOpacity) { design = design.copy(glassOpacity = it) }
                        PosterToggle("Show artist name", design.showArtist) { design = design.copy(showArtist = it) }
                    }
                    PosterTab.EFFECTS -> {
                        PosterSlider("Glow & shadow", design.glowIntensity) { design = design.copy(glowIntensity = it) }
                        PosterSlider("Vignette", design.vignette) { design = design.copy(vignette = it) }
                        PosterSlider("Film grain", design.filmGrain) { design = design.copy(filmGrain = it) }
                        PosterToggle("OpenChord watermark", design.showWatermark) { design = design.copy(showWatermark = it) }
                    }
                    PosterTab.EXPORT -> {
                        if (exporting) {
                            Text("Rendering animated poster… ${(exportProgress * 100).toInt()}%", color = Color.White)
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(progress = { exportProgress }, modifier = Modifier.fillMaxWidth())
                            Spacer(Modifier.height(12.dp))
                        }
                        Button(
                            enabled = !exporting,
                            onClick = {
                                scope.launch {
                                    exporting = true
                                    val bmp = withContext(Dispatchers.Default) {
                                        PosterExport.renderBitmap(design, selectedSongs, covers.toMap(), transforms, backdropPhoto)
                                    }
                                    val res = PosterExport.savePngToGallery(context, bmp, seed.title)
                                    bmp.recycle()
                                    exporting = false
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) "Saved to Pictures/OpenChord" else "Save failed: ${res.exceptionOrNull()?.message}",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Save PNG to Gallery", fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            enabled = !exporting,
                            onClick = {
                                scope.launch {
                                    exporting = true
                                    val bmp = withContext(Dispatchers.Default) {
                                        PosterExport.renderBitmap(design, selectedSongs, covers.toMap(), transforms, backdropPhoto)
                                    }
                                    PosterExport.sharePng(context, bmp, seed.title)
                                    bmp.recycle()
                                    exporting = false
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.16f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("Share Poster", color = Color.White)
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            enabled = !exporting,
                            onClick = {
                                scope.launch {
                                    exporting = true
                                    exportProgress = 0f
                                    val res = PosterExport.exportAnimatedMp4(
                                        context = context,
                                        design = design,
                                        songs = selectedSongs,
                                        covers = covers.toMap(),
                                        transforms = transforms,
                                        backdropPhoto = backdropPhoto,
                                        onProgress = { exportProgress = it },
                                    )
                                    exporting = false
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) "Saved MP4 to Movies/OpenChord" else "Export failed: ${res.exceptionOrNull()?.message}",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.12f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("Export Animated Video (MP4)", color = Color.White)
                        }
                    }
                }
            }

            // 5-tab floating bottom dock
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
                    PosterTab.BACKDROP to Icons.Rounded.Image,
                    PosterTab.CARDS to Icons.Rounded.Layers,
                    PosterTab.STYLE to Icons.Rounded.Style,
                    PosterTab.EFFECTS to Icons.Rounded.AutoAwesome,
                    PosterTab.EXPORT to Icons.Rounded.FileUpload,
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
private fun PosterChipRow(items: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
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
private fun PosterSlider(label: String, value: Float, onValueChange: (Float) -> Unit) {
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Color.White.copy(alpha = 0.82f), fontSize = 13.sp)
        Text("${(value * 100).toInt()}%", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
    }
    Slider(value = value.coerceIn(0f, 1f), onValueChange = onValueChange)
}

@Composable
private fun PosterToggle(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

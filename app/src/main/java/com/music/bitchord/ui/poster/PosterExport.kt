// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.poster

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** PNG save, system share, and animated MP4 export helpers for Poster Studio. */
object PosterExport {

    fun renderBitmap(
        design: PosterDesign,
        songs: List<Song>,
        covers: Map<String, Bitmap>,
        transforms: Map<String, PosterCardTransform>,
        backdropPhoto: Bitmap?,
        animPhase: Float = 0f,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(design.ratio.widthPx, design.ratio.heightPx, Bitmap.Config.ARGB_8888)
        PosterRenderer.render(
            canvas = Canvas(bitmap),
            width = bitmap.width,
            height = bitmap.height,
            design = design,
            songs = songs,
            covers = covers,
            transforms = transforms,
            backdropPhoto = backdropPhoto,
            activeCardId = null,
            animPhase = animPhase,
        )
        return bitmap
    }

    suspend fun savePngToGallery(context: Context, bitmap: Bitmap, title: String): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = title.replace(Regex("[^a-zA-Z0-9_-]+"), "_").take(32).ifBlank { "poster" }
                val fileName = "OpenChord_${safeName}_${System.currentTimeMillis()}.png"
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/OpenChord")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("Could not create MediaStore entry")
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                } ?: error("Could not open output stream")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    context.contentResolver.update(uri, values, null, null)
                }
                uri
            }
        }

    suspend fun sharePng(context: Context, bitmap: Bitmap, title: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, "poster_share").apply { mkdirs() }
                val file = File(dir, "openchord_poster.png")
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_TEXT, "$title · Made with OpenChord")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                withContext(Dispatchers.Main) {
                    context.startActivity(Intent.createChooser(intent, "Share Poster"))
                }
            }
        }

    /** Exports a smooth 6-second animated MP4 poster to Movies/OpenChord. */
    suspend fun exportAnimatedMp4(
        context: Context,
        design: PosterDesign,
        songs: List<Song>,
        covers: Map<String, Bitmap>,
        transforms: Map<String, PosterCardTransform>,
        backdropPhoto: Bitmap?,
        onProgress: (Float) -> Unit,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val scale = 720f / minOf(design.ratio.widthPx, design.ratio.heightPx)
            val encW = ((design.ratio.widthPx * scale).toInt() / 16) * 16
            val encH = ((design.ratio.heightPx * scale).toInt() / 16) * 16
            val fps = 30
            val totalFrames = fps * 6
            val tempFile = File(context.cacheDir, "openchord_poster_${System.currentTimeMillis()}.mp4")
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encW, encH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, 4_500_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }
            var encoder: MediaCodec? = null
            var muxer: MediaMuxer? = null
            var inputSurface: android.view.Surface? = null
            var muxerStarted = false
            var trackIndex = -1
            var encodedFrames = 0L
            val bufferInfo = MediaCodec.BufferInfo()
            try {
                encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                inputSurface = encoder.createInputSurface()
                encoder.start()
                muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

                fun drain(endOfStream: Boolean) {
                    if (endOfStream) encoder.signalEndOfInputStream()
                    while (true) {
                        val outIndex = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                        when {
                            outIndex == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) return
                            outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                trackIndex = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                            outIndex >= 0 -> {
                                val data = encoder.getOutputBuffer(outIndex)
                                if (data != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted && bufferInfo.size > 0) {
                                    data.position(bufferInfo.offset)
                                    data.limit(bufferInfo.offset + bufferInfo.size)
                                    bufferInfo.presentationTimeUs = (encodedFrames * 1_000_000L) / fps
                                    encodedFrames++
                                    muxer.writeSampleData(trackIndex, data, bufferInfo)
                                }
                                encoder.releaseOutputBuffer(outIndex, false)
                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                            }
                        }
                    }
                }

                for (frame in 0 until totalFrames) {
                    val phase = frame.toFloat() / totalFrames
                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        PosterRenderer.render(
                            canvas = canvas,
                            width = encW,
                            height = encH,
                            design = design,
                            songs = songs,
                            covers = covers,
                            transforms = transforms,
                            backdropPhoto = backdropPhoto,
                            activeCardId = null,
                            animPhase = phase,
                        )
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }
                    drain(endOfStream = false)
                    onProgress((frame + 1f) / totalFrames)
                }
                drain(endOfStream = true)
            } finally {
                runCatching { encoder?.stop() }
                runCatching { encoder?.release() }
                runCatching { inputSurface?.release() }
                if (muxerStarted) runCatching { muxer?.stop() }
                runCatching { muxer?.release() }
            }

            val fileName = "OpenChord_Poster_${System.currentTimeMillis()}.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/OpenChord")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create video entry")
            context.contentResolver.openOutputStream(uri)?.use { out ->
                tempFile.inputStream().use { it.copyTo(out) }
            }
            tempFile.delete()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
            }
            uri
        }
    }
}

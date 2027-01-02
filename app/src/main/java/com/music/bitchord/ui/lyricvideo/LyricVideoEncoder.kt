// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.ui.lyricvideo

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer

/** Hardware H.264 MP4 encoder + optional audio clip muxer for Lyric Video Studio. */
object LyricVideoEncoder {

    suspend fun exportVideo(
        context: Context,
        state: LyricVideoState,
        coverBitmap: Bitmap?,
        backdropBitmap: Bitmap?,
        audioUri: Uri? = null,
        onProgress: (Float) -> Unit,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val rawW = if (state.export1080p) state.aspect.width1080 else state.aspect.width720
            val rawH = if (state.export1080p) state.aspect.height1080 else state.aspect.height720
            val encW = (rawW / 16) * 16
            val encH = (rawH / 16) * 16
            val fps = if (state.export60fps) 60 else 30
            val durationMs = state.clipDurationMs.coerceIn(1_500L, 300_000L)
            val totalFrames = ((durationMs * fps) / 1_000L).toInt().coerceAtLeast(1)

            val tempVideoOnly = File(context.cacheDir, "oc_lv_raw_${System.currentTimeMillis()}.mp4")
            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, encW, encH).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, if (state.export1080p) 8_000_000 else 5_000_000)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            var encoder: MediaCodec? = null
            var muxer: MediaMuxer? = null
            var inputSurface: android.view.Surface? = null
            var muxerStarted = false
            var videoTrack = -1
            var encodedFrames = 0L
            val info = MediaCodec.BufferInfo()
            try {
                encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                inputSurface = encoder.createInputSurface()
                encoder.start()
                muxer = MediaMuxer(tempVideoOnly.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

                fun drain(eos: Boolean) {
                    if (eos) encoder.signalEndOfInputStream()
                    while (true) {
                        val outIdx = encoder.dequeueOutputBuffer(info, 10_000)
                        when {
                            outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!eos) return
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                videoTrack = muxer.addTrack(encoder.outputFormat)
                                muxer.start()
                                muxerStarted = true
                            }
                            outIdx >= 0 -> {
                                val buf = encoder.getOutputBuffer(outIdx)
                                if (buf != null && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && muxerStarted && info.size > 0) {
                                    buf.position(info.offset)
                                    buf.limit(info.offset + info.size)
                                    info.presentationTimeUs = (encodedFrames * 1_000_000L) / fps
                                    encodedFrames++
                                    muxer.writeSampleData(videoTrack, buf, info)
                                }
                                encoder.releaseOutputBuffer(outIdx, false)
                                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                            }
                        }
                    }
                }

                for (frame in 0 until totalFrames) {
                    val clipTimeMs = (frame * 1_000L) / fps
                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        LyricVideoRenderer.renderFrame(
                            canvas = canvas,
                            width = encW,
                            height = encH,
                            clipTimeMs = clipTimeMs,
                            state = state,
                            coverBitmap = coverBitmap,
                            backdropBitmap = backdropBitmap,
                        )
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }
                    drain(eos = false)
                    onProgress(((frame + 1f) / totalFrames) * 0.90f)
                }
                drain(eos = true)
            } finally {
                runCatching { encoder?.stop() }
                runCatching { encoder?.release() }
                runCatching { inputSurface?.release() }
                if (muxerStarted) runCatching { muxer?.stop() }
                runCatching { muxer?.release() }
            }

            // Optional audio track muxing (gracefully falls back to video-only if audio unavailable)
            val finalFile = if (audioUri != null) {
                muxAudioIfPossible(context, tempVideoOnly, audioUri, state.clipStartMs, durationMs)
                    ?: tempVideoOnly
            } else {
                tempVideoOnly
            }

            val safeName = state.song.title.replace(Regex("[^a-zA-Z0-9_-]+"), "_").take(32).ifBlank { "lyrics" }
            val displayName = "OpenChord_Lyric_${safeName}_${System.currentTimeMillis()}.mp4"
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/OpenChord")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
            }
            val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create MediaStore video entry")
            context.contentResolver.openOutputStream(uri)?.use { out ->
                finalFile.inputStream().use { it.copyTo(out) }
            }
            tempVideoOnly.delete()
            if (finalFile !== tempVideoOnly) finalFile.delete()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Video.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
            }
            onProgress(1f)
            uri
        }
    }

    private fun muxAudioIfPossible(
        context: Context,
        videoFile: File,
        audioUri: Uri,
        startMs: Long,
        durationMs: Long,
    ): File? = runCatching {
        val outFile = File(context.cacheDir, "oc_lv_mux_${System.currentTimeMillis()}.mp4")
        val vExt = MediaExtractor().apply { setDataSource(videoFile.absolutePath) }
        val aExt = MediaExtractor().apply { setDataSource(context, audioUri, null) }
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            val vIdx = (0 until vExt.trackCount).firstOrNull {
                vExt.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
            } ?: return null
            val aIdx = (0 until aExt.trackCount).firstOrNull {
                val mime = aExt.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty()
                mime == MediaFormat.MIMETYPE_AUDIO_AAC || mime.startsWith("audio/mp4a")
            } ?: return null
            vExt.selectTrack(vIdx)
            aExt.selectTrack(aIdx)
            val mv = muxer.addTrack(vExt.getTrackFormat(vIdx))
            val ma = muxer.addTrack(aExt.getTrackFormat(aIdx))
            muxer.start()

            val buf = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                info.size = vExt.readSampleData(buf, 0)
                if (info.size < 0) break
                info.offset = 0
                info.presentationTimeUs = vExt.sampleTime
                info.flags = if ((vExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                muxer.writeSampleData(mv, buf, info)
                vExt.advance()
            }

            val startUs = startMs * 1_000L
            val endUs = startUs + durationMs * 1_000L
            aExt.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            while (true) {
                val t = aExt.sampleTime
                if (t < 0 || t > endUs) break
                info.size = aExt.readSampleData(buf, 0)
                if (info.size < 0) break
                info.offset = 0
                info.presentationTimeUs = (t - startUs).coerceAtLeast(0L)
                info.flags = 0
                muxer.writeSampleData(ma, buf, info)
                aExt.advance()
            }
            muxer.stop()
            outFile
        } finally {
            runCatching { vExt.release() }
            runCatching { aExt.release() }
            runCatching { muxer.release() }
        }
    }.getOrNull()

    suspend fun shareVideoUri(context: Context, uri: Uri, title: String) {
        withContext(Dispatchers.Main) {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "$title · Made with OpenChord")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share Lyric Video"))
        }
    }
}

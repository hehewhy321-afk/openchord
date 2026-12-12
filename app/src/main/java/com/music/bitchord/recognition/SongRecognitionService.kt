// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.recognition

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.recognition.NoRecognitionMatchException
import com.music.bitchord.data.recognition.RecognitionAudio
import com.music.bitchord.data.recognition.RecognitionResult
import com.music.bitchord.data.recognition.RecognitionStatus
import com.music.bitchord.data.recognition.RecognitionUserException
import com.music.bitchord.data.recognition.ShazamRecognitionClient
import com.music.bitchord.data.recognition.ShazamSignatureGenerator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.sqrt

object SongRecognitionService {
    private const val INPUT_SAMPLE_RATE = 44_100
    private const val HISTORY_FILE = "recognition_history.json"
    private const val MAX_HISTORY = 100
    private val json = Json { ignoreUnknownKeys = true }

    private val captureMutex = Mutex()
    private val historyLock = Any()

    private val _status = MutableStateFlow<RecognitionStatus>(RecognitionStatus.Ready)
    val status: StateFlow<RecognitionStatus> = _status.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _history = MutableStateFlow<List<RecognitionResult>>(emptyList())
    val history: StateFlow<List<RecognitionResult>> = _history.asStateFlow()

    @Volatile
    private var historyLoaded = false

    @Volatile
    private var cancelRequested = false

    fun hasRecordPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    fun hasMicrophone(context: Context): Boolean =
        context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)

    fun loadHistory(context: Context) {
        if (historyLoaded) return
        synchronized(historyLock) {
            if (historyLoaded) return
            val file = File(context.filesDir, HISTORY_FILE)
            _history.value = if (file.isFile) {
                runCatching {
                    json.decodeFromString(ListSerializer(RecognitionResult.serializer()), file.readText())
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
            historyLoaded = true
        }
    }

    fun deleteHistoryItem(context: Context, trackId: String, recognizedAtMs: Long) {
        loadHistory(context)
        updateHistory(context) { current ->
            current.filterNot { it.historyTrackId == trackId && it.recognizedAtMs == recognizedAtMs }
        }
    }

    fun clearHistory(context: Context) {
        historyLoaded = true
        updateHistory(context) { emptyList() }
    }

    fun cancelListening() {
        cancelRequested = true
    }

    fun reset() {
        cancelRequested = true
        _audioLevel.value = 0f
        _status.value = RecognitionStatus.Ready
    }

    @SuppressLint("MissingPermission")
    suspend fun recognizeFromMicrophone(
        context: Context,
        repository: YtMusicRepository,
    ): RecognitionStatus = withContext(Dispatchers.IO) {
        loadHistory(context)
        if (!hasRecordPermission(context)) {
            return@withContext RecognitionStatus.Error("Microphone permission is required to identify songs.")
                .also { _status.value = it }
        }
        if (!hasMicrophone(context)) {
            return@withContext RecognitionStatus.Error("No microphone available on this device.")
                .also { _status.value = it }
        }
        if (!captureMutex.tryLock()) {
            return@withContext _status.value
        }

        try {
            cancelRequested = false
            _audioLevel.value = 0f
            _status.value = RecognitionStatus.Listening

            val pcm44k = captureMicrophonePcm()
            _audioLevel.value = 0f
            if (cancelRequested || pcm44k.size < INPUT_SAMPLE_RATE) {
                return@withContext RecognitionStatus.Ready.also { _status.value = it }
            }

            _status.value = RecognitionStatus.Processing
            val pcm16k = RecognitionAudio.resample16BitMono(
                input = pcm44k,
                inputRate = INPUT_SAMPLE_RATE,
                outputRate = RecognitionAudio.FINGERPRINT_SAMPLE_RATE,
            )
            val signature = ShazamSignatureGenerator.fromI16(pcm16k)
            val durationMs = (pcm16k.size / 2L) * 1000L / RecognitionAudio.FINGERPRINT_SAMPLE_RATE
            val locale = Locale.getDefault()
            val match = ShazamRecognitionClient.recognize(
                signature = signature,
                sampleDurationMs = durationMs,
                hl = locale.language.ifBlank { "en" },
                gl = locale.country.ifBlank { "US" },
            ).getOrThrow()

            if (cancelRequested) {
                return@withContext RecognitionStatus.Ready.also { _status.value = it }
            }

            val resolvedSong = runCatching {
                ShazamRecognitionClient.resolvePlayableSong(match, repository)
            }.getOrNull()

            val storedMatch = if (resolvedSong != null && match.youtubeVideoId.isNullOrBlank()) {
                match.copy(youtubeVideoId = resolvedSong.videoId)
            } else {
                match
            }

            updateHistory(context) { current ->
                (listOf(storedMatch) + current.filterNot { it.historyTrackId == storedMatch.historyTrackId })
                    .take(MAX_HISTORY)
            }

            RecognitionStatus.Success(
                result = storedMatch,
                resolvedSong = resolvedSong ?: storedMatch.toFallbackSong(),
            ).also { _status.value = it }
        } catch (cancelled: CancellationException) {
            _status.value = RecognitionStatus.Ready
            throw cancelled
        } catch (noMatch: NoRecognitionMatchException) {
            RecognitionStatus.NoMatch(noMatch.message ?: "No matching song found. Try moving closer to the music.")
                .also { _status.value = it }
        } catch (userErr: RecognitionUserException) {
            RecognitionStatus.Error(userErr.message ?: "Recognition failed")
                .also { _status.value = it }
        } catch (_: IOException) {
            RecognitionStatus.Error("Network unavailable while identifying song.")
                .also { _status.value = it }
        } catch (error: Throwable) {
            if (cancelRequested) {
                RecognitionStatus.Ready
            } else {
                RecognitionStatus.Error(error.message ?: "Could not identify the song.")
            }.also { _status.value = it }
        } finally {
            _audioLevel.value = 0f
            captureMutex.unlock()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun captureMicrophonePcm(): ByteArray = withContext(Dispatchers.IO) {
        val minBuf = AudioRecord.getMinBufferSize(
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(INPUT_SAMPLE_RATE / 2)
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            INPUT_SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf,
        )
        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            error("Unable to start microphone recorder.")
        }

        val out = ByteArrayOutputStream(INPUT_SAMPLE_RATE * 2 * 12)
        val buffer = ByteArray(minBuf)
        val startedAt = SystemClock.elapsedRealtime()
        recorder.startRecording()
        try {
            while (
                coroutineContext.isActive &&
                !cancelRequested &&
                SystemClock.elapsedRealtime() - startedAt < RecognitionAudio.RECORDING_DURATION_MS
            ) {
                val read = recorder.read(buffer, 0, buffer.size, AudioRecord.READ_NON_BLOCKING)
                if (read < 0) break
                if (read == 0) {
                    delay(16L)
                    continue
                }
                out.write(buffer, 0, read)
                _audioLevel.value = computeLevel(buffer, read)
            }
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
        out.toByteArray()
    }

    private fun computeLevel(buffer: ByteArray, length: Int): Float {
        val sampleCount = length / 2
        if (sampleCount <= 0) return 0f
        val bb = ByteBuffer.wrap(buffer, 0, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        var sumSq = 0.0
        repeat(sampleCount) {
            val s = bb.short.toDouble()
            sumSq += s * s
        }
        val rms = sqrt(sumSq / sampleCount) / 32768.0
        return (sqrt(rms) * 1.65).coerceIn(0.0, 1.0).toFloat()
    }

    private fun updateHistory(
        context: Context,
        transform: (List<RecognitionResult>) -> List<RecognitionResult>,
    ) {
        synchronized(historyLock) {
            val updated = transform(_history.value)
            _history.value = updated
            runCatching {
                val file = File(context.filesDir, HISTORY_FILE)
                file.writeText(
                    json.encodeToString(ListSerializer(RecognitionResult.serializer()), updated),
                )
            }
        }
    }
}

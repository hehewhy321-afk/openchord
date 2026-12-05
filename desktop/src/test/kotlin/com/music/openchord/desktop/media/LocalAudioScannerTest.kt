package com.music.openchord.desktop.media

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.StandardArtwork
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LocalAudioScannerTest {

    private lateinit var tempRoot: Path

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("openchord-scanner-test")
    }

    @After
    fun tearDown() {
        tempRoot.toFile().deleteRecursively()
    }

    @Test
    fun `scans all supported extensions case-insensitively and ignores non-audio files`() {
        val musicDir = Files.createDirectory(tempRoot.resolve("Library"))
        val expectedFiles = listOf(
            "Artist A - Track 1.mp3",
            "Artist B - Track 2.FLAC",
            "Artist C - Track 3.Opus",
            "Artist D - Track 4.ogg",
            "Artist E - Track 5.M4A",
            "Artist F - Track 6.aac",
            "Artist G - Track 7.wav",
            "Artist H - Track 8.wv",
            "Artist I - Track 9.alac",
        )
        expectedFiles.forEach { Files.write(musicDir.resolve(it), byteArrayOf(1, 2, 3)) }

        listOf("cover.jpg", "notes.txt", "README", "video.mp4", "archive.zip").forEach {
            Files.write(musicDir.resolve(it), byteArrayOf(4, 5, 6))
        }

        assertEquals(
            setOf("mp3", "flac", "opus", "ogg", "m4a", "aac", "wav", "wv", "alac"),
            LocalAudioScanner.SUPPORTED_EXTENSIONS,
        )

        val songs = LocalAudioScanner.scanFolders(listOf(musicDir))
        assertEquals(9, songs.size)
        assertEquals(
            listOf(
                "Artist A",
                "Artist B",
                "Artist C",
                "Artist D",
                "Artist E",
                "Artist F",
                "Artist G",
                "Artist H",
                "Artist I",
            ),
            songs.map { it.artist },
        )
    }

    @Test
    fun `parses Artist - Title and falls back to Unknown Artist with parent folder album`() {
        val albumDir = Files.createDirectory(tempRoot.resolve("Discovery"))
        val artistTitleFile = albumDir.resolve("Daft Punk - Aerodynamic.flac")
        val plainTitleFile = albumDir.resolve("Midnight Drive.mp3")
        val multiHyphenFile = albumDir.resolve("Daft Punk - One More Time - Radio Edit.ogg")
        val emptyArtistFile = albumDir.resolve(" - Orphaned Prefix.wav")
        listOf(artistTitleFile, plainTitleFile, multiHyphenFile, emptyArtistFile).forEach {
            Files.write(it, byteArrayOf(1))
        }

        val songs = LocalAudioScanner.scanFolders(listOf(tempRoot))
        val byPath = songs.associateBy { it.localPath }

        val parsed = byPath.getValue(artistTitleFile.toAbsolutePath().normalize().toString())
        assertEquals("Daft Punk", parsed.artist)
        assertEquals("Aerodynamic", parsed.title)
        assertEquals("Discovery", parsed.albumName)
        assertEquals(artistTitleFile.toAbsolutePath().normalize().toUri().toString(), parsed.videoId)
        assertEquals(parsed.videoId, parsed.localUri)

        val fallback = byPath.getValue(plainTitleFile.toAbsolutePath().normalize().toString())
        assertEquals("Unknown Artist", fallback.artist)
        assertEquals("Midnight Drive", fallback.title)
        assertEquals("Discovery", fallback.albumName)

        val multiHyphen = byPath.getValue(multiHyphenFile.toAbsolutePath().normalize().toString())
        assertEquals("Daft Punk", multiHyphen.artist)
        assertEquals("One More Time - Radio Edit", multiHyphen.title)

        val emptyArtist = byPath.getValue(emptyArtistFile.toAbsolutePath().normalize().toString())
        assertEquals("Unknown Artist", emptyArtist.artist)
        assertTrue(emptyArtist.title.isNotBlank())
    }

    @Test
    fun `skips missing folders and regular files and deduplicates overlapping folders`() {
        val subDir = Files.createDirectories(tempRoot.resolve("Root/SubAlbum"))
        val track = subDir.resolve("Nujabes - Feather.mp3")
        Files.write(track, byteArrayOf(7, 8))

        val missingDir = tempRoot.resolve("does-not-exist")
        val regularFileNotDir = Files.write(tempRoot.resolve("not-a-dir.txt"), byteArrayOf(9))

        val songs = LocalAudioScanner.scanFolders(
            listOf(missingDir, regularFileNotDir, tempRoot, subDir, tempRoot.resolve("Root/../Root")),
        )

        assertEquals(1, songs.size)
        assertEquals("Nujabes", songs.single().artist)
        assertEquals("Feather", songs.single().title)
    }

    @Test
    fun `returns deterministic sorted output regardless of input folder order`() {
        val dirA = Files.createDirectory(tempRoot.resolve("A"))
        val dirB = Files.createDirectory(tempRoot.resolve("B"))
        Files.write(dirA.resolve("Zebra - Last.mp3"), byteArrayOf(1))
        Files.write(dirA.resolve("alpha - second.mp3"), byteArrayOf(1))
        Files.write(dirB.resolve("Alpha - First.flac"), byteArrayOf(1))
        Files.write(dirB.resolve("Solo Track.opus"), byteArrayOf(1))

        val firstRun = LocalAudioScanner.scanFolders(listOf(dirA, dirB))
        val secondRun = LocalAudioScanner.scanFolders(listOf(dirB, dirA))

        assertEquals(firstRun.map { it.videoId }, secondRun.map { it.videoId })
        assertEquals(
            listOf(
                "alpha" to "First",
                "alpha" to "second",
                "unknown artist" to "Solo Track",
                "zebra" to "Last",
            ),
            firstRun.map { it.artist.lowercase() to it.title },
        )
    }

    @Test
    fun `empty folder list or empty directory yields empty list`() {
        val emptyDir = Files.createDirectory(tempRoot.resolve("Empty"))
        assertTrue(LocalAudioScanner.scanFolders(emptyList()).isEmpty())
        assertTrue(LocalAudioScanner.scanFolders(listOf(emptyDir)).isEmpty())
    }

    @Test
    fun `extracts tags, duration, track number, and deterministic cover art via jaudiotagger`() {
        val musicDir = Files.createDirectory(tempRoot.resolve("TaggedAlbum"))
        val cacheDir = Files.createDirectory(tempRoot.resolve("Cache"))
        val mp3Path = musicDir.resolve("wrong-filename.mp3")
        Files.write(mp3Path, minimalMp3Frames(frameCount = 10))

        val wavPath = musicDir.resolve("ignored-name.wav")
        Files.write(wavPath, minimalWavOneSecond())

        val pngBytes = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        )

        val mp3Audio = AudioFileIO.read(mp3Path.toFile())
        val mp3Tag = mp3Audio.tagOrCreateAndSetDefault
        mp3Tag.setField(FieldKey.TITLE, "Digital Love")
        mp3Tag.setField(FieldKey.ARTIST, "Daft Punk")
        mp3Tag.setField(FieldKey.ALBUM, "Discovery")
        mp3Tag.setField(FieldKey.TRACK, "3")
        mp3Tag.setField(FieldKey.TRACK_TOTAL, "14")
        val artwork = StandardArtwork().apply {
            binaryData = pngBytes
            mimeType = "image/png"
            pictureType = 3
        }
        mp3Tag.setField(artwork)
        mp3Audio.commit()

        val wavAudio = AudioFileIO.read(wavPath.toFile())
        val wavTag = wavAudio.tagOrCreateAndSetDefault
        wavTag.setField(FieldKey.TITLE, "One Second Pulse")
        wavTag.setField(FieldKey.ARTIST, "Test Tone")
        wavTag.setField(FieldKey.ALBUM, "Signals")
        wavTag.setField(FieldKey.TRACK, "1")
        wavAudio.commit()

        val songs = LocalAudioScanner.scanFolders(listOf(musicDir), coverCacheDir = cacheDir)
        assertEquals(2, songs.size)

        val mp3Song = songs.first { it.localPath == mp3Path.toAbsolutePath().normalize().toString() }
        assertEquals("Digital Love", mp3Song.title)
        assertEquals("Daft Punk", mp3Song.artist)
        assertEquals("Discovery", mp3Song.albumName)
        assertEquals(3, mp3Song.trackNumber)
        val thumbUrl = mp3Song.thumbnailUrl
        assertNotNull(thumbUrl)
        assertTrue(thumbUrl!!.startsWith("file:/"))
        assertTrue(thumbUrl.endsWith(".png"))
        val cachedFile = Path.of(java.net.URI.create(thumbUrl))
        assertTrue(Files.isRegularFile(cachedFile))
        assertEquals(pngBytes.toList(), Files.readAllBytes(cachedFile).toList())

        // Re-scanning produces the exact same deterministic cover file URI
        val rescan = LocalAudioScanner.scanFolders(listOf(musicDir), coverCacheDir = cacheDir)
        val mp3Rescan = rescan.first { it.localPath == mp3Song.localPath }
        assertEquals(thumbUrl, mp3Rescan.thumbnailUrl)

        val wavSong = songs.first { it.localPath == wavPath.toAbsolutePath().normalize().toString() }
        assertEquals("One Second Pulse", wavSong.title)
        assertEquals("Test Tone", wavSong.artist)
        assertEquals("Signals", wavSong.albumName)
        assertEquals(1, wavSong.trackNumber)
        assertEquals("0:01", wavSong.durationText)
    }

    private fun minimalMp3Frames(frameCount: Int): ByteArray {
        // MPEG-1 Layer III, 128 kbps, 44100 Hz, padding=0 -> 417 bytes per frame.
        // jaudiotagger requires multiple consecutive valid sync frames to recognize an MP3 stream.
        val frameSize = 417
        val bytes = ByteArray(frameSize * frameCount)
        for (i in 0 until frameCount) {
            val offset = i * frameSize
            bytes[offset] = 0xFF.toByte()
            bytes[offset + 1] = 0xFB.toByte()
            bytes[offset + 2] = 0x90.toByte()
            bytes[offset + 3] = 0x00.toByte()
        }
        return bytes
    }

    private fun minimalWavOneSecond(): ByteArray {
        val sampleRate = 44100
        val dataSize = sampleRate * 2
        val buf = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + dataSize)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16) // PCM chunk size
        buf.putShort(1) // PCM format
        buf.putShort(1) // mono
        buf.putInt(sampleRate)
        buf.putInt(sampleRate * 2) // byte rate
        buf.putShort(2) // block align
        buf.putShort(16) // bits per sample
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(dataSize)
        return buf.array()
    }
}

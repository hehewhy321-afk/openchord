package com.music.openchord.desktop.media

import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertEquals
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
}

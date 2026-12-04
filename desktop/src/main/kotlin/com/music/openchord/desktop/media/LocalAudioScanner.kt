package com.music.openchord.desktop.media

import com.music.bitchord.data.model.Song
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.Locale

/**
 * Scans user-configured local directories for supported audio files and maps
 * each readable file into a [Song] with deterministic sorting and deduplication.
 */
object LocalAudioScanner {

    val SUPPORTED_EXTENSIONS: Set<String> = setOf(
        "mp3",
        "flac",
        "opus",
        "ogg",
        "m4a",
        "aac",
        "wav",
        "wv",
        "alac",
    )

    private const val UNKNOWN_ARTIST = "Unknown Artist"

    fun scanFolders(folders: List<Path>): List<Song> {
        if (folders.isEmpty()) return emptyList()

        val seenCanonicalPaths = HashSet<String>()
        val seenUris = HashSet<String>()
        val discovered = ArrayList<Song>()

        for (folder in folders) {
            val normalizedFolder = runCatching { folder.toAbsolutePath().normalize() }.getOrNull() ?: continue
            val isReadableDir = runCatching {
                Files.isDirectory(normalizedFolder) && Files.isReadable(normalizedFolder)
            }.getOrDefault(false)
            if (!isReadableDir) continue

            runCatching {
                Files.walkFileTree(
                    normalizedFolder,
                    object : SimpleFileVisitor<Path>() {
                        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                            if (!attrs.isRegularFile) return FileVisitResult.CONTINUE
                            val isReadableFile = runCatching { Files.isReadable(file) }.getOrDefault(false)
                            if (!isReadableFile) return FileVisitResult.CONTINUE

                            val fileName = file.fileName?.toString() ?: return FileVisitResult.CONTINUE
                            val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            if (extension.isEmpty() || extension !in SUPPORTED_EXTENSIONS) {
                                return FileVisitResult.CONTINUE
                            }

                            val absPath = file.toAbsolutePath().normalize()
                            val canonicalKey = runCatching { absPath.toRealPath().toString() }
                                .getOrElse { absPath.toString() }
                            val uri = absPath.toUri().toString()

                            if (seenCanonicalPaths.add(canonicalKey) && seenUris.add(uri)) {
                                discovered.add(toSong(absPath = absPath, fileName = fileName, uri = uri))
                            }
                            return FileVisitResult.CONTINUE
                        }

                        override fun visitFileFailed(file: Path, exc: IOException?): FileVisitResult =
                            FileVisitResult.CONTINUE

                        override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult =
                            FileVisitResult.CONTINUE
                    },
                )
            }
        }

        return discovered.sortedWith(
            compareBy<Song>(
                { it.artist.lowercase(Locale.ROOT) },
                { it.title.lowercase(Locale.ROOT) },
                { it.localPath.orEmpty() },
                { it.videoId },
            ),
        )
    }

    private fun toSong(absPath: Path, fileName: String, uri: String): Song {
        val baseName = fileName.substringBeforeLast('.', fileName).trim()
        val (artist, title) = parseArtistAndTitle(baseName = baseName, fallbackName = fileName)
        val albumName = absPath.parent?.fileName?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val modifiedSeconds = runCatching {
            Files.getLastModifiedTime(absPath).toMillis() / 1000L
        }.getOrNull()

        return Song(
            videoId = uri,
            title = title,
            artist = artist,
            thumbnailUrl = null,
            albumName = albumName,
            localUri = uri,
            localPath = absPath.toString(),
            localDateModifiedSeconds = modifiedSeconds,
        )
    }

    private fun parseArtistAndTitle(baseName: String, fallbackName: String): Pair<String, String> {
        val separatorIndex = baseName.indexOf(" - ")
        if (separatorIndex > 0) {
            val parsedArtist = baseName.substring(0, separatorIndex).trim()
            val parsedTitle = baseName.substring(separatorIndex + 3).trim()
            if (parsedArtist.isNotEmpty() && parsedTitle.isNotEmpty()) {
                return parsedArtist to parsedTitle
            }
        }
        return UNKNOWN_ARTIST to baseName.ifEmpty { fallbackName }
    }
}

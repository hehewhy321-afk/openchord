package com.music.openchord.desktop.media

import com.music.bitchord.data.model.Song
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.Locale
import java.util.logging.Level
import java.util.logging.Logger
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey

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
    private const val LOCAL_COVERS_DIR = "local_covers"

    init {
        runCatching {
            Logger.getLogger("org.jaudiotagger").level = Level.OFF
        }
    }

    fun scanFolders(
        folders: List<Path>,
        coverCacheDir: Path? = null,
    ): List<Song> {
        if (folders.isEmpty()) return emptyList()

        val coversDir = coverCacheDir?.toAbsolutePath()?.normalize()?.resolve(LOCAL_COVERS_DIR)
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
                                discovered.add(
                                    toSong(
                                        absPath = absPath,
                                        fileName = fileName,
                                        uri = uri,
                                        coversDir = coversDir,
                                    ),
                                )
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

    private fun toSong(
        absPath: Path,
        fileName: String,
        uri: String,
        coversDir: Path?,
    ): Song {
        val baseName = fileName.substringBeforeLast('.', fileName).trim()
        val (fallbackArtist, fallbackTitle) = parseArtistAndTitle(baseName = baseName, fallbackName = fileName)
        val fallbackAlbum = absPath.parent?.fileName?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val modifiedSeconds = runCatching {
            Files.getLastModifiedTime(absPath).toMillis() / 1000L
        }.getOrNull()

        val metadata = readAudioMetadata(absPath, coversDir)

        return Song(
            videoId = uri,
            title = metadata?.title ?: fallbackTitle,
            artist = metadata?.artist ?: fallbackArtist,
            thumbnailUrl = metadata?.thumbnailUrl,
            durationText = metadata?.durationMs?.let(::formatDurationMs),
            albumName = metadata?.albumName ?: fallbackAlbum,
            localUri = uri,
            localPath = absPath.toString(),
            localDateModifiedSeconds = modifiedSeconds,
            trackNumber = metadata?.trackNumber,
        )
    }

    private data class AudioMetadata(
        val title: String?,
        val artist: String?,
        val albumName: String?,
        val durationMs: Long?,
        val trackNumber: Int?,
        val thumbnailUrl: String?,
    )

    private fun readAudioMetadata(absPath: Path, coversDir: Path?): AudioMetadata? = runCatching {
        val audioFile = AudioFileIO.read(absPath.toFile())
        val header = audioFile.audioHeader
        val durationMs = header?.trackLength?.takeIf { it > 0 }?.let { it * 1000L }

        val tag = audioFile.tag
        val title = tag?.getFirst(FieldKey.TITLE)?.trim()?.takeIf { it.isNotEmpty() }
        val artist = tag?.getFirst(FieldKey.ARTIST)?.trim()?.takeIf { it.isNotEmpty() }
            ?: tag?.getFirst(FieldKey.ALBUM_ARTIST)?.trim()?.takeIf { it.isNotEmpty() }
        val albumName = tag?.getFirst(FieldKey.ALBUM)?.trim()?.takeIf { it.isNotEmpty() }
        val trackNumber = tag?.getFirst(FieldKey.TRACK)?.trim()
            ?.substringBefore('/')
            ?.trim()
            ?.toIntOrNull()
            ?.takeIf { it > 0 }

        val artwork = tag?.firstArtwork
        val artBytes = artwork?.binaryData?.takeIf { it.isNotEmpty() }
        val thumbnailUrl = if (artBytes != null && coversDir != null) {
            writeCoverToCache(coversDir, artBytes, artwork.mimeType)
        } else {
            null
        }

        AudioMetadata(
            title = title,
            artist = artist,
            albumName = albumName,
            durationMs = durationMs,
            trackNumber = trackNumber,
            thumbnailUrl = thumbnailUrl,
        )
    }.getOrNull()

    private fun writeCoverToCache(coversDir: Path, bytes: ByteArray, mimeType: String?): String? =
        runCatching {
            Files.createDirectories(coversDir)
            val hash = sha256Hex(bytes)
            val ext = detectImageExtension(bytes, mimeType)
            val target = coversDir.resolve("$hash.$ext").toAbsolutePath().normalize()
            if (!Files.isRegularFile(target)) {
                val tmp = coversDir.resolve("$hash.$ext.tmp")
                Files.write(tmp, bytes)
                try {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
                } catch (_: AtomicMoveNotSupportedException) {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING)
                }
            }
            target.toUri().toString()
        }.getOrNull()

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            sb.append(HEX_CHARS[v ushr 4])
            sb.append(HEX_CHARS[v and 0x0F])
        }
        return sb.toString()
    }

    private fun detectImageExtension(bytes: ByteArray, mimeType: String?): String {
        val normalizedMime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        return when {
            normalizedMime.contains("png") ||
                (bytes.size >= 4 &&
                    bytes[0] == 0x89.toByte() &&
                    bytes[1] == 0x50.toByte() &&
                    bytes[2] == 0x4E.toByte() &&
                    bytes[3] == 0x47.toByte()) -> "png"
            normalizedMime.contains("webp") ||
                (bytes.size >= 12 &&
                    bytes[0] == 'R'.code.toByte() &&
                    bytes[1] == 'I'.code.toByte() &&
                    bytes[2] == 'F'.code.toByte() &&
                    bytes[3] == 'F'.code.toByte() &&
                    bytes[8] == 'W'.code.toByte() &&
                    bytes[9] == 'E'.code.toByte() &&
                    bytes[10] == 'B'.code.toByte() &&
                    bytes[11] == 'P'.code.toByte()) -> "webp"
            normalizedMime.contains("gif") ||
                (bytes.size >= 3 &&
                    bytes[0] == 'G'.code.toByte() &&
                    bytes[1] == 'I'.code.toByte() &&
                    bytes[2] == 'F'.code.toByte()) -> "gif"
            else -> "jpg"
        }
    }

    private fun formatDurationMs(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
        }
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

    private val HEX_CHARS = "0123456789abcdef".toCharArray()
}

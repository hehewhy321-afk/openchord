package com.music.bitchord.data.vibe

import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Where a track inside a generated Vibe Mix came from. */
enum class VibeTrackOrigin(val label: String) {
    LIBRARY("Library"),
    HISTORY("History"),
    RADIO("Radio"),
    DISCOVERY("Discovery"),
}

/** Structured interpretation of a user's natural-language vibe prompt. */
data class VibeProfile(
    val rawPrompt: String,
    val generatedTitle: String,
    val tags: List<String>,
    val moods: List<String>,
    val languages: List<String>,
    val genres: List<String>,
    val eras: List<String>,
    val energy: Float,
    val targetBpm: Int?,
    val artistHints: List<String>,
    val searchQueries: List<String>,
    val allowLongTracks: Boolean,
)

/** A song selected for a Vibe Mix alongside its origin and match reason. */
data class VibeMixTrack(
    val song: Song,
    val origin: VibeTrackOrigin,
    val reason: String,
)

/** Output of [VibePromptEngine.generate]. */
data class VibeMixResult(
    val profile: VibeProfile,
    val tracks: List<VibeMixTrack>,
)

/**
 * Local, zero-server mood & vibe prompt playlist generator.
 *
 * Parses natural-language prompts like `"Play late-night rainy drive Urdu indie"`
 * into structured mood, language, genre, era, tempo, and artist cues, then blends
 * personal library favorites, recent history, YouTube Music search results, and
 * radio neighbors into a diverse, smoothly ordered playable mix.
 */
object VibePromptEngine {

    val PRESET_PROMPTS: List<String> = listOf(
        "Late-night rainy drive Urdu indie",
        "Chill lo-fi focus beats",
        "90s hip-hop gym energy",
        "Acoustic heartbreak unplugged",
        "Sunset synthwave road trip",
        "Upbeat Punjabi party bangers",
    )

    private val MOOD_KEYWORDS = linkedMapOf(
        "late-night" to Pair(listOf("late night", "late-night", "midnight", "3am", "after hours", "nocturnal"), -0.18f),
        "rainy" to Pair(listOf("rainy", "rain", "monsoon", "stormy", "drizzle"), -0.15f),
        "drive" to Pair(listOf("drive", "driving", "road trip", "highway", "cruising"), 0.05f),
        "chill" to Pair(listOf("chill", "mellow", "calm", "relaxed", "laid back", "soft", "ambient"), -0.22f),
        "sad" to Pair(listOf("sad", "melancholy", "blue", "emotional", "cry"), -0.20f),
        "heartbreak" to Pair(listOf("heartbreak", "breakup", "lonely", "missing you"), -0.18f),
        "romantic" to Pair(listOf("romantic", "love", "date night", "intimate", "slow dance"), -0.10f),
        "hype" to Pair(listOf("hype", "banger", "bangers", "lit", "turned up", "pump"), 0.30f),
        "party" to Pair(listOf("party", "club", "dance", "friday night"), 0.28f),
        "workout" to Pair(listOf("workout", "gym", "run", "running", "cardio", "training", "beast"), 0.32f),
        "focus" to Pair(listOf("focus", "study", "deep work", "coding", "reading"), -0.16f),
        "nostalgic" to Pair(listOf("nostalgic", "nostalgia", "throwback", "memories"), -0.05f),
        "euphoric" to Pair(listOf("euphoric", "dreamy", "floating", "ethereal"), 0.08f),
        "morning" to Pair(listOf("morning", "coffee", "wake up", "brunch", "sunrise"), 0.04f),
        "sunset" to Pair(listOf("sunset", "golden hour", "dusk", "evening"), -0.04f),
        "sleep" to Pair(listOf("sleep", "bedtime", "lullaby", "insomnia"), -0.35f),
    )

    private val LANGUAGE_KEYWORDS = linkedMapOf(
        "Urdu" to listOf("urdu", "pakistani", "pakistan", "coke studio"),
        "Hindi" to listOf("hindi", "bollywood", "desi"),
        "Punjabi" to listOf("punjabi", "bhangra"),
        "English" to listOf("english"),
        "Korean" to listOf("korean", "k-pop", "kpop", "k-indie"),
        "Japanese" to listOf("japanese", "j-pop", "jpop", "city pop", "anime"),
        "Spanish" to listOf("spanish", "latin", "reggaeton"),
        "Arabic" to listOf("arabic", "habibi"),
        "French" to listOf("french"),
        "Indian" to listOf("indian"),
    )

    private val GENRE_KEYWORDS = linkedMapOf(
        "Indie" to listOf("indie", "alternative", "alt"),
        "Lo-Fi" to listOf("lo-fi", "lofi", "beats"),
        "Hip-Hop" to listOf("hip-hop", "hip hop", "rap", "trap"),
        "R&B" to listOf("r&b", "rnb", "soul"),
        "Rock" to listOf("rock", "punk", "grunge"),
        "Pop" to listOf("pop"),
        "Synthwave" to listOf("synthwave", "retrowave", "vaporwave"),
        "Electronic" to listOf("electronic", "edm", "house", "techno", "dnb"),
        "Jazz" to listOf("jazz", "bossa"),
        "Classical" to listOf("classical", "piano", "orchestral", "symphony"),
        "Acoustic" to listOf("acoustic", "unplugged", "guitar"),
        "Folk" to listOf("folk"),
        "Ghazal" to listOf("ghazal"),
        "Qawwali" to listOf("qawwali"),
        "Sufi" to listOf("sufi"),
        "Drill" to listOf("drill"),
        "Shoegaze" to listOf("shoegaze", "dream pop"),
        "Afrobeats" to listOf("afrobeats", "afrobeat", "amapiano"),
    )

    private val STOP_WORDS = setOf(
        "play", "me", "some", "give", "make", "create", "build", "mix", "playlist",
        "songs", "song", "music", "tracks", "vibe", "vibes", "for", "a", "an", "the",
        "with", "and", "or", "of", "in", "on", "to", "my", "something", "feeling",
        "like", "similar", "by", "from", "mode", "hour", "hours",
    )

    private val BPM_REGEX = Regex("""\b(\d{2,3})\s*bpm\b""", RegexOption.IGNORE_CASE)
    private val ERA_REGEX = Regex("""\b(19[5-9]0s|20[0-2]0s|[5-9]0s|2000s|2010s|2020s|retro|classic|old\s+school|modern)\b""", RegexOption.IGNORE_CASE)
    private val ARTIST_CUE_REGEX = Regex("""(?:like|similar\s+to|by|of|from|feat\.?|ft\.?)\s+([a-z0-9 '&.-]{2,36})""", RegexOption.IGNORE_CASE)
    private val MAX_STANDARD_DURATION_MS = 12 * 60 * 1000L
    private const val MAX_SONGS_PER_ARTIST = 3
    private const val MAX_SONGS_FOR_REQUESTED_ARTIST = 16

    /** Parses a raw user prompt into a structured [VibeProfile]. */
    fun parsePrompt(rawPrompt: String): VibeProfile {
        val cleaned = rawPrompt.trim().replace(Regex("\\s+"), " ")
        val lower = cleaned.lowercase(Locale.ROOT)
        var energy = 0.52f

        val moods = mutableListOf<String>()
        for ((mood, spec) in MOOD_KEYWORDS) {
            val (aliases, delta) = spec
            if (aliases.any { containsPhrase(lower, it) }) {
                moods += mood
                energy += delta
            }
        }

        val languages = mutableListOf<String>()
        for ((lang, aliases) in LANGUAGE_KEYWORDS) {
            if (aliases.any { containsPhrase(lower, it) }) {
                languages += lang
            }
        }

        val genres = mutableListOf<String>()
        for ((genre, aliases) in GENRE_KEYWORDS) {
            if (aliases.any { containsPhrase(lower, it) }) {
                genres += genre
            }
        }

        val eras = ERA_REGEX.findAll(lower)
            .map { it.value.trim().replace(Regex("\\s+"), " ") }
            .distinct()
            .toList()

        val targetBpm = BPM_REGEX.find(lower)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(50, 220)
        if (targetBpm != null) {
            energy = ((targetBpm - 60) / 110f).coerceIn(0.15f, 0.98f)
        } else {
            if (containsPhrase(lower, "slow") || containsPhrase(lower, "downtempo")) energy -= 0.16f
            if (containsPhrase(lower, "upbeat") || containsPhrase(lower, "fast") || containsPhrase(lower, "high energy")) energy += 0.22f
        }
        val clampedEnergy = energy.coerceIn(0.1f, 0.98f)

        val explicitArtistHints = ARTIST_CUE_REGEX.findAll(cleaned)
            .map { it.groupValues[1].trim().trimEnd('.', ',', ';') }
            .filter { candidate ->
                candidate.length >= 2 &&
                    candidate.lowercase(Locale.ROOT) !in STOP_WORDS &&
                    !MOOD_KEYWORDS.values.any { (aliases, _) -> aliases.any { it.equals(candidate, ignoreCase = true) } }
            }
            .distinct()
            .take(2)
            .toList()

        // Preserve any residual subject/artist words (e.g. "talha anjum" in "talha anjum sad songs")
        // that aren't stop words, moods, languages, genres, or eras.
        val knownVocab = buildSet {
            addAll(STOP_WORDS)
            MOOD_KEYWORDS.values.forEach { (aliases, _) ->
                aliases.forEach { a -> a.split(' ', '-').forEach { add(it.lowercase(Locale.ROOT)) } }
            }
            LANGUAGE_KEYWORDS.values.forEach { aliases ->
                aliases.forEach { a -> a.split(' ', '-').forEach { add(it.lowercase(Locale.ROOT)) } }
            }
            GENRE_KEYWORDS.values.forEach { aliases ->
                aliases.forEach { a -> a.split(' ', '-').forEach { add(it.lowercase(Locale.ROOT)) } }
            }
            eras.forEach { e -> e.split(' ').forEach { add(it.lowercase(Locale.ROOT)) } }
            add("bpm")
            add("slow")
            add("downtempo")
            add("upbeat")
            add("fast")
            add("energy")
            add("high")
            add("best")
            add("top")
            add("hit")
            add("hits")
        }
        val residualSubject = cleaned
            .split(Regex("[^a-zA-Z0-9&']+"))
            .filter { tok ->
                val l = tok.lowercase(Locale.ROOT)
                l.length >= 2 && l !in knownVocab && !l.all(Char::isDigit)
            }
            .joinToString(" ")
            .trim()

        val artistHints = buildList {
            addAll(explicitArtistHints)
            if (isEmpty() && residualSubject.length >= 2) {
                add(residualSubject)
            }
        }.distinct().take(2)

        val allowLong = containsPhrase(lower, "long") ||
            containsPhrase(lower, "qawwali") ||
            containsPhrase(lower, "classical") ||
            containsPhrase(lower, "symphony") ||
            containsPhrase(lower, "mixtape")

        val strippedCore = cleaned
            .replace(Regex("""^(?:play|make|create|build|give me|queue)\s+(?:me\s+)?(?:a\s+|some\s+)?""", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { "Mood Mix" }

        val tags = buildList {
            addAll(artistHints.map { it.split(' ').joinToString(" ") { p -> p.replaceFirstChar(Char::titlecase) } })
            addAll(moods.map { it.replaceFirstChar(Char::titlecase) }.take(3))
            addAll(languages.take(2))
            addAll(genres.take(2))
            addAll(eras.map { it.replaceFirstChar(Char::titlecase) }.take(2))
            if (targetBpm != null) add("$targetBpm BPM")
        }.distinct().take(8)

        val generatedTitle = buildTitle(moods, languages, genres, eras, artistHints, strippedCore)

        val searchQueries = buildList {
            if (artistHints.isNotEmpty()) {
                val leadArtist = artistHints.first()
                val moodText = moods.take(2).joinToString(" ") { it.replace('-', ' ') }
                val genreText = genres.take(1).joinToString(" ")
                val eraText = eras.take(1).joinToString(" ")
                val focused = listOf(leadArtist, moodText, genreText, eraText, "songs")
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                add(focused)
                if (moodText.isNotBlank()) {
                    add("$leadArtist $moodText")
                }
                add("$leadArtist songs")
            } else {
                val primaryParts = mutableListOf<String>()
                primaryParts.addAll(moods.take(2).map { it.replace('-', ' ') })
                primaryParts.addAll(languages.take(1))
                primaryParts.addAll(genres.take(2))
                primaryParts.addAll(eras.take(1))

                val primary = if (primaryParts.isNotEmpty()) primaryParts.joinToString(" ") else strippedCore
                add("$primary music")

                if (languages.isNotEmpty() || genres.isNotEmpty()) {
                    val secondParts = buildList {
                        addAll(languages.take(1))
                        addAll(genres.take(2))
                        if (moods.isNotEmpty()) add(moods.first().replace('-', ' '))
                        add("songs")
                    }
                    add(secondParts.joinToString(" "))
                }

                if (strippedCore.length >= 4 && !strippedCore.equals(primary, ignoreCase = true)) {
                    add(strippedCore)
                }
            }
        }.map { it.replace(Regex("\\s+"), " ").trim() }.filter { it.isNotBlank() }.distinct().take(3)

        return VibeProfile(
            rawPrompt = cleaned,
            generatedTitle = generatedTitle,
            tags = tags,
            moods = moods,
            languages = languages,
            genres = genres,
            eras = eras,
            energy = clampedEnergy,
            targetBpm = targetBpm,
            artistHints = artistHints,
            searchQueries = searchQueries,
            allowLongTracks = allowLong,
        )
    }

    /** Generates a deduplicated, artist-varied playable mix without any external AI server. */
    suspend fun generate(
        prompt: String,
        likedSongs: List<Song> = emptyList(),
        recentHistory: List<Song> = emptyList(),
        topReplayed: List<Song> = emptyList(),
        targetCount: Int = 25,
        onProgress: (String) -> Unit = {},
        searchSongs: suspend (String) -> List<Song> = { query ->
            YtMusicRepository.search(query, SearchFilter.SONGS)
                .getOrDefault(emptyList())
                .mapNotNull { row ->
                    when (row) {
                        is SearchResult.Track -> row.song
                        is SearchResult.TopTrack -> row.song
                        is SearchResult.Browse -> null
                    }
                }
        },
        fetchRadio: suspend (String) -> List<Song> = { videoId ->
            YtMusicRepository.radio(videoId).getOrDefault(emptyList())
        },
    ): VibeMixResult {
        val profile = parsePrompt(prompt)
        val matchTokens = buildMatchTokens(profile)

        onProgress("Matching your library & taste...")
        val localCandidates = mutableListOf<VibeMixTrack>()
        scoreLocalPool(likedSongs, matchTokens, VibeTrackOrigin.LIBRARY, "From your likes")
            .take(4)
            .let(localCandidates::addAll)
        scoreLocalPool(topReplayed, matchTokens, VibeTrackOrigin.LIBRARY, "Top replayed match")
            .take(3)
            .let(localCandidates::addAll)
        scoreLocalPool(recentHistory, matchTokens, VibeTrackOrigin.HISTORY, "Recently played match")
            .take(3)
            .let(localCandidates::addAll)

        onProgress("Searching YouTube Music vibes...")
        val searchHits = coroutineScope {
            profile.searchQueries.map { q ->
                async {
                    runCatching { searchSongs(q) }.getOrDefault(emptyList())
                        .map { song ->
                            VibeMixTrack(
                                song = song,
                                origin = VibeTrackOrigin.DISCOVERY,
                                reason = "Matched \"$q\"",
                            )
                        }
                }
            }.awaitAll().flatten()
        }

        val seedPool = if (profile.artistHints.isNotEmpty()) {
            val matched = (localCandidates + searchHits).filter { matchesArtistHint(it.song, profile.artistHints) }
            matched.ifEmpty { localCandidates + searchHits }
        } else {
            localCandidates + searchHits
        }
        val seedIds = seedPool.map { it.song.videoId }
            .filter { it.isNotBlank() }
            .distinct()
            .take(2)

        val radioHits = if (seedIds.isNotEmpty()) {
            onProgress("Expanding with radio graph...")
            coroutineScope {
                seedIds.map { seed ->
                    async {
                        runCatching { fetchRadio(seed) }.getOrDefault(emptyList())
                            .map { song ->
                                VibeMixTrack(
                                    song = song,
                                    origin = VibeTrackOrigin.RADIO,
                                    reason = "Radio neighbor",
                                )
                            }
                    }
                }.awaitAll().flatten()
            }
        } else {
            emptyList()
        }

        val merged = buildList {
            if (profile.artistHints.isNotEmpty()) {
                val all = localCandidates.take(6) + searchHits + radioHits
                val directMatches = all.filter { matchesArtistHint(it.song, profile.artistHints) }
                val others = all.filterNot { matchesArtistHint(it.song, profile.artistHints) }
                addAll(directMatches)
                addAll(others)
            } else {
                addAll(localCandidates.take(6))
                addAll(searchHits)
                addAll(radioHits)
            }
        }

        val curated = curateMix(
            raw = merged,
            targetCount = targetCount,
            allowLongTracks = profile.allowLongTracks,
            artistHints = profile.artistHints,
        )
        return VibeMixResult(profile = profile, tracks = curated)
    }

    private fun scoreLocalPool(
        songs: List<Song>,
        tokens: Set<String>,
        origin: VibeTrackOrigin,
        reason: String,
    ): List<VibeMixTrack> {
        if (songs.isEmpty() || tokens.isEmpty()) return emptyList()
        return songs.mapNotNull { song ->
            val haystack = "${song.title} ${song.artist} ${song.albumName.orEmpty()}".lowercase(Locale.ROOT)
            val score = tokens.count { tok -> tok.length >= 3 && haystack.contains(tok) }
            if (score > 0) score to VibeMixTrack(song, origin, reason) else null
        }
            .sortedByDescending { it.first }
            .map { it.second }
    }

    private fun curateMix(
        raw: List<VibeMixTrack>,
        targetCount: Int,
        allowLongTracks: Boolean,
        artistHints: List<String> = emptyList(),
    ): List<VibeMixTrack> {
        val seenIds = HashSet<String>()
        val seenNames = HashSet<String>()
        val artistCounts = HashMap<String, Int>()
        val pool = mutableListOf<VibeMixTrack>()

        for (item in raw) {
            val s = item.song
            if (s.videoId.isBlank() || s.title.isBlank()) continue
            if (!allowLongTracks) {
                val durMs = parseDurationMs(s.durationText)
                if (durMs != null && durMs > MAX_STANDARD_DURATION_MS) continue
            }
            if (!seenIds.add(s.videoId)) continue
            val normKey = normalizeKey("${s.title}|${s.artist}")
            if (!seenNames.add(normKey)) continue

            val artistKey = primaryArtistKey(s.artist)
            val isRequestedArtist = artistHints.isNotEmpty() && matchesArtistHint(s, artistHints)
            val maxForArtist = if (isRequestedArtist) MAX_SONGS_FOR_REQUESTED_ARTIST else MAX_SONGS_PER_ARTIST
            val count = artistCounts.getOrDefault(artistKey, 0)
            if (artistKey.isNotEmpty() && count >= maxForArtist) continue
            if (artistKey.isNotEmpty()) artistCounts[artistKey] = count + 1

            pool += item
            if (pool.size >= targetCount) break
        }

        // If the user explicitly asked for an artist, keep direct matches at the top in relevance order.
        if (artistHints.isNotEmpty() || pool.size <= 2) return pool
        val ordered = mutableListOf<VibeMixTrack>()
        val remaining = pool.toMutableList()
        while (remaining.isNotEmpty()) {
            val lastArtist = ordered.lastOrNull()?.let { primaryArtistKey(it.song.artist) }.orEmpty()
            val pickIdx = remaining.indexOfFirst {
                val k = primaryArtistKey(it.song.artist)
                k.isEmpty() || k != lastArtist
            }.takeIf { it >= 0 } ?: 0
            ordered += remaining.removeAt(pickIdx)
        }
        return ordered
    }

    private fun matchesArtistHint(song: Song, artistHints: List<String>): Boolean {
        val hay = "${song.artist} ${song.title}".lowercase(Locale.ROOT)
        return artistHints.any { hint ->
            val clean = hint.lowercase(Locale.ROOT).trim()
            if (clean.length < 2) return@any false
            if (hay.contains(clean)) return@any true
            val parts = clean.split(' ').filter { it.length >= 3 }
            parts.size >= 2 && parts.all { hay.contains(it) }
        }
    }

    private fun buildTitle(
        moods: List<String>,
        languages: List<String>,
        genres: List<String>,
        eras: List<String>,
        artistHints: List<String>,
        fallback: String,
    ): String {
        val left = buildList {
            addAll(moods.take(2).map { it.split('-').joinToString("-") { p -> p.replaceFirstChar(Char::titlecase) } })
            if (isEmpty() && eras.isNotEmpty()) add(eras.first().replaceFirstChar(Char::titlecase))
        }.joinToString(" ")
        val right = buildList {
            if (artistHints.isNotEmpty()) {
                add(artistHints.first().split(' ').joinToString(" ") { p -> p.replaceFirstChar(Char::titlecase) })
            } else {
                addAll(languages.take(1))
                addAll(genres.take(1))
            }
        }.joinToString(" ")

        return when {
            left.isNotEmpty() && right.isNotEmpty() -> "$left · $right"
            right.isNotEmpty() -> "$right Mix"
            left.isNotEmpty() -> "$left Mix"
            else -> fallback.replaceFirstChar(Char::titlecase).take(44)
        }
    }

    private fun buildMatchTokens(profile: VibeProfile): Set<String> {
        val raw = buildList {
            addAll(profile.moods)
            addAll(profile.languages)
            addAll(profile.genres)
            addAll(profile.eras)
            addAll(profile.artistHints)
            profile.rawPrompt.split(Regex("[^a-zA-Z0-9&'-]+")).forEach { w ->
                val lower = w.lowercase(Locale.ROOT)
                if (lower.length >= 3 && lower !in STOP_WORDS) add(lower)
            }
        }
        return raw.map { it.lowercase(Locale.ROOT) }.toSet()
    }

    private fun containsPhrase(haystack: String, phrase: String): Boolean {
        val escaped = Regex.escape(phrase)
        return Regex("""(?<![a-z0-9])$escaped(?![a-z0-9])""").containsMatchIn(haystack)
    }

    private fun normalizeKey(raw: String): String =
        raw.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun primaryArtistKey(artist: String): String =
        artist.substringBefore(',').substringBefore('&').substringBefore(" feat.").lowercase(Locale.ROOT).trim()

    private fun parseDurationMs(text: String?): Long? {
        if (text.isNullOrBlank()) return null
        val parts = text.trim().split(':').map { it.toLongOrNull() ?: return null }
        if (parts.isEmpty() || parts.size > 3) return null
        return parts.fold(0L) { acc, n -> acc * 60 + n } * 1000L
    }
}

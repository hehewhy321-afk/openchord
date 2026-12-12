// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.data.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShazamSignatureGeneratorTest {

    @Test
    fun `shazam signature generator produces exact deterministic signature`() {
        val samples = ByteArray(16_000 * 12 * 2)
        var noise = 12345
        for (index in 0 until samples.size / 2) {
            noise = noise * 1664525 + 1013904223
            val value = (noise ushr 16).toShort().toInt()
            samples[index * 2] = value.toByte()
            samples[index * 2 + 1] = (value shr 8).toByte()
        }
        repeat(2) {
            val signature = ShazamSignatureGenerator.fromI16(samples)
            assertEquals(13241, signature.length)
            assertEquals(-771824122, signature.hashCode())
        }
    }

    @Test
    fun `resampling preserves valid 16-bit alignment and target sample count`() {
        val input44k = ByteArray(44_100 * 2) { (it % 127).toByte() }
        val resampled16k = RecognitionAudio.resample16BitMono(input44k, 44_100, 16_000)
        assertEquals(0, resampled16k.size % 2)
        assertTrue(resampled16k.size in 31_800..32_200)
    }

    @Test
    fun `parses shazam discovery json payload and extracts metadata`() {
        val sampleJson = """
            {
              "tagid": "tag-9",
              "track": {
                "key": "551234",
                "title": "Blinding Lights",
                "subtitle": "The Weeknd",
                "isrc": "USUG11904206",
                "url": "https://www.shazam.com/track/551234",
                "images": {
                  "coverart": "https://img.example/art.jpg",
                  "coverarthq": "https://img.example/art_hq.jpg"
                },
                "genres": { "primary": "Pop" },
                "hub": {
                  "options": [
                    {
                      "type": "VIDEO",
                      "actions": [{ "uri": "https://youtu.be/4NRXx6U8ABQ" }]
                    },
                    {
                      "providername": "applemusic",
                      "actions": [{ "uri": "https://music.apple.com/track/1" }]
                    }
                  ],
                  "providers": [
                    {
                      "caption": "Open in Spotify",
                      "actions": [{ "uri": "https://open.spotify.com/track/0VjIjW4GlUZAMYd2vXMi3b" }]
                    }
                  ]
                },
                "sections": [
                  {
                    "type": "SONG",
                    "metadata": [
                      { "title": "Album", "text": "After Hours" },
                      { "title": "Released", "text": "2019" },
                      { "title": "Label", "text": "Republic Records" }
                    ]
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = ShazamRecognitionClient.parseResult(sampleJson, nowMs = 1_700_000_000_000L)
        assertNotNull(parsed)
        parsed!!
        assertEquals("551234", parsed.trackId)
        assertEquals("Blinding Lights", parsed.title)
        assertEquals("The Weeknd", parsed.artist)
        assertEquals("After Hours", parsed.album)
        assertEquals("2019", parsed.releaseDate)
        assertEquals("Republic Records", parsed.label)
        assertEquals("Pop", parsed.genre)
        assertEquals("4NRXx6U8ABQ", parsed.youtubeVideoId)
        assertEquals("https://img.example/art_hq.jpg", parsed.coverArtHqUrl)
        assertNull(ShazamRecognitionClient.parseResult("""{"matches":[]}"""))
    }
}

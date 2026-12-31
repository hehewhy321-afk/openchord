package com.music.openchord.desktop.audio

import com.music.bitchord.playback.audiolab.AudioTap
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopAudioMeterTest {

    @After
    fun tearDown() {
        AudioTap.clearExternalLevels()
    }

    @Test
    fun parsesStereoAstatsMetadataAndPushesExternalLevels() {
        val json = Json.parseToJsonElement(
            """
            {
              "lavfi.astats.1.RMS_level": "-12.0",
              "lavfi.astats.2.RMS_level": "-24.0",
              "lavfi.astats.1.Peak_level": "-3.0",
              "lavfi.astats.2.Peak_level": "-9.0",
              "lavfi.astats.Overall.Zero_crossings_rate": "0.175",
              "lavfi.astats.Overall.Crest_factor": "4.0"
            }
            """.trimIndent(),
        )

        val parsed = DesktopAudioMeter.parse(json)
        assertNotNull(parsed)
        assertTrue(parsed!!.leftRms > parsed.rightRms)
        assertTrue(parsed.leftPeak > parsed.leftRms)
        assertEquals(0.5f, parsed.zcr, 0.02f)
        assertTrue(parsed.crestDb > 10f)

        assertTrue(DesktopAudioMeter.ingest(json))
        val pushed = AudioTap.currentExternalLevels()
        assertNotNull(pushed)
        assertEquals(parsed.leftRms, pushed!!.leftRms, 0.001f)
    }

    @Test
    fun handlesSilenceAndInfStringsGracefully() {
        val json = Json.parseToJsonElement(
            """
            {
              "lavfi.astats.1.RMS_level": "-inf",
              "lavfi.astats.2.RMS_level": "-inf",
              "lavfi.astats.1.Peak_level": "-inf",
              "lavfi.astats.2.Peak_level": "-inf"
            }
            """.trimIndent(),
        )
        val parsed = DesktopAudioMeter.parse(json)
        assertNotNull(parsed)
        assertEquals(0f, parsed!!.leftRms, 0.001f)
        assertEquals(0f, parsed.rightRms, 0.001f)
    }

    @Test
    fun returnsNullOnMalformedPayload() {
        assertNull(DesktopAudioMeter.parse(Json.parseToJsonElement("{}")))
        assertNull(DesktopAudioMeter.parse(null))
    }
}

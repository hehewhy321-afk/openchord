package com.music.openchord.desktop

import com.music.bitchord.data.model.Song
import com.music.bitchord.ui.AppUi
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.schabi.newpipe.extractor.NewPipe

class DesktopSmokeTest {
    @Test
    fun `shared models and app info resolve cleanly on desktop jvm`() {
        val song = Song(videoId = "abc", title = "Test", artist = "Artist", thumbnailUrl = null)
        assertEquals("abc", song.videoId)
        assertEquals("OpenChord", DesktopAppInfo.APP_NAME)
        assertTrue(DesktopAppInfo.versionName().matches(Regex("""\d+\.\d+\.\d+.*""")))
    }

    @Test
    fun `runtime dependencies resolve cleanly on desktop jvm`() {
        assertNotNull(AppUi)
        assertNotNull(NewPipe::class.java)
        assertNotNull(Dispatchers.Main)
    }
}

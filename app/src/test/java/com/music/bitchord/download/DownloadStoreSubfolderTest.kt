// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadStoreSubfolderTest {

    @Test
    fun sanitizeSubfolderStripsIllegalCharactersAndWhitespace() {
        assertEquals("Late Night Vibes", DownloadStore.sanitizeSubfolder("Late/Night: Vibes*?"))
        assertNull(DownloadStore.sanitizeSubfolder("   ...  "))
        assertNull(DownloadStore.sanitizeSubfolder(null))
    }

    @Test
    fun relativePathForUsesOpenChordRootAndOptionalPlaylistFolder() {
        assertEquals("Music/OpenChord", DownloadStore.relativePathFor(null))
        assertEquals("Music/OpenChord/Workout Mix", DownloadStore.relativePathFor("Workout Mix"))
        assertEquals("Music/OpenChord/Indie Urdu", DownloadStore.relativePathFor("Indie/Urdu"))
    }
}

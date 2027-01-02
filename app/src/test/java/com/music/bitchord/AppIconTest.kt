// SPDX-License-Identifier: GPL-3.0-or-later

package com.music.bitchord

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

class AppIconTest {

    @Test
    fun allFiveGlassCassetteIconsRegistered() {
        assertEquals(
            listOf(AppIcon.Default, AppIcon.Futuristic, AppIcon.Glossy, AppIcon.Crystal, AppIcon.Retro),
            AppIcon.entries,
        )
        assertEquals("LauncherDefault", AppIcon.Default.alias)
        assertEquals(R.mipmap.ic_launcher, AppIcon.Default.iconRes)
        assertEquals(R.string.app_icon_default, AppIcon.Default.labelRes)
        assertTrue(AppIcon.entries.all { it.previewRes != null })
    }

    @Test
    fun manifestDeclaresAllFiveLauncherAliasesWithOnlyDefaultEnabled() {
        val projectRoot = File(".").canonicalFile
        val manifestFile = if (File(projectRoot, "app/src/main/AndroidManifest.xml").exists()) {
            File(projectRoot, "app/src/main/AndroidManifest.xml")
        } else {
            File(projectRoot, "src/main/AndroidManifest.xml")
        }
        assertTrue("AndroidManifest.xml must exist", manifestFile.exists())

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifestFile)
        val aliases = doc.getElementsByTagName("activity-alias")
        assertEquals(5, aliases.length)

        val expected = mapOf(
            ".LauncherDefault" to "true",
            ".LauncherFuturistic" to "false",
            ".LauncherGlossy" to "false",
            ".LauncherCrystal" to "false",
            ".LauncherRetro" to "false",
        )
        for (i in 0 until aliases.length) {
            val alias = aliases.item(i) as Element
            val name = alias.getAttribute("android:name")
            assertEquals("Unexpected enabled state for $name", expected[name], alias.getAttribute("android:enabled"))
            assertEquals(".MainActivity", alias.getAttribute("android:targetActivity"))
        }
    }
}

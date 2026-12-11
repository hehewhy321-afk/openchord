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
    fun onlyDefaultOpenChordIconRemains() {
        assertEquals(listOf(AppIcon.Default), AppIcon.entries)
        assertEquals("LauncherDefault", AppIcon.Default.alias)
        assertEquals(R.mipmap.ic_launcher, AppIcon.Default.iconRes)
        assertEquals(R.string.app_icon_default, AppIcon.Default.labelRes)
    }

    @Test
    fun manifestDeclaresOnlyEnabledDefaultLauncherAlias() {
        val projectRoot = File(".").canonicalFile
        val manifestFile = if (File(projectRoot, "app/src/main/AndroidManifest.xml").exists()) {
            File(projectRoot, "app/src/main/AndroidManifest.xml")
        } else {
            File(projectRoot, "src/main/AndroidManifest.xml")
        }
        assertTrue("AndroidManifest.xml must exist", manifestFile.exists())

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifestFile)
        val aliases = doc.getElementsByTagName("activity-alias")
        assertEquals(1, aliases.length)

        val alias = aliases.item(0) as Element
        assertEquals(".LauncherDefault", alias.getAttribute("android:name"))
        assertEquals("true", alias.getAttribute("android:enabled"))
        assertEquals(".MainActivity", alias.getAttribute("android:targetActivity"))
    }
}

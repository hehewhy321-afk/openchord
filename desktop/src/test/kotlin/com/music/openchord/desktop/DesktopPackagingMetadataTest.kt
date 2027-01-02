package com.music.openchord.desktop

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path

class DesktopPackagingMetadataTest {

    private fun repoRoot(): Path {
        var current: Path? = Path.of("").toAbsolutePath().normalize()
        while (current != null) {
            if (Files.isRegularFile(current.resolve("settings.gradle.kts")) &&
                Files.isDirectory(current.resolve("desktop"))
            ) {
                return current
            }
            current = current.parent
        }
        error("Could not locate monorepo root containing settings.gradle.kts and desktop/")
    }

    private fun readRepoFile(relativePath: String): String {
        val path = repoRoot().resolve(relativePath)
        assertTrue("Expected file to exist: $relativePath", Files.isRegularFile(path))
        return Files.readString(path)
    }

    @Test
    fun `linux png icon is a valid 512x512 RGBA PNG`() {
        val iconPath = repoRoot().resolve("desktop/packaging/linux/openchord.png")
        assertTrue("Missing desktop/packaging/linux/openchord.png", Files.isRegularFile(iconPath))
        val bytes = Files.readAllBytes(iconPath)
        assertTrue("PNG file too small", bytes.size > 32)

        val expectedMagic = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        )
        assertArrayEquals("Invalid PNG magic header", expectedMagic, bytes.copyOfRange(0, 8))

        val ihdr = ByteBuffer.wrap(bytes, 16, 10).order(ByteOrder.BIG_ENDIAN)
        val width = ihdr.int
        val height = ihdr.int
        val bitDepth = ihdr.get().toInt() and 0xFF
        val colorType = ihdr.get().toInt() and 0xFF
        assertEquals(512, width)
        assertEquals(512, height)
        assertEquals(8, bitDepth)
        assertEquals("Expected RGBA color type (6)", 6, colorType)
    }

    @Test
    fun `windows ico icon has valid ICO magic and multi-size entries`() {
        val icoPath = repoRoot().resolve("desktop/packaging/windows/openchord.ico")
        assertTrue("Missing desktop/packaging/windows/openchord.ico", Files.isRegularFile(icoPath))
        val bytes = Files.readAllBytes(icoPath)
        assertTrue("ICO file too small", bytes.size > 6 + 16 * 4)

        val expectedMagic = byteArrayOf(0x00, 0x00, 0x01, 0x00)
        assertArrayEquals("Invalid ICO magic header", expectedMagic, bytes.copyOfRange(0, 4))

        val count = ByteBuffer.wrap(bytes, 4, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
        assertTrue("Expected at least 4 icon sizes (16, 32, 48, 256), got $count", count >= 4)

        val sizes = (0 until count).map { i ->
            val offset = 6 + i * 16
            val w = bytes[offset].toInt() and 0xFF
            val h = bytes[offset + 1].toInt() and 0xFF
            (if (w == 0) 256 else w) to (if (h == 0) 256 else h)
        }.toSet()
        assertTrue(
            "Expected standard Windows icon sizes (16, 32, 48, 256), got $sizes",
            sizes.containsAll(setOf(16 to 16, 32 to 32, 48 to 48, 256 to 256)),
        )
    }

    @Test
    fun `linux desktop entry complies with XDG Desktop Entry spec`() {
        val content = readRepoFile("desktop/packaging/linux/openchord.desktop")
        val lines = content.lines().map { it.trim() }
        assertTrue("Must start with [Desktop Entry]", lines.firstOrNull() == "[Desktop Entry]")
        assertTrue(lines.contains("Type=Application"))
        assertTrue(lines.contains("Name=OpenChord"))
        assertTrue(lines.contains("Exec=openchord"))
        assertTrue(lines.contains("Icon=openchord"))
        assertTrue(lines.contains("Terminal=false"))
        assertTrue(lines.contains("Categories=AudioVideo;Audio;Music;Player;"))
    }

    @Test
    fun `linux AppRun sets HERE, exports PATH, and launches OpenChord binary`() {
        val content = readRepoFile("desktop/packaging/linux/AppRun")
        assertTrue("AppRun must use #!/bin/sh", content.startsWith("#!/bin/sh"))
        assertTrue("AppRun must define HERE", content.contains("HERE="))
        assertTrue("AppRun must export PATH with \$HERE/usr/bin", content.contains("PATH=\"\$HERE/usr/bin:\$PATH\""))
        assertTrue(
            "AppRun must exec OpenChord binary",
            content.contains("exec \"\$HERE/opt/openchord/bin/OpenChord\" \"\$@\""),
        )
    }

    @Test
    fun `linux nfpm config packages opt openchord, desktop metadata, and mpv dependency`() {
        val content = readRepoFile("desktop/packaging/linux/nfpm.yaml")
        assertTrue(content.contains("name: \"openchord\"") || content.contains("name: openchord"))
        assertTrue(content.contains("\${VERSION}"))
        assertTrue(content.contains("mpv"))
        assertTrue(content.contains("depends:"))
        assertTrue(content.contains("/opt/openchord"))
        assertTrue(content.contains("/usr/bin/openchord"))
        assertTrue(content.contains("/usr/share/applications/openchord.desktop"))
        assertTrue(content.contains("/usr/share/icons/hicolor/512x512/apps/openchord.png"))
    }

    @Test
    fun `linux build script builds AppImage, deb, rpm, and tar gz`() {
        val content = readRepoFile("desktop/packaging/linux/build-linux-packages.sh")
        assertTrue(content.contains("set -euo pipefail"))
        assertTrue(content.contains("appimagetool"))
        assertTrue(content.contains("nfpm"))
        assertTrue(content.contains("deb"))
        assertTrue(content.contains("rpm"))
        assertTrue(content.contains(".AppImage"))
        assertTrue(content.contains(".tar.gz"))
    }

    @Test
    fun `windows stage-mpv script verifies SHA-256 and checks mpv exe`() {
        val content = readRepoFile("desktop/packaging/windows/stage-mpv.ps1")
        assertTrue(content.contains("Get-FileHash"))
        assertTrue(content.contains("SHA256"))
        assertTrue(content.contains("mpv.exe"))
        assertTrue(content.contains("bin"))
    }

    @Test
    fun `release workflow includes desktop jobs and preserves android phone wear and tv jobs`() {
        val content = readRepoFile(".github/workflows/release.yml")

        // Preserve existing Android Phone, Wear, TV jobs & signing intact
        assertTrue(content.contains("build-phone-wear:"))
        assertTrue(content.contains(":app:assembleProdRelease"))
        assertTrue(content.contains("OpenChordWear-"))
        assertTrue(content.contains("build-tv:"))
        assertTrue(content.contains(":tv:assembleProdRelease"))
        assertTrue(content.contains("OpenChordTV-"))
        assertTrue(content.contains("KEYSTORE_BASE64"))

        // Desktop jobs
        assertTrue(content.contains("build-desktop-windows:"))
        assertTrue(content.contains("runs-on: windows-latest"))
        assertTrue(content.contains(":desktop:createReleaseDistributable"))
        assertTrue(content.contains(":desktop:packageReleaseExe"))
        assertTrue(content.contains("stage-mpv.ps1"))
        assertTrue(content.contains("windows-x64-setup.exe"))
        assertTrue(content.contains("windows-x64-portable.zip"))

        assertTrue(content.contains("build-desktop-linux:"))
        assertTrue(content.contains("runs-on: ubuntu-latest"))
        assertTrue(content.contains("build-linux-packages.sh"))
        assertTrue(content.contains("appimagetool"))
        assertTrue(content.contains("nfpm"))

        // Publish job wiring
        assertTrue(
            content.contains(
                "needs: [resolve, test, build-phone-wear, build-tv, build-desktop-windows, build-desktop-linux]",
            ),
        )
        assertTrue(content.contains("generate_release_notes: false"))
        assertTrue(content.contains("RELEASE_NOTES.md"))
    }

    @Test
    fun `desktop nativeDistributions bundles jdk jsobject and required runtime modules for WebView`() {
        val content = readRepoFile("desktop/build.gradle.kts")
        assertTrue("nativeDistributions must declare modules(...)", content.contains("modules("))
        assertTrue("JavaFX WebView requires jdk.jsobject to avoid JNI FindClass crash", content.contains("\"jdk.jsobject\""))
        assertTrue("Desktop JS/network stack requires java.scripting and java.net.http", content.contains("\"java.scripting\"") && content.contains("\"java.net.http\""))
        assertTrue("Desktop SMB proxy requires jdk.httpserver", content.contains("\"jdk.httpserver\""))
        assertFalse("Unused java.instrument should be omitted from runtime image", content.contains("\"java.instrument\""))
        assertFalse("Unused java.sql should be omitted from runtime image", content.contains("\"java.sql\""))
        assertFalse("Unused jdk.dynalink should be omitted from runtime image", content.contains("\"jdk.dynalink\""))
    }

    @Test
    fun `windows nativeDistributions enables desktop shortcut, start menu, and GUI-only install options`() {
        val content = readRepoFile("desktop/build.gradle.kts")
        val windowsBlock = content.substringAfter("windows {", "").substringBefore("}", "")
        assertTrue("Expected windows { ... } block in desktop/build.gradle.kts", windowsBlock.isNotBlank())
        assertTrue("Windows installer must enable desktop shortcut by default", windowsBlock.contains("shortcut = true"))
        assertTrue("Windows installer must enable Start Menu entry", windowsBlock.contains("menu = true"))
        assertTrue("Windows installer must use per-user install", windowsBlock.contains("perUserInstall = true"))
        assertTrue("Windows installer must allow directory chooser", windowsBlock.contains("dirChooser = true"))
        assertTrue("Windows installer must set menuGroup = \"OpenChord\"", windowsBlock.contains("menuGroup = \"OpenChord\""))
        assertTrue("Windows app must disable console window (console = false)", windowsBlock.contains("console = false"))
    }
}

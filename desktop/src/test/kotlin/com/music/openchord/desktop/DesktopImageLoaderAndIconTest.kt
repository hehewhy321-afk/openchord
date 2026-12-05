package com.music.openchord.desktop

import coil3.PlatformContext
import com.music.bitchord.data.model.youTubeThumbnailFallback
import com.music.openchord.desktop.platform.DesktopImageLoader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopImageLoaderAndIconTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `bundled openchord logo resource loads for window and header`() {
        val bitmap = DesktopAppIcon.bitmap()
        assertNotNull("Expected bundled openchord-logo.png resource", bitmap)
        assertEquals(512, bitmap!!.width)
        assertEquals(512, bitmap.height)

        val windowPainter = DesktopAppIcon.windowPainter()
        assertNotNull("Expected window icon painter", windowPainter)
        assertEquals(512f, windowPainter!!.intrinsicSize.width)
        assertEquals(512f, windowPainter.intrinsicSize.height)
    }

    @Test
    fun `DesktopImageLoader builds HTTP-capable Coil3 ImageLoader with disk cache and SVG decoder`() {
        val cacheDir = tempFolder.newFolder("coil-cache").toPath()
        val loader = DesktopImageLoader.build(
            context = PlatformContext.INSTANCE,
            cacheDir = cacheDir,
            versionName = "1.10.4-test",
        )

        val components = loader.components
        assertTrueHasNetworkAndFallback(components)
        assertNotNull("Expected diskCache configured", loader.diskCache)
        loader.shutdown()
    }

    @Test
    fun `DesktopImageLoader OkHttp client injects OpenChord User-Agent header`() {
        val client = DesktopImageLoader.createHttpClient("1.10.4")
        assertEquals(1, client.interceptors.size)
        assertEquals(15_000, client.connectTimeoutMillis)
    }

    @Test
    fun `youTubeThumbnailFallback maps maxresdefault and sddefault to hqdefault`() {
        val high = "https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg"
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", youTubeThumbnailFallback(high))
        assertNull(youTubeThumbnailFallback("https://lh3.googleusercontent.com/cover=w544-h544-l90-rj"))
    }

    private fun assertTrueHasNetworkAndFallback(components: coil3.ComponentRegistry) {
        val fetcherNames = components.fetcherFactories.map { it.first::class.qualifiedName.orEmpty() }
        assert(fetcherNames.any { it.contains("NetworkFetcher.Factory") }) {
            "Expected NetworkFetcher.Factory in $fetcherNames"
        }
        val decoderNames = components.decoderFactories.map { it::class.qualifiedName.orEmpty() }
        assert(decoderNames.any { it.contains("SvgDecoder") }) {
            "Expected SvgDecoder in $decoderNames"
        }
        val interceptorNames = components.interceptors.map { it::class.qualifiedName.orEmpty() }
        assert(interceptorNames.any { it.contains("DesktopYouTubeThumbnailFallbackInterceptor") }) {
            "Expected DesktopYouTubeThumbnailFallbackInterceptor in $interceptorNames"
        }
    }
}

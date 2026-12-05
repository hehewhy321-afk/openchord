package com.music.openchord.desktop.platform

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.intercept.Interceptor
import coil3.memory.MemoryCache
import coil3.network.HttpException
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.request.crossfade
import coil3.svg.SvgDecoder
import com.music.bitchord.data.model.youTubeThumbnailFallback
import com.music.openchord.desktop.DesktopAppInfo
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Falls back to YouTube's always-present `hqdefault` thumbnail when a larger
 * resolution requested by [artworkAt][com.music.bitchord.data.model.artworkAt] returns HTTP 404.
 */
internal class DesktopYouTubeThumbnailFallbackInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data as? String ?: return chain.proceed()
        val fallback = youTubeThumbnailFallback(url) ?: return chain.proceed()
        if (url !in missingUrls) {
            val result = chain.proceed()
            if (result !is ErrorResult) return result
            if ((result.throwable as? HttpException)?.response?.code == 404) {
                missingUrls.add(url)
            }
        }
        return chain.withRequest(request.newBuilder().data(fallback).build()).proceed()
    }

    private companion object {
        val missingUrls: MutableSet<String> = ConcurrentHashMap.newKeySet()
    }
}

/**
 * Installs Coil 3's global [SingletonImageLoader] for OpenChord Desktop with OkHttp
 * networking, SVG decoding, YouTube thumbnail 404 fallback, and bounded caches.
 */
object DesktopImageLoader {

    internal fun createHttpClient(versionName: String = DesktopAppInfo.versionName()): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header(
                            "User-Agent",
                            "OpenChord/$versionName (Desktop; +https://github.com/hehewhy321-afk/openchord)",
                        )
                        .build(),
                )
            }
            .build()

    fun build(
        context: PlatformContext,
        cacheDir: Path,
        versionName: String = DesktopAppInfo.versionName(),
    ): ImageLoader {
        val client = createHttpClient(versionName)
        return ImageLoader.Builder(context)
            .components {
                add(DesktopYouTubeThumbnailFallbackInterceptor())
                add(SvgDecoder.Factory())
                add(OkHttpNetworkFetcherFactory(callFactory = { client }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(100L * 1024 * 1024)
                    .build()
            }
            .crossfade(200)
            .build()
    }

    fun install(
        cacheDir: Path,
        versionName: String = DesktopAppInfo.versionName(),
    ) {
        SingletonImageLoader.setSafe { context ->
            build(context = context, cacheDir = cacheDir, versionName = versionName)
        }
    }
}

package com.music.bitchord.playback

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.drm.ExoMediaDrm
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.MediaDrmCallback
import com.music.bitchord.data.Http
import com.music.bitchord.data.sources.builtin.WidevineDrmSpec
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Connects [WidevineDrmSpec] returned by built-in DRM sources (such as Apple Music)
 * to Media3's [DrmSessionManagerProvider] without affecting non-DRM tracks.
 */
@OptIn(UnstableApi::class)
object WidevineDrmBridge {
    private val activeSpecs = ConcurrentHashMap<String, WidevineDrmSpec>()
    @Volatile
    private var latestSpec: WidevineDrmSpec? = null

    fun register(mediaId: String?, spec: WidevineDrmSpec?) {
        latestSpec = spec
        if (mediaId == null) return
        if (spec == null) {
            activeSpecs.remove(mediaId)
        } else {
            activeSpecs[mediaId] = spec
        }
    }

    fun clear(mediaId: String?) {
        if (mediaId != null) activeSpecs.remove(mediaId)
    }

    fun provider(): DrmSessionManagerProvider = DrmSessionManagerProvider { item: MediaItem ->
        val spec = activeSpecs[item.mediaId] ?: latestSpec
        if (spec == null) {
            DrmSessionManager.DRM_UNSUPPORTED
        } else {
            buildManager(spec)
        }
    }

    private fun buildManager(spec: WidevineDrmSpec): DrmSessionManager {
        val callback = object : MediaDrmCallback {
            override fun executeProvisionRequest(
                uuid: UUID,
                request: ExoMediaDrm.ProvisionRequest,
            ): MediaDrmCallback.Response {
                val url = "${request.defaultUrl}&signedRequest=${String(request.data, Charsets.UTF_8)}"
                val call = Request.Builder()
                    .url(url)
                    .post(ByteArray(0).toRequestBody("application/octet-stream".toMediaType()))
                    .build()
                Http.client.newCall(call).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("Widevine provisioning failed (${response.code})")
                    }
                    return MediaDrmCallback.Response(response.body.bytes())
                }
            }

            override fun executeKeyRequest(
                uuid: UUID,
                request: ExoMediaDrm.KeyRequest,
            ): MediaDrmCallback.Response = MediaDrmCallback.Response(spec.acquireLicense(request.data))
        }
        return DefaultDrmSessionManager.Builder()
            .setUuidAndExoMediaDrmProvider(C.WIDEVINE_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
            .build(callback)
    }
}

package com.prism.player

import android.app.Application
import com.prism.player.core.server.ServerSessions
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.prism.player.core.cache.ImageCacheHelper
import com.prism.player.core.player.ImageIntegrityLogic
import com.prism.player.core.player.PrismDiagLog
import com.prism.player.core.settings.PrismPreferences
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class PrismApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        com.prism.player.core.network.PrismUserAgent.init()
        ServerSessions.init(this)
        val diagEnabled = getSharedPreferences("prism_settings", MODE_PRIVATE)
            .getBoolean("diagnostic_logging_enabled", false)
        PrismDiagLog.init(this, enabled = diagEnabled)
        com.prism.player.core.player.StartupHistory.setEnabled(diagEnabled)
        if (!diagEnabled) {
            PrismDiagLog.clear()
        }
        // Old versions persisted episode matches. Never load or recreate that file.
        java.util.concurrent.ForkJoinPool.commonPool().execute {
            deleteFile("danmaku_series_bindings.json")
        }
    }

    override fun newImageLoader(): ImageLoader {
        val prefs = PrismPreferences(this)
        val limitMb = prefs.settings.value.imageCacheLimitMb.coerceIn(200, 300)
        return ImageLoader.Builder(this)
            .okHttpClient {
                com.prism.player.core.network.PrismHttp.builder()
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(25, TimeUnit.SECONDS)
                    .retryOnConnectionFailure(true)
                    .addInterceptor { chain ->
                        val req = chain.request()
                        val path = req.url.encodedPath
                        val account = if (path.contains("/api/v1/sys/img/")) ServerSessions.imageAccount(req.url) else null
                        val baseReq = if (req.header("User-Agent").isNullOrBlank()) {
                            req.newBuilder().header("User-Agent", com.prism.player.core.network.PrismUserAgent.default).build()
                        } else req
                        val finalReq = if (account != null) {
                            val auth = runCatching { com.prism.player.core.server.FeiniuMediaClient.computeAuthx(path, "") }
                                .getOrElse { throw java.io.IOException("飞牛签名不可用", it) }
                            baseReq.newBuilder()
                                .header("X-Trim-Client", "web")
                                .header("X-Trim-Client-Version", "631")
                                .header("X-Trim-Device-Id", ServerSessions.identity.id(account.id, account.username))
                                .header("authx", auth)
                                .header("Authorization", account.accessToken).build()
                        } else baseReq
                        fun fetchVerified(request: okhttp3.Request): Pair<okhttp3.Response, Boolean> {
                            val resp = chain.proceed(request)
                            if (!resp.isSuccessful) return resp to true
                            val body = resp.body ?: return resp to false
                            val ct = resp.header("Content-Type")
                            val declaredLen = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                            val mediaType = body.contentType()
                            val bytes = body.bytes()
                            val complete = ImageIntegrityLogic.isCompleteImageBytes(bytes, ct, declaredLen)
                            val rebuilt = resp.newBuilder().body(bytes.toResponseBody(mediaType)).build()
                            return rebuilt to complete
                        }
                        val (firstResp, firstOk) = fetchVerified(finalReq)
                        if (firstOk) return@addInterceptor firstResp
                        firstResp.close()
                        val retryReq = finalReq.newBuilder().header("Connection", "close").build()
                        val (retryResp, retryOk) = fetchVerified(retryReq)
                        if (retryOk) return@addInterceptor retryResp
                        retryResp.close()
                        throw IOException("Truncated image response")
                    }
                    .build()
            }
            .components {
                add(SvgDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, ImageCacheHelper.IMAGE_CACHE_DIR))
                    .maxSizeBytes(limitMb.toLong() * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(false)
            .build()
    }
}

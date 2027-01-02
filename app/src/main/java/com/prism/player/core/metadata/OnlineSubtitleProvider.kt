package com.prism.player.core.metadata

import android.content.Context
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class OnlineSubtitleResult(
    val source: String,
    val title: String,
    val language: String,
    val downloadUrl: String,
    val fileExt: String = "srt"
)

/**
 * 在线字幕搜索与下载（支持 SubDL / OpenSubtitles / 射手网 Assrt API）。
 * 仅请求用户已在「设置 → 字幕与音轨」填写有效 API Key / Token 的源。
 */
object OnlineSubtitleProvider {
    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun hasAnyConfiguredApi(subdlKey: String, openSubKey: String, assrtToken: String): Boolean {
        return subdlKey.isNotBlank() || openSubKey.isNotBlank() || assrtToken.isNotBlank()
    }

    suspend fun search(
        query: String,
        tmdbId: String? = null,
        imdbId: String? = null,
        subdlApiKey: String = "",
        openSubtitlesApiKey: String = "",
        assrtApiToken: String = ""
    ): List<OnlineSubtitleResult> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank() && tmdbId.isNullOrBlank() && imdbId.isNullOrBlank()) return@withContext emptyList()
        coroutineScope {
            val tasks = buildList {
                if (subdlApiKey.isNotBlank()) {
                    add(async { searchSubdl(cleanQuery, tmdbId, imdbId, subdlApiKey.trim()) })
                }
                if (openSubtitlesApiKey.isNotBlank()) {
                    add(async { searchOpenSubtitles(cleanQuery, tmdbId, imdbId, openSubtitlesApiKey.trim()) })
                }
                if (assrtApiToken.isNotBlank()) {
                    add(async { searchAssrt(cleanQuery, assrtApiToken.trim()) })
                }
            }
            tasks.awaitAll().flatten()
        }
    }

    private fun searchSubdl(query: String, tmdbId: String?, imdbId: String?, apiKey: String): List<OnlineSubtitleResult> {
        return runCatching {
            val params = buildList {
                add("api_key=${enc(apiKey)}")
                add("languages=ZH,EN")
                if (!imdbId.isNullOrBlank()) add("imdb_id=${enc(imdbId)}")
                else if (!tmdbId.isNullOrBlank()) add("tmdb_id=${enc(tmdbId)}")
                else add("film_name=${enc(query)}")
            }.joinToString("&")
            val req = Request.Builder().url("https://api.subdl.com/api/v1/subtitles?$params").get().build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("subtitles") ?: return@use emptyList()
                buildList {
                    for (i in 0 until arr.length().coerceAtMost(15)) {
                        val o = arr.optJSONObject(i) ?: continue
                        val rawUrl = o.optString("url").trim()
                        if (rawUrl.isEmpty()) continue
                        val fullUrl = if (rawUrl.startsWith("http", true)) rawUrl else "https://dl.subdl.com$rawUrl"
                        add(
                            OnlineSubtitleResult(
                                source = "SubDL",
                                title = o.optString("release_name", o.optString("name", "SubDL Subtitle")),
                                language = o.optString("lang", "ZH"),
                                downloadUrl = fullUrl,
                                fileExt = if (fullUrl.contains(".ass", true)) "ass" else "srt"
                            )
                        )
                    }
                }
            }
        }.getOrElse {
            Log.w("PrismHUD", "[ONLINE-SUB] SubDL 搜索失败: ${it.message}")
            emptyList()
        }
    }

    private fun searchOpenSubtitles(query: String, tmdbId: String?, imdbId: String?, apiKey: String): List<OnlineSubtitleResult> {
        return runCatching {
            val params = buildList {
                add("languages=zh-cn,zh-tw,en")
                if (!imdbId.isNullOrBlank()) add("imdb_id=${enc(imdbId.removePrefix("tt"))}")
                else if (!tmdbId.isNullOrBlank()) add("tmdb_id=${enc(tmdbId)}")
                else add("query=${enc(query)}")
            }.joinToString("&")
            val req = Request.Builder()
                .url("https://api.opensubtitles.com/api/v1/subtitles?$params")
                .header("Api-Key", apiKey)
                .header("User-Agent", com.prism.player.core.network.PrismUserAgent.default)
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("data") ?: return@use emptyList()
                buildList {
                    for (i in 0 until arr.length().coerceAtMost(15)) {
                        val attrs = arr.optJSONObject(i)?.optJSONObject("attributes") ?: continue
                        val files = attrs.optJSONArray("files") ?: continue
                        val firstFile = files.optJSONObject(0) ?: continue
                        val fileId = firstFile.optLong("file_id", -1L)
                        if (fileId <= 0L) continue
                        val fname = firstFile.optString("file_name", attrs.optString("release", "OpenSubtitles"))
                        add(
                            OnlineSubtitleResult(
                                source = "OpenSubtitles",
                                title = fname,
                                language = attrs.optString("language", "zh"),
                                downloadUrl = "opensubtitles-file://$fileId|$apiKey",
                                fileExt = if (fname.endsWith(".ass", true)) "ass" else "srt"
                            )
                        )
                    }
                }
            }
        }.getOrElse {
            Log.w("PrismHUD", "[ONLINE-SUB] OpenSubtitles 搜索失败: ${it.message}")
            emptyList()
        }
    }

    private fun searchAssrt(query: String, token: String): List<OnlineSubtitleResult> {
        return runCatching {
            val req = Request.Builder()
                .url("https://api.assrt.net/v1/sub/search?token=${enc(token)}&q=${enc(query)}&cnt=12")
                .get()
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val arr = JSONObject(resp.body?.string().orEmpty())
                    .optJSONObject("sub")?.optJSONArray("subs") ?: return@use emptyList()
                buildList {
                    for (i in 0 until arr.length().coerceAtMost(12)) {
                        val o = arr.optJSONObject(i) ?: continue
                        val subId = o.optLong("id", -1L)
                        if (subId <= 0L) continue
                        val detailUrl = o.optString("url").ifBlank { "assrt-id://$subId|$token" }
                        add(
                            OnlineSubtitleResult(
                                source = "射手网",
                                title = o.optString("native_name", o.optString("videoname", "Assrt #$subId")),
                                language = o.optJSONObject("lang")?.optString("desc", "中文").orEmpty().ifBlank { "中文" },
                                downloadUrl = if (detailUrl.startsWith("http", true)) detailUrl else "assrt-id://$subId|$token",
                                fileExt = o.optString("subtype", "srt").lowercase().ifBlank { "srt" }
                            )
                        )
                    }
                }
            }
        }.getOrElse {
            Log.w("PrismHUD", "[ONLINE-SUB] Assrt 搜索失败: ${it.message}")
            emptyList()
        }
    }

    suspend fun downloadToCache(context: Context, item: OnlineSubtitleResult): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val realUrl = when {
                item.downloadUrl.startsWith("assrt-id://") -> {
                    val payload = item.downloadUrl.removePrefix("assrt-id://")
                    val id = payload.substringBefore('|')
                    val token = payload.substringAfter('|')
                    val req = Request.Builder().url("https://api.assrt.net/v1/sub/detail?token=${enc(token)}&id=$id").get().build()
                    http.newCall(req).execute().use { resp ->
                        val sub = JSONObject(resp.body?.string().orEmpty())
                            .optJSONObject("sub")?.optJSONArray("subs")?.optJSONObject(0)
                        sub?.optString("url")?.takeIf { it.startsWith("http", true) }
                            ?: error("射手网详情未返回直链")
                    }
                }
                item.downloadUrl.startsWith("opensubtitles-file://") -> {
                    error("OpenSubtitles 下载需在官网/账号 token 下通过 POST /download 获取，建议优先使用 SubDL 或射手网")
                }
                else -> item.downloadUrl
            }
            val dir = File(context.cacheDir, "online_subs").apply { mkdirs() }
            val ext = item.fileExt.takeIf { it in setOf("srt", "ass", "ssa", "vtt") } ?: "srt"
            val target = File(dir, "sub_${System.currentTimeMillis()}.$ext")
            val req = Request.Builder().url(realUrl).get().build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("下载失败 HTTP ${resp.code}")
                val bytes = resp.body?.bytes() ?: error("响应为空")
                if (ext == "srt" || bytes.size > 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) {
                    target.writeBytes(bytes)
                } else {
                    target.writeBytes(bytes)
                }
            }
            Uri.fromFile(target).toString()
        }
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")
}

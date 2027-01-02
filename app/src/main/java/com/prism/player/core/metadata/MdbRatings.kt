package com.prism.player.core.metadata

import android.content.Context
import com.prism.player.core.server.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Personal API key. Only provider IDs are sent. Never cache request URLs or credentials. */
internal object MdbRatings {
    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()
    private val lock = Mutex()
    private val networkPermits = Semaphore(4)
    private val failures = android.util.LruCache<String, Long>(100)
    private const val TTL = 48L * 60 * 60 * 1000
    @Volatile private var blockedUntil = 0L

    fun resetTransientState() {
        blockedUntil = 0L
        failures.evictAll()
    }
    private fun candidatePaths(item: MediaItem): List<String> {
        val type = when {
            item.type.equals("Series", true) -> "show"
            item.type.equals("Movie", true) -> "movie"
            else -> return emptyList()
        }
        val ids = item.providerIds
        return buildList {
            ids.imdbId?.trim()?.takeIf { it.matches(Regex("tt[0-9]+")) }?.let { add("imdb/$type/$it") }
            ids.tmdbId?.trim()?.takeIf { it.matches(Regex("[0-9]+")) }?.let { add("tmdb/$type/$it") }
        }
    }

    suspend fun testApiKey(key: String): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = key.trim()
            require(trimmed.isNotEmpty()) { "请先填写 MDBList API Key" }
            val url = "https://api.mdblist.com/imdb/movie/tt0133093".toHttpUrl().newBuilder()
                .addQueryParameter("apikey", trimmed).build()
            val req = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", com.prism.player.core.network.PrismUserAgent.default)
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val hint = when (resp.code) {
                        401, 403 -> "密钥无效 (HTTP ${resp.code})"
                        429 -> "今日额度已用尽 (HTTP 429)"
                        else -> "HTTP ${resp.code}"
                    }
                    error(hint)
                }
                val arr = JSONObject(body).optJSONArray("ratings") ?: JSONArray()
                decode(arr).size
            }
        }
    }

    private fun decode(array: JSONArray): Map<String, Double> = buildMap {
        for (i in 0 until array.length()) {
            val row = array.optJSONObject(i) ?: continue
            val source = when (val s = row.optString("source").lowercase()) {
                "tomatoesaudience", "tomatoesaud", "popcorn" -> "popcorn"
                "tomatoes", "imdb", "tmdb", "trakt", "metacritic", "letterboxd" -> s
                else -> continue
            }
            if (row.optLong("votes", -1) == 0L && row.optDouble("value") == 0.0) continue
            val raw = row.optDouble("value")
            val norm = row.optDouble("score")
            val max = when (source) {
                "imdb", "tmdb" -> 10.0
                "letterboxd" -> 5.0
                else -> 100.0
            }
            val value = when {
                source == "trakt" && norm in 0.0..100.0 -> norm
                raw in 0.0..max -> raw
                norm in 0.0..100.0 -> norm * max / 100.0
                else -> continue
            }
            put(source, value)
        }
    }

    suspend fun load(context: Context, item: MediaItem, key: String): Map<String, Double> {
        val paths = candidatePaths(item)
        if (paths.isEmpty() || key.isBlank()) return emptyMap()
        return withContext(Dispatchers.IO) {
            val prefs = context.applicationContext.getSharedPreferences("mdb_scores_v1", Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val primaryPath = paths.first()
            val (old, fallback, skipNetwork) = lock.withLock {
                val cachedObj = paths.firstNotNullOfOrNull { p ->
                    runCatching { JSONObject(prefs.getString(p, null) ?: "") }.getOrNull()
                }
                val cachedScores = cachedObj?.optJSONArray("ratings")?.let(::decode).orEmpty()
                val fresh = cachedObj != null && cachedScores.isNotEmpty() && now - cachedObj.optLong("at") in 0L..TTL
                val cooling = now < blockedUntil || now < (failures.get(primaryPath) ?: 0L)
                Triple(cachedObj, cachedScores, fresh || cooling)
            }
            if (skipNetwork) return@withContext fallback
            networkPermits.withPermit {
                val reqNow = System.currentTimeMillis()
                if (reqNow < blockedUntil || reqNow < (failures.get(primaryPath) ?: 0L)) return@withPermit fallback
                for (path in paths) {
                    val url = "https://api.mdblist.com/$path".toHttpUrl().newBuilder()
                        .addQueryParameter("apikey", key.trim()).build()
                    val req = Request.Builder()
                        .url(url)
                        .header("Accept", "application/json")
                        .header("User-Agent", com.prism.player.core.network.PrismUserAgent.default)
                        .build()
                    try {
                        client.newCall(req).execute().use { resp ->
                            if (resp.code == 429) {
                                blockedUntil = reqNow + 15 * 60_000L
                                return@withPermit fallback
                            }
                            if (resp.code == 401 || resp.code == 403) {
                                blockedUntil = reqNow + 30_000L
                                return@withPermit fallback
                            }
                            if (!resp.isSuccessful) return@use
                            val array = JSONObject(resp.body?.string().orEmpty()).optJSONArray("ratings") ?: JSONArray()
                            val scores = decode(array)
                            if (scores.isNotEmpty()) {
                                lock.withLock {
                                    val edit = prefs.edit()
                                    if (old == null && prefs.all.size >= 500) prefs.all.keys.firstOrNull()?.let { edit.remove(it) }
                                    edit.putString(path, JSONObject().put("at", reqNow).put("ratings", array).toString()).apply()
                                }
                                return@withPermit scores
                            }
                        }
                    } catch (_: java.io.IOException) {
                        failures.put(primaryPath, reqNow + 20_000L)
                        return@withPermit fallback
                    } catch (_: org.json.JSONException) {
                        // Try next candidate path if available
                    }
                }
                fallback
            }
        }
    }
}

package com.prism.player.core.danmaku

import android.util.Log
import com.prism.player.core.network.PRISM_CORE_USER_AGENT
import com.prism.player.core.player.DanmakuSeriesBindingLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DanmakuItem(
    val timeMs: Long,
    val text: String,
    val colorInt: Int = 0xFFFFFF,
    val mode: Int = 1 // 1=scroll, 4=bottom, 5=top
)

data class DanmakuEpisodeCandidate(
    val episodeId: Long,
    val title: String,
    val commentCount: Int? = null
)

data class DanmakuAnimeCandidate(
    val sourceName: String,
    val sourceUrl: String,
    val animeId: Long,
    val animeTitle: String,
    val typeDescription: String = "",
    val episodes: List<DanmakuEpisodeCandidate> = emptyList()
)

data class MultiDanmakuResult(
    val comments: List<DanmakuItem>,
    val summary: String,
    val perSource: List<Pair<String, Int>>
)

data class BoundDanmakuSeries(
    val sourceName: String,
    val sourceUrl: String,
    val animeId: Long,
    val animeTitle: String,
    val episodes: List<DanmakuEpisodeCandidate>,
    val isManual: Boolean,
    val seasonNumber: Int? = null
)

// One instance belongs to one PlayerScreen, including pauses, stops and episode changes.
class DanmakuEngine : AutoCloseable {
    companion object {
        private const val MAX_MANUAL_ANIMES_PER_SOURCE = 80
        private const val MAX_PARSED_EPISODES = 5000
        private const val EPISODE_CACHE_TTL_MS = 15 * 60 * 1000L
        private val http = OkHttpClient.Builder()
            .connectTimeout(4000, TimeUnit.MILLISECONDS)
            .readTimeout(12000, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .build()
    }

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val sessionLock = Any()
    private var closed = false
    private val seriesBindings = mutableMapOf<String, BoundDanmakuSeries>()

    fun getBoundSeries(seriesKey: String?): BoundDanmakuSeries? =
        synchronized(sessionLock) { seriesBindings[seriesKey] }

    fun bindSeries(seriesKey: String?, binding: BoundDanmakuSeries) {
        if (seriesKey.isNullOrBlank() || binding.sourceUrl.isBlank()) return
        synchronized(sessionLock) {
            if (!closed) seriesBindings[seriesKey] = binding
        }
    }

    fun clearBoundSeries(seriesKey: String?) {
        synchronized(sessionLock) { seriesBindings.remove(seriesKey) }
    }

    override fun close() {
        synchronized(sessionLock) {
            closed = true
            seriesBindings.clear()
            seriesEpisodeCache.clear()
        }
    }

    private fun pickEpisodeFromCandidates(
        episodes: List<DanmakuEpisodeCandidate>,
        episodeNumber: Int?
    ): DanmakuEpisodeCandidate? {
        val id = DanmakuSeriesBindingLogic.pickEpisodeId(
            episodes.map { it.episodeId to it.title },
            episodeNumber
        ) ?: return null
        return episodes.firstOrNull { it.episodeId == id }
    }

    private suspend fun refreshAnimeEpisodesOnSource(
        sourceUrl: String,
        animeId: Long,
        animeTitle: String
    ): List<DanmakuEpisodeCandidate> = withContext(Dispatchers.IO) {
        if (sourceUrl.isBlank() || animeTitle.isBlank()) return@withContext emptyList()
        runCatching {
            val base = sourceUrl.trim().trimEnd('/')
            val encoded = URLEncoder.encode(animeTitle.trim(), "UTF-8")
            val req = Request.Builder()
                .url("$base/api/v2/search/episodes?anime=$encoded")
                .header("User-Agent", PRISM_CORE_USER_AGENT)
                .get()
                .build()
            val body = kotlinx.coroutines.withTimeoutOrNull(9000L) { searchBody(req) }
                ?: return@runCatching emptyList()
            val animes = JSONObject(body).optJSONArray("animes") ?: return@runCatching emptyList()
            var exactById: JSONObject? = null
            var exactByTitle: JSONObject? = null
            for (i in 0 until animes.length()) {
                val a = animes.optJSONObject(i) ?: continue
                if (animeId > 0L && a.optLong("animeId", -1L) == animeId) {
                    exactById = a
                    break
                }
                if (exactByTitle == null && a.optString("animeTitle").trim().equals(animeTitle.trim(), ignoreCase = true)) {
                    exactByTitle = a
                }
            }
            val chosen = exactById ?: exactByTitle ?: return@runCatching emptyList()
            val epsArr = chosen.optJSONArray("episodes") ?: return@runCatching emptyList()
            buildList {
                for (j in 0 until epsArr.length().coerceAtMost(MAX_PARSED_EPISODES)) {
                    val e = epsArr.optJSONObject(j) ?: continue
                    val epId = e.optLong("episodeId", -1L)
                    if (epId > 0L) {
                        add(
                            DanmakuEpisodeCandidate(
                                episodeId = epId,
                                title = e.optString("episodeTitle", "第 ${j + 1} 集"),
                                commentCount = e.optInt("commentCount", -1).takeIf { it >= 0 }
                            )
                        )
                    }
                }
            }
        }.getOrElse {
            if (it is kotlinx.coroutines.CancellationException) throw it
            emptyList()
        }
    }

    suspend fun fetchFromBoundSeries(
        seriesKey: String,
        episodeNumber: Int?,
        seasonNumber: Int?,
        convertToSimplified: Boolean
    ): MultiDanmakuResult? = withContext(Dispatchers.IO) {
        val bound = getBoundSeries(seriesKey) ?: return@withContext null
        if (seasonNumber != null && bound.seasonNumber != null && seasonNumber != bound.seasonNumber) {
            return@withContext null
        }
        var activeBound = bound
        var targetEp = pickEpisodeFromCandidates(activeBound.episodes, episodeNumber)
        if (targetEp == null && activeBound.animeTitle.isNotBlank()) {
            val refreshed = refreshAnimeEpisodesOnSource(
                sourceUrl = activeBound.sourceUrl,
                animeId = activeBound.animeId,
                animeTitle = activeBound.animeTitle
            )
            if (refreshed.isNotEmpty()) {
                activeBound = activeBound.copy(episodes = refreshed)
                bindSeries(seriesKey, activeBound)
                targetEp = pickEpisodeFromCandidates(refreshed, episodeNumber)
            }
        }
        if (targetEp == null) return@withContext null
        val (comments, _) = fetchCommentsByEpisodeId(activeBound.sourceUrl, targetEp.episodeId, convertToSimplified)
        if (comments.isEmpty()) return@withContext null
        val sorted = comments.distinctBy { it.timeMs to it.text }.sortedBy { it.timeMs }
        Log.i(
            "PrismHUD",
            "[DANMAKU-BIND] 同源连播命中 ${activeBound.sourceName} -> ${activeBound.animeTitle} (${targetEp.title}) ${sorted.size}条"
        )
        MultiDanmakuResult(
            comments = sorted,
            summary = "${activeBound.sourceName} · ${targetEp.title} · ${sorted.size} 条（同源）",
            perSource = listOf(activeBound.sourceName to sorted.size)
        )
    }

    // 同一部剧连续切集时直接复用剧集列表缓存，避免每集重复搜索（15 分钟 TTL）
    private data class CachedEpisodes(val savedAtMs: Long, val episodes: List<Pair<Int?, Long>>)
    private val seriesEpisodeCache = object : LinkedHashMap<String, CachedEpisodes>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedEpisodes>?): Boolean = size > 32
    }

    private val CLEAN_BRACKETS = Regex("[\\[【(（][^\\]】)）]*[\\]】)）]")
    private val CLEAN_EXT = Regex("\\.(mkv|mp4|m4v|mov|ts|m2ts|iso|avi|webm|strm)$", RegexOption.IGNORE_CASE)
    private val CLEAN_TOKENS = Regex(
        "\\b(4k|2160p|1080p|720p|hevc|h\\.?265|x265|h\\.?264|x264|av1|remux|bluray|blu-ray|bdrip|web-dl|webdl|webrip|dv|dovi|dolby|vision|hdr10\\+?|hdr|hlg|truehd|atmos|dts-hd|dtsx|dts|eac3|ddp|ac3|aac|flac|10bit|8bit|s\\d{1,2}e\\d{1,3}|s\\d{1,2}|season\\s*\\d{1,2}|ep\\d{1,3})\\b",
        RegexOption.IGNORE_CASE
    )
    private val CLEAN_EP_CN = Regex("第\\s*[0-9一二三四五六七八九十百零两]+\\s*[集话回期]")
    private val CLEAN_SEASON_CN = Regex("第\\s*[0-9一二三四五六七八九十两]+\\s*[季部]")
    private val CLEAN_YEAR = Regex("\\b(19|20)\\d{2}\\b")
    private val CLEAN_SEPARATORS = Regex("[._]+")
    private val CLEAN_SPACES = Regex("\\s+")
    private val EP_CN_REGEX = Regex("第\\s*([0-9一二三四五六七八九十百零两]+)\\s*[集话回期]")
    private val EP_EN_REGEX = Regex("(?:S\\d+\\s*)?E(?:P)?\\s*0*(\\d+)(?:\\b|[^\\d])", RegexOption.IGNORE_CASE)
    private val EP_HEAD_REGEX = Regex("^\\s*0*(\\d+)(?:\\s|[.\\-：:、]|$)")
    private val SEASON_CN_REGEX = Regex("第\\s*([0-9一二三四五六七八九十两]+)\\s*[季部]")
    private val SEASON_EN_REGEX = Regex("(?:\\bS|Season\\s*)0*(\\d{1,2})(?:\\b|E\\d)", RegexOption.IGNORE_CASE)
    private val SEASON_TAIL_NUM_REGEX = Regex("(?:^|\\s|[^0-9])([2-9])\\s*$")

    private fun parseCnOrArabicInt(raw: String): Int? {
        raw.trim().toIntOrNull()?.let { return it }
        val map = mapOf('零' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9)
        var total = 0
        var current = 0
        for (ch in raw.trim()) {
            when (ch) {
                '十' -> {
                    total += (if (current == 0) 1 else current) * 10
                    current = 0
                }
                '百' -> {
                    total += (if (current == 0) 1 else current) * 100
                    current = 0
                }
                else -> current = map[ch] ?: return null
            }
        }
        val res = total + current
        return res.takeIf { it > 0 }
    }

    private fun extractEpisodeNumberFromTitle(title: String): Int? =
        DanmakuSeriesBindingLogic.extractEpisodeNumber(title)

    private fun extractSeasonNumberFromTitle(title: String): Int? {
        val t = title.trim()
        if (t.isEmpty()) return null
        return SEASON_CN_REGEX.find(t)?.groupValues?.getOrNull(1)?.let { parseCnOrArabicInt(it) }
            ?: SEASON_EN_REGEX.find(t)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: SEASON_TAIL_NUM_REGEX.find(t)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    /** 清洗影片名：去除后缀、括号注释、分辨率/编码/音轨/年份/中文季集等噪声词，大幅提高弹弹Play/第三方源命中率。 */
    fun cleanTitleForDanmaku(rawTitle: String): String {
        var s = rawTitle.substringBefore(" ·").substringBefore(" [").trim()
        s = CLEAN_EXT.replace(s, "")
        s = CLEAN_BRACKETS.replace(s, " ")
        s = CLEAN_SEASON_CN.replace(s, " ")
        s = CLEAN_EP_CN.replace(s, " ")
        s = CLEAN_SEPARATORS.replace(s, " ")
        s = CLEAN_TOKENS.replace(s, " ")
        s = CLEAN_YEAR.replace(s, " ")
        s = CLEAN_SPACES.replace(s, " ").trim(' ', '-', '·', ':')
        return s.ifBlank { rawTitle.substringBefore(" [").trim() }
    }

    private val FROM_SOURCE_SUFFIX = Regex("\\s+from\\s+.*$", RegexOption.IGNORE_CASE)
    private val SPECIAL_TYPE_REGEX = Regex(
        "(剧场版|电影|特别篇|番外|总集篇|预告|花絮|\\bova\\b|\\boad\\b|\\bmovie\\b|\\bspecial\\b|\\bsp\\b)",
        RegexOption.IGNORE_CASE
    )

    /** 标准化弹幕源返回的番剧标题（去除 from xxx、年份括号、【动漫】标签等），用于精准匹配排序。 */
    fun normalizeAnimeTitleForMatch(rawTitle: String): String {
        var s = FROM_SOURCE_SUFFIX.replace(rawTitle.trim(), "")
        s = CLEAN_BRACKETS.replace(s, " ")
        s = CLEAN_YEAR.replace(s, " ")
        s = CLEAN_SPACES.replace(s, " ").trim(' ', '-', '·', ':')
        return s.ifBlank { rawTitle.trim() }
    }

    internal fun isSpecialOrMovieTitle(animeTitle: String, typeDescription: String = ""): Boolean =
        SPECIAL_TYPE_REGEX.containsMatchIn(animeTitle) || SPECIAL_TYPE_REGEX.containsMatchIn(typeDescription)

    /** 并发请求所有启用的弹幕源：优先命中同剧集已记忆的同源绑定；未命中时并发竞速并自动记忆获胜源。 */
    suspend fun fetchFromSources(
        sources: List<DanmakuSource>,
        title: String,
        episodeNumber: Int?,
        convertToSimplified: Boolean = true,
        seasonNumber: Int? = null,
        seriesKey: String? = null
    ): MultiDanmakuResult = withContext(Dispatchers.IO) {
        val resolvedSeason = seasonNumber?.takeIf { it > 0 } ?: extractSeasonNumberFromTitle(title)
        if (!seriesKey.isNullOrBlank()) {
            fetchFromBoundSeries(
                seriesKey = seriesKey,
                episodeNumber = episodeNumber,
                seasonNumber = resolvedSeason,
                convertToSimplified = convertToSimplified
            )?.let { return@withContext it }
        }
        val enabled = sources.filter { it.enabled && it.url.isNotBlank() }
        if (enabled.isEmpty()) {
            return@withContext MultiDanmakuResult(emptyList(), "未配置启用的弹幕源（设置 → 弹幕管理）", emptyList())
        }
        val cleaned = cleanTitleForDanmaku(title)
        if (cleaned.isBlank()) {
            return@withContext MultiDanmakuResult(emptyList(), "片名为空，跳过弹幕匹配", emptyList())
        }
        Log.i("PrismHUD", "[DANMAKU] 并发快速匹配 raw=\"$title\" -> clean=\"$cleaned\" S=$resolvedSeason E=$episodeNumber sources=${enabled.size}")
        data class SourceHit(
            val idx: Int,
            val src: DanmakuSource,
            val comments: List<DanmakuItem>,
            val binding: BoundDanmakuSeries?
        )
        kotlinx.coroutines.coroutineScope {
            val channel = kotlinx.coroutines.channels.Channel<SourceHit>(enabled.size)
            val jobs = enabled.mapIndexed { idx, src ->
                launch(Dispatchers.IO) {
                    val fetched = try {
                        kotlinx.coroutines.withTimeoutOrNull(10000L) {
                            fetchCommentsWithMeta(src.name, src.url, cleaned, episodeNumber, convertToSimplified, resolvedSeason)
                        }
                    } catch (cancel: kotlinx.coroutines.CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        null
                    }
                    val sorted = fetched?.comments.orEmpty().distinctBy { it.timeMs to it.text }.sortedBy { it.timeMs }
                    channel.trySend(SourceHit(idx, src, sorted, fetched?.binding))
                }
            }
            val counts = mutableListOf<Pair<String, Int>>()
            var bestFallback: SourceHit? = null
            var received = 0
            try {
                while (received < enabled.size) {
                    val waitMs = if (bestFallback != null) 250L else 10500L
                    val next = kotlinx.coroutines.withTimeoutOrNull(waitMs) { channel.receive() }
                    if (next == null) break
                    received++
                    counts.add(next.src.name to next.comments.size)
                    if (next.comments.isNotEmpty()) {
                        if (next.idx == 0) {
                            jobs.forEach { it.cancel() }
                            if (!seriesKey.isNullOrBlank() && next.binding != null) {
                                bindSeries(seriesKey, next.binding.copy(isManual = false, seasonNumber = resolvedSeason))
                            }
                            return@coroutineScope MultiDanmakuResult(next.comments, "${next.src.name} · ${next.comments.size} 条", counts)
                        }
                        if (bestFallback == null || next.idx < bestFallback.idx) {
                            bestFallback = next
                        }
                    }
                }
                val winner = bestFallback
                jobs.forEach { it.cancel() }
                if (winner != null) {
                    if (!seriesKey.isNullOrBlank() && winner.binding != null) {
                        bindSeries(seriesKey, winner.binding.copy(isManual = false, seasonNumber = resolvedSeason))
                    }
                    MultiDanmakuResult(winner.comments, "${winner.src.name} · ${winner.comments.size} 条", counts)
                } else {
                    MultiDanmakuResult(emptyList(), "已尝试 ${counts.size} 个源，未匹配到弹幕，可手动搜索", counts)
                }
            } finally {
                jobs.forEach { it.cancel() }
                channel.close()
            }
        }
    }

    // Cancel the actual socket when a search is replaced or its panel closes.
    private suspend fun <T> requestData(request: Request, read: (okhttp3.Response) -> T): T =
        suspendCancellableCoroutine { continuation ->
            val call = http.newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : okhttp3.Callback {
                override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                    continuation.resumeWithException(e)
                }

                override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                    continuation.resumeWith(runCatching { response.use(read) })
                }
            })
        }

    private suspend fun searchBody(request: Request, limit: Long? = null, reportHttpError: Boolean = false): String? =
        requestData(request) {
            when {
                !it.isSuccessful && reportHttpError -> throw java.io.IOException("HTTP ${it.code}")
                !it.isSuccessful -> null
                limit != null -> it.peekBody(limit).string()
                else -> it.body?.string()
            }
        }

    /** 并发检索，先完成的来源立即显示，不等待慢源。 */
    fun searchManualCandidates(
        sources: List<DanmakuSource>,
        keyword: String
    ) = kotlinx.coroutines.flow.channelFlow<List<DanmakuAnimeCandidate>> {
        val enabled = sources.filter { it.enabled && it.url.isNotBlank() }
        val cleanKw = keyword.trim()
        if (cleanKw.isEmpty()) return@channelFlow
        val encoded = URLEncoder.encode(cleanKw, "UTF-8")
        Log.i("PrismHUD", "[DANMAKU-SEARCH] kw=\"$cleanKw\" sources=${enabled.size}")
        enabled.forEach { src ->
            launch(Dispatchers.IO) {
                val batch = runCatching {
                    val base = src.url.trim().trimEnd('/')
                    val req = Request.Builder()
                        .url("$base/api/v2/search/episodes?anime=$encoded")
                        .header("User-Agent", PRISM_CORE_USER_AGENT)
                        .get()
                        .build()
                    val body = kotlinx.coroutines.withTimeoutOrNull(10000L) { searchBody(req) }
                        ?: return@runCatching emptyList<DanmakuAnimeCandidate>()
                    val animes = JSONObject(body).optJSONArray("animes")
                        ?: return@runCatching emptyList<DanmakuAnimeCandidate>()
                    buildList {
                        for (i in 0 until animes.length().coerceAtMost(MAX_MANUAL_ANIMES_PER_SOURCE)) {
                            val a = animes.optJSONObject(i) ?: continue
                            val epsArr = a.optJSONArray("episodes")
                            val eps = if (epsArr != null) {
                                buildList {
                                    for (j in 0 until epsArr.length().coerceAtMost(MAX_PARSED_EPISODES)) {
                                        val e = epsArr.optJSONObject(j) ?: continue
                                        val epId = e.optLong("episodeId", -1L)
                                        if (epId > 0L) {
                                            val cnt = e.optInt("commentCount", -1).takeIf { it >= 0 }
                                                ?: e.optInt("count", -1).takeIf { it >= 0 }
                                                ?: e.optInt("danmakuCount", -1).takeIf { it >= 0 }
                                                ?: e.optInt("commentsCount", -1).takeIf { it >= 0 }

                                            add(DanmakuEpisodeCandidate(epId, e.optString("episodeTitle", "第 ${j + 1} 集"), cnt))
                                        }
                                    }
                                }
                            } else emptyList()
                            if (eps.isNotEmpty()) {
                                add(
                                    DanmakuAnimeCandidate(
                                        sourceName = src.name,
                                        sourceUrl = base,
                                        animeId = a.optLong("animeId", -1L),
                                        animeTitle = a.optString("animeTitle", cleanKw),
                                        typeDescription = a.optString("typeDescription", ""),
                                        episodes = eps
                                    )
                                )
                            }
                        }
                    }
                }.getOrElse {
                    if (it is kotlinx.coroutines.CancellationException) throw it
                    Log.w("PrismHUD", "[DANMAKU-SEARCH] ${src.name} 失败: ${it.message}")
                    emptyList()
                }
                send(batch)
            }
        }
    }


    private val countSlots = kotlinx.coroutines.sync.Semaphore(2)

    /** Only inspect a bounded response prefix for visible results. Do not download a movie's
     * entire comment collection just to fill a badge. */
    suspend fun fetchCount(base: String, id: Long): Int? = countSlots.withPermit {
        withContext(Dispatchers.IO) {
            try {
                val req = Request.Builder().url("${base.trimEnd('/')}/api/v2/comment/$id?withRelated=true&chConvert=1")
                    .header("User-Agent", PRISM_CORE_USER_AGENT).build()
                val body = kotlinx.coroutines.withTimeoutOrNull(3000L) { searchBody(req, 32768L) }
                    ?: return@withContext null
                android.util.JsonReader(body.reader()).use { reader ->
                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "count", "commentCount", "danmakuCount" -> return@withContext reader.nextInt().takeIf { it >= 0 }
                            "comments" -> {
                                var count = 0
                                reader.beginArray()
                                while (reader.hasNext()) { reader.skipValue(); count++ }
                                reader.endArray()
                                return@withContext count
                            }
                            else -> reader.skipValue()
                        }
                    }
                    null
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) { null }
        }
    }

    /** 按指定 episodeId 拉取弹幕（供手动搜索绑定后直接加载）。 */
    suspend fun fetchCommentsByEpisodeId(
        apiBaseUrl: String,
        episodeId: Long,
        convertToSimplified: Boolean = true
    ): Pair<List<DanmakuItem>, String> = withContext(Dispatchers.IO) {
        val base = apiBaseUrl.trim().trimEnd('/')
        val chConvert = if (convertToSimplified) 1 else 0
        runCatching {
            val req = Request.Builder()
                .url("$base/api/v2/comment/$episodeId?withRelated=true&chConvert=$chConvert")
                .header("User-Agent", PRISM_CORE_USER_AGENT)
                .get()
                .build()
            val body = searchBody(req, reportHttpError = true)
            val comments = JSONObject(body.orEmpty()).optJSONArray("comments")
                ?: return@withContext emptyList<DanmakuItem>() to "无弹幕内容"
            val parsed = buildList {
                for (i in 0 until comments.length()) {
                    if (i % 256 == 0) coroutineContext.ensureActive()
                    val o = comments.optJSONObject(i) ?: continue
                    val p = o.optString("p").split(',')
                    val rawM = o.optString("m")
                    if (p.isEmpty() || rawM.isBlank()) continue
                    val m = if (convertToSimplified) TraditionalToSimplified.convert(rawM) else rawM
                    val timeMs = ((p.getOrNull(0)?.toDoubleOrNull() ?: 0.0) * 1000.0).toLong()
                    val mode = p.getOrNull(1)?.toIntOrNull() ?: 1
                    val colorInt = p.getOrNull(2)?.toIntOrNull() ?: 0xFFFFFF
                    add(DanmakuItem(timeMs, m, colorInt, mode))
                }
            }.sortedBy { it.timeMs }
            parsed to "已加载 ${parsed.size} 条弹幕"
        }.getOrElse {
            if (it is kotlinx.coroutines.CancellationException) throw it
            emptyList<DanmakuItem>() to "弹幕请求异常: ${it.message}"
        }
    }

    /** 单源连通性测试：返回 (是否连通, 说明)。 */
    suspend fun testSource(source: DanmakuSource): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val base = source.url.trim().trimEnd('/')
        if (base.isBlank()) return@withContext (false to "地址为空")
        if (!base.startsWith("http://", true) && !base.startsWith("https://", true)) {
            return@withContext (false to "地址需以 http(s):// 开头")
        }
        val start = System.currentTimeMillis()
        suspend fun probe(url: String): Int {
            val request = Request.Builder().url(url).header("User-Agent", PRISM_CORE_USER_AGENT).build()
            return requestData(request) { it.code }
        }
        runCatching {
            if (probe("$base/api/v2/search/episodes?anime=test") in 200..299) 0
            else probe(base).takeUnless { it in 200..399 } ?: 0
        }.fold(
            onSuccess = { errCode ->
                val ms = System.currentTimeMillis() - start
                if (errCode == 0) true to "连通 · ${ms}ms（兼容弹弹Play API）"
                else false to "不可用 HTTP $errCode · ${ms}ms"
            },
            onFailure = { err ->
                if (err is kotlinx.coroutines.CancellationException) throw err
                false to "连接失败: ${err.javaClass.simpleName}: ${err.message?.take(36)}"
            }
        )
    }

    private data class FetchedWithMeta(
        val comments: List<DanmakuItem>,
        val summary: String,
        val binding: BoundDanmakuSeries?
    )

    suspend fun fetchComments(
        apiBaseUrl: String,
        title: String,
        episodeNumber: Int?,
        convertToSimplified: Boolean = true,
        seasonNumber: Int? = null
    ): Pair<List<DanmakuItem>, String> {
        val res = fetchCommentsWithMeta(
            sourceName = apiBaseUrl.trim().trimEnd('/'),
            apiBaseUrl = apiBaseUrl,
            title = title,
            episodeNumber = episodeNumber,
            convertToSimplified = convertToSimplified,
            seasonNumber = seasonNumber
        )
        return res.comments to res.summary
    }

    private suspend fun fetchCommentsWithMeta(
        sourceName: String,
        apiBaseUrl: String,
        title: String,
        episodeNumber: Int?,
        convertToSimplified: Boolean = true,
        seasonNumber: Int? = null
    ): FetchedWithMeta = withContext(Dispatchers.IO) {
        val base = apiBaseUrl.trim().trimEnd('/')
        if (base.isBlank()) {
            return@withContext FetchedWithMeta(emptyList(), "未配置弹幕 API", null)
        }
        val targetSeason = seasonNumber?.takeIf { it > 0 } ?: extractSeasonNumberFromTitle(title)
        val cleaned = cleanTitleForDanmaku(title)
        if (cleaned.isBlank()) {
            return@withContext FetchedWithMeta(emptyList(), "片名为空", null)
        }

        val cacheKey = "$base|$cleaned|S${targetSeason ?: 1}"
        val nowMs = android.os.SystemClock.elapsedRealtime()
        val cachedEps = synchronized(sessionLock) {
            seriesEpisodeCache.entries.removeAll { nowMs - it.value.savedAtMs >= EPISODE_CACHE_TTL_MS }
            seriesEpisodeCache[cacheKey]?.episodes
        }
        if (cachedEps != null && cachedEps.isNotEmpty()) {
            val hitId = if (episodeNumber != null && episodeNumber > 0) {
                cachedEps.firstOrNull { it.first == episodeNumber }?.second
                    ?: cachedEps.getOrNull(episodeNumber - 1)?.takeIf { it.first == null }?.second
            } else cachedEps.firstOrNull()?.second
            if (hitId != null) {
                Log.i("PrismHUD", "[DANMAKU] 缓存秒命中 episodeId=$hitId ($cacheKey E$episodeNumber)")
                val (list, msg) = fetchCommentsByEpisodeId(base, hitId, convertToSimplified)
                val cachedBinding = BoundDanmakuSeries(
                    sourceName = sourceName,
                    sourceUrl = base,
                    animeId = -1L,
                    animeTitle = cleaned,
                    episodes = cachedEps.mapIndexed { idx, (epNo, epId) ->
                        DanmakuEpisodeCandidate(epId, "第 ${epNo ?: (idx + 1)} 集")
                    },
                    isManual = false,
                    seasonNumber = targetSeason
                )
                return@withContext FetchedWithMeta(list, msg, cachedBinding)
            }
        }

        val epStr = episodeNumber?.takeIf { it > 0 }?.toString()?.padStart(2, '0')
        val matchQuery = when {
            targetSeason != null && targetSeason >= 2 && epStr != null ->
                "$cleaned S${targetSeason.toString().padStart(2, '0')}E$epStr"
            epStr != null -> "$cleaned E$epStr"
            targetSeason != null && targetSeason >= 2 -> "$cleaned 第${targetSeason}季"
            else -> cleaned
        }

        data class MatchCandidate(
            val episodeId: Long,
            val binding: BoundDanmakuSeries?
        )

        suspend fun trySearchEpisodes(searchKw: String): MatchCandidate? = runCatching {
            val q = URLEncoder.encode(searchKw, "UTF-8")
            val req = Request.Builder()
                .url("$base/api/v2/search/episodes?anime=$q")
                .header("User-Agent", PRISM_CORE_USER_AGENT)
                .get()
                .build()
            val body = searchBody(req) ?: return@runCatching null
            val animes = JSONObject(body).optJSONArray("animes") ?: return@runCatching null
            if (animes.length() == 0) return@runCatching null

            val wantSeason = targetSeason ?: 1
            val normCleaned = normalizeAnimeTitleForMatch(cleaned)
            val queryWantsSpecial = isSpecialOrMovieTitle(cleaned)
            val requireMultiEp = episodeNumber != null && episodeNumber > 1

            data class ScoredAnime(
                val anime: JSONObject,
                val candidates: List<DanmakuEpisodeCandidate>,
                val chosenEp: DanmakuEpisodeCandidate,
                val score: Int
            )

            var bestHit: ScoredAnime? = null
            for (i in 0 until animes.length().coerceAtMost(MAX_MANUAL_ANIMES_PER_SOURCE)) {
                val a = animes.optJSONObject(i) ?: continue
                val eps = a.optJSONArray("episodes") ?: continue
                if (eps.length() == 0) continue

                val candidates = buildList {
                    for (idx in 0 until eps.length().coerceAtMost(MAX_PARSED_EPISODES)) {
                        val e = eps.optJSONObject(idx) ?: continue
                        val id = e.optLong("episodeId", -1L).takeIf { it > 0L } ?: continue
                        add(
                            DanmakuEpisodeCandidate(
                                episodeId = id,
                                title = e.optString("episodeTitle", "第 ${idx + 1} 集"),
                                commentCount = e.optInt("commentCount", -1).takeIf { it >= 0 }
                            )
                        )
                    }
                }
                if (candidates.isEmpty()) continue
                val chosenEp = pickEpisodeFromCandidates(candidates, episodeNumber) ?: continue

                val at = a.optString("animeTitle").trim()
                val typeDesc = a.optString("typeDescription").trim()
                val normAt = normalizeAnimeTitleForMatch(at)
                val candSeason = extractSeasonNumberFromTitle(normAt) ?: extractSeasonNumberFromTitle(at) ?: 1
                val seasonPenalty = when {
                    wantSeason >= 2 && candSeason == wantSeason -> -200
                    wantSeason >= 2 && candSeason != wantSeason -> 300
                    wantSeason == 1 && candSeason == 1 -> -100
                    else -> 200
                }
                val titleScore = when {
                    normAt.equals(normCleaned, ignoreCase = true) || at.equals(cleaned, ignoreCase = true) -> -150
                    normAt.equals("$normCleaned 第${wantSeason}季", ignoreCase = true) ||
                        normAt.equals("${normCleaned}第${wantSeason}季", ignoreCase = true) ||
                        normAt.equals("$normCleaned$wantSeason", ignoreCase = true) -> -120
                    normAt.startsWith(normCleaned, ignoreCase = true) -> (normAt.length - normCleaned.length).coerceAtLeast(1)
                    normAt.contains(normCleaned, ignoreCase = true) -> 100 + normAt.length
                    at.contains(cleaned, ignoreCase = true) -> 150 + at.length
                    else -> 1000 + normAt.length
                }
                val specialPenalty = if (requireMultiEp && !queryWantsSpecial && isSpecialOrMovieTitle(at, typeDesc)) 400 else 0
                val singleEpPenalty = if (requireMultiEp && candidates.size == 1) 250 else 0
                val totalScore = seasonPenalty + titleScore + specialPenalty + singleEpPenalty

                if (bestHit == null || totalScore < bestHit.score) {
                    bestHit = ScoredAnime(a, candidates, chosenEp, totalScore)
                }
            }
            val hitAnime = bestHit ?: return@runCatching null
            val chosenAnime = hitAnime.anime
            val candidates = hitAnime.candidates
            val chosenEp = hitAnime.chosenEp

            val parsedList = candidates.map { extractEpisodeNumberFromTitle(it.title) to it.episodeId }
            if (parsedList.isNotEmpty()) {
                synchronized(sessionLock) {
                    if (!closed) seriesEpisodeCache[cacheKey] = CachedEpisodes(android.os.SystemClock.elapsedRealtime(), parsedList)
                }
            }
            Log.i(
                "PrismHUD",
                "[DANMAKU] search 命中 anime=\"${chosenAnime.optString("animeTitle")}\" eps=${candidates.size} targetS=$wantSeason targetEp=$episodeNumber -> id=${chosenEp.episodeId}"
            )
            MatchCandidate(
                episodeId = chosenEp.episodeId,
                binding = BoundDanmakuSeries(
                    sourceName = sourceName,
                    sourceUrl = base,
                    animeId = chosenAnime.optLong("animeId", -1L),
                    animeTitle = chosenAnime.optString("animeTitle", cleaned),
                    episodes = candidates,
                    isManual = false,
                    seasonNumber = targetSeason
                )
            )
        }.getOrNull()

        suspend fun tryMatchEndpoint(): MatchCandidate? = runCatching {
            val body = JSONObject().apply {
                put("fileName", matchQuery)
                put("matchMode", "fileNameOnly")
            }.toString().toRequestBody(jsonType)
            val req = Request.Builder()
                .url("$base/api/v2/match")
                .header("User-Agent", PRISM_CORE_USER_AGENT)
                .post(body)
                .build()
            val respBody = searchBody(req) ?: return@runCatching null
            val matches = JSONObject(respBody).optJSONArray("matches") ?: return@runCatching null
            if (matches.length() == 0) return@runCatching null
            val wantSeason = targetSeason ?: 1
            val exactObj = (0 until matches.length()).firstNotNullOfOrNull { idx ->
                val m = matches.optJSONObject(idx) ?: return@firstNotNullOfOrNull null
                val mSeason = extractSeasonNumberFromTitle(m.optString("animeTitle")) ?: 1
                if (wantSeason >= 2 && mSeason != wantSeason) return@firstNotNullOfOrNull null
                val epNum = extractEpisodeNumberFromTitle(m.optString("episodeTitle"))
                val epOk = episodeNumber == null || episodeNumber <= 0 || epNum == episodeNumber
                if (epOk && m.optLong("episodeId", -1L) > 0L) m else null
            }
            val chosenObj = exactObj ?: run {
                if (wantSeason >= 2) return@runCatching null
                val first = matches.optJSONObject(0) ?: return@runCatching null
                val firstEpNum = extractEpisodeNumberFromTitle(first.optString("episodeTitle"))
                if ((episodeNumber == null || episodeNumber <= 0 || firstEpNum == episodeNumber || (episodeNumber == 1 && firstEpNum == null)) &&
                    first.optLong("episodeId", -1L) > 0L
                ) first else null
            } ?: return@runCatching null
            val epId = chosenObj.optLong("episodeId", -1L)
            MatchCandidate(
                episodeId = epId,
                binding = BoundDanmakuSeries(
                    sourceName = sourceName,
                    sourceUrl = base,
                    animeId = chosenObj.optLong("animeId", -1L),
                    animeTitle = chosenObj.optString("animeTitle", cleaned),
                    episodes = listOf(DanmakuEpisodeCandidate(epId, chosenObj.optString("episodeTitle", "第 ${episodeNumber ?: 1} 集"))),
                    isManual = false,
                    seasonNumber = targetSeason
                )
            )
        }.getOrNull()

        // 并发竞速 /api/v2/match 与 /api/v2/search/episodes，大幅缩短首帧匹配耗时
        val hit: MatchCandidate? = kotlinx.coroutines.coroutineScope {
            val hitCh = kotlinx.coroutines.channels.Channel<MatchCandidate?>(2)
            val searchKw = if (targetSeason != null && targetSeason >= 2) "$cleaned 第${targetSeason}季" else cleaned
            val j1 = launch(Dispatchers.IO) { hitCh.trySend(tryMatchEndpoint()) }
            val j2 = launch(Dispatchers.IO) {
                val r = trySearchEpisodes(searchKw)
                    ?: if (searchKw != cleaned) trySearchEpisodes(cleaned) else null
                hitCh.trySend(r)
            }
            var found: MatchCandidate? = null
            repeat(2) {
                val v = hitCh.receive()
                if (v != null && found == null) {
                    found = v
                    j1.cancel()
                    j2.cancel()
                }
            }
            j1.cancel()
            j2.cancel()
            hitCh.close()
            found
        }

        if (hit == null) {
            return@withContext FetchedWithMeta(emptyList(), "未匹配到: $cleaned", null)
        }

        Log.i("PrismHUD", "[DANMAKU] 命中 episodeId=${hit.episodeId} ($base)")
        val (list, msg) = fetchCommentsByEpisodeId(base, hit.episodeId, convertToSimplified)
        FetchedWithMeta(list, msg, hit.binding)
    }
}

package com.prism.player.core.server

import android.util.Log
import com.prism.player.core.player.MediaSource
import com.prism.player.core.player.PlaybackStartup
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class MediaServerClient {
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val client = com.prism.player.core.network.PrismHttp.builder()
        .addInterceptor { chain ->
            val req = chain.request()
            val next = if (req.header("User-Agent").isNullOrBlank()) {
                req.newBuilder().header("User-Agent", com.prism.player.core.network.PrismUserAgent.default).build()
            } else req
            chain.proceed(next)
        }
        .addInterceptor(SessionInterceptor(ServerSessions::reject))
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private fun applyAuth(builder: Request.Builder, server: MediaServerConfig) =
        ServerSessions.authorize(builder, server)

    private fun imageUrl(
        server: MediaServerConfig,
        itemId: String,
        type: String,
        maxWidth: Int,
        quality: Int = 90,
        tag: String? = null,
        format: String = ""
    ): String {
        val keyParam = if (server.accessToken.isNotBlank()) "&api_key=${server.accessToken}" else ""
        val tagParam = if (!tag.isNullOrBlank()) "&tag=$tag" else ""
        val fmtParam = if (format.isNotBlank()) "&format=$format" else ""
        return "${server.effectiveBaseUrl()}/Items/$itemId/Images/$type?maxWidth=$maxWidth&quality=$quality$fmtParam$tagParam$keyParam"
    }

    private fun backdropUrl(
        server: MediaServerConfig,
        itemId: String,
        index: Int = 0,
        maxWidth: Int = 960,
        quality: Int = 90,
        tag: String? = null,
        format: String = ""
    ): String {
        val keyParam = if (server.accessToken.isNotBlank()) "&api_key=${server.accessToken}" else ""
        val tagParam = if (!tag.isNullOrBlank()) "&tag=$tag" else ""
        val fmtParam = if (format.isNotBlank()) "&format=$format" else ""
        return "${server.effectiveBaseUrl()}/Items/$itemId/Images/Backdrop/$index?maxWidth=$maxWidth&quality=$quality$fmtParam$tagParam$keyParam"
    }

    suspend fun authenticate(
        rawBaseUrl: String,
        protocol: ServerProtocol,
        displayName: String,
        username: String,
        password: String,
        serverId: String = UUID.randomUUID().toString()
    ): MediaServerConfig = withContext(Dispatchers.IO) {
        val initialBaseUrl = normalizeServerBaseUrl(rawBaseUrl)
        require(initialBaseUrl.isNotEmpty()) { "服务器地址无效" }
        if (protocol == ServerProtocol.FEINIU) {
            return@withContext feiniuClient.authenticate(initialBaseUrl, displayName, username, password, serverId)
        }
        val bodyJson = JSONObject().apply {
            put("Username", username.trim())
            put("Pw", password)
        }.toString()
        val authHeaderName = if (protocol == ServerProtocol.EMBY) "X-Emby-Authorization" else "Authorization"

        fun executeAuth(base: String): Pair<Int, String> {
            val req = Request.Builder()
                .url("$base/Users/AuthenticateByName")
                .header(authHeaderName, ServerSessions.identity.header(serverId, username))
                .post(bodyJson.toRequestBody(jsonType))
                .build()
            return client.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
        }

        var workingBaseUrl = initialBaseUrl
        var (code, text) = executeAuth(workingBaseUrl)

        if (code == 404 && protocol == ServerProtocol.EMBY && !workingBaseUrl.lowercase(Locale.US).endsWith("/emby")) {
            val fallbackBase = "$workingBaseUrl/emby"
            val (fbCode, fbText) = executeAuth(fallbackBase)
            if (fbCode in 200..299 || fbCode != 404) {
                workingBaseUrl = fallbackBase
                code = fbCode
                text = fbText
            }
        }

        if (code !in 200..299) {
            throw IllegalStateException(if (code == 401) "登录失败，请检查账号和密码" else "登录失败 (HTTP $code)")
        }
        val json = JSONObject(text)
        val token = json.getString("AccessToken")
        check(token.isNotBlank()) { "登录失败，服务器没有返回有效令牌" }
        val userObj = json.getJSONObject("User")
        val userId = userObj.getString("Id")
        val info = probe(workingBaseUrl)
        val finalName = displayName.trim().ifBlank { info?.name.orEmpty().ifBlank { protocol.label } }
        MediaServerConfig(
            id = serverId,
            name = finalName,
            publicServerId = json.optString("ServerId").ifBlank { info?.id.orEmpty() },
            protocol = protocol,
            baseUrl = workingBaseUrl,
            username = username.trim(),
            userId = userId,
            accessToken = token
        )
    }

    private data class Probe(val id: String, val name: String, val delay: Long)
    private val probeClient = client.newBuilder().callTimeout(3, TimeUnit.SECONDS).build()
    private val feiniuClient = FeiniuMediaClient(client)

    private fun probe(line: String): Probe? = runCatching {
        val start = android.os.SystemClock.elapsedRealtime()
        val req = Request.Builder().url("${normalizeServerBaseUrl(line)}/System/Info/Public").cacheControl(okhttp3.CacheControl.FORCE_NETWORK).build()
        probeClient.newCall(req).execute().use { response ->
            check(response.isSuccessful)
            val obj = JSONObject(response.body?.string().orEmpty())
            val id = obj.optString("Id").trim()
            val name = obj.optString("ServerName").trim()
            check(id.isNotBlank() || name.isNotBlank())
            Probe(id, name, (android.os.SystemClock.elapsedRealtime() - start).coerceAtLeast(1L))
        }
    }.getOrNull()

    suspend fun testLineLatency(lineUrl: String, protocol: ServerProtocol): Result<Long> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = normalizeServerBaseUrl(lineUrl)
            require(normalized.isNotEmpty()) { "线路地址无效" }
            when (protocol) {
                ServerProtocol.FEINIU -> feiniuClient.probeLatency(normalized)
                else -> probe(normalized)?.delay
            } ?: error("无法识别媒体服务器")
        }
    }

    private val recentProbes = android.util.LruCache<String, Long>(16)

    suspend fun playbackRoute(server: MediaServerConfig): MediaServerConfig {
        if (!server.autoFailover || server.backupUrls.isEmpty()) return server
        val checkedAt = recentProbes.get(server.effectiveBaseUrl())
        if (checkedAt != null && android.os.SystemClock.elapsedRealtime() - checkedAt < 15_000L) return server
        return reachable(server)
    }

    suspend fun reachable(server: MediaServerConfig): MediaServerConfig = withContext(Dispatchers.IO) {
        val lines = server.allLines()
        val current = server.activeLineIndex.coerceIn(0, lines.lastIndex.coerceAtLeast(0))
        val hit = probe(server.effectiveBaseUrl())
        if (hit != null) {
            recentProbes.put(server.effectiveBaseUrl(), android.os.SystemClock.elapsedRealtime())
            val legacy = server.name == server.protocol.label || server.name.startsWith("${server.protocol.label} · ")
            return@withContext server.copy(
                name = if (legacy && hit.name.isNotEmpty()) hit.name else server.name,
                publicServerId = server.publicServerId.ifBlank { hit.id }, lastPingMs = hit.delay
            )
        }
        recentProbes.remove(server.effectiveBaseUrl())
        if (server.autoFailover && lines.size > 1) {
            for (index in lines.indices) {
                if (index == current || lines[index].isEmpty()) continue
                val backup = probe(lines[index]) ?: continue
                if (server.publicServerId.isBlank() || backup.id == server.publicServerId) {
                    return@withContext server.copy(
                        activeLineIndex = index,
                        publicServerId = server.publicServerId.ifBlank { backup.id },
                        lastPingMs = backup.delay
                    )
                }
            }
        }
        server.copy(lastPingMs = com.prism.player.core.player.ServerPingSummaryLogic.PING_UNREACHABLE)
    }

    suspend fun pingAndStats(original: MediaServerConfig): MediaServerConfig = withContext(Dispatchers.IO) {
        if (original.protocol == ServerProtocol.FEINIU) {
            return@withContext feiniuClient.pingAndStats(original)
        }
        val server = reachable(original)
        val pingMs = server.lastPingMs
        var movies = server.movieCount
        var series = server.seriesCount
        var episodes = server.episodeCount
        runCatching {
            val countsReq = Request.Builder().url("${server.effectiveBaseUrl()}/Items/Counts").apply {
                applyAuth(this, server)
            }.get().build()
            client.newCall(countsReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val o = JSONObject(resp.body?.string().orEmpty())
                    movies = o.optInt("MovieCount", movies)
                    series = o.optInt("SeriesCount", series)
                    episodes = o.optInt("EpisodeCount", episodes)
                }
            }
        }
        server.copy(lastPingMs = pingMs, movieCount = movies, seriesCount = series, episodeCount = episodes)
    }

    data class ViewsFetchResult(
        val views: List<MediaLibraryView>,
        val success: Boolean,
        val httpCode: Int = 200,
        val errorMessage: String? = null
    )

    private fun includeItemTypesForView(collectionType: String?): String = when (collectionType?.lowercase(Locale.US)) {
        "boxsets" -> "BoxSet"
        "homevideos" -> "Video,Movie,Series"
        else -> "Movie,Series"
    }

    suspend fun fetchViewsResult(server: MediaServerConfig): ViewsFetchResult = withContext(Dispatchers.IO) {
        if (server.protocol == ServerProtocol.FEINIU) {
            return@withContext runCatching {
                ViewsFetchResult(feiniuClient.fetchViews(server), success = true)
            }.getOrElse {
                ViewsFetchResult(emptyList(), success = false, httpCode = -1, errorMessage = it.message)
            }
        }
        runCatching {
            val req = Request.Builder().url("${server.effectiveBaseUrl()}/Users/${server.userId}/Views").apply {
                applyAuth(this, server)
            }.get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@use ViewsFetchResult(
                        views = emptyList(),
                        success = false,
                        httpCode = resp.code,
                        errorMessage = "HTTP ${resp.code}"
                    )
                }
                val items = JSONObject(resp.body?.string().orEmpty()).getJSONArray("Items")
                val list = buildList {
                    for (i in 0 until items.length()) {
                        val o = items.getJSONObject(i)
                        val id = o.optString("Id")
                        val cType = o.optString("CollectionType", "mixed")
                        add(
                            MediaLibraryView(
                                id = id,
                                name = o.optString("Name", "媒体库"),
                                collectionType = cType,
                                imageUrl = imageUrl(server, id, "Primary", 640)
                            )
                        )
                    }
                }
                ViewsFetchResult(list, success = true, httpCode = resp.code)
            }
        }.getOrElse {
            ViewsFetchResult(emptyList(), success = false, httpCode = -1, errorMessage = it.message)
        }
    }

    suspend fun fetchViews(server: MediaServerConfig): List<MediaLibraryView> = fetchViewsResult(server).views

    private fun normalizeLatestItem(server: MediaServerConfig, o: JSONObject): MediaItem? {
        val parsed = parseMediaItem(server, o, includeDetails = false) ?: return null
        if (parsed.type.equals("Episode", ignoreCase = true) && !parsed.seriesId.isNullOrBlank()) {
            val sid = parsed.seriesId
            val seriesPrimaryTag = o.optString("SeriesPrimaryImageTag").takeIf { it.isNotBlank() }
                ?: o.optString("ParentPrimaryImageTag").takeIf { it.isNotBlank() }
            val seriesBackdropTag = o.optJSONArray("ParentBackdropImageTags")?.optString(0)?.takeIf { it.isNotBlank() }
                ?: parsed.backdropTag
            val parentLogoTag = o.optString("ParentLogoImageTag").takeIf { it.isNotBlank() } ?: parsed.logoTag
            return parsed.copy(
                id = sid,
                name = parsed.seriesName?.takeIf { it.isNotBlank() } ?: parsed.name,
                type = "Series",
                primaryTag = seriesPrimaryTag,
                primaryUrl = imageUrl(server, sid, "Primary", 600, quality = 90, tag = seriesPrimaryTag),
                heroPrimaryUrl = imageUrl(server, sid, "Primary", 1200, quality = 92, tag = seriesPrimaryTag),
                backdropTag = seriesBackdropTag,
                backdropUrl = backdropUrl(server, sid, maxWidth = 960, quality = 90, tag = seriesBackdropTag),
                heroBackdropUrl = backdropUrl(server, sid, maxWidth = 1600, quality = 92, tag = seriesBackdropTag),
                logoTag = parentLogoTag,
                logoUrl = parentLogoTag?.let { imageUrl(server, sid, "Logo", 720, quality = 88, tag = it, format = "webp") } ?: parsed.logoUrl
            )
        }
        return if (
            parsed.type.equals("Movie", ignoreCase = true) ||
            parsed.type.equals("Series", ignoreCase = true) ||
            parsed.type.equals("BoxSet", ignoreCase = true) ||
            parsed.type.equals("Video", ignoreCase = true)
        ) {
            parsed
        } else {
            null
        }
    }

    private fun parseLatestArray(server: MediaServerConfig, bodyText: String): List<MediaItem> {
        val trimmed = bodyText.trim()
        val arr = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> JSONObject(trimmed).optJSONArray("Items") ?: JSONArray()
            else -> JSONArray()
        }
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                normalizeLatestItem(server, o)?.let { add(it) }
            }
        }.distinctBy { it.id }
    }

    /**
     * /Items/Latest 经常忽略 RecursiveItemCount，导致首页剧集缺总集数。
     * 先用一次批量 Ids 查询补齐，仍缺失的少量条目再走与详情页一致的 fetchItemDetail 兜底。
     */
    private suspend fun enrichSeriesEpisodeCounts(
        server: MediaServerConfig,
        items: List<MediaItem>
    ): List<MediaItem> {
        val missing = items.filter { it.type.equals("Series", true) && (it.episodeCount ?: 0) <= 0 }.take(40)
        if (missing.isEmpty()) return items
        val resolved = mutableMapOf<String, Int>()
        runCatching {
            val ids = missing.joinToString(",") { it.id }
            val url = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items" +
                "?Ids=$ids&IncludeItemTypes=Series&Recursive=true&Limit=60" +
                "&Fields=RecursiveItemCount&EnableImages=false&EnableUserData=false"
            val req = Request.Builder().url(url).apply { applyAuth(this, server) }.get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("Items") ?: return@use
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("Id")
                    val count = o.optInt("RecursiveItemCount", 0)
                    if (id.isNotBlank() && count > 0) resolved[id] = count
                }
            }
        }
        var result = items.map { item ->
            val count = resolved[item.id]
            if (count != null) item.copy(episodeCount = count) else item
        }
        val stillMissing = result.filter { it.type.equals("Series", true) && (it.episodeCount ?: 0) <= 0 }.take(4)
        for (item in stillMissing) {
            val detailCount = kotlinx.coroutines.withTimeoutOrNull(3500) {
                runCatching { fetchItemDetail(server, item.id)?.episodeCount }.getOrNull()
            }
            if (detailCount != null && detailCount > 0) {
                result = result.map { if (it.id == item.id) it.copy(episodeCount = detailCount) else it }
            }
        }
        return result
    }

    suspend fun fetchShelfItems(server: MediaServerConfig, view: MediaLibraryView, limit: Int = 12): MediaLibraryShelf =
        withContext(Dispatchers.IO) {
            if (server.protocol == ServerProtocol.FEINIU) {
                val res = feiniuClient.fetchItemsInView(server, view.id, limit = limit, startIndex = 0, strict = true)
                return@withContext MediaLibraryShelf(view, res.totalCount, res.items)
            }
            val includeTypes = includeItemTypesForView(view.collectionType)
            val first = fetchItemsInView(server, view.id, LibrarySortMode.DATE_LAST_CONTENT_ADDED, LibrarySortOrder.DESCENDING, limit = limit, collectionType = view.collectionType)
            if (first.items.isNotEmpty()) return@withContext MediaLibraryShelf(view, first.totalCount, enrichSeriesEpisodeCounts(server, first.items))
            val fields = "Overview,Genres,OfficialRating,ProductionYear,ImageTags,CommunityRating,ChildCount,RecursiveItemCount,ProviderIds,Status,UserData"
            val latestUrl = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items/Latest" +
                "?ParentId=${view.id}&Limit=$limit&GroupItems=true&EnableImages=true&EnableUserData=true&Fields=$fields"
            val latestItems = runCatching {
                val req = Request.Builder().url(latestUrl).apply { applyAuth(this, server) }.get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) emptyList()
                    else parseLatestArray(server, resp.body?.string().orEmpty())
                }
            }.getOrDefault(emptyList())

            val countUrl = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items" +
                "?ParentId=${view.id}&IncludeItemTypes=$includeTypes&Recursive=true&Limit=0&EnableTotalRecordCount=true"
            val exactTotal = runCatching {
                val req = Request.Builder().url(countUrl).apply { applyAuth(this, server) }.get().build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) 0
                    else JSONObject(resp.body?.string().orEmpty()).optInt("TotalRecordCount", 0)
                }
            }.getOrDefault(0)

            if (latestItems.isNotEmpty()) {
                val enriched = enrichSeriesEpisodeCounts(server, latestItems.take(limit))
                return@withContext MediaLibraryShelf(
                    view = view,
                    totalCount = if (exactTotal > 0) exactTotal else enriched.size,
                    items = enriched
                )
            }

            val fallbackUrl = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items" +
                "?ParentId=${view.id}&IncludeItemTypes=$includeTypes&Recursive=true" +
                "&SortBy=DateLastContentAdded,DateCreated&SortOrder=Descending&Limit=$limit&EnableUserData=true&Fields=$fields"
            val req = Request.Builder().url(fallbackUrl).apply { applyAuth(this, server) }.get().build()
            client.newCall(req).execute().use { resp ->
                check(resp.isSuccessful) { "HTTP ${resp.code}" }
                val root = JSONObject(resp.body?.string().orEmpty())
                val total = root.optInt("TotalRecordCount", exactTotal)
                val arr = root.getJSONArray("Items")
                val items = enrichSeriesEpisodeCounts(server, parseItemsArray(server, arr).distinctBy { it.id })
                MediaLibraryShelf(view, if (total > 0) total else items.size, items)
            }
        }

    data class SeriesScheduleEpisode(
        val seasonNumber: Int,
        val episodeNumber: Int,
        val name: String,
        val airDate: String,
        val inLibrary: Boolean,
        val isPlayed: Boolean,
        val libraryItem: MediaItem? = null
    )

    data class SeriesScheduleResult(
        val nextEpisode: SeriesScheduleEpisode?,
        val episodes: List<SeriesScheduleEpisode>,
        val statusLabel: String,
        val tmdbMatched: Boolean,
        val isEnded: Boolean = false
    )

    data class CalendarScheduleBatch(
        val episodes: List<MediaItem>,
        val matchedCount: Int,
        val endedSeriesIds: Set<String>
    )

    private val tmdbClient: OkHttpClient = client.newBuilder()
        .connectTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(8, java.util.concurrent.TimeUnit.SECONDS)
        .callTimeout(12, java.util.concurrent.TimeUnit.SECONDS)
        .build()

    @Volatile private var preferredTmdbHost: String? = null

    private val scheduleCache = android.util.LruCache<String, Pair<Long, String>>(96)

    private fun tmdbGetJson(key: String, pathAndQuery: String, customBaseUrl: String = ""): JSONObject {
        val cacheKey = "${key.hashCode()}/${customBaseUrl.trim().hashCode()}/$pathAndQuery"
        val now = android.os.SystemClock.elapsedRealtime()
        scheduleCache.get(cacheKey)?.takeIf { now - it.first < 900_000L }?.let { return JSONObject(it.second) }
        val sep = if (pathAndQuery.contains('?')) "&" else "?"
        val authQuery = if (key.startsWith("eyJ")) "" else "&api_key=${URLEncoder.encode(key, "UTF-8")}"
        val baseCandidates = com.prism.player.core.player.CalendarScheduleLogic.tmdbHostCandidates(customBaseUrl)
        val cachedHost = preferredTmdbHost
        val candidates = if (cachedHost != null && cachedHost in baseCandidates) {
            listOf(cachedHost) + baseCandidates.filter { it != cachedHost }
        } else baseCandidates
        var lastError: Exception? = null
        for (host in candidates) {
            val url = "$host/3/$pathAndQuery${sep}language=zh-CN$authQuery"
            val request = Request.Builder().url(url)
            if (key.startsWith("eyJ")) request.header("Authorization", "Bearer $key")
            try {
                val raw = tmdbClient.newCall(request.build()).execute().use { response ->
                    if (response.isSuccessful) {
                        response.body?.string() ?: error("empty schedule")
                    } else if (response.code in listOf(401, 403, 404)) {
                        throw IllegalStateException("TMDB HTTP ${response.code}")
                    } else {
                        throw java.io.IOException("TMDB HTTP ${response.code}")
                    }
                }
                preferredTmdbHost = host
                scheduleCache.put(cacheKey, now to raw)
                return JSONObject(raw)
            } catch (e: IllegalStateException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: java.io.IOException("TMDB unreachable")
    }

    private suspend fun resolveSeriesAndTmdbId(
        server: MediaServerConfig,
        epOrSeries: MediaItem,
        key: String,
        customBaseUrl: String = ""
    ): Pair<MediaItem, Int>? {
        val sid = epOrSeries.seriesId ?: epOrSeries.id.takeIf { epOrSeries.type.equals("Series", true) } ?: return null
        val directId = com.prism.player.core.player.CalendarScheduleLogic.resolveSeriesTmdbId(
            entryType = epOrSeries.type,
            entryTmdbId = epOrSeries.providerIds.tmdbId,
            fetchedSeriesTmdbId = null
        )
        val series = if (directId != null && epOrSeries.type.equals("Series", true)) {
            epOrSeries
        } else {
            fetchItemDetail(server, sid) ?: epOrSeries.takeIf { it.type.equals("Series", true) } ?: return null
        }
        val fromMeta = com.prism.player.core.player.CalendarScheduleLogic.resolveSeriesTmdbId(
            entryType = epOrSeries.type,
            entryTmdbId = epOrSeries.providerIds.tmdbId,
            fetchedSeriesTmdbId = series.providerIds.tmdbId
        )
        if (fromMeta != null) return series to fromMeta

        val cleanName = series.name.trim()
        if (cleanName.isBlank()) return null
        val encoded = URLEncoder.encode(cleanName, "UTF-8")
        val searchQueries = buildList {
            series.year?.takeIf { it > 1900 }?.let { add("search/tv?query=$encoded&first_air_date_year=$it") }
            add("search/tv?query=$encoded")
        }
        for (q in searchQueries) {
            val results = runCatching { tmdbGetJson(key, q, customBaseUrl).optJSONArray("results") }.getOrNull()
            if (results != null && results.length() > 0) {
                val exact = (0 until results.length()).asSequence()
                    .mapNotNull { results.optJSONObject(it) }
                    .firstOrNull { r ->
                        r.optString("name").equals(cleanName, true) ||
                            r.optString("original_name").equals(cleanName, true)
                    }
                val best = exact ?: results.optJSONObject(0)
                val id = best?.optInt("id", 0) ?: 0
                if (id > 0) return series to id
            }
        }
        return null
    }

    suspend fun calendarSchedule(
        server: MediaServerConfig,
        shows: List<MediaItem>,
        key: String,
        first: String,
        last: String,
        tmdbBaseUrl: String = ""
    ): CalendarScheduleBatch = withContext(Dispatchers.IO) {
        val todayIso = java.time.LocalDate.now().toString()
        val rows = mutableListOf<MediaItem>()
        val endedIds = mutableSetOf<String>()
        var matched = 0
        for (batch in shows.chunked(4)) {
            kotlinx.coroutines.yield()
            batch.map { ep ->
                async {
                    try {
                        val sidHint = ep.seriesId ?: ep.id
                        if (com.prism.player.core.player.CalendarScheduleLogic.isSeriesEnded(ep.seriesStatus)) {
                            return@async Pair(null as List<MediaItem>?, sidHint)
                        }
                        val (series, id) = resolveSeriesAndTmdbId(server, ep, key, tmdbBaseUrl) ?: return@async null
                        if (com.prism.player.core.player.CalendarScheduleLogic.isSeriesEnded(series.seriesStatus)) {
                            return@async Pair(null as List<MediaItem>?, series.id)
                        }
                        val info = tmdbGetJson(key, "tv/$id", tmdbBaseUrl)
                        val tmdbStatus = info.optString("status")
                        val tmdbPosterPath = info.optString("poster_path").takeIf { it.isNotBlank() && it != "null" }
                        val tmdbPosterUrl = tmdbPosterPath?.let { "https://image.tmdb.org/t/p/w500$it" }.orEmpty()
                        val resolvedSeriesPoster = series.primaryUrl.ifBlank { series.seriesPoster }.ifBlank { tmdbPosterUrl }
                        val resolvedEpPrimary = tmdbPosterUrl.ifBlank { series.primaryUrl }.ifBlank { series.backdropUrl }
                        val nextObj = info.optJSONObject("next_episode_to_air")
                        val hasFuture = nextObj?.optString("air_date")?.take(10)?.let { it >= todayIso } == true
                        if (com.prism.player.core.player.CalendarScheduleLogic.isSeriesEnded(tmdbStatus, hasFutureEpisode = hasFuture)) {
                            return@async Pair(null as List<MediaItem>?, series.id)
                        }
                        val numbers = listOfNotNull(
                            nextObj?.optInt("season_number"),
                            info.optInt("number_of_seasons"),
                            ep.seasonNumber
                        ).filter { it > 0 }.distinct().take(2)
                        val list = numbers.flatMap { sn ->
                            val episodes = tmdbGetJson(key, "tv/$id/season/$sn", tmdbBaseUrl).optJSONArray("episodes")
                                ?: return@flatMap emptyList()
                            (0 until episodes.length()).mapNotNull { index ->
                                val row = episodes.getJSONObject(index)
                                val date = row.optString("air_date").take(10)
                                if (date !in first..last) return@mapNotNull null
                                val number = row.getInt("episode_number")
                                MediaItem(
                                    id = "tmdb:$id:$sn:$number",
                                    type = "Episode",
                                    name = row.optString("name"),
                                    seriesName = series.name,
                                    seriesId = series.id,
                                    seriesPoster = resolvedSeriesPoster,
                                    primaryUrl = resolvedEpPrimary,
                                    backdropUrl = series.backdropUrl,
                                    serverId = server.id,
                                    seasonNumber = sn,
                                    episodeNumber = number,
                                    premiereDate = date,
                                    isMissingEpisode = true,
                                    seriesStatus = tmdbStatus.ifBlank { series.seriesStatus }
                                )
                            }
                        }.toMutableList()
                        if (nextObj != null) {
                            val nd = nextObj.optString("air_date").take(10)
                            val ns = nextObj.optInt("season_number", 0)
                            val ne = nextObj.optInt("episode_number", 0)
                            if (nd in first..last && ns > 0 && ne > 0 &&
                                list.none { it.seasonNumber == ns && it.episodeNumber == ne }
                            ) {
                                list.add(
                                    MediaItem(
                                        id = "tmdb:$id:$ns:$ne",
                                        type = "Episode",
                                        name = nextObj.optString("name"),
                                        seriesName = series.name,
                                        seriesId = series.id,
                                        seriesPoster = resolvedSeriesPoster,
                                        primaryUrl = resolvedEpPrimary,
                                        backdropUrl = series.backdropUrl,
                                        serverId = server.id,
                                        seasonNumber = ns,
                                        episodeNumber = ne,
                                        premiereDate = nd,
                                        isMissingEpisode = true,
                                        seriesStatus = tmdbStatus.ifBlank { series.seriesStatus }
                                    )
                                )
                            }
                        }
                        Pair(list as List<MediaItem>?, null as String?)
                    } catch (cancel: kotlinx.coroutines.CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        null
                    }
                }
            }.forEach { task ->
                val res = task.await() ?: return@forEach
                val (eps, endedSid) = res
                if (endedSid != null) {
                    endedIds.add(endedSid)
                } else if (eps != null) {
                    rows.addAll(eps)
                    matched++
                }
            }
        }
        CalendarScheduleBatch(
            episodes = rows.distinctBy { "${it.seriesId}:${it.seasonNumber}:${it.episodeNumber}" },
            matchedCount = matched,
            endedSeriesIds = endedIds
        )
    }

    suspend fun fetchSeriesSchedule(
        server: MediaServerConfig,
        series: MediaItem,
        tmdbKey: String,
        seasonNumber: Int?,
        loadedEpisodes: List<MediaItem>,
        tmdbBaseUrl: String = ""
    ): SeriesScheduleResult = withContext(Dispatchers.IO) {
        val todayIso = java.time.LocalDate.now().toString()
        val allServerEpisodes = runCatching { fetchEpisodes(server, series.id, seasonId = null) }
            .getOrNull()
            ?.takeIf { it.isNotEmpty() }
            ?: loadedEpisodes
        val combinedEpisodes = buildList {
            addAll(allServerEpisodes)
            addAll(loadedEpisodes)
        }
        val libByKey = linkedMapOf<Pair<Int, Int>, MediaItem>()
        combinedEpisodes.forEach { ep ->
            val sn = ep.seasonNumber ?: seasonNumber ?: 1
            val en = ep.episodeNumber ?: return@forEach
            if (en <= 0) return@forEach
            val prev = libByKey[sn to en]
            if (prev == null || (prev.isMissingEpisode && !ep.isMissingEpisode)) {
                libByKey[sn to en] = ep
            }
        }
        val merged = linkedMapOf<Pair<Int, Int>, SeriesScheduleEpisode>()
        libByKey.values.forEach { ep ->
            val sn = ep.seasonNumber ?: seasonNumber ?: 1
            val en = ep.episodeNumber ?: return@forEach
            if (en <= 0) return@forEach
            merged[sn to en] = SeriesScheduleEpisode(
                seasonNumber = sn,
                episodeNumber = en,
                name = ep.name,
                airDate = ep.premiereDate?.take(10).orEmpty(),
                inLibrary = !ep.isMissingEpisode,
                isPlayed = ep.isPlayed,
                libraryItem = ep
            )
        }

        if (com.prism.player.core.player.CalendarScheduleLogic.isSeriesEnded(series.seriesStatus)) {
            return@withContext SeriesScheduleResult(
                nextEpisode = null,
                episodes = merged.values.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber })),
                statusLabel = "已完结",
                tmdbMatched = false,
                isEnded = true
            )
        }

        val cleanKey = tmdbKey.trim()
        var statusLabel = "仅显示媒体库日期"
        var tmdbMatched = false
        var tmdbRawStatus = ""
        var nextFromTmdb: SeriesScheduleEpisode? = null

        if (cleanKey.isNotBlank()) {
            try {
                val resolved = resolveSeriesAndTmdbId(server, series, cleanKey, tmdbBaseUrl)
                if (resolved != null) {
                    val tmdbId = resolved.second
                    val info = tmdbGetJson(cleanKey, "tv/$tmdbId", tmdbBaseUrl)
                    tmdbMatched = true
                    tmdbRawStatus = info.optString("status")
                    statusLabel = when (tmdbRawStatus) {
                        "Returning Series" -> "连载中"
                        "Ended" -> "已完结"
                        "Canceled" -> "已取消"
                        "In Production" -> "制作中"
                        else -> tmdbRawStatus.ifBlank { "TMDB 已匹配" }
                    }
                    val nextObj = info.optJSONObject("next_episode_to_air")
                    val seasonsToFetch = listOfNotNull(
                        nextObj?.optInt("season_number"),
                        info.optInt("number_of_seasons"),
                        seasonNumber
                    ).filter { it > 0 }.distinct().take(2)
                    seasonsToFetch.forEach { sn ->
                        val arr = runCatching { tmdbGetJson(cleanKey, "tv/$tmdbId/season/$sn", tmdbBaseUrl).optJSONArray("episodes") }
                            .getOrNull() ?: return@forEach
                        for (i in 0 until arr.length()) {
                            val row = arr.optJSONObject(i) ?: continue
                            val en = row.optInt("episode_number", 0)
                            if (en <= 0) continue
                            val date = row.optString("air_date").take(10)
                            val lib = libByKey[sn to en]
                            val existing = merged[sn to en]
                            merged[sn to en] = SeriesScheduleEpisode(
                                seasonNumber = sn,
                                episodeNumber = en,
                                name = row.optString("name").ifBlank { existing?.name.orEmpty() },
                                airDate = date.ifBlank { existing?.airDate.orEmpty() },
                                inLibrary = lib != null && !lib.isMissingEpisode,
                                isPlayed = lib?.isPlayed == true,
                                libraryItem = lib
                            )
                        }
                    }
                    if (nextObj != null) {
                        val ns = nextObj.optInt("season_number", 0)
                        val ne = nextObj.optInt("episode_number", 0)
                        val nd = nextObj.optString("air_date").take(10)
                        if (ns > 0 && ne > 0 && nd.length >= 10) {
                            val lib = libByKey[ns to ne]
                            val epObj = SeriesScheduleEpisode(
                                seasonNumber = ns,
                                episodeNumber = ne,
                                name = nextObj.optString("name"),
                                airDate = nd,
                                inLibrary = lib != null && !lib.isMissingEpisode,
                                isPlayed = lib?.isPlayed == true,
                                libraryItem = lib
                            )
                            nextFromTmdb = epObj
                            merged.putIfAbsent(ns to ne, epObj)
                        }
                    }
                } else {
                    statusLabel = "TMDB 未找到该剧"
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                statusLabel = "TMDB 查询失败，显示媒体库数据"
            }
        } else {
            statusLabel = "未配置 TMDB 密钥，仅显示媒体库日期"
        }

        val sorted = merged.values.sortedWith(compareBy({ it.seasonNumber }, { it.episodeNumber }))
        val nextPicked = nextFromTmdb?.takeIf { it.airDate >= todayIso } ?: run {
            val candidates = sorted
                .filter { !it.inLibrary && it.airDate.length >= 10 }
                .map { Triple(it.seasonNumber, it.episodeNumber, it.airDate) }
            val pick = com.prism.player.core.player.CalendarScheduleLogic.pickNextAirDateLabel(candidates, todayIso)
            if (pick != null) sorted.firstOrNull { it.seasonNumber == pick.first && it.episodeNumber == pick.second }
            else {
                val anyFuture = sorted
                    .filter { it.airDate.length >= 10 }
                    .map { Triple(it.seasonNumber, it.episodeNumber, it.airDate) }
                val pick2 = com.prism.player.core.player.CalendarScheduleLogic.pickNextAirDateLabel(anyFuture, todayIso)
                pick2?.let { p -> sorted.firstOrNull { it.seasonNumber == p.first && it.episodeNumber == p.second } }
            }
        }
        val ended = com.prism.player.core.player.CalendarScheduleLogic.isSeriesEnded(
            status = tmdbRawStatus.ifBlank { series.seriesStatus },
            hasFutureEpisode = nextPicked != null
        )
        SeriesScheduleResult(
            nextEpisode = if (ended) null else nextPicked,
            episodes = sorted,
            statusLabel = statusLabel,
            tmdbMatched = tmdbMatched,
            isEnded = ended
        )
    }

    suspend fun browseSection(server: MediaServerConfig, root: String, tab: Int, node: String?, start: Int): PagedMediaResult =
        withContext(Dispatchers.IO) {
            if (server.protocol == ServerProtocol.FEINIU) {
                return@withContext feiniuClient.fetchItemsInView(server, root, limit = 40, startIndex = start)
            }
            val genres = tab == 1 && node == null
            val base = server.effectiveBaseUrl()
            val fields = "Fields=Overview,Genres,ImageTags,CommunityRating,ProductionYear,RecursiveItemCount,ProviderIds"
            val prefix = when {
                genres -> "$base/Genres?UserId=${server.userId}&ParentId=$root&IncludeItemTypes=Movie,Series&Recursive=true"
                tab == 1 -> "$base/Users/${server.userId}/Items?ParentId=$root&GenreIds=$node&IncludeItemTypes=Movie,Series&Recursive=true"
                else -> "$base/Users/${server.userId}/Items?ParentId=${node ?: root}&Recursive=false"
            }
            val req = Request.Builder().url("$prefix&StartIndex=$start&Limit=100&EnableTotalRecordCount=true&$fields")
                .apply { applyAuth(this,server) }.get().build()
            client.newCall(req).execute().use { response ->
                if (response.code == 401) return@use PagedMediaResult(emptyList(), 0)
                check(response.isSuccessful)
                val data = JSONObject(response.body?.string().orEmpty())
                val list = data.getJSONArray("Items")
                val rows = (0 until list.length()).mapNotNull { i ->
                    val raw = list.getJSONObject(i)
                    val parsed = parseMediaItem(server,raw,false) ?: return@mapNotNull null
                    when {
                        genres -> parsed.copy(type = "Genre")
                        raw.optBoolean("IsFolder") && parsed.type !in listOf("Series","Season") -> parsed.copy(type = "Folder")
                        else -> parsed
                    }
                }
                PagedMediaResult(rows, data.optInt("TotalRecordCount", start + rows.size))
            }
        }

    suspend fun fetchWeeklyEpisodes(server: MediaServerConfig, firstDay: String, lastDay: String): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val base = server.effectiveBaseUrl()
            val url = "$base/Users/${server.userId}/Items?Recursive=true&IncludeItemTypes=Episode" +
                "&MinPremiereDate=${firstDay}T00:00:00Z&MaxPremiereDate=${lastDay}T23:59:59Z" +
                "&Fields=PremiereDate,ImageTags,ProviderIds,UserData,LocationType&Limit=1000&SortBy=PremiereDate&SortOrder=Descending"
            val primary = fetchItemList(server, url, strict = true)
                .filter { it.premiereDate?.take(10).orEmpty() in firstDay..lastDay }
            // 部分 Emby/Jellyfin 服务器对电视剧单集的 MinPremiereDate 筛选不完整，补充拉取近期入库剧集
            val recent = runCatching {
                val recentUrl = "$base/Users/${server.userId}/Items?Recursive=true&IncludeItemTypes=Episode" +
                    "&Fields=PremiereDate,ImageTags,ProviderIds,UserData,LocationType&Limit=160&SortBy=DateCreated,PremiereDate&SortOrder=Descending"
                fetchItemList(server, recentUrl, strict = false)
                    .filter { it.premiereDate?.take(10).orEmpty() in firstDay..lastDay }
            }.getOrDefault(emptyList())
            (primary + recent).distinctBy { it.id }
        }

    /** 拉取当前服务器中正在连载的剧集（同时涵盖电视剧、国漫、日漫等所有 Series），用于补全追剧日历与 TMDB 排期。 */
    suspend fun fetchContinuingSeries(server: MediaServerConfig, limit: Int = 24): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val base = server.effectiveBaseUrl()
            val url = "$base/Users/${server.userId}/Items?Recursive=true&IncludeItemTypes=Series" +
                "&SeriesStatus=Continuing" +
                "&Fields=Overview,ImageTags,ProductionYear,CommunityRating,PremiereDate,ProviderIds,DateLastContentAdded,Status" +
                "&SortBy=DateLastContentAdded,PremiereDate,DateCreated&SortOrder=Descending&Limit=$limit"
            val list = runCatching { fetchItemList(server, url, strict = false) }.getOrDefault(emptyList())
            list.map { item ->
                item.copy(
                    seriesId = item.id,
                    seriesName = item.name,
                    seriesPoster = item.primaryUrl
                )
            }
        }

    suspend fun fetchWatchList(server: MediaServerConfig, favorites: Boolean): List<MediaItem> = withContext(Dispatchers.IO) {
        val filter = if (favorites) "Filters=IsFavorite&IncludeItemTypes=Movie,Series,Episode&SortBy=SortName&SortOrder=Ascending"
            else "Filters=IsPlayed&IncludeItemTypes=Movie,Episode&SortBy=DatePlayed&SortOrder=Descending"
        val url = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items?Recursive=true&Limit=100&$filter" +
            "&Fields=Overview,ImageTags,CommunityRating,PremiereDate,ProviderIds,UserData"
        val req = Request.Builder().url(url).apply { applyAuth(this, server) }.get().build()
        client.newCall(req).execute().use { resp ->
            if (resp.code == 401) return@use emptyList()
            check(resp.isSuccessful)
            parseItemsArray(server, JSONObject(resp.body?.string().orEmpty()).getJSONArray("Items"))
        }
    }
    suspend fun clearResume(server: MediaServerConfig, id: String): Boolean = withContext(Dispatchers.IO) {
        val base = server.effectiveBaseUrl()
        val emby = server.protocol == ServerProtocol.EMBY
        val url = if (emby) "$base/Users/${server.userId}/Items/$id/HideFromResume?Hide=true"
            else "$base/UserItems/$id/UserData?userId=${server.userId}"
        fun request() = Request.Builder().url(url).apply { applyAuth(this, server) }
        val body = if (emby) "" else client.newCall(request().get().build()).execute().use { response ->
            if (!response.isSuccessful) return@withContext false
            val data = JSONObject(response.body?.string() ?: return@withContext false)
            if (!data.has("PlaybackPositionTicks")) return@withContext false
            data.put("PlaybackPositionTicks", 0L).toString()
        }
        client.newCall(request().post(body.toRequestBody(jsonType)).build()).execute().use { response ->
            if (!response.isSuccessful) return@withContext false
            if (!emby) {
                val result = response.body?.string().orEmpty()
                if (result.isNotBlank() && JSONObject(result).optLong("PlaybackPositionTicks", -1L) != 0L) return@withContext false
            }
            true
        }
    }

    suspend fun fetchResumeItems(server: MediaServerConfig, strict: Boolean = false): List<MediaItem> = withContext(Dispatchers.IO) {
        if (server.protocol == ServerProtocol.FEINIU) {
            return@withContext feiniuClient.fetchResumeItems(server, strict = strict)
        }
        val url = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items/Resume" +
            "?Limit=24&Recursive=true&MediaTypes=Video" +
            "&Fields=Overview,Genres,OfficialRating,ImageTags,CommunityRating,PremiereDate,ProviderIds,Status"
        val raw = fetchItemList(server, url, strict = strict)
        if (strict) return@withContext raw
        // Deduplicate multiple in-progress episodes of the same Series
        raw.distinctBy { it.seriesId?.takeIf { sid -> sid.isNotBlank() } ?: it.id }
    }

    suspend fun fetchNextUpItems(server: MediaServerConfig, strict: Boolean = false): List<MediaItem> = withContext(Dispatchers.IO) {
        if (server.protocol == ServerProtocol.FEINIU) {
            return@withContext emptyList()
        }
        val url = "${server.effectiveBaseUrl()}/Shows/NextUp" +
            "?UserId=${server.userId}&Limit=24" +
            "&Fields=Overview,PremiereDate,ImageTags,ProductionYear,CommunityRating,RecursiveItemCount,ProviderIds"
        fetchItemList(server, url, strict).distinctBy { it.seriesId?.takeIf { sid -> sid.isNotBlank() } ?: it.id }
    }

    suspend fun fetchLatestItems(server: MediaServerConfig, limit: Int = 14): List<MediaItem> = withContext(Dispatchers.IO) {
        if (server.protocol == ServerProtocol.FEINIU) {
            return@withContext feiniuClient.fetchItemsInView(server, null, limit = limit, startIndex = 0).items
        }
        val url = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items/Latest" +
            "?Limit=$limit&GroupItems=true&EnableImages=true&EnableUserData=true" +
            "&Fields=Overview,Genres,OfficialRating,ImageTags,BackdropImageTags,CommunityRating,ProductionYear,RecursiveItemCount,ProviderIds,Status,UserData"
        val req = Request.Builder().url(url).apply { applyAuth(this, server) }.get().build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                parseLatestArray(server, resp.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList())
    }

    /** Refresh existing carousel metadata in one request, without selecting a new random batch. */
    suspend fun fetchCurrentHeroItems(server: MediaServerConfig, ids: List<String>): List<MediaItem> =
        withContext(Dispatchers.IO) {
            if (ids.isEmpty()) return@withContext emptyList()
            if (server.protocol == ServerProtocol.FEINIU) {
                return@withContext feiniuClient.fetchItemsInView(server, null, limit = 48, startIndex = 0)
                    .items.filter { it.id in ids }
            }
            val encoded = ids.joinToString(",") { android.net.Uri.encode(it) }
            val url = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items?Ids=$encoded&Recursive=true" +
                "&EnableImages=true&EnableUserData=true&Fields=Overview,Genres,OfficialRating,ImageTags," +
                "BackdropImageTags,CommunityRating,ProductionYear,RecursiveItemCount,ProviderIds,UserData"
            fetchItemList(server, url)
        }

    suspend fun fetchHeroRecommendationPool(
        server: MediaServerConfig,
        shuffleSeed: Long,
        targetSize: Int = 10,
        excludeIds: Set<String> = emptySet()
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        if (server.protocol == ServerProtocol.FEINIU) {
            val pool = feiniuClient.fetchItemsInView(server, null, limit = targetSize.coerceAtLeast(48), startIndex = 0).items
                .shuffled(java.util.Random(shuffleSeed))
            return@withContext com.prism.player.core.player.HeroBatchRefreshLogic.selectNextBatch(
                candidates = pool,
                idOf = { it.id },
                excludeIds = excludeIds,
                targetSize = targetSize
            )
        }
        val fields = "Overview,Genres,OfficialRating,ImageTags,BackdropImageTags,CommunityRating,ProductionYear,RecursiveItemCount,ProviderIds,UserData"
        val randomUrl = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items" +
            "?IncludeItemTypes=Movie,Series&Recursive=true" +
            "&SortBy=Random&Limit=36&EnableUserData=true&Fields=$fields"
        val randomPool = fetchItemList(server, randomUrl).distinctBy { it.id }
        val latestPool = fetchLatestItems(server, limit = 16)

        val rng = java.util.Random(shuffleSeed)
        val allCandidates = (randomPool + latestPool)
            .distinctBy { it.id }
            .filter { it.backdropTag != null || it.primaryTag != null }
            .ifEmpty { (randomPool + latestPool).distinctBy { it.id } }

        // 优先挑选带横屏剧照且不在上一轮出现过的新作品，保证每次冷启动/下拉刷新真正换新
        val freshBackdrop = allCandidates.filter { it.id !in excludeIds && it.backdropTag != null }.shuffled(rng)
        val freshOther = allCandidates.filter { it.id !in excludeIds && it.backdropTag == null }.shuffled(rng)
        val repeatFallback = allCandidates.filter { it.id in excludeIds }.shuffled(rng)

        val merged = mutableListOf<MediaItem>()
        for (bucket in listOf(freshBackdrop, freshOther, repeatFallback)) {
            for (cand in bucket) {
                if (merged.size >= targetSize) break
                if (merged.none { it.id == cand.id }) merged.add(cand)
            }
            if (merged.size >= targetSize) break
        }
        merged
    }

    suspend fun fetchItemsInView(
        server: MediaServerConfig,
        parentId: String,
        sortMode: LibrarySortMode = LibrarySortMode.DATE_LAST_CONTENT_ADDED,
        sortOrder: LibrarySortOrder = sortMode.defaultOrder,
        searchTerm: String = "",
        startIndex: Int = 0,
        limit: Int = 120,
        collectionType: String = ""
    ): PagedMediaResult = withContext(Dispatchers.IO) {
        if (server.protocol == ServerProtocol.FEINIU) {
            if (searchTerm.isNotBlank()) {
                val found = feiniuClient.search(server, searchTerm)
                return@withContext PagedMediaResult(found, found.size)
            }
            return@withContext feiniuClient.fetchItemsInView(server, parentId, limit = limit, startIndex = startIndex)
        }
        val searchParam = if (searchTerm.isNotBlank()) {
            "&SearchTerm=${URLEncoder.encode(searchTerm.trim(), "UTF-8")}"
        } else ""
        val sortParam = if (sortMode == LibrarySortMode.RANDOM) {
            "&SortBy=Random"
        } else {
            "&SortBy=${sortMode.sortBy}&SortOrder=${sortOrder.apiValue}"
        }
        val includeTypes = includeItemTypesForView(collectionType)
        val url = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items" +
            "?ParentId=$parentId&IncludeItemTypes=$includeTypes&Recursive=true" +
            sortParam +
            "&StartIndex=$startIndex&Limit=$limit$searchParam" +
            "&EnableUserData=true&Fields=Overview,Genres,OfficialRating,ImageTags,CommunityRating,ProductionYear,RecursiveItemCount,ProviderIds,Status,UserData"
        val req = Request.Builder().url(url).apply { applyAuth(this, server) }.get().build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use PagedMediaResult(emptyList(), 0)
                val root = JSONObject(resp.body?.string().orEmpty())
                val total = root.optInt("TotalRecordCount", 0)
                val arr = root.optJSONArray("Items") ?: JSONArray()
                val items = parseItemsArray(server, arr).distinctBy { it.id }
                PagedMediaResult(items, if (total > 0) total else (startIndex + items.size))
            }
        }.getOrDefault(PagedMediaResult(emptyList(), 0))
    }

    suspend fun fetchItemDetail(server: MediaServerConfig, itemId: String): MediaItem? = withContext(Dispatchers.IO) {
        if (server.protocol == ServerProtocol.FEINIU) {
            return@withContext feiniuClient.fetchItemDetail(server, itemId)
        }
        val url = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items/$itemId" +
            "?EnableUserData=true&Fields=Overview,Genres,People,MediaSources,MediaStreams,OfficialRating,CommunityRating,CriticRating,DateCreated," +
            "ProductionYear,PremiereDate,ChildCount,RecursiveItemCount,ImageTags,ProviderIds,ExternalUrls,Studios,Path,Status,UserData"
        val req = Request.Builder().url(url).apply { applyAuth(this, server) }.get().build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val o = JSONObject(resp.body?.string().orEmpty())
                parseMediaItem(server, o, includeDetails = true)
            }
        }.getOrNull()
    }

    suspend fun fetchItemArtworks(server: MediaServerConfig, itemId: String): List<String> = withContext(Dispatchers.IO) {
        val url = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items/$itemId?Fields=BackdropImageTags"
        val req = Request.Builder().url(url).apply { applyAuth(this, server) }.get().build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val o = JSONObject(resp.body?.string().orEmpty())
                val tags = o.optJSONArray("BackdropImageTags") ?: return@use emptyList()
                buildList {
                    for (i in 0 until tags.length().coerceAtMost(8)) {
                        val tag = tags.optString(i).takeIf { it.isNotBlank() }
                        add(backdropUrl(server, itemId, index = i, maxWidth = 1080, tag = tag))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchSimilarItems(server: MediaServerConfig, itemId: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val url = "${server.effectiveBaseUrl()}/Items/$itemId/Similar" +
            "?UserId=${server.userId}&Limit=12&Fields=Overview,Genres,ProductionYear,CommunityRating,ImageTags,ProviderIds"
        fetchItemList(server, url).distinctBy { it.id }
    }

    suspend fun fetchSeasons(server: MediaServerConfig, seriesId: String): List<MediaSeason> = withContext(Dispatchers.IO) {
        if (server.protocol == ServerProtocol.FEINIU) {
            return@withContext feiniuClient.fetchSeasons(server, seriesId)
        }
        val url = "${server.effectiveBaseUrl()}/Shows/$seriesId/Seasons?UserId=${server.userId}&Fields=ItemCounts"
        val req = Request.Builder().url(url).apply { applyAuth(this, server) }.get().build()
        runCatching {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("Items") ?: return@use emptyList()
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("Id")
                        if (id.isBlank()) continue
                        add(
                            MediaSeason(
                                id = id,
                                name = o.optString("Name", "第 ${o.optInt("IndexNumber", i + 1)} 季"),
                                indexNumber = o.optInt("IndexNumber", i + 1),
                                episodeCount = o.optInt("ChildCount", 0)
                            )
                        )
                    }
                }.sortedBy { if (it.indexNumber == 0) Int.MAX_VALUE else it.indexNumber }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun fetchEpisodes(server: MediaServerConfig, seriesId: String, seasonId: String? = null): List<MediaItem> =
        withContext(Dispatchers.IO) {
            if (server.protocol == ServerProtocol.FEINIU) {
                return@withContext feiniuClient.fetchEpisodes(server, seriesId, seasonId)
            }
            val seasonParam = if (!seasonId.isNullOrBlank()) "&SeasonId=$seasonId" else ""
            val url = "${server.effectiveBaseUrl()}/Shows/$seriesId/Episodes?UserId=${server.userId}$seasonParam" +
                "&Fields=Overview,ProviderIds,MediaSources,MediaStreams,Path,CommunityRating,PremiereDate,RunTimeTicks,UserData,ImageTags,SeasonId"
            val list = fetchItemList(server, url)
            list.distinctBy { ep ->
                val s = ep.seasonNumber ?: -1
                val e = ep.episodeNumber ?: -1
                if (e >= 0) "S${s}E${e}" else ep.id
            }.sortedWith(compareBy({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 }))
        }

    suspend fun search(server: MediaServerConfig, query: String, strict: Boolean = false): List<MediaItem> = withContext(Dispatchers.IO) {
        if (server.protocol == ServerProtocol.FEINIU) {
            return@withContext feiniuClient.search(server, query, strict)
        }
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items?SearchTerm=$encoded&Recursive=true" +
            "&IncludeItemTypes=Movie,Series,Episode&Limit=30&EnableUserData=true&Fields=Overview,Genres,OfficialRating,ImageTags,CommunityRating,ProductionYear,RecursiveItemCount,ProviderIds,UserData"
        fetchItemList(server, url, strict).distinctBy { it.id }
    }

    suspend fun searchActors(server: MediaServerConfig, query: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val term = URLEncoder.encode(query.trim(), "UTF-8")
        fetchItemList(server, "${server.effectiveBaseUrl()}/Persons?UserId=${server.userId}&SearchTerm=$term&PersonTypes=Actor&Limit=25", strict = true)
    }

    suspend fun filmography(server: MediaServerConfig, personId: String): List<MediaItem> = withContext(Dispatchers.IO) {
        val id = URLEncoder.encode(personId, "UTF-8")
        fetchItemList(server, "${server.effectiveBaseUrl()}/Users/${server.userId}/Items?PersonIds=$id&Recursive=true&IncludeItemTypes=Movie,Series&Fields=ProviderIds&Limit=100", strict = true)
    }


    suspend fun findMatchingSources(
        servers: List<MediaServerConfig>,
        target: MediaItem
    ): List<AggregatedServerSource> = withContext(Dispatchers.IO) {
        val normTitle = normalizeTitle(target.name)
        val results = mutableListOf<AggregatedServerSource>()

        servers.forEach { server ->
            runCatching {
                val matches = search(server, target.name).filter { candidate ->
                    val sameType = candidate.type.equals(target.type, ignoreCase = true)
                    val imdbMatch = !target.providerIds.imdbId.isNullOrBlank() &&
                        target.providerIds.imdbId.equals(candidate.providerIds.imdbId, ignoreCase = true)
                    val tmdbMatch = !target.providerIds.tmdbId.isNullOrBlank() &&
                        target.providerIds.tmdbId.equals(candidate.providerIds.tmdbId, ignoreCase = true)
                    val titleMatch = normalizeTitle(candidate.name) == normTitle && sameType
                    imdbMatch || tmdbMatch || titleMatch
                }
                matches.take(3).forEach { m ->
                    val detailed = if (m.techSpecs == null) fetchItemDetail(server, m.id) ?: m else m
                    val summary = detailed.techSpecs?.compactSummary?.takeIf { it.isNotBlank() }
                        ?: if (detailed.type.equals("Series", true)) "${detailed.episodeCount ?: "?"} 集"
                        else detailed.year?.toString() ?: "可播放"
                    results.add(AggregatedServerSource(server, detailed, summary))
                }
            }
        }
        results.distinctBy { "${it.server.id}|${it.item.id}" }
    }

    /** 0ms 同步提取当前服务器自身版本列表（进入详情页立刻秒出）。 */
    fun extractLocalVersionOptions(server: MediaServerConfig?, target: MediaItem): List<MediaVersionOption> {
        val out = mutableListOf<MediaVersionOption>()
        if (target.mediaVersions.isNotEmpty()) {
            out.addAll(target.mediaVersions)
        } else if (server != null && target.techSpecs != null) {
            out.add(
                MediaVersionOption(
                    id = "${server.id}|${target.id}|${target.techSpecs.mediaSourceId ?: "0"}",
                    server = server,
                    item = target,
                    mediaSourceId = target.techSpecs.mediaSourceId,
                    versionName = target.name,
                    techSpecs = target.techSpecs,
                    bitrateMbps = target.bitrateMbps,
                    sizeBytes = 0L,
                    filePath = target.filePath,
                    streamDetails = target.streamDetails
                )
            )
        }
        return out.distinctBy { it.id }
    }

    // Provider lookups can return unrelated rows on older servers. Verify every hit locally.
    suspend fun fetchCrossServerVersionsForSingleServer(
        server: MediaServerConfig, target: MediaItem
    ): List<MediaVersionOption> = withContext(Dispatchers.IO) {
        val ids = target.providerIds
        val provider = listOfNotNull(
            ids.tmdbId?.takeIf { it.isNotBlank() }?.let { "Tmdb.$it" },
            ids.imdbId?.takeIf { it.isNotBlank() }?.let { "Imdb.$it" }
        ).joinToString(",")
        val base = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items?Recursive=true" +
            "&IncludeItemTypes=${URLEncoder.encode(target.type, "UTF-8")}&Limit=60&Fields=ProviderIds,ProductionYear,MediaSources,MediaStreams,Path"
        fun same(m: MediaItem, requireId: Boolean): Boolean {
            if (!m.type.equals(target.type, true)) return false
            if (target.type.equals("Episode", true) && (m.seasonNumber != target.seasonNumber ||
                    m.episodeNumber != target.episodeNumber)) return false
            val pairs = listOf(ids.tmdbId to m.providerIds.tmdbId, ids.imdbId to m.providerIds.imdbId)
                .filter { !it.first.isNullOrBlank() && !it.second.isNullOrBlank() }
            if (pairs.isNotEmpty()) return pairs.all { it.first.equals(it.second, true) }
            return !requireId && normalizeTitle(m.name) == normalizeTitle(target.name) &&
                (m.year == null || target.year == null || m.year == target.year) &&
                (!target.type.equals("Episode", true) || (!target.seriesName.isNullOrBlank() && m.seriesName == target.seriesName))
        }
        val byId = if (provider.isBlank()) emptyList() else
            fetchItemList(server, "$base&AnyProviderIdEquals=${URLEncoder.encode(provider, "UTF-8")}").filter { same(it, true) }
        val matches = byId.ifEmpty {
            fetchItemList(server, "$base&SearchTerm=${URLEncoder.encode(target.name, "UTF-8")}", strict = true)
                .filter { same(it, false) }
        }
        matches.distinctBy { it.id }.take(6).flatMap { hit ->
            val full = if (hit.mediaVersions.isNotEmpty()) hit else fetchItemDetail(server, hit.id) ?: hit
            extractLocalVersionOptions(server, full)
        }.distinctBy { it.id }
    }

    // Episode titles often differ between libraries. Match the parent series first.
    suspend fun versionsForEpisode(node: MediaServerConfig, series: MediaItem, episode: MediaItem): List<MediaVersionOption> =
        withContext(Dispatchers.IO) {
            val season = episode.seasonNumber ?: return@withContext emptyList()
            val number = episode.episodeNumber ?: return@withContext emptyList()
            val ids = series.providerIds
            val key = ids.tmdbId?.takeIf { it.isNotBlank() }?.let { "Tmdb.$it" }
                ?: ids.imdbId?.takeIf { it.isNotBlank() }?.let { "Imdb.$it" }
            val base = "${node.effectiveBaseUrl()}/Users/${node.userId}/Items?Recursive=true&IncludeItemTypes=Series&Fields=ProviderIds,ProductionYear&Limit=40"
            fun matches(other: MediaItem): Boolean {
                val pairs = listOf(ids.tmdbId to other.providerIds.tmdbId, ids.imdbId to other.providerIds.imdbId)
                    .filter { !it.first.isNullOrBlank() && !it.second.isNullOrBlank() }
                return if (pairs.isNotEmpty()) pairs.all { it.first.equals(it.second, true) }
                    else normalizeTitle(series.name) == normalizeTitle(other.name) &&
                        (series.year == null || other.year == null || series.year == other.year)
            }
            val candidates = key?.let { fetchItemList(node, "$base&AnyProviderIdEquals=${URLEncoder.encode(it,"UTF-8")}").filter(::matches) }
                .orEmpty().ifEmpty { fetchItemList(node, "$base&SearchTerm=${URLEncoder.encode(series.name,"UTF-8")}").filter(::matches) }
            candidates.distinctBy { it.id }.take(3).flatMap { show ->
                val url = "${node.effectiveBaseUrl()}/Shows/${show.id}/Episodes?UserId=${node.userId}&Season=$season&Fields=ProviderIds,MediaSources,MediaStreams,Path"
                fetchItemList(node,url).filter { it.seasonNumber == season && it.episodeNumber == number && !it.isMissingEpisode }
                    .flatMap { hit -> extractLocalVersionOptions(node, fetchItemDetail(node,hit.id) ?: hit) }
            }.distinctBy { it.id }.ifEmpty { fetchCrossServerVersionsForSingleServer(node,episode) }
        }

    suspend fun collectAllVersionOptions(
        servers: List<MediaServerConfig>,
        target: MediaItem,
        enableCrossServer: Boolean
    ): List<MediaVersionOption> = withContext(Dispatchers.IO) {
        val out = mutableListOf<MediaVersionOption>()
        val targetServer = servers.firstOrNull { it.id == target.serverId }
        if (target.mediaVersions.isNotEmpty()) {
            out.addAll(target.mediaVersions)
        } else if (targetServer != null && target.techSpecs != null) {
            out.add(
                MediaVersionOption(
                    id = "${targetServer.id}|${target.id}|${target.techSpecs.mediaSourceId ?: "0"}",
                    server = targetServer,
                    item = target,
                    mediaSourceId = target.techSpecs.mediaSourceId,
                    versionName = target.name,
                    techSpecs = target.techSpecs,
                    bitrateMbps = target.bitrateMbps,
                    sizeBytes = 0L,
                    filePath = target.filePath,
                    streamDetails = target.streamDetails
                )
            )
        }

        if (enableCrossServer && servers.size > 1) {
            val normTitle = normalizeTitle(target.name)
            servers.filterNot { it.id == target.serverId }.forEach { server ->
                runCatching {
                    val matches = search(server, target.name).filter { candidate ->
                        val sameType = candidate.type.equals(target.type, ignoreCase = true)
                        val imdbMatch = !target.providerIds.imdbId.isNullOrBlank() &&
                            target.providerIds.imdbId.equals(candidate.providerIds.imdbId, ignoreCase = true)
                        val tmdbMatch = !target.providerIds.tmdbId.isNullOrBlank() &&
                            target.providerIds.tmdbId.equals(candidate.providerIds.tmdbId, ignoreCase = true)
                        val titleMatch = normalizeTitle(candidate.name) == normTitle && sameType
                        imdbMatch || tmdbMatch || titleMatch
                    }
                    matches.take(3).forEach { m ->
                        val detailed = fetchItemDetail(server, m.id) ?: m
                        if (detailed.mediaVersions.isNotEmpty()) {
                            out.addAll(detailed.mediaVersions)
                        } else if (detailed.techSpecs != null) {
                            out.add(
                                MediaVersionOption(
                                    id = "${server.id}|${detailed.id}|${detailed.techSpecs.mediaSourceId ?: "0"}",
                                    server = server,
                                    item = detailed,
                                    mediaSourceId = detailed.techSpecs.mediaSourceId,
                                    versionName = detailed.name,
                                    techSpecs = detailed.techSpecs,
                                    bitrateMbps = detailed.bitrateMbps,
                                    sizeBytes = 0L,
                                    filePath = detailed.filePath,
                                    streamDetails = detailed.streamDetails
                                )
                            )
                        }
                    }
                }
            }
        }
        out.distinctBy { it.id }
    }

    /**
     * Resolves a direct-play URL WITHOUT setting Authorization header so 302 redirects
     * to 115 / Quark / Aliyun / OSS / S3 CDNs never fail with HTTP 400/403!
     */
    suspend fun resolvePlaySource(
        server: MediaServerConfig,
        item: MediaItem,
        preferredMediaSourceId: String? = null,
        startup: PlaybackStartup? = null
    ): MediaSource = withContext(Dispatchers.IO) {
        if (server.protocol == ServerProtocol.FEINIU) {
            return@withContext feiniuClient.resolvePlaySource(server, item, startup)
        }
        val title = if (!item.seriesName.isNullOrBlank() && item.episodeNumber != null) {
            "${item.seriesName} · E${item.episodeNumber} ${item.name}"
        } else {
            item.name
        }

        val msQuery = if (!preferredMediaSourceId.isNullOrBlank()) "&MediaSourceId=$preferredMediaSourceId" else ""
        var resolvedMsId: String? = preferredMediaSourceId
        var playbackSpecs: MediaTechSpecs? = null
        var playbackMbps: Double? = null
        var finalUrl = "${server.effectiveBaseUrl()}/Videos/${item.id}/stream?Static=true$msQuery&api_key=${server.accessToken}"
        // 双重识别线索①：优先使用目标版本自身的元数据，避免多版本条目下外层字段串味
        val matchedVersion = if (!preferredMediaSourceId.isNullOrBlank()) {
            item.mediaVersions.firstOrNull { it.mediaSourceId == preferredMediaSourceId }
        } else {
            null
        }
        val canFallbackOuter = matchedVersion == null && item.mediaVersions.size <= 1
        var containerHint = matchedVersion?.techSpecs?.container
            ?: if (canFallbackOuter) item.techSpecs?.container.orEmpty() else ""
        var pathHint = matchedVersion?.filePath
            ?: if (canFallbackOuter) item.filePath.orEmpty() else ""
        var defaultAudioCodecHint = extractDefaultAudioCodecHint(item)
        var isIso = com.prism.player.core.disc.IsoMagicProbe.looksLikeDiscByMetadata(
            isIsoHint = matchedVersion?.techSpecs?.isIso == true || (canFallbackOuter && item.techSpecs?.isIso == true),
            displayName = matchedVersion?.versionName ?: item.name,
            uri = "",
            containerHint = containerHint,
            pathHint = pathHint
        )

        val deviceProfileBody = JSONObject().apply {
            put("UserId", server.userId)
            put("EnableDirectPlay", true)
            put("EnableDirectStream", true)
            put("EnableTranscoding", false)
            put(
                "DeviceProfile",
                JSONObject().apply {
                    put("MaxStreamingBitrate", 200_000_000)
                    put(
                        "DirectPlayProfiles",
                        JSONArray().put(
                            JSONObject().apply {
                                put("Type", "Video")
                                put("Container", "mkv,mp4,m4v,m2ts,ts,iso,mov,webm,avi,flv")
                            }
                        )
                    )
                }
            )
        }.toString()

        val skipPlaybackProbe = server.strmSkipPlaybackInfo &&
            (com.prism.player.core.player.StrmHeaderLogic.isStrmMedia(pathHint, containerHint, item.name) ||
                item.filePath.isNullOrBlank())

        if (skipPlaybackProbe) {
            startup?.skippedInfo()
            Log.i("PrismHUD", "[STRM-FAST] 跳过 /PlaybackInfo 探测，直出静态流: $title")
        } else runCatching {
            val req = Request.Builder()
                .url("${server.effectiveBaseUrl()}/Items/${item.id}/PlaybackInfo?UserId=${server.userId}")
                .apply { applyAuth(this, server) }
                .post(deviceProfileBody.toRequestBody(jsonType))
                .build()
            fun fetchInfo() = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w("PrismHUD", "PlaybackInfo HTTP ${resp.code} for ${item.name}, using Static=true fallback")
                    null
                } else resp.body?.string()
            }
            val payload = if (startup == null) fetchInfo() else startup.playbackInfo { fetchInfo() }
            payload?.let {
                val root = JSONObject(it)
                val sources = root.optJSONArray("MediaSources") ?: return@let
                if (sources.length() == 0) return@let
                var ms = sources.getJSONObject(0)
                if (!preferredMediaSourceId.isNullOrBlank()) {
                    for (i in 0 until sources.length()) {
                        val candidate = sources.optJSONObject(i) ?: continue
                        if (candidate.optString("Id") == preferredMediaSourceId) {
                            ms = candidate
                            break
                        }
                    }
                }
                playbackSpecs = parseTechSpecsForMediaSource(ms)
                playbackMbps = ms.optLong("Bitrate").takeIf { it > 0 }?.let { it / 1_000_000.0 }
                val msId = ms.optString("Id").takeIf { it.isNotBlank() }
                if (msId != null) resolvedMsId = msId
                val container = ms.optString("Container", "")
                val path = ms.optString("Path", "")
                val directStreamUrl = ms.optString("DirectStreamUrl").takeIf { it.isNotBlank() }

                if (container.isNotBlank()) containerHint = container
                if (path.isNotBlank()) pathHint = path
                ms.optJSONArray("MediaStreams")?.let { streams ->
                    var firstAudio = ""
                    var defaultAudio = ""
                    for (si in 0 until streams.length()) {
                        val s = streams.optJSONObject(si) ?: continue
                        if (!s.optString("Type").equals("Audio", ignoreCase = true)) continue
                        val combo = listOf(s.optString("Codec"), s.optString("Profile"), s.optString("DisplayTitle"))
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                        if (firstAudio.isEmpty() && combo.isNotBlank()) firstAudio = combo
                        if (s.optBoolean("IsDefault", false) && combo.isNotBlank()) {
                            defaultAudio = combo
                            break
                        }
                    }
                    val picked = defaultAudio.ifBlank { firstAudio }
                    if (picked.isNotBlank()) defaultAudioCodecHint = picked
                }
                val msKind = com.prism.player.core.disc.IsoMagicProbe.detectDiscKind(
                    container = container,
                    path = path,
                    name = ms.optString("Name"),
                    videoType = ms.optString("VideoType"),
                    isoType = ms.optString("IsoType")
                )
                isIso = when {
                    msKind == com.prism.player.core.disc.DiscKind.BD_ISO -> true
                    msKind == com.prism.player.core.disc.DiscKind.NONE && sources.length() == 1 ->
                        item.techSpecs?.isIso == true && !com.prism.player.core.disc.IsoMagicProbe.isDefinitelyNonDiscContainer(
                            containerHint = containerHint,
                            pathHint = pathHint,
                            displayName = ms.optString("Name"),
                            uri = ""
                        )
                    else -> false
                }
                if (msKind == com.prism.player.core.disc.DiscKind.DVD_ISO && containerHint.isBlank()) {
                    containerHint = "dvd-iso"
                }

                val isDirectStatic = directStreamUrl != null &&
                    (directStreamUrl.contains("Static=true", ignoreCase = true) ||
                        (!directStreamUrl.contains("master.m3u8", ignoreCase = true) &&
                            !directStreamUrl.contains("Transcode", ignoreCase = true)))

                if (isDirectStatic && directStreamUrl != null) {
                    val baseJoined = if (directStreamUrl.startsWith("http://") || directStreamUrl.startsWith("https://")) {
                        directStreamUrl
                    } else {
                        val rootHost = server.effectiveBaseUrl().let {
                            if (directStreamUrl.startsWith("/emby/") && it.endsWith("/emby")) {
                                it.removeSuffix("/emby")
                            } else {
                                it
                            }
                        }
                        "$rootHost/${directStreamUrl.trimStart('/')}"
                    }
                    finalUrl = if (baseJoined.contains("api_key=", ignoreCase = true) ||
                        baseJoined.contains("sign=", ignoreCase = true)
                    ) {
                        baseJoined
                    } else {
                        val sep = if (baseJoined.contains('?')) '&' else '?'
                        "$baseJoined${sep}api_key=${server.accessToken}"
                    }
                } else if (msId != null) {
                    finalUrl = "${server.effectiveBaseUrl()}/Videos/${item.id}/stream?Static=true&MediaSourceId=$msId&api_key=${server.accessToken}"
                }
            }
        }

        // 模块四：STRM 直链 / 路径前缀替换（如内网路径 → 反代 / 直链前缀）
        if (server.strmRewriteEnabled && server.strmRewriteFrom.isNotBlank()) {
            val rewritten = finalUrl.replace(server.strmRewriteFrom.trim(), server.strmRewriteTo.trim())
            if (rewritten != finalUrl) {
                Log.i("PrismHUD", "[STRM-REWRITE] 已应用路径替换: ${server.strmRewriteFrom.trim()} → ${server.strmRewriteTo.trim()}")
                finalUrl = rewritten
            }
        }
        // 模块四：STRM 自定义 UA 与附加请求头（Referer / Cookie 等）
        val customUa = com.prism.player.core.network.PrismUserAgent.forServer(server.customUserAgent, server.customHttpHeaders)
        val customHeaders = com.prism.player.core.player.StrmHeaderLogic.parseCustomHeaders(server.customHttpHeaders)
        // 模块四：302 重定向开关（关闭 = 起播前先解析跳转后的最终直链再交给播放内核；同时保留稳定入口 entryUri 供签名过期续期）
        val originalEntryUrl = finalUrl
        if (!server.follow302) {
            fun resolve() = resolveFinalRedirectUrl(finalUrl, customUa, customHeaders)
            val direct = if (startup == null) resolve() else startup.manualResolve { resolve() }
            direct?.let { resolvedUrl ->
                Log.i("PrismHUD", "[302-OFF] 已预先解析最终直链")
                finalUrl = resolvedUrl
            }
        }

        val redacted = com.prism.player.core.network.redactSensitiveUrl(finalUrl)
        Log.i("PrismHUD", "Resolved play source [${server.protocol.label}]: $title -> $redacted (iso=$isIso, ms=${resolvedMsId ?: "auto"})")

        val hasAssHint = item.streamDetails.any { st ->
            st.type.equals("Subtitle", true) &&
                (st.codec.orEmpty().contains("ass", true) || st.codec.orEmpty().contains("ssa", true) ||
                    st.displayTitle.contains("ass", true) || st.displayTitle.contains("ssa", true))
        }
        val hdrTag = when {
            item.techSpecs?.hdrLabel?.contains("DV", true) == true ||
                item.techSpecs?.hdrLabel?.contains("Dolby", true) == true -> "Dolby"
            item.techSpecs?.hdrLabel?.contains("HDR10+", true) == true -> "HDR10+"
            item.techSpecs?.hdrLabel?.contains("HDR", true) == true -> "HDR"
            else -> ""
        }
        val specLine = buildList {
            item.year?.let { add("$it") }
            (playbackSpecs?.resolutionLabel ?: item.techSpecs?.resolutionLabel)?.let { add(it) }
            (playbackSpecs?.videoCodecLabel ?: item.techSpecs?.videoCodecLabel)?.let { add(it) }
            (playbackSpecs?.hdrLabel ?: item.techSpecs?.hdrLabel)?.let { add(it) }
            (playbackSpecs?.fpsLabel ?: item.techSpecs?.fpsLabel)?.let { add(it) }
            (playbackMbps ?: item.bitrateMbps)?.takeIf { it > 0.0 }?.let { add(String.format(java.util.Locale.US, "%.1fMbps", it)) }
        }.distinct().joinToString(" · ")

        // CRITICAL: Keep authorization EMPTY so 302 redirects to China Mobile Cloud / OpenList CDNs never get rejected!
        MediaSource(
            uri = finalUrl,
            entryUri = originalEntryUrl,
            // Do not pass pre-redirect 302/307 entry URLs directly to libmpv: FFmpeg's http.c
            // corrupts EOF-to-start seeks with HTTP 404 when multiple_requests=1 is active, and
            // repeats 307 round-trips on every header/Cues seek. Parallel OkHttp pre-resolve
            // via the shared PrismHttp pool resolves the final CDN URL once upfront.
            allowNativeRedirects = false,
            displayName = title,
            userAgent = customUa,
            authorization = "",
            customHeaders = customHeaders,
            isLocalUri = false,
            isIsoHint = isIso,
            containerHint = containerHint,
            pathHint = pathHint,
            serverId = server.id,
            serverName = server.displayName,
            specLine = specLine,
            hdrTag = hdrTag,
            hasAssSubtitleHint = hasAssHint,
            defaultAudioCodecHint = defaultAudioCodecHint,
            mediaItemId = item.id,
            mediaSourceId = resolvedMsId,
            seriesId = item.seriesId,
            seasonNumber = item.seasonNumber,
            episodeNumber = item.episodeNumber,
            imdbId = item.providerIds.imdbId,
            tmdbId = item.providerIds.tmdbId,
            serverBaseUrl = server.effectiveBaseUrl(),
            serverAccessToken = server.accessToken,
            serverUserId = server.userId,
            serverProtocol = server.protocol.name,
            thumbnailUrl = item.backdropUrl.ifBlank { item.primaryUrl }
        )
    }

    /**
     * 正规官方离线下载解析：
     * - Emby / Jellyfin 严格校验服务端 CanDownload 权限，仅使用官方 /Items/{itemId}/Download 接口；
     * - 绝不绕过服务端权限回退到 /Videos/{id}/stream（302 播放流）进行“伪装播放下载”。
     * - 飞牛影视走其自有 /api/v1/media/range 接口。
     */
    suspend fun resolveDownloadSource(
        server: MediaServerConfig,
        item: MediaItem,
        preferredMediaSourceId: String? = null
    ): DownloadResolveResult = withContext(Dispatchers.IO) {
        if (server.protocol == ServerProtocol.FEINIU) {
            return@withContext runCatching {
                DownloadResolveResult.Allowed(feiniuClient.resolvePlaySource(server, item))
            }.getOrElse {
                DownloadResolveResult.Failed("获取飞牛下载地址失败：${it.message ?: "未知错误"}")
            }
        }
        if (item.canDownload == false) {
            return@withContext DownloadResolveResult.Denied("该服务器未开放下载权限")
        }

        val infoUrl = "${server.effectiveBaseUrl()}/Users/${server.userId}/Items/${item.id}?Fields=MediaSources,Path"
        val req = Request.Builder()
            .url(infoUrl)
            .apply { applyAuth(this, server) }
            .get()
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    return@use DownloadResolveResult.Denied("该服务器未开放下载权限")
                }
                if (!resp.isSuccessful) {
                    return@use DownloadResolveResult.Failed("校验下载权限失败 (HTTP ${resp.code})")
                }
                val o = JSONObject(resp.body?.string().orEmpty())
                // 严格遵循 Emby / Jellyfin 官方 CanDownload 字段，未明确允许则拒绝下载
                if (!o.optBoolean("CanDownload", false)) {
                    return@use DownloadResolveResult.Denied("该服务器未开放下载权限")
                }

                val sources = o.optJSONArray("MediaSources")
                var selectedMs: JSONObject? = null
                if (sources != null && sources.length() > 0) {
                    selectedMs = sources.optJSONObject(0)
                    if (!preferredMediaSourceId.isNullOrBlank()) {
                        for (i in 0 until sources.length()) {
                            val cand = sources.optJSONObject(i) ?: continue
                            if (cand.optString("Id") == preferredMediaSourceId) {
                                selectedMs = cand
                                break
                            }
                        }
                    }
                }
                val resolvedMsId = selectedMs?.optString("Id")?.takeIf { it.isNotBlank() } ?: preferredMediaSourceId
                val containerHint = selectedMs?.optString("Container").orEmpty().ifBlank { item.techSpecs?.container.orEmpty() }
                val pathHint = selectedMs?.optString("Path").orEmpty().ifBlank { item.filePath.orEmpty() }
                val playbackSpecs = selectedMs?.let { parseTechSpecsForMediaSource(it) }
                val playbackMbps = selectedMs?.optLong("Bitrate")?.takeIf { it > 0 }?.let { it / 1_000_000.0 }

                val msQuery = if (!resolvedMsId.isNullOrBlank()) "MediaSourceId=$resolvedMsId&" else ""
                val downloadUrl = "${server.effectiveBaseUrl()}/Items/${item.id}/Download?${msQuery}api_key=${server.accessToken}"

                val title = if (!item.seriesName.isNullOrBlank() && item.episodeNumber != null) {
                    "${item.seriesName} · E${item.episodeNumber} ${item.name}"
                } else {
                    item.name
                }
                val hdrTag = when {
                    item.techSpecs?.hdrLabel?.contains("DV", true) == true ||
                        item.techSpecs?.hdrLabel?.contains("Dolby", true) == true -> "Dolby"
                    item.techSpecs?.hdrLabel?.contains("HDR10+", true) == true -> "HDR10+"
                    item.techSpecs?.hdrLabel?.contains("HDR", true) == true -> "HDR"
                    else -> ""
                }
                val specLine = buildList {
                    item.year?.let { add("$it") }
                    (playbackSpecs?.resolutionLabel ?: item.techSpecs?.resolutionLabel)?.let { add(it) }
                    (playbackSpecs?.videoCodecLabel ?: item.techSpecs?.videoCodecLabel)?.let { add(it) }
                    (playbackSpecs?.hdrLabel ?: item.techSpecs?.hdrLabel)?.let { add(it) }
                    (playbackSpecs?.fpsLabel ?: item.techSpecs?.fpsLabel)?.let { add(it) }
                    (playbackMbps ?: item.bitrateMbps)?.takeIf { it > 0.0 }?.let { add(String.format(java.util.Locale.US, "%.1fMbps", it)) }
                }.distinct().joinToString(" · ")

                val customUa = com.prism.player.core.network.PrismUserAgent.forServer(server.customUserAgent, server.customHttpHeaders)
                val customHeaders = com.prism.player.core.player.StrmHeaderLogic.parseCustomHeaders(server.customHttpHeaders).toMutableMap()
                if (server.accessToken.isNotBlank()) {
                    customHeaders.putIfAbsent("X-Emby-Token", server.accessToken)
                }

                Log.i("PrismHUD", "Resolved official download [${server.protocol.label}]: $title (ms=${resolvedMsId ?: "auto"})")
                DownloadResolveResult.Allowed(
                    MediaSource(
                        uri = downloadUrl,
                        entryUri = downloadUrl,
                        displayName = title,
                        userAgent = customUa,
                        authorization = "",
                        customHeaders = customHeaders,
                        isLocalUri = false,
                        containerHint = containerHint,
                        pathHint = pathHint,
                        serverId = server.id,
                        serverName = server.displayName,
                        specLine = specLine,
                        hdrTag = hdrTag,
                        mediaItemId = item.id,
                        mediaSourceId = resolvedMsId,
                        seriesId = item.seriesId,
                        seasonNumber = item.seasonNumber,
                        episodeNumber = item.episodeNumber,
                        imdbId = item.providerIds.imdbId,
                        tmdbId = item.providerIds.tmdbId,
                        serverBaseUrl = server.effectiveBaseUrl(),
                        serverAccessToken = server.accessToken,
                        serverUserId = server.userId,
                        serverProtocol = server.protocol.name,
                        thumbnailUrl = item.backdropUrl.ifBlank { item.primaryUrl }
                    )
                )
            }
        }.getOrElse { t ->
            DownloadResolveResult.Failed("获取官方下载地址失败：${t.message ?: "网络异常"}")
        }
    }

    private fun extractDefaultAudioCodecHint(item: MediaItem): String {
        val firstAudioStream = item.streamDetails.firstOrNull { it.type.equals("Audio", ignoreCase = true) }
        val fromStream = listOfNotNull(firstAudioStream?.codec, firstAudioStream?.displayTitle)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        return fromStream.ifBlank { item.techSpecs?.audioLabel.orEmpty() }
    }

    private val noRedirectClient: OkHttpClient by lazy {
        com.prism.player.core.network.PrismHttp.builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    /** 手动跟随 3xx Location，返回最终直链；没有发生跳转时返回 null。 */
    private fun resolveFinalRedirectUrl(
        startUrl: String,
        userAgent: String = "",
        extraHeaders: Map<String, String> = emptyMap()
    ): String? {
        var current = startUrl
        var changed = false
        for (hop in 0 until 5) {
            if (!current.startsWith("http://", true) && !current.startsWith("https://", true)) break
            val req = Request.Builder()
                .url(current)
                .header("User-Agent", userAgent.ifBlank { com.prism.player.core.player.PRISM_DEFAULT_USER_AGENT })
                .header("Range", "bytes=0-0")
                .apply {
                    extraHeaders.forEach { (k, v) -> header(k, v) }
                }
                .get()
                .build()
            val next = runCatching {
                noRedirectClient.newCall(req).execute().use { resp ->
                    val code = resp.code
                    val loc = resp.header("Location")
                    if (code in 300..399 && !loc.isNullOrBlank()) {
                        resp.request.url.resolve(loc)?.toString() ?: loc
                    } else null
                }
            }.getOrNull() ?: break
            if (next == current) break
            current = next
            changed = true
        }
        return if (changed) current else null
    }

    fun buildDirectPlaySource(server: MediaServerConfig, item: MediaItem): MediaSource {
        val streamUrl = "${server.effectiveBaseUrl()}/Videos/${item.id}/stream?Static=true&api_key=${server.accessToken}"
        val title = if (!item.seriesName.isNullOrBlank() && item.episodeNumber != null) {
            "${item.seriesName} · E${item.episodeNumber} ${item.name}"
        } else {
            item.name
        }
        val hasAssHint = item.streamDetails.any { st ->
            st.type.equals("Subtitle", true) &&
                (st.codec.orEmpty().contains("ass", true) || st.codec.orEmpty().contains("ssa", true) ||
                    st.displayTitle.contains("ass", true) || st.displayTitle.contains("ssa", true))
        }
        val hdrTag = when {
            item.techSpecs?.hdrLabel?.contains("DV", true) == true ||
                item.techSpecs?.hdrLabel?.contains("Dolby", true) == true -> "Dolby"
            item.techSpecs?.hdrLabel?.contains("HDR10+", true) == true -> "HDR10+"
            item.techSpecs?.hdrLabel?.contains("HDR", true) == true -> "HDR"
            else -> ""
        }
        val specLine = buildList {
            item.year?.let { add("$it") }
            item.techSpecs?.resolutionLabel?.let { add(it) }
            item.techSpecs?.videoCodecLabel?.let { add(it) }
            item.techSpecs?.hdrLabel?.let { add(it) }
            item.techSpecs?.fpsLabel?.let { add(it) }
            item.bitrateMbps?.takeIf { it > 0.0 }?.let { add(String.format(java.util.Locale.US, "%.1fMbps", it)) }
        }.distinct().joinToString(" · ")
        val customUa = com.prism.player.core.network.PrismUserAgent.forServer(server.customUserAgent, server.customHttpHeaders)
        val customHeaders = com.prism.player.core.player.StrmHeaderLogic.parseCustomHeaders(server.customHttpHeaders)
        return MediaSource(
            uri = streamUrl,
            entryUri = streamUrl,
            // Do not pass pre-redirect 302/307 entry URLs directly to libmpv: FFmpeg's http.c
            // corrupts EOF-to-start seeks with HTTP 404 when multiple_requests=1 is active, and
            // repeats 307 round-trips on every header/Cues seek. Parallel OkHttp pre-resolve
            // via the shared PrismHttp pool resolves the final CDN URL once upfront.
            allowNativeRedirects = false,
            displayName = title,
            userAgent = customUa,
            authorization = "",
            customHeaders = customHeaders,
            isLocalUri = false,
            isIsoHint = item.techSpecs?.isIso == true,
            containerHint = item.techSpecs?.container.orEmpty(),
            pathHint = item.filePath.orEmpty(),
            serverId = server.id,
            serverName = server.displayName,
            specLine = specLine,
            hdrTag = hdrTag,
            hasAssSubtitleHint = hasAssHint,
            defaultAudioCodecHint = extractDefaultAudioCodecHint(item),
            mediaItemId = item.id,
            seriesId = item.seriesId,
            seasonNumber = item.seasonNumber,
            episodeNumber = item.episodeNumber,
            imdbId = item.providerIds.imdbId,
            tmdbId = item.providerIds.tmdbId,
            serverBaseUrl = server.effectiveBaseUrl(),
            serverAccessToken = server.accessToken,
            serverUserId = server.userId,
            serverProtocol = server.protocol.name,
            thumbnailUrl = item.backdropUrl.ifBlank { item.primaryUrl }
        )
    }

    suspend fun reportPlaybackStart(
        server: MediaServerConfig,
        itemId: String,
        positionMs: Long,
        mediaSourceId: String? = null,
        playSessionId: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val body = JSONObject().apply {
                put("ItemId", itemId)
                put("PositionTicks", positionMs.coerceAtLeast(0L) * 10_000L)
                put("IsPaused", false)
                put("CanSeek", true)
                put("PlayMethod", "DirectPlay")
                mediaSourceId?.takeIf { it.isNotBlank() }?.let { put("MediaSourceId", it) }
                playSessionId?.takeIf { it.isNotBlank() }?.let { put("PlaySessionId", it) }
            }.toString().toRequestBody(jsonType)
            val req = Request.Builder()
                .url("${server.effectiveBaseUrl()}/Sessions/Playing")
                .apply { applyAuth(this, server) }
                .post(body)
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun reportProgress(
        server: MediaServerConfig,
        itemId: String,
        positionMs: Long,
        isPaused: Boolean,
        mediaSourceId: String? = null,
        playSessionId: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (server.protocol == ServerProtocol.FEINIU) {
            runCatching { feiniuClient.reportProgress(server, itemId, mediaSourceId, positionMs, 0L) }
            return@withContext true
        }
        runCatching {
            val body = JSONObject().apply {
                put("ItemId", itemId)
                put("PositionTicks", positionMs.coerceAtLeast(0L) * 10_000L)
                put("IsPaused", isPaused)
                put("CanSeek", true)
                put("PlayMethod", "DirectPlay")
                mediaSourceId?.takeIf { it.isNotBlank() }?.let { put("MediaSourceId", it) }
                playSessionId?.takeIf { it.isNotBlank() }?.let { put("PlaySessionId", it) }
            }.toString().toRequestBody(jsonType)
            val req = Request.Builder()
                .url("${server.effectiveBaseUrl()}/Sessions/Playing/Progress")
                .apply { applyAuth(this, server) }
                .post(body)
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun reportPlaybackStopped(
        server: MediaServerConfig,
        itemId: String,
        positionMs: Long,
        mediaSourceId: String? = null,
        playSessionId: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (server.protocol == ServerProtocol.FEINIU) {
            runCatching { feiniuClient.reportProgress(server, itemId, mediaSourceId, positionMs, 0L) }
            return@withContext true
        }
        runCatching {
            val body = JSONObject().apply {
                put("ItemId", itemId)
                put("PositionTicks", positionMs.coerceAtLeast(0L) * 10_000L)
                mediaSourceId?.takeIf { it.isNotBlank() }?.let { put("MediaSourceId", it) }
                playSessionId?.takeIf { it.isNotBlank() }?.let { put("PlaySessionId", it) }
            }.toString().toRequestBody(jsonType)
            val req = Request.Builder()
                .url("${server.effectiveBaseUrl()}/Sessions/Playing/Stopped")
                .apply { applyAuth(this, server) }
                .post(body)
                .build()
            client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun setPlayedStatus(server: MediaServerConfig, itemId: String, played: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            if (server.protocol == ServerProtocol.FEINIU) {
                return@withContext feiniuClient.setPlayedStatus(server, itemId, played)
            }
            runCatching {
                val url = "${server.effectiveBaseUrl()}/Users/${server.userId}/PlayedItems/$itemId"
                val req = Request.Builder()
                    .url(url)
                    .apply { applyAuth(this, server) }
                    .apply {
                        if (played) post("".toRequestBody(jsonType)) else delete()
                    }
                    .build()
                client.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
        }

    suspend fun setFavoriteStatus(server: MediaServerConfig, itemId: String, favorite: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "${server.effectiveBaseUrl()}/Users/${server.userId}/FavoriteItems/$itemId"
                val req = Request.Builder()
                    .url(url)
                    .apply { applyAuth(this, server) }
                    .apply {
                        if (favorite) post("".toRequestBody(jsonType)) else delete()
                    }
                    .build()
                client.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
        }

    private fun fetchItemList(server: MediaServerConfig, url: String, strict: Boolean = false): List<MediaItem> {
        return try {
            val req = Request.Builder().url(url).apply { applyAuth(this, server) }.get().build()
            client.newCall(req).execute().use { resp ->
                check(resp.isSuccessful) { "HTTP ${resp.code}" }
                parseItemsArray(server, JSONObject(resp.body?.string().orEmpty()).getJSONArray("Items"))
            }
        } catch (e: Exception) {
            if (strict || e is kotlinx.coroutines.CancellationException) throw e
            emptyList()
        }
    }

    private fun parseItemsArray(server: MediaServerConfig, arr: JSONArray): List<MediaItem> {
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                parseMediaItem(server, o, includeDetails = false)?.let { add(it) }
            }
        }
    }

    private fun parseMediaItem(server: MediaServerConfig, o: JSONObject, includeDetails: Boolean): MediaItem? {
        val id = o.optString("Id")
        if (id.isBlank()) return null
        val type = o.optString("Type", "Movie")
        val seriesId = o.optString("SeriesId").takeIf { it.isNotBlank() }
        val backdropId = if (type == "Episode" && seriesId != null) seriesId else id
        val userData = o.optJSONObject("UserData")
        val genresArr = o.optJSONArray("Genres")
        val genres = buildList {
            if (genresArr != null) {
                for (g in 0 until genresArr.length()) {
                    add(genresArr.optString(g))
                }
            }
        }

        val imageTags = o.optJSONObject("ImageTags")
        val primaryTag = imageTags?.optString("Primary")?.takeIf { it.isNotBlank() }
        val backdropTags = o.optJSONArray("BackdropImageTags")
        val ownBackdropTag = backdropTags?.optString(0)?.takeIf { it.isNotBlank() }
        val parentBackdropTag = o.optJSONArray("ParentBackdropImageTags")?.optString(0)?.takeIf { it.isNotBlank() }
            ?: o.optString("ParentBackdropImageTag").takeIf { it.isNotBlank() }
        val backdropTag = if (type.equals("Episode", true) && seriesId != null) {
            parentBackdropTag ?: ownBackdropTag
        } else {
            ownBackdropTag ?: parentBackdropTag
        }
        val ownLogoTag = imageTags?.optString("Logo")?.takeIf { it.isNotBlank() }
        val parentLogoTag = o.optString("ParentLogoImageTag").takeIf { it.isNotBlank() }
        val logoTag = ownLogoTag ?: parentLogoTag
        val logoUrl = when {
            ownLogoTag != null -> imageUrl(server, id, "Logo", 720, quality = 88, tag = ownLogoTag, format = "webp")
            parentLogoTag != null && seriesId != null -> imageUrl(server, seriesId, "Logo", 720, quality = 88, tag = parentLogoTag, format = "webp")
            else -> null
        }

        val premiereDate = o.optString("PremiereDate")
            .takeIf { it.isNotBlank() }
            ?.substringBefore('T')

        val officialRating = o.optString("OfficialRating").takeIf { it.isNotBlank() }
        val criticRating = o.optInt("CriticRating", -1).takeIf { it >= 0 }
        val seasonCount = if (type.equals("Series", true)) o.optInt("ChildCount", 0).takeIf { it > 0 } else null
        val episodeCount = if (type.equals("Series", true)) o.optInt("RecursiveItemCount", 0).takeIf { it > 0 } else null

        val pidObj = o.optJSONObject("ProviderIds")
        val providerIds = MediaProviderIds(
            imdbId = pidObj?.optString("Imdb")?.takeIf { it.isNotBlank() },
            tmdbId = pidObj?.optString("Tmdb")?.takeIf { it.isNotBlank() },
            doubanId = sequenceOf("Douban", "DouBan", "douban", "DoubanId", "DouBanId")
                .mapNotNull { key -> pidObj?.optString(key)?.trim()?.takeIf { it.isNotEmpty() && it.all(Char::isDigit) } }
                .firstOrNull() ?: o.optJSONArray("ExternalUrls")?.let { links ->
                    (0 until links.length()).firstNotNullOfOrNull { index ->
                        val url = links.optJSONObject(index)?.optString("Url").orEmpty()
                        if (url.startsWith("https://movie.douban.com/subject/") || url.startsWith("https://www.douban.com/subject/")) {
                            url.substringAfter("/subject/").takeWhile(Char::isDigit).ifBlank { null }
                        } else null
                    }
                }
        )

        val externalLinks = buildList {
            val urlsArr = o.optJSONArray("ExternalUrls")
            if (urlsArr != null) {
                for (u in 0 until urlsArr.length()) {
                    val uo = urlsArr.optJSONObject(u) ?: continue
                    val uName = uo.optString("Name")
                    val uLink = uo.optString("Url")
                    if (uName.isNotBlank() && uLink.startsWith("http")) {
                        add(MediaExternalLink(uName, uLink))
                    }
                }
            }
        }

        val techSpecs = if (includeDetails || o.has("MediaSources")) parseTechSpecs(o) else null
        val people = if (includeDetails) parsePeople(server, o.optJSONArray("People")) else emptyList()
        val (filePath, bitrateMbps, streamDetails) = if (includeDetails) parseFileDetails(o) else Triple(null, null, emptyList())
        val studios = if (includeDetails) {
            val sArr = o.optJSONArray("Studios")
            buildList {
                if (sArr != null) {
                    for (i in 0 until sArr.length().coerceAtMost(4)) {
                        val sName = sArr.optJSONObject(i)?.optString("Name")?.trim().orEmpty()
                        if (sName.isNotBlank()) add(sName)
                    }
                }
            }
        } else emptyList()

        val baseItem = MediaItem(
            id = id,
            name = o.optString("Name", "未知影片"),
            type = type,
            overview = o.optString("Overview", ""),
            year = o.optInt("ProductionYear", 0).takeIf { it > 0 },
            rating = o.optDouble("CommunityRating", Double.NaN).takeIf { !it.isNaN() && it > 0.0 },
            runTimeTicks = o.optLong("RunTimeTicks", 0L),
            playbackPositionTicks = userData?.optLong("PlaybackPositionTicks", 0L) ?: 0L,
            seriesId = seriesId,
            seriesName = o.optString("SeriesName").takeIf { it.isNotBlank() },
            seasonNumber = o.optInt("ParentIndexNumber", -1).takeIf { it >= 0 },
            episodeNumber = o.optInt("IndexNumber", -1).takeIf { it >= 0 },
            backdropUrl = backdropUrl(server, backdropId, maxWidth = 960, quality = 90, tag = backdropTag),
            heroBackdropUrl = backdropUrl(server, backdropId, maxWidth = 1600, quality = 92, tag = backdropTag),
            primaryUrl = imageUrl(server, id, "Primary", if (type.equals("Episode", true)) 800 else 600, quality = 90, tag = primaryTag),
            heroPrimaryUrl = imageUrl(server, id, "Primary", 1200, quality = 92, tag = primaryTag),
            logoUrl = logoUrl,
            primaryTag = primaryTag,
            backdropTag = backdropTag,
            logoTag = logoTag,
            officialRating = officialRating,
            criticRating = criticRating,
            premiereDate = premiereDate,
            episodeCount = episodeCount,
            posterUpdateCount = if (type.equals("Series", true)) userData?.optInt("UnplayedItemCount", 0) ?: 0
                else o.optJSONArray("MediaSources")?.length() ?: o.optInt("MediaSourceCount", 0),
            seasonCount = seasonCount,
            techSpecs = techSpecs,
            people = people,
            providerIds = providerIds,
            externalLinks = externalLinks,
            filePath = filePath,
            bitrateMbps = bitrateMbps,
            streamDetails = streamDetails,
            serverId = server.id,
            genres = genres,
            studios = studios,
            isMissingEpisode = o.optBoolean("IsMissing") || o.optString("LocationType").equals("Virtual", true),
            episodeBackdrop = if (type.equals("Episode", true) && ownBackdropTag != null) {
                backdropUrl(server, id, tag = ownBackdropTag)
            } else "",
            seasonPoster = o.optString("SeasonId").takeIf { it.isNotBlank() && it != "null" }
                ?.let { imageUrl(server, it, "Primary", 600) }.orEmpty(),
            seriesPoster = seriesId?.let { imageUrl(server, it, "Primary", 600, quality = 90, tag = o.optString("SeriesPrimaryImageTag").takeIf { it.isNotBlank() }) }.orEmpty(),
            isPlayed = userData?.optBoolean("Played", false) == true,
            isFavorite = userData?.optBoolean("IsFavorite", false) == true,
            lastPlayedAtMs = ContinueWatchingLogic.parseIso8601ToEpochMs(userData?.optString("LastPlayedDate")),
            seriesStatus = o.optString("Status").takeIf { it.isNotBlank() },
            dateCreated = o.optString("DateCreated").takeIf { it.isNotBlank() },
            canDownload = if (o.has("CanDownload") && !o.isNull("CanDownload")) o.optBoolean("CanDownload") else null
        )

        return if (includeDetails || o.has("MediaSources")) {
            baseItem.copy(mediaVersions = parseAllMediaVersions(server, baseItem, o))
        } else baseItem
    }

    private fun parseAllMediaVersions(server: MediaServerConfig, itemBase: MediaItem, o: JSONObject): List<MediaVersionOption> {
        val sources = o.optJSONArray("MediaSources") ?: return emptyList()
        if (sources.length() == 0) return emptyList()
        val isSingleSource = sources.length() == 1
        return buildList {
            for (idx in 0 until sources.length()) {
                val ms = sources.optJSONObject(idx) ?: continue
                val msId = ms.optString("Id").takeIf { it.isNotBlank() }
                val msName = ms.optString("Name").ifBlank { itemBase.name }
                val sizeBytes = ms.optLong("Size", 0L).coerceAtLeast(0L)
                val bitrateMbps = ms.optLong("Bitrate", 0L).takeIf { it > 0L }?.let { it / 1_000_000.0 }
                val path = ms.optString("Path").takeIf { it.isNotBlank() } ?: if (isSingleSource) itemBase.filePath else null
                val specs = parseTechSpecsForMediaSource(ms, outerItem = if (isSingleSource) o else null)
                val details = parseStreamDetailsArray(ms.optJSONArray("MediaStreams"))
                add(
                    MediaVersionOption(
                        id = "${server.id}|${itemBase.id}|${msId ?: idx}",
                        server = server,
                        item = itemBase,
                        mediaSourceId = msId,
                        versionName = msName,
                        techSpecs = specs,
                        bitrateMbps = bitrateMbps,
                        sizeBytes = sizeBytes,
                        filePath = path,
                        streamDetails = details
                    )
                )
            }
        }
    }

    private fun parseStreamDetailsArray(streams: JSONArray?): List<MediaStreamDetail> {
        if (streams == null) return emptyList()
        return buildList {
            for (i in 0 until streams.length()) {
                val s = streams.optJSONObject(i) ?: continue
                val type = s.optString("Type")
                if (type !in listOf("Video", "Audio", "Subtitle")) continue
                val display = s.optString("DisplayTitle").ifBlank {
                    listOfNotNull(
                        s.optString("Codec").takeIf { it.isNotBlank() }?.uppercase(Locale.US),
                        s.optString("Language").takeIf { it.isNotBlank() }
                    ).joinToString(" · ").ifBlank { type }
                }
                val fpsRaw = s.optDouble("RealFrameRate", s.optDouble("AverageFrameRate", Double.NaN))
                val rangeLabel = if (type == "Video") {
                    MediaSpecsParser.parseVideoHdrLabel(
                        videoRangeType = s.optString("VideoRangeType", ""),
                        videoRange = s.optString("VideoRange", ""),
                        videoDoViTitle = s.optString("VideoDoViTitle", ""),
                        displayTitle = display,
                        title = s.optString("Title", ""),
                        codecTag = s.optString("CodecTag", ""),
                        colorTransfer = s.optString("ColorTransfer", ""),
                        dvProfileRaw = s.optInt("DvProfile", -1),
                        width = s.optInt("Width", 0),
                        height = s.optInt("Height", 0)
                    )
                } else null
                val rawBitDepth = s.optInt("BitDepth").takeIf { it in 8..16 }
                val bitDepthVal = if (type == "Video") {
                    MediaSpecsParser.parseVideoBitDepth(
                        rawBitDepth = rawBitDepth,
                        profile = s.optString("Profile", ""),
                        pixelFormat = s.optString("PixelFormat", ""),
                        displayTitle = display,
                        hdrLabel = rangeLabel
                    )
                } else rawBitDepth
                val chLayout = s.optString("ChannelLayout").takeIf { it.isNotBlank() }
                    ?: s.optInt("Channels", 0).takeIf { it > 0 }?.let { ch ->
                        when (ch) {
                            8 -> "7.1"
                            6 -> "5.1"
                            2 -> "stereo"
                            1 -> "mono"
                            else -> "${ch}ch"
                        }
                    }
                add(
                    MediaStreamDetail(
                        type = type,
                        displayTitle = display,
                        codec = s.optString("Codec").takeIf { it.isNotBlank() }?.uppercase(Locale.US),
                        language = s.optString("Language").takeIf { it.isNotBlank() },
                        channels = chLayout,
                        profile = s.optString("Profile").takeIf { it.isNotBlank() },
                        width = s.optInt("Width", 0).takeIf { it > 0 },
                        height = s.optInt("Height", 0).takeIf { it > 0 },
                        frameRate = fpsRaw.takeIf { !it.isNaN() && it > 0.0 },
                        bitDepth = bitDepthVal,
                        videoRange = rangeLabel,
                        colorSpace = s.optString("ColorSpace").takeIf { it.isNotBlank() },
                        pixelFormat = s.optString("PixelFormat").takeIf { it.isNotBlank() },
                        bitrateBps = s.optLong("BitRate", 0L).takeIf { it > 0L },
                        sampleRate = s.optInt("SampleRate", 0).takeIf { it > 0 },
                        isDefault = s.optBoolean("IsDefault", false),
                        isExternal = s.optBoolean("IsExternal", false),
                        title = s.optString("Title").takeIf { it.isNotBlank() },
                        isInterlaced = if (s.has("IsInterlaced")) s.optBoolean("IsInterlaced", false) else null,
                        colorPrimaries = s.optString("ColorPrimaries").takeIf { it.isNotBlank() },
                        level = s.optString("Level").takeIf { it.isNotBlank() && it != "0" && it != "-99" },
                        aspectRatio = s.optString("AspectRatio").takeIf { it.isNotBlank() },
                        channelCount = s.optInt("Channels", 0).takeIf { it > 0 },
                        isForced = s.optBoolean("IsForced", false),
                        displayLanguage = s.optString("DisplayLanguage").takeIf { it.isNotBlank() }
                    )
                )
            }
        }
    }

    private fun parseTechSpecsForMediaSource(ms: JSONObject, outerItem: JSONObject? = null): MediaTechSpecs {
        val container = ms.optString("Container").takeIf { it.isNotBlank() }
        val path = ms.optString("Path").orEmpty()
        val msName = ms.optString("Name").orEmpty()
        val videoType = ms.optString("VideoType").ifBlank { outerItem?.optString("VideoType").orEmpty() }
        val isoType = ms.optString("IsoType").ifBlank { outerItem?.optString("IsoType").orEmpty() }
        val outerPath = outerItem?.optString("Path").orEmpty()
        val sizeBytes = ms.optLong("Size", 0L)
        val fileSizeLabel = if (sizeBytes > 0L) {
            val gb = sizeBytes / (1024.0 * 1024.0 * 1024.0)
            if (gb >= 1.0) String.format(Locale.US, "%.2fG", gb)
            else String.format(Locale.US, "%.0fMB", sizeBytes / (1024.0 * 1024.0))
        } else null
        val isIso = com.prism.player.core.disc.IsoMagicProbe.detectIsIsoMetadata(
            container = container,
            path = path,
            name = msName,
            videoType = videoType,
            isoType = isoType,
            fallbackPath = outerPath
        )

        val streams = ms.optJSONArray("MediaStreams")
        var resolutionLabel: String? = null
        var hdrLabel: String? = null
        var fpsLabel: String? = null
        var bitDepth: Int? = null
        var videoCodecLabel: String? = null
        var audioLabel: String? = null

        val fallbackPathOrName = path.ifBlank { ms.optString("Name", "") }
        if (streams != null) {
            for (i in 0 until streams.length()) {
                val s = streams.optJSONObject(i) ?: continue
                when (s.optString("Type")) {
                    "Video" -> if (resolutionLabel == null) {
                        val w = s.optInt("Width", 0)
                        val h = s.optInt("Height", 0)
                        resolutionLabel = when {
                            w >= 7200 || h >= 4000 -> "8K"
                            w >= 3200 || h >= 1800 -> "4K"
                            w >= 2500 || h >= 1400 -> "1440P"
                            w >= 1800 || h >= 900 -> "1080P"
                            w >= 1100 || h >= 600 -> "720P"
                            h > 0 -> "${h}P"
                            else -> null
                        }
                        hdrLabel = MediaSpecsParser.parseVideoHdrLabel(
                            videoRangeType = s.optString("VideoRangeType", ""),
                            videoRange = s.optString("VideoRange", ""),
                            videoDoViTitle = s.optString("VideoDoViTitle", ""),
                            displayTitle = s.optString("DisplayTitle", ""),
                            title = s.optString("Title", ""),
                            codecTag = s.optString("CodecTag", ""),
                            colorTransfer = s.optString("ColorTransfer", ""),
                            dvProfileRaw = s.optInt("DvProfile", -1),
                            pathOrName = fallbackPathOrName,
                            width = w,
                            height = h
                        )
                        val fps = s.optDouble("RealFrameRate", s.optDouble("AverageFrameRate", Double.NaN))
                        if (!fps.isNaN() && fps > 0.0) {
                            fpsLabel = "${Math.round(fps)}FPS"
                        }
                        val rawBitDepth = s.optInt("BitDepth").takeIf { it in 8..16 }
                        bitDepth = MediaSpecsParser.parseVideoBitDepth(
                            rawBitDepth = rawBitDepth,
                            profile = s.optString("Profile", ""),
                            pixelFormat = s.optString("PixelFormat", ""),
                            displayTitle = s.optString("DisplayTitle", ""),
                            pathOrName = fallbackPathOrName,
                            hdrLabel = hdrLabel
                        )
                        videoCodecLabel = s.optString("Codec").takeIf { it.isNotBlank() }?.uppercase(Locale.US)
                    }
                    "Audio" -> {
                        val candidate = MediaSpecsParser.parseAudioCandidate(
                            codec = s.optString("Codec"),
                            profile = s.optString("Profile", ""),
                            displayTitle = s.optString("DisplayTitle", ""),
                            channelLayout = s.optString("ChannelLayout"),
                            channels = s.optInt("Channels", 0)
                        )
                        if (candidate != null && MediaSpecsParser.audioRank(candidate) > MediaSpecsParser.audioRank(audioLabel)) {
                            audioLabel = candidate
                        }
                    }
                }
            }
        }
        return MediaTechSpecs(
            resolutionLabel = resolutionLabel,
            hdrLabel = hdrLabel,
            fpsLabel = fpsLabel,
            fileSizeLabel = fileSizeLabel,
            bitDepth = bitDepth,
            videoCodecLabel = videoCodecLabel,
            audioLabel = audioLabel,
            container = container,
            mediaSourceId = ms.optString("Id").takeIf { it.isNotBlank() },
            directStreamUrl = ms.optString("DirectStreamUrl").takeIf { it.isNotBlank() },
            isIso = isIso
        )
    }

    private fun parseFileDetails(o: JSONObject): Triple<String?, Double?, List<MediaStreamDetail>> {
        val sources = o.optJSONArray("MediaSources")
        val ms = if (sources != null && sources.length() > 0) sources.optJSONObject(0) else null
        val path = ms?.optString("Path")?.takeIf { it.isNotBlank() } ?: o.optString("Path").takeIf { it.isNotBlank() }
        val bitrate = ms?.optLong("Bitrate", 0L)?.takeIf { it > 0L }?.let { it / 1_000_000.0 }
        val streams = ms?.optJSONArray("MediaStreams") ?: o.optJSONArray("MediaStreams")
        val details = parseStreamDetailsArray(streams)
        return Triple(path, bitrate, details)
    }

    private fun parseTechSpecs(o: JSONObject): MediaTechSpecs? {
        val sources = o.optJSONArray("MediaSources")
        val ms = if (sources != null && sources.length() > 0) sources.optJSONObject(0) else null
        val container = ms?.optString("Container")?.takeIf { it.isNotBlank() }
        val path = ms?.optString("Path").orEmpty()
        val sizeBytes = ms?.optLong("Size", 0L) ?: 0L
        val fileSizeLabel = if (sizeBytes > 0L) {
            val gb = sizeBytes / (1024.0 * 1024.0 * 1024.0)
            if (gb >= 1.0) String.format(Locale.US, "%.2fG", gb)
            else String.format(Locale.US, "%.0fMB", sizeBytes / (1024.0 * 1024.0))
        } else null
        val singleSource = sources == null || sources.length() <= 1
        val isIso = com.prism.player.core.disc.IsoMagicProbe.detectIsIsoMetadata(
            container = container,
            path = path,
            name = ms?.optString("Name"),
            videoType = ms?.optString("VideoType").orEmpty().ifBlank { if (singleSource) o.optString("VideoType") else "" },
            isoType = ms?.optString("IsoType").orEmpty().ifBlank { if (singleSource) o.optString("IsoType") else "" },
            fallbackPath = if (singleSource) o.optString("Path") else ""
        )

        val streams = ms?.optJSONArray("MediaStreams") ?: o.optJSONArray("MediaStreams")
        var resolutionLabel: String? = null
        var hdrLabel: String? = null
        var fpsLabel: String? = null
        var bitDepth: Int? = null
        var videoCodecLabel: String? = null
        var audioLabel: String? = null

        val fallbackPathOrName = path.ifBlank { ms?.optString("Name").orEmpty() }
            .ifBlank { o.optString("Path").ifBlank { o.optString("Name") } }
        if (streams != null) {
            for (i in 0 until streams.length()) {
                val s = streams.optJSONObject(i) ?: continue
                when (s.optString("Type")) {
                    "Video" -> if (resolutionLabel == null) {
                        val w = s.optInt("Width", 0)
                        val h = s.optInt("Height", 0)
                        resolutionLabel = when {
                            w >= 7200 || h >= 4000 -> "8K"
                            w >= 3200 || h >= 1800 -> "4K"
                            w >= 2500 || h >= 1400 -> "1440P"
                            w >= 1800 || h >= 900 -> "1080P"
                            w >= 1100 || h >= 600 -> "720P"
                            h > 0 -> "${h}P"
                            else -> null
                        }
                        hdrLabel = MediaSpecsParser.parseVideoHdrLabel(
                            videoRangeType = s.optString("VideoRangeType", ""),
                            videoRange = s.optString("VideoRange", ""),
                            videoDoViTitle = s.optString("VideoDoViTitle", ""),
                            displayTitle = s.optString("DisplayTitle", ""),
                            title = s.optString("Title", ""),
                            codecTag = s.optString("CodecTag", ""),
                            colorTransfer = s.optString("ColorTransfer", ""),
                            dvProfileRaw = s.optInt("DvProfile", -1),
                            pathOrName = fallbackPathOrName,
                            width = w,
                            height = h
                        )
                        val fps = s.optDouble("RealFrameRate", s.optDouble("AverageFrameRate", Double.NaN))
                        if (!fps.isNaN() && fps > 0.0) {
                            fpsLabel = "${Math.round(fps)}FPS"
                        }
                        val rawBitDepth = s.optInt("BitDepth").takeIf { it in 8..16 }
                        bitDepth = MediaSpecsParser.parseVideoBitDepth(
                            rawBitDepth = rawBitDepth,
                            profile = s.optString("Profile", ""),
                            pixelFormat = s.optString("PixelFormat", ""),
                            displayTitle = s.optString("DisplayTitle", ""),
                            pathOrName = fallbackPathOrName,
                            hdrLabel = hdrLabel
                        )
                        videoCodecLabel = s.optString("Codec").takeIf { it.isNotBlank() }?.uppercase(Locale.US)
                    }
                    "Audio" -> {
                        val candidate = MediaSpecsParser.parseAudioCandidate(
                            codec = s.optString("Codec"),
                            profile = s.optString("Profile", ""),
                            displayTitle = s.optString("DisplayTitle", ""),
                            channelLayout = s.optString("ChannelLayout"),
                            channels = s.optInt("Channels", 0)
                        )
                        if (candidate != null && MediaSpecsParser.audioRank(candidate) > MediaSpecsParser.audioRank(audioLabel)) {
                            audioLabel = candidate
                        }
                    }
                }
            }
        }

        if (resolutionLabel == null && hdrLabel == null && fpsLabel == null && fileSizeLabel == null && container == null) {
            return null
        }

        return MediaTechSpecs(
            resolutionLabel = resolutionLabel,
            hdrLabel = hdrLabel,
            fpsLabel = fpsLabel,
            fileSizeLabel = fileSizeLabel,
            bitDepth = bitDepth,
            videoCodecLabel = videoCodecLabel,
            audioLabel = audioLabel,
            container = container,
            mediaSourceId = ms?.optString("Id")?.takeIf { it.isNotBlank() },
            directStreamUrl = ms?.optString("DirectStreamUrl")?.takeIf { it.isNotBlank() },
            isIso = isIso
        )
    }

    private fun parsePeople(server: MediaServerConfig, arr: JSONArray?): List<MediaPerson> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length().coerceAtMost(20)) {
                val p = arr.optJSONObject(i) ?: continue
                val id = p.optString("Id")
                val name = p.optString("Name")
                if (name.isBlank()) continue
                val tag = p.optString("PrimaryImageTag").takeIf { it.isNotBlank() }
                add(
                    MediaPerson(
                        id = id,
                        name = name,
                        role = p.optString("Role", ""),
                        type = p.optString("Type", "Actor"),
                        imageUrl = if (tag != null && id.isNotBlank()) imageUrl(server, id, "Primary", 360, quality = 88, tag = tag) else null
                    )
                )
            }
        }
    }

    data class ServerRemoteSubtitle(
        val id: String,
        val name: String,
        val format: String,
        val language: String,
        val provider: String,
        val downloadCount: Int = 0,
        val isHashMatch: Boolean = false
    )

    suspend fun searchRemoteSubtitles(
        server: MediaServerConfig,
        itemId: String,
        language: String = "chi"
    ): List<ServerRemoteSubtitle> = withContext(Dispatchers.IO) {
        val base = server.effectiveBaseUrl()
        val langCandidates = when (language.lowercase(Locale.US)) {
            "chi", "zho", "zh" -> listOf("chi", "zho")
            else -> listOf(language.lowercase(Locale.US))
        }
        for (lang in langCandidates) {
            val req = Request.Builder()
                .url("$base/Items/$itemId/RemoteSearch/Subtitles/$lang")
                .apply { applyAuth(this, server) }
                .get()
                .build()
            val list = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val body = resp.body?.string().orEmpty().trim()
                    if (body.isBlank() || !body.startsWith("[")) return@use emptyList()
                    val arr = JSONArray(body)
                    buildList {
                        for (i in 0 until arr.length().coerceAtMost(30)) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val id = obj.optString("Id").trim()
                            if (id.isBlank()) continue
                            val name = obj.optString("Name").ifBlank { "远程字幕 #${i + 1}" }
                            val format = obj.optString("Format").ifBlank { "srt" }.lowercase(Locale.US)
                            val threeLang = obj.optString("ThreeLetterISOLanguageName").ifBlank { lang }
                            val provider = obj.optString("ProviderName").ifBlank { server.protocol.label }
                            val dlCount = obj.optInt("DownloadCount", 0)
                            val hashMatch = obj.optBoolean("IsHashMatch", false)
                            add(ServerRemoteSubtitle(id, name, format, threeLang, provider, dlCount, hashMatch))
                        }
                    }
                }
            }.getOrDefault(emptyList())
            if (list.isNotEmpty()) return@withContext list
        }
        emptyList()
    }

    /**
     * 触发 Emby / Jellyfin 服务器下载远程字幕，并尝试返回最新挂载的外挂字幕直链以便播放器即时加载。
     */
    suspend fun downloadRemoteSubtitle(
        server: MediaServerConfig,
        itemId: String,
        subtitleId: String
    ): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val base = server.effectiveBaseUrl()
            val postReq = Request.Builder()
                .url("$base/Items/$itemId/RemoteSearch/Subtitles/$subtitleId")
                .apply { applyAuth(this, server) }
                .post("".toRequestBody(jsonType))
                .build()
            client.newCall(postReq).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("服务器下载字幕失败 (HTTP ${resp.code})")
                }
            }
            // 短暂等待服务器落盘扫描后查询最新外挂字幕 DeliveryUrl
            kotlinx.coroutines.delay(450L)
            val infoReq = Request.Builder()
                .url("$base/Users/${server.userId}/Items/$itemId?Fields=MediaSources")
                .apply { applyAuth(this, server) }
                .get()
                .build()
            val externalUrl = runCatching {
                client.newCall(infoReq).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val sources = obj.optJSONArray("MediaSources") ?: return@use null
                    if (sources.length() == 0) return@use null
                    val src = sources.optJSONObject(0) ?: return@use null
                    val mediaSourceId = src.optString("Id").ifBlank { itemId }
                    val streams = src.optJSONArray("MediaStreams") ?: return@use null
                    var latestUrl: String? = null
                    for (i in 0 until streams.length()) {
                        val st = streams.optJSONObject(i) ?: continue
                        if (!st.optString("Type").equals("Subtitle", ignoreCase = true)) continue
                        if (!st.optBoolean("IsExternal", false)) continue
                        val delivery = st.optString("DeliveryUrl").trim()
                        val codec = st.optString("Codec", "srt").lowercase(Locale.US).ifBlank { "srt" }
                        val idx = st.optInt("Index", -1)
                        val keyParam = if (server.accessToken.isNotBlank()) "api_key=${server.accessToken}" else ""
                        latestUrl = when {
                            delivery.startsWith("http://") || delivery.startsWith("https://") -> delivery
                            delivery.isNotBlank() -> {
                                val sep = if (delivery.contains("?")) "&" else "?"
                                "$base${if (delivery.startsWith("/")) "" else "/"}$delivery${if (keyParam.isNotBlank()) "$sep$keyParam" else ""}"
                            }
                            idx >= 0 -> "$base/Videos/$itemId/$mediaSourceId/Subtitles/$idx/Stream.$codec${if (keyParam.isNotBlank()) "?$keyParam" else ""}"
                            else -> latestUrl
                        }
                    }
                    latestUrl
                }
            }.getOrNull()
            externalUrl
        }
    }

    private fun normalizeTitle(raw: String): String {
        return raw.lowercase(Locale.US)
            .replace(Regex("[\\s·:：\\-_()（）\\[\\]【】]"), "")
    }
}

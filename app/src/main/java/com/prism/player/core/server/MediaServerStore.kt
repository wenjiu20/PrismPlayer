package com.prism.player.core.server

import android.content.Context
import com.prism.player.core.metadata.MultiSourceRatings
import com.prism.player.core.metadata.RatingProvider
import com.prism.player.core.player.MediaSource
import com.prism.player.core.player.PlaybackStartup
import com.prism.player.core.settings.SourceSelectStrategy
import com.prism.player.ui.components.PosterOriginBounds
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive

// A failed module must not cancel its siblings or turn a cached list into an empty success.
internal suspend fun <T> homeModule(block: suspend () -> T): T? = try {
    block()
} catch (cancel: kotlinx.coroutines.CancellationException) {
    throw cancel
} catch (_: Exception) {
    null
}

class MediaServerStore(context: Context) {
    private val appContext = context.applicationContext
    suspend fun removeResume(item: MediaItem): String {
        val server = repo.servers.value.firstOrNull { it.id == item.serverId } ?: return "找不到原服务器"
        if (item.resumeMs <= 0L && server.protocol == ServerProtocol.JELLYFIN) return "这是下一集推荐，没有可清除的续播进度"
        try {
            if (!client.clearResume(server,item.id)) return "服务器不支持或拒绝移除续播"
            val raw = client.fetchResumeItems(server, strict = true)
            if (raw.any { it.id == item.id }) return "服务器仍返回该记录，请稍后刷新"
            val next = client.fetchNextUpItems(server)
            val merged = ContinueWatchingLogic.mergeContinueWatchingQueue(raw, next, loadLocalTouchesForServer(server.id))
            if (repo.activeServerId.value == server.id) {
                _nextUpItems.value = next
                _resumeItems.value = merged
                HomeSnapshotCache.save(appContext, server.id, HomeSnapshotData(_heroItems.value, merged, _libraryShelves.value,
                    HomeSnapshotCache.loadSavedDayKey(appContext, server.id)))
            }
            return if (merged.any { it.id == item.id }) "续播已清除，服务器仍将这集列为下一集" else "已从服务器续播列表移除"
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
        catch (_: Exception) { return "未能确认服务器移除结果，请刷新后检查" }
    }

    private val recencyPrefs = appContext.getSharedPreferences("prism_resume_recency", Context.MODE_PRIVATE)
    private val browsePrefs = appContext.getSharedPreferences("prism_browse_prefs", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val repo = ServerSessions.repo
    val client = MediaServerClient()
    private var activePlaySessionId: String? = null
    private var activeSessionItemKey: String? = null
    private val _homePullRefreshing = MutableStateFlow(false)
    val homePullRefreshing = _homePullRefreshing.asStateFlow()

    val servers: StateFlow<List<MediaServerConfig>> = repo.servers
    val activeServer: StateFlow<MediaServerConfig?> =
        combine(repo.servers, repo.activeServerId) { list, id ->
            list.firstOrNull { it.id == id } ?: list.firstOrNull()
        }.stateIn(scope, SharingStarted.Eagerly, repo.servers.value.firstOrNull { it.id == repo.activeServerId.value } ?: repo.servers.value.firstOrNull())

    private val _views = MutableStateFlow<List<MediaLibraryView>>(emptyList())
    val views: StateFlow<List<MediaLibraryView>> = _views.asStateFlow()

    private val _libraryShelves = MutableStateFlow<List<MediaLibraryShelf>>(emptyList())
    val libraryShelves: StateFlow<List<MediaLibraryShelf>> = _libraryShelves.asStateFlow()

    private val _resumeItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val resumeItems: StateFlow<List<MediaItem>> = _resumeItems.asStateFlow()

    private val _nextUpItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val nextUpItems: StateFlow<List<MediaItem>> = _nextUpItems.asStateFlow()

    private val _heroItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val heroItems: StateFlow<List<MediaItem>> = _heroItems.asStateFlow()

    private val _heroLastRefreshElapsedMs = MutableStateFlow(0L)
    val heroLastRefreshElapsedMs: StateFlow<Long> = _heroLastRefreshElapsedMs.asStateFlow()
    private var heroRefreshInFlight: Boolean = false

    // Full-screen Browse secondary page state
    private val _browseView = MutableStateFlow<MediaLibraryView?>(null)
    val browseView: StateFlow<MediaLibraryView?> = _browseView.asStateFlow()

    private val _browseItems = MutableStateFlow<List<MediaItem>>(emptyList())
    val browseItems: StateFlow<List<MediaItem>> = _browseItems.asStateFlow()

    private val _browseSort = MutableStateFlow(
        runCatching {
            val saved = browsePrefs.getString("browse_sort_mode", null)
            if (saved != null) LibrarySortMode.valueOf(saved) else LibrarySortMode.DATE_LAST_CONTENT_ADDED
        }.getOrDefault(LibrarySortMode.DATE_LAST_CONTENT_ADDED)
    )
    val browseSort: StateFlow<LibrarySortMode> = _browseSort.asStateFlow()

    private val _browseSortOrder = MutableStateFlow(
        runCatching {
            val saved = browsePrefs.getString("browse_sort_order", null)
            if (saved != null) LibrarySortOrder.valueOf(saved) else LibrarySortOrder.DESCENDING
        }.getOrDefault(LibrarySortOrder.DESCENDING)
    )
    val browseSortOrder: StateFlow<LibrarySortOrder> = _browseSortOrder.asStateFlow()

    private val _browseQuery = MutableStateFlow("")
    val browseQuery: StateFlow<String> = _browseQuery.asStateFlow()

    private val _isBrowseLoading = MutableStateFlow(false)
    val isBrowseLoading: StateFlow<Boolean> = _isBrowseLoading.asStateFlow()

    private val _browseTotalCount = MutableStateFlow(0)
    val browseTotalCount: StateFlow<Int> = _browseTotalCount.asStateFlow()

    private val _browseCurrentPage = MutableStateFlow(1)
    val browseCurrentPage: StateFlow<Int> = _browseCurrentPage.asStateFlow()

    private val _isBrowseLoadingMore = MutableStateFlow(false)
    val isBrowseLoadingMore: StateFlow<Boolean> = _isBrowseLoadingMore.asStateFlow()

    private val _browseScrollResetNonce = MutableStateFlow(0)
    val browseScrollResetNonce: StateFlow<Int> = _browseScrollResetNonce.asStateFlow()

    private var browseStartOffset: Int = 0
    val browsePageSize: Int = 120
    // 首页同分类书架里已经加载好的「最近添加」条目（含已解码海报）：进二级分类页先铺上它们，再后台补剩下的
    private var browseSeed: List<MediaItem> = emptyList()

    // Navigation stack for Media Detail (supports Home -> Browse -> Detail A -> Similar B -> Pop cleanly!)
    private val _detailEntries = MutableStateFlow<List<DetailStackEntry>>(emptyList())
    val detailEntries: StateFlow<List<DetailStackEntry>> = _detailEntries.asStateFlow()
    val detailItem: StateFlow<MediaItem?> = _detailEntries
        .map { it.lastOrNull()?.item }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val detailEpisodes: StateFlow<List<MediaItem>> = _detailEntries
        .map { it.lastOrNull()?.episodes.orEmpty() }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    // 跨服资源聚合内存缓存（5 分钟 TTL，最多 64 条）
    private val versionCache = LinkedHashMap<String, Pair<Long, List<MediaVersionOption>>>(32, 0.75f, true)
    private val VERSION_CACHE_TTL_MS = 5 * 60 * 1000L


    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val detailJobs = mutableMapOf<String, Job>()
    private var browseJob: Job? = null

    init {
        // Show the cache immediately. The first foreground event refreshes server content.
        val server = activeServer.value
        if (server != null) {
            val snapshot = HomeSnapshotCache.load(appContext, server.id)
            if (snapshot == null || com.prism.player.core.player.HeroBatchRefreshLogic.needsInitialLoad(
                    snapshot.heroItems.isNotEmpty(), snapshot.libraryShelves.isNotEmpty()
                )) {
                _resumeItems.value = snapshot?.resumeItems.orEmpty()
                refreshActiveServer(refreshStats = false)
            } else {
                _heroItems.value = snapshot.heroItems
                _resumeItems.value = snapshot.resumeItems
                _libraryShelves.value = snapshot.libraryShelves
                _views.value = snapshot.libraryShelves.map { it.view }
                _heroLastRefreshElapsedMs.value = android.os.SystemClock.elapsedRealtime()
            }
        }
    }

    fun selectServer(serverId: String) {
        repo.selectActive(serverId)
        repo.servers.value.firstOrNull { it.id == serverId }?.let { s ->
            repo.upsert(s.copy(lastActiveAtMs = System.currentTimeMillis()), setActive = false)
        }
        val snap = HomeSnapshotCache.load(appContext, serverId)
        _views.value = snap?.libraryShelves.orEmpty().map { it.view }
        _nextUpItems.value = emptyList()
        _heroItems.value = snap?.heroItems.orEmpty()
        _heroLastRefreshElapsedMs.value = if (_heroItems.value.isEmpty()) 0L else android.os.SystemClock.elapsedRealtime()
        _resumeItems.value = snap?.resumeItems.orEmpty()
        _libraryShelves.value = snap?.libraryShelves.orEmpty()
        lastFullLibrarySyncElapsedMs = 0L
        refreshActiveServer()
    }

    fun clearHomeSnapshotCache() {
        HomeSnapshotCache.clearAll(appContext)
    }

    private val verifying = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    suspend fun verifyServerEdit(config: MediaServerConfig, password: String): MediaServerConfig {
        check(verifying.add(config.id)) { "正在验证此服务器" }
        val login = try {
            client.authenticate(config.baseUrl, config.protocol, config.name, config.username, password, config.id)
        } finally {
            verifying.remove(config.id)
        }
        require(config.publicServerId.isBlank() || config.publicServerId == login.publicServerId)
        return config.copy(baseUrl = login.baseUrl, username = login.username, userId = login.userId,
            accessToken = login.accessToken, publicServerId = login.publicServerId, activeLineIndex = 0)
    }

    fun addServer(
        baseUrl: String,
        protocol: ServerProtocol,
        displayName: String,
        username: String,
        password: String,
        backups: List<String>, auto: Boolean, remark: String, icon: String,
        onResult: (Result<MediaServerConfig>) -> Unit
    ) {
        scope.launch {
            _isLoading.value = true
            _statusMessage.value = null
            val res = runCatching {
                val primary = normalizeServerBaseUrl(baseUrl)
                require(primary.isNotBlank()) { "服务器地址无效" }
                val validBackups = backups.mapIndexed { index, value ->
                    normalizeServerBaseUrl(value, primary.substringBefore("://")).also {
                        require(it.isNotBlank()) { "备用线路 ${index + 1} 地址无效" }
                    }
                }.distinct()
                val authed = client.authenticate(primary, protocol, displayName, username, password)
                    .copy(backupUrls = validBackups, autoFailover = auto, remark = remark.trim(), serverIcon = icon)
                val withStats = client.pingAndStats(authed)
                repo.upsert(withStats, setActive = true)
                refreshActiveServer(refreshStats = false)
                withStats
            }
            _isLoading.value = false
            res.onFailure { _statusMessage.value = it.message }
            onResult(res)
        }
    }

    /** 模块四：保存服务器编辑（名称 / 多线路 / STRM 与 302 设置），并在当前使用中时刷新首页数据与测速。 */
    fun updateServer(server: MediaServerConfig, verified: Boolean = false) {
        repo.upsert(server, replaceSession = verified)
        if (repo.activeServerId.value == server.id) {
            refreshActiveServer()
        }
    }

    fun removeServer(serverId: String) {
        repo.remove(serverId)
        refreshActiveServer()
    }

    fun pinServerToTop(serverId: String) {
        repo.pinToTop(serverId)
    }

    suspend fun testServerLine(lineUrl: String, protocol: ServerProtocol): Result<Long> = client.testLineLatency(lineUrl, protocol)

    suspend fun testServerConnectionWithFailover(server: MediaServerConfig): Pair<Boolean, String> {
        val latest = repo.servers.value.firstOrNull { it.id == server.id } ?: server
        val currentUrl = latest.effectiveBaseUrl()
        val firstRes = client.testLineLatency(currentUrl, latest.protocol)
        val firstOk = firstRes.getOrNull()
        if (firstOk != null) {
            if (latest in repo.servers.value) repo.upsert(latest.copy(lastPingMs = firstOk))
            return true to "${latest.displayName} 连接正常（${firstOk}ms）"
        }
        fun markUnreachable() {
            if (latest in repo.servers.value) repo.upsert(latest.copy(
                lastPingMs = com.prism.player.core.player.ServerPingSummaryLogic.PING_UNREACHABLE
            ))
        }
        val firstErr = firstRes.exceptionOrNull()
        val lines = latest.allLines()
        if (lines.size > 1) {
            for (idx in lines.indices) {
                if (idx == latest.activeLineIndex || lines[idx].isEmpty()) continue
                val res = client.testLineLatency(lines[idx], latest.protocol)
                val ms = res.getOrNull()
                if (ms != null) {
                    if (latest !in repo.servers.value) return false to "服务器配置已变更"
                    repo.upsert(latest.copy(activeLineIndex = idx, lastPingMs = ms))
                    if (activeServer.value?.id == latest.id) refreshActiveServer(refreshStats = false)
                    val label = if (idx == 0) "主线路" else "备用线路 $idx"
                    return true to "${latest.displayName} 当前线路故障，已自动切换至$label（${ms}ms）"
                }
            }
            markUnreachable()
            return false to "${latest.displayName} 全部 ${lines.size} 条线路均连接失败：${firstErr?.message ?: "不可达"}"
        }
        markUnreachable()
        return false to "连接失败：${firstErr?.message ?: "不可达"}"
    }

    fun switchToNextLine(server: MediaServerConfig): MediaServerConfig {
        val nextIdx = server.nextValidLineIndex() ?: return server
        val updated = server.copy(activeLineIndex = nextIdx)
        repo.upsert(updated, setActive = false)
        if (repo.activeServerId.value == server.id) refreshActiveServer()
        return updated
    }

    suspend fun refreshAllPingsWithSummary(): Pair<Int, Int> {
        val list = repo.servers.value
        if (list.isEmpty()) return 0 to 0
        val pings = kotlinx.coroutines.coroutineScope {
            list.map { s ->
                async {
                    val updated = runCatching { client.pingAndStats(s) }.getOrNull()
                    val finalServer = updated ?: s.copy(lastPingMs = com.prism.player.core.player.ServerPingSummaryLogic.PING_UNREACHABLE)
                    if (repo.servers.value.firstOrNull { it.id == s.id } == s) {
                        repo.upsert(finalServer, setActive = false)
                    }
                    finalServer.lastPingMs
                }
            }.awaitAll()
        }
        return com.prism.player.core.player.ServerPingSummaryLogic.summarize(pings)
    }

    fun refreshAllPings() {
        scope.launch {
            refreshAllPingsWithSummary()
        }
    }

    private var homeRefreshGeneration = 0L
    private var lastFullLibrarySyncElapsedMs = 0L
    private val fullLibrarySyncCooldownMs = 30L * 60_000L

    fun refreshActiveServer(forceRefreshHero: Boolean = false, refreshStats: Boolean = true, foreground: Boolean = false) {
        val server = repo.servers.value.firstOrNull { it.id == repo.activeServerId.value } ?: activeServer.value ?: run {
            _views.value = emptyList()
            _libraryShelves.value = emptyList()
            _resumeItems.value = emptyList()
            _heroItems.value = emptyList()
            return
        }
        if (server.accessToken.isBlank()) return
        if (server.effectiveBaseUrl().isEmpty()) {
            _statusMessage.value = "没有可用的服务器地址，请编辑线路"
            return
        }
        if (forceRefreshHero && _homePullRefreshing.value) return
        if (forceRefreshHero) _homePullRefreshing.value = true
        val generation = ++homeRefreshGeneration
        scope.launch {
            _isLoading.value = true
            runCatching {
                kotlinx.coroutines.supervisorScope {
                val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                // 冷启动或距离上次全量同步超过 30 分钟时自动静默刷新一次媒体库与书架；
                // 30 分钟内切回前台且已有本地缓存时，仅轻量同步继续观看/下一集，避免频繁请求耗电；
                // 手动下拉刷新、切服/改服或首次无缓存时立即全量同步媒体库大文件夹与合集。
                val nowElapsed = android.os.SystemClock.elapsedRealtime()
                val withinLibrarySyncCooldown = lastFullLibrarySyncElapsedMs > 0L &&
                    (nowElapsed - lastFullLibrarySyncElapsedMs) < fullLibrarySyncCooldownMs
                val lightweightForeground = foreground && !forceRefreshHero &&
                    _libraryShelves.value.isNotEmpty() && withinLibrarySyncCooldown

                // pingAndStats 与核心内容请求完全并行，不再串行阻塞首页刷新
                val statsDeferred = if (refreshStats) async { homeModule { client.pingAndStats(server) } } else null
                val resumeDeferred = async {
                    homeModule {
                        client.fetchResumeItems(server, strict = true)
                            .distinctBy { it.seriesId?.takeIf(String::isNotBlank) ?: it.id }
                    }
                }
                val nextUpDeferred = async { homeModule { client.fetchNextUpItems(server, strict = true) } }

                if (lightweightForeground) {
                    val rawResume = resumeDeferred.await() ?: _resumeItems.value.filter { it.resumeMs > 0L }
                    val newNextUp = nextUpDeferred.await() ?: _nextUpItems.value
                    val updated = statsDeferred?.await() ?: server
                    if (repo.activeServerId.value != server.id) return@supervisorScope
                    if (refreshStats && updated != server && server in repo.servers.value) repo.upsert(updated, setActive = false)
                    val mergedResume = ContinueWatchingLogic.mergeContinueWatchingQueue(
                        resumeItems = rawResume,
                        nextUpItems = newNextUp,
                        localTouchMs = loadLocalTouchesForServer(server.id)
                    )
                    if (generation != homeRefreshGeneration || repo.activeServerId.value != server.id || repo.servers.value.none { it.id == server.id && it.accessToken == server.accessToken }) return@supervisorScope
                    _nextUpItems.value = newNextUp
                    if (!holdResumeOrderForPlayer) _resumeItems.value = mergedResume
                    val savedDayKey = HomeSnapshotCache.loadSavedDayKey(appContext, server.id).ifBlank { todayKey }
                    HomeSnapshotCache.save(appContext, server.id, HomeSnapshotData(_heroItems.value, _resumeItems.value, _libraryShelves.value, savedDayKey))
                    return@supervisorScope
                }

                // Timed rotation belongs to refreshHeroBatchSilently, never to foreground sync.
                val shouldRefreshHeroPool = forceRefreshHero || _heroItems.value.isEmpty()

                val viewsDeferred = async {
                    homeModule { client.fetchViewsResult(server) }
                        ?: MediaServerClient.ViewsFetchResult(emptyList(), success = false)
                }
                val heroDeferred = if (shouldRefreshHeroPool) {
                    val seed = System.nanoTime() xor server.id.hashCode().toLong()
                    val prevIds = _heroItems.value.map { it.id }.toSet()
                    async {
                        homeModule { client.fetchHeroRecommendationPool(server, shuffleSeed = seed, excludeIds = prevIds) }
                            .orEmpty().ifEmpty { homeModule { client.fetchLatestItems(server) }.orEmpty() }
                    }
                } else null

                val viewsResult = viewsDeferred.await()
                if (!viewsResult.success) {
                    if (viewsResult.httpCode == 401 || viewsResult.httpCode == 403) {
                        if (generation == homeRefreshGeneration) {
                            _statusMessage.value = "服务器认证已失效（HTTP ${viewsResult.httpCode}），请编辑服务器重新验证登录"
                        }
                        return@supervisorScope
                    }
                    if (generation == homeRefreshGeneration && (!foreground || _libraryShelves.value.isEmpty())) {
                        _statusMessage.value = "同步媒体库失败: ${viewsResult.errorMessage ?: "网络不可达"}"
                    }
                }
                val fetchedViews = viewsResult.views
                val cachedShelves = _libraryShelves.value.associateBy { it.view.id }

                // 拿到媒体库列表后立即以更高并发拉取书架，同时先完成首屏 Hero + 继续观看并第一时间刷新 UI
                val shelvesDeferred = async {
                    if (!viewsResult.success) return@async cachedShelves.values.toList()
                    fetchedViews.chunked(6).flatMap { batch ->
                        if (generation != homeRefreshGeneration) emptyList()
                        else batch.map { view ->
                            async {
                                homeModule { client.fetchShelfItems(server, view, limit = 12) }
                                    ?: cachedShelves[view.id]?.copy(view = view)
                                    ?: MediaLibraryShelf(view, 0, emptyList())
                            }
                        }.awaitAll()
                    }
                }

                val rawResume = resumeDeferred.await() ?: _resumeItems.value.filter { it.resumeMs > 0L }
                val newNextUp = nextUpDeferred.await() ?: _nextUpItems.value
                val mergedResume = ContinueWatchingLogic.mergeContinueWatchingQueue(
                    resumeItems = rawResume,
                    nextUpItems = newNextUp,
                    localTouchMs = loadLocalTouchesForServer(server.id)
                )
                val newHero = if (shouldRefreshHeroPool) {
                    heroDeferred?.await().orEmpty().ifEmpty { _heroItems.value.ifEmpty { mergedResume.take(6) } }
                } else emptyList()

                if (generation != homeRefreshGeneration || repo.activeServerId.value != server.id || repo.servers.value.none { it.id == server.id && it.accessToken == server.accessToken }) return@supervisorScope
                // 首屏数据（轮播图、继续观看、媒体库入口）立即落盘渲染，不等全部分类书架全部结束
                if (viewsResult.success) _views.value = fetchedViews
                _nextUpItems.value = newNextUp
                if (!holdResumeOrderForPlayer) _resumeItems.value = mergedResume
                if (shouldRefreshHeroPool && newHero.isNotEmpty()) {
                    _heroItems.value = newHero
                    _heroLastRefreshElapsedMs.value = android.os.SystemClock.elapsedRealtime()
                }

                val newShelves = shelvesDeferred.await()
                val refreshed = newShelves.flatMap { it.items }.associateByTo(mutableMapOf()) { it.id }
                if (!shouldRefreshHeroPool) {
                    val missing = _heroItems.value.map { it.id }.filterNot { it in refreshed }
                    if (missing.isNotEmpty()) {
                        homeModule { client.fetchCurrentHeroItems(server, missing) }?.associateByTo(refreshed) { it.id }
                    }
                }
                val updated = statsDeferred?.await() ?: server
                if (refreshStats && updated != server && server in repo.servers.value) repo.upsert(updated, setActive = false)

                if (generation != homeRefreshGeneration || repo.activeServerId.value != server.id || repo.servers.value.none { it.id == server.id && it.accessToken == server.accessToken }) return@supervisorScope
                if (!shouldRefreshHeroPool) {
                    _heroItems.value = _heroItems.value.map { refreshed[it.id] ?: it }
                }
                _libraryShelves.value = newShelves
                if (viewsResult.success) lastFullLibrarySyncElapsedMs = android.os.SystemClock.elapsedRealtime()
                HomeSnapshotCache.save(appContext, server.id, HomeSnapshotData(_heroItems.value, _resumeItems.value, newShelves, todayKey))
                }
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                if (generation == homeRefreshGeneration) _statusMessage.value = "刷新失败: ${it.message}"
            }
            if (generation == homeRefreshGeneration) _isLoading.value = false
        }.invokeOnCompletion {
            if (forceRefreshHero) _homePullRefreshing.value = false
        }
    }

    /**
     * 首页轮播海报 10 分钟静默换下一批：不触发下拉刷新转圈，自动排除当前批次作品并持久化快照。
     */
    fun refreshHeroBatchSilently(force: Boolean = false) {
        val server = repo.servers.value.firstOrNull { it.id == repo.activeServerId.value } ?: activeServer.value ?: return
        if (heroRefreshInFlight || _isLoading.value) return
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        val intervalMs = com.prism.player.core.player.HeroBatchRefreshLogic.DEFAULT_AUTO_REFRESH_INTERVAL_MS
        if (!force && _heroLastRefreshElapsedMs.value > 0L && nowElapsed - _heroLastRefreshElapsedMs.value < intervalMs) {
            return
        }
        heroRefreshInFlight = true
        scope.launch {
            try {
                val seed = System.nanoTime() xor server.id.hashCode().toLong()
                val prevIds = _heroItems.value.map { it.id }.toSet()
                val newHero = client.fetchHeroRecommendationPool(server, shuffleSeed = seed, excludeIds = prevIds)
                if (repo.activeServerId.value != server.id) return@launch
                if (newHero.isNotEmpty()) {
                    _heroItems.value = newHero
                    _heroLastRefreshElapsedMs.value = android.os.SystemClock.elapsedRealtime()
                    val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    HomeSnapshotCache.save(
                        appContext,
                        server.id,
                        HomeSnapshotData(newHero, _resumeItems.value, _libraryShelves.value, todayKey)
                    )
                }
            } catch (_: Exception) {
                // Keep current Hero batch silently on transient network failure.
            } finally {
                heroRefreshInFlight = false
            }
        }
    }

    // ---- Full-screen Secondary Browse Page ----
    fun openBrowseView(view: MediaLibraryView) {
        _browseView.value = view
        _browseQuery.value = ""
        val shelf = _libraryShelves.value.firstOrNull { it.view.id == view.id }
        val canUseShelfSeed = _browseSort.value == LibrarySortMode.DATE_LAST_CONTENT_ADDED &&
            _browseSortOrder.value == LibrarySortOrder.DESCENDING
        browseSeed = if (canUseShelfSeed) shelf?.items.orEmpty() else emptyList()
        _browseItems.value = browseSeed
        _browseTotalCount.value = shelf?.totalCount?.takeIf { it > 0 } ?: browseSeed.size
        _isBrowseLoading.value = browseSeed.isEmpty()
        _browseScrollResetNonce.value += 1
        reloadBrowse()
    }

    fun updateBrowseSort(sort: LibrarySortMode, order: LibrarySortOrder = _browseSortOrder.value) {
        _browseSort.value = sort
        _browseSortOrder.value = order
        browsePrefs.edit()
            .putString("browse_sort_mode", sort.name)
            .putString("browse_sort_order", order.name)
            .apply()
        reloadBrowse()
    }

    fun updateBrowseQuery(query: String) {
        _browseQuery.value = query
        reloadBrowse()
    }

    fun closeBrowseView() {
        browseJob?.cancel()
        _browseView.value = null
        browseSeed = emptyList()
        _browseItems.value = emptyList()
        _browseQuery.value = ""
        _browseTotalCount.value = 0
        _browseCurrentPage.value = 1
        _isBrowseLoadingMore.value = false
        browseStartOffset = 0
        _browseScrollResetNonce.value = 0
    }

    private fun reloadBrowse() {
        val server = activeServer.value ?: return
        val view = _browseView.value ?: return
        val sort = _browseSort.value
        val order = _browseSortOrder.value
        val q = _browseQuery.value
        browseJob?.cancel()
        browseStartOffset = 0
        _browseCurrentPage.value = 1
        _isBrowseLoadingMore.value = false
        _browseScrollResetNonce.value += 1
        browseJob = scope.launch {
            _isBrowseLoading.value = true
            val res = client.fetchItemsInView(server, view.id, sort, order, q, startIndex = 0, limit = browsePageSize, collectionType = view.collectionType)
            val merged = if (sort == LibrarySortMode.DATE_LAST_CONTENT_ADDED && order == LibrarySortOrder.DESCENDING && q.isBlank()) {
                val seeded = browseSeed.associateBy { it.id }
                res.items.map { seeded[it.id] ?: it }
            } else res.items
            _browseItems.value = merged
            _browseTotalCount.value = maxOf(res.totalCount, merged.size)
            _isBrowseLoading.value = false
        }
    }

    /** 触底自动续载下一页（每次追加 60 部，去重合并）。 */
    fun loadMoreBrowse() {
        if (_isBrowseLoading.value || _isBrowseLoadingMore.value) return
        val server = activeServer.value ?: return
        val view = _browseView.value ?: return
        val loadedSoFar = browseStartOffset + _browseItems.value.size
        val total = _browseTotalCount.value
        if (total in 1..loadedSoFar) return
        val sort = _browseSort.value
        val order = _browseSortOrder.value
        val q = _browseQuery.value
        scope.launch {
            _isBrowseLoadingMore.value = true
            val res = client.fetchItemsInView(server, view.id, sort, order, q, startIndex = loadedSoFar, limit = 60, collectionType = view.collectionType)
            if (res.items.isNotEmpty()) {
                _browseItems.update { prev -> (prev + res.items).distinctBy { it.id } }
            }
            if (res.totalCount > 0) _browseTotalCount.value = res.totalCount
            _browseCurrentPage.value = ((browseStartOffset + _browseItems.value.size - 1).coerceAtLeast(0) / browsePageSize) + 1
            _isBrowseLoadingMore.value = false
        }
    }

    /** 分页栏直接跳转至指定页（每页 120 部）。 */
    fun jumpToBrowsePage(page: Int) {
        val server = activeServer.value ?: return
        val view = _browseView.value ?: return
        val totalPages = ((_browseTotalCount.value + browsePageSize - 1) / browsePageSize).coerceAtLeast(1)
        val safePage = page.coerceIn(1, totalPages)
        val offset = (safePage - 1) * browsePageSize
        browseJob?.cancel()
        browseStartOffset = offset
        _browseCurrentPage.value = safePage
        _isBrowseLoadingMore.value = false
        _browseScrollResetNonce.value += 1
        val sort = _browseSort.value
        val order = _browseSortOrder.value
        val q = _browseQuery.value
        browseJob = scope.launch {
            _isBrowseLoading.value = true
            val res = client.fetchItemsInView(server, view.id, sort, order, q, startIndex = offset, limit = browsePageSize, collectionType = view.collectionType)
            _browseItems.value = res.items
            if (res.totalCount > 0) _browseTotalCount.value = res.totalCount
            _isBrowseLoading.value = false
        }
    }

    // ---- Per-Entry Multi-Level Detail Stack ----
    fun openDetail(
        item: MediaItem,
        sourceBounds: PosterOriginBounds? = null,
        enableDouban: Boolean = true,
        tmdbApiKey: String = "",
        enableAggregation: Boolean = true,
        mdbListApiKey: String = ""
    ) {
        if (item.type.equals("BoxSet", ignoreCase = true)) {
            openBrowseView(
                MediaLibraryView(
                    id = item.id,
                    name = item.name,
                    collectionType = "mixed",
                    imageUrl = item.primaryUrl.ifBlank { item.backdropUrl }
                )
            )
            return
        }
        val entryId = UUID.randomUUID().toString()
        val isEpisode = item.type.equals("Episode", ignoreCase = true) && !item.seriesId.isNullOrBlank()
        val targetItem = if (isEpisode) {
            val sid = item.seriesId!!
            item.copy(
                id = sid,
                type = "Series",
                name = item.seriesName?.takeIf { it.isNotBlank() } ?: item.name,
                primaryUrl = item.seriesPoster.ifBlank { item.primaryUrl },
                backdropUrl = item.backdropUrl,
                heroBackdropUrl = item.heroBackdropUrl,
                logoUrl = item.logoUrl,
                serverId = item.serverId,
                year = item.year,
                rating = item.rating,
                overview = item.overview,
                seriesId = sid,
                seriesName = item.seriesName
            )
        } else {
            item
        }
        // 进详情先同步回填持久化的评分快照（豆瓣/TMDB/IMDb/Trakt 等），不让评分栏先空着再慢慢冒出来。
        val seededItem = if (targetItem.serverId.isBlank()) {
            activeServer.value?.id?.let { targetItem.copy(serverId = it) } ?: targetItem
        } else {
            targetItem
        }
        val seed = RatingProvider.cachedBundle(appContext, seededItem)?.second
        val newEntry = DetailStackEntry(
            entryId = entryId,
            item = seededItem,
            sourceBounds = sourceBounds,
            ratings = seed?.ratings,
            extraRatings = seed?.extra.orEmpty(),
            initialSeasonNumber = if (isEpisode) item.seasonNumber else null,
            initialEpisodeId = if (isEpisode) item.id else null
        )
        _detailEntries.update { it + newEntry }
        loadDetailEntry(entryId, seededItem, enableDouban, tmdbApiKey, enableAggregation, mdbListApiKey)
    }

    fun refreshDetailEntry(
        entryId: String,
        enableDouban: Boolean = true,
        tmdbApiKey: String = "",
        enableAggregation: Boolean = true,
        mdbListApiKey: String = ""
    ) {
        val entry = _detailEntries.value.firstOrNull { it.entryId == entryId } ?: return
        synchronized(versionCache) { versionCache.remove(versionCacheKey(entry.item, repo.servers.value, enableAggregation)) }
        loadDetailEntry(entryId, entry.item, enableDouban, tmdbApiKey, enableAggregation, mdbListApiKey)
    }

    fun popDetailById(entryId: String) {
        seasonJobs.remove(entryId)?.cancel()
        detailJobs.remove(entryId)?.cancel()
        _detailEntries.update { list -> list.filterNot { it.entryId == entryId } }
    }

    private fun updateEntry(entryId: String, transform: (DetailStackEntry) -> DetailStackEntry) {
        _detailEntries.update { list ->
            list.map { if (it.entryId == entryId) transform(it) else it }
        }
    }

    private fun versionCacheKey(item: MediaItem, servers: List<MediaServerConfig>, enableAgg: Boolean): String {
        val srvIds = servers.joinToString(",") { "${it.id}:${it.userId}:${it.effectiveBaseUrl()}" }
        return "${item.serverId}|${item.id}|$enableAgg|$srvIds"
    }

    private fun loadDetailEntry(
        entryId: String,
        initialItem: MediaItem,
        enableDouban: Boolean,
        tmdbApiKey: String,
        enableAggregation: Boolean,
        mdbListApiKey: String = ""
    ) {
        val server = repo.servers.value.firstOrNull { it.id == initialItem.serverId } ?: activeServer.value ?: return
        seasonJobs.remove(entryId)?.cancel()
        detailJobs.remove(entryId)?.cancel()

        val cKey = versionCacheKey(initialItem, repo.servers.value, enableAggregation)
        val cachedEntry = synchronized(versionCache) { versionCache[cKey] }
        val hasFreshCache = cachedEntry != null && (System.currentTimeMillis() - cachedEntry.first) < VERSION_CACHE_TTL_MS
        if (hasFreshCache && cachedEntry != null) {
            updateEntry(entryId) { it.copy(versionOptions = cachedEntry.second, isLoading = true) }
        } else {
            val instantLocal = client.extractLocalVersionOptions(server, initialItem)
            updateEntry(entryId) { it.copy(versionOptions = instantLocal, isLoading = true, aggregatedSources = emptyList(), versionStatus = emptyMap()) }
        }

        detailJobs[entryId] = scope.launch {
            // 「类似作品」与详情主接口并行拉取：原先要等 fetchItemDetail 返回后才发 Similar 请求，二级页海报会被串行拖慢
            launch {
                val sims = client.fetchSimilarItems(server, initialItem.id)
                updateEntry(entryId) { it.copy(similarItems = sims) }
            }
            val full = client.fetchItemDetail(server, initialItem.id) ?: initialItem
            updateEntry(entryId) { it.copy(item = full) }
            // 详情接口补齐 providerIds 后再用持久化快照同步回填一次评分，已显示的旧值不置空。
            RatingProvider.cachedBundle(appContext, full)?.second?.let { seed ->
                updateEntry(entryId) { e ->
                    e.copy(
                        ratings = if (seed.ratings.hasAny || seed.ratings.doubanScore != null || seed.ratings.tmdbScore != null) seed.ratings else e.ratings,
                        extraRatings = if (seed.extra.isNotEmpty()) seed.extra else e.extraRatings
                    )
                }
            }
            // 详情拿到最新集数及服务器已观看/收藏状态后，同步回填首页海报 Shelf、Hero、浏览页与快照。
            val detailEpCount = full.episodeCount?.takeIf { it > 0 }
            if (activeServer.value?.id == server.id) {
                var changedHome = false
                val updatedShelves = _libraryShelves.value.map { s ->
                    s.copy(items = s.items.map { cur ->
                        if (cur.id == full.id) {
                            val nextEp = if (full.type.equals("Series", true)) (detailEpCount ?: cur.episodeCount) else cur.episodeCount
                            val updated = cur.copy(
                                episodeCount = nextEp,
                                isPlayed = full.isPlayed,
                                isFavorite = full.isFavorite,
                                playbackPositionTicks = full.playbackPositionTicks,
                                posterUpdateCount = full.posterUpdateCount
                            )
                            if (updated != cur) changedHome = true
                            updated
                        } else cur
                    })
                }
                val updatedHeroes = _heroItems.value.map { cur ->
                    if (cur.id == full.id) {
                        val updated = cur.copy(
                            isPlayed = full.isPlayed,
                            isFavorite = full.isFavorite,
                            playbackPositionTicks = full.playbackPositionTicks,
                            posterUpdateCount = full.posterUpdateCount
                        )
                        if (updated != cur) changedHome = true
                        updated
                    } else cur
                }
                _browseItems.update { list ->
                    list.map { cur ->
                        if (cur.id == full.id) cur.copy(
                            isPlayed = full.isPlayed,
                            isFavorite = full.isFavorite,
                            playbackPositionTicks = full.playbackPositionTicks,
                            posterUpdateCount = full.posterUpdateCount
                        ) else cur
                    }
                }
                if (changedHome) {
                    _libraryShelves.value = updatedShelves
                    _heroItems.value = updatedHeroes
                    persistHomeSnapshot(server.id)
                }
            }

            val localVersions = client.extractLocalVersionOptions(server, full)
            if (!hasFreshCache && localVersions.isNotEmpty()) {
                updateEntry(entryId) { e -> e.copy(versionOptions = (localVersions + e.versionOptions).distinctBy { it.id }) }
            }

            launch {
                val arts = client.fetchItemArtworks(server, full.id)
                updateEntry(entryId) { it.copy(artworks = arts) }
            }

            launch {
                val bundle = RatingProvider.fetchAllRatings(full, enableDouban, tmdbApiKey, mdbListApiKey, appContext)
                updateEntry(entryId) { e ->
                    val oldR = e.ratings
                    val newR = bundle.ratings
                    val mergedRatings = if (oldR == null) newR else newR.copy(
                        doubanScore = newR.doubanScore ?: oldR.doubanScore,
                        doubanUrl = if (newR.doubanScore != null) newR.doubanUrl else oldR.doubanUrl ?: newR.doubanUrl,
                        tmdbScore = newR.tmdbScore ?: oldR.tmdbScore,
                        tmdbUrl = if (newR.tmdbScore != null) newR.tmdbUrl else oldR.tmdbUrl ?: newR.tmdbUrl,
                        imdbScore = newR.imdbScore ?: oldR.imdbScore,
                        imdbUrl = if (newR.imdbScore != null) newR.imdbUrl else oldR.imdbUrl ?: newR.imdbUrl,
                        rottenTomatoesScore = newR.rottenTomatoesScore ?: oldR.rottenTomatoesScore
                    )
                    e.copy(
                        ratings = mergedRatings,
                        extraRatings = e.extraRatings + bundle.extra
                    )
                }
            }

            val otherServers = if (enableAggregation && !full.type.equals("Series", true)) {
                repo.servers.value.filterNot { it.id == server.id }
            } else emptyList()
            val aggJob = if (!hasFreshCache && otherServers.isNotEmpty()) {
                updateEntry(entryId) { it.copy(isAggregatingVersions = true, versionStatus = otherServers.associate { node -> node.id to "${node.displayName} · 查询中" }) }
                launch {
                    val jobs = otherServers.map { other ->
                        async(Dispatchers.IO) {
                            val result = try {
                                withTimeoutOrNull(10000L) { client.fetchCrossServerVersionsForSingleServer(other, full) }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (_: Exception) { null }
                            val list = result.orEmpty()
                            val status = when {
                                result == null -> "查询失败"
                                list.isEmpty() -> "未匹配"
                                else -> "${list.size} 个版本"
                            }
                            updateEntry(entryId) { e ->
                                e.copy(versionStatus = e.versionStatus + (other.id to "${other.displayName} · $status"))
                            }
                            if (list.isNotEmpty()) {
                                val aggItems = list.map { ver ->
                                    val summary = ver.techSpecs.compactSummary.ifBlank { ver.metaLine.ifBlank { "可播放" } }
                                    AggregatedServerSource(ver.server, ver.item, summary)
                                }
                                updateEntry(entryId) { e ->
                                    e.copy(
                                        versionOptions = (e.versionOptions + list).distinctBy { it.id },
                                        aggregatedSources = (e.aggregatedSources + aggItems).distinctBy { "${it.server.id}|${it.item.id}" }
                                    )
                                }
                            }
                            list.isNotEmpty()
                        }
                    }
                    val complete = jobs.awaitAll().all { it }
                    val finalList = _detailEntries.value.firstOrNull { it.entryId == entryId }?.versionOptions.orEmpty()
                    if (complete && finalList.isNotEmpty()) {
                        synchronized(versionCache) {
                            if (versionCache.size >= 64) {
                                val firstKey = versionCache.keys.firstOrNull()
                                if (firstKey != null) versionCache.remove(firstKey)
                            }
                            versionCache[cKey] = System.currentTimeMillis() to finalList
                        }
                    }
                    updateEntry(entryId) { it.copy(isAggregatingVersions = false) }
                }
            } else {
                updateEntry(entryId) { it.copy(isAggregatingVersions = false, versionStatus = emptyMap()) }
                null
            }

            if (full.type.equals("Series", ignoreCase = true)) {
                val seasons = client.fetchSeasons(server, full.id)
                val targetSeasonNum = _detailEntries.value.firstOrNull { it.entryId == entryId }?.initialSeasonNumber
                val initialSeason = seasons.firstOrNull { targetSeasonNum != null && it.indexNumber == targetSeasonNum }
                    ?: seasons.firstOrNull()
                val eps = client.fetchEpisodes(server, full.id, initialSeason?.id)
                updateEntry(entryId) { it.copy(seasons = seasons, episodes = eps) }
            }

            updateEntry(entryId) { it.copy(isLoading = false) }
            aggJob?.join()
        }
    }

    suspend fun loadEpisodeVersions(entryId: String, ep: MediaItem) = kotlinx.coroutines.coroutineScope {
        val nodes = repo.servers.value
        val local = nodes.firstOrNull { it.id == ep.serverId } ?: return@coroutineScope
        val series = _detailEntries.value.firstOrNull { it.entryId == entryId }?.item ?: return@coroutineScope
        updateEntry(entryId) { it.copy(versionEpisodeId = ep.id, versionOptions = client.extractLocalVersionOptions(local, ep),
            isAggregatingVersions = true, versionStatus = emptyMap()) }
        kotlinx.coroutines.delay(180)
        nodes.map { node ->
            launch {
                val versions = try {
                    withTimeoutOrNull(10000L) {
                        if (node.id == local.id) client.extractLocalVersionOptions(local, client.fetchItemDetail(local, ep.id) ?: ep)
                        else if (ep.seasonNumber != null && ep.episodeNumber != null)
                            client.versionsForEpisode(node, series, ep)
                        else emptyList()
                    }
                } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                catch (_: Exception) { null }
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                updateEntry(entryId) { old ->
                    if (old.versionEpisodeId != ep.id) old else old.copy(
                        versionOptions = (versions.orEmpty() + old.versionOptions).distinctBy { it.id },
                        versionStatus = if (versions == null) old.versionStatus + (node.id to "${node.displayName} · 查询失败") else old.versionStatus)
                }
            }
        }.forEach { it.join() }
        updateEntry(entryId) { if (it.versionEpisodeId == ep.id) it.copy(isAggregatingVersions = false) else it }
    }

    suspend fun aggregatePlayerVersions(
        item: MediaItem,
        onUpdate: (List<MediaVersionOption>) -> Unit
    ) = kotlinx.coroutines.coroutineScope {
        val nodes = repo.servers.value
        val local = nodes.firstOrNull { it.id == item.serverId } ?: activeServer.value ?: return@coroutineScope
        val collected = java.util.Collections.synchronizedList(mutableListOf<MediaVersionOption>())
        fun publish(additions: List<MediaVersionOption>) {
            if (additions.isEmpty()) return
            val snapshot = synchronized(collected) {
                val existingIds = collected.map { it.id }.toHashSet()
                additions.forEach { if (existingIds.add(it.id)) collected.add(it) }
                collected.toList()
            }
            onUpdate(snapshot)
        }
        publish(client.extractLocalVersionOptions(local, item))
        val full = try {
            withTimeoutOrNull(8000L) { client.fetchItemDetail(local, item.id) } ?: item
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) {
            item
        }
        val localFull = client.extractLocalVersionOptions(local, full)
        if (localFull.isNotEmpty()) {
            synchronized(collected) {
                collected.removeAll { it.server.id == local.id && it.item.id == full.id }
                collected.addAll(0, localFull)
            }
            onUpdate(synchronized(collected) { collected.distinctBy { it.id } })
        }
        val otherServers = nodes.filterNot { it.id == local.id }
        if (otherServers.isEmpty()) return@coroutineScope
        val isEpisode = full.type.equals("Episode", ignoreCase = true) &&
            full.seasonNumber != null && full.episodeNumber != null
        val seriesAnchor = if (isEpisode) {
            val sid = full.seriesId?.takeIf { it.isNotBlank() }
            val fetchedSeries = sid?.let {
                try {
                    withTimeoutOrNull(6000L) { client.fetchItemDetail(local, it) }
                } catch (cancel: kotlinx.coroutines.CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null
                }
            }
            fetchedSeries ?: MediaItem(
                id = sid.orEmpty(),
                name = full.seriesName.orEmpty().ifBlank { full.name },
                type = "Series",
                serverId = local.id
            )
        } else null
        otherServers.map { other ->
            launch(Dispatchers.IO) {
                val found = try {
                    withTimeoutOrNull(10000L) {
                        if (isEpisode && seriesAnchor != null) {
                            client.versionsForEpisode(other, seriesAnchor, full)
                        } else {
                            client.fetchCrossServerVersionsForSingleServer(other, full)
                        }
                    }.orEmpty()
                } catch (cancel: kotlinx.coroutines.CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    emptyList()
                }
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                publish(found)
            }
        }.forEach { it.join() }
    }

    private val seasonJobs = mutableMapOf<String, Job>()

    fun loadSeasonEpisodesForEntry(entryId: String, seriesId: String, seasonId: String) {
        val entry = _detailEntries.value.firstOrNull { it.entryId == entryId } ?: return
        val server = repo.servers.value.firstOrNull { it.id == entry.item.serverId } ?: activeServer.value ?: return
        seasonJobs.remove(entryId)?.cancel()
        updateEntry(entryId) { it.copy(isLoading = true, episodes = emptyList(), versionEpisodeId = null, versionOptions = emptyList(), versionStatus = emptyMap(), isAggregatingVersions = false) }
        seasonJobs[entryId] = scope.launch {
            val eps = client.fetchEpisodes(server, seriesId, seasonId)
            seasonJobs.remove(entryId)
            updateEntry(entryId) { it.copy(episodes = eps, isLoading = false) }
        }
    }

    fun toggleDetailItemPlayed(entryId: String, targetItem: MediaItem) {
        setDetailItemsPlayed(entryId, listOf(targetItem), !targetItem.isPlayed)
    }

    fun setDetailItemsPlayed(entryId: String, targets: List<MediaItem>, played: Boolean) {
        val uniqueTargets = targets.distinctBy { it.id }
        if (uniqueTargets.isEmpty()) return
        val entry = _detailEntries.value.firstOrNull { it.entryId == entryId } ?: return
        val firstServerId = uniqueTargets.first().serverId.ifBlank { entry.item.serverId }
        val server = repo.servers.value.firstOrNull { it.id == firstServerId }
            ?: activeServer.value ?: return

        val prevById = uniqueTargets.associate { it.id to (it.isPlayed to it.playbackPositionTicks) }
        val targetIds = uniqueTargets.map { it.id }.toSet()

        fun applyLocalForIds(ids: Set<String>, isPlayedValue: Boolean, restorePrev: Boolean) {
            if (ids.isEmpty()) return
            _browseItems.update { list ->
                list.map { item ->
                    if (item.id in ids) {
                        val (p, t) = if (restorePrev) prevById[item.id] ?: (item.isPlayed to item.playbackPositionTicks)
                        else isPlayedValue to (if (isPlayedValue) 0L else item.playbackPositionTicks)
                        item.copy(isPlayed = p, playbackPositionTicks = t)
                    } else item
                }
            }
            updateEntry(entryId) { cur ->
                val updatedMain = if (cur.item.id in ids) {
                    val (p, t) = if (restorePrev) prevById[cur.item.id] ?: (cur.item.isPlayed to cur.item.playbackPositionTicks)
                    else isPlayedValue to (if (isPlayedValue) 0L else cur.item.playbackPositionTicks)
                    cur.item.copy(isPlayed = p, playbackPositionTicks = t)
                } else cur.item
                val updatedEps = cur.episodes.map { ep ->
                    if (ep.id in ids) {
                        val (p, t) = if (restorePrev) prevById[ep.id] ?: (ep.isPlayed to ep.playbackPositionTicks)
                        else isPlayedValue to (if (isPlayedValue) 0L else ep.playbackPositionTicks)
                        ep.copy(isPlayed = p, playbackPositionTicks = t)
                    } else ep
                }
                cur.copy(item = updatedMain, episodes = updatedEps)
            }
            if (!restorePrev && isPlayedValue) {
                _resumeItems.update { list -> list.filterNot { it.id in ids } }
            }
            if (activeServer.value?.id == server.id) {
                _libraryShelves.update { shelves ->
                    shelves.map { shelf ->
                        shelf.copy(items = shelf.items.map { item ->
                            if (item.id in ids) {
                                val (p, t) = if (restorePrev) prevById[item.id] ?: (item.isPlayed to item.playbackPositionTicks)
                                else isPlayedValue to (if (isPlayedValue) 0L else item.playbackPositionTicks)
                                item.copy(isPlayed = p, playbackPositionTicks = t)
                            } else item
                        })
                    }
                }
                _heroItems.update { list ->
                    list.map { item ->
                        if (item.id in ids) {
                            val (p, t) = if (restorePrev) prevById[item.id] ?: (item.isPlayed to item.playbackPositionTicks)
                            else isPlayedValue to (if (isPlayedValue) 0L else item.playbackPositionTicks)
                            item.copy(isPlayed = p, playbackPositionTicks = t)
                        } else item
                    }
                }
                persistHomeSnapshot(server.id)
            }
        }

        applyLocalForIds(targetIds, played, restorePrev = false)
        val toSend = if (uniqueTargets.size == 1) uniqueTargets else uniqueTargets.filter { it.isPlayed != played }
        scope.launch {
            val failedIds = mutableSetOf<String>()
            for (t in toSend) {
                val ok = client.setPlayedStatus(server, t.id, played)
                if (!ok) failedIds.add(t.id)
            }
            if (failedIds.isNotEmpty()) {
                applyLocalForIds(failedIds, played, restorePrev = true)
            }
            if (toSend.isNotEmpty()) {
                if (entry.item.type.equals("Series", true)) {
                    val refreshedParent = runCatching { client.fetchItemDetail(server, entry.item.id) }.getOrNull()
                    if (refreshedParent != null) {
                        updateEntry(entryId) { cur ->
                            cur.copy(
                                item = cur.item.copy(
                                    isPlayed = refreshedParent.isPlayed,
                                    posterUpdateCount = refreshedParent.posterUpdateCount
                                )
                            )
                        }
                        if (activeServer.value?.id == server.id) {
                            _libraryShelves.update { shelves ->
                                shelves.map { shelf ->
                                    shelf.copy(items = shelf.items.map {
                                        if (it.id == refreshedParent.id) it.copy(
                                            isPlayed = refreshedParent.isPlayed,
                                            posterUpdateCount = refreshedParent.posterUpdateCount
                                        ) else it
                                    })
                                }
                            }
                            _heroItems.update { list ->
                                list.map {
                                    if (it.id == refreshedParent.id) it.copy(
                                        isPlayed = refreshedParent.isPlayed,
                                        posterUpdateCount = refreshedParent.posterUpdateCount
                                    ) else it
                                }
                            }
                            _browseItems.update { list ->
                                list.map {
                                    if (it.id == refreshedParent.id) it.copy(
                                        isPlayed = refreshedParent.isPlayed,
                                        posterUpdateCount = refreshedParent.posterUpdateCount
                                    ) else it
                                }
                            }
                            persistHomeSnapshot(server.id)
                        }
                    }
                }
                refreshResumeAndNextUpForServer(server)
            }
        }
    }

    fun toggleDetailItemFavorite(entryId: String, targetItem: MediaItem) {
        val entry = _detailEntries.value.firstOrNull { it.entryId == entryId } ?: return
        val server = repo.servers.value.firstOrNull { it.id == targetItem.serverId.ifBlank { entry.item.serverId } }
            ?: activeServer.value ?: return
        val newFavorite = !targetItem.isFavorite

        fun applyLocal(favorite: Boolean) {
            _browseItems.update { list -> list.map { if (it.id == targetItem.id) it.copy(isFavorite = favorite) else it } }
            updateEntry(entryId) { cur ->
                val updatedMain = if (cur.item.id == targetItem.id) {
                    cur.item.copy(isFavorite = favorite)
                } else cur.item
                val updatedEps = cur.episodes.map { ep ->
                    if (ep.id == targetItem.id) ep.copy(isFavorite = favorite) else ep
                }
                cur.copy(item = updatedMain, episodes = updatedEps)
            }
        }

        applyLocal(newFavorite)
        scope.launch {
            val ok = client.setFavoriteStatus(server, targetItem.id, newFavorite)
            if (!ok) {
                applyLocal(targetItem.isFavorite)
            }
        }
    }

    fun toggleHomeItemFavorite(targetItem: MediaItem) {
        val server = repo.servers.value.firstOrNull { it.id == targetItem.serverId }
            ?: activeServer.value ?: return
        val newFavorite = !targetItem.isFavorite

        fun applyLocal(favorite: Boolean) {
            _browseItems.update { list -> list.map { if (it.id == targetItem.id) it.copy(isFavorite = favorite) else it } }
            _libraryShelves.update { shelves ->
                shelves.map { shelf ->
                    shelf.copy(items = shelf.items.map { if (it.id == targetItem.id) it.copy(isFavorite = favorite) else it })
                }
            }
            _heroItems.update { list ->
                list.map { if (it.id == targetItem.id) it.copy(isFavorite = favorite) else it }
            }
            _resumeItems.update { list ->
                list.map { if (it.id == targetItem.id) it.copy(isFavorite = favorite) else it }
            }
        }

        applyLocal(newFavorite)
        scope.launch {
            val ok = client.setFavoriteStatus(server, targetItem.id, newFavorite)
            if (!ok) {
                applyLocal(targetItem.isFavorite)
            }
        }
    }

    fun toggleHomeItemPlayed(targetItem: MediaItem) {
        val server = repo.servers.value.firstOrNull { it.id == targetItem.serverId }
            ?: activeServer.value ?: return
        val newPlayed = !targetItem.isPlayed
        val prevTicks = targetItem.playbackPositionTicks
        val newTicks = if (newPlayed) 0L else prevTicks

        fun applyLocal(played: Boolean, ticks: Long) {
            _browseItems.update { list -> list.map { if (it.id == targetItem.id) it.copy(isPlayed = played, playbackPositionTicks = ticks) else it } }
            _libraryShelves.update { shelves ->
                shelves.map { shelf ->
                    shelf.copy(items = shelf.items.map {
                        if (it.id == targetItem.id) it.copy(isPlayed = played, playbackPositionTicks = ticks) else it
                    })
                }
            }
            _heroItems.update { list ->
                list.map { if (it.id == targetItem.id) it.copy(isPlayed = played, playbackPositionTicks = ticks) else it }
            }
            _resumeItems.update { list ->
                if (played) list.filterNot { it.id == targetItem.id }
                else list.map { if (it.id == targetItem.id) it.copy(isPlayed = false, playbackPositionTicks = ticks) else it }
            }
            _detailEntries.update { entries ->
                entries.map { cur ->
                    val updatedMain = if (cur.item.id == targetItem.id) {
                        cur.item.copy(isPlayed = played, playbackPositionTicks = ticks)
                    } else cur.item
                    val updatedEps = cur.episodes.map { ep ->
                        if (ep.id == targetItem.id) ep.copy(isPlayed = played, playbackPositionTicks = ticks) else ep
                    }
                    cur.copy(item = updatedMain, episodes = updatedEps)
                }
            }
            if (activeServer.value?.id == server.id) {
                persistHomeSnapshot(server.id)
            }
        }

        applyLocal(newPlayed, newTicks)
        scope.launch {
            val ok = client.setPlayedStatus(server, targetItem.id, newPlayed)
            if (!ok) {
                applyLocal(targetItem.isPlayed, prevTicks)
            } else {
                refreshResumeAndNextUpForServer(server)
            }
        }
    }

    suspend fun recoverLine(server: MediaServerConfig, item: MediaItem, old: MediaSource): MediaSource? {
        val failed = server.allLines().indexOfFirst { it.trimEnd('/') == old.serverBaseUrl?.trimEnd('/') }
        if (!server.autoFailover || failed < 0 || old.serverId != server.id || server.publicServerId.isBlank()) return null
        val next = client.reachable(server.copy(activeLineIndex = failed))
        if (next.activeLineIndex == failed || next.lastPingMs <= 0L) return null
        if (repo.servers.value.firstOrNull { it.id == server.id } != server) return null
        val source = client.resolvePlaySource(next, item, old.mediaSourceId)
        if (repo.servers.value.firstOrNull { it.id == server.id } != server) return null
        repo.upsert(next)
        return source
    }

    suspend fun resolvePlaySource(
        item: MediaItem,
        explicitServer: MediaServerConfig? = null,
        preferredMediaSourceId: String? = null,
        startup: PlaybackStartup? = null
    ): MediaSource? {
        val server = explicitServer
            ?: repo.servers.value.firstOrNull { it.id == item.serverId }
            ?: activeServer.value
            ?: return null
        val latest = repo.servers.value.firstOrNull { it.id == server.id } ?: server
        val route = client.playbackRoute(latest)
        if (route.activeLineIndex != latest.activeLineIndex && repo.servers.value.firstOrNull { it.id == latest.id } == latest) {
            repo.upsert(route, setActive = false)
        }
        return client.resolvePlaySource(route, item, preferredMediaSourceId, startup)
    }

    suspend fun resolveDownloadSource(
        item: MediaItem,
        explicitServer: MediaServerConfig? = null,
        preferredMediaSourceId: String? = null
    ): DownloadResolveResult {
        val server = explicitServer
            ?: repo.servers.value.firstOrNull { it.id == item.serverId }
            ?: activeServer.value
            ?: return DownloadResolveResult.Failed("未找到关联的媒体服务器")
        val latest = repo.servers.value.firstOrNull { it.id == server.id } ?: server
        val route = client.playbackRoute(latest)
        return client.resolveDownloadSource(route, item, preferredMediaSourceId)
    }

    fun exportServersJson(): JSONObject = repo.exportJson()

    fun importServersJson(root: JSONObject): Int {
        val arr = root.optJSONArray("servers") ?: return 0
        val parsed = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val proto = runCatching {
                    ServerProtocol.valueOf(o.optString("protocol", "JELLYFIN"))
                }.getOrDefault(ServerProtocol.JELLYFIN)
                val id = o.optString("id")
                val baseUrl = o.optString("baseUrl")
                val userId = o.optString("userId")
                val token = o.optString("accessToken")
                if (id.isBlank() || baseUrl.isBlank() || userId.isBlank()) continue
                add(
                    MediaServerConfig(
                        id = id,
                        name = o.optString("name", proto.label),
                        protocol = proto,
                        baseUrl = baseUrl,
                        username = o.optString("username", ""),
                        userId = userId,
                        accessToken = token,
                        lastPingMs = o.optLong("lastPingMs", -1L),
                        movieCount = o.optInt("movieCount", 0),
                        seriesCount = o.optInt("seriesCount", 0),
                        episodeCount = o.optInt("episodeCount", 0),
                        lastActiveAtMs = o.optLong("lastActiveAtMs", 0L),
                        backupUrls = o.optJSONArray("backupUrls")?.let { a ->
                            (0 until a.length()).map { a.optString(it) }.filter { it.isNotBlank() }
                        } ?: emptyList(),
                        activeLineIndex = o.optInt("activeLineIndex", 0),
                        strmRewriteEnabled = o.optBoolean("strmRewriteEnabled", false),
                        strmRewriteFrom = o.optString("strmRewriteFrom", ""),
                        strmRewriteTo = o.optString("strmRewriteTo", ""),
                        strmSkipPlaybackInfo = o.optBoolean("strmSkipPlaybackInfo", false),
                        customUserAgent = o.optString("customUserAgent", ""),
                        customHttpHeaders = o.optString("customHttpHeaders", ""),
                        publicServerId = o.optString("publicServerId", ""),
                        autoFailover = o.optBoolean("autoFailover", true),
                        remark = o.optString("remark"),
                        serverIcon = o.optString("serverIcon", ""),
                            follow302 = o.optBoolean("follow302", true)
                    )
                )
            }
        }
        val activeId = root.optString("activeServerId", "").takeIf { it.isNotBlank() }
        repo.replaceAll(parsed, activeId)
        refreshAllPings()
        refreshActiveServer(refreshStats = false)
        return parsed.size
    }

    companion object {
        fun pickBestVersion(
            versions: List<MediaVersionOption>,
            strategy: SourceSelectStrategy,
            preferredServerId: String
        ): MediaVersionOption? {
            if (versions.isEmpty()) return null
            if (strategy == SourceSelectStrategy.NONE) return null
            if (versions.size == 1) return versions.first()
            return when (strategy) {
                SourceSelectStrategy.NONE -> null
                SourceSelectStrategy.HIGHEST_RESOLUTION -> versions.maxWithOrNull(
                    compareBy<MediaVersionOption>(
                        { it.resolutionRank },
                        { if (it.hasDolbyVision) 1 else 0 },
                        { if (it.hasHdr) 1 else 0 },
                        { it.bitrateMbps ?: 0.0 }
                    )
                )
                SourceSelectStrategy.HIGHEST_BITRATE -> versions.maxWithOrNull(
                    compareBy<MediaVersionOption>(
                        { it.bitrateMbps ?: 0.0 },
                        { it.sizeBytes },
                        { it.resolutionRank }
                    )
                )
                SourceSelectStrategy.PREFER_DV_HDR -> versions.maxWithOrNull(
                    compareBy<MediaVersionOption>(
                        { if (it.hasDolbyVision) 1 else 0 },
                        { if (it.hasHdr) 1 else 0 },
                        { it.resolutionRank },
                        { it.bitrateMbps ?: 0.0 }
                    )
                )
                SourceSelectStrategy.LOWEST_BITRATE -> versions.minWithOrNull(
                    compareBy<MediaVersionOption>(
                        { val b = it.bitrateMbps ?: 0.0; if (b > 0.0) b else Double.MAX_VALUE },
                        { if (it.sizeBytes > 0L) it.sizeBytes else Long.MAX_VALUE }
                    )
                )
                SourceSelectStrategy.PREFERRED_SERVER -> versions.maxWithOrNull(
                    compareBy<MediaVersionOption>(
                        { if (it.server.id == preferredServerId && preferredServerId.isNotBlank()) 1 else 0 },
                        { it.resolutionRank },
                        { it.bitrateMbps ?: 0.0 }
                    )
                )
            } ?: versions.first()
        }
    }

    fun buildPlaySource(item: MediaItem): MediaSource? {
        val server = repo.servers.value.firstOrNull { it.id == item.serverId } ?: activeServer.value ?: return null
        return client.buildDirectPlaySource(server, item)
    }

    private fun recordLocalTouch(serverId: String, itemId: String, seriesId: String?, touchMs: Long) {
        if (serverId.isBlank() || touchMs <= 0L) return
        val editor = recencyPrefs.edit()
        val entries = mutableMapOf<String, Long>()
        recencyPrefs.all.forEach { (k, v) ->
            if (v is Long) entries[k] = v
        }
        if (itemId.isNotBlank()) entries["$serverId|$itemId"] = touchMs
        if (!seriesId.isNullOrBlank()) entries["$serverId|$seriesId"] = touchMs
        val trimmed = entries.entries.sortedByDescending { it.value }.take(120)
        editor.clear()
        trimmed.forEach { (k, v) -> editor.putLong(k, v) }
        editor.apply()
    }

    private fun loadLocalTouchesForServer(serverId: String): Map<String, Long> {
        if (serverId.isBlank()) return emptyMap()
        val prefix = "$serverId|"
        val out = mutableMapOf<String, Long>()
        recencyPrefs.all.forEach { (k, v) ->
            if (k.startsWith(prefix) && v is Long) {
                out[k.removePrefix(prefix)] = v
            }
        }
        return out
    }

    private suspend fun refreshResumeAndNextUpForServer(server: MediaServerConfig) {
        runCatching {
            val rawResume = client.fetchResumeItems(server)
            val newNextUp = client.fetchNextUpItems(server)
            val mergedResume = ContinueWatchingLogic.mergeContinueWatchingQueue(
                resumeItems = rawResume,
                nextUpItems = newNextUp,
                localTouchMs = loadLocalTouchesForServer(server.id)
            )
            if (activeServer.value?.id == server.id) {
                _nextUpItems.value = newNextUp
                if (!holdResumeOrderForPlayer && resumeFingerprint(_resumeItems.value) != resumeFingerprint(mergedResume)) {
                    _resumeItems.value = mergedResume
                }
                val savedDayKey = HomeSnapshotCache.loadSavedDayKey(appContext, server.id)
                HomeSnapshotCache.save(
                    appContext,
                    server.id,
                    HomeSnapshotData(_heroItems.value, mergedResume, _libraryShelves.value, savedDayKey)
                )
            }
        }
    }

    private data class DeferredResumeStop(
        val serverId: String,
        val itemId: String,
        val itemHint: MediaItem?,
        val nextEpisodeHint: MediaItem?,
        val positionMs: Long,
        val durationMs: Long,
        val touchMs: Long
    )

    private var holdResumeOrderForPlayer = false
    private var deferredResumeServerId: String? = null
    private var deferredStartCandidate: MediaItem? = null
    private var deferredStartPosMs: Long = 0L
    private var deferredStop: DeferredResumeStop? = null

    /** 起播时冻结首页/续看页列表顺序，避免播放中后台刷新或本地触碰把卡片提前。 */
    fun holdResumeOrderForPlayer() {
        holdResumeOrderForPlayer = true
    }

    /** 退出收回动画完全结束后调用：把本次播放的卡片平滑置前，并恢复服务端刷新对齐。 */
    fun releaseResumeOrderHold() {
        if (!holdResumeOrderForPlayer) return
        holdResumeOrderForPlayer = false
        val stop = deferredStop
        val startItem = deferredStartCandidate
        val startPos = deferredStartPosMs
        val sId = stop?.serverId ?: deferredResumeServerId
        deferredStop = null
        deferredStartCandidate = null
        deferredResumeServerId = null
        if (sId == null || activeServer.value?.id != sId) return
        val server = repo.servers.value.firstOrNull { it.id == sId } ?: return

        if (stop != null) {
            val candidate = stop.itemHint?.takeIf { it.id == stop.itemId }
                ?: _resumeItems.value.firstOrNull { it.id == stop.itemId }
            if (candidate != null) {
                val updated = ContinueWatchingLogic.promoteItemToFront(
                    currentList = _resumeItems.value,
                    watchedItem = candidate,
                    positionMs = stop.positionMs,
                    durationMs = stop.durationMs.takeIf { it > 0L } ?: candidate.durationMs,
                    touchMs = stop.touchMs,
                    nextEpisodeHint = stop.nextEpisodeHint
                )
                _resumeItems.value = updated
                val savedDayKey = HomeSnapshotCache.loadSavedDayKey(appContext, server.id)
                HomeSnapshotCache.save(
                    appContext,
                    server.id,
                    HomeSnapshotData(_heroItems.value, updated, _libraryShelves.value, savedDayKey)
                )
            }
        } else if (startItem != null) {
            val updated = ContinueWatchingLogic.promoteItemToFront(
                currentList = _resumeItems.value,
                watchedItem = startItem,
                positionMs = startPos,
                durationMs = startItem.durationMs,
                touchMs = System.currentTimeMillis()
            )
            _resumeItems.value = updated
            val savedDayKey = HomeSnapshotCache.loadSavedDayKey(appContext, server.id)
            HomeSnapshotCache.save(
                appContext,
                server.id,
                HomeSnapshotData(_heroItems.value, updated, _libraryShelves.value, savedDayKey)
            )
        }
        scope.launch { refreshResumeAndNextUpForServer(server) }
    }

    fun reportPlaybackStart(source: MediaSource?, itemHint: MediaItem?, positionMs: Long) {
        val sId = source?.serverId ?: return
        val mId = source.mediaItemId ?: return
        val server = repo.servers.value.firstOrNull { it.id == sId } ?: return
        val nowMs = System.currentTimeMillis()
        val sessionId = UUID.randomUUID().toString().replace("-", "")
        activePlaySessionId = sessionId
        activeSessionItemKey = "$sId|$mId"
        val seriesId = itemHint?.seriesId ?: source.seriesId
        recordLocalTouch(sId, mId, seriesId, nowMs)
        if (holdResumeOrderForPlayer) {
            deferredResumeServerId = sId
            if (deferredStop == null) {
                deferredStartCandidate = itemHint?.takeIf { it.id == mId } ?: _resumeItems.value.firstOrNull { it.id == mId }
                deferredStartPosMs = positionMs
            }
        } else if (activeServer.value?.id == sId) {
            val candidate = itemHint?.takeIf { it.id == mId } ?: _resumeItems.value.firstOrNull { it.id == mId }
            if (candidate != null) {
                val updated = ContinueWatchingLogic.promoteItemToFront(
                    currentList = _resumeItems.value,
                    watchedItem = candidate,
                    positionMs = positionMs,
                    durationMs = candidate.durationMs,
                    touchMs = nowMs
                )
                if (resumeFingerprint(_resumeItems.value) != resumeFingerprint(updated)) {
                    _resumeItems.value = updated
                    val savedDayKey = HomeSnapshotCache.loadSavedDayKey(appContext, server.id)
                    HomeSnapshotCache.save(
                        appContext,
                        server.id,
                        HomeSnapshotData(_heroItems.value, updated, _libraryShelves.value, savedDayKey)
                    )
                }
            }
        }
        scope.launch {
            client.reportPlaybackStart(server, mId, positionMs, source.mediaSourceId, sessionId)
        }
    }

    fun reportPlaybackProgress(source: MediaSource?, positionMs: Long, isPaused: Boolean) {
        val sId = source?.serverId ?: return
        val mId = source.mediaItemId ?: return
        val server = repo.servers.value.firstOrNull { it.id == sId } ?: return
        val sessionId = if (activeSessionItemKey == "$sId|$mId") activePlaySessionId else null
        if (activeServer.value?.id == sId && positionMs > 0L) {
            val ticks = positionMs.coerceAtLeast(0L) * 10_000L
            _resumeItems.update { list ->
                list.map { if (it.id == mId) it.copy(playbackPositionTicks = ticks, isPlayed = false) else it }
            }
        }
        scope.launch {
            client.reportProgress(server, mId, positionMs, isPaused, source.mediaSourceId, sessionId)
        }
    }

    fun reportPlaybackStoppedAndRefresh(
        source: MediaSource?,
        itemHint: MediaItem?,
        nextEpisodeHint: MediaItem?,
        positionMs: Long,
        durationMs: Long
    ) {
        val sId = source?.serverId ?: return
        val mId = source.mediaItemId ?: return
        val server = repo.servers.value.firstOrNull { it.id == sId } ?: return
        val sessionKey = "$sId|$mId"
        val sessionId = if (activeSessionItemKey == sessionKey) {
            val id = activePlaySessionId
            activePlaySessionId = null
            activeSessionItemKey = null
            id
        } else null
        val nowMs = System.currentTimeMillis()
        val seriesId = itemHint?.seriesId ?: source.seriesId
        recordLocalTouch(sId, mId, seriesId, nowMs)

        val completed = ContinueWatchingLogic.isEpisodeCompleted(positionMs, durationMs)
        val newTicks = if (completed) 0L else positionMs.coerceAtLeast(0L) * 10_000L

        if (activeServer.value?.id == sId && !holdResumeOrderForPlayer) {
            val candidate = itemHint?.takeIf { it.id == mId } ?: _resumeItems.value.firstOrNull { it.id == mId }
            if (candidate != null) {
                val updated = ContinueWatchingLogic.promoteItemToFront(
                    currentList = _resumeItems.value,
                    watchedItem = candidate,
                    positionMs = positionMs,
                    durationMs = durationMs.takeIf { it > 0L } ?: candidate.durationMs,
                    touchMs = nowMs,
                    nextEpisodeHint = nextEpisodeHint
                )
                _resumeItems.value = updated
                val savedDayKey = HomeSnapshotCache.loadSavedDayKey(appContext, server.id)
                HomeSnapshotCache.save(
                    appContext,
                    server.id,
                    HomeSnapshotData(_heroItems.value, updated, _libraryShelves.value, savedDayKey)
                )
            }
        } else if (holdResumeOrderForPlayer) {
            deferredResumeServerId = sId
            deferredStop = DeferredResumeStop(
                serverId = sId,
                itemId = mId,
                itemHint = itemHint,
                nextEpisodeHint = nextEpisodeHint,
                positionMs = positionMs,
                durationMs = durationMs,
                touchMs = nowMs
            )
        }

        _detailEntries.update { entries ->
            entries.map { entry ->
                val updatedMain = if (entry.item.id == mId) {
                    entry.item.copy(
                        playbackPositionTicks = newTicks,
                        isPlayed = completed,
                        lastPlayedAtMs = nowMs
                    )
                } else entry.item
                val updatedEps = entry.episodes.map { ep ->
                    if (ep.id == mId) {
                        ep.copy(
                            playbackPositionTicks = newTicks,
                            isPlayed = completed,
                            lastPlayedAtMs = nowMs
                        )
                    } else ep
                }
                entry.copy(item = updatedMain, episodes = updatedEps)
            }
        }

        scope.launch {
            client.reportPlaybackStopped(server, mId, positionMs, source.mediaSourceId, sessionId)
            if (!holdResumeOrderForPlayer) refreshResumeAndNextUpForServer(server)
        }
    }

    fun release() {
        scope.cancel()
    }

    private var lastForegroundSyncMs: Long = 0L

    private fun persistHomeSnapshot(serverId: String) {
        if (serverId.isBlank()) return
        val savedDayKey = HomeSnapshotCache.loadSavedDayKey(appContext, serverId)
        HomeSnapshotCache.save(
            appContext,
            serverId,
            HomeSnapshotData(_heroItems.value, _resumeItems.value, _libraryShelves.value, savedDayKey)
        )
    }

    // Refresh the active server's content, including existing shelves. Never run speed tests here.
    fun syncActiveServerOnForeground() {
        val now = android.os.SystemClock.elapsedRealtime()
        if (lastForegroundSyncMs != 0L && now - lastForegroundSyncMs < 12_000L) return
        lastForegroundSyncMs = now
        if (!_isLoading.value) refreshActiveServer(refreshStats = false, foreground = true)
        val topEntry = _detailEntries.value.lastOrNull() ?: return
        val server = repo.servers.value.firstOrNull { it.id == topEntry.item.serverId }
            ?: activeServer.value ?: return
        scope.launch {
            val refreshed = runCatching { client.fetchItemDetail(server, topEntry.item.id) }.getOrNull()
            if (refreshed != null) {
                updateEntry(topEntry.entryId) { cur ->
                    cur.copy(
                        item = cur.item.copy(
                            isPlayed = refreshed.isPlayed,
                            isFavorite = refreshed.isFavorite,
                            playbackPositionTicks = refreshed.playbackPositionTicks,
                            posterUpdateCount = refreshed.posterUpdateCount
                        )
                    )
                }
            }
            if (topEntry.item.type.equals("Series", true)) {
                val seasonId = topEntry.episodes.firstOrNull()?.seasonNumber?.let { sn ->
                    topEntry.seasons.firstOrNull { it.indexNumber == sn }?.id
                } ?: topEntry.seasons.firstOrNull()?.id
                val freshEps = runCatching { client.fetchEpisodes(server, topEntry.item.id, seasonId) }.getOrNull()
                if (!freshEps.isNullOrEmpty()) {
                    updateEntry(topEntry.entryId) { cur ->
                        val byId = freshEps.associateBy { it.id }
                        cur.copy(
                            episodes = cur.episodes.map { ep ->
                                val f = byId[ep.id]
                                if (f != null) ep.copy(
                                    isPlayed = f.isPlayed,
                                    isFavorite = f.isFavorite,
                                    playbackPositionTicks = f.playbackPositionTicks,
                                    lastPlayedAtMs = f.lastPlayedAtMs
                                ) else ep
                            }
                        )
                    }
                }
            }
        }
    }

    private fun resumeFingerprint(items: List<MediaItem>): String =
        items.joinToString("|") { "${it.id}:${it.playbackPositionTicks}:${it.lastPlayedAtMs}:${it.backdropTag}:${it.isPlayed}" }

}

data class DetailStackEntry(
    val entryId: String,
    val item: MediaItem,
    val sourceBounds: PosterOriginBounds? = null,
    val seasons: List<MediaSeason> = emptyList(),
    val episodes: List<MediaItem> = emptyList(),
    val artworks: List<String> = emptyList(),
    val similarItems: List<MediaItem> = emptyList(),
    val ratings: MultiSourceRatings? = null,
    val extraRatings: Map<String, Double> = emptyMap(),
    val aggregatedSources: List<AggregatedServerSource> = emptyList(),
    val versionEpisodeId: String? = null,
    val versionOptions: List<MediaVersionOption> = emptyList(),
    val isAggregatingVersions: Boolean = false,
    val versionStatus: Map<String, String> = emptyMap(),
    val isLoading: Boolean = true,
    val initialSeasonNumber: Int? = null,
    val initialEpisodeId: String? = null
)

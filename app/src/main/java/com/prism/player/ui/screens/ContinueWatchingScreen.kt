package com.prism.player.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import com.prism.player.core.player.WatchStatsAnalytics
import com.prism.player.ui.components.PosterOriginBounds
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.prism.player.ui.components.LiquidGlassCapsuleButton
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import com.prism.player.core.player.CalendarIndicatorLogic
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import com.prism.player.core.server.MediaProviderIds
import com.prism.player.core.settings.CalendarSubscriptionStore
import com.prism.player.core.settings.SubscribedSeries
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.prism.player.core.cache.ImageCacheHelper
import com.prism.player.core.player.RecentPlaybackItem
import com.prism.player.core.player.formatDuration
import com.prism.player.core.server.ContinueWatchingLogic
import com.prism.player.core.server.MediaItem
import com.prism.player.core.settings.DailyWatchStat
import com.prism.player.ui.components.CardPlacement
import com.prism.player.ui.components.glassSource
import com.prism.player.ui.components.rememberCardImageRequest
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.prism.player.ui.components.DetailTransitionStyle
import com.prism.player.ui.components.PlaybackSourceAnchor
import com.prism.player.ui.components.fluidGlassPress
import com.prism.player.ui.components.prismGlassRimBrush
import com.prism.player.ui.components.liquidMenuRow
import com.prism.player.ui.components.LiquidGlassAnchoredMenuPopup
import com.prism.player.ui.theme.AmbientDiffusionBackground
import com.prism.player.ui.theme.AmbientPalette
import com.prism.player.ui.theme.LocalIsDarkTheme
import com.prism.player.ui.theme.LocalVisualStyle
import com.prism.player.ui.theme.PrismColors
import com.prism.player.ui.theme.VisualStyle
import com.prism.player.ui.theme.rememberPosterAmbient
import java.text.SimpleDateFormat
import java.time.LocalDate
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.animateContentSize
import java.util.Locale
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer

private object WatchCalendarCache {
    private const val TTL_MS = 2 * 60 * 1000L
    private data class Entry<T>(val savedAtMs: Long, val data: T)

    private val libraryEpisodes = mutableMapOf<String, Entry<List<MediaItem>>>()
    private val continuingSeries = mutableMapOf<String, Entry<List<MediaItem>>>()
    private val tmdbSchedule = mutableMapOf<String, Entry<com.prism.player.core.server.MediaServerClient.CalendarScheduleBatch>>()

    fun isStale(serverId: String?, libKey: String): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        val libEntry = libraryEpisodes[libKey]
        if (libEntry == null || now - libEntry.savedAtMs >= TTL_MS) return true
        if (!serverId.isNullOrBlank()) {
            val contEntry = continuingSeries[serverId]
            if (contEntry == null || now - contEntry.savedAtMs >= TTL_MS) return true
        }
        return false
    }

    fun getContinuing(serverId: String): List<MediaItem>? {
        val now = android.os.SystemClock.elapsedRealtime()
        return continuingSeries[serverId]?.takeIf { now - it.savedAtMs < TTL_MS }?.data
    }

    fun putContinuing(serverId: String, rows: List<MediaItem>) {
        continuingSeries[serverId] = Entry(android.os.SystemClock.elapsedRealtime(), rows)
    }

    fun getLibrary(key: String): List<MediaItem>? {
        val now = android.os.SystemClock.elapsedRealtime()
        return libraryEpisodes[key]?.takeIf { now - it.savedAtMs < TTL_MS }?.data
    }

    fun putLibrary(key: String, rows: List<MediaItem>) {
        libraryEpisodes[key] = Entry(android.os.SystemClock.elapsedRealtime(), rows)
    }

    fun getTmdb(key: String): com.prism.player.core.server.MediaServerClient.CalendarScheduleBatch? {
        val now = android.os.SystemClock.elapsedRealtime()
        return tmdbSchedule[key]?.takeIf { now - it.savedAtMs < TTL_MS }?.data
    }

    fun putTmdb(key: String, result: com.prism.player.core.server.MediaServerClient.CalendarScheduleBatch) {
        tmdbSchedule[key] = Entry(android.os.SystemClock.elapsedRealtime(), result)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContinueWatchingScreen(
    calendarKey: String,
    calendarBaseUrl: String = "",
    resumeGrid: @Composable (List<MediaItem>) -> Unit,
    activeServer: com.prism.player.core.server.MediaServerConfig?,
    servers: List<com.prism.player.core.server.MediaServerConfig> = emptyList(),
    onOpenFavorite: (MediaItem, PosterOriginBounds?) -> Unit,
    serverResumeItems: List<MediaItem>,
    nextUpItems: List<MediaItem>,
    recentItems: List<RecentPlaybackItem>,
    watchStats: Map<String, DailyWatchStat>,
    heatmapWeeks: List<List<DailyWatchStat>>,
    onPlayMediaItem: (MediaItem, PlaybackSourceAnchor?) -> Unit,
    onRefreshContinueWatching: () -> Unit = {},
    onClearWatchStats: () -> Unit = {},

    enablePosterDiffusion: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val preferences = remember { context.getSharedPreferences("watch_sections", android.content.Context.MODE_PRIVATE) }
    val sectionKey = "section_${activeServer?.id ?: "local"}"
    val tabs = mapOf(0 to "追剧日历", 3 to "继续观看", 2 to "我的收藏", 4 to "观看统计")
    var section by remember(sectionKey) { mutableIntStateOf(preferences.getInt(sectionKey, 0).takeIf { it in tabs } ?: 0) }
    var showClearStatsConfirm by remember { androidx.compose.runtime.mutableStateOf(false) }
    var selectedStatsServer by remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var chosenId by remember(sectionKey) { androidx.compose.runtime.mutableStateOf(preferences.getString("show_$sectionKey", null)) }
    var showSubsSheet by remember { androidx.compose.runtime.mutableStateOf(false) }
    var bellScheduleTarget by remember(activeServer?.id) { androidx.compose.runtime.mutableStateOf<MediaItem?>(null) }
    var bellRefreshTick by remember { mutableIntStateOf(0) }
    val subsByServer by CalendarSubscriptionStore.subsByServer.collectAsState()
    androidx.compose.runtime.LaunchedEffect(activeServer?.id) {
        activeServer?.id?.let { CalendarSubscriptionStore.ensureLoaded(context, it) }
    }
    val subscribedEntries = remember(subsByServer, activeServer?.id) {
        activeServer?.id?.let { subsByServer[it] }.orEmpty()
    }
    val subscribedIds = remember(subscribedEntries) { subscribedEntries.map { it.seriesId }.toSet() }
    val subscribedItems = remember(subscribedEntries) {
        subscribedEntries.map { s ->
            MediaItem(
                id = s.seriesId,
                type = "Series",
                name = s.seriesName,
                seriesId = s.seriesId,
                seriesName = s.seriesName,
                seriesPoster = s.posterUrl,
                primaryUrl = s.posterUrl,
                serverId = s.serverId,
                year = s.year,
                seasonNumber = s.seasonNumber,
                providerIds = MediaProviderIds(tmdbId = s.tmdbId)
            )
        }
    }
    val followed = (subscribedItems + serverResumeItems + nextUpItems)
        .filter { !it.type.equals("Movie", true) && !it.seriesId.isNullOrBlank() && !com.prism.player.core.player.CalendarScheduleLogic.isSeriesEnded(it.seriesStatus) }
        .distinctBy { it.seriesId }
    val chosen = followed.firstOrNull { it.seriesId == chosenId }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pageList = androidx.compose.foundation.lazy.rememberLazyListState()
    fun choose(id: String?) {
        chosenId = id
        preferences.edit().putString("show_$sectionKey", id).apply()
    }
    val isDark = LocalIsDarkTheme.current
    val bg = MaterialTheme.colorScheme.background
    // 模块二：「观看」页同样使用海报色柔光弥散背景
    val ambient = rememberPosterAmbient(
        imageUrl = chosen?.seriesPoster?.takeIf { section == 0 && it.isNotBlank() } ?: serverResumeItems.firstOrNull()?.backdropUrl?.ifBlank { serverResumeItems.firstOrNull()?.primaryUrl }
            ?: recentItems.firstOrNull()?.source?.thumbnailUrl,
        enabled = enablePosterDiffusion && (serverResumeItems.isNotEmpty() || recentItems.isNotEmpty()),
        isDark = isDark
    )
    val ambientPalette = if (isDark || enablePosterDiffusion) ambient else AmbientPalette.DefaultLight
    val isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val cardSurface = when {
        isPureGlass && isDark -> Color(0xFF101625).copy(alpha = 0.42f)
        isPureGlass -> Color.White.copy(alpha = 0.44f)
        isDark -> Color(0xFF101625).copy(alpha = 0.56f)
        else -> Color.White.copy(alpha = 0.60f)
    }
    val cardRimBrush = remember(isDark, isPureGlass) {
        prismGlassRimBrush(isDark = isDark, isPureGlass = isPureGlass, topLeftAlpha = if (isDark) 0.22f else 0.24f)
    }
    val watchBgBackdrop = rememberLayerBackdrop()

    val today = LocalDate.now()
    val todayKey = today.toString()
    var selected by androidx.compose.runtime.saveable.rememberSaveable(activeServer?.id, todayKey) {
        androidx.compose.runtime.mutableStateOf(today.toEpochDay())
    }
    val date = LocalDate.ofEpochDay(selected)
    var expanded by remember(sectionKey) { androidx.compose.runtime.mutableStateOf(preferences.getBoolean("month_$sectionKey", true)) }
    val (winStartEpoch, winEndEpoch) = remember(todayKey) {
        com.prism.player.core.player.CalendarScheduleLogic.rollingCalendarWindow(today.toEpochDay(), daysBefore = 30L, daysAfter = 30L)
    }
    val windowStart = LocalDate.ofEpochDay(winStartEpoch)
    val windowEnd = LocalDate.ofEpochDay(winEndEpoch)
    val windowStartStr = windowStart.toString()
    val windowEndStr = windowEnd.toString()
    val fetchFrom = windowStart
    val fetchTo = windowEnd
    val anchor = if (expanded) date.withDayOfMonth(1) else date
    val first = anchor.minusDays(anchor.dayOfWeek.value - 1L)
    val days = if (expanded) ((anchor.lengthOfMonth() + anchor.dayOfWeek.value - 2) / 7 + 1) * 7 else 7
    fun step(delta: Long) {
        selected = (if (expanded) date.plusMonths(delta) else date.plusWeeks(delta)).toEpochDay()
    }
    val todayStat = watchStats[todayKey] ?: DailyWatchStat(dateKey = todayKey)

    val client = remember { com.prism.player.core.server.MediaServerClient() }
    var remote by remember(activeServer, section) { androidx.compose.runtime.mutableStateOf(emptyList<MediaItem>()) }
    var loading by remember(activeServer, section) { androidx.compose.runtime.mutableStateOf(section == 2 && activeServer != null) }
    var failed by remember(activeServer, section) { androidx.compose.runtime.mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(activeServer, section) {
        if (section != 2 || activeServer == null) return@LaunchedEffect
        try {
            remote = client.fetchWatchList(activeServer, section == 2)
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }
    val watchItems = when(section) {
        3 -> (serverResumeItems + nextUpItems).distinctBy { it.id }
        else -> remote
    }
    // 继续观看：支持按服务器分组视图（类 CapyPlayer / Entryway）与聚合视图切换，均支持下拉刷新与多服并行加载
    var groupByServer by remember {
        androidx.compose.runtime.mutableStateOf(preferences.getBoolean("continue_group_by_server", false))
    }
    val collapsedServerSections = remember { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    var multiServerResume by remember { androidx.compose.runtime.mutableStateOf<Map<String, List<MediaItem>>>(emptyMap()) }
    var loadingServerIds by remember { androidx.compose.runtime.mutableStateOf<Set<String>>(emptySet()) }
    var multiServerLoading by remember { androidx.compose.runtime.mutableStateOf(false) }
    var continueRefreshTick by remember { mutableIntStateOf(0) }
    var isContinueRefreshing by remember { androidx.compose.runtime.mutableStateOf(false) }
    val serversKey = remember(servers) { servers.joinToString(",") { "${it.id}:${it.effectiveBaseUrl()}" } }
    val serverNameById = remember(servers) { servers.associate { it.id to it.displayName } }
    androidx.compose.runtime.LaunchedEffect(section, serversKey, serverResumeItems, continueRefreshTick) {
        if (section != 3 || servers.isEmpty()) return@LaunchedEffect
        val seeded = multiServerResume.toMutableMap()
        if (activeServer != null) {
            seeded[activeServer.id] = serverResumeItems
            multiServerResume = seeded.toMap()
        }
        multiServerLoading = true
        val toFetch = servers.filter { srv ->
            continueRefreshTick > 0 || srv.id != activeServer?.id || serverResumeItems.isEmpty()
        }
        loadingServerIds = toFetch.map { it.id }.toSet()
        try {
            val fetched = coroutineScope {
                servers.map { srv ->
                    async {
                        val items = if (continueRefreshTick == 0 && srv.id == activeServer?.id && serverResumeItems.isNotEmpty()) {
                            serverResumeItems
                        } else {
                            runCatching { client.fetchResumeItems(srv) }
                                .getOrElse { if (srv.id == activeServer?.id) serverResumeItems else multiServerResume[srv.id].orEmpty() }
                        }
                        srv.id to items
                    }
                }.awaitAll().toMap()
            }
            multiServerResume = fetched
        } finally {
            loadingServerIds = emptySet()
            multiServerLoading = false
            if (isContinueRefreshing) {
                kotlinx.coroutines.delay(250L)
                isContinueRefreshing = false
            }
        }
    }
    val aggregatedContinueItems = remember(servers, multiServerResume, activeServer?.id, serverResumeItems, nextUpItems) {
        val merged = mutableListOf<MediaItem>()
        if (activeServer != null) {
            merged += multiServerResume[activeServer.id].orEmpty().ifEmpty { serverResumeItems }
        }
        servers.forEach { srv ->
            if (srv.id != activeServer?.id) {
                merged += multiServerResume[srv.id].orEmpty()
            }
        }
        if (merged.isEmpty()) {
            merged += serverResumeItems
            merged += nextUpItems
        }
        merged.distinctBy { "${it.serverId}|${it.id}" }
    }
    var calendarFilterMode by remember(sectionKey) {
        mutableIntStateOf(preferences.getInt("cal_filter_$sectionKey", 0).coerceIn(0, 2))
    }
    var calendarAllServers by remember {
        androidx.compose.runtime.mutableStateOf(preferences.getBoolean("cal_all_servers", false))
    }
    var isCalendarRefreshing by remember { androidx.compose.runtime.mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var silentRefreshTick by remember { mutableIntStateOf(0) }
    val activeServerId = activeServer?.id
    val libCacheKey = if (calendarAllServers && servers.size > 1) {
        "ALL:$serversKey|$fetchFrom|$fetchTo"
    } else {
        "${activeServerId ?: "none"}|$fetchFrom|$fetchTo"
    }
    androidx.compose.runtime.LaunchedEffect(section, activeServerId, libCacheKey) {
        if (section == 0 && activeServerId != null && WatchCalendarCache.isStale(activeServerId, libCacheKey)) {
            silentRefreshTick++
        }
    }
    var calendarFailed by remember(activeServerId, fetchFrom, retry, calendarAllServers) { androidx.compose.runtime.mutableStateOf(false) }
    val calendarItems by androidx.compose.runtime.produceState<List<MediaItem>?>(
        initialValue = if (retry == 0) WatchCalendarCache.getLibrary(libCacheKey) else null,
        activeServerId, fetchFrom, retry, silentRefreshTick, section, calendarAllServers, serversKey
    ) {
        if (section != 0) return@produceState
        val targetServers = if (calendarAllServers && servers.isNotEmpty()) servers else listOfNotNull(activeServer)
        if (targetServers.isEmpty()) {
            value = emptyList()
            isCalendarRefreshing = false
            return@produceState
        }
        val cached = if (retry == 0 && silentRefreshTick == 0) WatchCalendarCache.getLibrary(libCacheKey) else null
        if (cached != null) {
            value = cached
            isCalendarRefreshing = false
            return@produceState
        }
        if (retry > 0) value = null
        value = try {
            val fetched = coroutineScope {
                targetServers.map { srv ->
                    async {
                        runCatching { client.fetchWeeklyEpisodes(srv, fetchFrom.toString(), fetchTo.toString()) }
                            .getOrDefault(emptyList())
                    }
                }.awaitAll().flatten()
            }
            WatchCalendarCache.putLibrary(libCacheKey, fetched)
            fetched
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) {
            calendarFailed = true
            value ?: emptyList()
        } finally {
            isCalendarRefreshing = false
        }
    }

    // 拉取当前服务器所有连载中的剧集（同时覆盖电视剧与动漫），按服务器缓存 2 分钟并在切回时自动后台刷新
    val continuingShows by androidx.compose.runtime.produceState(
        initialValue = if (retry == 0 && activeServerId != null) WatchCalendarCache.getContinuing(activeServerId).orEmpty() else emptyList(),
        activeServerId, retry, silentRefreshTick, section
    ) {
        if (section != 0) return@produceState
        if (activeServer == null || activeServerId == null) {
            value = emptyList()
            return@produceState
        }
        val cached = if (retry == 0 && silentRefreshTick == 0) WatchCalendarCache.getContinuing(activeServerId) else null
        if (cached != null) {
            value = cached
            return@produceState
        }
        if (retry > 0) value = emptyList()
        val fetched = runCatching { client.fetchContinuingSeries(activeServer, limit = 24) }.getOrDefault(value)
        WatchCalendarCache.putContinuing(activeServerId, fetched)
        value = fetched
    }

    val trackedShows = remember(subscribedItems, continuingShows, followed) {
        (subscribedItems + continuingShows + followed)
            .filter { !it.type.equals("Movie", true) && !com.prism.player.core.player.CalendarScheduleLogic.isSeriesEnded(it.seriesStatus) }
            .distinctBy { it.seriesId }
            .take(36)
    }
    val subscribedKey = remember(subscribedEntries) { subscribedEntries.map { it.seriesId }.sorted().joinToString(",") }
    val trackedKey = remember(trackedShows, subscribedKey) {
        trackedShows.mapNotNull { it.seriesId }.sorted().joinToString(",") + "|sub:$subscribedKey"
    }
    val tmdbCacheKey = "${activeServerId ?: "none"}|$windowStartStr|$windowEndStr|${calendarKey.hashCode()}|${calendarBaseUrl.trim().hashCode()}|$trackedKey"
    var calendarHint by remember(activeServerId) { androidx.compose.runtime.mutableStateOf("") }
    val emptyBatch = remember {
        com.prism.player.core.server.MediaServerClient.CalendarScheduleBatch(emptyList(), 0, emptySet())
    }
    val tmdbBatch by androidx.compose.runtime.produceState(
        initialValue = if (retry == 0) WatchCalendarCache.getTmdb(tmdbCacheKey) ?: emptyBatch else emptyBatch,
        activeServerId, windowStartStr, windowEndStr, retry, calendarKey, calendarBaseUrl, trackedKey, section
    ) {
        if (section != 0) return@produceState
        if (calendarKey.isBlank() || trackedShows.isEmpty() || activeServer == null) {
            value = emptyBatch
            calendarHint = when {
                calendarKey.isBlank() -> "未配置 TMDB 密钥，仅显示媒体库排期"
                trackedShows.isEmpty() -> "暂无正在追看或连载的剧集"
                else -> ""
            }
            return@produceState
        }
        val cached = if (retry == 0) WatchCalendarCache.getTmdb(tmdbCacheKey) else null
        if (cached != null) {
            value = cached
            calendarHint = if (cached.matchedCount == 0) {
                "TMDB 暂未匹配到连载剧（已优先直连 api.tmdb.org，点按重试）"
            } else {
                "近两月排期（已过滤完结剧）· TMDB 已匹配 ${cached.matchedCount} 部"
            }
            return@produceState
        }
        // 切换服务器或强制刷新时立即清空旧服务器的排期，避免串台残留
        value = emptyBatch
        calendarHint = "正在直连查询近两月 TMDB 排期…"
        kotlinx.coroutines.delay(150)
        val result = client.calendarSchedule(
            activeServer,
            trackedShows,
            calendarKey.trim(),
            windowStartStr,
            windowEndStr,
            tmdbBaseUrl = calendarBaseUrl
        )
        WatchCalendarCache.putTmdb(tmdbCacheKey, result)
        value = result
        calendarHint = if (result.matchedCount == 0) {
            "TMDB 暂未匹配到连载剧（已优先直连 api.tmdb.org，点按重试）"
        } else {
            "近两月排期（已过滤完结剧）· TMDB 已匹配 ${result.matchedCount} 部"
        }
    }
    val upcoming = tmdbBatch.episodes
    val endedSeriesIds = tmdbBatch.endedSeriesIds
    // 顶部筛选海报条：优先展示未完结的在追剧集 + 连载中电视剧/动漫 + 近两月已入库剧集，并与筛选胶囊同步联动
    val inLibrarySeriesIds = remember(calendarItems, serverResumeItems, nextUpItems, activeServerId, calendarAllServers) {
        (calendarItems.orEmpty() + serverResumeItems + nextUpItems)
            .filter { !it.type.equals("Movie", true) }
            .filter { calendarAllServers || activeServerId == null || it.serverId.isBlank() || it.serverId == activeServerId }
            .filter { !it.isMissingEpisode }
            .mapNotNull { it.seriesId ?: it.id.takeIf { _ -> it.type.equals("Series", true) } }
            .toSet()
    }
    val calendarBaseRows = remember(calendarItems, serverResumeItems, nextUpItems, upcoming, activeServerId, endedSeriesIds, windowStartStr, windowEndStr, calendarAllServers) {
        (calendarItems.orEmpty() + serverResumeItems + nextUpItems + upcoming)
            .filter { !it.type.equals("Movie", true) }
            .filter { calendarAllServers || activeServerId == null || it.serverId.isBlank() || it.serverId == activeServerId }
            .filter {
                val sid = it.seriesId ?: it.id
                sid !in endedSeriesIds && !com.prism.player.core.player.CalendarScheduleLogic.isSeriesEnded(it.seriesStatus)
            }
            .filter { ep ->
                val d = ep.premiereDate?.take(10).orEmpty()
                d.length >= 10 && d in windowStartStr..windowEndStr && runCatching { LocalDate.parse(d) }.isSuccess
            }
            .sortedBy { it.isMissingEpisode }
            .distinctBy {
                if (it.seriesId == null || it.episodeNumber == null) "${it.serverId}:${it.id}"
                else "${it.seriesId}:${it.seasonNumber}:${it.episodeNumber}"
            }
            .filter { it.type.equals("Episode", true) }
    }
    val calendarRows = remember(calendarBaseRows, calendarFilterMode, subscribedIds) {
        val filtered = when (calendarFilterMode) {
            1 -> calendarBaseRows.filter { (it.seriesId ?: it.id) in subscribedIds }
            2 -> calendarBaseRows.filter { !it.isMissingEpisode }
            else -> calendarBaseRows
        }
        filtered.sortedWith(compareBy({ it.seriesName ?: it.name }, { it.episodeNumber }))
    }
    val upcomingAirDateBySeries = remember(calendarBaseRows, todayKey) {
        calendarBaseRows
            .filter { it.premiereDate?.take(10).orEmpty() >= todayKey }
            .groupBy { it.seriesId ?: it.id }
            .mapValues { (_, eps) -> eps.mapNotNull { it.premiereDate?.take(10) }.minOrNull() }
    }
    val recentPastAirDateBySeries = remember(calendarBaseRows, todayKey) {
        calendarBaseRows
            .filter { it.premiereDate?.take(10).orEmpty() < todayKey }
            .groupBy { it.seriesId ?: it.id }
            .mapValues { (_, eps) -> eps.mapNotNull { it.premiereDate?.take(10) }.maxOrNull() }
    }
    val continuingSeriesIds = remember(continuingShows) {
        continuingShows.mapNotNull { it.seriesId }.toSet()
    }
    val calendarShows = remember(
        subscribedItems, continuingShows, calendarItems, followed, activeServerId,
        endedSeriesIds, calendarAllServers, calendarFilterMode, subscribedIds,
        inLibrarySeriesIds, continuingSeriesIds, upcomingAirDateBySeries, recentPastAirDateBySeries
    ) {
        val fromLib = calendarItems.orEmpty()
            .filter { !it.type.equals("Movie", true) && !it.seriesId.isNullOrBlank() && (calendarAllServers || activeServerId == null || it.serverId.isBlank() || it.serverId == activeServerId) }
            .distinctBy { it.seriesId }
        val pool = (subscribedItems + continuingShows + fromLib + followed)
            .filter { !it.type.equals("Movie", true) }
            .filter { calendarAllServers || activeServerId == null || it.serverId.isBlank() || it.serverId == activeServerId }
            .filter { !it.seriesId.isNullOrBlank() }
            .distinctBy { it.seriesId }
        val byId = pool.associateBy { it.seriesId!! }
        val orderedIds = com.prism.player.core.player.CalendarFilterLogic.selectAndSortShowIds(
            candidates = pool.map { s ->
                val sid = s.seriesId!!
                com.prism.player.core.player.CalendarFilterLogic.CalendarShowCandidate(
                    seriesId = sid,
                    itemType = s.type,
                    isEnded = sid in endedSeriesIds || com.prism.player.core.player.CalendarScheduleLogic.isSeriesEnded(s.seriesStatus),
                    isSubscribed = sid in subscribedIds,
                    isContinuing = sid in continuingSeriesIds,
                    isInLibrary = sid in inLibrarySeriesIds,
                    nextUpcomingAirDate = upcomingAirDateBySeries[sid],
                    latestPastAirDate = recentPastAirDateBySeries[sid]
                )
            },
            filterMode = calendarFilterMode
        )
        orderedIds.mapNotNull { byId[it] }.take(30)
    }
    val validChosenId = remember(chosenId, calendarShows) {
        com.prism.player.core.player.CalendarFilterLogic.resolveSelectedShowId(
            currentSelectedId = chosenId,
            visibleShowIds = calendarShows.mapNotNull { it.seriesId }.toSet()
        )
    }
    androidx.compose.runtime.LaunchedEffect(calendarItems, chosenId, validChosenId) {
        if (calendarItems != null && chosenId != null && validChosenId == null) {
            choose(null)
        }
    }
    val selectedShow = calendarShows.firstOrNull { it.seriesId == validChosenId }
    val detail by androidx.compose.runtime.key(sectionKey, selectedShow?.seriesId, section) {
        androidx.compose.runtime.produceState<MediaItem?>(null) {
            val id = selectedShow?.seriesId ?: return@produceState
            if (section == 0 && activeServer != null) {
                try { value = client.fetchItemDetail(activeServer, id) }
                catch (e: kotlinx.coroutines.CancellationException) { throw e }
                catch (_: Exception) { value = null }
            }
        }
    }
    val behindCountBySeries = remember(calendarRows) {
        calendarRows
            .groupBy { it.seriesId ?: it.id }
            .mapValues { (_, eps) ->
                CalendarIndicatorLogic.countBehindEpisodes(eps.map { it.isMissingEpisode to it.isPlayed })
            }
    }
    val byDay = remember(calendarRows, selectedShow) {
        calendarRows.filter { selectedShow == null || it.seriesId == selectedShow.seriesId }.groupBy { it.premiereDate?.take(10) }
    }
    val dayItems = byDay[date.toString()].orEmpty()
    val dayGroups = remember(dayItems) {
        dayItems.groupBy { it.seriesId ?: it.id }.entries.map { (k, eps) ->
            k to eps.sortedWith(compareBy({ it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 }))
        }
    }
    val expandedDayGroups = remember(date) { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }
    val allKnownShowsBySeriesId = remember(calendarShows, trackedShows, serverResumeItems, nextUpItems, calendarItems) {
        buildMap<String, MediaItem> {
            (calendarShows + trackedShows + serverResumeItems + nextUpItems + calendarItems.orEmpty()).forEach { item ->
                val sid = item.seriesId ?: item.id.takeIf { item.type.equals("Series", true) } ?: return@forEach
                val prev = this[sid]
                if (prev == null || (prev.seriesPoster.isBlank() && item.seriesPoster.isNotBlank()) ||
                    (prev.primaryUrl.isBlank() && item.primaryUrl.isNotBlank())
                ) {
                    this[sid] = item
                }
            }
        }
    }
    val upcomingGroups = remember(calendarRows, todayKey, selectedShow) {
        calendarRows
            .filter { ep -> ep.premiereDate.orEmpty().take(10) > todayKey }
            .groupBy { it.seriesId ?: it.id }
            .entries
            .map { (_, eps) ->
                val sortedEps = eps.sortedWith(compareBy({ it.premiereDate.orEmpty().take(10) }, { it.seasonNumber ?: 0 }, { it.episodeNumber ?: 0 }))
                val firstDate = sortedEps.first().premiereDate!!.take(10)
                val sameDayEps = sortedEps.filter { it.premiereDate.orEmpty().take(10) == firstDate }
                firstDate to sameDayEps
            }
            .sortedWith(
                compareByDescending<Pair<String, List<MediaItem>>> { selectedShow != null && it.second.first().seriesId == selectedShow.seriesId }
                    .thenBy { it.first }
            )
    }

    val activeDaysCount = remember(heatmapWeeks) {
        heatmapWeeks.flatten().count { it.durationSec > 0L || it.itemIds.isNotEmpty() }
    }
    val totalMinutes98 = remember(heatmapWeeks) {
        heatmapWeeks.flatten().sumOf { it.durationSec } / 60L
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 独立背景采样层（绝不包裹 LazyColumn）
        Box(modifier = Modifier.fillMaxSize().glassSource(watchBgBackdrop)) {
            AmbientDiffusionBackground(palette = ambientPalette, isDark = isDark)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                listOf(bg.copy(alpha = .18f), bg.copy(alpha = .52f), bg.copy(alpha = .84f)))))
        }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        var open by remember { androidx.compose.runtime.mutableStateOf(false) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box {
                val menuChevronRotation by animateFloatAsState(
                    targetValue = if (open) 180f else 0f,
                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 420f),
                    label = "watchMenuChevron"
                )
                LiquidGlassCapsuleButton(onClick = { open = !open }, backdrop = watchBgBackdrop) {
                    Row(
                        modifier = Modifier.padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(tabs.getValue(section), color = textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (open) "收起菜单" else "展开菜单",
                            tint = textPrimary.copy(alpha = 0.82f),
                            modifier = Modifier.size(22.dp).graphicsLayer { rotationZ = menuChevronRotation }
                        )
                    }
                }
                LiquidGlassAnchoredMenuPopup(open, { open = false }, backdrop = watchBgBackdrop,
                    offset = androidx.compose.ui.unit.IntOffset(0, with(androidx.compose.ui.platform.LocalDensity.current) { 50.dp.roundToPx() })) {
                    tabs.forEach { (index, label) ->
                        Text(label, Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)
                            .clip(CircleShape).background(if (index == section) textPrimary.copy(alpha = if (isDark) 0.16f else 0.08f) else Color.Transparent)
                            .liquidMenuRow {
                                section = index
                                preferences.edit().putInt(sectionKey, index).apply()
                                open = false
                            }.padding(horizontal = 16.dp, vertical = 12.dp),
                            color = textPrimary, fontWeight = if (index == section) FontWeight.SemiBold else FontWeight.Normal, fontSize = 15.sp)
                    }
                }
            }

            if (section == 3 && servers.isNotEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (groupByServer && servers.size > 1) {
                        val allCollapsed = servers.all { collapsedServerSections[it.id] == true }
                        LiquidGlassCapsuleButton(
                            onClick = {
                                val nextCollapsed = !allCollapsed
                                servers.forEach { collapsedServerSections[it.id] = nextCollapsed }
                            },
                            backdrop = watchBgBackdrop
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
                                Icon(
                                    imageVector = if (allCollapsed) Icons.Rounded.UnfoldMore else Icons.Rounded.UnfoldLess,
                                    contentDescription = if (allCollapsed) "全部展开" else "全部折叠",
                                    tint = textPrimary.copy(alpha = 0.86f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    LiquidGlassCapsuleButton(
                        onClick = {
                            groupByServer = !groupByServer
                            preferences.edit().putBoolean("continue_group_by_server", groupByServer).apply()
                        },
                        backdrop = watchBgBackdrop
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (groupByServer) Icons.Rounded.Dns else Icons.Rounded.GridView,
                                contentDescription = null,
                                tint = if (groupByServer) textPrimary else textPrimary.copy(alpha = 0.78f),
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (groupByServer) "按服务器" else "聚合视图",
                                color = textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            } else if (section == 4) {
                LiquidGlassCapsuleButton(
                    onClick = { showClearStatsConfirm = true },
                    backdrop = watchBgBackdrop
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "清空统计",
                            tint = textPrimary.copy(alpha = 0.88f),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "清空统计",
                            color = textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        if (section == 3) {
            val continueAdaptive = com.prism.player.ui.theme.rememberPrismAdaptiveInfo()
            PullToRefreshBox(
                isRefreshing = isContinueRefreshing,
                onRefresh = {
                    isContinueRefreshing = true
                    onRefreshContinueWatching()
                    continueRefreshTick++
                },
                modifier = Modifier.fillMaxSize()
            ) {
                if (groupByServer && servers.isNotEmpty()) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 108.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        servers.forEach { srv ->
                            val srvItems = multiServerResume[srv.id].orEmpty()
                            val isCollapsed = collapsedServerSections[srv.id] == true
                            val isCurrent = srv.id == activeServer?.id
                            val isSrvLoading = srv.id in loadingServerIds
                            item(key = "srv_section_${srv.id}") {
                                val chevronRot by animateFloatAsState(
                                    targetValue = if (isCollapsed) -90f else 0f,
                                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 420f),
                                    label = "srvChevron_${srv.id}"
                                )
                                Column(modifier = Modifier.fillMaxWidth().animateItem()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { collapsedServerSections[srv.id] = !isCollapsed }
                                            .padding(horizontal = 4.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    if (isCurrent) textPrimary.copy(alpha = if (isDark) 0.18f else 0.10f)
                                                    else if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (srv.serverIcon.isNotBlank()) {
                                                AsyncImage(
                                                    model = srv.serverIcon,
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Text(
                                                    text = srv.displayName.take(1).uppercase(),
                                                    color = textPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${srv.displayName} (${srvItems.size})",
                                            color = textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isSrvLoading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(14.dp),
                                                strokeWidth = 1.8.dp,
                                                color = textSecondary
                                            )
                                            Text("加载中…", color = textSecondary, fontSize = 11.5.sp)
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = if (isCollapsed) "展开" else "收起",
                                            tint = textSecondary,
                                            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = chevronRot }
                                        )
                                    }
                                    AnimatedVisibility(
                                        visible = !isCollapsed,
                                        enter = expandVertically(
                                            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.86f, stiffness = 420f)
                                        ) + fadeIn(androidx.compose.animation.core.tween(200)),
                                        exit = shrinkVertically(
                                            animationSpec = androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutSlowInEasing)
                                        ) + fadeOut(androidx.compose.animation.core.tween(150))
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (srvItems.isEmpty()) {
                                                Text(
                                                    text = if (isSrvLoading) "正在获取记录…" else "暂无继续观看记录",
                                                    color = textSecondary.copy(alpha = 0.72f),
                                                    fontSize = 12.sp,
                                                    modifier = Modifier.padding(start = 40.dp, bottom = 8.dp)
                                                )
                                            } else if (continueAdaptive.useSplitPane) {
                                                srvItems.chunked(2).forEach { rowItems ->
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                                    ) {
                                                        rowItems.forEach { item ->
                                                            Box(modifier = Modifier.weight(1f)) {
                                                                CompactContinueWatchingRow(
                                                                    item = item,
                                                                    serverLabel = null,
                                                                    isDark = isDark,
                                                                    textPrimary = textPrimary,
                                                                    textSecondary = textSecondary,
                                                                    onClick = { anchor -> onPlayMediaItem(item, anchor) }
                                                                )
                                                            }
                                                        }
                                                        if (rowItems.size < 2) Spacer(modifier = Modifier.weight(1f))
                                                    }
                                                }
                                            } else {
                                                srvItems.forEach { item ->
                                                    CompactContinueWatchingRow(
                                                        item = item,
                                                        serverLabel = null,
                                                        isDark = isDark,
                                                        textPrimary = textPrimary,
                                                        textSecondary = textSecondary,
                                                        onClick = { anchor -> onPlayMediaItem(item, anchor) }
                                                    )
                                                }
                                            }
                                            HorizontalDivider(
                                                modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                                                color = textPrimary.copy(alpha = if (isDark) 0.08f else 0.06f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val localOnly = remember(recentItems) { recentItems.filter { it.source.serverId == null } }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 108.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (multiServerLoading && loadingServerIds.isNotEmpty()) {
                            item(key = "agg_loading") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(13.dp),
                                        strokeWidth = 1.8.dp,
                                        color = textSecondary
                                    )
                                    Text(
                                        text = "正在同步其他服务器记录…",
                                        color = textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                        if (aggregatedContinueItems.isEmpty() && localOnly.isEmpty() && !multiServerLoading) {
                            item(key = "agg_empty") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("暂无继续观看记录", color = textSecondary, fontSize = 14.sp)
                                }
                            }
                        }
                        if (continueAdaptive.useSplitPane) {
                            items(aggregatedContinueItems.chunked(2), key = { row -> "agg_row_" + row.joinToString("_") { "${it.serverId}_${it.id}" } }) { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    rowItems.forEach { item ->
                                        Box(modifier = Modifier.weight(1f)) {
                                            CompactContinueWatchingRow(
                                                item = item,
                                                serverLabel = serverNameById[item.serverId],
                                                isDark = isDark,
                                                textPrimary = textPrimary,
                                                textSecondary = textSecondary,
                                                onClick = { anchor -> onPlayMediaItem(item, anchor) }
                                            )
                                        }
                                    }
                                    if (rowItems.size < 2) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        } else {
                            items(aggregatedContinueItems, key = { "agg_${it.serverId}_${it.id}" }) { item ->
                                CompactContinueWatchingRow(
                                    item = item,
                                    serverLabel = serverNameById[item.serverId],
                                    isDark = isDark,
                                    textPrimary = textPrimary,
                                    textSecondary = textSecondary,
                                    onClick = { anchor -> onPlayMediaItem(item, anchor) }
                                )
                            }
                        }
                        if (localOnly.isNotEmpty()) {
                            item(key = "agg_local_hdr") {
                                Text(
                                    "本地播放记录",
                                    color = textSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp)
                                )
                            }
                            items(localOnly, key = { "local_${it.source.uri}_${it.timestampMs}" }) { local ->
                                val pct = if (local.durationMs > 0L) (local.lastPositionMs * 100f / local.durationMs).coerceIn(0f, 100f) else 0f
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onPlayMediaItem(MediaItem(id = local.source.uri, type = "Movie", name = local.source.displayName), null) }
                                        .padding(horizontal = 4.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(126.dp)
                                            .aspectRatio(16f / 9f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isDark) Color(0xFF151C2C) else Color(0xFFE2E8F0))
                                    ) {
                                        if (!local.source.thumbnailUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = local.source.thumbnailUrl,
                                                contentDescription = local.source.displayName,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        if (pct > 0f) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .fillMaxWidth()
                                                    .height(3.dp)
                                                    .background(Color.Black.copy(alpha = 0.45f))
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(pct / 100f)
                                                        .height(3.dp)
                                                        .background(Color.White.copy(alpha = 0.94f))
                                                )
                                            }
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(local.source.displayName, color = textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("本地 · ${formatDuration(local.lastPositionMs)} / ${formatDuration(local.durationMs)}", color = textSecondary, fontSize = 12.sp, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else PullToRefreshBox(
            isRefreshing = isCalendarRefreshing && section == 0,
            onRefresh = {
                if (section == 0) {
                    isCalendarRefreshing = true
                    retry++
                }
            },
            modifier = Modifier.fillMaxSize()
        ) {
        val watchAdaptive = com.prism.player.ui.theme.rememberPrismAdaptiveInfo()
        LazyColumn(
            state = pageList.also { list ->
                androidx.compose.runtime.LaunchedEffect(section) { list.scrollToItem(0) }
            },
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        if (section == 0) {
        item(key = "calendar_filter_bar") {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(0 to "全部", 1 to "已订阅", 2 to "已入库").forEach { (mode, label) ->
                    val active = calendarFilterMode == mode
                    val pillBg by androidx.compose.animation.animateColorAsState(
                        targetValue = if (active) (if (isDark) Color.White else Color(0xFF18181B))
                        else if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f),
                        animationSpec = androidx.compose.animation.core.tween(220),
                        label = "calFilterPillBg"
                    )
                    val pillFg by androidx.compose.animation.animateColorAsState(
                        targetValue = if (active) (if (isDark) Color(0xFF0F172A) else Color.White) else textPrimary.copy(alpha = 0.85f),
                        animationSpec = androidx.compose.animation.core.tween(220),
                        label = "calFilterPillFg"
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(pillBg)
                            .clickable {
                                calendarFilterMode = mode
                                preferences.edit().putInt("cal_filter_$sectionKey", mode).apply()
                            }
                            .padding(horizontal = 13.dp, vertical = 6.dp)
                    ) {
                        Text(
                            label,
                            color = pillFg,
                            fontSize = 12.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
                if (servers.size > 1) {
                    val srvPillBg by androidx.compose.animation.animateColorAsState(
                        targetValue = if (calendarAllServers) (if (isDark) Color.White.copy(alpha = 0.18f) else Color(0xFF18181B).copy(alpha = 0.10f))
                        else if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f),
                        animationSpec = androidx.compose.animation.core.tween(220),
                        label = "calAllSrvBg"
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(srvPillBg)
                            .border(
                                0.6.dp,
                                if (calendarAllServers) textPrimary.copy(alpha = 0.36f) else Color.Transparent,
                                CircleShape
                            )
                            .clickable {
                                calendarAllServers = !calendarAllServers
                                preferences.edit().putBoolean("cal_all_servers", calendarAllServers).apply()
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            if (calendarAllServers) "跨服聚合" else "仅当前服",
                            color = if (calendarAllServers) textPrimary else textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                // 海报行第一张卡已提供管理入口，平板分栏或选中单剧/列表为空时直接在筛选栏提供管理订阅入口。
                if (watchAdaptive.useSplitPane || calendarShows.isEmpty() || selectedShow != null) Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f))
                        .clickable { showSubsSheet = true }
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = "管理订阅", tint = textPrimary, modifier = Modifier.size(13.dp))
                    Text("管理订阅", color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        if (!watchAdaptive.useSplitPane && calendarShows.isNotEmpty()) item {
            val accent = textPrimary
            val posters = androidx.compose.foundation.lazy.rememberLazyListState()
            androidx.compose.runtime.LaunchedEffect(selectedShow?.seriesId) {
                val index = calendarShows.indexOfFirst { it.seriesId == selectedShow?.seriesId } + 1
                if (posters.layoutInfo.visibleItemsInfo.none { it.index == index }) posters.scrollToItem(index)
            }
            androidx.compose.foundation.lazy.LazyRow(state = posters, horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                item {
                    LiquidGlassCapsuleButton(
                        onClick = {
                            if (selectedShow == null) showSubsSheet = true else choose(null)
                        },
                        backdrop = watchBgBackdrop,
                        shape = RoundedCornerShape(16.dp),
                        borderAlpha = if (selectedShow == null) .48f else .34f
                    ) {
                        Column(
                            modifier = Modifier
                                .size(68.dp, 62.dp)
                                .then(
                                    if (selectedShow != null) Modifier.border(
                                        1.2.dp,
                                        textPrimary.copy(alpha = .58f),
                                        RoundedCornerShape(16.dp)
                                    ) else Modifier
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (selectedShow == null) Icons.Rounded.Tune else Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = if (selectedShow == null) "管理订阅" else "返回全部剧集",
                                tint = textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = if (selectedShow == null) "管理订阅" else "全部剧集",
                                color = textPrimary,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                            Text(
                                text = if (selectedShow == null) "已订 ${subscribedIds.size}" else "取消筛选",
                                color = textSecondary,
                                fontSize = 9.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
                items(calendarShows, key = { it.seriesId!! }) { show ->
                    val shape = RoundedCornerShape(11.dp)
                    val isSub = show.seriesId in subscribedIds
                    val borderColor by androidx.compose.animation.animateColorAsState(
                        targetValue = if (selectedShow == show) accent else Color.Transparent,
                        animationSpec = androidx.compose.animation.core.tween(200),
                        label = "calShowBorder"
                    )
                    Box(Modifier.animateItem().size(42.dp, 62.dp).clip(shape).background(cardSurface)
                        .border(2.dp, borderColor, shape)
                        .clickable { choose(show.seriesId) }, contentAlignment = Alignment.Center) {
                        val stripCandidates = remember(show.seriesPoster, show.primaryUrl, show.backdropUrl) {
                            com.prism.player.core.player.CalendarPosterLogic.resolvePosterCandidates(
                                epSeriesPoster = show.seriesPoster,
                                epPrimaryUrl = show.primaryUrl,
                                epBackdropUrl = show.backdropUrl,
                                showSeriesPoster = "",
                                showPrimaryUrl = "",
                                showBackdropUrl = ""
                            )
                        }
                        CalendarPosterThumb(
                            candidates = stripCandidates,
                            title = show.seriesName ?: show.name,
                            modifier = Modifier.fillMaxSize().padding(2.dp).clip(shape),
                            cornerRadius = 9.dp,
                            placeholderBg = cardSurface,
                            placeholderFg = textSecondary,
                            fallbackChars = 2,
                            fallbackFontSize = 12.sp
                        )
                        if (isSub) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A))
                            )
                        }
                    }
                }
            }
        }
        item(key = "calendar_selected_show_header") {
            androidx.compose.animation.AnimatedContent(
                targetState = selectedShow,
                transitionSpec = {
                    (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(240)) +
                        androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(260))) togetherWith
                        (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(180)) +
                            androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(220)))
                },
                label = "calendarSelectedShowHeader"
            ) { show ->
                if (show != null) {
                    val info = detail
                    val heroUrl = info?.primaryUrl?.takeIf { it.isNotBlank() } ?: show.seriesPoster.ifBlank { show.primaryUrl }
                    var heroPosterBounds by remember(show.seriesId) { mutableStateOf<Rect?>(null) }
                    Row(
                        Modifier.fillMaxWidth().clickable(enabled = info != null) {
                            info?.let { target ->
                                val origin = heroPosterBounds?.let {
                                    PosterOriginBounds.fromRect(it, cornerRadiusDp = 14f, imageUrl = heroUrl, scopeKey = "cal_hero_${target.id}", transitionStyle = DetailTransitionStyle.IN_PLACE_EXPAND)
                                }
                                onOpenFavorite(target, origin)
                            }
                        },
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = heroUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(88.dp, 132.dp)
                                .onGloballyPositioned { if (it.isAttached) heroPosterBounds = it.boundsInWindow() }
                                .clip(RoundedCornerShape(14.dp))
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                info?.name ?: show.seriesName ?: show.name,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold,
                                color = textPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                listOfNotNull(
                                    show.seasonNumber?.let { "第 $it 季" },
                                    info?.year?.toString(),
                                    info?.rating?.let { "评分 %.1f".format(it) }
                                ).joinToString("  ·  "),
                                color = textSecondary,
                                fontSize = 13.sp
                            )
                            Text(
                                info?.overview?.takeIf { it.isNotBlank() } ?: show.name,
                                color = textSecondary,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        if (watchAdaptive.useSplitPane) {
            item(key = "calendar_tablet_split") {
                val accent = if (isDark) Color(0xFFFF9085) else Color(0xFFB43143)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier
                            .width(390.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(cardSurface.copy(alpha = if (isDark) 0.58f else 0.72f))
                            .border(0.6.dp, cardRimBrush, RoundedCornerShape(22.dp))
                            .padding(14.dp)
                    ) {
            val accent = if (isDark) Color(0xFFFF9085) else Color(0xFFB43143)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (expanded) "本月追剧" else "本周追剧", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = textPrimary)
                LiquidGlassCapsuleButton(onClick = { selected = today.toEpochDay() }, backdrop = watchBgBackdrop) {
                    Text("今天", Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = textPrimary, fontSize = 13.sp)
                }
                Spacer(Modifier.width(8.dp))
                val calModeChevron by animateFloatAsState(
                    targetValue = if (expanded) 180f else 0f,
                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 420f),
                    label = "calModeChevron"
                )
                LiquidGlassCapsuleButton(onClick = {
                    expanded = !expanded
                    preferences.edit().putBoolean("month_$sectionKey", expanded).apply()
                }, backdrop = watchBgBackdrop) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(if (expanded) "周历" else "月历", color = textPrimary, fontSize = 13.sp)
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = textPrimary.copy(alpha = 0.82f),
                            modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = calModeChevron }
                        )
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 8.dp)
                .pointerInput(first, days, selected) {
                    var distance = 0f
                    detectHorizontalDragGestures(onDragStart = { distance = 0f }, onDragEnd = {
                        if (kotlin.math.abs(distance) > 48.dp.toPx()) step(if (distance < 0) 1L else -1L)
                    }) { change, dx -> change.consume(); distance += dx }
                }.animateContentSize().padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("‹", Modifier.clickable { step(-1) }.padding(horizontal = 16.dp, vertical = 6.dp), color = textPrimary, fontSize = 22.sp)
                    Text("${date.year} 年 ${date.monthValue} 月", Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        fontSize = 19.sp, fontWeight = FontWeight.Bold, color = textPrimary)
                    Text("›", Modifier.clickable { step(1) }.padding(horizontal = 16.dp, vertical = 6.dp), color = textPrimary, fontSize = 22.sp)
                }
                Row {
                    "一二三四五六日".forEach { label ->
                        Box(Modifier.weight(1f).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                            Text("$label", fontSize = 11.sp, color = textSecondary)
                        }
                    }
                }
                repeat(days / 7) { row ->
                    Row {
                        repeat(7) { col ->
                            val day = first.plusDays(row * 7L + col)
                            val count = byDay[day.toString()].orEmpty().size
                            val active = day == date
                            val ink = when {
                                active -> textPrimary
                                day == today -> accent
                                expanded && day.month != date.month -> textSecondary.copy(alpha = .55f)
                                else -> textPrimary
                            }
                            Column(Modifier.weight(1f).padding(1.dp).clip(RoundedCornerShape(14.dp))
                                .clickable { selected = day.toEpochDay() }.padding(vertical = 3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(32.dp).then(if (active) Modifier.border(1.6.dp, textPrimary, CircleShape)
                                    else Modifier), contentAlignment = Alignment.Center) {
                                    Text("${day.dayOfMonth}", fontWeight = FontWeight.SemiBold, color = ink, fontSize = 16.sp)
                                }
                                val eps = byDay[day.toString()].orEmpty()
                                val numbers = eps.mapNotNull { it.episodeNumber }.sorted()
                                val hint = when {
                                    count == 0 -> ""
                                    selectedShow == null || numbers.size != count -> "${count}集"
                                    count == 1 -> "第${numbers.first()}集"
                                    numbers.last() - numbers.first() == count - 1 && eps.map { it.seasonNumber }.distinct().size == 1 ->
                                        "${numbers.first()}–${numbers.last()}"
                                    else -> "${count}集"
                                }
                                val dayIndicator = CalendarIndicatorLogic.resolveDayIndicator(
                                    eps.map { it.isMissingEpisode to it.isPlayed }
                                )
                                val barColor = when {
                                    dayIndicator == CalendarIndicatorLogic.CalendarDayIndicator.NONE -> Color.Transparent
                                    active -> ink
                                    dayIndicator == CalendarIndicatorLogic.CalendarDayIndicator.IN_LIBRARY_UNWATCHED -> if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
                                    dayIndicator == CalendarIndicatorLogic.CalendarDayIndicator.UPCOMING_ONLY -> if (isDark) Color(0xFFFFB36B) else Color(0xFFE07A2E)
                                    else -> textSecondary.copy(alpha = 0.42f)
                                }
                                Box(Modifier.padding(vertical = 2.dp).size(18.dp, 3.dp).clip(CircleShape)
                                    .background(barColor))
                                Text(hint, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, color = if (active) ink else textSecondary)
                            }
                        }
                    }
                }
            }

                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (calendarShows.isNotEmpty()) {
                            val tabPosters = androidx.compose.foundation.lazy.rememberLazyListState()
                            androidx.compose.runtime.LaunchedEffect(selectedShow?.seriesId) {
                                if (selectedShow != null) tabPosters.animateScrollToItem(0)
                            }
                            androidx.compose.foundation.lazy.LazyRow(
                                state = tabPosters,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (selectedShow != null) {
                                    item(key = "tab_strip_all") {
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp, 58.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(cardSurface)
                                                .border(1.dp, textPrimary.copy(alpha = 0.38f), RoundedCornerShape(10.dp))
                                                .clickable { choose(null) },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "全部剧集", tint = textPrimary, modifier = Modifier.size(15.dp))
                                                Text("全部", color = textPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                }
                                items(calendarShows, key = { "tab_strip_${it.seriesId}" }) { show ->
                                    val shape = RoundedCornerShape(10.dp)
                                    val isSub = show.seriesId in subscribedIds
                                    val borderColor by androidx.compose.animation.animateColorAsState(
                                        targetValue = if (selectedShow == show) textPrimary else Color.Transparent,
                                        animationSpec = androidx.compose.animation.core.tween(200),
                                        label = "tabCalShowBorder"
                                    )
                                    Box(
                                        Modifier.size(40.dp, 58.dp).clip(shape).background(cardSurface)
                                            .border(2.dp, borderColor, shape)
                                            .clickable { choose(show.seriesId) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val stripCandidates = remember(show.seriesPoster, show.primaryUrl, show.backdropUrl) {
                                            com.prism.player.core.player.CalendarPosterLogic.resolvePosterCandidates(
                                                epSeriesPoster = show.seriesPoster,
                                                epPrimaryUrl = show.primaryUrl,
                                                epBackdropUrl = show.backdropUrl,
                                                showSeriesPoster = "",
                                                showPrimaryUrl = "",
                                                showBackdropUrl = ""
                                            )
                                        }
                                        CalendarPosterThumb(
                                            candidates = stripCandidates,
                                            title = show.seriesName ?: show.name,
                                            modifier = Modifier.fillMaxSize().padding(2.dp).clip(shape),
                                            cornerRadius = 8.dp,
                                            placeholderBg = cardSurface,
                                            placeholderFg = textSecondary,
                                            fallbackChars = 2,
                                            fallbackFontSize = 11.sp
                                        )
                                        if (isSub) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(3.dp)
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A))
                                            )
                                        }
                                    }
                                }
                            }
                        }
            Text("${date.monthValue} 月 ${date.dayOfMonth} 日  ·  " + (if (date == today) "今天  ·  " else "") + "${dayItems.size} 集",
                Modifier.padding(top = 2.dp, bottom = 2.dp), color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (calendarKey.isBlank() || calendarHint.startsWith("TMDB 暂未匹配")) Text(calendarHint, Modifier.clickable(enabled = calendarKey.isNotBlank()) { retry++ }.padding(vertical = 6.dp), fontSize = 12.sp, color = textSecondary)
            if (calendarFailed) {
                Text("日历加载失败，点按重试", Modifier.clickable { retry++ }.padding(vertical = 12.dp),
                    color = accent, fontSize = 13.sp)
            } else if (dayItems.isEmpty()) Text(if (calendarItems == null) "正在读取媒体库…" else "这一天暂无已匹配的剧集",
                Modifier.padding(vertical = 12.dp), color = textSecondary, fontSize = 13.sp)
            dayGroups.forEach { (grpKey, eps) ->
                androidx.compose.runtime.key("calendar_grp_${date}_${grpKey}") {
            if (eps.size == 1) {
                val ep = eps.first()
                val behindCount = behindCountBySeries[ep.seriesId ?: ep.id] ?: 0
                val showObj = calendarShows.firstOrNull { it.seriesId == ep.seriesId }
                val epPosterUrl = ep.seriesPoster.ifBlank { ep.primaryUrl }
                var epPosterBounds by remember(ep.id) { mutableStateOf<Rect?>(null) }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cardSurface)
                    .clickable {
                        if (!ep.isMissingEpisode) {
                            val anchor = epPosterBounds?.let {
                                PlaybackSourceAnchor(
                                    bounds = it,
                                    isCard = true,
                                    cornerRadiusDp = 9f,
                                    surfaceColor = cardSurface,
                                    contentColor = Color.White,
                                    coverFlight = true,
                                    imageUrl = epPosterUrl,
                                    imageItemId = ep.seriesId ?: ep.id,
                                    imageType = "primary",
                                    imageTag = null,
                                    imageSizeTier = "w360"
                                )
                            }
                            onPlayMediaItem(ep, anchor)
                        } else if (showObj != null) {
                            val origin = epPosterBounds?.let {
                                PosterOriginBounds.fromRect(it, cornerRadiusDp = 9f, imageUrl = epPosterUrl, scopeKey = "cal_row_${showObj.id}", transitionStyle = DetailTransitionStyle.IN_PLACE_EXPAND)
                            }
                            onOpenFavorite(showObj, origin)
                        } else bellScheduleTarget = ep
                    }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val epKnownShow = ep.seriesId?.let { allKnownShowsBySeriesId[it] } ?: showObj
                    val epPosterCandidates = remember(ep.seriesPoster, ep.primaryUrl, ep.backdropUrl, epKnownShow?.seriesPoster, epKnownShow?.primaryUrl, epKnownShow?.backdropUrl) {
                        com.prism.player.core.player.CalendarPosterLogic.resolvePosterCandidates(
                            epSeriesPoster = ep.seriesPoster,
                            epPrimaryUrl = ep.primaryUrl,
                            epBackdropUrl = ep.backdropUrl,
                            showSeriesPoster = epKnownShow?.seriesPoster.orEmpty(),
                            showPrimaryUrl = epKnownShow?.primaryUrl.orEmpty(),
                            showBackdropUrl = epKnownShow?.backdropUrl.orEmpty()
                        )
                    }
                    CalendarPosterThumb(
                        candidates = epPosterCandidates,
                        title = ep.seriesName ?: ep.name,
                        modifier = Modifier.size(48.dp, 68.dp)
                            .onGloballyPositioned { if (it.isAttached) epPosterBounds = it.boundsInWindow() },
                        cornerRadius = 9.dp,
                        placeholderBg = textSecondary.copy(alpha = .12f),
                        placeholderFg = textSecondary
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(ep.seriesName ?: ep.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = textPrimary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(
                                if (calendarAllServers) serverNameById[ep.serverId] else null,
                                ep.seasonNumber?.let { "第 $it 季" },
                                ep.episodeNumber?.let { "第 $it 集" },
                                ep.name.takeIf { ep.seriesName != null }
                            ).joinToString(" · "),
                            color = textSecondary, fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (behindCount >= 2 && !ep.isPlayed) {
                            Text(
                                "可追 $behindCount 集",
                                color = if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    val (stateText, badgeBg, badgeFg) = when {
                        ep.isMissingEpisode -> Triple("待播出", textSecondary.copy(alpha = 0.12f), textSecondary)
                        ep.isPlayed -> Triple("✓ 已看", textSecondary.copy(alpha = 0.10f), textSecondary)
                        ep.playbackPositionTicks > 0 -> Triple("续播", (if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)).copy(alpha = 0.14f), if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D))
                        else -> Triple("已入库", (if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)).copy(alpha = 0.12f), if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D))
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBg)
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(stateText, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = badgeFg)
                    }
                }
            } else {
                val head = eps.first()
                val isExp = expandedDayGroups[grpKey] == true
                val rangeSummary = com.prism.player.core.player.CalendarScheduleLogic
                    .formatEpisodeRangeSummary(eps.map { it.seasonNumber to it.episodeNumber })
                val inLibCount = eps.count { !it.isMissingEpisode }
                val allPlayed = eps.all { it.isPlayed }
                val statusLabel = when {
                    allPlayed -> "已观看"
                    inLibCount == eps.size -> "可播 ${eps.size}集"
                    inLibCount > 0 -> "可播 $inLibCount/${eps.size}"
                    else -> "未入库"
                }
                val grpPosterUrl = head.seriesPoster.ifBlank { head.primaryUrl }
                var grpPosterBounds by remember(grpKey) { mutableStateOf<Rect?>(null) }
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cardSurface)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { expandedDayGroups[grpKey] = !isExp }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val grpKnownShow = head.seriesId?.let { allKnownShowsBySeriesId[it] }
                        val grpPosterCandidates = remember(head.seriesPoster, head.primaryUrl, head.backdropUrl, grpKnownShow?.seriesPoster, grpKnownShow?.primaryUrl, grpKnownShow?.backdropUrl) {
                            com.prism.player.core.player.CalendarPosterLogic.resolvePosterCandidates(
                                epSeriesPoster = head.seriesPoster,
                                epPrimaryUrl = head.primaryUrl,
                                epBackdropUrl = head.backdropUrl,
                                showSeriesPoster = grpKnownShow?.seriesPoster.orEmpty(),
                                showPrimaryUrl = grpKnownShow?.primaryUrl.orEmpty(),
                                showBackdropUrl = grpKnownShow?.backdropUrl.orEmpty()
                            )
                        }
                        CalendarPosterThumb(
                            candidates = grpPosterCandidates,
                            title = head.seriesName ?: head.name,
                            modifier = Modifier.size(48.dp, 68.dp)
                                .onGloballyPositioned { if (it.isAttached) grpPosterBounds = it.boundsInWindow() },
                            cornerRadius = 9.dp,
                            placeholderBg = textSecondary.copy(alpha = .12f),
                            placeholderFg = textSecondary
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(head.seriesName ?: head.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = textPrimary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(rangeSummary, color = textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        PrismExpandChevronPill(expanded = isExp, label = statusLabel)
                    }
                    AnimatedVisibility(
                        visible = isExp,
                        enter = expandVertically(
                            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.86f, stiffness = 420f)
                        ) + fadeIn(androidx.compose.animation.core.tween(180)),
                        exit = shrinkVertically(
                            animationSpec = androidx.compose.animation.core.tween(200)
                        ) + fadeOut(androidx.compose.animation.core.tween(140))
                    ) {
                        Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
                            HorizontalDivider(color = textPrimary.copy(alpha = 0.08f))
                            eps.forEach { ep ->
                                val st = when {
                                    ep.isMissingEpisode -> "未入库"
                                    ep.isPlayed -> "已观看"
                                    ep.playbackPositionTicks > 0 -> "续播"
                                    else -> "已入库"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = !ep.isMissingEpisode) {
                                            val anchor = grpPosterBounds?.let {
                                                PlaybackSourceAnchor(
                                                    bounds = it,
                                                    isCard = true,
                                                    cornerRadiusDp = 9f,
                                                    surfaceColor = cardSurface,
                                                    contentColor = Color.White,
                                                    coverFlight = true,
                                                    imageUrl = grpPosterUrl,
                                                    imageItemId = ep.seriesId ?: ep.id,
                                                    imageType = "primary",
                                                    imageTag = null,
                                                    imageSizeTier = "w360"
                                                )
                                            }
                                            onPlayMediaItem(ep, anchor)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        ep.episodeNumber?.let { "第 $it 集" } ?: "单集",
                                        color = textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.width(52.dp)
                                    )
                                    Text(
                                        ep.name.takeIf { it.isNotBlank() && it != ep.seriesName } ?: "",
                                        color = textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        st,
                                        fontSize = 11.sp,
                                        color = if (ep.isMissingEpisode || ep.isPlayed) textSecondary else (if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A))
                                    )
                                }
                            }
                        }
                    }
                }
            }
                            }
                        }
                        if (selectedShow != null) {
                            val showUpcoming = upcomingGroups.firstOrNull { (_, eps) ->
                                eps.any { it.seriesId == selectedShow.seriesId }
                            }
                            if (showUpcoming != null) {
                                val (nextDateStr, nextEps) = showUpcoming
                                val ep = nextEps.first()
                                val airDate = LocalDate.parse(nextDateStr)
                                val daysAhead = airDate.toEpochDay() - today.toEpochDay()
                                val rangePart = com.prism.player.core.player.CalendarScheduleLogic
                                    .formatEpisodeRangeSummary(nextEps.map { it.seasonNumber to it.episodeNumber })
                                val label = listOfNotNull(ep.seriesName ?: ep.name, rangePart).joinToString(" · ")
                                val show = ep.seriesId?.let { allKnownShowsBySeriesId[it] } ?: selectedShow
                                val upcomingPosterCandidates = remember(ep.seriesPoster, ep.primaryUrl, ep.backdropUrl, show.seriesPoster, show.primaryUrl, show.backdropUrl) {
                                    com.prism.player.core.player.CalendarPosterLogic.resolvePosterCandidates(
                                        epSeriesPoster = ep.seriesPoster,
                                        epPrimaryUrl = ep.primaryUrl,
                                        epBackdropUrl = ep.backdropUrl,
                                        showSeriesPoster = show.seriesPoster,
                                        showPrimaryUrl = show.primaryUrl,
                                        showBackdropUrl = show.backdropUrl
                                    )
                                }
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(cardSurface)
                                        .border(.6.dp, cardRimBrush, RoundedCornerShape(20.dp))
                                        .clickable { selected = airDate.toEpochDay() }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CalendarPosterThumb(
                                        candidates = upcomingPosterCandidates,
                                        title = ep.seriesName ?: ep.name,
                                        modifier = Modifier.size(46.dp, 66.dp),
                                        cornerRadius = 11.dp,
                                        placeholderBg = textSecondary.copy(alpha = .14f),
                                        placeholderFg = textSecondary
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "${airDate.monthValue} 月 ${airDate.dayOfMonth} 日  ·  ${if (daysAhead <= 0L) "今天" else "$daysAhead 天后"}",
                                            color = textPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp
                                        )
                                        Text(label, color = textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    val isBellSub = ep.seriesId != null && ep.seriesId in subscribedIds
                                    LiquidGlassCapsuleButton(
                                        backdrop = watchBgBackdrop,
                                        onClick = { bellScheduleTarget = show }
                                    ) {
                                        Icon(
                                            imageVector = if (isBellSub) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications,
                                            contentDescription = "订阅更新",
                                            tint = if (isBellSub) (if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)) else textPrimary,
                                            modifier = Modifier.padding(12.dp).size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
        item {
            val accent = if (isDark) Color(0xFFFF9085) else Color(0xFFB43143)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(if (expanded) "本月追剧" else "本周追剧", Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = textPrimary)
                LiquidGlassCapsuleButton(onClick = { selected = today.toEpochDay() }, backdrop = watchBgBackdrop) {
                    Text("今天", Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = textPrimary, fontSize = 13.sp)
                }
                Spacer(Modifier.width(8.dp))
                val calModeChevron by animateFloatAsState(
                    targetValue = if (expanded) 180f else 0f,
                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 420f),
                    label = "calModeChevron"
                )
                LiquidGlassCapsuleButton(onClick = {
                    expanded = !expanded
                    preferences.edit().putBoolean("month_$sectionKey", expanded).apply()
                }, backdrop = watchBgBackdrop) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(if (expanded) "周历" else "月历", color = textPrimary, fontSize = 13.sp)
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = textPrimary.copy(alpha = 0.82f),
                            modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = calModeChevron }
                        )
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 8.dp)
                .pointerInput(first, days, selected) {
                    var distance = 0f
                    detectHorizontalDragGestures(onDragStart = { distance = 0f }, onDragEnd = {
                        if (kotlin.math.abs(distance) > 48.dp.toPx()) step(if (distance < 0) 1L else -1L)
                    }) { change, dx -> change.consume(); distance += dx }
                }.animateContentSize().padding(vertical = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("‹", Modifier.clickable { step(-1) }.padding(horizontal = 16.dp, vertical = 6.dp), color = textPrimary, fontSize = 22.sp)
                    Text("${date.year} 年 ${date.monthValue} 月", Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        fontSize = 19.sp, fontWeight = FontWeight.Bold, color = textPrimary)
                    Text("›", Modifier.clickable { step(1) }.padding(horizontal = 16.dp, vertical = 6.dp), color = textPrimary, fontSize = 22.sp)
                }
                Row {
                    "一二三四五六日".forEach { label ->
                        Box(Modifier.weight(1f).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                            Text("$label", fontSize = 11.sp, color = textSecondary)
                        }
                    }
                }
                repeat(days / 7) { row ->
                    Row {
                        repeat(7) { col ->
                            val day = first.plusDays(row * 7L + col)
                            val count = byDay[day.toString()].orEmpty().size
                            val active = day == date
                            val ink = when {
                                active -> textPrimary
                                day == today -> accent
                                expanded && day.month != date.month -> textSecondary.copy(alpha = .55f)
                                else -> textPrimary
                            }
                            Column(Modifier.weight(1f).padding(1.dp).clip(RoundedCornerShape(14.dp))
                                .clickable { selected = day.toEpochDay() }.padding(vertical = 3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(32.dp).then(if (active) Modifier.border(1.6.dp, textPrimary, CircleShape)
                                    else Modifier), contentAlignment = Alignment.Center) {
                                    Text("${day.dayOfMonth}", fontWeight = FontWeight.SemiBold, color = ink, fontSize = 16.sp)
                                }
                                val eps = byDay[day.toString()].orEmpty()
                                val numbers = eps.mapNotNull { it.episodeNumber }.sorted()
                                val hint = when {
                                    count == 0 -> ""
                                    selectedShow == null || numbers.size != count -> "${count}集"
                                    count == 1 -> "第${numbers.first()}集"
                                    numbers.last() - numbers.first() == count - 1 && eps.map { it.seasonNumber }.distinct().size == 1 ->
                                        "${numbers.first()}–${numbers.last()}"
                                    else -> "${count}集"
                                }
                                val dayIndicator = CalendarIndicatorLogic.resolveDayIndicator(
                                    eps.map { it.isMissingEpisode to it.isPlayed }
                                )
                                val barColor = when {
                                    dayIndicator == CalendarIndicatorLogic.CalendarDayIndicator.NONE -> Color.Transparent
                                    active -> ink
                                    dayIndicator == CalendarIndicatorLogic.CalendarDayIndicator.IN_LIBRARY_UNWATCHED -> if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
                                    dayIndicator == CalendarIndicatorLogic.CalendarDayIndicator.UPCOMING_ONLY -> if (isDark) Color(0xFFFFB36B) else Color(0xFFE07A2E)
                                    else -> textSecondary.copy(alpha = 0.42f)
                                }
                                Box(Modifier.padding(vertical = 2.dp).size(18.dp, 3.dp).clip(CircleShape)
                                    .background(barColor))
                                Text(hint, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, color = if (active) ink else textSecondary)
                            }
                        }
                    }
                }
            }
            Text("${date.monthValue} 月 ${date.dayOfMonth} 日  ·  " + (if (date == today) "今天  ·  " else "") + "${dayItems.size} 集",
                Modifier.padding(top = 18.dp), color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            if (calendarKey.isBlank() || calendarHint.startsWith("TMDB 暂未匹配")) Text(calendarHint, Modifier.clickable(enabled = calendarKey.isNotBlank()) { retry++ }.padding(vertical = 6.dp), fontSize = 12.sp, color = textSecondary)
            if (calendarFailed) {
                Text("日历加载失败，点按重试", Modifier.clickable { retry++ }.padding(vertical = 12.dp),
                    color = accent, fontSize = 13.sp)
            } else if (dayItems.isEmpty()) Text(if (calendarItems == null) "正在读取媒体库…" else "这一天暂无已匹配的剧集",
                Modifier.padding(vertical = 12.dp), color = textSecondary, fontSize = 13.sp)
        }
        items(dayGroups, key = { "calendar_grp_${date}_${it.first}" }) { (grpKey, eps) ->
            if (eps.size == 1) {
                val ep = eps.first()
                val behindCount = behindCountBySeries[ep.seriesId ?: ep.id] ?: 0
                val showObj = calendarShows.firstOrNull { it.seriesId == ep.seriesId }
                val epPosterUrl = ep.seriesPoster.ifBlank { ep.primaryUrl }
                var epPosterBounds by remember(ep.id) { mutableStateOf<Rect?>(null) }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cardSurface)
                    .clickable {
                        if (!ep.isMissingEpisode) {
                            val anchor = epPosterBounds?.let {
                                PlaybackSourceAnchor(
                                    bounds = it,
                                    isCard = true,
                                    cornerRadiusDp = 9f,
                                    surfaceColor = cardSurface,
                                    contentColor = Color.White,
                                    coverFlight = true,
                                    imageUrl = epPosterUrl,
                                    imageItemId = ep.seriesId ?: ep.id,
                                    imageType = "primary",
                                    imageTag = null,
                                    imageSizeTier = "w360"
                                )
                            }
                            onPlayMediaItem(ep, anchor)
                        } else if (showObj != null) {
                            val origin = epPosterBounds?.let {
                                PosterOriginBounds.fromRect(it, cornerRadiusDp = 9f, imageUrl = epPosterUrl, scopeKey = "cal_row_${showObj.id}", transitionStyle = DetailTransitionStyle.IN_PLACE_EXPAND)
                            }
                            onOpenFavorite(showObj, origin)
                        } else bellScheduleTarget = ep
                    }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    val epKnownShow = ep.seriesId?.let { allKnownShowsBySeriesId[it] } ?: showObj
                    val epPosterCandidates = remember(ep.seriesPoster, ep.primaryUrl, ep.backdropUrl, epKnownShow?.seriesPoster, epKnownShow?.primaryUrl, epKnownShow?.backdropUrl) {
                        com.prism.player.core.player.CalendarPosterLogic.resolvePosterCandidates(
                            epSeriesPoster = ep.seriesPoster,
                            epPrimaryUrl = ep.primaryUrl,
                            epBackdropUrl = ep.backdropUrl,
                            showSeriesPoster = epKnownShow?.seriesPoster.orEmpty(),
                            showPrimaryUrl = epKnownShow?.primaryUrl.orEmpty(),
                            showBackdropUrl = epKnownShow?.backdropUrl.orEmpty()
                        )
                    }
                    CalendarPosterThumb(
                        candidates = epPosterCandidates,
                        title = ep.seriesName ?: ep.name,
                        modifier = Modifier.size(48.dp, 68.dp)
                            .onGloballyPositioned { if (it.isAttached) epPosterBounds = it.boundsInWindow() },
                        cornerRadius = 9.dp,
                        placeholderBg = textSecondary.copy(alpha = .12f),
                        placeholderFg = textSecondary
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(ep.seriesName ?: ep.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = textPrimary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(
                                if (calendarAllServers) serverNameById[ep.serverId] else null,
                                ep.seasonNumber?.let { "第 $it 季" },
                                ep.episodeNumber?.let { "第 $it 集" },
                                ep.name.takeIf { ep.seriesName != null }
                            ).joinToString(" · "),
                            color = textSecondary, fontSize = 12.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (behindCount >= 2 && !ep.isPlayed) {
                            Text(
                                "可追 $behindCount 集",
                                color = if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    val (stateText, badgeBg, badgeFg) = when {
                        ep.isMissingEpisode -> Triple("待播出", textSecondary.copy(alpha = 0.12f), textSecondary)
                        ep.isPlayed -> Triple("✓ 已看", textSecondary.copy(alpha = 0.10f), textSecondary)
                        ep.playbackPositionTicks > 0 -> Triple("续播", (if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)).copy(alpha = 0.14f), if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D))
                        else -> Triple("已入库", (if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)).copy(alpha = 0.12f), if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D))
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBg)
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(stateText, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = badgeFg)
                    }
                }
            } else {
                val head = eps.first()
                val isExp = expandedDayGroups[grpKey] == true
                val rangeSummary = com.prism.player.core.player.CalendarScheduleLogic
                    .formatEpisodeRangeSummary(eps.map { it.seasonNumber to it.episodeNumber })
                val inLibCount = eps.count { !it.isMissingEpisode }
                val allPlayed = eps.all { it.isPlayed }
                val statusLabel = when {
                    allPlayed -> "已观看"
                    inLibCount == eps.size -> "可播 ${eps.size}集"
                    inLibCount > 0 -> "可播 $inLibCount/${eps.size}"
                    else -> "未入库"
                }
                val grpPosterUrl = head.seriesPoster.ifBlank { head.primaryUrl }
                var grpPosterBounds by remember(grpKey) { mutableStateOf<Rect?>(null) }
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cardSurface)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { expandedDayGroups[grpKey] = !isExp }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val grpKnownShow = head.seriesId?.let { allKnownShowsBySeriesId[it] }
                        val grpPosterCandidates = remember(head.seriesPoster, head.primaryUrl, head.backdropUrl, grpKnownShow?.seriesPoster, grpKnownShow?.primaryUrl, grpKnownShow?.backdropUrl) {
                            com.prism.player.core.player.CalendarPosterLogic.resolvePosterCandidates(
                                epSeriesPoster = head.seriesPoster,
                                epPrimaryUrl = head.primaryUrl,
                                epBackdropUrl = head.backdropUrl,
                                showSeriesPoster = grpKnownShow?.seriesPoster.orEmpty(),
                                showPrimaryUrl = grpKnownShow?.primaryUrl.orEmpty(),
                                showBackdropUrl = grpKnownShow?.backdropUrl.orEmpty()
                            )
                        }
                        CalendarPosterThumb(
                            candidates = grpPosterCandidates,
                            title = head.seriesName ?: head.name,
                            modifier = Modifier.size(48.dp, 68.dp)
                                .onGloballyPositioned { if (it.isAttached) grpPosterBounds = it.boundsInWindow() },
                            cornerRadius = 9.dp,
                            placeholderBg = textSecondary.copy(alpha = .12f),
                            placeholderFg = textSecondary
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(head.seriesName ?: head.name, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = textPrimary,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(rangeSummary, color = textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        PrismExpandChevronPill(expanded = isExp, label = statusLabel)
                    }
                    AnimatedVisibility(
                        visible = isExp,
                        enter = expandVertically(
                            animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.86f, stiffness = 420f)
                        ) + fadeIn(androidx.compose.animation.core.tween(180)),
                        exit = shrinkVertically(
                            animationSpec = androidx.compose.animation.core.tween(200)
                        ) + fadeOut(androidx.compose.animation.core.tween(140))
                    ) {
                        Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp)) {
                            HorizontalDivider(color = textPrimary.copy(alpha = 0.08f))
                            eps.forEach { ep ->
                                val st = when {
                                    ep.isMissingEpisode -> "未入库"
                                    ep.isPlayed -> "已观看"
                                    ep.playbackPositionTicks > 0 -> "续播"
                                    else -> "已入库"
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable(enabled = !ep.isMissingEpisode) {
                                            val anchor = grpPosterBounds?.let {
                                                PlaybackSourceAnchor(
                                                    bounds = it,
                                                    isCard = true,
                                                    cornerRadiusDp = 9f,
                                                    surfaceColor = cardSurface,
                                                    contentColor = Color.White,
                                                    coverFlight = true,
                                                    imageUrl = grpPosterUrl,
                                                    imageItemId = ep.seriesId ?: ep.id,
                                                    imageType = "primary",
                                                    imageTag = null,
                                                    imageSizeTier = "w360"
                                                )
                                            }
                                            onPlayMediaItem(ep, anchor)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        ep.episodeNumber?.let { "第 $it 集" } ?: "单集",
                                        color = textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.width(52.dp)
                                    )
                                    Text(
                                        ep.name.takeIf { it.isNotBlank() && it != ep.seriesName } ?: "",
                                        color = textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        st,
                                        fontSize = 11.sp,
                                        color = if (ep.isMissingEpisode || ep.isPlayed) textSecondary else (if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        }
        if (upcomingGroups.isNotEmpty()) item {
            Text("即将更新", color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
        if (watchAdaptive.useSplitPane) {
            items(upcomingGroups.chunked(2), key = { row -> "next_row_" + row.joinToString("_") { it.second.first().seriesId ?: it.second.first().id } }) { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    row.forEach { (dateStr, eps) ->
                        Box(modifier = Modifier.weight(1f)) {
            val ep = eps.first()
            val airDate = LocalDate.parse(dateStr)
            val rangePart = com.prism.player.core.player.CalendarScheduleLogic
                .formatEpisodeRangeSummary(eps.map { it.seasonNumber to it.episodeNumber })
            val label = listOfNotNull(ep.seriesName ?: ep.name, rangePart).joinToString(" · ")
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cardSurface)
                .border(.6.dp, cardRimBrush, RoundedCornerShape(20.dp))
                .clickable { choose(ep.seriesId); selected = airDate.toEpochDay(); scope.launch { pageList.animateScrollToItem(0) } }
                .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val show = ep.seriesId?.let { allKnownShowsBySeriesId[it] } ?: calendarShows.firstOrNull { it.seriesId == ep.seriesId }
                val upcomingPosterCandidates = remember(ep.seriesPoster, ep.primaryUrl, ep.backdropUrl, show?.seriesPoster, show?.primaryUrl, show?.backdropUrl) {
                    com.prism.player.core.player.CalendarPosterLogic.resolvePosterCandidates(
                        epSeriesPoster = ep.seriesPoster,
                        epPrimaryUrl = ep.primaryUrl,
                        epBackdropUrl = ep.backdropUrl,
                        showSeriesPoster = show?.seriesPoster.orEmpty(),
                        showPrimaryUrl = show?.primaryUrl.orEmpty(),
                        showBackdropUrl = show?.backdropUrl.orEmpty()
                    )
                }
                CalendarPosterThumb(
                    candidates = upcomingPosterCandidates,
                    title = ep.seriesName ?: ep.name,
                    modifier = Modifier.size(46.dp, 66.dp),
                    cornerRadius = 11.dp,
                    placeholderBg = textSecondary.copy(alpha = .14f),
                    placeholderFg = textSecondary
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${airDate.monthValue} 月 ${airDate.dayOfMonth} 日  ·  ${airDate.toEpochDay() - today.toEpochDay()} 天后",
                        color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(label, color = textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val isBellSub = ep.seriesId != null && ep.seriesId in subscribedIds
                LiquidGlassCapsuleButton(
                    backdrop = watchBgBackdrop,
                    onClick = { bellScheduleTarget = show ?: ep }
                ) {
                    Icon(
                        imageVector = if (isBellSub) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications,
                        contentDescription = "订阅更新",
                        tint = if (isBellSub) (if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)) else textPrimary,
                        modifier = Modifier.padding(12.dp).size(20.dp)
                    )
                }
            }
                        }
                    }
                    if (row.size < 2) Spacer(modifier = Modifier.weight(1f))
                }
            }
        } else {
        items(upcomingGroups, key = { "next_${it.second.first().seriesId ?: it.second.first().id}" }) { (dateStr, eps) ->
            val ep = eps.first()
            val airDate = LocalDate.parse(dateStr)
            val rangePart = com.prism.player.core.player.CalendarScheduleLogic
                .formatEpisodeRangeSummary(eps.map { it.seasonNumber to it.episodeNumber })
            val label = listOfNotNull(ep.seriesName ?: ep.name, rangePart).joinToString(" · ")
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(cardSurface)
                .border(.6.dp, cardRimBrush, RoundedCornerShape(20.dp))
                .clickable { choose(ep.seriesId); selected = airDate.toEpochDay(); scope.launch { pageList.animateScrollToItem(0) } }
                .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                val show = ep.seriesId?.let { allKnownShowsBySeriesId[it] } ?: calendarShows.firstOrNull { it.seriesId == ep.seriesId }
                val upcomingPosterCandidates = remember(ep.seriesPoster, ep.primaryUrl, ep.backdropUrl, show?.seriesPoster, show?.primaryUrl, show?.backdropUrl) {
                    com.prism.player.core.player.CalendarPosterLogic.resolvePosterCandidates(
                        epSeriesPoster = ep.seriesPoster,
                        epPrimaryUrl = ep.primaryUrl,
                        epBackdropUrl = ep.backdropUrl,
                        showSeriesPoster = show?.seriesPoster.orEmpty(),
                        showPrimaryUrl = show?.primaryUrl.orEmpty(),
                        showBackdropUrl = show?.backdropUrl.orEmpty()
                    )
                }
                CalendarPosterThumb(
                    candidates = upcomingPosterCandidates,
                    title = ep.seriesName ?: ep.name,
                    modifier = Modifier.size(46.dp, 66.dp),
                    cornerRadius = 11.dp,
                    placeholderBg = textSecondary.copy(alpha = .14f),
                    placeholderFg = textSecondary
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${airDate.monthValue} 月 ${airDate.dayOfMonth} 日  ·  ${airDate.toEpochDay() - today.toEpochDay()} 天后",
                        color = textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    Text(label, color = textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val isBellSub = ep.seriesId != null && ep.seriesId in subscribedIds
                LiquidGlassCapsuleButton(
                    backdrop = watchBgBackdrop,
                    onClick = { bellScheduleTarget = show ?: ep }
                ) {
                    Icon(
                        imageVector = if (isBellSub) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications,
                        contentDescription = "订阅更新",
                        tint = if (isBellSub) (if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)) else textPrimary,
                        modifier = Modifier.padding(12.dp).size(20.dp)
                    )
                }
            }
        }
        }
        } else if (section == 4) {
        // 升级版多彩观看统计看板
        item(key = "stats_dashboard") {
            var statsRangeDays by remember { mutableStateOf<Int?>(30) }
            var selectedBarKey by remember { mutableStateOf<String?>(null) }
            var selectedHeatDay by remember { mutableStateOf<DailyWatchStat?>(null) }
            val serverFilterNames = remember(servers, watchStats) {
                (servers.map { it.displayName } + watchStats.values.flatMap { it.serverDurationSec.keys })
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
            }
            val effectiveServerFilter = selectedStatsServer?.takeIf { it in serverFilterNames }
            val dayInputs = remember(watchStats) {
                watchStats.values.map { d ->
                    WatchStatsAnalytics.StatDayInput(
                        dateKey = d.dateKey,
                        durationSec = d.durationSec,
                        itemCount = d.itemIds.size,
                        episodeCount = d.episodeCount,
                        movieDurationSec = d.movieDurationSec,
                        episodeDurationSec = d.episodeDurationSec,
                        hourlySec = d.hourlySec,
                        serverDurationSec = d.serverDurationSec
                    )
                }
            }
            val summary = remember(dayInputs, todayKey, statsRangeDays, effectiveServerFilter) {
                WatchStatsAnalytics.summarize(dayInputs, todayKey, statsRangeDays, serverFilter = effectiveServerFilter)
            }
            val todayDurationSec = remember(todayStat, effectiveServerFilter) {
                if (effectiveServerFilter == null) todayStat.durationSec
                else todayStat.serverDurationSec[effectiveServerFilter] ?: 0L
            }
            val displayHeatmapWeeks = remember(heatmapWeeks, effectiveServerFilter) {
                if (effectiveServerFilter == null) heatmapWeeks
                else heatmapWeeks.map { week ->
                    week.map { d ->
                        val srvSec = d.serverDurationSec[effectiveServerFilter] ?: 0L
                        val ratio = if (d.durationSec > 0L && srvSec > 0L) (srvSec.toDouble() / d.durationSec.toDouble()).coerceIn(0.0, 1.0) else 0.0
                        val projItems = if (srvSec > 0L) {
                            if (d.serverDurationSec.size <= 1) d.itemIds else d.itemIds.take((d.itemIds.size * ratio).toInt().coerceAtLeast(1)).toSet()
                        } else emptySet()
                        val projEps = if (srvSec > 0L) {
                            if (d.serverDurationSec.size <= 1) d.episodeCount else (d.episodeCount * ratio).toInt()
                        } else 0
                        d.copy(durationSec = srvSec, itemIds = projItems, episodeCount = projEps)
                    }
                }
            }
            val filteredActiveDays98 = remember(displayHeatmapWeeks) {
                displayHeatmapWeeks.flatten().count { it.durationSec > 0L || it.itemIds.isNotEmpty() }
            }
            val filteredTotalMin98 = remember(displayHeatmapWeeks) {
                displayHeatmapWeeks.flatten().sumOf { it.durationSec } / 60L
            }
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // 范围选择胶囊 + 影迷画像徽章
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(7 to "本周", 30 to "近30天", 365 to "今年", null to "全部").forEach { (r, label) ->
                            val active = statsRangeDays == r
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (active) (if (isDark) Color.White else Color(0xFF18181B))
                                        else if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f)
                                    )
                                    .clickable { statsRangeDays = r; selectedBarKey = null }
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    label,
                                    color = if (active) (if (isDark) Color(0xFF0F172A) else Color.White) else textPrimary.copy(alpha = 0.85f),
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFF8B5CF6).copy(alpha = 0.20f), Color(0xFFEC4899).copy(alpha = 0.20f))))
                            .border(0.6.dp, Color(0xFF8B5CF6).copy(alpha = 0.35f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(summary.personaTitle, color = if (isDark) Color(0xFFE9D5FF) else Color(0xFF6D28D9), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                // 按服务器筛选胶囊行
                if (serverFilterNames.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val allActive = effectiveServerFilter == null
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (allActive) (if (isDark) Color.White.copy(alpha = 0.20f) else Color(0xFF18181B).copy(alpha = 0.12f))
                                        else if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.045f)
                                    )
                                    .border(
                                        0.6.dp,
                                        if (allActive) textPrimary.copy(alpha = 0.32f) else Color.Transparent,
                                        CircleShape
                                    )
                                    .clickable {
                                        selectedStatsServer = null
                                        selectedBarKey = null
                                        selectedHeatDay = null
                                    }
                                    .padding(horizontal = 11.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    "全部服务器",
                                    color = if (allActive) textPrimary else textSecondary,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (allActive) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                            serverFilterNames.forEach { srvName ->
                                val active = effectiveServerFilter == srvName
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (active) (if (isDark) Color.White.copy(alpha = 0.20f) else Color(0xFF18181B).copy(alpha = 0.12f))
                                            else if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.045f)
                                        )
                                        .border(
                                            0.6.dp,
                                            if (active) textPrimary.copy(alpha = 0.32f) else Color.Transparent,
                                            CircleShape
                                        )
                                        .clickable {
                                            selectedStatsServer = if (active) null else srvName
                                            selectedBarKey = null
                                            selectedHeatDay = null
                                        }
                                        .padding(horizontal = 11.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        srvName,
                                        color = if (active) textPrimary else textSecondary,
                                        fontSize = 11.5.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        if (effectiveServerFilter != null) {
                            Text(
                                "分服统计自 v0.15.99 起精确记录",
                                color = textSecondary.copy(alpha = 0.80f),
                                fontSize = 10.5.sp,
                                modifier = Modifier.padding(start = 2.dp)
                            )
                        }
                    }
                }

                // 2x2 多彩 KPI 卡片网格
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatsKpiCard(
                        title = "累计观影时长",
                        value = if (summary.totalMinutes >= 60) "${summary.totalMinutes / 60} 小时 ${summary.totalMinutes % 60} 分钟" else WatchStatsAnalytics.formatCompactDuration(summary.totalMinutes * 60L),
                        subtitle = "今日 ${WatchStatsAnalytics.formatCompactDuration(todayDurationSec)}",
                        icon = Icons.Rounded.Schedule,
                        accentStart = Color(0xFF8B5CF6),
                        accentEnd = Color(0xFF6366F1),
                        isDark = isDark,
                        modifier = Modifier.weight(1f)
                    )
                    StatsKpiCard(
                        title = "观看部数 / 集数",
                        value = "${summary.totalItems} 部",
                        subtitle = "含 ${summary.totalEpisodes} 集剧集",
                        icon = Icons.Rounded.Movie,
                        accentStart = Color(0xFF10B981),
                        accentEnd = Color(0xFF06B6D4),
                        isDark = isDark,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatsKpiCard(
                        title = "连续观影天数",
                        value = "${summary.currentStreakDays} 天",
                        subtitle = "历史最长 ${summary.longestStreakDays} 天",
                        icon = Icons.Rounded.LocalFireDepartment,
                        accentStart = Color(0xFFF59E0B),
                        accentEnd = Color(0xFFEF4444),
                        isDark = isDark,
                        modifier = Modifier.weight(1f)
                    )
                    StatsKpiCard(
                        title = "活跃日均时长",
                        value = "${summary.avgMinutesPerActiveDay} 分钟",
                        subtitle = "共活跃 ${summary.activeDays} 天",
                        icon = Icons.Rounded.Tv,
                        accentStart = Color(0xFF0EA5E9),
                        accentEnd = Color(0xFF3B82F6),
                        isDark = isDark,
                        modifier = Modifier.weight(1f)
                    )
                }

                // 每日观影趋势彩色柱状图
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardSurface)
                        .border(0.55.dp, cardRimBrush, RoundedCornerShape(22.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val activeBar = summary.dailyBars.firstOrNull { it.dateKey == selectedBarKey }
                        ?: summary.dailyBars.maxByOrNull { it.minutes }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("每日观影趋势", color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            activeBar?.let { "${it.shortLabel} · ${it.minutes} 分钟 · ${it.itemCount} 部" } ?: "暂无数据",
                            color = textSecondary,
                            fontSize = 11.sp
                        )
                    }
                    val maxBarMin = (summary.dailyBars.maxOfOrNull { it.minutes } ?: 0L).coerceAtLeast(10L)
                    Row(
                        modifier = Modifier.fillMaxWidth().height(112.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        summary.dailyBars.forEachIndexed { idx, pt ->
                            val frac = (pt.minutes.toFloat() / maxBarMin.toFloat()).coerceIn(0f, 1f)
                            val isSelected = selectedBarKey == pt.dateKey || (selectedBarKey == null && pt.minutes == maxBarMin && pt.minutes > 0L)
                            val barHeight = if (pt.minutes <= 0L) 4.dp else (10f + frac * 78f).dp
                            val showLabel = summary.dailyBars.size <= 7 || (idx % 3 == 0 && idx <= summary.dailyBars.lastIndex - 2) || idx == summary.dailyBars.lastIndex
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { selectedBarKey = pt.dateKey },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(barHeight)
                                        .clip(RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                                        .background(
                                            when {
                                                pt.minutes <= 0L -> Brush.verticalGradient(
                                                    listOf(
                                                        if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f),
                                                        if (isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.03f)
                                                    )
                                                )
                                                isSelected -> Brush.verticalGradient(listOf(Color(0xFFA855F7), Color(0xFFEC4899)))
                                                else -> Brush.verticalGradient(listOf(Color(0xFF6366F1), Color(0xFF38BDF8)))
                                            }
                                        )
                                )
                                Box(
                                    modifier = Modifier.height(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (showLabel) {
                                        Text(
                                            pt.shortLabel.takeLast(2),
                                            color = if (isSelected) textPrimary else textSecondary,
                                            fontSize = 9.5.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 电影 vs 剧集分布 + 5 时段分布
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardSurface)
                        .border(0.55.dp, cardRimBrush, RoundedCornerShape(22.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("观影偏好与时段分布（分钟）", color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    // Movie vs Episode segmented bar
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("电影 ${summary.movieMinutes} 分钟 (${(summary.movieRatio * 100).toInt()}%)", color = if (isDark) Color(0xFF93C5FD) else Color(0xFF1D4ED8), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                            Text("剧集 ${summary.episodeMinutes} 分钟 (${(summary.episodeRatio * 100).toInt()}%)", color = if (isDark) Color(0xFF6EE7B7) else Color(0xFF047857), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(CircleShape)
                                .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f))
                        ) {
                            if (summary.movieMinutes + summary.episodeMinutes > 0L) {
                                Row(Modifier.fillMaxSize()) {
                                    if (summary.movieRatio > 0f) {
                                        Box(
                                            Modifier.weight(summary.movieRatio.coerceAtLeast(0.02f)).fillMaxSize()
                                                .background(Brush.horizontalGradient(listOf(Color(0xFF3B82F6), Color(0xFF6366F1))))
                                        )
                                    }
                                    if (summary.episodeRatio > 0f) {
                                        Box(
                                            Modifier.weight(summary.episodeRatio.coerceAtLeast(0.02f)).fillMaxSize()
                                                .background(Brush.horizontalGradient(listOf(Color(0xFF10B981), Color(0xFF06B6D4))))
                                        )
                                    }
                                }
                            }
                        }
                    }
                    // 5 time slot colorful bars
                    val slotPalette = listOf(Color(0xFF6366F1), Color(0xFFF59E0B), Color(0xFF0EA5E9), Color(0xFFEC4899), Color(0xFF8B5CF6))
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        summary.timeSlots.forEachIndexed { idx, slot ->
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Bottom
                            ) {
                                Text(
                                    WatchStatsAnalytics.formatCompactShort(slot.seconds).removeSuffix("m"),
                                    color = textSecondary,
                                    fontSize = 9.5.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier.height(44.dp),
                                    contentAlignment = Alignment.BottomCenter
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(24.dp)
                                            .height((6f + slot.ratio * 38f).dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(
                                                if (slot.seconds > 0L) slotPalette[idx].copy(alpha = 0.88f)
                                                else if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
                                            )
                                    )
                                }
                                Spacer(Modifier.height(5.dp))
                                Text(
                                    slot.label,
                                    color = textPrimary.copy(alpha = 0.86f),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    if (summary.timeSlots.all { it.seconds == 0L } && summary.totalMinutes > 0L) {
                        Text(
                            "时段分布将从本次更新后的观影起自动统计",
                            color = textSecondary.copy(alpha = 0.78f),
                            fontSize = 10.5.sp
                        )
                    }
                }

                // 升级版 14 周活跃热力图（支持点按查看每日详情）
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(cardSurface)
                        .border(0.55.dp, cardRimBrush, RoundedCornerShape(22.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("历史观看热力图", color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("活跃 $filteredActiveDays98 天 · 共 $filteredTotalMin98 分钟", color = textSecondary, fontSize = 11.sp)
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        displayHeatmapWeeks.forEach { week ->
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                week.forEach { day ->
                                    val mins = day.durationSec / 60L
                                    val isSel = selectedHeatDay?.dateKey == day.dateKey
                                    val cellColor = when {
                                        mins >= 90L -> Color(0xFFEC4899)
                                        mins >= 45L -> Color(0xFF8B5CF6)
                                        mins >= 15L -> Color(0xFF6366F1)
                                        day.durationSec > 0L || day.itemIds.isNotEmpty() -> Color(0xFF38BDF8)
                                        else -> if (isDark) Color.White.copy(alpha = 0.11f) else Color(0xFFE5E9F0)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(cellColor)
                                            .then(if (isSel) Modifier.border(1.4.dp, textPrimary, RoundedCornerShape(4.dp)) else Modifier)
                                            .clickable { selectedHeatDay = day }
                                    )
                                }
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = selectedHeatDay?.let {
                                "${it.dateKey} · ${WatchStatsAnalytics.formatCompactDuration(it.durationSec)} · ${it.itemIds.size} 部 · ${it.episodeCount} 集"
                            } ?: "轻触色块查看当日明细",
                            color = if (selectedHeatDay != null) textPrimary else textSecondary,
                            fontSize = 10.5.sp
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("少", color = textSecondary, fontSize = 10.sp)
                            Spacer(Modifier.width(4.dp))
                            listOf(
                                if (isDark) Color.White.copy(alpha = 0.11f) else Color(0xFFE5E9F0),
                                Color(0xFF38BDF8),
                                Color(0xFF6366F1),
                                Color(0xFF8B5CF6),
                                Color(0xFFEC4899)
                            ).forEach { c ->
                                Box(modifier = Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(c))
                                Spacer(Modifier.width(3.dp))
                            }
                            Text("多", color = textSecondary, fontSize = 10.sp)
                        }
                    }
                }

                // 服务器观影排行
                if (summary.serverRanking.isNotEmpty()) {
                    val rankColors = listOf(Color(0xFF8B5CF6), Color(0xFF0EA5E9), Color(0xFF10B981), Color(0xFFF59E0B), Color(0xFFEC4899))
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(cardSurface)
                            .border(0.55.dp, cardRimBrush, RoundedCornerShape(22.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Storage, null, tint = textPrimary, modifier = Modifier.size(16.dp))
                            Text("服务器观影排行", color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        summary.serverRanking.forEachIndexed { idx, entry ->
                            val rowActive = effectiveServerFilter == entry.serverName
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .then(
                                        if (rowActive) Modifier
                                            .background(rankColors[idx % rankColors.size].copy(alpha = if (isDark) 0.14f else 0.08f))
                                            .border(0.6.dp, rankColors[idx % rankColors.size].copy(alpha = 0.42f), RoundedCornerShape(10.dp))
                                        else Modifier
                                    )
                                    .clickable {
                                        selectedStatsServer = if (rowActive) null else entry.serverName
                                        selectedBarKey = null
                                        selectedHeatDay = null
                                    }
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${idx + 1}. ${entry.serverName}", color = textPrimary, fontSize = 12.5.sp, fontWeight = if (rowActive) FontWeight.SemiBold else FontWeight.Medium)
                                    Text(WatchStatsAnalytics.formatCompactDuration(entry.seconds), color = textSecondary, fontSize = 11.5.sp)
                                }
                                Box(
                                    Modifier.fillMaxWidth().height(7.dp).clip(CircleShape)
                                        .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f))
                                ) {
                                    Box(
                                        Modifier.fillMaxWidth(entry.ratio.coerceIn(0.05f, 1f)).fillMaxSize()
                                            .clip(CircleShape)
                                            .background(rankColors[idx % rankColors.size])
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        } else {
        item {

            val hint = when {
                loading -> "正在加载…"
                failed -> "服务端读取失败，请检查连接后重新进入"
                activeServer == null -> "尚未连接服务器"
                section == 2 && remote.isEmpty() -> "还没有收藏"
                section == 2 -> "当前服务器 · 最多显示 100 项"
                else -> ""
            }
            Text(hint, color = textSecondary, fontSize = 12.sp)
        }
        if (watchItems.isNotEmpty()) {
            items(watchItems) { item ->
                val favUrl = item.backdropUrl.ifBlank { item.primaryUrl }
                val favPlacement = remember(item.id) { CardPlacement() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(cardSurface)
                        .border(0.55.dp, cardRimBrush, RoundedCornerShape(16.dp))
                        .clickable {
                            val origin = favPlacement.bounds()?.let {
                                PosterOriginBounds.fromRect(it, cornerRadiusDp = 10f, imageUrl = favUrl, scopeKey = "fav_${item.id}", transitionStyle = DetailTransitionStyle.IN_PLACE_EXPAND)
                            }
                            onOpenFavorite(item, origin)
                        }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(124.dp)
                            .height(72.dp)
                            .then(favPlacement.modifier)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.25f))
                    ) {
                        AsyncImage(
                            model = rememberCardImageRequest(
                                context = context,
                                url = favUrl,
                                itemId = item.id,
                                imageType = "backdrop",
                                imageTag = item.backdropTag,
                                sizeTier = "w960"
                            ),
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.seriesName ?: item.name, color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(item.subtitleLine, color = textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        }
        }
    }
    }
    if (showClearStatsConfirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showClearStatsConfirm = false },
            containerColor = if (isDark) Color(0xFF141824) else Color.White,
            title = { Text("清空观看统计", color = textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "确定清空全部观影时长、趋势、热力图与服务器排行记录？此操作不可撤销。",
                    color = textSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        showClearStatsConfirm = false
                        selectedStatsServer = null
                        onClearWatchStats()
                        android.widget.Toast.makeText(context, "已清空观看统计", android.widget.Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("确定清空", color = Color(0xFFEF4444), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { showClearStatsConfirm = false }) {
                    Text("取消", color = textSecondary)
                }
            }
        )
    }

    bellScheduleTarget?.let { target ->
        if (activeServer != null) {
            val targetSeriesId = target.seriesId ?: target.id
            val targetSeriesName = target.seriesName ?: target.name
            val targetPoster = target.seriesPoster.ifBlank { target.primaryUrl }
            val isTargetSub = targetSeriesId in subscribedIds
            val bellSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val fallbackEps = remember(calendarRows, targetSeriesId) {
                calendarRows.filter { (it.seriesId ?: it.id) == targetSeriesId }
            }
            var bellLoading by remember(targetSeriesId, bellRefreshTick) { androidx.compose.runtime.mutableStateOf(false) }
            val bellSchedule by androidx.compose.runtime.produceState<com.prism.player.core.server.MediaServerClient.SeriesScheduleResult?>(
                initialValue = null,
                activeServer.id, targetSeriesId, calendarKey, calendarBaseUrl, bellRefreshTick
            ) {
                bellLoading = true
                try {
                    val seriesItem = target.copy(id = targetSeriesId, name = targetSeriesName, type = "Series")
                    val inLibEps = calendarItems.orEmpty().filter { it.seriesId == targetSeriesId }
                    value = runCatching {
                        client.fetchSeriesSchedule(
                            server = activeServer,
                            series = seriesItem,
                            tmdbKey = calendarKey.trim(),
                            seasonNumber = target.seasonNumber,
                            loadedEpisodes = inLibEps,
                            tmdbBaseUrl = calendarBaseUrl
                        )
                    }.getOrNull()
                } finally {
                    bellLoading = false
                }
            }
            val todayIso = remember { today.toString() }
            ModalBottomSheet(
                onDismissRequest = { bellScheduleTarget = null },
                sheetState = bellSheetState,
                containerColor = if (isDark) Color(0xFF141824) else Color(0xFFF6F7FB)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = targetSeriesName,
                                color = textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = bellSchedule?.statusLabel ?: if (bellLoading) "正在查询播出日期…" else "订阅更新与播出对照表",
                                color = textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        IconButton(onClick = { bellRefreshTick++ }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "刷新排期", tint = textPrimary)
                        }
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (isTargetSub) (if (isDark) Color.White else Color(0xFF18181B))
                                    else textPrimary.copy(alpha = 0.09f)
                                )
                                .clickable {
                                    val sub = SubscribedSeries(
                                        serverId = activeServer.id,
                                        seriesId = targetSeriesId,
                                        seriesName = targetSeriesName,
                                        posterUrl = targetPoster,
                                        tmdbId = target.providerIds.tmdbId,
                                        year = target.year,
                                        seasonNumber = target.seasonNumber
                                    )
                                    val nowSub = CalendarSubscriptionStore.toggle(context, sub)
                                    if (nowSub) {
                                        com.prism.player.core.calendar.SubscriptionNotificationHelper.requestPermissionIfNeeded(context)
                                        com.prism.player.core.calendar.SubscriptionNotificationHelper.ensureChannel(context)
                                    }
                                    android.widget.Toast.makeText(
                                        context,
                                        if (nowSub) "已订阅《$targetSeriesName》，将显示在追剧日历" else "已取消订阅《$targetSeriesName》",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (isTargetSub) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications,
                                contentDescription = null,
                                tint = if (isTargetSub) Color.White else textPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (isTargetSub) "已订阅" else "订阅追剧",
                                color = if (isTargetSub) Color.White else textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val ne = bellSchedule?.nextEpisode
                        if (ne != null) {
                            val diffDays = runCatching { LocalDate.parse(ne.airDate.take(10)).toEpochDay() - today.toEpochDay() }.getOrNull()
                            val countdown = when {
                                diffDays == null -> ""
                                diffDays == 0L -> " · 今天更新"
                                diffDays > 0L -> " · ${diffDays} 天后"
                                else -> ""
                            }
                            Text(
                                text = "下集 S${ne.seasonNumber}E${ne.episodeNumber} · ${ne.airDate}$countdown",
                                color = textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Spacer(Modifier.width(1.dp))
                        }
                        Text(
                            text = "管理全部订阅 >",
                            color = textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    bellScheduleTarget = null
                                    showSubsSheet = true
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    if (bellLoading && bellSchedule == null && fallbackEps.isEmpty()) {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                        }
                    } else {
                        val rows = bellSchedule?.episodes.orEmpty()
                        if (rows.isNotEmpty()) {
                            val bellListState = rememberLazyListState()
                            LaunchedEffect(rows.size, rows.lastOrNull()?.episodeNumber, rows.lastOrNull()?.seasonNumber) {
                                val upcomingIdx = rows.indexOfFirst { it.airDate.length >= 10 && it.airDate.take(10) >= todayIso }
                                val targetIdx = when {
                                    upcomingIdx >= 0 -> (upcomingIdx - 2).coerceAtLeast(0)
                                    else -> {
                                        val lastLib = rows.indexOfLast { it.inLibrary }
                                        ((if (lastLib >= 0) lastLib else rows.lastIndex) - 3).coerceAtLeast(0)
                                    }
                                }
                                bellListState.scrollToItem(targetIdx)
                            }
                            LazyColumn(
                                state = bellListState,
                                modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 18.dp)
                            ) {
                                items(rows, key = { "bell_${it.seasonNumber}_${it.episodeNumber}" }) { epRow ->
                                    val isFuture = epRow.airDate.length >= 10 && epRow.airDate.take(10) >= todayIso && !epRow.inLibrary
                                    val statusText = when {
                                        epRow.isPlayed -> "已观看"
                                        epRow.inLibrary -> "已入库"
                                        isFuture -> "即将更新"
                                        else -> "未入库"
                                    }
                                    val statusColor = when {
                                        epRow.inLibrary && !epRow.isPlayed -> if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)
                                        isFuture -> Color(0xFFF59E0B)
                                        else -> textSecondary
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.85f))
                                            .clickable(enabled = epRow.inLibrary && epRow.libraryItem != null) {
                                                epRow.libraryItem?.let {
                                                    bellScheduleTarget = null
                                                    onPlayMediaItem(it, null)
                                                }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            "S${epRow.seasonNumber}E${epRow.episodeNumber}",
                                            color = textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.width(54.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                epRow.name.ifBlank { "第 ${epRow.episodeNumber} 集" },
                                                color = textPrimary,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (epRow.airDate.isNotBlank()) {
                                                Text(epRow.airDate, color = textSecondary, fontSize = 11.sp)
                                            }
                                        }
                                        Text(statusText, color = statusColor, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        } else if (fallbackEps.isNotEmpty()) {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                contentPadding = PaddingValues(bottom = 18.dp)
                            ) {
                                items(fallbackEps, key = { "bell_fb_${it.id}" }) { epItem ->
                                    val statusText = when {
                                        epItem.isPlayed -> "已观看"
                                        !epItem.isMissingEpisode -> "已入库"
                                        else -> "即将更新"
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.85f))
                                            .clickable(enabled = !epItem.isMissingEpisode) {
                                                bellScheduleTarget = null
                                                onPlayMediaItem(epItem, null)
                                            }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            "S${epItem.seasonNumber ?: 1}E${epItem.episodeNumber ?: 0}",
                                            color = textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.width(54.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                epItem.name.ifBlank { "第 ${epItem.episodeNumber ?: 0} 集" },
                                                color = textPrimary,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            epItem.premiereDate?.take(10)?.takeIf { it.isNotBlank() }?.let {
                                                Text(it, color = textSecondary, fontSize = 11.sp)
                                            }
                                        }
                                        Text(
                                            statusText,
                                            color = if (!epItem.isMissingEpisode && !epItem.isPlayed) (if (isDark) Color(0xFF4ADE80) else Color(0xFF16A34A)) else textSecondary,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                "暂无可显示的播出日期",
                                color = textSecondary,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(vertical = 24.dp)
                            )
                        }
                    }
                }
            }
        }
    }
    if (showSubsSheet && activeServer != null) {
        val subsSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var searchQuery by remember { androidx.compose.runtime.mutableStateOf("") }
        var extraSeries by remember(activeServer.id) { androidx.compose.runtime.mutableStateOf(emptyList<MediaItem>()) }
        var loadingExtra by remember(activeServer.id) { androidx.compose.runtime.mutableStateOf(false) }
        androidx.compose.runtime.LaunchedEffect(showSubsSheet, activeServer.id) {
            if (!showSubsSheet || extraSeries.isNotEmpty()) return@LaunchedEffect
            loadingExtra = true
            try {
                extraSeries = client.fetchContinuingSeries(activeServer, limit = 60)
            } finally {
                loadingExtra = false
            }
        }
        val candidates = remember(subscribedItems, calendarShows, extraSeries, searchQuery, endedSeriesIds) {
            val all = (subscribedItems + calendarShows + extraSeries)
                .filter {
                    val sid = it.seriesId
                    !sid.isNullOrBlank() && sid !in endedSeriesIds &&
                        !com.prism.player.core.player.CalendarScheduleLogic.isSeriesEnded(it.seriesStatus)
                }
                .distinctBy { it.seriesId }
            val q = searchQuery.trim()
            if (q.isBlank()) all else all.filter { (it.seriesName ?: it.name).contains(q, ignoreCase = true) }
        }
        ModalBottomSheet(
            onDismissRequest = { showSubsSheet = false },
            sheetState = subsSheetState,
            containerColor = if (isDark) Color(0xFF141824) else Color(0xFFF6F7FB)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("追剧订阅管理", color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("已订阅 ${subscribedIds.size} 部", color = textSecondary, fontSize = 12.sp)
                }
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索剧集名称…", fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (loadingExtra && candidates.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        items(candidates, key = { "sub_${it.seriesId}" }) { show ->
                            val sid = show.seriesId ?: return@items
                            val isSub = sid in subscribedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.85f))
                                    .clickable {
                                        choose(sid)
                                        showSubsSheet = false
                                    }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AsyncImage(
                                    model = show.seriesPoster.ifBlank { show.primaryUrl },
                                    contentDescription = show.seriesName ?: show.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(40.dp, 58.dp).clip(RoundedCornerShape(8.dp))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(show.seriesName ?: show.name, color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val subText = listOfNotNull(show.year?.toString(), if (isSub) "已在追剧日历" else null).joinToString(" · ")
                                    if (subText.isNotBlank()) Text(subText, color = textSecondary, fontSize = 11.5.sp)
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (isSub) (if (isDark) Color.White else Color(0xFF18181B)) else textPrimary.copy(alpha = 0.09f))
                                        .clickable {
                                            CalendarSubscriptionStore.toggle(
                                                context,
                                                SubscribedSeries(
                                                    serverId = activeServer.id,
                                                    seriesId = sid,
                                                    seriesName = show.seriesName ?: show.name,
                                                    posterUrl = show.seriesPoster.ifBlank { show.primaryUrl },
                                                    tmdbId = show.providerIds.tmdbId,
                                                    year = show.year,
                                                    seasonNumber = show.seasonNumber
                                                )
                                            )
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSub) Icons.Rounded.Check else Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = if (isSub) (if (isDark) Color(0xFF0F172A) else Color.White) else textPrimary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isSub) "已订阅" else "订阅",
                                        color = if (isSub) (if (isDark) Color(0xFF0F172A) else Color.White) else textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun CompactContinueWatchingRow(
    item: MediaItem,
    serverLabel: String?,
    isDark: Boolean,
    textPrimary: Color,
    textSecondary: Color,
    onClick: (PlaybackSourceAnchor?) -> Unit
) {
    val context = LocalContext.current
    val coverCandidates = remember(item.id, item.type, item.primaryUrl, item.primaryTag, item.episodeBackdrop, item.backdropUrl, item.seriesPoster) {
        ContinueWatchingLogic.resolveCardCoverCandidates(item)
    }
    var coverIdx by remember(item.id, coverCandidates) { mutableIntStateOf(0) }
    val cover = coverCandidates.getOrNull(coverIdx)
        ?: ContinueWatchingLogic.CardCoverSelection("", "primary", null)
    val thumbUrl = cover.url
    val pct = if (item.durationMs > 0L) (item.resumeMs * 100f / item.durationMs).coerceIn(0f, 100f) else 0f
    val title = item.seriesName?.takeIf { it.isNotBlank() } ?: item.name
    val metaLine = buildList {
        if (!serverLabel.isNullOrBlank()) add(serverLabel)
        if (item.seasonNumber != null && item.episodeNumber != null) {
            add("S${item.seasonNumber}E${item.episodeNumber}")
        } else if (item.year != null) {
            add("${item.year}")
        }
        item.rating?.takeIf { it > 0.0 }?.let { add(String.format(Locale.US, "★ %.1f", it)) }
        if (item.runtimeMinutes > 0) add("${item.runtimeMinutes} 分钟")
    }.joinToString(" · ")
    val bodyLine = item.overview.trim().takeIf { it.isNotBlank() } ?: buildList {
        if (item.seasonNumber != null && item.episodeNumber != null && item.name.isNotBlank() && item.name != title) {
            add(item.name)
        }
        if (pct > 0f) add("已看 ${pct.toInt()}%")
        if (item.runtimeMinutes > 0 && pct < 99f) {
            val remain = ((item.runtimeMinutes * (100f - pct) / 100f).toInt()).coerceAtLeast(1)
            add("剩余约 ${remain} 分钟")
        }
    }.joinToString(" · ")
    val cornerLabel = if (item.runtimeMinutes > 0 && pct < 99f) {
        val remain = ((item.runtimeMinutes * (100f - pct) / 100f).toInt()).coerceAtLeast(1)
        "剩 ${remain} 分钟"
    } else if (item.resumeMs > 0L) {
        formatDuration(item.resumeMs)
    } else if (pct > 0f) {
        "${pct.toInt()}%"
    } else ""

    val thumbPlacement = remember(item.id) { CardPlacement() }
    val thumbBg = if (isDark) Color(0xFF151C2C) else Color(0xFFE2E8F0)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .fluidGlassPress(pressedScale = 0.985f, squash = 0.015f)
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                val anchor = thumbPlacement.bounds()?.let {
                    PlaybackSourceAnchor(
                        bounds = it,
                        isCard = true,
                        cornerRadiusDp = 10f,
                        surfaceColor = thumbBg,
                        contentColor = Color.White,
                        coverFlight = true,
                        imageUrl = thumbUrl,
                        imageItemId = item.id,
                        imageType = cover.imageType,
                        imageTag = cover.imageTag,
                        imageSizeTier = if (cover.imageType == "primary") "w600" else "w960"
                    )
                }
                onClick(anchor)
            }
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(136.dp)
                .height(76.dp)
                .then(thumbPlacement.modifier)
                .clip(RoundedCornerShape(10.dp))
                .background(thumbBg)
        ) {
            if (thumbUrl.isNotBlank()) {
                AsyncImage(
                    model = rememberCardImageRequest(
                        context,
                        thumbUrl,
                        item.id,
                        cover.imageType,
                        cover.imageTag,
                        if (cover.imageType == "primary") "w600" else "w960"
                    ),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                    onError = {
                        if (coverIdx < coverCandidates.lastIndex) coverIdx++
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            // 底部柔和渐变，仅保留右下角极简时间提示（无厚重黑块）
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(28.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.46f))
                        )
                    )
            )
            if (cornerLabel.isNotBlank()) {
                Text(
                    text = cornerLabel,
                    color = Color.White.copy(alpha = 0.94f),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(
                        shadow = Shadow(
                            color = Color.Black.copy(alpha = 0.65f),
                            offset = Offset(0f, 1f),
                            blurRadius = 2f
                        )
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 5.dp)
                )
            }
            if (pct > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(Color.Black.copy(alpha = 0.34f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(pct / 100f)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(topEnd = 2.dp, bottomEnd = 2.dp))
                            .background(Color.White.copy(alpha = 0.94f))
                    )
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f).heightIn(min = 76.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically)
        ) {
            Text(
                text = title,
                color = textPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (metaLine.isNotBlank()) {
                Text(
                    text = metaLine,
                    color = textSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (bodyLine.isNotBlank()) {
                Text(
                    text = bodyLine,
                    color = textSecondary.copy(alpha = 0.80f),
                    fontSize = 11.5.sp,
                    lineHeight = 15.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StatsKpiCard(
    title: String,
    value: String,
    subtitle: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentStart: Color,
    accentEnd: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val bgBrush = Brush.linearGradient(
        listOf(
            accentStart.copy(alpha = if (isDark) 0.24f else 0.14f),
            accentEnd.copy(alpha = if (isDark) 0.14f else 0.08f)
        )
    )
    val rimColor = accentStart.copy(alpha = if (isDark) 0.36f else 0.28f)
    val textPrimary = if (isDark) Color.White else Color(0xFF0F172A)
    val textSecondary = if (isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF475569)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(bgBrush)
            .border(0.6.dp, rimColor, RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, color = textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(accentStart.copy(alpha = if (isDark) 0.28f else 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = if (isDark) Color.White else accentStart, modifier = Modifier.size(15.dp))
            }
        }
        Text(value, color = textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(subtitle, color = textSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CalendarPosterThumb(
    candidates: List<String>,
    title: String,
    modifier: Modifier = Modifier,
    cornerRadius: androidx.compose.ui.unit.Dp = 9.dp,
    placeholderBg: Color,
    placeholderFg: Color,
    fallbackChars: Int = 1,
    fallbackFontSize: androidx.compose.ui.unit.TextUnit = 16.sp
) {
    var candidateIdx by remember(candidates) { mutableIntStateOf(0) }
    val activeUrl = candidates.getOrNull(candidateIdx)
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(placeholderBg),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title.take(fallbackChars).ifBlank { "剧" },
            color = placeholderFg,
            fontSize = fallbackFontSize,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        if (!activeUrl.isNullOrBlank()) {
            AsyncImage(
                model = activeUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                onError = {
                    if (candidateIdx + 1 < candidates.size) {
                        candidateIdx++
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

package com.prism.player.ui.screens

import androidx.compose.ui.zIndex
import androidx.compose.animation.animateContentSize
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.ui.draw.blur
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import com.prism.player.ui.components.CardPlacement
import com.prism.player.ui.components.glassSource
import com.prism.player.ui.components.rememberCardImageRequest
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.prism.player.ui.components.LiquidGlassAnchoredMenuPopup
import com.prism.player.ui.components.LiquidGlassCapsuleButton
import com.prism.player.ui.components.liquidMenuRow
import com.prism.player.ui.components.LiquidGlassCircleButton
import com.prism.player.ui.components.prismGlassRimBrush
import com.prism.player.ui.theme.LocalVisualStyle
import com.prism.player.ui.theme.VisualStyle
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import com.prism.player.ui.components.captureCaption
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.rememberAsyncImagePainter
import com.prism.player.core.cache.ImageCacheHelper
import com.prism.player.core.player.EngineCapabilities
import com.prism.player.core.player.RecentPlaybackItem
import com.prism.player.core.player.formatDuration
import com.prism.player.core.server.MediaItem
import com.prism.player.core.server.MediaLibraryShelf
import com.prism.player.core.server.MediaLibraryView
import com.prism.player.core.server.MediaServerConfig
import com.prism.player.core.server.ServerProtocol
import com.prism.player.core.settings.PrismSettings
import com.prism.player.core.settings.ServerHomeLayoutPrefs
import com.prism.player.ui.components.CapabilityBadge
import com.prism.player.ui.components.ContinueWatchingGlassFrame
import com.prism.player.ui.components.PrismSprings
import com.prism.player.ui.components.fluidGlassPress
import com.prism.player.ui.components.GlassMaterialTier
import com.prism.player.ui.components.PlaybackSourceAnchor
import com.prism.player.ui.components.LiquidGlassSurface
import com.prism.player.ui.components.PosterOriginBounds
import com.prism.player.ui.components.repaintBoundary
import com.prism.player.ui.theme.AmbientDiffusionBackground
import com.prism.player.ui.theme.AmbientPalette
import com.prism.player.ui.theme.LocalIsDarkTheme
import com.prism.player.ui.theme.PrismColors
import com.prism.player.ui.theme.rememberPosterAmbient
import java.util.Locale
import kotlin.math.roundToInt
import androidx.compose.animation.animateColorAsState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MediaLibraryScreen(
    homeLaunch: HomeLaunch,
    settings: PrismSettings,
    capabilities: EngineCapabilities,
    recentItems: List<RecentPlaybackItem>,
    servers: List<MediaServerConfig>,
    activeServer: MediaServerConfig?,
    libraryShelves: List<MediaLibraryShelf>,
    serverHeroItems: List<MediaItem>,
    serverResumeItems: List<MediaItem>,
    isHomePullRefreshing: Boolean = false,
    /** 首页轮播 Hero 转场时由专用飞行层接管海报绘制；此处跳过首页原海报，避免同一张图叠两层造成跳闪。 */
    heroPosterVisible: Boolean = true,
    homeActive: Boolean = true,
    heroLastRefreshElapsedMs: Long = 0L,
    onAutoRefreshHeroBatch: () -> Unit = {},
    onSelectServer: (String) -> Unit,
    onRefreshServer: () -> Unit,
    onUpdateServerHomeLayout: (String, ServerHomeLayoutPrefs) -> Unit = { _, _ -> },
    onOpenBrowseView: (MediaLibraryView) -> Unit,
    onOpenDetail: (MediaItem, PosterOriginBounds?) -> Unit,
    onPlayMediaItem: (MediaItem) -> Unit,
    onPlayContinueWatching: (MediaItem, PlaybackSourceAnchor?) -> Unit = { item, _ -> onPlayMediaItem(item) },
    onDismissResume: (MediaItem) -> Unit,
    onToggleItemFavorite: (MediaItem) -> Unit = {},
    onToggleItemPlayed: (MediaItem) -> Unit = {},
    onResumeLocalItem: (RecentPlaybackItem) -> Unit,
    onOpenContinueWatching: () -> Unit = {},
    onAddFirstServer: () -> Unit,
    onOpenLocalVideo: (com.prism.player.core.player.MediaSource) -> Unit,
    onAmbientPaletteChanged: (AmbientPalette) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val isDark = LocalIsDarkTheme.current
    if (servers.isEmpty()) {
        LaunchedEffect(isDark) {
            onAmbientPaletteChanged(if (isDark) AmbientPalette.DefaultDark else AmbientPalette.DefaultLight)
        }
        WelcomeLibrary(recentItems.filter { it.source.serverId == null }, onResumeLocalItem, onAddFirstServer, onOpenLocalVideo)
        return
    }
    val bg = MaterialTheme.colorScheme.background
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val cardSurface = MaterialTheme.colorScheme.surface
    var showServerMenu by remember { mutableStateOf(false) }
    var showPageEditor by remember(activeServer?.id) { mutableStateOf(false) }
    val serverLayout = remember(activeServer?.id, settings.serverHomeLayouts) {
        activeServer?.id?.let { settings.serverHomeLayouts[it] } ?: ServerHomeLayoutPrefs()
    }
    val localItems = remember(recentItems) { recentItems.filter { it.source.serverId == null } }
    val effectiveShowHero = settings.showHomeHero && serverLayout.showCarousel
    val effectiveShowContinue = "continue_watching" !in serverLayout.hiddenModuleKeys
    val shelfByModuleKey = remember(libraryShelves) {
        libraryShelves.associateBy { "shelf_${it.view.id}" }
    }
    val orderedHomeModuleKeys = remember(libraryShelves, serverLayout.moduleOrder) {
        resolveHomeModuleOrder(serverLayout.moduleOrder, libraryShelves)
    }
    val showMyMediaModule = "my_media" !in serverLayout.hiddenModuleKeys
    val showStatsModule = "resource_stats" !in serverLayout.hiddenModuleKeys

    // 根窗口坐标与海报长按快捷菜单状态（菜单挂载在 homeContentBackdrop 外部同级，严禁自引用）
    var rootWindowOrigin by remember { mutableStateOf(Offset.Zero) }
    var confirmResume by remember { mutableStateOf<MediaItem?>(null) }
    var showPosterQuickMenu by remember { mutableStateOf(false) }
    var quickMenuItem by remember { mutableStateOf<MediaItem?>(null) }
    var quickMenuOrigin by remember { mutableStateOf<PosterOriginBounds?>(null) }
    var quickMenuAnchorRect by remember { mutableStateOf<Rect?>(null) }

    val homeAdaptive = com.prism.player.ui.theme.rememberPrismAdaptiveInfo()
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp
    val screenHeightDp = configuration.screenHeightDp
    val isTabletLandscape = homeAdaptive.isTabletActive && homeAdaptive.isLandscape
    val shelfWidth = if (homeAdaptive.isTabletActive) {
        ((screenWidthDp - 26).dp / homeAdaptive.posterColumns() - 10.dp).coerceIn(128.dp, 160.dp)
    } else 114.dp
    val resumeWidth = if (homeAdaptive.isTabletActive) (shelfWidth * 1.85f) else 226.dp
    val libraryWidth = if (homeAdaptive.isTabletActive) (shelfWidth * 1.5f) else 166.dp
    val isWideHero = isTabletLandscape || settings.heroStyle == com.prism.player.core.settings.HeroStyle.BACKDROP_WIDE
    val rawHeroHeight = if (isTabletLandscape) {
        (screenHeightDp * 0.60f).dp.coerceIn(340.dp, 460.dp)
    } else {
        com.prism.player.ui.theme.HeroFeatherSpec.carouselHeight(screenHeightDp, isWideHero)
    }
    val heroHeight = with(density) { rawHeroHeight.toPx().roundToInt().toDp() }
    val heroHeightPx = with(density) { heroHeight.toPx().coerceAtLeast(1f) }

    val pageCount = serverHeroItems.size.coerceAtLeast(1)
    val isCircular = pageCount > 1
    val virtualPageCount = if (isCircular) pageCount * 1000 else pageCount
    val initialVirtualPage = remember(pageCount) {
        if (pageCount > 1) {
            val mid = (pageCount * 1000) / 2
            mid - (mid % pageCount)
        } else 0
    }
    val pagerState = rememberPagerState(initialPage = initialVirtualPage, pageCount = { virtualPageCount })
    fun actualPageIndex(virtualPage: Int): Int = if (pageCount <= 1) 0 else Math.floorMod(virtualPage, pageCount)

    var pinnedHero by androidx.compose.runtime.saveable.rememberSaveable(activeServer?.id) { mutableStateOf<String?>(null) }
    val heroIdsKey = remember(serverHeroItems) { serverHeroItems.joinToString(",") { it.id } }
    LaunchedEffect(activeServer?.id, virtualPageCount) {
        if (pagerState.currentPage !in 0 until virtualPageCount) {
            runCatching { pagerState.scrollToPage(0) }
        }
    }
    LaunchedEffect(heroIdsKey) {
        val index = serverHeroItems.indexOfFirst { it.id == pinnedHero }
        if (index >= 0 && !pagerState.isScrollInProgress) {
            val curActual = actualPageIndex(pagerState.currentPage)
            if (curActual != index) {
                val base = if (isCircular) (virtualPageCount / 2) - ((virtualPageCount / 2) % pageCount) else 0
                pagerState.scrollToPage(base + index)
            }
        } else if (index < 0 && serverHeroItems.isNotEmpty()) {
            pinnedHero = serverHeroItems.getOrNull(actualPageIndex(pagerState.currentPage))?.id
        }
    }
    LaunchedEffect(pagerState.settledPage, activeServer?.id, pageCount) {
        serverHeroItems.getOrNull(actualPageIndex(pagerState.settledPage))?.let { pinnedHero = it.id }
    }
    val displayedHeroIdx = actualPageIndex(pagerState.currentPage)
    val activeHeroItem = serverHeroItems.getOrNull(displayedHeroIdx)
    val listState = rememberLazyListState()
    val listDragged by listState.interactionSource.collectIsDraggedAsState()
    val heroDragged by pagerState.interactionSource.collectIsDraggedAsState()
    val heroAtTop by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val heroAutoVisible = homeActive && heroPosterVisible && effectiveShowHero && heroAtTop && !showPageEditor

    // 批量预取首页轮播海报多源评分，优先当前展示页，消除切页/首屏慢闪烁
    LaunchedEffect(
        heroIdsKey,
        pagerState.settledPage,
        activeServer?.id,
        heroAutoVisible,
        settings.showRatingsBar,
        settings.showDoubanRating,
        settings.tmdbApiKey,
        settings.mdbListApiKey
    ) {
        if (!heroAutoVisible || !settings.showRatingsBar || serverHeroItems.isEmpty()) return@LaunchedEffect
        if (!settings.showDoubanRating && settings.tmdbApiKey.isBlank() && settings.mdbListApiKey.isBlank()) return@LaunchedEffect
        val start = displayedHeroIdx.coerceIn(0, serverHeroItems.lastIndex)
        val ordered = (serverHeroItems.drop(start) + serverHeroItems.take(start)).take(3).map { cand ->
            if (cand.serverId.isBlank() && activeServer != null) cand.copy(serverId = activeServer.id) else cand
        }
        com.prism.player.core.metadata.RatingProvider.prefetchBatchRatings(
            items = ordered,
            enableDouban = settings.showDoubanRating,
            tmdbApiKey = settings.tmdbApiKey,
            mdbListApiKey = settings.mdbListApiKey,
            context = context.applicationContext,
            maxConcurrency = 3
        )
    }

    // Prioritize the visible poster, then warm the full carousel batch (nearest neighbors first) and detail backdrop.
    var readyImage by remember { mutableStateOf<String?>(null) }
    val visibleKey = activeHeroItem?.let { "${it.serverId}:${it.id}:${it.primaryTag}:${it.backdropTag}:$isWideHero" }
    val currentReady = visibleKey != null && visibleKey == readyImage
    val entrance = rememberHomeEntrance(
        launch = homeLaunch,
        active = homeActive && heroPosterVisible,
        hasContent = (effectiveShowHero && activeHeroItem != null) ||
            (effectiveShowContinue && serverResumeItems.isNotEmpty()) || libraryShelves.isNotEmpty(),
        posterReady = !effectiveShowHero || activeHeroItem == null || currentReady,
        dragging = listDragged || heroDragged,
        replayKey = activeServer?.id
    )
    val prefetchedHeroKeys = remember(heroIdsKey, isWideHero) { mutableSetOf<String>() }
    LaunchedEffect(heroIdsKey, isWideHero, currentReady, heroPosterVisible, effectiveShowHero, pagerState.settledPage, pagerState.isScrollInProgress) {
        if (!currentReady || !heroPosterVisible || !effectiveShowHero || serverHeroItems.isEmpty()) return@LaunchedEffect
        if (pagerState.isScrollInProgress || pagerState.currentPage != pagerState.settledPage) return@LaunchedEffect
        kotlinx.coroutines.delay(300L)
        if (!isWideHero) {
            val detailBackdropUrl = com.prism.player.core.player.PosterQualityLogic.upgradeEmbyImageUrl(
                activeHeroItem.heroBackdropUrl.ifBlank { activeHeroItem.backdropUrl },
                com.prism.player.core.player.PosterQualityLogic.HERO_BACKDROP_MAX_WIDTH, 92
            )
            val bdKey = "bd:${activeHeroItem.id}:${activeHeroItem.backdropTag}"
            if (detailBackdropUrl.isNotBlank() && prefetchedHeroKeys.add(bdKey)) {
                ImageCacheHelper.prefetch(
                    context,
                    ImageCacheHelper.buildCachedImageRequest(
                        context, detailBackdropUrl, activeHeroItem.id, "backdrop", activeHeroItem.backdropTag, "w1600"
                    )
                )
            }
        }
        val order = com.prism.player.core.player.HeroPrefetchLogic.orderedPrefetchIndices(
            currentIndex = displayedHeroIdx,
            totalCount = serverHeroItems.size,
            maxPrefetch = 4
        )
        order.forEachIndexed { step, idx ->
            val target = serverHeroItems.getOrNull(idx) ?: return@forEachIndexed
            val targetPrimary = com.prism.player.core.player.PosterQualityLogic.resolveHeroPrimaryUrl(
                target.heroPrimaryUrl, target.primaryUrl
            )
            val targetBackdrop = com.prism.player.core.player.PosterQualityLogic.upgradeEmbyImageUrl(
                target.heroBackdropUrl.ifBlank { target.backdropUrl },
                com.prism.player.core.player.PosterQualityLogic.HERO_BACKDROP_MAX_WIDTH,
                92
            )
            val targetImg = if (isWideHero) targetBackdrop.ifBlank { targetPrimary } else targetPrimary.ifBlank { targetBackdrop }
            val targetType = if (isWideHero) {
                if (targetBackdrop.isNotBlank()) "backdrop" else "primary"
            } else {
                if (targetPrimary.isNotBlank()) "primary" else "backdrop"
            }
            val targetTag = if (targetType == "backdrop") target.backdropTag else target.primaryTag
            val targetTier = if (targetType == "backdrop") "w1600" else "w1200"
            val heroPrefetchKey = "hero:${target.id}:$targetType:$targetTag:$targetTier"
            if (targetImg.isNotBlank() && prefetchedHeroKeys.add(heroPrefetchKey)) {
                ImageCacheHelper.prefetch(
                    context,
                    ImageCacheHelper.buildCachedImageRequest(
                        context = context,
                        url = targetImg,
                        itemId = target.id,
                        imageType = targetType,
                        imageTag = targetTag,
                        sizeTier = targetTier,
                        placeholderKey = ImageCacheHelper.cacheKey(target.id, "primary", target.primaryTag, "w600")
                    )
                )
            }
            val logoPrefetchKey = "logo:${target.id}:${target.logoTag}"
            if (!target.logoUrl.isNullOrBlank() && prefetchedHeroKeys.add(logoPrefetchKey)) {
                ImageCacheHelper.prefetch(
                    context,
                    ImageCacheHelper.buildCachedImageRequest(
                        context, target.logoUrl, target.id, "logo", target.logoTag, "w720"
                    )
                )
            }
            if ((step + 1) % 2 == 0) {
                kotlinx.coroutines.delay(60L)
            }
        }
    }

    // Preserve dynamic 海报弥散 (Poster Ambient Diffusion) seamlessly across Hero & upper page
    val ambient = rememberPosterAmbient(
        imageUrl = if (isWideHero) {
            activeHeroItem?.heroBackdropUrl?.ifBlank { activeHeroItem.backdropUrl }?.ifBlank { activeHeroItem.primaryUrl }
        } else {
            activeHeroItem?.primaryUrl?.ifBlank { activeHeroItem.heroBackdropUrl }?.ifBlank { activeHeroItem.backdropUrl }
        },
        enabled = settings.enablePosterDiffusion && activeHeroItem != null,
        isDark = isDark
    )

    // v0.10.0：真·无边界全出血弥散 — 整页底色与 Hero 羽化终点统一为同一 ambientCanvas，彻底消除中间硬横杠
    val useAmbient = settings.enablePosterDiffusion
    val ambientPalette = if (useAmbient || isDark) ambient else AmbientPalette.DefaultLight
    LaunchedEffect(ambientPalette) { onAmbientPaletteChanged(ambientPalette) }
    val ambientCanvas = ambientPalette.ambientCanvas
    val mistBase = ambientCanvas
    val heroTextPrimary = if (isDark) Color.White else Color(0xFF141824)
    val heroTextSecondary = if (isDark) Color.White.copy(alpha = 0.80f) else Color(0xFF334155)
    val heroTextOverview = if (isDark) Color.White.copy(alpha = 0.70f) else Color(0xFF475569)

    // 首页海报图内置自动轮播（7 秒间隔；手指拖拽、页面滚动离开顶部或转场期间自动暂停）
    LaunchedEffect(
        effectiveShowHero,
        isCircular,
        pageCount,
        heroPosterVisible,
        heroDragged,
        heroAutoVisible,
        activeServer?.id,
        pagerState.settledPage
    ) {
        if (!effectiveShowHero || !isCircular || pageCount <= 1 || !heroPosterVisible || heroDragged || !heroAutoVisible) {
            return@LaunchedEffect
        }
        kotlinx.coroutines.delay(7_000L)
        if (!pagerState.isScrollInProgress && pagerState.currentPage + 1 < virtualPageCount) {
            pagerState.animateScrollToPage(
                page = pagerState.currentPage + 1,
                animationSpec = androidx.compose.animation.core.tween(
                    durationMillis = 650,
                    easing = androidx.compose.animation.core.FastOutSlowInEasing
                )
            )
        }
    }
    // 首页轮播海报 10 分钟静默自动换下一批（仅前台可见且未交互时触发，参考开源媒体客户端生命周期感知刷新）
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val latestHeroPosterVisible by androidx.compose.runtime.rememberUpdatedState(heroAutoVisible)
    val latestHeroDragged by androidx.compose.runtime.rememberUpdatedState(heroDragged)
    val latestAutoRefreshHeroBatch by androidx.compose.runtime.rememberUpdatedState(onAutoRefreshHeroBatch)
    LaunchedEffect(lifecycleOwner, effectiveShowHero, activeServer?.id, heroLastRefreshElapsedMs) {
        if (!effectiveShowHero || activeServer == null) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
            while (true) {
                val waitMs = com.prism.player.core.player.HeroBatchRefreshLogic.remainingDelayMs(
                    lastRefreshElapsedMs = heroLastRefreshElapsedMs,
                    nowElapsedMs = android.os.SystemClock.elapsedRealtime()
                )
                if (waitMs > 0L) {
                    kotlinx.coroutines.delay(waitMs)
                }
                while (!latestHeroPosterVisible || latestHeroDragged || pagerState.isScrollInProgress) {
                    kotlinx.coroutines.delay(2_000L)
                }
                if (com.prism.player.core.player.HeroBatchRefreshLogic.shouldAutoRefresh(
                        lastRefreshElapsedMs = heroLastRefreshElapsedMs,
                        nowElapsedMs = android.os.SystemClock.elapsedRealtime(),
                        isHeroVisible = latestHeroPosterVisible,
                        isUserInteracting = latestHeroDragged || pagerState.isScrollInProgress,
                        hasActiveServer = true
                    )
                ) {
                    latestAutoRefreshHeroBatch()
                    kotlinx.coroutines.delay(15_000L)
                }
            }
        }
    }
    // 模块三：仅用于顶栏遮罩的绘制阶段局部刷新（不触发整页重组）
    val topBarScrolled = remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 24 }
    }

    val summaryClient = remember { com.prism.player.core.server.MediaServerClient() }
    val homeContentBackdrop = rememberLayerBackdrop()
    val pull = rememberPullToRefreshState()
    val pullLayer = Modifier.graphicsLayer {
        translationY = 94.dp.toPx() * pull.distanceFraction.coerceIn(0f, 1.55f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { if (it.isAttached) rootWindowOrigin = it.positionInWindow() }
    ) {
        // 内容层（供顶栏左上服务器胶囊、右上配置圆钮实时透明折射采样，绝不自引用循环）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassSource(homeContentBackdrop)
        ) {
            // 模块二：海报色柔光弥散背景（首页不再使用纯白背景）
            AmbientDiffusionBackground(palette = ambientPalette, isDark = isDark)

            Box(Modifier.fillMaxSize().pullToRefresh(
                isRefreshing = isHomePullRefreshing, state = pull, threshold = 54.dp, onRefresh = onRefreshServer
            )) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().then(if (effectiveShowHero) Modifier else pullLayer),
                    contentPadding = PaddingValues(bottom = 136.dp)
                ) {
            // 1. 沉浸式羽化融合 Hero（支持竖版海报 / 横版背景图真区分，底部信息区轻柔叠加在海报羽化层上）
            if (effectiveShowHero) {
                item {
                    val heroPlacement = remember { CardPlacement() }
                    val curHeroItem = serverHeroItems.getOrNull(displayedHeroIdx)
                    val captions = com.prism.player.ui.components.rememberHeroCaptions(curHeroItem?.id, alignStart = isTabletLandscape)
                    val heroOverviews = remember(activeServer?.id) { androidx.compose.runtime.mutableStateMapOf<String, String>() }
                    LaunchedEffect(curHeroItem?.id, curHeroItem?.overview, activeServer?.id) {
                        val server = activeServer ?: return@LaunchedEffect
                        val target = curHeroItem ?: return@LaunchedEffect
                        if (target.overview.isNotBlank()) {
                            heroOverviews[target.id] = target.overview
                            return@LaunchedEffect
                        }
                        if (heroOverviews[target.id].isNullOrBlank() && server.id == target.serverId) {
                            kotlinx.coroutines.delay(250)
                            try {
                                val fetched = summaryClient.fetchItemDetail(server, target.id)?.overview.orEmpty()
                                if (fetched.isNotBlank()) heroOverviews[target.id] = fetched
                            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                            catch (_: Exception) { /* Leave unavailable metadata empty. */ }
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            // Stretch the single masked image, keeping its top fixed during refresh.
                            .layout { measurable, constraints ->
                                val extra = (94.dp.toPx() * pull.distanceFraction.coerceIn(0f, 1.55f)).toInt()
                                val height = (heroHeight.roundToPx() + extra).coerceIn(constraints.minHeight, constraints.maxHeight)
                                val child = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                                layout(child.width, child.height) { child.placeRelative(0, 0) }
                            }
                            .clipToBounds()
                            .then(heroPlacement.modifier)
                    ) {
                            HorizontalPager(
                                state = pagerState,
                                beyondViewportPageCount = if (currentReady && heroAutoVisible && pageCount > 2) 1 else 0,
                                modifier = Modifier.fillMaxSize()
                                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                    .drawWithContent {
                                        if (heroPosterVisible) drawContent()
                                        drawRect(
                                            brush = com.prism.player.ui.theme.HeroFeatherSpec.homeBottomMaskBrush(
                                                isWideHero = isWideHero,
                                                startY = 0f,
                                                endY = size.height
                                            ),
                                            topLeft = Offset(-2f, -2f),
                                            size = androidx.compose.ui.geometry.Size(size.width + 4f, size.height + 4f),
                                            blendMode = BlendMode.DstIn
                                        )
                                        val clearY = kotlin.math.floor(size.height * 0.999f)
                                        drawRect(
                                            color = Color.Transparent,
                                            topLeft = Offset(-2f, clearY),
                                            size = androidx.compose.ui.geometry.Size(size.width + 4f, (size.height - clearY + 4f).coerceAtLeast(0f)),
                                            blendMode = BlendMode.Clear
                                        )
                                    }
                            ) { page ->
                                val realPage = actualPageIndex(page)
                                if (serverHeroItems.isNotEmpty()) {
                                    val item = serverHeroItems[realPage.coerceIn(0, serverHeroItems.lastIndex)]
                                    val heroPrimaryImg = remember(item.heroPrimaryUrl, item.primaryUrl) {
                                        com.prism.player.core.player.PosterQualityLogic.resolveHeroPrimaryUrl(
                                            item.heroPrimaryUrl, item.primaryUrl
                                        )
                                    }
                                    val heroBackdropImg = remember(item.heroBackdropUrl, item.backdropUrl) {
                                        com.prism.player.core.player.PosterQualityLogic.upgradeEmbyImageUrl(
                                            item.heroBackdropUrl.ifBlank { item.backdropUrl },
                                            com.prism.player.core.player.PosterQualityLogic.HERO_BACKDROP_MAX_WIDTH,
                                            92
                                        )
                                    }
                                    val backdropImg = heroBackdropImg.ifBlank { heroPrimaryImg }
                                    val heroImg = if (isWideHero) {
                                        heroBackdropImg.ifBlank { heroPrimaryImg }
                                    } else {
                                        heroPrimaryImg.ifBlank { backdropImg }
                                    }
                                    val heroImgType = if (isWideHero) {
                                        if (heroBackdropImg.isNotBlank()) "backdrop" else "primary"
                                    } else {
                                        if (heroPrimaryImg.isNotBlank()) "primary" else "backdrop"
                                    }
                                    val heroImgTag = if (heroImgType == "backdrop") item.backdropTag else item.primaryTag
                                    val heroImgTier = if (heroImgType == "backdrop") "w1600" else "w1200"
                                    val heroRequest = remember(heroImg, item.id, heroImgType, heroImgTag, heroImgTier, item.primaryTag) {
                                        ImageCacheHelper.buildCachedImageRequest(
                                            context = context,
                                            url = heroImg,
                                            itemId = item.id,
                                            imageType = heroImgType,
                                            imageTag = heroImgTag,
                                            sizeTier = heroImgTier,
                                            placeholderKey = ImageCacheHelper.cacheKey(
                                                item.id, "primary", item.primaryTag, "w600"
                                            )
                                        )
                                    }
                                    val heroPainter = coil.compose.rememberAsyncImagePainter(
                                        model = heroRequest,
                                        contentScale = ContentScale.Crop,
                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                    )
                                    val loaded = heroPainter.state is coil.compose.AsyncImagePainter.State.Success
                                    val failed = heroPainter.state is coil.compose.AsyncImagePainter.State.Error
                                    LaunchedEffect(page == pagerState.currentPage, loaded, failed, visibleKey) {
                                        if (page == pagerState.currentPage && (loaded || failed)) readyImage = visibleKey
                                    }
                                    // 宽屏优先加载时未就绪用 primaryUrl 铺底；竖屏 w1200 失败时回退 w600 兜底不断图。
                                    val primaryPainter = if (item.primaryUrl.isNotBlank() &&
                                        ((heroImgType == "backdrop" && !loaded && (page == pagerState.currentPage || failed)) ||
                                            (heroImgType == "primary" && failed))) {
                                        val preview = remember(item.primaryUrl, item.id, item.primaryTag) {
                                            ImageCacheHelper.buildCachedImageRequest(
                                                context, item.primaryUrl, item.id, "primary", item.primaryTag, "w600"
                                            )
                                        }
                                        coil.compose.rememberAsyncImagePainter(model = preview, contentScale = ContentScale.Crop)
                                    } else null
                                    val visibleHeroPainter = if (!loaded && primaryPainter?.state is coil.compose.AsyncImagePainter.State.Success)
                                        primaryPainter else heroPainter
                                    val heroAlignment = if (isWideHero) Alignment.Center else Alignment.TopCenter
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .zIndex(page.toFloat())
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null
                                            ) {
                                                if (pagerState.isScrollInProgress || page != pagerState.currentPage) return@clickable
                                                val origin = heroPlacement.bounds()?.let {
                                                    PosterOriginBounds.fromRect(
                                                        rect = it,
                                                        cornerRadiusDp = 0f,
                                                        imageUrl = heroImg,
                                                        scopeKey = "home_hero_${item.id}",
                                                        isFullBleedHero = true,
                                                        heroTopAligned = !isWideHero,
                                                        imageCacheKey = ImageCacheHelper.cacheKey(
                                                            item.id, heroImgType, heroImgTag, heroImgTier
                                                        ),
                                                        placeholderCacheKey = ImageCacheHelper.cacheKey(
                                                            item.id, "primary", item.primaryTag, "w600"
                                                        ),
                                                        heroPainter = visibleHeroPainter,
                                                        captions = captions
                                                    )
                                                }
                                                pinnedHero = item.id
                                                onOpenDetail(item, origin)
                                            }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    // 只移动绘制层，点击区域始终属于当前分页。
                                                    val delta = if (page in 0 until pagerState.pageCount) {
                                                        runCatching { pagerState.getOffsetDistanceInPages(page) }.getOrDefault(0f).coerceIn(-1f, 1f)
                                                    } else 0f
                                                    translationX = -delta * size.width
                                                    alpha = when {
                                                        delta <= -1f -> 0f
                                                        delta <= 0f -> 1f
                                                        else -> {
                                                            val t = 1f - delta
                                                            t * t * (3f - 2f * t)
                                                        }
                                                    }
                                                }
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer {
                                                        val offset = if (listState.firstVisibleItemIndex == 0) {
                                                            listState.firstVisibleItemScrollOffset.toFloat()
                                                        } else heroHeightPx
                                                        val p = (offset / heroHeightPx).coerceIn(0f, 1f)
                                                        translationY = offset * 0.22f
                                                        val entering = 1f - homeEntranceFraction(entrance, 0f, 640f)
                                                        alpha = 1f - entering * 0.88f
                                                        scaleX = 1f + entering * 0.10f + p * 0.03f + pull.distanceFraction.coerceAtMost(1.5f) * .04f
                                                        scaleY = scaleX
                                                    }
                                            ) {
                                                val heroLoaded = heroImg.isNotBlank() && heroPainter.state is coil.compose.AsyncImagePainter.State.Success
                                                if (!heroLoaded && primaryPainter != null) {
                                                    Image(
                                                        painter = primaryPainter,
                                                        contentDescription = item.name,
                                                        contentScale = ContentScale.Crop,
                                                        alignment = Alignment.TopCenter,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                if (heroImg.isNotBlank() && !failed) {
                                                    Image(
                                                        painter = heroPainter,
                                                        contentDescription = item.name,
                                                        contentScale = ContentScale.Crop,
                                                        alignment = heroAlignment,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Box(modifier = Modifier.fillMaxSize().background(ambientCanvas))
                                }
                            }

                            // Subtle compact top status-bar scrim shared with Detail Hero
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(com.prism.player.ui.theme.HeroFeatherSpec.TOP_SCRIM_HEIGHT)
                                    .align(Alignment.TopCenter)
                                    .background(com.prism.player.ui.theme.HeroFeatherSpec.topScrimBrush(isDark, ambientCanvas))
                            )
                            if (isTabletLandscape) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .fillMaxWidth(0.56f)
                                        .fillMaxHeight(0.46f)
                                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                        .drawWithContent {
                                            drawContent()
                                            drawRect(
                                                brush = Brush.verticalGradient(
                                                    0.0f to Color.Transparent,
                                                    0.38f to Color.Black,
                                                    1.0f to Color.Black
                                                ),
                                                blendMode = BlendMode.DstIn
                                            )
                                        }
                                        .background(
                                            Brush.horizontalGradient(
                                                0.0f to ambientCanvas.copy(alpha = if (isDark) 0.36f else 0.18f),
                                                0.55f to ambientCanvas.copy(alpha = if (isDark) 0.12f else 0.06f),
                                                1.0f to Color.Transparent
                                            )
                                        )
                                )
                            }

                            if (curHeroItem != null) {
                                androidx.compose.runtime.key(curHeroItem.serverId, curHeroItem.id) {
                                    val item = curHeroItem
                                    Column(
                                        modifier = Modifier
                                            .align(if (isTabletLandscape) Alignment.BottomStart else Alignment.BottomCenter)
                                            .then(if (isTabletLandscape) Modifier.widthIn(max = 560.dp).fillMaxWidth() else Modifier.fillMaxWidth())
                                            .graphicsLayer {
                                                val reveal = homeEntranceFraction(entrance, 130f, 480f)
                                                translationY = (1f - reveal) * 28.dp.toPx()
                                                alpha = reveal * com.prism.player.core.player.HeroTransitionMath.pagerTextAlpha(
                                                    pagerState.currentPageOffsetFraction
                                                )
                                            }
                                            .padding(
                                                start = if (isTabletLandscape) 36.dp else 24.dp,
                                                end = if (isTabletLandscape) 36.dp else 24.dp,
                                                top = 12.dp,
                                                bottom = if (isTabletLandscape) 30.dp else 14.dp
                                            ),
                                        horizontalAlignment = if (isTabletLandscape) Alignment.Start else Alignment.CenterHorizontally
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .captureCaption(captions.title, heroPosterVisible)
                                                .height(82.dp),
                                            contentAlignment = if (isTabletLandscape) Alignment.CenterStart else Alignment.BottomCenter
                                        ) {
                                            val homeTitleImg = if (isWideHero) {
                                                item.heroBackdropUrl.ifBlank { item.backdropUrl }.ifBlank { item.primaryUrl }
                                            } else {
                                                item.heroPrimaryUrl.ifBlank { item.primaryUrl }.ifBlank { item.backdropUrl }
                                            }
                                            val useLightTitle = if (isTabletLandscape) {
                                                com.prism.player.ui.theme.rememberHeroTitleUseLightText(
                                                    imageUrl = homeTitleImg,
                                                    isDark = isDark,
                                                    leftFrac = 0.04f,
                                                    rightFrac = 0.50f,
                                                    topFrac = 0.48f,
                                                    bottomFrac = 0.78f
                                                )
                                            } else isDark
                                            val adaptiveTitleColor = when {
                                                !isTabletLandscape -> heroTextPrimary
                                                useLightTitle -> Color.White
                                                else -> Color(0xFF111827)
                                            }
                                            val adaptiveTitleShadow = if (isTabletLandscape) {
                                                androidx.compose.ui.graphics.Shadow(
                                                    color = if (useLightTitle) Color.Black.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.78f),
                                                    offset = Offset(0f, 2f),
                                                    blurRadius = 12f
                                                )
                                            } else null
                                            if (!item.logoUrl.isNullOrBlank()) {
                                                val logoRequest = remember(item.logoUrl, item.id, item.logoTag) {
                                                    ImageCacheHelper.buildCachedImageRequest(
                                                        context, item.logoUrl, item.id, "logo", item.logoTag, "w720"
                                                    )
                                                }
                                                val logoPainter = coil.compose.rememberAsyncImagePainter(
                                                    model = logoRequest,
                                                    contentScale = ContentScale.Fit,
                                                    filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                                )
                                                val logoState = logoPainter.state
                                                val logoAlpha by animateFloatAsState(
                                                    targetValue = if (logoState is coil.compose.AsyncImagePainter.State.Success) 1f else 0f,
                                                    animationSpec = tween(150),
                                                    label = "heroLogoAlpha"
                                                )
                                                if (logoState is coil.compose.AsyncImagePainter.State.Error) {
                                                    Text(
                                                        text = item.name,
                                                        color = adaptiveTitleColor,
                                                        fontSize = if (isTabletLandscape) 28.sp else 24.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        textAlign = if (isTabletLandscape) TextAlign.Start else TextAlign.Center,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        style = androidx.compose.ui.text.TextStyle(shadow = adaptiveTitleShadow)
                                                    )
                                                } else {
                                                    Image(
                                                        painter = logoPainter,
                                                        contentDescription = item.name,
                                                        contentScale = ContentScale.Fit,
                                                        alignment = if (isTabletLandscape) Alignment.CenterStart else Alignment.Center,
                                                        modifier = (if (isTabletLandscape) Modifier.widthIn(max = 400.dp).fillMaxWidth().height(82.dp) else Modifier.fillMaxWidth(0.82f).height(82.dp))
                                                            .graphicsLayer { alpha = logoAlpha }
                                                    )
                                                }
                                            } else {
                                                Text(
                                                    text = item.name,
                                                    color = adaptiveTitleColor,
                                                    fontSize = if (isTabletLandscape) 28.sp else 24.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    textAlign = if (isTabletLandscape) TextAlign.Start else TextAlign.Center,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    style = androidx.compose.ui.text.TextStyle(shadow = adaptiveTitleShadow)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(if (isTabletLandscape) 8.dp else 5.dp))

                                        val metaParts = buildList {
                                            item.year?.let { add("$it") }
                                            if (item.genres.isNotEmpty()) add(item.genres.take(2).joinToString(" / "))
                                            item.officialRating?.let { add(it) }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .captureCaption(captions.metadata, heroPosterVisible)
                                                .heightIn(min = 18.dp),
                                            contentAlignment = if (isTabletLandscape) Alignment.CenterStart else Alignment.Center
                                        ) {
                                            if (metaParts.isNotEmpty()) {
                                                Text(
                                                    text = metaParts.joinToString(" · "),
                                                    color = heroTextSecondary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        if (settings.showRatingsBar) {
                                            val handler = androidx.compose.ui.platform.LocalUriHandler.current
                                            val heroAppCtx = context.applicationContext
                                            val ratingItem = androidx.compose.runtime.remember(item, activeServer?.id) {
                                                if (item.serverId.isBlank() && activeServer != null) item.copy(serverId = activeServer.id) else item
                                            }
                                            val liveHeroBundle by androidx.compose.runtime.remember(ratingItem.serverId, ratingItem.id) {
                                                com.prism.player.core.metadata.RatingProvider.ratingUpdates(ratingItem)
                                            }.collectAsState()
                                            var heroBundle by androidx.compose.runtime.remember(ratingItem.serverId, ratingItem.id) {
                                                androidx.compose.runtime.mutableStateOf(
                                                    com.prism.player.core.metadata.RatingProvider.cachedBundle(heroAppCtx, ratingItem)?.second
                                                )
                                            }
                                            androidx.compose.runtime.LaunchedEffect(liveHeroBundle) {
                                                if (liveHeroBundle != null) heroBundle = liveHeroBundle
                                            }
                                            androidx.compose.runtime.LaunchedEffect(
                                                ratingItem.id, ratingItem.serverId, ratingItem.providerIds, activeServer?.id,
                                                settings.showDoubanRating, settings.tmdbApiKey, settings.mdbListApiKey
                                            ) {
                                                com.prism.player.core.metadata.RatingProvider.cachedBundle(heroAppCtx, ratingItem)?.second?.let { heroBundle = it }
                                                if (settings.showDoubanRating || settings.tmdbApiKey.isNotBlank() || settings.mdbListApiKey.isNotBlank()) {
                                                    val hasImdb = !ratingItem.providerIds.imdbId.isNullOrBlank()
                                                    val hasTmdb = !ratingItem.providerIds.tmdbId.isNullOrBlank()
                                                    val hasDouban = !ratingItem.providerIds.doubanId.isNullOrBlank()
                                                    val server = activeServer
                                                    val enriched = if ((!hasImdb && !hasTmdb && !hasDouban) && server != null && (ratingItem.serverId.isBlank() || server.id == ratingItem.serverId)) {
                                                        runCatching { summaryClient.fetchItemDetail(server, ratingItem.id) }.getOrNull()
                                                            ?.let { if (it.serverId.isBlank()) it.copy(serverId = server.id) else it }
                                                            ?: ratingItem
                                                    } else ratingItem
                                                    com.prism.player.core.metadata.RatingProvider.cachedBundle(heroAppCtx, enriched)?.second?.let { heroBundle = it }
                                                    val fetched = com.prism.player.core.metadata.RatingProvider.fetchAllRatings(
                                                        enriched, settings.showDoubanRating, settings.tmdbApiKey,
                                                        settings.mdbListApiKey, heroAppCtx
                                                    )
                                                    if (fetched.ratings.hasAny || fetched.extra.isNotEmpty()) {
                                                        heroBundle = fetched
                                                    }
                                                }
                                            }
                                            val activeHeroBundle = liveHeroBundle ?: heroBundle
                                            Spacer(Modifier.height(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(22.dp)
                                                    .captureCaption(captions.ratings, heroPosterVisible),
                                                contentAlignment = if (isTabletLandscape) Alignment.CenterStart else Alignment.Center
                                            ) {
                                                MinimalRatingsLine(
                                                    ratingItem, activeHeroBundle?.ratings, settings, heroTextPrimary, heroTextSecondary,
                                                    extraRatings = activeHeroBundle?.extra.orEmpty(),
                                                    allowMdbFallback = false,
                                                    alignStart = isTabletLandscape
                                                ) { url ->
                                                    runCatching { handler.openUri(url) }
                                                }
                                            }
                                        }

                                        val shownOverview = item.overview.ifBlank { heroOverviews[item.id].orEmpty() }
                                        val overviewAlpha by animateFloatAsState(
                                            targetValue = if (shownOverview.isNotBlank()) 1f else 0f,
                                            animationSpec = tween(160),
                                            label = "heroOverviewAlpha"
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .captureCaption(captions.overview, heroPosterVisible)
                                                .height(with(density) { 34.sp.toDp() }.coerceAtLeast(34.dp)),
                                            contentAlignment = if (isTabletLandscape) Alignment.TopStart else Alignment.TopCenter
                                        ) {
                                            if (shownOverview.isNotBlank()) {
                                                Text(
                                                    text = shownOverview,
                                                    color = heroTextOverview,
                                                    fontSize = 12.sp,
                                                    lineHeight = 16.5.sp,
                                                    textAlign = if (isTabletLandscape) TextAlign.Start else TextAlign.Center,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.graphicsLayer { alpha = overviewAlpha }
                                                )
                                            }
                                        }
                                        if (!isTabletLandscape) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Box(Modifier.graphicsLayer { alpha = if (heroPosterVisible) 1f else 0f }) {
                                                SlimPagerDots(count = pageCount, current = displayedHeroIdx, isDark = isDark)
                                            }
                                        }
                                    }
                                    if (isTabletLandscape) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(end = 36.dp, bottom = 24.dp)
                                                .graphicsLayer { alpha = if (heroPosterVisible) 1f else 0f }
                                        ) {
                                            SlimPagerDots(count = pageCount, current = displayedHeroIdx, isDark = isDark)
                                        }
                                    }
                                }
                            }
                    }
                }
            } else {
                item { Spacer(modifier = Modifier.statusBarsPadding().height(54.dp)) }
            }

            // 2. 按服务器自定义顺序渲染首页组件（继续观看 / 我的媒体 / 各媒体库书架 / 资源统计）
            orderedHomeModuleKeys.forEachIndexed { row, moduleKey ->
                when {
                    moduleKey == "continue_watching" -> {
                    if (effectiveShowContinue) {
                        item(key = "home_continue_watching_${activeServer?.id ?: "default"}") {
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(modifier = Modifier.sectionHeaderEntrance(entrance, row)) {
                        SectionHeaderRow(
                            title = "继续观看",
                            trailingText = null,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onClick = onOpenContinueWatching
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))

                    if (serverResumeItems.isNotEmpty()) {
                        val resumeRowState = rememberLazyListState()
                        var prevTopResumeId by remember { mutableStateOf(serverResumeItems.firstOrNull()?.id) }
                        LaunchedEffect(serverResumeItems.firstOrNull()?.id) {
                            val topId = serverResumeItems.firstOrNull()?.id
                            if (topId != null && prevTopResumeId != null && topId != prevTopResumeId) {
                                // 收回动画结束后卡片已移到首位，平滑滚回第 0 位让前置位移自然呈现。
                                resumeRowState.animateScrollToItem(0)
                            }
                            prevTopResumeId = topId
                        }
                        LazyRow(
                            state = resumeRowState,
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(serverResumeItems, key = { _, item -> item.id }) { index, item ->
                                val resumePlacement = remember { CardPlacement() }
                                val interactionSource = remember { MutableInteractionSource() }
                                val pressed by interactionSource.collectIsPressedAsState()
                                val menuOpen = showPosterQuickMenu && quickMenuItem?.id == item.id
                                val cardScale by animateFloatAsState(
                                    targetValue = if (menuOpen) 1.02f else 1f,
                                    animationSpec = PrismSprings.Snappy,
                                    label = "continueWatchingCardScale"
                                )
                                val coverCandidates = remember(item.id, item.type, item.primaryUrl, item.primaryTag, item.episodeBackdrop, item.backdropUrl, item.seriesPoster) {
                                    com.prism.player.core.server.ContinueWatchingLogic.resolveCardCoverCandidates(item)
                                }
                                var coverIdx by remember(item.id, coverCandidates) { androidx.compose.runtime.mutableIntStateOf(0) }
                                val cover = coverCandidates.getOrNull(coverIdx)
                                    ?: com.prism.player.core.server.ContinueWatchingLogic.CardCoverSelection("", "primary", null)
                                val coverUrl = cover.url
                                val coverType = cover.imageType
                                val coverTag = cover.imageTag
                                val coverPainter = remember(item.id, coverUrl) {
                                    mutableStateOf<androidx.compose.ui.graphics.painter.Painter?>(null)
                                }
                                val resumeRim = prismGlassRimBrush(
                                    isDark = isDark,
                                    isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS,
                                    topLeftAlpha = 0.20f
                                )
                                fun resumeOrigin() = resumePlacement.bounds()?.let {
                                    PosterOriginBounds.fromRect(
                                        rect = it,
                                        cornerRadiusDp = 14f,
                                        imageUrl = coverUrl,
                                        heroPainter = coverPainter.value,
                                        scopeKey = "resume_${item.id}",
                                        transitionStyle = com.prism.player.ui.components.DetailTransitionStyle.POSTER_CARD
                                    )
                                }
                                Column(
                                    Modifier.animateItem().width(resumeWidth).posterEntrance(entrance, row, index)
                                        .combinedClickable(
                                            interactionSource = interactionSource,
                                            indication = null,
                                            onClick = tap@{
                                                if (!settings.playHomeContinueOnTap) {
                                                    onOpenDetail(item, resumeOrigin())
                                                    return@tap
                                                }
                                                val anchor = resumePlacement.bounds()?.let {
                                                    PlaybackSourceAnchor(
                                                        bounds = it,
                                                        isCard = true,
                                                        cornerRadiusDp = 14f,
                                                        surfaceColor = cardSurface,
                                                        contentColor = Color.White,
                                                        coverFlight = true,
                                                        imageUrl = coverUrl,
                                                        imageItemId = item.id,
                                                        imageType = coverType,
                                                        imageTag = coverTag,
                                                        imageSizeTier = if (coverType == "primary") "w600" else "w960"
                                                    )
                                                }
                                                onPlayContinueWatching(item, anchor)
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                quickMenuItem = item
                                                quickMenuOrigin = resumeOrigin()
                                                quickMenuAnchorRect = resumePlacement.bounds()
                                                showPosterQuickMenu = true
                                            }
                                        )
                                ) {
                                    ContinueWatchingGlassFrame(
                                        highlighted = pressed || menuOpen,
                                        accentColor = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 9f)
                                            // 真果冻按压：按下横向略鼓、纵向压扁（统一 5%：横向 -2.5%、纵向 -5.0%），松手 Bouncy 过冲回弹
                                            .fluidGlassPress(
                                                interactionSource = interactionSource,
                                                pressedScale = 0.975f,
                                                squash = 0.025f
                                            )
                                            .graphicsLayer {
                                                scaleX = cardScale
                                                scaleY = cardScale
                                            }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .repaintBoundary()
                                                .then(resumePlacement.modifier)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(cardSurface)
                                                .border(0.55.dp, resumeRim, RoundedCornerShape(14.dp))
                                        ) {
                                            AsyncImage(
                                                model = rememberCardImageRequest(
                                                    context = context,
                                                    url = coverUrl,
                                                    itemId = item.id,
                                                    imageType = coverType,
                                                    imageTag = coverTag,
                                                    sizeTier = if (coverType == "primary") "w600" else "w960"
                                                ),
                                                contentDescription = item.name,
                                                contentScale = ContentScale.Crop,
                                                filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                                                onSuccess = { coverPainter.value = it.painter },
                                                onError = {
                                                    if (coverIdx < coverCandidates.lastIndex) coverIdx++
                                                },
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            0.42f to Color.Transparent,
                                                            1.0f to Color.Black.copy(alpha = 0.60f)
                                                        )
                                                    )
                                            )
                                            if (item.remainingMinutes > 0) {
                                                Text(
                                                    "剩 ${item.remainingMinutes} 分钟",
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    modifier = Modifier.align(Alignment.BottomEnd)
                                                        .padding(end = 12.dp, bottom = 15.dp)
                                                )
                                            }
                                            Box(
                                                Modifier.align(Alignment.BottomCenter)
                                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                                                    .fillMaxWidth().height(3.dp).clip(CircleShape)
                                                    .background(Color.White.copy(alpha = 0.30f))
                                            ) {
                                                Box(Modifier.fillMaxWidth(item.progress).height(3.dp).background(Color.White))
                                            }
                                        }
                                    }
                                    Column(Modifier.fillMaxWidth().padding(top = 6.dp, start = 2.dp, end = 2.dp)) {
                                        Text(
                                            item.seriesName ?: item.name, color = textPrimary,
                                            fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis
                                        )
                                        val progressText = when {
                                            item.episodeNumber != null -> listOf(item.subtitleLine, item.name)
                                                .filter { it.isNotBlank() }.distinct().joinToString(" · ")
                                            item.resumeMs > 0 -> "看到 ${formatDuration(item.resumeMs)}"
                                            else -> item.subtitleLine
                                        }
                                        Text(progressText, color = textSecondary, fontSize = 11.sp,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    } else if (recentItems.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(localItems, key = { _, item -> item.source.uri }) { index, item ->
                                val progress = if (item.durationMs > 0L) (item.lastPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                                Box(
                                    modifier = Modifier
                                        .width(resumeWidth)
                                        .posterEntrance(entrance, row, index)
                                        .aspectRatio(16f / 9f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Brush.linearGradient(listOf(Color(0xFF1D2C4D), Color(0xFF0C111E))))
                                        .clickable { onResumeLocalItem(item) }
                                        .padding(12.dp)
                                ) {
                                    Text(item.engineType.shortLabel, color = PrismColors.AccentCyan, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.align(Alignment.TopEnd))
                                    Column(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                                        Text(item.source.displayName, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${formatDuration(item.lastPositionMs)} / ${formatDuration(item.durationMs)}", color = Color.White.copy(alpha = 0.72f), fontSize = 10.sp)
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape), color = Color.White, trackColor = Color.White.copy(alpha = 0.18f))
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "暂无继续观看记录",
                            color = textSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                        )
                    }
                }
            }

                    }
                    moduleKey == "my_media" -> {
            // 2.5 「我的媒体」—— 服务器媒体库 16:9 横卡入口（对齐成熟 Emby/Jellyfin 客户端）
                    if (showMyMediaModule && libraryShelves.isNotEmpty()) {
                item(key = "home_my_media_${activeServer?.id ?: "default"}") {
                    Column(modifier = Modifier.padding(top = 22.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .sectionHeaderEntrance(entrance, row)
                                .padding(horizontal = 18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("我的媒体", color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text("${libraryShelves.size}", color = textSecondary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            itemsIndexed(libraryShelves, key = { _, shelf -> "mymedia_${shelf.view.id}" }) { index, shelf ->
                                val view = shelf.view
                                val coverUrl = view.imageUrl.ifBlank {
                                    shelf.items.firstOrNull()?.backdropUrl?.ifBlank { shelf.items.firstOrNull()?.primaryUrl }.orEmpty()
                                }
                                Column(
                                    modifier = Modifier
                                        .width(libraryWidth)
                                        .posterEntrance(entrance, row, index)
                                        .clickable { onOpenBrowseView(view) },
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(16f / 9f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(cardSurface)
                                            .border(0.6.dp, Color.White.copy(alpha = if (isDark) 0.14f else 0.40f), RoundedCornerShape(14.dp))
                                    ) {
                                        if (coverUrl.isNotBlank()) {
                                            AsyncImage(
                                                model = rememberCardImageRequest(
                                                    context = context,
                                                    url = coverUrl,
                                                    itemId = view.id,
                                                    imageType = "view_primary",
                                                    imageTag = null,
                                                    sizeTier = "w960"
                                                ),
                                                contentDescription = view.name,
                                                contentScale = ContentScale.Crop,
                                                filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        0.0f to Color.Transparent,
                                                        0.62f to Color.Black.copy(alpha = 0.08f),
                                                        1.0f to Color.Black.copy(alpha = 0.45f)
                                                    )
                                                )
                                        )
                                        if (shelf.totalCount > 0) {
                                            Text(
                                                text = "${shelf.totalCount}",
                                                color = Color.White.copy(alpha = 0.90f),
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = view.name,
                                        color = textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

                    }
                    moduleKey.startsWith("shelf_") -> {
                        val shelf = shelfByModuleKey[moduleKey]
                        if (shelf != null && shelf.items.isNotEmpty() && settings.showHomeCategoryShelves && moduleKey !in serverLayout.hiddenModuleKeys) {
                            item(key = "home_shelf_${shelf.view.id}", contentType = "shelf") {
                                Column(modifier = Modifier.padding(top = 24.dp)) {
                                    Box(modifier = Modifier.sectionHeaderEntrance(entrance, row)) {
                                        SectionHeaderRow(
                                            title = shelf.view.name,
                                            trailingText = "${shelf.totalCount}",
                                            textPrimary = textPrimary,
                                            textSecondary = textSecondary,
                                            onClick = { onOpenBrowseView(shelf.view) }
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 18.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        itemsIndexed(shelf.items, key = { _, item -> item.id }) { index, item ->
                                            PosterShelfCard(
                                                modifier = Modifier.posterEntrance(entrance, row, index),
                                                item = item,
                                                cardWidth = shelfWidth,
                                                surface = cardSurface,
                                                textPrimary = textPrimary,
                                                textSecondary = textSecondary,
                                                showRatingBadge = settings.showRatingBadge,
                                                onClick = { origin -> onOpenDetail(item, origin) },
                                                onLongClick = { origin, rect ->
                                                    quickMenuItem = item
                                                    quickMenuOrigin = origin
                                                    quickMenuAnchorRect = rect
                                                    showPosterQuickMenu = true
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    moduleKey == "resource_stats" -> {
                        if (activeServer != null && showStatsModule) {
                            item(key = "home_stats_${activeServer.id}") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 22.dp)
                                        .padding(top = 24.dp)
                                ) {
                        if (showStatsModule) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        if (isDark) Color.White.copy(alpha = 0.06f)
                                        else Color.White.copy(alpha = 0.44f)
                                    )
                                    .border(
                                        0.6.dp,
                                        if (isDark) Color.White.copy(alpha = 0.12f)
                                        else Color.Black.copy(alpha = 0.07f),
                                        RoundedCornerShape(18.dp)
                                    )
                                    .padding(vertical = 14.dp, horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                HomeStatCell(
                                    label = "电影",
                                    count = activeServer.movieCount,
                                    textPrimary = textPrimary,
                                    textSecondary = textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .width(0.6.dp)
                                        .height(24.dp)
                                        .background(textSecondary.copy(alpha = 0.22f))
                                )
                                HomeStatCell(
                                    label = "节目",
                                    count = activeServer.seriesCount,
                                    textPrimary = textPrimary,
                                    textSecondary = textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .width(0.6.dp)
                                        .height(24.dp)
                                        .background(textSecondary.copy(alpha = 0.22f))
                                )
                                HomeStatCell(
                                    label = "集数",
                                    count = activeServer.episodeCount,
                                    textPrimary = textPrimary,
                                    textSecondary = textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Optional Kernel Capability Strip
            if (settings.showHomeCapabilities) {
                item {
                    Spacer(modifier = Modifier.height(24.dp))
                    Column(modifier = Modifier.padding(horizontal = 18.dp)) {
                        Text("底层内核能力", color = textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(8.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { CapabilityBadge("立体声防爆音", settings.audioDownmixStereo) }
                            item { CapabilityBadge("流式 UDF ISO", true) }
                            item { CapabilityBadge("gpu-next", capabilities.supportsGpuNext) }
                            item { CapabilityBadge("DV P7→HEVC", true) }
                        }
                    }
                }
            }


        }
            }
        }

        if (pull.distanceFraction > 0f || isHomePullRefreshing) {
            LiquidGlassSurface(
                modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 5.dp)
                    .size(42.dp).graphicsLayer {
                        val fraction = pull.distanceFraction.coerceIn(0f, 1f)
                        alpha = fraction
                        val stretch = (pull.distanceFraction - 1f).coerceIn(0f, .5f)
                        scaleX = fraction * (1f - .14f * stretch)
                        scaleY = fraction * (1f + .22f * stretch)
                        translationY = -30.dp.toPx() * (1f - fraction)
                    },
                backdrop = homeContentBackdrop, shape = CircleShape, tier = GlassMaterialTier.CLEAR_LIQUID
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    if (isHomePullRefreshing) androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), color = MaterialTheme.colorScheme.onBackground, strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.Refresh, "下拉刷新", Modifier.size(22.dp).graphicsLayer {
                        rotationZ = 270f * pull.distanceFraction
                    }, tint = MaterialTheme.colorScheme.onBackground)
                }
            }
        }
        // 滚动后顶栏柔光保护遮罩（避免滚动海报直接压在服务器胶囊与右上配置圆钮下方）
        val topMaskAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (topBarScrolled.value) 1f else 0f,
            animationSpec = androidx.compose.animation.core.tween(200),
            label = "homeTopMaskAlpha"
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(92.dp)
                .graphicsLayer { alpha = topMaskAlpha }
                .background(
                    Brush.verticalGradient(
                        0.00f to (if (isDark) Color(0xCC0B0F1A) else mistBase.copy(alpha = 0.88f)),
                        0.58f to (if (isDark) Color(0x770B0F1A) else mistBase.copy(alpha = 0.46f)),
                        1.00f to Color.Transparent
                    )
                )
        )

        if (activeServer != null) {
            LiquidGlassCircleButton(
                onClick = { showPageEditor = true },
                backdrop = homeContentBackdrop,
                size = 40.dp,
                tintColor = (if (isDark) Color.Black else Color.White).copy(alpha = .34f),
                modifier = Modifier.align(Alignment.TopEnd).then(pullLayer)
                    .statusBarsPadding().padding(end = 14.dp, top = 7.dp)
            ) {
                Icon(Icons.Rounded.Tune, "编辑页面", tint = textPrimary, modifier = Modifier.size(21.dp))
            }
        }

        // 左上角：真·通透液态玻璃服务器切换胶囊（44dp Q 弹） + 液态玻璃下拉浮层
        Box(
            modifier = Modifier
                .align(Alignment.TopStart).then(pullLayer).statusBarsPadding()
                .padding(start = 14.dp, top = 8.dp)
        ) {
            val isPureGlass = com.prism.player.ui.theme.LocalVisualStyle.current == com.prism.player.ui.theme.VisualStyle.PURE_GLASS
            val capsuleTint = (if (isDark) Color.Black else Color.White).copy(alpha = if (isPureGlass) .26f else .34f)
            LiquidGlassCapsuleButton(
                onClick = {
                    showServerMenu = !showServerMenu
                },
                backdrop = homeContentBackdrop,
                shape = CircleShape,
                tintColor = capsuleTint,
                blurRadius = 13.dp,
                refractionHeight = 8.dp,
                refractionAmount = 14.dp,
                borderWidth = 0.55.dp,
                borderAlpha = 0.30f,
                modifier = Modifier.widthIn(max = (configuration.screenWidthDp - 88).coerceAtLeast(120).dp).heightIn(min = 38.dp)
            ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PrismServerAvatar(server = activeServer, size = 22.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = activeServer?.let { compactServerLabel(it) } ?: "连接服务器",
                        color = textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f, fill = false),
                        overflow = TextOverflow.Ellipsis,
                        maxLines = 1
                    )
                    if (activeServer != null) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .size(5.5.dp)
                                .clip(CircleShape)
                                .background(if (activeServer.lastPingMs > 0) PrismColors.Success else PrismColors.Warning)
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
            LiquidGlassAnchoredMenuPopup(
                expanded = showServerMenu,
                onDismissRequest = { showServerMenu = false },
                transformOrigin = TransformOrigin(0.16f, 0f),
                alignment = Alignment.TopStart,
                offset = IntOffset(-with(density) { 6.dp.roundToPx() }, with(density) { 40.dp.roundToPx() }),
                backdrop = homeContentBackdrop,
                width = 232.dp,
                tintColor = null,
                blurRadius = 16.dp,
                refractionHeight = 10.dp,
                refractionAmount = 16.dp,
                borderWidth = 0.55.dp,
                borderAlpha = 0.28f
            ) {
                servers.forEach { s ->
                    val isCur = activeServer?.id == s.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidMenuRow {
                                showServerMenu = false
                                onSelectServer(s.id)
                            }
                            .padding(horizontal = 13.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PrismServerAvatar(server = s, size = 22.dp)
                        Spacer(Modifier.width(9.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = compactServerLabel(s),
                                color = textPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (isCur) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isCur) {
                            Icon(Icons.Rounded.Check, null, tint = textPrimary, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // 海报 / 继续观看卡片长按快捷菜单（位于 homeContentBackdrop 外部同级，严格避免自引用）
        if (showPageEditor && activeServer != null) {
            HomePageEditorDialog(
                serverName = activeServer.displayName,
                layout = serverLayout,
                shelves = libraryShelves,
                isDark = isDark,
                onDismiss = { showPageEditor = false },
                onUpdateLayout = { updated ->
                    onUpdateServerHomeLayout(activeServer.id, updated)
                }
            )
        }

        confirmResume?.let { target ->
            val targetServerName = servers.firstOrNull { it.id == target.serverId }?.displayName?.takeIf { it.isNotBlank() }
                ?: activeServer?.displayName?.takeIf { it.isNotBlank() }
                ?: "当前服务器"
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { confirmResume = null },
                title = { Text("移除服务器续播？") },
                text = { Text("《${target.name}》将从「$targetServerName」当前账号的续播中移除，并同步清零本条播放进度。") },
                confirmButton = { androidx.compose.material3.TextButton({ confirmResume = null; onDismissResume(target) }) { Text("移除") } },
                dismissButton = { androidx.compose.material3.TextButton({ confirmResume = null }) { Text("取消") } }
            )
        }
        val qItem = quickMenuItem
        val qAnchor = quickMenuAnchorRect
        if (qItem != null) {
            val menuWidthDp = 196.dp
            val menuWidthPx = with(density) { (menuWidthDp + 12.dp).roundToPx() }
            val estMenuHeightPx = with(density) { (if (quickMenuOrigin?.scopeKey?.startsWith("resume_") == true) 268.dp else 220.dp).roundToPx() }
            val screenWPx = with(density) { screenWidthDp.dp.roundToPx() }
            val screenHPx = with(density) { screenHeightDp.dp.roundToPx() }
            val marginPx = with(density) { 8.dp.roundToPx() }
            val gapPx = with(density) { 6.dp.roundToPx() }

            val (popupOffset, popupOrigin) = if (qAnchor != null) {
                val localLeft = qAnchor.left - rootWindowOrigin.x
                val localRight = qAnchor.right - rootWindowOrigin.x
                val localTop = qAnchor.top - rootWindowOrigin.y
                val localBottom = qAnchor.bottom - rootWindowOrigin.y
                val alignRight = ((localLeft + localRight) * 0.5f) > screenWPx * 0.55f
                val rawX = if (alignRight) (localRight - menuWidthPx).toInt() else localLeft.toInt()
                val clampedX = rawX.coerceIn(marginPx, (screenWPx - menuWidthPx - marginPx).coerceAtLeast(marginPx))

                val openBelow = (screenHPx - localBottom) >= estMenuHeightPx + marginPx
                val rawY = if (openBelow) (localBottom + gapPx).toInt() else (localTop - estMenuHeightPx - gapPx).toInt()
                val clampedY = rawY.coerceIn(marginPx, (screenHPx - estMenuHeightPx - marginPx).coerceAtLeast(marginPx))

                IntOffset(clampedX, clampedY) to TransformOrigin(
                    pivotFractionX = if (alignRight) 0.88f else 0.12f,
                    pivotFractionY = if (openBelow) 0.08f else 0.92f
                )
            } else {
                IntOffset((screenWPx - menuWidthPx) / 2, (screenHPx - estMenuHeightPx) / 2) to TransformOrigin.Center
            }

            LiquidGlassAnchoredMenuPopup(
                expanded = showPosterQuickMenu,
                onDismissRequest = { showPosterQuickMenu = false },
                transformOrigin = popupOrigin,
                alignment = Alignment.TopStart,
                offset = popupOffset,
                backdrop = homeContentBackdrop,
                width = menuWidthDp,
                tintColor = null,
                blurRadius = 18.dp,
                refractionHeight = 10.dp,
                refractionAmount = 16.dp,
                borderWidth = 0.55.dp,
                borderAlpha = 0.32f
            ) {
                Text(
                    text = qItem.name,
                    color = textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp)
                )
                HorizontalDivider(
                    color = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                )
                if (quickMenuOrigin?.scopeKey?.startsWith("resume_") == true && (qItem.resumeMs > 0 || activeServer?.protocol == ServerProtocol.EMBY)) {
                    PosterQuickMenuAction(icon = Icons.Rounded.DeleteOutline, label = "移除服务器续播", tint = Color(0xFFE04646),
                        onClick = { showPosterQuickMenu = false; confirmResume = qItem })
                }
                PosterQuickMenuAction(
                    icon = Icons.Rounded.Info,
                    label = "查看详情",
                    tint = textPrimary,
                    onClick = {
                        showPosterQuickMenu = false
                        onOpenDetail(qItem, quickMenuOrigin)
                    }
                )
                if (!qItem.type.equals("Series", ignoreCase = true)) {
                    PosterQuickMenuAction(
                        icon = Icons.Rounded.PlayArrow,
                        label = "立即播放",
                        tint = textPrimary,
                        onClick = {
                            showPosterQuickMenu = false
                            onPlayMediaItem(qItem)
                        }
                    )
                }
                PosterQuickMenuAction(
                    icon = if (qItem.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    label = if (qItem.isFavorite) "取消收藏" else "收藏",
                    tint = if (qItem.isFavorite) Color(0xFFEF4444) else textPrimary,
                    onClick = {
                        showPosterQuickMenu = false
                        onToggleItemFavorite(qItem)
                    }
                )
                PosterQuickMenuAction(
                    icon = if (qItem.isPlayed) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                    label = if (qItem.isPlayed) "标记未看" else "标记已看",
                    tint = if (qItem.isPlayed) Color(0xFF10B981) else textPrimary,
                    onClick = {
                        showPosterQuickMenu = false
                        onToggleItemPlayed(qItem)
                    }
                )
            }
        }
    }
}

@Composable
private fun PosterQuickMenuAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidMenuRow(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

private fun compactServerLabel(server: MediaServerConfig): String = server.displayName

@Composable
private fun SectionHeaderRow(
    title: String,
    trailingText: String?,
    textPrimary: Color,
    textSecondary: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!trailingText.isNullOrBlank()) {
                Text(text = trailingText, color = textSecondary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = textSecondary, modifier = Modifier.size(19.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PosterShelfCard(
    modifier: Modifier,
    item: MediaItem,
    cardWidth: androidx.compose.ui.unit.Dp,
    surface: Color,
    textPrimary: Color,
    textSecondary: Color,
    showRatingBadge: Boolean,
    onClick: (PosterOriginBounds?) -> Unit,
    onLongClick: (PosterOriginBounds?, Rect?) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val poster = remember(item.primaryUrl, item.primaryTag, item.backdropUrl) { mutableStateOf<androidx.compose.ui.graphics.painter.Painter?>(null) }
    val cardPlacement = remember { CardPlacement() }
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .width(cardWidth)
            // 真果冻按压：海报卡片按下时横向略鼓、纵向压扁（统一 5%：横向 -2.5%、纵向 -5.0%），松手带过冲回弹
            .fluidGlassPress(
                interactionSource = interactionSource,
                pressedScale = 0.975f,
                squash = 0.025f
            )
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    val origin = cardPlacement.bounds()?.let {
                        PosterOriginBounds.fromRect(
                            rect = it,
                            cornerRadiusDp = 15f,
                            imageUrl = item.primaryUrl.ifBlank { item.backdropUrl },
                            heroPainter = poster.value,
                            scopeKey = "home_${item.id}"
                        )
                    }
                    onClick(origin)
                },
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val origin = cardPlacement.bounds()?.let {
                        PosterOriginBounds.fromRect(
                            rect = it,
                            cornerRadiusDp = 15f,
                            imageUrl = item.primaryUrl.ifBlank { item.backdropUrl },
                            heroPainter = poster.value,
                            scopeKey = "home_${item.id}"
                        )
                    }
                    onLongClick(origin, cardPlacement.bounds())
                }
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .then(cardPlacement.modifier)
                .clip(RoundedCornerShape(15.dp))
                .background(surface)
                .border(
                    0.5.dp,
                    prismGlassRimBrush(
                        isDark = LocalIsDarkTheme.current,
                        isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS,
                        topLeftAlpha = 0.18f
                    ),
                    RoundedCornerShape(15.dp)
                )
        ) {
            AsyncImage(
                model = rememberCardImageRequest(
                    context = context,
                    url = item.primaryUrl.ifBlank { item.backdropUrl },
                    itemId = item.id,
                    imageType = "primary",
                    imageTag = item.primaryTag,
                    sizeTier = "w600"
                ),
                contentDescription = item.name,
                onSuccess = { poster.value = it.painter },
                contentScale = ContentScale.Crop,
                filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                modifier = Modifier.fillMaxSize()
            )
            PosterCorners(item, showRatingBadge)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(item.name, color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        item.year?.let { Text("$it", color = textSecondary, fontSize = 11.sp, maxLines = 1) }
    }
}

@Composable
private fun SlimPagerDots(count: Int, current: Int, isDark: Boolean) {
    if (count <= 1) return
    val show = count.coerceAtMost(10)
    val activeIdx = Math.floorMod(current, show)
    val baseColor = if (isDark) Color.White else Color(0xFF111827)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(show) { idx ->
            val active = activeIdx == idx
            val dotColor by animateColorAsState(
                targetValue = if (active) baseColor.copy(alpha = 0.95f) else baseColor.copy(alpha = 0.30f),
                animationSpec = tween(durationMillis = 180),
                label = "pagerDotColor"
            )
            Box(
                modifier = Modifier
                    .size(5.5.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
    }
}

internal val LocalPosterSettings = androidx.compose.runtime.compositionLocalOf { com.prism.player.core.settings.PrismSettings() }

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.PosterCorners(item: MediaItem, showRating: Boolean) {
    val settings = LocalPosterSettings.current
    val app = LocalContext.current.applicationContext
    val badgeShape = RoundedCornerShape(50)
    val glassBadgeTint = Color(0xB512151D)
    val textShadow = TextStyle(shadow = Shadow(color = Color(0x73000000), blurRadius = 3.5f))

    @Composable
    fun glassBadge(
        alignment: Alignment,
        hPad: androidx.compose.ui.unit.Dp = 6.dp,
        vPad: androidx.compose.ui.unit.Dp = 2.5.dp,
        content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
    ) {
        LiquidGlassSurface(
            modifier = Modifier.align(alignment).padding(5.dp),
            backdrop = null,
            shape = badgeShape,
            tier = GlassMaterialTier.CLEAR_LIQUID,
            tintColor = glassBadgeTint,
            blurRadius = 8.dp,
            refractionHeight = 0.dp,
            refractionAmount = 0.dp,
            enableLens = false,
            chromaticAberration = false,
            borderWidth = 0.7.dp,
            borderAlpha = 0.12f
        ) {
            Row(
                modifier = Modifier.padding(horizontal = hPad, vertical = vPad),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.5.dp),
                content = content
            )
        }
    }

    if (showRating) {
        val provider = com.prism.player.core.metadata.RatingProvider
        val snapshot by remember(item.serverId, item.id) { provider.ratingUpdates(item) }.collectAsState()
        val initialScore = provider.cachedPosterScore(app, item, settings)
        val score by androidx.compose.runtime.produceState(
            initialValue = initialScore,
            item.serverId, item.id, item.providerIds, settings.showDoubanRating, settings.tmdbApiKey, settings.mdbListApiKey
        ) {
            // 列表复用/滑回时先同步恢复缓存值，绝不先置 null 造成角标闪没。
            com.prism.player.core.metadata.RatingProvider.cachedPosterScore(app, item, settings)?.let { value = it }
            val live = com.prism.player.core.metadata.RatingProvider.posterScore(app, item, settings)
            if (live != null) value = live
        }
        val details = snapshot?.ratings
        val preferred = details?.doubanScore?.takeIf { settings.showDoubanRating }
            ?: details?.tmdbScore ?: snapshot?.extra?.get("tmdb") ?: details?.imdbScore
            ?: score ?: initialScore ?: item.rating?.takeIf { it in 0.0..10.0 }
        preferred?.takeIf { it.isFinite() && it > 0 }?.let { s ->
            glassBadge(Alignment.TopStart, hPad = 5.5.dp, vPad = 2.5.dp) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = Color(0xFFFFD466),
                    modifier = Modifier.size(10.dp)
                )
                Text(
                    text = String.format(Locale.US, "%.1f", s),
                    color = Color.White,
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = textShadow
                )
            }
        }
    }

    val series = item.type.equals("Series", true)
    if (series) {
        item.episodeCount?.takeIf { it > 0 }?.let { count ->
            glassBadge(Alignment.BottomEnd, hPad = 6.5.dp, vPad = 2.5.dp) {
                Text(
                    text = "${count}集",
                    color = Color.White,
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = textShadow
                )
            }
        }
    } else {
        val sourceCount = maxOf(item.posterUpdateCount, item.mediaVersions.size)
        if (sourceCount > 1) {
            glassBadge(Alignment.BottomEnd, hPad = 6.5.dp, vPad = 2.5.dp) {
                Text(
                    text = "${sourceCount}源",
                    color = Color.White,
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = textShadow
                )
            }
        }
    }
    if (item.isPlayed) {
        glassBadge(Alignment.BottomStart, hPad = 5.5.dp, vPad = 2.dp) {
            Text(
                text = "✓ 已看",
                color = Color.White,
                fontSize = 9.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Medium,
                style = textShadow
            )
        }
    }
}


@Composable
private fun HomeStatCell(
    label: String,
    count: Int,
    textPrimary: Color,
    textSecondary: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = count.toString(),
            color = textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = label,
            color = textSecondary.copy(alpha = 0.80f),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

private fun resolveHomeModuleOrder(
    savedOrder: List<String>,
    shelves: List<MediaLibraryShelf>
): List<String> {
    val defaultOrder = buildList {
        add("continue_watching")
        add("my_media")
        shelves.forEach { add("shelf_${it.view.id}") }
        add("resource_stats")
    }
    if (savedOrder.isEmpty()) return defaultOrder
    val validSet = defaultOrder.toSet()
    val result = savedOrder.filter { it in validSet }.distinct().toMutableList()
    val missing = defaultOrder.filter { it !in result }
    if (missing.isNotEmpty()) {
        val statsIdx = result.indexOf("resource_stats")
        if (statsIdx >= 0) {
            result.addAll(statsIdx, missing.filter { it != "resource_stats" })
        } else {
            result.addAll(missing)
        }
    }
    return result
}

@Composable
private fun HomePageEditorDialog(
    serverName: String,
    layout: ServerHomeLayoutPrefs,
    shelves: List<MediaLibraryShelf>,
    isDark: Boolean,
    onDismiss: () -> Unit,
    onUpdateLayout: (ServerHomeLayoutPrefs) -> Unit
) {
    val isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS
    val cardBg = when {
        isPureGlass && isDark -> Color(0xFF101625).copy(alpha = 0.42f)
        isPureGlass -> Color.White.copy(alpha = 0.46f)
        isDark -> Color(0xFF101625).copy(alpha = 0.56f)
        else -> Color.White.copy(alpha = 0.62f)
    }
    val cardHiddenBg = if (isDark) Color(0xFF101625).copy(alpha = 0.28f) else Color.White.copy(alpha = 0.34f)
    val rimBrush = remember(isDark, isPureGlass) {
        prismGlassRimBrush(
            isDark = isDark,
            isPureGlass = isPureGlass,
            topLeftAlpha = if (isDark) 0.28f else 0.34f
        )
    }
    val textPrimary = if (isDark) Color.White else Color(0xFF111827)
    val textSecondary = if (isDark) Color.White.copy(alpha = 0.64f) else Color(0xFF5B6472)
    val ambientPalette = com.prism.player.ui.theme.LocalGlobalAmbientPalette.current
        ?: if (isDark) AmbientPalette.DefaultDark else AmbientPalette.DefaultLight
    val editorBackdrop = rememberLayerBackdrop()

    fun toggleModule(key: String) {
        val nextHidden = if (key in layout.hiddenModuleKeys) {
            layout.hiddenModuleKeys - key
        } else {
            layout.hiddenModuleKeys + key
        }
        onUpdateLayout(layout.copy(hiddenModuleKeys = nextHidden))
    }

    val resolvedOrder = remember(layout.moduleOrder, shelves) {
        resolveHomeModuleOrder(layout.moduleOrder, shelves)
    }

    fun moveModule(index: Int, delta: Int) {
        val target = index + delta
        if (index !in resolvedOrder.indices || target !in resolvedOrder.indices) return
        val next = resolvedOrder.toMutableList()
        val moved = next.removeAt(index)
        next.add(target, moved)
        onUpdateLayout(layout.copy(moduleOrder = next))
    }

    val entryMap = remember(shelves) {
        buildMap<String, Pair<String, String>> {
            put("continue_watching", "继续观看" to "首页横滑续播记录")
            put("my_media", "我的媒体" to "服务器全部媒体库横卡入口")
            shelves.forEach { shelf ->
                put("shelf_${shelf.view.id}", shelf.view.name to "媒体库分类 · 共 ${shelf.totalCount} 部")
            }
            put("resource_stats", "资源统计" to "电影 / 节目 / 集数统计")
        }
    }
    val moduleEntries = remember(resolvedOrder, entryMap) {
        resolvedOrder.mapNotNull { key ->
            entryMap[key]?.let { (title, subtitle) -> Triple(key, title, subtitle) }
        }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.fillMaxSize().glassSource(editorBackdrop)) {
                AmbientDiffusionBackground(palette = ambientPalette, isDark = isDark)
            }
            androidx.compose.runtime.CompositionLocalProvider(
                com.prism.player.ui.components.LocalChipBackground provides editorBackdrop
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "编辑页面",
                                color = textPrimary,
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "$serverName · 显示与排序仅对当前服务器生效",
                                color = textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        LiquidGlassCapsuleButton(
                            onClick = onDismiss,
                            backdrop = editorBackdrop,
                            shape = CircleShape,
                            tintColor = if (isDark) Color.White.copy(alpha = 0.20f) else Color(0xFF18181B).copy(alpha = 0.90f),
                            borderWidth = 0.6.dp,
                            borderAlpha = if (isDark) 0.36f else 0.20f,
                            modifier = Modifier.height(38.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 15.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "完成",
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(key = "section_carousel") {
                            Text(
                                text = "轮播图",
                                color = textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp)
                            )
                        }
                        item(key = "carousel_toggle_card") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(cardBg)
                                    .border(0.6.dp, rimBrush, RoundedCornerShape(22.dp))
                                    .clickable { onUpdateLayout(layout.copy(showCarousel = !layout.showCarousel)) }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                    Text(
                                        text = "启用轮播图",
                                        color = textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "关闭后首页顶部将直接展示下方组件",
                                        color = textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                                PrismMinimalSwitch(
                                    checked = layout.showCarousel,
                                    onCheckedChange = { onUpdateLayout(layout.copy(showCarousel = it)) },
                                    darkSurface = isDark
                                )
                            }
                        }

                        item(key = "section_modules") {
                            Text(
                                text = "组件排序与显示",
                                color = textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 2.dp)
                            )
                        }

                        itemsIndexed(moduleEntries, key = { _, item -> item.first }) { idx, (moduleKey, title, subtitle) ->
                            val isHidden = moduleKey in layout.hiddenModuleKeys
                            val canMoveUp = idx > 0
                            val canMoveDown = idx < moduleEntries.lastIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem()
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(if (isHidden) cardHiddenBg else cardBg)
                                    .border(0.6.dp, rimBrush, RoundedCornerShape(22.dp))
                                    .clickable { toggleModule(moduleKey) }
                                    .padding(horizontal = 15.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = title,
                                            color = if (isHidden) textPrimary.copy(alpha = 0.50f) else textPrimary,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isHidden) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(textSecondary.copy(alpha = 0.16f))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "已隐藏",
                                                    color = textSecondary,
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = subtitle,
                                        color = if (isHidden) textSecondary.copy(alpha = 0.62f) else textSecondary,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    LiquidGlassCircleButton(
                                        onClick = { if (canMoveUp) moveModule(idx, -1) },
                                        backdrop = editorBackdrop,
                                        size = 32.dp,
                                        tintColor = com.prism.player.ui.components.PrismGlassTint.control(isDark, isPureGlass),
                                        modifier = Modifier.graphicsLayer { alpha = if (canMoveUp) 1f else 0.34f }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowUp,
                                            contentDescription = "上移",
                                            tint = textPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    LiquidGlassCircleButton(
                                        onClick = { if (canMoveDown) moveModule(idx, 1) },
                                        backdrop = editorBackdrop,
                                        size = 32.dp,
                                        tintColor = com.prism.player.ui.components.PrismGlassTint.control(isDark, isPureGlass),
                                        modifier = Modifier.graphicsLayer { alpha = if (canMoveDown) 1f else 0.34f }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = "下移",
                                            tint = textPrimary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                com.prism.player.ui.components.GlassChip(
                                    text = if (isHidden) "显示" else "隐藏",
                                    selected = isHidden,
                                    onClick = { toggleModule(moduleKey) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

package com.prism.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import com.prism.player.ui.components.PrismSprings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import com.prism.player.ui.components.LiquidGlassAnchoredMenuPopup
import com.prism.player.ui.components.liquidMenuRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.prism.player.ui.components.CardPlacement
import com.prism.player.ui.components.glassSource
import com.prism.player.ui.components.rememberCardImageRequest
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.prism.player.ui.components.LiquidGlassCircleButton
import com.prism.player.ui.components.fluidGlassPress
import com.prism.player.ui.components.liquidSwellPress
import com.prism.player.ui.components.prismGlassRimBrush
import com.prism.player.ui.theme.LocalVisualStyle
import com.prism.player.ui.theme.VisualStyle
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.prism.player.core.cache.ImageCacheHelper
import com.prism.player.core.server.LibrarySortMode
import com.prism.player.core.server.LibrarySortOrder
import com.prism.player.core.server.MediaItem
import com.prism.player.core.server.MediaLibraryView
import com.prism.player.ui.components.GlassChip
import com.prism.player.ui.components.PosterOriginBounds
import com.prism.player.ui.components.PlaybackSourceAnchor
import com.prism.player.ui.components.repaintBoundary
import com.prism.player.ui.theme.AmbientDiffusionBackground
import com.prism.player.ui.theme.AmbientPalette
import com.prism.player.ui.theme.LocalIsDarkTheme
import com.prism.player.ui.theme.rememberPosterAmbient
import java.util.Locale

/**
 * Full-screen secondary Browse page (二级分类页面).
 * v0.10.0：支持 StartIndex + Limit 完整分页加载（触底自动续载 + 底部分页快捷栏跳页）。
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun LibraryBrowseScreen(
    server: com.prism.player.core.server.MediaServerConfig?,
    toggleFavorite: (MediaItem) -> Unit,
    togglePlayed: (MediaItem) -> Unit,
    playItem: (MediaItem, PlaybackSourceAnchor?) -> Unit,
    view: MediaLibraryView,
    items: List<MediaItem>,
    totalCount: Int,
    currentPage: Int,
    pageSize: Int,
    isLoadingMore: Boolean,
    scrollResetNonce: Int = 0,
    sortMode: LibrarySortMode,
    sortOrder: LibrarySortOrder,
    searchQuery: String,
    isLoading: Boolean,
    enablePosterDiffusion: Boolean,
    posterColumns: Int = 3,
    showRatingBadge: Boolean = true,
    onBack: () -> Unit,
    onChangeSort: (LibrarySortMode, LibrarySortOrder) -> Unit,
    onChangeQuery: (String) -> Unit,
    onLoadMore: () -> Unit,
    onJumpToPage: (Int) -> Unit,
    onOpenDetail: (MediaItem, PosterOriginBounds?) -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val surface = MaterialTheme.colorScheme.surface
    var showSearch by remember { mutableStateOf(false) }

    var tab by remember(view.id) { androidx.compose.runtime.mutableIntStateOf(0) }
    var path by remember(view.id) { mutableStateOf(emptyList<MediaItem>()) }
    var request by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val api = remember { com.prism.player.core.server.MediaServerClient() }
    var sectionItems by remember(tab,path) { mutableStateOf(emptyList<MediaItem>()) }
    var more by remember(tab,path) { mutableStateOf(false) }
    var failed by remember(tab,path) { mutableStateOf(false) }
    var fetching by remember(tab,path) { mutableStateOf(false) }
    var sortOpen by remember { mutableStateOf(false) }
    var menu by remember(tab,path) { mutableStateOf<MediaItem?>(null) }
    var origin by remember { mutableStateOf<PosterOriginBounds?>(null) }
    val shown = if (tab == 0) items else sectionItems
    val group = path.lastOrNull()
    fun leave() {
        if (path.isNotEmpty()) path = path.dropLast(1)
        else if (tab != 0) tab = 0 else onBack()
    }
    androidx.activity.compose.BackHandler(tab != 0) { leave() }
    LaunchedEffect(tab, path, request, server?.id) {
        if (tab == 0 || server == null) return@LaunchedEffect
        fetching = true
        failed = false
        try {
            val page = api.browseSection(server,view.id,tab,group?.id,sectionItems.size)
            val previous = sectionItems.size
            sectionItems = (sectionItems + page.items).distinctBy { it.id }
            more = sectionItems.size > previous && sectionItems.size < page.totalCount
        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
        catch (_: Exception) { failed = true }
        finally { fetching = false }
    }
    val cols = com.prism.player.ui.theme.rememberPrismAdaptiveInfo().posterColumns(posterColumns)
    val gridState = rememberLazyGridState()
    LaunchedEffect(tab,path) { gridState.scrollToItem(0) }

    // 宽屏至少提前两行加载下一页。
    val shouldLoadMore by remember(items.size, totalCount, isLoading, isLoadingMore, cols) {
        derivedStateOf {
            val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            items.isNotEmpty() && !isLoading && !isLoadingMore && items.size < totalCount && lastVisible >= items.size - maxOf(12, cols * 2)
        }
    }
    LaunchedEffect(shouldLoadMore,tab) {
        if (tab == 0 && shouldLoadMore) onLoadMore()
    }
    LaunchedEffect(scrollResetNonce) {
        if (scrollResetNonce > 0) gridState.scrollToItem(0)
    }

    val ambient = rememberPosterAmbient(
        imageUrl = items.firstOrNull()?.primaryUrl,
        enabled = enablePosterDiffusion,
        isDark = isDark
    )

    val browseBgBackdrop = rememberLayerBackdrop()
    val isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS
    val chipRimBrush = remember(isDark, isPureGlass) {
        prismGlassRimBrush(isDark = isDark, isPureGlass = isPureGlass, topLeftAlpha = if (isDark) 0.24f else 0.26f)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 独立背景采样层（绝不包裹网格）
        Box(modifier = Modifier.fillMaxSize().glassSource(browseBgBackdrop)) {
            AmbientDiffusionBackground(
                palette = if (enablePosterDiffusion || isDark) ambient else AmbientPalette.DefaultLight,
                isDark = isDark
            )
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LiquidGlassCircleButton(
                    onClick = { leave() },
                    backdrop = browseBgBackdrop,
                    size = 42.dp
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = textPrimary, modifier = Modifier.size(20.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group?.name ?: view.name,
                        color = textPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            tab != 0 -> "已加载 ${shown.size} 项"
                            isLoading && items.isEmpty() -> "加载中..."
                            totalCount > 0 -> "共 $totalCount 部 · 已加载 ${items.size} 部"
                            else -> "已加载 ${items.size} 部"
                        },
                        color = textSecondary,
                        fontSize = 11.sp
                    )
                }
                if (tab == 0) {
                    Box {
                        LiquidGlassCircleButton(
                            onClick = { sortOpen = true },
                            backdrop = browseBgBackdrop,
                            size = 42.dp
                        ) {
                            Icon(
                                Icons.Rounded.SwapVert,
                                contentDescription = "排序",
                                tint = textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        val sortPopupOffsetY = with(LocalDensity.current) { 48.dp.roundToPx() }
                        LiquidGlassAnchoredMenuPopup(
                            expanded = sortOpen,
                            onDismissRequest = { sortOpen = false },
                            transformOrigin = TransformOrigin(0.92f, 0f),
                            alignment = Alignment.TopEnd,
                            offset = IntOffset(0, sortPopupOffsetY),
                            backdrop = browseBgBackdrop,
                            width = 220.dp
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                                    .clip(CircleShape)
                                    .background(textPrimary.copy(alpha = 0.08f))
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(
                                    LibrarySortOrder.DESCENDING to "降序 ↓",
                                    LibrarySortOrder.ASCENDING to "升序 ↑"
                                ).forEach { (ord, label) ->
                                    val selectedOrd = sortOrder == ord
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(if (selectedOrd) surface.copy(alpha = 0.92f) else Color.Transparent)
                                            .clickable {
                                                sortOpen = false
                                                onChangeSort(sortMode, ord)
                                            }
                                            .padding(vertical = 7.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 12.sp,
                                            fontWeight = if (selectedOrd) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selectedOrd) textPrimary else textSecondary
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(
                                color = textPrimary.copy(alpha = 0.08f),
                                thickness = 0.5.dp
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 360.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                LibrarySortMode.entries.forEach { mode ->
                                    val active = sortMode == mode
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .liquidMenuRow {
                                                sortOpen = false
                                                onChangeSort(mode, sortOrder)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = mode.label,
                                            fontSize = 14.sp,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (active) textPrimary else textSecondary
                                        )
                                        if (active) {
                                            Text(
                                                text = "✓",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                LiquidGlassCircleButton(
                    onClick = {
                        if (tab != 0) { tab = 0; path = emptyList() }
                        showSearch = !showSearch
                        if (!showSearch && searchQuery.isNotEmpty()) onChangeQuery("")
                    },
                    backdrop = browseBgBackdrop,
                    size = 42.dp
                ) {
                    Icon(
                        if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                        contentDescription = "筛选",
                        tint = textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedVisibility(visible = showSearch) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onChangeQuery,
                    placeholder = { Text("在「${view.name}」中搜索...", fontSize = 13.sp) },
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = textPrimary.copy(alpha = 0.35f),
                        unfocusedBorderColor = textSecondary.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            androidx.compose.foundation.layout.BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .clip(CircleShape)
                    .background(textPrimary.copy(alpha = .075f))
                    .padding(3.dp)
            ) {
                val segTabs = listOf("节目", "类型", "文件夹")
                val segWidth = maxWidth / segTabs.size
                val pillOffset by androidx.compose.animation.core.animateDpAsState(
                    targetValue = segWidth * tab,
                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 420f),
                    label = "browseTabPillOffset"
                )
                Box(
                    modifier = Modifier
                        .offset(x = pillOffset)
                        .width(segWidth)
                        .height(36.dp)
                        .clip(CircleShape)
                        .background(surface.copy(alpha = .92f))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    segTabs.forEachIndexed { index, label ->
                        val labelColor by androidx.compose.animation.animateColorAsState(
                            targetValue = if (tab == index) textPrimary else textSecondary,
                            animationSpec = androidx.compose.animation.core.tween(180),
                            label = "browseTabColor_$index"
                        )
                        Box(
                            Modifier
                                .weight(1f)
                                .height(36.dp)
                                .clip(CircleShape)
                                .clickable {
                                    tab = index
                                    path = emptyList()
                                    showSearch = false
                                    if (searchQuery.isNotEmpty()) onChangeQuery("")
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                label,
                                fontSize = 13.sp,
                                color = labelColor,
                                fontWeight = if (tab == index) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
            val selected = menu
            if (selected != null) {
                LiquidGlassAnchoredMenuPopup(true, { menu = null }, alignment = Alignment.Center,
                    backdrop = browseBgBackdrop, width = 210.dp) {
                    @Composable fun action(title: String, run: () -> Unit) {
                        Text(title, Modifier.fillMaxWidth().liquidMenuRow { menu = null; run() }.padding(14.dp),
                            color = textPrimary, fontSize = 14.sp)
                    }
                    Text(selected.name, Modifier.padding(horizontal = 14.dp, vertical = 6.dp), color = textSecondary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    action("查看详情") { onOpenDetail(selected, origin) }
                    if (selected.type != "Series") action("立即播放") {
                        val anchor = origin?.let {
                            PlaybackSourceAnchor(
                                bounds = androidx.compose.ui.geometry.Rect(it.left, it.top, it.left + it.width, it.top + it.height),
                                isCard = true, cornerRadiusDp = it.cornerRadiusDp, coverFlight = true,
                                imageUrl = selected.primaryUrl.ifBlank { selected.backdropUrl },
                                imageItemId = selected.id, imageType = "primary",
                                imageTag = selected.primaryTag, imageSizeTier = "w600"
                            )
                        }
                        playItem(selected, anchor)
                    }
                    action(if (selected.isFavorite) "取消收藏" else "收藏") {
                        toggleFavorite(selected)
                        sectionItems = sectionItems.map { if (it.id == selected.id) it.copy(isFavorite = !it.isFavorite) else it }
                    }
                    action(if (selected.isPlayed) "标记未看" else "标记已看") {
                        togglePlayed(selected)
                        sectionItems = sectionItems.map { if (it.id == selected.id) it.copy(isPlayed = !it.isPlayed) else it }
                    }
                }
            }

            if ((if (tab == 0) isLoading else fetching) && shown.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = textSecondary)
                }
            } else if (shown.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(if (failed) "读取失败，点此重试" else "没有找到匹配的作品", Modifier.clickable(enabled = failed) { request++ }, color = textSecondary, fontSize = 14.sp)
                }
            } else {
                val bounceEnabled = LocalPosterSettings.current.enableListOverscroll
                val bounceScope = rememberCoroutineScope()
                var overscrollY by remember(bounceEnabled) { androidx.compose.runtime.mutableFloatStateOf(0f) }
                var waveTilt by remember(bounceEnabled) { androidx.compose.runtime.mutableFloatStateOf(0f) }
                val maxOverscrollPx = with(LocalDensity.current) { 58.dp.toPx() }
                val maxWavePx = with(LocalDensity.current) { 18.dp.toPx() }
                val seenItemIds = remember(view.id, tab, group?.id) { mutableSetOf<String>() }
                val qBounceConnection = if (!bounceEnabled) null else remember(maxOverscrollPx, maxWavePx) {
                    object : NestedScrollConnection {
                        // Write drag deltas synchronously. Only the spring back needs a coroutine.
                        private var bounce: kotlinx.coroutines.Job? = null
                        private var wave: kotlinx.coroutines.Job? = null

                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                            if (source != NestedScrollSource.UserInput) return Offset.Zero
                            bounce?.cancel()
                            bounce = null
                            wave?.cancel()
                            wave = null
                            val cur = overscrollY
                            if (abs(cur) > 0.5f && cur * available.y < 0f) {
                                val next = (cur + available.y * 0.55f).coerceIn(minOf(cur, 0f), maxOf(cur, 0f))
                                overscrollY = next
                                return Offset(0f, (next - cur) / 0.55f)
                            }
                            return Offset.Zero
                        }

                        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                            if (abs(consumed.y) > 0.5f) {
                                val impulse = (consumed.y * 0.22f).coerceIn(-maxWavePx, maxWavePx)
                                waveTilt = (waveTilt * 0.65f + impulse * 0.35f).coerceIn(-maxWavePx, maxWavePx)
                            }
                            if (source == NestedScrollSource.UserInput && abs(available.y) > 0.5f) {
                                val cur = overscrollY
                                val resistance = (1f - (abs(cur) / (maxOverscrollPx * 1.45f)).coerceIn(0f, 0.85f)) * 0.44f
                                overscrollY = (cur + available.y * resistance).coerceIn(-maxOverscrollPx, maxOverscrollPx)
                                return Offset(0f, available.y)
                            }
                            return Offset.Zero
                        }

                        override suspend fun onPreFling(available: Velocity): Velocity {
                            if (overscrollY != 0f) {
                                bounce?.cancel()
                                bounce = bounceScope.launch {
                                    androidx.compose.animation.core.animate(
                                        overscrollY, 0f, animationSpec = spring(dampingRatio = 0.56f, stiffness = 290f)
                                    ) { value, _ -> overscrollY = value }
                                }
                            }
                            return Velocity.Zero
                        }

                        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                            if (waveTilt != 0f) {
                                wave?.cancel()
                                wave = bounceScope.launch {
                                    androidx.compose.animation.core.animate(
                                        waveTilt, 0f, animationSpec = spring(dampingRatio = 0.52f, stiffness = 240f)
                                    ) { value, _ -> waveTilt = value }
                                }
                            }
                            return Velocity.Zero
                        }
                    }
                }
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(cols),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
                    modifier = Modifier.fillMaxSize().navigationBarsPadding().then(
                        if (qBounceConnection == null) Modifier else Modifier
                            .nestedScroll(qBounceConnection)
                            .graphicsLayer {
                                val dy = overscrollY
                                if (abs(dy) > 0.2f) {
                                    val frac = (abs(dy) / maxOverscrollPx).coerceIn(0f, 1f)
                                    translationY = dy
                                    scaleY = 1f + frac * 0.016f
                                    scaleX = 1f - frac * 0.008f
                                    transformOrigin = TransformOrigin(0.5f, if (dy > 0f) 0f else 1f)
                                }
                            }
                    )
                ) {
                    itemsIndexed(shown, key = { _, it -> it.id }, contentType = { _, _ -> "poster" }) { index, item ->
                        val cardPlacement = remember { CardPlacement() }
                        val posterInteraction = remember { MutableInteractionSource() }
                        // Keep staggered entry for initial layout, avoid delaying newly
                        // visible posters and starting springs during a fast fling.
                        val alreadySeen = remember(item.id) { gridState.isScrollInProgress || item.id in seenItemIds }
                        val enterAnim = remember(item.id) { Animatable(if (alreadySeen) 1f else 0f) }
                        val colIdx = index % cols
                        LaunchedEffect(item.id) {
                            seenItemIds.add(item.id)
                            if (!alreadySeen) {
                                val staggerMs = (colIdx * 62L + ((index / cols) % 3) * 18L).coerceAtMost(210L)
                                if (staggerMs > 0L) delay(staggerMs)
                                enterAnim.animateTo(
                                    targetValue = 1f,
                                    animationSpec = spring(dampingRatio = 0.60f, stiffness = 270f)
                                )
                            }
                        }
                        val liftPx = with(LocalDensity.current) { 38.dp.toPx() }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = tween(260, easing = FastOutSlowInEasing),
                                    placementSpec = spring(dampingRatio = 0.64f, stiffness = 300f)
                                )
                                .graphicsLayer {
                                    val p = enterAnim.value
                                    val waveLag = waveTilt * (colIdx.toFloat() / (cols - 1).coerceAtLeast(1).toFloat())
                                    if (p < 0.999f) {
                                        val s = 0.86f + 0.14f * p
                                        scaleX = s
                                        scaleY = s
                                        translationY = (1f - p) * liftPx + waveLag
                                        alpha = (p * 1.25f).coerceIn(0f, 1f)
                                    } else if (abs(waveLag) > 0.2f) {
                                        translationY = waveLag
                                    }
                                }
                                .fluidGlassPress(
                                    interactionSource = posterInteraction,
                                    pressedScale = 0.975f,
                                    squash = 0.025f
                                )
                                .combinedClickable(
                                    interactionSource = posterInteraction,
                                    indication = null,
                                    onLongClick = {
                                        if (item.type !in listOf("Genre","Folder")) {
                                            origin = cardPlacement.bounds()?.let { PosterOriginBounds.fromRect(it,15f,item.primaryUrl,"category_${view.id}_${item.id}") }
                                            menu = item
                                        }
                                    },
                                    onClick = {
                                    val origin = cardPlacement.bounds()?.let {
                                        PosterOriginBounds.fromRect(
                                            rect = it,
                                            cornerRadiusDp = 15f,
                                            imageUrl = item.primaryUrl.ifBlank { item.backdropUrl },
                                            scopeKey = "category_${view.id}_${item.id}"
                                        )
                                    }
                                    if (item.type == "Genre" || item.type == "Folder") path = path + item
                                    else onOpenDetail(item, origin)
                                })
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(2f / 3f)
                                    .then(cardPlacement.modifier)
                                    .clip(RoundedCornerShape(15.dp))
                                    .background(surface)
                            ) {
                                if (item.type in listOf("Genre","Folder")) Text(item.name.take(2), Modifier.align(Alignment.Center), fontSize = 23.sp, color = textSecondary)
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
                                    contentScale = ContentScale.Crop,
                                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                                    modifier = Modifier.fillMaxSize()
                                )
                                PosterCorners(item, showRatingBadge)
                            }
                            Spacer(modifier = Modifier.height(5.dp))
                            Text(
                                text = item.name,
                                color = textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            item.year?.let { y ->
                                Text(text = "$y", color = textSecondary, fontSize = 10.sp)
                            }
                        }
                    }

                    // 触底自动无限滚动加载指示器（已按需求移除多余的上一页/下一页翻页栏）
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (tab != 0) {
                                if (more || failed || fetching) Text(if (fetching) "加载中…" else if (failed) "重试" else "加载更多",
                                    Modifier.clickable(enabled = !fetching) { request++ }.padding(12.dp), color = textPrimary)
                            } else if (isLoadingMore) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text("正在加载更多...", color = textSecondary, fontSize = 12.sp)
                                }
                            } else if (totalCount > 0 && items.size >= totalCount) {
                                Text("已加载全部 $totalCount 部", color = textSecondary.copy(alpha = 0.72f), fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

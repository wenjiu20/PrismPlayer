package com.prism.player.ui.screens

import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.foundation.layout.offset

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import coil.compose.AsyncImage
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.prism.player.core.cache.ImageCacheHelper
import com.prism.player.core.server.MediaItem
import com.prism.player.core.server.MediaSeason
import com.prism.player.core.settings.PrismSettings
import com.prism.player.ui.components.GlassChip
import com.prism.player.ui.components.LiquidGlassCircleButton
import com.prism.player.ui.components.LiquidGlassSurface
import com.prism.player.ui.components.liquidSwellPress
import com.prism.player.ui.components.prismGlassRimBrush
import com.prism.player.ui.components.diffusionLayer
import com.prism.player.ui.components.glassSource
import com.prism.player.ui.components.repaintBoundary
import com.prism.player.ui.theme.AmbientDiffusionBackground
import com.prism.player.ui.theme.AmbientPalette
import com.prism.player.ui.theme.LocalIsDarkTheme
import com.prism.player.ui.theme.LocalVisualStyle
import com.prism.player.ui.theme.PrismColors
import com.prism.player.ui.theme.VisualStyle
import com.prism.player.ui.theme.rememberPosterAmbient
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 详情页与选集页共用的 16:9 单集缩略图组件。
 * 当单集缺少独立剧照或加载失败时，自动无感回退加载所属剧集的主背景图 / 主封面，
 * 彻底杜绝灰白空卡片。
 */
@Composable
internal fun EpisodeThumbnailBox(
    episode: MediaItem,
    fallbackUrl: String,
    isSelected: Boolean = false,
    showDuration: Boolean = true,
    showPlayIconWhenSelected: Boolean = false,
    cornerRadiusDp: Int = 16,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val shape = RoundedCornerShape(cornerRadiusDp.dp)
    val preferredUrl = remember(episode.id, episode.primaryTag, episode.primaryUrl, episode.backdropTag, episode.backdropUrl, fallbackUrl) {
        when {
            !episode.primaryTag.isNullOrBlank() && episode.primaryUrl.isNotBlank() -> episode.primaryUrl
            !episode.backdropTag.isNullOrBlank() && episode.backdropUrl.isNotBlank() -> episode.backdropUrl
            episode.primaryUrl.isNotBlank() -> episode.primaryUrl
            else -> fallbackUrl
        }
    }
    var useFallback by remember(preferredUrl, fallbackUrl) { mutableStateOf(false) }
    val activeModel = if (useFallback && fallbackUrl.isNotBlank()) fallbackUrl else preferredUrl
    val watched = episode.isPlayed || episode.progress >= 0.90f

    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .clip(shape)
            .background(if (isDark) Color(0xFF141926) else Color(0xFFDFE3EC))
            .border(
                width = if (isSelected) 1.5.dp else 0.55.dp,
                color = if (isSelected) PrismColors.AccentBlue.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.22f),
                shape = shape
            )
    ) {
        if (activeModel.isNotBlank()) {
            AsyncImage(
                model = activeModel,
                contentDescription = episode.name,
                contentScale = ContentScale.Crop,
                onError = {
                    if (!useFallback && fallbackUrl.isNotBlank() && activeModel != fallbackUrl) {
                        useFallback = true
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        // 柔和底部暗角保护角标与进度条
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.00f to Color.Black.copy(alpha = 0.14f),
                        0.45f to Color.Transparent,
                        1.00f to Color.Black.copy(alpha = 0.56f)
                    )
                )
        )
        episode.episodeNumber?.let { epNum ->
            if (!showDuration) {
                Text(epNum.toString().padStart(2, '0'), color = Color.White,
                    fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                        .clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = .38f))
                        .padding(horizontal = 5.dp, vertical = 2.dp))
            } else
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color.Black.copy(alpha = 0.54f))
                    .border(0.5.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(7.dp))
                    .padding(horizontal = 6.5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "第 $epNum 集",
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        if (showPlayIconWhenSelected && isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(PrismColors.AccentBlue),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.White, modifier = Modifier.size(14.dp))
            }
        } else if (watched) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(7.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.28f))
                    .border(1.6.dp, Color(0xFF22C55E), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "已观看",
                    tint = Color(0xFF22C55E),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        if (showDuration && episode.runtimeMinutes > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 7.dp, bottom = if (episode.progress > 0f && !watched) 8.dp else 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.52f))
                    .padding(horizontal = 5.5.dp, vertical = 1.5.dp)
            ) {
                Text(
                    text = "${episode.runtimeMinutes}分钟",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        if (episode.progress > 0f && !watched) {
            LinearProgressIndicator(
                progress = { episode.progress },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(bottomStart = cornerRadiusDp.dp, bottomEnd = cornerRadiusDp.dp)),
                color = if (isSelected) Color.White else MaterialTheme.colorScheme.primary,
                trackColor = Color.White.copy(alpha = 0.24f)
            )
        }
    }
}

/**
 * 棱镜专属全屏「沉浸式冰雾选集页」：
 * - 延续所属剧集的柔光模糊海报与连续冰雾氛围弥散背景；
 * - 顶部两侧通透液态玻璃返回/更多圆球（支持搜索、仅看未播、倒序）；
 * - 紧凑头部概览 + 纵向 18dp 圆角清透玻璃剧集横卡列表。
 */
@Composable
fun EpisodeListScreen(
    seriesItem: MediaItem,
    settings: PrismSettings,
    seasons: List<MediaSeason>,
    episodes: List<MediaItem>,
    initialSeasonIndex: Int,
    isLoading: Boolean,
    onBack: () -> Unit,
    onSelectSeason: (MediaSeason) -> Unit,
    onPlayEpisode: (MediaItem) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isDark = LocalIsDarkTheme.current
    val isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant

    val ambient = rememberPosterAmbient(
        imageUrl = seriesItem.primaryUrl.ifBlank { seriesItem.backdropUrl },
        enabled = settings.enablePosterDiffusion,
        isDark = isDark
    )
    val ambientPalette = if (settings.enablePosterDiffusion || isDark) ambient else AmbientPalette.DefaultLight
    val fallbackBackdrop = seriesItem.heroBackdropUrl.ifBlank { seriesItem.backdropUrl }.ifBlank { seriesItem.primaryUrl }
    val posterUrl = seriesItem.primaryUrl.ifBlank { seriesItem.backdropUrl }

    var selectedSeasonIdx by remember(seriesItem.id) {
        mutableIntStateOf(initialSeasonIndex.coerceIn(0, (seasons.size - 1).coerceAtLeast(0)))
    }
    var showSeasonMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var unwatchedOnly by remember { mutableStateOf(false) }
    var reverseOrder by remember { mutableStateOf(false) }

    val unwatchedCount = remember(episodes) {
        episodes.count { !it.isPlayed && it.progress < 0.90f }
    }
    val filteredEpisodes = remember(episodes, searchQuery, unwatchedOnly, reverseOrder) {
        val q = searchQuery.trim().lowercase()
        val list = episodes.filter { ep ->
            val watchOk = !unwatchedOnly || (!ep.isPlayed && ep.progress < 0.90f)
            val queryOk = q.isEmpty() ||
                ep.name.lowercase().contains(q) ||
                ep.overview.lowercase().contains(q) ||
                (ep.episodeNumber?.toString()?.contains(q) == true)
            watchOk && queryOk
        }
        if (reverseOrder) list.reversed() else list
    }

    val listState = rememberLazyListState()
    val groupRowState = rememberLazyListState()
    var stickyHeaderHeightPx by remember { mutableIntStateOf(with(density) { 48.dp.roundToPx() }) }
    var activeGroupIndex by remember { mutableIntStateOf(0) }
    var programmaticTargetGroup by remember { mutableStateOf<Int?>(null) }
    var isProgrammaticScrolling by remember { mutableStateOf(false) }
    var scrollJob by remember { mutableStateOf<Job?>(null) }
    var scrollRequestId by remember { mutableIntStateOf(0) }

    val episodeGroups = remember(filteredEpisodes) {
        buildEpisodeRangeGroups(filteredEpisodes, groupSize = 10)
    }
    val showGroupBar = episodeGroups.isNotEmpty()
    val hasFiltersItem = showSearchBar || unwatchedOnly || reverseOrder || searchQuery.isNotBlank()
    val groupHeaderLazyIndex = 1 + if (hasFiltersItem) 1 else 0
    val firstEpisodeLazyIndex = groupHeaderLazyIndex + if (showGroupBar) 1 else 0

    LaunchedEffect(seriesItem.id, selectedSeasonIdx, searchQuery, unwatchedOnly, reverseOrder) {
        scrollRequestId++
        scrollJob?.cancel()
        scrollJob = null
        programmaticTargetGroup = null
        isProgrammaticScrolling = false
        activeGroupIndex = 0
        listState.scrollToItem(0)
        groupRowState.scrollToItem(0)
    }

    LaunchedEffect(episodeGroups) {
        if (episodeGroups.isEmpty()) {
            activeGroupIndex = 0
            programmaticTargetGroup = null
        } else {
            activeGroupIndex = activeGroupIndex.coerceIn(0, episodeGroups.lastIndex)
            if (programmaticTargetGroup != null && programmaticTargetGroup!! >= episodeGroups.size) {
                programmaticTargetGroup = null
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { inProgress ->
            if (inProgress && !isProgrammaticScrolling) {
                programmaticTargetGroup = null
            }
        }
    }

    val epColumns = com.prism.player.ui.theme.rememberPrismAdaptiveInfo().episodeListColumns
    val visibleGroupIndex by remember(epColumns, 
        episodeGroups,
        firstEpisodeLazyIndex,
        stickyHeaderHeightPx,
        filteredEpisodes.size
    ) {
        derivedStateOf {
            if (episodeGroups.isEmpty() || filteredEpisodes.isEmpty()) return@derivedStateOf 0
            val visibleItems = listState.layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) return@derivedStateOf 0
            val epRowCount = if (filteredEpisodes.isEmpty()) 0 else (filteredEpisodes.size + epColumns - 1) / epColumns
            val lastEpisodeLazyIndex = firstEpisodeLazyIndex + (epRowCount - 1).coerceAtLeast(0)
            if (!listState.canScrollForward &&
                listState.canScrollBackward &&
                visibleItems.lastOrNull()?.index == lastEpisodeLazyIndex
            ) {
                return@derivedStateOf episodeGroups.lastIndex
            }
            val anchor = visibleItems.firstOrNull { info ->
                info.index >= firstEpisodeLazyIndex && (info.offset + info.size) > (stickyHeaderHeightPx + 4)
            } ?: visibleItems.firstOrNull { info ->
                info.index >= firstEpisodeLazyIndex
            } ?: return@derivedStateOf 0
            val rowIdx = (anchor.index - firstEpisodeLazyIndex).coerceAtLeast(0)
            val epListIdx = (rowIdx * epColumns).coerceIn(0, filteredEpisodes.lastIndex)
            (epListIdx / 10).coerceIn(0, episodeGroups.lastIndex)
        }
    }

    LaunchedEffect(visibleGroupIndex, programmaticTargetGroup, isProgrammaticScrolling, episodeGroups.size) {
        if (episodeGroups.isEmpty()) {
            activeGroupIndex = 0
        } else if (programmaticTargetGroup == null && !isProgrammaticScrolling) {
            activeGroupIndex = visibleGroupIndex.coerceIn(0, episodeGroups.lastIndex)
        }
    }

    LaunchedEffect(activeGroupIndex, episodeGroups.size) {
        if (episodeGroups.isEmpty()) return@LaunchedEffect
        val safeIdx = activeGroupIndex.coerceIn(0, episodeGroups.lastIndex)
        val info = groupRowState.layoutInfo
        val itemInfo = info.visibleItemsInfo.firstOrNull { it.index == safeIdx }
        val isFullyVisible = itemInfo != null &&
            itemInfo.offset >= info.viewportStartOffset &&
            (itemInfo.offset + itemInfo.size) <= info.viewportEndOffset
        if (!isFullyVisible) {
            groupRowState.animateScrollToItem((safeIdx - 1).coerceAtLeast(0))
        }
    }

    val isGroupBarPinned by remember(groupHeaderLazyIndex) {
        derivedStateOf {
            listState.firstVisibleItemIndex > groupHeaderLazyIndex ||
                (listState.firstVisibleItemIndex == groupHeaderLazyIndex &&
                    listState.firstVisibleItemScrollOffset > 0)
        }
    }
    val pinnedBgAlpha by animateFloatAsState(
        targetValue = if (isGroupBarPinned) 1f else 0f,
        animationSpec = tween(180),
        label = "episodeGroupBarPinnedAlpha"
    )

    val pageBackdrop = rememberLayerBackdrop()
    val bgBackdrop = rememberLayerBackdrop()
    val cardRimBrush = remember(isDark, isPureGlass) {
        prismGlassRimBrush(
            isDark = isDark,
            isPureGlass = isPureGlass,
            topLeftAlpha = if (isDark) 0.36f else 0.42f
        )
    }
    val epCardBg = remember(isDark, isPureGlass) {
        Brush.linearGradient(
            colors = if (isDark) {
                listOf(
                    Color.Black.copy(alpha = if (isPureGlass) 0.24f else 0.30f),
                    Color.Black.copy(alpha = if (isPureGlass) 0.16f else 0.22f)
                )
            } else {
                listOf(
                    Color.White.copy(alpha = if (isPureGlass) 0.32f else 0.42f),
                    Color.White.copy(alpha = if (isPureGlass) 0.18f else 0.28f)
                )
            },
            start = Offset.Zero,
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        )
    }

    var seasonPillAnchor by remember { mutableStateOf(IntOffset.Zero) }
    var seasonPillHeightPx by remember { mutableIntStateOf(0) }
    androidx.activity.compose.BackHandler(enabled = showSeasonMenu) { showSeasonMenu = false }

    Box(modifier = Modifier.fillMaxSize()) {
        // 供顶栏双圆球与下拉浮层实时透明折射采样
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassSource(pageBackdrop)
        ) {
            // 列表内玻璃只采样同级背景，避免回读包含自身的页面图层。
            Box(modifier = Modifier.fillMaxSize().glassSource(bgBackdrop)) {
                // 底层：海报柔光模糊图 + 连续同色系冰雾弥散层
                if (fallbackBackdrop.isNotBlank()) {
                    AsyncImage(
                        model = ImageCacheHelper.buildCachedImageRequest(
                            context, fallbackBackdrop, seriesItem.id, "backdrop", seriesItem.backdropTag, "w640"
                        ),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .diffusionLayer(28.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                if (isDark) ambientPalette.ambientCanvas.copy(alpha = 0.72f)
                                else ambientPalette.ambientCanvas.copy(alpha = 0.78f)
                            )
                    )
                }
                AmbientDiffusionBackground(
                    palette = ambientPalette,
                    isDark = isDark,
                    modifier = Modifier.fillMaxSize().background(Color.Transparent)
                )
                if (fallbackBackdrop.isNotBlank()) {
                    val fade by remember { androidx.compose.runtime.derivedStateOf {
                        if (listState.firstVisibleItemIndex > 0) 0f else
                            (1f - listState.firstVisibleItemScrollOffset / with(density) { 160.dp.toPx() }).coerceIn(0f, 1f)
                    } }
                    if (fade > 0f) Box(Modifier.fillMaxWidth().height(330.dp)
                        .then(Modifier.graphicsLayer { alpha = fade })) {
                        AsyncImage(model = fallbackBackdrop, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize())
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = .18f), .28f to Color.Transparent,
                            .64f to ambientPalette.ambientCanvas.copy(alpha = .68f),
                            1f to ambientPalette.ambientCanvas)))
                    }
                }
                // 二次柔化遮罩保证浅色文字阅读对比清晰
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.35f to ambientPalette.ambientCanvas.copy(alpha = if (isDark) 0.24f else 0.18f),
                                1.00f to ambientPalette.ambientCanvas.copy(alpha = if (isDark) 0.42f else 0.34f)
                            )
                        )
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(top = 56.dp)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 紧凑头部概览
                item(key = "header") {
                    val artwork = seriesItem.logoUrl
                    if (!artwork.isNullOrBlank()) {
                        AsyncImage(model = ImageCacheHelper.buildCachedImageRequest(
                            context, artwork, seriesItem.id, "logo", seriesItem.logoTag, "w720"
                        ), contentDescription = null, contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(116.dp).padding(horizontal = 52.dp, vertical = 10.dp))
                    } else Spacer(Modifier.height(84.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp)
                            .padding(bottom = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(84.dp)
                                .aspectRatio(2f / 3f)
                                .shadow(
                                    elevation = 10.dp,
                                    shape = RoundedCornerShape(14.dp),
                                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.38f else 0.16f),
                                    spotColor = Color.Black.copy(alpha = if (isDark) 0.38f else 0.16f)
                                )
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isDark) Color(0xFF151B2B) else Color(0xFFE2E6F0))
                                .border(0.6.dp, cardRimBrush, RoundedCornerShape(14.dp))
                        ) {
                            if (posterUrl.isNotBlank()) {
                                AsyncImage(
                                    model = ImageCacheHelper.buildCachedImageRequest(
                                        context, posterUrl, seriesItem.id, "primary", seriesItem.primaryTag, "w360"
                                    ),
                                    contentDescription = seriesItem.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = seriesItem.name,
                                color = textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val metaLine = buildList {
                                seriesItem.year?.let { add("$it") }
                                if (episodes.isNotEmpty()) add("共 ${episodes.size} 集")
                                else seriesItem.episodeCount?.let { add("共 ${it} 集") }
                                if (seriesItem.genres.isNotEmpty()) add(seriesItem.genres.take(2).joinToString(" / "))
                            }.joinToString(" · ")
                            if (metaLine.isNotBlank()) {
                                Text(
                                    text = metaLine,
                                    color = textSecondary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Spacer(modifier = Modifier.height(2.dp))

                            // 季数切换微玻璃胶囊
                            Box {
                                val curSeasonName = seasons.seasonLabel(selectedSeasonIdx, episodes.firstOrNull()?.seasonNumber)
                                val pillLabel = if (unwatchedCount in 1 until episodes.size) {
                                    "$curSeasonName · 未看 $unwatchedCount 集"
                                } else {
                                    "$curSeasonName · ${episodes.size} 集"
                                }
                                val seasonPillInteraction = remember { MutableInteractionSource() }
                                LiquidGlassSurface(
                                    backdrop = bgBackdrop,
                                    shape = CircleShape,
                                    tintColor = null,
                                    blurRadius = 12.dp,
                                    borderWidth = 0.6.dp,
                                    borderAlpha = 0.40f,
                                    modifier = Modifier
                                        .onGloballyPositioned { coords ->
                                            val pos = coords.positionInRoot()
                                            seasonPillAnchor = IntOffset(pos.x.toInt(), pos.y.toInt())
                                            seasonPillHeightPx = coords.size.height
                                        }
                                        .liquidSwellPress(seasonPillInteraction, growth = 8.dp, enabled = seasons.size > 1)
                                        .clickable(
                                            interactionSource = seasonPillInteraction,
                                            indication = null,
                                            enabled = seasons.size > 1
                                        ) { showSeasonMenu = !showSeasonMenu }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = pillLabel,
                                            color = textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (seasons.size > 1) {
                                            Icon(
                                                Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = "切换季",
                                                tint = textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }

                            }
                        }
                    }
                }

                // 可选搜索框与筛选状态条
                if (hasFiltersItem) {
                    item(key = "filters") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (showSearchBar) {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    placeholder = { Text("搜索集数、标题或简介", fontSize = 13.sp) },
                                    leadingIcon = {
                                        Icon(Icons.Rounded.Search, null, tint = textSecondary, modifier = Modifier.size(18.dp))
                                    },
                                    trailingIcon = {
                                        if (searchQuery.isNotEmpty()) {
                                            IconButton(onClick = { searchQuery = "" }) {
                                                Icon(Icons.Rounded.Close, "清空", tint = textSecondary, modifier = Modifier.size(17.dp))
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = CircleShape,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                        unfocusedBorderColor = if (isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.45f),
                                        focusedContainerColor = if (isDark) Color.Black.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.26f),
                                        unfocusedContainerColor = if (isDark) Color.Black.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.18f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (unwatchedOnly || reverseOrder || searchQuery.isNotBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (unwatchedOnly) {
                                        GlassChip("仅看未播", true, { unwatchedOnly = false })
                                    }
                                    if (reverseOrder) {
                                        GlassChip("已倒序", true, { reverseOrder = false })
                                    }
                                    Text(
                                        text = "共匹配 ${filteredEpisodes.size} 集",
                                        color = textSecondary,
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // 吸顶 10 集区间分组栏（>10 集才显示，避免与 pageBackdrop/bgBackdrop 自引用）
                if (showGroupBar) {
                    stickyHeader(key = "episode_groups", contentType = "episode_groups") { _ ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { if (it.height > 0) stickyHeaderHeightPx = it.height }
                                .background(
                                    Brush.verticalGradient(
                                        0.00f to ambientPalette.ambientCanvas.copy(alpha = (if (isDark) 0.96f else 0.96f) * pinnedBgAlpha),
                                        0.82f to ambientPalette.ambientCanvas.copy(alpha = (if (isDark) 0.90f else 0.90f) * pinnedBgAlpha),
                                        1.00f to ambientPalette.ambientCanvas.copy(alpha = (if (isDark) 0.74f else 0.74f) * pinnedBgAlpha)
                                    )
                                )
                        ) {
                            LazyRow(
                                state = groupRowState,
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(episodeGroups, key = { _, g -> "grp_${g.groupIndex}_${g.label}" }) { _, group ->
                                    val isSelected = activeGroupIndex == group.groupIndex
                                    val pillBg by animateColorAsState(
                                        targetValue = when {
                                            isSelected && isDark -> Color.White.copy(alpha = if (isPureGlass) 0.22f else 0.26f)
                                            isSelected -> Color.White.copy(alpha = if (isPureGlass) 0.56f else 0.68f)
                                            else -> Color.Transparent
                                        },
                                        animationSpec = tween(180),
                                        label = "epGroupPillBg"
                                    )
                                    val pillTextColor by animateColorAsState(
                                        targetValue = when {
                                            isSelected -> textPrimary
                                            else -> textSecondary.copy(alpha = 0.78f)
                                        },
                                        animationSpec = tween(180),
                                        label = "epGroupPillText"
                                    )
                                    val pillRimBrush = remember(isDark, isPureGlass, isSelected) {
                                        prismGlassRimBrush(
                                            isDark = isDark,
                                            isPureGlass = isPureGlass,
                                            topLeftAlpha = when {
                                                isSelected && isDark -> 0.48f
                                                isSelected -> 0.58f
                                                else -> 0.16f
                                            }
                                        )
                                    }
                                    val groupPillInteraction = remember { MutableInteractionSource() }
                                    Box(
                                        modifier = Modifier
                                            .liquidSwellPress(groupPillInteraction, growth = 6.dp)
                                            .height(32.dp)
                                            .clip(CircleShape)
                                            .background(pillBg)
                                            .then(
                                                if (isSelected) {
                                                    Modifier.border(
                                                        width = 0.7.dp,
                                                        brush = pillRimBrush,
                                                        shape = CircleShape
                                                    )
                                                } else Modifier
                                            )
                                            .clickable(
                                                interactionSource = groupPillInteraction,
                                                indication = null
                                            ) {
                                                if (filteredEpisodes.isEmpty()) return@clickable
                                                val targetLazyIndex = firstEpisodeLazyIndex + group.startListIndex / epColumns
                                                val reqId = ++scrollRequestId
                                                scrollJob?.cancel()
                                                programmaticTargetGroup = group.groupIndex
                                                activeGroupIndex = group.groupIndex
                                                isProgrammaticScrolling = true
                                                scrollJob = scope.launch {
                                                    try {
                                                        listState.animateScrollToItem(
                                                            index = targetLazyIndex,
                                                            scrollOffset = -stickyHeaderHeightPx
                                                        )
                                                    } finally {
                                                        if (scrollRequestId == reqId) {
                                                            isProgrammaticScrolling = false
                                                            scrollJob = null
                                                        }
                                                    }
                                                }
                                            }
                                            .padding(horizontal = 13.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = group.label,
                                            color = pillTextColor,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            if (pinnedBgAlpha > 0.01f) {
                                HorizontalDivider(
                                    color = (if (isDark) Color.White else Color.Black)
                                        .copy(alpha = (if (isDark) 0.09f else 0.06f) * pinnedBgAlpha)
                                )
                            }
                        }
                    }
                }

                // 加载态 / 空态 / 纵向通透玻璃剧集横卡
                if (isLoading && episodes.isEmpty()) {
                    item(key = "loading") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                } else if (filteredEpisodes.isEmpty()) {
                    item(key = "empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (episodes.isEmpty()) "暂无剧集数据" else "没有符合筛选条件的剧集",
                                color = textSecondary,
                                fontSize = 13.5.sp
                            )
                            if (unwatchedOnly || searchQuery.isNotBlank()) {
                                GlassChip("重置筛选", true, {
                                    unwatchedOnly = false
                                    searchQuery = ""
                                    showSearchBar = false
                                })
                            }
                        }
                    }
                } else if (epColumns > 1) {
                    val epRows = filteredEpisodes.chunked(epColumns)
                    items(epRows, key = { row -> row.joinToString("_") { it.id } }, contentType = { "episode_row" }) { rowEps ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            rowEps.forEach { ep ->
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(epCardBg)
                                        .border(0.6.dp, cardRimBrush, RoundedCornerShape(18.dp))
                                        .clickable(enabled = !isLoading) { onPlayEpisode(ep) }
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    EpisodeThumbnailBox(
                                        episode = ep,
                                        fallbackUrl = fallbackBackdrop,
                                        showDuration = false,
                                        cornerRadiusDp = 12,
                                        modifier = Modifier.fillMaxWidth(.40f)
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = ep.name.ifBlank { "第 ${ep.episodeNumber ?: "-"} 集" },
                                            color = textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val subMeta = remember(ep.runtimeMinutes, ep.premiereDate) {
                                            buildList {
                                                if (ep.runtimeMinutes > 0) add("${ep.runtimeMinutes}分钟")
                                                ep.premiereDate?.take(10)?.let { raw ->
                                                    runCatching { java.time.LocalDate.parse(raw) }.getOrNull()?.let {
                                                        add("${it.monthValue}月${it.dayOfMonth}日")
                                                    }
                                                }
                                            }.joinToString(" · ")
                                        }
                                        if (subMeta.isNotBlank()) {
                                            Text(
                                                text = subMeta,
                                                color = textSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (ep.overview.isNotBlank()) {
                                            Text(
                                                text = ep.overview,
                                                color = textSecondary.copy(alpha = 0.84f),
                                                fontSize = 11.5.sp,
                                                lineHeight = 15.5.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            if (rowEps.size < epColumns) {
                                repeat(epColumns - rowEps.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    items(filteredEpisodes, key = { it.id }, contentType = { "episode" }) { ep ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(epCardBg)
                                .border(0.6.dp, cardRimBrush, RoundedCornerShape(18.dp))
                                .clickable(enabled = !isLoading) { onPlayEpisode(ep) }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            EpisodeThumbnailBox(
                                episode = ep,
                                fallbackUrl = fallbackBackdrop,
                                showDuration = false,
                                cornerRadiusDp = 12,
                                modifier = Modifier.fillMaxWidth(.36f)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = ep.name.ifBlank { "第 ${ep.episodeNumber ?: "-"} 集" },
                                    color = textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subMeta = remember(ep.runtimeMinutes, ep.premiereDate) {
                                    buildList {
                                        if (ep.runtimeMinutes > 0) add("${ep.runtimeMinutes}分钟")
                                        ep.premiereDate?.take(10)?.let { raw ->
                                            runCatching { java.time.LocalDate.parse(raw) }.getOrNull()?.let {
                                                add("${it.monthValue}月${it.dayOfMonth}日")
                                            }
                                        }
                                    }.joinToString(" · ")
                                }
                                if (subMeta.isNotBlank()) {
                                    Text(
                                        text = subMeta,
                                        color = textSecondary.copy(alpha = 0.86f),
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                                if (ep.overview.isNotBlank()) {
                                    Text(
                                        text = ep.overview,
                                        color = textSecondary,
                                        fontSize = 12.5.sp,
                                        lineHeight = 18.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 顶部柔和渐隐遮罩保证状态栏清晰
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        0.0f to ambientPalette.ambientCanvas.copy(alpha = 0.42f),
                        1.0f to Color.Transparent
                    )
                )
        )

        // 顶部通透液态玻璃返回圆球与更多操作圆球
        val iconTint = if (isDark) Color.White else Color(0xFF111827)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassCircleButton(
                onClick = onBack,
                backdrop = pageBackdrop,
                size = 38.dp
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回详情", tint = iconTint, modifier = Modifier.size(19.dp))
            }

            Box {
                LiquidGlassCircleButton(
                    onClick = { showMoreMenu = !showMoreMenu },
                    backdrop = pageBackdrop,
                    size = 38.dp
                ) {
                    Icon(Icons.Rounded.MoreHoriz, "更多操作", tint = iconTint, modifier = Modifier.size(20.dp))
                }
                if (showMoreMenu) {
                    Popup(
                        alignment = Alignment.TopEnd,
                        offset = IntOffset(0, 120),
                        onDismissRequest = { showMoreMenu = false },
                        properties = PopupProperties(focusable = true)
                    ) {
                        LiquidGlassSurface(
                            backdrop = pageBackdrop,
                            shape = RoundedCornerShape(18.dp),
                            tier = com.prism.player.ui.components.GlassMaterialTier.FROSTED_MENU,
                            tintColor = com.prism.player.ui.components.PrismGlassTint.menu(isDark, com.prism.player.ui.theme.LocalVisualStyle.current == com.prism.player.ui.theme.VisualStyle.PURE_GLASS),
                            blurRadius = 16.dp,
                            borderWidth = 0.6.dp,
                            borderAlpha = 0.30f,
                            modifier = Modifier.width(198.dp)
                        ) {
                            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                EpisodeMenuOption(
                                    icon = Icons.Rounded.Search,
                                    title = if (showSearchBar) "收起搜索栏" else "搜索集数或标题",
                                    checked = showSearchBar,
                                    textPrimary = textPrimary
                                ) {
                                    showSearchBar = !showSearchBar
                                    if (!showSearchBar) searchQuery = ""
                                    showMoreMenu = false
                                }
                                EpisodeMenuOption(
                                    icon = Icons.Rounded.VisibilityOff,
                                    title = "仅看未播",
                                    checked = unwatchedOnly,
                                    textPrimary = textPrimary
                                ) {
                                    unwatchedOnly = !unwatchedOnly
                                    showMoreMenu = false
                                }
                                HorizontalDivider(
                                    color = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                                )
                                EpisodeMenuOption(
                                    icon = Icons.Rounded.SwapVert,
                                    title = if (reverseOrder) "切换为正序" else "切换为倒序",
                                    checked = reverseOrder,
                                    textPrimary = textPrimary
                                ) {
                                    reverseOrder = !reverseOrder
                                    showMoreMenu = false
                                }
                            }
                        }
                    }
                }
            }
        }

        // 季数选择：同窗口半透明磨砂玻璃浮层（直接采样 pageBackdrop，与主页服务器切换菜单一致）
        if (showSeasonMenu && seasons.size > 1) {
            val menuText = if (isDark) Color.White else Color(0xFF111827)
            val accentCol = MaterialTheme.colorScheme.primary
            var entered by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { entered = true }
            val animScale by animateFloatAsState(
                targetValue = if (entered) 1f else 0.88f,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 460f),
                label = "seasonMenuScale"
            )
            val animAlpha by animateFloatAsState(
                targetValue = if (entered) 1f else 0f,
                animationSpec = tween(160),
                label = "seasonMenuAlpha"
            )
            val menuGapPx = with(density) { 8.dp.roundToPx() }
            val minPadPx = with(density) { 16.dp.roundToPx() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { showSeasonMenu = false }
            ) {
                LiquidGlassSurface(
                    backdrop = pageBackdrop,
                    shape = RoundedCornerShape(18.dp),
                    tier = com.prism.player.ui.components.GlassMaterialTier.FROSTED_MENU,
                    tintColor = com.prism.player.ui.components.PrismGlassTint.menu(isDark, isPureGlass),
                    blurRadius = 16.dp,
                    borderWidth = 0.65.dp,
                    borderAlpha = 0.34f,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = seasonPillAnchor.x.coerceAtLeast(minPadPx),
                                y = (seasonPillAnchor.y + seasonPillHeightPx + menuGapPx).coerceAtLeast(minPadPx)
                            )
                        }
                        .width(188.dp)
                        .heightIn(max = 290.dp)
                        .graphicsLayer {
                            scaleX = animScale
                            scaleY = animScale
                            alpha = animAlpha
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.18f, 0f)
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = 6.dp, horizontal = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        seasons.forEachIndexed { idx, s ->
                            val isSel = idx == selectedSeasonIdx
                            val rowInteraction = remember { MutableInteractionSource() }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidSwellPress(rowInteraction, growth = 2.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSel) accentCol.copy(alpha = if (isDark) 0.24f else 0.14f)
                                        else Color.Transparent
                                    )
                                    .clickable(
                                        interactionSource = rowInteraction,
                                        indication = null
                                    ) {
                                        selectedSeasonIdx = idx
                                        showSeasonMenu = false
                                        onSelectSeason(s)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = seasons.seasonLabel(idx),
                                    color = if (isSel) accentCol else menuText,
                                    fontSize = 13.5.sp,
                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSel) {
                                    Icon(Icons.Rounded.Check, null, tint = accentCol, modifier = Modifier.size(16.dp))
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
private fun EpisodeMenuOption(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    checked: Boolean,
    textPrimary: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, null, tint = textPrimary, modifier = Modifier.size(17.dp))
            Text(title, color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        if (checked) {
            Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
        }
    }
}

internal data class EpisodeRangeGroup(
    val groupIndex: Int,
    val startListIndex: Int,
    val endListIndex: Int,
    val label: String
)

internal fun buildEpisodeRangeGroups(
    episodes: List<MediaItem>,
    groupSize: Int = 10
): List<EpisodeRangeGroup> {
    if (episodes.size <= groupSize) return emptyList()
    val result = ArrayList<EpisodeRangeGroup>((episodes.size + groupSize - 1) / groupSize)
    var start = 0
    var groupIdx = 0
    while (start < episodes.size) {
        val end = (start + groupSize - 1).coerceAtMost(episodes.lastIndex)
        val firstNum = episodes[start].episodeNumber?.takeIf { it > 0 }
        val lastNum = episodes[end].episodeNumber?.takeIf { it > 0 }
        val label = when {
            start == end -> "${firstNum ?: (start + 1)}"
            firstNum != null && lastNum != null && firstNum != lastNum -> "$firstNum–$lastNum"
            else -> "${start + 1}–${end + 1}"
        }
        result.add(
            EpisodeRangeGroup(
                groupIndex = groupIdx,
                startListIndex = start,
                endListIndex = end,
                label = label
            )
        )
        start += groupSize
        groupIdx++
    }
    return result
}

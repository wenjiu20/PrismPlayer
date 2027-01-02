package com.prism.player.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.prism.player.ui.components.CardPlacement
import com.prism.player.ui.components.glassSource
import com.prism.player.ui.components.rememberCardImageRequest
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.prism.player.core.cache.ImageCacheHelper
import com.prism.player.core.player.RecentPlaybackItem
import com.prism.player.core.player.formatDuration
import com.prism.player.core.server.MediaItem
import com.prism.player.ui.components.LiquidGlassAnchoredMenuPopup
import com.prism.player.ui.components.PlaybackSourceAnchor
import com.prism.player.ui.components.PosterOriginBounds
import com.prism.player.ui.components.fluidGlassPress
import com.prism.player.ui.theme.LocalIsDarkTheme

private data class ContinueWatchingEntry(
    val key: String,
    val title: String,
    val subtitle: String,
    val remainingText: String?,
    val progress: Float,
    val coverCandidates: List<com.prism.player.core.server.ContinueWatchingLogic.CardCoverSelection>,
    val imageItemId: String,
    val serverItem: MediaItem? = null,
    val localItem: RecentPlaybackItem? = null
)

/**
 * 首页「继续观看 >」打开的独立全屏二级页。
 * 使用 2 列 16:9 横卡，支持点击一镜到底起播与长按快捷菜单（移除续播/查看详情/收藏/标记已看）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ContinueWatchingBrowseScreen(
    serverItems: List<MediaItem>,
    recentItems: List<RecentPlaybackItem>,
    servers: List<com.prism.player.core.server.MediaServerConfig> = emptyList(),
    onBack: () -> Unit,
    embedded: Boolean = false,
    onPlayServerItem: (MediaItem, PlaybackSourceAnchor?) -> Unit,
    onResumeLocalItem: (RecentPlaybackItem, PlaybackSourceAnchor?) -> Unit,
    onOpenDetail: (MediaItem, PosterOriginBounds?) -> Unit = { _, _ -> },
    onDismissResume: (MediaItem) -> Unit = {},
    onToggleItemFavorite: (MediaItem) -> Unit = {},
    onToggleItemPlayed: (MediaItem) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val isDark = LocalIsDarkTheme.current
    val background = MaterialTheme.colorScheme.background
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val cardSurface = MaterialTheme.colorScheme.surface
    val contentBackdrop = rememberLayerBackdrop()

    var rootWindowOrigin by remember { mutableStateOf(Offset.Zero) }
    var menuEntry by remember { mutableStateOf<ContinueWatchingEntry?>(null) }
    var menuAnchorRect by remember { mutableStateOf<Rect?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var confirmRemoveItem by remember { mutableStateOf<MediaItem?>(null) }

    val entries = remember(serverItems, recentItems) {
        buildList {
            serverItems.forEach { item ->
                val candidates = com.prism.player.core.server.ContinueWatchingLogic.resolveCardCoverCandidates(item)
                add(
                    ContinueWatchingEntry(
                        key = "server_${item.id}",
                        title = item.seriesName ?: item.name,
                        subtitle = item.subtitleLine,
                        remainingText = item.remainingMinutes.takeIf { it > 0 }?.let { "剩 ${it} 分钟" },
                        progress = item.progress,
                        coverCandidates = candidates,
                        imageItemId = item.id,
                        serverItem = item
                    )
                )
            }
            recentItems.filter { it.source.serverId == null }.forEach { item ->
                val progress = if (item.durationMs > 0L) {
                    (item.lastPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val remainingMinutes = ((item.durationMs - item.lastPositionMs).coerceAtLeast(0L) / 60_000L).toInt()
                val localUrl = item.source.thumbnailUrl.orEmpty()
                val localCands = if (localUrl.isNotBlank()) {
                    listOf(com.prism.player.core.server.ContinueWatchingLogic.CardCoverSelection(localUrl, "thumbnail", null))
                } else emptyList()
                add(
                    ContinueWatchingEntry(
                        key = "local_${item.source.uri}_${item.timestampMs}",
                        title = item.source.displayName,
                        subtitle = "${formatDuration(item.lastPositionMs)} / ${formatDuration(item.durationMs)}",
                        remainingText = remainingMinutes.takeIf { it > 0 }?.let { "剩 ${it} 分钟" },
                        progress = progress,
                        coverCandidates = localCands,
                        imageItemId = item.source.mediaItemId ?: item.source.uri.hashCode().toString(),
                        localItem = item
                    )
                )
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { if (it.isAttached) rootWindowOrigin = it.positionInWindow() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(if (embedded) Color.Transparent else background)
                .glassSource(contentBackdrop)
        ) {
            if (!embedded) Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(56.dp)
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = textPrimary
                    )
                }
                Text(
                    text = "继续观看",
                    color = textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (entries.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("暂无继续观看记录", color = textSecondary, fontSize = 14.sp)
                }
            } else {
                val adaptive = com.prism.player.ui.theme.rememberPrismAdaptiveInfo()
                LazyVerticalGrid(
                    columns = if (adaptive.isTabletActive) GridCells.Adaptive(208.dp) else GridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = if (embedded) 112.dp else 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(entries, key = { it.key }) { entry ->
                        val cardPlacement = remember(entry.key) { CardPlacement() }
                        var coverIdx by remember(entry.key, entry.coverCandidates) { androidx.compose.runtime.mutableIntStateOf(0) }
                        val activeCover = entry.coverCandidates.getOrNull(coverIdx)
                        val activeImageUrl = activeCover?.url.orEmpty()
                        val activeImageType = activeCover?.imageType ?: "backdrop"
                        val activeImageTag = activeCover?.imageTag
                        fun buildAnchor() = cardPlacement.bounds()?.let {
                            PlaybackSourceAnchor(
                                bounds = it,
                                isCard = true,
                                cornerRadiusDp = 14f,
                                surfaceColor = cardSurface,
                                contentColor = Color.White,
                                coverFlight = true,
                                imageUrl = activeImageUrl,
                                imageItemId = entry.imageItemId,
                                imageType = activeImageType,
                                imageTag = activeImageTag,
                                imageSizeTier = if (activeImageType == "primary") "w600" else "w960"
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .fluidGlassPress(pressedScale = 0.975f, squash = 0.025f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardSurface)
                                .then(cardPlacement.modifier)
                                .combinedClickable(
                                    onClick = {
                                        val anchor = buildAnchor()
                                        entry.serverItem?.let { onPlayServerItem(it, anchor) }
                                            ?: entry.localItem?.let { onResumeLocalItem(it, anchor) }
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        menuEntry = entry
                                        menuAnchorRect = cardPlacement.bounds()
                                        showMenu = true
                                    }
                                )
                        ) {
                            if (activeImageUrl.isNotBlank()) {
                                AsyncImage(
                                    model = rememberCardImageRequest(
                                        context = context,
                                        url = activeImageUrl,
                                        itemId = entry.imageItemId,
                                        imageType = activeImageType,
                                        imageTag = activeImageTag,
                                        sizeTier = if (activeImageType == "primary") "w600" else "w960"
                                    ),
                                    contentDescription = entry.title,
                                    contentScale = ContentScale.Crop,
                                    filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                                    onError = {
                                        if (coverIdx < entry.coverCandidates.lastIndex) coverIdx++
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Brush.linearGradient(listOf(Color(0xFF1D2C4D), Color(0xFF0C111E))))
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0.38f to Color.Transparent,
                                            1.0f to Color.Black.copy(alpha = 0.86f)
                                        )
                                    )
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 10.dp, bottom = 9.dp)
                            ) {
                                Text(
                                    text = entry.title,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = entry.subtitle,
                                        color = Color.White.copy(alpha = 0.80f),
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    entry.remainingText?.let {
                                        Text(text = it, color = Color.White.copy(alpha = 0.88f), fontSize = 10.sp)
                                    }
                                }
                            }
                            if (entry.progress > 0f) {
                                LinearProgressIndicator(
                                    progress = { entry.progress },
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(3.dp),
                                    color = Color.White.copy(alpha = 0.92f),
                                    trackColor = Color.White.copy(alpha = 0.22f)
                                )
                            }
                        }
                    }
                }
            }
        }

        confirmRemoveItem?.let { target ->
            val targetServerName = servers.firstOrNull { it.id == target.serverId }?.displayName?.takeIf { it.isNotBlank() } ?: "当前服务器"
            AlertDialog(
                onDismissRequest = { confirmRemoveItem = null },
                title = { Text("移除服务器续播？") },
                text = { Text("《${target.name}》将从「$targetServerName」当前账号的续播中移除，并同步清零本条播放进度。") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmRemoveItem = null
                        onDismissResume(target)
                    }) { Text("移除") }
                },
                dismissButton = {
                    TextButton(onClick = { confirmRemoveItem = null }) { Text("取消") }
                }
            )
        }

        val activeEntry = menuEntry
        if (activeEntry != null) {
            val menuWidthDp = 196.dp
            val menuWidthPx = with(density) { (menuWidthDp + 12.dp).roundToPx() }
            val estMenuHeightPx = with(density) { 268.dp.roundToPx() }
            val screenWPx = with(density) { config.screenWidthDp.dp.roundToPx() }
            val screenHPx = with(density) { config.screenHeightDp.dp.roundToPx() }
            val marginPx = with(density) { 8.dp.roundToPx() }
            val gapPx = with(density) { 6.dp.roundToPx() }
            val qAnchor = menuAnchorRect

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
                expanded = showMenu,
                onDismissRequest = { showMenu = false },
                transformOrigin = popupOrigin,
                alignment = Alignment.TopStart,
                offset = popupOffset,
                backdrop = contentBackdrop,
                width = menuWidthDp,
                tintColor = null,
                blurRadius = 18.dp,
                refractionHeight = 10.dp,
                refractionAmount = 16.dp,
                borderWidth = 0.55.dp,
                borderAlpha = 0.32f
            ) {
                Text(
                    text = activeEntry.serverItem?.name ?: activeEntry.title,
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
                val srvItem = activeEntry.serverItem
                if (srvItem != null) {
                    ContinueQuickMenuRow(
                        icon = Icons.Rounded.DeleteOutline,
                        label = "移除服务器续播",
                        tint = Color(0xFFE04646)
                    ) {
                        showMenu = false
                        confirmRemoveItem = srvItem
                    }
                    ContinueQuickMenuRow(
                        icon = Icons.Rounded.Info,
                        label = "查看详情",
                        tint = textPrimary
                    ) {
                        showMenu = false
                        val origin = qAnchor?.let {
                            PosterOriginBounds.fromRect(
                                it,
                                cornerRadiusDp = 14f,
                                imageUrl = activeEntry.coverCandidates.firstOrNull()?.url.orEmpty(),
                                scopeKey = "resume_browse_${srvItem.id}",
                                transitionStyle = com.prism.player.ui.components.DetailTransitionStyle.POSTER_CARD
                            )
                        }
                        onOpenDetail(srvItem, origin)
                    }
                    ContinueQuickMenuRow(
                        icon = Icons.Rounded.PlayArrow,
                        label = "立即播放",
                        tint = textPrimary
                    ) {
                        showMenu = false
                        onPlayServerItem(srvItem, null)
                    }
                    ContinueQuickMenuRow(
                        icon = if (srvItem.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        label = if (srvItem.isFavorite) "取消收藏" else "收藏",
                        tint = if (srvItem.isFavorite) Color(0xFFEF4444) else textPrimary
                    ) {
                        showMenu = false
                        onToggleItemFavorite(srvItem)
                    }
                    ContinueQuickMenuRow(
                        icon = if (srvItem.isPlayed) Icons.Rounded.CheckCircle else Icons.Outlined.CheckCircle,
                        label = if (srvItem.isPlayed) "标记未看" else "标记已看",
                        tint = textPrimary
                    ) {
                        showMenu = false
                        onToggleItemPlayed(srvItem)
                    }
                } else {
                    activeEntry.localItem?.let { loc ->
                        ContinueQuickMenuRow(
                            icon = Icons.Rounded.PlayArrow,
                            label = "立即播放",
                            tint = textPrimary
                        ) {
                            showMenu = false
                            onResumeLocalItem(loc, null)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueQuickMenuRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(text = label, color = tint, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
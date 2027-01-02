package com.prism.player.ui.screens

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.collectAsState
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import com.prism.player.core.server.MediaServerClient
import com.prism.player.core.server.MediaServerConfig
import com.prism.player.core.settings.CalendarSubscriptionStore
import com.prism.player.core.settings.SubscribedSeries
import java.time.LocalDate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Checkbox
import androidx.compose.runtime.collectAsState
import com.prism.player.core.download.DownloadStatus
import com.prism.player.core.download.PrismDownloadManager
import com.prism.player.core.player.DownloadStorageLogic
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlin.math.roundToInt
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.prism.player.core.cache.ImageCacheHelper
import com.prism.player.core.metadata.BadgePackManager
import com.prism.player.core.metadata.MultiSourceRatings
import com.prism.player.core.metadata.PrismSpecBadge
import com.prism.player.core.player.EngineType
import com.prism.player.core.player.formatDuration
import com.prism.player.core.server.AggregatedServerSource
import com.prism.player.core.server.MediaItem
import com.prism.player.core.server.MediaSeason
import com.prism.player.core.server.MediaServerStore
import com.prism.player.core.server.MediaVersionOption
import com.prism.player.core.server.ServerProtocol
import com.prism.player.core.settings.PrismSettings
import com.prism.player.ui.components.GlassChip
import com.prism.player.ui.components.LiquidGlassAnchoredMenuPopup
import com.prism.player.ui.components.LiquidGlassCapsuleButton
import com.prism.player.ui.components.LiquidGlassCircleButton
import com.prism.player.ui.components.LiquidGlassSurface
import com.prism.player.ui.components.PlaybackSourceAnchor
import com.prism.player.ui.components.PosterOriginBounds
import com.prism.player.ui.components.fluidGlassPress
import com.prism.player.ui.components.liquidMenuRow
import com.prism.player.ui.components.liquidSwellPress
import com.prism.player.ui.components.liquidSwellTap
import com.prism.player.ui.components.prismGlassRimBrush
import com.prism.player.ui.theme.AmbientDiffusionBackground
import com.prism.player.ui.theme.AmbientPalette
import com.prism.player.ui.theme.LocalIsDarkTheme
import com.prism.player.ui.components.captionTarget
import com.prism.player.ui.theme.LocalVisualStyle
import com.prism.player.ui.theme.VisualStyle
import com.prism.player.ui.theme.rememberPosterAmbient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MediaDetailScreen(
    item: MediaItem,
    settings: PrismSettings,
    seasons: List<MediaSeason>,
    episodes: List<MediaItem>,
    artworks: List<String>,
    similarItems: List<MediaItem>,
    ratings: MultiSourceRatings?,
    extraRatings: Map<String, Double> = emptyMap(),
    aggregatedSources: List<AggregatedServerSource>,
    loadedVersions: List<MediaVersionOption>,
    versionEpisodeId: String?,
    loadEpisodeVersions: suspend (MediaItem) -> Unit,
    isAggregatingVersions: Boolean = false,
    versionStatus: Map<String, String> = emptyMap(),
    isLoading: Boolean,
    activeEngineType: EngineType,
    isTransitionSettled: Boolean = true,
    initialHeroPainter: androidx.compose.ui.graphics.painter.Painter? = null,
    initialHeroTopAligned: Boolean = false,
    onHeroBoundsChanged: (Rect?) -> Unit = {},
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectSeason: (MediaSeason) -> Unit,
    onSwitchEngine: () -> Unit,
    onSwitchServerLine: () -> Unit = {},
    onCastOrShare: () -> Unit = {},
    onPlayItem: (MediaItem, PlaybackSourceAnchor?) -> Unit,
    onPlayVersion: (MediaVersionOption, PlaybackSourceAnchor?) -> Unit,
    onPlayAggregated: (AggregatedServerSource) -> Unit,
    onEnqueueDownload: ((MediaItem, MediaServerConfig?, String?) -> Unit)? = null,
    onOpenDownloads: (() -> Unit)? = null,
    onOpenSimilar: (MediaItem, PosterOriginBounds?) -> Unit,
    onTogglePlayed: (MediaItem) -> Unit = {},
    onSetItemsPlayed: (List<MediaItem>, Boolean) -> Unit = { list, _ -> list.forEach(onTogglePlayed) },
    onToggleFavorite: (MediaItem) -> Unit = {},
    episodePick: Triple<String, Int, String?>? = null,
    consumePick: () -> Unit = {},
    initialSeasonNumber: Int? = null,
    initialEpisodeId: String? = null,
    onOpenEpisodeList: (Int) -> Unit = {},
    onUpdateVersionSortPrefs: (Map<String, String>) -> Unit = {},
    activeServer: MediaServerConfig? = null
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val captionMotion = com.prism.player.ui.components.LocalCaptionTransition.current
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current
    val isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val surface = MaterialTheme.colorScheme.surface
    val subtleDivider = if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
    val isSeries = item.type.equals("Series", ignoreCase = true)

    val detailConfig = LocalConfiguration.current
    val screenWidthDp = detailConfig.screenWidthDp
    val screenHeightDp = detailConfig.screenHeightDp
    val isTabletLandscape = screenWidthDp >= 600 && screenWidthDp > screenHeightDp
    val rawCoverHeight = when {
        isTabletLandscape -> (screenHeightDp * 0.64f).dp.coerceIn(400.dp, 510.dp)
        captionMotion != null -> com.prism.player.ui.theme.HeroFeatherSpec.carouselHeight(screenHeightDp, wide = !initialHeroTopAligned)
        else -> (screenHeightDp * 0.55f).dp.coerceIn(405.dp, 510.dp)
    }
    // Let the feather + progressive blur begin below the logo (around the rating row) without pushing controls down.
    val ratingOverlap = when {
        isTabletLandscape -> if (settings.showRatingsBar) 184.dp else 164.dp
        else -> if (settings.showRatingsBar) 44.dp else 24.dp
    }
    val coverHeight = with(density) { rawCoverHeight.toPx().roundToInt().toDp() }

    val inheritedAmbient = com.prism.player.ui.theme.LocalGlobalAmbientPalette.current
    val ambient = rememberPosterAmbient(
        imageUrl = item.backdropUrl.ifBlank { item.primaryUrl },
        enabled = settings.enablePosterDiffusion,
        isDark = isDark,
        initialTunedPalette = if (initialHeroPainter != null) inheritedAmbient else null
    )
    val ambientPalette = if (settings.enablePosterDiffusion || isDark) ambient else AmbientPalette.DefaultLight
    val ambientCanvas = ambientPalette.ambientCanvas
    val fallbackSeriesBackdrop = item.heroBackdropUrl.ifBlank { item.backdropUrl }.ifBlank { item.primaryUrl }
    val activeBadgePack = remember(settings.activeBadgePackId, BadgePackManager.revision.intValue) {
        BadgePackManager.getPackById(context, settings.activeBadgePackId)
    }
    val detailEaseOutCubic = remember { CubicBezierEasing(0.22f, 1f, 0.36f, 1f) }
    val glassRimBrush = remember(isDark, isPureGlass) {
        prismGlassRimBrush(
            isDark = isDark,
            isPureGlass = isPureGlass,
            topLeftAlpha = if (isDark) 0.36f else 0.42f
        )
    }
    // 高折射通透液态玻璃主操作按钮（清晰亮边高光描边 + 随底图动态折射）
    val playBtnTint: Color = Color.White.copy(alpha = if (isDark) 0.14f else 0.52f)
    val playBtnFg = if (isDark) Color.White else Color(0xFF0F172A)
    val secondaryBtnTint: Color = Color.White.copy(alpha = if (isDark) 0.14f else 0.52f)
    val secondaryBtnIconTint = if (isDark) Color.White else Color(0xFF0F172A)

    val showEpisodeSynopsis = isSeries && settings.showEpisodeSynopsis
    var synopsisExpanded by remember(item.id, showEpisodeSynopsis) { mutableStateOf(false) }
    var selectedSeasonIdx by remember(item.id) { mutableIntStateOf(0) }
    var appliedInitialSeason by remember(item.id, initialSeasonNumber) { mutableStateOf(false) }
    var appliedInitialEpisode by remember(item.id, initialEpisodeId) { mutableStateOf(false) }
    LaunchedEffect(seasons, initialSeasonNumber) {
        if (!appliedInitialSeason && initialSeasonNumber != null && seasons.isNotEmpty()) {
            val matchIdx = seasons.indexOfFirst { it.indexNumber == initialSeasonNumber }
            if (matchIdx >= 0) selectedSeasonIdx = matchIdx
            appliedInitialSeason = true
        }
    }
    var showSeasonMenu by remember(item.id) { mutableStateOf(false) }
    var showMoreMenu by remember(item.id) { mutableStateOf(false) }
    var showBatchDownloadSheet by remember(item.id) { mutableStateOf(false) }
    val downloadTasks by PrismDownloadManager.tasks.collectAsState()
    var selectedEpisode by remember(item.id, selectedSeasonIdx) { mutableStateOf<MediaItem?>(null) }
    var fullscreenArtwork by remember { mutableStateOf<String?>(null) }
    var showScheduleSheet by remember(item.id) { mutableStateOf(false) }
    var scheduleRefreshTick by remember(item.id) { mutableIntStateOf(0) }
    val scheduleClient = remember { MediaServerClient() }
    val subsByServer by CalendarSubscriptionStore.subsByServer.collectAsState()
    val effectiveServerId = activeServer?.id ?: item.serverId
    LaunchedEffect(effectiveServerId) {
        if (effectiveServerId.isNotBlank()) CalendarSubscriptionStore.ensureLoaded(context, effectiveServerId)
    }
    val isSeriesSubscribed = remember(subsByServer, effectiveServerId, item.id) {
        subsByServer[effectiveServerId]?.any { it.seriesId == item.id } == true
    }
    var seriesSchedule by remember(item.id, selectedSeasonIdx) {
        mutableStateOf<MediaServerClient.SeriesScheduleResult?>(null)
    }
    var isScheduleLoading by remember(item.id, selectedSeasonIdx) { mutableStateOf(false) }
    val itemKnownEnded = com.prism.player.core.player.CalendarScheduleLogic.isSeriesEnded(item.seriesStatus)
    LaunchedEffect(isSeries, item.id, activeServer?.id, selectedSeasonIdx, settings.tmdbApiKey, settings.tmdbApiBaseUrl, item.seriesStatus, episodes.size, scheduleRefreshTick) {
        if (!isSeries || activeServer == null) return@LaunchedEffect
        if (itemKnownEnded) {
            seriesSchedule = null
            isScheduleLoading = false
            return@LaunchedEffect
        }
        val curSeasonNum = seasons.getOrNull(selectedSeasonIdx)?.indexNumber
            ?: episodes.firstOrNull()?.seasonNumber
        isScheduleLoading = true
        try {
            val fetchedSched = scheduleClient.fetchSeriesSchedule(
                server = activeServer,
                series = item,
                tmdbKey = settings.tmdbApiKey,
                seasonNumber = curSeasonNum,
                loadedEpisodes = episodes,
                tmdbBaseUrl = settings.tmdbApiBaseUrl
            )
            seriesSchedule = fetchedSched
            if (isSeriesSubscribed) {
                com.prism.player.core.calendar.SubscriptionNotificationHelper.notifyFromScheduleIfSubscribed(
                    context = context,
                    serverId = activeServer.id,
                    seriesId = item.id,
                    seriesName = item.name,
                    schedule = fetchedSched
                )
            }
        } catch (cancel: kotlinx.coroutines.CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // keep existing schedule if transient failure
        } finally {
            isScheduleLoading = false
        }
    }
    val isSeriesEnded = itemKnownEnded || seriesSchedule?.isEnded == true ||
        com.prism.player.core.player.CalendarScheduleLogic.isSeriesEnded(
            status = item.seriesStatus,
            hasFutureEpisode = seriesSchedule?.nextEpisode != null
        )
    val episodesRowState = rememberLazyListState()

    val episodeId = selectedEpisode?.id
    LaunchedEffect(episodeId, settings.showServerAggregation, episodes) {
        val ep = selectedEpisode ?: return@LaunchedEffect
        if (isSeries && settings.showServerAggregation && episodes.any { it.id == ep.id }) loadEpisodeVersions(ep)
    }
    val versionOptions = if (!isSeries || (settings.showServerAggregation && episodeId != null &&
        versionEpisodeId == episodeId && episodes.any { it.id == episodeId })) loadedVersions else emptyList()
    var manualVersionId by remember(item.id, episodeId) { mutableStateOf<String?>(null) }
    val effectiveSortPrefs = remember(settings.versionSortPrefs, settings.sourceSelectStrategy, settings.preferredServerId) {
        settings.versionSortPrefs.ifEmpty {
            com.prism.player.core.player.VersionSortLinkLogic.prefsFromStrategy(
                settings.sourceSelectStrategy.name,
                settings.preferredServerId
            )
        }
    }
    val preferences = remember(item.id, effectiveSortPrefs) {
        androidx.compose.runtime.mutableStateMapOf<String, String>().apply {
            putAll(effectiveSortPrefs)
        }
    }
    val hasActiveSortPrefs = effectiveSortPrefs.isNotEmpty()
    val originServerId = selectedEpisode?.serverId?.takeIf { it.isNotBlank() } ?: item.serverId
    val originItemId = selectedEpisode?.id ?: item.id
    val bestVersion = remember(versionOptions, settings.sourceSelectStrategy, settings.preferredServerId) {
        if (versionOptions.isEmpty()) null else MediaServerStore.pickBestVersion(versionOptions, settings.sourceSelectStrategy, settings.preferredServerId)
    }
    val ranked = remember(versionOptions, effectiveSortPrefs, bestVersion?.id, originServerId, originItemId) {
        rankVersions(versionOptions, effectiveSortPrefs, bestVersion?.id, originServerId, originItemId)
    }
    val recommendedVersionId = if (hasActiveSortPrefs) ranked.firstOrNull()?.id else null
    val selectedVersion = ranked.firstOrNull { it.id == manualVersionId } ?: ranked.firstOrNull()
    suspend fun scrollEpisodeToCenter(idx: Int) {
        if (idx <= 0) {
            episodesRowState.scrollToItem(0)
            return
        }
        episodesRowState.scrollToItem(idx)
        androidx.compose.runtime.withFrameNanos { }
        val info = episodesRowState.layoutInfo
        val viewportWidth = info.viewportEndOffset - info.viewportStartOffset
        val itemSize = info.visibleItemsInfo.firstOrNull { it.index == idx }?.size
            ?: info.visibleItemsInfo.firstOrNull()?.size
            ?: 0
        if (viewportWidth > 0 && itemSize > 0) {
            val centerOffset = -((viewportWidth - itemSize) / 2).coerceAtLeast(0)
            episodesRowState.scrollToItem(idx, scrollOffset = centerOffset)
        }
    }

    var autoCenteredSeasonKey by remember(item.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(episodes) {
        if (isSeries && episodes.isNotEmpty()) {
            val seasonKey = "$selectedSeasonIdx:${episodes.firstOrNull()?.id}:${episodes.size}"
            val initIdx = if (!appliedInitialEpisode && !initialEpisodeId.isNullOrBlank()) {
                episodes.indexOfFirst { it.id == initialEpisodeId }
            } else -1
            if (initIdx >= 0) {
                selectedEpisode = episodes[initIdx]
                appliedInitialEpisode = true
                autoCenteredSeasonKey = seasonKey
                scrollEpisodeToCenter(initIdx)
            } else {
                val latestSelected = selectedEpisode?.let { sel -> episodes.firstOrNull { it.id == sel.id } }
                val targetEp = latestSelected
                    ?: episodes.firstOrNull { !it.isPlayed && it.resumeMs > 0L && it.progress < 0.92f }
                    ?: episodes.firstOrNull { !it.isPlayed }
                    ?: episodes.first()
                selectedEpisode = targetEp
                if (autoCenteredSeasonKey != seasonKey) {
                    autoCenteredSeasonKey = seasonKey
                    val hasHistory = episodes.any { it.isPlayed || it.resumeMs > 0L }
                    val targetIdx = episodes.indexOfFirst { it.id == targetEp.id }
                    if (hasHistory && targetIdx > 0) {
                        scrollEpisodeToCenter(targetIdx)
                    } else if (targetIdx == 0) {
                        episodesRowState.scrollToItem(0)
                    }
                }
            }
        }
    }

    LaunchedEffect(episodePick, episodes, selectedSeasonIdx) {
        val pick = episodePick ?: return@LaunchedEffect
        if (selectedSeasonIdx != pick.second) {
            selectedSeasonIdx = pick.second
            return@LaunchedEffect
        }
        if (pick.third == null) {
            consumePick()
            return@LaunchedEffect
        }
        val index = episodes.indexOfFirst { it.id == pick.third }
        if (index >= 0) {
            selectedEpisode = episodes[index]
            scrollEpisodeToCenter(index)
            consumePick()
        }
    }
    val activeSpecs = selectedVersion?.techSpecs ?: selectedEpisode?.techSpecs ?: item.techSpecs
    val activeStreams = selectedVersion?.streamDetails?.ifEmpty { selectedEpisode?.streamDetails.orEmpty() }?.ifEmpty { item.streamDetails }
        ?: selectedEpisode?.streamDetails?.ifEmpty { item.streamDetails }
        ?: item.streamDetails
    val episodeSynopsis = if (showEpisodeSynopsis) {
        selectedEpisode?.overview?.takeIf { it.isNotBlank() } ?: selectedVersion?.item?.overview.orEmpty()
    } else null
    val synopsis = episodeSynopsis ?: item.overview
    val activeFilePath = selectedVersion?.filePath ?: selectedEpisode?.filePath ?: item.filePath
    val activeBitrateMbps = selectedVersion?.bitrateMbps ?: selectedEpisode?.bitrateMbps ?: item.bitrateMbps

    val udfCacheRevision by com.prism.player.core.disc.UdfDiscCache.revision.collectAsState()
    val cachedIsoHit by produceState(
        initialValue = false,
        selectedVersion?.server?.id,
        selectedVersion?.item?.id,
        selectedVersion?.mediaSourceId,
        selectedEpisode?.id,
        item.serverId,
        item.id,
        versionOptions.size,
        udfCacheRevision
    ) {
        val srvId = selectedVersion?.server?.id ?: item.serverId
        val targetId = selectedVersion?.item?.id ?: selectedEpisode?.id ?: item.id
        val msId = selectedVersion?.mediaSourceId
        val isSingleVersion = versionOptions.size <= 1
        value = withContext(Dispatchers.IO) {
            com.prism.player.core.disc.UdfDiscCache.hasCachedIso(
                context = context,
                serverId = srvId,
                itemId = targetId,
                mediaSourceId = msId,
                isSingleVersion = isSingleVersion
            )
        }
    }
    val isEffectiveIso = activeSpecs?.isIso == true || cachedIsoHit

    // 完整读取媒体核心规格（分辨率 / 动态范围含 SDR / 色深 10bit / 视频编码 / 音频编码 / 声道），
    // 并隐藏自定义图标包里未配置的杂项标签（如未做图标的封装容器 MKV/MP4 等）
    val coreHeaderBadges = remember(selectedVersion?.id, selectedEpisode?.id, item.id, activeSpecs, activeBadgePack, selectedVersion, activeStreams, isEffectiveIso) {
        val isCustomIconPack = activeBadgePack.rules.any { it.iconUrl.isNotBlank() }
        val audioStreams = activeStreams.filter { it.type.equals("Audio", true) }
        val videoStreams = activeStreams.filter { it.type.equals("Video", true) }
        val source = listOfNotNull(
            selectedVersion?.filePath,
            selectedVersion?.versionName,
            activeSpecs?.audioLabel,
            activeFilePath,
            activeStreams.joinToString(" ") { "${it.displayTitle} ${it.codec.orEmpty()} ${it.channels.orEmpty()}" }
        ).joinToString(" ").uppercase(Locale.US)

        val mono = BadgePackManager.isBuiltInFullSpecPack(activeBadgePack.id)
        val rawBadges = buildList {
            activeSpecs?.resolutionLabel?.let { add(it) }
            if (isEffectiveIso) add("ISO")
            activeSpecs?.hdrLabel?.let { add(it) }
            val depth = activeSpecs?.bitDepth ?: run {
                val vh = videoStreams.joinToString(" ") { it.displayTitle }.uppercase(Locale.US)
                when {
                    "12BIT" in vh || "12-BIT" in vh || "12BIT" in source -> 12
                    "10BIT" in vh || "10-BIT" in vh || "MAIN 10" in vh || "MAIN10" in vh || "10BIT" in source -> 10
                    activeSpecs?.hdrLabel != null && activeSpecs.hdrLabel != "SDR" -> 10
                    else -> null
                }
            }
            depth?.takeIf { it >= 10 || (mono && it == 8) }?.let { add("${it}bit") }
            activeSpecs?.videoCodecLabel?.takeIf { it.isNotBlank() }?.let { codec ->
                val norm = when (codec.uppercase(Locale.US)) {
                    "H265", "H.265", "X265" -> "HEVC"
                    "H264", "H.264", "X264" -> "AVC"
                    else -> codec.uppercase(Locale.US)
                }
                add(norm)
            }
            // 音频编码：按规格从高到低完整读取（不局限于单条音轨）
            val audioText = (listOfNotNull(activeSpecs?.audioLabel) +
                audioStreams.flatMap { listOfNotNull(it.codec, it.displayTitle) })
                .joinToString(" ").uppercase(Locale.US)
            if ("ATMOS" in audioText || "ATMOS" in source) add("Atmos")
            if ("TRUEHD" in audioText) add("TrueHD")
            when {
                mono && ("DTS:X" in audioText || "DTS-X" in audioText) -> add("DTS:X")
                mono && ("DTS-HD MA" in audioText || "DTSHDMA" in audioText || "MASTER AUDIO" in audioText) -> add("DTS-HD MA")
                mono && "DTS-HD HR" in audioText -> add("DTS-HD HR")
                mono && "DTS-ES" in audioText -> add("DTS-ES")
                "DTS-HD" in audioText || "DTSHD" in audioText || "DTS:X" in audioText -> add("DTS-HD")
                "DTS" in audioText -> add("DTS")
            }
            if ("EAC3" in audioText || "E-AC-3" in audioText || "EC-3" in audioText || "EC3" in audioText ||
                "DDP" in audioText || "DOLBY DIGITAL+" in audioText || "DOLBY DIGITAL PLUS" in audioText) {
                add("Dolby Digital+")
            } else if ("AC3" in audioText || "AC-3" in audioText || "DOLBY DIGITAL" in audioText) {
                add("Dolby Digital")
            }
            if ("FLAC" in audioText) add("FLAC")
            if ("AAC" in audioText) add("AAC")
            if ("OPUS" in audioText) add("OPUS")
            if (mono) {
                audioStreams.mapNotNull { it.codec }.map { com.prism.player.core.metadata.MonoSpecs.label(it) }
                    .filter { it in setOf("PCM", "MP3", "Vorbis", "ALAC") }.forEach { add(it) }
            }
            // 声道布局（优先取最高声道）
            val chText = (listOfNotNull(activeSpecs?.audioLabel) +
                audioStreams.flatMap { listOfNotNull(it.channels, it.displayTitle) })
                .joinToString(" ").uppercase(Locale.US)
            when {
                "7.1" in chText -> add("7.1")
                mono && "6.1" in chText -> add("6.1")
                "5.1" in chText -> add("5.1")
                mono && "5.0" in chText -> add("5.0")
                mono && "4.0" in chText -> add("4.0")
                "2.0" in chText || "STEREO" in chText -> add("2.0")
                mono && ("1.0" in chText || "MONO" in chText) -> add("1.0")
            }
            if ("REMUX" in source) add("REMUX")
            if ("BLURAY" in source || "BLU-RAY" in source || isEffectiveIso) add("Blu-ray")
            if ("WEB-DL" in source || "WEBDL" in source) add("WEB-DL")
            if (mono) {
                if ("WEBRIP" in source || "WEB-RIP" in source) add("WEBRip")
                if ("HDTV" in source) add("HDTV")
                if ("DVDRIP" in source || "DVD-RIP" in source) add("DVDRip")
                else if ("VIDEO_TS" in source) add("DVD")
            }
            val container = activeSpecs?.container?.uppercase(Locale.US)
            if (container != null && container in setOf("ISO", "MKV", "MP4", "M2TS")) {
                if (container == "ISO" || (isCustomIconPack && BadgePackManager.hasIconRule(activeBadgePack, container))) {
                    add(container)
                }
            }
        }.distinct()

        // 若启用自定义图标包：保留命中图标包的项 + 核心影音规格（分辨率/动态范围/色深/视频编码/音频编码/声道），其余杂项隐藏
        val coreKeep = setOf(
            "4K", "8K", "1080P", "720P", "FHD",
            "DV", "HDR10+", "HDR10", "HLG", "HDR", "SDR", "10BIT", "12BIT",
            "HEVC", "AVC", "AV1", "VP9", "ISO",
            "ATMOS", "TRUEHD", "DTS-HD", "DTS", "DOLBY DIGITAL+", "DOLBY DIGITAL", "AAC", "FLAC", "OPUS",
            "7.1", "5.1", "2.0"
        )
        if (isCustomIconPack) {
            rawBadges.filter { tag ->
                BadgePackManager.hasIconRule(activeBadgePack, tag) ||
                    tag.uppercase(Locale.US) in coreKeep ||
                    tag.uppercase(Locale.US).startsWith("DV(")
            }
        } else {
            rawBadges
        }
    }

    var versionSheet by remember(item.id, episodeId) { mutableStateOf(false) }
    val detailBgBackdrop = rememberLayerBackdrop()
    if (versionSheet) {
        VersionPicker(detailBgBackdrop, ranked, selectedVersion?.id, recommendedVersionId, preferences,
            resetManual = {
                manualVersionId = null
                onUpdateVersionSortPrefs(preferences.toMap())
            },
            dismiss = { versionSheet = false }, choose = { manualVersionId = it.id; versionSheet = false })
    }
    val primaryPlayTarget: MediaItem = remember(item, episodes, selectedEpisode) {
        if (isSeries) selectedEpisode ?: episodes.firstOrNull() ?: item else item
    }

    val rawPlayButtonLoading = if (isSeries) episodes.isEmpty() else isLoading && versionOptions.isEmpty() && activeSpecs == null
    var showPlayLoadingSpinner by remember(item.id, isSeries) { mutableStateOf(false) }
    LaunchedEffect(rawPlayButtonLoading, isTransitionSettled) {
        if (rawPlayButtonLoading && isTransitionSettled) {
            kotlinx.coroutines.delay(320L)
            showPlayLoadingSpinner = true
        } else {
            showPlayLoadingSpinner = false
        }
    }
    val isPlayButtonLoading = showPlayLoadingSpinner

    val ctaLabel = remember(item, primaryPlayTarget, isSeries) {
        when {
            !isSeries && item.resumeMs > 0L -> "继续播放  ${formatDuration(item.resumeMs)}"
            isSeries && primaryPlayTarget.id != item.id && primaryPlayTarget.resumeMs > 0L ->
                "继续播放 第${primaryPlayTarget.seasonNumber ?: 1}季·${primaryPlayTarget.episodeNumber ?: 1}集 ${formatDuration(primaryPlayTarget.resumeMs)}"
            isSeries && primaryPlayTarget.id != item.id ->
                "播放 第${primaryPlayTarget.seasonNumber ?: 1}季·${primaryPlayTarget.episodeNumber ?: 1}集"
            else -> "立即播放"
        }
    }

    val openUrl: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    val mergedLinks = remember(ratings, item.externalLinks) {
        val seenNames = mutableSetOf<String>()
        val seenUrls = mutableSetOf<String>()
        buildList {
            fun addUnique(label: String, url: String) {
                val lower = label.lowercase(Locale.US).trim()
                val normKey = when {
                    lower.contains("豆瓣") || lower.contains("douban") -> "douban"
                    lower.contains("tmdb") || lower.contains("themoviedb") -> "tmdb"
                    lower.contains("imdb") -> "imdb"
                    lower.contains("tvdb") || lower.contains("thetvdb") -> "tvdb"
                    else -> lower.replace("电影", "").trim()
                }
                val normUrl = url.trim().trimEnd('/').lowercase(Locale.US)
                if (seenNames.add(normKey) && seenUrls.add(normUrl)) {
                    add(label to url)
                }
            }
            ratings?.doubanUrl?.let { addUnique("豆瓣电影", it) }
            ratings?.imdbUrl?.let { addUnique("IMDb", it) }
            ratings?.tmdbUrl?.let { addUnique("TMDB", it) }
            item.externalLinks.forEach { addUnique(it.name, it.url) }
        }
    }

    val listState = rememberLazyListState()
    val scrolledPastHero by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 420 }
    }
    val topMaskAlpha by animateFloatAsState(
        targetValue = if (scrolledPastHero) 1f else 0f,
        animationSpec = tween(260, easing = detailEaseOutCubic),
        label = "detailTopMask"
    )
    // 上报详情头图在窗口中的位置，供首页轮播 Hero 的展开/返回飞行层作为终点。
    // 滚离顶部后失效，让转场回退为普通淡出，不强行把已滚走的海报飞回首页。
    val heroReturnMaxScrollPx = with(density) { (coverHeight.toPx() * 0.50f).roundToInt().coerceAtLeast(2) }
    var heroBoxRect by remember(item.id) { mutableStateOf<Rect?>(null) }
    val heroAtRest by remember(listState, heroReturnMaxScrollPx) {
        derivedStateOf {
            listState.firstVisibleItemIndex == 0 &&
                listState.firstVisibleItemScrollOffset <= heroReturnMaxScrollPx
        }
    }
    val latestOnHeroBounds by rememberUpdatedState(onHeroBoundsChanged)
    LaunchedEffect(heroAtRest, heroBoxRect) {
        latestOnHeroBounds(if (heroAtRest) heroBoxRect else null)
    }
    DisposableEffect(item.id) {
        onDispose { latestOnHeroBounds(null) }
    }
    val detailContentBackdrop = rememberLayerBackdrop()

    Box(
        modifier = Modifier
            .fillMaxSize()
    ) {
        // 供顶栏左返回、右 ⋯ 液态玻璃按钮实时透明折射采样
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(detailContentBackdrop)
        ) {
            // 列表内玻璃只采样同级背景，避免回读包含自身的页面图层。
            Box(modifier = Modifier.fillMaxSize().layerBackdrop(detailBgBackdrop)) {
                AmbientDiffusionBackground(palette = ambientPalette, isDark = isDark)
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(bottom = 44.dp)
            ) {
                // 1. 头部海报与简介
                item {
                    val isTabletDetail = com.prism.player.ui.theme.rememberPrismAdaptiveInfo().useSplitPane
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .layout { measurable, constraints ->
                                    val poster = measurable.measure(constraints)
                                    layout(poster.width, (poster.height - ratingOverlap.roundToPx()).coerceAtLeast(0)) {
                                        poster.placeRelative(0, 0)
                                    }
                                }
                                .height(coverHeight)
                                .onGloballyPositioned { coordinates ->
                                    if (coordinates.isAttached &&
                                        listState.firstVisibleItemIndex == 0 &&
                                        listState.firstVisibleItemScrollOffset <= heroReturnMaxScrollPx
                                    ) {
                                        val topLeft = coordinates.positionInWindow()
                                        val parallaxY = listState.firstVisibleItemScrollOffset.toFloat() * 0.20f
                                        val visualTop = topLeft.y + parallaxY
                                        val r = Rect(
                                            left = topLeft.x,
                                            top = visualTop,
                                            right = topLeft.x + coordinates.size.width.toFloat(),
                                            bottom = visualTop + coordinates.size.height.toFloat()
                                        )
                                        if (heroBoxRect != r) heroBoxRect = r
                                    }
                                }
                        ) {
                            val heroDetailRaw = item.heroBackdropUrl.ifBlank { item.backdropUrl }
                            val heroDetailImg = com.prism.player.core.player.PosterQualityLogic.upgradeEmbyImageUrl(
                                heroDetailRaw,
                                com.prism.player.core.player.PosterQualityLogic.HERO_BACKDROP_MAX_WIDTH,
                                92
                            )
                            val coverHeightPx = with(androidx.compose.ui.platform.LocalDensity.current) { coverHeight.toPx().coerceAtLeast(1f) }
                            val heroScrollOffset by remember(listState) {
                                derivedStateOf {
                                    if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset.toFloat() else coverHeightPx
                                }
                            }
                            val heroScrollFrac = (heroScrollOffset / coverHeightPx).coerceIn(0f, 1f)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clipToBounds()
                                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                    .drawWithContent {
                                        // Only one masked copy may paint the feather during a shared flight.
                                        if (initialHeroPainter != null && heroAtRest &&
                                            (captionMotion?.progress?.invoke() ?: 1f) < com.prism.player.core.player.HeroTransitionMath.FLIGHT_END_HP
                                        ) return@drawWithContent
                                        drawContent()
                                        drawRect(
                                            brush = com.prism.player.ui.theme.HeroFeatherSpec.detailBottomMaskBrush(
                                                isWideDetail = isTabletLandscape,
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
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            translationY = heroScrollOffset * 0.20f
                                            val s = 1f + heroScrollFrac * 0.025f
                                            scaleX = s
                                            scaleY = s
                                        }
                                ) {
                                if (heroDetailImg.isNotBlank()) {
                                    val heroRequest = remember(heroDetailImg, item.id, item.backdropTag, item.primaryTag) {
                                        ImageCacheHelper.buildCachedImageRequest(
                                            context = context,
                                            url = heroDetailImg,
                                            itemId = item.id,
                                            imageType = "backdrop",
                                            imageTag = item.backdropTag,
                                            sizeTier = "w1600",
                                            placeholderKey = if (initialHeroPainter == null) {
                                                ImageCacheHelper.cacheKey(item.id, "primary", item.primaryTag, "w600")
                                            } else null
                                        )
                                    }
                                    val heroPainter = coil.compose.rememberAsyncImagePainter(
                                        model = heroRequest,
                                        contentScale = ContentScale.Crop,
                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                    )
                                    val heroReady = heroPainter.state is coil.compose.AsyncImagePainter.State.Success
                                    val heroFailed = heroPainter.state is coil.compose.AsyncImagePainter.State.Error
                                    val hasInitialHero = initialHeroPainter != null
                                    val heroLoading = !heroReady && !heroFailed && !hasInitialHero
                                    val heroRevealAlpha by animateFloatAsState(
                                        targetValue = if (heroReady || hasInitialHero) 1f else 0f,
                                        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                                        label = "detailHeroRevealAlpha"
                                    )
                                    val heroRevealScale by animateFloatAsState(
                                        targetValue = if (heroReady || hasInitialHero) 1f else 1.035f,
                                        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
                                        label = "detailHeroRevealScale"
                                    )
                                    val allowHdUpgrade = hasInitialHero && !initialHeroTopAligned && heroReady
                                    val hdCrossfadeAlpha by animateFloatAsState(
                                        targetValue = if (allowHdUpgrade && isTransitionSettled) 1f else 0f,
                                        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                                        label = "detailHeroHdCrossfade"
                                    )
                                    if (!heroFailed || hasInitialHero) {
                                        if (hasInitialHero) {
                                            val settledZoom = com.prism.player.core.player.HeroTransitionMath.posterZoomScale(1f)
                                            val settledShiftY = coverHeightPx * com.prism.player.core.player.HeroTransitionMath.posterVerticalShiftFraction(
                                                flightP = 1f,
                                                heroTopAligned = initialHeroTopAligned
                                            )
                                            val settledOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, if (initialHeroTopAligned) 0f else 0.5f)
                                            val initialHeroAlign = if (initialHeroTopAligned) Alignment.TopCenter else Alignment.Center
                                            androidx.compose.foundation.Image(
                                                painter = initialHeroPainter!!,
                                                contentDescription = item.name,
                                                contentScale = ContentScale.Crop,
                                                alignment = initialHeroAlign,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer {
                                                        transformOrigin = settledOrigin
                                                        scaleX = settledZoom
                                                        scaleY = settledZoom
                                                        translationY = settledShiftY
                                                    }
                                            )
                                            if (hdCrossfadeAlpha > 0.005f) {
                                                androidx.compose.foundation.Image(
                                                    painter = heroPainter,
                                                    contentDescription = null,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .graphicsLayer {
                                                            transformOrigin = settledOrigin
                                                            scaleX = settledZoom
                                                            scaleY = settledZoom
                                                            translationY = settledShiftY
                                                            alpha = hdCrossfadeAlpha
                                                        }
                                                )
                                            }
                                        } else {
                                            if (heroLoading || heroRevealAlpha < 0.99f) {
                                                // 冷缓存加载大图期间先用首页已缓存的海报铺底 + 柔和波光，彻底杜绝闪白
                                                if (item.primaryUrl.isNotBlank()) {
                                                    AsyncImage(
                                                        model = ImageCacheHelper.buildCachedImageRequest(
                                                            context, item.primaryUrl, item.id, "primary", item.primaryTag, "w600"
                                                        ),
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .graphicsLayer { alpha = ((1f - heroRevealAlpha) * 0.92f).coerceIn(0f, 1f) }
                                                    )
                                                }
                                                DetailCoverWaveShimmer(
                                                    isDark = isDark,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .graphicsLayer { alpha = ((1f - heroRevealAlpha) * 0.55f).coerceIn(0f, 1f) }
                                                )
                                            }
                                            androidx.compose.foundation.Image(
                                                painter = heroPainter,
                                                contentDescription = item.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer {
                                                        alpha = heroRevealAlpha
                                                        scaleX = heroRevealScale
                                                        scaleY = heroRevealScale
                                                    }
                                            )
                                        }
                                    } else if (item.primaryUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = ImageCacheHelper.buildCachedImageRequest(
                                                context, item.primaryUrl, item.id, "primary", item.primaryTag, "w600"
                                            ),
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                } else if (item.primaryUrl.isNotBlank()) {
                                    val heroPrimaryFallback = com.prism.player.core.player.PosterQualityLogic.resolveHeroPrimaryUrl(
                                        item.heroPrimaryUrl, item.primaryUrl
                                    )
                                    val primaryRequest = remember(heroPrimaryFallback, item.id, item.primaryTag) {
                                        ImageCacheHelper.buildCachedImageRequest(
                                            context, heroPrimaryFallback, item.id, "primary", item.primaryTag, "w1200"
                                        )
                                    }
                                    val primaryPainter = coil.compose.rememberAsyncImagePainter(
                                        model = primaryRequest,
                                        contentScale = ContentScale.Crop,
                                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High
                                    )
                                    val shownPainter = if (primaryPainter.state is coil.compose.AsyncImagePainter.State.Success || initialHeroPainter == null) {
                                        primaryPainter
                                    } else initialHeroPainter
                                    androidx.compose.foundation.Image(
                                        painter = shownPainter,
                                        contentDescription = item.name,
                                        contentScale = ContentScale.Crop,
                                        alignment = Alignment.TopCenter,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(com.prism.player.ui.theme.HeroFeatherSpec.TOP_SCRIM_HEIGHT)
                                    .align(Alignment.TopCenter)
                                    .background(com.prism.player.ui.theme.HeroFeatherSpec.topScrimBrush(isDark, ambientCanvas))
                            )

                            if (!isTabletDetail) {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(start = 24.dp, end = 24.dp, bottom = ratingOverlap + 4.dp)
                                    .captionTarget(captionMotion, captionMotion?.captions?.title),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                if (!item.logoUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = ImageCacheHelper.buildCachedImageRequest(
                                            context, item.logoUrl, item.id, "logo", item.logoTag, "w720"
                                        ),
                                        contentDescription = item.name,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxWidth(0.96f).height(96.dp)
                                    )
                                } else {
                                    Text(
                                        text = item.name,
                                        color = textPrimary,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            }
                        }

                        if (isTabletDetail) {
                            val ratingAppCtx = context.applicationContext
                            val cachedDetailSeed = remember(item.serverId, item.id) {
                                com.prism.player.core.metadata.RatingProvider.cachedBundle(ratingAppCtx, item)?.second
                            }
                            val liveDetailBundle by remember(item.serverId, item.id) {
                                com.prism.player.core.metadata.RatingProvider.ratingUpdates(item)
                            }.collectAsState()
                            val effectiveRatings = remember(ratings, liveDetailBundle, cachedDetailSeed) {
                                val a = ratings
                                val b = liveDetailBundle?.ratings
                                val c = cachedDetailSeed?.ratings
                                if (a == null && b == null && c == null) null
                                else com.prism.player.core.metadata.MultiSourceRatings(
                                    doubanScore = a?.doubanScore ?: b?.doubanScore ?: c?.doubanScore,
                                    doubanUrl = a?.doubanUrl ?: b?.doubanUrl ?: c?.doubanUrl,
                                    tmdbScore = a?.tmdbScore ?: b?.tmdbScore ?: c?.tmdbScore,
                                    tmdbUrl = a?.tmdbUrl ?: b?.tmdbUrl ?: c?.tmdbUrl,
                                    imdbScore = a?.imdbScore ?: b?.imdbScore ?: c?.imdbScore,
                                    imdbUrl = a?.imdbUrl ?: b?.imdbUrl ?: c?.imdbUrl,
                                    rottenTomatoesScore = a?.rottenTomatoesScore ?: b?.rottenTomatoesScore ?: c?.rottenTomatoesScore
                                )
                            }
                            val effectiveExtraRatings = remember(extraRatings, liveDetailBundle, cachedDetailSeed) {
                                buildMap {
                                    cachedDetailSeed?.extra?.let { putAll(it) }
                                    liveDetailBundle?.extra?.let { putAll(it) }
                                    putAll(extraRatings)
                                }
                            }
                            val metaSubLine = buildList {
                                if (item.runtimeMinutes > 0) add("${item.runtimeMinutes}分钟")
                                item.premiereDate?.let { add(it) } ?: item.year?.let { add("$it") }
                                item.officialRating?.let { add(it) }
                                if (isSeries && item.episodeCount != null) add("${item.episodeCount}集")
                                if (item.genres.isNotEmpty()) add(item.genres.take(2).joinToString(" / "))
                            }.distinct()

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 20.dp, end = 24.dp),
                                horizontalArrangement = Arrangement.spacedBy(24.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                val posterImg = item.primaryUrl.ifBlank { item.backdropUrl }
                                Box(
                                    modifier = Modifier
                                        .width(222.dp)
                                        .aspectRatio(2f / 3f)
                                        .shadow(
                                            elevation = if (isDark) 18.dp else 12.dp,
                                            shape = RoundedCornerShape(16.dp),
                                            ambientColor = Color.Black.copy(alpha = 0.28f),
                                            spotColor = Color.Black.copy(alpha = 0.34f)
                                        )
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0))
                                        .border(
                                            0.8.dp,
                                            if (isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.80f),
                                            RoundedCornerShape(16.dp)
                                        )
                                ) {
                                    if (posterImg.isNotBlank()) {
                                        AsyncImage(
                                            model = ImageCacheHelper.buildCachedImageRequest(
                                                context, posterImg, item.id, "primary", item.primaryTag, "w600"
                                            ),
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(top = 2.dp)
                                        .animateContentSize(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)),
                                    horizontalAlignment = Alignment.Start,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .height(82.dp)
                                            .captionTarget(captionMotion, captionMotion?.captions?.title),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (!item.logoUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = ImageCacheHelper.buildCachedImageRequest(
                                                    context, item.logoUrl, item.id, "logo", item.logoTag, "w720"
                                                ),
                                                contentDescription = item.name,
                                                contentScale = ContentScale.Fit,
                                                alignment = Alignment.CenterStart,
                                                modifier = Modifier
                                                    .widthIn(max = 400.dp)
                                                    .height(82.dp)
                                            )
                                        } else {
                                            val useLightTitle = com.prism.player.ui.theme.rememberHeroTitleUseLightText(
                                                imageUrl = fallbackSeriesBackdrop,
                                                isDark = isDark,
                                                leftFrac = 0.24f,
                                                rightFrac = 0.72f,
                                                topFrac = 0.56f,
                                                bottomFrac = 0.80f
                                            )
                                            val adaptiveTitleColor = if (useLightTitle) Color.White else Color(0xFF111827)
                                            val adaptiveShadow = androidx.compose.ui.graphics.Shadow(
                                                color = if (useLightTitle) Color.Black.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.78f),
                                                offset = Offset(0f, 2f),
                                                blurRadius = 12f
                                            )
                                            Text(
                                                text = item.name,
                                                color = adaptiveTitleColor,
                                                fontSize = 30.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                style = androidx.compose.ui.text.TextStyle(shadow = adaptiveShadow)
                                            )
                                        }
                                    }

                                    if (settings.showRatingsBar) {
                                        Box(
                                            modifier = Modifier
                                                .height(22.dp)
                                                .captionTarget(captionMotion, captionMotion?.captions?.ratings),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            MinimalRatingsLine(
                                                item = item,
                                                ratings = effectiveRatings,
                                                settings = settings,
                                                textPrimary = textPrimary,
                                                textSecondary = textSecondary,
                                                extraRatings = effectiveExtraRatings,
                                                allowMdbFallback = true,
                                                alignStart = true,
                                                onOpenUrl = openUrl
                                            )
                                        }
                                    }

                                    if (metaSubLine.isNotEmpty()) {
                                        Text(
                                            text = metaSubLine.joinToString(" · "),
                                            color = textSecondary,
                                            fontSize = 12.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    if (settings.enableMediaBadges && coreHeaderBadges.isNotEmpty()) {
                                        val borderlessPack = BadgePackManager.isBuiltInBorderlessPack(activeBadgePack.id) ||
                                            activeBadgePack.rules.any { it.iconUrl.isNotBlank() }
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(if (borderlessPack) 8.dp else 6.dp, Alignment.Start),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            coreHeaderBadges.forEach { tag ->
                                                PrismSpecBadge(tag = tag, pack = activeBadgePack, compact = false)
                                            }
                                        }
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(top = 2.dp)
                                    ) {
                                        LiquidGlassCircleButton(
                                            onClick = { onToggleFavorite(item) },
                                            backdrop = detailBgBackdrop,
                                            size = 46.dp,
                                            tintColor = secondaryBtnTint,
                                            blurRadius = 6.dp,
                                            refractionHeight = 14.dp,
                                            refractionAmount = 26.dp,
                                            borderWidth = 1.0.dp,
                                            borderAlpha = if (isDark) 0.65f else 0.88f,
                                            modifier = Modifier.shadow(
                                                elevation = if (isDark) 8.dp else 6.dp,
                                                shape = CircleShape,
                                                ambientColor = Color.Black.copy(alpha = 0.16f),
                                                spotColor = Color.Black.copy(alpha = 0.22f)
                                            )
                                        ) {
                                            Icon(
                                                imageVector = if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                                contentDescription = if (item.isFavorite) "取消收藏" else "收藏",
                                                tint = if (item.isFavorite) Color(0xFFEF4444) else secondaryBtnIconTint,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }

                                        var playBounds by remember { mutableStateOf<Rect?>(null) }
                                        val hasDetailBackdrop = item.heroBackdropUrl.isNotBlank() || item.backdropUrl.isNotBlank()
                                        LiquidGlassCapsuleButton(
                                            onClick = {
                                                val anchor = playBounds?.let { bounds ->
                                                    PlaybackSourceAnchor(
                                                        bounds = bounds,
                                                        isCard = false,
                                                        cornerRadiusDp = 24f,
                                                        label = ctaLabel,
                                                        surfaceColor = Color(0xFF101318),
                                                        contentColor = Color.White,
                                                        coverFlight = true,
                                                        imageUrl = fallbackSeriesBackdrop,
                                                        imageItemId = item.id,
                                                        imageType = if (hasDetailBackdrop) "backdrop" else "primary",
                                                        imageTag = if (hasDetailBackdrop) item.backdropTag else item.primaryTag,
                                                        imageSizeTier = if (hasDetailBackdrop) "w1600" else "w600",
                                                        placeholderCacheKey = if (hasDetailBackdrop && item.primaryUrl.isNotBlank()) {
                                                            ImageCacheHelper.cacheKey(item.id, "primary", item.primaryTag, "w600")
                                                        } else null
                                                    )
                                                }
                                                val chosen = selectedVersion
                                                if (chosen != null) onPlayVersion(chosen, anchor)
                                                else onPlayItem(primaryPlayTarget, anchor)
                                            },
                                            enabled = !isPlayButtonLoading,
                                            backdrop = detailBgBackdrop,
                                            shape = RoundedCornerShape(50),
                                            tintColor = playBtnTint,
                                            blurRadius = 6.dp,
                                            refractionHeight = 14.dp,
                                            refractionAmount = 26.dp,
                                            borderWidth = 1.0.dp,
                                            borderAlpha = if (isDark) 0.65f else 0.88f,
                                            modifier = Modifier
                                                .widthIn(min = 196.dp, max = 268.dp)
                                                .height(46.dp)
                                                .shadow(
                                                    elevation = if (isDark) 8.dp else 6.dp,
                                                    shape = RoundedCornerShape(50),
                                                    ambientColor = Color.Black.copy(alpha = 0.16f),
                                                    spotColor = Color.Black.copy(alpha = 0.22f)
                                                )
                                                .onGloballyPositioned { if (it.isAttached) playBounds = it.boundsInWindow() }
                                        ) {
                                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                AnimatedContent(
                                                    targetState = isPlayButtonLoading to ctaLabel,
                                                    transitionSpec = {
                                                        fadeIn(tween(220, easing = detailEaseOutCubic)) togetherWith fadeOut(tween(150))
                                                    },
                                                    label = "tabletCtaContent"
                                                ) { (loading, label) ->
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.Center,
                                                        modifier = Modifier.padding(horizontal = 20.dp)
                                                    ) {
                                                        if (loading) {
                                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = playBtnFg)
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Text("正在加载", color = playBtnFg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                                        } else {
                                                            Icon(Icons.Rounded.PlayArrow, null, tint = playBtnFg, modifier = Modifier.size(21.dp))
                                                            Spacer(modifier = Modifier.width(5.dp))
                                                            Text(label, color = playBtnFg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        val isSeriesEpisodeTarget = isSeries && primaryPlayTarget.type.equals("Episode", ignoreCase = true)
                                        var showPlayedMenuTab by remember { mutableStateOf(false) }
                                        Box {
                                            LiquidGlassCircleButton(
                                                onClick = {
                                                    if (isSeriesEpisodeTarget) {
                                                        showPlayedMenuTab = true
                                                    } else {
                                                        onTogglePlayed(primaryPlayTarget)
                                                        android.widget.Toast.makeText(
                                                            context,
                                                            if (primaryPlayTarget.isPlayed) "已取消看过标记" else "已标记为已观看",
                                                            android.widget.Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                },
                                                backdrop = detailBgBackdrop,
                                                size = 46.dp,
                                                tintColor = secondaryBtnTint,
                                                blurRadius = 6.dp,
                                                refractionHeight = 14.dp,
                                                refractionAmount = 26.dp,
                                                borderWidth = 1.0.dp,
                                                borderAlpha = if (isDark) 0.65f else 0.88f,
                                                modifier = Modifier.shadow(
                                                    elevation = if (isDark) 8.dp else 6.dp,
                                                    shape = CircleShape,
                                                    ambientColor = Color.Black.copy(alpha = 0.16f),
                                                    spotColor = Color.Black.copy(alpha = 0.22f)
                                                )
                                            ) {
                                                if (primaryPlayTarget.isPlayed) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(23.dp)
                                                            .clip(CircleShape)
                                                            .border(1.8.dp, Color(0xFF22C55E), CircleShape),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = "取消已看",
                                                            tint = Color(0xFF22C55E),
                                                            modifier = Modifier.size(14.dp)
                                                        )
                                                    }
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Outlined.CheckCircle,
                                                        contentDescription = "标记已看",
                                                        tint = secondaryBtnIconTint,
                                                        modifier = Modifier.size(21.dp)
                                                    )
                                                }
                                            }
                                            if (isSeriesEpisodeTarget) {
                                                val targetEpNum = primaryPlayTarget.episodeNumber
                                                val batchIds = remember(episodes, primaryPlayTarget.id) {
                                                    com.prism.player.core.player.EpisodePlayedBatchLogic
                                                        .episodesUpToTarget(episodes.map { it.id to it.episodeNumber }, primaryPlayTarget.id)
                                                        .toSet()
                                                }
                                                val batchTargets = remember(episodes, batchIds, primaryPlayTarget) {
                                                    val matched = episodes.filter { it.id in batchIds }
                                                    if (matched.isNotEmpty()) matched else listOf(primaryPlayTarget)
                                                }
                                                val epTitle = targetEpNum?.let { "第 $it 集" } ?: "当前集"
                                                val batchLabel = targetEpNum?.let { "截至第 $it 集均标为已观看" } ?: "截至当前集均标为已观看"
                                                val batchRangeText = targetEpNum?.let { "第 1–$it 集（共 ${batchTargets.size} 集）" } ?: "共 ${batchTargets.size} 集"
                                                LiquidGlassAnchoredMenuPopup(
                                                    expanded = showPlayedMenuTab,
                                                    onDismissRequest = { showPlayedMenuTab = false },
                                                    transformOrigin = TransformOrigin(0.92f, 0f),
                                                    alignment = Alignment.TopEnd,
                                                    offset = IntOffset(0, with(density) { 54.dp.roundToPx() }),
                                                    backdrop = detailBgBackdrop,
                                                    width = 216.dp
                                                ) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .liquidMenuRow {
                                                                showPlayedMenuTab = false
                                                                onSetItemsPlayed(listOf(primaryPlayTarget), false)
                                                                android.widget.Toast.makeText(context, "已标记${epTitle}为未观看", android.widget.Toast.LENGTH_SHORT).show()
                                                            }
                                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text("标记为未观看", color = textPrimary, fontSize = 13.5.sp)
                                                        if (!primaryPlayTarget.isPlayed) {
                                                            Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                                        }
                                                    }
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .liquidMenuRow {
                                                                showPlayedMenuTab = false
                                                                onSetItemsPlayed(listOf(primaryPlayTarget), true)
                                                                android.widget.Toast.makeText(context, "已标记${epTitle}为已观看", android.widget.Toast.LENGTH_SHORT).show()
                                                            }
                                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text("标记为已观看", color = textPrimary, fontSize = 13.5.sp)
                                                        if (primaryPlayTarget.isPlayed) {
                                                            Icon(Icons.Rounded.Check, null, tint = Color(0xFF22C55E), modifier = Modifier.size(18.dp))
                                                        }
                                                    }
                                                    HorizontalDivider(color = textPrimary.copy(alpha = 0.08f))
                                                    Column(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .liquidMenuRow {
                                                                showPlayedMenuTab = false
                                                                onSetItemsPlayed(batchTargets, true)
                                                                android.widget.Toast.makeText(context, "已标记${batchRangeText}为已观看", android.widget.Toast.LENGTH_SHORT).show()
                                                            }
                                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                                    ) {
                                                        Text(batchLabel, color = textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                                        Text("共 ${batchTargets.size} 集", color = textSecondary, fontSize = 11.sp)
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (showEpisodeSynopsis || synopsis.isNotBlank()) {
                                        AnimatedContent(
                                            targetState = synopsis.ifBlank { "暂无本集简介" },
                                            transitionSpec = {
                                                fadeIn(tween(180, easing = detailEaseOutCubic)) togetherWith fadeOut(tween(120))
                                            },
                                            modifier = Modifier
                                                .widthIn(max = 760.dp)
                                                .fillMaxWidth()
                                                .animateContentSize(animationSpec = tween(220, easing = detailEaseOutCubic))
                                                .clickable(enabled = synopsis.isNotBlank()) { synopsisExpanded = !synopsisExpanded }
                                                .padding(top = 2.dp),
                                            label = "detailSynopsis"
                                        ) { displaySynopsis ->
                                            Text(
                                                text = displaySynopsis,
                                                color = textPrimary.copy(alpha = 0.80f),
                                                fontSize = 13.sp,
                                                lineHeight = 20.sp,
                                                maxLines = if (synopsisExpanded) 24 else 3,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing))
                                .padding(horizontal = 22.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (settings.showRatingsBar) {
                                val ratingAppCtx = context.applicationContext
                                val cachedDetailSeed = remember(item.serverId, item.id) {
                                    com.prism.player.core.metadata.RatingProvider.cachedBundle(ratingAppCtx, item)?.second
                                }
                                val liveDetailBundle by remember(item.serverId, item.id) {
                                    com.prism.player.core.metadata.RatingProvider.ratingUpdates(item)
                                }.collectAsState()
                                val effectiveRatings = remember(ratings, liveDetailBundle, cachedDetailSeed) {
                                    val a = ratings
                                    val b = liveDetailBundle?.ratings
                                    val c = cachedDetailSeed?.ratings
                                    if (a == null && b == null && c == null) null
                                    else com.prism.player.core.metadata.MultiSourceRatings(
                                        doubanScore = a?.doubanScore ?: b?.doubanScore ?: c?.doubanScore,
                                        doubanUrl = a?.doubanUrl ?: b?.doubanUrl ?: c?.doubanUrl,
                                        tmdbScore = a?.tmdbScore ?: b?.tmdbScore ?: c?.tmdbScore,
                                        tmdbUrl = a?.tmdbUrl ?: b?.tmdbUrl ?: c?.tmdbUrl,
                                        imdbScore = a?.imdbScore ?: b?.imdbScore ?: c?.imdbScore,
                                        imdbUrl = a?.imdbUrl ?: b?.imdbUrl ?: c?.imdbUrl,
                                        rottenTomatoesScore = a?.rottenTomatoesScore ?: b?.rottenTomatoesScore ?: c?.rottenTomatoesScore
                                    )
                                }
                                val effectiveExtraRatings = remember(extraRatings, liveDetailBundle, cachedDetailSeed) {
                                    buildMap {
                                        cachedDetailSeed?.extra?.let { putAll(it) }
                                        liveDetailBundle?.extra?.let { putAll(it) }
                                        putAll(extraRatings)
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(22.dp)
                                        .captionTarget(captionMotion, captionMotion?.captions?.ratings),
                                    contentAlignment = Alignment.Center
                                ) {
                                    MinimalRatingsLine(
                                        item = item,
                                        ratings = effectiveRatings,
                                        settings = settings,
                                        textPrimary = textPrimary,
                                        textSecondary = textSecondary,
                                        extraRatings = effectiveExtraRatings,
                                        allowMdbFallback = true,
                                        onOpenUrl = openUrl
                                    )
                                }
                            }

                            val metaSubLine = buildList {
                                if (item.runtimeMinutes > 0) add("${item.runtimeMinutes}分钟")
                                item.premiereDate?.let { add(it) } ?: item.year?.let { add("$it") }
                                item.officialRating?.let { add(it) }
                                if (isSeries && item.episodeCount != null) add("${item.episodeCount}集")
                                if (item.genres.isNotEmpty()) add(item.genres.take(2).joinToString(" / "))
                            }.distinct()
                            if (metaSubLine.isNotEmpty()) {
                                Text(
                                    text = metaSubLine.joinToString(" · "),
                                        modifier = Modifier.graphicsLayer {
                                            val p = captionMotion?.progress?.invoke() ?: 1f
                                            alpha = com.prism.player.core.player.HeroTransitionMath.detailTextReveal(p)
                                            translationY = (1f - alpha) * 10.dp.toPx()
                                        },
                                    color = textSecondary,
                                    fontSize = 11.5.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            // 按实际媒体信息绘制规格标识
                            if (settings.enableMediaBadges && coreHeaderBadges.isNotEmpty()) {
                                val borderlessPack = BadgePackManager.isBuiltInBorderlessPack(activeBadgePack.id) ||
                                    activeBadgePack.rules.any { it.iconUrl.isNotBlank() }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(if (borderlessPack) 8.dp else 5.dp, Alignment.CenterHorizontally),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .graphicsLayer {
                                            val p = captionMotion?.progress?.invoke() ?: 1f
                                            alpha = com.prism.player.core.player.HeroTransitionMath.detailTextReveal(p)
                                            translationY = (1f - alpha) * 10.dp.toPx()
                                        }
                                ) {
                                    coreHeaderBadges.forEach { tag ->
                                        PrismSpecBadge(tag = tag, pack = activeBadgePack, compact = false)
                                    }
                                }
                            }



                            Spacer(modifier = Modifier.height(4.dp))

                            val detailAdaptive = com.prism.player.ui.theme.rememberPrismAdaptiveInfo()
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                            Row(
                                modifier = if (detailAdaptive.isTabletActive) {
                                    Modifier.widthIn(max = 420.dp).fillMaxWidth()
                                } else {
                                    Modifier.fillMaxWidth()
                                },
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // 收藏按钮（左侧，真实对接 Emby / Jellyfin FavoriteItems API）
                                LiquidGlassCircleButton(
                                    onClick = { onToggleFavorite(item) },
                                    backdrop = detailBgBackdrop,
                                    size = 48.dp,
                                    tintColor = secondaryBtnTint,
                                    blurRadius = 6.dp,
                                    refractionHeight = 14.dp,
                                    refractionAmount = 26.dp,
                                    borderWidth = 1.0.dp,
                                    borderAlpha = if (isDark) 0.65f else 0.88f,
                                    modifier = Modifier.shadow(
                                        elevation = if (isDark) 8.dp else 6.dp,
                                        shape = CircleShape,
                                        ambientColor = Color.Black.copy(alpha = 0.16f),
                                        spotColor = Color.Black.copy(alpha = 0.22f)
                                    )
                                ) {
                                    Icon(
                                        imageVector = if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = if (item.isFavorite) "取消收藏" else "收藏",
                                        tint = if (item.isFavorite) Color(0xFFEF4444) else secondaryBtnIconTint,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }

                                var playBounds by remember { mutableStateOf<Rect?>(null) }
                                val hasDetailBackdrop = item.heroBackdropUrl.isNotBlank() || item.backdropUrl.isNotBlank()
                                LiquidGlassCapsuleButton(
                                    onClick = {
                                        val anchor = playBounds?.let { bounds ->
                                            PlaybackSourceAnchor(
                                                bounds = bounds,
                                                isCard = false,
                                                cornerRadiusDp = 24f,
                                                label = ctaLabel,
                                                surfaceColor = Color(0xFF101318),
                                                contentColor = Color.White,
                                                coverFlight = true,
                                                imageUrl = fallbackSeriesBackdrop,
                                                imageItemId = item.id,
                                                imageType = if (hasDetailBackdrop) "backdrop" else "primary",
                                                imageTag = if (hasDetailBackdrop) item.backdropTag else item.primaryTag,
                                                imageSizeTier = if (hasDetailBackdrop) "w1600" else "w600",
                                                placeholderCacheKey = if (hasDetailBackdrop && item.primaryUrl.isNotBlank()) {
                                                    ImageCacheHelper.cacheKey(item.id, "primary", item.primaryTag, "w600")
                                                } else null
                                            )
                                        }
                                        val chosen = selectedVersion
                                        if (chosen != null) onPlayVersion(chosen, anchor)
                                        else onPlayItem(primaryPlayTarget, anchor)
                                    },
                                    enabled = !isPlayButtonLoading,
                                    backdrop = detailBgBackdrop,
                                    shape = RoundedCornerShape(50),
                                    tintColor = playBtnTint,
                                    blurRadius = 6.dp,
                                    refractionHeight = 14.dp,
                                    refractionAmount = 26.dp,
                                    borderWidth = 1.0.dp,
                                    borderAlpha = if (isDark) 0.65f else 0.88f,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .shadow(
                                            elevation = if (isDark) 8.dp else 6.dp,
                                            shape = RoundedCornerShape(50),
                                            ambientColor = Color.Black.copy(alpha = 0.16f),
                                            spotColor = Color.Black.copy(alpha = 0.22f)
                                        )
                                        .onGloballyPositioned { if (it.isAttached) playBounds = it.boundsInWindow() }
                                ) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        AnimatedContent(
                                            targetState = isPlayButtonLoading to ctaLabel,
                                            transitionSpec = {
                                                fadeIn(tween(220, easing = detailEaseOutCubic)) togetherWith fadeOut(tween(150))
                                            },
                                            label = "ctaContent"
                                        ) { (loading, label) ->
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center,
                                                modifier = Modifier.padding(horizontal = 16.dp)
                                            ) {
                                                if (loading) {
                                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = playBtnFg)
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text("正在加载", color = playBtnFg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                                } else {
                                                    Icon(Icons.Rounded.PlayArrow, null, tint = playBtnFg, modifier = Modifier.size(21.dp))
                                                    Spacer(modifier = Modifier.width(5.dp))
                                                    Text(label, color = playBtnFg, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                        }
                                    }
                                }

                                // 标记已看：电影直接切换；剧集单集弹出 3 项选择菜单（未观看 / 已观看 / 截至当前集均标为已观看）
                                val isSeriesEpisodeTarget = isSeries && primaryPlayTarget.type.equals("Episode", ignoreCase = true)
                                var showPlayedMenu by remember { mutableStateOf(false) }
                                Box {
                                    LiquidGlassCircleButton(
                                        onClick = {
                                            if (isSeriesEpisodeTarget) {
                                                showPlayedMenu = true
                                            } else {
                                                onTogglePlayed(primaryPlayTarget)
                                                android.widget.Toast.makeText(
                                                    context,
                                                    if (primaryPlayTarget.isPlayed) "已取消看过标记" else "已标记为已观看",
                                                    android.widget.Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        },
                                        backdrop = detailBgBackdrop,
                                        size = 48.dp,
                                        tintColor = secondaryBtnTint,
                                        blurRadius = 6.dp,
                                        refractionHeight = 14.dp,
                                        refractionAmount = 26.dp,
                                        borderWidth = 1.0.dp,
                                        borderAlpha = if (isDark) 0.65f else 0.88f,
                                        modifier = Modifier.shadow(
                                            elevation = if (isDark) 8.dp else 6.dp,
                                            shape = CircleShape,
                                            ambientColor = Color.Black.copy(alpha = 0.16f),
                                            spotColor = Color.Black.copy(alpha = 0.22f)
                                        )
                                    ) {
                                        if (primaryPlayTarget.isPlayed) {
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .border(1.8.dp, Color(0xFF22C55E), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = "取消已看",
                                                    tint = Color(0xFF22C55E),
                                                    modifier = Modifier.size(15.dp)
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = Icons.Outlined.CheckCircle,
                                                contentDescription = "标记已看",
                                                tint = secondaryBtnIconTint,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    if (isSeriesEpisodeTarget) {
                                        val targetEpNum = primaryPlayTarget.episodeNumber
                                        val batchIds = remember(episodes, primaryPlayTarget.id) {
                                            com.prism.player.core.player.EpisodePlayedBatchLogic
                                                .episodesUpToTarget(episodes.map { it.id to it.episodeNumber }, primaryPlayTarget.id)
                                                .toSet()
                                        }
                                        val batchTargets = remember(episodes, batchIds, primaryPlayTarget) {
                                            val matched = episodes.filter { it.id in batchIds }
                                            if (matched.isNotEmpty()) matched else listOf(primaryPlayTarget)
                                        }
                                        val epTitle = targetEpNum?.let { "第 $it 集" } ?: "当前集"
                                        val batchLabel = targetEpNum?.let { "截至第 $it 集均标为已观看" } ?: "截至当前集均标为已观看"
                                        val batchRangeText = targetEpNum?.let { "第 1–$it 集（共 ${batchTargets.size} 集）" } ?: "共 ${batchTargets.size} 集"
                                        LiquidGlassAnchoredMenuPopup(
                                            expanded = showPlayedMenu,
                                            onDismissRequest = { showPlayedMenu = false },
                                            transformOrigin = TransformOrigin(0.92f, 0f),
                                            alignment = Alignment.TopEnd,
                                            offset = IntOffset(0, with(density) { 54.dp.roundToPx() }),
                                            backdrop = detailBgBackdrop,
                                            width = 216.dp,
                                            shape = RoundedCornerShape(16.dp),
                                            tintColor = null,
                                            blurRadius = 16.dp,
                                            borderWidth = 0.6.dp,
                                            borderAlpha = 0.36f
                                        ) {
                                            Text(
                                                text = "$epTitle · 观看状态",
                                                color = textSecondary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                            )
                                            HorizontalDivider(color = textPrimary.copy(alpha = 0.08f))
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .liquidMenuRow {
                                                        showPlayedMenu = false
                                                        onSetItemsPlayed(listOf(primaryPlayTarget), false)
                                                        android.widget.Toast.makeText(context, "已标记${epTitle}为未观看", android.widget.Toast.LENGTH_SHORT).show()
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text("标记为未观看", color = textPrimary, fontSize = 13.5.sp)
                                                if (!primaryPlayTarget.isPlayed) {
                                                    Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .liquidMenuRow {
                                                        showPlayedMenu = false
                                                        onSetItemsPlayed(listOf(primaryPlayTarget), true)
                                                        android.widget.Toast.makeText(context, "已标记${epTitle}为已观看", android.widget.Toast.LENGTH_SHORT).show()
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text("标记为已观看", color = textPrimary, fontSize = 13.5.sp)
                                                if (primaryPlayTarget.isPlayed) {
                                                    Icon(Icons.Rounded.Check, null, tint = Color(0xFF22C55E), modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            HorizontalDivider(color = textPrimary.copy(alpha = 0.08f))
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .liquidMenuRow {
                                                        showPlayedMenu = false
                                                        onSetItemsPlayed(batchTargets, true)
                                                        android.widget.Toast.makeText(context, "已标记${batchRangeText}为已观看", android.widget.Toast.LENGTH_SHORT).show()
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(batchLabel, color = textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                                Text("共 ${batchTargets.size} 集", color = textSecondary, fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }

                            }
                            }
                        }

                        if (showEpisodeSynopsis || synopsis.isNotBlank()) {
                            val overviewAdaptive = com.prism.player.ui.theme.rememberPrismAdaptiveInfo()
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                AnimatedContent(
                                    targetState = synopsis.ifBlank { "暂无本集简介" },
                                    transitionSpec = {
                                        fadeIn(tween(180, easing = detailEaseOutCubic)) togetherWith fadeOut(tween(120))
                                    },
                                    modifier = (if (overviewAdaptive.isTabletActive) {
                                        Modifier.widthIn(max = 760.dp).fillMaxWidth()
                                    } else {
                                        Modifier.fillMaxWidth()
                                    })
                                        .animateContentSize(animationSpec = tween(220, easing = detailEaseOutCubic))
                                        .clickable(enabled = synopsis.isNotBlank()) { synopsisExpanded = !synopsisExpanded }
                                        .padding(horizontal = 22.dp, vertical = 10.dp),
                                    label = "detailSynopsis"
                                ) { displaySynopsis ->
                                    Text(
                                        text = displaySynopsis,
                                        color = textPrimary.copy(alpha = 0.80f),
                                        fontSize = 13.sp,
                                        lineHeight = 20.sp,
                                        maxLines = if (synopsisExpanded) 24 else 3,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                        }
                    }
                }

                // 2. 剧集（若为剧集）：左「第 1 季 ∨」，右「选集 N >」弹出底板
                if (isSeries) {
                    item {
                        if (isLoading && episodes.isEmpty()) {
                            val pulse by rememberInfiniteTransition(label = "epSkel").animateFloat(
                                initialValue = 0.35f,
                                targetValue = 0.72f,
                                animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
                                label = "epSkelAlpha"
                            )
                            val skelColor = if (isDark) Color.White.copy(alpha = 0.10f * pulse) else Color.Black.copy(alpha = 0.07f * pulse)
                            Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                                Box(modifier = Modifier.padding(horizontal = 22.dp).width(96.dp).height(18.dp).clip(RoundedCornerShape(6.dp)).background(skelColor))
                                Spacer(modifier = Modifier.height(12.dp))
                                LazyRow(contentPadding = PaddingValues(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(3) {
                                        Column(modifier = Modifier.width(220.dp)) {
                                            Box(modifier = Modifier.fillMaxWidth().height(124.dp).clip(RoundedCornerShape(15.dp)).background(skelColor))
                                            Spacer(modifier = Modifier.height(7.dp))
                                            Box(modifier = Modifier.fillMaxWidth(0.68f).height(13.dp).clip(RoundedCornerShape(5.dp)).background(skelColor))
                                            Spacer(modifier = Modifier.height(5.dp))
                                            Box(modifier = Modifier.fillMaxWidth(0.92f).height(10.dp).clip(RoundedCornerShape(4.dp)).background(skelColor))
                                        }
                                    }
                                }
                            }
                        } else if (seasons.isNotEmpty() || episodes.isNotEmpty()) {
                            val curSeasonName = seasons.seasonLabel(selectedSeasonIdx, selectedEpisode?.seasonNumber ?: initialSeasonNumber)
                            Column(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 22.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box {
                                        val seasonPillInteraction = remember { MutableInteractionSource() }
                                        Row(
                                            modifier = Modifier
                                                .liquidSwellPress(seasonPillInteraction, growth = 6.dp, enabled = seasons.size > 1)
                                                .clip(CircleShape)
                                                .clickable(
                                                    interactionSource = seasonPillInteraction,
                                                    indication = null,
                                                    enabled = seasons.size > 1
                                                ) { showSeasonMenu = true }
                                                .padding(end = 4.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = curSeasonName,
                                                color = textPrimary,
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            if (seasons.size > 1) {
                                                Icon(
                                                    Icons.Rounded.KeyboardArrowDown,
                                                    contentDescription = "切换季",
                                                    tint = textSecondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        LiquidGlassAnchoredMenuPopup(
                                            expanded = showSeasonMenu && seasons.size > 1,
                                            onDismissRequest = { showSeasonMenu = false },
                                            transformOrigin = TransformOrigin(0.18f, 0f),
                                            alignment = Alignment.TopStart,
                                            offset = IntOffset(-with(density) { 6.dp.roundToPx() }, with(density) { 32.dp.roundToPx() }),
                                            backdrop = detailBgBackdrop,
                                            width = 160.dp,
                                            shape = RoundedCornerShape(16.dp),
                                            tintColor = null,
                                            blurRadius = 16.dp,
                                            borderWidth = 0.6.dp,
                                            borderAlpha = 0.36f
                                        ) {
                                            seasons.forEachIndexed { idx, s ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .liquidMenuRow {
                                                            selectedSeasonIdx = idx
                                                            selectedEpisode = null
                                                            showSeasonMenu = false
                                                            onSelectSeason(s)
                                                        }
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = seasons.seasonLabel(idx),
                                                        color = textPrimary,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (idx == selectedSeasonIdx) FontWeight.SemiBold else FontWeight.Normal
                                                    )
                                                    if (idx == selectedSeasonIdx) {
                                                        Icon(Icons.Rounded.Check, null, tint = textPrimary, modifier = Modifier.size(15.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    val unwatchedCount = episodes.count { !it.isPlayed && it.progress < 0.90f }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (episodes.isNotEmpty() && unwatchedCount in 1 until episodes.size) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(textPrimary.copy(alpha = if (isDark) 0.09f else 0.06f))
                                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                                            ) {
                                                Text(
                                                    text = "未看 $unwatchedCount",
                                                    color = textSecondary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    softWrap = false
                                                )
                                            }
                                        }
                                        val epPillInteraction = remember { MutableInteractionSource() }
                                        Row(
                                            modifier = Modifier
                                                .liquidSwellPress(epPillInteraction, growth = 6.dp)
                                                .clip(CircleShape)
                                                .clickable(
                                                    interactionSource = epPillInteraction,
                                                    indication = null
                                                ) { onOpenEpisodeList(selectedSeasonIdx) }
                                                .padding(horizontal = 4.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "共 ${episodes.size} 集",
                                                color = textSecondary,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Icon(
                                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                contentDescription = "展开沉浸式选集页",
                                                tint = textSecondary,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                    }
                                }

                                if (!isSeriesEnded) {
                                    val nextEp = seriesSchedule?.nextEpisode
                                    val schedulePillText = when {
                                        nextEp != null && nextEp.airDate.length >= 10 ->
                                            "下次更新 ${nextEp.airDate} · S${nextEp.seasonNumber}E${nextEp.episodeNumber}"
                                        isSeriesSubscribed -> "已订阅 · 查看更新表"
                                        else -> "查看播出更新表"
                                    }
                                    val scheduleHighlight = nextEp != null || isSeriesSubscribed
                                    val schedBlue = if (isDark) Color(0xFF60A5FA) else Color(0xFF2563EB)
                                    val schedInteraction = remember { MutableInteractionSource() }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 22.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .liquidSwellPress(schedInteraction, growth = 4.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (scheduleHighlight) schedBlue.copy(alpha = if (isDark) 0.16f else 0.10f)
                                                    else textPrimary.copy(alpha = if (isDark) 0.08f else 0.055f)
                                                )
                                                .clickable(interactionSource = schedInteraction, indication = null) {
                                                    showScheduleSheet = true
                                                }
                                                .padding(horizontal = 10.dp, vertical = 4.5.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isSeriesSubscribed) Icons.Rounded.NotificationsActive else Icons.Rounded.CalendarMonth,
                                                contentDescription = "播出对照表",
                                                tint = if (scheduleHighlight) schedBlue else textSecondary,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = schedulePillText,
                                                color = if (scheduleHighlight) schedBlue else textSecondary,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                contentDescription = null,
                                                tint = (if (scheduleHighlight) schedBlue else textSecondary).copy(alpha = 0.72f),
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                } else {
                                    Spacer(modifier = Modifier.height(10.dp))
                                }

                                LazyRow(
                                    state = episodesRowState,
                                    contentPadding = PaddingValues(horizontal = 22.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    itemsIndexed(episodes, key = { _, ep -> ep.id }) { idx, ep ->
                                        val isEpSelected = selectedEpisode?.id == ep.id
                                        SlimEpisodeCard(
                                            episode = ep,
                                            fallbackBackdropUrl = fallbackSeriesBackdrop,
                                            isSelected = isEpSelected,
                                            textPrimary = textPrimary,
                                            textSecondary = textSecondary,
                                            showSynopsis = !showEpisodeSynopsis,
                                            onClick = { bounds ->
                                                if (isEpSelected) {
                                                    val epImageUrl = when {
                                                        !ep.primaryTag.isNullOrBlank() && ep.primaryUrl.isNotBlank() -> ep.primaryUrl
                                                        !ep.backdropTag.isNullOrBlank() && ep.backdropUrl.isNotBlank() -> ep.backdropUrl
                                                        ep.primaryUrl.isNotBlank() -> ep.primaryUrl
                                                        else -> fallbackSeriesBackdrop
                                                    }
                                                    val epPlaceholderKey = if (item.heroBackdropUrl.isNotBlank() || item.backdropUrl.isNotBlank()) {
                                                        ImageCacheHelper.cacheKey(item.id, "backdrop", item.backdropTag, "w1080")
                                                    } else null
                                                    val anchor = bounds?.let { rect ->
                                                        PlaybackSourceAnchor(
                                                            bounds = rect,
                                                            isCard = true,
                                                            cornerRadiusDp = 16f,
                                                            label = "",
                                                            surfaceColor = Color(0xFF141820),
                                                            contentColor = Color.White,
                                                            coverFlight = true,
                                                            imageUrl = epImageUrl,
                                                            imageItemId = ep.id,
                                                            imageType = "primary",
                                                            imageSizeTier = "",
                                                            placeholderCacheKey = epPlaceholderKey
                                                        )
                                                    }
                                                    if (selectedVersion != null) onPlayVersion(selectedVersion, anchor) else onPlayItem(ep, anchor)
                                                } else {
                                                    selectedEpisode = ep
                                                    if (showEpisodeSynopsis) synopsisExpanded = false
                                                    scope.launch {
                                                        episodesRowState.animateScrollToItem(idx)
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (settings.showServerAggregation && (versionOptions.isNotEmpty() || versionStatus.isNotEmpty() || isAggregatingVersions)) {
                    item {
                        val serverGroups = remember(ranked) {
                            val grouped = LinkedHashMap<String, MutableList<MediaVersionOption>>()
                            ranked.forEach { v ->
                                grouped.getOrPut(v.server.id) { mutableListOf() }.add(v)
                            }
                            grouped.entries.map { (sid, list) -> sid to list.toList() }
                        }
                        val defaultMultiServerId = remember(serverGroups, selectedVersion?.server?.id) {
                            val selSid = selectedVersion?.server?.id
                            serverGroups.firstOrNull { it.first == selSid && it.second.size > 1 }?.first
                        }
                        var expandedServerId by remember(item.id, selectedEpisode?.id) { mutableStateOf<String?>(null) }
                        var userCollapsedMulti by remember(item.id, selectedEpisode?.id) { mutableStateOf(false) }
                        val activeMultiServerId = when {
                            expandedServerId != null && serverGroups.any { it.first == expandedServerId && it.second.size > 1 } -> expandedServerId
                            !userCollapsedMulti -> defaultMultiServerId
                            else -> null
                        }
                        val activeMultiGroup = remember(serverGroups, activeMultiServerId) {
                            activeMultiServerId?.let { sid -> serverGroups.firstOrNull { it.first == sid }?.second }.orEmpty()
                        }

                        Column(Modifier.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        if (isSeries && selectedEpisode?.episodeNumber != null) "第${selectedEpisode?.episodeNumber}集 · 播放资源" else "播放资源",
                                        color = textPrimary,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    AnimatedVisibility(
                                        visible = isAggregatingVersions,
                                        enter = fadeIn(tween(150)),
                                        exit = fadeOut(tween(150))
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(14.dp),
                                            strokeWidth = 1.8.dp,
                                            color = textSecondary
                                        )
                                    }
                                }
                                val dlTargetForCap = if (isSeries) selectedEpisode ?: item else item
                                val dlAllowedByServer = (selectedVersion?.item?.canDownload ?: dlTargetForCap.canDownload ?: item.canDownload) != false
                                val existingDlTask = remember(downloadTasks, dlTargetForCap.id, selectedVersion?.id) {
                                    downloadTasks.firstOrNull { it.mediaItemId == dlTargetForCap.id }
                                }
                                if (onEnqueueDownload != null && (dlAllowedByServer || existingDlTask != null)) {
                                    val dlTarget = dlTargetForCap
                                    val dlTask = existingDlTask
                                    val dlPct = if (dlTask != null && dlTask.totalBytes > 0L) {
                                        (DownloadStorageLogic.computeProgressFraction(dlTask.downloadedBytes, dlTask.totalBytes) * 100f).toInt()
                                    } else 0
                                    val dlLabel = when (dlTask?.status) {
                                        DownloadStatus.COMPLETED -> "已离线"
                                        DownloadStatus.DOWNLOADING -> "${dlPct}%"
                                        DownloadStatus.QUEUED -> "队列中"
                                        DownloadStatus.PAUSED -> "已暂停"
                                        else -> "下载"
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(end = 6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(
                                                    if (dlTask?.status == DownloadStatus.COMPLETED) Color(0xFF10B981).copy(alpha = 0.16f)
                                                    else textPrimary.copy(alpha = 0.08f)
                                                )
                                                .clickable {
                                                    if (dlTask?.status == DownloadStatus.COMPLETED || dlTask?.status == DownloadStatus.DOWNLOADING) {
                                                        onOpenDownloads?.invoke()
                                                    } else {
                                                        val targetItem = selectedVersion?.item ?: dlTarget
                                                        val targetServer = selectedVersion?.server ?: activeServer
                                                        onEnqueueDownload(targetItem, targetServer, selectedVersion?.mediaSourceId)
                                                    }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = when (dlTask?.status) {
                                                    DownloadStatus.COMPLETED -> Icons.Rounded.DownloadDone
                                                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> Icons.Rounded.Downloading
                                                    else -> Icons.Rounded.Download
                                                },
                                                contentDescription = dlLabel,
                                                tint = if (dlTask?.status == DownloadStatus.COMPLETED) Color(0xFF10B981)
                                                    else if (dlTask?.status == DownloadStatus.DOWNLOADING) Color(0xFF22C55E)
                                                    else textPrimary.copy(alpha = 0.85f),
                                                modifier = Modifier.size(13.5.dp)
                                            )
                                            Text(
                                                dlLabel,
                                                color = if (dlTask?.status == DownloadStatus.COMPLETED) Color(0xFF10B981)
                                                    else if (dlTask?.status == DownloadStatus.DOWNLOADING) Color(0xFF22C55E)
                                                    else textPrimary.copy(alpha = 0.85f),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        if (isSeries && episodes.any { !it.isMissingEpisode }) {
                                            Text(
                                                "选集",
                                                color = textPrimary.copy(alpha = 0.78f),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(textPrimary.copy(alpha = 0.08f))
                                                    .clickable { showBatchDownloadSheet = true }
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                                if (versionOptions.isNotEmpty()) {
                                    Text(
                                        "${versionOptions.size} 个版本  ›",
                                        color = textPrimary.copy(alpha = .74f),
                                        fontSize = 12.5.sp,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable { versionSheet = true }
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            if (serverGroups.isNotEmpty()) {
                                val serverGroupListState = rememberLazyListState()
                                val firstServerGroupKey = serverGroups.firstOrNull()?.first
                                LaunchedEffect(item.id, selectedEpisode?.id, firstServerGroupKey) {
                                    if (serverGroups.isNotEmpty()) {
                                        serverGroupListState.scrollToItem(0)
                                    }
                                }
                                LazyRow(
                                    state = serverGroupListState,
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(serverGroups, key = { it.first }) { (serverId, groupVersions) ->
                                        val isMulti = groupVersions.size > 1
                                        val isExpanded = isMulti && activeMultiServerId == serverId
                                        val shown = groupVersions.firstOrNull { it.id == selectedVersion?.id } ?: groupVersions.first()
                                        VersionTile(
                                            v = shown,
                                            best = recommendedVersionId != null && groupVersions.any { it.id == recommendedVersionId },
                                            selected = groupVersions.any { it.id == selectedVersion?.id },
                                            badgePack = activeBadgePack,
                                            stackCount = if (isMulti) groupVersions.size else null,
                                            isExpanded = isExpanded,
                                            modifier = Modifier.width(152.dp)
                                        ) {
                                            if (!isMulti) {
                                                manualVersionId = shown.id
                                                expandedServerId = null
                                                userCollapsedMulti = true
                                            } else {
                                                val alreadyInGroup = groupVersions.any { it.id == selectedVersion?.id }
                                                if (!alreadyInGroup) {
                                                    manualVersionId = groupVersions.first().id
                                                    expandedServerId = serverId
                                                    userCollapsedMulti = false
                                                } else if (isExpanded) {
                                                    expandedServerId = null
                                                    userCollapsedMulti = true
                                                } else {
                                                    expandedServerId = serverId
                                                    userCollapsedMulti = false
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (isAggregatingVersions) {
                                Text(
                                    text = "正在聚合可用播放源…",
                                    color = textSecondary.copy(alpha = 0.8f),
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                                )
                            }

                            AnimatedVisibility(
                                visible = activeMultiGroup.size > 1,
                                enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                                exit = fadeOut(tween(130)) + shrinkVertically(tween(160))
                            ) {
                                val accent = MaterialTheme.colorScheme.primary
                                val baseLabels = remember(activeMultiGroup) {
                                    val raw = activeMultiGroup.map { v ->
                                        com.prism.player.core.player.CalendarScheduleLogic.formatCompactVersionLabel(
                                            resolution = v.techSpecs.resolutionLabel,
                                            hdr = v.techSpecs.hdrLabel,
                                            codec = v.techSpecs.videoCodecLabel,
                                            fps = v.techSpecs.fpsLabel,
                                            isIso = v.techSpecs.isIso,
                                            fallbackName = v.versionName
                                        )
                                    }
                                    val counts = raw.groupingBy { it }.eachCount()
                                    val seen = mutableMapOf<String, Int>()
                                    activeMultiGroup.mapIndexed { idx, v ->
                                        val base = raw[idx]
                                        if ((counts[base] ?: 1) <= 1) base
                                        else {
                                            val upperPath = "${v.filePath.orEmpty()} ${v.versionName}".uppercase(Locale.US)
                                            val extra = when {
                                                v.techSpecs.isIso -> "ISO"
                                                "REMUX" in upperPath -> "REMUX"
                                                "BLU-RAY" in upperPath || "BLURAY" in upperPath -> "Blu-ray"
                                                "WEB-DL" in upperPath || "WEBDL" in upperPath -> "WEB-DL"
                                                else -> v.techSpecs.container?.uppercase(Locale.US)?.takeIf { it.isNotBlank() && it != "UNKNOWN" }
                                            }
                                            val seq = (seen[base] ?: 0) + 1
                                            seen[base] = seq
                                            if (extra != null && !base.contains(extra, ignoreCase = true)) "$base · $extra" else "$base · #$seq"
                                        }
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Text(
                                        text = "${activeMultiGroup.firstOrNull()?.server?.displayName.orEmpty()} · ${activeMultiGroup.size} 个版本可选",
                                        color = textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 20.dp)
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        itemsIndexed(activeMultiGroup, key = { _, v -> v.id }) { idx, v ->
                                            val isSelected = selectedVersion?.id == v.id
                                            val isBest = recommendedVersionId != null && recommendedVersionId == v.id
                                            val audioCount = v.streamDetails.count { it.type.equals("Audio", true) }
                                            val subCount = v.streamDetails.count { it.type.equals("Subtitle", true) }
                                            val sizeCompact = formatVersionSizeCompact(v)
                                            val rateCompact = formatVersionBitrateCompact(v)
                                            val metrics = listOfNotNull(sizeCompact, rateCompact).joinToString(" · ").ifBlank { "直链" }
                                            val subShape = RoundedCornerShape(14.dp)
                                            val subScale by animateFloatAsState(
                                                targetValue = if (isSelected) 1.015f else 1.0f,
                                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                                                label = "subCardScale"
                                            )
                                            val subBg = when {
                                                isSelected -> if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.84f)
                                                isDark -> Color.White.copy(alpha = 0.06f)
                                                else -> Color.White.copy(alpha = 0.56f)
                                            }
                                            val subRimBrush = when {
                                                isSelected -> Brush.linearGradient(
                                                    if (isDark) listOf(Color.White.copy(alpha = 0.80f), Color.White.copy(alpha = 0.58f))
                                                    else listOf(Color(0xFF1E293B).copy(alpha = 0.56f), Color(0xFF1E293B).copy(alpha = 0.36f))
                                                )
                                                isDark -> Brush.linearGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.08f)))
                                                else -> Brush.linearGradient(listOf(Color(0xFF1E293B).copy(alpha = 0.10f), Color(0xFF1E293B).copy(alpha = 0.06f)))
                                            }
                                            val subInteraction = remember { MutableInteractionSource() }
                                            Column(
                                                modifier = Modifier
                                                    .widthIn(min = 162.dp, max = 212.dp)
                                                    .graphicsLayer {
                                                        scaleX = subScale
                                                        scaleY = subScale
                                                    }
                                                    .liquidSwellPress(subInteraction, growth = 3.dp)
                                                    .clip(subShape)
                                                    .background(subBg)
                                                    .border(if (isSelected) 1.3.dp else 0.65.dp, subRimBrush, subShape)
                                                    .clickable(interactionSource = subInteraction, indication = null) {
                                                        manualVersionId = v.id
                                                    }
                                                    .padding(horizontal = 11.dp, vertical = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(3.5.dp)
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = baseLabels.getOrElse(idx) { "版本 ${idx + 1}" },
                                                        color = textPrimary,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    if (isBest) {
                                                        Text(
                                                            "荐",
                                                            color = Color(0xFF714000),
                                                            fontSize = 9.sp,
                                                            lineHeight = 11.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier
                                                                .clip(CircleShape)
                                                                .background(Color(0xFFFFE3A1))
                                                                .padding(horizontal = 4.dp, vertical = 0.5.dp)
                                                        )
                                                    }
                                                    if (isSelected) {
                                                        Icon(
                                                            Icons.Rounded.Check,
                                                            contentDescription = null,
                                                            tint = textPrimary.copy(alpha = 0.86f),
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                    }
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                                                ) {
                                                    if (!sizeCompact.isNullOrBlank()) {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                            Icon(Icons.Rounded.Storage, null, Modifier.size(10.5.dp), tint = textSecondary.copy(alpha = 0.82f))
                                                            Text(sizeCompact, color = textSecondary, fontSize = 10.sp, maxLines = 1, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                                        }
                                                    }
                                                    if (!rateCompact.isNullOrBlank()) {
                                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                            Icon(Icons.Rounded.Speed, null, Modifier.size(10.5.dp), tint = textSecondary.copy(alpha = 0.82f))
                                                            Text(rateCompact, color = textSecondary, fontSize = 10.sp, maxLines = 1, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                                        }
                                                    }
                                                    if (sizeCompact.isNullOrBlank() && rateCompact.isNullOrBlank()) {
                                                        Text(metrics, color = textSecondary, fontSize = 10.sp, maxLines = 1)
                                                    }
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                    ) {
                                                        Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, Modifier.size(10.dp), tint = textSecondary.copy(alpha = 0.8f))
                                                        Text("$audioCount", color = textSecondary, fontSize = 9.5.sp, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
                                                        Spacer(Modifier.width(2.dp))
                                                        Icon(Icons.Rounded.Subtitles, null, Modifier.size(10.dp), tint = textSecondary.copy(alpha = 0.8f))
                                                        Text("$subCount", color = textSecondary, fontSize = 9.5.sp, style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"))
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

                // 4. 演员与主创
                if (isTransitionSettled && settings.showDetailCast && (item.studios.isNotEmpty() || item.people.isNotEmpty())) {
                    item {
                        SlimSection(title = "演员与主创") {
                            if (item.studios.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 22.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    item.studios.forEach { st ->
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f))
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text(st, color = textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            if (item.people.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 22.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    items(item.people) { person ->
                                        Column(
                                            modifier = Modifier.width(72.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(68.dp)
                                                    .clip(CircleShape)
                                                    .background(surface.copy(alpha = 0.9f))
                                                    .border(0.75.dp, if (isDark) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.08f), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (!person.imageUrl.isNullOrBlank()) {
                                                    AsyncImage(
                                                        model = person.imageUrl,
                                                        contentDescription = person.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    Icon(Icons.Rounded.Person, null, tint = textSecondary.copy(alpha = 0.5f), modifier = Modifier.size(28.dp))
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(person.name, color = textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (person.role.isNotBlank()) {
                                                Text(person.role, color = textSecondary, fontSize = 10.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. 分类标签
                if (isTransitionSettled && settings.showDetailGenres && item.genres.isNotEmpty()) {
                    item {
                        SlimSection(title = "分类标签") {
                            FlowRow(
                                modifier = Modifier.padding(horizontal = 22.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                item.genres.forEach { g ->
                                    Box(
                                        modifier = Modifier
                                            .liquidSwellTap(growth = 6.dp)
                                            .clip(CircleShape)
                                            .background(if (isDark) Color.White.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.34f))
                                            .border(0.6.dp, glassRimBrush, CircleShape)
                                            .padding(horizontal = 13.dp, vertical = 6.dp)
                                    ) {
                                        Text(g, color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. 艺术图
                if (isTransitionSettled && settings.showDetailArtworks && artworks.isNotEmpty()) {
                    item {
                        SlimSection(title = "艺术图") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 22.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(artworks) { url ->
                                    AsyncImage(
                                        model = url,
                                        contentDescription = "艺术图",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(230.dp)
                                            .height(130.dp)
                                            .clip(RoundedCornerShape(15.dp))
                                            .background(surface.copy(alpha = 0.6f))
                                            .clickable { fullscreenArtwork = url }
                                    )
                                }
                            }
                        }
                    }
                }

                // 7. 类似作品（15dp 圆角 + 精确回传 PosterOriginBounds）
                // 不再等转场 settle 才组合：进详情的第一帧就开始下发海报请求，转场结束前后即可见（加载更快）
                if (settings.showDetailSimilar && similarItems.isNotEmpty()) {
                    item {
                        SlimSection(title = "类似作品") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 22.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(similarItems, key = { it.id }) { sim ->
                                    var simRect by remember { mutableStateOf<Rect?>(null) }
                                    val simInteraction = remember { MutableInteractionSource() }
                                    Column(
                                        modifier = Modifier
                                            .width(108.dp)
                                            // 与首页海报同款果冻按压：按下横向略鼓、纵向压扁 5%，松手 Bouncy 回弹
                                            .fluidGlassPress(
                                                interactionSource = simInteraction,
                                                pressedScale = 0.975f,
                                                squash = 0.025f
                                            )
                                            .clickable(
                                                interactionSource = simInteraction,
                                                indication = null
                                            ) {
                                                val origin = simRect?.let {
                                                    PosterOriginBounds.fromRect(
                                                        rect = it,
                                                        cornerRadiusDp = 15f,
                                                        imageUrl = sim.primaryUrl.ifBlank { sim.backdropUrl },
                                                        scopeKey = "similar_${item.id}_${sim.id}"
                                                    )
                                                }
                                                onOpenSimilar(sim, origin)
                                            }
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(2f / 3f)
                                                .onGloballyPositioned { simRect = it.boundsInWindow() }
                                                .clip(RoundedCornerShape(15.dp))
                                                .background(surface.copy(alpha = 0.7f))
                                        ) {
                                            val simHasPrimary = sim.primaryUrl.isNotBlank()
                                            AsyncImage(
                                                // 走统一图片缓存（与首页海报同键 id_primary_tag_w360）：命中内存/磁盘缓存，不再裸 URL 直连
                                                model = ImageCacheHelper.buildCachedImageRequest(
                                                    context = context,
                                                    url = if (simHasPrimary) sim.primaryUrl else sim.backdropUrl.ifBlank { sim.primaryUrl },
                                                    itemId = sim.id,
                                                    imageType = if (simHasPrimary) "primary" else "backdrop",
                                                    imageTag = if (simHasPrimary) sim.primaryTag else sim.backdropTag,
                                                    sizeTier = if (simHasPrimary) "w360" else "w640"
                                                ),
                                                contentDescription = sim.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                            if (settings.showRatingBadge) {
                                                sim.rating?.takeIf { it > 0.0 }?.let { r ->
                                                    Row(
                                                        modifier = Modifier
                                                            .align(Alignment.TopStart)
                                                            .padding(6.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(0xFF0A0D16).copy(alpha = 0.62f))
                                                            .border(0.5.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                                            .padding(horizontal = 5.5.dp, vertical = 2.5.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(2.5.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Star,
                                                            contentDescription = null,
                                                            tint = Color(0xFFFFD466),
                                                            modifier = Modifier.size(10.dp)
                                                        )
                                                        Text(
                                                            text = String.format(Locale.US, "%.1f", r),
                                                            color = Color.White,
                                                            fontSize = 10.sp,
                                                            lineHeight = 11.sp,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(5.dp))
                                        Text(sim.name, color = textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }

                // 8. 外部链接（IMDb / TMDB / 豆瓣 / TVDB 等）
                if (isTransitionSettled && settings.showDetailExternalLinks && mergedLinks.isNotEmpty()) {
                    item {
                        SlimSection(title = "外部链接") {
                            FlowRow(
                                modifier = Modifier.padding(horizontal = 22.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                mergedLinks.forEach { (label, url) ->
                                    val linkInteraction = remember { MutableInteractionSource() }
                                    Row(
                                        modifier = Modifier
                                            .liquidSwellPress(linkInteraction, growth = 6.dp)
                                            .clip(CircleShape)
                                            .background(if (isDark) Color.White.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.36f))
                                            .border(0.6.dp, glassRimBrush, CircleShape)
                                            .clickable(interactionSource = linkInteraction, indication = null) { openUrl(url) }
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(label, color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = textSecondary, modifier = Modifier.size(13.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // 9. 最底部：媒体信息（横向滑动轨道卡片：视频 / 多音轨 / 字幕 + 底部文件元数据）
                if (isTransitionSettled && settings.showDetailFileInfo && (activeStreams.isNotEmpty() || !activeFilePath.isNullOrBlank() || activeSpecs != null)) {
                    item {
                        val videoStreams = activeStreams.filter { it.type.equals("Video", true) }
                        val audioStreams = activeStreams.filter { it.type.equals("Audio", true) }
                        val subStreams = activeStreams.filter { it.type.equals("Subtitle", true) }
                        val cardBg = if (isDark) Color.White.copy(alpha = 0.075f) else Color.White.copy(alpha = 0.44f)
                        val activeDurationMs = (selectedEpisode?.durationMs?.takeIf { it > 0L } ?: item.durationMs)
                        val activeDateCreated = (selectedEpisode?.dateCreated?.takeIf { !it.isNullOrBlank() } ?: item.dateCreated)

                        SlimSection(title = "媒体信息") {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 22.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // 视频轨卡片（若无细流则基于 activeSpecs 兜底一张）
                                    val effectiveVideos = videoStreams.ifEmpty {
                                        if (activeSpecs != null) listOf(
                                            com.prism.player.core.server.MediaStreamDetail(
                                                type = "Video",
                                                displayTitle = listOfNotNull(
                                                    activeSpecs.resolutionLabel,
                                                    activeSpecs.hdrLabel,
                                                    activeSpecs.videoCodecLabel
                                                ).joinToString(" ").ifBlank { "视频轨道" },
                                                codec = activeSpecs.videoCodecLabel,
                                                bitDepth = activeSpecs.bitDepth,
                                                videoRange = activeSpecs.hdrLabel
                                            )
                                        ) else emptyList()
                                    }
                                    itemsIndexed(effectiveVideos, key = { idx, _ -> "vid_$idx" }) { _, v ->
                                        val vTitle = if (effectiveVideos.size > 1) "视频" else "视频"
                                        val resStr = if (v.width != null && v.height != null && v.width > 0 && v.height > 0) {
                                            "${v.width}x${v.height}"
                                        } else activeSpecs?.resolutionLabel
                                        val fpsStr = v.frameRate?.let { f ->
                                            val rounded = kotlin.math.round(f)
                                            if (kotlin.math.abs(f - rounded) < 0.01) "${rounded.toInt()} fps"
                                            else String.format(Locale.US, "%.3f fps", f)
                                        } ?: activeSpecs?.fpsLabel?.let { "$it fps" }
                                        val vBitrateStr = when {
                                            v.bitrateBps != null && v.bitrateBps > 0L ->
                                                String.format(Locale.US, "%.2f Mbps", v.bitrateBps / 1_000_000.0)
                                            activeBitrateMbps != null && activeBitrateMbps > 0.0 ->
                                                String.format(Locale.US, "%.2f Mbps", activeBitrateMbps)
                                            else -> null
                                        }
                                        val rows = buildList<Pair<String, String>> {
                                            v.displayTitle.takeIf { it.isNotBlank() }?.let { add("显示标题" to it) }
                                            v.language?.takeIf { it.isNotBlank() }?.let { add("语言" to it) }
                                            (v.codec ?: activeSpecs?.videoCodecLabel)?.takeIf { it.isNotBlank() }?.let { add("编码" to it.lowercase(Locale.US)) }
                                            resStr?.takeIf { it.isNotBlank() }?.let { add("分辨率" to it) }
                                            fpsStr?.takeIf { it.isNotBlank() }?.let { add("帧率" to it) }
                                            vBitrateStr?.let { add("比特率" to it) }
                                            (v.videoRange ?: activeSpecs?.hdrLabel)?.takeIf { it.isNotBlank() }?.let { add("动态范围" to it) }
                                            v.isInterlaced?.let { add("隔行扫描" to if (it) "是" else "否") }
                                            v.colorPrimaries?.takeIf { it.isNotBlank() }?.let { add("色彩原色" to it) }
                                            v.colorSpace?.takeIf { it.isNotBlank() }?.let { add("色彩空间" to it) }
                                            v.profile?.takeIf { it.isNotBlank() }?.let { add("配置" to it) }
                                            v.level?.takeIf { it.isNotBlank() }?.let { add("等级" to it) }
                                            v.aspectRatio?.takeIf { it.isNotBlank() }?.let { add("长宽比" to it) }
                                            (v.bitDepth ?: activeSpecs?.bitDepth)?.takeIf { it > 0 }?.let { add("位深" to "$it bit") }
                                            v.pixelFormat?.takeIf { it.isNotBlank() }?.let { add("像素格式" to it) }
                                        }
                                        MediaInfoTrackCard(
                                            icon = Icons.Rounded.Movie,
                                            title = vTitle,
                                            rows = rows,
                                            cardBg = cardBg,
                                            rimBrush = glassRimBrush,
                                            dividerColor = subtleDivider,
                                            textPrimary = textPrimary,
                                            textSecondary = textSecondary
                                        )
                                    }

                                    // 音频轨卡片（每条音轨一张独立卡片，完整 Emby/Jellyfin 字段）
                                    itemsIndexed(audioStreams, key = { idx, _ -> "aud_$idx" }) { idx, a ->
                                        val aTitle = if (audioStreams.size > 1) "音频 ${idx + 1}" else "音频"
                                        val sampleStr = a.sampleRate?.takeIf { it > 0 }?.let { "$it Hz" }
                                        val aBitrateStr = a.bitrateBps?.takeIf { it > 0L }?.let { bps ->
                                            if (bps >= 1_000_000L) String.format(Locale.US, "%.2f Mbps", bps / 1_000_000.0)
                                            else "${bps / 1000L} kbps"
                                        }
                                        val rows = buildList<Pair<String, String>> {
                                            a.language?.takeIf { it.isNotBlank() }?.let { add("语言" to it) }
                                            a.codec?.takeIf { it.isNotBlank() }?.let { add("编码" to it.lowercase(Locale.US)) }
                                            a.profile?.takeIf { it.isNotBlank() }?.let { add("配置" to it) }
                                            aBitrateStr?.let { add("比特率" to it) }
                                            a.channels?.takeIf { it.isNotBlank() }?.let { add("布局" to it) }
                                            a.channelCount?.takeIf { it > 0 }?.let { add("声道" to it.toString()) }
                                            sampleStr?.let { add("采样率" to it) }
                                            add("外部" to if (a.isExternal) "是" else "否")
                                            add("默认" to if (a.isDefault) "是" else "否")
                                            a.displayTitle.takeIf { it.isNotBlank() }?.let { add("显示标题" to it) }
                                        }
                                        MediaInfoTrackCard(
                                            icon = Icons.AutoMirrored.Rounded.VolumeUp,
                                            title = aTitle,
                                            rows = rows,
                                            cardBg = cardBg,
                                            rimBrush = glassRimBrush,
                                            dividerColor = subtleDivider,
                                            textPrimary = textPrimary,
                                            textSecondary = textSecondary
                                        )
                                    }

                                    // 字幕轨卡片（完整 Emby/Jellyfin 字段）
                                    itemsIndexed(subStreams, key = { idx, _ -> "sub_$idx" }) { idx, sub ->
                                        val subTitle = if (subStreams.size > 1) "字幕 ${idx + 1}" else "字幕"
                                        val rows = buildList<Pair<String, String>> {
                                            sub.title?.takeIf { it.isNotBlank() }?.let { add("标题" to it) }
                                            sub.language?.takeIf { it.isNotBlank() }?.let { add("语言" to it) }
                                            sub.codec?.takeIf { it.isNotBlank() }?.let { add("编码" to it.lowercase(Locale.US)) }
                                            add("强制" to if (sub.isForced) "是" else "否")
                                            add("外部" to if (sub.isExternal) "是" else "否")
                                            add("默认" to if (sub.isDefault) "是" else "否")
                                            sub.displayTitle.takeIf { it.isNotBlank() }?.let { add("显示标题" to it) }
                                            sub.displayLanguage?.takeIf { it.isNotBlank() }?.let { add("显示语言" to it) }
                                        }
                                        MediaInfoTrackCard(
                                            icon = Icons.Rounded.Subtitles,
                                            title = subTitle,
                                            rows = rows,
                                            cardBg = cardBg,
                                            rimBrush = glassRimBrush,
                                            dividerColor = subtleDivider,
                                            textPrimary = textPrimary,
                                            textSecondary = textSecondary
                                        )
                                    }
                                }

                                // 底部文件元数据：原始服务器路径 + 紧凑容器/体积/入库日期底栏
                                val hasFooter = activeDurationMs > 0L || !activeDateCreated.isNullOrBlank() || !activeFilePath.isNullOrBlank() || activeSpecs != null
                                if (hasFooter) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 22.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(cardBg)
                                            .border(0.6.dp, glassRimBrush, RoundedCornerShape(16.dp))
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        activeFilePath?.takeIf { it.isNotBlank() }?.let { pathStr ->
                                            Text(
                                                text = pathStr,
                                                color = textSecondary.copy(alpha = 0.92f),
                                                fontSize = 11.sp,
                                                lineHeight = 16.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                        val compactMeta = buildList {
                                            activeSpecs?.container?.takeIf { it.isNotBlank() }?.uppercase(Locale.US)?.let { add(it) }
                                            activeSpecs?.fileSizeLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                                            if (activeDurationMs > 0L) {
                                                val totalSec = activeDurationMs / 1000L
                                                val h = totalSec / 3600L
                                                val m = (totalSec % 3600L) / 60L
                                                val s = totalSec % 60L
                                                add(
                                                    if (h > 0L) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
                                                    else String.format(Locale.US, "%02d:%02d", m, s)
                                                )
                                            }
                                            activeDateCreated?.takeIf { it.isNotBlank() }?.let { add(it.take(10)) }
                                        }
                                        if (compactMeta.isNotEmpty()) {
                                            Text(
                                                text = compactMeta.joinToString("  ·  "),
                                                color = textSecondary.copy(alpha = 0.78f),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium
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

        // 顶部柔和渐隐遮罩（滚动越过 Hero 后淡显，保证状态栏可读且不把玻璃钮染白）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(90.dp)
                .align(Alignment.TopCenter)
                .graphicsLayer { alpha = topMaskAlpha }
                .background(
                    Brush.verticalGradient(
                        0.00f to ambientCanvas.copy(alpha = 0.56f),
                        0.60f to ambientCanvas.copy(alpha = 0.24f),
                        1.00f to Color.Transparent
                    )
                )
        )

        // 顶栏收口：左返回圆钮 + 右单颗 ⋯ 液态玻璃圆钮（通透实时折射 + 流体微形变）
        val btnIconTint = if (isDark) Color.White else Color(0xFF111827)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassCircleButton(
                onClick = onBack,
                backdrop = detailContentBackdrop,
                size = 44.dp
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = btnIconTint, modifier = Modifier.size(21.dp))
            }

            Box {
                LiquidGlassCircleButton(
                    onClick = { showMoreMenu = !showMoreMenu },
                    backdrop = detailContentBackdrop,
                    size = 44.dp
                ) {
                    Icon(Icons.Rounded.MoreHoriz, "更多操作", tint = btnIconTint, modifier = Modifier.size(22.dp))
                }
                LiquidGlassAnchoredMenuPopup(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false },
                    transformOrigin = TransformOrigin(0.88f, 0f),
                    alignment = Alignment.TopEnd,
                    offset = IntOffset(with(density) { 6.dp.roundToPx() }, with(density) { 46.dp.roundToPx() }),
                    backdrop = detailContentBackdrop,
                    width = 214.dp,
                    tintColor = null,
                    blurRadius = 16.dp,
                    refractionHeight = 10.dp,
                    refractionAmount = 16.dp,
                    borderWidth = 0.6.dp,
                    borderAlpha = 0.36f
                ) {
                    DetailMenuAction(
                        icon = Icons.Rounded.Dns,
                        title = "切换线路",
                        subtitle = "循环切换主备服务器地址",
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        onClick = { showMoreMenu = false; onSwitchServerLine() }
                    )
                    DetailMenuAction(
                        icon = Icons.Rounded.SwapHoriz,
                        title = "播放引擎",
                        subtitle = "当前：${activeEngineType.label}（点击切换）",
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        onClick = { showMoreMenu = false; onSwitchEngine() }
                    )
                    DetailMenuAction(
                        icon = Icons.Rounded.Cast,
                        title = "投屏",
                        subtitle = "打开系统投屏 / 无线显示",
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        onClick = { showMoreMenu = false; onCastOrShare() }
                    )
                    HorizontalDivider(
                        color = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                    val menuDlTarget = selectedVersion?.item ?: (if (isSeries) selectedEpisode ?: item else item)
                    val menuAllowDownload = (menuDlTarget.canDownload ?: item.canDownload) != false
                    if (onEnqueueDownload != null) {
                        if (menuAllowDownload) {
                        DetailMenuAction(
                            icon = Icons.Rounded.Download,
                            title = if (isSeries) "离线下载本集" else "离线下载影片",
                            subtitle = "缓存至本地，支持断点续传",
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onClick = {
                                showMoreMenu = false
                                val dlTarget = selectedVersion?.item ?: (if (isSeries) selectedEpisode ?: item else item)
                                val dlServer = selectedVersion?.server ?: activeServer
                                onEnqueueDownload(dlTarget, dlServer, selectedVersion?.mediaSourceId)
                            }
                        )
                        if (isSeries && episodes.any { !it.isMissingEpisode }) {
                            DetailMenuAction(
                                icon = Icons.Rounded.Downloading,
                                title = "批量下载剧集",
                                subtitle = "多选当前季剧集加入下载队列",
                                textPrimary = textPrimary,
                                textSecondary = textSecondary,
                                onClick = { showMoreMenu = false; showBatchDownloadSheet = true }
                            )
                        }
                        }
                        if (onOpenDownloads != null) {
                            DetailMenuAction(
                                icon = Icons.Rounded.DownloadDone,
                                title = "查看下载管理",
                                subtitle = "管理进度、暂停与离线播放",
                                textPrimary = textPrimary,
                                textSecondary = textSecondary,
                                onClick = { showMoreMenu = false; onOpenDownloads() }
                            )
                        }
                        HorizontalDivider(
                            color = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                        )
                    }
                    DetailMenuAction(
                        icon = Icons.Rounded.Refresh,
                        title = "刷新详情",
                        subtitle = "重新拉取元数据与资源版本",
                        textPrimary = textPrimary,
                        textSecondary = textSecondary,
                        onClick = { showMoreMenu = false; onRefresh() }
                    )
                }
            }
        }
    }

    // 批量下载剧集选择弹窗
    if (showBatchDownloadSheet && isSeries && onEnqueueDownload != null) {
        val downloadableEps = remember(episodes) { episodes.filterNot { it.isMissingEpisode } }
        val selectedIds = remember(downloadableEps) {
            androidx.compose.runtime.mutableStateListOf<String>()
        }
        val batchSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showBatchDownloadSheet = false },
            sheetState = batchSheetState,
            containerColor = if (isDark) Color(0xFF141824) else Color(0xFFF6F7FB)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("批量离线下载", color = textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (selectedIds.size == downloadableEps.size) "取消全选" else "全选",
                            color = textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    if (selectedIds.size == downloadableEps.size) {
                                        selectedIds.clear()
                                    } else {
                                        selectedIds.clear()
                                        selectedIds.addAll(downloadableEps.map { it.id })
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                        Text(
                            "加入队列 (${selectedIds.size})",
                            color = if (selectedIds.isNotEmpty()) MaterialTheme.colorScheme.background else textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (selectedIds.isNotEmpty()) textPrimary else textPrimary.copy(alpha = 0.14f))
                                .clickable(enabled = selectedIds.isNotEmpty()) {
                                    val chosen = downloadableEps.filter { it.id in selectedIds }
                                    chosen.forEach { ep -> onEnqueueDownload(ep, activeServer, null) }
                                    showBatchDownloadSheet = false
                                    Toast.makeText(context, "已提交 ${chosen.size} 集到下载队列", Toast.LENGTH_SHORT).show()
                                }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(downloadableEps, key = { it.id }) { ep ->
                        val existing = downloadTasks.firstOrNull { it.mediaItemId == ep.id }
                        val checked = ep.id in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (checked) selectedIds.remove(ep.id) else selectedIds.add(ep.id)
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { on ->
                                    if (on && ep.id !in selectedIds) selectedIds.add(ep.id)
                                    else if (!on) selectedIds.remove(ep.id)
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "第 ${ep.episodeNumber ?: "-"} 集 · ${ep.name}",
                                    color = textPrimary,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (existing != null) {
                                    Text(
                                        existing.status.label,
                                        color = if (existing.status == DownloadStatus.COMPLETED) Color(0xFF10B981) else Color(0xFF22C55E),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }

    // 单剧播出对照表 & 订阅追剧弹窗
    if (showScheduleSheet && isSeries && !isSeriesEnded) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val today = remember { LocalDate.now() }
        val todayIso = today.toString()
        val sched = seriesSchedule
        ModalBottomSheet(
            onDismissRequest = { showScheduleSheet = false },
            sheetState = sheetState,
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
                        Text(item.name, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = sched?.statusLabel ?: if (isScheduleLoading) "正在查询播出日期…" else "播出对照表",
                            color = textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = { scheduleRefreshTick++ }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "刷新排期", tint = textPrimary)
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (isSeriesSubscribed) MaterialTheme.colorScheme.primary
                                else textPrimary.copy(alpha = 0.09f)
                            )
                            .clickable {
                                if (effectiveServerId.isNotBlank()) {
                                    val sub = SubscribedSeries(
                                        serverId = effectiveServerId,
                                        seriesId = item.id,
                                        seriesName = item.name,
                                        posterUrl = item.primaryUrl,
                                        tmdbId = item.providerIds.tmdbId,
                                        year = item.year,
                                        seasonNumber = seasons.getOrNull(selectedSeasonIdx)?.indexNumber
                                    )
                                    val nowSub = CalendarSubscriptionStore.toggle(context, sub)
                                    if (nowSub) {
                                        com.prism.player.core.calendar.SubscriptionNotificationHelper.requestPermissionIfNeeded(context)
                                        com.prism.player.core.calendar.SubscriptionNotificationHelper.ensureChannel(context)
                                    }
                                    Toast.makeText(
                                        context,
                                        if (nowSub) "已订阅《${item.name}》，有新集更新时将在通知栏提醒" else "已取消订阅《${item.name}》",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = if (isSeriesSubscribed) Icons.Rounded.NotificationsActive else Icons.Rounded.Notifications,
                            contentDescription = null,
                            tint = if (isSeriesSubscribed) Color.White else textPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (isSeriesSubscribed) "已订阅" else "订阅追剧",
                            color = if (isSeriesSubscribed) Color.White else textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                sched?.nextEpisode?.let { ne ->
                    val diffDays = runCatching { LocalDate.parse(ne.airDate.take(10)).toEpochDay() - today.toEpochDay() }.getOrNull()
                    val countdown = when {
                        diffDays == null -> ""
                        diffDays == 0L -> " · 今天更新"
                        diffDays > 0L -> " · ${diffDays} 天后"
                        else -> ""
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("下一集更新", color = MaterialTheme.colorScheme.primary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("S${ne.seasonNumber}E${ne.episodeNumber} · ${ne.airDate}$countdown", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }

                if (isScheduleLoading && sched == null) {
                    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    }
                } else {
                    val rows = sched?.episodes.orEmpty()
                    if (rows.isEmpty()) {
                        Text(
                            "暂无可显示的播出日期",
                            color = textSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    } else {
                        val scheduleListState = rememberLazyListState()
                        LaunchedEffect(rows.size, rows.lastOrNull()?.episodeNumber, rows.lastOrNull()?.seasonNumber) {
                            if (rows.isNotEmpty()) {
                                val upcomingIdx = rows.indexOfFirst { it.airDate.length >= 10 && it.airDate.take(10) >= todayIso }
                                val targetIdx = when {
                                    upcomingIdx >= 0 -> (upcomingIdx - 2).coerceAtLeast(0)
                                    else -> {
                                        val lastLib = rows.indexOfLast { it.inLibrary }
                                        ((if (lastLib >= 0) lastLib else rows.lastIndex) - 3).coerceAtLeast(0)
                                    }
                                }
                                scheduleListState.scrollToItem(targetIdx)
                            }
                        }
                        LazyColumn(
                            state = scheduleListState,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 18.dp)
                        ) {
                            itemsIndexed(rows, key = { _, ep -> "${ep.seasonNumber}_${ep.episodeNumber}" }) { _, ep ->
                                val isFuture = ep.airDate.length >= 10 && ep.airDate.take(10) >= todayIso && !ep.inLibrary
                                val statusText = when {
                                    ep.isPlayed -> "已观看"
                                    ep.inLibrary -> "已入库"
                                    isFuture -> "即将更新"
                                    else -> "未入库"
                                }
                                val statusColor = when {
                                    ep.inLibrary && !ep.isPlayed -> MaterialTheme.colorScheme.primary
                                    isFuture -> Color(0xFFF59E0B)
                                    else -> textSecondary
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.85f))
                                        .clickable(enabled = ep.inLibrary && ep.libraryItem != null) {
                                            ep.libraryItem?.let {
                                                showScheduleSheet = false
                                                onPlayItem(it, null)
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        "S${ep.seasonNumber}E${ep.episodeNumber}",
                                        color = textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.width(54.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            ep.name.ifBlank { "第 ${ep.episodeNumber} 集" },
                                            color = textPrimary,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (ep.airDate.isNotBlank()) {
                                            Text(ep.airDate, color = textSecondary, fontSize = 11.sp)
                                        }
                                    }
                                    Text(statusText, color = statusColor, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 艺术图全屏大图预览
    fullscreenArtwork?.let { url ->
        Dialog(
            onDismissRequest = { fullscreenArtwork = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .clickable { fullscreenArtwork = null },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = url,
                    contentDescription = "艺术图大图",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth()
                )
                IconButton(
                    onClick = { fullscreenArtwork = null },
                    modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(16.dp)
                ) {
                    Icon(Icons.Rounded.Close, "关闭", tint = Color.White)
                }
            }
        }
    }
}

@Composable
private fun DetailMenuAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    textPrimary: Color,
    textSecondary: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidMenuRow(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = textPrimary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column {
            Text(title, color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun MinimalRatingsLine(
    item: MediaItem,
    ratings: MultiSourceRatings?,
    settings: PrismSettings,
    textPrimary: Color,
    textSecondary: Color,
    extraRatings: Map<String, Double> = emptyMap(),
    allowMdbFallback: Boolean = true,
    alignStart: Boolean = false,
    onOpenUrl: (String) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val extra by androidx.compose.runtime.produceState<Map<String, Double>>(
        extraRatings, item.id, item.providerIds, settings.mdbListApiKey, extraRatings, allowMdbFallback
    ) {
        if (!allowMdbFallback || extraRatings.isNotEmpty()) {
            value = extraRatings
            return@produceState
        }
        value = emptyMap()
        if (settings.mdbListApiKey.isNotBlank()) {
            kotlinx.coroutines.delay(350)
            value = com.prism.player.core.metadata.MdbRatings.load(context, item, settings.mdbListApiKey)
        }
    }
    data class RatingBadgeEntry(
        val kind: String,
        val scoreText: String,
        val numericValue: Double,
        val url: String? = null
    )
    val entries = buildList<RatingBadgeEntry> {
        fun points(kind: String, value: Double?, url: String? = null) {
            if (value != null && value.isFinite() && value > 0) {
                add(RatingBadgeEntry(kind, String.format(Locale.US, "%.1f", value), value, url))
            }
        }
        fun percent(kind: String, key: String) {
            extra[key]?.let {
                add(RatingBadgeEntry(kind, String.format(Locale.US, "%.0f%%", it), it, null))
            }
        }
        if (settings.showDoubanRating) points("douban", ratings?.doubanScore, ratings?.doubanUrl)
        points("tmdb", ratings?.tmdbScore ?: extra["tmdb"], ratings?.tmdbUrl)
        points("imdb", extra["imdb"] ?: ratings?.imdbScore, ratings?.imdbUrl)
        percent("tomatoes", "tomatoes")
        percent("popcorn", "popcorn")
        percent("trakt", "trakt")
        extra["metacritic"]?.let { add(RatingBadgeEntry("mc", it.toInt().toString(), it, null)) }
        points("letterboxd", extra["letterboxd"])
        if (extra["imdb"] == null && extra["tmdb"] == null && ratings?.tmdbScore == null) {
            points("library", item.rating)
        }
        if ("tomatoes" !in extra) item.criticRating?.takeIf { it in 1..100 }?.let {
            add(RatingBadgeEntry("tomatoes", "$it%", it.toDouble(), null))
        }
    }
    if (entries.isEmpty()) return

    // 始终保持单排居中（绝不折成两排），项数多时自动收紧间距以完整展示
    val dense = entries.size >= 6
    val itemGap = if (dense) 6.dp else 9.dp
    val scoreFont = if (dense) 11.sp else 12.sp
    Box(
        modifier = if (alignStart) Modifier else Modifier.fillMaxWidth(),
        contentAlignment = if (alignStart) Alignment.CenterStart else Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(itemGap, if (alignStart) Alignment.Start else Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            entries.forEach { entry ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.clickable(enabled = entry.url != null) {
                        entry.url?.let(onOpenUrl)
                    }
                ) {
                    Box(
                        modifier = Modifier.height(if (dense) 14.dp else 15.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        RatingBrandIcon(kind = entry.kind, numericValue = entry.numericValue, compact = dense)
                    }
                    Text(
                        text = entry.scoreText,
                        color = textPrimary,
                        fontSize = scoreFont,
                        lineHeight = (scoreFont.value + 1f).sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        style = androidx.compose.ui.text.TextStyle(
                            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                            lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                                alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                                trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.Both
                            ),
                            fontFeatureSettings = "tnum"
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun RatingBrandIcon(kind: String, numericValue: Double, compact: Boolean = false) {
    com.prism.player.ui.components.OriginalRatingBrandIcon(
        kind = kind,
        numericValue = numericValue,
        compact = compact
    )
}

@Composable
private fun SlimSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 22.dp)) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 22.dp)
        )
        Spacer(modifier = Modifier.height(10.dp))
        content()
    }
}

private enum class ResSortMode(val label: String) {
    BITRATE("按码率"),
    SIZE("按体积"),
    SERVER("服务器优先")
}

private fun versionBucketLabel(ver: MediaVersionOption): String = when {
    ver.techSpecs.isIso -> "原盘"
    ver.resolutionRank >= 2160 -> "4K"
    ver.resolutionRank >= 1080 -> "1080P"
    else -> "其他"
}

private fun cleanVersionTitle(raw: String): String {
    var s = raw.trim()
    if (s.isEmpty()) return ""
    // 彻底剥离任何 http/https 网址、域名或磁盘路径残留
    s = s.replace(Regex("https?://\\S+", RegexOption.IGNORE_CASE), "")
    if (s.contains('/') || s.contains('\\')) {
        s = s.substringAfterLast('/').substringAfterLast('\\')
    }
    s = s.substringBefore('?').trim()
    if (Regex("^[a-z0-9.-]+\\.[a-z]{2,}(:\\d+)?$", RegexOption.IGNORE_CASE).matches(s)) return ""
    return s
}

@Composable
private fun SlimEpisodeCard(
    episode: MediaItem,
    fallbackBackdropUrl: String,
    isSelected: Boolean,
    textPrimary: Color,
    textSecondary: Color,
    showSynopsis: Boolean = true,
    onClick: (Rect?) -> Unit
) {
    var cardBounds by remember { mutableStateOf<Rect?>(null) }
    Column(
        modifier = Modifier
            .width(236.dp)
            .fluidGlassPress(pressedScale = 0.975f, squash = 0.025f)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick(cardBounds) }
    ) {
        EpisodeThumbnailBox(
            episode = episode,
            fallbackUrl = fallbackBackdropUrl,
            isSelected = isSelected,
            showDuration = true,
            showPlayIconWhenSelected = true,
            cornerRadiusDp = 16,
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { if (it.isAttached) cardBounds = it.boundsInWindow() }
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = episode.name.ifBlank { "第 ${episode.episodeNumber ?: "-"} 集" },
            color = textPrimary,
            fontSize = 13.5.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (showSynopsis && episode.overview.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = episode.overview,
                color = textSecondary,
                fontSize = 11.5.sp,
                lineHeight = 16.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun formatVersionSizeCompact(v: MediaVersionOption): String? = when {
    v.sizeBytes >= 1073741824L -> String.format(Locale.US, "%.2fGB", v.sizeBytes / 1073741824.0)
    v.sizeBytes >= 1048576L -> String.format(Locale.US, "%.0fMB", v.sizeBytes / 1048576.0)
    v.sizeBytes > 0L -> String.format(Locale.US, "%.0fKB", v.sizeBytes / 1024.0)
    else -> v.techSpecs.fileSizeLabel?.replace(" ", "")
}

private fun formatVersionBitrateCompact(v: MediaVersionOption): String? =
    v.bitrateMbps?.takeIf { it > 0 }?.let { String.format(Locale.US, "%.1fM", it) }

@Composable
private fun VersionTile(
    v: MediaVersionOption,
    best: Boolean,
    selected: Boolean,
    badgePack: com.prism.player.core.metadata.BadgePack,
    stackCount: Int? = null,
    isExpanded: Boolean = false,
    showVersionTitle: Boolean = false,
    modifier: Modifier,
    click: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val color = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val interaction = remember { MutableInteractionSource() }
    val versionTags = remember(v.id, v.techSpecs, v.streamDetails, badgePack) {
        val isCustomIconPack = badgePack.rules.any { it.iconUrl.isNotBlank() }
        buildList {
            (v.techSpecs.resolutionLabel ?: versionBucketLabel(v)).takeIf { it.isNotBlank() }?.let { add(it) }
            if (v.techSpecs.isIso) add("ISO")
            v.techSpecs.hdrLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
            v.techSpecs.bitDepth?.takeIf { it >= 10 }?.let { add("${it}bit") }
            v.techSpecs.videoCodecLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
            v.techSpecs.audioLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
        }.distinct().filter { tag ->
            !isCustomIconPack || BadgePackManager.hasIconRule(badgePack, tag) || tag in setOf("4K", "1080P", "720P", "HDR", "HDR10", "HDR10+", "DV", "SDR", "10bit", "HEVC", "AVC", "AV1", "ISO")
        }.take(5)
    }
    val audioCount = remember(v.id, v.streamDetails) { v.streamDetails.count { it.type.equals("Audio", true) } }
    val subCount = remember(v.id, v.streamDetails) { v.streamDetails.count { it.type.equals("Subtitle", true) } }

    val isDark = LocalIsDarkTheme.current
    val cardScale by animateFloatAsState(
        targetValue = if (selected) 1.015f else 1.0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "versionTileScale"
    )
    val cardBg = when {
        selected -> if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.84f)
        isDark -> Color.White.copy(alpha = 0.06f)
        else -> Color.White.copy(alpha = 0.56f)
    }
    val cardRimBrush = when {
        selected -> Brush.linearGradient(
            if (isDark) listOf(Color.White.copy(alpha = 0.80f), Color.White.copy(alpha = 0.58f))
            else listOf(Color(0xFF1E293B).copy(alpha = 0.56f), Color(0xFF1E293B).copy(alpha = 0.36f))
        )
        isDark -> Brush.linearGradient(listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.08f)))
        else -> Brush.linearGradient(listOf(Color(0xFF1E293B).copy(alpha = 0.10f), Color(0xFF1E293B).copy(alpha = 0.06f)))
    }

    val compactTitle = remember(v.id, showVersionTitle) {
        if (showVersionTitle) {
            com.prism.player.core.player.CalendarScheduleLogic.formatCompactVersionLabel(
                resolution = v.techSpecs.resolutionLabel,
                hdr = v.techSpecs.hdrLabel,
                codec = v.techSpecs.videoCodecLabel,
                fps = v.techSpecs.fpsLabel,
                isIso = v.techSpecs.isIso,
                fallbackName = v.versionName
            )
        } else v.server.displayName
    }
    val cleanedSubName = remember(v.id, showVersionTitle) {
        if (!showVersionTitle) "" else cleanVersionTitle(v.filePath ?: v.versionName)
    }
    val sizeCompact = remember(v.id, v.sizeBytes, v.techSpecs.fileSizeLabel) { formatVersionSizeCompact(v) }
    val rateCompact = remember(v.id, v.bitrateMbps) { formatVersionBitrateCompact(v) }

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .liquidSwellPress(interaction, growth = 3.dp)
            .clip(shape)
            .background(cardBg)
            .border(if (selected) 1.3.dp else 0.65.dp, cardRimBrush, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = click)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // 第 1 行：服务器图标 + 名称 + 中性简洁角标（不再刺眼蓝字/蓝框）
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            PrismServerAvatar(server = v.server, size = 16.dp)
            Text(
                text = compactTitle,
                modifier = Modifier.weight(1f),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            when {
                stackCount != null && stackCount > 1 -> {
                    val pillBg = if (isDark) Color.White.copy(alpha = 0.16f) else Color(0xFF1E293B).copy(alpha = 0.72f)
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(pillBg)
                            .padding(start = 5.5.dp, end = 3.dp, top = 1.dp, bottom = 1.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${stackCount}版",
                            color = Color.White,
                            fontSize = 9.5.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        val stackChevronRot by animateFloatAsState(
                            targetValue = if (isExpanded) 180f else 0f,
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = 440f),
                            label = "versionStackChevron"
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(12.dp).graphicsLayer { rotationZ = stackChevronRot }
                        )
                    }
                }
                best -> {
                    Text(
                        "推荐",
                        Modifier
                            .clip(CircleShape)
                            .background(Color(0xFFFFE3A1))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                        color = Color(0xFF714000),
                        fontSize = 9.5.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                selected -> {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = color.copy(alpha = 0.85f),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
        if (showVersionTitle && cleanedSubName.isNotBlank()) {
            Text(
                text = "${v.server.displayName} · $cleanedSubName",
                color = color.copy(alpha = 0.56f),
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        // 第 2 行：核心技术徽章（紧凑单行）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 18.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (versionTags.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    versionTags.forEach { tag ->
                        PrismSpecBadge(tag = tag, pack = badgePack, compact = true)
                    }
                }
            }
        }
        // 两行数据共用紧凑行高，保留徽章下方与两行之间的留白。
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.5.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, Modifier.size(11.5.dp), tint = color.copy(alpha = .66f))
                    Text(
                        "$audioCount",
                        color = color.copy(alpha = .82f),
                        fontSize = 10.5.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.5.dp)) {
                    Icon(Icons.Rounded.Subtitles, null, Modifier.size(11.5.dp), tint = color.copy(alpha = .66f))
                    Text(
                        "$subCount",
                        color = color.copy(alpha = .82f),
                        fontSize = 10.5.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val hasSize = !sizeCompact.isNullOrBlank()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.5.dp)) {
                    Icon(Icons.Rounded.Storage, null, Modifier.size(11.dp), tint = color.copy(alpha = if (hasSize) .62f else .38f))
                    Text(
                        if (hasSize) sizeCompact else "暂无",
                        color = color.copy(alpha = if (hasSize) .78f else .46f),
                        fontSize = 10.5.sp,
                        lineHeight = 18.sp,
                        maxLines = 1,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
                val hasRate = !rateCompact.isNullOrBlank()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.5.dp)) {
                    Icon(Icons.Rounded.Speed, null, Modifier.size(11.dp), tint = color.copy(alpha = if (hasRate) .62f else .38f))
                    Text(
                        if (hasRate) rateCompact else "暂无",
                        color = color.copy(alpha = if (hasRate) .78f else .46f),
                        fontSize = 10.5.sp,
                        lineHeight = 18.sp,
                        maxLines = 1,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    )
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun VersionPicker(background: com.kyant.backdrop.backdrops.LayerBackdrop, sorted: List<MediaVersionOption>, selected: String?, best: String?,
    filters: MutableMap<String,String>, resetManual: () -> Unit,
    dismiss: () -> Unit, choose: (MediaVersionOption) -> Unit) {
    val labelsByKey = linkedMapOf("画质" to listOf("最高","最低"), "码率" to listOf("最高","最低"),
        "动态范围" to listOf("SDR","HDR","杜比视界"), "帧率" to listOf("高帧率","标准帧率"),
        "服务器" to sorted.map { it.server.id }.distinct())
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = dismiss,
        containerColor = if (LocalIsDarkTheme.current) Color(0xFF141824) else Color(0xFFF6F7FB)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("资源 · ${sorted.size}", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            androidx.compose.material3.TextButton({ filters.clear(); resetManual() }) { Text("重置") }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            labelsByKey.forEach { (key, labels) ->
                var expanded by remember { mutableStateOf(false) }
                fun display(value: String) = if (key == "服务器") sorted.firstOrNull { it.server.id == value }?.server?.displayName ?: "自动" else value
                Box {
                    androidx.compose.material3.TextButton({ expanded = true }) {
                        Text(key + (filters[key]?.let { " · " + display(it) } ?: "") + " ﹀", fontSize = 12.sp)
                    }
                    LiquidGlassAnchoredMenuPopup(expanded, { expanded = false }, backdrop = background, width = 184.dp) {
                        Column(Modifier.heightIn(max = 265.dp).verticalScroll(rememberScrollState())) {
                        (listOf("") + labels).forEach { label ->
                            val pick = {
                                filters.remove(key)
                                if (label.isNotEmpty()) filters[key] = label
                                resetManual()
                                expanded = false
                            }
                            Text((if (label.isEmpty()) "无偏好" else display(label)) + if (filters[key].orEmpty() == label) "  ✓" else "",
                                Modifier.fillMaxWidth().then(if (labels.size < 5) Modifier.liquidMenuRow(pick) else Modifier.clickable(onClick = pick))
                                    .padding(horizontal = 14.dp, vertical = 12.dp), color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp)
                        }
                        }
                    }
                }
            }
        }
        Text("按偏好排序，所有版本均保留", Modifier.padding(horizontal = 18.dp), fontSize = 12.sp)
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 430.dp), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            itemsIndexed(sorted) { _, version ->
                val pickerCtx = LocalContext.current
                val pickerSettings = LocalPosterSettings.current
                val pickerPack = remember(pickerSettings.activeBadgePackId, BadgePackManager.revision.intValue) {
                    BadgePackManager.getPackById(pickerCtx, pickerSettings.activeBadgePackId)
                }
                VersionTile(
                    v = version,
                    best = version.id == best,
                    selected = version.id == selected,
                    badgePack = pickerPack,
                    stackCount = null,
                    showVersionTitle = true,
                    modifier = Modifier.fillMaxWidth()
                ) { choose(version) }
            }
        }
    }
}

private fun rankVersions(
    options: List<MediaVersionOption>,
    prefs: Map<String, String>,
    best: String?,
    originServerId: String,
    originItemId: String
): List<MediaVersionOption> {
    fun rank(v: MediaVersionOption, key: String, choice: String): Double {
        fun number(n: Double?) = when {
            n == null || n <= 0 -> Double.MAX_VALUE
            choice == "最高" -> -n
            else -> n
        }
        return when (key) {
            "画质" -> number(v.resolutionRank.toDouble())
            "码率" -> number(v.bitrateMbps)
            "帧率" -> {
                val fps = Regex("[0-9]+[.]?[0-9]*").find(v.techSpecs.fpsLabel.orEmpty())?.value?.toDoubleOrNull() ?: return 2.0
                if ((fps >= 48) == (choice == "高帧率")) 0.0 else 1.0
            }
            "服务器" -> if (v.server.id == choice) 0.0 else 1.0
            else -> if (choice == when { v.hasDolbyVision -> "杜比视界"; v.hasHdr -> "HDR"; else -> "SDR" }) 0.0 else 1.0
        }
    }
    val keys = listOf("服务器", "动态范围", "帧率", "画质", "码率").filter { it in prefs }
    return options.sortedWith(Comparator { left, right ->
        if (keys.isEmpty()) {
            val srvDiff = (right.server.id == originServerId).compareTo(left.server.id == originServerId)
            if (srvDiff != 0) return@Comparator srvDiff
            val itemDiff = (right.item.id == originItemId).compareTo(left.item.id == originItemId)
            if (itemDiff != 0) return@Comparator itemDiff
            return@Comparator 0
        }
        for (key in keys) {
            val choice = prefs.getValue(key)
            val diff = rank(left, key, choice).compareTo(rank(right, key, choice))
            if (diff != 0) return@Comparator diff
        }
        val bestDiff = (right.id == best).compareTo(left.id == best)
        if (bestDiff != 0) return@Comparator bestDiff
        (right.server.id == originServerId).compareTo(left.server.id == originServerId)
    })
}


@Composable
private fun DetailCoverWaveShimmer(
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "detailCoverWave")
    val wavePhase by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "detailCoverWavePhase"
    )
    val baseColor = if (isDark) Color(0xFF151923) else Color(0xFFE2E8F2)
    val shimmerPeak = if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.62f)
    val shimmerMid = if (isDark) Color(0xFF7DD3FC).copy(alpha = 0.08f) else Color(0xFF93C5FD).copy(alpha = 0.24f)
    Box(
        modifier = modifier
            .background(baseColor)
            .drawWithContent {
                drawContent()
                val w = size.width
                val h = size.height
                val band = maxOf(w, h) * 0.42f
                val cx = w * wavePhase
                val cy = h * (0.28f + 0.36f * wavePhase)
                drawRect(
                    brush = Brush.linearGradient(
                        0.00f to Color.Transparent,
                        0.36f to shimmerMid,
                        0.50f to shimmerPeak,
                        0.64f to shimmerMid,
                        1.00f to Color.Transparent,
                        start = Offset(cx - band, cy - band * 0.65f),
                        end = Offset(cx + band, cy + band * 0.65f)
                    )
                )
            }
    )
}

@Composable
private fun MediaInfoTrackCard(
    icon: ImageVector,
    title: String,
    rows: List<Pair<String, String>>,
    cardBg: Color,
    rimBrush: Brush,
    dividerColor: Color,
    textPrimary: Color,
    textSecondary: Color
) {
    Column(
        modifier = Modifier
            .width(228.dp)
            .height(360.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.65.dp, rimBrush, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textPrimary.copy(alpha = 0.88f),
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = title,
                color = textPrimary,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        HorizontalDivider(color = dividerColor)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            rows.forEach { (k, v) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = k,
                        color = textSecondary,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(end = 10.dp)
                    )
                    Text(
                        text = v,
                        color = textPrimary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.End,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }
            }
        }
    }
}

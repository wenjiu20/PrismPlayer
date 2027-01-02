package com.prism.player.ui.screens

import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.layout.offset
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.runtime.collectAsState
import com.prism.player.core.download.DownloadStatus
import com.prism.player.core.download.PrismDownloadManager
import com.prism.player.core.player.PlaybackDiskCache
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import com.prism.player.ui.components.liquidMenuRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.prism.player.core.settings.TapAction
import com.prism.player.core.settings.HoldAction
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prism.player.BuildConfig
import com.prism.player.core.cache.ImageCacheHelper
import com.prism.player.core.danmaku.DanmakuEngine
import com.prism.player.core.danmaku.DanmakuSource
import com.prism.player.core.metadata.BadgePackManager
import com.prism.player.core.metadata.PrismSpecBadge
import com.prism.player.ui.components.glassSource
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.prism.player.ui.components.LiquidGlassCircleButton
import com.prism.player.ui.components.prismGlassRimBrush
import com.prism.player.ui.theme.AmbientDiffusionBackground
import com.prism.player.ui.theme.AmbientPalette
import kotlinx.coroutines.launch
import com.prism.player.core.player.DolbyOutputPolicy
import com.prism.player.core.player.ExoDvToneMapMode
import com.prism.player.core.player.EngineCapabilities
import com.prism.player.core.player.EngineLogLine
import com.prism.player.core.player.EngineType
import com.prism.player.core.player.HwdecMode
import com.prism.player.core.player.MediaSource
import com.prism.player.core.player.PlaybackRenderConfig
import com.prism.player.core.player.StartupHistory
import com.prism.player.core.player.StartupReportFormatter
import com.prism.player.core.player.ResumeSeekMode
import com.prism.player.core.player.ToneMappingMode
import com.prism.player.core.player.VoPreset
import com.prism.player.core.server.MediaServerConfig
import com.prism.player.core.settings.AssRenderMode
import com.prism.player.core.settings.BadgePackStyle
import com.prism.player.core.settings.DanmakuArea
import com.prism.player.core.settings.EnginePreference
import com.prism.player.core.settings.HeroStyle
import com.prism.player.core.settings.IsoPlayMode
import com.prism.player.core.settings.PlayerOrientation
import com.prism.player.core.settings.PrismSettings
import com.prism.player.core.settings.SkipBehavior
import com.prism.player.core.settings.SourceSelectStrategy
import com.prism.player.ui.components.CapabilityBadge
import com.prism.player.ui.components.GlassChip
import com.prism.player.ui.components.HorizontalPushHost
import com.prism.player.ui.components.LogConsoleCard
import com.prism.player.ui.components.copyLogs
import com.prism.player.ui.components.queryFileName
import com.prism.player.ui.theme.AppThemeMode
import com.prism.player.ui.theme.LocalIsDarkTheme
import com.prism.player.ui.theme.LocalVisualStyle
import com.prism.player.ui.theme.PrismColors
import com.prism.player.ui.theme.VisualStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.prism.player.ui.theme.LocalGlobalAmbientPalette
import com.prism.player.ui.theme.rememberPrismAdaptiveInfo

enum class SettingsCategory(
    val title: String,
    val icon: ImageVector,
    val color: Color,
    val keywords: String
) {
    APPEARANCE("外观与动效", Icons.Rounded.Palette, Color(0xFF8B5CF6), "主题 浅色冰雾 深色沉浸 液态玻璃 弥散 转场 动画 速度 返回 列表 滚动 回弹 拉伸 平板"),
    MEDIA_BADGES("媒体徽章", Icons.Rounded.Style, Color(0xFFA855F7), "徽章 杜比视界 HDR 4K Atmos 远程 JSON GitHub 预览"),
    HOME_LIBRARY("首页与媒体库", Icons.Rounded.Home, Color(0xFF3B82F6), "首页 海报 列数 评分角标 Hero 继续观看 点按 播放 详情 剧集详情 媒体详情 简介 域名 豆瓣 TMDB"),
    PLAYBACK_CONTROLS("播放与手势", Icons.Rounded.PlayCircleOutline, Color(0xFF10B981), "快进 快退 双击 长按 手势 倍速 连播 后台 画中画 方向"),
    PLAYBACK_KERNEL("内核与解码", Icons.Rounded.Settings, Color(0xFF526581), "内核 libmpv ExoPlayer 解码 hwdec DV HDR HDR10 基础层 回退 P7 P8 杜比映射 色调映射 超分 Anime4K 补帧 插帧 降混 立体声 缓冲 定位 跳转 精确 续播 ISO HUD"),
    SUBTITLE_AUDIO("字幕与音轨", Icons.Rounded.Subtitles, Color(0xFF06B6D4), "字幕 音轨 语言 记忆 字号 ASS 字幕渲染方式 Canvas OpenGL ExoPlayer"),
    SKIP_SEGMENTS("片头片尾", Icons.Rounded.SkipNext, Color(0xFFF59E0B), "片头 片尾 跳过 TODB TheIntroDB MediaSegments"),
    DANMAKU("弹幕", Icons.Rounded.ChatBubbleOutline, Color(0xFFEC4899), "弹幕 弹弹play 字号 透明度 速度 区域 滚动 过滤 屏蔽词 弹幕源 API 时间偏移 排版 行数 描边 阴影 彩色 粗体 行间距"),
    AGGREGATION("线路与跨服聚合", Icons.Rounded.Hub, Color(0xFF6366F1), "跨服 聚合 资源版本 选源 策略 分辨率 码率 杜比视界 服务器"),
    CACHE_BACKUP("缓存与备份", Icons.Rounded.Storage, Color(0xFF14B8A6), "缓存 WebP 清理 快照 备份 导入 导出 JSON"),
    DIAGNOSTICS_LAB("诊断与实验室", Icons.Rounded.BugReport, Color(0xFFEF4444), "诊断 日志 直链 STRM ISO 本地 探测报告 实验室"),
    ABOUT("关于棱镜", Icons.Rounded.Info, Color(0xFF3478EF), "关于 更新 版本 升级 国内加速 GitHub 开源 许可")
}

@Composable
fun SettingsScreen(
    onCheckUpdate: (Boolean) -> Unit,
    settings: PrismSettings,
    servers: List<MediaServerConfig>,
    activeEngineType: EngineType,
    renderConfig: PlaybackRenderConfig,
    capabilities: EngineCapabilities,
    logs: List<EngineLogLine>,
    initialCategory: SettingsCategory? = null,
    onConsumeInitialCategory: () -> Unit = {},
    onSubPageChanged: (Boolean) -> Unit = {},
    onUpdateSettings: ((PrismSettings) -> PrismSettings) -> Unit,
    onSelectEngine: (EngineType) -> Unit,
    onSelectEnginePreference: (EnginePreference) -> Unit = { pref ->
        onSelectEngine(if (pref == EnginePreference.MPV) EngineType.MPV else EngineType.MEDIA3)
    },
    onUpdateRenderConfig: (PlaybackRenderConfig) -> Unit,
    onOpenSource: (MediaSource) -> Unit,
    onClearLogs: () -> Unit,
    onClearHomeCache: () -> Unit,
    onExportJson: (Boolean) -> String,
    onImportJson: (String) -> Result<String>,
    onOpenDownloads: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS
    val bg = MaterialTheme.colorScheme.background
    val cardSurface = when {
        isPureGlass && isDark -> Color(0xFF101625).copy(alpha = 0.42f)
        isPureGlass -> Color.White.copy(alpha = 0.44f)
        isDark -> Color(0xFF101625).copy(alpha = 0.56f)
        else -> Color.White.copy(alpha = 0.60f)
    }
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val cardRimBrush = remember(isDark, isPureGlass) {
        prismGlassRimBrush(
            isDark = isDark,
            isPureGlass = isPureGlass,
            topLeftAlpha = if (isDark) 0.24f else 0.26f
        )
    }
    val fieldBorderColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.06f)
    val settingsBgBackdrop = rememberLayerBackdrop()

    val adaptive = rememberPrismAdaptiveInfo()
    var searchQuery by remember { mutableStateOf("") }
    var activeCategory by remember { mutableStateOf<SettingsCategory?>(null) }

    LaunchedEffect(initialCategory) {
        if (initialCategory != null) {
            activeCategory = initialCategory
            onConsumeInitialCategory()
        }
    }
    LaunchedEffect(adaptive.useSplitPane) {
        if (adaptive.useSplitPane && activeCategory == null) {
            activeCategory = SettingsCategory.APPEARANCE
        }
    }

    // 模块五：仅手机单栏模式下二级子页面打开时通知外层隐藏底部主导航栏
    LaunchedEffect(activeCategory != null, adaptive.useSplitPane) {
        onSubPageChanged(!adaptive.useSplitPane && activeCategory != null)
    }
    DisposableEffect(Unit) {
        onDispose { onSubPageChanged(false) }
    }

    val filteredCategories = remember(searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.US)
        if (q.isEmpty()) SettingsCategory.entries
        else SettingsCategory.entries.filter {
            it.title.lowercase(Locale.US).contains(q) || it.keywords.lowercase(Locale.US).contains(q)
        }
    }

    val summaryFor: (SettingsCategory) -> String = { cat ->
        when (cat) {
            SettingsCategory.APPEARANCE -> settings.themeMode.label
            SettingsCategory.MEDIA_BADGES -> if (settings.enableMediaBadges) BadgePackManager.getPackById(context, settings.activeBadgePackId).name else "已关闭"
            SettingsCategory.HOME_LIBRARY -> "二级页 ${settings.posterColumns}列"
            SettingsCategory.PLAYBACK_CONTROLS -> settings.playerOrientation.label
            SettingsCategory.PLAYBACK_KERNEL -> when (settings.enginePreference) {
                EnginePreference.AUTO -> "智能双核"
                EnginePreference.MEDIA3 -> "ExoPlayer"
                EnginePreference.MPV -> "MPV · ${settings.mpvHwdecMode.label.substringBefore("（")}"
            }
            SettingsCategory.SUBTITLE_AUDIO -> "${langLabel(settings.preferredAudioLang)} / ${langLabel(settings.preferredSubLang)}"
            SettingsCategory.SKIP_SEGMENTS -> if (settings.skipSegmentsEnabled) {
                if (settings.skipBehavior == SkipBehavior.AUTO_SKIP) "自动跳过" else "跳过按钮"
            } else "关闭"
            SettingsCategory.DANMAKU -> if (settings.danmakuEnabled) "已开启 (${settings.effectiveDanmakuSources().size}源)" else "关闭"
            SettingsCategory.AGGREGATION -> settings.sourceSelectStrategy.label.replace("优先", "")
            SettingsCategory.CACHE_BACKUP -> "上限 ${settings.imageCacheLimitMb}MB"
            SettingsCategory.DIAGNOSTICS_LAB -> "${logs.size} 条日志"
            SettingsCategory.ABOUT -> "v${BuildConfig.VERSION_NAME}"
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 独立背景采样层（绝不包裹 LazyColumn / 卡片，避免自引用循环）
        Box(modifier = Modifier.fillMaxSize().glassSource(settingsBgBackdrop)) {
            Box(Modifier.fillMaxSize().background(if (isDark) Color(0xFF111216) else Color(0xFFF3F4F8)))
        }
        val groups = listOf(
            "个性化" to filteredCategories.filter { it in listOf(SettingsCategory.APPEARANCE, SettingsCategory.MEDIA_BADGES, SettingsCategory.HOME_LIBRARY) },
            "播放与观影" to filteredCategories.filter { it in listOf(SettingsCategory.PLAYBACK_CONTROLS, SettingsCategory.SUBTITLE_AUDIO, SettingsCategory.SKIP_SEGMENTS, SettingsCategory.DANMAKU) },
            "资源与存储" to filteredCategories.filter { it in listOf(SettingsCategory.AGGREGATION, SettingsCategory.CACHE_BACKUP) },
            "高级" to filteredCategories.filter { it in listOf(SettingsCategory.PLAYBACK_KERNEL, SettingsCategory.DIAGNOSTICS_LAB, SettingsCategory.ABOUT) }
        ).filter { it.second.isNotEmpty() }

        val directoryList: @Composable (Modifier, Boolean) -> Unit = { listMod, highlightSelected ->
            LazyColumn(
                modifier = listMod.statusBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (highlightSelected) 28.dp else 112.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Column {
                        Text("设置", color = textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    }
                }

                item {
                    if (highlightSelected) {
                        Row(
                            modifier = Modifier
                                .widthIn(max = 240.dp)
                                .fillMaxWidth()
                                .height(40.dp)
                                .clip(CircleShape)
                                .background(cardSurface)
                                .border(0.8.dp, fieldBorderColor, CircleShape)
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Search, null, tint = textSecondary, modifier = Modifier.size(18.dp))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        "搜索设置项…",
                                        fontSize = 12.5.sp,
                                        color = textSecondary.copy(alpha = 0.7f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                androidx.compose.foundation.text.BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = androidx.compose.ui.text.TextStyle(color = textPrimary, fontSize = 13.sp),
                                    cursorBrush = androidx.compose.ui.graphics.SolidColor(textPrimary),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "清除",
                                    tint = textSecondary,
                                    modifier = Modifier.size(16.dp).clickable { searchQuery = "" }
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("搜索设置项（例如：弹幕、解码、缓存）", fontSize = 13.sp, color = textSecondary.copy(alpha = 0.7f)) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = textSecondary, modifier = Modifier.size(21.dp)) },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(Icons.Rounded.Close, null, tint = textSecondary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            shape = CircleShape,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = textPrimary.copy(alpha = 0.35f),
                                unfocusedBorderColor = fieldBorderColor,
                                focusedContainerColor = cardSurface,
                                unfocusedContainerColor = cardSurface
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                groups.forEach { (groupTitle, groupItems) ->
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = groupTitle,
                                color = textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(start = 6.dp, top = 2.dp)
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(cardSurface)
                                    .border(0.55.dp, cardRimBrush, RoundedCornerShape(20.dp))
                            ) {
                                groupItems.forEachIndexed { idx, cat ->
                                    val isSelectedSplit = highlightSelected && (activeCategory ?: SettingsCategory.APPEARANCE) == cat
                                    val rowInner: @Composable () -> Unit = {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(CircleShape)
                                                    .background(cat.color),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(cat.icon, null, tint = Color.White, modifier = Modifier.size(19.dp))
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = cat.title,
                                                color = textPrimary,
                                                fontSize = 15.sp,
                                                fontWeight = if (isSelectedSplit) FontWeight.SemiBold else FontWeight.Medium,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (!highlightSelected) {
                                                Text(
                                                    text = summaryFor(cat),
                                                    color = textSecondary,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.padding(end = 4.dp)
                                                )
                                                Icon(
                                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                    contentDescription = null,
                                                    tint = textSecondary.copy(alpha = 0.65f),
                                                    modifier = Modifier.size(21.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (isSelectedSplit) {
                                        com.prism.player.ui.components.LiquidGlassCapsuleButton(
                                            onClick = { activeCategory = cat },
                                            backdrop = settingsBgBackdrop,
                                            shape = RoundedCornerShape(16.dp),
                                            tintColor = if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.72f),
                                            blurRadius = 10.dp,
                                            refractionHeight = 6.dp,
                                            refractionAmount = 10.dp,
                                            borderWidth = 0.dp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                                .border(
                                                    width = 1.dp,
                                                    color = if (isDark) Color.White.copy(alpha = 0.24f) else Color(0xFF9CA3AF).copy(alpha = 0.55f),
                                                    shape = RoundedCornerShape(16.dp)
                                                )
                                        ) {
                                            rowInner()
                                        }
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                                .clip(RoundedCornerShape(16.dp))
                                                .clickable { activeCategory = cat }
                                        ) {
                                            rowInner()
                                        }
                                    }
                                    if (idx < groupItems.lastIndex) {
                                        HorizontalDivider(
                                            color = dividerColor,
                                            modifier = Modifier.padding(start = 60.dp, end = 14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (filteredCategories.isEmpty()) {
                    item {
                        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                            Text("未找到匹配的设置项", color = textSecondary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }

        if (adaptive.useSplitPane) {
            // 平板宽屏双栏设置：左侧切分类，右侧直接修改（完全复用现有设置项）
            val currentSplitCategory = activeCategory ?: SettingsCategory.APPEARANCE
            Row(modifier = Modifier.fillMaxSize()) {
                val directoryWidth = (adaptive.screenWidthDp * 0.32f).dp.coerceIn(252.dp, 360.dp)
                directoryList(Modifier.width(directoryWidth).fillMaxSize(), true)
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxSize()
                        .background(dividerColor)
                )
                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    SettingsSubPage(
                        category = currentSplitCategory,
                        onCheckUpdate = onCheckUpdate,
                        settings = settings,
                        servers = servers,
                        activeEngineType = activeEngineType,
                        renderConfig = renderConfig,
                        capabilities = capabilities,
                        logs = logs,
                        onBack = {},
                        showBackButton = false,
                        onUpdateSettings = onUpdateSettings,
                        onSelectEngine = onSelectEngine,
                        onSelectEnginePreference = onSelectEnginePreference,
                        onUpdateRenderConfig = onUpdateRenderConfig,
                        onOpenSource = onOpenSource,
                        onClearLogs = onClearLogs,
                        onClearHomeCache = onClearHomeCache,
                        onExportJson = onExportJson,
                        onImportJson = onImportJson,
                        onOpenDownloads = onOpenDownloads,
                        context = context
                    )
                }
            }
        } else {
            // 手机单栏模式：保持原有一级目录 + 右进左出二级页体验
            val directory = remember { com.prism.player.ui.components.PushParent() }
            Box(Modifier.fillMaxSize().then(directory.modifier)) {
                directoryList(Modifier.fillMaxSize(), false)
            }
            HorizontalPushHost(
                parent = directory,
                visible = activeCategory != null,
                durationMs = settings.transitionDurationMs,
                onDismissFinished = { activeCategory = null }
            ) { requestClose ->
                activeCategory?.let { cat ->
                    SettingsSubPage(
                        category = cat,
                        onCheckUpdate = onCheckUpdate,
                        settings = settings,
                        servers = servers,
                        activeEngineType = activeEngineType,
                        renderConfig = renderConfig,
                        capabilities = capabilities,
                        logs = logs,
                        onBack = requestClose,
                        showBackButton = true,
                        onUpdateSettings = onUpdateSettings,
                        onSelectEngine = onSelectEngine,
                        onSelectEnginePreference = onSelectEnginePreference,
                        onUpdateRenderConfig = onUpdateRenderConfig,
                        onOpenSource = onOpenSource,
                        onClearLogs = onClearLogs,
                        onClearHomeCache = onClearHomeCache,
                        onExportJson = onExportJson,
                        onImportJson = onImportJson,
                        onOpenDownloads = onOpenDownloads,
                        context = context
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsSubPage(
    onCheckUpdate: (Boolean) -> Unit,
    category: SettingsCategory,
    settings: PrismSettings,
    servers: List<MediaServerConfig>,
    activeEngineType: EngineType,
    renderConfig: PlaybackRenderConfig,
    capabilities: EngineCapabilities,
    logs: List<EngineLogLine>,
    onBack: () -> Unit,
    showBackButton: Boolean = true,
    onUpdateSettings: ((PrismSettings) -> PrismSettings) -> Unit,
    onSelectEngine: (EngineType) -> Unit,
    onSelectEnginePreference: (EnginePreference) -> Unit = { pref ->
        onSelectEngine(if (pref == EnginePreference.MPV) EngineType.MPV else EngineType.MEDIA3)
    },
    onUpdateRenderConfig: (PlaybackRenderConfig) -> Unit,
    onOpenSource: (MediaSource) -> Unit,
    onClearLogs: () -> Unit,
    onClearHomeCache: () -> Unit,
    onExportJson: (Boolean) -> String,
    onImportJson: (String) -> Result<String>,
    onOpenDownloads: () -> Unit = {},
    context: Context
) {
    val bg = MaterialTheme.colorScheme.background
    val isDark = LocalIsDarkTheme.current
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    var showAddBadgeDialog by remember { mutableStateOf(false) }
    var badgePackVersion by remember { mutableStateOf(0) }
    var sourcesOpen by androidx.compose.runtime.saveable.rememberSaveable(category) { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = sourcesOpen) { sourcesOpen = false }

    val subBgBackdrop = rememberLayerBackdrop()
    val subAmbientPalette = com.prism.player.ui.theme.LocalGlobalAmbientPalette.current
        ?: if (isDark) com.prism.player.ui.theme.AmbientPalette.DefaultDark else com.prism.player.ui.theme.AmbientPalette.DefaultLight

    Box(modifier = Modifier.fillMaxSize()) {
        // 独立动态氛围背景采样层（供全页玻璃按钮、下拉菜单实时折射，绝不包裹 LazyColumn）
        Box(modifier = Modifier.fillMaxSize().glassSource(subBgBackdrop)) {
            AmbientDiffusionBackground(palette = subAmbientPalette, isDark = isDark)
        }
        androidx.compose.runtime.CompositionLocalProvider(com.prism.player.ui.components.LocalChipBackground provides subBgBackdrop) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (showBackButton || sourcesOpen) {
                    LiquidGlassCircleButton(
                        onClick = { if (sourcesOpen) sourcesOpen = false else onBack() },
                        backdrop = subBgBackdrop,
                        size = 44.dp
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = textPrimary, modifier = Modifier.size(21.dp))
                    }
                }
                Text(if (sourcesOpen) "弹幕源与 API" else category.title, color = textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            if (category == SettingsCategory.MEDIA_BADGES) {
                LiquidGlassCircleButton(
                    onClick = { showAddBadgeDialog = true },
                    backdrop = subBgBackdrop,
                    size = 44.dp
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "添加远程徽章包", tint = textPrimary, modifier = Modifier.size(21.dp))
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (category) {
                SettingsCategory.APPEARANCE -> {
                    item {
                        SettingsCard("主题与视觉") {
                            SettingDropdownRow("主题模式", "", settings.themeMode.label, AppThemeMode.entries.map { Triple(it,it.label,"") }) { mode ->
                                onUpdateSettings { it.copy(themeMode = mode) }
                            }
                            SettingDropdownRow(
                                "平板模式", "自动识别大屏，支持横竖屏切换、分栏和多列网格",
                                settings.tabletMode.label,
                                com.prism.player.core.settings.TabletMode.entries.map { Triple(it, it.label, "") }
                            ) { mode ->
                                onUpdateSettings { it.copy(tabletMode = mode) }
                            }
                            SettingSwitchRow("列表边缘回弹", "开启后，列表滑到顶部或底部边缘时会产生拉伸与回弹效果", settings.enableListOverscroll) { v ->
                                onUpdateSettings { it.copy(enableListOverscroll = v) }
                            }
                            SettingSwitchRow("动态取色背景", "根据当前海报主色调渲染柔和的动态背景氛围", settings.enablePosterDiffusion) { v ->
                                onUpdateSettings { it.copy(enablePosterDiffusion = v) }
                            }
                            if (settings.enablePosterDiffusion) PreferenceGroup("动态取色强度与细节") {
                                val modes = listOf("轻度", "中度", "重度")
                                val previewSample = remember(isDark) {
                                    com.prism.player.ui.theme.AmbientPalette(
                                        primaryGlow = Color(0xFF3B82F6),
                                        secondaryGlow = Color(0xFFEC4899),
                                        baseTint = if (isDark) Color(0xFF1E293B) else Color(0xFFDCEAFE),
                                        heroDeepBase = Color(0xFF1E3A8A),
                                        ambientCanvas = if (isDark) Color(0xFF131B2E) else Color(0xFFE7EEFA)
                                    )
                                }
                                val previewOpts = com.prism.player.ui.theme.AmbientOptions(
                                    mode = settings.ambientMode,
                                    fade = settings.ambientFade / 100f,
                                    blur = settings.ambientBlur
                                )
                                val previewPalette = com.prism.player.ui.theme.tuneAmbientPalette(
                                    raw = previewSample,
                                    options = previewOpts,
                                    isDark = isDark
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 10.dp)
                                        .height(82.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(
                                            0.6.dp,
                                            if (isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f),
                                            RoundedCornerShape(14.dp)
                                        )
                                ) {
                                    androidx.compose.runtime.CompositionLocalProvider(
                                        com.prism.player.ui.theme.LocalAmbientOptions provides previewOpts
                                    ) {
                                        AmbientDiffusionBackground(palette = previewPalette, isDark = isDark)
                                    }
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(width = 32.dp, height = 46.dp)
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(previewPalette.primaryGlow, previewPalette.secondaryGlow)
                                                    )
                                                )
                                                .border(0.6.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(7.dp))
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                "实时预览 · ${modes[settings.ambientMode.coerceIn(0, 2)]}",
                                                color = if (isDark) Color.White else Color(0xFF0F172A),
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                "模糊 ${settings.ambientBlur}dp · 淡化 ${settings.ambientFade}%",
                                                color = if (isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF334155),
                                                fontSize = 11.5.sp
                                            )
                                        }
                                    }
                                }
                                SettingDropdownRow("取色浓度", "控制动态取色的色彩深浅与饱和度", modes[settings.ambientMode.coerceIn(0, 2)],
                                    modes.mapIndexed { i, label -> Triple(i, label, "") }) { mode -> onUpdateSettings { it.copy(ambientMode = mode) } }
                                SettingSliderRow("背景模糊", "${settings.ambientBlur} dp", settings.ambientBlur.toFloat(), 0f..32f) { v -> onUpdateSettings { it.copy(ambientBlur = v.toInt()) } }
                                SettingSliderRow("颜色淡化", "${settings.ambientFade}%", settings.ambientFade.toFloat(), 0f..100f) { v -> onUpdateSettings { it.copy(ambientFade = v.toInt()) } }
                            }
                            SettingSwitchRow("液态玻璃", "控制共用玻璃按钮、菜单和底栏的背景采样", settings.enableLiquidGlass) { v ->
                                onUpdateSettings { it.copy(enableLiquidGlass = v) }
                            }
                            if (settings.enableLiquidGlass) PreferenceGroup("玻璃预设与细节") {
                                val presets = listOf(
                                    Triple(Triple(26, 0, 100), "通透", ""),
                                    Triple(Triple(38, 18, 100), "标准", ""),
                                    Triple(Triple(22, 32, 45), "柔雾", "")
                                )
                                val current = Triple(settings.glassLight, settings.glassBlur, settings.glassLens)
                                val selected = presets.firstOrNull { it.first == current && settings.controlBlur == current.second / 2 }
                                SettingDropdownRow("玻璃预设", "", selected?.second ?: "自定义", presets) { preset ->
                                    onUpdateSettings {
                                        it.copy(
                                            glassLight = preset.first, glassBlur = preset.second,
                                            glassLens = preset.third, controlBlur = preset.second / 2
                                        )
                                    }
                                }
                                SettingSliderRow("高光强度", "${settings.glassLight}%", settings.glassLight.toFloat(), 0f..100f) { v -> onUpdateSettings { it.copy(glassLight = v.toInt()) } }
                                SettingSliderRow("底栏与按钮模糊", "${settings.controlBlur} dp", settings.controlBlur.toFloat(), 0f..40f) { v -> onUpdateSettings { it.copy(controlBlur = v.toInt()) } }
                                SettingSliderRow("菜单模糊", "${settings.glassBlur} dp", settings.glassBlur.toFloat(), 0f..40f) { v -> onUpdateSettings { it.copy(glassBlur = v.toInt()) } }
                                SettingSliderRow("折射强度", "${settings.glassLens}%", settings.glassLens.toFloat(), 0f..150f) { v -> onUpdateSettings { it.copy(glassLens = v.toInt()) } }
                            }
                            SettingSwitchRow("滚动时自动收起底栏", "下滑页面将底栏蜷缩为左下角液态玻璃圆球，点击或上滑展开", settings.autoCollapseDockOnScroll) { v ->
                                onUpdateSettings { it.copy(autoCollapseDockOnScroll = v) }
                            }
                            SettingSwitchRow("底栏右侧独立搜索浮球", "液态玻璃 4+1 胶囊结构开关", settings.showSearchOrb) { v ->
                                onUpdateSettings { it.copy(showSearchOrb = v) }
                            }
                        }
                    }
                    item {
                        SettingsCard("页面转场") {
                            val presets = listOf(240 to "快", 380 to "标准", 520 to "舒缓")
                            var custom by androidx.compose.runtime.saveable.rememberSaveable {
                                mutableStateOf(presets.none { it.first == settings.transitionDurationMs })
                            }
                            val selected = presets.firstOrNull { it.first == settings.transitionDurationMs }
                            SettingDropdownRow(
                                "转场速度", "", if (custom) "自定义" else selected?.second ?: "自定义",
                                presets.map { (ms, label) -> Triple(ms, label, "$ms ms") } + Triple(0, "自定义", "")
                            ) { ms ->
                                custom = ms == 0
                                if (!custom) onUpdateSettings { it.copy(transitionDurationMs = ms) }
                            }
                            AnimatedVisibility(visible = custom) {
                                SettingSliderRow("展开时长", "${settings.transitionDurationMs} ms", settings.transitionDurationMs.toFloat(), 240f..650f, initiallyExpanded = true) { v ->
                                    onUpdateSettings { it.copy(transitionDurationMs = (v.toInt() / 10) * 10) }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.MEDIA_BADGES -> {
                    item {
                        val allPacks = remember(badgePackVersion) { BadgePackManager.loadAllPacks(context) }
                        val currentPack = remember(allPacks, settings.activeBadgePackId) {
                            allPacks.firstOrNull { it.id == settings.activeBadgePackId } ?: BadgePackManager.defaultPack
                        }
                        val importBadgeLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.OpenDocument()
                        ) { uri: Uri? ->
                            if (uri != null) {
                                runCatching {
                                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                                        ?: error("无法读取文件")
                                    BadgePackManager.importJsonPack(context, raw).getOrThrow()
                                }.onSuccess { imported ->
                                    badgePackVersion++
                                    onUpdateSettings { it.copy(activeBadgePackId = imported.id) }
                                    Toast.makeText(context, "已导入并启用「${imported.name}」", Toast.LENGTH_SHORT).show()
                                }.onFailure {
                                    Toast.makeText(context, "导入失败: ${it.message}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SettingsCard("显示开关") {
                                SettingSwitchRow("启用媒体徽章", "在影片详情页顶部展示规格标签", settings.enableMediaBadges) { v ->
                                    onUpdateSettings { it.copy(enableMediaBadges = v) }
                                }
                                SettingSwitchRow("在播放器中显示", "播放页左上角片名下方展示最多 4 个核心规格徽章", settings.showBadgesInPlayer) { v ->
                                    onUpdateSettings { it.copy(showBadgesInPlayer = v) }
                                }
                                SettingSwitchRow("在资源卡片中显示", "详情页横向播放资源卡内显示编码/分辨率徽章", settings.showBadgesInResourceCards) { v ->
                                    onUpdateSettings { it.copy(showBadgesInResourceCards = v) }
                                }
                            }

                            SettingsCard("徽章包列表（点击右上角 + 添加远程链接）") {
                                allPacks.forEachIndexed { idx, pack ->
                                    val selected = pack.id == currentPack.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) (if (isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.72f)) else Color.Transparent)
                                            .clickable { onUpdateSettings { it.copy(activeBadgePackId = pack.id) } }
                                            .padding(horizontal = 10.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = pack.name + if (pack.isBuiltIn) "（内置）" else "（${pack.rules.size}条规则）",
                                                color = textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                            )
                                            val sub = pack.sourceUrl.takeIf { it.isNotBlank() } ?: pack.description
                                            if (sub.isNotBlank()) {
                                                Text(sub, color = textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                        if (selected) {
                                            Icon(Icons.Rounded.Check, "当前使用", tint = textPrimary, modifier = Modifier.size(18.dp))
                                        }
                                        if (!pack.isBuiltIn) {
                                            IconButton(
                                                onClick = {
                                                    BadgePackManager.deleteCustomPack(context, pack.id)
                                                    badgePackVersion++
                                                    if (selected) {
                                                        onUpdateSettings { it.copy(activeBadgePackId = BadgePackManager.DEFAULT_PACK_ID) }
                                                    }
                                                    Toast.makeText(context, "已删除「${pack.name}」", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Rounded.DeleteOutline, "删除", tint = PrismColors.Danger.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                    if (idx < allPacks.lastIndex) {
                                        HorizontalDivider(color = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f))
                                    }
                                }
                            }

                            SettingsCard("效果预览") {
                                Text("WEB-DL · 28 GB · 25 Mbps", color = textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("4K", "HDR10+", "Atmos", "WEB-DL", "HEVC", "TrueHD").forEach { tag ->
                                        androidx.compose.runtime.key(currentPack.id, tag) { PrismSpecBadge(tag = tag, pack = currentPack) }
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                Text("WEB-DL · 1 GB · 8 Mbps", color = textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("720P", "SDR", "WEB-DL", "AVC", "Dolby Digital+").forEach { tag ->
                                        androidx.compose.runtime.key(currentPack.id, tag) { PrismSpecBadge(tag = tag, pack = currentPack) }
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                Text("Blu-ray · 11 GB · 18 Mbps", color = textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(6.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("1080P", "HDR10", "Blu-ray", "AVC", "DTS").forEach { tag ->
                                        androidx.compose.runtime.key(currentPack.id, tag) { PrismSpecBadge(tag = tag, pack = currentPack) }
                                    }
                                }
                                Spacer(Modifier.height(12.dp))
                                val matchedSlots = remember(currentPack) {
                                    if (BadgePackManager.isBuiltInFullSpecPack(currentPack.id)) {
                                        val allKeys = com.prism.player.core.metadata.MonoSpecs.marks.keys.toList()
                                        if (currentPack.id == BadgePackManager.MONO_VECTOR_PACK_ID) allKeys
                                        else allKeys.filterNot { it in setOf("MKV", "MP4", "M2TS") }
                                    }
                                    else if (currentPack.isBuiltIn) BadgePackManager.STANDARD_SPEC_SLOTS
                                    else BadgePackManager.STANDARD_SPEC_SLOTS.filter { BadgePackManager.hasIconRule(currentPack, it) }
                                }
                                Text("已匹配标准图标 · ${matchedSlots.size}", color = textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                Spacer(Modifier.height(8.dp))
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    matchedSlots.forEach { tag ->
                                        androidx.compose.runtime.key(currentPack.id, tag) { PrismSpecBadge(tag = tag, pack = currentPack) }
                                    }
                                }
                            }
                        }

                        if (showAddBadgeDialog) {
                            var remoteUrl by remember { mutableStateOf("") }
                            var importing by remember { mutableStateOf(false) }
                            val dlgScope = rememberCoroutineScope()
                            AlertDialog(
                                onDismissRequest = { if (!importing) showAddBadgeDialog = false },
                                containerColor = MaterialTheme.colorScheme.surface,
                                title = { Text("添加媒体徽章包", color = textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                                text = {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            "支持直接粘贴远程 JSON 链接（GitHub raw / Pastebin 等），自动兼容数组 [...] 与对象 {...} 两种格式。",
                                            color = textSecondary,
                                            fontSize = 11.5.sp,
                                            lineHeight = 16.sp
                                        )
                                        OutlinedTextField(
                                            value = remoteUrl,
                                            onValueChange = { remoteUrl = it },
                                            label = { Text("远程徽章包 JSON URL", fontSize = 11.sp) },
                                            placeholder = { Text("https://raw.githubusercontent.com/...", fontSize = 11.sp) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = prismOutlinedFieldColors(isDark),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            GlassChip("从剪贴板 JSON 导入", false, {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                val clip = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                                                if (clip.isBlank()) Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                                                else BadgePackManager.importJsonPack(context, clip).onSuccess { p ->
                                                    badgePackVersion++
                                                    onUpdateSettings { it.copy(activeBadgePackId = p.id) }
                                                    showAddBadgeDialog = false
                                                    Toast.makeText(context, "已导入「${p.name}」", Toast.LENGTH_SHORT).show()
                                                }.onFailure { Toast.makeText(context, "导入失败: ${it.message}", Toast.LENGTH_LONG).show() }
                                            })
                                            GlassChip("本地 JSON 文件", false, {
                                                importBadgeLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                                                showAddBadgeDialog = false
                                            })
                                            GlassChip("复制模板", false, {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                cm.setPrimaryClip(ClipData.newPlainText("prism_badge_pack", BadgePackManager.sampleJsonTemplate()))
                                                Toast.makeText(context, "已复制 JSON 模板", Toast.LENGTH_SHORT).show()
                                            })
                                        }
                                        if (importing) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                                                Text("正在拉取并解析...", color = textSecondary, fontSize = 11.5.sp)
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    GlassChip(
                                        text = if (importing) "拉取中…" else "拉取并导入",
                                        selected = !importing && remoteUrl.isNotBlank(),
                                        onClick = {
                                            if (!importing && remoteUrl.isNotBlank()) {
                                                importing = true
                                                dlgScope.launch {
                                                    val res = BadgePackManager.importFromUrl(context, remoteUrl)
                                                    importing = false
                                                    res.onSuccess { p ->
                                                        badgePackVersion++
                                                        onUpdateSettings { it.copy(activeBadgePackId = p.id) }
                                                        showAddBadgeDialog = false
                                                        Toast.makeText(context, "已拉取并启用「${p.name}」（${p.rules.size}条规则）", Toast.LENGTH_SHORT).show()
                                                    }.onFailure { err ->
                                                        Toast.makeText(context, "导入失败: ${err.message}（详情见 PrismHUD 日志）", Toast.LENGTH_LONG).show()
                                                    }
                                                }
                                            }
                                        }
                                    )
                                },
                                dismissButton = {
                                    GlassChip(
                                        text = "取消",
                                        selected = false,
                                        onClick = { if (!importing) showAddBadgeDialog = false }
                                    )
                                }
                            )
                        }
                    }
                }

                SettingsCategory.HOME_LIBRARY -> {
                    item {
                        SettingsCard("海报墙与模块显隐") {
                            SettingDropdownRow("二级页面海报列数", "控制媒体库分类网格页每行展示的海报列数", "${settings.posterColumns} 列", listOf(2,3,4).map { Triple(it,"$it 列","") }) { cols ->
                                onUpdateSettings { it.copy(posterColumns = cols) }
                            }
                            SettingDropdownRow("主视觉样式", "切换首页顶部轮播使用竖屏海报或宽屏剧照", settings.heroStyle.label, HeroStyle.entries.map { Triple(it,it.label,"") }) { style ->
                                onUpdateSettings { it.copy(heroStyle = style) }
                            }
                            SettingSwitchRow("显示顶部沉浸 Hero", "首页图文分离全出血轮播", settings.showHomeHero) { v ->
                                onUpdateSettings { it.copy(showHomeHero = v) }
                            }
                            SettingSwitchRow("继续观看点按播放", "首页的服务器影片点按后直接续播，关闭后进入详情页", settings.playHomeContinueOnTap) { enabled ->
                                onUpdateSettings { it.copy(playHomeContinueOnTap = enabled) }
                            }
                            SettingDropdownRow(
                                title = "剧集简介",
                                subtitle = "详情页的剧名保持不变，可选择显示整部剧或当前集的简介",
                                selectedLabel = if (settings.showEpisodeSynopsis) "媒体详情" else "剧集详情",
                                options = listOf(
                                    Triple(false, "剧集详情", "显示整部剧的简介"),
                                    Triple(true, "媒体详情", "显示当前集的简介，选集卡片不重复显示")
                                )
                            ) { showEpisode ->
                                onUpdateSettings { it.copy(showEpisodeSynopsis = showEpisode) }
                            }
                            SettingSwitchRow("显示分类海报架", "电影 / 剧集 / 动漫横滑架", settings.showHomeCategoryShelves) { v ->
                                onUpdateSettings { it.copy(showHomeCategoryShelves = v) }
                            }
                            SettingSwitchRow("海报评分角标", "在 2:3 海报左上角展示评分", settings.showRatingBadge) { v ->
                                onUpdateSettings { it.copy(showRatingBadge = v) }
                            }
                            SettingSwitchRow("隐藏顶部完整服务器域名", "仅显示简短服务器名 + 在线状态点", settings.hideFullServerDomain) { v ->
                                onUpdateSettings { it.copy(hideFullServerDomain = v) }
                            }
                        }
                    }
                    item {
                        SettingsCard("评分与详情页模块") {
                            SettingSwitchRow("多源评分栏", "首页与详情 · 豆瓣、TMDB、IMDb、烂番茄、Trakt 等", settings.showRatingsBar) { v ->
                                onUpdateSettings { it.copy(showRatingsBar = v) }
                            }
                            SettingSwitchRow("自动拉取豆瓣评分", "通过豆瓣公开接口查询中文评分", settings.showDoubanRating) { v ->
                                onUpdateSettings { it.copy(showDoubanRating = v) }
                            }
                            SettingSwitchRow("演职人员", "演职人员头像横滑行", settings.showDetailCast) { v ->
                                onUpdateSettings { it.copy(showDetailCast = v) }
                            }
                            SettingSwitchRow("类似作品", "推荐相关影片", settings.showDetailSimilar) { v ->
                                onUpdateSettings { it.copy(showDetailSimilar = v) }
                            }
                            SettingDropdownRow("徽章包风格", "", settings.badgePackStyle.label, BadgePackStyle.entries.map { Triple(it,it.label,"") }) { style ->
                                onUpdateSettings { it.copy(badgePackStyle = style) }
                            }
                        }
                    }
                    item {
                        SettingsCard("评分服务与密钥") {
                            val ratingLinks = androidx.compose.ui.platform.LocalUriHandler.current
                            val ratings = com.prism.player.core.metadata.RatingProvider
                            val doubanScope = rememberCoroutineScope()
                            val cookieVer by ratings.cookieVersion.collectAsState()
                            val cookieSaved = remember(cookieVer) { ratings.hasCookie(context) }
                            val cookieLen = remember(cookieVer) { ratings.cookieCharCount(context) }
                            var cookieOpen by remember { mutableStateOf(false) }
                            var cookieDraft by remember { mutableStateOf("") }
                            var doubanTestMsg by remember { mutableStateOf("") }
                            var doubanTesting by remember { mutableStateOf(false) }

                            val statusOkColor = if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
                            // 1. 豆瓣评分
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SettingSectionLabel("豆瓣评分 · 国内直连")
                                    Text(
                                        text = if (cookieSaved) "Cookie 已保存" else "免 Cookie 直连",
                                        color = if (cookieSaved) statusOkColor else textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Text(
                                    text = if (cookieSaved) "已持久化保存 Cookie（${cookieLen} 字符），重启自动生效，会随完整备份明文导出。"
                                    else "默认走豆瓣移动端公开接口；若遇限流或无分，可粘贴浏览器 Cookie。",
                                    color = textSecondary,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    GlassChip(
                                        text = if (cookieOpen) "收起 Cookie" else if (cookieSaved) "更新 Cookie" else "填写 Cookie",
                                        selected = cookieSaved,
                                        onClick = { cookieOpen = !cookieOpen }
                                    )
                                    GlassChip(
                                        text = if (doubanTesting) "测试中…" else "测试连通",
                                        selected = false,
                                        onClick = {
                                            if (!doubanTesting) {
                                                doubanTesting = true
                                                doubanTestMsg = ""
                                                doubanScope.launch {
                                                    doubanTestMsg = ratings.testDoubanConnection(context)
                                                    doubanTesting = false
                                                }
                                            }
                                        }
                                    )
                                    if (cookieSaved) {
                                        GlassChip("清除 Cookie", false, {
                                            ratings.setDoubanCookie("", context)
                                            cookieDraft = ""
                                            doubanTestMsg = "已清除豆瓣 Cookie"
                                        })
                                    }
                                }
                                if (doubanTestMsg.isNotBlank()) {
                                    Text(doubanTestMsg, color = textSecondary, fontSize = 11.sp)
                                }
                                AnimatedVisibility(
                                    visible = cookieOpen,
                                    enter = expandVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) + fadeIn(tween(180)),
                                    exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = cookieDraft,
                                            onValueChange = { cookieDraft = it },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                            visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                            label = { Text("粘贴浏览器豆瓣 Cookie", fontSize = 11.sp) },
                                            colors = prismOutlinedFieldColors(isDark),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            GlassChip("保存 Cookie", cookieDraft.isNotBlank(), {
                                                if (cookieDraft.isNotBlank()) {
                                                    ratings.setDoubanCookie(cookieDraft, context)
                                                    val ok = ratings.hasCookie(context)
                                                    cookieDraft = ""
                                                    cookieOpen = false
                                                    doubanTestMsg = if (ok) "Cookie 已保存并清空旧缓存" else "格式无效，请检查 Cookie 内容"
                                                }
                                            })
                                            GlassChip("取消", false, { cookieDraft = ""; cookieOpen = false })
                                        }
                                    }
                                }
                            }

                            SettingRowDivider()

                            // 2. TMDB（评分与追剧更新表）
                            var tmdbKeyDraft by remember(settings.tmdbApiKey) { mutableStateOf(settings.tmdbApiKey) }
                            var tmdbBaseDraft by remember(settings.tmdbApiBaseUrl) { mutableStateOf(settings.tmdbApiBaseUrl) }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SettingSectionLabel("TMDB · 评分与更新表")
                                    Text(
                                        text = if (settings.tmdbApiKey.isNotBlank()) "已配置密钥" else "未配置",
                                        color = if (settings.tmdbApiKey.isNotBlank()) statusOkColor else textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Text(
                                    "用于获取剧集播出更新表、追剧日历与 TMDB 评分；国内直连推荐保留默认地址。",
                                    color = textSecondary,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                                OutlinedTextField(
                                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                    value = tmdbKeyDraft,
                                    onValueChange = { tmdbKeyDraft = it.trim() },
                                    label = { Text("TMDB API Key", fontSize = 11.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = prismOutlinedFieldColors(isDark),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = tmdbBaseDraft,
                                    onValueChange = { tmdbBaseDraft = it.trim() },
                                    label = { Text("TMDB 接口地址 / 反代（可选）", fontSize = 11.sp) },
                                    placeholder = { Text("默认优先 api.tmdb.org 直连", fontSize = 11.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = prismOutlinedFieldColors(isDark),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GlassChip("获取密钥", false, { runCatching { ratingLinks.openUri("https://www.themoviedb.org/settings/api") } })
                                    GlassChip(
                                        text = if (tmdbKeyDraft == settings.tmdbApiKey && tmdbBaseDraft == settings.tmdbApiBaseUrl && settings.tmdbApiKey.isNotBlank()) "已保存" else "保存 TMDB",
                                        selected = tmdbKeyDraft.isNotEmpty() || tmdbBaseDraft.isNotEmpty(),
                                        onClick = {
                                            onUpdateSettings { it.copy(tmdbApiKey = tmdbKeyDraft, tmdbApiBaseUrl = tmdbBaseDraft) }
                                        }
                                    )
                                    if (settings.tmdbApiKey.isNotEmpty() || settings.tmdbApiBaseUrl.isNotEmpty()) {
                                        GlassChip("清除", false, {
                                            tmdbKeyDraft = ""
                                            tmdbBaseDraft = ""
                                            onUpdateSettings { it.copy(tmdbApiKey = "", tmdbApiBaseUrl = "") }
                                        })
                                    }
                                }
                            }

                            SettingRowDivider()

                            // 3. MDBList（海外多源评分）
                            var keyDraft by remember(settings.mdbListApiKey) { mutableStateOf(settings.mdbListApiKey) }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SettingSectionLabel("MDBList · 海外多源评分")
                                    Text(
                                        text = if (settings.mdbListApiKey.isNotBlank()) "已配置密钥" else "可选",
                                        color = if (settings.mdbListApiKey.isNotBlank()) statusOkColor else textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Text(
                                    "IMDb · 烂番茄 · Trakt · Metacritic · Letterboxd，按影片 ID 查询并缓存 48 小时。",
                                    color = textSecondary,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                                OutlinedTextField(
                                    keyDraft,
                                    { keyDraft = it.trim() },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = prismOutlinedFieldColors(isDark),
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text("MDBList API Key", fontSize = 11.sp) },
                                    visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation()
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GlassChip("获取密钥", false, { runCatching { ratingLinks.openUri("https://mdblist.com/preferences/") } })
                                    GlassChip(
                                        if (keyDraft.isNotEmpty() && keyDraft == settings.mdbListApiKey) "已保存" else "保存",
                                        keyDraft.isNotEmpty(),
                                        {
                                            onUpdateSettings { it.copy(mdbListApiKey = keyDraft) }
                                            com.prism.player.core.metadata.RatingProvider.clearDetailCache()
                                        }
                                    )
                                    var testingMdb by remember { mutableStateOf(false) }
                                    val mdbScope = rememberCoroutineScope()
                                    GlassChip(
                                        if (testingMdb) "测试中..." else "测试连通",
                                        false,
                                        {
                                            if (!testingMdb) {
                                                val keyToTest = keyDraft.ifBlank { settings.mdbListApiKey }
                                                testingMdb = true
                                                mdbScope.launch {
                                                    val res = com.prism.player.core.metadata.MdbRatings.testApiKey(keyToTest)
                                                    testingMdb = false
                                                    val msg = res.fold(
                                                        onSuccess = { n -> "MDBList 连接成功，解析到 $n 项评分" },
                                                        onFailure = { e -> "MDBList 不可用：${e.message ?: "网络超时"}" }
                                                    )
                                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        }
                                    )
                                    if (settings.mdbListApiKey.isNotEmpty()) GlassChip("清除", false, {
                                        keyDraft = ""
                                        onUpdateSettings { it.copy(mdbListApiKey = "") }
                                    })
                                }
                            }
                        }
                    }
                }

                SettingsCategory.PLAYBACK_KERNEL -> {
                    item {
                        SettingsCard("播放引擎") {
                            SettingDropdownRow(
                                title = "默认播放引擎",
                                subtitle = settings.enginePreference.description,
                                selectedLabel = settings.enginePreference.label,
                                options = listOf(
                                    Triple(EnginePreference.AUTO, "智能双核（推荐）", EnginePreference.AUTO.description),
                                    Triple(EnginePreference.MEDIA3, "ExoPlayer (Media3)", "系统零拷贝硬解 + FFmpeg 音频软解 + libass 特效字幕 + BD-ISO 188B TS 代理直播"),
                                    Triple(EnginePreference.MPV, "MPV (libmpv)", "蓝光原盘 ISO 直通、多轨、ASS 特效字幕与杜比 P5 软解全能引擎")
                                ),
                                onSelect = { pref ->
                                    onUpdateSettings {
                                        it.copy(
                                            enginePreference = pref,
                                            defaultEngine = if (pref == EnginePreference.MPV) EngineType.MPV else EngineType.MEDIA3
                                        )
                                    }
                                    onSelectEnginePreference(pref)
                                }
                            )
                        }
                    }
                    if (settings.enginePreference != EnginePreference.MPV) {
                        item {
                            SettingsCard("ExoPlayer · 杜比视界") {
                                SettingDropdownRow(
                                    title = "ExoPlayer 杜比策略",
                                    subtitle = settings.dolbyOutputPolicy.description,
                                    selectedLabel = settings.dolbyOutputPolicy.label,
                                    options = DolbyOutputPolicy.entries.map { Triple(it, it.label, it.description) },
                                    onSelect = { policy -> onUpdateSettings { it.copy(dolbyOutputPolicy = policy) } }
                                )
                                SettingRowDivider()
                                SettingDropdownRow(
                                    title = "ExoPlayer 杜比映射",
                                    subtitle = "${settings.exoDvToneMapMode.description}。仅用于 ExoPlayer GPU 映射",
                                    selectedLabel = settings.exoDvToneMapMode.label,
                                    options = ExoDvToneMapMode.entries.map { Triple(it, it.label, it.description) },
                                    onSelect = { mode -> onUpdateSettings { it.copy(exoDvToneMapMode = mode) } }
                                )
                            }
                        }
                    }
                    if (settings.enginePreference != EnginePreference.MEDIA3) {
                        item {
                            SettingsCard("MPV · 解码与映射") {
                                SettingDropdownRow(
                                    title = "MPV 解码方式",
                                    subtitle = settings.mpvHwdecMode.description,
                                    selectedLabel = settings.mpvHwdecMode.label,
                                    options = HwdecMode.entries.map { Triple(it, it.label, it.description) },
                                    onSelect = { mode ->
                                        onUpdateSettings { s ->
                                            val cleared = s.mpvDeviceCompatRules.filterNot {
                                                it.kind == com.prism.player.core.player.CompatFailureKind.DIRECT_HWDEC_BROKEN ||
                                                    it.kind == com.prism.player.core.player.CompatFailureKind.COPY_HWDEC_BROKEN
                                            }
                                            s.copy(mpvHwdecMode = mode, mpvDeviceCompatRules = cleared)
                                        }
                                    }
                                )
                                SettingRowDivider()
                                SettingSwitchRow(
                                    "P5 软解流畅优先",
                                    "4K 软解启用全帧去块加速，减少掉帧并保留原色彩",
                                    settings.p5Fast
                                ) { fast -> onUpdateSettings { it.copy(p5Fast = fast) } }
                                SettingRowDivider()
                                SettingSwitchRow(
                                    "MPV 优先 HDR10 基础层",
                                    "P7 / P8.1 跳过杜比动态映射。P5 不变，HLG / SDR 保持原格式，下次打开生效",
                                    settings.mpvPreferHdrBase
                                ) { enabled -> onUpdateSettings { it.copy(mpvPreferHdrBase = enabled) } }
                                SettingRowDivider()
                                SettingDropdownRow(
                                    title = "MPV 杜比 / HDR 色调映射",
                                    subtitle = if (settings.toneMappingAlgorithm == ToneMappingMode.OFF)
                                        "跟随 MPV 自动处理，杜比 P5 保留色彩保护"
                                    else "仅影响 MPV 播放，杜比 P5 优先使用软解保色",
                                    selectedLabel = settings.toneMappingAlgorithm.label,
                                    options = ToneMappingMode.entries.map { tm ->
                                        Triple(tm, tm.label, if (tm == ToneMappingMode.OFF) "跟随 MPV 自动处理" else "MPV ${tm.mpvToneMapping}")
                                    },
                                    onSelect = { tm ->
                                        onUpdateSettings { s ->
                                            val rules = if (tm != ToneMappingMode.OFF) {
                                                s.mpvDeviceCompatRules.filterNot { it.kind == com.prism.player.core.player.CompatFailureKind.GPU_NEXT_BROKEN }
                                            } else s.mpvDeviceCompatRules
                                            s.copy(toneMappingAlgorithm = tm, mpvDeviceCompatRules = rules)
                                        }
                                    }
                                )
                            }
                        }
                        item {
                            SettingsCard("MPV · 画质与流畅度") {
                                SettingDropdownRow(
                                    title = "MPV 超分辨率 · Anime4K",
                                    subtitle = if (settings.mpvSuperResMode == com.prism.player.core.player.MpvSuperResMode.OFF)
                                        "全局默认值（建议保持关闭）。在播放页内开启仅对当前视频及同剧集连播生效，4K 自动跳过"
                                    else "${settings.mpvSuperResMode.description}（全局默认，4K 自动跳过、软解暂停）",
                                    selectedLabel = settings.mpvSuperResMode.label,
                                    options = com.prism.player.core.player.MpvSuperResMode.entries.map { sr ->
                                        Triple(sr, sr.label, sr.description)
                                    },
                                    onSelect = { sr ->
                                        onUpdateSettings { s ->
                                            val rules = if (sr != com.prism.player.core.player.MpvSuperResMode.OFF) {
                                                s.mpvDeviceCompatRules.filterNot { it.kind == com.prism.player.core.player.CompatFailureKind.GPU_NEXT_BROKEN }
                                            } else s.mpvDeviceCompatRules
                                            s.copy(mpvSuperResMode = sr, mpvDeviceCompatRules = rules)
                                        }
                                    }
                                )
                                SettingRowDivider()
                                SettingDropdownRow(
                                    title = "MPV 帧率同步（防抖动）",
                                    subtitle = if (settings.mpvInterpolationMode == com.prism.player.core.player.MpvInterpolationMode.OFF)
                                        "全局默认值（建议开启或按需开启）。调用系统原生无闪烁锁刷消除 24fps 抖动，已移除会引发闪屏的时域混帧"
                                    else "${settings.mpvInterpolationMode.description}（全局默认，播放页内切换仅对本次与同剧集生效）",
                                    selectedLabel = settings.mpvInterpolationMode.label,
                                    options = com.prism.player.core.player.MpvInterpolationMode.entries.map { interp ->
                                        Triple(interp, interp.label, interp.description)
                                    },
                                    onSelect = { interp ->
                                        onUpdateSettings { s ->
                                            s.copy(mpvInterpolationMode = interp)
                                        }
                                    }
                                )
                                if (settings.mpvDeviceCompatRules.isNotEmpty()) {
                                    SettingRowDivider()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onUpdateSettings { it.copy(mpvDeviceCompatRules = emptyList()) }
                                                Toast.makeText(context, "已清空本机解码兼容记录", Toast.LENGTH_SHORT).show()
                                            }
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("重置本机解码兼容记录", color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                            Text(
                                                "当前已自动规避 ${settings.mpvDeviceCompatRules.size} 项解码异常，点击恢复重试",
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontSize = 12.sp
                                            )
                                        }
                                        Text("重置", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                    item {
                        SettingsCard("通用解码与音频") {
                            SettingSwitchRow(
                                "音频立体声降混",
                                "TrueHD / DTS-HD 自动软解降混至立体声，防无声与音量骤升",
                                settings.audioDownmixStereo
                            ) { v -> onUpdateSettings { it.copy(audioDownmixStereo = v) } }
                            SettingRowDivider()
                            SettingSwitchRow("图形字幕适应屏幕", "将 PGS、DVD 字幕限制在可见画面内", settings.fitBitmapSubs) { v ->
                                onUpdateSettings { it.copy(fitBitmapSubs = v) }
                            }
                        }
                    }
                    item {
                        SettingsCard("缓冲与起播") {
                            SettingDropdownRow(
                                title = "最大缓冲大小",
                                subtitle = "解复用器内存缓存上限（100GB 原盘建议 150MB 及以上）",
                                selectedLabel = "${settings.bufferSizeMb} MB",
                                options = listOf(
                                    Triple(64, "64 MB", "低内存设备"),
                                    Triple(100, "100 MB", "日常 1080P/4K 流媒体"),
                                    Triple(150, "150 MB（推荐）", "兼顾大原盘与流畅拖动"),
                                    Triple(256, "256 MB", "高码率蓝光原盘专享")
                                ),
                                onSelect = { mb -> onUpdateSettings { it.copy(bufferSizeMb = mb) } }
                            )
                            SettingRowDivider()
                            SettingDropdownRow(
                                title = "最大缓冲时长",
                                subtitle = "向后预读与缓冲时间窗口",
                                selectedLabel = "${settings.maxBufferDurationSec} 秒",
                                options = listOf(
                                    Triple(15, "15 秒", "节省带宽"),
                                    Triple(30, "30 秒（推荐）", "稳定流畅"),
                                    Triple(60, "60 秒", "弱网抗抖动"),
                                    Triple(120, "120 秒", "高延迟远端盘")
                                ),
                                onSelect = { sec -> onUpdateSettings { it.copy(maxBufferDurationSec = sec) } }
                            )
                            SettingRowDivider()
                            SettingSwitchRow(
                                "播放秒开",
                                "减小起播探针与预缓冲阈值，加快首帧出画",
                                settings.instantStartEnabled
                            ) { v -> onUpdateSettings { it.copy(instantStartEnabled = v) } }
                            SettingRowDivider()
                            SettingDropdownRow(
                                title = "续播与跳转定位",
                                subtitle = settings.resumeSeekMode.description,
                                selectedLabel = settings.resumeSeekMode.label,
                                options = ResumeSeekMode.entries.map { Triple(it, it.label, it.description) },
                                onSelect = { mode -> onUpdateSettings { it.copy(resumeSeekMode = mode) } }
                            )
                            SettingRowDivider()
                            SettingSwitchRow(
                                "磁盘预读缓存",
                                "开启后进度条以绿色段展示磁盘预读进度（与内存缓冲分离），暂停时也可持续预读；退出播放时自动清理释放空间（ExoPlayer / MPV 通用）",
                                settings.diskCacheEnabled
                            ) { v -> onUpdateSettings { it.copy(diskCacheEnabled = v) } }
                            if (settings.diskCacheEnabled) {
                                SettingRowDivider()
                                SettingSwitchRow(
                                    "仅限 Wi-Fi 启用",
                                    "移动网络下自动回退内存缓冲，避免消耗流量",
                                    settings.diskCacheWifiOnly
                                ) { v -> onUpdateSettings { it.copy(diskCacheWifiOnly = v) } }
                                SettingRowDivider()
                                SettingDropdownRow(
                                    title = "磁盘预读上限",
                                    subtitle = "超出上限自动按 LRU 淘汰旧缓存",
                                    selectedLabel = "${settings.diskCacheMaxMb} MB",
                                    options = listOf(
                                        Triple(256, "256 MB", "轻度日常观影"),
                                        Triple(512, "512 MB", "兼顾空间与预读体验"),
                                        Triple(1024, "1024 MB（推荐，大缓存预读）", "高码率 4K 剧集"),
                                        Triple(2048, "2048 MB", "大容量充足设备")
                                    ),
                                    onSelect = { mb -> onUpdateSettings { it.copy(diskCacheMaxMb = mb) } }
                                )
                            }
                            SettingRowDivider()
                            SettingDropdownRow(
                                title = "原盘 ISO 播放方式",
                                subtitle = settings.isoPlayMode.description,
                                selectedLabel = settings.isoPlayMode.label,
                                options = IsoPlayMode.entries.map { Triple(it, it.label, it.description) },
                                onSelect = { m -> onUpdateSettings { it.copy(isoPlayMode = m) } }
                            )
                            SettingRowDivider()
                            SettingSwitchRow("默认显示诊断 HUD", "播放页左上角实时展示 VO / 硬解 / 丢帧", settings.defaultShowHud) { v ->
                                onUpdateSettings { it.copy(defaultShowHud = v) }
                            }
                        }
                    }
                }
                SettingsCategory.PLAYBACK_CONTROLS -> {
                    item {
                        SettingsCard("画面与手势") {
                            SettingDropdownRow(
                                title = "屏幕方向",
                                subtitle = "进入全屏播放页后的默认旋转策略",
                                selectedLabel = settings.playerOrientation.label,
                                options = PlayerOrientation.entries.map { Triple(it, it.label, "") },
                                onSelect = { ori -> onUpdateSettings { it.copy(playerOrientation = ori) } }
                            )
                            SettingRowDivider()
                            SettingSwitchRow("双击快进 / 快退", "关闭后，双击画面任意位置播放或暂停", settings.doubleTapSeek) { v ->
                                onUpdateSettings { it.copy(doubleTapSeek = v) }
                            }
                            if (settings.doubleTapSeek) {
                                val actions = TapAction.entries.map { Triple(it, it.label, "") }
                                SettingDropdownRow("双击左侧", "", settings.tapLeft.label, actions) { v -> onUpdateSettings { it.copy(tapLeft = v) } }
                                SettingDropdownRow("双击右侧", "", settings.tapRight.label, actions) { v -> onUpdateSettings { it.copy(tapRight = v) } }
                                SettingDropdownRow(
                                    title = "快进时长",
                                    subtitle = "双击画面右侧快进秒数",
                                    selectedLabel = "${settings.seekForwardSeconds} 秒",
                                    options = listOf(5, 10, 15, 30, 60).map { Triple(it, "${it} 秒", "") },
                                    onSelect = { sec -> onUpdateSettings { it.copy(seekForwardSeconds = sec, seekStepSeconds = sec) } }
                                )
                                SettingRowDivider()
                                SettingDropdownRow(
                                    title = "快退时长",
                                    subtitle = "双击画面左侧快退秒数",
                                    selectedLabel = "${settings.seekBackwardSeconds} 秒",
                                    options = listOf(5, 10, 15, 30, 60).map { Triple(it, "${it} 秒", "") },
                                    onSelect = { sec -> onUpdateSettings { it.copy(seekBackwardSeconds = sec) } }
                                )
                            }
                            SettingRowDivider()
                            SettingSwitchRow("滑动调节亮度与音量", "左侧亮度，右侧音量", settings.swipeLevels) { v -> onUpdateSettings { it.copy(swipeLevels = v) } }
                            SettingSwitchRow("滑动调节进度", "横向滑动定位", settings.swipeSeek) { v -> onUpdateSettings { it.copy(swipeSeek = v) } }
                            val holdActions = HoldAction.entries.map { Triple(it, it.label, "") }
                            SettingDropdownRow("左侧长按", "", settings.holdLeft.label, holdActions) { v -> onUpdateSettings { it.copy(holdLeft = v) } }
                            SettingDropdownRow("右侧长按", "", settings.holdRight.label, holdActions) { v -> onUpdateSettings { it.copy(holdRight = v) } }
                            SettingSwitchRow("长按后滑动调速", "上下滑动改变临时速度，松手恢复", settings.holdSlide) { v -> onUpdateSettings { it.copy(holdSlide = v) } }
                            SettingDropdownRow("长按慢放", "", "${settings.slowSpeed}x",
                                listOf(.25f, .5f, .75f).map { Triple(it, "${it}x", "") }) { v -> onUpdateSettings { it.copy(slowSpeed = v) } }
                            SettingDropdownRow(
                                title = "长按屏幕临时倍速",
                                subtitle = "播放页长按画面触发倍速，松手恢复",
                                selectedLabel = "${settings.longPressSpeed}x",
                                options = listOf(1.5f, 2f, 2.5f, 3f, 3.5f, 4f).map { Triple(it, "${it}x", "") },
                                onSelect = { spd -> onUpdateSettings { it.copy(longPressSpeed = spd) } }
                            )
                        }
                    }
                    item {
                        SettingsCard("连播与后台") {
                            SettingSwitchRow("剧集自动连播下一集", "片尾或播放结束时倒计时自动跳转", settings.autoPlayNextEpisode) { v ->
                                onUpdateSettings { it.copy(autoPlayNextEpisode = v) }
                            }
                            if (settings.autoPlayNextEpisode) {
                                SettingRowDivider()
                                SettingDropdownRow(
                                    title = "自动连播上限",
                                    subtitle = "单次连续自动播放集数上限",
                                    selectedLabel = if (settings.autoPlayNextLimit <= 0) "不限" else "${settings.autoPlayNextLimit} 集",
                                    options = listOf(0, 1, 2, 3, 5, 10).map { Triple(it, if (it == 0) "不限" else "$it 集", "") },
                                    onSelect = { n -> onUpdateSettings { it.copy(autoPlayNextLimit = n) } }
                                )
                            }
                            SettingRowDivider()
                            SettingSwitchRow("离开自动进入画中画", "播放中按 Home 返回桌面时自动缩小为小窗", settings.autoEnterPipOnLeave) { v ->
                                onUpdateSettings { it.copy(autoEnterPipOnLeave = v) }
                            }
                            SettingRowDivider()
                            SettingSwitchRow("后台继续播放声音", "切到后台或息屏时不暂停音频（未开画中画时生效）", settings.backgroundAudioPlayback) { v ->
                                onUpdateSettings { it.copy(backgroundAudioPlayback = v) }
                            }
                        }
                    }
                }

                SettingsCategory.SUBTITLE_AUDIO -> {
                    item {
                        SettingsCard("开关与默认偏好") {
                            SettingSwitchRow("启用外挂字幕", "自动匹配或手动加载 .ass / .srt 外挂字幕", settings.enableExternalSubtitles) { v ->
                                onUpdateSettings { it.copy(enableExternalSubtitles = v) }
                            }
                            SettingRowDivider()
                            SettingSwitchRow("启用内嵌字幕", "加载 MKV / MP4 / 原盘内封字幕轨", settings.enableEmbeddedSubtitles) { v ->
                                onUpdateSettings { it.copy(enableEmbeddedSubtitles = v) }
                            }
                            SettingRowDivider()
                            SettingDropdownRow(
                                title = "ASS 字幕渲染方式",
                                subtitle = "仅影响 ExoPlayer（Media3），切换后下次播放生效",
                                selectedLabel = settings.assRenderMode.label,
                                options = AssRenderMode.entries.map { Triple(it, it.label, it.description) }
                            ) { mode -> onUpdateSettings { it.copy(assRenderMode = mode) } }
                            SettingRowDivider()
                            SettingSwitchRow("按剧集自动记忆音轨与字幕", "切换剧集后自动恢复上次选中的语言", settings.rememberSeriesTracks) { v ->
                                onUpdateSettings { it.copy(rememberSeriesTracks = v) }
                            }
                            Spacer(Modifier.height(8.dp))
                            listOf("auto" to "默认", "chi" to "中文", "eng" to "英语", "jpn" to "日语").let { choices ->
                                SettingDropdownRow("首选音轨语言", "", choices.firstOrNull { it.first.equals(settings.preferredAudioLang, true) }?.second ?: settings.preferredAudioLang,
                                    choices.map { Triple(it.first, it.second, "") }) { value -> onUpdateSettings { it.copy(preferredAudioLang = value) } }
                            }
                            Spacer(Modifier.height(10.dp))
                            listOf("auto" to "默认", "chi" to "中文（简体优先）", "eng" to "英语", "off" to "关闭").let { choices ->
                                SettingDropdownRow("首选字幕语言", "原盘与普通视频共用。无法识别语言时不自动猜选", choices.firstOrNull { it.first.equals(settings.preferredSubLang, true) }?.second ?: settings.preferredSubLang,
                                    choices.map { Triple(it.first, it.second, "") }) { value -> onUpdateSettings { it.copy(preferredSubLang = value) } }
                            }
                        }
                    }
                    item {
                        SettingsCard("样式与位置") {
                            val subFontSp = kotlin.math.round(settings.subFontScale * 24f).toInt().coerceIn(14, 44)
                            SettingSliderRow("字幕字号", "${subFontSp}sp", subFontSp.toFloat(), 14f..44f) { v ->
                                val sp = kotlin.math.round(v).toInt().coerceIn(14, 44)
                                onUpdateSettings { it.copy(subFontScale = (sp / 24f).coerceIn(0.6f, 1.85f)) }
                            }
                            listOf("#FFFFFF" to "纯白", "#FDE047" to "暖黄", "#7DD3FC" to "冰蓝", "#E2E8F0" to "浅灰").let { choices ->
                                SettingDropdownRow("字体颜色", "", choices.firstOrNull { it.first.equals(settings.subTextColorHex, true) }?.second ?: settings.subTextColorHex,
                                    choices.map { Triple(it.first, it.second, "") }) { value -> onUpdateSettings { it.copy(subTextColorHex = value) } }
                            }
                            Spacer(Modifier.height(8.dp))
                            listOf("#00000000" to "透明", "#66000000" to "半透黑", "#B3000000" to "深黑").let { choices ->
                                SettingDropdownRow("背景底色", "", choices.firstOrNull { it.first.equals(settings.subBgColorHex, true) }?.second ?: settings.subBgColorHex,
                                    choices.map { Triple(it.first, it.second, "") }) { value -> onUpdateSettings { it.copy(subBgColorHex = value) } }
                            }
                            Spacer(Modifier.height(8.dp))
                            PreferenceGroup("描边、透明度与边距") {
                            SettingSliderRow("描边粗细", String.format(Locale.US, "%.1f", settings.subBorderSize), settings.subBorderSize, 0f..6f) { v ->
                                onUpdateSettings { it.copy(subBorderSize = v) }
                            }
                            SettingSliderRow("字幕透明度", "${(settings.subOpacity * 100).toInt()}%", settings.subOpacity, 0.2f..1.0f) { v ->
                                onUpdateSettings { it.copy(subOpacity = v) }
                            }
                            SettingSliderRow("底边距", "${settings.subBottomMargin} px", settings.subBottomMargin.toFloat(), 0f..120f) { v ->
                                onUpdateSettings { it.copy(subBottomMargin = v.toInt()) }
                            }
                            SettingSliderRow("顶边距", "${settings.subTopMargin} px", settings.subTopMargin.toFloat(), 0f..100f) { v ->
                                onUpdateSettings { it.copy(subTopMargin = v.toInt()) }
                            }
                            }
                            SettingSwitchRow("控制栏出现时自动避让字幕", "底部控条呼出时自动抬升字幕防遮挡", settings.subAvoidControls) { v ->
                                onUpdateSettings { it.copy(subAvoidControls = v) }
                            }
                            SettingSwitchRow("图形字幕适应屏幕", "画面放大时，让 PGS、DVD 等位图字幕留在屏幕内", settings.fitBitmapSubs) { enabled ->
                                onUpdateSettings { it.copy(fitBitmapSubs = enabled) }
                            }
                            SettingSwitchRow("覆盖 ASS 内建样式", "开启后强制使用播放器统一字号、颜色与描边", settings.subAssOverride) { v ->
                                onUpdateSettings { it.copy(subAssOverride = v) }
                            }
                        }
                    }
                    item {
                        SettingsCard("在线字幕服务") {
                            val subLinks = androidx.compose.ui.platform.LocalUriHandler.current
                            val okColor = if (isDark) Color(0xFF4ADE80) else Color(0xFF15803D)
                            Text(
                                "在播放页字幕面板点击「在线搜索」时，将并发检索以下已配置密钥的字幕源。",
                                color = textSecondary,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp
                            )

                            @Composable
                            fun OnlineSubSourceBlock(
                                title: String,
                                desc: String,
                                fieldLabel: String,
                                savedValue: String,
                                registerUrl: String,
                                onSave: (String) -> Unit
                            ) {
                                var expanded by remember { mutableStateOf(false) }
                                var draft by remember(savedValue) { mutableStateOf(savedValue) }
                                val configured = savedValue.isNotBlank()
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SettingSectionLabel(title)
                                        Text(
                                            text = if (configured) "已配置" else "未配置",
                                            color = if (configured) okColor else textSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Text(desc, color = textSecondary, fontSize = 11.sp, lineHeight = 15.sp)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        GlassChip(
                                            text = if (expanded) "收起配置" else if (configured) "更新密钥" else "填写密钥",
                                            selected = expanded,
                                            onClick = { expanded = !expanded }
                                        )
                                        GlassChip("获取密钥", false, { runCatching { subLinks.openUri(registerUrl) } })
                                        if (configured) {
                                            GlassChip("清除", false, { draft = ""; onSave("") })
                                        }
                                    }
                                    AnimatedVisibility(
                                        visible = expanded,
                                        enter = expandVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) + fadeIn(tween(180)),
                                        exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = draft,
                                                onValueChange = { draft = it.trim() },
                                                label = { Text(fieldLabel, fontSize = 11.sp) },
                                                singleLine = true,
                                                visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                                                shape = RoundedCornerShape(12.dp),
                                                colors = prismOutlinedFieldColors(isDark),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                GlassChip("保存", draft.isNotBlank(), {
                                                    onSave(draft.trim())
                                                    expanded = false
                                                })
                                                GlassChip("取消", false, { draft = savedValue; expanded = false })
                                            }
                                        }
                                    }
                                }
                            }

                            OnlineSubSourceBlock(
                                title = "射手网 · Assrt",
                                desc = "中文电影与剧集字幕资源丰富，国内访问稳定。",
                                fieldLabel = "Assrt API Token",
                                savedValue = settings.assrtApiToken,
                                registerUrl = "https://assrt.net/user/register.xml",
                                onSave = { v -> onUpdateSettings { it.copy(assrtApiToken = v) } }
                            )
                            SettingRowDivider()
                            OnlineSubSourceBlock(
                                title = "SubDL",
                                desc = "覆盖热门美剧、电影与多语种双语字幕（api.subdl.com）。",
                                fieldLabel = "SubDL API Key",
                                savedValue = settings.subdlApiKey,
                                registerUrl = "https://subdl.com/panel/api",
                                onSave = { v -> onUpdateSettings { it.copy(subdlApiKey = v) } }
                            )
                            SettingRowDivider()
                            OnlineSubSourceBlock(
                                title = "OpenSubtitles",
                                desc = "全球影视字幕数据库，冷门外语片源全面。",
                                fieldLabel = "OpenSubtitles API Key",
                                savedValue = settings.openSubtitlesApiKey,
                                registerUrl = "https://www.opensubtitles.com/consumers",
                                onSave = { v -> onUpdateSettings { it.copy(openSubtitlesApiKey = v) } }
                            )
                        }
                    }
                }

                SettingsCategory.SKIP_SEGMENTS -> {
                    item {
                        SettingsCard("多源片头片尾跳过") {
                            SettingSwitchRow("启用片头片尾跳过", "优先读取媒体库原生片段，未命中回退 TODB / TheIntroDB", settings.skipSegmentsEnabled) { v ->
                                onUpdateSettings { it.copy(skipSegmentsEnabled = v) }
                            }
                            if (settings.skipSegmentsEnabled) {
                                Spacer(Modifier.height(8.dp))
                                SettingDropdownRow(
                                    "跳过模式", "", settings.skipBehavior.label,
                                    SkipBehavior.entries.map { Triple(it, it.label, "") }
                                ) { value -> onUpdateSettings { it.copy(skipBehavior = value) } }
                                Spacer(Modifier.height(8.dp))
                                SettingSwitchRow("TODB 回退查询", "", settings.enableTodbFallback) { v ->
                                    onUpdateSettings { it.copy(enableTodbFallback = v) }
                                }
                                SettingSwitchRow("TheIntroDB 回退查询", "", settings.enableTheIntroDbFallback) { v ->
                                    onUpdateSettings { it.copy(enableTheIntroDbFallback = v) }
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFEEF3FA))
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = PrismColors.Success,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        "媒体库原生片头片尾（Jellyfin MediaSegments / IntroSkipper / Emby 章节标记 / 飞牛影视原生片头片尾）已默认优先启用，未返回时自动回退下方社区库",
                                        color = textSecondary,
                                        fontSize = 11.5.sp,
                                        lineHeight = 16.sp
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                var editUrls by remember { mutableStateOf(false) }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(24.dp))
                                        .clickable { editUrls = !editUrls }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "自定义回退接口地址",
                                        color = textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    PrismExpandChevronPill(expanded = editUrls, label = if (editUrls) "收起" else "展开")
                                }
                                AnimatedVisibility(
                                    visible = editUrls,
                                    enter = expandVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) + fadeIn(tween(180)),
                                    exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFF1F5FA).copy(alpha = 0.78f))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = settings.todbBaseUrl,
                                            onValueChange = { v -> onUpdateSettings { it.copy(todbBaseUrl = v) } },
                                            label = { Text("TODB 接口地址", fontSize = 11.5.sp) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = prismOutlinedFieldColors(isDark),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = settings.introBase,
                                            onValueChange = { v -> onUpdateSettings { it.copy(introBase = v) } },
                                            label = { Text("TheIntroDB 接口地址", fontSize = 11.5.sp) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = prismOutlinedFieldColors(isDark),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            GlassChip(
                                                text = "恢复默认地址",
                                                selected = false,
                                                onClick = {
                                                    onUpdateSettings {
                                                        it.copy(
                                                            todbBaseUrl = "https://playback.theotherdb.org",
                                                            introBase = "https://api.theintrodb.org"
                                                        )
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.DANMAKU -> {
                    if (!sourcesOpen) item(key = "dm-main") {
                        SettingsCard("弹幕播放") {
                            SettingSwitchRow("默认开启弹幕", "自动避让底部字幕", settings.danmakuEnabled) { v ->
                                onUpdateSettings { it.copy(danmakuEnabled = v) }
                            }
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { sourcesOpen = true },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("弹幕源与 API", Modifier.weight(1f), color = textPrimary, fontSize = 14.sp)
                                Text("已启用 ${settings.effectiveDanmakuSources().size} 个", color = textSecondary, fontSize = 13.sp)
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = textSecondary)
                            }
                        }
                    }
                    if (sourcesOpen) item(key = "dm-sources") {
                        var editingSource by remember { mutableStateOf<DanmakuSource?>(null) }
                        var showAddSource by remember { mutableStateOf(false) }
                        var testResults by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
                        val scope = rememberCoroutineScope()
                        SettingsCard("匹配优先级") {
                            Text(
                                "从上到下依次尝试，匹配成功即停止。手动搜索会按顺序列出各源结果。",
                                color = textSecondary,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            if (settings.danmakuSources.isEmpty()) {
                                Text("尚未添加弹幕源", color = textSecondary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
                            }
                            settings.danmakuSources.forEachIndexed { index, src ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 5.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFFF2F5FA))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(src.name, color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(src.url, color = textSecondary, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        PrismMinimalSwitch(
                                            checked = src.enabled,
                                            onCheckedChange = { v ->
                                                onUpdateSettings { st ->
                                                    st.copy(danmakuSources = st.danmakuSources.map { if (it.id == src.id) it.copy(enabled = v) else it })
                                                }
                                            },
                                            darkSurface = isDark
                                        )
                                        Box {
                                            var menuOpen by remember(src.id) { mutableStateOf(false) }
                                            LiquidGlassCircleButton(
                                                onClick = { menuOpen = !menuOpen },
                                                backdrop = com.prism.player.ui.components.LocalChipBackground.current,
                                                size = 34.dp
                                            ) {
                                                Icon(Icons.Rounded.MoreVert, "管理${src.name}", tint = textPrimary, modifier = Modifier.size(18.dp))
                                            }
                                            com.prism.player.ui.components.LiquidGlassAnchoredMenuPopup(
                                                expanded = menuOpen,
                                                onDismissRequest = { menuOpen = false },
                                                alignment = Alignment.TopEnd,
                                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f),
                                                backdrop = com.prism.player.ui.components.LocalChipBackground.current,
                                                width = 160.dp
                                            ) {
                                                @Composable
                                                fun SourceAction(label: String, click: () -> Unit) {
                                                    val act = { menuOpen = false; click() }
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .liquidMenuRow(act)
                                                            .padding(horizontal = 16.dp, vertical = 11.dp)
                                                    ) {
                                                        Text(label, color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                                                    }
                                                }
                                                fun moveSource(step: Int) {
                                                    onUpdateSettings { st ->
                                                        val list = st.danmakuSources.toMutableList()
                                                        val from = list.indexOfFirst { it.id == src.id }
                                                        if (from >= 0 && from + step in list.indices) list.add(from + step, list.removeAt(from))
                                                        st.copy(danmakuSources = list)
                                                    }
                                                }
                                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                                    if (index > 0) SourceAction("上移", { moveSource(-1) })
                                                    if (index < settings.danmakuSources.lastIndex) SourceAction("下移", { moveSource(1) })
                                                    SourceAction("测试连通", {
                                                        testResults = testResults + (src.id to "测试中...")
                                                        scope.launch {
                                                            val (ok, msg) = DanmakuEngine().use { it.testSource(src) }
                                                            testResults = testResults + (src.id to ((if (ok) "✓ " else "✗ ") + msg))
                                                        }
                                                    })
                                                    SourceAction("编辑", { editingSource = src })
                                                    SourceAction("删除", {
                                                        testResults = testResults - src.id
                                                        onUpdateSettings { st -> st.copy(danmakuApiUrl = "", danmakuSources = st.danmakuSources.filterNot { it.id == src.id }) }
                                                    })
                                                }
                                            }
                                        }
                                    }
                                    testResults[src.id]?.let { t ->
                                        Text(
                                            t,
                                            color = when {
                                                t.startsWith("✓") -> PrismColors.Success
                                                t.startsWith("✗") -> PrismColors.Danger
                                                else -> textSecondary
                                            },
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            GlassChip("+ 添加弹幕源", true, { showAddSource = true })
                        }
                        if (showAddSource) {
                            DanmakuSourceEditorDialog(
                                initial = null,
                                onDismiss = { showAddSource = false },
                                onSave = { s ->
                                    onUpdateSettings { st -> st.copy(danmakuSources = st.danmakuSources + s) }
                                    showAddSource = false
                                }
                            )
                        }
                        editingSource?.let { src ->
                            DanmakuSourceEditorDialog(
                                initial = src,
                                onDismiss = { editingSource = null },
                                onSave = { updated ->
                                    onUpdateSettings { st ->
                                        st.copy(danmakuSources = st.danmakuSources.map { if (it.id == src.id) updated.copy(id = src.id) else it })
                                    }
                                    editingSource = null
                                }
                            )
                        }
                    }
                    if (!sourcesOpen) item(key = "dm-style") {
                        SettingsCard("常用调整") {
                            val ratio = settings.danmakuAreaRatio.takeIf { it > 0f } ?: settings.danmakuArea.fraction
                            SettingSliderRow("显示区域", "${kotlin.math.round(ratio * 100).toInt()}%", ratio, 0.2f..1f) { v ->
                                onUpdateSettings { it.copy(danmakuAreaRatio = kotlin.math.round(v * 100) / 100f) }
                            }
                            SettingSliderRow("透明度", "${(settings.danmakuOpacity * 100).toInt()}%", settings.danmakuOpacity, 0.2f..1.0f) { v ->
                                onUpdateSettings { it.copy(danmakuOpacity = v) }
                            }
                            SettingSliderRow("字号", "${kotlin.math.round(settings.danmakuFontScale * 14).toInt()} sp", settings.danmakuFontScale * 14, 10f..36f) { v ->
                                onUpdateSettings { it.copy(danmakuFontScale = kotlin.math.round(v) / 14f) }
                            }
                            SettingSliderRow("滚动速度", String.format(Locale.US, "%.1fx", settings.danmakuSpeed), settings.danmakuSpeed, 0.5f..2.0f) { v ->
                                onUpdateSettings { it.copy(danmakuSpeed = v) }
                            }
                            SettingSliderRow("时间偏移", String.format(Locale.US, "%+.1fs", settings.danmakuTimeOffsetSec), settings.danmakuTimeOffsetSec, -15f..15f) { v ->
                                onUpdateSettings { it.copy(danmakuTimeOffsetSec = kotlin.math.round(v * 2f) / 2f) }
                            }
                        }
                    }
                    if (!sourcesOpen) item(key = "dm-filter") {
                        SettingsCard("显示与过滤") {
                            PreferenceGroup("弹幕类型") {
                                SettingSwitchRow("滚动弹幕", "", settings.danmakuShowScroll) { enabled ->
                                    onUpdateSettings { it.copy(danmakuShowScroll = enabled) }
                                }
                                SettingSwitchRow("顶部弹幕", "", settings.danmakuShowTop) { enabled ->
                                    onUpdateSettings { it.copy(danmakuShowTop = enabled) }
                                }
                                SettingSwitchRow("底部弹幕", "", settings.danmakuShowBottom) { enabled ->
                                    onUpdateSettings { it.copy(danmakuShowBottom = enabled) }
                                }
                                SettingSwitchRow("彩色弹幕", "", settings.danmakuShowColor) { enabled ->
                                    onUpdateSettings { it.copy(danmakuShowColor = enabled) }
                                }
                            }
                            PreferenceGroup("文字样式") {
                                SettingSwitchRow("粗体显示", "提高高亮度画面下的可读性", settings.danmakuBold) { v ->
                                    onUpdateSettings { it.copy(danmakuBold = v) }
                                }
                                SettingSwitchRow("文字阴影", "叠加轻柔暗阴影增强对比度", settings.danmakuShadowEnabled) { v ->
                                    onUpdateSettings { it.copy(danmakuShadowEnabled = v) }
                                }
                                SettingSliderRow("描边粗细", String.format(Locale.US, "%.1f", settings.danmakuStrokeWidth), settings.danmakuStrokeWidth, 0f..4f) { v ->
                                    onUpdateSettings { it.copy(danmakuStrokeWidth = v) }
                                }
                            }
                            PreferenceGroup("排版与行数") {
                                SettingSwitchRow("防止弹幕重叠", "优先分配空闲轨道避免文字互盖", settings.danmakuPreventOverlap) { v ->
                                    onUpdateSettings { it.copy(danmakuPreventOverlap = v) }
                                }
                                SettingSwitchRow("允许显示在黑边上", "关闭后自动避开屏幕上下边缘留白", settings.danmakuAllowInLetterbox) { v ->
                                    onUpdateSettings { it.copy(danmakuAllowInLetterbox = v) }
                                }
                                SettingSliderRow("行间距", "${settings.danmakuLineSpacing.toInt()} dp", settings.danmakuLineSpacing, 0f..16f) { v ->
                                    onUpdateSettings { it.copy(danmakuLineSpacing = v) }
                                }
                                SettingSliderRow("滚动最大行数", "${settings.danmakuMaxScrollLines} 行", settings.danmakuMaxScrollLines.toFloat(), 1f..20f) { v ->
                                    onUpdateSettings { it.copy(danmakuMaxScrollLines = v.toInt()) }
                                }
                                SettingSliderRow("顶部最大行数", "${settings.danmakuMaxTopLines} 行", settings.danmakuMaxTopLines.toFloat(), 1f..10f) { v ->
                                    onUpdateSettings { it.copy(danmakuMaxTopLines = v.toInt()) }
                                }
                                SettingSliderRow("底部最大行数", "${settings.danmakuMaxBottomLines} 行", settings.danmakuMaxBottomLines.toFloat(), 1f..10f) { v ->
                                    onUpdateSettings { it.copy(danmakuMaxBottomLines = v.toInt()) }
                                }
                            }
                            PreferenceGroup("内容过滤与屏蔽词") {
                                SettingSwitchRow("合并重复弹幕", "5 秒内相同文案自动去重", settings.danmakuMergeDuplicates) { v ->
                                    onUpdateSettings { it.copy(danmakuMergeDuplicates = v) }
                                }
                                SettingSwitchRow("简繁转换（转为简体）", "自动将繁体弹幕实时转换为简体中文", settings.danmakuConvertToSimplified) { v ->
                                    onUpdateSettings { it.copy(danmakuConvertToSimplified = v) }
                                }
                                Spacer(Modifier.height(8.dp))
                                SettingSectionLabel("屏蔽词")
                                BlockWordEditor(settings.danmakuBlockKeywords, textPrimary) { words ->
                                    onUpdateSettings { it.copy(danmakuBlockKeywords = words) }
                                }
                            }
                        }
                    }
                }

                SettingsCategory.AGGREGATION -> {
                    item {
                        SettingsCard("跨服搜索与资源版本聚合") {
                            SettingSwitchRow("启用跨服聚合与「资源版本」卡片", "自动聚合同服多版本及跨服务器同片源", settings.showServerAggregation) { v ->
                                onUpdateSettings { it.copy(showServerAggregation = v) }
                            }
                            Spacer(Modifier.height(10.dp))
                            SettingDropdownRow(
                                "自动选源策略", "与详情页多版本排序弹窗双向联动", settings.sourceSelectStrategy.label,
                                SourceSelectStrategy.entries.map { Triple(it, it.label, "") }
                            ) { value ->
                                onUpdateSettings { cur ->
                                    val linked = com.prism.player.core.player.VersionSortLinkLogic
                                        .prefsFromStrategy(value.name, cur.preferredServerId)
                                    cur.copy(sourceSelectStrategy = value, versionSortPrefs = linked)
                                }
                            }
                            if (settings.sourceSelectStrategy == SourceSelectStrategy.PREFERRED_SERVER && servers.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                SettingDropdownRow(
                                    "优先服务器", "", servers.firstOrNull { it.id == settings.preferredServerId }?.name ?: "未选择",
                                    servers.map { Triple(it.id, it.name, "") }
                                ) { id ->
                                    onUpdateSettings { cur ->
                                        val linked = com.prism.player.core.player.VersionSortLinkLogic
                                            .prefsFromStrategy(cur.sourceSelectStrategy.name, id)
                                        cur.copy(preferredServerId = id, versionSortPrefs = linked)
                                    }
                                }
                            }
                            val prefSummary = remember(settings.versionSortPrefs, servers) {
                                if (settings.versionSortPrefs.isEmpty()) "无偏好（按当前服务器顺序）"
                                else settings.versionSortPrefs.entries.joinToString(" / ") { (k, v) ->
                                    val labelVal = if (k == "服务器") servers.firstOrNull { it.id == v }?.displayName ?: v else v
                                    "$k · $labelVal"
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "详情页排序联动：$prefSummary",
                                    color = textSecondary,
                                    fontSize = 11.5.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                if (settings.versionSortPrefs.isNotEmpty()) {
                                    GlassChip(
                                        text = "重置",
                                        selected = false,
                                        onClick = {
                                            onUpdateSettings {
                                                it.copy(
                                                    sourceSelectStrategy = SourceSelectStrategy.NONE,
                                                    versionSortPrefs = emptyMap()
                                                )
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                SettingsCategory.CACHE_BACKUP -> {
                    item {
                        var cacheBytes by remember { mutableLongStateOf(-1L) }
                        val cacheScope = rememberCoroutineScope()
                        androidx.compose.runtime.LaunchedEffect(Unit) {
                            cacheBytes = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                ImageCacheHelper.computeImageCacheSizeBytes(context)
                            }
                        }
                        var confirmPrivateExport by remember { mutableStateOf(false) }
                        var privateFile by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
                        val exportFileLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.CreateDocument("application/json")
                        ) { uri: Uri? ->
                            val full = privateFile
                            privateFile = false
                            if (uri != null) {
                                runCatching {
                                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(onExportJson(full).toByteArray(Charsets.UTF_8)) }
                                        ?: error("无法写入文件")
                                    Toast.makeText(context, "配置已导出为 JSON", Toast.LENGTH_SHORT).show()
                                }.onFailure { Toast.makeText(context, "导出失败: ${it.message}", Toast.LENGTH_LONG).show() }
                            }
                        }
                        val importFileLauncher = rememberLauncherForActivityResult(
                            contract = ActivityResultContracts.OpenDocument()
                        ) { uri: Uri? ->
                            if (uri != null) {
                                runCatching {
                                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                                        ?: error("无法读取文件")
                                    Toast.makeText(context, onImportJson(raw).getOrElse { "导入失败: ${it.message}" }, Toast.LENGTH_LONG).show()
                                }.onFailure { Toast.makeText(context, "导入失败: ${it.message}", Toast.LENGTH_LONG).show() }
                            }
                        }

                        val dlTasks by PrismDownloadManager.tasks.collectAsState()
                        val dlDoneCount = remember(dlTasks) { dlTasks.count { it.status == DownloadStatus.COMPLETED } }
                        val dlActiveCount = remember(dlTasks) {
                            dlTasks.count { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
                        }
                        val dlBytes = remember(dlTasks) { PrismDownloadManager.totalStorageBytes() }

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            SettingsCard("离线下载管理") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { onOpenDownloads() }
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(textPrimary.copy(alpha = 0.08f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Rounded.Downloading,
                                                contentDescription = "离线下载",
                                                tint = textPrimary,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                        Column {
                                            Text("离线下载列表", color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                "已缓存 $dlDoneCount 项 · 进行中 $dlActiveCount 项 · 占用 ${PlaybackDiskCache.formatBytes(dlBytes)}",
                                                color = textSecondary,
                                                fontSize = 11.5.sp
                                            )
                                        }
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text("管理", color = textSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        Icon(
                                            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            contentDescription = null,
                                            tint = textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                            SettingsCard("WebP 图片与首页缓存") {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("当前图片磁盘缓存", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        Text(if (cacheBytes < 0) "统计中…" else ImageCacheHelper.formatBytes(cacheBytes), color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        GlassChip("清图片缓存", true, {
                                            if (cacheBytes >= 0L) {
                                                cacheBytes = -1
                                                cacheScope.launch {
                                                    val (before, after) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                        ImageCacheHelper.clearImageCache(context) to ImageCacheHelper.computeImageCacheSizeBytes(context)
                                                    }
                                                    cacheBytes = after
                                                    Toast.makeText(context, "已清理 ${ImageCacheHelper.formatBytes((before - after).coerceAtLeast(0L))}", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        })
                                        GlassChip("清首页快照", false, {
                                            onClearHomeCache()
                                            Toast.makeText(context, "首页快照缓存已清理", Toast.LENGTH_SHORT).show()
                                        })
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                            SettingDropdownRow(
                                "磁盘缓存上限", "重启后生效", "${settings.imageCacheLimitMb} MB",
                                listOf(200, 250, 300).map { Triple(it, "$it MB", "") }
                            ) { mb -> onUpdateSettings { it.copy(imageCacheLimitMb = mb) } }
                        }

                        SettingsCard("配置备份与恢复 (JSON)") {
                                Text(
                                    "默认仅导出外观、播放和手势偏好。迁移账号或观看记录时，请使用完整备份。",
                                    color = textSecondary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.5.sp
                                )
                                Spacer(Modifier.height(12.dp))
                                SettingSectionLabel("导出备份")
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    GlassChip("导出偏好", true, {
                                        privateFile = false
                                        exportFileLauncher.launch("prism_preferences.json")
                                    })
                                    GlassChip("复制偏好", false, {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val clip = ClipData.newPlainText("prism_preferences", onExportJson(false))
                                        clip.description.extras = android.os.PersistableBundle().apply {
                                            putBoolean("android.content.extra.IS_SENSITIVE", true)
                                        }
                                        cm.setPrimaryClip(clip)
                                        Toast.makeText(context, "已复制偏好设置", Toast.LENGTH_SHORT).show()
                                    })
                                }
                                Spacer(Modifier.height(10.dp))
                                GlassChip("完整备份（含账号）", false, { confirmPrivateExport = true })
                                if (confirmPrivateExport) AlertDialog(
                                    onDismissRequest = { confirmPrivateExport = false },
                                    title = { Text("导出完整备份？") },
                                    text = { Text("文件会明文保存登录令牌、请求头、API 密钥、Cookie 和观看记录。请保存到私人位置，勿上传到公开仓库。") },
                                    confirmButton = {
                                        androidx.compose.material3.TextButton(onClick = {
                                            confirmPrivateExport = false
                                            privateFile = true
                                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                                            exportFileLauncher.launch("prism_private_$stamp.json")
                                        }) { Text("确认导出") }
                                    },
                                    dismissButton = {
                                        androidx.compose.material3.TextButton(onClick = { confirmPrivateExport = false }) { Text("取消") }
                                    }
                                )
                                Spacer(Modifier.height(12.dp))
                                SettingRowDivider()
                                Spacer(Modifier.height(10.dp))
                                SettingSectionLabel("导入备份")
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    GlassChip("导入 JSON 文件", false, {
                                        importFileLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                                    })
                                    GlassChip("从剪贴板导入", false, {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        val clip = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                                        if (clip.isBlank()) Toast.makeText(context, "剪贴板为空", Toast.LENGTH_SHORT).show()
                                        else Toast.makeText(context, onImportJson(clip).getOrElse { "导入失败: ${it.message}" }, Toast.LENGTH_LONG).show()
                                    })
                                }
                            }
                        }
                    }
                }

                SettingsCategory.ABOUT -> {
                    item { AboutPrism(onCheckUpdate) }
                }
                SettingsCategory.DIAGNOSTICS_LAB -> {
                    item {
                        DiagnosticsLabContent(
                            activeEngineType = activeEngineType,
                            enginePreference = settings.enginePreference,
                            renderConfig = renderConfig,
                            capabilities = capabilities,
                            logs = logs,
                            diagnosticLoggingEnabled = settings.diagnosticLoggingEnabled,
                            onToggleDiagnosticLogging = { enabled ->
                                onUpdateSettings { it.copy(diagnosticLoggingEnabled = enabled) }
                                com.prism.player.core.player.PrismDiagLog.setEnabled(
                                    enabled,
                                    deleteExistingWhenDisabled = !enabled
                                )
                                StartupHistory.setEnabled(enabled)
                                if (!enabled) onClearLogs()
                            },
                            onSelectEngine = onSelectEngine,
                            onUpdateRenderConfig = onUpdateRenderConfig,
                            onOpenSource = onOpenSource,
                            onClearLogs = {
                                onClearLogs()
                                com.prism.player.core.player.PrismDiagLog.clear()
                            }
                        )
                    }
                }
            }
        }
        }
        }
    }
}

@Composable
private fun DiagnosticsLabContent(
    activeEngineType: EngineType,
    enginePreference: EnginePreference,
    renderConfig: PlaybackRenderConfig,
    capabilities: EngineCapabilities,
    logs: List<EngineLogLine>,
    diagnosticLoggingEnabled: Boolean,
    onToggleDiagnosticLogging: (Boolean) -> Unit,
    onSelectEngine: (EngineType) -> Unit,
    onUpdateRenderConfig: (PlaybackRenderConfig) -> Unit,
    onOpenSource: (MediaSource) -> Unit,
    onClearLogs: () -> Unit
) {
    val context = LocalContext.current
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    var urlInput by remember { mutableStateOf("") }
    var userAgent by remember { mutableStateOf("") }
    var authorization by remember { mutableStateOf("") }
    var showHeaders by remember { mutableStateOf(false) }

    val localVideoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val name = queryFileName(context, uri).ifBlank { uri.lastPathSegment ?: "local_video" }
            onOpenSource(
                MediaSource(
                    uri = uri.toString(),
                    displayName = name,
                    entryUri = uri.toString(),
                    userAgent = com.prism.player.core.network.PrismUserAgent.resolve(userAgent),
                    authorization = authorization.trim(),
                    isLocalUri = true
                )
            )
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SettingsCard("诊断日志收集") {
            SettingSwitchRow(
                title = "收集诊断日志与起播耗时",
                subtitle = "默认关闭，避免日常观看持续写盘占空间；开启后记录本地日志、起播首帧探测与内核实时日志，关闭时自动清理",
                checked = diagnosticLoggingEnabled,
                onCheckedChange = onToggleDiagnosticLogging
            )
        }

        SettingsCard("起播首帧探测") {
            val startupReports by StartupHistory.reports.collectAsState()
            if (startupReports.isEmpty()) {
                Text(
                    if (!diagnosticLoggingEnabled) {
                        "未开启收集：请先打开上方「收集诊断日志与起播耗时」开关，再播放片源查看分阶段耗时。"
                    } else {
                        "暂无记录：播放任意片源后，这里会显示从点击到首帧的分阶段耗时（最多保留最近 10 次）。"
                    },
                    color = textSecondary,
                    fontSize = 12.sp
                )
            } else {
                startupReports.forEach { report ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        StartupReportFormatter.lines(report).forEach { line ->
                            Text(
                                line,
                                color = textSecondary,
                                fontSize = 10.5.sp,
                                lineHeight = 14.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                GlassChip("清空记录", false, { StartupHistory.clear() })
            }
        }

        SettingsCard("内核能力状态") {
            Text("${capabilities.mpvVersion}  |  ${capabilities.ffmpegVersion}", color = textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CapabilityBadge(
                    label = "立体声防爆音",
                    supported = renderConfig.audioDownmixStereo,
                    falseLabel = "已关闭"
                )
                CapabilityBadge("UDF+MPLS ISO", true)
                CapabilityBadge("gpu-next / placebo", capabilities.supportsGpuNext)
                CapabilityBadge("DV P7→HEVC", true)
            }
        }

        SettingsCard("直链 / STRM / 本地文件验核") {
            val diagDark = LocalIsDarkTheme.current
            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                placeholder = { Text("粘贴 HTTP / HTTPS / OpenList / STRM 直链", fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = prismOutlinedFieldColors(diagDark),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .clickable { showHeaders = !showHeaders }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("自定义 Header (User-Agent / Authorization)", color = textSecondary, fontSize = 12.sp)
                PrismExpandChevronPill(expanded = showHeaders, label = if (showHeaders) "收起" else "展开")
            }
            AnimatedVisibility(
                visible = showHeaders,
                enter = expandVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) + fadeIn(tween(180)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = userAgent, onValueChange = { userAgent = it }, label = { Text("User-Agent", fontSize = 11.sp) }, singleLine = true, shape = RoundedCornerShape(10.dp), colors = prismOutlinedFieldColors(diagDark), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = authorization, onValueChange = { authorization = it }, label = { Text("Authorization", fontSize = 11.sp) }, singleLine = true, shape = RoundedCornerShape(10.dp), colors = prismOutlinedFieldColors(diagDark), modifier = Modifier.fillMaxWidth())
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onBackground)
                        .clickable {
                            val trimmed = urlInput.trim()
                            if (trimmed.isEmpty()) Toast.makeText(context, "请先粘贴播放直链", Toast.LENGTH_SHORT).show()
                            else onOpenSource(
                                MediaSource(
                                    uri = trimmed,
                                    displayName = trimmed.substringAfterLast('/').substringBefore('?').ifBlank { trimmed },
                                    entryUri = trimmed,
                                    userAgent = com.prism.player.core.network.PrismUserAgent.resolve(userAgent),
                                    authorization = authorization.trim(),
                                    isLocalUri = false
                                )
                            )
                        }
                        .padding(vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = MaterialTheme.colorScheme.background, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("播放直链", color = MaterialTheme.colorScheme.background, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { localVideoPicker.launch(arrayOf("*/*")) }
                        .padding(vertical = 11.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.FolderOpen, null, tint = textPrimary, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("选本地文件", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        SettingsCard("实时渲染参数预设") {
            SettingSectionLabel("全局策略：${enginePreference.label.substringBefore("（")} · 当前活跃：${activeEngineType.label}")
            SettingDropdownRow(
                "播放内核", "", activeEngineType.label,
                EngineType.entries.map { Triple(it, it.label, "") }
            ) { onSelectEngine(it) }
            if (activeEngineType == EngineType.MPV) {
                Spacer(Modifier.height(8.dp))
                SettingDropdownRow(
                    "渲染后端", "", renderConfig.voPreset.label,
                    VoPreset.entries.map { Triple(it, it.label, "") }
                ) { onUpdateRenderConfig(renderConfig.copy(voPreset = it)) }
                Spacer(Modifier.height(8.dp))
                SettingDropdownRow(
                    "解码模式", "", renderConfig.hwdecMode.label,
                    HwdecMode.entries.map { Triple(it, it.label, "") }
                ) { onUpdateRenderConfig(renderConfig.copy(hwdecMode = it)) }
                Spacer(Modifier.height(8.dp))
                SettingDropdownRow(
                    "MPV 色调映射", "", renderConfig.toneMappingMode.label,
                    ToneMappingMode.entries.map { Triple(it, it.label, "") }
                ) { onUpdateRenderConfig(renderConfig.copy(toneMappingMode = it)) }
            } else {
                SettingSectionLabel("EXO 使用系统解码，MPV 专属参数请切换内核后调整")
            }
        }

        LogConsoleCard(
            title = "${activeEngineType.label} 实时日志 (${logs.size})",
            logs = logs,
            onCopyAll = { copyLogs(context, logs, capabilities.formattedReport) },
            onClear = onClearLogs
        )

        SettingsCard("libmpv 探测报告") {
            PreferenceGroup("展开查看完整报告") {
                Text(capabilities.formattedReport, color = textSecondary, fontSize = 10.sp, lineHeight = 14.sp, fontFamily = FontFamily.Monospace)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "点击复制完整探测报告",
                    color = textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .clickable {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("prism_probe", capabilities.formattedReport))
                            Toast.makeText(context, "已复制探测报告", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

private fun langLabel(code: String): String = when (code) {
    "chi" -> "中文"
    "eng" -> "英语"
    "jpn" -> "日语"
    "off" -> "关闭"
    else -> "默认"
}

@Composable
private fun DanmakuSourceEditorDialog(
    initial: DanmakuSource?,
    onDismiss: () -> Unit,
    onSave: (DanmakuSource) -> Unit
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: "") }
    var url by remember(initial?.id) { mutableStateOf(initial?.url ?: "") }
    val textPrimary = MaterialTheme.colorScheme.onBackground
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                if (initial == null) "添加弹幕源" else "编辑弹幕源",
                color = textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val dlgDark = LocalIsDarkTheme.current
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("源名称（如 弹弹Play / 自建源1）", fontSize = 11.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = prismOutlinedFieldColors(dlgDark),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("接口地址（https://...，兼容 /api/v2/match）", fontSize = 11.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = prismOutlinedFieldColors(dlgDark),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            GlassChip(
                text = "保存",
                selected = url.isNotBlank(),
                onClick = {
                    if (url.isNotBlank()) {
                        onSave(
                            DanmakuSource(
                                id = initial?.id ?: java.util.UUID.randomUUID().toString(),
                                name = name.trim().ifBlank { "弹幕源" },
                                url = url.trim().trimEnd('/'),
                                enabled = initial?.enabled ?: true
                            )
                        )
                    }
                }
            )
        },
        dismissButton = {
            GlassChip(text = "取消", selected = false, onClick = onDismiss)
        }
    )
}

@Composable
private fun prismOutlinedFieldColors(isDark: Boolean) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = (if (isDark) Color.White else Color(0xFF18181B)).copy(alpha = 0.56f),
    unfocusedBorderColor = (if (isDark) Color.White else Color(0xFF18181B)).copy(alpha = 0.14f),
    focusedLabelColor = (if (isDark) Color.White else Color(0xFF18181B)).copy(alpha = 0.80f),
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    cursorColor = if (isDark) Color.White else Color(0xFF18181B)
)

@Composable
internal fun PrismExpandChevronPill(
    expanded: Boolean,
    label: String? = null,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val rot by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 440f),
        label = "prismExpandChevron"
    )
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f))
            .border(
                0.5.dp,
                if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
                CircleShape
            )
            .padding(
                start = if (!label.isNullOrBlank()) 9.dp else 5.dp,
                end = 5.dp,
                top = 3.dp,
                bottom = 3.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                color = textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
        Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = if (expanded) "收起" else "展开",
            tint = textSecondary,
            modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = rot }
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    val isDark = LocalIsDarkTheme.current
    val isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS
    val frosted = when {
        isPureGlass && isDark -> Color(0xFF101625).copy(alpha = 0.42f)
        isPureGlass -> Color.White.copy(alpha = 0.44f)
        isDark -> Color(0xFF101625).copy(alpha = 0.56f)
        else -> Color.White.copy(alpha = 0.62f)
    }
    val rimBrush = remember(isDark, isPureGlass) {
        com.prism.player.ui.components.prismGlassRimBrush(
            isDark = isDark,
            isPureGlass = isPureGlass,
            topLeftAlpha = if (isDark) 0.24f else 0.30f
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(frosted)
            .border(0.6.dp, rimBrush, RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(text = title, color = MaterialTheme.colorScheme.onBackground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun SettingSectionLabel(text: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 12.sp,
        modifier = Modifier.padding(bottom = 7.dp)
    )
}

@Composable
private fun <T> SettingDropdownRow(
    title: String,
    subtitle: String,
    selectedLabel: String,
    options: List<Triple<T, String, String>>,
    onSelect: (T) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable { expanded = true }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(text = title, color = textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) {
                Text(text = subtitle, color = textSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
        Box {
            val isDark = LocalIsDarkTheme.current
            val ddChevronRot by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 440f),
                label = "settingDropdownChevron"
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.055f))
                    .border(
                        0.5.dp,
                        if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f),
                        CircleShape
                    )
                    .padding(start = 11.dp, end = 7.dp, top = 5.dp, bottom = 5.dp)
            ) {
                Text(
                    modifier = Modifier.widthIn(max = 128.dp),
                    overflow = TextOverflow.Ellipsis,
                    text = selectedLabel,
                    color = textPrimary.copy(alpha = 0.88f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2
                )
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    null,
                    tint = textSecondary.copy(alpha = 0.82f),
                    modifier = Modifier.size(16.dp).graphicsLayer { rotationZ = ddChevronRot }
                )
            }
            com.prism.player.ui.components.LiquidGlassAnchoredMenuPopup(
                expanded, { expanded = false }, alignment = Alignment.TopEnd,
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f,0f),
                backdrop = com.prism.player.ui.components.LocalChipBackground.current, width = 260.dp
            ) {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    options.forEach { (value, label, desc) ->
                        val select = { expanded = false; onSelect(value) }
                        Column(Modifier.fillMaxWidth().then(if (options.size <= 4) Modifier.liquidMenuRow(select) else Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = select))
                            .padding(horizontal = 16.dp, vertical = 11.dp)) {
                            Text(label + if (label == selectedLabel) "  ✓" else "", color = textPrimary,
                                fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            if (desc.isNotBlank()) Text(desc, color = textSecondary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingRowDivider() {
    val isDark = LocalIsDarkTheme.current
    HorizontalDivider(
        color = if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.05f),
        modifier = Modifier.padding(vertical = 2.dp)
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(24.dp))
            .toggleable(value = checked, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) Text(text = subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, lineHeight = 17.sp)
        }
        PrismMinimalSwitch(
            checked = checked,
            onCheckedChange = null,
            darkSurface = LocalIsDarkTheme.current
        )
    }
}

@Composable
internal fun PrismMinimalSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    darkSurface: Boolean = LocalIsDarkTheme.current
) {
    val position by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.80f, stiffness = 560f),
        label = "prismMinimalToggle"
    )
    val t = position.coerceIn(0f, 1f)
    val offTrack = if (darkSurface) Color.White.copy(alpha = 0.22f) else Color(0xFFE7E8EC)
    val onTrack = if (darkSurface) Color(0xFFF4F5F7) else Color(0xFF0E0E10)
    val thumbColor = if (darkSurface) {
        androidx.compose.ui.graphics.lerp(Color.White, Color(0xFF121318), t)
    } else {
        Color.White
    }
    val clickMod = if (onCheckedChange != null) {
        Modifier.toggleable(
            value = checked,
            role = androidx.compose.ui.semantics.Role.Switch,
            onValueChange = onCheckedChange
        )
    } else Modifier
    Box(
        modifier = Modifier
            .size(50.dp, 28.dp)
            .clip(CircleShape)
            .background(androidx.compose.ui.graphics.lerp(offTrack, onTrack, t))
            .then(clickMod)
            .padding(2.5.dp)
    ) {
        Box(
            modifier = Modifier
                .offset { androidx.compose.ui.unit.IntOffset((22f * position).dp.roundToPx(), 0) }
                .size(23.dp)
                .shadow(2.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.18f), spotColor = Color.Black.copy(alpha = 0.18f))
                .background(thumbColor, CircleShape)
        )
    }
}

@Composable
private fun SettingSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    initiallyExpanded: Boolean = false,
    onValueChange: (Float) -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    var expanded by androidx.compose.runtime.saveable.rememberSaveable(label) { mutableStateOf(initiallyExpanded) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable { expanded = !expanded }
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, Modifier.weight(1f), fontSize = 14.sp, color = MaterialTheme.colorScheme.onBackground)
            PrismExpandChevronPill(expanded = expanded, label = valueText)
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
        ) {
            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = range,
                modifier = Modifier.height(40.dp),
                colors = androidx.compose.material3.SliderDefaults.colors(
                    thumbColor = if (isDark) Color.White else Color(0xFF111216),
                    activeTrackColor = if (isDark) Color.White else Color(0xFF111216),
                    inactiveTrackColor = if (isDark) Color.White.copy(alpha = 0.20f) else Color(0xFFE2E3E8),
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent
                )
            )
        }
    }
}

@Composable
private fun PreferenceGroup(label: String, content: @Composable () -> Unit) {
    var open by androidx.compose.runtime.saveable.rememberSaveable(label) { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable { open = !open }
            .padding(horizontal = 8.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), fontWeight = FontWeight.Medium, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
        PrismExpandChevronPill(expanded = open, label = if (open) "收起" else "展开")
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = open,
        enter = expandVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) { content() }
    }
}

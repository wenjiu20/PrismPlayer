package com.prism.player.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.graphics.graphicsLayer
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import android.widget.Toast
import com.prism.player.ui.components.LiquidGlassAnchoredMenuPopup
import com.prism.player.ui.components.LiquidGlassCircleButton
import com.prism.player.ui.components.liquidMenuRow
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prism.player.core.server.MediaServerConfig
import com.prism.player.core.server.ServerProtocol
import com.prism.player.ui.components.glassSource
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.prism.player.ui.components.GlassChip
import com.prism.player.ui.components.HorizontalPushHost
import com.prism.player.ui.components.LiquidGlassSurface
import com.prism.player.ui.components.prismGlassRimBrush
import com.prism.player.ui.components.repaintBoundary
import com.prism.player.ui.theme.AmbientDiffusionBackground
import com.prism.player.ui.theme.AmbientPalette
import com.prism.player.ui.theme.LocalIsDarkTheme
import com.prism.player.ui.theme.LocalVisualStyle
import com.prism.player.ui.theme.PrismColors
import com.prism.player.ui.theme.VisualStyle
import kotlinx.coroutines.launch
import com.prism.player.ui.theme.LocalGlobalAmbientPalette

private enum class ServerFilter(val label: String) {
    ALL("全部"),
    EMBY("Emby"),
    JELLYFIN("Jellyfin"),
    FEINIU("飞牛")
}

private enum class ServerSortMode(val label: String) {
    DEFAULT("默认排序"),
    NAME("按名称"),
    LATENCY("按延迟"),
    ITEMS("按影片数")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResourceLibraryScreen(
    openAddOnEntry: Boolean = false,
    onAddRequestConsumed: () -> Unit = {},
    servers: List<MediaServerConfig>,
    activeServer: MediaServerConfig?,
    isServerLoading: Boolean,
    serverStatusMessage: String?,
    transitionDurationMs: Int = 380,
    onEditorOpenChanged: (Boolean) -> Unit = {},
    onSelectServer: (String) -> Unit,
    onAddServer: (baseUrl: String, protocol: ServerProtocol, name: String, username: String, password: String, backups: List<String>, auto: Boolean, remark: String, icon: String, onDone: (Boolean) -> Unit) -> Unit,
    onVerifyEdit: suspend (MediaServerConfig, String) -> MediaServerConfig,
    onUpdateServer: (MediaServerConfig, Boolean) -> Unit = { _, _ -> },
    onRemoveServer: (String) -> Unit,
    onPinServer: (String) -> Unit = {},
    onTestServerLine: suspend (String, ServerProtocol) -> Result<Long>,
    onTestServerConnection: suspend (MediaServerConfig) -> Pair<Boolean, String> = { srv ->
        onTestServerLine(srv.effectiveBaseUrl(), srv.protocol).fold(
            onSuccess = { ms -> true to "${srv.displayName} 连接正常（${ms}ms）" },
            onFailure = { err -> false to "连接失败：${err.message}" }
        )
    },
    onSwitchNextLine: (MediaServerConfig) -> Unit = {},
    onRefreshServers: () -> Unit,
    onRefreshServersWithSummary: (suspend () -> Pair<Int, Int>)? = null,
    onOpenDiagnosticsLab: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isDark = LocalIsDarkTheme.current
    var filter by remember { mutableStateOf(ServerFilter.ALL) }
    var sortMode by remember { mutableStateOf(ServerSortMode.DEFAULT) }
    var showAddServerDialog by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(openAddOnEntry) {
        if (openAddOnEntry) {
            showAddServerDialog = true
            onAddRequestConsumed()
        }
    }
    var showMoreMenu by remember { mutableStateOf(false) }
    var serverPendingDelete by remember { mutableStateOf<MediaServerConfig?>(null) }
    var serverPendingEdit by remember { mutableStateOf<MediaServerConfig?>(null) }
    var isRefreshingPings by remember { mutableStateOf(false) }

    val triggerSpeedTestRefresh: () -> Unit = {
        if (!isRefreshingPings) {
            Toast.makeText(context, "正在测速刷新服务器…", Toast.LENGTH_SHORT).show()
            isRefreshingPings = true
            scope.launch {
                var ok = 0
                var total = servers.size
                try {
                    if (onRefreshServersWithSummary != null) {
                        val res = onRefreshServersWithSummary()
                        ok = res.first
                        total = res.second
                    } else {
                        onRefreshServers()
                        ok = total
                    }
                } finally {
                    isRefreshingPings = false
                    Toast.makeText(context, "测速完成：$ok/$total 个服务器可用", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LaunchedEffect(serverPendingEdit != null) {
        onEditorOpenChanged(serverPendingEdit != null)
    }
    DisposableEffect(Unit) {
        onDispose { onEditorOpenChanged(false) }
    }

    val isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS
    val cardSurface = when {
        isPureGlass && isDark -> Color(0xFF101625).copy(alpha = 0.42f)
        isPureGlass -> Color.White.copy(alpha = 0.44f)
        isDark -> Color(0xFF101625).copy(alpha = 0.56f)
        else -> Color.White.copy(alpha = 0.60f)
    }
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val cardRimBrush = remember(isDark, isPureGlass) {
        prismGlassRimBrush(isDark = isDark, isPureGlass = isPureGlass, topLeftAlpha = if (isDark) 0.24f else 0.26f)
    }
    val resBgBackdrop = rememberLayerBackdrop()

    val filteredServers = remember(servers, filter, sortMode) {
        val base = when (filter) {
            ServerFilter.ALL -> servers
            ServerFilter.EMBY -> servers.filter { it.protocol == ServerProtocol.EMBY }
            ServerFilter.JELLYFIN -> servers.filter { it.protocol == ServerProtocol.JELLYFIN }
            ServerFilter.FEINIU -> servers.filter { it.protocol == ServerProtocol.FEINIU }
        }
        when (sortMode) {
            ServerSortMode.DEFAULT -> base
            ServerSortMode.NAME -> base.sortedBy { it.displayName.lowercase() }
            ServerSortMode.LATENCY -> base.sortedBy { if (it.lastPingMs > 0) it.lastPingMs else Long.MAX_VALUE }
            ServerSortMode.ITEMS -> base.sortedByDescending { it.movieCount + it.seriesCount }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 独立背景采样层（绝不包裹 LazyColumn）
        val resBg = MaterialTheme.colorScheme.background
        Box(modifier = Modifier.fillMaxSize().glassSource(resBgBackdrop)) {
            AmbientDiffusionBackground(
                palette = LocalGlobalAmbientPalette.current ?: if (isDark) AmbientPalette.DefaultDark else AmbientPalette.DefaultLight,
                isDark = isDark
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(resBg.copy(alpha = .18f), resBg.copy(alpha = .52f), resBg.copy(alpha = .84f))
                    )
                )
            )
        }
        val directory = remember { com.prism.player.ui.components.PushParent() }
        Box(Modifier.fillMaxSize().then(directory.modifier)) {
        val adaptive = com.prism.player.ui.theme.rememberPrismAdaptiveInfo()
        val fontScale = androidx.compose.ui.platform.LocalDensity.current.fontScale
        val cellWidth = if (adaptive.isTabletActive) 208.dp else 156.dp
        LazyVerticalGrid(
            columns = GridCells.Adaptive(cellWidth * fontScale.coerceIn(1f, 1.5f)),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("媒体库", color = textPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("已添加 ${servers.size} 个媒体服务器", color = textSecondary, fontSize = 12.sp)
                            if (isRefreshingPings) {
                                Text("· 测速中…", color = textPrimary.copy(alpha = 0.78f), fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                    LiquidGlassSurface(
                        backdrop = resBgBackdrop,
                        shape = CircleShape,
                        tintColor = null,
                        blurRadius = 12.dp,
                        refractionHeight = 8.dp,
                        refractionAmount = 14.dp,
                        borderWidth = 0.55.dp,
                        borderAlpha = 0.28f
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        IconButton(onClick = { showAddServerDialog = true }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Rounded.Add, contentDescription = "添加服务器", tint = textPrimary, modifier = Modifier.size(20.dp))
                        }
                        val refreshSpin = rememberInfiniteTransition(label = "resRefreshSpin")
                        val refreshAngle by refreshSpin.animateFloat(
                            initialValue = 0f,
                            targetValue = 360f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 900, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "resRefreshAngle"
                        )
                        IconButton(
                            onClick = triggerSpeedTestRefresh,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = "测速刷新",
                                tint = textPrimary,
                                modifier = Modifier
                                    .size(19.dp)
                                    .graphicsLayer { rotationZ = if (isRefreshingPings) refreshAngle else 0f }
                            )
                        }
                        Box {
                            IconButton(onClick = { showMoreMenu = true }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "更多", tint = textPrimary, modifier = Modifier.size(19.dp))
                            }
                            LiquidGlassAnchoredMenuPopup(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false },
                                alignment = Alignment.TopEnd,
                                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.92f, 0f),
                                backdrop = resBgBackdrop,
                                width = 196.dp
                            ) {
                                Text(
                                    "排序方式",
                                    color = textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                                ServerSortMode.entries.forEach { mode ->
                                    val selected = sortMode == mode
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .liquidMenuRow {
                                                sortMode = mode
                                                showMoreMenu = false
                                            }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            mode.label,
                                            color = textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                        if (selected) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = textPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                                HorizontalDivider(
                                    color = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidMenuRow {
                                            showMoreMenu = false
                                            triggerSpeedTestRefresh()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("全部服务器测速", color = textPrimary, fontSize = 13.5.sp)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .liquidMenuRow {
                                            showMoreMenu = false
                                            onOpenDiagnosticsLab()
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("诊断与实验室", color = textPrimary, fontSize = 13.5.sp)
                                }
                            }
                        }
                    }
                    }
                }
            }

            // Protocol filter pills
            item(key = "filters", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ServerFilter.entries.forEach { f ->
                        GlassChip(
                            text = when (f) {
                                ServerFilter.ALL -> "全部 (${servers.size})"
                                ServerFilter.EMBY -> "Emby (${servers.count { it.protocol == ServerProtocol.EMBY }})"
                                ServerFilter.JELLYFIN -> "Jellyfin (${servers.count { it.protocol == ServerProtocol.JELLYFIN }})"
                                ServerFilter.FEINIU -> "飞牛 (${servers.count { it.protocol == ServerProtocol.FEINIU }})"
                            },
                            selected = filter == f,
                            onClick = { filter = f }
                        )
                    }
                }
            }

            // 2-Column Server Grid
            if (filteredServers.isEmpty()) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(cardSurface)
                            .border(0.55.dp, cardRimBrush, RoundedCornerShape(22.dp))
                            .clickable { showAddServerDialog = true }
                            .padding(vertical = 42.dp, horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(textPrimary.copy(alpha = 0.08f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = textPrimary, modifier = Modifier.size(28.dp))
                        }
                        Text(
                            text = if (servers.isEmpty()) "尚未添加媒体服务器" else "当前筛选下暂无服务器",
                            color = textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text("点击添加 Emby 或 Jellyfin 服务器，自动同步海报墙", color = textSecondary, fontSize = 12.sp)
                    }
                }
            } else {
                items(filteredServers, key = { "server_${it.id}" }, contentType = { "server" }) { s ->
                    val isEmby = s.protocol == ServerProtocol.EMBY
                    val glowColor = if (isEmby) Color(0xFF22C55E) else Color(0xFF6366F1)
                    val selected = s.id == activeServer?.id
                    val responseMs = s.lastPingMs
                    val statusDot = when {
                        responseMs in 1..250 -> PrismColors.Success
                        responseMs > 250 -> PrismColors.Warning
                        else -> Color(0xFF94A3B8)
                    }
                    val lineCount = s.allLines().count { it.isNotEmpty() }
                    AmbientServerCard(
                        backdrop = resBgBackdrop,
                        server = s,
                        title = if (s.accessToken.isBlank()) "登录失效 · ${s.displayName}" else s.displayName,
                        statusDotColor = statusDot,
                        responseMs = responseMs,
                        icon = if (isEmby) Icons.Rounded.SmartDisplay else Icons.Rounded.Dns,
                        glowColor = glowColor,
                        isSelected = selected,
                        hasMultipleLines = lineCount > 1,
                        onClick = { if (s.accessToken.isBlank()) serverPendingEdit = s else onSelectServer(s.id) },
                        onEdit = { serverPendingEdit = s },
                        onTestConnection = {
                            scope.launch {
                                val (_, msg) = onTestServerConnection(s)
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        onSwitchNextLine = {
                            onSwitchNextLine(s)
                            val nextIdx = (s.nextValidLineIndex() ?: s.activeLineIndex) + 1
                            Toast.makeText(context, "已切换至线路 $nextIdx", Toast.LENGTH_SHORT).show()
                        },
                        onPin = {
                            onPinServer(s.id)
                            Toast.makeText(context, "已置顶「${s.name}」", Toast.LENGTH_SHORT).show()
                        },
                        onDelete = { serverPendingDelete = s },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // 独立全屏二级服务器编辑页（水平推入，自动隐藏底栏）
        }
        HorizontalPushHost(
            parent = directory,
            visible = serverPendingEdit != null,
            durationMs = transitionDurationMs,
            onDismissFinished = { serverPendingEdit = null }
        ) { requestClose ->
            serverPendingEdit?.let { target ->
                ServerEditorSubPage(
                    server = target,
                    onVerifyEdit = onVerifyEdit,
                    onTestLine = onTestServerLine,
                    onSave = { updated, verified ->
                        onUpdateServer(updated, verified)
                        Toast.makeText(context, "服务器配置已保存", Toast.LENGTH_SHORT).show()
                        requestClose()
                    },
                    onBack = requestClose
                )
            }
        }
    }

    if (showAddServerDialog) {
        var protocol by remember { mutableStateOf(ServerProtocol.JELLYFIN) }
        var name by remember { mutableStateOf("") }
        val address = remember { ServerAddress("") }
        var newIcon by remember { mutableStateOf("") }
        val serverUrl = address.url
        var remark by remember { mutableStateOf("") }
        var manage by remember { mutableStateOf(false) }
        var username by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        var picked by remember { mutableStateOf(false) }
        var auto by remember { mutableStateOf(true) }
        var latency by remember { mutableStateOf("") }
        val backups = remember { mutableStateListOf<String>() }
        if (!picked) {
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            ModalBottomSheet(
                onDismissRequest = { showAddServerDialog = false },
                sheetState = sheetState,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                containerColor = if (isDark) Color(0xFF121722) else Color(0xFFF3F6FB),
                contentColor = textPrimary
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("添加媒体服务器", color = textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                        Text("选择要连接的媒体服务器类型", color = textSecondary, fontSize = 12.5.sp)
                    }
                    Spacer(Modifier.height(2.dp))
                    ServerProtocol.entries.forEach { p ->
                        val isEmby = p == ServerProtocol.EMBY
                        val isFeiniu = p == ServerProtocol.FEINIU
                        val accent = when (p) {
                            ServerProtocol.EMBY -> Color(0xFF22C55E)
                            ServerProtocol.FEINIU -> Color(0xFF2563EB)
                            ServerProtocol.JELLYFIN -> Color(0xFF6366F1)
                        }
                        val desc = when (p) {
                            ServerProtocol.EMBY -> "多线路 · 跨服聚合 · 进度同步"
                            ServerProtocol.FEINIU -> "fnOS 私有云 · 默认端口 5666"
                            ServerProtocol.JELLYFIN -> "开源媒体服务器，支持直连与硬解播放"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.88f))
                                .border(
                                    0.7.dp,
                                    if (isDark) Color.White.copy(alpha = 0.12f) else Color(0xFF1E293B).copy(alpha = 0.08f),
                                    RoundedCornerShape(18.dp)
                                )
                                .clickable { protocol = p; picked = true }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accent.copy(alpha = if (isDark) 0.22f else 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isEmby) Icons.Rounded.SmartDisplay else Icons.Rounded.Dns,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(p.label, color = textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                                Text(desc, color = textSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = textSecondary.copy(alpha = 0.75f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        } else {
            val isPureGlassDlg = LocalVisualStyle.current == VisualStyle.PURE_GLASS
            val dlgRim = remember(isDark, isPureGlassDlg) {
                prismGlassRimBrush(isDark = isDark, isPureGlass = isPureGlassDlg, topLeftAlpha = if (isDark) 0.30f else 0.36f)
            }
            val dlgCardBg = when {
                isPureGlassDlg && isDark -> Color(0xFF111827).copy(alpha = 0.78f)
                isPureGlassDlg -> Color(0xFFF6F8FC).copy(alpha = 0.88f)
                isDark -> Color(0xFF131926).copy(alpha = 0.94f)
                else -> Color(0xFFF7F9FC).copy(alpha = 0.96f)
            }
            val dlgBackdrop = rememberLayerBackdrop()
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { showAddServerDialog = false },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.94f)
                        .clip(RoundedCornerShape(28.dp))
                        .border(0.7.dp, dlgRim, RoundedCornerShape(28.dp))
                ) {
                    Box(modifier = Modifier.matchParentSize().glassSource(dlgBackdrop)) {
                        Box(modifier = Modifier.fillMaxSize().background(dlgCardBg))
                    }
                    androidx.compose.runtime.CompositionLocalProvider(
                        com.prism.player.ui.components.LocalChipBackground provides dlgBackdrop
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "添加 ${protocol.label}",
                                    color = textPrimary,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                LiquidGlassCircleButton(
                                    onClick = { showAddServerDialog = false },
                                    backdrop = dlgBackdrop,
                                    size = 34.dp
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "关闭",
                                        tint = textPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 460.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RoundedServerField(value = name, onValueChange = { name = it }, label = { Text("资源名称（留空自动获取）", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                ServerIconPicker(newIcon) { newIcon = it }
                                AddressFields(address)
                                LaunchedEffect(serverUrl) { latency = "" }
                                RoundedServerField(value = username, onValueChange = { username = it }, label = { Text("用户名", fontSize = 11.sp) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                PasswordField(password, false) { password = it }
                                NoteField(remark) { remark = it }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    GlassChip(
                                        text = if (latency.isNotBlank()) "测试主线路 · $latency" else "测试主线路",
                                        selected = latency.endsWith("ms"),
                                        onClick = {
                                            if (serverUrl.isNotBlank()) {
                                                scope.launch {
                                                    val url = serverUrl
                                                    latency = "测速中…"
                                                    val result = onTestServerLine(url.trim(), protocol)
                                                    if (url == address.url) latency = result.fold({ "$it ms" }, { "连接失败" })
                                                }
                                            }
                                        }
                                    )
                                    if (latency.endsWith("ms")) {
                                        Text(latency, color = PrismColors.Success, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (isDark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f))
                                        .clickable { manage = !manage }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("线路管理 · ${1 + backups.size} 条", color = textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                    PrismExpandChevronPill(expanded = manage, label = if (manage) "收起" else "展开")
                                }
                                AnimatedVisibility(
                                    visible = manage,
                                    enter = expandVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) + fadeIn(tween(180)),
                                    exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        backups.forEachIndexed { i, line ->
                                            RoundedServerField(line, { backups[i] = it }, singleLine = true,
                                                label = { Text("备用线路 ${i+1}") }, trailingIcon = {
                                                    IconButton({ backups.removeAt(i) }) { Icon(Icons.Rounded.DeleteOutline, "删除") }
                                                })
                                        }
                                        GlassChip(text = "+ 添加备用线路", selected = false, onClick = { backups.add("") })
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.03f))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("故障时自动切换", color = textPrimary, fontSize = 13.5.sp, modifier = Modifier.weight(1f))
                                    PrismMinimalSwitch(auto, { auto = it }, darkSurface = isDark)
                                }
                                if (!serverStatusMessage.isNullOrBlank()) {
                                    Text(serverStatusMessage, color = PrismColors.Danger, fontSize = 11.5.sp)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                GlassChip(
                                    text = "取消",
                                    selected = false,
                                    onClick = { showAddServerDialog = false }
                                )
                                val canSubmit = !isServerLoading && serverUrl.isNotBlank() && username.isNotBlank()
                                GlassChip(
                                    text = if (isServerLoading) "连接中..." else "登录并保存",
                                    selected = canSubmit,
                                    onClick = {
                                        if (canSubmit) {
                                            onAddServer(
                                                serverUrl,
                                                protocol,
                                                name,
                                                username,
                                                password,
                                                backups.map { it.trim() }.filter { it.isNotBlank() }.distinct(),
                                                auto,
                                                remark,
                                                newIcon
                                            ) { ok ->
                                                if (ok) {
                                                    showAddServerDialog = false
                                                    Toast.makeText(context, "服务器已连接", Toast.LENGTH_SHORT).show()
                                                }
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
    }

    serverPendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { serverPendingDelete = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("移除服务器", color = textPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
            text = { Text("确定移除「${target.name}」的本地登录信息吗？", color = textSecondary, fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = {
                    onRemoveServer(target.id)
                    serverPendingDelete = null
                }) { Text("移除", color = PrismColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { serverPendingDelete = null }, colors = ButtonDefaults.textButtonColors(contentColor = textSecondary)) { Text("取消") } }
        )
    }
}

@Composable
internal fun ServerEditorSubPage(
    server: MediaServerConfig,
    onVerifyEdit: suspend (MediaServerConfig, String) -> MediaServerConfig,
    onTestLine: suspend (String, ServerProtocol) -> Result<Long>,
    onSave: (MediaServerConfig, Boolean) -> Unit,
    onBack: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val scope = rememberCoroutineScope()
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val cardBorder = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.06f)
    val cardBg = if (isDark) Color(0xFF101625).copy(alpha = 0.86f) else Color.White.copy(alpha = 0.86f)

    var editName by remember(server.id) { mutableStateOf(server.name) }
    var iconUrl by remember(server.id) { mutableStateOf(server.serverIcon) }
    var editProtocol by remember(server.id) { mutableStateOf(server.protocol) }
    val address = remember(server.id) { ServerAddress(com.prism.player.core.server.normalizeServerBaseUrl(server.baseUrl)) }
    val primaryUrl = address.url
    var remark by remember(server.id) { mutableStateOf(server.remark) }
    var username by remember(server.id) { mutableStateOf(server.username) }
    var password by remember(server.id) { mutableStateOf("") }
    var saving by remember(server.id) { mutableStateOf(false) }
    val context = LocalContext.current
    val canSave = !saving && primaryUrl.isNotBlank() && username.isNotBlank()
    val backupUrls = remember(server.id) {
        mutableStateListOf<String>().apply { addAll(server.backupUrls) }
    }
    var linesOpen by remember(server.id) { mutableStateOf(false) }
    var auto by remember(server.id) { mutableStateOf(server.autoFailover) }
    var activeLineIndex by remember(server.id) { mutableIntStateOf(server.activeLineIndex) }
    var lineTestStatus by remember(server.id) { mutableStateOf<Map<Int, String>>(emptyMap()) }

    var strmEnabled by remember(server.id) { mutableStateOf(server.strmRewriteEnabled) }
    var strmFrom by remember(server.id) { mutableStateOf(server.strmRewriteFrom) }
    var strmTo by remember(server.id) { mutableStateOf(server.strmRewriteTo) }
    var strmSkipProbe by remember(server.id) { mutableStateOf(server.strmSkipPlaybackInfo) }
    var customUa by remember(server.id) { mutableStateOf(server.customUserAgent) }
    var customHeadersText by remember(server.id) { mutableStateOf(server.customHttpHeaders) }
    var headersOpen by remember(server.id) { mutableStateOf(server.customHttpHeaders.isNotBlank()) }
    var follow302 by remember(server.id) { mutableStateOf(server.follow302) }

    val runLineTest: (Int, String) -> Unit = { idx, url ->
        if (url.isNotBlank()) {
            lineTestStatus = lineTestStatus + (idx to "测速中...")
            scope.launch {
                val normalized = com.prism.player.core.server.normalizeServerBaseUrl(url, primaryUrl.substringBefore("://"))
                if (normalized.isBlank()) {
                    lineTestStatus = lineTestStatus + (idx to "✗ 线路地址无效")
                    return@launch
                }
                val res = onTestLine(normalized, editProtocol)
                val msg = res.fold(
                    onSuccess = { ms -> "✓ ${ms}ms" },
                    onFailure = { err -> "✗ ${err.message?.take(24) ?: "失败"}" }
                )
                lineTestStatus = lineTestStatus + (idx to msg)
            }
        }
    }

    val editorBackground = rememberLayerBackdrop()
    Box(modifier = Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().glassSource(editorBackground)) {
            AmbientDiffusionBackground(
                palette = LocalGlobalAmbientPalette.current ?: if (isDark) AmbientPalette.DefaultDark else AmbientPalette.DefaultLight,
                isDark = isDark
            )
        }
        androidx.compose.runtime.CompositionLocalProvider(com.prism.player.ui.components.LocalChipBackground provides editorBackground) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LiquidGlassCircleButton(
                    onClick = onBack,
                    backdrop = editorBackground,
                    size = 44.dp
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = textPrimary, modifier = Modifier.size(21.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("编辑与线路", color = textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        editName.ifBlank { server.displayName },
                        color = textSecondary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box(
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clip(CircleShape)
                        .background(textPrimary.copy(alpha = if (isDark) 0.14f else 0.08f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = editProtocol.name,
                        color = textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 顶部服务器概览铭牌卡
                item {
                    val isPureGlassEditor = LocalVisualStyle.current == VisualStyle.PURE_GLASS
                    val headerRim = remember(isDark, isPureGlassEditor) {
                        prismGlassRimBrush(isDark = isDark, isPureGlass = isPureGlassEditor, topLeftAlpha = if (isDark) 0.26f else 0.30f)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(if (isDark) Color(0xFF101625).copy(alpha = 0.56f) else Color.White.copy(alpha = 0.66f))
                            .border(0.6.dp, headerRim, RoundedCornerShape(22.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PrismServerAvatar(
                            server = server,
                            size = 46.dp,
                            customIconOverride = iconUrl.takeIf { it.isNotBlank() }
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = editName.ifBlank { server.displayName },
                                color = textPrimary,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = primaryUrl.ifBlank { "请填写服务器地址" },
                                color = textSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (activeLineIndex == 0) PrismColors.Success.copy(alpha = 0.15f)
                                    else textPrimary.copy(alpha = 0.10f)
                                )
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (activeLineIndex == 0) "主线路" else "备用 $activeLineIndex",
                                color = if (activeLineIndex == 0) PrismColors.Success else textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                item {
                    EditorSectionCard("基本信息与连接", cardBg, cardBorder) {
                        RoundedServerField(editName, { editName = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("资源名称") })
                        ServerIconPicker(iconUrl) { iconUrl = it }
                        AddressFields(address)
                    }
                }

                item {
                    EditorSectionCard("账号与备注", cardBg, cardBorder) {
                        RoundedServerField(username, { username = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("用户名") })
                        PasswordField(password, true) { password = it }
                        NoteField(remark) { remark = it }
                    }
                }

                // 分组 1：连接与多线路
                item {
                    EditorSectionCard("多线路与容灾切换", cardBg, cardBorder) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isDark) Color.White.copy(alpha = 0.05f) else Color.Black.copy(alpha = 0.035f))
                                .clickable { linesOpen = !linesOpen }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    if (activeLineIndex == 0) "当前使用：主线路" else "当前使用：备用线路 $activeLineIndex",
                                    color = textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "共配置 ${1 + backupUrls.size} 条可用线路，点击展开测速与管理",
                                    color = textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            PrismExpandChevronPill(expanded = linesOpen, label = if (linesOpen) "收起" else "管理")
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.025f))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text("故障时自动切换", color = textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    if (backupUrls.isEmpty()) "添加备用线路后，主线路失联时将自动切换"
                                    else "当前线路连接失败或超时时，自动切至健康备用线路",
                                    color = textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            PrismMinimalSwitch(
                                checked = auto,
                                onCheckedChange = { auto = it },
                                darkSurface = isDark
                            )
                        }
                        AnimatedVisibility(
                            visible = linesOpen,
                            enter = expandVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
                        ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(textPrimary.copy(alpha = 0.08f))
                                    .clickable { runLineTest(0, primaryUrl); backupUrls.forEachIndexed { i, url -> runLineTest(i + 1, url) } }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Speed, null, tint = textPrimary, modifier = Modifier.size(15.dp))
                                Text("全部重新测速", color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("主线路地址", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                lineTestStatus[0]?.let { st ->
                                    Text(
                                        st,
                                        color = if (st.startsWith("✓")) PrismColors.Success else if (st.startsWith("✗")) PrismColors.Danger else textSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                GlassChip(
                                    text = if (activeLineIndex == 0) "当前使用" else "设为当前",
                                    selected = activeLineIndex == 0,
                                    onClick = { activeLineIndex = 0 }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(primaryUrl.ifBlank { "请检查地址和端口" }, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            IconButton(
                                onClick = { runLineTest(0, primaryUrl) },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(textPrimary.copy(alpha = 0.08f))
                            ) {
                                Icon(Icons.Rounded.Speed, "测试连接", tint = textPrimary, modifier = Modifier.size(20.dp))
                            }
                        }

                        if (backupUrls.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = cardBorder)
                            Spacer(Modifier.height(8.dp))
                            Text("备用线路", color = textSecondary, fontSize = 11.5.sp)
                            Spacer(Modifier.height(6.dp))
                            backupUrls.forEachIndexed { idx, lineUrl ->
                                val lineIdx = idx + 1
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("备用线路 $lineIdx", color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            lineTestStatus[lineIdx]?.let { st ->
                                                Text(
                                                    st,
                                                    color = if (st.startsWith("✓")) PrismColors.Success else if (st.startsWith("✗")) PrismColors.Danger else textSecondary,
                                                    fontSize = 10.5.sp
                                                )
                                            }
                                            GlassChip(
                                                text = if (activeLineIndex == lineIdx) "使用中" else "切换",
                                                selected = activeLineIndex == lineIdx,
                                                onClick = { activeLineIndex = lineIdx }
                                            )
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                "删除备用线路",
                                                tint = PrismColors.Danger.copy(alpha = 0.8f),
                                                modifier = Modifier.size(18.dp).clickable {
                                                    backupUrls.removeAt(idx)
                                                    activeLineIndex = when {
                                                        activeLineIndex == lineIdx -> 0
                                                        activeLineIndex > lineIdx -> activeLineIndex - 1
                                                        else -> activeLineIndex
                                                    }
                                                    lineTestStatus = emptyMap()
                                                }
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        RoundedServerField(
                                            value = lineUrl,
                                            onValueChange = { backupUrls[idx] = it },
                                            placeholder = { Text("IPv4 / 反代备用地址", fontSize = 12.sp) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(
                                            onClick = { runLineTest(lineIdx, backupUrls[idx]) },
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(textPrimary.copy(alpha = 0.08f))
                                        ) {
                                            Icon(Icons.Rounded.Speed, "测试连接", tint = textPrimary, modifier = Modifier.size(19.dp))
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(textPrimary.copy(alpha = 0.08f))
                                .clickable { backupUrls.add("") }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = textPrimary, modifier = Modifier.size(16.dp))
                            Text("添加备用线路", color = textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        }
                        }
                    }
                }

                // 分组 2：STRM 与 302 策略
                item {
                    EditorSectionCard("STRM 与 302 策略", cardBg, cardBorder) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text("STRM 极速直连（跳过服务端探测）", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text("直接构造静态流地址，避免 Emby/Jellyfin 重复 ffprobe 探测导致起播慢或网盘风控", color = textSecondary, fontSize = 11.sp)
                            }
                            PrismMinimalSwitch(
                                checked = strmSkipProbe,
                                onCheckedChange = { strmSkipProbe = it },
                                darkSurface = isDark
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = cardBorder)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text("302 重定向直连", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    if (follow302) "播放内核直接跟随 302 跳转（默认推荐）" else "起播前先预解析跳转后的最终直链再交给内核",
                                    color = textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            PrismMinimalSwitch(
                                checked = follow302,
                                onCheckedChange = { follow302 = it },
                                darkSurface = isDark
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = cardBorder)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text("启用起播 URL 前缀替换", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text("用于将内网或旧域名替换为反代 / 直链前缀", color = textSecondary, fontSize = 11.sp)
                            }
                            PrismMinimalSwitch(
                                checked = strmEnabled,
                                onCheckedChange = { strmEnabled = it },
                                darkSurface = isDark
                            )
                        }
                        if (strmEnabled) {
                            Spacer(Modifier.height(8.dp))
                            RoundedServerField(
                                value = strmFrom,
                                onValueChange = { strmFrom = it },
                                label = { Text("被替换前缀 (From)", fontSize = 11.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(Modifier.height(8.dp))
                            RoundedServerField(
                                value = strmTo,
                                onValueChange = { strmTo = it },
                                label = { Text("替换为 (To)", fontSize = 11.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = cardBorder)
                        Spacer(Modifier.height(8.dp))
                        var uaOpen by remember(server.id) { mutableStateOf(false) }
                        val uaSummary = when {
                            customUa.isBlank() -> "默认"
                            customUa.contains("Chrome", ignoreCase = true) -> "网盘 Chrome"
                            customUa.startsWith("VLC", ignoreCase = true) -> "VLC"
                            else -> "自定义"
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .clickable { uaOpen = !uaOpen }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("自定义播放 User-Agent（可选）", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            PrismExpandChevronPill(expanded = uaOpen, label = uaSummary)
                        }
                        AnimatedVisibility(
                            visible = uaOpen,
                            enter = expandVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("部分网盘或反代会校验 UA，留空使用棱镜默认", color = textSecondary, fontSize = 11.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    GlassChip("默认", customUa.isBlank(), { customUa = "" })
                                    GlassChip(
                                        "网盘 Chrome",
                                        customUa.contains("Chrome/"),
                                        { customUa = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36" }
                                    )
                                    GlassChip(
                                        "VLC",
                                        customUa.startsWith("VLC/"),
                                        { customUa = "VLC/3.0.21 LibVLC/3.0.21" }
                                    )
                                }
                                RoundedServerField(
                                    value = customUa,
                                    onValueChange = { customUa = it },
                                    placeholder = { Text("留空使用默认 User-Agent", fontSize = 11.5.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .clickable { headersOpen = !headersOpen }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("自定义附加请求头（Referer / Cookie）", color = textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            PrismExpandChevronPill(expanded = headersOpen, label = if (headersOpen) "收起" else "展开")
                        }
                        AnimatedVisibility(
                            visible = headersOpen,
                            enter = expandVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) + fadeIn(tween(180)),
                            exit = shrinkVertically(tween(200)) + fadeOut(tween(140))
                        ) {
                            RoundedServerField(
                                value = customHeadersText,
                                onValueChange = { customHeadersText = it },
                                placeholder = { Text("每行一项，例如：\nReferer: https://example.com/", fontSize = 11.sp) },
                                singleLine = false,
                                maxLines = 4,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // 服务协议已在添加时确定，编辑页不再展示冗余切换项
            }

            // 底部固定「保存修改」主按钮
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(CircleShape)
                        .background(
                            if (canSave) (if (isDark) Color.White else Color(0xFF18181B))
                            else (if (isDark) Color.White.copy(alpha = 0.35f) else Color(0xFF18181B).copy(alpha = 0.38f))
                        )
                        .clickable(enabled = canSave) {
                            val normalizedPrimary = com.prism.player.core.server.normalizeServerBaseUrl(primaryUrl)
                            val primaryScheme = if (normalizedPrimary.startsWith("http://", ignoreCase = true)) "http" else "https"
                            val cleanBackups = backupUrls.map {
                                com.prism.player.core.server.normalizeServerBaseUrl(it, fallbackScheme = primaryScheme)
                            }
                            val invalid = cleanBackups.indexOfFirst { it.isEmpty() }
                            if (normalizedPrimary.isEmpty() || invalid >= 0) {
                                val label = if (normalizedPrimary.isEmpty()) "主线路" else "备用线路 ${invalid + 1}"
                                Toast.makeText(context, "$label 地址无效，请检查协议、主机和端口", Toast.LENGTH_LONG).show()
                                return@clickable
                            }
                            val safeLineIdx = activeLineIndex.coerceIn(0, cleanBackups.size)
                            val updated = server.copy(
                                    remark = remark.trim(), username = username.trim(),
                                    name = editName.trim().ifBlank { server.name },
                                    serverIcon = iconUrl,
                                    protocol = editProtocol,
                                    baseUrl = normalizedPrimary,
                                    backupUrls = cleanBackups, autoFailover = auto,
                                    activeLineIndex = safeLineIdx,
                                    strmRewriteEnabled = strmEnabled,
                                    strmRewriteFrom = strmFrom.trim(),
                                    strmRewriteTo = strmTo.trim(),
                                    strmSkipPlaybackInfo = strmSkipProbe,
                                    customUserAgent = customUa.trim(),
                                    customHttpHeaders = customHeadersText.trim(),
                                    follow302 = follow302
                                )
                            val verify = server.accessToken.isBlank() || password.isNotEmpty() || updated.username != server.username ||
                                updated.protocol != server.protocol || updated.baseUrl != ServerAddress(com.prism.player.core.server.normalizeServerBaseUrl(server.baseUrl)).url
                            if (!verify) onSave(updated, false) else {
                                saving = true
                                scope.launch {
                                    try {
                                        val verified = onVerifyEdit(updated, password)
                                        onSave(verified, true)
                                    } catch (cancel: kotlinx.coroutines.CancellationException) {
                                        throw cancel
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "验证失败，请核对原服务器地址、账号和密码，修改未保存", Toast.LENGTH_LONG).show()
                                    } finally { saving = false }
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (saving) "验证中…" else "保存修改", color = if (isDark) Color(0xFF0F172A) else Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    }
}

@Composable
private fun EditorSectionCard(
    title: String,
    bgColor: Color,
    borderColor: Color,
    content: @Composable () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS
    val rimBrush = remember(isDark, isPureGlass) {
        prismGlassRimBrush(isDark = isDark, isPureGlass = isPureGlass, topLeftAlpha = if (isDark) 0.24f else 0.26f)
    }
    val glassBg = when {
        isPureGlass && isDark -> Color(0xFF101625).copy(alpha = 0.42f)
        isPureGlass -> Color.White.copy(alpha = 0.44f)
        isDark -> Color(0xFF101625).copy(alpha = 0.56f)
        else -> bgColor.copy(alpha = 0.62f)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(glassBg)
            .border(0.55.dp, rimBrush, RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            title,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold
        )
        content()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AmbientServerCard(
    backdrop: com.kyant.backdrop.backdrops.LayerBackdrop,
    server: MediaServerConfig,
    title: String,
    statusDotColor: Color,
    responseMs: Long,
    icon: ImageVector,
    glowColor: Color,
    isSelected: Boolean,
    hasMultipleLines: Boolean,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onTestConnection: () -> Unit,
    onSwitchNextLine: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS
    val baseColor = when {
        isPureGlass && isDark -> Color(0xFF101625).copy(alpha = 0.44f)
        isPureGlass -> Color.White.copy(alpha = 0.46f)
        isDark -> Color(0xFF101522).copy(alpha = 0.62f)
        else -> Color.White.copy(alpha = 0.62f)
    }
    val textPrimary = if (isDark) Color.White else Color(0xFF111827)
    val textSecondary = if (isDark) Color(0xB3CBD5E1) else Color(0xFF6B7280)
    val unselectedRim = remember(isDark, isPureGlass) {
        prismGlassRimBrush(isDark = isDark, isPureGlass = isPureGlass, topLeftAlpha = if (isDark) 0.24f else 0.26f)
    }
    val glowAlpha = if (isDark) 0.26f else 0.18f
    var showCardMenu by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .heightIn(min = 126.dp)
            .repaintBoundary()
            .clip(RoundedCornerShape(20.dp))
            .background(baseColor)
            .background(
                Brush.radialGradient(
                    colors = listOf(glowColor.copy(alpha = glowAlpha), Color.Transparent),
                    center = Offset(340f, 36f),
                    radius = 300f
                )
            )
            .then(
                if (isSelected) {
                    Modifier.border(width = 1.0.dp, color = glowColor.copy(alpha = 0.48f), shape = RoundedCornerShape(20.dp))
                } else {
                    Modifier.border(width = 0.55.dp, brush = unselectedRim, shape = RoundedCornerShape(20.dp))
                }
            )
            .combinedClickable(onClick = onClick, onLongClick = { showCardMenu = true })
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f).padding(end = 2.dp)
            ) {
                PrismServerAvatar(server = server, size = 19.dp)
                Spacer(Modifier.width(4.dp))
                Text(
                    text = title,
                    color = textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(statusDotColor))
            }
            Box {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable { showCardMenu = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.MoreHoriz, "服务器菜单", tint = textSecondary, modifier = Modifier.size(18.dp))
                }
                LiquidGlassAnchoredMenuPopup(showCardMenu, { showCardMenu = false }, backdrop = backdrop,
                    width = 188.dp, alignment = Alignment.TopEnd, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)) {
                    @Composable fun action(label: String, symbol: ImageVector, invoke: () -> Unit) {
                        val tint = if (label == "移除") PrismColors.Danger else textPrimary
                        Row(Modifier.fillMaxWidth().liquidMenuRow { showCardMenu = false; invoke() }
                            .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(symbol, null, tint = tint, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(label, color = tint, fontSize = 14.sp)
                        }
                    }
                    action("编辑与线路", Icons.Rounded.Edit, onEdit)
                    action("测试连接", Icons.Rounded.Speed, onTestConnection)
                    if (hasMultipleLines) action("切换备用线路", Icons.Rounded.Refresh, onSwitchNextLine)
                    action("置顶", Icons.Rounded.KeyboardArrowUp, onPin)
                    action("移除", Icons.Rounded.DeleteOutline, onDelete)
                }
            }

        }

        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(if (server.activeLineIndex == 0) "主线路" else "备用线路 ${server.activeLineIndex}",
                color = textSecondary, fontSize = 11.sp, lineHeight = 14.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    when {
                        responseMs >= 0L -> "${responseMs} ms"
                        responseMs == com.prism.player.core.player.ServerPingSummaryLogic.PING_UNREACHABLE -> "连接失败"
                        else -> "待测速"
                    },
                    color = when {
                        responseMs == com.prism.player.core.player.ServerPingSummaryLogic.PING_UNREACHABLE ->
                            if (isDark) Color(0xFFFF8A80) else Color(0xFFC62828)
                        responseMs < 0L -> textSecondary
                        responseMs > 250 -> if (isDark) Color(0xFFFFC66B) else Color(0xFF924700)
                        isDark -> Color(0xFF68E4A2)
                        else -> Color(0xFF087748)
                    },
                    fontSize = 11.sp, fontWeight = FontWeight.Bold, lineHeight = 14.sp)
                if (server.lastActiveAtMs > 0) Text(formatRelativeTime(server.lastActiveAtMs), color = textSecondary, fontSize = 10.sp, lineHeight = 14.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("电影 ${server.movieCount}", color = textPrimary, fontSize = 11.sp, lineHeight = 15.sp)
                Text("剧集 ${server.seriesCount}", color = textPrimary, fontSize = 11.sp, lineHeight = 15.sp)
            }
        }
    }
}

internal class ServerAddress(initial: String) {
    var host by mutableStateOf("")
    var path by mutableStateOf("")
    var port by mutableStateOf("")
    private var explicitHttps by mutableStateOf<Boolean?>(null)
    private var manualScheme = false
    private val authority: String get() {
        val name = if (!host.startsWith('[') && host.count { it == ':' } > 1) "[$host]" else host
        return if (port.isEmpty()) name else "$name:$port"
    }
    var secure: Boolean
        get() = explicitHttps ?: !com.prism.player.core.server.normalizeServerBaseUrl(authority).startsWith("http://")
        set(value) {
            manualScheme = true
            explicitHttps = value
        }

    init { accept(initial) }

    fun accept(value: String) {
        val input = value.trim()
        if (input.isEmpty() || ('/' !in input && ':' !in input)) {
            host = input
            return
        }
        val parsed = com.prism.player.core.server.normalizeServerBaseUrl(input).toHttpUrlOrNull()
        if (parsed == null) {
            host = input
            return
        }
        if ("://" in input) {
            explicitHttps = parsed.isHttps
            manualScheme = false
        } else if (!manualScheme) {
            explicitHttps = null
        }
        host = if (':' in parsed.host) "[${parsed.host}]" else parsed.host
        val original = input.substringAfter("://").substringBefore('/')
        val hasPort = if ('[' in original) "]:" in original else original.count { it == ':' } == 1
        port = if (hasPort) parsed.port.toString() else ""
        path = parsed.encodedPath.trim('/')
    }

    val url: String get() {
        if (host.isBlank() || host.any { it in "/@?#\\" || it.isWhitespace() } ||
            (port.isNotEmpty() && (port.toIntOrNull() ?: 0) !in 1..65535) ||
            path.any { it in "?#\\" }) return ""
        val scheme = if (secure) "https" else "http"
        val raw = "$scheme://$authority/${path.trim().trim('/')}"
        val parsed = com.prism.player.core.server.normalizeServerBaseUrl(raw).toHttpUrlOrNull() ?: return ""
        return parsed.toString().trimEnd('/')
    }
}

@Composable
private fun AddressFields(address: ServerAddress) {
    val isDark = LocalIsDarkTheme.current
    RoundedServerField(address.host, address::accept, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text("服务器地址") }, placeholder = { Text("域名或粘贴完整网址") })
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        RoundedServerField(address.path, { address.path = it }, Modifier.weight(1.35f), singleLine = true, label = { Text("路径 (可选)") })
        RoundedServerField(address.port, { address.port = it }, Modifier.weight(1f), singleLine = true,
            label = { Text("端口") }, placeholder = { Text(if (address.secure) "443" else "80") },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isDark) Color.White.copy(alpha = 0.04f) else Color.Black.copy(alpha = 0.025f))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text("使用 HTTPS 加密连接", color = MaterialTheme.colorScheme.onBackground, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(if (address.secure) "默认端口 443" else "HTTP 会明文传输登录信息，仅建议在可信局域网使用。公网请开启 HTTPS", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
        PrismMinimalSwitch(
            checked = address.secure,
            onCheckedChange = { secure ->
                if (address.port == (if (address.secure) "443" else "80")) address.port = ""
                address.secure = secure
            },
            darkSurface = isDark
        )
    }
    if (address.host.isNotBlank() && address.url.isBlank()) Text("请检查服务器地址、路径和端口", color = PrismColors.Danger, fontSize = 12.sp)
}

@Composable
private fun NoteField(value: String, change: (String) -> Unit) {
    RoundedServerField(value, change, Modifier.fillMaxWidth(), label = { Text("备注（可选）") }, maxLines = 3)
}

@Composable
private fun PasswordField(value: String, editing: Boolean, change: (String) -> Unit) {
    var reveal by remember { mutableStateOf(false) }
    RoundedServerField(value, change, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text("密码（可选）") },
        visualTransformation = if (reveal) androidx.compose.ui.text.input.VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = { TextButton({ reveal = !reveal }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)) { Text(if (reveal) "隐藏" else "显示") } })
    if (editing) Text("更改主地址、协议或账号时需重新登录。其他修改留空即可。", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
}


@Composable
private fun RoundedServerField(
    value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier,
    singleLine: Boolean = false, maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    label: (@Composable () -> Unit)? = null, placeholder: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(16.dp),
    keyboardOptions: androidx.compose.foundation.text.KeyboardOptions = androidx.compose.foundation.text.KeyboardOptions.Default,
    visualTransformation: androidx.compose.ui.text.input.VisualTransformation = androidx.compose.ui.text.input.VisualTransformation.None
) {
    val ink = MaterialTheme.colorScheme.onSurface
    OutlinedTextField(value, onValueChange, modifier, singleLine = singleLine, maxLines = maxLines,
        label = label, placeholder = placeholder, trailingIcon = trailingIcon, shape = shape,
        keyboardOptions = keyboardOptions, visualTransformation = visualTransformation,
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            unfocusedBorderColor = ink.copy(alpha = .10f), unfocusedContainerColor = ink.copy(alpha = .035f),
            focusedBorderColor = ink.copy(alpha = .42f), focusedLabelColor = ink.copy(alpha = .78f),
            focusedContainerColor = ink.copy(alpha = .055f), cursorColor = ink
        ))
}

private fun formatRelativeTime(tsMs: Long): String {
    if (tsMs <= 0L) {
        return "未观看"
    }
    val diffSec = ((System.currentTimeMillis() - tsMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60L -> "刚刚"
        diffSec < 3600L -> "${diffSec / 60L}分钟前"
        diffSec < 86400L -> "${diffSec / 3600L}小时前"
        else -> "${diffSec / 86400L}天前"
    }
}

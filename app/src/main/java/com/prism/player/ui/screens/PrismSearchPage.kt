package com.prism.player.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.prism.player.ui.components.CardPlacement
import com.prism.player.ui.components.glassSource
import com.prism.player.ui.components.rememberCardImageRequest
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.prism.player.core.cache.ImageCacheHelper
import com.prism.player.core.server.MediaItem
import com.prism.player.core.server.MediaServerClient
import com.prism.player.core.server.MediaServerConfig
import com.prism.player.ui.components.PosterOriginBounds
import com.prism.player.ui.components.fluidGlassPress
import com.prism.player.ui.components.prismGlassRimBrush
import com.prism.player.ui.theme.AmbientDiffusionBackground
import com.prism.player.ui.theme.AmbientPalette
import com.prism.player.ui.theme.LocalGlobalAmbientPalette
import com.prism.player.ui.theme.LocalIsDarkTheme
import com.prism.player.ui.theme.LocalVisualStyle
import com.prism.player.ui.theme.VisualStyle
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PrismSearchPage(
    servers: List<MediaServerConfig>,
    posters: List<MediaItem>,
    active: Boolean,
    close: () -> Unit,
    open: (MediaItem, PosterOriginBounds?) -> Unit,
    addServer: () -> Unit,
    openDiagnostics: () -> Unit,
    showRatingBadge: Boolean = true
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val glassBg = when {
        isPureGlass && isDark -> Color(0xFF141B2D).copy(alpha = 0.50f)
        isPureGlass -> Color.White.copy(alpha = 0.58f)
        isDark -> Color(0xFF141B2D).copy(alpha = 0.68f)
        else -> Color.White.copy(alpha = 0.78f)
    }
    val rimBrush = remember(isDark, isPureGlass) {
        prismGlassRimBrush(isDark = isDark, isPureGlass = isPureGlass, topLeftAlpha = if (isDark) 0.22f else 0.28f)
    }
    val bgBackdrop = rememberLayerBackdrop()

    var query by remember { mutableStateOf("") }
    var actors by remember { mutableStateOf(false) }
    var person by remember { mutableStateOf<MediaItem?>(null) }
    val current = person
    val client = remember { MediaServerClient() }
    val focus = LocalFocusManager.current
    var retry by remember { mutableStateOf(0) }
    val adaptive = com.prism.player.ui.theme.rememberPrismAdaptiveInfo()
    val serverNames = remember(servers) { servers.associate { it.id to it.displayName } }
    val targets = remember(servers, current) { servers.filter { current == null || it.id == current.serverId } }
    var failures by remember(query, actors, current, servers, retry) { mutableStateOf(0) }
    val list = remember(query, actors, current, servers, retry) { mutableStateListOf<MediaItem>() }
    var busy by remember(query, actors, current, servers, retry) { mutableStateOf(query.isNotBlank()) }
    val people = actors && current == null
    val term = query.trim()
    val isLink = term.contains("://")

    LaunchedEffect(query, actors, current, servers, retry) {
        if (term.isBlank() || isLink) return@LaunchedEffect
        delay(280)
        coroutineScope {
            targets.forEach { server ->
                launch {
                    val batch = try {
                        when {
                            current != null -> client.filmography(server, current.id)
                            people -> client.searchActors(server, term)
                            else -> client.search(server, term, strict = true).filter { it.type == "Movie" || it.type == "Series" }
                        }
                    } catch (cancel: kotlinx.coroutines.CancellationException) {
                        throw cancel
                    } catch (_: Exception) {
                        failures++
                        emptyList()
                    }
                    list.addAll(batch.distinctBy { it.id }.map { it.copy(serverId = server.id) })
                }
            }
        }
        busy = false
    }

    val prefs = remember { context.getSharedPreferences("search_recent", android.content.Context.MODE_PRIVATE) }
    val history = remember(actors) {
        mutableStateListOf<String>().apply {
            val array = org.json.JSONArray(prefs.getString(actors.toString(), "[]") ?: "[]")
            for (i in 0 until array.length()) {
                val w = array.optString(i).trim()
                if (w.isNotEmpty()) add(w)
            }
        }
    }
    var focused by remember { mutableStateOf(false) }
    fun persist() {
        prefs.edit().putString(actors.toString(), org.json.JSONArray(history.toList()).toString()).apply()
    }
    fun submit() {
        if (term.isNotEmpty() && !isLink) {
            history.remove(term)
            history.add(0, term)
            if (history.size > 14) history.removeAt(history.lastIndex)
            persist()
        }
        focus.clearFocus()
    }

    val recommended = remember(posters) {
        posters.filter { it.primaryUrl.isNotBlank() && (it.type == "Movie" || it.type == "Series") }
            .distinctBy { "${it.serverId}|${it.id}" }
            .take(18)
    }

    BackHandler(active && (current != null || focused)) {
        if (focused) focus.clearFocus() else person = null
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().glassSource(bgBackdrop)) {
            AmbientDiffusionBackground(
                palette = LocalGlobalAmbientPalette.current ?: if (isDark) AmbientPalette.DefaultDark else AmbientPalette.DefaultLight,
                isDark = isDark
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
        ) {
            // 顶部：圆形返回按钮 + 胶囊搜索框（或演员作品标题）
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(glassBg)
                        .border(0.6.dp, rimBrush, CircleShape)
                        .clickable { if (current != null) person = null else close() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (current == null) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(glassBg)
                            .border(
                                width = if (focused) 0.9.dp else 0.6.dp,
                                color = if (focused) textPrimary.copy(alpha = 0.28f) else textPrimary.copy(alpha = 0.08f),
                                shape = RoundedCornerShape(22.dp)
                            )
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    text = if (actors) "搜索演员姓名…" else "搜索影片、剧集…",
                                    color = textSecondary.copy(alpha = 0.72f),
                                    fontSize = 14.sp,
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it.take(120) },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = textPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Normal
                                ),
                                cursorBrush = SolidColor(textPrimary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { submit() }),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onFocusChanged { focused = it.isFocused }
                            )
                        }
                        if (query.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(textPrimary.copy(alpha = 0.12f))
                                    .clickable { query = "" },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "清除",
                                    tint = textPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "${current.name} · 参演作品",
                        color = textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 模式切换胶囊（影视 / 演员）
            if (current == null) {
                Row(
                    modifier = Modifier.padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(false to "影视", true to "演员").forEach { (isActorTab, label) ->
                        val selected = actors == isActorTab
                        val pillBg = if (selected) {
                            if (isDark) Color.White else Color(0xFF18181B)
                        } else {
                            glassBg
                        }
                        val pillFg = if (selected) {
                            if (isDark) Color(0xFF0F172A) else Color.White
                        } else {
                            textSecondary
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(pillBg)
                                .then(
                                    if (!selected) Modifier.border(0.55.dp, rimBrush, CircleShape)
                                    else Modifier
                                )
                                .clickable { actors = isActorTab }
                                .padding(horizontal = 16.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = label,
                                color = pillFg,
                                fontSize = 12.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // 主内容区
            when {
                isLink -> SearchAction("直链可在诊断与实验室打开", "前往直链播放") {
                    focus.clearFocus()
                    close()
                    openDiagnostics()
                }
                servers.isEmpty() -> SearchAction("连接媒体服务器后即可搜索影片", "添加媒体服务器") {
                    focus.clearFocus()
                    close()
                    addServer()
                }
                term.isEmpty() && current == null -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(adaptive.posterColumns()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(top = 2.dp, bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        if (history.isNotEmpty()) {
                            item(key = "history_section", span = { GridItemSpan(maxLineSpan) }) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.History,
                                                contentDescription = null,
                                                tint = textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "搜索历史",
                                                color = textPrimary,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        Text(
                                            text = "清空",
                                            color = textSecondary,
                                            fontSize = 12.5.sp,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { history.clear(); persist() }
                                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        history.toList().forEach { word ->
                                            Row(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(glassBg)
                                                    .border(0.55.dp, rimBrush, CircleShape)
                                                    .clickable { query = word; focus.clearFocus() }
                                                    .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = word,
                                                    color = textPrimary,
                                                    fontSize = 12.5.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "删除历史",
                                                    tint = textSecondary.copy(alpha = 0.72f),
                                                    modifier = Modifier
                                                        .size(14.dp)
                                                        .clip(CircleShape)
                                                        .clickable { history.remove(word); persist() }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (recommended.isNotEmpty()) {
                            item(key = "rec_header", span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    text = "片库推荐",
                                    color = textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            items(
                                recommended,
                                key = { "rec_${it.serverId}:${it.id}" },
                                contentType = { "poster" }
                            ) { item ->
                                val cardPlacement = remember(item.id) { CardPlacement() }
                                val interaction = remember { MutableInteractionSource() }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fluidGlassPress(interaction, pressedScale = 0.97f, squash = 0.02f)
                                        .clickable(interactionSource = interaction, indication = null) {
                                            focus.clearFocus()
                                            open(
                                                item,
                                                cardPlacement.bounds()?.let {
                                                    PosterOriginBounds.fromRect(
                                                        it, 12f, item.primaryUrl, "search_rec_${item.serverId}_${item.id}"
                                                    )
                                                }
                                            )
                                        },
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(2f / 3f)
                                            .then(cardPlacement.modifier)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isDark) Color(0xFF151C2C) else Color(0xFFE2E8F0))
                                    ) {
                                        AsyncImage(
                                            model = rememberCardImageRequest(
                                                context, item.primaryUrl, item.id, "primary", item.primaryTag, "w600"
                                            ),
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (showRatingBadge) {
                                            item.rating?.takeIf { it > 0.0 }?.let { r ->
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
                                    Text(
                                        text = item.name,
                                        color = textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    item.year?.let { y ->
                                        Text(
                                            text = "$y",
                                            color = textSecondary,
                                            fontSize = 10.5.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        } else {
                            item(key = "empty_hint", span = { GridItemSpan(maxLineSpan) }) {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("输入关键词开始搜索", color = textSecondary, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (busy) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .height(2.dp)
                                .clip(CircleShape),
                            color = textPrimary.copy(alpha = 0.72f),
                            trackColor = textPrimary.copy(alpha = 0.10f)
                        )
                    }
                    if (!busy && list.isEmpty() && failures > 0) {
                            SearchAction(if (failures == targets.size) "服务器连接失败" else "部分服务器连接失败，其余未找到匹配结果", "重新搜索") { retry++ }
                        } else if (!busy && list.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("暂无匹配结果", color = textSecondary, fontSize = 14.sp)
                        }
                    } else {
                        key(query, actors, current) {
                            LazyVerticalGrid(
                                columns = if (adaptive.isTabletActive) GridCells.Adaptive(336.dp) else GridCells.Fixed(1),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp)
                            ) {
                                if (!busy && failures > 0) item(span = { GridItemSpan(maxLineSpan) }) {
                                    SearchAction("${failures} 个服务器连接失败，已显示其余结果", "重新搜索") { retry++ }
                                }
                                items(list, key = { "${it.serverId}:${it.id}" }) { item ->
                                    val resultPlacement = remember { CardPlacement() }
                                    val serverName = serverNames[item.serverId]
                                    val metaText = listOfNotNull(
                                        when (item.type) {
                                            "Movie" -> "电影"
                                            "Series" -> "剧集"
                                            else -> null
                                        },
                                        item.year?.toString(),
                                        item.rating?.takeIf { it > 0.0 }?.let { String.format(Locale.US, "★ %.1f", it) },
                                        serverName
                                    ).joinToString(" · ")
                                    Column {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable(enabled = active) {
                                                    submit()
                                                    if (people) person = item else open(
                                                        item,
                                                        resultPlacement.bounds()?.let {
                                                            PosterOriginBounds.fromRect(it, 10f, item.primaryUrl, "search_${item.serverId}_${item.id}")
                                                        }
                                                    )
                                                }
                                                .padding(horizontal = 4.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            AsyncImage(
                                                model = if (item.primaryUrl.isNotBlank()) {
                                                    rememberCardImageRequest(
                                                        context, item.primaryUrl, item.id, "primary", item.primaryTag, "w600"
                                                    )
                                                } else null,
                                                contentDescription = item.name,
                                                contentScale = ContentScale.Crop,
                                                filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
                                                modifier = Modifier
                                                    .width(if (people) 52.dp else 56.dp)
                                                    .height(if (people) 52.dp else 82.dp)
                                                    .then(resultPlacement.modifier)
                                                    .clip(if (people) CircleShape else RoundedCornerShape(10.dp))
                                                    .background(if (isDark) Color(0xFF151C2C) else Color(0xFFE2E8F0))
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text(
                                                    text = item.name,
                                                    color = textPrimary,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (metaText.isNotBlank()) {
                                                    Text(
                                                        text = metaText,
                                                        color = textSecondary,
                                                        fontSize = 12.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (!people && item.overview.isNotBlank()) {
                                                    Text(
                                                        text = item.overview.trim(),
                                                        color = textSecondary.copy(alpha = 0.78f),
                                                        fontSize = 11.5.sp,
                                                        lineHeight = 15.5.sp,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        HorizontalDivider(
                                            color = textPrimary.copy(alpha = if (isDark) 0.06f else 0.05f),
                                            modifier = Modifier.padding(start = if (people) 68.dp else 72.dp)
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
private fun SearchAction(message: String, action: String, run: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
        androidx.compose.material3.TextButton(onClick = run) { Text(action) }
    }
}

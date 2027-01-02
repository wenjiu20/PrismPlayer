package com.prism.player.ui.screens

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.prism.player.core.server.MediaServerConfig
import com.prism.player.core.server.ServerProtocol
import com.prism.player.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

private val catalogs = linkedMapOf(
    "baiitang" to "baiitang/Sakura/HEAD/Fileball/Yuan/tubiao.json",
    "lige47" to "lige47/QuanX-icon-rule/HEAD/lige-emby-icon.json",
    "cc63" to "cc63/Fileball/HEAD/icons.json",
    "ginibond" to "ginibond/ginibond/HEAD/Icons/emby/tubiao.json",
    "Softlyx" to "Softlyx/Fileball/HEAD/YUAN/tubiao.json",
    "ACG-Q" to "ACG-Q/Emby-Icon-Pack/HEAD/output/output.json",
    "melosbot" to "melosbot/emby-icons/HEAD/icons/allinone.json",
    "RebornQ" to "RebornQ/Emby-icon-collection/HEAD/Softlyx/Fileball/YUAN/tubiao.json"
)
private val iconClient by lazy {
    com.prism.player.core.network.PrismHttp.builder()
        .addInterceptor { chain ->
            val req = chain.request()
            val next = if (req.header("User-Agent").isNullOrBlank()) {
                req.newBuilder().header("User-Agent", com.prism.player.core.network.PrismUserAgent.default).build()
            } else req
            chain.proceed(next)
        }
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}
private val iconHosts = setOf("raw.githubusercontent.com", "cdn.jsdelivr.net", "github.com", "fastly.jsdelivr.net", "ghfast.top", "gh-proxy.com")

internal fun validServerIcon(url: String): Boolean {
    val parsed = url.toHttpUrlOrNull() ?: return false
    return parsed.isHttps && parsed.host in iconHosts && parsed.port == 443 && parsed.username.isEmpty() && parsed.password.isEmpty()
}

/**
 * 服务器图标持久化存储：放在 filesDir/prism_server_icons 下，
 * 清理图片缓存（cacheDir）不会丢失任何服务器自定义图标或站点 favicon。
 */
internal object ServerIconStore {
    private const val DIR_NAME = "prism_server_icons"
    private val resolved = android.util.LruCache<String, File>(64)
    private val locks = Array(32) { kotlinx.coroutines.sync.Mutex() }

    fun cached(key: String): File? = resolved.get(key)

    suspend fun resolve(key: String, load: suspend () -> File?): File? {
        val lock = locks[Math.floorMod(key.hashCode(), locks.size)]
        lock.lock()
        try {
            return cached(key) ?: load()?.also { resolved.put(key, it) }
        } finally {
            lock.unlock()
        }
    }

    private fun dir(context: Context): File = File(context.filesDir, DIR_NAME).apply { mkdirs() }

    private fun hashKey(raw: String): String = MessageDigest.getInstance("SHA-256")
        .digest(raw.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
        .take(32)

    fun localFileForUrl(context: Context, url: String): File {
        val ext = url.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.US)
            .takeIf { it in setOf("png", "jpg", "jpeg", "webp", "ico", "svg") } ?: "img"
        return File(dir(context), "u_${hashKey(url)}.$ext")
    }

    fun localFileForServerFavicon(context: Context, serverId: String, baseUrl: String): File {
        return File(dir(context), "s_${hashKey("$serverId|$baseUrl")}.img")
    }

    private fun isValidImageBytes(bytes: ByteArray, contentType: String): Boolean {
        if (bytes.size < 64) return false
        val head = bytes.take(24).toByteArray()
        val headStr = head.decodeToString().trimStart().lowercase(Locale.US)
        if (headStr.startsWith("<html") || headStr.startsWith("<!doctype")) return false
        val magicOk =
            (bytes[0] == 0x89.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x4E.toByte() && bytes[3] == 0x47.toByte()) || // PNG
            (bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) || // JPEG
            (bytes.size >= 12 && bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() && bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte()) || // WEBP
            (bytes[0] == 0x00.toByte() && bytes[1] == 0x00.toByte() && (bytes[2] == 0x01.toByte() || bytes[2] == 0x02.toByte())) || // ICO/CUR
            headStr.startsWith("<svg") || (headStr.startsWith("<?xml") && contentType.contains("svg", true))
        return magicOk || contentType.startsWith("image/", true)
    }

    private fun downloadValidImage(url: String, target: File): Boolean {
        return runCatching {
            val req = Request.Builder().url(url).get().build()
            iconClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val ct = resp.header("Content-Type").orEmpty()
                val bytes = resp.body?.bytes() ?: return@use false
                if (bytes.size > 2 * 1024 * 1024 || !isValidImageBytes(bytes, ct)) return@use false
                val tmp = File(target.parentFile, target.name + ".tmp")
                tmp.writeBytes(bytes)
                tmp.renameTo(target)
            }
        }.getOrDefault(false)
    }

    suspend fun fetchAndPersistUrl(context: Context, url: String): File? = withContext(Dispatchers.IO) {
        if (!validServerIcon(url)) return@withContext null
        val target = localFileForUrl(context, url)
        if (target.exists() && target.length() >= 64L) return@withContext target
        val direct = url.removePrefix("https://ghfast.top/").removePrefix("https://gh-proxy.com/")
        val candidates = listOf(url, direct, "https://gh-proxy.com/$direct", "https://ghfast.top/$direct").distinct()
        for (c in candidates) {
            if (downloadValidImage(c, target)) return@withContext target
        }
        null
    }

    suspend fun fetchAndPersistServerFavicon(context: Context, server: MediaServerConfig): File? = withContext(Dispatchers.IO) {
        val base = server.effectiveBaseUrl().trimEnd('/')
        if (!base.startsWith("http://", true) && !base.startsWith("https://", true)) return@withContext null
        val target = localFileForServerFavicon(context, server.id, base)
        if (target.exists() && target.length() >= 64L) return@withContext target
        val candidates = when (server.protocol) {
            ServerProtocol.FEINIU -> listOf("$base/favicon.ico", "$base/apple-touch-icon.png")
            ServerProtocol.EMBY, ServerProtocol.JELLYFIN -> listOf(
                "$base/web/touchicon.png",
                "$base/web/favicon.ico",
                "$base/favicon.ico"
            )
        }
        for (c in candidates) {
            if (downloadValidImage(c, target)) return@withContext target
        }
        null
    }
}

/**
 * 清晰可辨识的协议品牌兜底图标（零网络开销、永不空白）。
 */
@Composable
fun ServerBrandFallbackIcon(
    protocol: ServerProtocol?,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val bgBrush = when (protocol) {
        ServerProtocol.EMBY -> Brush.linearGradient(listOf(Color(0xFF4ADE80), Color(0xFF16A34A)))
        ServerProtocol.FEINIU -> Brush.linearGradient(listOf(Color(0xFF38BDF8), Color(0xFF2563EB)))
        ServerProtocol.JELLYFIN -> Brush.linearGradient(listOf(Color(0xFFAA5CC3), Color(0xFF00A4DC)))
        null -> Brush.linearGradient(listOf(Color(0xFF94A3B8), Color(0xFF475569)))
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgBrush),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.56f)) {
            val w = this.size.width
            val h = this.size.height
            when (protocol) {
                ServerProtocol.EMBY -> {
                    val diamond = Path().apply {
                        moveTo(w * 0.50f, h * 0.04f)
                        lineTo(w * 0.96f, h * 0.50f)
                        lineTo(w * 0.50f, h * 0.96f)
                        lineTo(w * 0.04f, h * 0.50f)
                        close()
                    }
                    drawPath(diamond, Color.White.copy(alpha = 0.28f))
                    val play = Path().apply {
                        moveTo(w * 0.40f, h * 0.28f)
                        lineTo(w * 0.72f, h * 0.50f)
                        lineTo(w * 0.40f, h * 0.72f)
                        close()
                    }
                    drawPath(play, Color.White)
                }
                ServerProtocol.JELLYFIN -> {
                    val outer = Path().apply {
                        moveTo(w * 0.50f, h * 0.06f)
                        cubicTo(w * 0.76f, h * 0.42f, w * 0.95f, h * 0.68f, w * 0.86f, h * 0.84f)
                        cubicTo(w * 0.76f, h * 0.98f, w * 0.24f, h * 0.98f, w * 0.14f, h * 0.84f)
                        cubicTo(w * 0.05f, h * 0.68f, w * 0.24f, h * 0.42f, w * 0.50f, h * 0.06f)
                        close()
                    }
                    drawPath(outer, Color.White)
                    val inner = Path().apply {
                        moveTo(w * 0.50f, h * 0.38f)
                        cubicTo(w * 0.62f, h * 0.54f, w * 0.68f, h * 0.66f, w * 0.64f, h * 0.73f)
                        cubicTo(w * 0.60f, h * 0.79f, w * 0.40f, h * 0.79f, w * 0.36f, h * 0.73f)
                        cubicTo(w * 0.32f, h * 0.66f, w * 0.38f, h * 0.54f, w * 0.50f, h * 0.38f)
                        close()
                    }
                    drawPath(inner, Color(0xFF4F46E5).copy(alpha = 0.72f))
                }
                ServerProtocol.FEINIU -> {
                    drawRoundRect(Color.White, Offset(w * 0.14f, h * 0.16f), Size(w * 0.72f, h * 0.30f), CornerRadius(w * 0.10f))
                    drawRoundRect(Color.White.copy(alpha = 0.88f), Offset(w * 0.14f, h * 0.54f), Size(w * 0.72f, h * 0.30f), CornerRadius(w * 0.10f))
                    drawCircle(Color(0xFF2563EB), radius = w * 0.055f, center = Offset(w * 0.30f, h * 0.31f))
                    drawCircle(Color(0xFF2563EB), radius = w * 0.055f, center = Offset(w * 0.30f, h * 0.69f))
                }
                null -> {
                    drawCircle(Color.White.copy(alpha = 0.85f), radius = w * 0.24f)
                }
            }
        }
    }
}

/**
 * 统一三层服务器头像：
 * 1) 自定义持久化图标（filesDir，清图片缓存不丢）
 * 2) 服务器原生站点图标（touchicon / favicon 自动读取并持久化）
 * 3) 高辨识度协议品牌矢量图标（Emby / Jellyfin / 飞牛）
 */
@Composable
fun PrismServerAvatar(
    server: MediaServerConfig?,
    size: Dp,
    modifier: Modifier = Modifier,
    customIconOverride: String? = null
) {
    val context = LocalContext.current
    val customUrl = (customIconOverride ?: server?.serverIcon.orEmpty()).trim()
    val hasValidCustom = validServerIcon(customUrl)
    val base = server?.effectiveBaseUrl().orEmpty()
    val serverId = server?.id.orEmpty()

    var loadFailed by remember(customUrl, serverId, base) { mutableStateOf(false) }
    val cacheId = if (hasValidCustom) customUrl else "$serverId|$base"
    val persistedFile = androidx.compose.runtime.key(cacheId) {
        produceState<File?>(initialValue = ServerIconStore.cached(cacheId)) {
            if (value == null) value = ServerIconStore.resolve(cacheId) {
                when {
                    hasValidCustom -> ServerIconStore.fetchAndPersistUrl(context, customUrl)
                    server != null -> ServerIconStore.fetchAndPersistServerFavicon(context, server)
                    else -> null
                }
            }
        }.value
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        ServerBrandFallbackIcon(protocol = server?.protocol, size = size)
        val model: Any? = persistedFile
        if (model != null && !loadFailed) {
            AsyncImage(
                model = model,
                contentDescription = server?.displayName,
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        }
    }
}

private suspend fun readIcons(name: String): List<Pair<String, String>> = withContext(Dispatchers.IO) {
    val path = catalogs.getValue(name)
    val prefixes = listOf("", "https://gh-proxy.com/", "https://ghfast.top/")
    var lastErr: Exception? = null
    for (prefix in prefixes) {
        try {
            val req = Request.Builder()
                .url(prefix + "https://raw.githubusercontent.com/" + path)
                .build()
            val list = iconClient.newCall(req).execute().use { response ->
                check(response.isSuccessful) { "HTTP ${response.code}" }
                val src = checkNotNull(response.body).source()
                check(!src.request(4L * 1024 * 1024))
                val icons = JSONObject(src.readUtf8()).getJSONArray("icons")
                buildList {
                    for (i in 0 until minOf(icons.length(), 6000)) {
                        val entry = icons.optJSONObject(i) ?: continue
                        val raw = entry.optString("url").trim()
                        val direct = raw.removePrefix("https://ghfast.top/").removePrefix("https://gh-proxy.com/")
                        if (!validServerIcon(direct)) continue
                        add(entry.optString("name").take(100) to (prefix + direct))
                    }
                }
            }
            if (list.isNotEmpty()) return@withContext list
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            lastErr = e
        }
    }
    throw lastErr ?: IllegalStateException("图标库读取失败")
}

@Composable
internal fun ServerIconPicker(icon: String, select: (String) -> Unit) {
    val isDark = LocalIsDarkTheme.current
    val ink = MaterialTheme.colorScheme.onBackground
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (validServerIcon(icon)) {
            val ctx = LocalContext.current
            val f = androidx.compose.runtime.key(icon) {
                produceState<File?>(initialValue = ServerIconStore.cached(icon)) {
                    if (value == null) value = ServerIconStore.resolve(icon) {
                        ServerIconStore.fetchAndPersistUrl(ctx, icon)
                    }
                }.value
            }
            AsyncImage(f, null, Modifier.size(34.dp).clip(CircleShape), contentScale = ContentScale.Crop)
        }
        TextButton(
            { open = true },
            colors = ButtonDefaults.textButtonColors(contentColor = ink)
        ) { Text("选择服务器图标") }
        if (icon.isNotEmpty()) {
            TextButton(
                { select("") },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
            ) { Text("恢复默认") }
        }
    }
    if (!open) return

    var name by remember { mutableStateOf("本地预设") }
    var query by remember { mutableStateOf("") }
    var attempt by remember { mutableIntStateOf(0) }
    val allTabs = remember { listOf("本地预设") + catalogs.keys.toList() }
    val entries by produceState<List<Pair<String, String>>?>(null, name, attempt) {
        if (name == "本地预设") {
            value = emptyList()
            return@produceState
        }
        value = null
        value = try {
            readIcons(name)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    AlertDialog(
        onDismissRequest = { open = false },
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("服务器图标库", color = ink, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(Modifier.width(320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(allTabs) { label ->
                        val active = name == label
                        FilterChip(
                            selected = active,
                            onClick = { name = label },
                            label = { Text(label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (isDark) Color.White else Color(0xFF18181B),
                                selectedLabelColor = if (isDark) Color(0xFF0F172A) else Color.White
                            )
                        )
                    }
                }
                if (name == "本地预设") {
                    Text("默认使用服务器原生图标，无图标时自动回退至对应协议品牌标（离线秒开）：", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                    Spacer(Modifier.height(2.dp))
                    listOf(
                        ServerProtocol.EMBY to "Emby 翡翠菱形（推荐）",
                        ServerProtocol.JELLYFIN to "Jellyfin 棱镜水滴",
                        ServerProtocol.FEINIU to "飞牛影视 私有云"
                    ).forEach { (proto, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { select(""); open = false }
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            ServerBrandFallbackIcon(proto, 36.dp)
                            Column(Modifier.weight(1f)) {
                                Text(label, color = ink, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                Text("自动读取站点图标，离线永不空白", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("搜索图标", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ink.copy(alpha = 0.55f),
                            unfocusedBorderColor = ink.copy(alpha = 0.14f),
                            focusedLabelColor = ink.copy(alpha = 0.8f),
                            cursorColor = ink
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    val results = remember(entries, query) {
                        entries?.filter { it.first.contains(query.trim(), true) }
                    }
                    when {
                        results == null -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = ink,
                                trackColor = ink.copy(alpha = 0.12f)
                            )
                            Text("正在通过直连 / 镜像加载图标库…", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.5.sp)
                        }
                        entries.isNullOrEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("当前网络加载远程图标库失败，可切换上方其他源或点击重试。", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                            TextButton(
                                { attempt++ },
                                colors = ButtonDefaults.textButtonColors(contentColor = ink)
                            ) { Text("重试加载") }
                        }
                        results.isEmpty() -> Text("没有匹配的图标", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.5.sp)
                        else -> key(name, query) {
                            LazyColumn(Modifier.heightIn(max = 300.dp)) {
                                items(results) { (label, url) ->
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .clickable { select(url); open = false }
                                            .padding(vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            Modifier.size(36.dp).clip(CircleShape).background(ink.copy(alpha = 0.08f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Dns, null, tint = ink.copy(alpha = 0.35f), modifier = Modifier.size(16.dp))
                                            AsyncImage(url, null, Modifier.fillMaxSize().clip(CircleShape), contentScale = ContentScale.Crop)
                                        }
                                        Text(
                                            label,
                                            color = ink,
                                            modifier = Modifier.padding(start = 12.dp),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                { open = false },
                colors = ButtonDefaults.textButtonColors(contentColor = ink)
            ) { Text("关闭") }
        }
    )
}

package com.prism.player.ui.screens

import android.app.DownloadManager
import android.content.Intent
import android.os.Environment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import com.prism.player.ui.components.GlassMaterialTier
import com.prism.player.ui.components.LiquidGlassSurface
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.prism.player.BuildConfig
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

internal const val repo = "wenjiu20/PrismPlayer"
private val stableTag = Regex("""v?\d{1,9}\.\d{1,9}\.\d{1,9}""")
private const val mirror = "https://gh-proxy.com/"
private data class Release(val tag: String, val notes: String, val accelerated: Boolean, val apk: String?, val bytes: Long)

internal fun releaseApk(tag: String): String? {
    if (!stableTag.matches(tag)) return null
    return "https://github.com/$repo/releases/download/$tag/PrismPlayer-$tag-arm64-v8a.apk"
}

internal fun newerRelease(candidate: String, current: String): Boolean {
    fun parts(tag: String): List<Int>? {
        if (!stableTag.matches(tag)) return null
        return tag.removePrefix("v").split('.').map { it.toInt() }
    }
    val a = parts(candidate) ?: return false
    val b = parts(current) ?: return false
    return a.indices.firstOrNull { a[it] != b[it] }?.let { a[it] > b[it] } ?: false
}

internal fun shouldOfferRelease(tag: String, current: String, explicit: Boolean, skipped: String?, downloaded: Boolean) =
    newerRelease(tag, current) && (explicit || (!downloaded && tag != skipped))

private val client by lazy {
    OkHttpClient.Builder().callTimeout(12, TimeUnit.SECONDS).followRedirects(false).build()
}

private fun latestRelease(accelerated: Boolean): Release {
    val prefix = if (accelerated) mirror else ""
    val request = Request.Builder().url(prefix + "https://api.github.com/repos/$repo/releases/latest")
        .header("Accept", "application/vnd.github+json").header("User-Agent", com.prism.player.core.network.PrismUserAgent.default).build()
    return client.newCall(request).execute().use { response ->
        check(response.isSuccessful)
        val json = JSONObject(checkNotNull(response.body).string())
        check(!json.optBoolean("draft") && !json.optBoolean("prerelease"))
        val tag = json.getString("tag_name")
        check(stableTag.matches(tag))
        val notes = json.optString("body").lineSequence()
            .map { it.trim().trimStart('#', ' ').replace("**", "") }
            .filterNot { it.isBlank() || it.contains("SHA-256") }
            .take(12).joinToString("\n").take(800)
        val assets = json.getJSONArray("assets")
        val url = releaseApk(tag)
        val asset = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull {
            it.optString("name") == url?.substringAfterLast("/") && it.optString("state", "uploaded") == "uploaded"
        }
        Release(tag, notes, accelerated, url?.takeIf { asset != null }, asset?.optLong("size") ?: 0L)
    }
}

private fun download(context: android.content.Context, url: String, tag: String): Long {
    val request = DownloadManager.Request(Uri.parse(url))
        .setTitle("PrismPlayer $tag")
        .setMimeType("application/vnd.android.package-archive")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
    if (android.os.Build.VERSION.SDK_INT >= 29) {
        request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, url.substringAfterLast('/'))
    }
    return context.getSystemService(DownloadManager::class.java).enqueue(request)
}

private fun hasDownload(context: android.content.Context, id: Long): Boolean {
    if (id < 0) return false
    val manager = context.getSystemService(DownloadManager::class.java)
    return runCatching {
        manager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
            cursor.moveToFirst() && when (cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_SUCCESSFUL -> manager.openDownloadedFile(id).use { true }
                DownloadManager.STATUS_FAILED -> false
                else -> true
            }
        }
    }.getOrDefault(false)
}

@Composable
internal fun rememberReleaseCheck(visible: Boolean, auto: Boolean): (Boolean) -> Unit {
    val context = LocalContext.current
    val store = remember(context) { context.getSharedPreferences("prism_releases", 0) }
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Release?>(null) }
    var failed by remember { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    fun message(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    fun checkNow(explicit: Boolean, accelerated: Boolean = false) {
        if (job?.isActive == true) {
            if (!explicit) return
            job?.cancel()
        }
        if (explicit) {
            message("正在检查更新…")
        }
        job = scope.launch {
            try {
                val (release, downloaded) = withContext(Dispatchers.IO) {
                    val latest = latestRelease(accelerated)
                    latest to (!explicit && hasDownload(context, store.getLong("download:${latest.tag}", -1)))
                }
                if (shouldOfferRelease(release.tag, BuildConfig.VERSION_NAME, explicit, store.getString("skip", null), downloaded)) {
                    pending = release
                } else if (explicit) message("当前已是最新稳定版本")
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (explicit) failed = true
            }
        }
    }
    var startupChecked by remember { mutableStateOf(false) }
    LaunchedEffect(auto, visible) {
        if (auto && visible && !startupChecked) {
            startupChecked = true
            checkNow(false)
        }
    }
    if (visible && failed) {
        AlertDialog(
            onDismissRequest = { failed = false },
            title = { Text("暂时无法检查更新") },
            text = { Text("GitHub 未返回有效的发布信息。你可以稍后重试，或在浏览器中查看发布页。") },
            confirmButton = { TextButton(onClick = {
                failed = false
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/$repo/releases"))) }
                    .onFailure { message("未找到可用浏览器") }
            }) { Text("打开发布页") } },
            dismissButton = { TextButton(onClick = { failed = false }) { Text("关闭") } }
        )
    }
    val release = pending
    if (visible && release != null) {
        val page = "https://github.com/$repo/releases/tag/${release.tag}"
        var starting by remember(release) { mutableStateOf(false) }
        var accelerated by remember(release) { mutableStateOf(release.accelerated) }
        val url = release.apk?.let { if (accelerated) mirror + it else it }
        fun openPage(target: String) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target))) }
                .onSuccess { pending = null }.onFailure { message("未找到可用浏览器") }
        }
        Dialog(onDismissRequest = { pending = null }) {
            val colors = MaterialTheme.colorScheme
            LiquidGlassSurface(
                modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp),
                tier = GlassMaterialTier.FROSTED_MENU,
                shape = RoundedCornerShape(28.dp),
                tintColor = colors.surface.copy(alpha = 0.97f)
            ) {
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("发现新版本  ${release.tag}", style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, color = colors.onSurface)
                    val size = if (release.bytes > 0) "  ·  ${android.text.format.Formatter.formatShortFileSize(context, release.bytes)}" else ""
                    val source = if (release.accelerated) "gh-proxy.com" else "GitHub"
                    Text("当前 v${BuildConfig.VERSION_NAME}  ·  $source$size",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = .5f))
                    if (release.notes.isNotBlank()) {
                        Text(release.notes, Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState()),
                            style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
                    }
                    if (url != null) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("国内加速", Modifier.weight(1f), color = colors.onSurface)
                            Switch(checked = accelerated, onCheckedChange = { accelerated = it })
                        }
                        Text(if (accelerated) "第三方线路 gh-proxy.com，请核对官方 SHA-256。"
                             else "从 GitHub 下载，完成后请手动确认安装。",
                            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Button(onClick = { openPage(url ?: page) }, modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.onSurface, contentColor = colors.surface)) {
                        Text(if (url != null) "立即更新" else "查看发布页")
                    }
                    if (url != null) {
                        OutlinedButton(enabled = !starting, modifier = Modifier.fillMaxWidth(), onClick = {
                            if (starting) return@OutlinedButton
                            starting = true
                            val key = "download:${release.tag}"
                            scope.launch {
                                val result = withContext(Dispatchers.IO) {
                                    runCatching {
                                        if (hasDownload(context, store.getLong(key, -1))) "请在系统下载中查看任务"
                                        else {
                                            val id = download(context, url, release.tag)
                                            check(id >= 0)
                                            store.edit().putLong(key, id).apply()
                                            "已开始后台下载，完成后请点系统通知安装"
                                        }
                                    }
                                }
                                starting = false
                                result.onSuccess { pending = null; message(it) }
                                    .onFailure { message("无法启动系统下载，请选择立即更新") }
                            }
                        }) { Text("后台下载", color = colors.onSurface) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        TextButton(onClick = {
                            store.edit().putString("skip", release.tag).apply()
                            pending = null
                        }) { Text("跳过此版", color = colors.onSurfaceVariant) }
                        TextButton(onClick = { pending = null }) { Text("下次提醒", color = colors.onSurface) }
                    }
                }
            }
        }
    }
    return { accelerated -> checkNow(true, accelerated) }
}

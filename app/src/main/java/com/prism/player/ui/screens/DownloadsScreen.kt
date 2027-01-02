package com.prism.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.prism.player.core.download.DownloadStatus
import com.prism.player.core.download.DownloadTask
import com.prism.player.core.download.PrismDownloadManager
import com.prism.player.core.player.DownloadStorageLogic
import com.prism.player.core.player.PlaybackDiskCache
import com.prism.player.ui.components.prismGlassRimBrush
import com.prism.player.ui.theme.AmbientDiffusionBackground
import com.prism.player.ui.theme.AmbientPalette
import com.prism.player.ui.theme.LocalGlobalAmbientPalette
import com.prism.player.ui.theme.LocalIsDarkTheme
import com.prism.player.ui.theme.LocalVisualStyle
import com.prism.player.ui.theme.PrismColors
import com.prism.player.ui.theme.VisualStyle

@Composable
fun DownloadsScreen(
    onBack: () -> Unit,
    onPlayTask: (DownloadTask) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tasks by PrismDownloadManager.tasks.collectAsState()
    val isDark = LocalIsDarkTheme.current
    val isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS
    val bg = MaterialTheme.colorScheme.background
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant
    val cardSurface = when {
        isPureGlass && isDark -> Color(0xFF101625).copy(alpha = 0.44f)
        isPureGlass -> Color.White.copy(alpha = 0.48f)
        isDark -> Color(0xFF101625).copy(alpha = 0.62f)
        else -> Color.White.copy(alpha = 0.72f)
    }
    val rimBrush = remember(isDark, isPureGlass) {
        prismGlassRimBrush(isDark = isDark, isPureGlass = isPureGlass, topLeftAlpha = if (isDark) 0.24f else 0.26f)
    }

    val activeTasks = remember(tasks) { tasks.filter { it.status != DownloadStatus.COMPLETED } }
    val completedTasks = remember(tasks) { tasks.filter { it.status == DownloadStatus.COMPLETED } }
    val runningCount = remember(activeTasks) {
        activeTasks.count { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
    }
    val adaptive = com.prism.player.ui.theme.rememberPrismAdaptiveInfo()
    // Byte counters change several times a second. Walk the directory on IO
    // only on task/status changes and at a low rate during active transfers.
    val storageKeys = remember(tasks) { tasks.map { it.id to it.status } }
    val scannedBytes by produceState(0L, storageKeys) {
        do {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                PrismDownloadManager.totalStorageBytes()
            }
            if (runningCount > 0) kotlinx.coroutines.delay(5_000L)
        } while (runningCount > 0)
    }
    val totalBytes = scannedBytes.takeIf { it > 0L } ?: tasks.sumOf { maxOf(it.downloadedBytes, 0L) }

    var pendingDelete by remember { mutableStateOf<DownloadTask?>(null) }
    var confirmClearCompleted by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize().background(bg)) {
        AmbientDiffusionBackground(
            palette = LocalGlobalAmbientPalette.current ?: if (isDark) AmbientPalette.DefaultDark else AmbientPalette.DefaultLight,
            isDark = isDark
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(bg.copy(alpha = 0.24f), bg.copy(alpha = 0.62f), bg.copy(alpha = 0.90f))
                )
            )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(40.dp)) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "返回",
                        tint = textPrimary
                    )
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "离线下载",
                    color = textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (runningCount > 0) {
                    Text(
                        text = "全部暂停",
                        color = textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { PrismDownloadManager.pauseAll() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                if (completedTasks.isNotEmpty()) {
                    Text(
                        text = "清空已完成",
                        color = textSecondary,
                        fontSize = 12.5.sp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { confirmClearCompleted = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            LazyVerticalGrid(
                columns = if (adaptive.useSplitPane) GridCells.Adaptive(356.dp) else GridCells.Fixed(1),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Storage summary card
                item(key = "storage_summary", span = { GridItemSpan(maxLineSpan) }) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(cardSurface)
                            .border(0.6.dp, rimBrush, RoundedCornerShape(20.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "已占用离线空间",
                                color = textSecondary,
                                fontSize = 12.sp
                            )
                            Text(
                                text = PlaybackDiskCache.formatBytes(totalBytes),
                                color = textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${runningCount}", color = PrismColors.Success, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("下载中", color = textSecondary, fontSize = 11.sp)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${completedTasks.size}", color = PrismColors.Success, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                Text("已缓存", color = textSecondary, fontSize = 11.sp)
                            }
                        }
                    }
                }

                if (tasks.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 72.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Downloading,
                                contentDescription = null,
                                tint = textSecondary.copy(alpha = 0.55f),
                                modifier = Modifier.size(48.dp)
                            )
                            Text("暂无离线下载任务", color = textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "在影片详情页点击「下载」即可缓存至本地离线观看",
                                color = textSecondary,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                }

                if (activeTasks.isNotEmpty()) {
                    item(key = "header_active", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "进行中与队列 (${activeTasks.size})",
                            color = textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                        )
                    }
                    items(activeTasks, key = { "active_${it.id}" }) { task ->
                        DownloadTaskRow(
                            task = task,
                            cardSurface = cardSurface,
                            rimBrush = rimBrush,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onRowClick = {
                                when (task.status) {
                                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> PrismDownloadManager.pause(task.id)
                                    DownloadStatus.PAUSED, DownloadStatus.FAILED -> PrismDownloadManager.resume(task.id)
                                    DownloadStatus.COMPLETED -> onPlayTask(task)
                                }
                            },
                            onPrimaryAction = {
                                when (task.status) {
                                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> PrismDownloadManager.pause(task.id)
                                    DownloadStatus.PAUSED -> PrismDownloadManager.resume(task.id)
                                    DownloadStatus.FAILED -> PrismDownloadManager.retry(task.id)
                                    DownloadStatus.COMPLETED -> onPlayTask(task)
                                }
                            },
                            onDelete = { pendingDelete = task }
                        )
                    }
                }

                if (completedTasks.isNotEmpty()) {
                    item(key = "header_done", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            text = "已下载 · 离线可播 (${completedTasks.size})",
                            color = textSecondary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 8.dp, start = 4.dp)
                        )
                    }
                    items(completedTasks, key = { "done_${it.id}" }) { task ->
                        DownloadTaskRow(
                            task = task,
                            cardSurface = cardSurface,
                            rimBrush = rimBrush,
                            textPrimary = textPrimary,
                            textSecondary = textSecondary,
                            onRowClick = { onPlayTask(task) },
                            onPrimaryAction = { onPlayTask(task) },
                            onDelete = { pendingDelete = task }
                        )
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除下载任务") },
            text = { Text("确认删除「${target.title}」并清理对应本地文件？") },
            confirmButton = {
                TextButton(onClick = {
                    PrismDownloadManager.delete(target.id)
                    pendingDelete = null
                }) { Text("删除", color = Color(0xFFEF4444)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("取消") }
            }
        )
    }

    if (confirmClearCompleted) {
        AlertDialog(
            onDismissRequest = { confirmClearCompleted = false },
            title = { Text("清空已完成") },
            text = { Text("确认删除全部 ${completedTasks.size} 个已下载影片及其本地文件？") },
            confirmButton = {
                TextButton(onClick = {
                    PrismDownloadManager.clearCompleted()
                    confirmClearCompleted = false
                }) { Text("清空", color = Color(0xFFEF4444)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCompleted = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun DownloadTaskRow(
    task: DownloadTask,
    cardSurface: Color,
    rimBrush: Brush,
    textPrimary: Color,
    textSecondary: Color,
    onRowClick: () -> Unit,
    onPrimaryAction: () -> Unit,
    onDelete: () -> Unit
) {
    val progress = DownloadStorageLogic.computeProgressFraction(task.downloadedBytes, task.totalBytes)
    val pct = (progress * 100f).toInt()
    val statusLine = when (task.status) {
        DownloadStatus.DOWNLOADING -> buildString {
            append(PlaybackDiskCache.formatBytes(task.downloadedBytes))
            if (task.totalBytes > 0L) append(" / ${PlaybackDiskCache.formatBytes(task.totalBytes)} ($pct%)")
            if (task.speedBytesPerSec > 0L) append(" · ${DownloadStorageLogic.formatSpeedBytesPerSec(task.speedBytesPerSec)}")
        }
        DownloadStatus.QUEUED -> "排队等待下载…"
        DownloadStatus.PAUSED -> buildString {
            append("已暂停 · ${PlaybackDiskCache.formatBytes(task.downloadedBytes)}")
            if (task.totalBytes > 0L) append(" / ${PlaybackDiskCache.formatBytes(task.totalBytes)}")
        }
        DownloadStatus.FAILED -> "失败：${task.errorMessage ?: "网络异常"}"
        DownloadStatus.COMPLETED -> buildString {
            append("已离线 · ${PlaybackDiskCache.formatBytes(maxOf(task.totalBytes, task.downloadedBytes))}")
            if (task.serverName.isNotBlank()) append(" · ${task.serverName}")
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(cardSurface)
            .border(0.55.dp, rimBrush, RoundedCornerShape(18.dp))
            .clickable { onRowClick() }
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .width(54.dp)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(10.dp))
                .background(textPrimary.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center
        ) {
            if (task.posterUrl.isNotBlank()) {
                AsyncImage(
                    model = task.posterUrl,
                    contentDescription = task.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    if (task.status == DownloadStatus.COMPLETED) Icons.Rounded.DownloadDone else Icons.Rounded.Downloading,
                    contentDescription = null,
                    tint = textSecondary.copy(alpha = 0.6f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = task.title,
                color = textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (task.subtitle.isNotBlank()) {
                Text(
                    text = task.subtitle,
                    color = textSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (task.status != DownloadStatus.COMPLETED) {
                LinearProgressIndicator(
                    progress = { progress },
                    color = if (task.status == DownloadStatus.FAILED) Color(0xFFEF4444) else PrismColors.Success,
                    trackColor = textPrimary.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }
            Text(
                text = statusLine,
                color = when (task.status) {
                    DownloadStatus.FAILED -> Color(0xFFEF4444)
                    DownloadStatus.COMPLETED -> PrismColors.Success
                    else -> textSecondary
                },
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrimaryAction, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = when (task.status) {
                        DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED -> Icons.Rounded.Pause
                        DownloadStatus.PAUSED -> Icons.Rounded.PlayArrow
                        DownloadStatus.FAILED -> Icons.Rounded.Refresh
                        DownloadStatus.COMPLETED -> Icons.Rounded.PlayArrow
                    },
                    contentDescription = task.status.label,
                    tint = if (task.status == DownloadStatus.COMPLETED) PrismColors.Success else textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.Rounded.DeleteOutline,
                    contentDescription = "删除",
                    tint = textSecondary,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

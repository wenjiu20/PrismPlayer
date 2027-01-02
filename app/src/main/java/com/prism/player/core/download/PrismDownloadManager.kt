package com.prism.player.core.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.util.Log
import androidx.core.content.ContextCompat
import com.prism.player.core.network.CrossOriginAuthStrippingInterceptor
import com.prism.player.core.network.EntryOriginTag
import com.prism.player.core.network.sameOrigin
import com.prism.player.core.player.DownloadStorageLogic
import com.prism.player.core.player.MediaSource
import com.prism.player.core.player.PRISM_DEFAULT_USER_AGENT
import com.prism.player.core.server.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

object PrismDownloadManager {
    private const val TAG = "PrismDownload"
    private const val STORE_FILE_NAME = "prism_downloads_v1.json"
    private const val MAX_CONCURRENT = 2

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val concurrencySemaphore = Semaphore(MAX_CONCURRENT)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val persistLock = Any()

    @Volatile
    private var appContext: Context? = null
    @Volatile
    private var initialized: Boolean = false

    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addNetworkInterceptor(CrossOriginAuthStrippingInterceptor())
            .build()
    }

    fun init(context: Context) {
        if (initialized) return
        synchronized(persistLock) {
            if (initialized) return
            val ctx = context.applicationContext
            appContext = ctx
            initialized = true
            val loaded = loadTasksFromDisk(ctx).map { task ->
                when (task.status) {
                    DownloadStatus.DOWNLOADING, DownloadStatus.QUEUED ->
                        task.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L)
                    else -> task
                }
            }
            _tasks.value = loaded
            saveTasksToDisk(ctx, loaded)
        }
    }

    fun downloadsDir(context: Context): File {
        val base = context.applicationContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
            ?: context.applicationContext.filesDir
        return File(base, "PrismDownloads").apply { mkdirs() }
    }

    fun enqueue(item: MediaItem, source: MediaSource): Pair<DownloadTask, Boolean> {
        val ctx = appContext ?: error("PrismDownloadManager not initialized")
        val existing = _tasks.value.firstOrNull {
            it.mediaItemId == item.id && (it.serverId.orEmpty() == source.serverId.orEmpty()) &&
                it.status != DownloadStatus.FAILED
        }
        if (existing != null) {
            return existing to false
        }
        val shortId = UUID.randomUUID().toString().replace("-", "").take(8)
        val ext = guessExtension(source.uri, source.containerHint, source.displayName)
        val rawTitle = if (!item.seriesName.isNullOrBlank() && item.episodeNumber != null) {
            val sLabel = item.seasonNumber?.let { String.format(Locale.US, "S%02d", it) }.orEmpty()
            val eLabel = String.format(Locale.US, "E%02d", item.episodeNumber)
            "${item.seriesName} ${sLabel}${eLabel} ${item.name}".trim()
        } else {
            item.name.ifBlank { source.displayName }
        }
        val subtitle = buildString {
            if (!item.seriesName.isNullOrBlank() && item.episodeNumber != null) {
                if (item.seasonNumber != null) append("第${item.seasonNumber}季 ")
                append("第${item.episodeNumber}集")
            } else if (item.year != null && item.year > 1900) {
                append("${item.year}")
            }
            if (source.specLine.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(source.specLine)
            }
        }
        val safeName = DownloadStorageLogic.sanitizeFileName(rawTitle)
        val targetFile = File(downloadsDir(ctx), "${safeName}_${shortId}.${ext}")
        val poster = item.seriesPoster.ifBlank { item.primaryUrl.ifBlank { item.backdropUrl } }
        val now = System.currentTimeMillis()
        val task = DownloadTask(
            id = shortId,
            title = rawTitle,
            subtitle = subtitle,
            seriesId = item.seriesId ?: source.seriesId,
            seriesTitle = item.seriesName,
            seasonNumber = item.seasonNumber ?: source.seasonNumber,
            episodeNumber = item.episodeNumber ?: source.episodeNumber,
            mediaItemId = item.id,
            serverId = source.serverId ?: item.serverId.takeIf { it.isNotBlank() },
            serverName = source.serverName,
            posterUrl = poster,
            specLine = source.specLine,
            hdrTag = source.hdrTag,
            sourceUri = source.uri,
            entryUri = source.entryUri.ifBlank { source.uri },
            userAgent = source.userAgent.ifBlank { PRISM_DEFAULT_USER_AGENT },
            authorization = source.authorization,
            customHeaders = source.customHeaders,
            localFilePath = targetFile.absolutePath,
            downloadedBytes = 0L,
            totalBytes = -1L,
            speedBytesPerSec = 0L,
            status = DownloadStatus.QUEUED,
            errorMessage = null,
            createdAtMs = now,
            updatedAtMs = now
        )
        mutateTasks { list -> listOf(task) + list.filterNot { it.id == task.id } }
        startDownloadJob(task.id)
        ensureServiceRunning()
        return task to true
    }

    fun pause(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        mutateTasks { list ->
            list.map {
                if (it.id == taskId && (it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED)) {
                    it.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L, updatedAtMs = System.currentTimeMillis())
                } else it
            }
        }
    }

    fun pauseAll() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        val now = System.currentTimeMillis()
        mutateTasks { list ->
            list.map {
                if (it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED) {
                    it.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L, updatedAtMs = now)
                } else it
            }
        }
    }

    fun resume(taskId: String) {
        val current = _tasks.value.firstOrNull { it.id == taskId } ?: return
        if (current.status == DownloadStatus.COMPLETED || current.status == DownloadStatus.DOWNLOADING) return
        mutateTasks { list ->
            list.map {
                if (it.id == taskId) {
                    it.copy(
                        status = DownloadStatus.QUEUED,
                        errorMessage = null,
                        speedBytesPerSec = 0L,
                        updatedAtMs = System.currentTimeMillis()
                    )
                } else it
            }
        }
        startDownloadJob(taskId)
        ensureServiceRunning()
    }

    fun retry(taskId: String) = resume(taskId)

    fun delete(taskId: String) {
        activeJobs.remove(taskId)?.cancel()
        val target = _tasks.value.firstOrNull { it.id == taskId }
        if (target != null) {
            runCatching { File(target.localFilePath).delete() }
            runCatching { File(target.localFilePath + ".part").delete() }
        }
        mutateTasks { list -> list.filterNot { it.id == taskId } }
    }

    fun clearCompleted() {
        val completed = _tasks.value.filter { it.status == DownloadStatus.COMPLETED }
        completed.forEach { target ->
            runCatching { File(target.localFilePath).delete() }
            runCatching { File(target.localFilePath + ".part").delete() }
        }
        mutateTasks { list -> list.filterNot { it.status == DownloadStatus.COMPLETED } }
    }

    fun totalStorageBytes(): Long {
        val ctx = appContext ?: return 0L
        val dir = downloadsDir(ctx)
        return runCatching {
            dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        }.getOrDefault(0L)
    }

    fun findCompletedForItem(mediaItemId: String, serverId: String?): DownloadTask? =
        _tasks.value.firstOrNull {
            it.mediaItemId == mediaItemId &&
                (serverId.isNullOrBlank() || it.serverId == serverId) &&
                it.status == DownloadStatus.COMPLETED &&
                File(it.localFilePath).exists()
        }

    fun findTaskForItem(mediaItemId: String, serverId: String?): DownloadTask? =
        _tasks.value.firstOrNull {
            it.mediaItemId == mediaItemId &&
                (serverId.isNullOrBlank() || it.serverId == serverId)
        }

    fun toLocalMediaSource(task: DownloadTask): MediaSource {
        val file = File(task.localFilePath)
        return MediaSource(
            uri = Uri.fromFile(file).toString(),
            displayName = task.title,
            isLocalUri = true,
            serverId = task.serverId,
            serverName = task.serverName.ifBlank { "离线下载" },
            specLine = task.specLine,
            hdrTag = task.hdrTag,
            mediaItemId = task.mediaItemId,
            seriesId = task.seriesId,
            seasonNumber = task.seasonNumber,
            episodeNumber = task.episodeNumber,
            thumbnailUrl = task.posterUrl.ifBlank { null }
        )
    }

    private fun startDownloadJob(taskId: String) {
        if (activeJobs.containsKey(taskId)) return
        val job = scope.launch {
            try {
                concurrencySemaphore.withPermit {
                    if (!isActive) return@withPermit
                    runDownload(taskId)
                }
            } finally {
                activeJobs.remove(taskId)
            }
        }
        activeJobs[taskId] = job
    }

    private suspend fun runDownload(taskId: String) {
        val task = _tasks.value.firstOrNull { it.id == taskId } ?: return
        if (task.status == DownloadStatus.PAUSED || task.status == DownloadStatus.COMPLETED) return
        val finalFile = File(task.localFilePath)
        finalFile.parentFile?.mkdirs()
        val partFile = File(task.localFilePath + ".part")
        val existingBytes = if (partFile.exists()) partFile.length().coerceAtLeast(0L) else 0L

        updateTask(taskId, persist = true) {
            it.copy(
                status = DownloadStatus.DOWNLOADING,
                downloadedBytes = existingBytes,
                speedBytesPerSec = 0L,
                errorMessage = null,
                updatedAtMs = System.currentTimeMillis()
            )
        }

        try {
            val reqBuilder = Request.Builder()
                .url(task.sourceUri)
                .tag(EntryOriginTag::class.java, EntryOriginTag(task.entryUri.ifBlank { task.sourceUri }))
                .header("User-Agent", task.userAgent.ifBlank { PRISM_DEFAULT_USER_AGENT })
            val isSameOriginEntry = sameOrigin(task.sourceUri, task.entryUri.ifBlank { task.sourceUri })
            task.customHeaders.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank()) {
                    val isAuthHeader = k.equals("X-Emby-Token", true) || k.equals("X-MediaBrowser-Token", true) || k.equals("Authorization", true)
                    if (!isAuthHeader || isSameOriginEntry) reqBuilder.header(k, v)
                }
            }
            if (task.authorization.isNotBlank() && sameOrigin(task.sourceUri, task.entryUri.ifBlank { task.sourceUri })) {
                reqBuilder.header("Authorization", task.authorization)
            }
            val rangeHeader = DownloadStorageLogic.buildResumeRangeHeader(existingBytes)
            if (rangeHeader != null) {
                reqBuilder.header("Range", rangeHeader)
            }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    val msg = when (resp.code) {
                        401, 403 -> "服务器未开放下载权限 (HTTP ${resp.code})"
                        404, 405, 501 -> "该媒体不支持官方下载接口 (HTTP ${resp.code})"
                        else -> "HTTP ${resp.code}"
                    }
                    throw IllegalStateException(msg)
                }
                val isPartial = resp.code == 206 && existingBytes > 0L
                val body = resp.body ?: throw IllegalStateException("空响应体")
                val bodyLen = body.contentLength()
                val totalBytes = when {
                    isPartial -> parseContentRangeTotal(resp.header("Content-Range"))
                        .takeIf { it > 0L }
                        ?: if (bodyLen > 0L) existingBytes + bodyLen else task.totalBytes
                    bodyLen > 0L -> bodyLen
                    else -> -1L
                }
                var downloaded = if (isPartial) existingBytes else 0L
                updateTask(taskId, persist = false) {
                    it.copy(downloadedBytes = downloaded, totalBytes = totalBytes)
                }

                val buffer = ByteArray(64 * 1024)
                var lastEmitMs = System.currentTimeMillis()
                var lastEmitBytes = downloaded
                body.byteStream().use { input ->
                    FileOutputStream(partFile, isPartial).use { output ->
                        while (true) {
                            if (!scope.isActive) throw CancellationException()
                            val curStatus = _tasks.value.firstOrNull { it.id == taskId }?.status
                            if (curStatus != DownloadStatus.DOWNLOADING) throw CancellationException()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            val dt = now - lastEmitMs
                            if (dt >= 400L) {
                                val speed = ((downloaded - lastEmitBytes) * 1000L / dt.coerceAtLeast(1L)).coerceAtLeast(0L)
                                lastEmitMs = now
                                lastEmitBytes = downloaded
                                updateTask(taskId, persist = false) {
                                    it.copy(
                                        downloadedBytes = downloaded,
                                        totalBytes = if (totalBytes > 0L) totalBytes else it.totalBytes,
                                        speedBytesPerSec = speed,
                                        updatedAtMs = now
                                    )
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                val finalSize = finalFile.length()
                updateTask(taskId, persist = true) {
                    it.copy(
                        downloadedBytes = finalSize,
                        totalBytes = finalSize,
                        speedBytesPerSec = 0L,
                        status = DownloadStatus.COMPLETED,
                        errorMessage = null,
                        updatedAtMs = System.currentTimeMillis()
                    )
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Log.w(TAG, "Download failed for $taskId: ${t.message}")
            val cur = _tasks.value.firstOrNull { it.id == taskId }
            if (cur != null && cur.status == DownloadStatus.DOWNLOADING) {
                updateTask(taskId, persist = true) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        speedBytesPerSec = 0L,
                        errorMessage = t.message?.take(120) ?: "下载失败",
                        updatedAtMs = System.currentTimeMillis()
                    )
                }
            }
        }
    }

    private fun parseContentRangeTotal(header: String?): Long {
        if (header.isNullOrBlank()) return -1L
        val slash = header.lastIndexOf('/')
        if (slash < 0 || slash == header.lastIndex) return -1L
        return header.substring(slash + 1).trim().toLongOrNull() ?: -1L
    }

    private fun guessExtension(uri: String, containerHint: String, displayName: String): String {
        val allowed = setOf("mp4", "mkv", "mov", "avi", "ts", "m2ts", "webm", "flv", "wmv", "iso")
        val hint = containerHint.trim().lowercase(Locale.US)
        if (hint in allowed) return hint
        val cleanUri = uri.substringBefore('?').substringBefore('#')
        val uriExt = cleanUri.substringAfterLast('.', "").lowercase(Locale.US)
        if (uriExt in allowed) return uriExt
        val nameExt = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        if (nameExt in allowed) return nameExt
        return "mkv"
    }

    private fun ensureServiceRunning() {
        val ctx = appContext ?: return
        runCatching {
            val intent = Intent(ctx, PrismDownloadService::class.java)
            ContextCompat.startForegroundService(ctx, intent)
        }.onFailure {
            Log.w(TAG, "startForegroundService failed: ${it.message}")
        }
    }

    private fun updateTask(taskId: String, persist: Boolean, transform: (DownloadTask) -> DownloadTask) {
        var snapshot: List<DownloadTask>? = null
        _tasks.update { list ->
            val next = list.map { if (it.id == taskId) transform(it) else it }
            if (persist) snapshot = next
            next
        }
        val ctx = appContext
        if (persist && ctx != null && snapshot != null) {
            saveTasksToDisk(ctx, snapshot!!)
        }
    }

    private fun mutateTasks(transform: (List<DownloadTask>) -> List<DownloadTask>) {
        var snapshot: List<DownloadTask>? = null
        _tasks.update { list ->
            val next = transform(list)
            snapshot = next
            next
        }
        val ctx = appContext
        if (ctx != null && snapshot != null) {
            saveTasksToDisk(ctx, snapshot!!)
        }
    }

    private fun storeFile(ctx: Context): File = File(ctx.filesDir, STORE_FILE_NAME)

    private fun saveTasksToDisk(ctx: Context, list: List<DownloadTask>) {
        synchronized(persistLock) {
            runCatching {
                val arr = JSONArray()
                list.forEach { t ->
                    val o = JSONObject()
                    o.put("id", t.id)
                    o.put("title", t.title)
                    o.put("subtitle", t.subtitle)
                    o.put("seriesId", t.seriesId ?: "")
                    o.put("seriesTitle", t.seriesTitle ?: "")
                    if (t.seasonNumber != null) o.put("seasonNumber", t.seasonNumber)
                    if (t.episodeNumber != null) o.put("episodeNumber", t.episodeNumber)
                    o.put("mediaItemId", t.mediaItemId)
                    o.put("serverId", t.serverId ?: "")
                    o.put("serverName", t.serverName)
                    o.put("posterUrl", t.posterUrl)
                    o.put("specLine", t.specLine)
                    o.put("hdrTag", t.hdrTag)
                    o.put("sourceUri", t.sourceUri)
                    o.put("entryUri", t.entryUri)
                    o.put("userAgent", t.userAgent)
                    o.put("authorization", t.authorization)
                    val hdrs = JSONObject()
                    t.customHeaders.forEach { (k, v) -> hdrs.put(k, v) }
                    o.put("customHeaders", hdrs)
                    o.put("localFilePath", t.localFilePath)
                    o.put("downloadedBytes", t.downloadedBytes)
                    o.put("totalBytes", t.totalBytes)
                    o.put("status", t.status.name)
                    o.put("errorMessage", t.errorMessage ?: "")
                    o.put("createdAtMs", t.createdAtMs)
                    o.put("updatedAtMs", t.updatedAtMs)
                    arr.put(o)
                }
                val dst = storeFile(ctx)
                val tmp = File(dst.parentFile, "${STORE_FILE_NAME}.tmp")
                tmp.writeText(arr.toString(), Charsets.UTF_8)
                if (!tmp.renameTo(dst)) {
                    dst.writeText(arr.toString(), Charsets.UTF_8)
                    tmp.delete()
                }
            }.onFailure {
                Log.w(TAG, "saveTasksToDisk failed: ${it.message}")
            }
        }
    }

    private fun loadTasksFromDisk(ctx: Context): List<DownloadTask> {
        val file = storeFile(ctx)
        if (!file.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(file.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val hdrsObj = o.optJSONObject("customHeaders")
                    val hdrs = buildMap {
                        if (hdrsObj != null) {
                            val keys = hdrsObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                put(k, hdrsObj.optString(k, ""))
                            }
                        }
                    }
                    val status = runCatching {
                        DownloadStatus.valueOf(o.optString("status", DownloadStatus.PAUSED.name))
                    }.getOrDefault(DownloadStatus.PAUSED)
                    add(
                        DownloadTask(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            subtitle = o.optString("subtitle"),
                            seriesId = o.optString("seriesId").takeIf { it.isNotBlank() },
                            seriesTitle = o.optString("seriesTitle").takeIf { it.isNotBlank() },
                            seasonNumber = if (o.has("seasonNumber")) o.optInt("seasonNumber") else null,
                            episodeNumber = if (o.has("episodeNumber")) o.optInt("episodeNumber") else null,
                            mediaItemId = o.optString("mediaItemId"),
                            serverId = o.optString("serverId").takeIf { it.isNotBlank() },
                            serverName = o.optString("serverName"),
                            posterUrl = o.optString("posterUrl"),
                            specLine = o.optString("specLine"),
                            hdrTag = o.optString("hdrTag"),
                            sourceUri = o.optString("sourceUri"),
                            entryUri = o.optString("entryUri"),
                            userAgent = o.optString("userAgent"),
                            authorization = o.optString("authorization"),
                            customHeaders = hdrs.filterKeys { !it.equals("User-Agent", true) },
                            localFilePath = o.optString("localFilePath"),
                            downloadedBytes = o.optLong("downloadedBytes", 0L),
                            totalBytes = o.optLong("totalBytes", -1L),
                            status = status,
                            errorMessage = o.optString("errorMessage").takeIf { it.isNotBlank() },
                            createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis()),
                            updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}

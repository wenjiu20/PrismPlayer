package com.prism.player.core.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.Locale

// No URLs, tokens, item names or server IDs. Only completed video starts in this process.
internal data class StartupReport(
    val timestamp: Long,
    val origin: String,
    val engine: EngineType,
    val totalMs: Long,
    val resolutionMs: Long?,
    val infoMs: Long?,
    val infoSkipped: Boolean,
    val manualResolveMs: Long?,
    val beforeOpenMs: Long?,
    val engineMs: Long,
    val attemptCount: Int,
    val network: StreamTiming?,
    val decoderInitMs: Long?,
    val fileLoadedMs: Long?,
    val preResolveWaitMs: Long?,
    val nativeRedirects: Boolean,
    /** libmpv 没有「已渲染首帧」回调，只能由 PLAYBACK_RESTART / video-params / time-pos 推断，数值偏保守。 */
    val firstFrameEstimated: Boolean = false
)

internal data class StreamTiming(val redirects: Int, val redirectMs: Long, val firstByteMs: Long, val toFrameMs: Long)

internal object StartupHistory {
    @Volatile
    var enabled: Boolean = false
        private set

    private val entries = MutableStateFlow<List<StartupReport>>(emptyList())
    val reports = entries.asStateFlow()

    fun setEnabled(value: Boolean) {
        enabled = value
        if (!value) clear()
    }

    fun add(report: StartupReport) {
        if (!enabled) return
        entries.update { listOf(report) + it.take(9) }
    }

    fun clear() { entries.value = emptyList() }
}

class PlaybackStartup(
    private val origin: String,
    internal val now: () -> Long = { System.nanoTime() / 1_000_000L }
) {
    private val start = now()
    private var resolved: Long? = null
    private var info: Long? = null
    private var skipped = false
    private var manual: Long? = null
    private var attempt: StartupAttempt? = null
    private var count = 0
    @Volatile internal var finished = false
        private set

    internal inline fun <T> playbackInfo(block: () -> T): T {
        val from = now()
        return try { block() } finally { info = now() - from }
    }

    internal fun skippedInfo() { skipped = true }
    internal fun <T> manualResolve(block: () -> T): T {
        val from = now()
        return try { block() } finally { manual = now() - from }
    }

    internal fun sourceReady() { resolved = now() }

    @Synchronized internal fun begin(engine: EngineType): StartupAttempt? {
        if (!StartupHistory.enabled || finished) return null
        count++
        return StartupAttempt(this, engine, now()).also { attempt = it }
    }

    @Synchronized internal fun cancel() { finished = true }

    @Synchronized internal fun firstFrame(sender: StartupAttempt) {
        if (!StartupHistory.enabled || finished || attempt !== sender) return
        val end = now()
        finished = true
        StartupHistory.add(StartupReport(
            timestamp = System.currentTimeMillis(), origin = origin, engine = sender.engine,
            totalMs = end - start, resolutionMs = resolved?.minus(start), infoMs = info,
            infoSkipped = skipped, manualResolveMs = manual, beforeOpenMs = resolved?.let { sender.start - it },
            engineMs = end - sender.start, attemptCount = count, network = sender.stream?.atFrame(end),
            decoderInitMs = sender.decoderInitMs, fileLoadedMs = sender.fileLoadedMs,
            preResolveWaitMs = sender.preResolveWaitMs, nativeRedirects = sender.nativeRedirects,
            firstFrameEstimated = sender.firstFrameEstimated
        ))
    }
}

internal class StartupAttempt(private val trace: PlaybackStartup, val engine: EngineType, val start: Long) {
    @Volatile var decoderInitMs: Long? = null
    @Volatile var fileLoadedMs: Long? = null
    @Volatile var preResolveWaitMs: Long? = null
    @Volatile var nativeRedirects = false
    @Volatile var firstFrameEstimated = false
    @Volatile var stream: StartupRequest? = null
        private set

    fun elapsed() = trace.now() - start
    fun firstFrame(estimated: Boolean = false) {
        if (estimated) firstFrameEstimated = true
        trace.firstFrame(this)
    }
    fun request() = if (trace.finished || stream != null) null else StartupRequest(this, trace.now)

    @Synchronized fun received(request: StartupRequest) {
        if (stream == null && !trace.finished) stream = request
    }
}

// Per OkHttp call, including follow-ups. Count the first successful non-empty response,
// not intermediate redirect bodies or failed requests. Never read ahead for diagnostics.
internal class StartupRequest(private val attempt: StartupAttempt, private val now: () -> Long) {
    private val start = now()
    private var redirects = 0
    private var lastRedirect = start
    private var first: Long? = null

    fun redirect() { redirects++; lastRedirect = now() }
    fun firstByte() {
        if (first != null) return
        first = now()
        attempt.received(this)
    }
    fun atFrame(end: Long): StreamTiming? = first?.let {
        StreamTiming(redirects, lastRedirect - start, it - start, (end - it).coerceAtLeast(0))
    }
}

/** 把一次起播记录渲染成诊断页 / 诊断报告里的纯文本，不含任何 URL、Token、片名或服务器 ID。 */
internal object StartupReportFormatter {
    private val clock = java.text.SimpleDateFormat("HH:mm:ss", Locale.US)

    private fun Long?.ms(): String = this?.let { "${it}ms" } ?: "-"

    fun lines(report: StartupReport): List<String> = buildList {
        val time = runCatching { clock.format(java.util.Date(report.timestamp)) }.getOrDefault("-")
        add("$time · ${report.origin} · ${report.engine.label} · 总计 ${report.totalMs}ms" +
            if (report.firstFrameEstimated) "（首帧为估算值）" else "")
        add("  解析 ${report.resolutionMs.ms()}" +
            " | 媒体信息 ${if (report.infoSkipped) "已跳过" else report.infoMs.ms()}" +
            " | 手动解析 ${report.manualResolveMs.ms()}" +
            " | 打开前等待 ${report.beforeOpenMs.ms()}")
        add("  引擎 ${report.engineMs}ms | 尝试 ${report.attemptCount} 次" +
            " | 加载完成 ${report.fileLoadedMs.ms()}" +
            " | 解码器初始化 ${report.decoderInitMs.ms()}")
        val net = report.network
        if (net != null) {
            add("  网络 重定向 ${net.redirects} 次/${net.redirectMs}ms" +
                " | 首字节 ${net.firstByteMs}ms" +
                " | 首字节→首帧 ${net.toFrameMs}ms")
        } else {
            add("  网络 未采集（本地/回环片源或请求未命中）")
        }
        if (report.preResolveWaitMs != null || report.nativeRedirects) {
            add("  预解析等待 ${report.preResolveWaitMs.ms()}" +
                " | 原生重定向 ${if (report.nativeRedirects) "是" else "否"}")
        }
    }

    fun text(reports: List<StartupReport>): String =
        if (reports.isEmpty()) "(暂无起播首帧记录)" else reports.joinToString("\n") { lines(it).joinToString("\n") }
}


package com.prism.player.core.player

import android.os.Build
import com.prism.player.core.network.CrossOriginAuthStrippingInterceptor
import com.prism.player.core.network.EntryOriginTag
import com.prism.player.core.network.PrismUserAgent
import com.prism.player.core.network.redactSensitiveUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class PlaybackDiagnosticReport(
    val redactedUrl: String,
    val httpProbeSummary: String,
    val engineSummary: String,
    val renderSummary: String,
    val recentErrorLogs: String,
    val fullCopyText: String
)

object PlaybackDiagnostics {
    private val probeClient = OkHttpClient.Builder()
        .addNetworkInterceptor(CrossOriginAuthStrippingInterceptor())
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    fun redactUrl(url: String): String = redactSensitiveUrl(url)

    suspend fun buildDiagnosticReport(
        source: MediaSource?,
        engineType: EngineType,
        renderConfig: PlaybackRenderConfig,
        diagnostics: DiagnosticsSnapshot,
        logs: List<EngineLogLine>,
        errorMessage: String?
    ): PlaybackDiagnosticReport = withContext(Dispatchers.IO) {
        val rawUrl = source?.uri.orEmpty()
        val redacted = if (rawUrl.isNotBlank()) redactUrl(rawUrl) else "(无片源 URL)"
        val httpSummary = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
            probeRedirects(rawUrl, PrismUserAgent.resolve(source?.userAgent))
        } else if (rawUrl.isNotBlank()) {
            "本地或非 HTTP 片源 (跳过网络探测)"
        } else {
            "无有效片源"
        }

        val engineSummary = buildString {
            append("设备=${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})")
            append(" | 内核=${engineType.label}")
            append(" | VO=${diagnostics.currentVo} (cfg:${renderConfig.voPreset.mpvValue})")
            append(" | hwdec=${diagnostics.hwdecCurrent} (cfg:${renderConfig.hwdecMode.mpvValue})")
            append(" | 音频=${diagnostics.audioCodec}/${diagnostics.audioChannels}")
            append(" | 降混=${if (renderConfig.audioDownmixStereo) "stereo" else "auto-safe"}")
            if (diagnostics.compatSummary.isNotBlank()) {
                append(" | 兼容=${diagnostics.compatSummary}")
            }
        }

        val renderSummary = buildString {
            append("编码=${diagnostics.videoCodec} ${diagnostics.width}x${diagnostics.height}")
            append(" | 动态范围=${diagnostics.dvProfileLabel.ifBlank { "-" }}")
            append(" | 色彩=${diagnostics.colormatrix}/${diagnostics.primaries}/${diagnostics.gamma}")
            append(" | tm=${diagnostics.toneMapping} hint=${diagnostics.targetColorspaceHint}")
            append(" | 缓冲=${diagnostics.cacheBufferingState}%/${diagnostics.demuxerCacheDuration}s")
        }

        val errorLines = logs
            .filter {
                val lv = it.level.lowercase()
                lv == "error" || lv == "fatal" || lv == "warn"
            }
            .takeLast(50)
            .ifEmpty { logs.takeLast(50) }
        val logText = if (errorLines.isEmpty()) "(暂无错误日志)" else errorLines.joinToString("\n") { it.format() }

        val fullText = buildString {
            appendLine("=== 棱镜 Prism 播放失败诊断报告 ===")
            if (!errorMessage.isNullOrBlank()) {
                appendLine("错误摘要: $errorMessage")
            }
            appendLine("片源标题: ${source?.displayName ?: "-"}")
            appendLine("脱敏 URL: $redacted")
            appendLine("HTTP 探测: $httpSummary")
            appendLine("内核状态: $engineSummary")
            appendLine("渲染状态: $renderSummary")
            appendLine("--- 最近错误/警告日志 (最多 50 行) ---")
            append(logText)
            appendLine()
            appendLine("--- 最近起播首帧耗时 (最多 3 次) ---")
            append(StartupReportFormatter.text(StartupHistory.reports.value.take(3)))
        }

        PlaybackDiagnosticReport(
            redactedUrl = redacted,
            httpProbeSummary = httpSummary,
            engineSummary = engineSummary,
            renderSummary = renderSummary,
            recentErrorLogs = logText,
            fullCopyText = fullText
        )
    }

    private fun probeRedirects(startUrl: String, userAgent: String): String {
        val hops = mutableListOf<String>()
        var current = startUrl
        runCatching {
            for (hop in 0 until 5) {
                val req = Request.Builder()
                    .url(current)
                    .tag(EntryOriginTag::class.java, EntryOriginTag(startUrl))
                    .header("Range", "bytes=0-0")
                    .header("User-Agent", userAgent)
                    .get()
                    .build()
                probeClient.newCall(req).execute().use { resp ->
                    val code = resp.code
                    val contentType = resp.header("Content-Type").orEmpty().substringBefore(';')
                    val location = resp.header("Location")
                    val host = resp.request.url.host
                    hops.add("[$code $host${if (contentType.isNotBlank()) " $contentType" else ""}]")
                    if (code in 300..399 && !location.isNullOrBlank()) {
                        val resolved = resp.request.url.resolve(location)?.toString() ?: location
                        current = resolved
                    } else {
                        val len = resp.header("Content-Range") ?: resp.header("Content-Length") ?: "-"
                        hops.add("len=$len")
                        return hops.joinToString(" → ")
                    }
                }
            }
        }.onFailure { err ->
            hops.add("ERR(${err.javaClass.simpleName}: ${err.message})")
        }
        return hops.joinToString(" → ").ifBlank { "探测无响应" }
    }
}

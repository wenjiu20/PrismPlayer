package com.prism.player.core.player

import android.content.Context
import android.view.Surface
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val PRISM_DEFAULT_USER_AGENT: String
    get() = com.prism.player.core.network.PrismUserAgent.default

data class SubtitleCue(
    val text: String = "",
    val bitmap: android.graphics.Bitmap? = null,
    val widthFraction: Float = 0f,
    val isTopAligned: Boolean = false
)

enum class EngineType(val label: String, val shortLabel: String) {
    MPV("libmpv", "MPV"),
    MEDIA3("ExoPlayer / Media3", "Media3")
}

enum class VideoScaleMode(val label: String) {
    FIT("适应"),
    FILL("填充"),
    STRETCH("拉伸")
}

enum class VoPreset(val label: String, val mpvValue: String) {
    DEFAULT("默认 (gpu)", "gpu"),
    GPU_NEXT("gpu-next (libplacebo)", "gpu-next")
}

enum class HwdecMode(val label: String, val mpvValue: String, val description: String) {
    AUTO("自动", "auto", "普通视频优先直出，识别到 HDR 或开启增强时优先拷帧，杜比 P5 优先保色"),
    MEDIACODEC_DIRECT("HW · 硬件直出", "mediacodec", "零拷贝，适合原画播放。开启 GPU 增强时使用拷帧"),
    MEDIACODEC_COPY("HW+ · 硬件兼容", "mediacodec-copy", "Copy 将硬解帧交给 GPU。部分设备会直接输出 HDR10 基础层，取决于片源和解码器"),
    SOFTWARE("SW · 软件解码", "no", "CPU 解码，兼容性优先，4K 高倍速负载较高")
}

enum class DolbyOutputPolicy(val label: String, val description: String) {
    AUTO("系统优先（推荐）", "优先设备原生杜比硬解；无原生时 P5/P7/P8 走零拷贝 GPU 映射，异常切 MPV"),
    HDR_BASE_FALLBACK("优先 HDR10", "P7 / P8.1 优先播放 HDR10 基础层。P5 保留杜比，HLG / SDR 不强转"),
    NATIVE_ONLY("仅原生硬解", "严格使用设备原生杜比解码，不降级基础层")
}

enum class ResumeSeekMode(val label: String, val description: String) {
    FAST("快速续播（关键帧）", "拖动或续播秒出画面，大原盘推荐"),
    ACCURATE("精确续播（逐帧定位）", "精准定位到指定毫秒，略微增加大文件起跳延迟")
}

enum class ExoDvToneMapMode(
    val label: String,
    val shortLabel: String,
    val description: String
) {
    BT2390_ADAPTIVE("BT.2390+ 自适应（默认）", "BT.2390+", "按场景亮度自动提亮暗部，高光平滑过渡"),
    BT2446A("BT.2446A (libplacebo)", "BT.2446A", "对照 MPV 的 ITU-R BT.2446A 曲线，影院感偏沉稳")
}

enum class ToneMappingMode(
    val label: String,
    val mpvToneMapping: String,
    val mpvTargetColorspaceHint: String
) {
    OFF("自动（跟随 MPV）", "auto", "auto"),
    BT2446A("BT.2446A", "bt.2446a", "no"),
    SPLINE("Spline", "spline", "no"),
    BT2390("BT.2390", "bt.2390", "no"),
    HABLE("Hable", "hable", "no"),
    MOBIUS("Mobius", "mobius", "no"),
    REINHARD("Reinhard", "reinhard", "no")
}

enum class MpvSuperResMode(
    val label: String,
    val shortLabel: String,
    val description: String,
    val shaderAssets: List<String>
) {
    OFF("关闭", "原画直出", "不启用超分着色器，保留片源原始像素", emptyList()),
    ANIME4K_FAST(
        "轻量锐化",
        "轻量锐化",
        "单级边缘轮廓修复，低功耗不发热，适合日常追番",
        listOf(
            "Anime4K_Clamp_Highlights.glsl",
            "Anime4K_Restore_CNN_S.glsl"
        )
    ),
    ANIME4K_MODE_A(
        "均衡增强（推荐）",
        "均衡增强",
        "双级纹理重构叠加低清 2× 超分，兼顾 720p/1080p 清晰度与续航",
        listOf(
            "Anime4K_Clamp_Highlights.glsl",
            "Anime4K_Restore_CNN_M.glsl",
            "Anime4K_Restore_CNN_S.glsl",
            "Anime4K_Upscale_CNN_x2_S.glsl",
            "Anime4K_AutoDownscalePre_x2.glsl",
            "Anime4K_AutoDownscalePre_x4.glsl"
        )
    ),
    ANIME4K_MODE_B(
        "极致超分",
        "极致超分",
        "深度卷积细节还原与 2× 超分，线条更锐利通透，适合旗舰 GPU",
        listOf(
            "Anime4K_Clamp_Highlights.glsl",
            "Anime4K_Restore_CNN_VL.glsl",
            "Anime4K_Upscale_CNN_x2_M.glsl",
            "Anime4K_AutoDownscalePre_x2.glsl",
            "Anime4K_AutoDownscalePre_x4.glsl"
        )
    ),
    ANIME4K_MODE_C(
        "降噪柔化",
        "降噪柔化",
        "抑制压缩蚊噪与锯齿并柔化画面，适合老番及低码率片源",
        listOf(
            "Anime4K_Clamp_Highlights.glsl",
            "Anime4K_Restore_CNN_Soft_M.glsl",
            "Anime4K_Upscale_Denoise_CNN_x2_M.glsl",
            "Anime4K_AutoDownscalePre_x2.glsl",
            "Anime4K_AutoDownscalePre_x4.glsl"
        )
    )
}

enum class MpvInterpolationMode(
    val label: String,
    val shortLabel: String,
    val description: String,
    val tscale: String
) {
    OFF("关闭", "关闭", "跟随系统当前刷新率输出", ""),
    SYNC_ONLY("帧率同步（整数倍锁刷）", "帧率同步", "调用 Android 原生无闪烁刷新率匹配（如 24fps→120Hz 5倍整数同步），防抖动、零闪屏零重影", "")
}

data class PlaybackRenderConfig(
    val p5Fast: Boolean = true,
    val voPreset: VoPreset = VoPreset.DEFAULT,
    val hwdecMode: HwdecMode = HwdecMode.MEDIACODEC_DIRECT,
    val dolbyOutputPolicy: DolbyOutputPolicy = DolbyOutputPolicy.AUTO,
    val exoDvToneMapMode: ExoDvToneMapMode = ExoDvToneMapMode.BT2390_ADAPTIVE,
    val mpvPreferHdrBase: Boolean = false,
    val toneMappingMode: ToneMappingMode = ToneMappingMode.OFF,
    val mpvSuperResMode: MpvSuperResMode = MpvSuperResMode.OFF,
    val mpvInterpolationMode: MpvInterpolationMode = MpvInterpolationMode.OFF,
    val audioDownmixStereo: Boolean = true,
    val bufferSizeMb: Int = 150,
    val maxBufferDurationSec: Int = 30,
    val diskCacheEnabled: Boolean = false,
    val diskCacheWifiOnly: Boolean = true,
    val diskCacheMaxMb: Int = 512,
    val instantStartEnabled: Boolean = true,
    val resumeSeekMode: ResumeSeekMode = ResumeSeekMode.FAST,
    val preferredAudioLang: String = "chi",
    val preferredSubLang: String = "chi",
    val subFontScale: Double = 1.0,
    val fitBitmapSubs: Boolean = true,
    val subAssOverride: Boolean = false,
    val enableExternalSubtitles: Boolean = true,
    val enableEmbeddedSubtitles: Boolean = true,
    val subTextColorHex: String = "#FFFFFF",
    val subBgColorHex: String = "#00000000",
    val subBorderSize: Float = 2.0f,
    val subOpacity: Float = 1.0f,
    val subBottomMargin: Int = 24,
    val subTopMargin: Int = 16,
    val subAvoidControls: Boolean = false,
    val isoPlayModeName: String = "AUTO_PROXY"
)

data class MediaSource(
    val uri: String,
    val displayName: String,
    /** 原始稳定入口 URL（如 Emby/Jellyfin/OpenList），用于预解析 302 后的签名过期续期。 */
    val entryUri: String = "",
    val userAgent: String = "",
    val authorization: String = "",
    /** 自定义附加请求头（Referer / Cookie 等），严禁覆盖 Host / Content-Length */
    val customHeaders: Map<String, String> = emptyMap(),
    val isLocalUri: Boolean = false,
    val isIsoHint: Boolean = false,
    /** 媒体服务器返回的 Container 字段（如 "iso" / "bluray"），用于 ISO 双重识别。 */
    val containerHint: String = "",
    /** 媒体服务器返回的 Path 字段（磁盘真实路径），用于 ISO / BDMV 双重识别。 */
    val pathHint: String = "",
    val serverId: String? = null,
    val serverName: String = "",
    val specLine: String = "",
    val hdrTag: String = "",
    val hasAssSubtitleHint: Boolean = false,
    val defaultAudioCodecHint: String = "",
    val mediaItemId: String? = null,
    val mediaSourceId: String? = null,
    val seriesId: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val imdbId: String? = null,
    val tmdbId: String? = null,
    val serverBaseUrl: String? = null,
    val serverAccessToken: String? = null,
    val serverUserId: String? = null,
    val serverProtocol: String? = null,
    val thumbnailUrl: String? = null,
    val allowNativeRedirects: Boolean = false
)

private val nativeVideoContainers = setOf("mp4", "mkv", "matroska", "mov", "webm", "m4v", "avi")
private val specialContainers = setOf(
    "iso", "bdmv", "bluray", "blu-ray", "dvd", "ifo", "mpls", "m3u", "m3u8", "hls", "mpd", "dash",
    "ts", "m2ts", "mts", "mpegts", "mpegtsraw"
)

internal fun MediaSource.canOpenDirectlyInMpv(): Boolean {
    if (!allowNativeRedirects || isLocalUri || isIsoHint || authorization.isNotBlank() ||
        customHeaders.isNotEmpty() || (entryUri.isNotBlank() && uri != entryUri) ||
        VideoTransformMath.isManifestUrl(uri) || VideoTransformMath.isManifestUrl(pathHint)
    ) return false
    val url = uri.toHttpUrlOrNull() ?: return false
    if (url.username.isNotEmpty() || url.password.isNotEmpty()) return false
    val host = url.host
    if (host == "localhost" || host.startsWith("127.") || host == "::1") return false
    val containers = containerHint.lowercase().split(',').map { it.trim() }.filter { it.isNotEmpty() }
    if (containers.any { it in specialContainers }) return false
    val paths = listOf(url.pathSegments.joinToString("/"), pathHint.substringBefore('?').substringBefore('#'))
        .map { it.replace('\\', '/').lowercase() }
    if (paths.any { "/bdmv/" in "/$it/" || "/video_ts/" in "/$it/" ||
            it.substringAfterLast('.', "") in specialContainers }) return false
    if (containers.any { it in nativeVideoContainers }) return true
    // A .strm pointer by itself does not tell us whether it targets a file, disc or playlist.
    return containers.all { it == "strm" } &&
        paths.any { it.substringAfterLast('.', "") in nativeVideoContainers }
}

data class TrackInfo(
    val id: String,
    val title: String,
    val rawTitle: String = "",
    val language: String = "",
    val codec: String = "",
    val isSelected: Boolean = false,
    val isOff: Boolean = false
)

data class PlaybackState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val firstFrameRendered: Boolean = false,
    val isEnded: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val diskCachedMs: Long = 0L,
    val diskCachedBytes: Long = 0L,
    val diskCachedRanges: List<Pair<Float, Float>> = emptyList(),
    val diskCacheActive: Boolean = false,
    val speed: Float = 1.0f,
    val audioDelaySec: Double = 0.0,
    val subDelaySec: Double = 0.0,
    val subScale: Double = 1.0,
    val subPos: Int = 100,
    val audioTracks: List<TrackInfo> = emptyList(),
    val subtitleTracks: List<TrackInfo> = emptyList(),
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val gpuScalesVideo: Boolean = false,
    val videoPixelWidthHeightRatio: Float = 1.0f,
    val errorMessage: String? = null,
    val currentSource: MediaSource? = null,
    val activeSubtitleCues: List<SubtitleCue> = emptyList()
)

data class DiagnosticsSnapshot(
    val engineType: EngineType = EngineType.MPV,
    val voConfigured: String = "-",
    val currentVo: String = "-",
    val hwdecConfigured: String = "-",
    val hwdecCurrent: String = "-",
    val videoCodec: String = "-",
    val width: Int = 0,
    val height: Int = 0,
    val pixelFormat: String = "-",
    val hwPixelFormat: String = "-",
    val colormatrix: String = "-",
    val primaries: String = "-",
    val gamma: String = "-",
    val sigPeak: String = "-",
    val toneMapping: String = "-",
    val targetColorspaceHint: String = "-",
    val targetPeak: String = "-",
    val targetTrc: String = "-",
    val targetPrim: String = "-",
    val dvProfileLabel: String = "",
    val dvP5Mapping: Boolean = false,
    val audioCodec: String = "-",
    val audioChannels: String = "-",
    val compatSummary: String = "",
    val speedTargetFps: String = "-",
    val enhancementStatus: String = "",
    val superResStatus: String = "",
    val superResActive: Boolean = false,
    val superResWarning: Boolean = false,
    val syncInterpStatus: String = "",
    val estimatedVfFps: String = "-",
    val containerFps: String = "-",
    val frameDropCount: String = "0",
    val voDropFrameCount: String = "0",
    val pausedForCache: Boolean = false,
    val cacheBufferingState: String = "-",
    val demuxerCacheDuration: String = "-",
    val isBuffering: Boolean = false
)

data class EngineCapabilities(
    val mpvVersion: String = "探测中...",
    val ffmpegVersion: String = "-",
    val mpvConfiguration: String = "",
    val supportsGpuNext: Boolean? = null,
    val gpuNextDetail: String = "等待探测",
    val supportsLibdovi: Boolean? = null,
    val libdoviDetail: String = "等待探测",
    val supportsLibbluray: Boolean? = null,
    val libblurayDetail: String = "等待探测",
    val supportsP5HwRpu: Boolean = false,
    val p5HwRpuDetail: String = "内置 dev.jdtech.mpv:libmpv 1.0.0 未含 Vidzer RPU/P010 补丁（P5 保持软解保护）",
    val protocolsSummary: String = "-",
    val formattedReport: String = "正在检测 libmpv 编译特性..."
)

data class EngineLogLine(
    val timestampMs: Long = System.currentTimeMillis(),
    val level: String,
    val prefix: String,
    val text: String
) {
    fun format(): String {
        val time = synchronized(TIME_FMT) { TIME_FMT.format(Date(timestampMs)) }
        return "[$time] [$level] [$prefix] ${text.trimEnd()}"
    }

    companion object {
        private val TIME_FMT = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    }
}

data class RecentPlaybackItem(
    val source: MediaSource,
    val lastPositionMs: Long,
    val durationMs: Long,
    val engineType: EngineType,
    val timestampMs: Long = System.currentTimeMillis()
)

interface PlaybackEngine {
    val engineType: EngineType
    val state: StateFlow<PlaybackState>
    val diagnostics: StateFlow<DiagnosticsSnapshot>
    val capabilities: StateFlow<EngineCapabilities>
    val logs: StateFlow<List<EngineLogLine>>
    val renderConfig: StateFlow<PlaybackRenderConfig>

    fun initialize(context: Context)
    fun attachSurface(surface: Surface, width: Int, height: Int)
    fun resizeSurface(width: Int, height: Int)
    fun detachSurface()
    fun open(source: MediaSource, startPositionMs: Long = 0L, startPaused: Boolean = false)
    fun play()
    fun pause()
    fun stop() {}
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun setSpeed(speed: Float)
    fun selectAudioTrack(trackId: String)
    fun selectSubtitleTrack(trackId: String)
    fun addExternalSubtitle(context: Context, uriOrPath: String)
    fun setAudioDelay(seconds: Double) {}
    fun setSubtitleDelay(seconds: Double) {}
    fun setSubtitleScale(scale: Double) {}
    fun setSubtitlePos(pos: Int) {}
    fun setNativeZoom(factor: Float) {}
    fun setVideoScaleMode(mode: VideoScaleMode) {}
    fun setVideoTransform(rotationDeg: Int, mirrorX: Boolean) {}
    fun currentExactPositionMs(): Long = state.value.positionMs
    fun activeResolvedUrl(): String? = null
    fun isEffectivelyPaused(): Boolean = !state.value.isPlaying && !state.value.isBuffering && state.value.errorMessage == null
    fun setPendingTransferTuning(speed: Float, audioDelaySec: Double, subDelaySec: Double) {}
    fun updateRenderConfig(config: PlaybackRenderConfig)
    fun clearLogs()
    fun release()
}

fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSeconds = ms / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

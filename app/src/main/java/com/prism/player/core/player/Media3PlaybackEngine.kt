package com.prism.player.core.player

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.common.ColorInfo
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.text.Cue
import androidx.media3.common.util.TimestampAdjuster
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import androidx.media3.extractor.ts.ElementaryStreamReader
import androidx.media3.extractor.ts.PesReader
import androidx.media3.extractor.ts.TsExtractor
import androidx.media3.extractor.ts.TsPayloadReader
import androidx.media3.exoplayer.NoSampleRenderer
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.AssHandlerConfig
import io.github.peerless2012.ass.media.kt.withAssMkvSupport
import io.github.peerless2012.ass.media.parser.AssSubtitleParserFactory
import io.github.peerless2012.ass.media.type.AssRenderType
import com.prism.player.core.network.CrossOriginAuthStrippingInterceptor
import com.prism.player.core.network.RefreshResult
import com.prism.player.core.network.SignedUrlException
import com.prism.player.core.network.SignedUrlExpiry
import com.prism.player.core.network.SignedUrlRenewalInterceptor
import com.prism.player.core.network.SignedUrlSession
import com.prism.player.core.network.redactSensitiveUrl
import com.prism.player.core.network.sameOrigin
import com.prism.player.core.settings.AssRenderMode
import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer
import androidx.media3.decoder.ffmpeg.FfmpegLibrary
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.RendererConfiguration
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.audio.MediaCodecAudioRenderer
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource as ExoMediaSource
import androidx.media3.exoplayer.source.SampleStream
import androidx.media3.exoplayer.text.TextOutput
import androidx.media3.exoplayer.text.TextRenderer
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okio.buffer
import java.io.BufferedReader
import java.io.InputStreamReader
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

@OptIn(UnstableApi::class)
private fun isGpuRpuEligible(fmt: Format, policy: DolbyOutputPolicy): Boolean {
    val profile = DolbyVisionPolicyLogic.classifyDvFormat(fmt.sampleMimeType, fmt.codecs)
    if (DolbyVisionPolicyLogic.effectivePolicy(policy, profile) != DolbyOutputPolicy.AUTO) return false
    if (fmt.drmInitData != null || android.os.Build.VERSION.SDK_INT < 29 || !DvP5RpuSurface.isSupported()) {
        return false
    }
    return when (profile) {
        DvProfile.PROFILE_5 -> true
        DvProfile.PROFILE_8 -> fmt.colorInfo?.colorTransfer != C.COLOR_TRANSFER_HLG
        DvProfile.PROFILE_7 -> fmt.colorInfo?.colorTransfer != C.COLOR_TRANSFER_HLG
        else -> false
    }
}

@OptIn(UnstableApi::class)
class Media3PlaybackEngine(private val screenPixelCount: () -> Int = { 1920 * 1080 }) : PlaybackEngine {
    override val engineType: EngineType = EngineType.MEDIA3

    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _diagnostics = MutableStateFlow(DiagnosticsSnapshot(engineType = EngineType.MEDIA3))
    override val diagnostics: StateFlow<DiagnosticsSnapshot> = _diagnostics.asStateFlow()

    private val _capabilities = MutableStateFlow(
        EngineCapabilities(
            mpvVersion = "ExoPlayer / Media3 1.9.5",
            ffmpegVersion = "Platform MediaCodec",
            supportsGpuNext = false,
            gpuNextDetail = "Media3 使用 SurfaceFlinger 原生硬件合成，不走 libplacebo",
            supportsLibdovi = true,
            libdoviDetail = "支持系统级 MediaCodec 杜比视界直出（取决于设备芯片/ROM）",
            supportsLibbluray = false,
            libblurayDetail = "ExoPlayer 不支持蓝光 ISO 原盘解析，请切换至 libmpv",
            protocolsSummary = "http, https, hls, dash, content, file",
            formattedReport = "Media3 (ExoPlayer 1.9.5) 原生硬解 + libass 特效字幕 + BD-ISO MPEG-TS 已就绪"
        )
    )
    override val capabilities: StateFlow<EngineCapabilities> = _capabilities.asStateFlow()

    internal var sessionAssRenderMode = AssRenderMode.CANVAS

    /** 由 DualEngineController 在每次 open/切核前注入本次起播尝试；finished 后自动失效，无需手动清理。 */
    @Volatile
    internal var startup: StartupAttempt? = null

    /** 仅供 OkHttp 网络拦截器读取：只统计当前这一次起播尝试的请求。 */
    @Volatile
    private var activeStartupAttempt: StartupAttempt? = null

    private fun createAssHandler(type: AssRenderType, pixelLimit: Int) = AssHandler(
        type,
        AssHandlerConfig(cacheSize = 64, maxRenderPixels = pixelLimit)
    )

    private val _activeAssHandler = MutableStateFlow(createAssHandler(AssRenderType.OVERLAY_CANVAS, screenPixelCount()))
    val activeAssHandler = _activeAssHandler.asStateFlow()
    private val assHandler get() = _activeAssHandler.value

    private val _hasActiveAssTrack = MutableStateFlow(false)
    val hasActiveAssTrack: StateFlow<Boolean> = _hasActiveAssTrack.asStateFlow()

    private val _logs = MutableStateFlow<List<EngineLogLine>>(emptyList())
    override val logs: StateFlow<List<EngineLogLine>> = _logs.asStateFlow()

    private val _renderConfig = MutableStateFlow(PlaybackRenderConfig())
    override val renderConfig: StateFlow<PlaybackRenderConfig> = _renderConfig.asStateFlow()

    /** 当 STATE_READY 后检测到存在音频流但无任何可用解码器/输出失败时，触发静默回退至 libmpv。 */
    private val _unsupportedAudioFallback = MutableStateFlow<String?>(null)
    val unsupportedAudioFallback: StateFlow<String?> = _unsupportedAudioFallback.asStateFlow()

    data class DvP5FallbackRequest(
        val uri: String,
        val positionMs: Long,
        val wasPaused: Boolean,
        val reason: String
    )

    private val _dvP5FallbackEvent = MutableStateFlow<DvP5FallbackRequest?>(null)
    val dvP5FallbackEvent: StateFlow<DvP5FallbackRequest?> = _dvP5FallbackEvent.asStateFlow()

    @Volatile
    private var autoFallbackAllowedForCurrentOpen: Boolean = false
    fun setAutoFallbackAllowed(allowed: Boolean) {
        if (autoFallbackAllowedForCurrentOpen != allowed) frameDrops.reset()
        autoFallbackAllowedForCurrentOpen = allowed
    }

    @Volatile
    private var dvP5RejectionHandledForSeq: Long = -1L
    private val p5RpuTracker = DolbyVisionRpuParser.RpuTracker()

    @Volatile
    private var audioDelayUs: Long = 0L

    @Volatile
    private var subtitleDelayUs: Long = 0L

    private data class PendingTuning(val speed: Float, val audioDelaySec: Double, val subDelaySec: Double)
    @Volatile
    private var pendingTuning: PendingTuning? = null

    private var subtitleDelayRefreshRunnable: Runnable? = null

    @Volatile
    private var ffmpegAudioAvailable: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pollJob: Job? = null

    private var appContext: Context? = null
    private var exoPlayer: ExoPlayer? = null
    private var trackSelector: DefaultTrackSelector? = null
    @Volatile private var openDolbyPolicy = DolbyOutputPolicy.AUTO
    @Volatile private var outputMapping = "系统输出"
    @Volatile private var p5Surface: DvP5RpuSurface? = null
    @Volatile private var p5ScaleMode = VideoScaleMode.FIT
    @Volatile private var p5RotationDeg = 0
    @Volatile private var p5MirrorX = false
    @Volatile private var p5Zoom = 1f
    private var attachedSurface: Surface? = null
    @Volatile private var lastSurfaceW: Int = 0
    @Volatile private var lastSurfaceH: Int = 0
    @Volatile private var lastAssOverlayW: Int = 0
    @Volatile private var lastAssOverlayH: Int = 0
    private var currentTracks: Tracks = Tracks.EMPTY

    fun updateAssOverlaySize(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        if (lastAssOverlayW == width && lastAssOverlayH == height &&
            assHandler.surfaceSize.width == width && assHandler.surfaceSize.height == height
        ) {
            return
        }
        lastAssOverlayW = width
        lastAssOverlayH = height
        runOnMain {
            syncAssSurfaceSize(triggerRender = _hasActiveAssTrack.value)
        }
    }

    private fun syncAssSurfaceSize(triggerRender: Boolean = false) {
        val resolved = AssSurfaceSizeLogic.resolveValidSurfaceSize(
            assOverlayW = lastAssOverlayW,
            assOverlayH = lastAssOverlayH,
            surfaceW = lastSurfaceW,
            surfaceH = lastSurfaceH,
            videoW = _state.value.videoWidth,
            videoH = _state.value.videoHeight
        ) ?: return
        val (w, h) = resolved
        // AssHandler.onSurfaceSizeChanged computes renderSize and calls render?.setFrameSize(...) internally.
        assHandler.onSurfaceSizeChanged(w, h)
        if (triggerRender) {
            val t = assHandler.videoTime
            if (t >= 0L) {
                assHandler.videoTimeCallback?.invoke(t)
            }
        }
    }
    private var currentPlaybackState: Int = Player.STATE_IDLE
    private val trackMap = mutableMapOf<String, Pair<Tracks.Group, Int>>()
    private val externalSubtitles = mutableListOf<MediaItem.SubtitleConfiguration>()

    private var videoDecoderName: String = "-"
    private var videoCodecMime: String = "-"
    private var videoDvProfileLabel: String = ""
    private var videoFps: String = "-"
    private var colorInfoText: Triple<String, String, String> = Triple("-", "-", "-")
    private var droppedFramesTotal: Long = 0L
    private val frameDrops = SustainedFrameDrops()
    private val _dropFallback = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 1)
    internal val dropFallback: kotlinx.coroutines.flow.SharedFlow<String> = _dropFallback

    private fun checkSustainedDrops(player: ExoPlayer) {
        val current = _state.value
        val uri = current.currentSource?.uri
        val counters = player.videoDecoderCounters
        if (!autoFallbackAllowedForCurrentOpen || !player.isPlaying || !current.firstFrameRendered ||
            attachedSurface?.isValid != true || counters == null || uri == null || current.errorMessage != null) {
            frameDrops.reset()
            return
        }
        counters.ensureUpdated()
        if (frameDrops.sample(android.os.SystemClock.elapsedRealtime(),
                counters.renderedOutputBufferCount, counters.droppedBufferCount)) {
            _dropFallback.tryEmit(uri)
        }
    }
    private var lastHudLogMs: Long = 0L
    private val openSeq = AtomicLong(0L)
    @Volatile
    private var activeUrlSession: SignedUrlSession? = null
    @Volatile
    private var fallbackPrepareAttemptedForSeq: Long = -1L
    @Volatile
    private var userDisabledSubForSeq: Long = -1L
    @Volatile
    private var autoSubSelectedForSeq: Long = -1L
    @Volatile
    private var activeDiskCacheEnabled: Boolean = false
    @Volatile
    private var activeDiskCacheKey: String = ""
    @Volatile
    private var activeCacheDataSourceFactory: CacheDataSource.Factory? = null
    @Volatile
    private var activeDiskPrefetchUri: String = ""
    @Volatile
    private var activeDiskTotalBytes: Long = -1L

    @Volatile
    private var activeIsoSeekUri: String? = null
    @Volatile
    private var activeIsoSeekIndex: com.prism.player.core.disc.ClpiSeekIndex? = null

    internal fun setActiveIsoSeekIndex(uri: String?, index: com.prism.player.core.disc.ClpiSeekIndex?) {
        activeIsoSeekUri = uri
        activeIsoSeekIndex = index
    }
    // Only the primary playback reader advances this cursor. Never include subtitle or writer I/O.
    @Volatile private var playbackReadEnd = -1L
    private var diskPrefetchJob: Job? = null
    @Volatile
    private var activeCacheWriter: CacheWriter? = null

    private val probeOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addNetworkInterceptor(CrossOriginAuthStrippingInterceptor { activeUrlSession?.entryUrl })
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(SignedUrlRenewalInterceptor { activeUrlSession })
            .addNetworkInterceptor(CrossOriginAuthStrippingInterceptor {
                activeUrlSession?.entryUrl ?: _state.value.currentSource?.entryUri?.ifBlank { _state.value.currentSource?.uri }
            })
            // 起播探测：只记录当前尝试的第一个成功非空响应，重定向与首字节时间，不预读、不改行为。
            .addNetworkInterceptor { chain ->
                val tracker = activeStartupAttempt?.request()
                val resp = chain.proceed(chain.request())
                if (tracker == null) return@addNetworkInterceptor resp
                if (resp.code in 300..399) {
                    tracker.redirect()
                    return@addNetworkInterceptor resp
                }
                if (!resp.isSuccessful) return@addNetworkInterceptor resp
                val startupBody = resp.body ?: return@addNetworkInterceptor resp
                val firstByteSource = object : okio.ForwardingSource(startupBody.source()) {
                    override fun read(sink: okio.Buffer, byteCount: Long): Long {
                        val read = super.read(sink, byteCount)
                        if (read > 0L) tracker.firstByte()
                        return read
                    }
                }
                resp.newBuilder()
                    .body(
                        object : okhttp3.ResponseBody() {
                            override fun contentType() = startupBody.contentType()
                            override fun contentLength() = startupBody.contentLength()
                            override fun source() = firstByteSource.buffer()
                        }
                    )
                    .build()
            }
            .addNetworkInterceptor { chain ->
                val resp = chain.proceed(chain.request())
                val body = resp.body ?: return@addNetworkInterceptor resp
                val countingSource = object : okio.ForwardingSource(body.source()) {
                    override fun read(sink: okio.Buffer, byteCount: Long): Long {
                        val read = super.read(sink, byteCount)
                        if (read > 0L) {
                            PrismNetworkMeter.recordRemoteBytes(read)
                        }
                        return read
                    }
                }
                val wrappedBody = object : okhttp3.ResponseBody() {
                    override fun contentType() = body.contentType()
                    override fun contentLength() = body.contentLength()
                    override fun source() = countingSource.buffer()
                }
                resp.newBuilder()
                    .body(wrappedBody)
                    .build()
            }
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val loopbackOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .retryOnConnectionFailure(true)
            .followRedirects(false)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build()
    }

    override fun initialize(context: Context) {
        appContext = context.applicationContext
        runOnMain {
            val renderType = when (sessionAssRenderMode) {
                AssRenderMode.CANVAS -> AssRenderType.OVERLAY_CANVAS
                AssRenderMode.OPEN_GL -> AssRenderType.OVERLAY_OPEN_GL
            }
            // 渲染上限随屏幕变化，实际尺寸仍按字幕视图计算。旋转或缩放不重建播放器。
            val pixelLimit = screenPixelCount()
            if (assHandler.renderType != renderType || assHandler.config.maxRenderPixels != pixelLimit) {
                if (exoPlayer != null) stop()
                releasePlayer()
                _activeAssHandler.value = createAssHandler(renderType, pixelLimit)
            }
            if (exoPlayer != null) return@runOnMain
            val cfg = _renderConfig.value
            val maxBufMs = (cfg.maxBufferDurationSec.coerceIn(15, 120) * 1000)
            val minBufMs = minOf(maxBufMs, if (cfg.instantStartEnabled) 10_000 else 20_000)
            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    minBufMs,
                    maxBufMs,
                    if (cfg.instantStartEnabled) 300 else 2_500,
                    if (cfg.instantStartEnabled) 1_500 else 5_000
                )
                .setTargetBufferBytes(cfg.bufferSizeMb.coerceIn(32, 192) * 1024 * 1024)
                .setPrioritizeTimeOverSizeThresholds(false)
                .build()
            val ffmpegVer = runCatching {
                val ok = FfmpegLibrary.isAvailable()
                ffmpegAudioAvailable = ok
                if (ok) FfmpegLibrary.getVersion() ?: "available" else "unavailable"
            }.getOrElse {
                ffmpegAudioAvailable = false
                "error:${it.message}"
            }
            Log.i("PrismHUD", "Media3 FFmpeg 音频软解: available=$ffmpegAudioAvailable version=$ffmpegVer")
            addLog("info", "media3-ffmpeg", "FFmpeg 音频软解扩展: available=$ffmpegAudioAvailable version=$ffmpegVer")
            _capabilities.update {
                it.copy(
                    ffmpegVersion = if (ffmpegAudioAvailable) "FFmpeg ($ffmpegVer)" else "Platform MediaCodec",
                    formattedReport = if (ffmpegAudioAvailable) {
                        "Media3 (ExoPlayer 1.9.5) 硬解视频 + FFmpeg 音频软解 + libass 特效字幕 + BD-ISO MPEG-TS 已就绪"
                    } else {
                        "Media3 (ExoPlayer 1.9.5) 原生硬解 + libass 特效字幕 + BD-ISO MPEG-TS 已就绪"
                    }
                )
            }

            // Always register our runtime-gated stereo downmix processor and keep FFmpeg available
            // when downmix is enabled so compressed 5.1/7.1 tracks are decoded & downmixed cleanly.
            val extMode = DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            var rawDefaultAudioSink: DefaultAudioSink? = null
            val renderersFactory = object : DefaultRenderersFactory(context.applicationContext) {
                override fun buildVideoRenderers(
                    context: Context,
                    extensionRendererMode: Int,
                    mediaCodecSelector: MediaCodecSelector,
                    enableDecoderFallback: Boolean,
                    eventHandler: Handler,
                    eventListener: VideoRendererEventListener,
                    allowedVideoJoiningTimeMs: Long,
                    out: ArrayList<Renderer>
                ) {
                    out.add(
                        PrismMediaCodecVideoRenderer(
                            context = context,
                            codecAdapterFactory = p5AdapterFactory(codecAdapterFactory),
                            mediaCodecSelector = mediaCodecSelector,
                            allowedVideoJoiningTimeMs = allowedVideoJoiningTimeMs,
                            enableDecoderFallback = enableDecoderFallback,
                            eventHandler = eventHandler,
                            eventListener = eventListener,
                            rpuTracker = p5RpuTracker,
                            policyProvider = { openDolbyPolicy },
                            onLog = { level, tag, msg -> addLog(level, tag, msg) }
                        )
                    )
                }

                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean
                ): AudioSink {
                    val base = DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .setAudioProcessors(
                            arrayOf(
                                PrismStereoDownmixAudioProcessor(
                                    enabledProvider = { _renderConfig.value.audioDownmixStereo }
                                )
                            )
                        )
                        .build()
                    rawDefaultAudioSink = base
                    return PrismAudioSink(
                        delegate = base,
                        downmixEnabledProvider = { _renderConfig.value.audioDownmixStereo },
                        audioDelayUsProvider = { audioDelayUs }
                    )
                }

                override fun buildAudioRenderers(
                    context: Context,
                    extensionRendererMode: Int,
                    mediaCodecSelector: MediaCodecSelector,
                    enableDecoderFallback: Boolean,
                    audioSink: AudioSink,
                    eventHandler: Handler,
                    eventListener: AudioRendererEventListener,
                    out: ArrayList<Renderer>
                ) {
                    if (ffmpegAudioAvailable) {
                        val ffmpegRenderer = FfmpegAudioRenderer(eventHandler, eventListener, audioSink)
                        out.add(
                            PassthroughDeferringAudioRenderer(
                                delegate = ffmpegRenderer,
                                downmixEnabledProvider = { _renderConfig.value.audioDownmixStereo },
                                rawSinkSupportsFormat = { fmt -> rawDefaultAudioSink?.supportsFormat(fmt) == true }
                            )
                        )
                    }
                    out.add(
                        MediaCodecAudioRenderer(
                            context,
                            codecAdapterFactory,
                            mediaCodecSelector,
                            enableDecoderFallback,
                            eventHandler,
                            eventListener,
                            audioSink
                        )
                    )
                }

                override fun buildTextRenderers(
                    context: Context,
                    output: TextOutput,
                    outputLooper: Looper,
                    extensionRendererMode: Int,
                    out: ArrayList<Renderer>
                ) {
                    out.add(
                        DelayableTextRenderer(
                            delegate = TextRenderer(output, outputLooper),
                            delayUsProvider = { subtitleDelayUs }
                        )
                    )
                }

                override fun buildMiscellaneousRenderers(
                    context: Context,
                    eventHandler: Handler,
                    extensionRendererMode: Int,
                    out: ArrayList<Renderer>
                ) {
                    super.buildMiscellaneousRenderers(context, eventHandler, extensionRendererMode, out)
                    out.add(PrismAssRenderer(assHandler) { subtitleDelayUs })
                }
            }
                .setExtensionRendererMode(extMode)
                .setEnableDecoderFallback(true)
                .setMediaCodecSelector(MediaCodecSelector.DEFAULT)
            val selector = DefaultTrackSelector(context.applicationContext).apply {
                setParameters(
                    buildUponParameters()
                        .setExceedVideoConstraintsIfNecessary(true)
                        .setExceedRendererCapabilitiesIfNecessary(true)
                        .setAllowVideoNonSeamlessAdaptiveness(true)
                        .apply {
                            if (cfg.preferredAudioLang != "auto") setPreferredAudioLanguage(cfg.preferredAudioLang)
                            if (cfg.preferredSubLang != "auto" && cfg.preferredSubLang != "off") setPreferredTextLanguage(cfg.preferredSubLang)
                        }
                )
            }
            trackSelector = selector
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
            val player = ExoPlayer.Builder(context.applicationContext, renderersFactory)
                .setTrackSelector(selector)
                .setLoadControl(loadControl)
                .setAudioAttributes(audioAttrs, true)
                .build()
            player.setSeekParameters(
                if (cfg.resumeSeekMode == ResumeSeekMode.ACCURATE) SeekParameters.EXACT else SeekParameters.CLOSEST_SYNC
            )
            exoPlayer = player
            assHandler.init(player)
            syncAssSurfaceSize()
            player.addListener(playerListener)
            player.addAnalyticsListener(analyticsListener)
            attachedSurface?.let { player.setVideoSurface(it) }
            addLog("info", "media3", "ExoPlayer / Media3 1.9.5 (libass + BD-ISO TS) 初始化完成")
            startPolling()
        }
    }

    override fun attachSurface(surface: Surface, width: Int, height: Int) {
        attachedSurface = surface
        if (width > 0 && height > 0) {
            lastSurfaceW = width
            lastSurfaceH = height
        }
        runOnMain {
            exoPlayer?.setVideoSurface(surface)
            syncAssSurfaceSize(triggerRender = _hasActiveAssTrack.value)
        }
    }

    override fun resizeSurface(width: Int, height: Int) {
        if (width > 0 && height > 0) {
            lastSurfaceW = width
            lastSurfaceH = height
        }
        p5Surface?.setDisplay(0f, p5ScaleMode.name)
        runOnMain {
            syncAssSurfaceSize(triggerRender = _hasActiveAssTrack.value)
        }
    }

    override fun detachSurface() {
        p5Surface?.redirect(null)
        val prev = attachedSurface
        attachedSurface = null
        runOnMain {
            if (prev != null) {
                exoPlayer?.clearVideoSurface(prev)
            } else {
                exoPlayer?.clearVideoSurface()
            }
        }
    }

    /**
     * Handles Blu-ray HDMV elementary stream types missing or misrouted by stock DefaultTsPayloadReaderFactory:
     * - 0x83: TrueHD with embedded AC-3 core -> filter to substream 0x76 AC-3 core only
     * - 0x84: HDMV E-AC-3 -> filter to substream 0x71 core only
     * - 0x85: DTS-HD High Resolution -> DTS-HD reader
     * - 0x86: DTS-HD Master Audio (otherwise misparsed as SCTE-35 splice info!) -> DTS-HD reader
     * All AC-3/E-AC-3/DTS readers are wrapped with SafeBluRayTsPayloadReader so false sync words
     * (e.g., Ac3Util.SAMPLE_RATE_BY_FSCOD2[3] AIOOBE) never crash the TsExtractor Loader.
     */
    private class SafeBluRayTsPayloadReader(
        private val streamType: Int,
        private val delegate: TsPayloadReader
    ) : TsPayloadReader {
        private var dropCurrentPes = false
        private var loggedParseError = false

        override fun init(
            timestampAdjuster: TimestampAdjuster,
            extractorOutput: androidx.media3.extractor.ExtractorOutput,
            idGenerator: TsPayloadReader.TrackIdGenerator
        ) {
            delegate.init(timestampAdjuster, extractorOutput, idGenerator)
        }

        override fun seek() {
            dropCurrentPes = false
            delegate.seek()
        }

        override fun consume(data: androidx.media3.common.util.ParsableByteArray, flags: Int) {
            if ((flags and TsPayloadReader.FLAG_PAYLOAD_UNIT_START_INDICATOR) != 0) {
                dropCurrentPes = if (
                    streamType == BluRayPesSubstreamLogic.STREAM_TYPE_BD_TRUEHD_AC3 ||
                    streamType == BluRayPesSubstreamLogic.STREAM_TYPE_BD_EAC3
                ) {
                    !BluRayPesSubstreamLogic.shouldAcceptPesPacket(streamType, data.data, data.position, data.limit())
                } else {
                    false
                }
                if (dropCurrentPes) {
                    data.setPosition(data.limit())
                    return
                }
            }
            if (dropCurrentPes) {
                data.setPosition(data.limit())
                return
            }
            try {
                delegate.consume(data, flags)
            } catch (e: RuntimeException) {
                if (e is ArrayIndexOutOfBoundsException || e is IllegalArgumentException || e is IllegalStateException) {
                    if (!loggedParseError) {
                        loggedParseError = true
                        PrismDiagLog.log(
                            "M3-TS",
                            "guarded audio stream=0x${streamType.toString(16)} err=${e.javaClass.simpleName}: ${e.message}"
                        )
                    }
                    delegate.seek()
                    data.setPosition(data.limit())
                } else {
                    throw e
                }
            }
        }
    }

    /**
     * Assembles Blu-ray HDMV PGS presentation graphic subtitles (stream type 0x90) from PES packets
     * into complete Display Sets ending with END_OF_DISPLAY_SET (0x80), feeding Media3's built-in PgsParser.
     */
    private class HdmvPgsSubtitleReader(
        private val esInfo: TsPayloadReader.EsInfo
    ) : ElementaryStreamReader {
        private val assembler = BluRayPgsAssembler.Assembler()
        private var output: androidx.media3.extractor.TrackOutput? = null
        private var scratch = ByteArray(4096)
        private var loggedError = false

        override fun seek() {
            assembler.reset()
        }

        override fun createTracks(
            extractorOutput: androidx.media3.extractor.ExtractorOutput,
            idGenerator: TsPayloadReader.TrackIdGenerator
        ) {
            idGenerator.generateNewId()
            val trackOut = extractorOutput.track(idGenerator.trackId, C.TRACK_TYPE_TEXT)
            trackOut.format(
                Format.Builder()
                    .setId(idGenerator.formatId)
                    .setContainerMimeType(MimeTypes.VIDEO_MP2T)
                    .setSampleMimeType(MimeTypes.APPLICATION_PGS)
                    .setLanguage(esInfo.language)
                    .setRoleFlags(esInfo.getRoleFlags())
                    .build()
            )
            output = trackOut
        }

        override fun packetStarted(pesTimeUs: Long, flags: Int) {
            assembler.onPacketStarted(
                if (pesTimeUs == C.TIME_UNSET) BluRayPgsAssembler.TIME_UNSET else pesTimeUs
            )
        }

        override fun consume(data: androidx.media3.common.util.ParsableByteArray) {
            val left = data.bytesLeft()
            if (left <= 0) return
            try {
                if (scratch.size < left) scratch = ByteArray(left)
                data.readBytes(scratch, 0, left)
                assembler.appendPesBytes(scratch, 0, left)
            } catch (e: RuntimeException) {
                if (!loggedError) {
                    loggedError = true
                    PrismDiagLog.log("M3-PGS", "consume error=${e.javaClass.simpleName}: ${e.message}")
                }
                assembler.reset()
                data.setPosition(data.limit())
            }
        }

        override fun packetFinished(isEndOfInput: Boolean) {
            val emitted = assembler.onPacketFinished() ?: return
            val (pts, sample) = emitted
            val out = output ?: return
            if (pts != BluRayPgsAssembler.TIME_UNSET && sample.isNotEmpty()) {
                val pba = androidx.media3.common.util.ParsableByteArray(sample)
                out.sampleData(pba, sample.size)
                out.sampleMetadata(pts, C.BUFFER_FLAG_KEY_FRAME, sample.size, 0, null)
            }
        }
    }

    private class BluRayTsPayloadReaderFactory(allowNonIdrKeyframes: Boolean = false) : TsPayloadReader.Factory {
        private val delegate = DefaultTsPayloadReaderFactory(
            DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS or
                DefaultTsPayloadReaderFactory.FLAG_IGNORE_SPLICE_INFO_STREAM or
                if (allowNonIdrKeyframes) DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES else 0
        )

        override fun createInitialPayloadReaders() = delegate.createInitialPayloadReaders()

        override fun createPayloadReader(
            streamType: Int,
            esInfo: TsPayloadReader.EsInfo
        ): TsPayloadReader? = when (streamType) {
            BluRayPgsAssembler.STREAM_TYPE_BD_PGS -> PesReader(HdmvPgsSubtitleReader(esInfo))
            0x83 -> delegate.createPayloadReader(TsExtractor.TS_STREAM_TYPE_AC3, esInfo)
                ?.let { SafeBluRayTsPayloadReader(streamType, it) }
            0x84 -> delegate.createPayloadReader(TsExtractor.TS_STREAM_TYPE_E_AC3, esInfo)
                ?.let { SafeBluRayTsPayloadReader(streamType, it) }
            0x85, 0x86 -> delegate.createPayloadReader(TsExtractor.TS_STREAM_TYPE_DTS_HD, esInfo)
                ?.let { SafeBluRayTsPayloadReader(streamType, it) }
            TsExtractor.TS_STREAM_TYPE_AC3,
            TsExtractor.TS_STREAM_TYPE_E_AC3,
            TsExtractor.TS_STREAM_TYPE_DTS,
            TsExtractor.TS_STREAM_TYPE_DTS_UHD -> delegate.createPayloadReader(streamType, esInfo)
                ?.let { SafeBluRayTsPayloadReader(streamType, it) }
            else -> delegate.createPayloadReader(streamType, esInfo)
        }
    }

    private fun wrapWithDiskCacheIfNeeded(
        ctx: Context,
        source: MediaSource,
        isLoopbackProxy: Boolean,
        targetUri: String,
        upstream: DataSource.Factory,
        preResolvedCache: SimpleCache? = null
    ): DataSource.Factory {
        val cfg = _renderConfig.value
        stopBackgroundDiskPrefetch()
        activeCacheDataSourceFactory = null
        playbackReadEnd = -1L
        val onWifi = PlaybackDiskCache.isWifiOrEthernet(ctx)
        if (!DiskCachePolicyLogic.shouldUseDiskCache(
                enabled = cfg.diskCacheEnabled,
                wifiOnly = cfg.diskCacheWifiOnly,
                isUnmeteredWifi = onWifi,
                isLocalUri = source.isLocalUri,
                isLoopbackProxy = isLoopbackProxy,
                uri = targetUri
            )
        ) {
            activeDiskCacheEnabled = false
            activeDiskCacheKey = ""
            activeDiskPrefetchUri = ""
            activeDiskTotalBytes = -1L
            return upstream
        }
        return runCatching {
            PlaybackDiskCache.markSessionActive()
            val cache = preResolvedCache ?: PlaybackDiskCache.getExoCache(ctx, cfg.diskCacheMaxMb)
            val baseKey = listOfNotNull(
                source.serverId?.takeIf { it.isNotBlank() },
                source.mediaItemId,
                source.mediaSourceId
            ).joinToString(":")
            val resolvedKey = if (baseKey.isNotBlank()) "prism:$baseKey" else targetUri
            fun cacheFactory() = CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(upstream)
                .setCacheKeyFactory { spec ->
                    if (spec.uri.toString() == targetUri) resolvedKey else spec.key ?: spec.uri.toString()
                }
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            // An open-ended playback write would lock the entire remaining cache hole.
            // Playback can always read through to HTTP; only the prefetcher owns write locks.
            val reader = cacheFactory().setCacheWriteDataSinkFactory(null)
            val writerFactory = cacheFactory()
            activeDiskCacheEnabled = true
            activeDiskCacheKey = resolvedKey
            activeCacheDataSourceFactory = writerFactory
            activeDiskPrefetchUri = targetUri
            activeDiskTotalBytes = -1L
            scheduleDiskPrefetch()
            DataSource.Factory {
                val delegate = reader.createDataSource()
                object : DataSource by delegate {
                    private var offset = -1L
                    override fun open(dataSpec: DataSpec): Long {
                        val length = delegate.open(dataSpec)
                        offset = if (dataSpec.uri.toString() == targetUri) dataSpec.position else -1L
                        if (offset >= 0 && dataSpec.length == C.LENGTH_UNSET.toLong() && length > 0 &&
                            activeCacheDataSourceFactory === writerFactory) {
                            activeDiskTotalBytes = offset + length
                        }
                        return length
                    }

                    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                        val n = delegate.read(buffer, offset, length)
                        if (this.offset >= 0 && n > 0 && activeCacheDataSourceFactory === writerFactory) {
                            this.offset += n
                            playbackReadEnd = this.offset
                        }
                        return n
                    }
                }
            }
        }.getOrElse {
            stopBackgroundDiskPrefetch()
            activeDiskCacheEnabled = false
            activeDiskCacheKey = ""
            activeCacheDataSourceFactory = null
            activeDiskPrefetchUri = ""
            activeDiskTotalBytes = -1L
            upstream
        }
    }

    private fun stopBackgroundDiskPrefetch() {
        runCatching { activeCacheWriter?.cancel() }
        activeCacheWriter = null
        diskPrefetchJob?.cancel()
        diskPrefetchJob = null
    }

    private fun scheduleDiskPrefetch() {
        stopBackgroundDiskPrefetch()
        val factory = activeCacheDataSourceFactory ?: return
        val cacheKey = activeDiskCacheKey
        val uri = activeDiskPrefetchUri
        val budget = _renderConfig.value.diskCacheMaxMb.coerceIn(128, 2048) * 1024L * 1024L * 85 / 100
        diskPrefetchJob = scope.launch {
            delay(1000L)
            // 等待首帧出画且内存已储备足够缓冲（或已处于暂停状态），避免预读抢占起播带宽。
            while (isActive && activeCacheDataSourceFactory === factory) {
                val player = exoPlayer ?: return@launch
                if (player.playbackState == Player.STATE_ENDED) return@launch
                val ramAheadMs = (player.bufferedPosition - player.currentPosition).coerceAtLeast(0L)
                if (playbackReadEnd >= 0 && DiskPrefetchLogic.shouldStartBackgroundPrefetch(
                        firstFrameRendered = _state.value.firstFrameRendered,
                        playbackReady = player.playbackState == Player.STATE_READY,
                        isPaused = !player.playWhenReady,
                        ramAheadMs = ramAheadMs
                    )
                ) break
                delay(250L)
            }
            if (!isActive || activeCacheDataSourceFactory !== factory) return@launch
            val safeStart = playbackReadEnd
            if (activeDiskTotalBytes <= 0L) {
                val metaLen = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    PlaybackDiskCache.contentLengthForKey(cacheKey)
                }
                if (metaLen > 0L && activeCacheDataSourceFactory === factory) {
                    activeDiskTotalBytes = metaLen
                }
            }
            val total = activeDiskTotalBytes
            val length = if (total > 0) minOf(budget, total - safeStart) else budget
            if (length <= 0L || safeStart < 0L) return@launch
            val spec = DataSpec.Builder()
                .setUri(uri)
                .setKey(cacheKey)
                .setPosition(safeStart)
                .setLength(length)
                .build()
            val writer = CacheWriter(
                factory.createDataSourceForDownloading(),
                spec,
                ByteArray(128 * 1024)
            ) { _, _, _ -> }
            activeCacheWriter = writer
            try {
                kotlinx.coroutines.withContext(Dispatchers.IO) { writer.cache() }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                writer.cancel()
                throw ce
            } catch (_: Throwable) {
                // Best-effort background prefetch: never interrupt playback
            } finally {
                if (activeCacheWriter === writer) activeCacheWriter = null
            }
        }
    }

    private fun buildMediaSourceFactory(
        dataSourceFactory: DataSource.Factory,
        isLoopbackProxy: Boolean = false,
        clpiSeekIndex: com.prism.player.core.disc.ClpiSeekIndex? = null
    ): DefaultMediaSourceFactory {
        val assSubtitleParserFactory = AssSubtitleParserFactory(assHandler)
        val tsFlags = DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS or
            DefaultTsPayloadReaderFactory.FLAG_IGNORE_SPLICE_INFO_STREAM
        val baseFactory = DefaultExtractorsFactory()
            .setTsExtractorFlags(tsFlags)
            .setTsExtractorTimestampSearchBytes(512 * 1024)
            .setSubtitleParserFactory(assSubtitleParserFactory)
            .withAssMkvSupport(assSubtitleParserFactory, assHandler)
        val extractorsFactory = ExtractorsFactory {
            val extractors = baseFactory.createExtractors()
            extractors.forEachIndexed { idx, ext ->
                if (ext is TsExtractor) {
                    val adjuster = TimestampAdjuster(0L)
                    val tsExtractor = TsExtractor(
                        TsExtractor.MODE_SINGLE_PMT,
                        0,
                        assSubtitleParserFactory,
                        adjuster,
                        BluRayTsPayloadReaderFactory(allowNonIdrKeyframes = clpiSeekIndex != null),
                        512 * 1024
                    )
                    extractors[idx] = if (clpiSeekIndex != null) {
                        Log.i(
                            "PrismHUD",
                            "[ISO-CLPI] Media3 启用 CLPI 零二分索引: clip=${clpiSeekIndex.clipName} (${clpiSeekIndex.size} 点, dur=${clpiSeekIndex.durationUs / 1_000_000L}s)"
                        )
                        ClpiIndexedTsExtractor(tsExtractor, adjuster, clpiSeekIndex)
                    } else {
                        tsExtractor
                    }
                }
            }
            extractors
        }
        return DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)
            .setSubtitleParserFactory(assSubtitleParserFactory)
            .apply {
                if (isLoopbackProxy) {
                    setLoadErrorHandlingPolicy(DefaultLoadErrorHandlingPolicy(6))
                }
            }
    }

    override fun open(source: MediaSource, startPositionMs: Long, startPaused: Boolean) {
        val ctx = appContext ?: return
        openDolbyPolicy = _renderConfig.value.dolbyOutputPolicy
        val mySeq = openSeq.incrementAndGet()
        activeUrlSession?.cancel()
        activeUrlSession = null
        fallbackPrepareAttemptedForSeq = -1L
        userDisabledSubForSeq = -1L
        autoSubSelectedForSeq = -1L
        dvP5RejectionHandledForSeq = -1L
        p5RpuTracker.reset()
        videoDvProfileLabel = ""
        audioDelayUs = 0L
        subtitleDelayUs = 0L
        subtitleDelayRefreshRunnable?.let { mainHandler.removeCallbacks(it) }
        subtitleDelayRefreshRunnable = null

        val openBlock: (SimpleCache?) -> Unit = { preResolvedCache ->
            runOnMain {
                if (openSeq.get() != mySeq) return@runOnMain
                val resolvedUri = resolveStrmIfNeeded(ctx, source)
                val isLoopbackProxy = resolvedUri.startsWith("http://127.0.0.1:")
                val isRemoteHttp = !source.isLocalUri &&
                    (resolvedUri.startsWith("http://", ignoreCase = true) || resolvedUri.startsWith("https://", ignoreCase = true)) &&
                    !isLoopbackProxy
                val entryUrl = source.entryUri.ifBlank { resolvedUri }
                val sessionHeaders = buildMap {
                    put("User-Agent", source.userAgent.ifBlank { PRISM_DEFAULT_USER_AGENT })
                    putAll(source.customHeaders)
                    if (source.authorization.isNotBlank()) put("Authorization", source.authorization)
                }
                val newSession = if (isRemoteHttp) {
                    SignedUrlSession(
                        client = probeOkHttpClient,
                        entryUrl = entryUrl,
                        initialResolvedUrl = resolvedUri,
                        headers = sessionHeaders,
                        mediaKey = "${source.serverId.orEmpty()}|${source.mediaItemId.orEmpty()}|${source.mediaSourceId.orEmpty()}",
                        requireStrictRangeProbe = false
                    )
                } else null

                val headers = buildMap {
                    putAll(source.customHeaders)
                    if (source.authorization.isNotBlank() && sameOrigin(resolvedUri, entryUrl)) {
                        put("Authorization", source.authorization)
                    }
                }
                val httpFactory = OkHttpDataSource.Factory(if (isLoopbackProxy) loopbackOkHttpClient else okHttpClient).apply {
                    setUserAgent(source.userAgent.ifBlank { PRISM_DEFAULT_USER_AGENT })
                    if (!isLoopbackProxy && headers.isNotEmpty()) {
                        setDefaultRequestProperties(headers)
                    }
                }
                val remoteFactory: DataSource.Factory = wrapWithDiskCacheIfNeeded(
                    ctx, source, isLoopbackProxy, resolvedUri, httpFactory, preResolvedCache
                )
            val dataSourceFactory = DefaultDataSource.Factory(ctx, remoteFactory)
            val clpiIndex = activeIsoSeekIndex?.takeIf { isLoopbackProxy && activeIsoSeekUri == resolvedUri }
            val mediaSourceFactory = buildMediaSourceFactory(
                dataSourceFactory,
                isLoopbackProxy = isLoopbackProxy,
                clpiSeekIndex = clpiIndex
            )

            externalSubtitles.clear()
            _hasActiveAssTrack.value = false
            frameDrops.reset()
            droppedFramesTotal = 0L
            outputMapping = "等待解码"
            videoDecoderName = "-"
            videoCodecMime = "-"
            videoDvProfileLabel = ""
            videoFps = "-"
            colorInfoText = Triple("-", "-", "-")
            currentTracks = Tracks.EMPTY
            currentPlaybackState = Player.STATE_IDLE
            _unsupportedAudioFallback.value = null
            _dvP5FallbackEvent.value = null
            _hasActiveAssTrack.value = false
            _state.update {
                it.copy(
                    subPos = SubtitleTimingAndLayoutMath.bottomMarginPxToSubPos(_renderConfig.value.subBottomMargin),
                    bufferedMs = 0L,
                    diskCachedMs = 0L,
                    diskCachedBytes = 0L,
                    diskCachedRanges = emptyList(),
                    diskCacheActive = activeDiskCacheEnabled
                )
            }

            // Publish session and currentSource BEFORE prepare() so OkHttp interceptors see the right origin immediately.
            activeUrlSession = newSession
            val tuning = pendingTuning
            pendingTuning = null
            val initSpeed = tuning?.speed ?: 1.0f
            val initAudioDelay = tuning?.audioDelaySec?.coerceIn(-5.0, 5.0) ?: 0.0
            val initSubDelay = tuning?.subDelaySec?.coerceIn(-10.0, 10.0) ?: 0.0
            audioDelayUs = (initAudioDelay * 1_000_000.0).toLong()
            subtitleDelayUs = (initSubDelay * 1_000_000.0).toLong()
            _state.update {
                it.copy(
                    currentSource = source,
                    errorMessage = null,
                    isBuffering = true,
                    firstFrameRendered = false,
                    gpuScalesVideo = false,
                    videoWidth = 0,
                    videoHeight = 0,
                    positionMs = startPositionMs.coerceAtLeast(0L),
                    speed = initSpeed,
                    audioDelaySec = initAudioDelay,
                    subDelaySec = initSubDelay,
                    activeSubtitleCues = emptyList()
                )
            }

            val mediaItem = MediaItem.Builder()
                .setUri(Uri.parse(resolvedUri))
                .build()

            if (openSeq.get() != mySeq) return@runOnMain
            val player = exoPlayer ?: return@runOnMain
            player.volume = 1f
            player.playbackParameters = PlaybackParameters(initSpeed)
            applyInitialSubtitleTrackPolicy(player)
            activeStartupAttempt = startup
            player.setMediaSource(mediaSourceFactory.createMediaSource(mediaItem), startPositionMs.coerceAtLeast(0L))
            player.prepare()
            player.playWhenReady = !startPaused

            val openMsg = "打开片源: ${source.displayName} -> ${redactSensitiveUrl(resolvedUri)} (loopback=$isLoopbackProxy paused=$startPaused)"
            addLog("info", "media3", openMsg)
            PrismDiagLog.log("M3", openMsg)
            }
        }

        val cfgNow = _renderConfig.value
        val mayNeedDiskCache = cfgNow.diskCacheEnabled &&
            !source.isLocalUri &&
            !source.uri.startsWith("http://127.0.0.1:")
        val warmCache = if (mayNeedDiskCache) PlaybackDiskCache.peekExoCache(cfgNow.diskCacheMaxMb) else null
        if (mayNeedDiskCache && warmCache == null) {
            scope.launch {
                val resolvedCache = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    runCatching { PlaybackDiskCache.getExoCache(ctx, cfgNow.diskCacheMaxMb) }.getOrNull()
                }
                if (openSeq.get() == mySeq) openBlock(resolvedCache)
            }
        } else {
            openBlock(warmCache)
        }
    }

    override fun play() {
        runOnMain { exoPlayer?.play() }
    }

    override fun pause() {
        runOnMain { exoPlayer?.pause() }
    }

    override fun stop() {
        openSeq.incrementAndGet()
        stopBackgroundDiskPrefetch()
        activeStartupAttempt = null
        activeUrlSession?.cancel()
        activeUrlSession = null
        fallbackPrepareAttemptedForSeq = -1L
        userDisabledSubForSeq = -1L
        autoSubSelectedForSeq = -1L
        dvP5RejectionHandledForSeq = -1L
        p5RpuTracker.reset()
        p5Surface?.redirect(null)
        videoDvProfileLabel = ""
        audioDelayUs = 0L
        subtitleDelayUs = 0L
        subtitleDelayRefreshRunnable?.let { mainHandler.removeCallbacks(it) }
        subtitleDelayRefreshRunnable = null
        runOnMain {
            exoPlayer?.let { p ->
                p.volume = 0f
                p.playWhenReady = false
                p.pause()
                p.stop()
                p.clearMediaItems()
            }
            currentTracks = Tracks.EMPTY
            currentPlaybackState = Player.STATE_IDLE
            _unsupportedAudioFallback.value = null
            _dvP5FallbackEvent.value = null
            _hasActiveAssTrack.value = false
            _state.update {
                it.copy(
                    subPos = SubtitleTimingAndLayoutMath.bottomMarginPxToSubPos(_renderConfig.value.subBottomMargin),
                    bufferedMs = 0L,
                    diskCachedMs = 0L,
                    diskCachedBytes = 0L,
                    diskCachedRanges = emptyList(),
                    diskCacheActive = activeDiskCacheEnabled
                )
            }
            _state.update {
                it.copy(
                    currentSource = null,
                    isPlaying = false,
                    isBuffering = false,
                    firstFrameRendered = false,
                    gpuScalesVideo = false,
                    videoWidth = 0,
                    videoHeight = 0,
                    isEnded = false,
                    errorMessage = null,
                    audioDelaySec = 0.0,
                    subDelaySec = 0.0,
                    videoPixelWidthHeightRatio = 1.0f,
                    activeSubtitleCues = emptyList()
                )
            }
            addLog("info", "media3", "已停止并释放当前媒体与缓冲")
        }
    }

    override fun togglePlayPause() {
        runOnMain {
            val p = exoPlayer ?: return@runOnMain
            if (p.isPlaying) p.pause() else p.play()
        }
    }

    override fun seekTo(positionMs: Long) {
        runOnMain {
            val targetMs = positionMs.coerceAtLeast(0L)
            _state.update {
                it.copy(
                    positionMs = targetMs,
                    bufferedMs = targetMs,
                    diskCachedMs = targetMs,
                    activeSubtitleCues = emptyList()
                )
            }
            exoPlayer?.seekTo(targetMs)
            if (activeDiskCacheEnabled) scheduleDiskPrefetch()
        }
    }

    override fun setSpeed(speed: Float) {
        runOnMain {
            frameDrops.reset()
            exoPlayer?.playbackParameters = PlaybackParameters(speed)
            _state.update { it.copy(speed = speed) }
            addLog("info", "media3", "倍速切换为 ${speed}x")
        }
    }

    override fun selectAudioTrack(trackId: String) {
        applyTrackSelection(C.TRACK_TYPE_AUDIO, trackId)
    }

    override fun selectSubtitleTrack(trackId: String) {
        applyTrackSelection(C.TRACK_TYPE_TEXT, trackId)
    }

    override fun setAudioDelay(seconds: Double) {
        val clamped = seconds.coerceIn(-5.0, 5.0)
        audioDelayUs = (clamped * 1_000_000.0).toLong()
        _state.update { it.copy(audioDelaySec = clamped) }
        Log.i("PrismHUD", "Media3 audioDelay=${clamped}s (${audioDelayUs}us)")
        addLog("info", "media3-audio", "音频延迟已设为 ${String.format(Locale.US, "%+.1fs", clamped)}")
    }

    override fun setSubtitleDelay(seconds: Double) {
        val clamped = seconds.coerceIn(-10.0, 10.0)
        subtitleDelayUs = (clamped * 1_000_000.0).toLong()
        _state.update { it.copy(subDelaySec = clamped, activeSubtitleCues = emptyList()) }
        addLog("info", "media3-sub", "字幕延迟已设为 ${String.format(Locale.US, "%+.2fs", clamped)}")
        subtitleDelayRefreshRunnable?.let { mainHandler.removeCallbacks(it) }
        val r = Runnable {
            val p = exoPlayer ?: return@Runnable
            if (p.playbackState == Player.STATE_READY || p.playbackState == Player.STATE_BUFFERING) {
                val textDisabled = p.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)
                val hasSelectedSub = _state.value.subtitleTracks.any { !it.isOff && it.isSelected }
                if (!textDisabled && hasSelectedSub) {
                    val pos = p.currentPosition.coerceAtLeast(0L)
                    p.seekTo(pos)
                }
            }
        }
        subtitleDelayRefreshRunnable = r
        mainHandler.postDelayed(r, 150L)
    }

    override fun setSubtitleScale(scale: Double) {
        val clamped = scale.coerceIn(0.4, 2.5)
        _state.update { it.copy(subScale = clamped) }
        addLog("info", "media3-sub", "字幕字号倍率已设为 ${String.format(Locale.US, "%.2fx", clamped)}")
    }

    override fun setSubtitlePos(pos: Int) {
        val clamped = pos.coerceIn(40, 100)
        _state.update { it.copy(subPos = clamped) }
    }

    override fun addExternalSubtitle(context: Context, uriOrPath: String) {
        if (!_renderConfig.value.enableExternalSubtitles) {
            addLog("warn", "media3-sub", "外挂字幕开关已关闭，忽略导入: $uriOrPath")
            return
        }
        val current = _state.value.currentSource ?: return
        runOnMain {
            val player = exoPlayer ?: return@runOnMain
            val pos = player.currentPosition
            val wasPlaying = player.playWhenReady
            val mime = when {
                uriOrPath.lowercase(Locale.US).contains(".srt") -> "application/x-subrip"
                uriOrPath.lowercase(Locale.US).contains(".vtt") -> "text/vtt"
                else -> "text/x-ssa"
            }
            val extId = "prism_ext_${externalSubtitles.size}"
            val label = uriOrPath.substringAfterLast('/').substringBefore('?').ifBlank { "外挂字幕 ${externalSubtitles.size + 1}" }
            val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.parse(uriOrPath))
                .setId(extId)
                .setLabel(label)
                .setMimeType(mime)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            externalSubtitles.add(subConfig)

            val resolvedUri = activeUrlSession?.getActiveUrl(proactiveRefresh = false) ?: resolveStrmIfNeeded(context, current)
            val isLoopbackProxy = resolvedUri.startsWith("http://127.0.0.1:")
            val entryUrl = current.entryUri.ifBlank { resolvedUri }
            val httpFactory = OkHttpDataSource.Factory(if (isLoopbackProxy) loopbackOkHttpClient else okHttpClient).apply {
                setUserAgent(current.userAgent.ifBlank { PRISM_DEFAULT_USER_AGENT })
                if (!isLoopbackProxy) {
                    val hdrs = buildMap {
                        putAll(current.customHeaders)
                        if (current.authorization.isNotBlank() && sameOrigin(resolvedUri, entryUrl)) {
                            put("Authorization", current.authorization)
                        }
                    }
                    if (hdrs.isNotEmpty()) setDefaultRequestProperties(hdrs)
                }
            }
            val remoteFactory: DataSource.Factory = wrapWithDiskCacheIfNeeded(context, current, isLoopbackProxy, resolvedUri, httpFactory)
            val mediaSourceFactory = buildMediaSourceFactory(DefaultDataSource.Factory(context, remoteFactory), isLoopbackProxy = isLoopbackProxy)
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.parse(resolvedUri))
                .setSubtitleConfigurations(externalSubtitles.toList())
                .build()
            _state.update { it.copy(activeSubtitleCues = emptyList()) }
            player.setMediaSource(mediaSourceFactory.createMediaSource(mediaItem), pos)
            player.prepare()
            player.playWhenReady = wasPlaying
            addLog("info", "media3", "已挂载外挂字幕 ($extId, $mime): $label")
        }
    }

    override fun setVideoScaleMode(mode: VideoScaleMode) {
        runOnMain {
            // 画面适应 / 填充 / 拉伸几何统一由 PrismVideoContainer.onMeasure 精准控制，避免与 MediaCodec 裁剪叠加变形
            p5ScaleMode = mode
            p5Surface?.setDisplay(0f, mode.name)
            exoPlayer?.videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
            addLog("info", "media3", "画面比例模式切换为 ${mode.label}")
        }
    }

    override fun setNativeZoom(factor: Float) {
        p5Zoom = factor.coerceIn(0.25f, 4.0f)
        p5Surface?.setTransform(p5RotationDeg, p5MirrorX, p5Zoom)
    }

    override fun setVideoTransform(rotationDeg: Int, mirrorX: Boolean) {
        p5RotationDeg = VideoTransformMath.normalizeRotationDeg(rotationDeg)
        p5MirrorX = mirrorX
        p5Surface?.setTransform(p5RotationDeg, p5MirrorX, p5Zoom)
    }

    override fun currentExactPositionMs(): Long {
        return exoPlayer?.currentPosition?.takeIf { it >= 0L } ?: _state.value.positionMs
    }

    override fun activeResolvedUrl(): String? =
        activeUrlSession?.takeIf {
            !it.cancelled && !SignedUrlExpiry.isNearExpiry(it.currentUrl, it.resolvedAtMs)
        }?.currentUrl

    override fun isEffectivelyPaused(): Boolean {
        val p = exoPlayer
        return if (p != null && _state.value.currentSource != null) {
            !p.playWhenReady
        } else {
            !_state.value.isPlaying && !_state.value.isBuffering && _state.value.errorMessage == null
        }
    }

    override fun setPendingTransferTuning(speed: Float, audioDelaySec: Double, subDelaySec: Double) {
        pendingTuning = PendingTuning(
            speed = speed,
            audioDelaySec = audioDelaySec.coerceIn(-5.0, 5.0),
            subDelaySec = subDelaySec.coerceIn(-10.0, 10.0)
        )
    }

    override fun updateRenderConfig(config: PlaybackRenderConfig) {
        val prev = _renderConfig.value
        _renderConfig.value = config
        if (prev.subBottomMargin != config.subBottomMargin) {
            val syncedPos = SubtitleTimingAndLayoutMath.bottomMarginPxToSubPos(config.subBottomMargin)
            _state.update { it.copy(subPos = syncedPos) }
        }
        runOnMain {
            val player = exoPlayer ?: return@runOnMain
            player.setSeekParameters(
                if (config.resumeSeekMode == ResumeSeekMode.ACCURATE) SeekParameters.EXACT else SeekParameters.CLOSEST_SYNC
            )
            trackSelector?.let { sel ->
                val b = sel.buildUponParameters()
                if (config.preferredAudioLang != "auto") b.setPreferredAudioLanguage(config.preferredAudioLang)
                if (config.preferredSubLang == "off") b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                else if (config.preferredSubLang != "auto") {
                    b.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                    b.setPreferredTextLanguage(config.preferredSubLang)
                }
                sel.setParameters(b)
            }
            if (prev.exoDvToneMapMode != config.exoDvToneMapMode) {
                p5Surface?.setToneMappingMode(config.exoDvToneMapMode)
            }
            if (prev.enableEmbeddedSubtitles != config.enableEmbeddedSubtitles ||
                prev.enableExternalSubtitles != config.enableExternalSubtitles
            ) {
                enforceSubtitlePolicy(currentTracks)
                rebuildTracks(currentTracks)
            }
            if (prev.audioDownmixStereo != config.audioDownmixStereo && _state.value.currentSource != null) {
                // Force AudioRenderer disable -> AudioSink.reset() -> enable -> AudioSink.configure()
                // so the runtime downmix toggle takes effect immediately while preserving track/speed/pos.
                val prevParams = player.trackSelectionParameters
                Log.i("PrismHUD", "Media3 运行时切换音频立体声降混: ${prev.audioDownmixStereo} -> ${config.audioDownmixStereo}")
                addLog("info", "media3-audio", "运行时切换立体声降混: ${config.audioDownmixStereo}")
                player.trackSelectionParameters = prevParams.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                mainHandler.post {
                    exoPlayer?.let { p ->
                        p.trackSelectionParameters = prevParams
                    }
                }
            }
        }
    }

    override fun clearLogs() {
        _logs.value = emptyList()
    }

    override fun release() {
        openSeq.incrementAndGet()
        stopBackgroundDiskPrefetch()
        activeUrlSession?.cancel()
        activeUrlSession = null
        runOnMain { releasePlayer() }
        scope.cancel()
    }

    private fun releasePlayer() {
        pollJob?.cancel()
        pollJob = null
        exoPlayer?.removeListener(playerListener)
        exoPlayer?.removeAnalyticsListener(analyticsListener)
        exoPlayer?.release()
        exoPlayer = null
        trackSelector = null
        runCatching { assHandler.release() }
    }

    private fun applyTrackSelection(trackType: Int, trackId: String) {
        runOnMain {
            val player = exoPlayer ?: return@runOnMain
            if (trackType == C.TRACK_TYPE_TEXT) {
                userDisabledSubForSeq = if (trackId == "no") openSeq.get() else -1L
                _state.update { it.copy(activeSubtitleCues = emptyList()) }
            }
            val builder = player.trackSelectionParameters.buildUpon()
            if (trackId == "no") {
                builder.setTrackTypeDisabled(trackType, true)
                builder.clearOverridesOfType(trackType)
            } else {
                val entry = trackMap[trackId] ?: return@runOnMain
                builder.setTrackTypeDisabled(trackType, false)
                builder.setOverrideForType(TrackSelectionOverride(entry.first.mediaTrackGroup, entry.second))
            }
            player.trackSelectionParameters = builder.build()
            addLog("info", "media3", "切换轨道 type=$trackType -> $trackId")
        }
    }

    private fun resolveStrmIfNeeded(context: Context, source: MediaSource): String {
        if (!source.isLocalUri) return source.uri
        if (!source.displayName.lowercase(Locale.US).endsWith(".strm")) return source.uri
        return runCatching {
            val uri = Uri.parse(source.uri)
            context.contentResolver.openInputStream(uri)?.use { input ->
                val reader = BufferedReader(InputStreamReader(input))
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val trimmed = line?.trim().orEmpty()
                    if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                        addLog("info", "strm", "已解析 STRM 直链: $trimmed")
                        return@runCatching trimmed
                    }
                }
            }
            source.uri
        }.getOrElse {
            addLog("warn", "strm", "STRM 解析失败: ${it.message}")
            source.uri
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val p = exoPlayer
                if (p != null && p.playbackState != Player.STATE_IDLE && _state.value.currentSource != null) {
                    val pos = p.currentPosition.coerceAtLeast(0L)
                    val dur = p.duration.takeIf { it != C.TIME_UNSET && it > 0L } ?: 0L
                    val ramBufMs = p.bufferedPosition.coerceAtLeast(pos).coerceAtMost(if (dur > 0L) dur else Long.MAX_VALUE)
                    val bufDurSec = ((ramBufMs - pos).coerceAtLeast(0L) / 1000.0)
                    val diskEnabled = activeDiskCacheEnabled
                    val vRate = p.videoFormat?.bitrate?.takeIf { it > 0 }?.toLong() ?: 0L
                    val aRate = p.audioFormat?.bitrate?.takeIf { it > 0 }?.toLong() ?: 0L
                    val bitrateBps = (vRate + aRate).coerceAtLeast(1_500_000L).let {
                        if (vRate == 0L && aRate == 0L) 8_000_000L else it
                    }
                    val diskSnap = if (diskEnabled && dur > 0L) {
                        val cacheKey = activeDiskCacheKey
                        val (metaLen, spans) = kotlinx.coroutines.withContext(Dispatchers.IO) {
                            val len = if (activeDiskTotalBytes <= 0L) PlaybackDiskCache.contentLengthForKey(cacheKey) else activeDiskTotalBytes
                            len to PlaybackDiskCache.cachedSpansForKey(cacheKey)
                        }
                        if (metaLen > 0L && activeDiskTotalBytes <= 0L) activeDiskTotalBytes = metaLen
                        DiskPrefetchLogic.computeMedia3DiskCacheState(
                            positionMs = pos,
                            durationMs = dur,
                            ramBufferedMs = ramBufMs,
                            spans = spans,
                            totalContentBytes = activeDiskTotalBytes,
                            readEndBytes = playbackReadEnd,
                            bitrateBps = bitrateBps
                        )
                    } else {
                        DiskPrefetchLogic.Media3DiskCacheSnapshot(
                            contiguousEndMs = 0L,
                            contiguousForwardBytes = 0L,
                            totalCachedBytes = 0L,
                            normalizedRanges = emptyList()
                        )
                    }
                    val isBuf = p.playbackState == Player.STATE_BUFFERING
                    _state.update {
                        it.copy(
                            isPlaying = p.isPlaying,
                            isBuffering = isBuf,
                            positionMs = pos,
                            durationMs = dur,
                            bufferedMs = ramBufMs,
                            diskCachedMs = diskSnap.contiguousEndMs,
                            diskCachedBytes = diskSnap.totalCachedBytes,
                            diskCachedRanges = diskSnap.normalizedRanges,
                            diskCacheActive = diskEnabled
                        )
                    }
                    val selAudioFmt = currentTracks.groups
                        .asSequence()
                        .filter { it.type == C.TRACK_TYPE_AUDIO }
                        .flatMap { g -> (0 until g.length).asSequence().filter { g.isTrackSelected(it) }.map { g.getTrackFormat(it) } }
                        .firstOrNull()
                    val audioCodecStr = selAudioFmt?.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US) ?: "-"
                    val audioChStr = if (selAudioFmt != null && selAudioFmt.channelCount > 0) {
                        val sr = if (selAudioFmt.sampleRate > 0) " ${selAudioFmt.sampleRate / 1000}kHz" else ""
                        "${selAudioFmt.channelCount}ch$sr"
                    } else "-"
                    val snap = DiagnosticsSnapshot(
                        engineType = EngineType.MEDIA3,
                        voConfigured = "SurfaceFlinger",
                        currentVo = "SurfaceView",
                        hwdecConfigured = "MediaCodec",
                        hwdecCurrent = videoDecoderName,
                        videoCodec = videoCodecMime,
                        width = _state.value.videoWidth,
                        height = _state.value.videoHeight,
                        pixelFormat = "hardware",
                        hwPixelFormat = "mediacodec",
                        colormatrix = colorInfoText.first,
                        primaries = colorInfoText.second,
                        gamma = colorInfoText.third,
                        sigPeak = "-",
                        dvProfileLabel = videoDvProfileLabel,
                        toneMapping = run {
                            val modeTag = _renderConfig.value.exoDvToneMapMode.shortLabel
                            if (outputMapping.contains("· RPU")) {
                                "${outputMapping.substringBefore(" ·")} · RPU 硬解 (${p5RpuTracker.parsedCount}帧 · ${p5RpuTracker.lastPeakNits.toInt()}nit · $modeTag)"
                            } else if (outputMapping.contains("· BL")) {
                                "${outputMapping.substringBefore(" ·")} · BL 硬解 (${DolbyVisionRpuParser.ParsedRpu.HDR10_BT2020_PQ.sceneMaxNits.toInt()}nit · $modeTag)"
                            } else outputMapping
                        },
                        targetColorspaceHint = if (outputMapping.contains("· RPU") || outputMapping.contains("· BL")) "SDR BT.709" else "系统输出",
                        audioCodec = audioCodecStr,
                        audioChannels = audioChStr,
                        estimatedVfFps = videoFps,
                        containerFps = videoFps,
                        frameDropCount = droppedFramesTotal.toString(),
                        voDropFrameCount = "0",
                        pausedForCache = isBuf,
                        cacheBufferingState = p.bufferedPercentage.toString(),
                        demuxerCacheDuration = String.format(Locale.US, "%.1f", bufDurSec),
                        isBuffering = isBuf
                    )
                    _diagnostics.value = snap

                    val now = System.currentTimeMillis()
                    if (_state.value.currentSource != null && now - lastHudLogMs >= 2000L) {
                        lastHudLogMs = now
                        Log.i(
                            "PrismHUD",
                            "Media3 | dec=${snap.hwdecCurrent} codec=${snap.videoCodec} ${snap.width}x${snap.height} " +
                                "dv=${snap.dvProfileLabel.ifBlank { "-" }} " +
                                "color=${snap.colormatrix}/${snap.primaries}/${snap.gamma} fps=${snap.estimatedVfFps} " +
                                "drop=${snap.frameDropCount} buf=${snap.cacheBufferingState}%/${snap.demuxerCacheDuration}s " +
                                "pos=$pos/${dur}ms playing=${p.isPlaying} " +
                                "a=${_state.value.audioTracks.size - 1} s=${_state.value.subtitleTracks.size - 1}"
                        )
                    }
                    checkSustainedDrops(p)
                }
                delay(500L)
            }
        }
    }

    private fun isExternalSubtitleFormat(format: Format): Boolean =
        format.id?.startsWith("prism_ext_") == true

    private fun applyInitialSubtitleTrackPolicy(player: ExoPlayer) {
        val cfg = _renderConfig.value
        val builder = player.trackSelectionParameters.buildUpon()
        if (!cfg.enableEmbeddedSubtitles && externalSubtitles.isEmpty()) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            builder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
        } else if (cfg.preferredSubLang == "off") {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
        } else {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        }
        player.trackSelectionParameters = builder.build()
    }

    private fun enforceSubtitlePolicy(tracks: Tracks) {
        val player = exoPlayer ?: return
        val cfg = _renderConfig.value
        var selectedEmbedded = false
        var selectedExternal = false
        var firstExternal: Pair<Tracks.Group, Int>? = null
        tracks.groups.forEach { group ->
            if (group.type != C.TRACK_TYPE_TEXT) return@forEach
            for (tIdx in 0 until group.length) {
                val fmt = group.getTrackFormat(tIdx)
                val isExt = isExternalSubtitleFormat(fmt)
                if (isExt && firstExternal == null && cfg.enableExternalSubtitles) {
                    firstExternal = group to tIdx
                }
                if (group.isTrackSelected(tIdx)) {
                    if (isExt) selectedExternal = true else selectedEmbedded = true
                }
            }
        }
        val paramsBuilder = player.trackSelectionParameters.buildUpon()
        var changed = false
        if (!cfg.enableEmbeddedSubtitles && selectedEmbedded) {
            if (firstExternal != null) {
                paramsBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                paramsBuilder.setOverrideForType(TrackSelectionOverride(firstExternal!!.first.mediaTrackGroup, firstExternal!!.second))
            } else {
                paramsBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                paramsBuilder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
            }
            _state.update { it.copy(activeSubtitleCues = emptyList()) }
            addLog("info", "media3-sub", "已禁用内封字幕轨")
            changed = true
        } else if (!cfg.enableExternalSubtitles && selectedExternal) {
            paramsBuilder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            paramsBuilder.clearOverridesOfType(C.TRACK_TYPE_TEXT)
            _state.update { it.copy(activeSubtitleCues = emptyList()) }
            addLog("info", "media3-sub", "已禁用外挂字幕轨")
            changed = true
        }
        if (changed) {
            player.trackSelectionParameters = paramsBuilder.build()
        }
    }

    private fun handleDvP5Unsupported(codecs: String, rpuMissing: Boolean = false) {
        val mySeq = openSeq.get()
        if (dvP5RejectionHandledForSeq == mySeq) return
        dvP5RejectionHandledForSeq = mySeq
        runOnMain {
            if (openSeq.get() != mySeq) return@runOnMain
            val src = _state.value.currentSource ?: return@runOnMain
            val player = exoPlayer
            val posMs = player?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs
            val wasPaused = !(player?.playWhenReady ?: true)
            val reason = if (rpuMissing) "DV_P5_RPU_MISSING: 当前片段无可用颜色映射，切换 MPV" else "DV_P5_UNSUPPORTED: 片源为杜比视界 Profile 5 ($codecs)，已拦截普通 HEVC 回退以防绿紫屏"
            Log.w("PrismHUD", "$reason (autoFallback=$autoFallbackAllowedForCurrentOpen, pos=${posMs}ms, paused=$wasPaused)")
            addLog("warn", "media3-dv", reason)
            player?.stop()
            if (autoFallbackAllowedForCurrentOpen || openDolbyPolicy != DolbyOutputPolicy.NATIVE_ONLY) {
                _dvP5FallbackEvent.value = DvP5FallbackRequest(
                    uri = src.uri,
                    positionMs = posMs,
                    wasPaused = wasPaused,
                    reason = reason
                )
            } else {
                player?.clearMediaItems()
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isBuffering = false,
                        activeSubtitleCues = emptyList(),
                        errorMessage = "$reason；当前手动锁定 Media3，已停止不兼容视频，请切换至 libmpv 或智能双核"
                    )
                }
            }
        }
    }

    private fun rebuildTracks(tracks: Tracks) {
        currentTracks = tracks
        trackMap.clear()
        val audio = mutableListOf(TrackInfo(id = "no", title = "关闭音轨", isSelected = false, isOff = true))
        val subs = mutableListOf(TrackInfo(id = "no", title = "关闭字幕", isSelected = false, isOff = true))
        var anyAudioSelected = false
        var anySubSelected = false
        var anyAssSelected = false
        var audioSeq = 0
        var subSeq = 0
        val cfg = _renderConfig.value

        tracks.groups.forEachIndexed { gIdx, group ->
            for (tIdx in 0 until group.length) {
                val format = group.getTrackFormat(tIdx)
                val id = "${gIdx}_${tIdx}"
                val selected = group.isTrackSelected(tIdx)
                val isExternalSub = group.type == C.TRACK_TYPE_TEXT && isExternalSubtitleFormat(format)
                if (group.type == C.TRACK_TYPE_TEXT) {
                    if (!isExternalSub && !cfg.enableEmbeddedSubtitles) continue
                    if (isExternalSub && !cfg.enableExternalSubtitles) continue
                }
                val runningIdx = when (group.type) {
                    C.TRACK_TYPE_AUDIO -> ++audioSeq
                    C.TRACK_TYPE_TEXT -> ++subSeq
                    else -> tIdx + 1
                }
                val defaultName = when (group.type) {
                    C.TRACK_TYPE_AUDIO -> "音轨 #$runningIdx"
                    C.TRACK_TYPE_TEXT -> "字幕 #$runningIdx"
                    else -> "Track $runningIdx"
                }
                val (effSubMime, effSubTag) = if (group.type == C.TRACK_TYPE_TEXT) {
                    AssSurfaceSizeLogic.friendlySubtitleCodecLabel(format.sampleMimeType, format.codecs)
                } else {
                    format.sampleMimeType.orEmpty() to format.sampleMimeType.orEmpty().substringAfter('/')
                }
                val label = buildString {
                    if (isExternalSub) append("[外挂] ")
                    if (!format.label.isNullOrBlank()) append(format.label)
                    else if (!format.language.isNullOrBlank()) append(format.language)
                    else append(defaultName)
                    if (effSubTag.isNotBlank()) {
                        append(" ($effSubTag)")
                    }
                }
                when (group.type) {
                    C.TRACK_TYPE_AUDIO -> {
                        if (selected) anyAudioSelected = true
                        trackMap[id] = group to tIdx
                        audio.add(
                            TrackInfo(
                                id = id,
                                title = label,
                                rawTitle = format.label.orEmpty(),
                                language = format.language.orEmpty(),
                                codec = format.sampleMimeType.orEmpty(),
                                isSelected = selected
                            )
                        )
                    }
                    C.TRACK_TYPE_TEXT -> {
                        if (selected) {
                            anySubSelected = true
                            if (AssSurfaceSizeLogic.isAssMime(format.sampleMimeType, format.codecs)) {
                                anyAssSelected = true
                            }
                        }
                        trackMap[id] = group to tIdx
                        subs.add(
                            TrackInfo(
                                id = id,
                                title = label,
                                rawTitle = format.label.orEmpty(),
                                language = format.language.orEmpty(),
                                codec = effSubMime,
                                isSelected = selected
                            )
                        )
                    }
                }
            }
        }
        if (!anyAudioSelected && audio.isNotEmpty()) {
            audio[0] = audio[0].copy(isSelected = true)
        }
        if (!anySubSelected && subs.isNotEmpty()) {
            subs[0] = subs[0].copy(isSelected = true)
        }
        _hasActiveAssTrack.value = anyAssSelected
        _state.update { it.copy(audioTracks = audio, subtitleTracks = subs) }
    }

    private val playerListener = object : Player.Listener {
        override fun onSurfaceSizeChanged(width: Int, height: Int) {
            if (width > 0 && height > 0) {
                lastSurfaceW = width
                lastSurfaceH = height
            }
            // ExoPlayer fires (-1, -1) whenever a raw Surface is attached; restore valid ASS frame size immediately.
            syncAssSurfaceSize(triggerRender = _hasActiveAssTrack.value)
        }

        override fun onTracksChanged(tracks: Tracks) {
            enforceSubtitlePolicy(tracks)
            rebuildTracks(tracks)
            if (_hasActiveAssTrack.value) {
                syncAssSurfaceSize(triggerRender = true)
                PrismDiagLog.log("M3-ASS", "ass track active; synced frameSize=${assHandler.surfaceSize.width}x${assHandler.surfaceSize.height}")
            }
            // Capability queries can cover unselected variants. Never stop a playable sibling.
            val hasUsableVideo = tracks.groups.any { group ->
                group.type == C.TRACK_TYPE_VIDEO && (0 until group.length).any { group.isTrackSupported(it) }
            }
            tracks.groups.forEachIndexed { gIdx, group ->
                when (group.type) {
                    C.TRACK_TYPE_VIDEO -> {
                        for (tIdx in 0 until group.length) {
                            val fmt = group.getTrackFormat(tIdx)
                            val support = trackSupportLabel(group.getTrackSupport(tIdx))
                            val msg = "Media3 VIDEO track[$gIdx.$tIdx]: mime=${fmt.sampleMimeType} codecs=${fmt.codecs} " +
                                "${fmt.width}x${fmt.height} fps=${fmt.frameRate} supported=${group.isTrackSupported(tIdx)} " +
                                "support=$support selected=${group.isTrackSelected(tIdx)} color=${formatColorInfo(fmt.colorInfo)}"
                            Log.i("PrismHUD", msg)
                            addLog("info", "media3-track", msg)
                            val profile = DolbyVisionPolicyLogic.classifyDvFormat(fmt.sampleMimeType, fmt.codecs)
                            if (!hasUsableVideo && profile == DvProfile.PROFILE_5 && !group.isTrackSupported(tIdx)) {
                                handleDvP5Unsupported(fmt.codecs.orEmpty())
                                return
                            }
                        }
                    }
                    C.TRACK_TYPE_AUDIO -> {
                        for (tIdx in 0 until group.length) {
                            val fmt = group.getTrackFormat(tIdx)
                            val support = trackSupportLabel(group.getTrackSupport(tIdx))
                            val msg = "Media3 AUDIO track[$gIdx.$tIdx]: mime=${fmt.sampleMimeType} ch=${fmt.channelCount} " +
                                "sr=${fmt.sampleRate} lang=${fmt.language} supported=${group.isTrackSupported(tIdx)} " +
                                "support=$support selected=${group.isTrackSelected(tIdx)}"
                            Log.i("PrismHUD", msg)
                            addLog("info", "media3-audio", msg)
                        }
                    }
                }
            }
            val textCandidates = mutableListOf<Triple<Tracks.Group, Int, Format>>()
            var anyTextSelected = false
            var loggedSubs = 0
            val cfg = _renderConfig.value
            for (group in tracks.groups) {
                if (group.type != C.TRACK_TYPE_TEXT) continue
                for (tIdx in 0 until group.length) {
                    val fmt = group.getTrackFormat(tIdx)
                    val isExt = isExternalSubtitleFormat(fmt)
                    if (group.isTrackSelected(tIdx)) anyTextSelected = true
                    if (loggedSubs < 6) {
                        val support = trackSupportLabel(group.getTrackSupport(tIdx))
                        val sMsg = "SUB[${loggedSubs + 1}]: mime=${fmt.sampleMimeType} lang=${fmt.language} " +
                            "label=${fmt.label} ext=$isExt supported=${group.isTrackSupported(tIdx)}/$support selected=${group.isTrackSelected(tIdx)}"
                        Log.i("PrismHUD", "Media3 $sMsg")
                        if (loggedSubs < 3) PrismDiagLog.log("M3-SUB", sMsg)
                        loggedSubs++
                    }
                    val allowed = (isExt && cfg.enableExternalSubtitles) || (!isExt && cfg.enableEmbeddedSubtitles)
                    if (allowed && group.isTrackSupported(tIdx)) {
                        textCandidates.add(Triple(group, tIdx, fmt))
                    }
                }
            }
            val totalTextCount = tracks.groups.filter { it.type == C.TRACK_TYPE_TEXT }.sumOf { it.length }
            if (totalTextCount > 0) {
                PrismDiagLog.log("M3-SUB", "total=$totalTextCount usable=${textCandidates.size} selected=$anyTextSelected")
            }
            if (!anyTextSelected &&
                textCandidates.isNotEmpty() &&
                cfg.enableEmbeddedSubtitles &&
                cfg.preferredSubLang != "off" &&
                userDisabledSubForSeq != openSeq.get() &&
                autoSubSelectedForSeq != openSeq.get()
            ) {
                autoSubSelectedForSeq = openSeq.get()
                val zhHint = Regex("(?i)(?:^|\\b)(zh|chi|zho|chs|cht|cmn|yue)(?:\\b|$)|中|简|繁")
                val preferred = textCandidates.firstOrNull { (_, _, f) ->
                    zhHint.containsMatchIn("${f.language.orEmpty()} ${f.label.orEmpty()}")
                } ?: textCandidates.first()
                exoPlayer?.let { p ->
                    p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(TrackSelectionOverride(preferred.first.mediaTrackGroup, preferred.second))
                        .build()
                    val autoMsg = "auto-selected sub mime=${preferred.third.sampleMimeType} lang=${preferred.third.language} label=${preferred.third.label}"
                    Log.i("PrismHUD", "Media3 $autoMsg")
                    PrismDiagLog.log("M3-SUB", autoMsg)
                }
            }
            checkAudioTracksPlayable()
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) frameDrops.reset()
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            frameDrops.reset()
            if (reason == Player.DISCONTINUITY_REASON_SEEK ||
                reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION ||
                reason == Player.DISCONTINUITY_REASON_REMOVE
            ) {
                _state.update { it.copy(activeSubtitleCues = emptyList()) }
            }
        }

        override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
            val mapped = cueGroup.cues.mapNotNull { cue ->
                val text = cue.text?.toString().orEmpty()
                val isTop = cue.line != Cue.DIMEN_UNSET &&
                    cue.lineType == Cue.LINE_TYPE_FRACTION &&
                    cue.line < 0.35f
                if (text.isNotBlank() || cue.bitmap != null) {
                    val trimmedBmp = cue.bitmap?.let { trimBitmapBottomTransparentRows(it) }
                    SubtitleCue(text = text, bitmap = trimmedBmp, widthFraction = cue.size, isTopAligned = isTop)
                } else null
            }
            _state.update { it.copy(activeSubtitleCues = mapped) }
        }

        private fun trimBitmapBottomTransparentRows(bmp: android.graphics.Bitmap): android.graphics.Bitmap {
            if (bmp.isRecycled || bmp.width <= 0 || bmp.height <= 8) return bmp
            return runCatching {
                val w = bmp.width
                val h = bmp.height
                val step = (w / 32).coerceAtLeast(1)
                var lastRow = h - 1
                while (lastRow >= 4) {
                    var hasVisible = false
                    var x = 0
                    while (x < w) {
                        if ((bmp.getPixel(x, lastRow) ushr 24) > 16) {
                            hasVisible = true
                            break
                        }
                        x += step
                    }
                    if (hasVisible) break
                    lastRow--
                }
                if ((h - 1 - lastRow) > 4 && lastRow >= 4) {
                    android.graphics.Bitmap.createBitmap(bmp, 0, 0, w, lastRow + 1)
                } else {
                    bmp
                }
            }.getOrDefault(bmp)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1.0f
            if (videoSize.height > 0) {
                p5Surface?.setDisplay(videoSize.width * par / videoSize.height, p5ScaleMode.name)
            }
            _state.update {
                it.copy(
                    gpuScalesVideo = p5Surface != null,
                    videoWidth = videoSize.width,
                    videoHeight = videoSize.height,
                    videoPixelWidthHeightRatio = par
                )
            }
            if (_hasActiveAssTrack.value) {
                syncAssSurfaceSize(triggerRender = true)
            }
        }

        override fun onRenderedFirstFrame() {
            val wasRendered = _state.value.firstFrameRendered
            _state.update { it.copy(firstFrameRendered = true) }
            if (!wasRendered) startup?.firstFrame(estimated = false)
        }

        override fun onPlayerError(error: PlaybackException) {
            val video = exoPlayer?.videoFormat
            val dvProf = video?.let { DolbyVisionPolicyLogic.classifyDvFormat(it.sampleMimeType, it.codecs) } ?: DvProfile.NONE
            if (video != null && (dvProf == DvProfile.PROFILE_5 || ((dvProf == DvProfile.PROFILE_8 || dvProf == DvProfile.PROFILE_7) && p5Surface != null)) &&
                error.errorCode in 4001..4005 && openDolbyPolicy != DolbyOutputPolicy.NATIVE_ONLY) {
                handleDvP5Unsupported(video.codecs.orEmpty())
                return
            }
            val signedErr = findCause<SignedUrlException>(error)
            if (signedErr != null) {
                val msg = when (signedErr.kind) {
                    SignedUrlException.Kind.ORIGIN_AUTH_FAILURE ->
                        "[HTTP_AUTH_FAILED] 媒体服务器鉴权失败 (HTTP ${signedErr.httpCode})"
                    SignedUrlException.Kind.IDENTITY_MISMATCH ->
                        "[IDENTITY_MISMATCH] 续期后资源大小或 ETag 不一致，已终止拼接"
                    SignedUrlException.Kind.EXHAUSTED,
                    SignedUrlException.Kind.FAILED ->
                        "[CDN_EXPIRED] 签名直链续期后仍失效 (HTTP ${signedErr.httpCode})"
                    SignedUrlException.Kind.CANCELLED -> return
                }
                Log.e("PrismHUD", msg)
                addLog("error", "media3-auth", msg)
                _state.update { it.copy(errorMessage = msg, isBuffering = false, isPlaying = false) }
                return
            }

            // Fallback re-prepare ONLY when an un-retried 401/403/410 escaped the interceptor (e.g., manifest/prepare path).
            val httpErr = findCause<HttpDataSource.InvalidResponseCodeException>(error)
            val httpCode = httpErr?.responseCode ?: 0
            val currentSeq = openSeq.get()
            val session = activeUrlSession
            val currentSrc = _state.value.currentSource
            val ctx = appContext
            if (httpCode in setOf(401, 403, 410) &&
                session != null &&
                !session.cancelled &&
                currentSrc != null &&
                ctx != null &&
                session.isTrackedUrl(httpErr?.dataSpec?.uri?.toString() ?: session.currentUrl) &&
                fallbackPrepareAttemptedForSeq != currentSeq
            ) {
                fallbackPrepareAttemptedForSeq = currentSeq
                val failedUrl = httpErr?.dataSpec?.uri?.toString() ?: session.currentUrl
                val resumePos = exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs
                val wasPlaying = exoPlayer?.playWhenReady ?: true
                addLog("warn", "media3-auth", "捕获 HTTP $httpCode，尝试从稳定入口回源续期并恢复至 ${resumePos}ms")
                scope.launch(Dispatchers.IO) {
                    val refreshed = session.refreshOnAuthFailure(failedUrl, httpCode)
                    runOnMain {
                        if (openSeq.get() != currentSeq || session.cancelled) return@runOnMain
                        when (refreshed) {
                            is RefreshResult.Refreshed -> {
                                val isLoopbackProxy = refreshed.url.startsWith("http://127.0.0.1:")
                                val entryUrl = currentSrc.entryUri.ifBlank { refreshed.url }
                                val httpFactory = OkHttpDataSource.Factory(if (isLoopbackProxy) loopbackOkHttpClient else okHttpClient).apply {
                                    setUserAgent(currentSrc.userAgent.ifBlank { PRISM_DEFAULT_USER_AGENT })
                                    if (!isLoopbackProxy) {
                                        val hdrs = buildMap {
                                            putAll(currentSrc.customHeaders)
                                            if (currentSrc.authorization.isNotBlank() && sameOrigin(refreshed.url, entryUrl)) {
                                                put("Authorization", currentSrc.authorization)
                                            }
                                        }
                                        if (hdrs.isNotEmpty()) setDefaultRequestProperties(hdrs)
                                    }
                                }
                                val remoteFactory: DataSource.Factory = wrapWithDiskCacheIfNeeded(ctx, currentSrc, isLoopbackProxy, refreshed.url, httpFactory)
                                val mediaSourceFactory = buildMediaSourceFactory(DefaultDataSource.Factory(ctx, remoteFactory), isLoopbackProxy = isLoopbackProxy)
                                val mediaItem = MediaItem.Builder()
                                    .setUri(Uri.parse(refreshed.url))
                                    .setSubtitleConfigurations(externalSubtitles.toList())
                                    .build()
                                val player = exoPlayer ?: return@runOnMain
                                player.setMediaSource(mediaSourceFactory.createMediaSource(mediaItem), resumePos)
                                player.prepare()
                                player.playWhenReady = wasPlaying
                                addLog("info", "media3-auth", "续期成功并恢复播放: ${redactSensitiveUrl(refreshed.url)} (pos=${resumePos}ms, playing=$wasPlaying)")
                            }
                            is RefreshResult.OriginAuthFailure -> {
                                val m = "[HTTP_AUTH_FAILED] 媒体服务器鉴权失败 (HTTP ${refreshed.code})"
                                _state.update { it.copy(errorMessage = m, isBuffering = false, isPlaying = false) }
                            }
                            is RefreshResult.IdentityMismatch -> {
                                val m = "[IDENTITY_MISMATCH] 续期后资源不一致，已拒绝续播"
                                _state.update { it.copy(errorMessage = m, isBuffering = false, isPlaying = false) }
                            }
                            is RefreshResult.Exhausted,
                            is RefreshResult.Failed -> {
                                val m = "[CDN_EXPIRED] 签名直链续期失败 (HTTP $httpCode)"
                                _state.update { it.copy(errorMessage = m, isBuffering = false, isPlaying = false) }
                            }
                            RefreshResult.Cancelled -> Unit
                        }
                    }
                }
                return
            }

            val msg = if (httpCode in setOf(401, 403, 404, 410)) {
                "[HTTP_AUTH_FAILED] Media3 网络错误 [${error.errorCodeName}] HTTP $httpCode: ${error.message}"
            } else {
                "Media3 播放错误 [${error.errorCodeName}]: ${error.message}"
            }
            Log.e("PrismHUD", msg)
            PrismDiagLog.log("M3-ERR", "$msg cause=${error.cause?.javaClass?.simpleName}:${error.cause?.message}")
            addLog("error", "media3", msg)
            _state.update { it.copy(errorMessage = msg, isBuffering = false, isPlaying = false) }
        }

        private inline fun <reified T : Throwable> findCause(root: Throwable?): T? {
            var cur = root
            var depth = 0
            while (cur != null && depth++ < 12) {
                if (cur is T) return cur
                cur = cur.cause
            }
            return null
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            currentPlaybackState = playbackState
            val label = when (playbackState) {
                Player.STATE_IDLE -> "IDLE"
                Player.STATE_BUFFERING -> "BUFFERING"
                Player.STATE_READY -> "READY"
                Player.STATE_ENDED -> "ENDED"
                else -> playbackState.toString()
            }
            if (playbackState == Player.STATE_READY) {
                startup?.let { if (it.fileLoadedMs == null) it.fileLoadedMs = it.elapsed() }
                checkAudioTracksPlayable()
            }
            if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                _state.update { it.copy(isEnded = playbackState == Player.STATE_ENDED, isBuffering = false, isPlaying = false, activeSubtitleCues = emptyList()) }
            }
            addLog("v", "media3", "状态变更: $label")
        }
    }

    private fun trackSupportLabel(code: Int): String = when (code) {
        C.FORMAT_HANDLED -> "HANDLED"
        C.FORMAT_EXCEEDS_CAPABILITIES -> "EXCEEDS_CAPABILITIES"
        C.FORMAT_UNSUPPORTED_DRM -> "UNSUPPORTED_DRM"
        C.FORMAT_UNSUPPORTED_SUBTYPE -> "UNSUPPORTED_SUBTYPE"
        C.FORMAT_UNSUPPORTED_TYPE -> "UNSUPPORTED_TYPE"
        else -> "UNKNOWN($code)"
    }

    private fun checkAudioTracksPlayable() {
        if (currentPlaybackState != Player.STATE_READY) return
        val src = _state.value.currentSource ?: return
        val audioDisabled = exoPlayer?.trackSelectionParameters?.disabledTrackTypes?.contains(C.TRACK_TYPE_AUDIO) == true
        if (audioDisabled) return
        var totalAudioTracks = 0
        var anySupported = false
        for (group in currentTracks.groups) {
            if (group.type != C.TRACK_TYPE_AUDIO) continue
            for (tIdx in 0 until group.length) {
                totalAudioTracks++
                if (group.isTrackSupported(tIdx)) {
                    anySupported = true
                    break
                }
            }
            if (anySupported) break
        }
        if (totalAudioTracks > 0 && !anySupported) {
            Log.w("PrismHUD", "[AUDIO-FALLBACK] Media3 STATE_READY 检测到 $totalAudioTracks 条音轨均不受支持，触发静默切 libmpv: ${src.displayName}")
            addLog("warn", "media3-audio", "所有音轨均无可用解码器，准备无缝切换 libmpv 续播")
            _unsupportedAudioFallback.value = src.uri
        }
    }

    private val analyticsListener = object : AnalyticsListener {
        override fun onVideoDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            videoDecoderName = decoderName
            startup?.let { if (it.decoderInitMs == null) it.decoderInitMs = it.elapsed() }
            Log.i("PrismHUD", "Media3 decoder initialized: $decoderName")
            addLog("info", "media3", "视频解码器: $decoderName")
        }

        override fun onVideoInputFormatChanged(
            eventTime: AnalyticsListener.EventTime,
            format: Format,
            decoderReuseEvaluation: DecoderReuseEvaluation?
        ) {
            videoCodecMime = format.sampleMimeType ?: "-"
            videoFps = if (format.frameRate > 0f) String.format(Locale.US, "%.2f", format.frameRate) else "-"
            val codecsSuffix = format.codecs?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            videoDvProfileLabel = when (DolbyVisionPolicyLogic.classifyDvFormat(format.sampleMimeType, format.codecs)) {
                DvProfile.PROFILE_5 -> "DV P5$codecsSuffix"
                DvProfile.PROFILE_7 -> "DV P7$codecsSuffix"
                DvProfile.PROFILE_8 -> "DV P8$codecsSuffix"
                DvProfile.OTHER_DV -> "DV$codecsSuffix"
                DvProfile.NONE -> when (format.colorInfo?.colorTransfer) {
                    C.COLOR_TRANSFER_ST2084 -> "HDR10 (PQ)"
                    C.COLOR_TRANSFER_HLG -> "HLG"
                    else -> "SDR"
                }
            }
            colorInfoText = formatColorInfo(format.colorInfo)
            val fmtMsg = "Media3 format: $videoCodecMime dv=$videoDvProfileLabel ${format.width}x${format.height} @ ${videoFps}fps color=$colorInfoText"
            Log.i("PrismHUD", fmtMsg)
            PrismDiagLog.log("M3", fmtMsg)
            addLog(
                "info",
                "media3",
                "视频流: $videoCodecMime ${format.width}x${format.height} @ ${videoFps}fps | color=${colorInfoText}"
            )
        }

        override fun onDroppedVideoFrames(
            eventTime: AnalyticsListener.EventTime,
            droppedFrames: Int,
            elapsedMs: Long
        ) {
            droppedFramesTotal += droppedFrames
        }

        override fun onVideoCodecError(
            eventTime: AnalyticsListener.EventTime,
            videoCodecError: Exception
        ) {
            val msg = "Media3 onVideoCodecError: ${videoCodecError.message}"
            Log.e("PrismHUD", msg, videoCodecError)
            addLog("error", "media3-codec", msg)
        }

        override fun onAudioDecoderInitialized(
            eventTime: AnalyticsListener.EventTime,
            decoderName: String,
            initializedTimestampMs: Long,
            initializationDurationMs: Long
        ) {
            Log.i("PrismHUD", "Media3 audio decoder initialized: $decoderName")
            addLog("info", "media3-audio", "音频解码器: $decoderName")
        }

        override fun onAudioSinkError(
            eventTime: AnalyticsListener.EventTime,
            audioSinkError: Exception
        ) {
            val msg = "Media3 onAudioSinkError: ${audioSinkError.message}"
            Log.e("PrismHUD", msg, audioSinkError)
            addLog("error", "media3-audio", msg)
            val srcUri = _state.value.currentSource?.uri
            if (srcUri != null) {
                _unsupportedAudioFallback.value = srcUri
            }
        }

        override fun onVideoDisabled(
            eventTime: AnalyticsListener.EventTime,
            decoderCounters: androidx.media3.exoplayer.DecoderCounters
        ) {
            Log.w("PrismHUD", "Media3 onVideoDisabled")
            addLog("warn", "media3", "视频渲染器已停用 (onVideoDisabled)")
        }
    }

    // Zero-copy MediaCodec HEVC Main 10 -> DvP5RpuSurface (GL_EXT_YUV_target + highp RPU) for DV P5, P7 (BL), P8.1 (PQ)
    private fun p5AdapterFactory(base: MediaCodecAdapter.Factory) = MediaCodecAdapter.Factory { cfg ->
        val fmt = cfg.format
        val dvProfile = DolbyVisionPolicyLogic.classifyDvFormat(fmt.sampleMimeType, fmt.codecs)
        val dvTag = when (dvProfile) {
            DvProfile.PROFILE_8 -> "P8"
            DvProfile.PROFILE_7 -> "P7"
            DvProfile.PROFILE_5 -> "P5"
            else -> "DV"
        }
        val isStaticBl = dvProfile == DvProfile.PROFILE_7
        if (cfg.codecInfo.codecMimeType != MimeTypes.VIDEO_H265 || !isGpuRpuEligible(fmt, openDolbyPolicy)) {
            val adapter = base.createAdapter(cfg)
            if (cfg.codecInfo.codecMimeType == MimeTypes.VIDEO_H265 &&
                DolbyVisionPolicyLogic.effectivePolicy(openDolbyPolicy, dvProfile) == DolbyOutputPolicy.HDR_BASE_FALLBACK) {
                val transfer = when (fmt.colorInfo?.colorTransfer) {
                    C.COLOR_TRANSFER_HLG -> "HLG"
                    C.COLOR_TRANSFER_ST2084 -> "HDR10"
                    C.COLOR_TRANSFER_SDR -> "SDR"
                    else -> if (isStaticBl) "HDR10" else "随片源"
                }
                outputMapping = "$dvTag · HEVC 基础层 ($transfer)"
                Log.i("PrismHUD", "EXO-BASE profile=$dvProfile transfer=$transfer decoder=${cfg.codecInfo.name}")
            } else if (dvProfile != DvProfile.NONE) {
                outputMapping = "$dvTag · 系统解码"
            } else {
                outputMapping = "系统输出"
            }
            return@Factory adapter
        }

        val seq = openSeq.get()
        val outSurface = cfg.surface
        if (cfg.crypto != null || fmt.drmInitData != null || outSurface == null || !DvP5RpuSurface.isSupported()) {
            throw java.io.IOException("$dvTag RPU GPU path unavailable")
        }
        val bridge = try {
            DvP5RpuSurface(outSurface) {
                mainHandler.post {
                    if (seq == openSeq.get()) handleDvP5Unsupported(fmt.codecs.orEmpty())
                }
            }
        } catch (e: Exception) {
            throw java.io.IOException("$dvTag RPU GPU initialization failed", e)
        }
        try {
            val mf = cfg.mediaFormat
            mf.setString(android.media.MediaFormat.KEY_MIME, MimeTypes.VIDEO_H265)
            mf.setInteger(android.media.MediaFormat.KEY_PROFILE, android.media.MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10)
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                listOf("level", "color-transfer-request", "hdr-static-info", "hdr10-plus-info").forEach { key ->
                    if (mf.containsKey(key)) mf.removeKey(key)
                }
            }
            val codec = base.createAdapter(
                MediaCodecAdapter.Configuration.createForVideoDecoding(
                    cfg.codecInfo, mf, fmt, bridge.inputSurface(), null
                )
            )
            p5Surface = bridge
            bridge.setToneMappingMode(_renderConfig.value.exoDvToneMapMode)
            if (fmt.height > 0) bridge.setDisplay(fmt.width * fmt.pixelWidthHeightRatio / fmt.height, p5ScaleMode.name)
            bridge.setTransform(p5RotationDeg, p5MirrorX, p5Zoom)
            _state.update { it.copy(gpuScalesVideo = true) }
            outputMapping = if (isStaticBl) "P7 · BL 硬解 highp" else "$dvTag · RPU 硬解 highp"
            addLog("info", "media3-dv", "DV $dvTag 启用零拷贝 HEVC Main10 硬解 + ${if (isStaticBl) "静态 HDR10 BL" else "逐帧 RPU"} highp (${cfg.codecInfo.name})")
            var outputs = 0L
            val recoveryGate = DolbyVisionRpuParser.P5RecoveryGate()
            fun mappingFor(pts: Long): DolbyVisionRpuParser.ParsedRpu? {
                if (isStaticBl) {
                    if (outputs++ % 100L == 0L) {
                        val tgt = DvToneMapLogic.targetNits(_renderConfig.value.exoDvToneMapMode, -1f, DolbyVisionRpuParser.ParsedRpu.HDR10_BT2020_PQ.sceneMaxNits).toInt()
                        Log.i("PrismHUD", "P7 BL ptsUs=$pts peak=${DolbyVisionRpuParser.ParsedRpu.HDR10_BT2020_PQ.sceneMaxNits} tgt=$tgt mode=${_renderConfig.value.exoDvToneMapMode} gamma=2.4")
                    }
                    return DolbyVisionRpuParser.ParsedRpu.HDR10_BT2020_PQ
                }
                val rawRpu = p5RpuTracker.consumeForPresentationTime(pts)
                val nonPqP8 = dvProfile == DvProfile.PROFILE_8 &&
                    rawRpu !== DolbyVisionRpuParser.ParsedRpu.DEFAULT &&
                    rawRpu.signalEotf != 65535
                val rpu = if (nonPqP8) DolbyVisionRpuParser.ParsedRpu.DEFAULT else rawRpu
                val count = p5RpuTracker.parsedCount
                val decision = recoveryGate.evaluate(rpu, p5RpuTracker.consecutiveMisses)
                val newToken = (decision as? DolbyVisionRpuParser.P5RecoveryGate.Decision.Suppress)?.scheduleToken
                if (outputs++ % 100L == 0L || newToken != null) {
                    val tgt = DvToneMapLogic.targetNits(_renderConfig.value.exoDvToneMapMode, rawRpu.sceneAvgNits, rawRpu.sceneMaxNits).toInt()
                    Log.i("PrismHUD", "$dvTag RPU ptsUs=$pts parsed=$count misses=${p5RpuTracker.misses} " +
                        "au=${p5RpuTracker.accessUnits} nal=${p5RpuTracker.rpuNals} crc=${p5RpuTracker.crcValid} " +
                        "eotf=${rawRpu.signalEotf} peak=${rawRpu.sceneMaxNits} " +
                        "avg=${String.format(Locale.US, "%.1f", rawRpu.sceneAvgNits)} tgt=$tgt mode=${_renderConfig.value.exoDvToneMapMode} " +
                        "fp=${rawRpu.fingerprint} " +
                        "ycc0=${String.format(Locale.US, "%.3f", rawRpu.iptToLms[0])} " +
                        "off0=${String.format(Locale.US, "%.4f", rawRpu.iptOffset[0])} " +
                        "lms0=${String.format(Locale.US, "%.3f", rawRpu.lmsToBt2020[0])} " +
                        "default=${rpu === DolbyVisionRpuParser.ParsedRpu.DEFAULT} " +
                        "branches=[${p5RpuTracker.formatBranchSummary()}]")
                }
                return when (decision) {
                    is DolbyVisionRpuParser.P5RecoveryGate.Decision.Suppress -> {
                        // A paused seek may produce only one image. Never present the identity
                        // transform. Allow a newer seek or a valid RPU to cancel recovery.
                        val token = decision.scheduleToken
                        if (token != null) {
                            mainHandler.postDelayed({
                                if (seq == openSeq.get() && p5Surface === bridge && recoveryGate.shouldFire(token)) {
                                    handleDvP5Unsupported(fmt.codecs.orEmpty(), rpuMissing = true)
                                }
                            }, 350L)
                        }
                        null
                    }
                    is DolbyVisionRpuParser.P5RecoveryGate.Decision.Present -> decision.rpu
                }
            }
            val ptsByIndex = LongArray(128)
            object : MediaCodecAdapter by codec {
                override fun dequeueOutputBufferIndex(bufferInfo: android.media.MediaCodec.BufferInfo): Int {
                    val idx = codec.dequeueOutputBufferIndex(bufferInfo)
                    if (idx in ptsByIndex.indices) {
                        ptsByIndex[idx] = bufferInfo.presentationTimeUs
                    }
                    return idx
                }

                override fun releaseOutputBuffer(index: Int, renderTimeStampNs: Long) {
                    val pts = if (index in ptsByIndex.indices) ptsByIndex[index] else -1L
                    val rpu = mappingFor(pts)
                    if (rpu == null) return codec.releaseOutputBuffer(index, false)
                    bridge.onFrameReleased(renderTimeStampNs, rpu)
                    codec.releaseOutputBuffer(index, renderTimeStampNs)
                }

                override fun releaseOutputBuffer(index: Int, render: Boolean) {
                    if (render) {
                        val pts = if (index in ptsByIndex.indices) ptsByIndex[index] else -1L
                        val rpu = mappingFor(pts)
                        if (rpu == null) return codec.releaseOutputBuffer(index, false)
                        bridge.onFrameReleased(0L, rpu)
                    }
                    codec.releaseOutputBuffer(index, render)
                }

                override fun flush() {
                    recoveryGate.onFlush()
                    outputs = 0L
                    p5RpuTracker.clearQueueOnSeek()
                    bridge.clearPendingFrames()
                    codec.flush()
                }

                override fun setOutputSurface(surface: Surface) = bridge.redirect(surface)
                override fun detachOutputSurface() = bridge.redirect(null)
                override fun release() {
                    try {
                        codec.release()
                    } finally {
                        recoveryGate.cancel()
                        if (p5Surface === bridge) {
                            p5Surface = null
                            _state.update { it.copy(gpuScalesVideo = false) }
                        }
                        bridge.close()
                        p5RpuTracker.reset()
                    }
                }
            }
        } catch (e: Exception) {
            bridge.close()
            throw e
        }
    }

    private class PrismMediaCodecVideoRenderer(
        private val context: Context,
        codecAdapterFactory: MediaCodecAdapter.Factory,
        mediaCodecSelector: MediaCodecSelector,
        allowedVideoJoiningTimeMs: Long,
        enableDecoderFallback: Boolean,
        eventHandler: Handler,
        eventListener: VideoRendererEventListener,
        private val rpuTracker: DolbyVisionRpuParser.RpuTracker,
        private val policyProvider: () -> DolbyOutputPolicy,
        private val onLog: (String, String, String) -> Unit
    ) : MediaCodecVideoRenderer(
        context,
        codecAdapterFactory,
        mediaCodecSelector,
        allowedVideoJoiningTimeMs,
        enableDecoderFallback,
        eventHandler,
        eventListener,
        DefaultRenderersFactory.MAX_DROPPED_VIDEO_FRAME_COUNT_TO_NOTIFY
    ) {
        private var activeMappedDvRpu = false

        override fun getMediaFormat(
            format: Format,
            codecMimeType: String,
            codecMaxValues: CodecMaxValues,
            codecOperatingRate: Float,
            deviceNeedsNoPostProcessWorkaround: Boolean,
            tunnelingAudioSessionId: Int
        ): android.media.MediaFormat {
            val dvProf = DolbyVisionPolicyLogic.classifyDvFormat(format.sampleMimeType, format.codecs)
            activeMappedDvRpu = codecMimeType == MimeTypes.VIDEO_H265 &&
                (dvProf == DvProfile.PROFILE_5 || dvProf == DvProfile.PROFILE_8) &&
                isGpuRpuEligible(format, policyProvider())
            return super.getMediaFormat(
                format, codecMimeType, codecMaxValues, codecOperatingRate,
                deviceNeedsNoPostProcessWorkaround, tunnelingAudioSessionId
            )
        }

        override fun onQueueInputBuffer(buffer: DecoderInputBuffer) {
            if (activeMappedDvRpu) {
                rpuTracker.onAccessUnit(buffer.data, buffer.timeUs)
            }
            super.onQueueInputBuffer(buffer)
        }

        override fun canReuseCodec(
            codecInfo: MediaCodecInfo,
            oldFormat: Format,
            newFormat: Format
        ): androidx.media3.exoplayer.DecoderReuseEvaluation {
            val policy = policyProvider()
            if (isGpuRpuEligible(oldFormat, policy) != isGpuRpuEligible(newFormat, policy) ||
                DolbyVisionPolicyLogic.classifyDvFormat(oldFormat.sampleMimeType, oldFormat.codecs) !=
                DolbyVisionPolicyLogic.classifyDvFormat(newFormat.sampleMimeType, newFormat.codecs)
            ) {
                return androidx.media3.exoplayer.DecoderReuseEvaluation(
                    codecInfo.name, oldFormat, newFormat,
                    androidx.media3.exoplayer.DecoderReuseEvaluation.REUSE_RESULT_NO,
                    androidx.media3.exoplayer.DecoderReuseEvaluation.DISCARD_REASON_MIME_TYPE_CHANGED
                )
            }
            return super.canReuseCodec(codecInfo, oldFormat, newFormat)
        }

        override fun supportsFormat(mediaCodecSelector: MediaCodecSelector, format: Format): Int {
            val profile = DolbyVisionPolicyLogic.classifyDvFormat(format.sampleMimeType, format.codecs)
            if (profile == DvProfile.PROFILE_5 || profile == DvProfile.PROFILE_7 || profile == DvProfile.PROFILE_8) {
                val decoders = resolveDvDecoders(mediaCodecSelector, format, requiresSecureDecoder = false)
                if (decoders.firstOrNull()?.codecMimeType == MimeTypes.VIDEO_H265 && format.drmInitData == null)
                    return RendererCapabilities.create(C.FORMAT_HANDLED)
                if (profile == DvProfile.PROFILE_5 && decoders.isEmpty()) {
                    return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE)
                }
            }
            return super.supportsFormat(mediaCodecSelector, format)
        }

        override fun getDecoderInfos(
            mediaCodecSelector: MediaCodecSelector,
            format: Format,
            requiresSecureDecoder: Boolean
        ): List<MediaCodecInfo> {
            val profile = DolbyVisionPolicyLogic.classifyDvFormat(format.sampleMimeType, format.codecs)
            if (profile == DvProfile.NONE) {
                return super.getDecoderInfos(mediaCodecSelector, format, requiresSecureDecoder)
            }
            return resolveDvDecoders(mediaCodecSelector, format, requiresSecureDecoder)
        }

        private fun resolveDvDecoders(
            mediaCodecSelector: MediaCodecSelector,
            format: Format,
            requiresSecureDecoder: Boolean
        ): List<MediaCodecInfo> {
            val profile = DolbyVisionPolicyLogic.classifyDvFormat(format.sampleMimeType, format.codecs)
            val policy = DolbyVisionPolicyLogic.effectivePolicy(policyProvider(), profile)
            val nativeDv = runCatching {
                mediaCodecSelector.getDecoderInfos(MimeTypes.VIDEO_DOLBY_VISION, requiresSecureDecoder, false)
                    .filter { info ->
                        if (policy == DolbyOutputPolicy.NATIVE_ONLY) {
                            info.hardwareAccelerated && !info.softwareOnly &&
                                runCatching { info.isFormatSupported(context, format) }.getOrDefault(false)
                        } else if (profile == DvProfile.PROFILE_5 || profile == DvProfile.PROFILE_7 || profile == DvProfile.PROFILE_8) {
                            runCatching { info.isFormatSupported(context, format) }.getOrDefault(false)
                        } else {
                            true
                        }
                    }
            }.getOrDefault(emptyList())
            if (profile == DvProfile.PROFILE_5 || profile == DvProfile.PROFILE_7 || profile == DvProfile.PROFILE_8) {
                val tag = when (profile) {
                    DvProfile.PROFILE_8 -> "P8"
                    DvProfile.PROFILE_7 -> "P7"
                    else -> "P5"
                }
                Log.i("PrismHUD", "$tag policy=$policy native=${nativeDv.size} secure=$requiresSecureDecoder drm=${format.drmInitData != null} transfer=${format.colorInfo?.colorTransfer}")
            }
            if (policy == DolbyOutputPolicy.NATIVE_ONLY) return nativeDv
            if (nativeDv.isEmpty() && !requiresSecureDecoder && isGpuRpuEligible(format, policy)) {
                val candidates = runCatching {
                    MediaCodecUtil.getDecoderInfos(MimeTypes.VIDEO_H265, false, false)
                        .filter { info ->
                            info.hardwareAccelerated && !info.softwareOnly &&
                                (info.capabilities?.profileLevels.isNullOrEmpty() ||
                                    info.capabilities?.profileLevels?.any {
                                        it.profile == android.media.MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10
                                    } == true)
                        }
                        .map { info ->
                            MediaCodecInfo.newInstance(
                                info.name,
                                MimeTypes.VIDEO_DOLBY_VISION,
                                MimeTypes.VIDEO_H265,
                                null,
                                true,
                                false,
                                info.vendor,
                                false,
                                false
                            )
                        }
                }.getOrDefault(emptyList())
                if (candidates.isNotEmpty()) {
                    val tag = when (profile) {
                        DvProfile.PROFILE_8 -> "P8"
                        DvProfile.PROFILE_7 -> "P7"
                        else -> "P5"
                    }
                    onLog("info", "media3-dv", "DV $tag (${format.codecs}) 命中零拷贝 ${if (profile == DvProfile.PROFILE_7) "BL" else "RPU"} highp 硬解路径: ${candidates.first().name}")
                    return candidates
                }
            }
            val hevcHwWrapped = if (profile == DvProfile.PROFILE_5) {
                emptyList()
            } else {
                runCatching {
                    MediaCodecUtil.getDecoderInfos(MimeTypes.VIDEO_H265, requiresSecureDecoder, false)
                        .filter { !it.softwareOnly }
                        .map { info ->
                            MediaCodecInfo.newInstance(
                                info.name,
                                MimeTypes.VIDEO_DOLBY_VISION,
                                MimeTypes.VIDEO_H265,
                                null,
                                info.hardwareAccelerated,
                                info.softwareOnly,
                                info.vendor,
                                false,
                                false
                            )
                        }
                }.getOrDefault(emptyList())
            }
            return when (
                DolbyVisionPolicyLogic.selectDecoderStrategy(
                    profile = profile,
                    policy = policy,
                    hasSupportedNativeDv = nativeDv.isNotEmpty(),
                    hasHwHevc = hevcHwWrapped.isNotEmpty()
                )
            ) {
                DvDecoderDecision.REJECT_UNSUPPORTED_P5 -> {
                    onLog("warn", "media3-dv", "DV P5 (${format.codecs}) 拒绝普通 HEVC 回退 (policy=$policy, nativeDv=${nativeDv.size})")
                    emptyList()
                }
                DvDecoderDecision.NATIVE_DV_ONLY -> nativeDv
                DvDecoderDecision.HEVC_BASE_ONLY -> {
                    onLog("info", "media3-dv", "DV P7/P8 (${format.codecs}) 仅使用 HEVC 基础层硬解: ${hevcHwWrapped.firstOrNull()?.name}")
                    hevcHwWrapped
                }
                DvDecoderDecision.NATIVE_DV_THEN_HEVC_BASE -> nativeDv + hevcHwWrapped
                DvDecoderDecision.USE_DEFAULT -> nativeDv
            }
        }
    }

    /**
     * Defers FfmpegAudioRenderer ONLY when stereo downmix is OFF and raw DefaultAudioSink
     * natively supports passthrough for the compressed audio track.
     */
    private class PassthroughDeferringAudioRenderer(
        private val delegate: FfmpegAudioRenderer,
        private val downmixEnabledProvider: () -> Boolean,
        private val rawSinkSupportsFormat: (Format) -> Boolean
    ) : Renderer by delegate, RendererCapabilities by delegate {
        override fun getName(): String = delegate.name
        override fun getTrackType(): Int = delegate.trackType
        override fun getCapabilities(): RendererCapabilities = this

        override fun supportsFormat(format: Format): Int {
            val isCompressed = format.sampleMimeType != null &&
                format.sampleMimeType != MimeTypes.AUDIO_RAW &&
                !Util.isEncodingLinearPcm(format.pcmEncoding)
            if (!downmixEnabledProvider() && isCompressed && rawSinkSupportsFormat(format)) {
                return RendererCapabilities.create(C.FORMAT_UNSUPPORTED_SUBTYPE)
            }
            return delegate.supportsFormat(format)
        }
    }

    /**
     * Wraps DefaultAudioSink to:
     * 1) Prevent compressed passthrough from bypassing stereo downmix when enabled;
     * 2) Support dynamic positive/negative audio delay via presentationTimeUs + handleDiscontinuity().
     */
    private class PrismAudioSink(
        delegate: AudioSink,
        private val downmixEnabledProvider: () -> Boolean,
        private val audioDelayUsProvider: () -> Long
    ) : ForwardingAudioSink(delegate) {
        private var appliedDelayUs: Long = 0L

        override fun supportsFormat(format: Format): Boolean {
            if (shouldBlockPassthrough(format)) return false
            return super.supportsFormat(format)
        }

        override fun getFormatSupport(format: Format): Int {
            if (shouldBlockPassthrough(format)) return AudioSink.SINK_FORMAT_UNSUPPORTED
            return super.getFormatSupport(format)
        }

        private fun shouldBlockPassthrough(format: Format): Boolean {
            if (!downmixEnabledProvider()) return false
            val isRaw = format.sampleMimeType == MimeTypes.AUDIO_RAW ||
                Util.isEncodingLinearPcm(format.pcmEncoding)
            return !isRaw
        }

        override fun handleBuffer(
            buffer: ByteBuffer,
            presentationTimeUs: Long,
            encodedAccessUnitCount: Int
        ): Boolean {
            val targetDelayUs = audioDelayUsProvider()
            if (targetDelayUs != appliedDelayUs) {
                super.handleDiscontinuity()
            }
            val shiftedPts = (presentationTimeUs + targetDelayUs).coerceAtLeast(0L)
            val handled = super.handleBuffer(buffer, shiftedPts, encodedAccessUnitCount)
            if (handled) {
                appliedDelayUs = targetDelayUs
            }
            return handled
        }

        override fun flush() {
            appliedDelayUs = audioDelayUsProvider()
            super.flush()
        }

        override fun reset() {
            appliedDelayUs = audioDelayUsProvider()
            super.reset()
        }
    }

    /**
     * Drives libass rendering timeline with subtitle delay compensation.
     * Uses the same 1e12us renderer clock offset convention as upstream AssRenderer.
     */
    private class PrismAssRenderer(
        private val assHandler: AssHandler,
        private val delayUsProvider: () -> Long
    ) : NoSampleRenderer() {
        override fun getName(): String = "PrismAssRenderer"
        override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
            assHandler.videoTime = (positionUs - 1_000_000_000_000L - delayUsProvider()).coerceAtLeast(0L)
        }
    }

    /**
     * Wraps TextRenderer to apply positive/negative subtitle delay directly to Media3 cue timing.
     */
    private class DelayableTextRenderer(
        private val delegate: TextRenderer,
        private val delayUsProvider: () -> Long
    ) : Renderer by delegate, RendererCapabilities by delegate {
        private var streamOffsetUs: Long = 0L

        override fun getName(): String = delegate.name
        override fun getTrackType(): Int = delegate.trackType
        override fun getCapabilities(): RendererCapabilities = this

        override fun enable(
            configuration: RendererConfiguration,
            formats: Array<Format>,
            stream: SampleStream,
            positionUs: Long,
            joining: Boolean,
            mayRenderStartOfStream: Boolean,
            startPositionUs: Long,
            offsetUs: Long,
            mediaPeriodId: ExoMediaSource.MediaPeriodId
        ) {
            streamOffsetUs = offsetUs
            delegate.enable(
                configuration,
                formats,
                stream,
                SubtitleTimingAndLayoutMath.shiftRendererPositionUs(positionUs, offsetUs, delayUsProvider()),
                joining,
                mayRenderStartOfStream,
                startPositionUs,
                offsetUs,
                mediaPeriodId
            )
        }

        override fun replaceStream(
            formats: Array<Format>,
            stream: SampleStream,
            startPositionUs: Long,
            offsetUs: Long,
            mediaPeriodId: ExoMediaSource.MediaPeriodId
        ) {
            streamOffsetUs = offsetUs
            delegate.replaceStream(formats, stream, startPositionUs, offsetUs, mediaPeriodId)
        }

        override fun resetPosition(positionUs: Long, sampleStreamIsResetToKeyFrame: Boolean) {
            delegate.resetPosition(
                SubtitleTimingAndLayoutMath.shiftRendererPositionUs(positionUs, streamOffsetUs, delayUsProvider()),
                sampleStreamIsResetToKeyFrame
            )
        }

        override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
            delegate.render(
                SubtitleTimingAndLayoutMath.shiftRendererPositionUs(positionUs, streamOffsetUs, delayUsProvider()),
                elapsedRealtimeUs
            )
        }
    }

    /**
     * Channel-layout-aware ITU-R BS.775 stereo downmix processor with soft-knee anti-clipping limiter.
     * Supports PCM 16-bit, 24-bit, 32-bit, and Float; gated dynamically by [enabledProvider].
     */
    private class PrismStereoDownmixAudioProcessor(
        private val enabledProvider: () -> Boolean
    ) : BaseAudioProcessor() {
        private var channelCount = 0
        private var encoding = C.ENCODING_INVALID
        private var scratch = FloatArray(8)

        override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
            if (!enabledProvider() ||
                inputAudioFormat.channelCount <= 2 ||
                !AudioDownmixMath.isSupportedEncoding(inputAudioFormat.encoding)
            ) {
                return AudioProcessor.AudioFormat.NOT_SET
            }
            channelCount = inputAudioFormat.channelCount
            encoding = inputAudioFormat.encoding
            if (scratch.size < channelCount) scratch = FloatArray(channelCount)
            return AudioProcessor.AudioFormat(
                inputAudioFormat.sampleRate,
                2,
                inputAudioFormat.encoding
            )
        }

        override fun queueInput(inputBuffer: ByteBuffer) {
            val ch = channelCount
            val enc = encoding
            val bps = AudioDownmixMath.bytesPerSample(enc)
            if (ch <= 2 || bps <= 0) return
            val frameSize = ch * bps
            val frameCount = inputBuffer.remaining() / frameSize
            if (frameCount <= 0) return

            val outBuffer = replaceOutputBuffer(frameCount * 2 * bps)
            AudioDownmixMath.downmixBuffer(inputBuffer, outBuffer, ch, enc, frameCount, scratch)
            outBuffer.flip()
        }

        override fun onReset() {
            channelCount = 0
            encoding = C.ENCODING_INVALID
        }
    }

    private fun formatColorInfo(info: ColorInfo?): Triple<String, String, String> {
        if (info == null) return Triple("-", "-", "-")
        val space = when (info.colorSpace) {
            C.COLOR_SPACE_BT601 -> "bt.601"
            C.COLOR_SPACE_BT709 -> "bt.709"
            C.COLOR_SPACE_BT2020 -> "bt.2020"
            else -> info.colorSpace.toString()
        }
        val transfer = when (info.colorTransfer) {
            C.COLOR_TRANSFER_SDR -> "sdr"
            C.COLOR_TRANSFER_ST2084 -> "pq(hdr10/dv)"
            C.COLOR_TRANSFER_HLG -> "hlg"
            C.COLOR_TRANSFER_LINEAR -> "linear"
            else -> info.colorTransfer.toString()
        }
        val range = when (info.colorRange) {
            C.COLOR_RANGE_LIMITED -> "tv"
            C.COLOR_RANGE_FULL -> "pc"
            else -> info.colorRange.toString()
        }
        return Triple(space, range, transfer)
    }

    private fun addLog(level: String, prefix: String, text: String) {
        if (!PrismDiagLog.isEnabled && !level.equals("error", true) && !level.equals("fatal", true)) return
        val entry = EngineLogLine(level = level, prefix = prefix, text = text)
        _logs.update { current ->
            val next = current + entry
            if (next.size > 2000) next.takeLast(2000) else next
        }
    }

    private inline fun runOnMain(crossinline block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post { block() }
        }
    }
}

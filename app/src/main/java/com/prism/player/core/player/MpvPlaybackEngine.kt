package com.prism.player.core.player

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Log
import android.view.Surface
import com.prism.player.core.network.CrossOriginAuthStrippingInterceptor
import com.prism.player.core.network.DirectAuthProbeResult
import com.prism.player.core.network.PrismHttp
import com.prism.player.core.network.RefreshResult
import com.prism.player.core.network.SignedUrlExpiry
import com.prism.player.core.network.SignedUrlSession
import com.prism.player.core.network.redactSensitiveUrl
import com.prism.player.core.network.sameOrigin
import dev.jdtech.mpv.MPVLib
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.Locale

internal fun mpvStreamLavfOptions(allowMultipleRequests: Boolean): String =
    if (allowMultipleRequests) {
        "reconnect=1,reconnect_streamed=1,reconnect_delay_max=5,multiple_requests=1,tcp_nodelay=1"
    } else {
        "reconnect=1,reconnect_streamed=1,reconnect_delay_max=5,tcp_nodelay=1"
    }

class MpvPlaybackEngine : PlaybackEngine {
    override val engineType: EngineType = EngineType.MPV

    private val _state = MutableStateFlow(PlaybackState())
    override val state: StateFlow<PlaybackState> = _state.asStateFlow()

    private val _diagnostics = MutableStateFlow(DiagnosticsSnapshot(engineType = EngineType.MPV))
    override val diagnostics: StateFlow<DiagnosticsSnapshot> = _diagnostics.asStateFlow()

    private val _capabilities = MutableStateFlow(EngineCapabilities())
    override val capabilities: StateFlow<EngineCapabilities> = _capabilities.asStateFlow()

    private val _logs = MutableStateFlow<List<EngineLogLine>>(emptyList())
    override val logs: StateFlow<List<EngineLogLine>> = _logs.asStateFlow()

    private val _renderConfig = MutableStateFlow(PlaybackRenderConfig())
    override val renderConfig: StateFlow<PlaybackRenderConfig> = _renderConfig.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null

    private var appContext: Context? = null
    @Volatile
    private var mpv: MPVLib? = null

    /** 由 DualEngineController 在每次 open/切核前注入本次起播尝试；finished 后自动失效，无需手动清理。 */
    @Volatile
    internal var startup: StartupAttempt? = null

    /** libmpv 没有「已渲染首帧」回调，首帧时刻只能由事件推断，报告里会标注为估算值。 */
    private fun noteStartupFirstFrame() {
        val attempt = startup ?: return
        attempt.firstFrame(estimated = true)
    }
    private var activePfd: ParcelFileDescriptor? = null
    private var attachedSurface: Surface? = null
    private var surfaceWidth: Int = 0
    private var surfaceHeight: Int = 0
    private val surfaceLock = Any()
    private val surfaceGen = AtomicLong(0L)
    private var pendingStartPositionMs: Long = 0L
    @Volatile
    private var pendingStartPaused: Boolean = false
    private data class PendingTuning(val speed: Float, val audioDelaySec: Double, val subDelaySec: Double)
    @Volatile
    private var pendingTuning: PendingTuning? = null
    @Volatile
    private var deviceCompatRules: List<DeviceCompatRecord> = emptyList()
    @Volatile
    private var activeCompatSummary: String = ""
    @Volatile
    private var activeVideoCodecHint: String = "*"
    var onDeviceCompatRulesChanged: ((List<DeviceCompatRecord>) -> Unit)? = null
    @Volatile
    private var pendingOpen: Triple<MediaSource, Long, Boolean>? = null
    private var lastHudLogMs: Long = 0L
    @Volatile
    private var lastCriticalError: String? = null
    @Volatile
    private var fileLoadedForCurrentOpen: Boolean = false
    private val pendingExternalSubsLock = Any()
    private val pendingExternalSubs = mutableListOf<String>()
    private val activeExternalSubs = mutableListOf<String>()
    private val openSeq = AtomicLong(0L)
    private val seekSeq = AtomicLong(0L)
    @Volatile
    private var activeUrlSession: SignedUrlSession? = null
    @Volatile
    private var networkFailure: MpvNetworkFailure? = null
    @Volatile
    private var lastRenewalPosMs: Long = -1L
    @Volatile
    private var renewalCountForCurrentPos: Int = 0
    private data class MpvRenewalRestore(
        val posMs: Long,
        val paused: Boolean,
        val speed: Float,
        val aid: String?,
        val sid: String?,
        val externalSubs: List<String>
    )
    @Volatile
    private var pendingRestore: MpvRenewalRestore? = null
    private val mpvRenewalHttpClient: OkHttpClient by lazy {
        PrismHttp.builder()
            .addNetworkInterceptor(CrossOriginAuthStrippingInterceptor { activeUrlSession?.entryUrl })
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
    private val mpvPreResolveHttpClient: OkHttpClient by lazy {
        mpvRenewalHttpClient.newBuilder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(4500, TimeUnit.MILLISECONDS)
            .build()
    }
    private val preResolveSeq = AtomicLong(0L)
    @Volatile
    private var pendingPreResolve: Pair<Long, Deferred<Pair<SignedUrlSession, DirectAuthProbeResult>>>? = null
    private val logRing = ArrayDeque<EngineLogLine>(800)
    @Volatile
    private var lastLogEmitMs: Long = 0L
    @Volatile
    private var logEmitScheduled: Boolean = false
    @Volatile
    private var directFallbackAttempted: Boolean = false
    @Volatile
    private var isExecutingFallback: Boolean = false
    @Volatile
    private var lastEffectiveTargetUri: String? = null
    // 模块一-B：gpu-next 直挂 Android Surface 的安全挂载与自动回退
    @Volatile
    private var gpuNextUnsupported: Boolean = false
    @Volatile
    private var activeDvP5ToneMap: Boolean = false
    @Volatile
    private var activeDiskCacheEnabled: Boolean = false
    private var diskReadaheadBoostJob: Job? = null
    @Volatile private var preferBaseForOpen = false
    @Volatile private var baseFilterActive = false
    @Volatile private var videoDvProfile: Int? = null
    @Volatile private var colorPipelineSoftware: Boolean? = null
    @Volatile private var suspectCopyFrames = 0
    @Volatile private var verifyingColor = false
    @Volatile private var verifiedNonDv = false
    @Volatile private var speedLimited = false
    private var lastDropCount = -1L
    private var dropWindowStart = 0L
    @Volatile private var lastDisplayRate = 0f
    @Volatile private var lastSurfaceHintFps = -1f
    @Volatile private var lastEnhAppliedDims: Pair<Int, Int> = 0 to 0
    @Volatile private var lastEnhAppliedFpsBucket: Int = -1
    @Volatile private var openStartedMs = 0L
    @Volatile private var p5HwCopyFailedForSession: Boolean = false
    @Volatile
    private var forceDvP5ForPendingOpen: Boolean = false
    @Volatile
    private var surfaceSettled: Boolean = false
    @Volatile
    private var playbackRestartedForCurrentOpen: Boolean = false
    @Volatile
    private var softBudgetAppliedForOpen: Boolean = false
    private val surfaceHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var surfaceAttachJob: kotlinx.coroutines.Job? = null
    @Suppress("PropertyName")
    private val SURFACE_SETTLE_DELAY_MS = 32L
    @Volatile private var currentRotationDeg: Int = 0
    @Volatile private var currentMirrorX: Boolean = false
    @Volatile private var userSubScale: Double = 1.0
    @Volatile private var userSubPos: Int = 100
    @Volatile private var selectedSubCodec: String = ""
    private val subViewportLock = Any()
    private var lastSentAssOverride: String? = null
    private var lastSentForceMargins: String? = null
    private var lastSentStretchImageSubs: String? = null
    private var lastSentSubScaleStr: String? = null
    private var lastSentSubPos: Int = -1

    private val eventObserver = object : MPVLib.EventObserver {
        override fun event(eventId: Int) {
            when (eventId) {
                MPVLib.MpvEvent.MPV_EVENT_START_FILE -> {
                    baseFilterActive = false
                    videoDvProfile = null
                    addLog("v", "mpv-event", "START_FILE")
                    fileLoadedForCurrentOpen = false
                    playbackRestartedForCurrentOpen = false
                    lastCriticalError = null
                    networkFailure = null
                    _state.update { it.copy(isBuffering = true, firstFrameRendered = false, isEnded = false, errorMessage = null) }
                }
                MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> {
                    fileLoadedForCurrentOpen = true
                    startup?.let { if (it.fileLoadedMs == null) it.fileLoadedMs = it.elapsed() }
                    Log.i("PrismHUD", "MPV loaded in ${android.os.SystemClock.elapsedRealtime() - openStartedMs}ms")
                    networkFailure = null
                    // Immediately clear start property so it never pollutes the next movie/file.
                    runCatching { mpv?.setPropertyString("start", "none") }
                    addLog("info", "mpv-event", "FILE_LOADED")
                    Log.i("PrismHUD", "MPV FILE_LOADED: ${_state.value.currentSource?.displayName}")
                    val restore = pendingRestore
                    pendingRestore = null
                    val tuning = pendingTuning
                    pendingTuning = null
                    val loadedSeq = openSeq.get()
                    val loadedSeekSeq = seekSeq.get()
                    val seekTarget = restore?.posMs ?: pendingStartPositionMs
                    val targetPaused = restore?.paused ?: pendingStartPaused
                    pendingStartPositionMs = 0L
                    pendingStartPaused = false
                    scope.launch {
                        if (openSeq.get() != loadedSeq || _state.value.currentSource == null) return@launch
                        mpv?.let { configureDolbyBase(it) }
                        val targetSpeed = tuning?.speed ?: restore?.speed
                        if (targetSpeed != null) runCatching { mpv?.setPropertyDouble("speed", targetSpeed.toDouble()) }
                        if (tuning != null) {
                            runCatching { mpv?.setPropertyDouble("audio-delay", tuning.audioDelaySec) }
                            runCatching { mpv?.setPropertyDouble("sub-delay", tuning.subDelaySec) }
                        }
                        runCatching { mpv?.setPropertyBoolean("pause", targetPaused) }
                        _state.update {
                            it.copy(
                                isPlaying = !targetPaused, isEnded = false, speed = targetSpeed ?: it.speed,
                                audioDelaySec = tuning?.audioDelaySec ?: it.audioDelaySec,
                                subDelaySec = tuning?.subDelaySec ?: it.subDelaySec
                            )
                        }
                        lockPrimaryVideoTrackIfDual()
                        runCatching { mpv?.setPropertyInt("video-rotate", currentRotationDeg) }
                        applyScaleMode(mpv, currentScaleMode)
                        val queuedSubs = synchronized(pendingExternalSubsLock) {
                            val merged = LinkedHashSet<String>()
                            restore?.externalSubs?.let { merged.addAll(it) }
                            merged.addAll(pendingExternalSubs)
                            pendingExternalSubs.clear()
                            merged.toList()
                        }
                        queuedSubs.forEach { path ->
                            runCatching {
                                mpv?.command(arrayOf("sub-add", path, "select"))
                                synchronized(pendingExternalSubsLock) {
                                    if (!activeExternalSubs.contains(path)) activeExternalSubs.add(path)
                                }
                                addLog("info", "sub", "FILE_LOADED 后已挂载外挂字幕: $path")
                            }
                        }
                        if (!_renderConfig.value.enableEmbeddedSubtitles && queuedSubs.isEmpty()) {
                            disableEmbeddedSubtitleIfSelected()
                        }
                        if (restore != null) {
                            delay(150L)
                            restore.aid?.let { aid ->
                                runCatching { mpv?.setPropertyString("aid", aid) }
                            }
                            restore.sid?.let { sid ->
                                runCatching { mpv?.setPropertyString("sid", sid) }
                            }
                            delay(100L)
                        }
                        if (loadedSeq != openSeq.get()) return@launch
                        refreshTracks()
                        val loadedInst = mpv
                        if (loadedInst != null) {
                            syncSubtitleViewportProtection(loadedInst)
                            maybeReapplyEnhancementForStreamMeta(loadedInst)
                        }
                        if (seekTarget > 0L) {
                            // FILE_LOADED 可能早于首个时间戳，此时 start 已交给 mpv，避免立刻重复远程 seek。
                            var curSec = runCatching { mpv?.getPropertyDouble("time-pos") }.getOrNull()
                            if ((curSec ?: 0.0) <= 0.0 && restore == null) {
                                for (attempt in 1..25) {
                                    delay(50L)
                                    if (openSeq.get() != loadedSeq || seekSeq.get() != loadedSeekSeq) return@launch
                                    curSec = runCatching { mpv?.getPropertyDouble("time-pos") }.getOrNull()
                                    if ((curSec ?: 0.0) > 0.0) break
                                }
                            }
                            if (openSeq.get() == loadedSeq && seekSeq.get() == loadedSeekSeq &&
                                curSec != null && curSec * 1000.0 < seekTarget - 3000.0
                            ) {
                                seekTo(seekTarget)
                            }
                        }
                        refreshDiagnostics()
                    }
                }
                MPVLib.MpvEvent.MPV_EVENT_VIDEO_RECONFIG -> {
                    addLog("v", "mpv-event", "VIDEO_RECONFIG")
                    scope.launch {
                        mpv?.let {
                            syncSubtitleViewportProtection(it)
                            maybeReapplyEnhancementForStreamMeta(it)
                        }
                        refreshDiagnostics()
                    }
                }
                MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> {
                    playbackRestartedForCurrentOpen = true
                    val paused = runCatching { mpv?.getPropertyBoolean("pause") }.getOrNull() ?: false
                    val videoW = _state.value.videoWidth.takeIf { it > 0 }
                        ?: runCatching { mpv?.getPropertyInt("video-params/w") }.getOrNull()
                        ?: 0
                    val markFirstFrame = fileLoadedForCurrentOpen && videoW > 0
                    val wasRendered = _state.value.firstFrameRendered
                    _state.update {
                        it.copy(
                            isBuffering = false,
                            isPlaying = !paused,
                            isEnded = false,
                            videoWidth = if (videoW > 0 && it.videoWidth <= 0) videoW else it.videoWidth,
                            firstFrameRendered = it.firstFrameRendered || markFirstFrame
                        )
                    }
                    if (!wasRendered && markFirstFrame) noteStartupFirstFrame()
                    scope.launch { refreshDiagnostics() }
                }
                MPVLib.MpvEvent.MPV_EVENT_END_FILE -> {
                    val curPos = _state.value.positionMs
                    val curDur = _state.value.durationMs
                    val reachedNaturalEnd = fileLoadedForCurrentOpen && curDur > 0L && curPos >= curDur - 3500L
                    addLog(
                        "info",
                        "mpv-end",
                        "END_FILE (loaded=$fileLoadedForCurrentOpen, naturalEnd=$reachedNaturalEnd, err=${lastCriticalError ?: "none"})"
                    )
                    // MPV may report a redirect failure without an HTTP status. Only retry
                    // a failed network open, never manual stops or decoder errors.
                    val seq = openSeq.get()
                    val failure = networkFailure
                    val authCode = failure?.authCode
                    val session = activeUrlSession
                    val retryNative = session?.nativeRedirects == true && !fileLoadedForCurrentOpen &&
                        failure?.redirect == true
                    val failedUrl = lastEffectiveTargetUri.orEmpty()
                    val isRemoteDirectHttp = failedUrl.startsWith("http://", true) || failedUrl.startsWith("https://", true)
                    val isLoopback = failedUrl.startsWith("http://127.0.0.1:")
                    if (!reachedNaturalEnd &&
                        !isExecutingFallback &&
                        (authCode != null || retryNative) &&
                        session != null &&
                        !session.cancelled &&
                        isRemoteDirectHttp &&
                        !isLoopback &&
                        renewalCountForCurrentPos == 0
                    ) {
                        networkFailure = null
                        renewalCountForCurrentPos = 1
                        lastRenewalPosMs = curPos
                        isExecutingFallback = true
                        val snapshotPaused = retryPaused(
                            fileLoadedForCurrentOpen, pendingStartPaused,
                            runCatching { mpv?.getPropertyBoolean("pause") }.getOrNull(), _state.value.isPlaying
                        )
                        val snapshotSpeed = pendingTuning?.speed ?: _state.value.speed
                        val snapshotAid = _state.value.audioTracks.firstOrNull { it.isSelected && !it.isOff }?.id
                        val snapshotSid = _state.value.subtitleTracks.firstOrNull { it.isSelected }?.id
                        val snapshotExtSubs = synchronized(pendingExternalSubsLock) { activeExternalSubs.toList() }
                        val snapshotSourceAuth = _state.value.currentSource?.authorization.orEmpty()
                        scope.launch {
                            try {
                                val reason = authCode?.let { "HTTP $it" } ?: "重定向失败"
                                val refreshed = if (authCode != null) session.refreshOnAuthFailure(failedUrl, authCode)
                                    else session.retryNativeOpen()
                                if (openSeq.get() != seq || session.cancelled) return@launch
                                when (refreshed) {
                                    is RefreshResult.Refreshed -> {
                                        val newUrl = refreshed.url
                                        pendingRestore = MpvRenewalRestore(
                                            posMs = curPos,
                                            paused = snapshotPaused,
                                            speed = snapshotSpeed,
                                            aid = snapshotAid,
                                            sid = snapshotSid,
                                            externalSubs = snapshotExtSubs
                                        )
                                        pendingStartPositionMs = curPos
                                        lastEffectiveTargetUri = newUrl
                                        lastCriticalError = null
                                        val renewHeaders = buildMap {
                                            putAll(_state.value.currentSource?.customHeaders.orEmpty())
                                            if (snapshotSourceAuth.isNotBlank() && sameOrigin(newUrl, session.entryUrl)) {
                                                put("Authorization", snapshotSourceAuth)
                                            }
                                        }
                                        mpv?.setPropertyString("http-header-fields", StrmHeaderLogic.formatMpvHeaderFields(renewHeaders))
                                        mpv?.setPropertyString(
                                            "start",
                                            if (curPos > 0L) String.format(Locale.US, "+%.3f", curPos / 1000.0) else "none"
                                        )
                                        Log.i("PrismHUD", "[MPV-RENEW] $reason 续期成功，重载至 ${redactSensitiveUrl(newUrl)} (pos=${curPos}ms, paused=$snapshotPaused)")
                                        addLog("info", "mpv-renew", "签名直链续期成功，重载至 ${redactSensitiveUrl(newUrl)} (pos=${curPos}ms)")
                                        runCatching {
                                            mpv?.setPropertyString("stream-lavf-o", mpvStreamLavfOptions(allowMultipleRequests = true))
                                        }
                                        mpv?.command(arrayOf("loadfile", newUrl, "replace"))
                                        mpv?.setPropertyBoolean("pause", snapshotPaused)
                                    }
                                    is RefreshResult.OriginAuthFailure -> {
                                        val m = "[HTTP_AUTH_FAILED] 媒体服务器鉴权失败 (HTTP ${refreshed.code})"
                                        Log.e("PrismHUD", m)
                                        _state.update { it.copy(isPlaying = false, isBuffering = false, errorMessage = m) }
                                    }
                                    is RefreshResult.IdentityMismatch -> {
                                        val m = "[IDENTITY_MISMATCH] 续期后资源大小或 ETag 不一致，已停止续播"
                                        Log.e("PrismHUD", m)
                                        _state.update { it.copy(isPlaying = false, isBuffering = false, errorMessage = m) }
                                    }
                                    is RefreshResult.Exhausted,
                                    is RefreshResult.Failed -> {
                                        val code = (refreshed as? RefreshResult.Failed)?.code ?: 0
                                        val m = when {
                                            code > 0 -> "重新解析播放地址失败 (HTTP $code)"
                                            authCode != null -> "[CDN_EXPIRED] 重新解析后仍无法播放 ($reason)"
                                            else -> "重定向失败，无法重新解析播放地址"
                                        }
                                        Log.e("PrismHUD", m)
                                        _state.update { it.copy(isPlaying = false, isBuffering = false, errorMessage = m) }
                                    }
                                    RefreshResult.Cancelled -> Unit
                                }
                            } finally {
                                delay(400L)
                                if (openSeq.get() == seq) isExecutingFallback = false
                            }
                        }
                        return
                    }
                    // 仅当硬件直出（mediacodec 零拷贝）在未加载完成前真正失败时，自动回退一次 mediacodec-copy
                    val canFallbackDirectToCopy = !activeDvP5ToneMap && !fileLoadedForCurrentOpen &&
                        !isExecutingFallback &&
                        !directFallbackAttempted &&
                        _renderConfig.value.hwdecMode in listOf(HwdecMode.AUTO, HwdecMode.MEDIACODEC_DIRECT) &&
                        lastEffectiveTargetUri != null &&
                        (lastCriticalError?.lowercase(Locale.US)?.let {
                            it.contains("mediacodec") || it.contains("hwdec") || it.contains("decoder") || it.contains("surface")
                        } == true)
                    if (canFallbackDirectToCopy) {
                        directFallbackAttempted = true
                        val uriToRetry = lastEffectiveTargetUri
                        val resumePos = _state.value.positionMs
                        isExecutingFallback = true
                        lastCriticalError = null
                        scope.launch {
                            runCatching {
                                if (seq != openSeq.get() || activeDvP5ToneMap) return@launch
                                addLog("warn", "hwdec-fallback", "硬件直出初始化失败，自动回退至 mediacodec-copy 重试")
                                mpv?.setPropertyString("hwdec", effectiveHwdecValue(HwdecMode.MEDIACODEC_COPY))
                                if (uriToRetry != null) {
                                    pendingStartPositionMs = resumePos
                                    mpv?.command(arrayOf("loadfile", uriToRetry, "replace"))
                                    mpv?.setPropertyBoolean("pause", pendingStartPaused)
                                }
                            }
                            delay(500L)
                            if (openSeq.get() == seq) isExecutingFallback = false
                        }
                        return
                    }
                    val errMsg = if (!fileLoadedForCurrentOpen && !isExecutingFallback) {
                        failure?.message ?: lastCriticalError ?: "片源无法打开或服务器拒绝连接（请点击诊断查看详情或切换内核）"
                    } else null
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            isBuffering = false,
                            isEnded = reachedNaturalEnd,
                            errorMessage = errMsg ?: it.errorMessage
                        )
                    }
                }
                @Suppress("DEPRECATION")
                MPVLib.MpvEvent.MPV_EVENT_IDLE -> {
                    _state.update { it.copy(isPlaying = false, isBuffering = false) }
                }
            }
        }

        override fun eventProperty(property: String, value: Long) {
            when (property) {
                "track-list/count" -> scope.launch { refreshTracks() }
                "video-params/w" -> {
                    val w = value.toInt()
                    val wasRendered = _state.value.firstFrameRendered
                    val readyNow = fileLoadedForCurrentOpen && playbackRestartedForCurrentOpen &&
                        !_state.value.isBuffering && w > 0
                    _state.update {
                        it.copy(
                            videoWidth = w,
                            firstFrameRendered = it.firstFrameRendered || readyNow
                        )
                    }
                    if (!wasRendered && readyNow) noteStartupFirstFrame()
                }
                "video-params/h" -> _state.update { it.copy(videoHeight = value.toInt()) }
            }
        }

        override fun eventProperty(property: String, value: Double) {
            when (property) {
                "time-pos" -> {
                    val ms = (value * 1000.0).toLong().coerceAtLeast(0L)
                    if (renewalCountForCurrentPos > 0 && lastRenewalPosMs >= 0L && ms >= lastRenewalPosMs + 10_000L) {
                        renewalCountForCurrentPos = 0
                    }
                    val beforePos = _state.value
                    val readyNow = fileLoadedForCurrentOpen && playbackRestartedForCurrentOpen &&
                        !beforePos.firstFrameRendered && !beforePos.isBuffering &&
                        beforePos.videoWidth > 0 && value > 0.0
                    _state.update {
                        it.copy(
                            positionMs = ms,
                            firstFrameRendered = it.firstFrameRendered || readyNow
                        )
                    }
                    if (readyNow) noteStartupFirstFrame()
                }
                "duration" -> _state.update { it.copy(durationMs = (value * 1000.0).toLong().coerceAtLeast(0L)) }
                "speed" -> _state.update { it.copy(speed = value.toFloat()) }
            }
        }

        override fun eventProperty(property: String, value: Boolean) {
            when (property) {
                "pause" -> _state.update { it.copy(isPlaying = !value) }
                "paused-for-cache" -> _state.update { it.copy(isBuffering = value) }
            }
        }

        override fun eventProperty(property: String) = Unit
        override fun eventProperty(property: String, value: String) = Unit
    }

    private val logObserver = object : MPVLib.LogObserver {
        override fun logMessage(prefix: String, level: Int, text: String) {
            val levelName = when (level) {
                MPVLib.MpvLogLevel.MPV_LOG_LEVEL_FATAL -> "fatal"
                MPVLib.MpvLogLevel.MPV_LOG_LEVEL_ERROR -> "error"
                MPVLib.MpvLogLevel.MPV_LOG_LEVEL_WARN -> "warn"
                MPVLib.MpvLogLevel.MPV_LOG_LEVEL_INFO -> "info"
                MPVLib.MpvLogLevel.MPV_LOG_LEVEL_V -> "v"
                MPVLib.MpvLogLevel.MPV_LOG_LEVEL_DEBUG -> "debug"
                MPVLib.MpvLogLevel.MPV_LOG_LEVEL_TRACE -> "trace"
                else -> "log"
            }
            addLog(levelName, prefix, text)
            // 模块一-B：gpu-next 直挂 Surface 失败（Missing surface pointer）→ 平滑回退 vo=gpu + mediacodec-copy
            val lowerText = text.lowercase(Locale.US)
            val isFatalOrErr = level == MPVLib.MpvLogLevel.MPV_LOG_LEVEL_FATAL ||
                level == MPVLib.MpvLogLevel.MPV_LOG_LEVEL_ERROR
            if (!isExecutingFallback && !gpuNextUnsupported && (
                    lowerText.contains("missing surface pointer") ||
                        (isFatalOrErr && lowerText.contains("gpu-next") &&
                            (lowerText.contains("surface") || lowerText.contains("context") || lowerText.contains("init")))
                    )
            ) {
                triggerGpuNextFallback("[$prefix] ${text.trim()}")
                return
            }
            // P5 硬解拷帧 (mediacodec-copy) 运行期异常时，自动回退 CPU 软解，避免黑屏/报错
            if (!isExecutingFallback && activeDvP5ToneMap && !p5HwCopyFailedForSession && isFatalOrErr) {
                val pLow = prefix.lowercase(Locale.US)
                val p5CodecFail = lowerText.contains("mediacodec") &&
                    !lowerText.contains("both surface and native_window are null") &&
                    (lowerText.contains("failed to create") || lowerText.contains("error while opening") ||
                        lowerText.contains("decoder failed") || lowerText.contains("could not open codec") ||
                        lowerText.contains("no buffer") || lowerText.contains("hwdec"))
                if (p5CodecFail && (pLow.contains("vd") || pLow.contains("ffmpeg") || pLow.contains("mediacodec"))) {
                    p5HwCopyFailedForSession = true
                    val seq = openSeq.get()
                    scope.launch {
                        if (seq != openSeq.get() || !activeDvP5ToneMap) return@launch
                        val inst = mpv ?: return@launch
                        addLog("warn", "dv-p5-map", "DV P5 硬解拷帧异常，自动回退 CPU 软解: ${text.trim().take(100)}")
                        runCatching {
                            inst.setPropertyString("hwdec", "no")
                            applySoftwareDecodeBudget(inst, _state.value.speed)
                        }
                    }
                }
            }
            // 动态记录硬件直出/拷贝失败（按机型与归一化视频编码隔离，不污染其他编码或 P5 保护）
            if (!isExecutingFallback && !activeDvP5ToneMap && isFatalOrErr) {
                val pLow = prefix.lowercase(Locale.US)
                val codecHit = lowerText.contains("mediacodec") &&
                    (lowerText.contains("failed to create") || lowerText.contains("error while opening") ||
                        lowerText.contains("decoder failed") || lowerText.contains("could not open codec") ||
                        lowerText.contains("no buffer") || lowerText.contains("hwdec"))
                if (codecHit && (pLow.contains("vd") || pLow.contains("ffmpeg") || pLow.contains("mediacodec"))) {
                    val curHw = getStr("hwdec")
                    if (curHw.startsWith("mediacodec", true) && !curHw.startsWith("mediacodec-copy", true)) {
                        recordDeviceCompatFailure(
                            codec = activeVideoCodecHint,
                            kind = CompatFailureKind.DIRECT_HWDEC_BROKEN,
                            reason = "[$prefix] ${text.trim().take(120)}"
                        )
                    } else if (curHw.startsWith("mediacodec-copy", true) &&
                        !lowerText.contains("both surface and native_window are null")
                    ) {
                        recordDeviceCompatFailure(
                            codec = activeVideoCodecHint,
                            kind = CompatFailureKind.COPY_HWDEC_BROKEN,
                            reason = "[$prefix] ${text.trim().take(120)}"
                        )
                    }
                }
            }
            if (level == MPVLib.MpvLogLevel.MPV_LOG_LEVEL_FATAL ||
                level == MPVLib.MpvLogLevel.MPV_LOG_LEVEL_ERROR ||
                level == MPVLib.MpvLogLevel.MPV_LOG_LEVEL_WARN
            ) {
                val p = prefix.lowercase(Locale.US)
                val channel = p.substringBefore('/')
                if (channel == "ffmpeg" || channel == "stream" || channel == "http") {
                    val error = MpvNetworkFailure.parse(text)
                    if (error != null && (error.status != null || networkFailure?.status == null)) {
                        networkFailure = error
                    }
                }
            }
            if (level == MPVLib.MpvLogLevel.MPV_LOG_LEVEL_FATAL || level == MPVLib.MpvLogLevel.MPV_LOG_LEVEL_ERROR) {
                val p = prefix.lowercase(Locale.US)
                if (p.contains("ffmpeg") || p.contains("stream") || p.contains("http") || p.contains("demux") || p.contains("cplayer")) {
                    val cleaned = text.trim()
                    if (cleaned.isNotBlank()) {
                        val lower = cleaned.lowercase(Locale.US)
                        // v0.9.1：忽略 mediacodec-copy 探测空 Surface 及 HEVC 解帧时的非致命提示，
                        // 绝不自行把 hwdec 强制降级成 no，也不在 logObserver 中直接弹出假报错弹窗。
                        val isBenignMediaCodecOrFrameNoise =
                            lower.contains("both surface and native_window are null") ||
                                lower.contains("first slice in a frame missing") ||
                                lower.contains("pps changed between slices") ||
                                lower.contains("could not find ref with poc") ||
                                lower.contains("error constructing the frame rps")
                        if (!isBenignMediaCodecOrFrameNoise) {
                            lastCriticalError = "[$prefix] $cleaned"
                            Log.e("PrismHUD", "MPV_ERR [$prefix] $cleaned")
                        }
                    }
                }
            }
        }
    }

    @Synchronized
    override fun initialize(context: Context) {
        if (mpv != null) return
        appContext = context.applicationContext
        val cfg = _renderConfig.value
        val instance = MPVLib.create(context.applicationContext) ?: run {
            addLog("error", "mpv-init", "MPVLib.create 返回 null")
            return
        }
        mpv = instance

        runCatching {
            instance.setOptionString("profile", "fast")
            instance.setOptionString("vo", "null")
            instance.setOptionString("gpu-context", "android")
            instance.setOptionString("opengl-es", "yes")
            instance.setOptionString("hwdec", effectiveHwdecValue(cfg.hwdecMode))
            instance.setOptionString("hwdec-codecs", "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1,vc1")
            instance.setOptionString("vd-lavc-threads", "${Runtime.getRuntime().availableProcessors().coerceIn(4, 8)}")
            instance.setOptionString("vd-lavc-fast", "yes")
            instance.setOptionString("vd-lavc-dr", "yes")
            instance.setOptionString("interpolation", "no")
            instance.setOptionString("framedrop", "vo")
            instance.setOptionString("hr-seek", if (cfg.resumeSeekMode == ResumeSeekMode.ACCURATE) "yes" else "no")
            instance.setOptionString("demuxer-seekable-cache", "yes")
            val (resolvedAo, aoNote) = MpvDeviceCompatLogic.resolveAudioOutput(
                manufacturer = Build.MANUFACTURER,
                model = Build.MODEL,
                requestedAo = "audiotrack"
            )
            instance.setOptionString("ao", resolvedAo)
            if (aoNote != null) {
                addLog("info", "compat", "音频兼容规则命中: $aoNote (ao=$resolvedAo)")
            }
            instance.setOptionString("audio-channels", if (cfg.audioDownmixStereo) "stereo" else "auto-safe")
            instance.setOptionString("audio-normalize-downmix", "yes")
            instance.setOptionString("ad-lavc-downmix", "yes")
            instance.setOptionString("audio-spdif", "")
            instance.setOptionString("volume", "100")
            instance.setOptionString("volume-max", "100")
            instance.setOptionString("keep-open", "yes")
            instance.setOptionString("cache", "yes")
            val bufSecs = cfg.maxBufferDurationSec.coerceIn(10, 180)
            instance.setOptionString("cache-secs", "$bufSecs")
            instance.setOptionString("cache-pause-initial", if (cfg.instantStartEnabled) "no" else "yes")
            instance.setOptionString("demuxer-readahead-secs", "$bufSecs")
            instance.setOptionString("demuxer-max-bytes", "${cfg.bufferSizeMb.coerceIn(32, 512)}MiB")
            instance.setOptionString("demuxer-max-back-bytes", "48MiB")
            instance.setOptionString("demuxer-lavf-probesize", if (cfg.instantStartEnabled) "1572864" else "8388608")
            instance.setOptionString("demuxer-lavf-analyzeduration", if (cfg.instantStartEnabled) "1.5" else "6")
            instance.setOptionString("demuxer-lavf-o", "fflags=+fastseek")
            instance.setOptionString("load-scripts", "no")
            instance.setOptionString("osc", "no")
            instance.setOptionString("osd-level", "0")
            val shaderCacheDir = File(context.applicationContext.cacheDir, "mpv_shader_cache").apply { mkdirs() }
            instance.setOptionString("gpu-shader-cache", "yes")
            instance.setOptionString("gpu-shader-cache-dir", shaderCacheDir.absolutePath)
            instance.setOptionString("stream-buffer-size", "256KiB")
            instance.setOptionString("demuxer-mkv-probe-start-time", "no")
            instance.setOptionString("sub-auto", if (cfg.enableExternalSubtitles) "fuzzy" else "no")
            instance.setOptionString("sub-ass", "yes")
            instance.setOptionString("sub-use-margins", "yes")
            instance.setOptionString("sub-ass-force-margins", "yes")
            instance.setOptionString("stretch-image-subs-to-screen", "no")
            instance.setOptionString("sub-ass-override", MpvSubtitleViewportLogic.resolveAssOverride(cfg.subAssOverride))
            resetSubViewportCache()
            userSubScale = 1.0
            val initialSubPos = SubtitleTimingAndLayoutMath.bottomMarginPxToSubPos(cfg.subBottomMargin)
            userSubPos = initialSubPos
            instance.setOptionString("sub-pos", "$initialSubPos")
            _state.update { it.copy(subPos = initialSubPos) }
            val sysFontsDir = java.io.File("/system/fonts")
            val sysFontPaths = if (sysFontsDir.isDirectory) {
                instance.setOptionString("sub-fonts-dir", sysFontsDir.absolutePath)
                sysFontsDir.listFiles()?.map { it.absolutePath }?.toSet().orEmpty()
            } else emptySet()
            val unifiedFont = SubtitleFontStyleLogic.resolveSystemChineseFont(sysFontPaths)
            instance.setOptionString("sub-font", unifiedFont.mpvFamily)
            instance.setOptionString("sub-font-size", "46")
            instance.setOptionString("sub-bold", if (unifiedFont.useBold) "yes" else "no")
            instance.setOptionString("sub-shadow-offset", "1.0")
            instance.setOptionString("sub-shadow-color", "#59000000")
            instance.setOptionString("sub-scale", String.format(Locale.US, "%.2f", cfg.subFontScale.coerceIn(0.6, 1.8)))
            instance.setOptionString("sub-color", applyAlphaToHexColor(cfg.subTextColorHex, cfg.subOpacity))
            instance.setOptionString("sub-back-color", cfg.subBgColorHex)
            instance.setOptionString("sub-border-size", String.format(Locale.US, "%.2f", SubtitleFontStyleLogic.mpvBorderSize(cfg.subBorderSize)))
            PrismDiagLog.log("MPV-SUB", "font=${unifiedFont.mpvFamily} bold=${unifiedFont.useBold} border=${SubtitleFontStyleLogic.mpvBorderSize(cfg.subBorderSize)}")
            instance.setOptionString("sub-margin-y", "${cfg.subBottomMargin.coerceIn(0, 120)}")
            if (!cfg.enableEmbeddedSubtitles || cfg.preferredSubLang == "off") {
                instance.setOptionString("sid", "no")
            }
            if (cfg.preferredAudioLang != "auto") {
                instance.setOptionString("alang", "${cfg.preferredAudioLang},zh,zho,chi,en,eng")
            }
            if (cfg.preferredSubLang != "auto" && cfg.preferredSubLang != "off") {
                instance.setOptionString("slang", "${cfg.preferredSubLang},zh,zho,chi,en,eng")
            }
            instance.setOptionString("blend-subtitles", "no")
            instance.setOptionString("tone-mapping", "auto")
            instance.setOptionString("target-colorspace-hint", cfg.toneMappingMode.mpvTargetColorspaceHint)
            instance.setOptionString("tls-verify", "no")
            instance.setOptionString("ytdl", "no")
            instance.setOptionString("network-timeout", "45")
            instance.setOptionString("stream-lavf-o", mpvStreamLavfOptions(allowMultipleRequests = false))

            instance.setOptionString("msg-level", "all=warn,cplayer=info,vd=info,vo=info")
            instance.addLogObserver(logObserver)
            instance.addObserver(eventObserver)
            instance.init()

            instance.observeProperty("time-pos", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            instance.observeProperty("duration", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            instance.observeProperty("pause", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            instance.observeProperty("paused-for-cache", MPVLib.MpvFormat.MPV_FORMAT_FLAG)
            instance.observeProperty("speed", MPVLib.MpvFormat.MPV_FORMAT_DOUBLE)
            instance.observeProperty("track-list/count", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            instance.observeProperty("video-params/w", MPVLib.MpvFormat.MPV_FORMAT_INT64)
            instance.observeProperty("video-params/h", MPVLib.MpvFormat.MPV_FORMAT_INT64)

            attachedSurface?.let {
                instance.attachSurface(it)
                if (surfaceWidth > 0 && surfaceHeight > 0) {
                    instance.setPropertyString("android-surface-size", "${surfaceWidth}x${surfaceHeight}")
                }
            }
        }.onFailure { err ->
            addLog("error", "mpv-init", "libmpv 初始化异常: ${err.message}")
        }

        scope.launch {
            probeCapabilities()
            refreshDiagnostics()
        }
        startPolling()
    }

    private fun currentDeviceKey(): String =
        MpvDeviceCompatLogic.buildDeviceKey(Build.MANUFACTURER, Build.MODEL, Build.VERSION.SDK_INT)

    fun setDeviceCompatRules(rules: List<DeviceCompatRecord>) {
        deviceCompatRules = rules
        if (rules.any { it.deviceKey.equals(currentDeviceKey(), true) && it.kind == CompatFailureKind.GPU_NEXT_BROKEN }) {
            gpuNextUnsupported = true
        }
    }

    fun clearDeviceCompatRulesForManualRecovery(recoverVo: Boolean, recoverHwdec: Boolean) {
        if (recoverVo) {
            gpuNextUnsupported = false
        }
        val updated = MpvDeviceCompatLogic.clearRecordsForManualRecovery(
            existing = deviceCompatRules,
            deviceKey = currentDeviceKey(),
            recoverVo = recoverVo,
            recoverHwdec = recoverHwdec
        )
        if (updated != deviceCompatRules) {
            deviceCompatRules = updated
            activeCompatSummary = ""
            onDeviceCompatRulesChanged?.invoke(updated)
            addLog("info", "compat", "已按手动偏好清除本机兼容降级记录 (vo=$recoverVo, hwdec=$recoverHwdec)")
        }
    }

    private fun recordDeviceCompatFailure(codec: String, kind: CompatFailureKind, reason: String) {
        val rec = DeviceCompatRecord(
            deviceKey = currentDeviceKey(),
            codec = codec,
            kind = kind,
            reason = reason,
            recordedAtMs = System.currentTimeMillis()
        )
        val updated = MpvDeviceCompatLogic.upsertRecord(deviceCompatRules, rec, maxSize = 32)
        if (updated != deviceCompatRules) {
            deviceCompatRules = updated
            onDeviceCompatRulesChanged?.invoke(updated)
            addLog("warn", "compat", "已记录本机兼容策略: codec=${rec.codec} kind=${rec.kind.name}")
        }
    }

    private fun resolveEffectiveVideoCompat(
        mode: HwdecMode,
        codecHint: String = activeVideoCodecHint
    ): ResolvedVideoCompat {
        val preset = _renderConfig.value.voPreset
        val requestedVo = when {
            activeDvP5ToneMap -> VoPreset.GPU_NEXT.mpvValue
            preset == VoPreset.GPU_NEXT && gpuNextUnsupported -> VoPreset.DEFAULT.mpvValue
            else -> preset.mpvValue
        }
        val is4kKnown = MpvEnhancementDiagLogic.is4kOrHigher(_state.value.videoWidth, _state.value.videoHeight)
        val needsCopyForEnhancement = requestedVo == VoPreset.GPU_NEXT.mpvValue &&
            !gpuNextUnsupported &&
            MpvShaderAndInterpLogic.requiresGpuCopyPipeline(
                toneMappingOff = _renderConfig.value.toneMappingMode == ToneMappingMode.OFF,
                superResOff = _renderConfig.value.mpvSuperResMode == MpvSuperResMode.OFF || is4kKnown,
                interpolationOff = true
            )
        val autoHdr = mode == HwdecMode.AUTO && _state.value.currentSource?.let {
            Regex("""(?i)\b(?:dv|dvhe|dvh1|dovi|dolby[ ._-]*vision|hdr(?:10)?|hlg)\b""")
                .containsMatchIn("${it.hdrTag} ${it.specLine}")
        } == true
        val requestedHwdec = when {
            activeDvP5ToneMap && !_capabilities.value.supportsP5HwRpu -> "no"
            mode == HwdecMode.AUTO || mode == HwdecMode.MEDIACODEC_DIRECT -> if (needsCopyForEnhancement || autoHdr) "mediacodec-copy,mediacodec" else "mediacodec,mediacodec-copy"
            mode == HwdecMode.MEDIACODEC_COPY -> "mediacodec-copy,mediacodec"
            else -> "no"
        }
        val resolved = MpvDeviceCompatLogic.resolveVideoConfig(
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            deviceKey = currentDeviceKey(),
            codecRaw = codecHint,
            requestedVo = requestedVo,
            requestedHwdec = requestedHwdec,
            records = deviceCompatRules
        )
        activeCompatSummary = resolved.appliedNotes.joinToString("；")
        return resolved
    }

    /**
     * 三档解码策略 + Findroid 静态/动态兼容规则：
     * - 硬件直出（零拷贝）：vo=gpu + hwdec=mediacodec,mediacodec-copy；
     * - 硬件兼容（10bit 色彩映射）：mediacodec-copy,mediacodec；
     * - 软件解码：no。
     */
    private fun effectiveHwdecValue(mode: HwdecMode): String {
        if (activeDvP5ToneMap && !_capabilities.value.supportsP5HwRpu) return "no"
        return resolveEffectiveVideoCompat(mode).hwdec
    }

    /** 当前应生效的 VO：DV P5 色彩映射优先 gpu-next；gpu-next 已被判定不可用或命中本机记录时强制 gpu。 */
    private fun effectiveVoValue(): String {
        return resolveEffectiveVideoCompat(_renderConfig.value.hwdecMode).vo
    }

    fun openForDvP5ToneMap(source: MediaSource, startPositionMs: Long = 0L, startPaused: Boolean = false) {
        forceDvP5ForPendingOpen = true
        open(source, startPositionMs, startPaused)
    }

    private fun looksLikeDvP5Metadata(source: MediaSource): Boolean {
        // Avoid interpreting "DV 5.1" (channel count) or an unrelated directory as profile 5.
        val tags = "${source.hdrTag} ${source.specLine}"
        val name = "${source.displayName} ${source.pathHint.substringAfterLast('/')}"
        return Regex("""(?i)(?:dvhe|dvh1)\.05(?![0-9])|(?:dovi|dolby[ ._-]*vision|dv)[ ._(-]*(?:profile|p)[ ._-]*0?5(?![0-9])""")
            .containsMatchIn("$tags $name") ||
            Regex("""(?i)\b(?:dovi|dv|dolby[ ._-]*vision)[ ._-]*0?5(?![0-9]|[.]\d)|\bp0?5[ ._-]*(?:dovi|dv)\b""").containsMatchIn(name) ||
            (tags.contains("DV", true) && Regex("""(?i)\bp0?5\b""").containsMatchIn(tags)) ||
            Regex("""(?i)\b(?:profile|dv|dovi|dolby[ ._-]*vision)[ ._-]*0?5(?![0-9]|[.]\d)""").containsMatchIn(tags)

    }

    /** 仅在 Surface 真正 isValid 且挂载稳定后调用：设置尺寸并切换到目标 VO。 */
    private fun applyVoAfterSurfaceReady(instance: MPVLib) {
        val surface = attachedSurface ?: return
        if (!surface.isValid) return
        val vo = effectiveVoValue()
        runCatching {
            if (surfaceWidth > 0 && surfaceHeight > 0) {
                instance.setPropertyString("android-surface-size", "${surfaceWidth}x${surfaceHeight}")
            }
            val currentVo = getStr("vo")
            if (currentVo != "-" && currentVo.isNotBlank() && currentVo != "null" && currentVo != vo) {
                instance.setPropertyString("vo", "null")
            }
            instance.setPropertyString("vo", vo)
        }.onFailure { addLog("warn", "mpv-vo", "设置 VO 失败: ${it.message}") }
        addLog("info", "mpv-vo", "Surface 已挂载稳定，启用 vo=$vo")
    }

    private fun triggerGpuNextFallback(reason: String) {
        if (gpuNextUnsupported) return
        gpuNextUnsupported = true
        recordDeviceCompatFailure(
            codec = "*",
            kind = CompatFailureKind.GPU_NEXT_BROKEN,
            reason = reason.take(160)
        )
        val instance = mpv ?: return
        val targetUri = lastEffectiveTargetUri
        val seq = openSeq.get()
        isExecutingFallback = true
        lastCriticalError = null
        _state.update { it.copy(errorMessage = null) }
        scope.launch {
            runCatching {
                Log.w("PrismHUD", "[VO-FALLBACK] gpu-next 直挂 Surface 失败($reason)，回退 vo=gpu + mediacodec-copy")
                addLog("warn", "vo-fallback", "gpu-next 当前机型不可用（Missing surface pointer），已平滑回退到 vo=gpu + mediacodec-copy")
                _renderConfig.update { it.copy(voPreset = VoPreset.DEFAULT, hwdecMode = HwdecMode.MEDIACODEC_COPY) }
                runCatching { instance.setPropertyString("vo", "null") }
                delay(90L)
                if (openSeq.get() != seq) return@launch
                runCatching { instance.setPropertyString("hwdec", effectiveHwdecValue(HwdecMode.MEDIACODEC_COPY)) }
                applyVoAfterSurfaceReady(instance)
                if (targetUri != null) {
                    delay(180L)
                    if (openSeq.get() != seq) return@launch
                    pendingStartPositionMs = _state.value.positionMs.coerceAtLeast(0L)
                    instance.command(arrayOf("loadfile", targetUri, "replace"))
                    instance.setPropertyBoolean("pause", false)
                }
            }.onFailure { addLog("error", "vo-fallback", "回退 vo=gpu 失败: ${it.message}") }
            delay(700L)
            if (openSeq.get() == seq) isExecutingFallback = false
        }
    }

    override fun attachSurface(surface: Surface, width: Int, height: Int) {
        val myGen: Long
        val instance: MPVLib?
        synchronized(surfaceLock) {
            myGen = surfaceGen.incrementAndGet()
            surfaceAttachJob?.cancel()
            surfaceHandler.removeCallbacksAndMessages(null)
            attachedSurface = surface
            surfaceWidth = width
            surfaceHeight = height
            surfaceSettled = false
            instance = mpv
        }
        val inst = instance ?: return
        // Offload Surface binding & VO initialization onto IO coroutine so switching Media3 -> MPV
        // NEVER stalls Android's main UI thread while MediaCodec/EGL finishes releasing ANativeWindow.
        surfaceAttachJob = scope.launch {
            delay(SURFACE_SETTLE_DELAY_MS)
            val ok = synchronized(surfaceLock) {
                surfaceGen.get() == myGen && attachedSurface === surface && surface.isValid && mpv === inst
            }
            if (!ok) return@launch
            runCatching {
                inst.setOptionString("force-window", "yes")
                inst.attachSurface(surface)
                if (width > 0 && height > 0) {
                    inst.setPropertyString("android-surface-size", "${width}x${height}")
                }
                applyVoAfterSurfaceReady(inst)
            }.onFailure {
                addLog("error", "mpv-surface", "attachSurface 失败: ${it.message}")
            }
            val queued: Triple<MediaSource, Long, Boolean>?
            synchronized(surfaceLock) {
                if (surfaceGen.get() != myGen) return@launch
                surfaceSettled = true
                queued = pendingOpen
                pendingOpen = null
            }
            Log.i("PrismHUD", "[MPV-SURFACE] attached & vo=${effectiveVoValue()} (${width}x${height})")
            if (queued != null) {
                addLog("info", "mpv-surface", "Surface 已就绪，开始起播队列片源: ${queued.first.displayName}")
                executeOpen(queued.first, queued.second, queued.third)
            }
        }
    }

    override fun resizeSurface(width: Int, height: Int) {
        synchronized(surfaceLock) {
            surfaceWidth = width
            surfaceHeight = height
        }
        if (width <= 0 || height <= 0) return
        runCatching {
            mpv?.setPropertyString("android-surface-size", "${width}x${height}")
        }
        syncSubtitleViewportProtection(mpv)
    }

    override fun detachSurface() {
        val surfaceToReset: Surface?
        synchronized(surfaceLock) {
            surfaceGen.incrementAndGet()
            surfaceAttachJob?.cancel()
            surfaceAttachJob = null
            surfaceHandler.removeCallbacksAndMessages(null)
            surfaceToReset = attachedSurface
            attachedSurface = null
            surfaceSettled = false
        }
        applySurfaceFrameRateHint(surfaceToReset, 0f)
        lastSurfaceHintFps = -1f
        runCatching {
            mpv?.setPropertyString("vo", "null")
            mpv?.detachSurface()
        }
    }

    override fun open(source: MediaSource, startPositionMs: Long, startPaused: Boolean) {
        if (appContext == null || mpv == null) return
        // Invalidate delayed callbacks even when executeOpen must wait for a Surface.
        openSeq.incrementAndGet()
        activeUrlSession?.cancel()
        activeUrlSession = null
        networkFailure = null
        val isDvP5Session = forceDvP5ForPendingOpen || looksLikeDvP5Metadata(source)
        forceDvP5ForPendingOpen = false
        openStartedMs = android.os.SystemClock.elapsedRealtime()
        speedLimited = false
        lastDropCount = -1L
        suspectCopyFrames = 0
        verifiedNonDv = false
        verifyingColor = false
        preferBaseForOpen = _renderConfig.value.mpvPreferHdrBase
        activeDvP5ToneMap = isDvP5Session
        p5HwCopyFailedForSession = false
        isExecutingFallback = false
        directFallbackAttempted = false
        pendingStartPositionMs = startPositionMs.coerceAtLeast(0L)
        pendingStartPaused = startPaused
        softBudgetAppliedForOpen = false
        // Reset per-open flags here (NOT inside deferred executeOpen) so external ASS subtitles added
        // immediately after switchEngine(MPV) are queued cleanly and mounted after FILE_LOADED.
        fileLoadedForCurrentOpen = false
        playbackRestartedForCurrentOpen = false
        softBudgetAppliedForOpen = false
        synchronized(pendingExternalSubsLock) {
            pendingExternalSubs.clear()
            activeExternalSubs.clear()
        }
        val myPreSeq = preResolveSeq.incrementAndGet()
        pendingPreResolve?.second?.cancel()
        pendingPreResolve = null
        val entryForPreResolve = source.entryUri.ifBlank { source.uri }
        val shouldPreResolve = !source.canOpenDirectlyInMpv() && !source.isLocalUri &&
            (source.uri.startsWith("http://", true) || source.uri.startsWith("https://", true)) &&
            !source.uri.startsWith("http://127.0.0.1:") &&
            !VideoTransformMath.isManifestUrl(entryForPreResolve)
        if (shouldPreResolve) {
            val preHeaders = buildMap {
                put("User-Agent", source.userAgent.ifBlank { PRISM_DEFAULT_USER_AGENT })
                putAll(source.customHeaders)
                if (source.authorization.isNotBlank()) put("Authorization", source.authorization)
            }
            val preMediaKey = "${source.serverId.orEmpty()}|${source.mediaItemId.orEmpty()}|${source.mediaSourceId.orEmpty()}"
            val checkAuth = source.authorization.isNotBlank()
            val deferred = scope.async(Dispatchers.IO) {
                val preSession = SignedUrlSession(
                    client = mpvRenewalHttpClient,
                    entryUrl = entryForPreResolve,
                    initialResolvedUrl = source.uri,
                    headers = preHeaders,
                    mediaKey = preMediaKey,
                    requireStrictRangeProbe = false
                )
                val probe = preSession.resolveDirectUrlForPlayback(
                    checkAuthHeader = checkAuth,
                    probeClient = mpvPreResolveHttpClient
                )
                preSession to probe
            }
            pendingPreResolve = myPreSeq to deferred
        }
        _state.update {
            it.copy(
                currentSource = source,
                isBuffering = true,
                firstFrameRendered = false,
                isEnded = false,
                errorMessage = null,
                positionMs = startPositionMs.coerceAtLeast(0L),
                videoWidth = 0,
                videoHeight = 0
            )
        }
        // Avoid startup race: hevc_mediacodec fails with "Both surface and native_window are NULL"
        // when loadfile executes before SurfaceView.surfaceCreated attaches the Surface.
        if (attachedSurface?.isValid != true || !surfaceSettled) {
            pendingOpen = Triple(source, startPositionMs.coerceAtLeast(0L), startPaused)
            addLog("info", "mpv-surface", "等待 Surface 挂载稳定后起播: ${source.displayName}")
            return
        }
        pendingOpen = null
        executeOpen(source, startPositionMs, startPaused)
    }

    private fun executeOpen(source: MediaSource, startPositionMs: Long, startPaused: Boolean) {
        val ctx = appContext ?: return
        val instance = mpv ?: return
        val mySeq = openSeq.incrementAndGet()
        diskReadaheadBoostJob?.cancel()
        diskReadaheadBoostJob = null
        activeUrlSession?.cancel()
        activeUrlSession = null
        networkFailure = null
        pendingRestore = null
        renewalCountForCurrentPos = 0
        lastRenewalPosMs = -1L
        pendingStartPositionMs = startPositionMs.coerceAtLeast(0L)
        pendingStartPaused = startPaused
        // Always clear previous source's global headers immediately before resolving the new source.
        runCatching { instance.setPropertyString("http-header-fields", "") }

        scope.launch {
            runCatching {
                closeActivePfd()
                val lowerName = source.displayName.lowercase(Locale.US)
                val rawTargetUri: String = if (source.isLocalUri) {
                    if (lowerName.endsWith(".strm")) {
                        resolveStrm(ctx, Uri.parse(source.uri)) ?: source.uri
                    } else {
                        val pfd = ctx.contentResolver.openFileDescriptor(Uri.parse(source.uri), "r")
                            ?: throw IllegalStateException("无法打开本地文件描述符: ${source.displayName}")
                        activePfd = pfd
                        if (lowerName.endsWith(".iso")) {
                            val blurayOk = _capabilities.value.supportsLibbluray == true
                            addLog(
                                level = if (blurayOk) "info" else "warn",
                                prefix = "iso",
                                text = if (blurayOk) {
                                    "检测到 ISO 原盘文件，当前 libmpv 支持 libbluray，尝试加载: ${source.displayName}"
                                } else {
                                    "检测到 ISO 原盘文件，但预编译 libmpv 未检测到 libbluray（将由内置 UDF 代理尝试直读）: ${source.displayName}"
                                }
                            )
                        }
                        "fd://${pfd.fd}"
                    }
                } else {
                    source.uri
                }
                if (openSeq.get() != mySeq) return@launch

                val isRemoteHttp = !source.isLocalUri &&
                    (rawTargetUri.startsWith("http://", true) || rawTargetUri.startsWith("https://", true)) &&
                    !rawTargetUri.startsWith("http://127.0.0.1:")
                val entryUrl = source.entryUri.ifBlank { rawTargetUri }
                val sessionHeaders = buildMap {
                    put("User-Agent", source.userAgent.ifBlank { PRISM_DEFAULT_USER_AGENT })
                    putAll(source.customHeaders)
                    if (source.authorization.isNotBlank()) put("Authorization", source.authorization)
                }
                val (targetUri, allowGlobalAuth, verifiedDirect) = if (isRemoteHttp) {
                    val resolveStartMs = android.os.SystemClock.elapsedRealtime()
                    val activePre = pendingPreResolve
                    val curPreSeq = preResolveSeq.get()
                    pendingPreResolve = null
                    val prePair = if (activePre != null && activePre.first == curPreSeq) {
                        runCatching { activePre.second.await() }.getOrNull()
                    } else {
                        activePre?.second?.cancel()
                        null
                    }
                    val (session, resolved) = if (prePair != null && prePair.first.entryUrl == entryUrl && !prePair.first.cancelled) {
                        prePair
                    } else {
                        val s = SignedUrlSession(
                            client = mpvRenewalHttpClient,
                            entryUrl = entryUrl,
                            initialResolvedUrl = rawTargetUri,
                            headers = sessionHeaders,
                            mediaKey = "${source.serverId.orEmpty()}|${source.mediaItemId.orEmpty()}|${source.mediaSourceId.orEmpty()}",
                            requireStrictRangeProbe = false
                        )
                        val r = if (source.canOpenDirectlyInMpv()) {
                            s.openWithNativeRedirects()
                        } else {
                            s.resolveDirectUrlForPlayback(
                                checkAuthHeader = source.authorization.isNotBlank(),
                                probeClient = mpvPreResolveHttpClient
                            )
                        }
                        s to r
                    }
                    activeUrlSession = session
                    val resolveElapsed = android.os.SystemClock.elapsedRealtime() - resolveStartMs
                    startup?.let { attempt ->
                        if (attempt.preResolveWaitMs == null) attempt.preResolveWaitMs = resolveElapsed
                        attempt.nativeRedirects = session.nativeRedirects
                    }
                    val redirected = !sameOrigin(resolved.targetUrl, entryUrl)
                    PrismDiagLog.log(
                        "MPV-PRERESOLVE",
                        "ms=$resolveElapsed redirected=$redirected url=${redactSensitiveUrl(resolved.targetUrl)}"
                    )
                    resolved.warningMessage?.let { warn ->
                        Log.w("PrismHUD", "[MPV-AUTH] $warn")
                        addLog("warn", "http", warn)
                    }
                    Triple(resolved.targetUrl, resolved.allowAuthHeader, resolved.verifiedDirect)
                } else {
                    Triple(rawTargetUri, false, true)
                }
                if (openSeq.get() != mySeq) return@launch
                lastEffectiveTargetUri = targetUri

                // Configure optional HTTP headers — NEVER pass global Authorization into a cross-origin/unverified chain.
                if (source.userAgent.isNotBlank()) {
                    addLog("info", "http", "User-Agent 已设置")
                }
                val activeHttpHeaders = buildMap {
                    putAll(source.customHeaders)
                    if (allowGlobalAuth && source.authorization.isNotBlank() && sameOrigin(targetUri, entryUrl)) {
                        put("Authorization", source.authorization)
                    }
                }
                instance.setPropertyString("http-header-fields", StrmHeaderLogic.formatMpvHeaderFields(activeHttpHeaders))
                if (activeHttpHeaders.isNotEmpty()) {
                    addLog("info", "http", "HTTP 自定义请求头已设置 (${activeHttpHeaders.keys.joinToString()})")
                }

                // Ensure active VO and hwdec are bound cleanly（仅在 Surface 已稳定且 VO 未对齐时重挂，避免竞态与重复撕裂管线）
                activeVideoCodecHint = MpvDeviceCompatLogic.normalizeVideoCodec(
                    "${source.specLine} ${source.hdrTag} ${source.displayName}"
                )
                val targetVo: String
                val hwdecValue: String
                val resolvedCompat = resolveEffectiveVideoCompat(_renderConfig.value.hwdecMode, activeVideoCodecHint)
                targetVo = resolvedCompat.vo
                hwdecValue = if (activeDvP5ToneMap && !_capabilities.value.supportsP5HwRpu) {
                    "no"
                } else {
                    resolvedCompat.hwdec
                }
                if (resolvedCompat.appliedNotes.isNotEmpty()) {
                    addLog("info", "compat", "本机兼容策略生效: ${resolvedCompat.appliedNotes.joinToString("；")}")
                }
                val surfaceReadyNow = synchronized(surfaceLock) {
                    surfaceSettled && attachedSurface?.isValid == true
                }
                if (surfaceReadyNow) {
                    if (getStr("current-vo") != targetVo) {
                        applyVoAfterSurfaceReady(instance)
                    }
                } else {
                    synchronized(surfaceLock) {
                        pendingOpen = Triple(source, startPositionMs.coerceAtLeast(0L), startPaused)
                    }
                    runCatching { instance.setPropertyString("vo", "null") }
                    addLog("info", "mpv-surface", "异步解析期间 Surface 未就绪，已安全重新入队")
                    return@launch
                }
                instance.setPropertyString("hwdec", hwdecValue)
                applySoftwareDecodeBudget(instance, _state.value.speed, allowHeavyPipelineOpts = true)
                softBudgetAppliedForOpen = true
                if (activeDvP5ToneMap) {
                    val optimalThreads = Runtime.getRuntime().availableProcessors().coerceIn(4, 7)
                    addLog("info", "dv-p5-map", "DV P5 保护：CPU 软解（${optimalThreads} 线程 + RPU 动态映射），目标输出 $targetVo")
                }
                applyColorPipeline(instance)
                applyEnhancementPipeline(instance)
                instance.setPropertyString("hr-seek", if (_renderConfig.value.resumeSeekMode == ResumeSeekMode.ACCURATE) "yes" else "no")
                instance.setPropertyString("demuxer-seekable-cache", "yes")
                val bufSecs = _renderConfig.value.maxBufferDurationSec.coerceIn(10, 180)
                instance.setPropertyString("cache-secs", "$bufSecs")
                instance.setPropertyString("demuxer-readahead-secs", "$bufSecs")
                instance.setPropertyString("cache-pause-initial", if (_renderConfig.value.instantStartEnabled) "no" else "yes")
                val cfg = _renderConfig.value
                val disc = source.isIsoHint || source.displayName.contains(".m2ts", true) ||
                    targetUri.startsWith("http://127.0.0.1:")
                // The loopback bridge already knows the stream container. Avoid probing its format again.
                val knownTs = targetUri.startsWith("http://127.0.0.1:") && source.displayName.contains(".m2ts", true)
                runCatching { instance.setPropertyString("demuxer-lavf-format", if (knownTs) "mpegts" else "") }
                if (knownTs) {
                    runCatching { instance.setPropertyString("demuxer-lavf-probesize", "1048576") }
                    runCatching { instance.setPropertyString("demuxer-lavf-analyzeduration", "0.8") }
                } else {
                    runCatching { instance.setPropertyString("demuxer-lavf-probesize", if (cfg.instantStartEnabled) "1572864" else "8388608") }
                    runCatching { instance.setPropertyString("demuxer-lavf-analyzeduration", if (cfg.instantStartEnabled) "1.5" else "6") }
                }
                runCatching { instance.setPropertyString("cache-pause-wait", if (cfg.instantStartEnabled) "0.35" else "1") }
                val ctxForCache = appContext
                val useDiskCache = ctxForCache != null && DiskCachePolicyLogic.shouldUseDiskCache(
                    enabled = cfg.diskCacheEnabled,
                    wifiOnly = cfg.diskCacheWifiOnly,
                    isUnmeteredWifi = PlaybackDiskCache.isWifiOrEthernet(ctxForCache),
                    isLocalUri = source.isLocalUri,
                    isLoopbackProxy = targetUri.startsWith("http://127.0.0.1:"),
                    uri = targetUri
                )
                if (useDiskCache && ctxForCache != null) {
                    PlaybackDiskCache.markSessionActive()
                    activeDiskCacheEnabled = true
                    val diskMb = cfg.diskCacheMaxMb.coerceIn(128, 2048)
                    val backMb = (diskMb / 4).coerceIn(48, 256)
                    runCatching {
                        instance.setPropertyString("cache-on-disk", "yes")
                        instance.setPropertyString("demuxer-cache-dir", PlaybackDiskCache.mpvCacheDir(ctxForCache).absolutePath)
                        instance.setPropertyString("demuxer-max-bytes", "${diskMb}MiB")
                        instance.setPropertyString("demuxer-max-back-bytes", "${backMb}MiB")
                        // 起播阶段先保持轻量预读加速首帧，首帧出画后再放开至 3600s 持续磁盘预读
                        instance.setPropertyString("cache-secs", "${DiskPrefetchLogic.MPV_STARTUP_READAHEAD_SECS}")
                        instance.setPropertyString("demuxer-readahead-secs", "${DiskPrefetchLogic.MPV_STARTUP_READAHEAD_SECS}")
                    }
                    addLog("info", "cache", "MPV 已启用磁盘预读缓存: ${diskMb}MiB（首帧后放开持续预读）")
                } else {
                    activeDiskCacheEnabled = false
                    runCatching {
                        instance.setPropertyString("cache-on-disk", "no")
                        instance.setPropertyString("demuxer-max-bytes", "${cfg.bufferSizeMb.coerceIn(32, 512)}MiB")
                        instance.setPropertyString("demuxer-max-back-bytes", if (disc) "${(cfg.bufferSizeMb / 3).coerceIn(24, 96)}MiB" else "48MiB")
                    }
                }
                instance.setPropertyString("sid", if (cfg.enableEmbeddedSubtitles && cfg.preferredSubLang != "off") "auto" else "no")
                instance.setPropertyString("user-agent", source.userAgent.ifBlank { PRISM_DEFAULT_USER_AGENT })
                instance.setPropertyString(
                    "start",
                    if (startPositionMs > 0L) String.format(Locale.US, "+%.3f", startPositionMs / 1000.0) else "none"
                )
                instance.setPropertyString("audio-spdif", "")
                instance.setPropertyString("ad-lavc-downmix", "yes")
                instance.setPropertyString("audio-channels", if (_renderConfig.value.audioDownmixStereo) "stereo" else "auto-safe")

                val redactedUri = redactSensitiveUrl(targetUri)
                val openMsg = "MPV OPEN: ${source.displayName} -> $redactedUri (hwdec=$hwdecValue, vo=$targetVo, start=${startPositionMs}ms)"
                Log.i("PrismHUD", openMsg)
                PrismDiagLog.log("MPV", openMsg)
                addLog("info", "mpv", "加载片源: ${source.displayName} -> $redactedUri")
                if (openSeq.get() != mySeq) return@launch
                _state.update {
                    it.copy(
                        bufferedMs = 0L,
                        diskCachedMs = 0L,
                        diskCachedBytes = 0L,
                        diskCachedRanges = emptyList(),
                        diskCacheActive = activeDiskCacheEnabled
                    )
                }
                runCatching {
                    instance.setPropertyString("stream-lavf-o", mpvStreamLavfOptions(allowMultipleRequests = verifiedDirect))
                }
                runCatching { instance.setPropertyBoolean("mute", false) }
                instance.command(arrayOf("loadfile", targetUri, "replace"))
                instance.setPropertyBoolean("pause", startPaused)
                if (useDiskCache && ctxForCache != null) {
                    diskReadaheadBoostJob?.cancel()
                    diskReadaheadBoostJob = scope.launch {
                        while (isActive && openSeq.get() == mySeq) {
                            if (_state.value.firstFrameRendered || (startPaused && fileLoadedForCurrentOpen)) break
                            delay(150L)
                        }
                        if (!isActive || openSeq.get() != mySeq) return@launch
                        delay(800L)
                        if (!isActive || openSeq.get() != mySeq || !activeDiskCacheEnabled) return@launch
                        runCatching {
                            instance.setPropertyString("cache-secs", "${DiskPrefetchLogic.MPV_DISK_CACHE_READAHEAD_SECS}")
                            instance.setPropertyString("demuxer-readahead-secs", "${DiskPrefetchLogic.MPV_DISK_CACHE_READAHEAD_SECS}")
                        }
                    }
                }
            }.onFailure { err ->
                if (openSeq.get() != mySeq) return@onFailure
                addLog("error", "mpv-open", "打开片源失败: ${err.message}")
                _state.update {
                    it.copy(
                        isBuffering = false,
                        errorMessage = "打开失败: ${err.message}"
                    )
                }
            }
        }
    }

    private fun lockPrimaryVideoTrackIfDual() {
        val instance = mpv ?: return
        runCatching {
            val count = instance.getPropertyInt("track-list/count") ?: return
            data class VideoTrackInfo(val id: String, val w: Int, val h: Int, val selected: Boolean)
            val videos = mutableListOf<VideoTrackInfo>()
            for (i in 0 until count) {
                if (instance.getPropertyString("track-list/$i/type") != "video") continue
                val id = instance.getPropertyInt("track-list/$i/id")?.toString() ?: continue
                val w = instance.getPropertyInt("track-list/$i/demux-w") ?: 0
                val h = instance.getPropertyInt("track-list/$i/demux-h") ?: 0
                val sel = instance.getPropertyBoolean("track-list/$i/selected") ?: false
                videos.add(VideoTrackInfo(id, w, h, sel))
            }
            if (videos.size > 1) {
                val best = videos.maxWithOrNull(
                    compareBy<VideoTrackInfo>(
                        { if (it.w >= 3200 || it.h >= 1800) 1 else 0 },
                        { it.w.toLong() * it.h.toLong() },
                        { if (it.id == "1") 1 else 0 }
                    )
                ) ?: return
                if (!best.selected) {
                    instance.setPropertyString("vid", best.id)
                }
                val msg = "[DV-P7] 检测到多视频轨(${videos.size})，已锁定主视频轨 vid=${best.id} (${best.w}x${best.h})"
                Log.i("PrismHUD", msg)
                addLog("info", "dv-lock", msg)
            }
        }
    }

    override fun play() {
        runCatching { mpv?.setPropertyBoolean("pause", false) }
    }

    override fun pause() {
        runCatching { mpv?.setPropertyBoolean("pause", true) }
    }

    override fun stop() {
        openSeq.incrementAndGet()
        diskReadaheadBoostJob?.cancel()
        diskReadaheadBoostJob = null
        activeUrlSession?.cancel()
        activeUrlSession = null
        networkFailure = null
        pendingRestore = null
        renewalCountForCurrentPos = 0
        lastRenewalPosMs = -1L
        synchronized(surfaceLock) {
            surfaceAttachJob?.cancel()
            surfaceAttachJob = null
            pendingOpen = null
        }
        pendingStartPositionMs = 0L
        pendingStartPaused = false
        activeDvP5ToneMap = false
        forceDvP5ForPendingOpen = false
        fileLoadedForCurrentOpen = false
        playbackRestartedForCurrentOpen = false
        softBudgetAppliedForOpen = false
        synchronized(pendingExternalSubsLock) {
            pendingExternalSubs.clear()
            activeExternalSubs.clear()
        }
        lastCriticalError = null
        lastNativeZoomFactor = 1.0f
        currentRotationDeg = 0
        currentMirrorX = false
        selectedSubCodec = ""
        preResolveSeq.incrementAndGet()
        pendingPreResolve?.second?.cancel()
        pendingPreResolve = null
        resetSubViewportCache()
        applySurfaceFrameRateHint(attachedSurface, 0f)
        lastSurfaceHintFps = -1f
        lastEnhAppliedDims = 0 to 0
        lastEnhAppliedFpsBucket = -1
        closeActivePfd()
        runCatching { mpv?.setPropertyInt("video-rotate", 0) }
        runCatching { mpv?.setPropertyString("http-header-fields", "") }
        runCatching { mpv?.setPropertyBoolean("mute", true) }
        runCatching { mpv?.setPropertyBoolean("pause", true) }
        runCatching { mpv?.setPropertyString("start", "none") }
        runCatching { mpv?.command(arrayOf("stop")) }
        runCatching { mpv?.command(arrayOf("playlist-clear")) }
        _state.update {
            it.copy(
                currentSource = null,
                isPlaying = false,
                isBuffering = false,
                firstFrameRendered = false,
                videoWidth = 0,
                videoHeight = 0,
                isEnded = false,
                bufferedMs = 0L,
                diskCachedMs = 0L,
                diskCachedBytes = 0L,
                diskCachedRanges = emptyList(),
                errorMessage = null
            )
        }
        addLog("info", "mpv", "已停止当前播放并释放文件描述符")
    }

    override fun togglePlayPause() {
        val instance = mpv ?: return
        runCatching {
            val paused = instance.getPropertyBoolean("pause") ?: false
            instance.setPropertyBoolean("pause", !paused)
        }
    }

    override fun seekTo(positionMs: Long) {
        seekSeq.incrementAndGet()
        val targetMs = positionMs.coerceAtLeast(0L)
        val sec = targetMs / 1000.0
        runCatching {
            val mode = if (_renderConfig.value.resumeSeekMode == ResumeSeekMode.FAST)
                "absolute+keyframes" else "absolute+exact"
            mpv?.command(arrayOf("seek", String.format(Locale.US, "%.3f", sec), mode))
            _state.update {
                it.copy(
                    positionMs = targetMs,
                    bufferedMs = targetMs,
                    diskCachedMs = targetMs
                )
            }
        }
    }

    override fun setSpeed(speed: Float) {
        val prevSpeed = _state.value.speed
        _state.update { it.copy(speed = speed) }
        val instance = mpv ?: return
        scope.launch {
            runCatching {
                instance.setPropertyDouble("speed", speed.toDouble())
                PrismDiagLog.log("MPV-SPD", "speed=${speed}x")
                val isSoft = activeDvP5ToneMap ||
                    _renderConfig.value.hwdecMode == HwdecMode.SOFTWARE ||
                    getStr("hwdec-current") == "no"
                if (prevSpeed >= 1.5f && speed <= 1.25f && isSoft) {
                    delay(80L)
                    val avsync = runCatching { instance.getPropertyDouble("avsync") }.getOrNull() ?: 0.0
                    if (kotlin.math.abs(avsync) > 0.4) {
                        runCatching { instance.command(arrayOf("seek", "0", "relative+keyframes")) }
                        PrismDiagLog.log("MPV-SPD", "avsync resync=${String.format(Locale.US, "%.2f", avsync)}s")
                    }
                }
            }.onFailure {
                addLog("warn", "mpv", "倍速切换失败: ${it.message}")
            }
            addLog("info", "mpv", "倍速切换为 ${speed}x")
        }
    }

    override fun selectAudioTrack(trackId: String) {
        runCatching {
            mpv?.setPropertyString("aid", trackId)
            addLog("info", "track", "切换音轨 aid=$trackId")
            scope.launch {
                delay(150L)
                refreshTracks()
            }
        }
    }

    override fun selectSubtitleTrack(trackId: String) {
        runCatching {
            mpv?.setPropertyString("sid", trackId)
            addLog("info", "track", "切换字幕 sid=$trackId")
            scope.launch {
                delay(150L)
                refreshTracks()
            }
        }
    }

    override fun addExternalSubtitle(context: Context, uriOrPath: String) {
        if (!_renderConfig.value.enableExternalSubtitles) {
            addLog("warn", "sub", "外挂字幕开关已关闭，忽略导入: $uriOrPath")
            return
        }
        val instance = mpv ?: return
        scope.launch {
            runCatching {
                val finalPath = if (uriOrPath.startsWith("content://")) {
                    val uri = Uri.parse(uriOrPath)
                    val name = queryDisplayName(context, uri).ifBlank { "external.ass" }
                    val dir = File(context.cacheDir, "subs").apply { mkdirs() }
                    val dst = File(dir, "${System.currentTimeMillis()}_$name")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        dst.outputStream().use { output -> input.copyTo(output) }
                    } ?: throw IllegalStateException("无法读取外挂字幕流")
                    dst.absolutePath
                } else {
                    uriOrPath
                }
                if (!fileLoadedForCurrentOpen) {
                    synchronized(pendingExternalSubsLock) {
                        pendingExternalSubs.add(finalPath)
                    }
                    addLog("info", "sub", "文件尚未加载完成，已排队外挂字幕待 FILE_LOADED 后挂载: $finalPath")
                } else {
                    instance.command(arrayOf("sub-add", finalPath, "select"))
                    synchronized(pendingExternalSubsLock) {
                        if (!activeExternalSubs.contains(finalPath)) activeExternalSubs.add(finalPath)
                    }
                    addLog("info", "sub", "已加载外挂字幕: $finalPath")
                    delay(200L)
                    refreshTracks()
                }
            }.onFailure {
                addLog("error", "sub", "加载外挂字幕失败: ${it.message}")
            }
        }
    }

    override fun setAudioDelay(seconds: Double) {
        val clamped = seconds.coerceIn(-5.0, 5.0)
        runCatching {
            mpv?.setPropertyDouble("audio-delay", clamped)
            _state.update { it.copy(audioDelaySec = clamped) }
        }
    }

    override fun setSubtitleDelay(seconds: Double) {
        val clamped = seconds.coerceIn(-10.0, 10.0)
        runCatching {
            mpv?.setPropertyDouble("sub-delay", clamped)
            _state.update { it.copy(subDelaySec = clamped) }
        }
    }

    override fun setSubtitleScale(scale: Double) {
        val clamped = scale.coerceIn(0.4, 2.5)
        userSubScale = clamped
        _state.update { it.copy(subScale = clamped) }
        syncSubtitleViewportProtection(mpv)
    }

    override fun setSubtitlePos(pos: Int) {
        val clamped = pos.coerceIn(40, 100)
        userSubPos = clamped
        _state.update { it.copy(subPos = clamped) }
        syncSubtitleViewportProtection(mpv)
    }

    override fun currentExactPositionMs(): Long {
        val sec = runCatching { mpv?.getPropertyDouble("time-pos") }.getOrNull()
        return if (sec != null && sec.isFinite() && sec >= 0.0) {
            (sec * 1000.0).toLong()
        } else {
            _state.value.positionMs
        }
    }

    override fun activeResolvedUrl(): String? =
        activeUrlSession?.takeIf {
            !it.cancelled && !SignedUrlExpiry.isNearExpiry(it.currentUrl, it.resolvedAtMs)
        }?.currentUrl

    override fun isEffectivelyPaused(): Boolean {
        val paused = runCatching { mpv?.getPropertyBoolean("pause") }.getOrNull()
        return paused ?: (!_state.value.isPlaying && !_state.value.isBuffering && _state.value.errorMessage == null)
    }

    override fun setPendingTransferTuning(speed: Float, audioDelaySec: Double, subDelaySec: Double) {
        pendingTuning = PendingTuning(
            speed = speed,
            audioDelaySec = audioDelaySec.coerceIn(-5.0, 5.0),
            subDelaySec = subDelaySec.coerceIn(-10.0, 10.0)
        )
    }

    @Volatile
    private var lastNativeZoomFactor: Float = 1.0f

    override fun setNativeZoom(factor: Float) {
        lastNativeZoomFactor = factor.coerceAtLeast(0.1f)
        runCatching { mpv?.setPropertyDouble("video-zoom", kotlin.math.log2(lastNativeZoomFactor.toDouble())) }
        syncSubtitleViewportProtection(mpv)
    }

    override fun setVideoTransform(rotationDeg: Int, mirrorX: Boolean) {
        val norm = VideoTransformMath.normalizeRotationDeg(rotationDeg)
        val rotChanged = norm != currentRotationDeg
        val mirrorChanged = mirrorX != currentMirrorX
        currentRotationDeg = norm
        currentMirrorX = mirrorX
        val instance = mpv
        if (rotChanged && instance != null) {
            runCatching { instance.setPropertyInt("video-rotate", norm) }
        }
        if (mirrorChanged && instance != null) {
            scope.launch {
                if (mpv === instance) applyEnhancementPipeline(instance)
            }
        }
        if (rotChanged || mirrorChanged) {
            syncSubtitleViewportProtection(instance)
        }
    }

    @Volatile
    private var currentScaleMode: VideoScaleMode = VideoScaleMode.FIT
    @Volatile
    private var currentPanscan: Double = 0.0
    private var scaleAnimJob: Job? = null

    private fun resetSubViewportCache() {
        synchronized(subViewportLock) {
            lastSentAssOverride = null
            lastSentForceMargins = null
            lastSentStretchImageSubs = null
            lastSentSubScaleStr = null
            lastSentSubPos = -1
        }
    }

    private fun syncSubtitleViewportProtection(instance: MPVLib?) {
        if (instance == null) return
        val cfg = _renderConfig.value
        val w = _state.value.videoWidth.takeIf { it > 0 }
            ?: runCatching { instance.getPropertyInt("video-params/w") }.getOrNull()
            ?: 0
        val h = _state.value.videoHeight.takeIf { it > 0 }
            ?: runCatching { instance.getPropertyInt("video-params/h") }.getOrNull()
            ?: 0
        val assOverride = MpvSubtitleViewportLogic.resolveAssOverride(cfg.subAssOverride)
        val comp = MpvSubtitleViewportLogic.computeViewportCompensation(
            scaleMode = currentScaleMode,
            nativeZoomFactor = lastNativeZoomFactor,
            rotationDeg = currentRotationDeg,
            videoW = w,
            videoH = h,
            surfaceW = surfaceWidth,
            surfaceH = surfaceHeight,
            userSubScale = (cfg.subFontScale * userSubScale).coerceIn(0.4, 2.5),
            userSubPos = userSubPos,
            fitBitmapSubs = cfg.fitBitmapSubs,
            isBitmapSub = MpvSubtitleViewportLogic.isBitmapSubtitleCodec(selectedSubCodec)
        )
        val forceMarginsStr = if (comp.forceAssMargins) "yes" else "no"
        val stretchStr = if (comp.stretchImageSubs) "yes" else "no"
        val scaleStr = String.format(Locale.US, "%.3f", comp.effectiveSubScale)
        synchronized(subViewportLock) {
            if (lastSentAssOverride != assOverride) {
                lastSentAssOverride = assOverride
                runCatching { instance.setPropertyString("sub-use-margins", "yes") }
                runCatching { instance.setPropertyString("sub-ass-override", assOverride) }
            }
            if (lastSentForceMargins != forceMarginsStr) {
                lastSentForceMargins = forceMarginsStr
                runCatching { instance.setPropertyString("sub-ass-force-margins", forceMarginsStr) }
            }
            if (lastSentStretchImageSubs != stretchStr) {
                lastSentStretchImageSubs = stretchStr
                runCatching { instance.setPropertyString("stretch-image-subs-to-screen", stretchStr) }
            }
            if (lastSentSubScaleStr != scaleStr) {
                lastSentSubScaleStr = scaleStr
                runCatching { instance.setPropertyDouble("sub-scale", comp.effectiveSubScale) }
            }
            if (lastSentSubPos != comp.effectiveSubPos) {
                lastSentSubPos = comp.effectiveSubPos
                runCatching { instance.setPropertyInt("sub-pos", comp.effectiveSubPos) }
            }
        }
    }

    private fun applyScaleMode(instance: MPVLib?, mode: VideoScaleMode, animate: Boolean = false) {
        if (instance == null) return
        scaleAnimJob?.cancel()
        val targetPanscan = when (mode) {
            VideoScaleMode.FIT -> 0.0
            VideoScaleMode.FILL -> 1.0
            VideoScaleMode.STRETCH -> 0.0
        }
        runCatching {
            instance.setPropertyString("video-aspect-override", "no")
            instance.setPropertyString("keepaspect", if (mode == VideoScaleMode.STRETCH) "no" else "yes")
        }
        val startPanscan = currentPanscan
        if (animate && mode != VideoScaleMode.STRETCH && kotlin.math.abs(targetPanscan - startPanscan) > 0.01) {
            scaleAnimJob = scope.launch {
                val durationMs = 440.0
                val startTime = android.os.SystemClock.elapsedRealtime()
                while (true) {
                    if (mpv !== instance) return@launch
                    val elapsed = (android.os.SystemClock.elapsedRealtime() - startTime).toDouble()
                    val t = (elapsed / durationMs).coerceIn(0.0, 1.0)
                    // 丝滑正弦 S 曲线（缓入缓出），避免线性硬切与掉帧卡顿感
                    val eased = 0.5 - 0.5 * kotlin.math.cos(Math.PI * t)
                    val nextVal = startPanscan + (targetPanscan - startPanscan) * eased
                    currentPanscan = nextVal
                    runCatching { instance.setPropertyDouble("panscan", nextVal) }
                    if (t >= 1.0) break
                    delay(12L)
                }
                currentPanscan = targetPanscan
                runCatching { instance.setPropertyDouble("panscan", targetPanscan) }
                syncSubtitleViewportProtection(instance)
            }
        } else {
            currentPanscan = targetPanscan
            runCatching { instance.setPropertyDouble("panscan", targetPanscan) }
            syncSubtitleViewportProtection(instance)
        }
    }

    override fun setVideoScaleMode(mode: VideoScaleMode) {
        val changed = currentScaleMode != mode
        currentScaleMode = mode
        applyScaleMode(mpv, mode, animate = changed)
        addLog("info", "video", "画面比例切换为 ${mode.label}")
    }

    private val savedP5Options = mutableMapOf<String, String>()
    private var lastSoftTierSummary: String = ""

    @Synchronized
    private fun applySoftwareDecodeBudget(
        instance: MPVLib,
        speed: Float = _state.value.speed,
        allowHeavyPipelineOpts: Boolean = false,
        isSoftwareOverride: Boolean? = null
    ) {
        if (mpv !== instance) return
        val hwCfg = getStr("hwdec")
        val hwCur = getStr("hwdec-current")
        val isSoftwareDecode = isSoftwareOverride ?: (
            activeDvP5ToneMap ||
                _renderConfig.value.hwdecMode == HwdecMode.SOFTWARE ||
                hwCfg == "no" ||
                hwCur == "no"
            )
        val w = runCatching { instance.getPropertyInt("video-params/w") }.getOrNull() ?: _state.value.videoWidth
        val h = runCatching { instance.getPropertyInt("video-params/h") }.getOrNull() ?: _state.value.videoHeight
        val cFps = runCatching { instance.getPropertyDouble("container-fps") }.getOrNull() ?: 0.0
        val tier = MpvSoftDecodeBudget.resolve(
            isSoftwareDecode = isSoftwareDecode,
            p5Fast = _renderConfig.value.p5Fast,
            width = w,
            height = h,
            containerFps = cFps,
            speed = speed,
            cpuCores = Runtime.getRuntime().availableProcessors()
        )
        if (!tier.active) {
            if (allowHeavyPipelineOpts && savedP5Options.isNotEmpty()) {
                savedP5Options.forEach { (key, value) -> runCatching { instance.setPropertyString(key, value) } }
                savedP5Options.clear()
            }
            if (allowHeavyPipelineOpts) {
                runCatching {
                    instance.setPropertyString("framedrop", "vo")
                    if (getStr("vd-lavc-skiploopfilter") != "default") {
                        instance.setPropertyString("vd-lavc-skiploopfilter", "default")
                    }
                    if (getStr("vd-lavc-skipframe") != "default") {
                        instance.setPropertyString("vd-lavc-skipframe", "default")
                    }
                    if (getStr("vd-lavc-skipidct") != "default") {
                        instance.setPropertyString("vd-lavc-skipidct", "default")
                    }
                }
            }
            lastSoftTierSummary = ""
            return
        }
        fun overrideOption(name: String, value: String) {
            val old = getStr(name)
            if (old == "-" || old == value) return
            savedP5Options.putIfAbsent(name, old)
            runCatching { instance.setPropertyString(name, value) }
        }
        if (allowHeavyPipelineOpts) {
            runCatching {
                instance.setPropertyString("vd-lavc-threads", "${tier.threads}")
                instance.setPropertyString("framedrop", tier.framedrop)
                instance.setPropertyString("vd-lavc-skiploopfilter", tier.skipLoopFilter)
                instance.setPropertyString("vd-lavc-skipframe", tier.skipFrame)
                instance.setPropertyString("vd-lavc-skipidct", tier.skipIdct)
            }
            if (_renderConfig.value.p5Fast || tier.highLoad) {
                // Apply load-time / shader options ONLY before loadfile or explicit settings change
                // so normal playback & speed gestures never recompile shaders or stall decoders.
                overrideOption("vd-lavc-fast", "yes")
                overrideOption("vd-lavc-dr", "yes")
                overrideOption("vd-lavc-o", "flags2=+fast")
                overrideOption("vd-queue-enable", "yes")
                overrideOption("vd-queue-max-bytes", "128MiB")
                overrideOption("vd-queue-max-samples", "16")
                overrideOption("vd-queue-max-secs", "1.0")
                overrideOption("scale", "bilinear")
                overrideOption("dscale", "bilinear")
                overrideOption("cscale", "bilinear")
                overrideOption("correct-downscaling", "no")
                overrideOption("linear-downscaling", "no")
                overrideOption("deband", "no")
                overrideOption("dither-depth", "no")
                overrideOption("sws-fast", "yes")
            }
        } else {
            // Lightweight per-packet FFmpeg skip update only (no VO/shader/queue mutations).
            runCatching {
                instance.setPropertyString("vd-lavc-skiploopfilter", tier.skipLoopFilter)
                instance.setPropertyString("vd-lavc-skipframe", tier.skipFrame)
            }
        }
        val summary = "high=${tier.highLoad} t=${tier.threads} fd=${tier.framedrop} " +
            "sl=${tier.skipLoopFilter} sf=${tier.skipFrame} si=${tier.skipIdct} " +
            "heavy=$allowHeavyPipelineOpts ${w}x${h}@${String.format(Locale.US, "%.1f", cFps)}"
        if (summary != lastSoftTierSummary) {
            lastSoftTierSummary = summary
            Log.i("PrismHUD", "[MPV-SOFT] $summary")
            PrismDiagLog.log("MPV-SOFT", summary)
            addLog("info", "mpv-soft", "软解预算生效: $summary")
        }
    }

    // Startup and live updates share P5 protection. Reset every output override on exit from SDR.
    @Synchronized
    private fun applyColorPipeline(instance: MPVLib, softwareOverride: Boolean? = null) {
        if (instance !== mpv) return
        val cfg = _renderConfig.value
        val mode = if (activeDvP5ToneMap && cfg.toneMappingMode == ToneMappingMode.OFF)
            ToneMappingMode.BT2446A else cfg.toneMappingMode
        fun set(name: String, value: String) {
            runCatching { instance.setPropertyString(name, value) }.onFailure {
                addLog("warn", "color", "当前 MPV 无法设置 $name=$value")
            }
        }
        val isSoft = softwareOverride ?: (activeDvP5ToneMap || cfg.hwdecMode == HwdecMode.SOFTWARE)
        colorPipelineSoftware = isSoft
        val isHw = !isSoft
        set("target-colorspace-hint", mode.mpvTargetColorspaceHint)
        set("target-prim", "auto")
        set("target-trc", "auto")
        set("target-peak", "auto")
        set("tone-mapping", mode.mpvToneMapping)
        set("hdr-peak-percentile", if (mode != ToneMappingMode.OFF && isHw) "99.995" else "100")
        set("allow-delayed-peak-detect", if (mode != ToneMappingMode.OFF && isHw) "yes" else "no")
        if (mode != ToneMappingMode.OFF && isHw) {
            // hevc_mediacodec drops hdr-static-info mastering peak (e.g. peak=49.26 / 10000 nits vs 4.92 / 1000 nits).
            // Enable GPU live peak detection so libplacebo tone-maps HDR10 accurately instead of dimming/washing out.
            set("hdr-compute-peak", "yes")
            set("gamut-mapping-mode", "perceptual")
            set("dither-depth", "auto")
        } else if (mode != ToneMappingMode.OFF && isSoft) {
            set("hdr-compute-peak", "no")
            set("gamut-mapping-mode", "perceptual")
        } else {
            set("hdr-compute-peak", "auto")
            set("gamut-mapping-mode", "auto")
        }
        val actual = getStr("tone-mapping")
        if (actual != "-" && actual != mode.mpvToneMapping) {
            val fallback = if (activeDvP5ToneMap) "bt.2446a" else "auto"
            set("tone-mapping", fallback)
            addLog("warn", "color", "未接受 ${mode.mpvToneMapping}，请求回退 $fallback")
        }
        val clrSummary = "hw=$isHw tmap=${getStr("tone-mapping")} hcp=${getStr("hdr-compute-peak")} gamut=${getStr("gamut-mapping-mode")} hint=${getStr("target-colorspace-hint")}"
        PrismDiagLog.log("MPV-CLR", clrSummary)
        addLog("info", "color", "MPV 回读：$clrSummary / ${getStr("target-trc")} / ${getStr("target-peak")}")
    }

    private fun ensureShadersExtracted(context: Context, assetNames: List<String>): List<String> {
        if (assetNames.isEmpty()) return emptyList()
        val outDir = File(context.filesDir, "mpv_shaders").apply { mkdirs() }
        val result = mutableListOf<String>()
        for (name in assetNames) {
            val dst = File(outDir, name)
            runCatching {
                if (!dst.exists() || dst.length() == 0L) {
                    context.assets.open("shaders/$name").use { input ->
                        dst.outputStream().use { output -> input.copyTo(output) }
                    }
                }
                if (dst.exists() && dst.length() > 0L) result.add(dst.absolutePath)
            }.onFailure { err ->
                addLog("warn", "mpv-shader", "释放着色器 $name 失败: ${err.message}")
                PrismDiagLog.log("MPV-ENH", "extract failed name=$name err=${err.message}")
            }
        }
        return result
    }

    private fun queryDisplayRefreshRate(): Float {
        val ctx = appContext ?: return 60f
        return runCatching {
            val dm = ctx.getSystemService(Context.DISPLAY_SERVICE) as? android.hardware.display.DisplayManager
            val rate = dm?.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.refreshRate ?: 60f
            if (rate.isFinite() && rate > 0f) rate else 60f
        }.getOrDefault(60f)
    }

    private fun applySurfaceFrameRateHint(surface: Surface?, fps: Float) {
        if (surface == null || !surface.isValid) return
        if (lastSurfaceHintFps >= 0f && kotlin.math.abs(fps - lastSurfaceHintFps) < 0.05f) return
        val ok = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val compat = if (fps > 0f) Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE else Surface.FRAME_RATE_COMPATIBILITY_DEFAULT
                surface.setFrameRate(fps, compat, Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS)
                true
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val compat = if (fps > 0f) Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE else Surface.FRAME_RATE_COMPATIBILITY_DEFAULT
                surface.setFrameRate(fps, compat)
                true
            } else {
                false
            }
        }.onFailure { err ->
            addLog("warn", "mpv-sync", "设置 Surface 刷新率提示失败: ${err.message}")
        }.getOrDefault(false)
        if (ok) {
            lastSurfaceHintFps = fps
            PrismDiagLog.log("MPV-SYNC", "surface.setFrameRate=${String.format(Locale.US, "%.2f", fps)}")
            addLog("info", "mpv-sync", "已下发系统刷新率提示: ${String.format(Locale.US, "%.2f", fps)} fps")
        }
    }

    private fun maybeReapplyEnhancementForStreamMeta(instance: MPVLib) {
        val cfg = _renderConfig.value
        if (cfg.mpvSuperResMode == MpvSuperResMode.OFF && cfg.mpvInterpolationMode == MpvInterpolationMode.OFF) {
            return
        }
        val w = runCatching { instance.getPropertyInt("video-params/w") }.getOrNull() ?: _state.value.videoWidth
        val h = runCatching { instance.getPropertyInt("video-params/h") }.getOrNull() ?: _state.value.videoHeight
        val cFps = runCatching { instance.getPropertyDouble("container-fps") }.getOrNull() ?: 0.0
        val fpsBucket = (cFps * 10).toInt()
        val prev4k = MpvEnhancementDiagLogic.is4kOrHigher(lastEnhAppliedDims.first, lastEnhAppliedDims.second)
        val cur4k = MpvEnhancementDiagLogic.is4kOrHigher(w, h)
        val dimsBecameKnown = (lastEnhAppliedDims.first == 0 || lastEnhAppliedDims.second == 0) && w > 0 && h > 0
        val fpsBecameKnown = lastEnhAppliedFpsBucket <= 0 && fpsBucket > 0
        if (dimsBecameKnown || prev4k != cur4k || (cfg.mpvInterpolationMode == MpvInterpolationMode.SYNC_ONLY && fpsBecameKnown)) {
            applyEnhancementPipeline(instance)
        }
    }

    @Synchronized
    private fun applyEnhancementPipeline(instance: MPVLib) {
        if (instance !== mpv) return
        val cfg = _renderConfig.value
        val isSoft = activeDvP5ToneMap || cfg.hwdecMode == HwdecMode.SOFTWARE
        val ctx = appContext
        val w = runCatching { instance.getPropertyInt("video-params/w") }.getOrNull() ?: _state.value.videoWidth
        val h = runCatching { instance.getPropertyInt("video-params/h") }.getOrNull() ?: _state.value.videoHeight
        val cFps = runCatching { instance.getPropertyDouble("container-fps") }.getOrNull() ?: 0.0
        lastEnhAppliedDims = w to h
        lastEnhAppliedFpsBucket = (cFps * 10).toInt()
        val is4k = MpvEnhancementDiagLogic.is4kOrHigher(w, h)

        val extractedPaths = if (cfg.mpvSuperResMode != MpvSuperResMode.OFF && !is4k && !speedLimited && !isSoft && ctx != null) {
            val assets = cfg.mpvSuperResMode.shaderAssets
            ensureShadersExtracted(ctx, assets).takeIf { it.size == assets.size }.orEmpty()
        } else {
            emptyList()
        }
        val mirrorPaths = if (currentMirrorX && ctx != null) {
            ensureShadersExtracted(ctx, listOf("Prism_HFlip.glsl"))
        } else {
            emptyList()
        }
        val allPaths = extractedPaths + mirrorPaths
        // 对齐 Kazumi：不强行将 scale/cscale 降级为模糊的 bilinear，保持默认锐利缩放管线。
        runCatching {
            instance.setPropertyString("glsl-shaders", MpvShaderAndInterpLogic.buildGlslShadersArg(allPaths))
        }.onFailure {
            addLog("warn", "mpv-shader", "应用着色器失败: ${it.message}")
        }

        // Android 动态刷新率下禁用 MPV display-resample 时域混帧（避免音画失步与闪屏），
        // 仅保留原生 Surface.setFrameRate 无闪烁整数倍帧率同步。
        val mode = cfg.mpvInterpolationMode
        runCatching { instance.setPropertyString("interpolation", "no") }
        runCatching { instance.setPropertyString("video-sync", "audio") }
        runCatching { instance.setPropertyString("display-fps-override", "0") }
        runCatching { instance.setPropertyString("fbo-format", "auto") }
        runCatching { instance.setPropertyString("tscale-clamp", "0.0") }
        if (mode == MpvInterpolationMode.SYNC_ONLY) {
            lastDisplayRate = queryDisplayRefreshRate()
            val hintFps = MpvShaderAndInterpLogic.resolveSurfaceHintFps(mode, cFps)
            applySurfaceFrameRateHint(attachedSurface, hintFps)
        } else {
            applySurfaceFrameRateHint(attachedSurface, 0f)
        }
        val loaded = getStr("glsl-shaders")
        val complete = extractedPaths.isNotEmpty() && extractedPaths.all { loaded.contains(it.substringAfterLast('/')) }
        val enhSummary = "loaded=$complete actualInterp=${getStr("interpolation")} sync=${getStr("video-sync")} sr=${cfg.mpvSuperResMode.name} shaders=${extractedPaths.size} mode=${mode.name} soft=$isSoft is4k=$is4k hintFps=${String.format(Locale.US, "%.2f", lastSurfaceHintFps.coerceAtLeast(0f))}"
        Log.i("PrismHUD", "[MPV-ENH] $enhSummary")
        PrismDiagLog.log("MPV-ENH", enhSummary)
        addLog("info", "mpv-enh", "超分与帧率同步回读: $enhSummary")
    }

    override fun updateRenderConfig(config: PlaybackRenderConfig) {
        val prev = _renderConfig.value
        _renderConfig.value = config
        val instance = mpv ?: return
        scope.launch {
            runCatching {
                val voChanged = prev.voPreset != config.voPreset && !activeDvP5ToneMap && config.voPreset == _renderConfig.value.voPreset
                if (voChanged) {
                    if (config.voPreset == VoPreset.GPU_NEXT && gpuNextUnsupported) {
                        addLog("warn", "render", "当前机型 gpu-next 不可用（Missing surface pointer），继续保持 vo=gpu + mediacodec-copy")
                    } else {
                        runCatching {
                            instance.setPropertyString("gpu-context", "android")
                            if (attachedSurface?.isValid == true) {
                                applyVoAfterSurfaceReady(instance)
                            } else {
                                instance.setPropertyString("vo", "null")
                            }
                        }
                        val session = openSeq.get()
                        delay(350L)
                        if (session != openSeq.get() || mpv !== instance || config.voPreset != _renderConfig.value.voPreset || activeDvP5ToneMap) return@launch
                        var activeVo = getStr("current-vo")
                        if (activeVo != effectiveVoValue() && attachedSurface?.isValid == true && !isExecutingFallback) {
                            // 切换失败时尝试重建 Surface 管线；gpu-next 仍失败则由日志监听自动回退 gpu
                            runCatching {
                                val surf = attachedSurface!!
                                instance.setPropertyString("vo", "null")
                                instance.detachSurface()
                                delay(120L)
                                if (session != openSeq.get() || mpv !== instance || attachedSurface !== surf || !surf.isValid) return@launch
                                instance.attachSurface(surf)
                                if (surfaceWidth > 0 && surfaceHeight > 0) {
                                    instance.setPropertyString("android-surface-size", "${surfaceWidth}x${surfaceHeight}")
                                }
                                instance.setPropertyString("vo", effectiveVoValue())
                            }
                            delay(350L)
                            activeVo = getStr("current-vo")
                        }
                        addLog("info", "render", "渲染后端已切换: 请求=${config.voPreset.mpvValue} 实际 current-vo=$activeVo")
                        Log.i("PrismHUD", "MPV VO switch req=${config.voPreset.mpvValue} actual=$activeVo")
                        if (activeVo.isBlank() || activeVo == "-" || activeVo == "null") {
                            addLog("warn", "render", "当前 VO 未激活（可能预编译库未包含 ${config.voPreset.mpvValue} 或 Surface 需重建），可查看顶部能力探测结果")
                        }
                    }
                }
                if (prev.p5Fast != config.p5Fast) {
                    applySoftwareDecodeBudget(instance, _state.value.speed, allowHeavyPipelineOpts = true)
                    softBudgetAppliedForOpen = true
                }
                if (prev.hwdecMode != config.hwdecMode) {
                    if (config.hwdecMode != HwdecMode.SOFTWARE) p5HwCopyFailedForSession = false
                    softBudgetAppliedForOpen = false
                    val hv = effectiveHwdecValue(_renderConfig.value.hwdecMode)
                    val targetIsSoft = activeDvP5ToneMap || config.hwdecMode == HwdecMode.SOFTWARE
                    applySoftwareDecodeBudget(instance, _state.value.speed, allowHeavyPipelineOpts = true, isSoftwareOverride = targetIsSoft)
                    instance.setPropertyString("hwdec", hv)
                    applyColorPipeline(instance)
                    applyEnhancementPipeline(instance)
                    softBudgetAppliedForOpen = true
                    addLog("info", "render", "解码模式已切换: hwdec=$hv")
                } else {
                    if (prev.toneMappingMode != config.toneMappingMode || voChanged) {
                        applyColorPipeline(instance)
                    }
                    if (prev.mpvSuperResMode != config.mpvSuperResMode || prev.mpvInterpolationMode != config.mpvInterpolationMode || voChanged) {
                        applyEnhancementPipeline(instance)
                    }
                }
                if (prev.audioDownmixStereo != config.audioDownmixStereo) {
                    val channels = if (config.audioDownmixStereo) "stereo" else "auto-safe"
                    instance.setPropertyString("audio-channels", channels)
                    addLog("info", "render", "音频声道模式已切换: audio-channels=$channels")
                }
                if (prev.bufferSizeMb != config.bufferSizeMb ||
                    prev.diskCacheEnabled != config.diskCacheEnabled ||
                    prev.diskCacheWifiOnly != config.diskCacheWifiOnly ||
                    prev.diskCacheMaxMb != config.diskCacheMaxMb
                ) {
                    val src = _state.value.currentSource
                    val uri = src?.uri.orEmpty()
                    val ctxForCache = appContext
                    val useDiskCache = src != null && ctxForCache != null && DiskCachePolicyLogic.shouldUseDiskCache(
                        enabled = config.diskCacheEnabled,
                        wifiOnly = config.diskCacheWifiOnly,
                        isUnmeteredWifi = PlaybackDiskCache.isWifiOrEthernet(ctxForCache),
                        isLocalUri = src.isLocalUri,
                        isLoopbackProxy = uri.startsWith("http://127.0.0.1:"),
                        uri = uri
                    )
                    if (useDiskCache && ctxForCache != null) {
                        PlaybackDiskCache.markSessionActive()
                        activeDiskCacheEnabled = true
                        val diskMb = config.diskCacheMaxMb.coerceIn(128, 2048)
                        instance.setPropertyString("cache-on-disk", "yes")
                        instance.setPropertyString("demuxer-cache-dir", PlaybackDiskCache.mpvCacheDir(ctxForCache).absolutePath)
                        instance.setPropertyString("demuxer-max-bytes", "${diskMb}MiB")
                        instance.setPropertyString("demuxer-max-back-bytes", "${(diskMb / 4).coerceIn(48, 256)}MiB")
                        instance.setPropertyString("cache-secs", "3600")
                        instance.setPropertyString("demuxer-readahead-secs", "3600")
                        addLog("info", "render", "MPV 磁盘预读缓存已更新: ${diskMb}MiB（暂停持续预读）")
                    } else {
                        activeDiskCacheEnabled = false
                        val bufSecs = config.maxBufferDurationSec.coerceIn(10, 180)
                        instance.setPropertyString("cache-on-disk", "no")
                        instance.setPropertyString("demuxer-max-bytes", "${config.bufferSizeMb.coerceIn(32, 512)}MiB")
                        instance.setPropertyString("demuxer-max-back-bytes", "48MiB")
                        instance.setPropertyString("cache-secs", "$bufSecs")
                        instance.setPropertyString("demuxer-readahead-secs", "$bufSecs")
                        addLog("info", "render", "缓冲上限已更新: ${config.bufferSizeMb}MiB")
                    }
                }
                if (prev.maxBufferDurationSec != config.maxBufferDurationSec) {
                    val bufSecs = config.maxBufferDurationSec.coerceIn(10, 180)
                    instance.setPropertyString("cache-secs", "$bufSecs")
                    instance.setPropertyString("demuxer-readahead-secs", "$bufSecs")
                }
                if (prev.resumeSeekMode != config.resumeSeekMode) {
                    instance.setPropertyString("hr-seek", if (config.resumeSeekMode == ResumeSeekMode.ACCURATE) "yes" else "no")
                }
                if (prev.instantStartEnabled != config.instantStartEnabled) {
                    instance.setPropertyString("cache-pause-initial", if (config.instantStartEnabled) "no" else "yes")
                    instance.setPropertyString("demuxer-lavf-probesize", if (config.instantStartEnabled) "1572864" else "8388608")
                    instance.setPropertyString("demuxer-lavf-analyzeduration", if (config.instantStartEnabled) "1.5" else "6")
                }
                if (prev.subFontScale != config.subFontScale ||
                    prev.fitBitmapSubs != config.fitBitmapSubs ||
                    prev.subAssOverride != config.subAssOverride
                ) {
                    syncSubtitleViewportProtection(instance)
                }
                if (prev.enableExternalSubtitles != config.enableExternalSubtitles) {
                    instance.setPropertyString("sub-auto", if (config.enableExternalSubtitles) "fuzzy" else "no")
                }
                if (prev.subTextColorHex != config.subTextColorHex || prev.subOpacity != config.subOpacity) {
                    instance.setPropertyString("sub-color", applyAlphaToHexColor(config.subTextColorHex, config.subOpacity))
                }
                if (prev.subBgColorHex != config.subBgColorHex) {
                    instance.setPropertyString("sub-back-color", config.subBgColorHex)
                }
                if (prev.subBorderSize != config.subBorderSize) {
                    instance.setPropertyDouble("sub-border-size", SubtitleFontStyleLogic.mpvBorderSize(config.subBorderSize))
                }
                if (prev.subBottomMargin != config.subBottomMargin) {
                    val syncedPos = SubtitleTimingAndLayoutMath.bottomMarginPxToSubPos(config.subBottomMargin)
                    userSubPos = syncedPos
                    instance.setPropertyString("sub-use-margins", "yes")
                    instance.setPropertyString("sub-ass-force-margins", "yes")
                    instance.setPropertyInt("sub-margin-y", config.subBottomMargin.coerceIn(0, 120))
                    instance.setPropertyInt("sub-pos", syncedPos)
                    _state.update { it.copy(subPos = syncedPos) }
                }
                if (!config.enableEmbeddedSubtitles && prev.enableEmbeddedSubtitles) {
                    disableEmbeddedSubtitleIfSelected()
                    refreshTracks()
                } else if (config.enableEmbeddedSubtitles && !prev.enableEmbeddedSubtitles) {
                    refreshTracks()
                }
                if (prev.preferredAudioLang != config.preferredAudioLang && config.preferredAudioLang != "auto") {
                    instance.setPropertyString("alang", "${config.preferredAudioLang},zh,zho,chi,en,eng")
                }
                if (prev.preferredSubLang != config.preferredSubLang && config.preferredSubLang != "auto") {
                    if (config.preferredSubLang == "off") instance.setPropertyString("sid", "no")
                    else instance.setPropertyString("slang", "${config.preferredSubLang},zh,zho,chi,en,eng")
                }
                refreshDiagnostics()
            }.onFailure {
                addLog("error", "render", "应用渲染参数失败: ${it.message}")
            }
        }
    }

    override fun clearLogs() {
        _logs.value = emptyList()
    }

    @Synchronized
    override fun release() {
        openSeq.incrementAndGet()
        diskReadaheadBoostJob?.cancel()
        diskReadaheadBoostJob = null
        activeUrlSession?.cancel()
        activeUrlSession = null
        pendingRestore = null
        synchronized(pendingExternalSubsLock) {
            pendingExternalSubs.clear()
            activeExternalSubs.clear()
        }
        pollJob?.cancel()
        pollJob = null
        surfaceAttachJob?.cancel()
        surfaceAttachJob = null
        surfaceHandler.removeCallbacksAndMessages(null)
        closeActivePfd()
        runCatching {
            mpv?.removeObserver(eventObserver)
            mpv?.removeLogObserver(logObserver)
            mpv?.detachSurface()
            mpv?.destroy()
        }
        mpv = null
        scope.cancel()
    }

    private fun probeCapabilities() {
        val mpvVer = getStr("mpv-version")
        val ffmpegVer = getStr("ffmpeg-version")
        val configStr = getStr("mpv-configuration")
        val protocols = getStr("protocol-list")
        val libplaceboOpt = getStr("option-info/libplacebo-opts/type")
        val hintOpt = getStr("option-info/target-colorspace-hint/type")
        val toneMappingChoices = getStr("option-info/tone-mapping/choices")
        val gpuApiChoices = getStr("option-info/gpu-api/choices")
        val blurayOpt = getStr("option-info/bluray-device/type")

        val cfgLower = configStr.lowercase(Locale.US)
        val protoLower = protocols.lowercase(Locale.US).split(',').map { it.trim() }.toSet()

        val hasGpuNext = (libplaceboOpt != "-" && libplaceboOpt.isNotBlank()) ||
            (cfgLower.contains("libplacebo") && !cfgLower.contains("disable-libplacebo") && !cfgLower.contains("libplacebo=disabled"))
        val gpuNextDetail = if (hasGpuNext) {
            "支持 (libplacebo-opts=$libplaceboOpt, hint=$hintOpt, gpu-api=$gpuApiChoices)"
        } else {
            "未检测到 libplacebo / gpu-next (libplacebo-opts=$libplaceboOpt)"
        }

        val hasLibdovi = cfgLower.contains("libdovi") ||
            (cfgLower.contains("dovi") && !cfgLower.contains("disable-dovi"))
        val libdoviDetail = if (hasLibdovi) {
            "已编入 libdovi（支持 DV RPU 解析）"
        } else {
            "构建参数未显式发现 libdovi（DV P5/P7 色彩映射依赖内置 libplacebo/FFmpeg，请以真机观感为准）"
        }

        val hasBluray = protoLower.contains("bd") || protoLower.contains("bluray") ||
            (blurayOpt != "-" && blurayOpt.isNotBlank()) ||
            (cfgLower.contains("libbluray") && !cfgLower.contains("disable-libbluray") && !cfgLower.contains("libbluray=disabled"))
        val blurayDetail = if (hasBluray) {
            "支持 (bluray-device=$blurayOpt, protocols包含bd/bluray=${protoLower.contains("bd") || protoLower.contains("bluray")})"
        } else {
            "未编入 libbluray（蓝光 ISO 原盘导航不可用）"
        }

        val report = buildString {
            appendLine("========== [PROBE] 棱镜 · libmpv 能力探测报告 ==========")
            appendLine("mpv-version       : $mpvVer")
            appendLine("ffmpeg-version    : $ffmpegVer")
            appendLine("gpu-next/libplacebo: ${if (hasGpuNext) "YES ✅" else "NO ❌"} — $gpuNextDetail")
            appendLine("libdovi (DV RPU)  : ${if (hasLibdovi) "YES ✅" else "UNCONFIRMED ⚠️"} — $libdoviDetail")
            appendLine("p5-hw-rpu (Vidzer): NO ❌ — 内置 dev.jdtech.mpv:libmpv 1.0.0 未含 RPU/P010 补丁且缺 NDK JNI 桥接（P5 保持软解保护）")
            appendLine("libbluray (ISO)   : ${if (hasBluray) "YES ✅" else "NO ❌"} — $blurayDetail")
            appendLine("tone-mapping opts : $toneMappingChoices")
            appendLine("protocols         : $protocols")
            appendLine("mpv-configuration : ${if (configStr.length > 420) configStr.take(420) + "..." else configStr}")
            appendLine("=======================================================")
        }

        _capabilities.value = EngineCapabilities(
            mpvVersion = mpvVer,
            ffmpegVersion = ffmpegVer,
            mpvConfiguration = configStr,
            supportsGpuNext = hasGpuNext,
            gpuNextDetail = gpuNextDetail,
            supportsLibdovi = hasLibdovi,
            libdoviDetail = libdoviDetail,
            supportsLibbluray = hasBluray,
            libblurayDetail = blurayDetail,
            supportsP5HwRpu = false,
            p5HwRpuDetail = "内置 dev.jdtech.mpv:libmpv 1.0.0 未含 Vidzer RPU/P010 补丁且缺 NDK JNI 桥接（P5 保持软解保护）",
            protocolsSummary = protocols,
            formattedReport = report
        )
        addLog("info", "PROBE", report)
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                if (mpv != null) {
                    refreshDiagnostics()
                }
                delay(500L)
            }
        }
    }

    // Only trust demuxer track metadata. Never infer a compatible base from filenames or DV level.
    private fun configureDolbyBase(instance: MPVLib) {
        if (!fileLoadedForCurrentOpen || instance !== mpv) return
        runCatching {
            val count = instance.getPropertyInt("track-list/count") ?: 0
            val videos = (0 until count).filter {
                getStr("track-list/$it/type") == "video" && instance.getPropertyBoolean("track-list/$it/albumart") != true
            }
            val selected = videos.firstOrNull { instance.getPropertyBoolean("track-list/$it/selected") == true }
            val profile = selected?.let { instance.getPropertyInt("track-list/$it/dolby-vision-profile") }
                ?: getStr("current-tracks/video/dolby-vision-profile").toIntOrNull()
            videoDvProfile = profile
            if (!preferBaseForOpen) return
            // File-local filters affect all video tracks. Skip ambiguous files to protect a possible P5 track.
            if (videos.size != 1 || !DolbyVisionPolicyLogic.useMpvBase(true, profile, activeDvP5ToneMap)) {
                Log.i("PrismHUD", "MPV-BASE skipped profile=$profile videos=${videos.size} p5=$activeDvP5ToneMap")
                return
            }
            val existing = getStr("vf")
            if (existing != "-" && !existing.contains("@prismbl")) {
                addLog("warn", "color", "已有视频滤镜，保留当前处理")
                return
            }
            // mpv restores file-local-options automatically at EOF, including stop and loadfile replace.
            // Do not force PQ: the original VUI may instead be HLG or SDR on Profile 8.
            instance.setPropertyString("file-local-options/vf", "@prismbl:format=dolbyvision=no")
            baseFilterActive = getStr("vf").contains("prismbl")
            Log.i("PrismHUD", "MPV-BASE profile=$profile filter=$baseFilterActive")
            if (!baseFilterActive) addLog("warn", "color", "当前 MPV 未确认基础层滤镜，按实际输出显示")
        }.onFailure {
            addLog("warn", "color", "无法确认基础层能力，保留当前解码路径")
        }
    }

    private fun refreshDiagnostics() {
        val instance = mpv ?: return
        if (_state.value.currentSource == null) return
        if (!fileLoadedForCurrentOpen) {
            val curVo = getStr("current-vo")
            _diagnostics.update {
                it.copy(
                    engineType = EngineType.MPV,
                    voConfigured = getStr("vo"),
                    currentVo = curVo,
                    hwdecConfigured = getStr("hwdec"),
                    isBuffering = true
                )
            }
            return
        }
        runCatching {
            val w = instance.getPropertyInt("video-params/w") ?: _state.value.videoWidth
            val h = instance.getPropertyInt("video-params/h") ?: _state.value.videoHeight
            val pausedForCache = instance.getPropertyBoolean("paused-for-cache") ?: false
            val vfFps = instance.getPropertyDouble("estimated-vf-fps")?.let {
                String.format(Locale.US, "%.2f", it)
            } ?: "-"
            val containerRate = instance.getPropertyDouble("container-fps")?.takeIf { it.isFinite() && it > 0 }
            val cFps = containerRate?.let {
                String.format(Locale.US, "%.2f", it)
            } ?: "-"
            val cacheDurSec = instance.getPropertyDouble("demuxer-cache-duration")?.takeIf { it.isFinite() && it >= 0.0 }
            val cacheDur = cacheDurSec?.let {
                String.format(Locale.US, "%.1f", it)
            } ?: "-"
            run {
                val curPos = _state.value.positionMs.coerceAtLeast(0L)
                val curDur = _state.value.durationMs.coerceAtLeast(curPos)
                val cacheTimeSec = instance.getPropertyDouble("demuxer-cache-time")?.takeIf { it.isFinite() && it >= 0.0 }
                val durBasedEndMs = curPos + ((cacheDurSec ?: 0.0) * 1000.0).toLong()
                val timeBasedEndMs = cacheTimeSec?.let { (it * 1000.0).toLong() } ?: durBasedEndMs
                val rawEndMs = if (timeBasedEndMs >= curPos) timeBasedEndMs else durBasedEndMs
                val totalCacheEndMs = rawEndMs.coerceIn(curPos, curDur)
                val diskEnabled = activeDiskCacheEnabled
                val ranges = if (diskEnabled && curDur > 0L) {
                    val rawRanges = runCatching { instance.getPropertyString("demuxer-cache-state/seekable-ranges") }.getOrNull()
                    DiskPrefetchLogic.parseMpvSeekableRanges(rawRanges, curDur)
                } else emptyList()
                val ramBufMs = if (diskEnabled) minOf(totalCacheEndMs, curPos + 20_000L) else totalCacheEndMs
                val diskMs = if (diskEnabled) totalCacheEndMs else 0L
                val diskBytes = if (diskEnabled) {
                    instance.getPropertyDouble("demuxer-cache-state/fw-bytes")?.toLong()?.coerceAtLeast(0L) ?: 0L
                } else 0L
                // Only count this demuxer's forward cache, never unrelated files on disk.
                _state.update {
                    it.copy(
                        bufferedMs = ramBufMs,
                        diskCachedMs = diskMs,
                        diskCachedBytes = diskBytes,
                        diskCachedRanges = ranges,
                        diskCacheActive = diskEnabled
                    )
                }
            }

            val colorMatrixVal = getStr("video-params/colormatrix")
            val gammaVal = getStr("video-params/gamma")
            val src = _state.value.currentSource
            val srcMeta = "${src?.hdrTag.orEmpty()} ${src?.specLine.orEmpty()} ${src?.displayName.orEmpty()} ${src?.pathHint.orEmpty()}"
            val filteredGamma = if (baseFilterActive) getStr("video-out-params/gamma") else "-"
            val dvProfLabel = when {
                baseFilterActive && filteredGamma == "pq" -> "DV P$videoDvProfile → HDR10 (PQ)"
                baseFilterActive && filteredGamma == "hlg" -> "DV P$videoDvProfile → HLG"
                baseFilterActive -> "DV P$videoDvProfile · 基础层"
                (videoDvProfile == 7 || videoDvProfile == 8) && gammaVal == "pq" &&
                    colorMatrixVal == "bt.2020-ncl" -> "DV P$videoDvProfile · PQ 基础层"
                activeDvP5ToneMap || Regex("""(?i)(?:dvhe|dvh1)\.05|\b(?:dv|dovi|profile)[ ._-]*p?0?5\b""").containsMatchIn(srcMeta) -> "DV P5"
                Regex("""(?i)(?:dvhe|dvh1)\.07|\b(?:dv|dovi|profile)[ ._-]*p?0?7\b""").containsMatchIn(srcMeta) -> "DV P7"
                Regex("""(?i)(?:dvhe|dvh1)\.08|\b(?:dv|dovi|profile)[ ._-]*p?0?8\b""").containsMatchIn(srcMeta) -> "DV P8"
                colorMatrixVal == "dolbyvision" -> "DV"
                gammaVal == "pq" -> "HDR10 (PQ)"
                gammaVal == "hlg" -> "HLG"
                else -> "SDR"
            }

            val hwdecCur = getStr("hwdec-current")
            // A decoder may fall back after FILE_LOADED. Reconcile once per actual path change.
            if (fileLoadedForCurrentOpen && !isExecutingFallback && !verifyingColor &&
                (hwdecCur == "no" || hwdecCur.startsWith("mediacodec"))) {
                val actualSoftware = hwdecCur == "no"
                if (actualSoftware != colorPipelineSoftware) applyColorPipeline(instance, actualSoftware)
            }
            val config = _renderConfig.value
            val pixelFmt = getStr("video-params/pixelformat")
            val peak = getStr("video-params/sig-peak")
            // Some Android HEVC decoders discard the Dolby metadata and expose IPT as
            // 8-bit BT.2020 SDR. Retry via software once, never force a P5 matrix onto SDR.
            val suspicious = !verifiedNonDv && fileLoadedForCurrentOpen && !activeDvP5ToneMap && !isExecutingFallback &&
                src != null && !src.isIsoHint && !src.displayName.contains(".m2ts", true) &&
                hwdecCur == "mediacodec-copy" && pixelFmt == "nv12" && colorMatrixVal == "bt.2020-ncl" &&
                gammaVal == "bt.1886" && peak.toDoubleOrNull() == 0.0 &&
                (w >= 3000 || srcMeta.contains("Dolby Vision", true) || srcMeta.contains("DV", true))
            suspectCopyFrames = if (suspicious) suspectCopyFrames + 1 else 0
            if (suspectCopyFrames == 2 && _state.value.currentSource === src && instance === mpv) {
                activeDvP5ToneMap = true
                verifyingColor = true
                if (getStr("current-vo") != effectiveVoValue()) applyVoAfterSurfaceReady(instance)
                Log.w("PrismHUD", "MPV suspect missing DV metadata on NV12, retry software decode")
                instance.setPropertyString("hwdec", "no")
                applySoftwareDecodeBudget(instance, _state.value.speed, allowHeavyPipelineOpts = true, isSoftwareOverride = true)
                applyColorPipeline(instance)
                applyEnhancementPipeline(instance)
                return
            }
            if (verifyingColor && hwdecCur == "no" && pixelFmt != "nv12" && pixelFmt != "-" && colorMatrixVal != "-") {
                verifyingColor = false
                if (!colorMatrixVal.equals("dolbyvision", true)) {
                    verifiedNonDv = true
                    activeDvP5ToneMap = false
                    if (getStr("current-vo") != effectiveVoValue()) applyVoAfterSurfaceReady(instance)
                    instance.setPropertyString("hwdec", effectiveHwdecValue(config.hwdecMode))
                    applySoftwareDecodeBudget(instance, _state.value.speed, true, config.hwdecMode == HwdecMode.SOFTWARE)
                    applyColorPipeline(instance)
                    applyEnhancementPipeline(instance)
                    return
                }
            }
            val requestedInterp = config.mpvInterpolationMode != MpvInterpolationMode.OFF
            val requestedSr = config.mpvSuperResMode != MpvSuperResMode.OFF
            val soft = hwdecCur == "no" || activeDvP5ToneMap
            // Avoid toggling the decoder on speed gestures. Shed filters only after measured drops.
            val speed = _state.value.speed
            val dropped = getStr("frame-drop-count").toLongOrNull() ?: -1L
            val tick = android.os.SystemClock.elapsedRealtime()
            if (speed < 1.5f || !fileLoadedForCurrentOpen || !_state.value.isPlaying || soft ||
                (!requestedInterp && !requestedSr) || dropped < 0L) {
                lastDropCount = -1L
                if (speedLimited && speed < 1.5f) {
                    speedLimited = false
                    applyEnhancementPipeline(instance)
                }
            } else if (lastDropCount < 0L || dropped < lastDropCount || tick - dropWindowStart >= 2000L) {
                if (!speedLimited && lastDropCount >= 0L && dropped - lastDropCount >= 8L &&
                    tick - dropWindowStart in 2000L..4000L && instance === mpv && src === _state.value.currentSource) {
                    speedLimited = true
                    applyEnhancementPipeline(instance)
                }
                lastDropCount = dropped
                dropWindowStart = tick
            }
            lastDisplayRate = queryDisplayRefreshRate()
            val curVoStr = getStr("current-vo")
            val osdW = instance.getPropertyInt("osd-dimensions/w") ?: surfaceWidth
            val osdH = instance.getPropertyInt("osd-dimensions/h") ?: surfaceHeight
            val ml = instance.getPropertyInt("osd-dimensions/ml") ?: 0
            val mr = instance.getPropertyInt("osd-dimensions/mr") ?: 0
            val mt = instance.getPropertyInt("osd-dimensions/mt") ?: 0
            val mb = instance.getPropertyInt("osd-dimensions/mb") ?: 0
            val outW = (osdW - ml - mr).coerceAtLeast(0)
            val outH = (osdH - mt - mb).coerceAtLeast(0)
            val shaderProp = getStr("glsl-shaders")
            val srAssets = config.mpvSuperResMode.shaderAssets
            val loadedCount = srAssets.count { shaderProp.contains(it) }
            val srDiag = MpvEnhancementDiagLogic.evaluateSuperRes(
                mode = config.mpvSuperResMode,
                loadedCount = loadedCount,
                expectedCount = srAssets.size,
                currentVo = curVoStr,
                srcW = w,
                srcH = h,
                outW = outW,
                outH = outH,
                isSoft = soft,
                isSpeedLimited = speedLimited
            )
            val syncDiag = MpvEnhancementDiagLogic.formatSyncInterpDiag(
                mode = config.mpvInterpolationMode,
                isSoft = soft,
                isSpeedLimited = speedLimited,
                containerFps = containerRate,
                displayRate = lastDisplayRate,
                surfaceHintFps = lastSurfaceHintFps.coerceAtLeast(0f),
                actualInterp = getStr("interpolation"),
                actualSync = getStr("video-sync"),
                actualTscale = getStr("tscale"),
                actualFbo = getStr("fbo-format")
            )
            val enhancement = listOfNotNull(
                srDiag.summary.takeIf { requestedSr },
                syncDiag.takeIf { it.isNotBlank() }
            ).joinToString(" / ")
            val hwPixFmt = if (hwdecCur != "no" && hwdecCur != "-" && !hwdecCur.endsWith("-copy")) getStr("video-params/hw-pixelformat") else "-"
            val snap = DiagnosticsSnapshot(
                engineType = EngineType.MPV,
                voConfigured = getStr("vo"),
                currentVo = curVoStr,
                hwdecConfigured = getStr("hwdec"),
                hwdecCurrent = hwdecCur,
                videoCodec = getStr("video-codec"),
                width = w,
                height = h,
                pixelFormat = pixelFmt,
                hwPixelFormat = hwPixFmt,
                colormatrix = colorMatrixVal,
                primaries = getStr("video-params/primaries"),
                gamma = gammaVal,
                sigPeak = peak,
                toneMapping = getStr("tone-mapping"),
                targetColorspaceHint = getStr("target-colorspace-hint"),
                targetPeak = getStr("target-peak"),
                targetPrim = getStr("target-prim"),
                targetTrc = getStr("target-trc"),
                dvProfileLabel = dvProfLabel,
                dvP5Mapping = activeDvP5ToneMap,
                audioCodec = getStr("audio-codec-name"),
                audioChannels = getStr("audio-params/hr-channels"),
                compatSummary = activeCompatSummary,
                enhancementStatus = enhancement,
                superResStatus = srDiag.summary,
                superResActive = srDiag.isActive,
                superResWarning = srDiag.isWarning,
                syncInterpStatus = syncDiag,
                speedTargetFps = (containerRate ?: vfFps.toDoubleOrNull())?.takeIf { it > 0 && it.isFinite() }
                    ?.let { String.format(Locale.US, "%.2f", it * _state.value.speed) } ?: "-",
                estimatedVfFps = vfFps,
                containerFps = cFps,
                frameDropCount = getStr("frame-drop-count"),
                voDropFrameCount = getStr("decoder-frame-drop-count"),
                pausedForCache = pausedForCache,
                cacheBufferingState = getStr("cache-buffering-state"),
                demuxerCacheDuration = cacheDur,
                isBuffering = pausedForCache || _state.value.isBuffering
            )
            val paused = instance.getPropertyBoolean("pause")
            if (paused != null) {
                _state.update { it.copy(isPlaying = !paused) }
            }
            _diagnostics.value = snap

            val now = System.currentTimeMillis()
            if (now - lastHudLogMs >= 2000L) {
                val writePersist = (now / 4000L) != (lastHudLogMs / 4000L)
                lastHudLogMs = now
                val hudLine = "MPV | vo=${snap.currentVo}(cfg:${snap.voConfigured}) hwdec=${snap.hwdecCurrent}(cfg:${snap.hwdecConfigured}) " +
                    "codec=${snap.videoCodec} ${snap.width}x${snap.height} dv=${snap.dvProfileLabel} pix=${snap.pixelFormat}/${snap.hwPixelFormat} " +
                    "color=${snap.colormatrix}/${snap.primaries}/${snap.gamma} peak=${snap.sigPeak} " +
                    "tmap=${snap.toneMapping} hint=${snap.targetColorspaceHint} " +
                    "fps=${snap.estimatedVfFps}/${snap.containerFps} spd=${_state.value.speed} drop=${snap.frameDropCount}/dec:${snap.voDropFrameCount} " +
                    "buf=${snap.cacheBufferingState}%/${snap.demuxerCacheDuration}s pos=${_state.value.positionMs}/${_state.value.durationMs}ms " +
                    "a=${_state.value.audioTracks.size - 1} s=${_state.value.subtitleTracks.size - 1} target=${snap.speedTargetFps} enh=${snap.enhancementStatus}"
                Log.i("PrismHUD", hudLine)
                if (writePersist) PrismDiagLog.log("MPV-HUD", hudLine)
            }
        }
    }

    private fun disableEmbeddedSubtitleIfSelected() {
        val instance = mpv ?: return
        runCatching {
            val count = instance.getPropertyInt("track-list/count") ?: 0
            for (i in 0 until count) {
                if (instance.getPropertyString("track-list/$i/type") != "sub") continue
                val selected = instance.getPropertyBoolean("track-list/$i/selected") ?: false
                if (!selected) continue
                val isExternal = instance.getPropertyBoolean("track-list/$i/external") ?: false
                if (!isExternal) {
                    instance.setPropertyString("sid", "no")
                    addLog("info", "sub", "已关闭内封字幕轨，保留外挂字幕隔离")
                }
                return
            }
        }
    }

    private fun refreshTracks() {
        val instance = mpv ?: return
        runCatching {
            val count = instance.getPropertyInt("track-list/count") ?: 0
            val audio = mutableListOf(TrackInfo(id = "no", title = "关闭音轨", isOff = true))
            val subs = mutableListOf(TrackInfo(id = "no", title = "关闭字幕", isOff = true))
            var anyAudioSelected = false
            var anySubSelected = false

            for (i in 0 until count) {
                val type = instance.getPropertyString("track-list/$i/type").orEmpty()
                val id = instance.getPropertyInt("track-list/$i/id")?.toString() ?: continue
                val title = instance.getPropertyString("track-list/$i/title").orEmpty()
                val lang = instance.getPropertyString("track-list/$i/lang").orEmpty()
                val codec = instance.getPropertyString("track-list/$i/codec").orEmpty()
                val selected = instance.getPropertyBoolean("track-list/$i/selected") ?: false

                val display = buildString {
                    if (title.isNotBlank()) append(title)
                    else if (lang.isNotBlank()) append(lang.uppercase(Locale.US))
                    else append("Track #$id")
                    if (title.isNotBlank() && lang.isNotBlank()) append(" [$lang]")
                    if (codec.isNotBlank()) append(" ($codec)")
                }
                if (type == "sub" && !_renderConfig.value.enableEmbeddedSubtitles) {
                    val isExt = instance.getPropertyBoolean("track-list/$i/external") ?: false
                    if (!isExt) continue
                }
                when (type) {
                    "audio" -> {
                        if (selected) anyAudioSelected = true
                        audio.add(TrackInfo(id = id, title = display, rawTitle = title, language = lang, codec = codec, isSelected = selected))
                    }
                    "sub" -> {
                        if (selected) anySubSelected = true
                        subs.add(TrackInfo(id = id, title = display, rawTitle = title, language = lang, codec = codec, isSelected = selected))
                    }
                }
            }
            if (!anyAudioSelected) audio[0] = audio[0].copy(isSelected = true)
            if (!anySubSelected) subs[0] = subs[0].copy(isSelected = true)
            val newSubCodec = subs.firstOrNull { it.isSelected && !it.isOff }?.codec.orEmpty()
            val codecChanged = newSubCodec != selectedSubCodec
            selectedSubCodec = newSubCodec
            _state.update { it.copy(audioTracks = audio, subtitleTracks = subs) }
            if (codecChanged) syncSubtitleViewportProtection(instance)
        }
    }

    private fun resolveStrm(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val reader = BufferedReader(InputStreamReader(input))
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val trimmed = line?.trim().orEmpty()
                    if (trimmed.isNotEmpty() && !trimmed.startsWith("#")) {
                        addLog("info", "strm", "已解析 STRM 目标直链: $trimmed")
                        return@runCatching trimmed
                    }
                }
            }
            null
        }.getOrElse {
            addLog("warn", "strm", "解析 STRM 失败: ${it.message}")
            null
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else ""
            }.orEmpty()
        }.getOrDefault("")
    }

    private fun closeActivePfd() {
        runCatching { activePfd?.close() }
        activePfd = null
    }

    private fun applyAlphaToHexColor(hex: String, opacity: Float): String {
        val clean = hex.trim().removePrefix("#")
        val rgb = if (clean.length >= 6) clean.takeLast(6) else "FFFFFF"
        val alphaByte = (opacity.coerceIn(0.2f, 1.0f) * 255f).toInt().coerceIn(0, 255)
        return String.format(Locale.US, "#%02X%s", alphaByte, rgb)
    }

    private fun getStr(property: String): String {
        return runCatching {
            val v = mpv?.getPropertyString(property)
            if (v.isNullOrBlank()) "-" else v
        }.getOrDefault("-")
    }

    private fun addLog(level: String, prefix: String, text: String) {
        if (!PrismDiagLog.isEnabled && !level.equals("error", true) && !level.equals("fatal", true)) return
        val entry = EngineLogLine(level = level, prefix = prefix, text = text)
        val emitNow = level == "error" || level == "warn"
        var snapshot: List<EngineLogLine>? = null
        var needSchedule = false
        val now = System.currentTimeMillis()
        synchronized(logRing) {
            if (logRing.size >= 800) logRing.removeFirst()
            logRing.addLast(entry)
            if (emitNow || now - lastLogEmitMs >= 150L) {
                lastLogEmitMs = now
                logEmitScheduled = false
                snapshot = logRing.toList()
            } else if (!logEmitScheduled) {
                logEmitScheduled = true
                needSchedule = true
            }
        }
        val snap = snapshot
        if (snap != null) {
            _logs.value = snap
        } else if (needSchedule) {
            scope.launch {
                delay(150L)
                val delayed = synchronized(logRing) {
                    logEmitScheduled = false
                    lastLogEmitMs = System.currentTimeMillis()
                    logRing.toList()
                }
                _logs.value = delayed
            }
        }
    }
}

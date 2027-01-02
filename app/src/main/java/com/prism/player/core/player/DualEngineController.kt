package com.prism.player.core.player

import android.content.Context
import android.net.Uri
import android.util.Log
import android.view.Surface
import com.prism.player.core.disc.DiscKind
import com.prism.player.core.disc.HttpRangeSource
import com.prism.player.core.disc.IsoMagicProbe
import com.prism.player.core.disc.LocalIsoHttpProxy
import com.prism.player.core.disc.LocalPfdSource
import com.prism.player.core.disc.UdfDiscCache
import com.prism.player.core.disc.UdfIsoParser
import com.prism.player.core.network.CrossOriginAuthStrippingInterceptor
import com.prism.player.core.network.PrismHttp
import com.prism.player.core.network.redactSensitiveUrl
import com.prism.player.core.settings.EnginePreference
import com.prism.player.core.settings.IsoPlayMode
import com.prism.player.core.settings.PrismSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

@OptIn(ExperimentalCoroutinesApi::class)
class DualEngineController(screenPixelCount: () -> Int = { 1920 * 1080 }) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val mpvEngine = MpvPlaybackEngine()
    val media3Engine = Media3PlaybackEngine(screenPixelCount)

    private val _activeEngineType = MutableStateFlow(EngineType.MEDIA3)
    val activeEngineType: StateFlow<EngineType> = _activeEngineType.asStateFlow()

    @Volatile
    private var currentOpenAllowsAutoFallback: Boolean = false
    @Volatile
    private var autoFallbackAttemptedForUri: String? = null

    data class TrackTransfer(val uri: String, val target: EngineType, val audio: TrackInfo?, val subtitle: TrackInfo?)
    var trackTransfer: TrackTransfer? = null
        private set

    fun consumeTrackTransfer(uri: String, target: EngineType, isAudio: Boolean) {
        val cur = trackTransfer ?: return
        if (cur.uri != uri || cur.target != target) return
        val updated = if (isAudio) cur.copy(audio = null) else cur.copy(subtitle = null)
        trackTransfer = if (updated.audio == null && updated.subtitle == null) null else updated
    }

    private val _selection = MutableStateFlow(EnginePreference.AUTO)
    val selection = _selection.asStateFlow()

    private fun setSelection(pref: EnginePreference) {
        currentOpenAllowsAutoFallback = pref == EnginePreference.AUTO
        media3Engine.setAutoFallbackAllowed(currentOpenAllowsAutoFallback)
        autoFallbackAttemptedForUri = null
        _selection.value = pref
    }

    private val _recentItems = MutableStateFlow<List<RecentPlaybackItem>>(emptyList())
    val recentItems: StateFlow<List<RecentPlaybackItem>> = _recentItems.asStateFlow()

    private var appContext: Context? = null
    private var attachedSurface: Surface? = null
    private var surfaceWidth: Int = 0
    private var surfaceHeight: Int = 0

    // Active UDF Blu-ray ISO virtual HTTP bridge (if playing a true Blu-ray .iso)
    private var activeIsoProxy: LocalIsoHttpProxy? = null
    // Session-only, exact server/item/version; never cache a signed URL or a whole series.
    private data class P5Key(val server: String, val item: String, val version: String, val policy: DolbyOutputPolicy)
    private val rejectedP5 = linkedSetOf<P5Key>()
    private fun p5Key(source: MediaSource): P5Key? {
        val server = source.serverId?.takeIf { it.isNotBlank() } ?: return null
        val item = source.mediaItemId?.takeIf { it.isNotBlank() } ?: return null
        val version = source.mediaSourceId?.takeIf { it.isNotBlank() } ?: return null
        return P5Key(server, item, version, media3Engine.renderConfig.value.dolbyOutputPolicy)
    }
    fun knownP5Rejection(source: MediaSource): Boolean = p5Key(source)?.let { it in rejectedP5 } == true
    private var pendingStartMs = 0L
    private var pendingPaused = false
    private var activeOriginalSource: MediaSource? = null
    private var activeEffectiveSource: MediaSource? = null
    private var openJob: Job? = null
    private val openSessionSeq = AtomicLong(0L)
    @Volatile
    private var currentIsoPlayMode: IsoPlayMode = IsoPlayMode.AUTO_PROXY
    private var lastAppliedSettings: PrismSettings = PrismSettings()
    @Volatile
    private var sessionEnhancementScopeKey: String? = null
    @Volatile
    private var sessionSuperResOverride: MpvSuperResMode? = null
    @Volatile
    private var sessionInterpolationOverride: MpvInterpolationMode? = null

    fun setSessionSuperResMode(mode: MpvSuperResMode) {
        sessionEnhancementScopeKey = PlaybackContentIdentityLogic.seriesScopeKey(
            activeOriginalSource ?: state.value.currentSource
        )
        sessionSuperResOverride = mode
        applyEffectiveRenderConfig()
    }

    fun setSessionInterpolationMode(mode: MpvInterpolationMode) {
        sessionEnhancementScopeKey = PlaybackContentIdentityLogic.seriesScopeKey(
            activeOriginalSource ?: state.value.currentSource
        )
        sessionInterpolationOverride = mode
        applyEffectiveRenderConfig()
    }

    fun clearSessionEnhancements() {
        sessionEnhancementScopeKey = null
        sessionSuperResOverride = null
        sessionInterpolationOverride = null
        applyEffectiveRenderConfig()
    }

    // 跨域 302 重定向自动剥离 Authorization（保留系统 DNS / Happy Eyeballs，不引入 Ipv4FirstDns）
    private val stripAuthCrossOriginInterceptor = CrossOriginAuthStrippingInterceptor()

    private val isoHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .addNetworkInterceptor(stripAuthCrossOriginInterceptor)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    // 起播前 64KB Range 魔数探测专用：复用共享连接池并缩短超时至 5s/5s/11s，避免单次抖动阻塞 12s+
    private val isoProbeClient: OkHttpClient by lazy {
        PrismHttp.builder()
            .addNetworkInterceptor(stripAuthCrossOriginInterceptor)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(11, TimeUnit.SECONDS)
            .build()
    }

    private val activeEngineFlow: StateFlow<PlaybackEngine> =
        _activeEngineType.flatMapLatest { type ->
            MutableStateFlow(engineFor(type))
        }.stateIn(scope, SharingStarted.Eagerly, media3Engine)

    init {
        scope.launch {
            media3Engine.dropFallback.collect { uri ->
                if (currentOpenAllowsAutoFallback && _activeEngineType.value == EngineType.MEDIA3 &&
                    uri == activeEffectiveSource?.uri && autoFallbackAttemptedForUri != uri &&
                    media3Engine.state.value.isPlaying) {
                    autoFallbackAttemptedForUri = uri
                    PrismDiagLog.log("DUAL", "ExoPlayer sustained video drops for 3 windows; switching to MPV")
                    switchEngine(EngineType.MPV)
                }
            }
        }
        // 智能双核：Media3 报容器/编码不支持时自动无缝回退至 libmpv 续播
        scope.launch {
            media3Engine.state.collect { st ->
                val err = st.errorMessage
                val uri = st.currentSource?.uri
                if (_activeEngineType.value == EngineType.MEDIA3 &&
                    currentOpenAllowsAutoFallback &&
                    !err.isNullOrBlank() &&
                    uri != null && uri == activeEffectiveSource?.uri &&
                    autoFallbackAttemptedForUri != uri
                ) {
                    val isAuthOrNotFound = err.contains("[HTTP_AUTH_FAILED]", true) ||
                        err.contains("[CDN_EXPIRED]", true) ||
                        err.contains("[IDENTITY_MISMATCH]", true) ||
                        err.contains("401", true) ||
                        err.contains("403", true) ||
                        err.contains("404", true) ||
                        err.contains("410", true) ||
                        err.contains("HTTP_STATUS_CODE", true) ||
                        err.contains("IO_BAD_HTTP_STATUS", true) ||
                        err.contains("IO_NETWORK_CONNECTION", true)
                    val isIsoLoopbackError = activeIsoProxy != null && uri.startsWith("http://127.0.0.1:")
                    val isFallbackable = !isAuthOrNotFound && (
                        isIsoLoopbackError ||
                            err.contains("CONTAINER_UNSUPPORTED", true) ||
                            err.contains("UnrecognizedInputFormat", true) ||
                            err.contains("DECOD", true) ||
                            err.contains("VIDEO_FRAME_PROCESS", true) ||
                            err.contains("RENDERER", true) ||
                            err.contains("PARSING", true) ||
                            err.contains("AUDIO_TRACK", true) ||
                            err.contains("DV_P5_UNSUPPORTED", true) ||
                            err.contains("Source error", true)
                        )
                    if (!isFallbackable) {
                        Log.w("PrismHUD", "[DUAL-CORE] Media3 非格式/解码错误($err)，不盲切 libmpv")
                        PrismDiagLog.log("DUAL", "no fallback err=$err")
                        return@collect
                    }
                    autoFallbackAttemptedForUri = uri
                    val orig = activeOriginalSource ?: st.currentSource
                    val needsIsoRetry = activeIsoProxy == null &&
                        (err.contains("CONTAINER_UNSUPPORTED", true) ||
                            err.contains("UnrecognizedInputFormat", true) ||
                            err.contains("Source error", true))
                    val fbMsg = "[DUAL-CORE] Media3 错误触发切换 libmpv (isoLoopback=$isIsoLoopbackError reprobeIso=$needsIsoRetry): $err"
                    Log.w("PrismHUD", fbMsg)
                    PrismDiagLog.log("DUAL", fbMsg)
                    if (needsIsoRetry) {
                        switchEngineWithIsoReprobe(orig, st.positionMs)
                    } else {
                        switchEngine(EngineType.MPV)
                    }
                }
            }
        }
        // 智能双核：Media3 判定为 DV Profile 5 且无原生硬解时，立即停播并无缝切至 libmpv 一次（保留位置与暂停态）
        scope.launch {
            media3Engine.dvP5FallbackEvent.collect { req ->
                if (req != null &&
                    _activeEngineType.value == EngineType.MEDIA3 &&
                    (currentOpenAllowsAutoFallback || media3Engine.renderConfig.value.dolbyOutputPolicy != DolbyOutputPolicy.NATIVE_ONLY) &&
                    req.uri == activeEffectiveSource?.uri
                ) {
                    if (!req.reason.startsWith("DV_P5_RPU_MISSING")) activeOriginalSource?.let { p5Key(it) }?.let { key ->
                        if (rejectedP5.size >= 32) rejectedP5.remove(rejectedP5.first())
                        rejectedP5.add(key)
                    }
                    autoFallbackAttemptedForUri = req.uri
                    Log.w("PrismHUD", "[DUAL-CORE] ${req.reason} → libmpv (pos=${req.positionMs}ms, paused=${req.wasPaused})")
                    switchEngine(
                        target = EngineType.MPV,
                        overridePosMs = req.positionMs,
                        overridePaused = req.wasPaused,
                        forceDvP5ToneMap = true
                    )
                }
            }
        }
        // 智能双核：Media3 STATE_READY 后无可用音频解码器/音频输出异常时，静默无缝切至 libmpv 续播（防有画无声）
        scope.launch {
            media3Engine.unsupportedAudioFallback.collect { fallbackUri ->
                if (fallbackUri != null &&
                    _activeEngineType.value == EngineType.MEDIA3 &&
                    currentOpenAllowsAutoFallback &&
                    fallbackUri == activeEffectiveSource?.uri &&
                    autoFallbackAttemptedForUri != fallbackUri
                ) {
                    autoFallbackAttemptedForUri = fallbackUri
                    Log.w("PrismHUD", "[DUAL-CORE] Media3 音轨无可用解码器/输出异常，静默无缝切至 libmpv 续播")
                    switchEngine(EngineType.MPV)
                }
            }
        }
    }

    val state: StateFlow<PlaybackState> = activeEngineFlow
        .flatMapLatest { it.state }
        .stateIn(scope, SharingStarted.Eagerly, PlaybackState())

    val diagnostics: StateFlow<DiagnosticsSnapshot> = activeEngineFlow
        .flatMapLatest { it.diagnostics }
        .stateIn(scope, SharingStarted.Eagerly, DiagnosticsSnapshot())

    val logs: StateFlow<List<EngineLogLine>> = activeEngineFlow
        .flatMapLatest { it.logs }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val renderConfig: StateFlow<PlaybackRenderConfig> = activeEngineFlow
        .flatMapLatest { it.renderConfig }
        .stateIn(scope, SharingStarted.Eagerly, PlaybackRenderConfig())

    val mpvCapabilities: StateFlow<EngineCapabilities> = mpvEngine.capabilities

    fun activeEngine(): PlaybackEngine = engineFor(_activeEngineType.value)

    fun currentOriginalSource(): MediaSource? = activeOriginalSource ?: state.value.currentSource

    private fun engineFor(type: EngineType): PlaybackEngine = when (type) {
        EngineType.MPV -> mpvEngine
        EngineType.MEDIA3 -> media3Engine
    }

    fun initialize(context: Context) {
        appContext = context.applicationContext
        mpvEngine.initialize(context.applicationContext)
    }

    fun attachSurface(surface: Surface, width: Int, height: Int) {
        attachedSurface = surface
        surfaceWidth = width
        surfaceHeight = height
        activeEngine().attachSurface(surface, width, height)
    }

    fun resizeSurface(width: Int, height: Int) {
        surfaceWidth = width
        surfaceHeight = height
        activeEngine().resizeSurface(width, height)
    }

    fun detachSurface() {
        recordCurrentProgress()
        attachedSurface = null
        activeEngine().detachSurface()
    }

    private var activeStartup: PlaybackStartup? = null

    private fun measureAttempt(engine: EngineType) {
        val attempt = activeStartup?.begin(engine)
        if (engine == EngineType.MEDIA3) media3Engine.startup = attempt else mpvEngine.startup = attempt
    }

    fun open(
        source: MediaSource,
        engineType: EngineType = _activeEngineType.value,
        startPositionMs: Long = 0L,
        autoFallbackToMpv: Boolean = false,
        startPaused: Boolean = false,
        startup: PlaybackStartup = PlaybackStartup(if (source.isLocalUri) "本地打开" else "直接打开")
    ) {
        val ctx = appContext ?: return
        if (activeStartup !== startup) activeStartup?.cancel()
        activeStartup = startup
        // 整次播放（包括中途切核）使用打开片源时的字幕渲染方式。
        media3Engine.sessionAssRenderMode = lastAppliedSettings.assRenderMode
        setSelection(if (autoFallbackToMpv) EnginePreference.AUTO
            else if (engineType == EngineType.MPV) EnginePreference.MPV else EnginePreference.MEDIA3)
        trackTransfer = null
        activeEffectiveSource = null
        val prevEngine = activeEngine()
        if (engineType != _activeEngineType.value) {
            recordCurrentProgress()
            prevEngine.stop()
            prevEngine.detachSurface()
            _activeEngineType.value = engineType
            val next = engineFor(engineType)
            next.initialize(ctx)
            attachedSurface?.let { next.attachSurface(it, surfaceWidth, surfaceHeight) }
        } else {
            prevEngine.initialize(ctx)
        }

        pendingStartMs = startPositionMs
        pendingPaused = startPaused
        activeOriginalSource = source
        val newScope = PlaybackContentIdentityLogic.seriesScopeKey(source)
        if (sessionEnhancementScopeKey != null && newScope != null && sessionEnhancementScopeKey != newScope) {
            sessionSuperResOverride = null
            sessionInterpolationOverride = null
        }
        sessionEnhancementScopeKey = newScope
        applyEffectiveRenderConfig()
        val sessionId = openSessionSeq.incrementAndGet()
        openJob?.cancel()
        stopIsoProxy()

        // ISO 双重识别：① 元数据线索（Container / Path / isIsoHint）；② 0x8000 魔数 Range 探测。
        // v0.12.0：若容器/后缀明确为常规 mkv/mp4/mov/hls 等非光盘格式，跳过串行探测，避免拖慢 Emby/Jellyfin 秒开！
        val isoMode = currentIsoPlayMode
        val discKind = IsoMagicProbe.detectDiscKind(
            container = source.containerHint,
            path = source.pathHint,
            name = source.displayName,
            fallbackPath = source.uri
        )
        val nonBdIsoDisc = discKind == DiscKind.DVD_ISO ||
            discKind == DiscKind.BDMV_FOLDER ||
            discKind == DiscKind.DVD_FOLDER
        val metadataLooksIso = !nonBdIsoDisc && IsoMagicProbe.looksLikeDiscByMetadata(
            isIsoHint = source.isIsoHint,
            displayName = source.displayName,
            uri = source.uri,
            containerHint = source.containerHint,
            pathHint = source.pathHint
        )
        val definitelyNonDisc = nonBdIsoDisc || (!metadataLooksIso && IsoMagicProbe.isDefinitelyNonDiscContainer(
            containerHint = source.containerHint,
            pathHint = source.pathHint,
            displayName = source.displayName,
            uri = source.uri
        ))

        openJob = scope.launch {
            val sourceKey = udfSourceKey(source)
            val knownDiscFromCache = isoMode != IsoPlayMode.DIRECT_PASSTHROUGH &&
                !nonBdIsoDisc &&
                !metadataLooksIso &&
                !definitelyNonDisc &&
                UdfDiscCache.hasSourcePrefix(ctx, sourceKey)
            val shouldProbe = isoMode != IsoPlayMode.DIRECT_PASSTHROUGH &&
                !nonBdIsoDisc &&
                !metadataLooksIso &&
                !knownDiscFromCache &&
                !definitelyNonDisc
            val magicHit = when {
                isoMode == IsoPlayMode.DIRECT_PASSTHROUGH -> false
                metadataLooksIso -> true
                knownDiscFromCache -> true
                shouldProbe -> probeIsoMagic(source)
                else -> false
            }
            if (openSessionSeq.get() != sessionId || !isActive) return@launch
            if (isoMode != IsoPlayMode.DIRECT_PASSTHROUGH && (metadataLooksIso || knownDiscFromCache || magicHit)) {
                val detectReason = when {
                    metadataLooksIso -> "元数据 Container/Path"
                    knownDiscFromCache -> "UDF 持久化缓存"
                    else -> "0x8000 魔数 CD001/UDF"
                }
                Log.i(
                    "PrismHUD",
                    "[ISO-DETECT] 命中蓝光镜像（$detectReason）: ${source.displayName}"
                )
                // 蓝光 ISO / m2ts 原盘：优先尝试 UDF 代理；Media3 走 188B /stream.ts，非 BDAV 192B 或直通失败自动回退 libmpv
                val initialPreferTs = _activeEngineType.value == EngineType.MEDIA3
                val resolvedPair = tryResolveUdfIso(
                    ctx,
                    source,
                    sessionId,
                    preferTs = initialPreferTs,
                    knownFromCache = knownDiscFromCache
                )
                if (openSessionSeq.get() != sessionId || !isActive) {
                    resolvedPair?.second?.stop()
                    return@launch
                }
                val canMedia3PlayResolved = resolvedPair != null &&
                    resolvedPair.second.supportsTsStream &&
                    resolvedPair.second.clipCount == 1
                val effectiveEngine = if (_activeEngineType.value == EngineType.MEDIA3 &&
                    !canMedia3PlayResolved &&
                    currentOpenAllowsAutoFallback
                ) {
                    activeEngine().stop()
                    activeEngine().detachSurface()
                    _activeEngineType.value = EngineType.MPV
                    mpvEngine.initialize(ctx)
                    attachedSurface?.let { mpvEngine.attachSurface(it, surfaceWidth, surfaceHeight) }
                    Log.i("PrismHUD", "[DUAL-CORE] 蓝光原盘多 clip / 非 BDAV-192 或 UDF 解析失败，自动无缝切换 libmpv")
                    EngineType.MPV
                } else {
                    engineType
                }
                val targetSource = if (resolvedPair != null) {
                    val proxy = resolvedPair.second
                    activeIsoProxy = proxy
                    val finalUrl = if (effectiveEngine == EngineType.MEDIA3 && proxy.supportsTsStream && proxy.clipCount == 1) {
                        media3Engine.setActiveIsoSeekIndex(proxy.tsStreamUrl, proxy.clpiSeekIndex)
                        proxy.tsStreamUrl
                    } else {
                        media3Engine.setActiveIsoSeekIndex(null, null)
                        proxy.streamUrl
                    }
                    resolvedPair.first.copy(uri = finalUrl)
                } else {
                    media3Engine.setActiveIsoSeekIndex(null, null)
                    source
                }
                activeEffectiveSource = targetSource
                measureAttempt(effectiveEngine)
                activeEngine().open(targetSource, startPositionMs, startPaused)
                upsertRecent(source, startPositionMs, 0L, effectiveEngine)
            } else {
                media3Engine.setActiveIsoSeekIndex(null, null)
                activeEffectiveSource = source
                measureAttempt(engineType)
                if (engineType == EngineType.MPV && knownP5Rejection(source)) {
                    mpvEngine.openForDvP5ToneMap(source, startPositionMs, startPaused)
                } else activeEngine().open(source, startPositionMs, startPaused)
                upsertRecent(source, startPositionMs, 0L, engineType)
            }
        }
    }

    /** 起播前轻量探测：HTTP Range 偏移 0x8000 起 64KB 是否包含 CD001 / BEA01 / NSR02 / NSR03。 */
    private suspend fun probeIsoMagic(source: MediaSource): Boolean {
        val ctx = appContext ?: return false
        return runCatching {
            when {
                source.isLocalUri || source.uri.startsWith("content://") || source.uri.startsWith("file://") ->
                    IsoMagicProbe.probeLocal(ctx, source.uri)
                source.uri.startsWith("http://", ignoreCase = true) || source.uri.startsWith("https://", ignoreCase = true) -> {
                    val headers = buildMap {
                        put("User-Agent", source.userAgent.ifBlank { PRISM_DEFAULT_USER_AGENT })
                        if (source.authorization.isNotBlank()) put("Authorization", source.authorization)
                    }
                    IsoMagicProbe.probeRemote(isoProbeClient, source.entryUri.ifBlank { source.uri }, headers)
                }
                else -> false
            }
        }.getOrElse { err ->
            if (err is CancellationException) throw err
            false
        }
    }

    private fun udfSourceKey(source: MediaSource): String =
        if (!source.serverId.isNullOrBlank() && !source.mediaItemId.isNullOrBlank()) {
            val msId = source.mediaSourceId?.takeIf { it.isNotBlank() }
            if (msId != null) "${source.serverId}|${source.mediaItemId}|$msId"
            else "${source.serverId}|${source.mediaItemId}"
        } else {
            source.entryUri.ifBlank { source.uri }.substringBefore('?')
        }

    private fun legacyUdfSourceKey(source: MediaSource): String? =
        if (!source.serverId.isNullOrBlank() &&
            !source.mediaItemId.isNullOrBlank() &&
            !source.mediaSourceId.isNullOrBlank()
        ) {
            "${source.serverId}|${source.mediaItemId}"
        } else {
            null
        }

    private suspend fun tryResolveUdfIso(
        ctx: Context,
        source: MediaSource,
        sessionId: Long,
        preferTs: Boolean = false,
        knownFromCache: Boolean = false
    ): Pair<MediaSource, LocalIsoHttpProxy>? =
        withContext(Dispatchers.IO) {
            var randomSource: com.prism.player.core.disc.RandomAccessSource? = null
            var proxy: LocalIsoHttpProxy? = null
            try {
                randomSource = if (source.isLocalUri) {
                    val pfd = ctx.contentResolver.openFileDescriptor(Uri.parse(source.uri), "r")
                        ?: return@withContext null
                    LocalPfdSource(pfd)
                } else {
                    val headers = buildMap {
                        put("User-Agent", source.userAgent.ifBlank { PRISM_DEFAULT_USER_AGENT })
                        if (source.authorization.isNotBlank()) put("Authorization", source.authorization)
                    }
                    HttpRangeSource(isoHttpClient, source.entryUri.ifBlank { source.uri }, headers)
                }

                if (openSessionSeq.get() != sessionId || !isActive) {
                    randomSource.close()
                    return@withContext null
                }

                val sourceKey = udfSourceKey(source)
                val cacheKey = "$sourceKey|${randomSource.totalSize}"
                val cachedEntry = UdfDiscCache.get(ctx, cacheKey) ?: run {
                    // Size-matched legacy key migration avoids colliding with different-sized MKV versions
                    val legacyKey = legacyUdfSourceKey(source)?.let { "$it|${randomSource.totalSize}" }
                    legacyKey?.let { UdfDiscCache.get(ctx, it) }?.also { migrated ->
                        if (migrated.clpiChecked) {
                            UdfDiscCache.put(ctx, cacheKey, migrated)
                        }
                    }
                }
                val entry = when {
                    cachedEntry != null && cachedEntry.clpiChecked -> {
                        Log.i(
                            "PrismHUD",
                            "[ISO-BRIDGE] 命中持久化 UDF 缓存，跳过目录遍历秒开: ${cachedEntry.name} (clpi=${cachedEntry.clpiSeekIndex?.size ?: 0}pts)"
                        )
                        cachedEntry
                    }
                    cachedEntry != null -> {
                        Log.i("PrismHUD", "[ISO-CLPI] 检测到旧版 UDF 缓存缺少 CLPI 标记，执行一次性升级解析: ${cachedEntry.name}")
                        val parsed = UdfIsoParser.probeAndResolveMainM2ts(randomSource)
                        if (parsed != null) {
                            UdfDiscCache.put(ctx, cacheKey, parsed)
                            parsed
                        } else {
                            cachedEntry
                        }
                    }
                    else -> {
                        val parsed = UdfIsoParser.probeAndResolveMainM2ts(randomSource)
                        if (parsed != null) {
                            UdfDiscCache.put(ctx, cacheKey, parsed)
                        } else if (knownFromCache) {
                            UdfDiscCache.removeBySourcePrefix(ctx, sourceKey)
                        }
                        parsed
                    }
                }
                if (entry == null || openSessionSeq.get() != sessionId || !isActive) {
                    randomSource.close()
                    return@withContext null
                }

                proxy = LocalIsoHttpProxy(randomSource, entry)
                val localUrl = proxy.start()
                if (openSessionSeq.get() != sessionId || !isActive) {
                    proxy.stop()
                    return@withContext null
                }
                val mappedUrl = if (preferTs && proxy.supportsTsStream && proxy.clipCount == 1) proxy.tsStreamUrl else localUrl
                Log.i(
                    "PrismHUD",
                    "[ISO-BRIDGE] 已将真蓝光 ${source.displayName} 映射至本地虚拟流 $mappedUrl (${entry.name}, bdav192=${proxy.supportsTsStream})"
                )
                val mappedSource = source.copy(
                    uri = mappedUrl,
                    entryUri = source.entryUri.ifBlank { source.uri },
                    displayName = "${source.displayName} [${entry.name}]",
                    isLocalUri = false,
                    authorization = ""
                )
                mappedSource to proxy
            } catch (err: CancellationException) {
                if (proxy != null) proxy.stop() else randomSource?.close()
                throw err
            } catch (err: Throwable) {
                if (proxy != null) proxy.stop() else randomSource?.close()
                Log.w("PrismHUD", "[ISO-BRIDGE] 桥接失败，回退直开: ${err.message}")
                null
            }
        }

    /** Media3 报容器不支持且未挂载 ISO 代理时，切至 libmpv 前先补跑一次 ISO 魔数探测与 UDF 桥接。 */
    private fun switchEngineWithIsoReprobe(origSource: MediaSource, resumePosMs: Long) {
        val ctx = appContext ?: return
        recordCurrentProgress()
        media3Engine.stop()
        media3Engine.detachSurface()

        _activeEngineType.value = EngineType.MPV
        mpvEngine.initialize(ctx)
        attachedSurface?.let { mpvEngine.attachSurface(it, surfaceWidth, surfaceHeight) }

        val sessionId = openSessionSeq.incrementAndGet()
        openJob?.cancel()
        stopIsoProxy()
        openJob = scope.launch {
            val knownFromCache = UdfDiscCache.hasSourcePrefix(ctx, udfSourceKey(origSource))
            val magicHit = IsoMagicProbe.looksLikeDiscByMetadata(
                isIsoHint = origSource.isIsoHint,
                displayName = origSource.displayName,
                uri = origSource.uri,
                containerHint = origSource.containerHint,
                pathHint = origSource.pathHint
            ) || knownFromCache || probeIsoMagic(origSource)
            if (openSessionSeq.get() != sessionId || !isActive) return@launch
            val target = if (magicHit) {
                Log.i("PrismHUD", "[DUAL-CORE] 回退补探命中蓝光原盘 ISO，启动 UDF 代理: ${origSource.displayName}")
                val resolvedPair = tryResolveUdfIso(ctx, origSource, sessionId, knownFromCache = knownFromCache)
                if (openSessionSeq.get() != sessionId || !isActive) {
                    resolvedPair?.second?.stop()
                    return@launch
                }
                if (resolvedPair != null) {
                    activeIsoProxy = resolvedPair.second
                    resolvedPair.first
                } else origSource
            } else {
                origSource
            }
            activeEffectiveSource = target
            measureAttempt(EngineType.MPV)
            mpvEngine.open(target, resumePosMs)
            upsertRecent(origSource, resumePosMs, 0L, EngineType.MPV)
        }
    }

    fun switchEngine(
        target: EngineType,
        overridePosMs: Long? = null,
        overridePaused: Boolean? = null,
        forceDvP5ToneMap: Boolean = false
    ) {
        if (target == _activeEngineType.value) return
        val ctx = appContext ?: return
        openSessionSeq.incrementAndGet()
        openJob?.cancel()
        openJob = null
        val prev = activeEngine()
        val prevState = prev.state.value
        val currentEffective = activeEffectiveSource ?: prevState.currentSource
        val protectP5 = forceDvP5ToneMap ||
            activeOriginalSource?.let(::knownP5Rejection) == true ||
            prevState.errorMessage?.contains("DV_P5_UNSUPPORTED") == true ||
            prev.diagnostics.value.dvProfileLabel.contains("P5", ignoreCase = true)
        val resumePos = overridePosMs ?: prev.currentExactPositionMs()
        val wasPaused = overridePaused ?: prev.isEffectivelyPaused()
        val resumeSpeed = prevState.speed
        val resumeAudioDelay = prevState.audioDelaySec
        val resumeSubDelay = prevState.subDelaySec

        val proxyAlive = activeIsoProxy?.takeIf { it.isAlive }
        val isLocalProxyUrl = currentEffective?.uri?.startsWith("http://127.0.0.1:") == true
        // Never reuse a stopped/dead local loopback ISO proxy URL — reopen cleanly from original entry source.
        if (isLocalProxyUrl && proxyAlive == null) {
            val orig = activeOriginalSource ?: currentEffective
            if (orig != null) {
                Log.w("PrismHUD", "[ISO-BRIDGE] 检测到本地代理已失效，改从原始入口重新创建并切换至 ${target.shortLabel}")
                open(orig, target, resumePos, currentOpenAllowsAutoFallback, wasPaused)
                return
            }
        }
        val targetEffective = when {
            isLocalProxyUrl && proxyAlive != null && currentEffective != null -> {
                val nextUrl = if (target == EngineType.MEDIA3 && proxyAlive.supportsTsStream && proxyAlive.clipCount == 1) {
                    media3Engine.setActiveIsoSeekIndex(proxyAlive.tsStreamUrl, proxyAlive.clpiSeekIndex)
                    proxyAlive.tsStreamUrl
                } else {
                    media3Engine.setActiveIsoSeekIndex(null, null)
                    proxyAlive.streamUrl
                }
                currentEffective.copy(uri = nextUrl)
            }
            !isLocalProxyUrl && currentEffective != null -> {
                media3Engine.setActiveIsoSeekIndex(null, null)
                val resolvedUrl = prev.activeResolvedUrl()
                if (!resolvedUrl.isNullOrBlank() && resolvedUrl != currentEffective.uri) {
                    currentEffective.copy(
                        uri = resolvedUrl,
                        entryUri = currentEffective.entryUri.ifBlank { currentEffective.uri }
                    )
                } else {
                    currentEffective
                }
            }
            else -> {
                media3Engine.setActiveIsoSeekIndex(null, null)
                currentEffective
            }
        }
        activeEffectiveSource = targetEffective

        recordCurrentProgress()
        val selAudio = prevState.audioTracks.firstOrNull { it.isSelected }
        val selSub = prevState.subtitleTracks.firstOrNull { it.isSelected }
        trackTransfer = targetEffective?.let { source ->
            TrackTransfer(source.uri, target, selAudio, selSub)
        }
        Log.i(
            "PrismHUD",
            "[DUAL-CORE] 切核 ${_activeEngineType.value.shortLabel} -> ${target.shortLabel} " +
                "pos=${resumePos}ms paused=$wasPaused speed=$resumeSpeed aDelay=$resumeAudioDelay sDelay=$resumeSubDelay " +
                "audio=${selAudio?.language}/${selAudio?.rawTitle} sub=${selSub?.language}/${selSub?.rawTitle}"
        )
        PrismDiagLog.log("DUAL", "switch ${_activeEngineType.value.shortLabel}->${target.shortLabel} pos=${resumePos}ms uri=${redactSensitiveUrl(targetEffective?.uri.orEmpty())}")
        prev.stop()
        prev.detachSurface()

        _activeEngineType.value = target
        val next = engineFor(target)
        next.initialize(ctx)
        attachedSurface?.let { next.attachSurface(it, surfaceWidth, surfaceHeight) }

        if (targetEffective != null) {
            // Set tuning BEFORE open() so async open() applies speed/delays atomically without zeroing them.
            measureAttempt(target)
            next.setPendingTransferTuning(resumeSpeed, resumeAudioDelay, resumeSubDelay)
            if (target == EngineType.MPV && protectP5) {
                mpvEngine.openForDvP5ToneMap(targetEffective, resumePos, wasPaused)
            } else {
                next.open(targetEffective, resumePos, wasPaused)
            }
            upsertRecent(activeOriginalSource ?: targetEffective, resumePos, prevState.durationMs, target)
        }
    }

    fun applyEnginePreference(pref: EnginePreference) {
        setSelection(pref)
        val src = activeOriginalSource
        if (src == null) {
            val target = if (pref == EnginePreference.MPV) EngineType.MPV else EngineType.MEDIA3
            if (_activeEngineType.value != target) {
                activeEngine().detachSurface()
                _activeEngineType.value = target
                appContext?.let { activeEngine().initialize(it) }
                attachedSurface?.let { activeEngine().attachSurface(it, surfaceWidth, surfaceHeight) }
            }
            return
        }
        if (pref == EnginePreference.MEDIA3) p5Key(src)?.let { rejectedP5.remove(it) }
        val target = resolveTargetEngine(src, pref)
        if (target != _activeEngineType.value) {
            if (activeEffectiveSource == null && openJob?.isActive == true) {
                open(src, target, pendingStartMs, currentOpenAllowsAutoFallback, pendingPaused)
            } else {
                switchEngine(target)
            }
        } else if (pref == EnginePreference.AUTO &&
            activeEngine().state.value.errorMessage != null) {
            open(src, target, activeEngine().state.value.positionMs, true)
        }
    }

    /** 诊断重试专用：总是销毁可能失效的本地代理并从稳定原始入口重新打开。 */
    fun retryWithEngine(target: EngineType, resumePosMs: Long = state.value.positionMs, hwdec: HwdecMode? = null) {
        val orig = currentOriginalSource() ?: return
        if (target == EngineType.MPV && hwdec != null) {
            mpvEngine.updateRenderConfig(mpvEngine.renderConfig.value.copy(hwdecMode = hwdec))
        }
        val p5 = target == EngineType.MPV && (activeEngine().state.value.errorMessage?.contains("DV_P5_UNSUPPORTED") == true ||
            (_activeEngineType.value == EngineType.MPV && mpvEngine.diagnostics.value.dvP5Mapping))
        open(
            source = if (p5) orig.copy(hdrTag = "DV P5") else orig,
            engineType = target,
            startPositionMs = resumePosMs.coerceAtLeast(0L),
            autoFallbackToMpv = false
        )
    }

    /** 退出播放页时彻底停止当前播放引擎与 ISO 代理，防止后台残留抢占带宽与解码器。 */
    fun stopPlayback(clearSessionEnhancements: Boolean = true, clearDiskCache: Boolean = true) {
        activeStartup?.cancel()
        activeStartup = null
        openSessionSeq.incrementAndGet()
        openJob?.cancel()
        openJob = null
        recordCurrentProgress()
        currentOpenAllowsAutoFallback = false
        media3Engine.setAutoFallbackAllowed(false)
        media3Engine.stop()
        mpvEngine.stop()
        val ctxForClear = appContext
        if (clearDiskCache && ctxForClear != null && PlaybackDiskCache.rootCacheDir(ctxForClear).exists()) {
            val clearGen = PlaybackDiskCache.markSessionActive()
            CoroutineScope(Dispatchers.IO).launch {
                PlaybackDiskCache.clearAllIfUnchanged(ctxForClear, clearGen)
            }
        }
        activeOriginalSource = null
        trackTransfer = null
        activeEffectiveSource = null
        stopIsoProxy()
        if (clearSessionEnhancements) {
            clearSessionEnhancements()
        }
    }

    fun play() = activeEngine().play()
    fun pause() {
        media3Engine.pause()
        mpvEngine.pause()
        recordCurrentProgress()
    }
    fun togglePlayPause() = activeEngine().togglePlayPause()
    fun seekTo(positionMs: Long) = activeEngine().seekTo(positionMs)
    fun setSpeed(speed: Float) = activeEngine().setSpeed(speed)
    fun selectAudioTrack(trackId: String) = activeEngine().selectAudioTrack(trackId)
    fun selectSubtitleTrack(trackId: String) = activeEngine().selectSubtitleTrack(trackId)
    fun addExternalSubtitle(context: Context, uriOrPath: String) {
        activeEngine().addExternalSubtitle(context, uriOrPath)
    }
    fun setAudioDelay(seconds: Double) = activeEngine().setAudioDelay(seconds)
    fun setSubtitleDelay(seconds: Double) = activeEngine().setSubtitleDelay(seconds)
    fun setSubtitleScale(scale: Double) = activeEngine().setSubtitleScale(scale)
    fun setSubtitlePos(pos: Int) = activeEngine().setSubtitlePos(pos)
    fun setNativeZoom(factor: Float) = activeEngine().setNativeZoom(factor)
    fun setVideoScaleMode(mode: VideoScaleMode) = activeEngine().setVideoScaleMode(mode)
    fun setVideoTransform(rotationDeg: Int, mirrorX: Boolean) = activeEngine().setVideoTransform(rotationDeg, mirrorX)
    fun updateRenderConfig(config: PlaybackRenderConfig) {
        mpvEngine.updateRenderConfig(config)
        media3Engine.updateRenderConfig(config.copy(
            toneMappingMode = ToneMappingMode.OFF,
            mpvSuperResMode = MpvSuperResMode.OFF,
            mpvInterpolationMode = MpvInterpolationMode.OFF,
            voPreset = VoPreset.DEFAULT, hwdecMode = HwdecMode.MEDIACODEC_DIRECT
        ))
    }
    fun clearLogs() = activeEngine().clearLogs()

    fun clearDeviceCompatRules(recoverVo: Boolean = true, recoverHwdec: Boolean = true) {
        mpvEngine.clearDeviceCompatRulesForManualRecovery(recoverVo = recoverVo, recoverHwdec = recoverHwdec)
    }

    fun applySettings(settings: PrismSettings) {
        lastAppliedSettings = settings
        currentIsoPlayMode = settings.isoPlayMode
        mpvEngine.setDeviceCompatRules(settings.mpvDeviceCompatRules)
        applyEffectiveRenderConfig()
    }

    private fun applyEffectiveRenderConfig() {
        val settings = lastAppliedSettings
        val tm = settings.toneMappingAlgorithm
        val effectiveSr = sessionSuperResOverride ?: settings.mpvSuperResMode
        val effectiveInterp = sessionInterpolationOverride ?: settings.mpvInterpolationMode
        val needsTemporalInterp = false
        val needsGpuCopy = MpvShaderAndInterpLogic.requiresGpuCopyPipeline(
            toneMappingOff = tm == ToneMappingMode.OFF,
            superResOff = effectiveSr == MpvSuperResMode.OFF,
            interpolationOff = !needsTemporalInterp
        )
        // On Android gpu-next may accept Anime4K paths yet fail to compile MAINPRESUB_texOff.
        // Use mpv's gpu shader path for Anime4K. The engine still prioritizes gpu-next for P5.
        val useAnime4k = effectiveSr != MpvSuperResMode.OFF &&
            settings.mpvHwdecMode != HwdecMode.SOFTWARE
        val vo = if (needsGpuCopy && !useAnime4k) VoPreset.GPU_NEXT else VoPreset.DEFAULT
        val hwdec = if (needsGpuCopy && settings.mpvHwdecMode != HwdecMode.SOFTWARE) {
            HwdecMode.MEDIACODEC_COPY
        } else {
            settings.mpvHwdecMode
        }
        val ctx = appContext
        if (settings.diskCacheEnabled && ctx != null) {
            PlaybackDiskCache.warmExoCacheAsync(ctx, settings.diskCacheMaxMb)
        }
        updateRenderConfig(
            PlaybackRenderConfig(
                voPreset = vo,
                hwdecMode = hwdec,
                p5Fast = settings.p5Fast,
                dolbyOutputPolicy = settings.dolbyOutputPolicy,
                exoDvToneMapMode = settings.exoDvToneMapMode,
                mpvPreferHdrBase = settings.mpvPreferHdrBase,
                toneMappingMode = tm,
                mpvSuperResMode = effectiveSr,
                mpvInterpolationMode = effectiveInterp,
                audioDownmixStereo = settings.audioDownmixStereo,
                bufferSizeMb = settings.bufferSizeMb,
                maxBufferDurationSec = settings.maxBufferDurationSec,
                diskCacheEnabled = settings.diskCacheEnabled,
                diskCacheWifiOnly = settings.diskCacheWifiOnly,
                diskCacheMaxMb = settings.diskCacheMaxMb,
                instantStartEnabled = settings.instantStartEnabled,
                resumeSeekMode = settings.resumeSeekMode,
                preferredAudioLang = settings.preferredAudioLang,
                preferredSubLang = settings.preferredSubLang,
                subFontScale = settings.subFontScale.toDouble(),
                fitBitmapSubs = settings.fitBitmapSubs,
                subAssOverride = settings.subAssOverride,
                enableExternalSubtitles = settings.enableExternalSubtitles,
                enableEmbeddedSubtitles = settings.enableEmbeddedSubtitles,
                subTextColorHex = settings.subTextColorHex,
                subBgColorHex = settings.subBgColorHex,
                subBorderSize = settings.subBorderSize,
                subOpacity = settings.subOpacity,
                subBottomMargin = settings.subBottomMargin,
                subTopMargin = settings.subTopMargin,
                subAvoidControls = settings.subAvoidControls,
                isoPlayModeName = settings.isoPlayMode.name
            )
        )
    }

    fun resolveTargetEngine(source: MediaSource, pref: EnginePreference): EngineType = when (pref) {
        EnginePreference.MPV -> EngineType.MPV
        EnginePreference.MEDIA3 -> EngineType.MEDIA3
        EnginePreference.AUTO -> {
            val discKind = IsoMagicProbe.detectDiscKind(
                container = source.containerHint,
                path = source.pathHint,
                name = source.displayName,
                fallbackPath = source.uri
            )
            if (discKind == DiscKind.DVD_ISO) return EngineType.MPV
            val isDiscOrM2ts = IsoMagicProbe.looksLikeDiscByMetadata(
                isIsoHint = source.isIsoHint,
                displayName = source.displayName,
                uri = source.uri,
                containerHint = source.containerHint,
                pathHint = source.pathHint
            ) || source.uri.contains(".m2ts", ignoreCase = true) ||
                source.pathHint.contains(".m2ts", ignoreCase = true)
            // Explicit disc passthrough requires MPV. Otherwise let Exo actually try the selected stream.
            if (isDiscOrM2ts && currentIsoPlayMode == IsoPlayMode.DIRECT_PASSTHROUGH) EngineType.MPV
            else EngineType.MEDIA3
        }
    }

    fun currentExactPositionMs(): Long = activeEngine().currentExactPositionMs()

    fun recordCurrentProgress() {
        val st = activeEngine().state.value
        val src = activeOriginalSource ?: st.currentSource ?: return
        upsertRecent(src, st.positionMs, st.durationMs, _activeEngineType.value)
    }

    private fun upsertRecent(
        source: MediaSource,
        positionMs: Long,
        durationMs: Long,
        engineType: EngineType
    ) {
        _recentItems.update { list ->
            val filtered = list.filterNot { it.source.uri == source.uri }
            (listOf(
                RecentPlaybackItem(
                    source = source,
                    lastPositionMs = positionMs.coerceAtLeast(0L),
                    durationMs = durationMs.coerceAtLeast(0L),
                    engineType = engineType
                )
            ) + filtered).take(20)
        }
    }

    private fun stopIsoProxy() {
        media3Engine.setActiveIsoSeekIndex(null, null)
        activeIsoProxy?.stop()
        activeIsoProxy = null
    }

    fun release() {
        openJob?.cancel()
        openJob = null
        stopIsoProxy()
        mpvEngine.release()
        media3Engine.release()
        val ctxForClear = appContext
        if (ctxForClear != null) {
            val clearGen = PlaybackDiskCache.markSessionActive()
            CoroutineScope(Dispatchers.IO).launch {
                PlaybackDiskCache.clearAllIfUnchanged(ctxForClear, clearGen)
            }
        }
        scope.cancel()
    }
}

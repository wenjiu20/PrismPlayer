package com.prism.player

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.util.lerp
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.prism.player.core.player.AssSurfaceSizeLogic
import com.prism.player.core.player.DualEngineController
import com.prism.player.core.player.EngineType
import com.prism.player.core.player.HwdecMode
import com.prism.player.core.player.MediaSource
import com.prism.player.core.player.PlaybackStartup
import com.prism.player.core.player.PlaybackRenderConfig
import com.prism.player.core.player.RecentPlaybackItem
import com.prism.player.core.player.ToneMappingMode
import com.prism.player.core.player.VoPreset
import com.prism.player.core.server.AggregatedServerSource
import com.prism.player.core.server.MediaItem
import com.prism.player.core.server.MediaServerConfig
import com.prism.player.core.server.MediaServerStore
import com.prism.player.core.server.MediaVersionOption
import com.prism.player.core.settings.PlayerOrientation
import com.prism.player.core.settings.PrismBackupManager
import com.prism.player.core.settings.PrismPreferences
import com.prism.player.core.settings.SeriesTrackPrefs
import com.prism.player.core.settings.WatchHistoryStore
import com.prism.player.ui.components.ContainerTransformStackItem
import com.prism.player.ui.components.HorizontalPushHost
import com.prism.player.ui.components.LiquidGlassSurface
import com.prism.player.ui.components.PlaybackFlight
import com.prism.player.ui.components.PlaybackFrameCapturer
import com.prism.player.ui.components.PlaybackSourceAnchor
import com.prism.player.ui.components.PlaybackTransition
import com.prism.player.ui.components.PlaybackTransitionPhase
import com.prism.player.ui.components.PlayerTransitionPhase
import com.prism.player.ui.components.PlayerTransitionState
import com.prism.player.ui.components.PosterOriginBounds
import com.prism.player.ui.components.PrismBottomDock
import com.prism.player.ui.components.glassSource
import com.prism.player.ui.components.PrismTab
import com.prism.player.ui.theme.rememberPrismAdaptiveInfo
import com.prism.player.ui.components.freezeWhenHidden
import com.prism.player.ui.components.isValidPlaybackAnchor
import com.prism.player.ui.screens.ContinueWatchingBrowseScreen
import com.prism.player.ui.screens.ContinueWatchingScreen
import com.prism.player.ui.screens.EpisodeListScreen
import com.prism.player.ui.screens.LibraryBrowseScreen
import com.prism.player.core.download.DownloadTask
import com.prism.player.core.download.PrismDownloadManager
import com.prism.player.ui.screens.DownloadsScreen
import com.prism.player.ui.screens.MediaDetailScreen
import com.prism.player.ui.screens.MediaLibraryScreen
import com.prism.player.ui.screens.PlayerScreen
import com.prism.player.ui.screens.ResourceLibraryScreen
import com.prism.player.ui.screens.SettingsCategory
import com.prism.player.ui.screens.SettingsScreen
import com.prism.player.ui.theme.AppThemeMode
import com.prism.player.ui.theme.PrismColors
import com.prism.player.ui.theme.PrismTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

// Only transitions, PiP and the queue need playback changes at the app level.
private data class PlaybackShellState(
    val currentSource: MediaSource?,
    val isPlaying: Boolean,
    val firstFrameRendered: Boolean,
    val videoWidth: Int,
    val videoHeight: Int
)

private fun resolvePlayerOrientation(pref: PlayerOrientation): Int = when (pref) {
    PlayerOrientation.SENSOR_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    PlayerOrientation.AUTO_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
    PlayerOrientation.FOLLOW_SYSTEM -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
    PlayerOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
}

data class LaunchPlayRequest(
    val id: Long = System.nanoTime(),
    val url: String,
    val title: String,
    val engineType: EngineType,
    val renderConfig: PlaybackRenderConfig
)

class MainActivity : ComponentActivity() {
    private val _launchRequest = MutableStateFlow<LaunchPlayRequest?>(null)
    private val launchRequest: StateFlow<LaunchPlayRequest?> = _launchRequest

    private val _isInPipMode = MutableStateFlow(false)
    private val isInPipMode: StateFlow<Boolean> = _isInPipMode

    var canAutoEnterPip: Boolean = false
    var allowBackgroundAudio: Boolean = false
    var activePauseCallback: (() -> Unit)? = null
    var videoAspectRatio: Rational = Rational(16, 9)

    lateinit var homeLaunch: com.prism.player.ui.screens.HomeLaunch
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        homeLaunch = com.prism.player.ui.screens.HomeLaunch(savedInstanceState != null)
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            splashScreen.setOnExitAnimationListener { splash ->
                splash.remove()
                homeLaunch.onSplashRemoved()
            }
        } else {
            homeLaunch.onSplashRemoved()
        }
        PrismDownloadManager.init(applicationContext)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        if (savedInstanceState == null) handlePlayIntent(intent)
        setContent {
            val prefs = remember { PrismPreferences(applicationContext) }
            val settings by prefs.settings.collectAsStateWithLifecycle()
            LaunchedEffect(settings.diagnosticLoggingEnabled) {
                com.prism.player.core.player.PrismDiagLog.setEnabled(settings.diagnosticLoggingEnabled)
                com.prism.player.core.player.StartupHistory.setEnabled(settings.diagnosticLoggingEnabled)
            }
            val isDark = when (settings.themeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
                    navigationBarStyle = if (isDark) SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    else SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                )
                onDispose {}
            }
            PrismTheme(themeMode = settings.themeMode, visualStyle = settings.visualStyle) {
                androidx.compose.runtime.CompositionLocalProvider(
                    com.prism.player.ui.screens.LocalPosterSettings provides settings,
                    com.prism.player.ui.theme.LocalTabletModeEnabled provides
                        com.prism.player.ui.theme.rememberTabletModeEnabled(settings.tabletMode),
                    com.prism.player.ui.theme.LocalAmbientOptions provides com.prism.player.ui.theme.AmbientOptions(
                        settings.ambientMode, settings.ambientFade / 100f, settings.ambientBlur
                    ),
                    com.prism.player.ui.components.LocalGlassOptions provides com.prism.player.ui.components.GlassOptions(
                        settings.enableLiquidGlass, settings.glassLight / 100f, settings.glassBlur, settings.glassLens / 100f, settings.controlBlur
                    )
                ) {
                PrismApp(
                    activity = this,
                    prefs = prefs,
                    launchRequestFlow = launchRequest,
                    pipModeFlow = isInPipMode,
                    onConsumeLaunchRequest = { _launchRequest.value = null }
                )
                }
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (canAutoEnterPip) {
            enterPrismPip()
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isInPictureInPictureMode && !allowBackgroundAudio && !isChangingConfigurations) {
            activePauseCallback?.invoke()
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        _isInPipMode.value = isInPictureInPictureMode
    }

    fun restoreSystemBrightness() {
        val win = window ?: return
        val attrs = win.attributes
        attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        win.attributes = attrs
    }

    fun enterPrismPip() {
        if (!packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            Toast.makeText(this, "当前设备不支持画中画模式", Toast.LENGTH_SHORT).show()
            return
        }
        val pipAllowed = runCatching {
            val appOps = getSystemService(android.content.Context.APP_OPS_SERVICE) as? android.app.AppOpsManager
            if (appOps != null) {
                @Suppress("DEPRECATION")
                val mode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    appOps.unsafeCheckOpNoThrow(
                        android.app.AppOpsManager.OPSTR_PICTURE_IN_PICTURE,
                        android.os.Process.myUid(),
                        packageName
                    )
                } else {
                    appOps.checkOpNoThrow(
                        android.app.AppOpsManager.OPSTR_PICTURE_IN_PICTURE,
                        android.os.Process.myUid(),
                        packageName
                    )
                }
                mode == android.app.AppOpsManager.MODE_ALLOWED || mode == android.app.AppOpsManager.MODE_DEFAULT
            } else true
        }.getOrDefault(true)

        if (!pipAllowed) {
            Toast.makeText(this, "请先开启「棱镜」的画中画权限", Toast.LENGTH_SHORT).show()
            runCatching {
                startActivity(
                    Intent("android.settings.PICTURE_IN_PICTURE_SETTINGS", android.net.Uri.parse("package:$packageName"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.onFailure {
                runCatching {
                    startActivity(
                        Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
            return
        }

        runCatching {
            val ratioFloat = if (videoAspectRatio.denominator > 0) {
                (videoAspectRatio.numerator.toFloat() / videoAspectRatio.denominator.toFloat()).coerceIn(0.45f, 2.35f)
            } else 16f / 9f
            val safeRatio = Rational((ratioFloat * 1000f).toInt().coerceAtLeast(450), 1000)
            val builder = PictureInPictureParams.Builder()
                .setAspectRatio(safeRatio)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                builder.setSeamlessResizeEnabled(true)
            }
            val params = builder.build()
            setPictureInPictureParams(params)
            val entered = enterPictureInPictureMode(params)
            if (!entered) {
                Toast.makeText(this, "系统未允许进入画中画，请在系统设置中检查画中画权限", Toast.LENGTH_SHORT).show()
            }
        }.onFailure {
            Toast.makeText(this, "画中画启动失败: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePlayIntent(intent)
    }

    private fun handlePlayIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            if (uri.scheme != "content" || intent.type?.startsWith("video/") != true) return
            if (checkUriPermission(uri, android.os.Process.myPid(), android.os.Process.myUid(),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "请从文件管理器授权读取视频", Toast.LENGTH_SHORT).show()
                return
            }
            _launchRequest.value = LaunchPlayRequest(url = uri.toString(), title = "本地视频",
                engineType = EngineType.MEDIA3, renderConfig = PlaybackRenderConfig())
            return
        }
        val url = intent?.getStringExtra("play_url")?.trim().orEmpty()
        if (url.isEmpty()) return
        val title = intent?.getStringExtra("play_title")?.trim()
            .takeUnless { it.isNullOrBlank() }
            ?: url.substringAfterLast('/').substringBefore('?').ifBlank { url }
        val engine = when (intent?.getStringExtra("play_engine")?.lowercase()) {
            "media3", "exo" -> EngineType.MEDIA3
            else -> EngineType.MPV
        }
        val vo = when (intent?.getStringExtra("play_vo")?.lowercase()) {
            "gpu-next", "gpunext" -> VoPreset.GPU_NEXT
            else -> VoPreset.DEFAULT
        }
        val hwdec = when (intent?.getStringExtra("play_hwdec")?.lowercase()) {
            "auto-safe", "auto" -> HwdecMode.AUTO
            "mediacodec", "direct", "hw" -> HwdecMode.MEDIACODEC_DIRECT
            "no", "sw", "software" -> HwdecMode.SOFTWARE
            "mediacodec-copy", "copy", "hw+" -> HwdecMode.MEDIACODEC_COPY
            else -> HwdecMode.MEDIACODEC_DIRECT
        }
        val tm = when (intent?.getStringExtra("play_tonemap")?.lowercase()) {
            "bt2446a", "bt.2446a" -> ToneMappingMode.BT2446A
            "spline" -> ToneMappingMode.SPLINE
            else -> ToneMappingMode.OFF
        }
        _launchRequest.value = LaunchPlayRequest(
            url = url,
            title = title,
            engineType = engine,
            renderConfig = PlaybackRenderConfig(
                voPreset = vo,
                hwdecMode = hwdec,
                toneMappingMode = tm,
                audioDownmixStereo = true
            )
        )
    }
}

@Composable
private fun PrismApp(
    activity: MainActivity,
    prefs: PrismPreferences,
    launchRequestFlow: StateFlow<LaunchPlayRequest?>,
    pipModeFlow: StateFlow<Boolean>,
    onConsumeLaunchRequest: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by prefs.settings.collectAsStateWithLifecycle()
    val inPipMode by pipModeFlow.collectAsStateWithLifecycle()

    val controller = remember(activity) {
        DualEngineController {
            // 取播放窗口所在屏幕的当前模式，分屏和画中画不改变屏幕像素上限。
            val mode = activity.window.decorView.display?.mode
            val metrics = activity.resources.displayMetrics
            AssSurfaceSizeLogic.renderPixelLimit(
                mode?.physicalWidth ?: metrics.widthPixels,
                mode?.physicalHeight ?: metrics.heightPixels
            )
        }
    }
    val frameCapturer = remember { PlaybackFrameCapturer() }
    val serverStore = remember { MediaServerStore(activity.applicationContext) }
    val trackPrefs = remember { SeriesTrackPrefs(activity.applicationContext) }
    val watchHistoryStore = remember { WatchHistoryStore(activity.applicationContext) }
    var activePlayingItem by remember { mutableStateOf<MediaItem?>(null) }
    var stopReportedForCurrentSession by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        controller.mpvEngine.onDeviceCompatRulesChanged = { rules ->
            prefs.update { it.copy(mpvDeviceCompatRules = rules) }
        }
        controller.initialize(activity.applicationContext)
        controller.applySettings(settings)
        onDispose {
            controller.mpvEngine.onDeviceCompatRulesChanged = null
            if (!stopReportedForCurrentSession) {
                val src = controller.currentOriginalSource()
                if (src != null) {
                    val st = controller.state.value
                    val posMs = controller.currentExactPositionMs().takeIf { it > 0L } ?: st.positionMs
                    val eps = serverStore.detailEntries.value.lastOrNull()?.episodes.orEmpty()
                    val curItem = activePlayingItem
                    val nextHint = if (curItem != null) {
                        val idx = eps.indexOfFirst { it.id == curItem.id }
                        if (idx >= 0 && idx + 1 < eps.size) eps[idx + 1] else null
                    } else null
                    serverStore.reportPlaybackStoppedAndRefresh(
                        source = src,
                        itemHint = curItem,
                        nextEpisodeHint = nextHint,
                        positionMs = posMs,
                        durationMs = st.durationMs
                    )
                    stopReportedForCurrentSession = true
                }
            }
            controller.release()
            serverStore.release()
        }
    }

    LaunchedEffect(
        settings.audioDownmixStereo,
        settings.mpvHwdecMode,
        settings.dolbyOutputPolicy,
        settings.exoDvToneMapMode,
        settings.mpvSuperResMode,
        settings.mpvInterpolationMode,
        settings.mpvPreferHdrBase,
        settings.toneMappingAlgorithm,
        settings.p5Fast,
        settings.bufferSizeMb,
        settings.maxBufferDurationSec,
        settings.diskCacheEnabled,
        settings.diskCacheWifiOnly,
        settings.diskCacheMaxMb,
        settings.instantStartEnabled,
        settings.resumeSeekMode,
        settings.preferredAudioLang,
        settings.preferredSubLang,
        settings.subFontScale,
        settings.fitBitmapSubs,
        settings.assRenderMode,
        settings.subAssOverride,
        settings.enableExternalSubtitles,
        settings.enableEmbeddedSubtitles,
        settings.subTextColorHex,
        settings.subBgColorHex,
        settings.subBorderSize,
        settings.subOpacity,
        settings.subBottomMargin,
        settings.isoPlayMode
    ) {
        controller.applySettings(settings)
    }

    val pendingRequest by launchRequestFlow.collectAsStateWithLifecycle()
    val playback = controller.state.collectAsStateWithLifecycle()
    val state by remember(playback) {
        derivedStateOf {
            with(playback.value) {
                PlaybackShellState(currentSource, isPlaying, firstFrameRendered, videoWidth, videoHeight)
            }
        }
    }
    val renderConfig by controller.renderConfig.collectAsStateWithLifecycle()
    val activeEngineType by controller.activeEngineType.collectAsStateWithLifecycle()
    val capabilities by controller.mpvCapabilities.collectAsStateWithLifecycle()
    val recentItems by controller.recentItems.collectAsStateWithLifecycle()

    val servers by serverStore.servers.collectAsStateWithLifecycle()
    val activeServer by serverStore.activeServer.collectAsStateWithLifecycle()
    val libraryShelves by serverStore.libraryShelves.collectAsStateWithLifecycle()
    val removeResume: (MediaItem) -> Unit = { target ->
        scope.launch { Toast.makeText(context, serverStore.removeResume(target), Toast.LENGTH_LONG).show() }
    }
    val serverResumeItems by serverStore.resumeItems.collectAsStateWithLifecycle()
    val serverNextUpItems by serverStore.nextUpItems.collectAsStateWithLifecycle()
    val serverHeroItems by serverStore.heroItems.collectAsStateWithLifecycle()
    val heroLastRefreshElapsedMs by serverStore.heroLastRefreshElapsedMs.collectAsStateWithLifecycle()
    val watchStats by watchHistoryStore.stats.collectAsStateWithLifecycle()

    val browseView by serverStore.browseView.collectAsStateWithLifecycle()
    val browseItems by serverStore.browseItems.collectAsStateWithLifecycle()
    val browseTotalCount by serverStore.browseTotalCount.collectAsStateWithLifecycle()
    val browseCurrentPage by serverStore.browseCurrentPage.collectAsStateWithLifecycle()
    val isBrowseLoadingMore by serverStore.isBrowseLoadingMore.collectAsStateWithLifecycle()
    val browseScrollResetNonce by serverStore.browseScrollResetNonce.collectAsStateWithLifecycle()
    val browseSort by serverStore.browseSort.collectAsStateWithLifecycle()
    val browseSortOrder by serverStore.browseSortOrder.collectAsStateWithLifecycle()
    val browseQuery by serverStore.browseQuery.collectAsStateWithLifecycle()
    val isBrowseLoading by serverStore.isBrowseLoading.collectAsStateWithLifecycle()

    val detailEntries by serverStore.detailEntries.collectAsStateWithLifecycle()
    val detailEpisodes by serverStore.detailEpisodes.collectAsStateWithLifecycle()
    var episodePick by remember { mutableStateOf<Triple<String, Int, String?>?>(null) }
    var episodeListTarget by remember { mutableStateOf<Pair<String, Int>?>(null) }
    LaunchedEffect(detailEntries) {
        val targetId = episodeListTarget?.first
        if (targetId != null && detailEntries.none { it.entryId == targetId }) {
            episodeListTarget = null
        }
    }

    val isServerLoading by serverStore.isLoading.collectAsStateWithLifecycle()
    val serverStatusMessage by serverStore.statusMessage.collectAsStateWithLifecycle()

    val adaptiveInfo = rememberPrismAdaptiveInfo()
    var selectedTab by remember { mutableStateOf(PrismTab.LIBRARY) }
    var settingsSubPageOpen by remember { mutableStateOf(false) }
    var openAddServer by remember { mutableStateOf(false) }
    var resourceEditorOpen by remember { mutableStateOf(false) }
    var pendingSettingsCategory by remember { mutableStateOf<SettingsCategory?>(null) }
    var inPlayerScreen by remember { mutableStateOf(false) }
    if (inPlayerScreen) {
        LaunchedEffect(controller) {
            com.prism.player.core.player.SystemPlaybackSession(activity, controller).runUntilClosed()
        }
    }
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val currentInPlayer by androidx.compose.runtime.rememberUpdatedState(inPlayerScreen)
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME && !currentInPlayer) {
                serverStore.syncActiveServerOnForeground()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var activeFlight by remember { mutableStateOf<PlaybackFlight?>(null) }
    // 顶层转场状态机：phase / sourceBounds / coverUrl / exitFrameBitmap，由 PlaybackTransition 实时上报。
    var playerTransition by remember { mutableStateOf(PlayerTransitionState()) }
    var continueWatchingOpen by remember { mutableStateOf(false) }
    var resolvePlayJob by remember { mutableStateOf<Job?>(null) }
    var pendingOpenAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var rootWindowSize by remember { mutableStateOf(IntSize.Zero) }
    var isResolvingPlaySource by remember { mutableStateOf(false) }
    val isPlayerOrTransitionActive = inPlayerScreen || activeFlight != null
    LaunchedEffect(isPlayerOrTransitionActive) {
        if (!isPlayerOrTransitionActive) {
            activity.restoreSystemBrightness()
        }
    }
    val hideUnderlyingPages = activeFlight?.hideUnderlying ?: inPlayerScreen
    // 首页轮播 Hero 海报正在由详情转场飞行层接管时，首页那张原海报停止绘制，避免双层叠加与残影。
    // 点击进详情的第一帧就同步隐藏（不等动画回调），由飞行层用点击时同一 Painter 原地接管。
    val topHeroDetailEntry = detailEntries.lastOrNull { it.sourceBounds?.isFullBleedHero == true }
    var heroFallbackExitEntryId by remember { mutableStateOf<String?>(null) }
    val heroPosterVisible = !(topHeroDetailEntry != null &&
        topHeroDetailEntry.sourceBounds?.heroPainter != null &&
        heroFallbackExitEntryId != topHeroDetailEntry.entryId)
    var activePlayerVersionId by remember { mutableStateOf<String?>(null) }
    var activePlayerLogoUrl by remember { mutableStateOf<String?>(null) }

    // Playback owns its queue even when Home/History launches without a detail entry.
    val queueClient = remember { com.prism.player.core.server.MediaServerClient() }
    val playingSource = state.currentSource
    val queueServer = servers.firstOrNull { it.id == playingSource?.serverId }
    val queueId = playingSource?.mediaItemId
    val hint = activePlayingItem?.takeIf { it.id == queueId && it.serverId == queueServer?.id }
    val seriesKey = playingSource?.seriesId?.takeIf { it.isNotBlank() } ?: hint?.seriesId
    var playbackQueue by remember(queueServer?.id, seriesKey) { mutableStateOf(emptyList<MediaItem>()) }
    var queueLoading by remember { mutableStateOf(false) }
    val currentQueue = remember(playbackQueue, queueId, queueServer?.id, detailEpisodes) {
        playbackQueue.takeIf { eps -> eps.any { it.id == queueId } }
            ?: detailEpisodes.takeIf { eps -> eps.any { it.id == queueId && it.serverId == queueServer?.id } }
                .orEmpty().filterNot { it.isMissingEpisode }
    }
    LaunchedEffect(inPlayerScreen, queueServer, queueId, seriesKey) {
        queueLoading = false
        if (!inPlayerScreen || playingSource == null || queueServer == null || queueId.isNullOrBlank() ||
            playingSource.isLocalUri || playbackQueue.any { it.id == queueId }) return@LaunchedEffect
        if (hint?.type.equals("Movie", true)) return@LaunchedEffect
        queueLoading = true
        try {
            val current = hint?.takeIf { !it.seriesId.isNullOrBlank() }
                ?: if (seriesKey.isNullOrBlank()) queueClient.fetchItemDetail(queueServer, queueId) else null
            val series = seriesKey ?: current?.seriesId ?: return@LaunchedEffect
            val episodes = queueClient.fetchEpisodes(queueServer, series).filterNot { it.isMissingEpisode }
            val season = episodes.firstOrNull { it.id == queueId }?.seasonNumber ?: current?.seasonNumber ?: playingSource.seasonNumber
            playbackQueue = episodes.filter { season == null || it.seasonNumber == season }
        } finally {
            queueLoading = false
        }
    }

    fun resolveNextEpisodeHint(current: MediaItem?): MediaItem? {
        if (current == null) return null
        val eps = currentQueue
        val idx = eps.indexOfFirst { it.id == current.id }
        return if (idx >= 0 && idx + 1 < eps.size) eps[idx + 1] else null
    }

    fun reportStopForCurrentPlayback() {
        if (stopReportedForCurrentSession) return
        val src = controller.currentOriginalSource() ?: return
        stopReportedForCurrentSession = true
        val posMs = controller.currentExactPositionMs().takeIf { it > 0L } ?: controller.state.value.positionMs
        val durMs = controller.state.value.durationMs
        serverStore.reportPlaybackStoppedAndRefresh(
            source = src,
            itemHint = activePlayingItem,
            nextEpisodeHint = resolveNextEpisodeHint(activePlayingItem),
            positionMs = posMs,
            durationMs = durMs
        )
    }
    var activePlayerLogoTag by remember { mutableStateOf<String?>(null) }
    var activePlayerLogoItemId by remember { mutableStateOf<String?>(null) }
    var showSearchDialog by remember { mutableStateOf(false) }
    val checkUpdate = com.prism.player.ui.screens.rememberReleaseCheck(
        visible = !isPlayerOrTransitionActive && detailEntries.isEmpty() && !inPipMode,
        auto = !showSearchDialog
    )
    var showDownloadsScreen by remember { mutableStateOf(false) }
    val enqueueDownloadItem: (MediaItem, MediaServerConfig?, String?) -> Unit = { item, explicitServer, preferredMsId ->
        scope.launch {
            when (val res = serverStore.resolveDownloadSource(item, explicitServer, preferredMsId)) {
                is com.prism.player.core.server.DownloadResolveResult.Allowed -> {
                    val (_, added) = PrismDownloadManager.enqueue(item, res.source)
                    Toast.makeText(context, if (added) "已加入离线下载" else "已在下载列表", Toast.LENGTH_SHORT).show()
                }
                is com.prism.player.core.server.DownloadResolveResult.Denied -> {
                    Toast.makeText(context, res.reason, Toast.LENGTH_SHORT).show()
                }
                is com.prism.player.core.server.DownloadResolveResult.Failed -> {
                    Toast.makeText(context, res.reason, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val playDownloadedTask: (DownloadTask) -> Unit = { task ->
        val localFile = java.io.File(task.localFilePath)
        if (!localFile.exists()) {
            Toast.makeText(context, "本地离线文件不存在或已被清理", Toast.LENGTH_SHORT).show()
        } else {
            resolvePlayJob?.cancel()
            pendingOpenAction = null
            reportStopForCurrentPlayback()
            activePlayingItem = null
            stopReportedForCurrentSession = false
            controller.stopPlayback(clearSessionEnhancements = false)
            val localSource = PrismDownloadManager.toLocalMediaSource(task)
            val targetEngine = controller.resolveTargetEngine(localSource, settings.enginePreference)
            controller.applySettings(settings)
            showDownloadsScreen = false
            inPlayerScreen = true
            controller.open(
                source = localSource,
                engineType = targetEngine,
                startPositionMs = 0L,
                autoFallbackToMpv = settings.enginePreference == com.prism.player.core.settings.EnginePreference.AUTO
            )
        }
    }
    androidx.activity.compose.BackHandler(enabled = showDownloadsScreen && !inPlayerScreen) {
        showDownloadsScreen = false
    }
    var isDockCollapsed by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val collapseThresholdPx = with(density) { 56.dp.toPx() }
    val expandThresholdPx = with(density) { 42.dp.toPx() }
    var accumulatedScrollY by remember { mutableFloatStateOf(0f) }
    var lastDockToggleMs by remember { mutableStateOf(0L) }

    val dockScrollConnection = remember(settings.autoCollapseDockOnScroll, collapseThresholdPx, expandThresholdPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!settings.autoCollapseDockOnScroll) return Offset.Zero
                // 过滤 fling 惯性回弹抖动，仅响应用户直接拖动
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                val dy = consumed.y
                if (kotlin.math.abs(dy) < 2.5f) return Offset.Zero
                val now = SystemClock.elapsedRealtime()
                if (dy < 0f) {
                    if (accumulatedScrollY > 0f) accumulatedScrollY = 0f
                    accumulatedScrollY += dy
                    if (accumulatedScrollY <= -collapseThresholdPx && !isDockCollapsed && now - lastDockToggleMs >= 320L) {
                        isDockCollapsed = true
                        lastDockToggleMs = now
                        accumulatedScrollY = 0f
                    }
                } else {
                    if (accumulatedScrollY < 0f) accumulatedScrollY = 0f
                    accumulatedScrollY += dy
                    if (accumulatedScrollY >= expandThresholdPx && isDockCollapsed && now - lastDockToggleMs >= 320L) {
                        isDockCollapsed = false
                        lastDockToggleMs = now
                        accumulatedScrollY = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(selectedTab, settings.autoCollapseDockOnScroll) {
        isDockCollapsed = false
        accumulatedScrollY = 0f
    }

    // Record REAL watch duration into WatchHistoryStore every 5 seconds & report progress every 15 seconds while playing!
    LaunchedEffect(inPlayerScreen, state.isPlaying, state.currentSource?.uri) {
        if (!inPlayerScreen || !state.isPlaying) return@LaunchedEffect
        val src = state.currentSource ?: return@LaunchedEffect
        val id = src.mediaItemId ?: src.displayName
        val isEp = src.episodeNumber != null || !src.seriesId.isNullOrBlank()
        var progressTick = 0
        while (true) {
            kotlinx.coroutines.delay(5000L)
            watchHistoryStore.recordWatchSession(id, isEp, 5L, src.serverName)
            progressTick++
            if (progressTick >= 3) {
                progressTick = 0
                val posMs = controller.currentExactPositionMs().takeIf { it > 0L } ?: controller.state.value.positionMs
                serverStore.reportPlaybackProgress(
                    controller.currentOriginalSource(),
                    posMs,
                    isPaused = false
                )
            }
        }
    }

    // Report playback start to Emby/Jellyfin once a server item becomes active in the player
    LaunchedEffect(inPlayerScreen, state.currentSource?.mediaItemId, state.currentSource?.uri) {
        val src = state.currentSource ?: return@LaunchedEffect
        if (!inPlayerScreen || src.serverId.isNullOrBlank() || src.mediaItemId.isNullOrBlank()) return@LaunchedEffect
        stopReportedForCurrentSession = false
        val posMs = controller.currentExactPositionMs().takeIf { it > 0L } ?: controller.state.value.positionMs
        serverStore.reportPlaybackStart(src, activePlayingItem, posMs)
    }

    // Keep MainActivity PiP & background audio state synced
    LaunchedEffect(
        inPlayerScreen,
        state.isPlaying,
        state.videoWidth,
        state.videoHeight,
        settings.autoEnterPipOnLeave,
        settings.backgroundAudioPlayback
    ) {
        activity.canAutoEnterPip = inPlayerScreen && state.isPlaying && settings.autoEnterPipOnLeave
        activity.allowBackgroundAudio = settings.backgroundAudioPlayback
        activity.activePauseCallback = { if (inPlayerScreen) controller.pause() else controller.stopPlayback() }
        if (state.videoWidth > 0 && state.videoHeight > 0) {
            val ratio = (state.videoWidth.toFloat() / state.videoHeight.toFloat()).coerceIn(0.45f, 2.35f)
            val num = (ratio * 1000f).toInt().coerceAtLeast(450)
            activity.videoAspectRatio = Rational(num, 1000)
        }
    }

    // Keep orientation reactive if user changes PlayerOrientation while already in PLAYING
    LaunchedEffect(settings.tmdbApiBaseUrl) {
        com.prism.player.core.metadata.RatingProvider.setTmdbBaseUrl(settings.tmdbApiBaseUrl)
    }

    val multiWindow = activity.isInMultiWindowMode
    LaunchedEffect(activeFlight?.phase, settings.playerOrientation, inPipMode, inPlayerScreen, adaptiveInfo.tabletModeEnabled, multiWindow) {
        if (multiWindow || inPipMode) return@LaunchedEffect
        if (!inPlayerScreen && activeFlight == null) {
            activity.requestedOrientation = if (adaptiveInfo.tabletModeEnabled) {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
        if (activeFlight?.phase == PlaybackTransitionPhase.PLAYING &&
            activeFlight?.anchor?.coverFlight != true
        ) {
            activity.requestedOrientation = resolvePlayerOrientation(settings.playerOrientation)
        }
    }

    val openDetailWithOrigin: (MediaItem, PosterOriginBounds?) -> Unit = { item, origin ->
        serverStore.openDetail(
            item = item,
            sourceBounds = origin,
            enableDouban = settings.showDoubanRating,
            tmdbApiKey = settings.tmdbApiKey,
            enableAggregation = settings.showServerAggregation,
            mdbListApiKey = settings.mdbListApiKey
        )
    }

    val playServerItem: (MediaItem, MediaServerConfig?, String?) -> Unit = { item, explicitServer, preferredMsId ->
        val startup = PlaybackStartup("剧集播放")
        val resumeOverrideMs = item.resumeMs
        val detailFallbackItem = detailEntries.lastOrNull()?.item
        val resolvedLogoUrl = item.logoUrl?.takeIf { it.isNotBlank() }
            ?: detailFallbackItem?.logoUrl?.takeIf { it.isNotBlank() }
        val resolvedLogoTag = if (!item.logoUrl.isNullOrBlank()) item.logoTag else detailFallbackItem?.logoTag
        activePlayerLogoUrl = resolvedLogoUrl
        activePlayerLogoTag = resolvedLogoTag
        activePlayerLogoItemId = item.seriesId?.takeIf { it.isNotBlank() } ?: detailFallbackItem?.id ?: item.id
        resolvePlayJob?.cancel()
        pendingOpenAction = null
        serverStore.releaseResumeOrderHold()
        reportStopForCurrentPlayback()
        serverStore.holdResumeOrderForPlayer()
        activePlayingItem = item
        stopReportedForCurrentSession = false
        controller.stopPlayback(clearSessionEnhancements = false, clearDiskCache = false)
        isResolvingPlaySource = true
        inPlayerScreen = true
        resolvePlayJob = scope.launch {
            val resolved = serverStore.resolvePlaySource(item, explicitServer, preferredMsId, startup) ?: serverStore.buildPlaySource(item)
            if (!inPlayerScreen) {
                isResolvingPlaySource = false
                return@launch
            }
            if (resolved != null) {
                startup.sourceReady()
                val targetEngine = controller.resolveTargetEngine(resolved, settings.enginePreference)
                controller.applySettings(settings)
                isResolvingPlaySource = false
                controller.open(
                    source = resolved,
                    startup = startup,
                    engineType = targetEngine,
                    startPositionMs = resumeOverrideMs,
                    autoFallbackToMpv = settings.enginePreference == com.prism.player.core.settings.EnginePreference.AUTO
                )
            } else {
                isResolvingPlaySource = false
                if (activeFlight != null) {
                    activeFlight?.exitRequested = true
                } else {
                    inPlayerScreen = false
                }
                Toast.makeText(context, "未找到可用播放地址", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val launchPlaybackFromDetail: (MediaItem, MediaServerConfig?, String?, PlaybackSourceAnchor?) -> Unit = { item, explicitServer, preferredMsId, anchor ->
        if (activeFlight != null || inPlayerScreen) {
            // Prevent rapid duplicate clicks while transition or player is active
        } else {
            val startup = PlaybackStartup("点播")
            val resumeOverrideMs = item.resumeMs
            val detailFallbackItem = detailEntries.lastOrNull()?.item
            val resolvedLogoUrl = item.logoUrl?.takeIf { it.isNotBlank() }
                ?: detailFallbackItem?.logoUrl?.takeIf { it.isNotBlank() }
            val resolvedLogoTag = if (!item.logoUrl.isNullOrBlank()) item.logoTag else detailFallbackItem?.logoTag
            activePlayerLogoUrl = resolvedLogoUrl
            activePlayerLogoTag = resolvedLogoTag
            activePlayerLogoItemId = item.seriesId?.takeIf { it.isNotBlank() } ?: detailFallbackItem?.id ?: item.id

            val windowSize = rootWindowSize
            val validAnchor = anchor?.takeIf { it.bounds.isValidPlaybackAnchor(windowSize) }
            val coverFlight = validAnchor?.coverFlight == true
            val isExplicitPortrait = settings.playerOrientation == PlayerOrientation.PORTRAIT
            val forceCoverLandscape = coverFlight && !adaptiveInfo.tabletModeEnabled
            val targetOrientation = if (forceCoverLandscape && !isExplicitPortrait) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                resolvePlayerOrientation(settings.playerOrientation)
            }
            val wantsLandscape = !isExplicitPortrait && (
                forceCoverLandscape ||
                    settings.playerOrientation == PlayerOrientation.SENSOR_LANDSCAPE ||
                    settings.playerOrientation == PlayerOrientation.AUTO_LANDSCAPE
                )
            val canRotate90 = wantsLandscape &&
                !activity.isInMultiWindowMode &&
                !inPipMode &&
                windowSize.height > windowSize.width &&
                validAnchor != null

            resolvePlayJob?.cancel()
            pendingOpenAction = null
            serverStore.releaseResumeOrderHold()
            serverStore.holdResumeOrderForPlayer()
            activePlayingItem = item
            stopReportedForCurrentSession = false
            controller.stopPlayback(clearDiskCache = false)
            isResolvingPlaySource = true

            val flight = PlaybackFlight(
                anchor = validAnchor,
                portraitSize = windowSize,
                rotate90 = canRotate90,
                targetOrientation = targetOrientation,
                previousOrientation = activity.requestedOrientation
            )
            activeFlight = flight
            // 点击卡片瞬间：仅进入 EXPANDING 并记录卡片屏幕坐标与封面，保持竖屏不动，
            // 待封面 90° 旋转放大落定后才由转场引擎切横屏并挂载 PlayerScreen。
            playerTransition = PlayerTransitionState(
                phase = PlayerTransitionPhase.EXPANDING,
                sourceBounds = validAnchor?.bounds ?: androidx.compose.ui.geometry.Rect.Zero,
                coverUrl = validAnchor?.imageUrl.orEmpty()
            )

            resolvePlayJob = scope.launch {
                val resolved = serverStore.resolvePlaySource(item, explicitServer, preferredMsId, startup)
                    ?: serverStore.buildPlaySource(item)
                if (activeFlight?.id != flight.id || flight.cancelRequested || flight.exitRequested) {
                    isResolvingPlaySource = false
                    return@launch
                }
                if (resolved != null) {
                    startup.sourceReady()
                    val openBlock: () -> Unit = {
                        if (activeFlight?.id == flight.id && !flight.cancelRequested && !flight.exitRequested) {
                            val targetEngine = controller.resolveTargetEngine(resolved, settings.enginePreference)
                            controller.applySettings(settings)
                            isResolvingPlaySource = false
                            controller.open(
                                source = resolved,
                                startup = startup,
                                engineType = targetEngine,
                                startPositionMs = resumeOverrideMs,
                                autoFallbackToMpv = settings.enginePreference == com.prism.player.core.settings.EnginePreference.AUTO
                            )
                        }
                    }
                    if (flight.playerMounted) {
                        openBlock()
                    } else {
                        pendingOpenAction = openBlock
                    }
                } else {
                    isResolvingPlaySource = false
                    Toast.makeText(context, "未找到可用播放地址", Toast.LENGTH_SHORT).show()
                    if (flight.phase == PlaybackTransitionPhase.EXPANDING ||
                        flight.phase == PlaybackTransitionPhase.WAITING_LANDSCAPE
                    ) {
                        flight.cancelRequested = true
                    } else {
                        flight.exitRequested = true
                    }
                }
            }
        }
    }

    val launchLocalPlayback: (RecentPlaybackItem, PlaybackSourceAnchor?) -> Unit = { item, anchor ->
        if (activeFlight == null && !inPlayerScreen) {
            val windowSize = rootWindowSize
            val validAnchor = anchor?.takeIf { it.bounds.isValidPlaybackAnchor(windowSize) }
            val coverFlight = validAnchor?.coverFlight == true
            val forceCoverLandscape = coverFlight && !adaptiveInfo.tabletModeEnabled &&
                settings.playerOrientation != PlayerOrientation.PORTRAIT
            val flight = PlaybackFlight(
                anchor = validAnchor,
                portraitSize = windowSize,
                rotate90 = coverFlight && (forceCoverLandscape ||
                    settings.playerOrientation == PlayerOrientation.AUTO_LANDSCAPE ||
                    settings.playerOrientation == PlayerOrientation.SENSOR_LANDSCAPE) &&
                    !activity.isInMultiWindowMode &&
                    !inPipMode &&
                    windowSize.height > windowSize.width,
                targetOrientation = if (forceCoverLandscape) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                } else {
                    resolvePlayerOrientation(settings.playerOrientation)
                },
                previousOrientation = activity.requestedOrientation
            )
            resolvePlayJob?.cancel()
            pendingOpenAction = null
            activePlayingItem = null
            stopReportedForCurrentSession = false
            controller.stopPlayback(clearDiskCache = false)
            isResolvingPlaySource = true
            activeFlight = flight
            playerTransition = PlayerTransitionState(
                phase = PlayerTransitionPhase.EXPANDING,
                sourceBounds = validAnchor?.bounds ?: androidx.compose.ui.geometry.Rect.Zero,
                coverUrl = validAnchor?.imageUrl.orEmpty()
            )
            val openBlock: () -> Unit = {
                if (activeFlight?.id == flight.id && !flight.cancelRequested && !flight.exitRequested) {
                    controller.applySettings(settings)
                    isResolvingPlaySource = false
                    controller.open(item.source, controller.resolveTargetEngine(item.source, settings.enginePreference), item.lastPositionMs, settings.enginePreference == com.prism.player.core.settings.EnginePreference.AUTO)
                }
            }
            if (flight.playerMounted) openBlock() else pendingOpenAction = openBlock
        }
    }

    val playVersionFromDetail: (MediaVersionOption, PlaybackSourceAnchor?) -> Unit = { ver, anchor ->
        activePlayerVersionId = ver.id
        launchPlaybackFromDetail(ver.item, ver.server, ver.mediaSourceId, anchor)
    }

    val requestExitPlayer: () -> Unit = {
        activity.restoreSystemBrightness()
        val currentFlight = activeFlight
        if (currentFlight != null) {
            controller.pause()
            if (!currentFlight.exitRequested) {
                currentFlight.exitRequested = true
            }
        } else {
            resolvePlayJob?.cancel()
            resolvePlayJob = null
            pendingOpenAction = null
            isResolvingPlaySource = false
            activePlayerVersionId = null
            activePlayerLogoUrl = null
            activePlayerLogoTag = null
            activePlayerLogoItemId = null
            reportStopForCurrentPlayback()
            activePlayingItem = null
            controller.stopPlayback()
            inPlayerScreen = false
            activity.restoreSystemBrightness()
            // 非转场直接退出分支同样释放续看顺序延迟置前。
            serverStore.releaseResumeOrderHold()
        }
    }

    val switchPlayerVersion: (MediaVersionOption) -> Unit = { ver ->
        val startup = PlaybackStartup("切换版本")
        val currentPosMs = controller.state.value.positionMs
        activePlayerVersionId = ver.id
        activePlayingItem = ver.item
        stopReportedForCurrentSession = false
        val detailFallbackItem = detailEntries.lastOrNull()?.item
        val resolvedLogoUrl = ver.item.logoUrl?.takeIf { it.isNotBlank() }
            ?: detailFallbackItem?.logoUrl?.takeIf { it.isNotBlank() }
        val resolvedLogoTag = if (!ver.item.logoUrl.isNullOrBlank()) ver.item.logoTag else detailFallbackItem?.logoTag
        activePlayerLogoUrl = resolvedLogoUrl
        activePlayerLogoTag = resolvedLogoTag
        activePlayerLogoItemId = ver.item.seriesId?.takeIf { it.isNotBlank() } ?: detailFallbackItem?.id ?: ver.item.id
        isResolvingPlaySource = true
        scope.launch {
            val resolved = serverStore.resolvePlaySource(ver.item, ver.server, ver.mediaSourceId, startup)
                ?: serverStore.buildPlaySource(ver.item)
            if (!inPlayerScreen) {
                isResolvingPlaySource = false
                return@launch
            }
            if (resolved != null) {
                startup.sourceReady()
                val targetEngine = controller.resolveTargetEngine(resolved, settings.enginePreference)
                controller.applySettings(settings)
                isResolvingPlaySource = false
                controller.open(
                    source = resolved,
                    startup = startup,
                    engineType = targetEngine,
                    startPositionMs = currentPosMs,
                    autoFallbackToMpv = settings.enginePreference == com.prism.player.core.settings.EnginePreference.AUTO
                )
            } else {
                isResolvingPlaySource = false
                Toast.makeText(context, "切换线路失败：未找到可用地址", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val playAggregated: (AggregatedServerSource) -> Unit = { agg ->
        if (agg.item.type.equals("Series", ignoreCase = true)) {
            openDetailWithOrigin(agg.item, null)
        } else {
            playServerItem(agg.item, agg.server, null)
        }
    }

    LaunchedEffect(pendingRequest?.id) {
        val req = pendingRequest ?: return@LaunchedEffect
        val local = req.url.startsWith("content://")
        if (!local) controller.updateRenderConfig(req.renderConfig)
        val source = MediaSource(uri = req.url, displayName = req.title, entryUri = req.url, isLocalUri = local)
        if (local) {
            resolvePlayJob?.cancel()
            pendingOpenAction = null
            reportStopForCurrentPlayback()
            activePlayingItem = null
            stopReportedForCurrentSession = false
            controller.stopPlayback(clearSessionEnhancements = false)
            showDownloadsScreen = false
            controller.applySettings(settings)
            controller.open(source, controller.resolveTargetEngine(source, settings.enginePreference),
                autoFallbackToMpv = settings.enginePreference == com.prism.player.core.settings.EnginePreference.AUTO)
        } else controller.open(source, req.engineType)
        inPlayerScreen = true
        onConsumeLaunchRequest()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onSizeChanged { rootWindowSize = it }
    ) {
        val backdrop = rememberLayerBackdrop()

        // Non-player stack stays composed when hidden so Detail/Browse/Home preserve scroll,
        // season, episode, and version selections without landscape reflow or draw overhead.
        Box(modifier = Modifier.fillMaxSize().freezeWhenHidden(hideUnderlyingPages)) {
            var globalAmbientPalette by remember { mutableStateOf<com.prism.player.ui.theme.AmbientPalette?>(null) }
            val overscrollFactory = if (settings.enableListOverscroll) {
                androidx.compose.foundation.rememberPlatformOverscrollFactory()
            } else null
            androidx.compose.runtime.CompositionLocalProvider(
                com.prism.player.ui.theme.LocalGlobalAmbientPalette provides globalAmbientPalette,
                androidx.compose.foundation.LocalOverscrollFactory provides overscrollFactory
            ) {
            // Base Layer: 4-tab shell + fluid draggable/collapsible Liquid Glass 4+1 Bottom Dock
            val shellSlide = remember { com.prism.player.ui.components.PushParent() }
            val episodeSlide = remember { com.prism.player.ui.components.PushParent() }
            val baseDetailRecession = remember { com.prism.player.ui.components.DetailRecessionState() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val r = baseDetailRecession.currentProgress()
                        val s = lerp(1f, 0.935f, r)
                        scaleX = s
                        scaleY = s
                        alpha = lerp(1f, 0.85f, r)
                        clip = r > 0.005f
                        shape = if (r > 0.005f) RoundedCornerShape((24f * r).dp) else RectangleShape
                    }
            ) {
            Box(modifier = Modifier.fillMaxSize().then(shellSlide.modifier).nestedScroll(dockScrollConnection)) {
            Box(modifier = Modifier.fillMaxSize().glassSource(backdrop)) {
                val tabDur = (settings.transitionDurationMs * 0.6f).toInt().coerceIn(170, 280)
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val order = listOf(PrismTab.LIBRARY, PrismTab.CONTINUE, PrismTab.RESOURCES, PrismTab.SETTINGS)
                        val forward = order.indexOf(targetState) >= order.indexOf(initialState)
                        val enterOffset: (Int) -> Int = { if (forward) (it * 0.055f).toInt() else -(it * 0.055f).toInt() }
                        val exitOffset: (Int) -> Int = { if (forward) -(it * 0.04f).toInt() else (it * 0.04f).toInt() }
                        (fadeIn(tween(tabDur, easing = FastOutSlowInEasing)) +
                            slideInHorizontally(tween(tabDur, easing = FastOutSlowInEasing), enterOffset)) togetherWith
                            (fadeOut(tween((tabDur * 0.72f).toInt(), easing = FastOutSlowInEasing)) +
                                slideOutHorizontally(tween(tabDur, easing = FastOutSlowInEasing), exitOffset))
                    },
                    label = "mainTabSwitch"
                ) { tab ->
                when (tab) {
                    PrismTab.LIBRARY -> MediaLibraryScreen(
                        homeLaunch = activity.homeLaunch,
                        onAmbientPaletteChanged = { globalAmbientPalette = it },
                        settings = settings,
                        capabilities = capabilities,
                        recentItems = recentItems,
                        servers = servers,
                        activeServer = activeServer,
                        libraryShelves = libraryShelves,
                        serverHeroItems = serverHeroItems,
                        heroLastRefreshElapsedMs = heroLastRefreshElapsedMs,
                        onAutoRefreshHeroBatch = { serverStore.refreshHeroBatchSilently() },
                        serverResumeItems = serverResumeItems,
                        isHomePullRefreshing = serverStore.homePullRefreshing.collectAsStateWithLifecycle().value,
                        heroPosterVisible = heroPosterVisible,
                        homeActive = selectedTab == PrismTab.LIBRARY && !isPlayerOrTransitionActive &&
                            detailEntries.isEmpty() && browseView == null && !continueWatchingOpen &&
                            !showDownloadsScreen && !showSearchDialog,
                        onSelectServer = { serverStore.selectServer(it) },
                        onRefreshServer = { serverStore.refreshActiveServer(forceRefreshHero = true) },
                        onUpdateServerHomeLayout = { serverId, layoutPrefs ->
                            prefs.update { cur ->
                                cur.copy(serverHomeLayouts = cur.serverHomeLayouts + (serverId to layoutPrefs))
                            }
                        },
                        onOpenBrowseView = { serverStore.openBrowseView(it) },
                        onOpenDetail = openDetailWithOrigin,
                        onPlayMediaItem = { playServerItem(it, servers.firstOrNull { s -> s.id == it.serverId }, null) },
                        onPlayContinueWatching = { item, anchor ->
                            launchPlaybackFromDetail(item, null, null, anchor)
                        },
                        onDismissResume = removeResume,
                        onToggleItemFavorite = { serverStore.toggleHomeItemFavorite(it) },
                        onToggleItemPlayed = { serverStore.toggleHomeItemPlayed(it) },
                        onResumeLocalItem = { item ->
                            controller.open(item.source, controller.resolveTargetEngine(item.source, settings.enginePreference), item.lastPositionMs, settings.enginePreference == com.prism.player.core.settings.EnginePreference.AUTO)
                            inPlayerScreen = true
                        },
                        onOpenContinueWatching = { continueWatchingOpen = true },
                        onAddFirstServer = { openAddServer = true; selectedTab = PrismTab.RESOURCES },
                        onOpenLocalVideo = { source ->
                            controller.open(source, controller.resolveTargetEngine(source, settings.enginePreference), autoFallbackToMpv = settings.enginePreference == com.prism.player.core.settings.EnginePreference.AUTO)
                            inPlayerScreen = true
                        }
                    )

                    PrismTab.CONTINUE -> ContinueWatchingScreen(
                        calendarKey = settings.tmdbApiKey,
                        calendarBaseUrl = settings.tmdbApiBaseUrl,
                        resumeGrid = { rows ->
                            ContinueWatchingBrowseScreen(
                                serverItems = rows, recentItems = recentItems, servers = servers, embedded = true,
                                onBack = {}, onPlayServerItem = { item, anchor -> launchPlaybackFromDetail(item, null, null, anchor) },
                                onResumeLocalItem = launchLocalPlayback, onOpenDetail = openDetailWithOrigin,
                                onDismissResume = removeResume,
                                onToggleItemFavorite = { serverStore.toggleHomeItemFavorite(it) },
                                onToggleItemPlayed = { serverStore.toggleHomeItemPlayed(it) }
                            )
                        },
                        activeServer = activeServer,
                        servers = servers,
                        onOpenFavorite = { item, origin -> openDetailWithOrigin(item, origin) },
                        serverResumeItems = serverResumeItems,
                        nextUpItems = serverNextUpItems,
                        recentItems = recentItems,
                        watchStats = watchStats,
                        heatmapWeeks = remember(watchStats) { watchHistoryStore.last98DaysGrid() },
                        onPlayMediaItem = { item, anchor ->
                            launchPlaybackFromDetail(item, servers.firstOrNull { s -> s.id == item.serverId }, null, anchor)
                        },
                        onRefreshContinueWatching = { serverStore.refreshActiveServer(forceRefreshHero = false) },
                        onClearWatchStats = { watchHistoryStore.clearAllStats() },
                        enablePosterDiffusion = settings.enablePosterDiffusion
                    )

                    PrismTab.RESOURCES -> ResourceLibraryScreen(
                        openAddOnEntry = openAddServer,
                        onAddRequestConsumed = { openAddServer = false },
                        servers = servers,
                        activeServer = activeServer,
                        isServerLoading = isServerLoading,
                        serverStatusMessage = serverStatusMessage,
                        transitionDurationMs = settings.transitionDurationMs,
                        onEditorOpenChanged = { resourceEditorOpen = it },
                        onSelectServer = { serverStore.selectServer(it) },
                        onVerifyEdit = serverStore::verifyServerEdit,
                        onAddServer = { url, proto, name, user, pass, backups, auto, remark, icon, onDone ->
                            serverStore.addServer(url, proto, name, user, pass, backups, auto, remark, icon) { res ->
                                onDone(res.isSuccess)
                            }
                        },
                        onUpdateServer = { config, verified -> serverStore.updateServer(config, verified) },
                        onRemoveServer = { serverStore.removeServer(it) },
                        onPinServer = { serverStore.pinServerToTop(it) },
                        onTestServerLine = serverStore::testServerLine,
                        onTestServerConnection = { srv -> serverStore.testServerConnectionWithFailover(srv) },
                        onSwitchNextLine = { serverStore.switchToNextLine(it) },
                        onRefreshServers = {
                            serverStore.refreshAllPings()
                            serverStore.refreshActiveServer(refreshStats = false)
                        },
                        onRefreshServersWithSummary = {
                            val res = serverStore.refreshAllPingsWithSummary()
                            serverStore.refreshActiveServer(refreshStats = false)
                            res
                        },
                        onOpenDiagnosticsLab = {
                            pendingSettingsCategory = SettingsCategory.DIAGNOSTICS_LAB
                            selectedTab = PrismTab.SETTINGS
                        },
                        onOpenDownloads = { showDownloadsScreen = true }
                    )

                    PrismTab.SETTINGS -> SettingsScreen(
                        onCheckUpdate = checkUpdate,
                        settings = settings,
                        servers = servers,
                        activeEngineType = activeEngineType,
                        renderConfig = renderConfig,
                        capabilities = capabilities,
                        logs = controller.logs.collectAsStateWithLifecycle().value,
                        initialCategory = pendingSettingsCategory,
                        onConsumeInitialCategory = { pendingSettingsCategory = null },
                        onSubPageChanged = { settingsSubPageOpen = it },
                        onUpdateSettings = { transform ->
                            prefs.update(transform)
                            controller.applySettings(prefs.settings.value)
                        },
                        onSelectEngine = { selected ->
                            if (prefs.settings.value.enginePreference == com.prism.player.core.settings.EnginePreference.AUTO) {
                                controller.switchEngine(selected)
                                Toast.makeText(context, "已临时切换至 ${selected.label}（全局仍保持「智能双核」）", Toast.LENGTH_SHORT).show()
                            } else {
                                val pref = if (selected == EngineType.MPV) com.prism.player.core.settings.EnginePreference.MPV
                                    else com.prism.player.core.settings.EnginePreference.MEDIA3
                                prefs.update { it.copy(enginePreference = pref, defaultEngine = selected) }
                                controller.applyEnginePreference(pref)
                            }
                        },
                        onSelectEnginePreference = { pref -> controller.applyEnginePreference(pref) },
                        onUpdateRenderConfig = { controller.mpvEngine.updateRenderConfig(it) },
                        onOpenSource = { source ->
                            controller.open(source, controller.resolveTargetEngine(source, settings.enginePreference), autoFallbackToMpv = settings.enginePreference == com.prism.player.core.settings.EnginePreference.AUTO)
                            inPlayerScreen = true
                        },
                        onClearLogs = { controller.clearLogs() },
                        onClearHomeCache = { serverStore.clearHomeSnapshotCache() },
                        onExportJson = { full -> PrismBackupManager.exportBackupJson(context, prefs, serverStore, trackPrefs, watchHistoryStore, full) },
                        onImportJson = { raw -> PrismBackupManager.importBackupJson(context, raw, prefs, serverStore, trackPrefs, watchHistoryStore) },
                        onOpenDownloads = { showDownloadsScreen = true }
                    )
                }
                }
            }

            // 模块五：设置二级子页面（仅手机单栏模式）与服务器独立编辑页统一隐藏主导航栏
            val hideDock = (selectedTab == PrismTab.SETTINGS && settingsSubPageOpen && !adaptiveInfo.useSplitPane) ||
                (selectedTab == PrismTab.RESOURCES && resourceEditorOpen)
            if (!hideDock) {
                PrismBottomDock(
                    selectedTab = selectedTab,
                    onSelectTab = { selectedTab = it },
                    showSearchOrb = settings.showSearchOrb,
                    onSearchClick = { showSearchDialog = true },
                    backdrop = backdrop,
                    enableLiquidGlass = settings.enableLiquidGlass,
                    collapsed = isDockCollapsed && settings.autoCollapseDockOnScroll,
                    onExpandFromCollapsed = {
                        isDockCollapsed = false
                        accumulatedScrollY = 0f
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 12.dp)
                )
            }
        }

        // 独立「继续观看」二级页：入栈覆盖首页与底部 Dock，Predictive Back 原路退回首页。
        HorizontalPushHost(
            parent = shellSlide,
            visible = continueWatchingOpen,
            backEnabled = !isPlayerOrTransitionActive && detailEntries.isEmpty() && browseView == null,
            durationMs = settings.transitionDurationMs,
            onDismissFinished = { continueWatchingOpen = false }
        ) { requestClose ->
            ContinueWatchingBrowseScreen(
                serverItems = serverResumeItems,
                recentItems = recentItems,
                servers = servers,
                onBack = requestClose,
                onPlayServerItem = { item, anchor ->
                    launchPlaybackFromDetail(item, null, null, anchor)
                },
                onResumeLocalItem = { item, anchor ->
                    launchLocalPlayback(item, anchor)
                },
                onOpenDetail = openDetailWithOrigin,
                onDismissResume = removeResume,
                onToggleItemFavorite = { serverStore.toggleHomeItemFavorite(it) },
                onToggleItemPlayed = { serverStore.toggleHomeItemPlayed(it) }
            )
        }

        // Overlay 1: Full-screen 二级分类页 with Horizontal Push (stays mounted behind Detail stack!)
        HorizontalPushHost(
            parent = shellSlide,
            visible = browseView != null,
            backEnabled = !isPlayerOrTransitionActive && detailEntries.isEmpty(),
            durationMs = settings.transitionDurationMs,
            onDismissFinished = { serverStore.closeBrowseView() }
        ) { requestClose ->
            browseView?.let { bv ->
                LibraryBrowseScreen(
                    server = activeServer,
                    toggleFavorite = serverStore::toggleHomeItemFavorite,
                    togglePlayed = serverStore::toggleHomeItemPlayed,
                    playItem = { item, anchor ->
                        launchPlaybackFromDetail(item, servers.firstOrNull { it.id == item.serverId }, null, anchor)
                    },
                    view = bv,
                    items = browseItems,
                    totalCount = browseTotalCount,
                    currentPage = browseCurrentPage,
                    pageSize = serverStore.browsePageSize,
                    isLoadingMore = isBrowseLoadingMore,
                    scrollResetNonce = browseScrollResetNonce,
                    sortMode = browseSort,
                    sortOrder = browseSortOrder,
                    searchQuery = browseQuery,
                    isLoading = isBrowseLoading,
                    enablePosterDiffusion = settings.enablePosterDiffusion,
                    posterColumns = settings.posterColumns,
                    showRatingBadge = settings.showRatingBadge,
                    onBack = requestClose,
                    onChangeSort = { mode, order -> serverStore.updateBrowseSort(mode, order) },
                    onChangeQuery = { serverStore.updateBrowseQuery(it) },
                    onLoadMore = { serverStore.loadMoreBrowse() },
                    onJumpToPage = { serverStore.jumpToBrowsePage(it) },
                    onOpenDetail = openDetailWithOrigin
                )
            }
        }

        HorizontalPushHost(
            visible = showSearchDialog,
            parent = shellSlide,
            durationMs = settings.transitionDurationMs,
            backEnabled = !isPlayerOrTransitionActive && detailEntries.isEmpty(),
            onDismissFinished = { showSearchDialog = false }
        ) { close ->
            com.prism.player.ui.screens.PrismSearchPage(servers, (serverHeroItems + libraryShelves.flatMap { it.items } + serverResumeItems).distinctBy { it.serverId to it.id }, detailEntries.isEmpty() && !isPlayerOrTransitionActive,
                close, openDetailWithOrigin,
                    addServer = { openAddServer = true; selectedTab = PrismTab.RESOURCES },
                    openDiagnostics = { pendingSettingsCategory = SettingsCategory.DIAGNOSTICS_LAB; selectedTab = PrismTab.SETTINGS },
                    showRatingBadge = settings.showRatingBadge)
        }

            } // end baseDetailRecession Box

        // Overlay 2: True Multi-Level Detail Navigation Stack (首页 -> 分类页 -> 影片A -> 类似作品B 逐层入栈/出栈)
        val nestedRecessions = remember { mutableMapOf<Int, com.prism.player.ui.components.DetailRecessionState>() }
        detailEntries.forEachIndexed { idx, entry ->
            key(entry.entryId) {
                val myRecessionFromAbove = nestedRecessions.getOrPut(idx) {
                    com.prism.player.ui.components.DetailRecessionState()
                }
                val parentRecessionTarget = if (idx == 0) baseDetailRecession else nestedRecessions.getOrPut(idx - 1) {
                    com.prism.player.ui.components.DetailRecessionState()
                }
                ContainerTransformStackItem(
                    entryKey = entry.entryId,
                    modifier = (if (idx == detailEntries.lastIndex) episodeSlide.modifier else Modifier)
                        .graphicsLayer {
                            val r = myRecessionFromAbove.currentProgress()
                            if (r > 0.001f) {
                                val s = lerp(1f, 0.94f, r)
                                scaleX = s
                                scaleY = s
                                alpha = lerp(1f, 0.86f, r)
                                clip = true
                                shape = RoundedCornerShape((22f * r).dp)
                            }
                        },
                    origin = entry.sourceBounds,
                    backEnabled = !isPlayerOrTransitionActive && idx == detailEntries.lastIndex && episodeListTarget == null,
                    enterDurationMs = settings.transitionDurationMs,
                    recessionState = parentRecessionTarget,
                    onHeroFallbackExit = { active ->
                        heroFallbackExitEntryId = if (active) {
                            entry.entryId
                        } else if (heroFallbackExitEntryId == entry.entryId) {
                            null
                        } else {
                            heroFallbackExitEntryId
                        }
                    },
                    onDismissFinished = { serverStore.popDetailById(entry.entryId) }
                ) { requestClose, isTransitionSettled, onHeroTargetBounds ->
                    MediaDetailScreen(
                        item = entry.item,
                        activeServer = servers.firstOrNull { it.id == entry.item.serverId } ?: activeServer,
                        settings = settings,
                        seasons = entry.seasons,
                        episodes = entry.episodes,
                        artworks = entry.artworks,
                        similarItems = entry.similarItems,
                        ratings = entry.ratings,
                        extraRatings = entry.extraRatings,
                        aggregatedSources = entry.aggregatedSources,
                        loadedVersions = entry.versionOptions,
                        versionEpisodeId = entry.versionEpisodeId,
                        loadEpisodeVersions = { ep -> serverStore.loadEpisodeVersions(entry.entryId, ep) },
                        isAggregatingVersions = entry.isAggregatingVersions,
                        versionStatus = entry.versionStatus,
                        isLoading = entry.isLoading,
                        activeEngineType = activeEngineType,
                        isTransitionSettled = isTransitionSettled,
                        initialHeroPainter = entry.sourceBounds?.takeIf { it.isFullBleedHero }?.heroPainter,
                        initialHeroTopAligned = entry.sourceBounds?.heroTopAligned == true,
                        onHeroBoundsChanged = onHeroTargetBounds,
                        onBack = requestClose,
                        onRefresh = {
                            serverStore.refreshDetailEntry(
                                entryId = entry.entryId,
                                enableDouban = settings.showDoubanRating,
                                tmdbApiKey = settings.tmdbApiKey,
                                enableAggregation = settings.showServerAggregation,
                                mdbListApiKey = settings.mdbListApiKey
                            )
                        },
                        onSelectSeason = { season ->
                            serverStore.loadSeasonEpisodesForEntry(entry.entryId, entry.item.id, season.id)
                        },
                        onUpdateVersionSortPrefs = { newPrefs ->
                            prefs.update { cur ->
                                val (stratName, prefSrv) = com.prism.player.core.player.VersionSortLinkLogic
                                    .strategyNameFromPrefs(newPrefs, cur.preferredServerId)
                                val strat = runCatching {
                                    com.prism.player.core.settings.SourceSelectStrategy.valueOf(stratName)
                                }.getOrDefault(cur.sourceSelectStrategy)
                                cur.copy(
                                    sourceSelectStrategy = strat,
                                    preferredServerId = prefSrv,
                                    versionSortPrefs = newPrefs
                                )
                            }
                        },
                        onSwitchEngine = {
                            val next = if (activeEngineType == EngineType.MPV) EngineType.MEDIA3 else EngineType.MPV
                            if (prefs.settings.value.enginePreference == com.prism.player.core.settings.EnginePreference.AUTO) {
                                controller.switchEngine(next)
                                Toast.makeText(context, "已临时切换至 ${next.label}（全局仍保持「智能双核」）", Toast.LENGTH_SHORT).show()
                            } else {
                                val pref = if (next == EngineType.MPV) com.prism.player.core.settings.EnginePreference.MPV
                                    else com.prism.player.core.settings.EnginePreference.MEDIA3
                                prefs.update { it.copy(enginePreference = pref, defaultEngine = next) }
                                controller.applyEnginePreference(pref)
                            }
                        },
                        onSwitchServerLine = {
                            val srv = servers.firstOrNull { it.id == entry.item.serverId } ?: activeServer
                            if (srv != null) {
                                val lines = srv.allLines()
                                if (lines.size <= 1) {
                                    Toast.makeText(context, "当前服务器仅配置了 1 条线路", Toast.LENGTH_SHORT).show()
                                } else {
                                    val nextSrv = serverStore.switchToNextLine(srv)
                                    Toast.makeText(
                                        context,
                                        "已切换至线路 ${nextSrv.activeLineIndex + 1}/${lines.size}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        onCastOrShare = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS))
                            }.onFailure {
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, entry.item.name)
                                }
                                runCatching { context.startActivity(Intent.createChooser(share, "投屏 / 分享")) }
                            }
                        },
                        onPlayItem = { target, anchor ->
                            val resolvedTarget = if (target.type.equals("Series", ignoreCase = true)) {
                                entry.episodes.firstOrNull()
                            } else {
                                target
                            }
                            resolvedTarget?.let { launchPlaybackFromDetail(it, null, null, anchor) }
                        },
                        onPlayVersion = playVersionFromDetail,
                        onPlayAggregated = playAggregated,
                        onEnqueueDownload = enqueueDownloadItem,
                        onOpenDownloads = { showDownloadsScreen = true },
                        onOpenSimilar = openDetailWithOrigin,
                        onTogglePlayed = { target ->
                            serverStore.toggleDetailItemPlayed(entry.entryId, target)
                        },
                        onSetItemsPlayed = { targets, played ->
                            serverStore.setDetailItemsPlayed(entry.entryId, targets, played)
                        },
                        onToggleFavorite = { target ->
                            serverStore.toggleDetailItemFavorite(entry.entryId, target)
                        },
                        episodePick = episodePick?.takeIf { it.first == entry.entryId },
                        consumePick = { episodePick = null },
                        initialSeasonNumber = entry.initialSeasonNumber,
                        initialEpisodeId = entry.initialEpisodeId,
                        onOpenEpisodeList = { seasonIdx ->
                            episodeListTarget = entry.entryId to seasonIdx
                        }
                    )
                }
            }
        }

        // Overlay 2.5: 棱镜专属全屏「沉浸式冰雾选集页」（支持 Android Predictive Back 侧滑退回详情页）
        val activeEpEntry = episodeListTarget?.let { (eid, _) -> detailEntries.firstOrNull { it.entryId == eid } }
        HorizontalPushHost(
            parent = episodeSlide,
            visible = activeEpEntry != null,
            backEnabled = !isPlayerOrTransitionActive,
            durationMs = settings.transitionDurationMs,
            onDismissFinished = { episodeListTarget = null }
        ) { requestClose ->
            val targetPair = episodeListTarget
            val epEntry = targetPair?.let { (eid, _) -> detailEntries.firstOrNull { it.entryId == eid } }
            if (epEntry != null) {
                EpisodeListScreen(
                    seriesItem = epEntry.item,
                    settings = settings,
                    seasons = epEntry.seasons,
                    episodes = epEntry.episodes,
                    initialSeasonIndex = targetPair.second,
                    isLoading = epEntry.isLoading,
                    onBack = requestClose,
                    onSelectSeason = { season ->
                        val index = epEntry.seasons.indexOfFirst { it.id == season.id }.coerceAtLeast(0)
                        episodePick = Triple(epEntry.entryId, index, null)
                        episodeListTarget = epEntry.entryId to index
                        serverStore.loadSeasonEpisodesForEntry(epEntry.entryId, epEntry.item.id, season.id)
                    },
                    onPlayEpisode = { ep ->
                        episodePick = Triple(epEntry.entryId, targetPair.second, ep.id)
                        requestClose()
                    }
                )
            }
        }
            } // end LocalGlobalAmbientPalette CompositionLocalProvider
        }

        var playerAggregatedVersions by remember { mutableStateOf<List<MediaVersionOption>>(emptyList()) }
        var playerVersionsLoading by remember { mutableStateOf(false) }
        val detailMatchedVersions = detailEntries.lastOrNull()?.let { entry ->
            if (entry.versionOptions.any { option ->
                option.item.id == playingSource?.mediaItemId && option.server.id == playingSource.serverId
            }) entry.versionOptions else emptyList()
        }.orEmpty()
        LaunchedEffect(
            inPlayerScreen,
            activePlayingItem?.id,
            activePlayingItem?.serverId,
            settings.showServerAggregation
        ) {
            val target = activePlayingItem
            if (!inPlayerScreen || target == null) {
                playerAggregatedVersions = emptyList()
                playerVersionsLoading = false
                return@LaunchedEffect
            }
            if (detailMatchedVersions.isNotEmpty()) {
                playerAggregatedVersions = detailMatchedVersions
            } else {
                playerAggregatedVersions = emptyList()
            }
            if (!settings.showServerAggregation) {
                playerVersionsLoading = false
                return@LaunchedEffect
            }
            if (detailMatchedVersions.size > 1) {
                playerVersionsLoading = false
                return@LaunchedEffect
            }
            playerVersionsLoading = true
            try {
                serverStore.aggregatePlayerVersions(target) { list ->
                    if (list.isNotEmpty()) {
                        playerAggregatedVersions = list
                    }
                }
            } finally {
                playerVersionsLoading = false
            }
        }
        val effectivePlayerVersions = remember(playerAggregatedVersions, detailMatchedVersions) {
            when {
                playerAggregatedVersions.size >= detailMatchedVersions.size && playerAggregatedVersions.isNotEmpty() -> playerAggregatedVersions
                detailMatchedVersions.isNotEmpty() -> detailMatchedVersions
                else -> playerAggregatedVersions
            }
        }

        // Overlay 3: PlayerScreen
        if (inPlayerScreen) {
            PlayerScreen(
                controller = controller,
                state = playback.value,
                diagnostics = controller.diagnostics.collectAsStateWithLifecycle().value,
                renderConfig = renderConfig,
                activeEngineType = activeEngineType,
                capabilities = capabilities,
                logs = controller.logs.collectAsStateWithLifecycle().value,
                initialShowHud = settings.defaultShowHud,
                settings = settings,
                onUpdateSettings = { transform -> prefs.update(transform) },
                playlist = currentQueue,
                queueLoading = queueLoading,
                availableVersions = effectivePlayerVersions,
                versionsLoading = playerVersionsLoading,
                activeVersionId = activePlayerVersionId,
                onSwitchVersion = switchPlayerVersion,
                onPlayEpisode = { ep -> playServerItem(ep, servers.firstOrNull { it.id == ep.serverId }, null) },
                trackPrefs = trackPrefs,
                isInPipMode = inPipMode,
                fromRotatingDetail = activeFlight != null,
                frameCapturer = frameCapturer,
                isResolvingStream = isResolvingPlaySource,
                recoverServerLine = retry@{ failure ->
                    val original = controller.currentOriginalSource() ?: return@retry false
                    val item = activePlayingItem ?: return@retry false
                    if (!inPlayerScreen || isResolvingPlaySource || item.id != original.mediaItemId || original.isLocalUri) return@retry false
                    if (listOf("401", "403", "404", "410", "AUTH_FAILED", "IDENTITY_MISMATCH", "CDN_EXPIRED", "DECOD", "DV_P5")
                            .any { failure.contains(it, true) }) return@retry false
                    val srv = servers.firstOrNull { it.id == original.serverId } ?: return@retry false
                    if (srv.backupUrls.isEmpty() || srv.publicServerId.isBlank()) return@retry false
                    val resumeAt = maxOf(controller.state.value.positionMs, controller.currentExactPositionMs(), 0L)
                    val engine = activeEngineType
                    val replacement = serverStore.recoverLine(srv, item, original) ?: return@retry false
                    if (controller.currentOriginalSource()?.uri != original.uri || controller.state.value.errorMessage != failure ||
                        controller.activeEngineType.value != engine || activePlayingItem?.id != item.id ||
                        !inPlayerScreen || activeFlight?.exitRequested == true) return@retry false
                    controller.open(replacement, engine, resumeAt,
                        autoFallbackToMpv = settings.enginePreference == com.prism.player.core.settings.EnginePreference.AUTO)
                    true
                },
                suppressCenterLoader = activeFlight != null && activeFlight?.phase != PlaybackTransitionPhase.PLAYING,
                loadingCover = activeFlight?.anchor,
                logoUrl = activePlayerLogoUrl,
                logoTag = activePlayerLogoTag,
                logoItemId = activePlayerLogoItemId,
                activeServer = servers.firstOrNull { it.id == (state.currentSource?.serverId ?: activePlayingItem?.serverId) },
                onEnterPip = { activity.enterPrismPip() },
                onBack = requestExitPlayer
            )
        }

        // Overlay 2.6: 离线下载管理页
        androidx.compose.animation.AnimatedVisibility(
            visible = showDownloadsScreen && !inPlayerScreen,
            enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInHorizontally { it / 6 },
            exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutHorizontally { it / 6 }
        ) {
            DownloadsScreen(
                onBack = { showDownloadsScreen = false },
                onPlayTask = playDownloadedTask
            )
        }

        // Overlay 3.5: Topmost HarmonyOS-style 90° rotate-expand & reverse-collapse playback transition
        activeFlight?.let { flight ->
            PlaybackTransition(
                flight = flight,
                activity = activity,
                windowSize = rootWindowSize,
                isInPipMode = inPipMode,
                onRequestMountPlayer = {
                    inPlayerScreen = true
                    val action = pendingOpenAction
                    pendingOpenAction = null
                    action?.invoke()
                },
                onPauseAndReport = {
                    resolvePlayJob?.cancel()
                    resolvePlayJob = null
                    pendingOpenAction = null
                    isResolvingPlaySource = false
                    reportStopForCurrentPlayback()
                    controller.pause()
                },
                onCaptureLastFrame = {
                    val diagnostics = controller.diagnostics.value
                    val canCapture = com.prism.player.core.player.ExitFrameCapturePolicy.shouldCaptureLastFrame(
                        firstFrameRendered = state.firstFrameRendered,
                        hdrHint = activePlayingItem?.techSpecs?.hdrLabel ?: state.currentSource?.hdrTag,
                        gamma = diagnostics.gamma,
                        primaries = diagnostics.primaries,
                        colormatrix = diagnostics.colormatrix
                    )
                    if (canCapture) {
                        frameCapturer.captureLastFrame(activity = activity, maxLongSide = 960)
                    } else {
                        null
                    }
                },
                onStopAndUnmountPlayer = {
                    activity.restoreSystemBrightness()
                    resolvePlayJob?.cancel()
                    resolvePlayJob = null
                    pendingOpenAction = null
                    isResolvingPlaySource = false
                    activePlayerVersionId = null
                    activePlayerLogoUrl = null
                    activePlayerLogoTag = null
                    activePlayerLogoItemId = null
                    activePlayingItem = null
                    controller.stopPlayback()
                    inPlayerScreen = false
                },
                onFinished = {
                    activity.restoreSystemBrightness()
                    pendingOpenAction = null
                    isResolvingPlaySource = false
                    inPlayerScreen = false
                    activeFlight = null
                    // 兜底：无论正常结束还是中断，强制清空最后一帧并回到 IDLE，严禁转场层残留。
                    playerTransition = PlayerTransitionState()
                    // 收回动画完全结束、卡片复位到原位后，再把刚看过的「继续观看」置前。
                    serverStore.releaseResumeOrderHold()
                },
                onStateChange = { state ->
                    playerTransition = state
                }
            )
        }

    }
}

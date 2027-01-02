package com.prism.player.ui.screens

import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.imePadding
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.net.TrafficStats
import android.net.Uri
import android.os.BatteryManager
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.graphics.SurfaceTexture
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Subtitles
import com.prism.player.core.metadata.BadgePackManager
import com.prism.player.core.metadata.PrismSpecBadge
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import com.prism.player.core.settings.EnginePreference
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.prism.player.core.settings.TapAction
import com.prism.player.core.settings.HoldAction
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.SideEffect
import android.os.Build
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.EnterExitState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import coil.compose.rememberAsyncImagePainter
import com.prism.player.core.cache.ImageCacheHelper
import com.prism.player.core.danmaku.BoundDanmakuSeries
import com.prism.player.core.danmaku.DanmakuAnimeCandidate
import com.prism.player.core.danmaku.DanmakuEngine
import com.prism.player.core.danmaku.DanmakuEpisodeCandidate
import com.prism.player.core.danmaku.DanmakuItem
import com.prism.player.core.player.DanmakuSeriesBindingLogic
import com.prism.player.core.metadata.MediaSegment
import com.prism.player.core.metadata.OnlineSubtitleProvider
import com.prism.player.core.metadata.OnlineSubtitleResult
import com.prism.player.core.metadata.SegmentType
import com.prism.player.core.metadata.SkipSegmentProvider

import com.prism.player.core.player.DiagnosticsSnapshot
import com.prism.player.core.player.DolbyOutputPolicy
import com.prism.player.core.player.ExoDvToneMapMode
import com.prism.player.core.player.DualEngineController
import com.prism.player.core.player.EngineCapabilities
import com.prism.player.core.player.EngineLogLine
import com.prism.player.core.player.EngineType
import com.prism.player.core.player.HwdecMode
import com.prism.player.core.player.PlaybackContentIdentityLogic
import com.prism.player.core.player.PlaybackDiagnosticReport
import com.prism.player.core.player.PlaybackDiagnostics
import com.prism.player.core.player.PlaybackRenderConfig
import com.prism.player.core.player.PlaybackState
import com.prism.player.core.player.SubtitleTimingAndLayoutMath
import com.prism.player.core.player.ToneMappingMode
import com.prism.player.core.player.TrackInfo
import com.prism.player.core.player.TrackMatchingLogic
import com.prism.player.core.player.VideoScaleMode
import com.prism.player.core.player.VideoTransformMath
import com.prism.player.core.player.formatDuration
import com.prism.player.core.server.MediaItem
import com.prism.player.core.server.MediaVersionOption
import com.prism.player.core.server.ServerProtocol
import com.prism.player.core.settings.DanmakuArea
import com.prism.player.core.settings.PlayerOrientation
import com.prism.player.core.settings.PrismSettings
import com.prism.player.ui.components.PlaybackFrameCapturer
import com.prism.player.ui.components.PlaybackSourceAnchor
import com.prism.player.ui.components.buildAnchorCoverRequest
import com.prism.player.core.settings.SeriesTrackPrefs
import com.prism.player.core.settings.SkipBehavior
import com.prism.player.ui.components.DanmakuOverlay
import com.prism.player.ui.components.DiagnosticsHud
import com.prism.player.ui.components.PlayerGlyph
import com.prism.player.ui.components.PrismLoadingIndicator
import com.prism.player.ui.components.PrismPlayerIcon
import kotlin.math.pow
import com.prism.player.ui.components.GlassChip
import com.prism.player.ui.theme.PrismColors
import io.github.peerless2012.ass.media.AssHandler
import io.github.peerless2012.ass.media.widget.AssSubtitleView
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

private val speedMenuOptions = listOf(3.0f, 2.0f, 1.75f, 1.5f, 1.25f, 1.0f, 0.75f, 0.5f)
private val IceBlue = Color(0xFF38BDF8)
private val IceCyan = Color(0xFF7DD3FC)
private val PanelEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

private enum class GestureMode { NONE, BRIGHTNESS, VOLUME, SEEK, LONG_PRESS }

private enum class PlayerMenuPage(val title: String, val anchorBottom: Boolean) {
    SKIP("片头片尾", false),
    DANMAKU("弹幕", false),
    ENGINE("播放内核", false),
    ASPECT("画幅", false),
    MORE("更多设置", false),
    IMAGE_ENHANCE("画质增强", false),
    TIMER("定时关闭", false),
    DIAGNOSTICS("播放诊断", false),
    RESOURCES("播放资源", true),
    SPEED("倍速", true),
    EPISODES("选集", true),
    AUDIO("音轨", true),
    SUBTITLE("字幕", true)
}

private enum class DanmakuPanelPage { ROOT, SEARCH, DISPLAY, BLOCK }
private enum class SubtitlePanelPage { ROOT, EMBEDDED, SEARCH, DISPLAY }

private data class SkipUndoState(
    val type: SegmentType,
    val restorePosMs: Long,
    val token: Long
)

/**
 * 精准视频画幅容器（不改动底层播放逻辑）：
 * - 默认持有唯一 SurfaceView（正常播放、HDR/DV、VideoFrost、退场抓帧全走 SurfaceView）；
 * - 仅当普通 Media3（非 GPU RPU）启用旋转或镜像时按需切换至 TextureView（SurfaceView 在 SurfaceFlinger 中忽略旋转/负缩放镜像）；
 * - AssSubtitleView 始终按未旋转/未裁剪的 fitBoxW × fitBoxH 居中测量，不随 FILL 或自由缩放变形/放大。
 */
private class PrismVideoContainer(
    context: Context,
    private var assHandler: AssHandler,
    private val onAttachSurface: (Surface, Int, Int) -> Unit,
    private val onResizeSurface: (Int, Int) -> Unit,
    private val onDetachSurface: () -> Unit,
    private val onSurfaceViewBindingChanged: (SurfaceView?) -> Unit,
    private val onAssOverlaySizeChanged: (Int, Int) -> Unit = { _, _ -> }
) : FrameLayout(context) {
    val surfaceView: SurfaceView = SurfaceView(context)
    val textureView: TextureView = TextureView(context)
    private var assSubtitleView = AssSubtitleView(context, assHandler)
    private var lastReportedAssW: Int = 0
    private var lastReportedAssH: Int = 0

    private var cropPillars = false
    private var useContainerAspect: Boolean = false
    private var showAssOverlay: Boolean = false
    private var videoW: Int = 0
    private var videoH: Int = 0
    private var pixelRatio: Float = 1.0f
    private var scaleMode: VideoScaleMode = VideoScaleMode.FIT
    private var videoZoom: Float = 1.0f
    private var rotationDeg: Int = 0
    private var mirrorX: Boolean = false
    private var useTextureOutput: Boolean = false
    private var ownedTextureSurface: Surface? = null

    init {
        setBackgroundColor(AndroidColor.BLACK)
        clipChildren = true
        addView(surfaceView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
        textureView.visibility = View.GONE
        addView(textureView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))
        assSubtitleView.visibility = View.GONE
        addView(assSubtitleView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER))

        surfaceView.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                if (!useTextureOutput) {
                    onSurfaceViewBindingChanged(surfaceView)
                    onAttachSurface(holder.surface, surfaceView.width, surfaceView.height)
                }
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                if (!useTextureOutput) {
                    onResizeSurface(width, height)
                }
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                onSurfaceViewBindingChanged(null)
                if (!useTextureOutput) {
                    onDetachSurface()
                }
            }
        })

        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
                releaseOwnedTextureSurface()
                if (useTextureOutput) {
                    val surf = Surface(st)
                    ownedTextureSurface = surf
                    onAttachSurface(surf, width, height)
                }
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) {
                if (useTextureOutput) {
                    onResizeSurface(width, height)
                }
            }

            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                val hadTexture = useTextureOutput
                releaseOwnedTextureSurface()
                if (hadTexture) {
                    onDetachSurface()
                }
                return true
            }

            override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
        }
    }

    // 片源解析期间视频容器可能已经挂载，切换渲染方式只替换字幕层。
    fun bindAssHandler(handler: AssHandler) {
        if (assHandler === handler) return
        val params = assSubtitleView.layoutParams
        removeView(assSubtitleView)
        assHandler = handler
        assSubtitleView = AssSubtitleView(context, handler).apply { visibility = View.GONE }
        addView(assSubtitleView, params)
        lastReportedAssW = 0
        lastReportedAssH = 0
    }

    private fun releaseOwnedTextureSurface() {
        val old = ownedTextureSurface
        ownedTextureSurface = null
        runCatching { old?.release() }
    }

    override fun onDetachedFromWindow() {
        releaseOwnedTextureSurface()
        super.onDetachedFromWindow()
    }

    fun updateAspect(
        cropPillars: Boolean,
        useContainerAspect: Boolean,
        showAssOverlay: Boolean,
        videoW: Int,
        videoH: Int,
        pixelRatio: Float,
        scaleMode: VideoScaleMode,
        videoZoom: Float,
        rotationDeg: Int,
        mirrorX: Boolean,
        subPosPct: Int = 90
    ) {
        val targetAssVis = if (showAssOverlay) View.VISIBLE else View.GONE
        val targetTranslationY = ((subPosPct.coerceIn(50, 100) - 90) * 2.2f * resources.displayMetrics.density)
        val maxShift = (height.takeIf { it > 0 }?.times(0.32f) ?: 400f)
        assSubtitleView.translationY = targetTranslationY.coerceIn(-maxShift, maxShift)
        if (this.showAssOverlay != showAssOverlay || assSubtitleView.visibility != targetAssVis) {
            this.showAssOverlay = showAssOverlay
            assSubtitleView.visibility = targetAssVis
            if (showAssOverlay && assSubtitleView.width > 0 && assSubtitleView.height > 0) {
                onAssOverlaySizeChanged(assSubtitleView.width, assSubtitleView.height)
                assSubtitleView.invalidate()
            }
        }
        val normRot = VideoTransformMath.normalizeRotationDeg(rotationDeg)
        val safePar = if (pixelRatio > 0.05f && pixelRatio.isFinite()) pixelRatio else 1.0f
        val safeZoom = videoZoom.coerceIn(0.25f, 4.0f)
        val wantTexture = useContainerAspect && (normRot != 0 || mirrorX)
        val outputChanged = wantTexture != this.useTextureOutput
        if (!outputChanged &&
            this.cropPillars == cropPillars &&
            this.useContainerAspect == useContainerAspect &&
            this.videoW == videoW &&
            this.videoH == videoH &&
            abs(this.pixelRatio - safePar) < 0.001f &&
            this.scaleMode == scaleMode &&
            abs(this.videoZoom - safeZoom) < 0.001f &&
            this.rotationDeg == normRot &&
            this.mirrorX == mirrorX
        ) {
            return
        }
        this.cropPillars = cropPillars
        this.useContainerAspect = useContainerAspect
        this.videoW = videoW
        this.videoH = videoH
        this.pixelRatio = safePar
        this.scaleMode = scaleMode
        this.videoZoom = safeZoom
        this.rotationDeg = normRot
        this.mirrorX = mirrorX

        if (outputChanged) {
            this.useTextureOutput = wantTexture
            if (wantTexture) {
                onSurfaceViewBindingChanged(null)
                textureView.visibility = View.VISIBLE
                surfaceView.visibility = View.GONE
                val st = textureView.surfaceTexture
                if (textureView.isAvailable && st != null) {
                    releaseOwnedTextureSurface()
                    val surf = Surface(st)
                    ownedTextureSurface = surf
                    onAttachSurface(surf, textureView.width, textureView.height)
                }
            } else {
                val oldTex = ownedTextureSurface
                ownedTextureSurface = null
                surfaceView.visibility = View.VISIBLE
                textureView.visibility = View.GONE
                textureView.rotation = 0f
                textureView.scaleX = 1f
                textureView.scaleY = 1f
                val holderSurf = surfaceView.holder.surface
                if (holderSurf != null && holderSurf.isValid) {
                    onSurfaceViewBindingChanged(surfaceView)
                    onAttachSurface(holderSurf, surfaceView.width, surfaceView.height)
                }
                runCatching { oldTex?.release() }
            }
        }
        requestLayout()
    }

    private fun computeBox(containerW: Int, containerH: Int, videoAspect: Float, mode: VideoScaleMode): Pair<Int, Int> {
        if (videoAspect <= 0f || !videoAspect.isFinite()) return containerW to containerH
        val screenAspect = containerW.toFloat() / containerH.toFloat()
        if (screenAspect <= 0f) return containerW to containerH
        return when (mode) {
            VideoScaleMode.FIT -> {
                if (videoAspect > screenAspect) {
                    containerW to (containerW / videoAspect).roundToInt().coerceAtLeast(1)
                } else {
                    (containerH * videoAspect).roundToInt().coerceAtLeast(1) to containerH
                }
            }
            VideoScaleMode.FILL -> {
                if (videoAspect > screenAspect) {
                    (containerH * videoAspect).roundToInt().coerceAtLeast(1) to containerH
                } else {
                    containerW to (containerW / videoAspect).roundToInt().coerceAtLeast(1)
                }
            }
            VideoScaleMode.STRETCH -> containerW to containerH
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val containerW = View.MeasureSpec.getSize(widthMeasureSpec).coerceAtLeast(1)
        val containerH = View.MeasureSpec.getSize(heightMeasureSpec).coerceAtLeast(1)

        val hasDims = videoW > 0 && videoH > 0
        val encodedAspect = if (hasDims) (videoW.toFloat() * pixelRatio) / videoH.toFloat() else 0f
        val videoAspect = if (hasDims) {
            if (cropPillars) minOf(encodedAspect, 4f / 3f) else encodedAspect
        } else 0f

        var (fitBoxW, fitBoxH) = if (hasDims) computeBox(containerW, containerH, videoAspect, VideoScaleMode.FIT) else (containerW to containerH)
        if (hasDims && cropPillars && videoAspect > 0f) {
            fitBoxW = (fitBoxW * encodedAspect / videoAspect).roundToInt().coerceAtLeast(1)
        }

        val surfW: Int
        val surfH: Int
        if (!useContainerAspect) {
            surfW = containerW
            surfH = containerH
            surfaceView.scaleX = 1f
            surfaceView.scaleY = 1f
            surfaceView.rotation = 0f
        } else {
            var (boxW, boxH) = if (hasDims) computeBox(containerW, containerH, videoAspect, scaleMode) else (containerW to containerH)
            if (hasDims && cropPillars && videoAspect > 0f) {
                boxW = (boxW * encodedAspect / videoAspect).roundToInt().coerceAtLeast(1)
            }
            surfW = (boxW * videoZoom).roundToInt().coerceAtLeast(1)
            surfH = (boxH * videoZoom).roundToInt().coerceAtLeast(1)
            surfaceView.scaleX = 1f
            surfaceView.scaleY = 1f
            surfaceView.rotation = 0f
        }
        surfaceView.measure(
            View.MeasureSpec.makeMeasureSpec(surfW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(surfH, View.MeasureSpec.EXACTLY)
        )

        if (useContainerAspect && useTextureOutput) {
            val swapped = VideoTransformMath.isSwappedAspect(rotationDeg)
            val visualAspect = if (hasDims && videoAspect > 0f) {
                if (swapped) 1f / videoAspect else videoAspect
            } else 0f
            val (visW, visH) = if (hasDims) computeBox(containerW, containerH, visualAspect, scaleMode) else (containerW to containerH)
            val texW = if (swapped) visH else visW
            val texH = if (swapped) visW else visH
            textureView.measure(
                View.MeasureSpec.makeMeasureSpec(texW.coerceAtLeast(1), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(texH.coerceAtLeast(1), View.MeasureSpec.EXACTLY)
            )
            textureView.rotation = rotationDeg.toFloat()
            val (sx, sy) = VideoTransformMath.viewScaleForTransform(rotationDeg, mirrorX, videoZoom)
            textureView.scaleX = sx
            textureView.scaleY = sy
        } else {
            textureView.measure(
                View.MeasureSpec.makeMeasureSpec(containerW, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(containerH, View.MeasureSpec.EXACTLY)
            )
            textureView.rotation = 0f
            textureView.scaleX = 1f
            textureView.scaleY = 1f
        }

        // AssSubtitleView is always locked to the un-rotated, un-zoomed FIT box so ASS never stretches or scales wildly.
        assSubtitleView.measure(
            View.MeasureSpec.makeMeasureSpec(fitBoxW.coerceAtMost(containerW).coerceAtLeast(1), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(fitBoxH.coerceAtMost(containerH).coerceAtLeast(1), View.MeasureSpec.EXACTLY)
        )
        setMeasuredDimension(containerW, containerH)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val cw = right - left
        val ch = bottom - top
        val sw = surfaceView.measuredWidth
        val sh = surfaceView.measuredHeight
        surfaceView.layout((cw - sw) / 2, (ch - sh) / 2, (cw - sw) / 2 + sw, (ch - sh) / 2 + sh)

        val tw = textureView.measuredWidth
        val th = textureView.measuredHeight
        textureView.layout((cw - tw) / 2, (ch - th) / 2, (cw - tw) / 2 + tw, (ch - th) / 2 + th)

        val aw = assSubtitleView.measuredWidth
        val ah = assSubtitleView.measuredHeight
        assSubtitleView.layout((cw - aw) / 2, (ch - ah) / 2, (cw - aw) / 2 + aw, (ch - ah) / 2 + ah)
        if (aw > 0 && ah > 0 && (aw != lastReportedAssW || ah != lastReportedAssH)) {
            lastReportedAssW = aw
            lastReportedAssH = ah
            onAssOverlaySizeChanged(aw, ah)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerScreen(
    controller: DualEngineController,
    state: PlaybackState,
    diagnostics: DiagnosticsSnapshot,
    renderConfig: PlaybackRenderConfig,
    activeEngineType: EngineType,
    capabilities: EngineCapabilities,
    logs: List<EngineLogLine>,
    initialShowHud: Boolean,
    settings: PrismSettings = PrismSettings(),
    onUpdateSettings: ((PrismSettings) -> PrismSettings) -> Unit = {},
    playlist: List<MediaItem> = emptyList(),
    queueLoading: Boolean = false,
    availableVersions: List<MediaVersionOption> = emptyList(),
    versionsLoading: Boolean = false,
    activeVersionId: String? = null,
    onSwitchVersion: ((MediaVersionOption) -> Unit)? = null,
    onPlayEpisode: ((MediaItem) -> Unit)? = null,
    trackPrefs: SeriesTrackPrefs? = null,
    isInPipMode: Boolean = false,
    fromRotatingDetail: Boolean = false,
    frameCapturer: PlaybackFrameCapturer? = null,
    isResolvingStream: Boolean = false,
    recoverServerLine: suspend (String) -> Boolean = { false },
    suppressCenterLoader: Boolean = false,
    loadingCover: PlaybackSourceAnchor? = null,
    logoUrl: String? = null,
    logoTag: String? = null,
    logoItemId: String? = null,
    activeServer: com.prism.player.core.server.MediaServerConfig? = null,
    onEnterPip: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val audioManager = remember(context) { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember(audioManager) { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val spacious = LocalConfiguration.current.screenWidthDp >= 540
    val controlSize = if (spacious) 50.dp else 44.dp
    val controlIcon = if (spacious) 27.dp else 24.dp

    // 遵守「默认显示诊断 HUD」设置（用户也可在「更多设置」里实时开关）
    var showHud by remember(initialShowHud) { mutableStateOf(initialShowHud) }
    var showDanmaku by remember { mutableStateOf(settings.danmakuEnabled) }
    var showControls by remember { mutableStateOf(true) }
    var isScreenLocked by remember { mutableStateOf(false) }
    var videoScaleMode by remember { mutableStateOf(VideoScaleMode.FIT) }
    // 稳定的逻辑视频身份键：切核（Media3 ↔ MPV）时 URI 会变成 302 CDN 或 /stream.ts ↔ /stream.m2ts，
    // 且瞬间可能为 null，使用此稳定键保证弹幕、片头片尾、搜索词等在切核时不丢失、不重复请求。
    val logicalSource = state.currentSource ?: controller.currentOriginalSource()
    var stableContentKey by remember { mutableStateOf<String?>(null) }
    val computedContentKey = PlaybackContentIdentityLogic.stableItemKey(logicalSource)
    if (computedContentKey != null && computedContentKey != stableContentKey) {
        stableContentKey = computedContentKey
    }
    var cropPillars by remember(stableContentKey) { mutableStateOf(false) }
    LaunchedEffect(activeEngineType, state.currentSource?.uri, videoScaleMode) {
        controller.setVideoScaleMode(videoScaleMode)
    }
    var videoZoom by remember { mutableFloatStateOf(1.0f) }
    val animatedVideoZoom by animateFloatAsState(
        targetValue = videoZoom,
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "playerVideoZoom"
    )
    var videoRotationDeg by remember { mutableFloatStateOf(0f) }
    var videoMirrorX by remember { mutableStateOf(false) }
    val nativeTransform = activeEngineType == EngineType.MPV || state.gpuScalesVideo
    val surfaceZoom = if (nativeTransform) 1f else animatedVideoZoom
    LaunchedEffect(nativeTransform, activeEngineType, animatedVideoZoom, state.currentSource?.uri, state.isPlaying) {
        if (nativeTransform) controller.setNativeZoom(animatedVideoZoom)
    }
    LaunchedEffect(activeEngineType, state.currentSource?.uri, videoRotationDeg, videoMirrorX) {
        controller.setVideoTransform(videoRotationDeg.toInt(), videoMirrorX)
    }
    DisposableEffect(controller) {
        onDispose {
            controller.setNativeZoom(1f)
            controller.setVideoTransform(0, false)
            if (!isInPipMode) {
                controller.pause()
            }
        }
    }
    var sleepTimerOption by remember { mutableIntStateOf(0) }
    var sleepRemainingSec by remember { mutableIntStateOf(0) }
    var autoPlayedCount by remember { mutableIntStateOf(0) }
    var menuPage by remember { mutableStateOf<PlayerMenuPage?>(null) }
    var renderedTopMenu by remember { mutableStateOf<PlayerMenuPage?>(null) }
    var renderedBottomMenu by remember { mutableStateOf<PlayerMenuPage?>(null) }
    var topOrigin by remember { mutableStateOf<Rect?>(null) }
    var bottomOrigin by remember { mutableStateOf<Rect?>(null) }
    val toolsScroll = rememberScrollState()
    var dmSubPage by remember { mutableStateOf(DanmakuPanelPage.ROOT) }
    var logoLoadFailed by remember(logoUrl) { mutableStateOf(false) }

    val restoreSystemBrightness: () -> Unit = {
        activity?.window?.let { win ->
            val attrs = win.attributes
            if (attrs.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                win.attributes = attrs
            }
        }
    }

    // 实时网速、电量与时钟（开屏加载、缓冲或控条/菜单显示时采样，播放且隐藏控条即停）
    var liveNetSpeedText by remember { mutableStateOf("") }
    var liveBatteryPct by remember { mutableIntStateOf(-1) }
    var liveBatteryCharging by remember { mutableStateOf(false) }
    var liveClockText by remember { mutableStateOf("") }
    val batteryManager = remember(context) { context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager }
    val isLoadingOrBuffering = isResolvingStream || !state.firstFrameRendered || state.isBuffering
    val speedSourceKey = state.currentSource?.uri.orEmpty()
    val speedSmoother = remember(speedSourceKey) {
        com.prism.player.core.player.NetworkSpeedSmoother(windowMs = 2500L, holdZeroMs = 1600L)
    }
    LaunchedEffect(speedSourceKey) {
        liveNetSpeedText = if (isLoadingOrBuffering) "连接中…" else ""
    }
    LaunchedEffect(showControls, menuPage != null, isLoadingOrBuffering, isInPipMode, speedSourceKey) {
        if ((!showControls && menuPage == null && !isLoadingOrBuffering) || isInPipMode) return@LaunchedEffect
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val uid = Process.myUid()
        val isLoopback = speedSourceKey.startsWith("http://127.0.0.1:")
        var prevRemoteBytes = com.prism.player.core.player.PrismNetworkMeter.totalRemoteBytes()
        var prevUidBytes = TrafficStats.getUidRxBytes(uid)
        var combinedCumulative = 0L
        speedSmoother.reset()
        // Baseline tick
        speedSmoother.sample(System.currentTimeMillis(), 0L)
        while (true) {
            liveClockText = timeFmt.format(Date())
            val pct = runCatching {
                batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            }.getOrDefault(-1)
            if (pct in 0..100) liveBatteryPct = pct
            liveBatteryCharging = runCatching {
                batteryManager?.isCharging == true
            }.getOrDefault(false)
            val nowTs = System.currentTimeMillis()
            val nowRemoteBytes = com.prism.player.core.player.PrismNetworkMeter.totalRemoteBytes()
            val remoteDelta = (nowRemoteBytes - prevRemoteBytes).coerceAtLeast(0L)
            prevRemoteBytes = nowRemoteBytes
            val delta = if (isLoopback) {
                // Loopback ISO proxy: strictly count upstream remote HTTP bytes, never local 127.0.0.1 bursts
                remoteDelta
            } else {
                val nowUidBytes = TrafficStats.getUidRxBytes(uid)
                val uidDelta = if (prevUidBytes >= 0L && nowUidBytes >= prevUidBytes) nowUidBytes - prevUidBytes else 0L
                prevUidBytes = nowUidBytes
                maxOf(remoteDelta, uidDelta)
            }
            combinedCumulative += delta
            val bps = speedSmoother.sample(nowTs, combinedCumulative)
            liveNetSpeedText = com.prism.player.core.player.NetworkSpeedSmoother.formatSpeed(bps, isLoadingOrBuffering)
            delay(if (isLoadingOrBuffering) 500L else 1000L)
        }
    }
    LaunchedEffect(isInPipMode) {
        if (isInPipMode) restoreSystemBrightness()
    }

    LaunchedEffect(menuPage) {
        when (val p = menuPage) {
            null -> Unit
            else -> if (p.anchorBottom) renderedBottomMenu = p else renderedTopMenu = p
        }
        if (menuPage != null && menuPage != PlayerMenuPage.DANMAKU) {
            dmSubPage = DanmakuPanelPage.ROOT
        }
    }

    // 子浮窗展开状态
    var subSubPage by remember { mutableStateOf(SubtitlePanelPage.ROOT) }
    var dmStyleExpanded by remember { mutableStateOf(false) }
    var dmBlockFilterExpanded by remember { mutableStateOf(false) }
    var qualityFilter by remember { mutableStateOf("全部") }

    // 弹幕手动搜索
    var dmSearchKeyword by remember(stableContentKey) {
        mutableStateOf(DanmakuEngine.cleanTitleForDanmaku(logicalSource?.displayName.orEmpty()))
    }
    var episodeFilter by remember(stableContentKey) {
        mutableStateOf(logicalSource?.episodeNumber?.toString().orEmpty())
    }
    var dmSearching by remember { mutableStateOf(false) }
    var dmFinished by remember { mutableStateOf(0) }
    var dmSearchJob by remember { mutableStateOf<Job?>(null) }
    var dmLoadJob by remember { mutableStateOf<Job?>(null) }
    var dmLimit by remember { mutableStateOf(20) }
    var dmCandidates by remember { mutableStateOf<List<DanmakuAnimeCandidate>>(emptyList()) }
    var expandedAnimeKey by remember { mutableStateOf<String?>(null) }
    var dmEpCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var activeManualEpKey by remember(stableContentKey) { mutableStateOf<String?>(null) }
    fun stopSearch() {
        dmSearchJob?.cancel()
        dmSearching = false
    }
    fun resetResults() {
        stopSearch()
        dmFinished = 0
        dmLimit = 20
        dmCandidates = emptyList()
        expandedAnimeKey = null
    }
    LaunchedEffect(menuPage, dmSubPage) {
        if (menuPage != PlayerMenuPage.DANMAKU || dmSubPage != DanmakuPanelPage.SEARCH) stopSearch()
    }
    LaunchedEffect(stableContentKey, settings.danmakuSources, settings.danmakuApiUrl) {
        resetResults()
        dmLoadJob?.cancel()
        dmEpCounts = emptyMap()
    }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var autoHide by remember { mutableStateOf(true) }

    // 在线字幕搜索
    var subSearchVisible by remember { mutableStateOf(false) }
    var subSearchQuery by remember(stableContentKey) {
        mutableStateOf(DanmakuEngine.cleanTitleForDanmaku(logicalSource?.displayName.orEmpty()))
    }
    var subSearching by remember { mutableStateOf(false) }
    var subResults by remember { mutableStateOf<List<OnlineSubtitleResult>>(emptyList()) }

    // 定时关闭倒计时
    LaunchedEffect(sleepTimerOption) {
        if (sleepTimerOption > 0) {
            sleepRemainingSec = sleepTimerOption * 60
            while (sleepRemainingSec > 0) {
                delay(1000L)
                sleepRemainingSec--
            }
            controller.pause()
            sleepTimerOption = 0
            Toast.makeText(context, "定时关闭时间已到，已暂停播放", Toast.LENGTH_SHORT).show()
        } else {
            sleepRemainingSec = 0
        }
    }

    // 控制栏出现时自动避让字幕（MPV 与 Media3 共用持久化 settings.subBottomMargin，切换内核完全同步）
    val controlsVisible = (showControls || menuPage != null) && !isScreenLocked && !isInPipMode
    val controlsGraphicsLayer = androidx.compose.ui.graphics.rememberGraphicsLayer()
    DisposableEffect(frameCapturer, controlsGraphicsLayer) {
        frameCapturer?.controlsLayer = controlsGraphicsLayer
        onDispose {
            if (frameCapturer?.controlsLayer === controlsGraphicsLayer) {
                frameCapturer.controlsLayer = null
            }
            frameCapturer?.controlsVisible = false
        }
    }
    SideEffect {
        frameCapturer?.controlsVisible = controlsVisible
    }
    val persistedSubPosPct = SubtitleTimingAndLayoutMath.bottomMarginPxToSubPos(settings.subBottomMargin)
    val effectiveSubPosPct = if (settings.subAvoidControls && controlsVisible) {
        (persistedSubPosPct - 14).coerceAtLeast(50)
    } else {
        persistedSubPosPct
    }
    LaunchedEffect(controlsVisible, settings.subAvoidControls, persistedSubPosPct, activeEngineType, state.firstFrameRendered) {
        if (activeEngineType == EngineType.MPV) {
            controller.setSubtitlePos(effectiveSubPosPct)
        }
    }

    // 播放中控条自动隐藏
    LaunchedEffect(showControls, state.isPlaying, menuPage, autoHide, isDraggingSlider) {
        if (autoHide && !isDraggingSlider && showControls && state.isPlaying && menuPage == null) {
            delay(4500L)
            showControls = false
        }
    }

    var sliderDragMs by remember { mutableFloatStateOf(0f) }

    // 诊断报告弹窗
    var showDiagDialog by remember { mutableStateOf(false) }
    var diagReport by remember { mutableStateOf<PlaybackDiagnosticReport?>(null) }
    var diagLoading by remember { mutableStateOf(false) }
    var dismissedErrorForUri by remember { mutableStateOf<String?>(null) }

    // 手势状态
    var gestureMode by remember { mutableStateOf(GestureMode.NONE) }
    var brightnessLevel by remember {
        mutableFloatStateOf(activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f }?.let { if (it <= 0.006f) 0f else it } ?: 0.5f)
    }
    var volumeLevel by remember {
        mutableFloatStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume)
    }
    var gestureSeekTargetMs by remember { mutableLongStateOf(0L) }
    var gestureSeekDeltaMs by remember { mutableLongStateOf(0L) }
    var temporarySpeed by remember { mutableFloatStateOf(1f) }
    var speedBeforeLongPress by remember { mutableFloatStateOf(1.0f) }



    val latestState by rememberUpdatedState(state)
    val latestSettings by rememberUpdatedState(settings)

    // 片头片尾跳过
    var segments by remember(stableContentKey) { mutableStateOf<List<MediaSegment>>(emptyList()) }
    var autoSkippedTypes by remember(stableContentKey) { mutableStateOf<Set<SegmentType>>(emptySet()) }
    var pendingSkipUndo by remember(stableContentKey) { mutableStateOf<SkipUndoState?>(null) }
    LaunchedEffect(pendingSkipUndo?.token) {
        if (pendingSkipUndo != null) {
            delay(6500L)
            pendingSkipUndo = null
        }
    }
    LaunchedEffect(stableContentKey, settings.skipSegmentsEnabled, settings.todbBaseUrl, settings.introBase, settings.enableTodbFallback, settings.enableTheIntroDbFallback) {
        val src = logicalSource ?: return@LaunchedEffect
        segments = SkipSegmentProvider.fetchSegments(src, settings)
    }
    val activeSegment = remember(segments, state.positionMs) {
        segments.firstOrNull { state.positionMs in it.startMs..(it.endMs - 1500L) }
    }
    LaunchedEffect(activeSegment?.type, settings.skipBehavior) {
        val seg = activeSegment ?: return@LaunchedEffect
        if (settings.skipBehavior == SkipBehavior.AUTO_SKIP && seg.type !in autoSkippedTypes) {
            autoSkippedTypes = autoSkippedTypes + seg.type
            val restorePos = state.positionMs.coerceIn(seg.startMs, (seg.endMs - 2000L).coerceAtLeast(seg.startMs))
            pendingSkipUndo = SkipUndoState(seg.type, restorePos, System.nanoTime())
            controller.seekTo(seg.endMs)
            Toast.makeText(context, "已自动跳过${seg.type.label} (${seg.source})", Toast.LENGTH_SHORT).show()
        }
    }

    // 按源优先级匹配（以 stableContentKey 为键并维护会话内轻量 LRU 缓存 + 同剧集同源持久化记忆）
    var danmakuItems by remember(stableContentKey) { mutableStateOf<List<DanmakuItem>>(emptyList()) }
    var danmakuStatus by remember(stableContentKey) { mutableStateOf("未启用") }
    val danmakuSeriesKey = remember(logicalSource?.serverId, logicalSource?.seriesId, logicalSource?.mediaItemId, logicalSource?.entryUri) {
        PlaybackContentIdentityLogic.seriesScopeKey(logicalSource)
    }
    val sessionDanmakuCache = remember {
        object : LinkedHashMap<String, Triple<List<DanmakuItem>, String, String?>>(8, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Triple<List<DanmakuItem>, String, String?>>?): Boolean =
                size > 8
        }
    }
    val enabledDanmakuSources = settings.effectiveDanmakuSources()
    val danmakuCacheKey = stableContentKey?.let { key ->
        "$key|${enabledDanmakuSources.joinToString(",") { it.url }}|${settings.danmakuConvertToSimplified}"
    }
    fun bindAnimeEpisode(anime: DanmakuAnimeCandidate, ep: DanmakuEpisodeCandidate) {
        stopSearch()
        dmLoadJob?.cancel()
        val reqContentKey = stableContentKey
        val reqCacheKey = danmakuCacheKey
        val srcSeason = logicalSource?.seasonNumber?.takeIf { it > 0 }
        if (!danmakuSeriesKey.isNullOrBlank()) {
            DanmakuEngine.bindSeries(
                context = context,
                seriesKey = danmakuSeriesKey,
                binding = BoundDanmakuSeries(
                    sourceName = anime.sourceName,
                    sourceUrl = anime.sourceUrl,
                    animeId = anime.animeId,
                    animeTitle = anime.animeTitle,
                    episodes = anime.episodes,
                    isManual = true,
                    seasonNumber = srcSeason
                )
            )
        }
        dmLoadJob = scope.launch {
            danmakuStatus = "正在拉取 ${ep.title}…"
            val (list, msg) = DanmakuEngine.fetchCommentsByEpisodeId(anime.sourceUrl, ep.episodeId, settings.danmakuConvertToSimplified)
            if (reqContentKey != stableContentKey) return@launch
            val displayMsg = if (list.isNotEmpty()) "${anime.sourceName} · ${ep.title} · ${list.size} 条（已记忆同源）" else msg
            danmakuStatus = displayMsg
            if (list.isNotEmpty()) {
                val key = "${anime.sourceUrl}|${ep.episodeId}"
                dmEpCounts = dmEpCounts + (key to list.size)
                activeManualEpKey = key
                danmakuItems = list
                showDanmaku = true
                if (reqCacheKey != null) {
                    sessionDanmakuCache[reqCacheKey] = Triple(list, displayMsg, key)
                }
            }
            Toast.makeText(context, displayMsg, Toast.LENGTH_SHORT).show()
        }
    }
    fun loadDanmakuForCurrent(clearSeriesBinding: Boolean) {
        val src = logicalSource
        if (src != null) {
            if (clearSeriesBinding) {
                DanmakuEngine.clearBoundSeries(context, danmakuSeriesKey)
                danmakuCacheKey?.let { sessionDanmakuCache.remove(it) }
            }
            if (enabledDanmakuSources.isEmpty()) {
                dmLoadJob?.cancel()
                danmakuItems = emptyList()
                danmakuStatus = "未配置启用的弹幕源（设置 → 弹幕管理）"
            } else {
                dmLoadJob?.cancel()
                activeManualEpKey = null
                val reqContentKey = stableContentKey
                val reqCacheKey = danmakuCacheKey
                val reqSeriesKey = danmakuSeriesKey
                dmLoadJob = scope.launch {
                    danmakuStatus = if (!clearSeriesBinding && DanmakuEngine.getBoundSeries(context, reqSeriesKey) != null) {
                        "正在匹配同源弹幕…"
                    } else {
                        "正在并行匹配 ${enabledDanmakuSources.size} 个弹幕源..."
                    }
                    val epItem = playlist.firstOrNull { it.episodeNumber == src.episodeNumber && (src.seasonNumber == null || it.seasonNumber == src.seasonNumber) }
                    val result = DanmakuEngine.fetchFromSources(
                        sources = enabledDanmakuSources,
                        title = epItem?.seriesName?.takeIf { it.isNotBlank() } ?: src.displayName,
                        episodeNumber = epItem?.episodeNumber ?: src.episodeNumber,
                        convertToSimplified = settings.danmakuConvertToSimplified,
                        seasonNumber = epItem?.seasonNumber ?: src.seasonNumber,
                        context = context,
                        seriesKey = reqSeriesKey
                    )
                    if (reqContentKey != stableContentKey) return@launch
                    danmakuItems = result.comments
                    danmakuStatus = result.summary
                    if (reqCacheKey != null && result.comments.isNotEmpty()) {
                        sessionDanmakuCache[reqCacheKey] = Triple(result.comments, result.summary, null)
                    }
                }
            }
        }
    }
    LaunchedEffect(stableContentKey, showDanmaku, settings.danmakuSources, settings.danmakuApiUrl, settings.danmakuConvertToSimplified) {
        if (!showDanmaku || stableContentKey == null) return@LaunchedEffect
        if (danmakuItems.isNotEmpty()) return@LaunchedEffect
        val cached = danmakuCacheKey?.let { sessionDanmakuCache[it] }
        if (cached != null) {
            danmakuItems = cached.first
            danmakuStatus = cached.second
            activeManualEpKey = cached.third
            return@LaunchedEffect
        }
        if (activeManualEpKey == null) {
            loadDanmakuForCurrent(clearSeriesBinding = false)
        }
    }

    // 按剧集记忆音轨/字幕
    val trackKey = state.currentSource?.seriesId?.takeIf { it.isNotBlank() } ?: state.currentSource?.mediaItemId
    // Track IDs are engine-local. Match metadata, and wait independently for audio and subtitles.
    var audioRestored by remember(activeEngineType, state.currentSource?.uri) { mutableStateOf(false) }
    var subRestored by remember(activeEngineType, state.currentSource?.uri, settings.preferredSubLang, settings.enableEmbeddedSubtitles) { mutableStateOf(false) }
    LaunchedEffect(activeEngineType, state.currentSource?.uri, state.audioTracks, state.subtitleTracks, settings.rememberSeriesTracks, settings.preferredSubLang, settings.enableEmbeddedSubtitles) {
        val uri = state.currentSource?.uri ?: return@LaunchedEffect
        if (controller.activeEngine().state.value.currentSource?.uri != uri) return@LaunchedEffect
        val saved = if (settings.rememberSeriesTracks && trackKey != null) trackPrefs?.get(trackKey) else null
        val carry = controller.trackTransfer?.takeIf { it.uri == uri && it.target == activeEngineType }
        if (!audioRestored && state.audioTracks.isNotEmpty()) {
            val track = carry?.audio
            val match = matchTrack(
                state.audioTracks,
                track?.language ?: saved?.audioLang.orEmpty(),
                track?.rawTitle?.ifBlank { track.title } ?: saved?.audioTitle.orEmpty(),
                track?.codec ?: saved?.audioCodec.orEmpty()
            )
            if (match != null) {
                audioRestored = true
                controller.consumeTrackTransfer(uri, activeEngineType, isAudio = true)
                if (!match.isSelected) controller.selectAudioTrack(match.id)
            }
        }
        if (!subRestored && state.subtitleTracks.isNotEmpty()) {
            val track = carry?.subtitle
            if (settings.preferredSubLang == "off" || (track?.isOff ?: (saved?.subOff == true))) {
                subRestored = true
                controller.consumeTrackTransfer(uri, activeEngineType, isAudio = false)
                controller.selectSubtitleTrack("no")
            } else {
                val match = matchTrack(
                    state.subtitleTracks,
                    track?.language ?: saved?.subLang.orEmpty(),
                    track?.rawTitle?.ifBlank { track.title } ?: saved?.subTitle.orEmpty(),
                    track?.codec ?: saved?.subCodec.orEmpty()
                ) ?: if (settings.enableEmbeddedSubtitles && settings.preferredSubLang != "auto") {
                    state.subtitleTracks.filterNot { it.isOff }
                        .mapNotNull { t ->
                            val rank = TrackMatchingLogic.subtitlePreferenceScore(settings.preferredSubLang, t.language, t.rawTitle)
                            if (rank > 0) t to rank else null
                        }.maxByOrNull { it.second }?.first
                } else null
                if (match != null) {
                    subRestored = true
                    controller.consumeTrackTransfer(uri, activeEngineType, isAudio = false)
                    if (!match.isSelected) controller.selectSubtitleTrack(match.id)
                } else if (settings.preferredSubLang != "auto" && settings.enableEmbeddedSubtitles &&
                    state.subtitleTracks.any { !it.isOff } &&
                    state.subtitleTracks.filterNot { it.isOff }.all { it.codec.contains("pgs", true) } &&
                    state.subtitleTracks.any { !it.isOff && it.isSelected }
                ) {
                    controller.selectSubtitleTrack("no")
                }
            }
        }
    }

    // 上一集 / 下一集计算
    val currentPlaylistIdx = remember(playlist, state.currentSource?.mediaItemId) {
        val curId = state.currentSource?.mediaItemId ?: return@remember -1
        playlist.indexOfFirst { it.id == curId }
    }
    val prevEpisode = remember(playlist, currentPlaylistIdx) {
        if (currentPlaylistIdx > 0) playlist[currentPlaylistIdx - 1] else null
    }
    val nextEpisode = remember(playlist, currentPlaylistIdx) {
        if (currentPlaylistIdx >= 0 && currentPlaylistIdx + 1 < playlist.size) playlist[currentPlaylistIdx + 1] else null
    }
    var nextCountdownCancelled by remember(stableContentKey) { mutableStateOf(false) }
    var nextCountdownSec by remember(stableContentKey) { mutableIntStateOf(5) }
    val showNextBanner = settings.autoPlayNextEpisode && nextEpisode != null && onPlayEpisode != null &&
        (settings.autoPlayNextLimit <= 0 || autoPlayedCount < settings.autoPlayNextLimit) &&
        !nextCountdownCancelled &&
        (state.isEnded || (state.durationMs > 30_000L && state.positionMs >= state.durationMs - 10_000L && state.isPlaying))
    LaunchedEffect(showNextBanner, nextEpisode?.id) {
        if (!showNextBanner) return@LaunchedEffect
        if (sleepTimerOption == -1) {
            controller.pause()
            sleepTimerOption = 0
            Toast.makeText(context, "已播完本集，定时关闭已暂停", Toast.LENGTH_SHORT).show()
            return@LaunchedEffect
        }
        val targetEp = nextEpisode
        val playFn = onPlayEpisode
        nextCountdownSec = 5
        while (nextCountdownSec > 0) {
            delay(1000L)
            nextCountdownSec--
        }
        autoPlayedCount++
        playFn(targetEp)
    }

    var triedBackup by remember(state.currentSource?.serverId, state.currentSource?.mediaItemId) { mutableStateOf(false) }
    var checkingLine by remember { mutableStateOf(false) }
    LaunchedEffect(state.errorMessage, state.currentSource?.uri, isResolvingStream) {
        val err = state.errorMessage
        val uri = state.currentSource?.uri
        if (isResolvingStream || err.isNullOrBlank() || uri == null) {
            showDiagDialog = false
            return@LaunchedEffect
        }
        if (!triedBackup) {
            triedBackup = true
            checkingLine = true
            val recovered = try {
                recoverServerLine(err)
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                throw cancel
            } catch (_: Exception) {
                false
            } finally {
                checkingLine = false
            }
            if (recovered) return@LaunchedEffect
        }
        if (dismissedErrorForUri != uri) showDiagDialog = true
    }
    LaunchedEffect(state.currentSource?.uri, isResolvingStream) {
        val uri = state.currentSource?.uri ?: return@LaunchedEffect
        if (isResolvingStream) return@LaunchedEffect
        delay(18_000L)
        val st = latestState
        if (!checkingLine && st.currentSource?.uri == uri && !st.isPlaying && st.positionMs == 0L && st.videoWidth == 0 && dismissedErrorForUri != uri) {
            showDiagDialog = true
        }
    }
    LaunchedEffect(showDiagDialog) {
        if (showDiagDialog) {
            diagLoading = true
            diagReport = PlaybackDiagnostics.buildDiagnosticReport(
                source = state.currentSource,
                engineType = activeEngineType,
                renderConfig = renderConfig,
                diagnostics = diagnostics,
                logs = logs,
                errorMessage = state.errorMessage
            )
            diagLoading = false
        }
    }

    // 屏幕常亮与横屏沉浸（退出时强制恢复系统亮度；若由 90° 转场容器接管，则方向与系统栏恢复由 PlaybackTransition 在黑幕下统一处理）
    DisposableEffect(activity, fromRotatingDetail) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            restoreSystemBrightness()
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (!fromRotatingDetail) {
                activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                activity?.window?.let { win ->
                    val ic = WindowCompat.getInsetsController(win, win.decorView)
                    ic.show(WindowInsetsCompat.Type.systemBars())
                }
            }
            controller.recordCurrentProgress()
        }
    }
    DisposableEffect(activity, isInPipMode, settings.playerOrientation, fromRotatingDetail) {
        val win = activity?.window
        if (win != null && !isInPipMode) {
            val ic = WindowCompat.getInsetsController(win, win.decorView)
            if (!fromRotatingDetail) {
                activity.requestedOrientation = when (settings.playerOrientation) {
                    PlayerOrientation.SENSOR_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    PlayerOrientation.AUTO_LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
                    PlayerOrientation.FOLLOW_SYSTEM -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                    PlayerOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            }
            ic.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            ic.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {}
    }

    BackHandler(enabled = !isInPipMode) {
        when {
            showDiagDialog -> {
                dismissedErrorForUri = state.currentSource?.uri
                showDiagDialog = false
            }
            menuPage == PlayerMenuPage.DANMAKU && dmSubPage != DanmakuPanelPage.ROOT -> dmSubPage = DanmakuPanelPage.ROOT
            menuPage == PlayerMenuPage.TIMER || menuPage == PlayerMenuPage.DIAGNOSTICS ||
                menuPage == PlayerMenuPage.RESOURCES -> menuPage = null
            menuPage != null -> menuPage = null
            else -> {
                controller.pause()
                restoreSystemBrightness()
                onBack()
            }
        }
    }

    val externalSubPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            controller.addExternalSubtitle(context, uri.toString())
        }
    }

    val durationMs = state.durationMs.coerceAtLeast(1L)
    val displayPosMs = if (isDraggingSlider) sliderDragMs.toLong() else state.positionMs.coerceIn(0L, durationMs)
    val title = state.currentSource?.displayName ?: if (isResolvingStream) "" else "棱镜播放器"
    val bufferedMs = remember(state.bufferedMs, state.positionMs, diagnostics.demuxerCacheDuration, durationMs) {
        if (state.bufferedMs > 0L) {
            state.bufferedMs.coerceIn(0L, durationMs)
        } else {
            val sec = diagnostics.demuxerCacheDuration.toDoubleOrNull() ?: 0.0
            (state.positionMs + (sec * 1000.0).toLong()).coerceIn(0L, durationMs)
        }
    }

    val assHandler by controller.media3Engine.activeAssHandler.collectAsState()
    val hasActiveAssTrack by controller.media3Engine.hasActiveAssTrack.collectAsState()
    val useContainerAspect = activeEngineType == EngineType.MEDIA3 && !state.gpuScalesVideo
    val glassEnabled = com.prism.player.ui.components.LocalGlassOptions.current.enabled
    val videoFrost = rememberVideoFrost(
        source = state.currentSource?.uri,
        visible = glassEnabled && (showControls || menuPage != null || gestureMode != GestureMode.NONE || isDraggingSlider || activeSegment != null || pendingSkipUndo != null) && !isScreenLocked && !isInPipMode,
        playing = state.isPlaying,
        snapshotKey = menuPage ?: (if (gestureMode != GestureMode.NONE) "hud_$gestureMode" else if (showControls) "controls" else if (activeSegment != null) "skip" else if (pendingSkipUndo != null) "skip_undo" else null)
    )
    val videoBackdrop = rememberVideoFrostBackdrop(videoFrost)
    val videoSurface: @Composable (Modifier) -> Unit = { mod ->
        AndroidView(
            modifier = mod.clipToBounds(),
            factory = { ctx ->
                PrismVideoContainer(
                    context = ctx,
                    assHandler = assHandler,
                    onAttachSurface = { surf, w, h -> controller.attachSurface(surf, w, h) },
                    onResizeSurface = { w, h -> controller.resizeSurface(w, h) },
                    onDetachSurface = { controller.detachSurface() },
                    onSurfaceViewBindingChanged = { sv ->
                        videoFrost.surface = sv
                        frameCapturer?.surfaceView = sv
                    },
                    onAssOverlaySizeChanged = { w, h ->
                        controller.media3Engine.updateAssOverlaySize(w, h)
                    }
                )
            },
            update = { container ->
                container.bindAssHandler(assHandler)
                container.updateAspect(
                    cropPillars = cropPillars,
                    useContainerAspect = useContainerAspect,
                    showAssOverlay = activeEngineType == EngineType.MEDIA3 && hasActiveAssTrack && state.currentSource != null,
                    videoW = state.videoWidth,
                    videoH = state.videoHeight,
                    pixelRatio = state.videoPixelWidthHeightRatio,
                    scaleMode = videoScaleMode,
                    videoZoom = surfaceZoom,
                    rotationDeg = if (nativeTransform) 0 else videoRotationDeg.toInt(),
                    mirrorX = if (nativeTransform) false else videoMirrorX,
                    subPosPct = effectiveSubPosPct
                )
            }
        )
    }

    LaunchedEffect(menuPage, showControls) {
        if (menuPage != null || !showControls) isDraggingSlider = false
    }
    val gestureModifier = if (isInPipMode || menuPage != null || showDiagDialog) Modifier else Modifier
        .pointerInput(isScreenLocked) {
            detectTapGestures(
                onTap = {
                    if (menuPage != null) menuPage = null
                    else showControls = !showControls
                },
                onDoubleTap = { offset ->
                    if (isScreenLocked) return@detectTapGestures
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val bwdMs = latestSettings.seekBackwardSeconds.coerceIn(5, 60) * 1000L
                    val fwdMs = latestSettings.seekForwardSeconds.coerceIn(5, 60) * 1000L
                    val action = when {
                        !latestSettings.doubleTapSeek -> TapAction.PLAY
                        offset.x < w / 3 -> latestSettings.tapLeft
                        offset.x > w * 2 / 3 -> latestSettings.tapRight
                        else -> TapAction.PLAY
                    }
                    when (action) {
                        TapAction.BACK -> controller.seekTo((latestState.positionMs - bwdMs).coerceAtLeast(0))
                        TapAction.FORWARD -> controller.seekTo(latestState.positionMs + fwdMs)
                        TapAction.PLAY -> controller.togglePlayPause()
                        TapAction.OFF -> Unit
                    }
                },
                onLongPress = { point ->
                    if (isScreenLocked) return@detectTapGestures
                    temporarySpeed = when (if (point.x < size.width / 2f) latestSettings.holdLeft else latestSettings.holdRight) {
                        HoldAction.OFF -> return@detectTapGestures
                        HoldAction.FAST -> latestSettings.longPressSpeed
                        HoldAction.SLOW -> latestSettings.slowSpeed
                    }
                    speedBeforeLongPress = latestState.speed
                    gestureMode = GestureMode.LONG_PRESS
                    controller.setSpeed(temporarySpeed)
                },
                onPress = {
                    try { tryAwaitRelease() } finally {
                        if (gestureMode == GestureMode.LONG_PRESS) {
                            controller.setSpeed(speedBeforeLongPress)
                            gestureMode = GestureMode.NONE
                        }
                    }
                }
            )
        }
        .pointerInput(isScreenLocked, settings.holdSlide) {
            if (isScreenLocked || !settings.holdSlide) return@pointerInput
            awaitEachGesture {
                val pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial
                val down = awaitFirstDown(requireUnconsumed = false, pass = pass)
                var anchorY = down.position.y
                while (true) {
                    val p = awaitPointerEvent(pass).changes.firstOrNull { it.id == down.id } ?: break
                    if (!p.pressed) break
                    if (gestureMode != GestureMode.LONG_PRESS) { anchorY = p.position.y; continue }
                    val steps = ((anchorY - p.position.y) / 24.dp.toPx()).toInt()
                    if (steps != 0) {
                        anchorY -= steps * 24.dp.toPx()
                        temporarySpeed = (temporarySpeed + steps * .25f).coerceIn(.25f, 4f)
                        controller.setSpeed(temporarySpeed)
                    }
                    p.consume()
                }
            }
        }
        .pointerInput(isScreenLocked, settings.swipeLevels) {
            if (isScreenLocked || !settings.swipeLevels) return@pointerInput
            detectVerticalDragGestures(
                onDragStart = { start ->
                    val isLeft = start.x < size.width / 2f
                    gestureMode = if (isLeft) GestureMode.BRIGHTNESS else GestureMode.VOLUME
                    if (isLeft) {
                        val lp = activity?.window?.attributes?.screenBrightness ?: -1f
                        if (lp >= 0f) brightnessLevel = if (lp <= 0.006f) 0f else lp
                    } else {
                        volumeLevel = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
                    }
                },
                onDragEnd = { gestureMode = GestureMode.NONE },
                onDragCancel = { gestureMode = GestureMode.NONE },
                onVerticalDrag = { _, dragAmount ->
                    val delta = -dragAmount / size.height.coerceAtLeast(1) * 1.4f
                    when (gestureMode) {
                        GestureMode.BRIGHTNESS -> {
                            brightnessLevel = (brightnessLevel + delta).coerceIn(0f, 1.0f)
                            activity?.window?.let { win ->
                                val attrs = win.attributes
                                attrs.screenBrightness = brightnessLevel.coerceAtLeast(0.005f)
                                win.attributes = attrs
                            }
                        }
                        GestureMode.VOLUME -> {
                            volumeLevel = (volumeLevel + delta).coerceIn(0f, 1f)
                            val targetVol = (volumeLevel * maxVolume).toInt().coerceIn(0, maxVolume)
                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                        }
                        else -> Unit
                    }
                }
            )
        }
        .pointerInput(isScreenLocked, settings.swipeSeek) {
            if (isScreenLocked || !settings.swipeSeek) return@pointerInput
            var cumulativeDragPx = 0f
            var dragStartMs = 0L
            var lastDragMs = 0L
            var seekDeltaAccumMs = 0.0
            detectHorizontalDragGestures(
                onDragStart = {
                    val now = android.os.SystemClock.uptimeMillis()
                    gestureMode = GestureMode.SEEK
                    cumulativeDragPx = 0f
                    dragStartMs = now
                    lastDragMs = now
                    seekDeltaAccumMs = 0.0
                    gestureSeekDeltaMs = 0L
                    gestureSeekTargetMs = latestState.positionMs
                },
                onDragCancel = {
                    cumulativeDragPx = 0f
                    seekDeltaAccumMs = 0.0
                    gestureMode = GestureMode.NONE
                },
                onDragEnd = {
                    if (gestureMode == GestureMode.SEEK && latestState.durationMs > 0L) {
                        controller.seekTo(gestureSeekTargetMs)
                    }
                    cumulativeDragPx = 0f
                    seekDeltaAccumMs = 0.0
                    gestureMode = GestureMode.NONE
                },
                onHorizontalDrag = { _, dragAmount ->
                    val dur = latestState.durationMs.coerceAtLeast(1L)
                    val w = size.width.coerceAtLeast(1).toFloat()
                    val now = android.os.SystemClock.uptimeMillis()
                    val dtMs = (now - lastDragMs).coerceAtLeast(1L)
                    val elapsedMs = (now - dragStartMs).coerceAtLeast(0L)
                    lastDragMs = now
                    cumulativeDragPx += dragAmount
                    // 动态速度 + 距离 + 时长曲线：慢滑精调，持续/快速滑动顺滑加速
                    val deltaMs = com.prism.player.core.player.SeekScrubbingLogic.computeHorizontalSwipeDeltaMs(
                        dragPx = dragAmount,
                        dtMs = dtMs,
                        cumulativeDragPx = cumulativeDragPx,
                        dragElapsedMs = elapsedMs,
                        viewportWidthPx = w,
                        durationMs = dur
                    )
                    seekDeltaAccumMs += deltaMs
                    gestureSeekDeltaMs = seekDeltaAccumMs.toLong()
                    gestureSeekTargetMs = (latestState.positionMs + gestureSeekDeltaMs).coerceIn(0L, dur)
                }
            )
        }

    if (isInPipMode) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
            videoSurface(Modifier.fillMaxSize())
        }
        return
    }

    val tnumStyle = remember { TextStyle(fontFeatureSettings = "tnum") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(gestureModifier)
    ) {
        videoSurface(Modifier.fillMaxSize())

        // 60/120fps 独立原生 View 硬件加速弹幕层
        // 顶部预留安全边距（控条显示时避开顶栏片名与右上图标），并固定层级低于 HUD。
        if (showDanmaku && danmakuItems.isNotEmpty()) {
            val danmakuTopSafeInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
                12.dp
            DanmakuOverlay(
                items = danmakuItems,
                positionMs = state.positionMs,
                isPlaying = state.isPlaying,
                playbackSpeed = if (gestureMode == GestureMode.LONG_PRESS) temporarySpeed else state.speed,
                opacity = settings.danmakuOpacity,
                fontScale = settings.danmakuFontScale,
                speed = settings.danmakuSpeed,
                area = settings.danmakuAreaRatio.takeIf { it > 0f } ?: settings.danmakuArea.fraction,
                timeOffsetSec = settings.danmakuTimeOffsetSec,
                maxScrollLines = settings.danmakuMaxScrollLines,
                maxTopLines = settings.danmakuMaxTopLines,
                maxBottomLines = settings.danmakuMaxBottomLines,
                showScroll = settings.danmakuShowScroll,
                showTop = settings.danmakuShowTop,
                showBottom = settings.danmakuShowBottom,
                showColor = settings.danmakuShowColor,
                bold = settings.danmakuBold,
                strokeWidth = settings.danmakuStrokeWidth,
                shadowEnabled = settings.danmakuShadowEnabled,
                lineSpacingDp = settings.danmakuLineSpacing,
                mergeDuplicates = settings.danmakuMergeDuplicates,
                preventOverlap = settings.danmakuPreventOverlap,
                allowInLetterbox = settings.danmakuAllowInLetterbox,
                blockKeywords = settings.danmakuBlockKeywords,
                modifier = Modifier
                    .padding(top = danmakuTopSafeInset)
                    .zIndex(0f)
            )
        }

        // Media3 字幕渲染层（遵循字幕颜色/背景/描边/透明度/字号/顶底边距/控制栏避让）
        if (activeEngineType == EngineType.MEDIA3 && state.activeSubtitleCues.isNotEmpty()) {
            val subTextColor = remember(settings.subTextColorHex, settings.subOpacity) {
                val base = runCatching { Color(AndroidColor.parseColor(settings.subTextColorHex)) }.getOrDefault(Color.White)
                base.copy(alpha = settings.subOpacity.coerceIn(0.2f, 1.0f))
            }
            val subBgColor = remember(settings.subBgColorHex) {
                runCatching { Color(AndroidColor.parseColor(settings.subBgColorHex)) }.getOrDefault(Color.Transparent)
            }
            val scaleFactor = (settings.subFontScale * state.subScale.toFloat()).coerceIn(0.5f, 2.6f)
            val spSize = (18f * scaleFactor).coerceIn(12f, 44f)
            val bitmapMaxHeight = (84f * scaleFactor).coerceIn(48f, 180f).dp
            val bottomOffsetDp by animateDpAsState(SubtitleTimingAndLayoutMath.computeBottomPaddingDp(
                subPos = state.subPos,
                bottomMarginPx = settings.subBottomMargin,
                avoidControls = settings.subAvoidControls,
                showControls = controlsVisible,
                isScreenLocked = isScreenLocked
            ).dp, tween(180), label = "bottomSubtitleInset")
            val topOffsetDp by animateDpAsState(SubtitleTimingAndLayoutMath.computeTopPaddingDp(
                topMarginPx = settings.subTopMargin,
                avoidControls = settings.subAvoidControls,
                showControls = controlsVisible,
                isScreenLocked = isScreenLocked
            ).dp, tween(180), label = "topSubtitleInset")
            val topCues = state.activeSubtitleCues.filter { it.isTopAligned }
            val bottomCues = state.activeSubtitleCues.filterNot { it.isTopAligned }

            val unifiedSubFontInfo = remember {
            val dir = java.io.File("/system/fonts")
            val paths = if (dir.isDirectory) dir.listFiles()?.map { it.absolutePath }?.toSet().orEmpty() else emptySet()
            val choice = com.prism.player.core.player.SubtitleFontStyleLogic.resolveSystemChineseFont(paths)
            val family = choice.fontFilePath?.let { path ->
                runCatching { FontFamily(android.graphics.Typeface.createFromFile(path)) }.getOrNull()
            } ?: FontFamily.SansSerif
            val weight = if (choice.useBold) FontWeight.Medium else FontWeight.Normal
            family to weight
        }
        val unifiedSubFontFamily = unifiedSubFontInfo.first
        val unifiedSubFontWeight = unifiedSubFontInfo.second
        val subStrokeWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { (settings.subBorderSize * 1.4f).coerceIn(0f, 4.2f).dp.toPx() }
        val renderUnifiedCueText: @Composable (String) -> Unit = { cueText ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(subBgColor)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                if (subStrokeWidthPx > 0.5f) {
                    Text(
                        text = cueText,
                        color = Color.Black.copy(alpha = (settings.subOpacity * 0.90f).coerceIn(0.2f, 1f)),
                        fontSize = spSize.sp,
                        fontFamily = unifiedSubFontFamily,
                        fontWeight = unifiedSubFontWeight,
                        style = TextStyle(
                            drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(
                                width = subStrokeWidthPx,
                                join = androidx.compose.ui.graphics.StrokeJoin.Round
                            )
                        ),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
                Text(
                    text = cueText,
                    color = subTextColor,
                    fontSize = spSize.sp,
                    fontFamily = unifiedSubFontFamily,
                    fontWeight = unifiedSubFontWeight,
                    style = TextStyle(
                        shadow = androidx.compose.ui.graphics.Shadow(
                            color = Color(0x59000000),
                            offset = Offset(0f, 1.5f),
                            blurRadius = 3f
                        )
                    ),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
        if (topCues.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(start = 28.dp, end = 28.dp, top = topOffsetDp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    topCues.forEach { cue ->
                        if (cue.bitmap != null) {
                            Image(
                                bitmap = cue.bitmap.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.then(if (settings.fitBitmapSubs && cue.widthFraction > 0f)
                                    Modifier.fillMaxWidth((cue.widthFraction * scaleFactor).coerceIn(.05f, 1f)) else Modifier)
                                    .heightIn(max = bitmapMaxHeight).graphicsLayer {
                                        if (!settings.fitBitmapSubs) { scaleX = videoZoom; scaleY = videoZoom }
                                    }
                            )
                        } else if (cue.text.isNotBlank()) {
                            renderUnifiedCueText(cue.text)
                        }
                    }
                }
            }

            if (bottomCues.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 28.dp, end = 28.dp, bottom = bottomOffsetDp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    bottomCues.forEach { cue ->
                        if (cue.bitmap != null) {
                            Image(
                                bitmap = cue.bitmap.asImageBitmap(),
                                contentDescription = null,
                                modifier = Modifier.then(if (settings.fitBitmapSubs && cue.widthFraction > 0f)
                                    Modifier.fillMaxWidth((cue.widthFraction * scaleFactor).coerceIn(.05f, 1f)) else Modifier)
                                    .heightIn(max = bitmapMaxHeight).graphicsLayer {
                                        if (!settings.fitBitmapSubs) { scaleX = videoZoom; scaleY = videoZoom }
                                    }
                            )
                        } else if (cue.text.isNotBlank()) {
                            renderUnifiedCueText(cue.text)
                        }
                    }
                }
            }
        }

        // 播放器内置加载海报层（位于视频与弹幕之上、加载动效与 HUD 控条之下）：
        // 保证加载再久也能随时呼出控条、返回、切核，首帧真正就绪后再缓慢渐进模糊融进正片。
        val isFirstFrameReady = !isResolvingStream && state.currentSource != null && state.firstFrameRendered
        val posterReveal = remember(state.currentSource?.uri, loadingCover?.imageUrl) { Animatable(0f) }
        LaunchedEffect(isFirstFrameReady, state.currentSource?.uri, loadingCover?.imageUrl) {
            if (isFirstFrameReady && posterReveal.value < 1f) {
                repeat(2) { withFrameNanos { } }
                posterReveal.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
                )
            }
        }
        val activeLoadingCover = loadingCover?.takeIf { it.imageUrl.isNotBlank() }
        val coverVisible by remember(posterReveal) { derivedStateOf { posterReveal.value < 0.999f } }
        if (activeLoadingCover != null && coverVisible) {
            val coverRequest = remember(
                activeLoadingCover.imageUrl,
                activeLoadingCover.imageItemId,
                activeLoadingCover.imageType,
                activeLoadingCover.imageTag,
                activeLoadingCover.imageSizeTier,
                activeLoadingCover.placeholderCacheKey
            ) {
                buildAnchorCoverRequest(context, activeLoadingCover)
            }
            val coverPainter = rememberAsyncImagePainter(coverRequest)
            val revealDensity = LocalDensity.current
            val coverBlurSteps = remember(revealDensity) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    List(13) { step ->
                        if (step == 0) null
                        else {
                            val px = with(revealDensity) { (step * 2).dp.toPx() }
                            androidx.compose.ui.graphics.BlurEffect(px, px, androidx.compose.ui.graphics.TileMode.Clamp)
                        }
                    }
                } else emptyList()
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .zIndex(0.8f)
                    .graphicsLayer {
                        val r = posterReveal.value.coerceIn(0f, 1f)
                        val smoothR = r * r * (3f - 2f * r)
                        alpha = 1f - smoothR
                    }
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = coverPainter,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val r = posterReveal.value.coerceIn(0f, 1f)
                            val bloomScale = 1f + 0.045f * r
                            scaleX = bloomScale
                            scaleY = bloomScale
                            if (coverBlurSteps.isNotEmpty()) {
                                val stepIdx = (r * 12f).roundToInt().coerceIn(0, coverBlurSteps.lastIndex)
                                renderEffect = coverBlurSteps[stepIdx]
                            }
                        }
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.24f))
                )
            }
        }

        // 极简居中棱镜加载动效（高于海报层、低于 HUD 控条与浮窗；转场交接期间隐藏避免双份叠画）
        AnimatedVisibility(
            visible = ((!isFirstFrameReady && state.errorMessage == null && activeLoadingCover != null) ||
                state.isBuffering || isResolvingStream) && !isDraggingSlider && !suppressCenterLoader,
            modifier = Modifier.align(Alignment.Center).zIndex(1.2f),
            enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.85f, animationSpec = tween(200)),
            exit = fadeOut(tween(260))
        ) {
            PrismLoadingIndicator(speedText = liveNetSpeedText)
        }

        if (showHud && menuPage == null) {
            DiagnosticsHud(
                diagnostics = diagnostics,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .displayCutoutPadding()
                    .padding(start = 20.dp, top = 112.dp)
            )
        }

        // 长按倍速清透液态玻璃胶囊（加大尺寸、适度下移并带平滑进出动效）
        AnimatedVisibility(
            visible = gestureMode == GestureMode.LONG_PRESS,
            enter = fadeIn(tween(140)) + slideInVertically(spring(dampingRatio = 0.85f, stiffness = 480f)) { -it / 2 } + scaleIn(tween(160), initialScale = 0.92f),
            exit = fadeOut(tween(150)) + slideOutVertically(tween(150)) { -it / 2 } + scaleOut(tween(140), targetScale = 0.94f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(top = 34.dp)
                .zIndex(5f)
        ) {
            Row(
                modifier = Modifier
                    .playerLiquidGlass(videoBackdrop, PlayerGlassRole.FROSTED_PANEL, CircleShape)
                    .border(
                        0.75.dp,
                        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.32f), Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.20f))),
                        CircleShape
                    )
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.FastForward, null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(7.dp))
                Text("${temporarySpeed}x", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, style = tnumStyle)
            }
        }

        // 顶部居中极简亮度 / 音量胶囊 HUD（带柔和淡入滑出动效）
        val showMeterHud = gestureMode == GestureMode.BRIGHTNESS || gestureMode == GestureMode.VOLUME
        var lastMeterIsBrightness by remember { mutableStateOf(true) }
        if (gestureMode == GestureMode.BRIGHTNESS) lastMeterIsBrightness = true
        else if (gestureMode == GestureMode.VOLUME) lastMeterIsBrightness = false
        AnimatedVisibility(
            visible = showMeterHud,
            enter = fadeIn(tween(150)) + slideInVertically(spring(dampingRatio = 0.85f, stiffness = 480f)) { -it / 2 } + scaleIn(tween(170), initialScale = 0.92f),
            exit = fadeOut(tween(160)) + slideOutVertically(tween(160)) { -it / 2 } + scaleOut(tween(150), targetScale = 0.94f),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(top = 18.dp)
                .zIndex(5f)
        ) {
            val isBright = lastMeterIsBrightness
            val meterProg = (if (isBright) brightnessLevel else volumeLevel).coerceIn(0f, 1f)
            val meterPct = kotlin.math.round(meterProg * 100f).toInt().coerceIn(0, 100)
            val meterIcon = if (isBright) {
                when {
                    meterPct >= 66 -> Icons.Rounded.WbSunny
                    meterPct >= 33 -> Icons.Rounded.Brightness6
                    else -> Icons.Rounded.BrightnessLow
                }
            } else {
                when {
                    meterPct <= 0 -> Icons.AutoMirrored.Rounded.VolumeOff
                    meterPct < 50 -> Icons.AutoMirrored.Rounded.VolumeDown
                    else -> Icons.AutoMirrored.Rounded.VolumeUp
                }
            }
            Column(
                modifier = Modifier
                    .playerLiquidGlass(videoBackdrop, PlayerGlassRole.FROSTED_PANEL, RoundedCornerShape(18.dp))
                    .border(
                        0.75.dp,
                        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.18f))),
                        RoundedCornerShape(18.dp)
                    )
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(meterIcon, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text(
                        text = "$meterPct%",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        style = tnumStyle
                    )
                }
                Box(
                    modifier = Modifier
                        .width(124.dp)
                        .height(4.5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(meterProg)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }
        }

        // 横滑时间预览卡
        when (gestureMode) {
            GestureMode.SEEK -> Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0x340B1018))
                    .background(
                        Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.03f), Color.White.copy(alpha = 0.08f)),
                            Offset.Zero,
                            Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                        )
                    )
                    .border(
                        0.6.dp,
                        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.16f))),
                        RoundedCornerShape(18.dp)
                    )
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val sign = if (gestureSeekDeltaMs >= 0) "+" else ""

                Text(
                    formatDuration(gestureSeekTargetMs),
                    color = Color.White,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = tnumStyle
                )
                Text(
                    "${formatDuration(state.durationMs)}  ·  $sign${gestureSeekDeltaMs / 1000L}s",
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 11.5.sp,
                    style = tnumStyle
                )
            }
            else -> Unit
        }

        // 拖动进度条时居中大号液态玻璃时间预览
        if (isDraggingSlider) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0x340B1018))
                    .background(
                        Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.03f), Color.White.copy(alpha = 0.08f)),
                            Offset.Zero,
                            Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                        )
                    )
                    .border(
                        0.6.dp,
                        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.16f))),
                        RoundedCornerShape(20.dp)
                    )
                    .padding(horizontal = 26.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

                Text(
                    text = formatDuration(displayPosMs),
                    color = Color.White,
                    fontSize = 27.sp,
                    fontWeight = FontWeight.SemiBold,
                    style = tnumStyle
                )
                Text(
                    text = "/ ${formatDuration(state.durationMs)}",
                    color = Color.White.copy(alpha = 0.66f),
                    fontSize = 12.sp,
                    style = tnumStyle
                )
            }
        }

        // 跳过片头/片尾清透胶囊（带平滑进出动画与自适应高度）
        val skipBottomPad by animateDpAsState(
            targetValue = if (showControls) 118.dp else 26.dp,
            animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f),
            label = "skipPillBottom"
        )
        val showSkipButton = activeSegment != null && settings.skipBehavior == SkipBehavior.SHOW_BUTTON
        AnimatedVisibility(
            visible = showSkipButton && !isInPipMode,
            enter = fadeIn(tween(220)) + slideInHorizontally(spring(dampingRatio = 0.82f, stiffness = 420f)) { it / 2 },
            exit = fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .displayCutoutPadding()
                .padding(end = 22.dp, bottom = skipBottomPad)
                .zIndex(3f)
        ) {
            val seg = activeSegment
            if (seg != null) {
                Row(
                    modifier = Modifier
                        .playerLiquidGlass(videoBackdrop, PlayerGlassRole.FROSTED_PANEL, CircleShape)
                        .border(
                            0.75.dp,
                            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.20f))),
                            CircleShape
                        )
                        .clickable {
                            val restorePos = state.positionMs.coerceIn(seg.startMs, (seg.endMs - 2000L).coerceAtLeast(seg.startMs))
                            pendingSkipUndo = SkipUndoState(seg.type, restorePos, System.nanoTime())
                            controller.seekTo(seg.endMs)
                        }
                        .padding(horizontal = 15.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.SkipNext, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("跳过${seg.type.label}", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        AnimatedVisibility(
            visible = pendingSkipUndo != null && !showSkipButton && !isInPipMode,
            enter = fadeIn(tween(220)) + slideInHorizontally(spring(dampingRatio = 0.82f, stiffness = 420f)) { it / 2 },
            exit = fadeOut(tween(160)) + slideOutHorizontally(tween(160)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .displayCutoutPadding()
                .padding(end = 22.dp, bottom = skipBottomPad)
                .zIndex(3f)
        ) {
            val undo = pendingSkipUndo
            if (undo != null) {
                Row(
                    modifier = Modifier
                        .playerLiquidGlass(videoBackdrop, PlayerGlassRole.FROSTED_PANEL, CircleShape)
                        .border(
                            0.75.dp,
                            Brush.linearGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.20f))),
                            CircleShape
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clickable {
                                controller.seekTo(undo.restorePosMs)
                                pendingSkipUndo = null
                                Toast.makeText(context, "已返回${undo.type.label}", Toast.LENGTH_SHORT).show()
                            }
                            .padding(start = 13.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Replay, null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("返回${undo.type.label}", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier
                            .clickable { pendingSkipUndo = null }
                            .padding(end = 10.dp, top = 8.dp, bottom = 8.dp)
                            .size(14.dp)
                    )
                }
            }
        }

        // 自动连播下一集提示条
        if (showNextBanner) {
            val targetEp = nextEpisode
            val playFn = onPlayEpisode
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .displayCutoutPadding()
                    .padding(end = 22.dp, bottom = if (showControls) 124.dp else 58.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x380B1018))
                    .background(
                        Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.03f)),
                            Offset.Zero,
                            Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
                        )
                    )
                    .border(
                        0.6.dp,
                        Brush.linearGradient(listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.16f))),
                        RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.width(138.dp)) {
                    Text("${nextCountdownSec}s 后播放下一集", color = IceCyan, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "E${targetEp.episodeNumber ?: ""} · ${targetEp.name}",
                        color = Color.White,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    "取消",
                    color = Color.White.copy(alpha = 0.65f),
                    fontSize = 11.sp,
                    modifier = Modifier.clickable { nextCountdownCancelled = true }.padding(4.dp)
                )
                Text(
                    "立即播放",
                    color = Color(0xFF06101C),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable { playFn(targetEp) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        // 锁屏解锁圆钮（锁屏态下点屏仅显解锁，与未锁屏时锁屏钮同在左侧中部，放大为易点按毛玻璃圆钮）
        AnimatedVisibility(
            visible = showControls && isScreenLocked,
            enter = fadeIn(tween(160)) + scaleIn(tween(180, easing = PanelEase), initialScale = 0.92f),
            exit = fadeOut(tween(140)) + scaleOut(tween(150), targetScale = 0.92f),
            modifier = Modifier.align(Alignment.CenterStart).displayCutoutPadding().padding(start = 24.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { isScreenLocked = false },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Lock, "点击解锁", tint = Color.White, modifier = Modifier.size(25.dp))
            }
        }

        // 极简影院播放控制层（严按 4.1 规范布局）
        // zIndex 固定高于弹幕层（弹幕 0f），保证顶栏片名/图标与底栏始终压在弹幕之上。
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(tween(230, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(180, easing = FastOutSlowInEasing)),
            modifier = Modifier.fillMaxSize().zIndex(2f)
        ) {
            val chromeScope = this
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        controlsGraphicsLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(controlsGraphicsLayer)
                    }
            ) {
            Box(Modifier.fillMaxSize().then(if (!showControls || menuPage != null || isScreenLocked) {
                Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                            .changes.forEach { it.consume() }
                    }
                }
            } else Modifier)) {
                // 极淡顶部暗角保护渐变（无厚重黑块）
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(104.dp)
                        .background(
                            Brush.verticalGradient(
                                0.00f to Color.Black.copy(alpha = 0.62f),
                                0.52f to Color.Black.copy(alpha = 0.18f),
                                1.00f to Color.Transparent
                            )
                        )
                )

                // 极淡底部暗角保护渐变
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(148.dp)
                        .background(
                            Brush.verticalGradient(
                                0.00f to Color.Transparent,
                                0.42f to Color.Black.copy(alpha = 0.22f),
                                1.00f to Color.Black.copy(alpha = 0.72f)
                            )
                        )
                )

                // 左下角精简媒体信息：内核 · 封装类型 · 视频帧率 · 码率
                val compactSpecSummary = remember(
                    activeEngineType,
                    state.currentSource?.containerHint,
                    state.currentSource?.specLine,
                    diagnostics.containerFps,
                    diagnostics.estimatedVfFps
                ) {
                    val srcSpec = state.currentSource?.specLine?.trim().orEmpty()
                    val engineLabel = if (activeEngineType == EngineType.MEDIA3) "EXO" else activeEngineType.shortLabel
                    val containerLabel = state.currentSource?.containerHint?.trim()?.uppercase(Locale.US)
                        ?.takeUnless { it.isBlank() || it in listOf("UNKNOWN", "NULL", "-") }
                    val rawFps = diagnostics.containerFps.toDoubleOrNull()
                        ?.takeIf { it in 5.0..240.0 }
                        ?: diagnostics.estimatedVfFps.toDoubleOrNull()?.takeIf { it in 5.0..240.0 }
                        ?: Regex("""(?i)(\d+(?:\.\d+)?)\s*fps""").find(srcSpec)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
                    val fpsLabel = rawFps?.let { f ->
                        val rounded = kotlin.math.round(f)
                        if (kotlin.math.abs(f - rounded) < 0.05) "${rounded.toInt()}fps"
                        else String.format(Locale.US, "%.2ffps", f)
                    }
                    val bitrateLabel = Regex("""(?i)(\d+(?:\.\d+)?)\s*(Mbps|kbps)""")
                        .find(srcSpec)
                        ?.let { m ->
                            val num = m.groupValues[1]
                            val unit = if (m.groupValues[2].equals("kbps", ignoreCase = true)) "kbps" else "Mbps"
                            "$num $unit"
                        }
                    buildList {
                        if (state.currentSource != null) add(engineLabel)
                        containerLabel?.let { add(it) }
                        bitrateLabel?.let { add(it) }
                        fpsLabel?.let { add(it) }
                    }.joinToString("  ")
                }
                val rawServerName = state.currentSource?.serverName?.trim().orEmpty()
                val hasServerName = rawServerName.isNotBlank()
                val isConfirmedLocal = state.currentSource != null && !hasServerName &&
                    state.currentSource?.serverId.isNullOrBlank() &&
                    !(state.currentSource?.uri?.startsWith("http", ignoreCase = true) == true)
                val serverLabel = when {
                    hasServerName -> rawServerName
                    isConfirmedLocal -> "本地播放"
                    else -> ""
                }
                Row(
                    modifier = with(chromeScope) {
                        Modifier.animateEnterExit(
                            enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { -it / 2 } + fadeIn(tween(220)),
                            exit = slideOutVertically(tween(190, easing = FastOutSlowInEasing)) { -it / 2 } + fadeOut(tween(160))
                        )
                    }
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .displayCutoutPadding()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f).padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PlayerGlassBackButton(backdrop = videoBackdrop) {
                            controller.pause()
                            restoreSystemBrightness()
                            onBack()
                        }
                        Column(
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            if (!logoUrl.isNullOrBlank() && !logoLoadFailed) {
                                val logoModel = remember(context, logoUrl, logoItemId, logoTag) {
                                    if (!logoItemId.isNullOrBlank()) {
                                        ImageCacheHelper.buildCachedImageRequest(
                                            context = context,
                                            url = logoUrl,
                                            itemId = logoItemId,
                                            imageType = "logo",
                                            imageTag = logoTag,
                                            sizeTier = "w720"
                                        )
                                    } else logoUrl
                                }
                                var logoBitmap by remember(logoUrl) { mutableStateOf<android.graphics.Bitmap?>(null) }
                                var invertLogoToWhite by remember(logoUrl) { mutableStateOf(false) }
                                LaunchedEffect(logoBitmap) {
                                    val rawBmp = logoBitmap ?: return@LaunchedEffect
                                    val dark = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                        val bmp = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                                            rawBmp.config == android.graphics.Bitmap.Config.HARDWARE
                                        ) {
                                            runCatching { rawBmp.copy(android.graphics.Bitmap.Config.ARGB_8888, false) }.getOrNull()
                                        } else rawBmp
                                        if (bmp == null || bmp.width <= 0 || bmp.height <= 0) return@withContext false
                                        val sx = (bmp.width / 24).coerceAtLeast(1)
                                        val sy = (bmp.height / 12).coerceAtLeast(1)
                                        var sumLum = 0.0
                                        var count = 0
                                        var y = 0
                                        while (y < bmp.height) {
                                            var x = 0
                                            while (x < bmp.width) {
                                                val c = bmp.getPixel(x, y)
                                                val a = (c ushr 24) and 0xFF
                                                if (a > 120) {
                                                    val r = (c ushr 16) and 0xFF
                                                    val g = (c ushr 8) and 0xFF
                                                    val b = c and 0xFF
                                                    sumLum += (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0
                                                    count++
                                                }
                                                x += sx
                                            }
                                            y += sy
                                        }
                                        if (bmp !== rawBmp) bmp.recycle()
                                        count > 8 && (sumLum / count) < 0.24
                                    }
                                    invertLogoToWhite = dark
                                }
                                val whiteInvertFilter = remember {
                                    androidx.compose.ui.graphics.ColorFilter.colorMatrix(
                                        androidx.compose.ui.graphics.ColorMatrix(
                                            floatArrayOf(
                                                0f, 0f, 0f, 0f, 255f,
                                                0f, 0f, 0f, 0f, 255f,
                                                0f, 0f, 0f, 0f, 255f,
                                                0f, 0f, 0f, 1f, 0f
                                            )
                                        )
                                    )
                                }
                                AsyncImage(
                                    model = logoModel,
                                    contentDescription = title,
                                    contentScale = ContentScale.Fit,
                                    alignment = Alignment.CenterStart,
                                    colorFilter = if (invertLogoToWhite) whiteInvertFilter else null,
                                    onSuccess = { state ->
                                        logoBitmap = (state.result.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
                                    },
                                    onError = { logoLoadFailed = true },
                                    modifier = Modifier
                                        .heightIn(min = 24.dp, max = 42.dp)
                                        .widthIn(max = 228.dp)
                                )
                            } else if (title.isNotBlank()) {
                                Text(
                                    text = title,
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            val activeAudioCodec = remember(state.audioTracks, state.currentSource?.defaultAudioCodecHint) {
                                state.audioTracks.firstOrNull { it.isSelected && !it.isOff }
                                    ?.let { "${it.codec} ${it.title} ${it.rawTitle}" }
                                    .orEmpty()
                            }
                            val playerTopBadges = remember(
                                settings.showBadgesInPlayer,
                                state.currentSource?.specLine,
                                state.currentSource?.hdrTag,
                                state.currentSource?.defaultAudioCodecHint,
                                state.videoWidth,
                                state.videoHeight,
                                activeAudioCodec,
                                diagnostics.dvProfileLabel,
                                diagnostics.dvP5Mapping,
                                diagnostics.gamma
                            ) {
                                if (!settings.showBadgesInPlayer) emptyList()
                                else com.prism.player.core.player.PlayerBadgeLogic.selectTopBadges(
                                    specLine = state.currentSource?.specLine.orEmpty(),
                                    hdrTag = state.currentSource?.hdrTag.orEmpty(),
                                    defaultAudioCodecHint = state.currentSource?.defaultAudioCodecHint.orEmpty(),
                                    videoWidth = state.videoWidth,
                                    videoHeight = state.videoHeight,
                                    activeAudioCodec = activeAudioCodec,
                                    isDolbyVision = diagnostics.dvP5Mapping ||
                                        diagnostics.dvProfileLabel.contains("Dolby", true) ||
                                        diagnostics.dvProfileLabel.contains("DV", true) ||
                                        diagnostics.dvProfileLabel.contains("P5", true) ||
                                        diagnostics.dvProfileLabel.contains("P7", true) ||
                                        diagnostics.dvProfileLabel.contains("P8", true),
                                    maxCount = 4
                                )
                            }
                            if (settings.showBadgesInPlayer && playerTopBadges.isNotEmpty()) {
                                val topBadgePack = remember(settings.activeBadgePackId, BadgePackManager.revision.intValue) {
                                    BadgePackManager.getPackById(context, settings.activeBadgePackId)
                                }
                                androidx.compose.runtime.CompositionLocalProvider(
                                    com.prism.player.ui.theme.LocalIsDarkTheme provides true
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        playerTopBadges.forEach { badgeTag ->
                                            PrismSpecBadge(tag = badgeTag, pack = topBadgePack, compact = true)
                                        }
                                    }
                                }
                            }

                            val matchedServer = remember(context, serverLabel, state.currentSource?.serverId, hasServerName) {
                                if (!hasServerName) null
                                else runCatching {
                                    val all = com.prism.player.core.server.ServerRepository(context).servers.value
                                    val sid = state.currentSource?.serverId
                                    (if (!sid.isNullOrBlank()) all.firstOrNull { it.id == sid } else null)
                                        ?: all.firstOrNull {
                                            it.displayName.equals(serverLabel, ignoreCase = true) ||
                                                it.name.equals(serverLabel, ignoreCase = true)
                                        }
                                }.getOrNull()
                            }
                            val prefetchBadge = com.prism.player.core.player.DiskPrefetchLogic.formatCompactPrefetchBadge(
                                cachedBytes = state.diskCachedBytes,
                                isActive = state.diskCacheActive
                            )
                            if (serverLabel.isNotBlank() || prefetchBadge.isNotBlank()) Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (serverLabel.isNotBlank()) {
                                    PrismServerAvatar(server = matchedServer, size = 16.dp)
                                    Text(
                                        text = serverLabel,
                                        color = Color.White.copy(alpha = 0.80f),
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (prefetchBadge.isNotBlank()) {
                                    if (serverLabel.isNotBlank()) {
                                        Text("·", color = Color.White.copy(alpha = 0.48f), fontSize = 11.sp)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF22C55E))
                                    )
                                    Text(
                                        text = prefetchBadge,
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 11.sp,
                                        style = tnumStyle,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // One sampled material per group. Each action keeps its own hit area.
                    Row(
                        modifier = Modifier.padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (spacious) 4.dp else 0.dp)
                    ) {
                        PlayerIconBtn(
                            icon = Icons.Outlined.PictureInPictureAlt,
                            glyph = PlayerGlyph.PIP,
                            contentDescription = "画中画",
                            tint = Color.White,
                            size = controlSize,
                            iconSize = controlIcon
                        ) {
                            menuPage = null
                            onEnterPip()
                        }

                        PlayerIconBtn(onAnchor = { topOrigin = it },
                            icon = Icons.Outlined.FastForward,
                            glyph = PlayerGlyph.SKIP,
                            contentDescription = "片头片尾",
                            tint = Color.White,
                            isSelected = menuPage == PlayerMenuPage.SKIP,
                            showAccentDot = settings.skipSegmentsEnabled && segments.isNotEmpty(),
                            size = controlSize,
                            iconSize = controlIcon
                        ) {
                            renderedTopMenu = PlayerMenuPage.SKIP
                            menuPage = if (menuPage == PlayerMenuPage.SKIP) null else PlayerMenuPage.SKIP
                        }

                        PlayerIconBtn(onAnchor = { topOrigin = it },
                            icon = Icons.Outlined.ChatBubbleOutline,
                            glyph = PlayerGlyph.DANMAKU,
                            glyphActive = showDanmaku,
                            contentDescription = "弹幕",
                            tint = Color.White,
                            isSelected = menuPage == PlayerMenuPage.DANMAKU,
                            showAccentDot = false,
                            size = controlSize,
                            iconSize = controlIcon
                        ) {
                            renderedTopMenu = PlayerMenuPage.DANMAKU
                            dmSubPage = DanmakuPanelPage.ROOT
                            menuPage = if (menuPage == PlayerMenuPage.DANMAKU) null else PlayerMenuPage.DANMAKU
                        }

                        PlayerIconBtn(onAnchor = { topOrigin = it },
                            icon = Icons.Outlined.Memory,
                            glyph = PlayerGlyph.ENGINE,
                            contentDescription = "播放内核",
                            tint = Color.White,
                            isSelected = menuPage == PlayerMenuPage.ENGINE,
                            size = controlSize,
                            iconSize = controlIcon
                        ) {
                            renderedTopMenu = PlayerMenuPage.ENGINE
                            menuPage = if (menuPage == PlayerMenuPage.ENGINE) null else PlayerMenuPage.ENGINE
                        }

                        PlayerIconBtn(onAnchor = { topOrigin = it },
                            icon = Icons.Outlined.AspectRatio,
                            glyph = PlayerGlyph.ASPECT,
                            contentDescription = "画面比例",
                            tint = Color.White,
                            isSelected = menuPage == PlayerMenuPage.ASPECT,
                            size = controlSize,
                            iconSize = controlIcon
                        ) {
                            renderedTopMenu = PlayerMenuPage.ASPECT
                            menuPage = if (menuPage == PlayerMenuPage.ASPECT) null else PlayerMenuPage.ASPECT
                        }

                        PlayerIconBtn(onAnchor = { topOrigin = it },
                            icon = Icons.Rounded.MoreHoriz,
                            glyph = PlayerGlyph.MORE,
                            contentDescription = "更多设置",
                            tint = Color.White,
                            isSelected = menuPage == PlayerMenuPage.MORE ||
                                menuPage == PlayerMenuPage.TIMER ||
                                menuPage == PlayerMenuPage.DIAGNOSTICS,
                            size = controlSize,
                            iconSize = controlIcon
                        ) {
                            renderedTopMenu = PlayerMenuPage.MORE
                            menuPage = if (menuPage == PlayerMenuPage.MORE) null else PlayerMenuPage.MORE
                        }
                    }
                }
                        if (isFirstFrameReady) {
                            Row(
                                modifier = with(chromeScope) {
                                    Modifier.animateEnterExit(
                                        enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { -it } + fadeIn(tween(240, delayMillis = 35)),
                                        exit = slideOutVertically(tween(170, easing = FastOutSlowInEasing)) { -it } + fadeOut(tween(140))
                                    )
                                }.align(Alignment.TopEnd).statusBarsPadding().displayCutoutPadding()
                                    .padding(end = 24.dp, top = controlSize + 24.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (liveNetSpeedText.isNotBlank()) {
                                    Text(
                                        text = liveNetSpeedText,
                                        color = Color.White.copy(alpha = 0.86f),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        style = tnumStyle
                                    )
                                }
                                if (liveBatteryPct in 0..100) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        com.prism.player.ui.components.PrismBatteryIcon(
                                            level = liveBatteryPct,
                                            isCharging = liveBatteryCharging,
                                            tint = Color.White.copy(alpha = 0.86f)
                                        )
                                        Text(
                                            text = "$liveBatteryPct%",
                                            color = Color.White.copy(alpha = 0.86f),
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            style = tnumStyle
                                        )
                                    }
                                }
                            }
                        }
                // 屏幕左侧中部：清晰易点按锁屏圆钮（48dp 毛玻璃 + 26dp 图标）
                if (menuPage == null) {
                    Box(
                        modifier = with(chromeScope) {
                            Modifier.animateEnterExit(
                                enter = slideInHorizontally(spring(dampingRatio = 0.82f, stiffness = 430f)) { -it } +
                                    scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = 0.82f) +
                                    fadeIn(tween(200)),
                                exit = slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -it } +
                                    scaleOut(tween(160), targetScale = 0.84f) +
                                    fadeOut(tween(150))
                            )
                        }
                            .align(Alignment.CenterStart)
                            .displayCutoutPadding()
                            .padding(start = 24.dp)
                            .size(48.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) { isScreenLocked = true },
                        contentAlignment = Alignment.Center
                    ) {
                        PrismPlayerIcon(PlayerGlyph.LOCK_OPEN, tint = Color.White, size = 26.dp)
                    }


                }

                val currentEp = playlist.getOrNull(currentPlaylistIdx)
                val episodeCode = (currentEp?.episodeNumber ?: state.currentSource?.episodeNumber)?.let { number ->
                    (currentEp?.seasonNumber ?: state.currentSource?.seasonNumber)?.let { "S${it}E$number" } ?: "第 $number 集"
                }
                Column(
                    modifier = with(chromeScope) {
                        Modifier.animateEnterExit(
                            enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { it / 2 } + fadeIn(tween(220)),
                            exit = slideOutVertically(tween(190, easing = FastOutSlowInEasing)) { it / 2 } + fadeOut(tween(160))
                        )
                    }
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(horizontal = 24.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    val seriesName = currentEp?.seriesName
                    if (!seriesName.isNullOrBlank()) {
                        Text(seriesName, fontSize = 12.sp, color = Color.White.copy(alpha = .8f), softWrap = true)
                    }
                    Text(listOfNotNull(episodeCode, currentEp?.name ?: title).joinToString("  "),
                        color = Color.White, fontSize = if (spacious) 17.sp else 15.sp,
                        fontWeight = FontWeight.SemiBold, softWrap = true)
                    if (compactSpecSummary.isNotBlank()) {
                        Text(compactSpecSummary, fontSize = 11.sp, color = Color.White.copy(alpha = .76f),
                            softWrap = true, style = tnumStyle)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = formatDuration(displayPosMs),
                            color = Color.White.copy(alpha = 0.94f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            style = tnumStyle
                        )
                        PrismSeekBar(
                            comments = if (showDanmaku) danmakuItems else emptyList(),
                            segments = segments,
                            valueMs = displayPosMs,
                            durationMs = state.durationMs,
                            bufferedMs = bufferedMs,
                            diskCachedMs = state.diskCachedMs,
                            diskCachedRanges = state.diskCachedRanges,
                            diskCacheActive = state.diskCacheActive,
                            isDragging = isDraggingSlider,
                            onSeekPreview = {
                                isDraggingSlider = true
                                sliderDragMs = it.toFloat()
                            },
                            onSeekFinish = {
                                if (state.durationMs > 0) controller.seekTo(it)
                                isDraggingSlider = false
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (state.durationMs > 0) formatDuration(state.durationMs) else "--:--",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            style = tnumStyle
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = if (spacious) 5.dp else 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Stable transport positions, including the first and last episodes.
                        Row(
                            modifier = Modifier.padding(horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (spacious) 6.dp else 0.dp)
                        ) {
                            PlayerIconBtn(Icons.Rounded.SkipPrevious, "上一集", glyph = PlayerGlyph.PREV, size = controlSize, iconSize = controlIcon,
                                enabled = prevEpisode != null && onPlayEpisode != null) {
                                prevEpisode?.let { onPlayEpisode?.invoke(it) }
                            }
                            PlayerIconBtn(
                                icon = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                glyph = if (state.isPlaying) PlayerGlyph.PAUSE else PlayerGlyph.PLAY,
                                contentDescription = if (state.isPlaying) "暂停" else "播放",
                                size = if (spacious) 64.dp else 56.dp, iconSize = if (spacious) 40.dp else 35.dp
                            ) { controller.togglePlayPause() }
                            PlayerIconBtn(Icons.Rounded.SkipNext, "下一集", glyph = PlayerGlyph.NEXT, size = controlSize, iconSize = controlIcon,
                                enabled = nextEpisode != null && onPlayEpisode != null) {
                                nextEpisode?.let { onPlayEpisode?.invoke(it) }
                            }
                        }

                        // 右侧窄屏可横滑，播放控制始终固定在左侧。
                        val hasEpisodes = playlist.isNotEmpty() && onPlayEpisode != null
                        Row(
                            modifier = Modifier.weight(1f).padding(start = 10.dp).wrapContentWidth(Alignment.End)
                                .horizontalScroll(toolsScroll),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (spacious) 6.dp else 0.dp)
                        ) {
                            PlayerIconBtn(onAnchor = { bottomOrigin = it },
                                icon = Icons.Outlined.Dns,
                                glyph = PlayerGlyph.RESOURCES,
                                contentDescription = "播放资源",
                                tint = Color.White,
                                isSelected = menuPage == PlayerMenuPage.RESOURCES,
                                size = controlSize,
                                iconSize = controlIcon
                            ) {
                                renderedBottomMenu = PlayerMenuPage.RESOURCES
                                menuPage = if (menuPage == PlayerMenuPage.RESOURCES) null else PlayerMenuPage.RESOURCES
                            }
                            PlayerIconBtn(onAnchor = { bottomOrigin = it },
                                icon = Icons.Outlined.Speed,
                                glyph = PlayerGlyph.SPEED,
                                contentDescription = "倍速",
                                tint = Color.White,
                                isSelected = menuPage == PlayerMenuPage.SPEED,
                                showAccentDot = abs(state.speed - 1.0f) >= 0.01f,
                                size = controlSize,
                                iconSize = controlIcon
                            ) {
                                renderedBottomMenu = PlayerMenuPage.SPEED
                                menuPage = if (menuPage == PlayerMenuPage.SPEED) null else PlayerMenuPage.SPEED
                            }

                            PlayerIconBtn(onAnchor = { bottomOrigin = it },
                                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                glyph = PlayerGlyph.EPISODES,
                                contentDescription = "选集",
                                tint = if (hasEpisodes) Color.White else Color.White.copy(alpha = 0.36f),
                                isSelected = menuPage == PlayerMenuPage.EPISODES,
                                size = controlSize,
                                iconSize = controlIcon
                            ) {
                                if (hasEpisodes) {
                                    renderedBottomMenu = PlayerMenuPage.EPISODES
                                    menuPage = if (menuPage == PlayerMenuPage.EPISODES) null else PlayerMenuPage.EPISODES
                                } else {
                                    Toast.makeText(context, if (queueLoading) "正在读取剧集…" else "暂无可用剧集", Toast.LENGTH_SHORT).show()
                                }
                            }

                            PlayerIconBtn(onAnchor = { bottomOrigin = it },
                                icon = Icons.Outlined.Headphones,
                                glyph = PlayerGlyph.AUDIO,
                                contentDescription = "音轨",
                                tint = Color.White,
                                isSelected = menuPage == PlayerMenuPage.AUDIO,
                                size = controlSize,
                                iconSize = controlIcon
                            ) {
                                renderedBottomMenu = PlayerMenuPage.AUDIO
                                menuPage = if (menuPage == PlayerMenuPage.AUDIO) null else PlayerMenuPage.AUDIO
                            }

                            PlayerIconBtn(onAnchor = { bottomOrigin = it },
                                icon = Icons.Outlined.Subtitles,
                                glyph = PlayerGlyph.SUBTITLE,
                                contentDescription = "字幕",
                                tint = Color.White,
                                isSelected = menuPage == PlayerMenuPage.SUBTITLE,
                                size = controlSize,
                                iconSize = controlIcon
                            ) {
                                renderedBottomMenu = PlayerMenuPage.SUBTITLE
                                subSubPage = SubtitlePanelPage.ROOT
                                menuPage = if (menuPage == PlayerMenuPage.SUBTITLE) null else PlayerMenuPage.SUBTITLE
                            }
                        }
                    }
                }
            }
        }
            }
        // 浮窗展开时挂载透明点击外部关闭层
        if (menuPage != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize().zIndex(3f)
                    .pointerInput(Unit) {
                        detectTapGestures { menuPage = null }
                    }
            )
        }

        // 顶部右上就近展开 iOS 磨砂浮窗（片头片尾 / 弹幕 / 内核切换 / 画幅 / 更多设置）
        val topMenuPage = menuPage?.takeIf { !it.anchorBottom }
        PlayerMenuReveal(
            visible = topMenuPage != null,
            origin = topOrigin,
            fromBottom = false,
            modifier = Modifier
                .zIndex(4f).imePadding().statusBarsPadding().navigationBarsPadding().align(Alignment.TopEnd)

                .displayCutoutPadding()
                .padding(top = 64.dp, end = 18.dp)
        ) {
            AnimatedContent(
                targetState = renderedTopMenu,
                transitionSpec = {
                    val enteringSub = targetState in setOf(
                        PlayerMenuPage.IMAGE_ENHANCE,
                        PlayerMenuPage.TIMER,
                        PlayerMenuPage.DIAGNOSTICS
                    ) && initialState == PlayerMenuPage.MORE
                    val leavingSub = initialState in setOf(
                        PlayerMenuPage.IMAGE_ENHANCE,
                        PlayerMenuPage.TIMER,
                        PlayerMenuPage.DIAGNOSTICS
                    ) && targetState == PlayerMenuPage.MORE
                    when {
                        enteringSub ->
                            (fadeIn(tween(210)) + slideInHorizontally(tween(240, easing = PanelEase)) { it / 4 }) togetherWith
                                (fadeOut(tween(150)) + slideOutHorizontally(tween(200, easing = PanelEase)) { -it / 5 })
                        leavingSub ->
                            (fadeIn(tween(210)) + slideInHorizontally(tween(240, easing = PanelEase)) { -it / 4 }) togetherWith
                                (fadeOut(tween(150)) + slideOutHorizontally(tween(200, easing = PanelEase)) { it / 5 })
                        else ->
                            fadeIn(tween(180)) togetherWith fadeOut(tween(130))
                    }
                },
                label = "topMenuPageAnim"
            ) { currentTopPage ->
            when (currentTopPage) {
                    PlayerMenuPage.SKIP -> PlayerFloatingPanel(videoBackdrop,
                        title = "片头片尾",
                        width = 278.dp,
                        maxHeight = (screenHeightDp * 0.68f).dp,
                        showHeader = false,
                        onClose = { menuPage = null }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PanelSectionLabel("片头片尾跳过")
                            PanelSwitchRow(
                                title = "启用跳过",
                                subtitle = if (settings.skipSegmentsEnabled) settings.skipBehavior.label else "已关闭",
                                checked = settings.skipSegmentsEnabled,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            ) { v -> onUpdateSettings { it.copy(skipSegmentsEnabled = v) } }

                            if (settings.skipSegmentsEnabled) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    SkipBehavior.entries.forEach { b ->
                                        val sel = settings.skipBehavior == b
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(if (sel) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                                                .clickable { onUpdateSettings { it.copy(skipBehavior = b) } }
                                                .padding(vertical = 7.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = b.label,
                                                color = if (sel) Color.White else Color.White.copy(alpha = 0.68f),
                                                fontSize = 12.sp,
                                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }

                            PanelDivider()
                            PanelSectionLabel("当前剧集片段")
                            if (segments.isEmpty()) {
                                Text(
                                    text = "当前剧集暂未识别到片头/片尾片段",
                                    color = Color.White.copy(alpha = 0.56f),
                                    fontSize = 11.5.sp,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            } else {
                                segments.forEach { seg ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp)
                                    .clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.10f)).border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(seg.type.label, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                            Text(
                                                "${formatDuration(seg.startMs)} – ${formatDuration(seg.endMs)} · ${seg.source}",
                                                color = Color.White.copy(alpha = 0.56f),
                                                fontSize = 10.sp,
                                                style = tnumStyle
                                            )
                                        }
                                        Text(
                                            text = "立即跳过",
                                            color = IceCyan,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.12f))
                                                .clickable {
                                                    controller.seekTo(seg.endMs)
                                                    menuPage = null
                                                }
                                                .padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    PlayerMenuPage.DANMAKU -> PlayerFloatingPanel(videoBackdrop,
                        title = "弹幕",
                        width = 308.dp,
                        maxHeight = (screenHeightDp * 0.78f).dp,
                        showHeader = false,
                        onClose = { menuPage = null }
                    ) {
                        AnimatedContent(
                            targetState = dmSubPage,
                            transitionSpec = {
                                val forward = targetState.ordinal > initialState.ordinal
                                if (forward) {
                                    (fadeIn(tween(180)) + slideInHorizontally(tween(210, easing = PanelEase)) { it / 5 }) togetherWith
                                        (fadeOut(tween(130)) + slideOutHorizontally(tween(180, easing = PanelEase)) { -it / 6 })
                                } else {
                                    (fadeIn(tween(180)) + slideInHorizontally(tween(210, easing = PanelEase)) { -it / 5 }) togetherWith
                                        (fadeOut(tween(130)) + slideOutHorizontally(tween(180, easing = PanelEase)) { it / 6 })
                                }
                            },
                            label = "danmakuSubPage"
                        ) { page ->
                            when (page) {
                                DanmakuPanelPage.ROOT -> Column(
                                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    PanelSectionLabel("弹幕")
                                    PanelMenuRow(
                                        icon = Icons.Rounded.Search,
                                        title = "在线弹幕搜索",
                                        subtitle = danmakuStatus,
                                        showArrow = true
                                    ) { dmSubPage = DanmakuPanelPage.SEARCH }
                                    PanelMenuRow(
                                        icon = Icons.Rounded.Refresh,
                                        title = "重新匹配弹幕",
                                        subtitle = if (enabledDanmakuSources.isNotEmpty()) "${enabledDanmakuSources.size} 个启用源（清除当前同源绑定）" else "未配置弹幕源"
                                    ) {
                                        showDanmaku = true
                                        loadDanmakuForCurrent(clearSeriesBinding = true)
                                    }
                                    PanelDivider()
                                    PanelSectionLabel("外观与过滤")
                                    val areaPct = ((settings.danmakuAreaRatio.takeIf { it > 0f } ?: settings.danmakuArea.fraction) * 100).roundToInt()
                                    PanelMenuRow(
                                        icon = Icons.Rounded.Tune,
                                        title = "显示设置",
                                        subtitle = "区域 ${areaPct}% · 透明度 ${(settings.danmakuOpacity * 100).toInt()}% · 字号 ${round(settings.danmakuFontScale * 14).toInt()}sp",
                                        showArrow = true
                                    ) { dmSubPage = DanmakuPanelPage.DISPLAY }
                                    PanelMenuRow(
                                        icon = Icons.Rounded.Close,
                                        title = "过滤关键词",
                                        subtitle = settings.danmakuBlockKeywords.ifBlank { "未设置" },
                                        showArrow = true
                                    ) { dmSubPage = DanmakuPanelPage.BLOCK }
                                    PanelDivider()
                                    PanelSwitchRow(
                                        title = if (showDanmaku) "关闭弹幕" else "开启弹幕",
                                        subtitle = "",
                                        checked = showDanmaku,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) { v ->
                                        showDanmaku = v
                                        onUpdateSettings { it.copy(danmakuEnabled = v) }
                                    }
                                }

                                DanmakuPanelPage.SEARCH -> Column(
                                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { dmSubPage = DanmakuPanelPage.ROOT }
                                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = Color.White, modifier = Modifier.size(18.dp))
                                            Text("在线弹幕", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        PlayerIconBtn(
                                            icon = Icons.Rounded.Settings,
                                            contentDescription = "显示设置",
                                            tint = Color.White.copy(alpha = 0.85f),
                                            size = 34.dp,
                                            iconSize = 19.dp
                                        ) { dmSubPage = DanmakuPanelPage.DISPLAY }
                                    }

                                    // 紧凑单行搜索栏（参考 iOS 样式）
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(38.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color.White.copy(alpha = 0.10f))
                                                .padding(horizontal = 12.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            if (dmSearchKeyword.isEmpty()) {
                                                Text("输入片名", color = Color.White.copy(alpha = 0.42f), fontSize = 12.5.sp)
                                            }
                                            BasicTextField(
                                                value = dmSearchKeyword,
                                                onValueChange = { resetResults(); dmSearchKeyword = it },
                                                singleLine = true,
                                                textStyle = TextStyle(color = Color.White, fontSize = 12.5.sp),
                                                cursorBrush = SolidColor(IceCyan),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                        if (state.currentSource?.episodeNumber != null || playlist.size > 1) {
                                            Box(
                                                modifier = Modifier
                                                    .width(52.dp)
                                                    .height(38.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(Color.White.copy(alpha = 0.10f))
                                                    .padding(horizontal = 8.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (episodeFilter.isEmpty()) {
                                                    Text("集", color = Color.White.copy(alpha = 0.42f), fontSize = 12.sp)
                                                }
                                                BasicTextField(
                                                    value = episodeFilter,
                                                    onValueChange = { episodeFilter = it.filter(Char::isDigit).take(4) },
                                                    singleLine = true,
                                                    textStyle = TextStyle(color = Color.White, fontSize = 12.5.sp, fontFeatureSettings = "tnum"),
                                                    cursorBrush = SolidColor(IceCyan),
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.16f))
                                                .clickable {
                                                    if (dmSearchKeyword.isNotBlank()) {
                                                        if (enabledDanmakuSources.isEmpty()) {
                                                            Toast.makeText(context, "请先在设置 → 弹幕管理中添加弹幕源", Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            resetResults()
                                                            val keyword = dmSearchKeyword
                                                            dmSearching = true
                                                            dmSearchJob = scope.launch {
                                                                DanmakuEngine.searchManualCandidates(enabledDanmakuSources, keyword).collect { batch ->
                                                                    dmFinished++
                                                                    if (batch.isNotEmpty()) {
                                                                        dmCandidates = (dmCandidates + batch).distinctBy { Triple(it.sourceUrl, it.animeId, it.animeTitle) }
                                                                    }
                                                                }
                                                                dmSearching = false
                                                                if (dmCandidates.isEmpty()) Toast.makeText(context, "未搜索到匹配弹幕", Toast.LENGTH_SHORT).show()
                                                            }
                                                        }
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (dmSearching) {
                                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                            } else {
                                                Icon(Icons.Rounded.Search, "搜索", tint = Color.White, modifier = Modifier.size(19.dp))
                                            }
                                        }
                                    }

                                    val targetEpFilter = episodeFilter.toIntOrNull()
                                    val sortedDmCandidates = remember(dmCandidates, targetEpFilter, dmSearchKeyword) {
                                        val normKw = DanmakuEngine.normalizeAnimeTitleForMatch(dmSearchKeyword)
                                        val kwWantsSpecial = DanmakuEngine.isSpecialOrMovieTitle(dmSearchKeyword)
                                        dmCandidates.sortedBy { anime ->
                                            val hasTargetEp = targetEpFilter == null || anime.episodes.anyIndexedOrMatch(targetEpFilter)
                                            val matchPenalty = if (hasTargetEp) 0 else 10_000
                                            val normAt = DanmakuEngine.normalizeAnimeTitleForMatch(anime.animeTitle)
                                            val titlePenalty = when {
                                                normKw.isBlank() -> 0
                                                normAt.equals(normKw, ignoreCase = true) -> -200
                                                normAt.startsWith(normKw, ignoreCase = true) -> (normAt.length - normKw.length).coerceAtLeast(1)
                                                normAt.contains(normKw, ignoreCase = true) -> 100 + normAt.length
                                                else -> 500 + normAt.length
                                            }
                                            val specialPenalty = if ((targetEpFilter ?: 0) > 1 && !kwWantsSpecial && DanmakuEngine.isSpecialOrMovieTitle(anime.animeTitle, anime.typeDescription)) 300 else 0
                                            val epCountBonus = if ((targetEpFilter ?: 0) > 1) -anime.episodes.size.coerceAtMost(500) / 10 else 0
                                            matchPenalty + titlePenalty + specialPenalty + epCountBonus
                                        }
                                    }
                                    val matchedAnimeCount = remember(sortedDmCandidates, targetEpFilter) {
                                        if (targetEpFilter == null) sortedDmCandidates.size
                                        else sortedDmCandidates.count { it.episodes.anyIndexedOrMatch(targetEpFilter) }
                                    }

                                    val searchMeta = buildList {
                                        targetEpFilter?.let { add("第 $it 集") }
                                        add(if (dmSearching) "搜索中 · $dmFinished / ${enabledDanmakuSources.size} 个源" else "${enabledDanmakuSources.size} 个来源")
                                        if (sortedDmCandidates.isNotEmpty()) {
                                            if (targetEpFilter != null) add("命中 $matchedAnimeCount / ${sortedDmCandidates.size} 个结果")
                                            else add("${sortedDmCandidates.size} 个结果")
                                        }
                                    }.joinToString(" · ")
                                    Text(searchMeta, color = Color.White.copy(alpha = 0.54f), fontSize = 11.sp, modifier = Modifier.padding(horizontal = 2.dp))

                                    if (sortedDmCandidates.isNotEmpty()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            sortedDmCandidates.take(dmLimit).forEach { anime ->
                                                val key = "${anime.sourceUrl}|${anime.animeId}|${anime.animeTitle}"
                                                val matches = remember(anime, episodeFilter) {
                                                    val target = episodeFilter.toIntOrNull()
                                                    anime.episodes.filterIndexed { index, episode ->
                                                        val number = DanmakuSeriesBindingLogic.extractEpisodeNumber(episode.title)
                                                        target == null || (number ?: (index + 1)) == target
                                                    }
                                                }
                                                val singleEp = if (matches.size == 1) matches.first() else null
                                                val singleEpKey = singleEp?.let { "${anime.sourceUrl}|${it.episodeId}" }
                                                val singleEpCount = singleEpKey?.let { dmEpCounts[it] } ?: singleEp?.commentCount
                                                val isAppliedSingle = singleEpKey != null && activeManualEpKey == singleEpKey
                                                val expanded = expandedAnimeKey == key
                                                if (expanded || singleEp != null) {
                                                    LaunchedEffect(key, episodeFilter, expanded) {
                                                        matches.take(4).forEach { ep ->
                                                            val k = "${anime.sourceUrl}|${ep.episodeId}"
                                                            if (ep.commentCount == null && k !in dmEpCounts) {
                                                                DanmakuEngine.fetchCount(anime.sourceUrl, ep.episodeId)?.let { n ->
                                                                    if (k !in dmEpCounts) dmEpCounts = dmEpCounts + (k to n)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }

                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .background(if (isAppliedSingle) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.07f))
                                                        .clickable {
                                                            if (singleEp != null) {
                                                                bindAnimeEpisode(anime, singleEp)
                                                            } else {
                                                                val nextExpanded = if (expanded) null else key
                                                                expandedAnimeKey = nextExpanded

                                                            }
                                                        }
                                                        .padding(horizontal = 11.dp, vertical = 10.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Icon(Icons.Rounded.ChatBubbleOutline, null, tint = Color.White.copy(alpha = 0.80f), modifier = Modifier.size(18.dp))
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(anime.animeTitle, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                                            val countLabel = if (singleEp != null) {
                                                                if (singleEpCount != null) "$singleEpCount 条弹幕" else "条数未知 · 点击加载"
                                                            } else {
                                                                val firstMatchedCnt = matches.firstOrNull()?.let { dmEpCounts["${anime.sourceUrl}|${it.episodeId}"] ?: it.commentCount }
                                                                if (firstMatchedCnt != null) "共 ${anime.episodes.size} 集 · 首匹配 $firstMatchedCnt 条"
                                                                else "${anime.episodes.size} 集"
                                                            }
                                                            val desc = if (singleEp != null) {
                                                                "$countLabel · ${anime.sourceName} · ${singleEp.title}"
                                                            } else {
                                                                "${anime.sourceName} · $countLabel"
                                                            }
                                                            Text(desc, color = Color.White.copy(alpha = 0.64f), fontSize = 10.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, style = tnumStyle)
                                                        }
                                                        if (singleEp != null) {
                                                            Icon(
                                                                imageVector = if (isAppliedSingle) Icons.Rounded.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                                                                contentDescription = if (isAppliedSingle) "已选中" else "选择",
                                                                tint = if (isAppliedSingle) Color.White else Color.White.copy(alpha = 0.62f),
                                                                modifier = Modifier.size(20.dp)
                                                            )
                                                        } else {
                                                            Text(if (expanded) "收起" else "选集", color = IceCyan, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                                        }
                                                    }
                                                    if (singleEp == null && expanded) {
                                                        Spacer(Modifier.height(8.dp))
                                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                            if (matches.isEmpty()) {
                                                                Text("没有匹配集数，可清空集数查看全部", color = Color.White.copy(alpha = 0.56f), fontSize = 11.sp)
                                                            }
                                                            matches.forEach { ep ->
                                                                val epKey = "${anime.sourceUrl}|${ep.episodeId}"
                                                                val epCnt = dmEpCounts[epKey] ?: ep.commentCount
                                                                val epApplied = activeManualEpKey == epKey
                                                                Box(
                                                                    modifier = Modifier
                                                                        .clip(RoundedCornerShape(8.dp))
                                                                        .background(if (epApplied) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.12f))
                                                                        .clickable {
                                                                            bindAnimeEpisode(anime, ep)
                                                                        }
                                                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                                                ) {
                                                                    val chipLabel = if (epCnt != null) "${ep.title.take(10)} · ${epCnt}条" else "${ep.title.take(10)} · 条数未知"
                                                                    Text(chipLabel, color = Color.White, fontSize = 10.5.sp, style = tnumStyle)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (dmLimit < sortedDmCandidates.size) {
                                            Text("显示更多结果", color = IceCyan, modifier = Modifier.clickable { dmLimit += 20 }.padding(10.dp))
                                        }
                                    } else if (!dmSearching) {
                                        Text(
                                            text = "输入片名并点击右侧放大镜，即可从已启用弹幕源手动匹配。",
                                            color = Color.White.copy(alpha = 0.50f),
                                            fontSize = 11.5.sp,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.16f))
                                                .clickable { menuPage = null }
                                                .padding(horizontal = 18.dp, vertical = 7.dp)
                                        ) {
                                            Text("完成", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }

                                DanmakuPanelPage.DISPLAY -> Column(
                                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable { dmSubPage = DanmakuPanelPage.ROOT }
                                            .padding(horizontal = 4.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = Color.White, modifier = Modifier.size(18.dp))
                                        Text("显示设置", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val ratio = settings.danmakuAreaRatio.takeIf { it > 0f } ?: settings.danmakuArea.fraction
                                        PlayerSliderRow("显示区域", "${kotlin.math.round(ratio * 100).toInt()}%", ratio, 0.2f..1f) { v ->
                                            onUpdateSettings { it.copy(danmakuAreaRatio = kotlin.math.round(v * 100) / 100f) }
                                        }
                                        PlayerSliderRow("透明度", "${(settings.danmakuOpacity * 100).toInt()}%", settings.danmakuOpacity, 0.2f..1.0f) { v ->
                                            onUpdateSettings { it.copy(danmakuOpacity = v) }
                                        }
                                        PlayerSliderRow("字号", "${kotlin.math.round(settings.danmakuFontScale * 14).toInt()} sp", settings.danmakuFontScale * 14, 10f..36f) { v ->
                                            onUpdateSettings { it.copy(danmakuFontScale = kotlin.math.round(v) / 14f) }
                                        }
                                        PlayerSliderRow("滚动速度", String.format(Locale.US, "%.1fx", settings.danmakuSpeed), settings.danmakuSpeed, 0.5f..2.0f) { v ->
                                            onUpdateSettings { it.copy(danmakuSpeed = v) }
                                        }
                                        PlayerSliderRow("描边粗细", String.format(Locale.US, "%.1f", settings.danmakuStrokeWidth), settings.danmakuStrokeWidth, 0f..3.0f) { v ->
                                            onUpdateSettings { it.copy(danmakuStrokeWidth = kotlin.math.round(v * 10f) / 10f) }
                                        }
                                        PlayerSliderRow("时间偏移", String.format(Locale.US, "%+.1fs", settings.danmakuTimeOffsetSec), settings.danmakuTimeOffsetSec, -15f..15f) { v ->
                                            onUpdateSettings { it.copy(danmakuTimeOffsetSec = round(v * 2f) / 2f) }
                                        }
                                        PanelSwitchRow(
                                            title = "弹幕粗体",
                                            subtitle = "",
                                            checked = settings.danmakuBold
                                        ) { v -> onUpdateSettings { it.copy(danmakuBold = v) } }
                                    }
                                }

                                DanmakuPanelPage.BLOCK -> Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable { dmSubPage = DanmakuPanelPage.ROOT }
                                            .padding(horizontal = 4.dp, vertical = 4.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = Color.White, modifier = Modifier.size(18.dp))
                                        Text("过滤关键词", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    BlockWordEditor(settings.danmakuBlockKeywords, Color.White) { words ->
                                        onUpdateSettings { it.copy(danmakuBlockKeywords = words) }
                                    }
                                }
                            }
                        }
                    }

                    PlayerMenuPage.ENGINE -> PlayerFloatingPanel(videoBackdrop,
                        title = "播放内核",
                        width = 324.dp,
                        maxHeight = (screenHeightDp * .82f).dp,
                        onClose = { menuPage = null }
                    ) {
                        val selection by controller.selection.collectAsState()
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            val decoder = if (diagnostics.engineType == activeEngineType) diagnostics.hwdecCurrent else "-"
                            val p5 = activeEngineType == EngineType.MPV && diagnostics.dvP5Mapping
                            val showExoSection = activeEngineType == EngineType.MEDIA3
                            val showMpvSection = activeEngineType == EngineType.MPV

                            val p5DecLabel = if (decoder.contains("mediacodec", ignoreCase = true)) "P5 硬解拷帧 ($decoder)" else "P5 软解"
                            PanelSectionLabel("当前运行 · ${activeEngineType.shortLabel} · ${if (p5) p5DecLabel else decoder}")
                            if (activeEngineType == EngineType.MPV) {
                                Text("掉帧  解码 ${diagnostics.voDropFrameCount} · 显示 ${diagnostics.frameDropCount} · 缓存 ${diagnostics.demuxerCacheDuration}s" +
                                    if (diagnostics.pausedForCache) " · 缓冲中" else "",
                                    color = Color.White.copy(alpha = .76f), fontSize = 11.5.sp)
                            }
                            EnginePreference.entries.forEach { pref ->
                                val name = when (pref) {
                                    EnginePreference.AUTO -> "自动"
                                    EnginePreference.MEDIA3 -> "锁定 ExoPlayer"
                                    EnginePreference.MPV -> "锁定 MPV"
                                }
                                MenuSelectRow(name, when (pref) {
                                    EnginePreference.AUTO -> "智能双核，优先 ExoPlayer，播放失败或持续掉帧时切换 MPV"
                                    EnginePreference.MEDIA3 -> if (p5) "尝试 ExoPlayer 杜比映射" else "优先使用 ExoPlayer 硬解"
                                    else -> "仅使用 MPV，不自动换核"
                                }, selection == pref) {
                                    if (!isResolvingStream) {
                                        onUpdateSettings { it.copy(enginePreference = pref,
                                            defaultEngine = if (pref == EnginePreference.MPV) EngineType.MPV else EngineType.MEDIA3) }
                                        controller.applySettings(settings.copy(enginePreference = pref))
                                        controller.applyEnginePreference(pref)
                                    }
                                }
                            }
                            if (isResolvingStream) PanelSectionLabel("正在解析，请稍后切换")

                            // === ExoPlayer 专属设置区 ===
                            if (showExoSection) {
                                PanelDivider()
                                PanelSectionLabel("ExoPlayer · 杜比策略（重新打开生效）")
                                DolbyOutputPolicy.entries.forEach { policy ->
                                    MenuSelectRow(policy.label, policy.description, settings.dolbyOutputPolicy == policy) {
                                        onUpdateSettings { it.copy(dolbyOutputPolicy = policy) }
                                    }
                                }
                                PanelDivider()
                                PanelSectionLabel("ExoPlayer · 杜比映射")
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ExoDvToneMapMode.entries.forEach { mode ->
                                        PanelOptionPill(mode.shortLabel, settings.exoDvToneMapMode == mode) {
                                            onUpdateSettings { it.copy(exoDvToneMapMode = mode) }
                                        }
                                    }
                                }
                                Text(
                                    text = "${settings.exoDvToneMapMode.description}。仅影响 ExoPlayer GPU 映射",
                                    color = Color.White.copy(alpha = 0.62f),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }

                            // === MPV 专属设置区 ===
                            if (showMpvSection) {
                                PanelDivider()
                                PanelSectionLabel(if (p5) "MPV 设置 · ${if (decoder.contains("mediacodec", ignoreCase = true)) "P5 硬解拷帧" else "P5 软解"}" else "MPV 解码设置")
                                PanelSwitchRow("P5 软解流畅优先", "4K 软解启用全帧去块加速，减少掉帧并保留原色彩", settings.p5Fast) { fast ->
                                    onUpdateSettings { it.copy(p5Fast = fast) }
                                }
                                PanelSectionLabel("MPV · 解码方式")
                                HwdecMode.entries.forEach { mode ->
                                    MenuSelectRow(
                                        label = mode.label,
                                        sub = mode.description,
                                        selected = settings.mpvHwdecMode == mode
                                    ) {
                                        controller.clearDeviceCompatRules(recoverVo = false, recoverHwdec = true)
                                        onUpdateSettings { it.copy(mpvHwdecMode = mode) }
                                    }
                                }
                                if (diagnostics.hwdecCurrent == "no" && !diagnostics.dvP5Mapping && diagnostics.width >= 2560) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 6.dp, vertical = 3.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "当前为 4K 纯软解，高倍速受 CPU 算力限制；可尝试 HW+ 硬件兼容",
                                            color = Color.White.copy(alpha = 0.72f),
                                            fontSize = 11.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        PanelOptionPill("切 HW+", false) {
                                            controller.clearDeviceCompatRules(recoverVo = false, recoverHwdec = true)
                                            onUpdateSettings { it.copy(mpvHwdecMode = HwdecMode.MEDIACODEC_COPY) }
                                        }
                                    }
                                }
                                PanelDivider()
                                PanelSwitchRow(
                                    "MPV 优先 HDR10 基础层",
                                    "P7 / P8.1 使用基础层，P5 不变。重新打开生效",
                                    settings.mpvPreferHdrBase
                                ) { enabled -> onUpdateSettings { it.copy(mpvPreferHdrBase = enabled) } }
                                PanelDivider()
                                PanelSectionLabel("MPV · 杜比与 HDR 色调映射")
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ToneMappingMode.entries.forEach { tm ->
                                        val pillLabel = if (tm == ToneMappingMode.OFF) "自动" else tm.label
                                        PanelOptionPill(pillLabel, settings.toneMappingAlgorithm == tm) {
                                            onUpdateSettings { it.copy(toneMappingAlgorithm = tm) }
                                        }
                                    }
                                }
                                Text(
                                    text = "仅影响 MPV。杜比 P5 优先保色，可能改用软解",
                                    color = Color.White.copy(alpha = 0.62f),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )

                                if (settings.mpvDeviceCompatRules.isNotEmpty()) {
                                    PanelDivider()
                                    MenuSelectRow(
                                        label = "重置本机解码兼容记录",
                                        sub = "当前已规避 ${settings.mpvDeviceCompatRules.size} 项异常，点击恢复重试",
                                        selected = false
                                    ) {
                                        controller.clearDeviceCompatRules(recoverVo = true, recoverHwdec = true)
                                        Toast.makeText(context, "已重置本机解码兼容记录", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                    }

                    PlayerMenuPage.ASPECT -> PlayerFloatingPanel(videoBackdrop,
                        title = "画面比例与旋转",
                        width = 276.dp,
                        maxHeight = (screenHeightDp * 0.68f).dp,
                        showHeader = true,
                        onClose = { menuPage = null }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PanelSectionLabel("画面比例")
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                VideoScaleMode.entries.forEach { m ->
                                    val sel = videoScaleMode == m
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (sel) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                                            .clickable {
                                                videoScaleMode = m
                                                videoZoom = 1.0f
                                                controller.setVideoScaleMode(m)
                                            }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = m.label,
                                            color = if (sel) Color.White else Color.White.copy(alpha = 0.66f),
                                            fontSize = 12.sp,
                                            fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (activeEngineType == EngineType.MEDIA3) {
                                    PanelSwitchRow("裁去 4∶3 两侧黑边", "用于宽屏视频内嵌的老片画面", cropPillars) { cropPillars = it }
                                }
                                PanelSectionLabel(when (videoScaleMode) {
                                    VideoScaleMode.FILL -> "等比铺满屏幕，裁掉超出部分"
                                    VideoScaleMode.STRETCH -> "拉伸到屏幕宽高，画面比例会改变"
                                    else -> "保持原比例，完整显示"
                                })
                                PlayerSliderRow("自由缩放", String.format(Locale.US, "%.2fx", videoZoom), videoZoom, 0.5f..2.0f) {
                                    videoZoom = round(it * 20f) / 20f
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(0f, 90f, 180f, 270f).forEach { deg ->
                                        PanelOptionPill("${deg.toInt()}°", videoRotationDeg == deg) { videoRotationDeg = deg }
                                    }
                                    PanelOptionPill("镜像", videoMirrorX) { videoMirrorX = !videoMirrorX }
                                    PanelOptionPill("重置默认", false) {
                                        cropPillars = false
                                        videoScaleMode = VideoScaleMode.FIT
                                        controller.setVideoScaleMode(VideoScaleMode.FIT)
                                        videoZoom = 1f; videoRotationDeg = 0f; videoMirrorX = false
                                    }
                                }
                            }

                        }
                    }

                    PlayerMenuPage.MORE -> PlayerFloatingPanel(videoBackdrop,
                        title = "更多设置",
                        width = 286.dp,
                        maxHeight = (screenHeightDp * 0.78f).dp,
                        showHeader = true,
                        onClose = { menuPage = null }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val enhanceSummary = buildList {
                                if (renderConfig.mpvSuperResMode != com.prism.player.core.player.MpvSuperResMode.OFF) {
                                    add(renderConfig.mpvSuperResMode.shortLabel)
                                }
                                if (renderConfig.mpvInterpolationMode != com.prism.player.core.player.MpvInterpolationMode.OFF) {
                                    add(renderConfig.mpvInterpolationMode.shortLabel)
                                }
                            }.joinToString(" · ").ifBlank { "关闭" }
                            PanelMenuRow(
                                icon = Icons.Rounded.Tune,
                                title = "画质增强",
                                subtitle = "超分辨率与帧率同步",
                                trailingText = enhanceSummary,
                                showArrow = true
                            ) {
                                menuPage = PlayerMenuPage.IMAGE_ENHANCE
                            }
                            val sleepLabel = when {
                                sleepTimerOption == -1 -> "播完本集"
                                sleepRemainingSec > 0 -> "${sleepRemainingSec / 60}:${(sleepRemainingSec % 60).toString().padStart(2, '0')}"
                                else -> "关闭"
                            }
                            PanelMenuRow(Icons.Rounded.Timer, "定时关闭", trailingText = sleepLabel, showArrow = true) {
                                menuPage = PlayerMenuPage.TIMER
                            }
                            PanelMenuRow(Icons.Rounded.BugReport, "OSD 与播放诊断", trailingText = if (showHud) "已开启" else "关闭", showArrow = true) {
                                menuPage = PlayerMenuPage.DIAGNOSTICS
                            }
                            PanelMenuRow(
                                icon = Icons.Rounded.Cast,
                                title = "投屏 / 分享",
                                subtitle = "系统无线投屏或分享片名",
                                showArrow = true
                            ) {
                                menuPage = null
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_CAST_SETTINGS))
                                }.onFailure {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, title)
                                    }
                                    runCatching { context.startActivity(Intent.createChooser(share, "投屏 / 分享")) }
                                }
                            }
                            PanelDivider()
                            PanelSwitchRow("控件自动隐藏", "播放时 4.5 秒后收起", autoHide, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) { autoHide = it }
                        }
                    }
                    PlayerMenuPage.IMAGE_ENHANCE -> PlayerFloatingPanel(videoBackdrop,
                        title = "画质增强",
                        width = 304.dp,
                        maxHeight = (screenHeightDp * 0.80f).dp,
                        onParent = { menuPage = PlayerMenuPage.MORE },
                        onClose = { menuPage = null }
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (activeEngineType != EngineType.MPV) {
                                Text(
                                    text = "当前为 Media3 内核，开启任意增强项将自动切换至 libmpv 生效",
                                    color = Color.White.copy(alpha = 0.68f),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            PanelSectionLabel("实时超分 (Anime4K)")
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                com.prism.player.core.player.MpvSuperResMode.entries.forEach { sr ->
                                    PanelOptionPill(sr.shortLabel, renderConfig.mpvSuperResMode == sr) {
                                        if (sr != com.prism.player.core.player.MpvSuperResMode.OFF) {
                                            controller.clearDeviceCompatRules(recoverVo = true, recoverHwdec = false)
                                        }
                                        controller.setSessionSuperResMode(sr)
                                        if (sr != com.prism.player.core.player.MpvSuperResMode.OFF && activeEngineType != EngineType.MPV) {
                                            controller.switchEngine(EngineType.MPV)
                                            Toast.makeText(context, "已自动切换至 libmpv 并开启「${sr.shortLabel}」", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                            Text(
                                text = renderConfig.mpvSuperResMode.description + " · 仅本次与同剧集生效，4K 自动跳过" +
                                    diagnostics.superResStatus.takeIf { activeEngineType == EngineType.MPV && it.isNotBlank() }?.let { "\n当前状态：$it" }.orEmpty(),
                                color = Color.White.copy(alpha = 0.64f),
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            PanelDivider()
                            PanelSectionLabel("帧率同步（防抖动）")
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                com.prism.player.core.player.MpvInterpolationMode.entries.forEach { interp ->
                                    PanelOptionPill(interp.shortLabel, renderConfig.mpvInterpolationMode == interp) {
                                        controller.setSessionInterpolationMode(interp)
                                        if (interp != com.prism.player.core.player.MpvInterpolationMode.OFF && activeEngineType != EngineType.MPV) {
                                            controller.switchEngine(EngineType.MPV)
                                            Toast.makeText(context, "已自动切换至 libmpv 并开启帧率同步", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                            Text(
                                text = renderConfig.mpvInterpolationMode.description +
                                    diagnostics.syncInterpStatus.takeIf { activeEngineType == EngineType.MPV && it.isNotBlank() }?.let { "\n当前状态：$it" }.orEmpty(),
                                color = Color.White.copy(alpha = 0.62f),
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    PlayerMenuPage.TIMER -> PlayerFloatingPanel(videoBackdrop,
                        title = "定时关闭", width = 276.dp, maxHeight = (screenHeightDp * 0.8f).dp,
                        onParent = { menuPage = PlayerMenuPage.MORE }, onClose = { menuPage = null }
                    ) {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                            listOf(0 to "关闭", 15 to "15 分钟", 30 to "30 分钟", 60 to "60 分钟", -1 to "播完本集").forEach { (opt, label) ->
                                PanelMenuRow(Icons.Rounded.Timer, label, trailingText = if (sleepTimerOption == opt) "✓" else "") {
                                    sleepTimerOption = opt
                                    menuPage = PlayerMenuPage.MORE
                                }
                            }
                        }
                    }
                    PlayerMenuPage.DIAGNOSTICS -> PlayerFloatingPanel(videoBackdrop,
                        title = "播放诊断", width = 290.dp, maxHeight = (screenHeightDp * 0.78f).dp,
                        onParent = { menuPage = PlayerMenuPage.MORE }, onClose = { menuPage = null }
                    ) {
                        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                            PanelSwitchRow(
                                title = "显示诊断 HUD",
                                subtitle = "仅排障时开启",
                                checked = showHud,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                showHud = it
                                onUpdateSettings { s -> s.copy(defaultShowHud = it) }
                            }
                            PanelMenuRow(
                                icon = Icons.Rounded.BugReport,
                                title = "诊断报告",
                                subtitle = "查看 HTTP / 解码 / 最近错误日志",
                                showArrow = true
                            ) {
                                menuPage = null
                                showDiagDialog = true
                            }
                        }
                    }

                    else -> Unit
            }
            }
        }

        // 底部右下就近展开 iOS 磨砂浮窗（资源 / 选集 / 音轨 / 字幕 / 倍速）
        // 底部上拉横向 16:9 缩略图选集条（参考 CapyPlayer 底部抬升交互）
        AnimatedVisibility(
            visible = menuPage == PlayerMenuPage.EPISODES && !isInPipMode,
            enter = slideInVertically(spring(dampingRatio = 0.86f, stiffness = 420f)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .zIndex(4f)
        ) {
            val playEpFn = onPlayEpisode
            val epRowState = androidx.compose.foundation.lazy.rememberLazyListState(
                initialFirstVisibleItemIndex = currentPlaylistIdx.coerceAtLeast(0)
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.22f to Color(0xCC0A0D14),
                            1.0f to Color(0xF0080A10)
                        )
                    )
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(top = 18.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "选集 · 共 ${playlist.size} 集",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable { menuPage = null },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Close, "关闭选集", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
                val isWideEpStrip = settings.tabletMode && LocalConfiguration.current.screenWidthDp >= 600
                val cardWidth = if (isWideEpStrip) 208.dp else 160.dp
                LazyRow(
                    state = epRowState,
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(if (isWideEpStrip) 14.dp else 12.dp)
                ) {
                    items(playlist.size, key = { playlist[it].id }) { idx ->
                        val ep = playlist[idx]
                        val isCur = ep.id == state.currentSource?.mediaItemId
                        val covers = remember(ep) {
                            listOf(ep.primaryUrl, ep.episodeBackdrop, ep.seasonPoster, ep.seriesPoster, ep.backdropUrl)
                                .filter { it.isNotBlank() }.distinct()
                        }
                        var coverIndex by remember(covers) { mutableIntStateOf(0) }
                        val thumbUrl = covers.getOrNull(coverIndex)
                        val epNum = ep.episodeNumber ?: (idx + 1)
                        Column(
                            modifier = Modifier
                                .width(cardWidth)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    playEpFn?.invoke(ep)
                                    menuPage = null
                                }
                                .padding(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(Color(0xFF1A1E28))
                                    .border(
                                        width = if (isCur) 2.dp else 0.7.dp,
                                        color = if (isCur) Color(0xFF60A5FA) else Color.White.copy(alpha = 0.18f),
                                        shape = RoundedCornerShape(9.dp)
                                    )
                            ) {
                                Text(
                                    text = "E$epNum",
                                    color = Color.White.copy(alpha = 0.55f),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                                if (thumbUrl != null) {
                                    AsyncImage(
                                        model = thumbUrl,
                                        onError = {
                                            if (covers.getOrNull(coverIndex) == thumbUrl) coverIndex++
                                        },
                                        contentDescription = ep.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                if (isCur) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(6.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF2563EB))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Text("正在播放", color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (ep.progress > 0.02f) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .fillMaxWidth()
                                            .height(3.dp)
                                            .background(Color.Black.copy(alpha = 0.45f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(ep.progress.coerceIn(0f, 1f))
                                                .background(if (isCur) Color(0xFF60A5FA) else Color.White)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "第 $epNum 集",
                                color = if (isCur) Color(0xFF93C5FD) else Color.White.copy(alpha = 0.92f),
                                fontSize = if (isWideEpStrip) 12.5.sp else 12.sp,
                                fontWeight = if (isCur) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                            if (ep.name.isNotBlank()) {
                                Text(
                                    text = ep.name,
                                    color = if (isCur) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.62f),
                                    fontSize = if (isWideEpStrip) 11.sp else 10.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        val bottomMenuPage = menuPage?.takeIf { it.anchorBottom && it != PlayerMenuPage.EPISODES }
        val localDensity = androidx.compose.ui.platform.LocalDensity.current
        val screenWidthDp = LocalConfiguration.current.screenWidthDp.toFloat()
        val speedEndPadDp = remember(renderedBottomMenu, bottomOrigin, screenWidthDp) {
            if (renderedBottomMenu == PlayerMenuPage.SPEED && bottomOrigin != null) {
                val screenWidthPx = screenWidthDp * localDensity.density
                val distFromRightDp = ((screenWidthPx - bottomOrigin!!.center.x) / localDensity.density).coerceAtLeast(18f)
                (distFromRightDp - 64f).coerceIn(18f, (screenWidthDp - 146f).coerceAtLeast(18f)).dp
            } else {
                18.dp
            }
        }
        PlayerMenuReveal(
            visible = bottomMenuPage != null,
            origin = bottomOrigin,
            fromBottom = true,
            modifier = Modifier
                .zIndex(4f).imePadding().statusBarsPadding().navigationBarsPadding().align(Alignment.BottomEnd)
                .displayCutoutPadding()
                .padding(bottom = 76.dp, end = speedEndPadDp)
        ) {
            when (renderedBottomMenu) {
                    PlayerMenuPage.RESOURCES -> PlayerFloatingPanel(videoBackdrop,
                        title = "播放资源",
                        width = 388.dp,
                        maxHeight = (screenHeightDp * .78f).dp,
                        showHeader = true,
                        onParent = null,
                        onClose = { menuPage = null }
                    ) {
                        val resBadgePack = remember(settings.activeBadgePackId, BadgePackManager.revision.intValue) {
                            BadgePackManager.getPackById(context, settings.activeBadgePackId)
                        }
                        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (versionsLoading) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.6.dp, color = Color.White.copy(alpha = 0.78f))
                                    Text("正在聚合跨服资源…", color = Color.White.copy(alpha = 0.68f), fontSize = 11.sp)
                                }
                            }
                            if (availableVersions.isEmpty()) {
                                PanelSectionLabel("当前播放资源")
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = title.ifBlank { "直连资源" },
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = state.currentSource?.serverName?.takeIf { it.isNotBlank() } ?: "当前直链",
                                        color = Color.White.copy(alpha = 0.62f),
                                        fontSize = 11.sp
                                    )
                                }
                            } else {
                                val resTabs = remember(availableVersions) {
                                    val buckets = availableVersions.map {
                                        when {
                                            it.techSpecs.isIso -> "原盘"
                                            it.resolutionRank >= 2160 -> "4K"
                                            it.resolutionRank >= 1080 -> "1080P"
                                            else -> "其他"
                                        }
                                    }.distinct()
                                    if (buckets.size > 1) listOf("全部") + buckets else buckets
                                }
                                val filtered = remember(availableVersions, qualityFilter) {
                                    if (qualityFilter == "全部" || resTabs.size == 1) availableVersions
                                    else availableVersions.filter {
                                        val b = when {
                                            it.techSpecs.isIso -> "原盘"
                                            it.resolutionRank >= 2160 -> "4K"
                                            it.resolutionRank >= 1080 -> "1080P"
                                            else -> "其他"
                                        }
                                        b == qualityFilter
                                    }
                                }
                                if (resTabs.size > 1) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        resTabs.forEach { tab ->
                                            val active = qualityFilter == tab
                                            Text(
                                                text = tab,
                                                color = if (active) Color.White else Color.White.copy(alpha = 0.56f),
                                                fontSize = 11.5.sp,
                                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(if (active) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                                                    .clickable { qualityFilter = tab }
                                                    .padding(horizontal = 9.dp, vertical = 3.5.dp)
                                            )
                                        }
                                    }
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(filtered, key = { it.id }) { ver ->
                                        val selected = ver.id == activeVersionId ||
                                            (activeVersionId == null && ver.item.id == state.currentSource?.mediaItemId && ver.server.id == state.currentSource?.serverId)
                                        val cardShape = RoundedCornerShape(16.dp)
                                        val audioCount = remember(ver.id, ver.streamDetails) { ver.streamDetails.count { it.type.equals("Audio", true) } }
                                        val subCount = remember(ver.id, ver.streamDetails) { ver.streamDetails.count { it.type.equals("Subtitle", true) } }
                                        val versionTags = remember(ver.id, ver.techSpecs, resBadgePack) {
                                            val raw = buildList {
                                                ver.techSpecs.resolutionLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                                                ver.techSpecs.hdrLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                                                ver.techSpecs.bitDepth?.takeIf { it >= 10 }?.let { add("${it}bit") }
                                                ver.techSpecs.videoCodecLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                                                ver.techSpecs.audioLabel?.takeIf { it.isNotBlank() }?.let { add(it) }
                                            }.distinct()
                                            val isCustom = resBadgePack.rules.any { it.iconUrl.isNotBlank() }
                                            if (isCustom) {
                                                raw.filter { tag ->
                                                    BadgePackManager.hasIconRule(resBadgePack, tag) || tag in setOf("4K", "1080P", "720P", "HDR", "HDR10", "HDR10+", "DV", "SDR", "10bit", "HEVC", "AVC", "AV1")
                                                }.take(6)
                                            } else raw.take(6)
                                        }
                                        val sizeText = when {
                                            ver.sizeBytes >= 1024L * 1024L * 1024L ->
                                                String.format(Locale.US, "%.2f GB", ver.sizeBytes / (1024.0 * 1024.0 * 1024.0))
                                            ver.sizeBytes >= 1024L * 1024L ->
                                                String.format(Locale.US, "%.0f MB", ver.sizeBytes / (1024.0 * 1024.0))
                                            else -> ver.techSpecs.fileSizeLabel.orEmpty()
                                        }
                                        val rateText = ver.bitrateMbps?.takeIf { it > 0.0 }?.let {
                                            String.format(Locale.US, "%.1f Mbps", it)
                                        }.orEmpty()
                                        val srvAccent = if (ver.server.protocol == ServerProtocol.EMBY) Color(0xFF22C55E) else Color(0xFF818CF8)

                                        Column(
                                            modifier = Modifier
                                                .width(176.dp)
                                                .clip(cardShape)
                                                .background(if (selected) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.07f))
                                                .border(
                                                    width = if (selected) 1.4.dp else 0.8.dp,
                                                    color = if (selected) Color.White.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.14f),
                                                    shape = cardShape
                                                )
                                                .clickable {
                                                    if (!selected) onSwitchVersion?.invoke(ver)
                                                    menuPage = null
                                                }
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            // 第 1 行：服务器图标 + 名称 + 选中勾
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                val logoMod = Modifier.size(16.dp).clip(CircleShape)
                                                if (!ver.server.serverIcon.isNullOrBlank()) {
                                                    AsyncImage(model = ver.server.serverIcon, contentDescription = null, modifier = logoMod)
                                                } else {
                                                    Box(logoMod.background(srvAccent.copy(alpha = 0.24f)), contentAlignment = Alignment.Center) {
                                                        Text(ver.server.displayName.take(1), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                                Text(
                                                    text = ver.server.displayName,
                                                    color = Color.White,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (selected) {
                                                    Icon(Icons.Rounded.CheckCircle, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                                }
                                            }
                                            // 第 2 行：媒体徽章（复用详情页 PrismSpecBadge）
                                            Box(
                                                modifier = Modifier.fillMaxWidth().height(20.dp),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                if (versionTags.isNotEmpty()) {
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier.horizontalScroll(rememberScrollState())
                                                    ) {
                                                        versionTags.forEach { tag ->
                                                            PrismSpecBadge(tag = tag, pack = resBadgePack, compact = true)
                                                        }
                                                    }
                                                } else {
                                                    Text(
                                                        text = ver.techSpecs.resolutionLabel ?: "直连",
                                                        color = Color.White.copy(alpha = 0.68f),
                                                        fontSize = 10.5.sp
                                                    )
                                                }
                                            }
                                            // 第 3 行：音轨数 & 字幕数
                                            Row(
                                                modifier = Modifier.padding(top = 1.dp),
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, null, tint = Color.White.copy(alpha = 0.68f), modifier = Modifier.size(12.dp))
                                                    Text("$audioCount", color = Color.White.copy(alpha = 0.84f), fontSize = 11.sp, style = tnumStyle)
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    Icon(Icons.Rounded.Subtitles, null, tint = Color.White.copy(alpha = 0.68f), modifier = Modifier.size(12.dp))
                                                    Text("$subCount", color = Color.White.copy(alpha = 0.84f), fontSize = 11.sp, style = tnumStyle)
                                                }
                                            }
                                            // 第 4 行：体积 + 码率
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Rounded.Storage, null, tint = Color.White.copy(alpha = if (sizeText.isNotBlank()) 0.64f else 0.36f), modifier = Modifier.size(11.dp))
                                                    Text(
                                                        text = if (sizeText.isNotBlank()) " $sizeText" else " 暂无",
                                                        color = Color.White.copy(alpha = if (sizeText.isNotBlank()) 0.80f else 0.44f),
                                                        fontSize = 10.sp,
                                                        style = tnumStyle,
                                                        maxLines = 1
                                                    )
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Rounded.Speed, null, tint = Color.White.copy(alpha = if (rateText.isNotBlank()) 0.64f else 0.36f), modifier = Modifier.size(11.dp))
                                                    Text(
                                                        text = if (rateText.isNotBlank()) " $rateText" else " 暂无",
                                                        color = Color.White.copy(alpha = if (rateText.isNotBlank()) 0.80f else 0.44f),
                                                        fontSize = 10.sp,
                                                        style = tnumStyle,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }


                    PlayerMenuPage.SPEED -> PlayerFloatingPanel(videoBackdrop,
                        title = "倍速",
                        width = 128.dp,
                        maxHeight = 320.dp,
                        showHeader = false,
                        onClose = { menuPage = null }
                    ) {
                        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            speedMenuOptions.forEach { spd ->
                                val selected = abs(state.speed - spd) < 0.01f
                                val lbl = if (spd == spd.toInt().toFloat()) "${spd.toInt()}x" else "${spd}x"
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                                        .clickable {
                                            controller.setSpeed(spd)
                                            menuPage = null
                                        }
                                        .padding(horizontal = 12.dp, vertical = 7.5.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = lbl,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.80f),
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        style = tnumStyle
                                    )
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }

                    PlayerMenuPage.EPISODES -> PlayerFloatingPanel(videoBackdrop,
                        title = "选集",
                        width = 286.dp,
                        maxHeight = (screenHeightDp * 0.64f).dp,
                        showHeader = false,
                        onClose = { menuPage = null }
                    ) {
                        val playEpFn = onPlayEpisode
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            PanelSectionLabel("选集 · 共 ${playlist.size} 集")
                            LazyColumn(
                                state = androidx.compose.foundation.lazy.rememberLazyListState(initialFirstVisibleItemIndex = currentPlaylistIdx.coerceAtLeast(0)),
                                modifier = Modifier.heightIn(max = 260.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                items(playlist, key = { it.id }) { ep ->
                                    val isCur = ep.id == state.currentSource?.mediaItemId
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.10f)).border(0.5.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                                            .background(if (isCur) IceCyan.copy(alpha = 0.16f) else Color.Transparent, RoundedCornerShape(12.dp))
                                            .clickable {
                                                playEpFn?.invoke(ep)
                                                menuPage = null
                                            }
                                            .padding(horizontal = 10.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "E${ep.episodeNumber?.toString()?.padStart(2, '0') ?: "--"}",
                                            color = if (isCur) Color.White else Color.White.copy(alpha = 0.56f),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            style = tnumStyle
                                        )
                                        Text(
                                            text = ep.name,
                                            color = if (isCur) Color.White else Color.White.copy(alpha = 0.86f),
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isCur) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (isCur) Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    }
                                }
                            }
                        }
                    }

                    PlayerMenuPage.AUDIO -> PlayerFloatingPanel(videoBackdrop,
                        title = "音轨",
                        width = 296.dp,
                        maxHeight = (screenHeightDp * 0.68f).dp,
                        showHeader = false,
                        onClose = { menuPage = null }
                    ) {
                        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            PanelSectionLabel("音轨")
                            TrackListMenu(
                                tracks = state.audioTracks,
                                onSelect = { track ->
                                    audioRestored = true
                                    controller.selectAudioTrack(track.id)
                                    if (settings.rememberSeriesTracks) {
                                        trackKey?.let { key ->
                                            if (!track.isOff) {
                                                trackPrefs?.saveAudio(key, track.language, track.rawTitle.ifBlank { track.title }, track.codec)
                                            }
                                        }
                                    }
                                    menuPage = null
                                }
                            )
                            PanelDivider()
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                PlayerSliderRow(
                                    label = "音频延迟",
                                    valueText = String.format(Locale.US, "%+.1fs", state.audioDelaySec),
                                    value = state.audioDelaySec.toFloat().coerceIn(-5.0f, 5.0f),
                                    range = -5.0f..5.0f,
                                    minLabel = "-5.0s",
                                    midLabel = "0.0s",
                                    maxLabel = "+5.0s"
                                ) { v -> controller.setAudioDelay(round(v * 10f) / 10.0) }
                                DelaySteps(state.audioDelaySec) { delta ->
                                    val next = if (delta == 0.0) 0.0 else round((state.audioDelaySec + delta) * 10.0) / 10.0
                                    controller.setAudioDelay(next.coerceIn(-5.0, 5.0))
                                }
                            }
                        }
                    }

                    PlayerMenuPage.SUBTITLE -> {
                        val selectedSubTitle = state.subtitleTracks.firstOrNull { it.isSelected }?.title ?: "关闭"
                        val subFontSp = kotlin.math.round(settings.subFontScale * 24f).toInt().coerceIn(14, 44)
                        PlayerFloatingPanel(videoBackdrop,
                            title = "字幕",
                            width = 296.dp,
                            maxHeight = (screenHeightDp * 0.72f).dp,
                            showHeader = false,
                            onClose = { menuPage = null }
                        ) {
                            AnimatedContent(
                                targetState = subSubPage,
                                transitionSpec = {
                                    if (targetState != SubtitlePanelPage.ROOT) {
                                        (fadeIn(tween(210)) + slideInHorizontally(tween(240, easing = PanelEase)) { it / 4 }) togetherWith
                                            (fadeOut(tween(150)) + slideOutHorizontally(tween(200, easing = PanelEase)) { -it / 5 })
                                    } else {
                                        (fadeIn(tween(210)) + slideInHorizontally(tween(240, easing = PanelEase)) { -it / 4 }) togetherWith
                                            (fadeOut(tween(150)) + slideOutHorizontally(tween(200, easing = PanelEase)) { it / 5 })
                                    }
                                },
                                label = "subSubPage"
                            ) { page ->
                                when (page) {
                                    SubtitlePanelPage.ROOT -> Column(
                                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        PanelMenuRow(
                                            icon = Icons.Rounded.Subtitles,
                                            title = "内封字幕",
                                            subtitle = selectedSubTitle,
                                            showArrow = true
                                        ) { subSubPage = SubtitlePanelPage.EMBEDDED }

                                        PanelDivider()
                                        PanelMenuRow(
                                            icon = Icons.Rounded.UploadFile,
                                            title = "外挂字幕",
                                            subtitle = "导入本地 .ass / .srt / .vtt",
                                            showArrow = true
                                        ) {
                                            menuPage = null
                                            externalSubPicker.launch(arrayOf("*/*"))
                                        }
                                        PanelMenuRow(
                                            icon = Icons.Rounded.Search,
                                            title = "搜索字幕",
                                            subtitle = if (activeServer != null) "复用 ${activeServer.name} 远程字幕搜索" else "在线字幕搜索",
                                            showArrow = true
                                        ) { subSubPage = SubtitlePanelPage.SEARCH }

                                        PanelDivider()
                                        PanelMenuRow(
                                            icon = Icons.Rounded.Tune,
                                            title = "显示设置",
                                            subtitle = "字号 ${subFontSp}sp · 位置 ${persistedSubPosPct}% · 延迟 ${String.format(Locale.US, "%+.1fs", state.subDelaySec)}",
                                            showArrow = true
                                        ) { subSubPage = SubtitlePanelPage.DISPLAY }
                                    }

                                    SubtitlePanelPage.EMBEDDED -> Column(
                                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { subSubPage = SubtitlePanelPage.ROOT }
                                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = Color.White, modifier = Modifier.size(18.dp))
                                            Text("内封字幕", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        TrackListMenu(
                                            tracks = state.subtitleTracks,
                                            onSelect = { track ->
                                                subRestored = true
                                                controller.selectSubtitleTrack(track.id)
                                                if (settings.rememberSeriesTracks) {
                                                    trackKey?.let { key ->
                                                        trackPrefs?.saveSubtitle(key, track.language, track.rawTitle.ifBlank { track.title }, track.isOff, track.codec)
                                                    }
                                                }
                                                menuPage = null
                                            }
                                        )
                                    }

                                    SubtitlePanelPage.SEARCH -> Column(
                                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { subSubPage = SubtitlePanelPage.ROOT }
                                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = Color.White, modifier = Modifier.size(18.dp))
                                            Text("搜索字幕", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        Column(
                                            modifier = Modifier.padding(horizontal = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            val srv = activeServer
                                            val itemId = state.currentSource?.mediaItemId?.takeIf { it.isNotBlank() }
                                            if (srv != null && itemId != null) {
                                                var srvLang by remember(itemId) { mutableStateOf("chi") }
                                                var srvSearching by remember(itemId) { mutableStateOf(false) }
                                                var srvDownloadingId by remember(itemId) { mutableStateOf<String?>(null) }
                                                var srvSearchedOnce by remember(itemId) { mutableStateOf(false) }
                                                var srvResults by remember(itemId) { mutableStateOf<List<com.prism.player.core.server.MediaServerClient.ServerRemoteSubtitle>>(emptyList()) }
                                                val runServerSubSearch: (String) -> Unit = { langCode ->
                                                    if (!srvSearching) {
                                                        srvLang = langCode
                                                        srvSearching = true
                                                        scope.launch {
                                                            srvResults = com.prism.player.core.server.MediaServerClient()
                                                                .searchRemoteSubtitles(srv, itemId, langCode)
                                                            srvSearching = false
                                                            srvSearchedOnce = true
                                                        }
                                                    }
                                                }
                                                LaunchedEffect(itemId) {
                                                    if (!srvSearchedOnce) runServerSubSearch(srvLang)
                                                }
                                                PanelSectionLabel("${srv.name} · 服务器远程字幕")
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    listOf("chi" to "中文", "eng" to "英文", "jpn" to "日文").forEach { (code, lbl) ->
                                                        PanelOptionPill(lbl, srvLang == code) { runServerSubSearch(code) }
                                                    }
                                                    Spacer(Modifier.weight(1f))
                                                    PanelOptionPill(if (srvSearching) "搜索中" else "刷新", false) {
                                                        runServerSubSearch(srvLang)
                                                    }
                                                }
                                                when {
                                                    srvSearching -> {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                            modifier = Modifier.padding(vertical = 6.dp)
                                                        ) {
                                                            CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.6.dp, color = Color.White.copy(alpha = 0.8f))
                                                            Text("正在向 ${srv.protocol.label} 服务器检索字幕…", color = Color.White.copy(alpha = 0.72f), fontSize = 11.5.sp)
                                                        }
                                                    }
                                                    srvResults.isEmpty() -> {
                                                        Text("服务器暂未返回匹配的远程字幕（请确认服务端已启用 OpenSubtitles / Assrt 等字幕插件）", color = Color.White.copy(alpha = 0.62f), fontSize = 11.sp)
                                                    }
                                                    else -> {
                                                        srvResults.take(10).forEach { r ->
                                                            val busy = srvDownloadingId == r.id
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .clip(RoundedCornerShape(10.dp))
                                                                    .background(Color.White.copy(alpha = 0.08f))
                                                                    .clickable(enabled = srvDownloadingId == null) {
                                                                        srvDownloadingId = r.id
                                                                        scope.launch {
                                                                            com.prism.player.core.server.MediaServerClient()
                                                                                .downloadRemoteSubtitle(srv, itemId, r.id)
                                                                                .onSuccess { subUrl ->
                                                                                    if (!subUrl.isNullOrBlank()) {
                                                                                        controller.addExternalSubtitle(context, subUrl)
                                                                                        Toast.makeText(context, "已下载并挂载: ${r.name}", Toast.LENGTH_SHORT).show()
                                                                                    } else {
                                                                                        Toast.makeText(context, "已保存至服务器字幕库: ${r.name}", Toast.LENGTH_SHORT).show()
                                                                                    }
                                                                                    menuPage = null
                                                                                }
                                                                                .onFailure { err ->
                                                                                    Toast.makeText(context, "字幕下载失败: ${err.message}", Toast.LENGTH_LONG).show()
                                                                                }
                                                                            srvDownloadingId = null
                                                                        }
                                                                    }
                                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                            ) {
                                                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                                    Text(r.name, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                                    val meta = buildList {
                                                                        add(r.provider)
                                                                        add(r.format.uppercase(Locale.US))
                                                                        if (r.isHashMatch) add("精准匹配")
                                                                        if (r.downloadCount > 0) add("${r.downloadCount}次")
                                                                    }.joinToString(" · ")
                                                                    Text(meta, color = Color.White.copy(alpha = 0.60f), fontSize = 9.5.sp)
                                                                }
                                                                if (busy) {
                                                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 1.6.dp, color = Color.White)
                                                                } else {
                                                                    Text("下载", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            val hasApi = OnlineSubtitleProvider.hasAnyConfiguredApi(
                                                settings.subdlApiKey, settings.openSubtitlesApiKey, settings.assrtApiToken
                                            )
                                            if (hasApi) {
                                                if (srv != null && itemId != null) PanelDivider()
                                                PanelSectionLabel("第三方在线字幕")
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    OutlinedTextField(
                                                        value = subSearchQuery,
                                                        onValueChange = { subSearchQuery = it },
                                                        placeholder = { Text("影片名", fontSize = 11.sp, color = Color.White.copy(alpha = 0.42f)) },
                                                        singleLine = true,
                                                        colors = OutlinedTextFieldDefaults.colors(
                                                            focusedTextColor = Color.White,
                                                            unfocusedTextColor = Color.White,
                                                            focusedBorderColor = Color.White.copy(alpha = 0.36f),
                                                            unfocusedBorderColor = Color.White.copy(alpha = 0.14f)
                                                        ),
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    PanelOptionPill(if (subSearching) "搜.." else "搜索", true) {
                                                        if (!subSearching) {
                                                            subSearching = true
                                                            scope.launch {
                                                                subResults = OnlineSubtitleProvider.search(
                                                                    query = subSearchQuery,
                                                                    tmdbId = state.currentSource?.tmdbId,
                                                                    imdbId = state.currentSource?.imdbId,
                                                                    subdlApiKey = settings.subdlApiKey,
                                                                    openSubtitlesApiKey = settings.openSubtitlesApiKey,
                                                                    assrtApiToken = settings.assrtApiToken
                                                                )
                                                                subSearching = false
                                                            }
                                                        }
                                                    }
                                                }
                                                subResults.take(6).forEach { r ->
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clip(RoundedCornerShape(9.dp))
                                                            .background(Color.White.copy(alpha = 0.06f))
                                                            .clickable {
                                                                scope.launch {
                                                                    OnlineSubtitleProvider.downloadToCache(context, r)
                                                                        .onSuccess { uri ->
                                                                            controller.addExternalSubtitle(context, uri)
                                                                            Toast.makeText(context, "已挂载: ${r.title}", Toast.LENGTH_SHORT).show()
                                                                            menuPage = null
                                                                        }
                                                                        .onFailure { err ->
                                                                            Toast.makeText(context, "下载失败: ${err.message}", Toast.LENGTH_LONG).show()
                                                                        }
                                                                }
                                                            }
                                                            .padding(horizontal = 9.dp, vertical = 7.dp)
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(r.title, color = Color.White, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                            Text("${r.source} · ${r.language}", color = Color.White.copy(alpha = 0.56f), fontSize = 9.5.sp)
                                                        }
                                                    }
                                                }
                                            } else if (srv == null || itemId == null) {
                                                Text("当前为本地播放，可在「设置 → 字幕设置」配置第三方在线字幕 API Key。", color = Color.White.copy(alpha = 0.68f), fontSize = 11.5.sp)
                                            }
                                        }
                                    }

                                    SubtitlePanelPage.DISPLAY -> Column(
                                        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { subSubPage = SubtitlePanelPage.ROOT }
                                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "返回", tint = Color.White, modifier = Modifier.size(18.dp))
                                            Text("显示设置", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        Column(
                                            modifier = Modifier.padding(horizontal = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            PlayerSliderRow("字幕字号", "${subFontSp}sp", subFontSp.toFloat(), 14f..44f) { v ->
                                                val sp = kotlin.math.round(v).toInt().coerceIn(14, 44)
                                                val newScale = (sp / 24f).coerceIn(0.6f, 1.85f)
                                                onUpdateSettings { it.copy(subFontScale = newScale) }
                                                if (abs(state.subScale - 1.0) > 0.01) controller.setSubtitleScale(1.0)
                                            }
                                            PlayerSliderRow("字幕位置", "${persistedSubPosPct}%", persistedSubPosPct.toFloat(), 50f..100f) { v ->
                                                val pos = kotlin.math.round(v).toInt().coerceIn(50, 100)
                                                val marginPx = SubtitleTimingAndLayoutMath.subPosToBottomMarginPx(pos)
                                                onUpdateSettings { it.copy(subBottomMargin = marginPx) }
                                                controller.setSubtitlePos(pos)
                                            }
                                            PlayerSliderRow(
                                                label = "字幕延迟",
                                                valueText = String.format(Locale.US, "%+.2fs", state.subDelaySec),
                                                value = state.subDelaySec.toFloat().coerceIn(-10.0f, 10.0f),
                                                range = -10.0f..10.0f,
                                                minLabel = "-10.0s",
                                                midLabel = "0.0s",
                                                maxLabel = "+10.0s"
                                            ) { v ->
                                                controller.setSubtitleDelay(round(v * 20f) / 20.0)
                                            }
                                            DelaySteps(state.subDelaySec) { delta ->
                                                val next = if (delta == 0.0) 0.0 else round((state.subDelaySec + delta) * 20.0) / 20.0
                                                controller.setSubtitleDelay(next.coerceIn(-10.0, 10.0))
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                listOf("#FFFFFF" to "白", "#FFE066" to "黄", "#7DD3FC" to "冰蓝").forEach { (hex, lbl) ->
                                                    PanelOptionPill(lbl, settings.subTextColorHex.equals(hex, true)) {
                                                        onUpdateSettings { it.copy(subTextColorHex = hex) }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    else -> Unit
            }
        }
    }

    // 播放失败一键诊断弹窗
    if (showDiagDialog) {
        Dialog(
            onDismissRequest = {
                dismissedErrorForUri = state.currentSource?.uri
                showDiagDialog = false
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xF6111622))
                    .border(1.dp, PrismColors.Danger.copy(alpha = 0.42f), RoundedCornerShape(22.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.BugReport, null, tint = PrismColors.Danger, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("播放失败一键诊断", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }

                if (diagLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = IceBlue)
                        Spacer(Modifier.width(8.dp))
                        Text("正在探测 HTTP 重定向链与错误日志...", color = PrismColors.TextSecondary, fontSize = 12.sp)
                    }
                } else {
                    diagReport?.let { rep ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 280.dp)
                                .verticalScroll(rememberScrollState())
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = 0.45f))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DiagLine("脱敏 URL", rep.redactedUrl)
                            DiagLine("HTTP 探测", rep.httpProbeSummary)
                            DiagLine("内核与解码", rep.engineSummary)
                            DiagLine("渲染与缓冲", rep.renderSummary)
                            Text("最后 50 行错误/警告日志:", color = PrismColors.Warning, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                            Text(rep.recentErrorLogs, color = Color(0xFFD6E2FF), fontSize = 9.sp, fontFamily = FontFamily.Monospace, lineHeight = 13.sp)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassChip("复制诊断报告", true, {
                        val text = diagReport?.fullCopyText ?: "暂无报告"
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("prism_diag", text))
                        Toast.makeText(context, "诊断报告已复制", Toast.LENGTH_SHORT).show()
                    })
                    GlassChip("切换内核重试", false, {
                        dismissedErrorForUri = null
                        showDiagDialog = false
                        val next = if (activeEngineType == EngineType.MPV) EngineType.MEDIA3 else EngineType.MPV
                        controller.retryWithEngine(next, state.positionMs)
                    })
                    GlassChip("硬解兼容重试", false, {
                        dismissedErrorForUri = null
                        showDiagDialog = false
                        controller.retryWithEngine(EngineType.MPV, state.positionMs, HwdecMode.MEDIACODEC_COPY)
                    })
                    GlassChip("纯软解重试", false, {
                        dismissedErrorForUri = null
                        showDiagDialog = false
                        controller.retryWithEngine(EngineType.MPV, state.positionMs, HwdecMode.SOFTWARE)
                    })
                    GlassChip("关闭", false, {
                        dismissedErrorForUri = state.currentSource?.uri
                        showDiagDialog = false
                    })
                }
            }
        }
    }
}

@Composable
private fun PlayerMenuReveal(
    visible: Boolean,
    origin: Rect?,
    fromBottom: Boolean,
    modifier: Modifier,
    content: @Composable () -> Unit
) {
    AnimatedVisibility(
        visible = visible, modifier = modifier,
        enter = androidx.compose.animation.EnterTransition.None,
        exit = androidx.compose.animation.ExitTransition.None
    ) {
        val reveal = transition.animateFloat(
            transitionSpec = {
                if (targetState == EnterExitState.Visible) tween(310, easing = PanelEase)
                else tween(225, easing = CubicBezierEasing(.38f, .02f, .32f, 1f))
            }, label = "playerMenuReveal"
        ) { if (it == EnterExitState.Visible) 1f else 0f }
        var panelOrigin by remember { mutableStateOf(Offset.Zero) }
        // Measure outside the animated layer. Its movement must never feed back into the anchor.
        Box(Modifier.onGloballyPositioned { panelOrigin = it.positionInRoot() }) {
            Box(Modifier.graphicsLayer {
                val f = reveal.value.coerceIn(0f, 1f)
                val radius = minOf(22.dp.toPx(), size.width / 2, size.height / 2)
                val local = origin?.center?.minus(panelOrigin)
                    ?: Offset(size.width - radius, if (fromBottom) size.height - radius else radius)
                val x = local.x.coerceIn(radius, size.width - radius)
                val y = local.y.coerceIn(radius, size.height - radius)
                translationX = (local.x - x) * (1f - f)
                translationY = (local.y - y) * (1f - f)
                alpha = (f * 2.2f).coerceIn(0f, 1f)
                clip = f < .999f
                if (clip) {
                    val start = 1f - f
                    val corner = radius * start + 24.dp.toPx() * f
                    shape = androidx.compose.foundation.shape.GenericShape { bounds, _ ->
                        val rect = Rect(
                            (x - radius) * start, (y - radius) * start,
                            (x + radius) * start + bounds.width * f,
                            (y + radius) * start + bounds.height * f
                        )
                        addRoundRect(androidx.compose.ui.geometry.RoundRect(rect, CornerRadius(corner, corner)))
                    }
                }
            }.then(if (!visible) Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                        .changes.forEach { it.consume() }
                }
            } else Modifier)) { content() }
        }
    }
}

@Composable
private fun PlayerFloatingPanel(
    videoBackdrop: VideoFrostBackdrop,
    title: String,
    width: Dp,
    maxHeight: Dp,
    showHeader: Boolean = true,
    onClose: () -> Unit,
    onParent: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val panelShape = RoundedCornerShape(24.dp)
    val rimBrush = remember {
        Brush.linearGradient(
            0.00f to Color.White.copy(alpha = 0.30f),
            0.35f to Color.White.copy(alpha = 0.10f),
            0.68f to Color.White.copy(alpha = 0.08f),
            1.00f to Color.White.copy(alpha = 0.24f),
            start = Offset.Zero,
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
        )
    }
    Column(
        modifier = Modifier
            .width(width)
            .heightIn(max = maxHeight)
            .playerLiquidGlass(
                backdrop = videoBackdrop,
                role = PlayerGlassRole.FROSTED_PANEL,
                shape = panelShape
            )
            .border(0.85.dp, rimBrush, panelShape)
            .pointerInput(Unit) { detectTapGestures { /* 拦截面板内部点击不透传至遮罩 */ } }
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showHeader) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (onParent != null) {
                    PlayerIconBtn(Icons.AutoMirrored.Rounded.ArrowBack, "返回设置", size = 34.dp, iconSize = 18.dp, onClick = onParent)
                }
                Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(start = 6.dp))
                PlayerIconBtn(Icons.Rounded.Close, "关闭", size = 40.dp, iconSize = 20.dp, onClick = onClose)
            }
            PanelDivider()
        }
        content()
    }
}

@Composable
private fun PanelSectionLabel(text: String) {
    Text(
        text = text,
        color = Color.White.copy(alpha = 0.66f),
        fontSize = 10.5.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

@Composable
private fun PanelDivider() {
    HorizontalDivider(
        color = Color.White.copy(alpha = 0.07f),
        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
    )
}

@Composable
private fun PanelMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    trailingText: String = "",
    showArrow: Boolean = false,
    expanded: Boolean? = null,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val rowScale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = if (pressed) tween(70) else spring(dampingRatio = 0.55f, stiffness = 520f),
        label = "panelRowScale"
    )
    val rowWash by animateFloatAsState(
        targetValue = if (pressed) 0.13f else 0f,
        animationSpec = tween(90),
        label = "panelRowWash"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .graphicsLayer { scaleX = rowScale; scaleY = rowScale }
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = rowWash))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, null, tint = Color.White.copy(alpha = 0.84f), modifier = Modifier.size(20.dp))
            Column {
                Text(title, color = Color.White.copy(alpha = 0.94f), fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, color = Color.White.copy(alpha = 0.66f), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            if (trailingText.isNotBlank()) {
                Text(trailingText, color = Color.White.copy(alpha = 0.62f), fontSize = 11.sp)
            }
            if (expanded != null) {
                val arrowRot by animateFloatAsState(if (expanded) 180f else 0f, tween(180), label = "panelExpandRot")
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    null,
                    tint = Color.White.copy(alpha = 0.56f),
                    modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = arrowRot }
                )
            } else if (showArrow) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.42f), modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun DelaySteps(value: Double, onAdjust: (Double) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(-0.5 to "−0.5", -0.1 to "−0.1", 0.0 to "复位", 0.1 to "+0.1", 0.5 to "+0.5")
            .forEach { (step, label) ->
                Box(
                    Modifier.weight(1f).heightIn(min = 42.dp).clip(RoundedCornerShape(13.dp))
                        .background(Color.White.copy(alpha = if (step == 0.0 && abs(value) < .01) .22f else .10f))
                        .clickable { onAdjust(step) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, fontSize = 12.sp, color = Color.White, maxLines = 1)
                }
            }
    }
}

@Composable
private fun PanelOptionPill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val pillScale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = if (pressed) tween(65) else spring(dampingRatio = 0.50f, stiffness = 540f),
        label = "panelPillScale"
    )
    Box(
        modifier = Modifier
            .graphicsLayer { scaleX = pillScale; scaleY = pillScale }
            .clip(CircleShape)
            .background(
                when {
                    pressed -> Color.White.copy(alpha = 0.30f)
                    selected -> Color.White.copy(alpha = 0.22f)
                    else -> Color.White.copy(alpha = 0.08f)
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                }
            )
            .padding(horizontal = 11.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun PanelSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 44.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = Color.White.copy(alpha = 0.94f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    color = Color.White.copy(alpha = 0.66f),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        PrismMinimalSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            darkSurface = true
        )
    }
}

@Composable
private fun PlayerGlassBackButton(
    backdrop: VideoFrostBackdrop,
    onClick: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val pressAnim = remember { Animatable(0f) }
    var touchPoint by remember { mutableStateOf(Offset.Unspecified) }

    Box(
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer {
                val p = pressAnim.value
                scaleX = 1f - 0.13f * p
                scaleY = 1f - 0.13f * p
            }
            .clip(CircleShape)
            .drawBehind {
                val p = pressAnim.value.coerceIn(0f, 1f)
                if (p > 0.01f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            0.0f to Color.White.copy(alpha = 0.34f * p),
                            0.72f to Color.White.copy(alpha = 0.12f * p),
                            1.0f to Color.Transparent
                        )
                    )
                }
            }
            .pointerInput(onClick) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    touchPoint = down.position
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scope.launch {
                        pressAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f)
                        )
                    }
                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) {
                            ch.consume()
                            break
                        }
                        touchPoint = ch.position
                        if (ch.position.x < -24f || ch.position.y < -24f ||
                            ch.position.x > size.width + 24f || ch.position.y > size.height + 24f
                        ) {
                            cancelled = true
                        }
                    }
                    scope.launch {
                        pressAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.48f, stiffness = 420f)
                        )
                    }
                    if (!cancelled) onClick()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "关闭播放",
            tint = Color.White,
            modifier = Modifier.size(34.dp)
        )
    }
}

@Composable
private fun PlayerIconBtn(
    icon: ImageVector,
    contentDescription: String,
    tint: Color = Color.White,
    isSelected: Boolean = false,
    size: Dp = 42.dp,
    iconSize: Dp = 21.dp,
    showAccentDot: Boolean = false,
    enabled: Boolean = true,
    onAnchor: ((Rect) -> Unit)? = null,
    glyph: PlayerGlyph? = null,
    glyphActive: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val tapPulse = remember { Animatable(0f) }
    val glowPulse = remember { Animatable(0f) }
    LaunchedEffect(pressed) {
        if (pressed) {
            launch { tapPulse.animateTo(1f, tween(65, easing = FastOutSlowInEasing)) }
            launch { glowPulse.animateTo(1f, tween(70, easing = FastOutSlowInEasing)) }
        } else if (tapPulse.value > 0.01f) {
            launch { tapPulse.animateTo(0f, spring(dampingRatio = 0.44f, stiffness = 480f)) }
            launch { glowPulse.animateTo(0f, tween(200, easing = FastOutSlowInEasing)) }
        }
    }
    val coordinates = remember { arrayOfNulls<androidx.compose.ui.layout.LayoutCoordinates>(1) }
    Box(
        modifier = modifier
            .size(size)
            .onGloballyPositioned { coordinates[0] = it }
            .graphicsLayer {
                val p = tapPulse.value
                val s = 1f - 0.14f * p
                this.scaleX = s
                this.scaleY = s
            }
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scope.launch {
                        // 即使极速轻点也保证完成一次可见的回弹与光晕脉冲反馈
                        launch {
                            tapPulse.animateTo(1f, tween(65, easing = FastOutSlowInEasing))
                            tapPulse.animateTo(0f, spring(dampingRatio = 0.44f, stiffness = 480f))
                        }
                        launch {
                            glowPulse.animateTo(1f, tween(75, easing = FastOutSlowInEasing))
                            glowPulse.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
                        }
                    }
                    coordinates[0]?.takeIf { it.isAttached }?.let { onAnchor?.invoke(it.boundsInRoot()) }
                    onClick()
                }
            ),
        contentAlignment = Alignment.Center
    ) {

        if (isSelected) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(3.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.24f), Color.White.copy(alpha = 0.08f))
                        ),
                        CircleShape
                    )
            )
        }
        val activeGlow = glowPulse.value.coerceIn(0f, 1f)
        if (activeGlow > 0.01f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            0.00f to Color.White.copy(alpha = 0.36f * activeGlow),
                            0.68f to Color.White.copy(alpha = 0.14f * activeGlow),
                            1.00f to Color.Transparent
                        )
                    )
            )
        }
        val effectiveTint = if (enabled) tint else tint.copy(alpha = .36f)
        if (glyph != null) {
            PrismPlayerIcon(
                glyph = glyph,
                tint = effectiveTint,
                size = iconSize,
                active = glyphActive
            )
        } else {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = effectiveTint,
                modifier = Modifier.size(iconSize)
            )
        }
        if (showAccentDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 7.dp, end = 7.dp)
                    .size(4.5.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.90f))
            )
        }
    }
}

@Composable
private fun MenuSelectRow(
    label: String,
    sub: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color.White.copy(alpha = 0.13f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                label,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.88f),
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (sub.isNotBlank()) {
                Text(sub, color = Color.White.copy(alpha = 0.66f), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (selected) {
            Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun DiagLine(label: String, value: String) {
    Column {
        Text(label, color = IceCyan, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        Text(value, color = Color.White.copy(alpha = 0.9f), fontSize = 10.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun PlayerSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    minLabel: String? = null,
    midLabel: String? = null,
    maxLabel: String? = null,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White.copy(alpha = 0.72f), fontSize = 11.5.sp)
            Text(valueText, color = Color.White.copy(alpha = 0.94f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, style = TextStyle(fontFeatureSettings = "tnum"))
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.20f)
            ),
            modifier = Modifier.height(26.dp)
        )
        if (minLabel != null || midLabel != null || maxLabel != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(minLabel.orEmpty(), color = Color.White.copy(alpha = 0.45f), fontSize = 9.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                Text(midLabel.orEmpty(), color = Color.White.copy(alpha = 0.45f), fontSize = 9.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
                Text(maxLabel.orEmpty(), color = Color.White.copy(alpha = 0.45f), fontSize = 9.5.sp, style = TextStyle(fontFeatureSettings = "tnum"))
            }
        }
    }
}

@Composable
private fun TrackListMenu(
    tracks: List<TrackInfo>,
    onSelect: (TrackInfo) -> Unit
) {
    LazyColumn(
        modifier = Modifier.heightIn(max = 220.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items(tracks) { track ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (track.isSelected) Color.White.copy(alpha = 0.13f) else Color.Transparent)
                    .clickable { onSelect(track) }
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = track.title,
                        color = if (track.isSelected) Color.White else Color.White.copy(alpha = 0.88f),
                        fontSize = 12.sp,
                        fontWeight = if (track.isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = listOfNotNull(
                        track.language.takeIf { it.isNotBlank() },
                        track.codec.substringAfter('/').takeIf { it.isNotBlank() }
                    ).joinToString(" · ")
                    if (meta.isNotBlank() && !track.isOff) {
                        Text(meta, color = Color.White.copy(alpha = 0.46f), fontSize = 9.5.sp, maxLines = 1)
                    }
                }
                if (track.isSelected) {
                    Icon(Icons.Rounded.Check, "已选中", tint = Color.White, modifier = Modifier.size(15.dp))
                }
            }
        }
    }
}

private val SpecResGlueRegex = Regex("""(?i)([248]K|\d{3,4}x\d{3,4}|\d{3,4}P)(?=[A-Za-z0-9])""")
private val SpecCodecGlueRegex = Regex("""(?i)(HEVC|H\.?265|H\.?264|AVC|AV1|VP9|VP8|MPEG2|MPEG4|DV\(P\d+\)|HDR10\+|HDR10|HLG|SDR|DV(?!\()|HDR(?!10))(?=(?:\d|HEVC|H\.?265|H\.?264|AVC|AV1|VP9|VP8|MPEG2|MPEG4|DV|HDR10\+|HDR10|HDR|HLG|SDR|Dolby))""")
private val SpecMetricGlueRegex = Regex("""(?i)(\d+(?:\.\d+)?FPS|\d+(?:\.\d+)?Mbps|\d+bit)(?=[A-Za-z0-9])""")
private val SpecMultiWordPlaceholder = mapOf(
    "Dolby Vision" to "DOLBY_VISION_TOKEN",
    "Dolby Atmos" to "DOLBY_ATMOS_TOKEN",
    "DTS-HD MA" to "DTS_HD_MA_TOKEN"
)

private fun matchTrack(
    tracks: List<TrackInfo>,
    language: String,
    title: String,
    codec: String
): TrackInfo? {
    val candidates = tracks.map {
        TrackMatchingLogic.TrackCandidate(
            id = it.id,
            title = it.title,
            rawTitle = it.rawTitle,
            language = it.language,
            codec = it.codec,
            isOff = it.isOff
        )
    }
    val matched = TrackMatchingLogic.matchTrack(
        candidates = candidates,
        targetLang = language,
        targetRawTitle = title,
        targetCodec = codec,
        targetDisplayTitle = title
    ) ?: return null
    return tracks.firstOrNull { it.id == matched.id }
}



private fun List<com.prism.player.core.danmaku.DanmakuEpisodeCandidate>.anyIndexedOrMatch(targetEpisode: Int): Boolean {
    forEachIndexed { index, episode ->
        val number = DanmakuSeriesBindingLogic.extractEpisodeNumber(episode.title)
        if ((number ?: (index + 1)) == targetEpisode) return true
    }
    return false
}

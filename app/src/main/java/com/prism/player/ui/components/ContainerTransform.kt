package com.prism.player.ui.components

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.PixelCopy
import android.view.Surface
import android.view.SurfaceView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.prism.player.core.cache.ImageCacheHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class DetailTransitionStyle {
    POSTER_CARD,
    IN_PLACE_EXPAND
}

/**
 * Exact window-space bounds of the tapped poster/card used for Container Transform expand & shrink.
 * [scopeKey] prevents Hero/transition collisions across pages (e.g. `home_<id>` vs `category_<catId>_<id>`).
 */
data class PosterOriginBounds(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val cornerRadiusDp: Float = 15f,
    val imageUrl: String = "",
    val imageCacheKey: String = "",
    val placeholderCacheKey: String = "",
    val scopeKey: String = "",
    val isFullBleedHero: Boolean = false,
    /** 首页竖版海报采用 Alignment.TopCenter 裁切，飞行时从 top 对齐平滑过渡至详情页居中裁切，消除第 0 帧跳变。 */
    val heroTopAligned: Boolean = false,
    /** 点击首页轮播海报时保存的当前 Painter（仅当前 UI 会话），飞行层直接复用，避免重新异步取图造成闪帧。 */
    val heroPainter: Painter? = null,
    val captions: HeroCaptions? = null,
    val transitionStyle: DetailTransitionStyle = DetailTransitionStyle.POSTER_CARD
) {
    companion object {
        fun fromRect(
            rect: Rect,
            cornerRadiusDp: Float = 15f,
            imageUrl: String = "",
            scopeKey: String = "",
            isFullBleedHero: Boolean = false,
            imageCacheKey: String = "",
            placeholderCacheKey: String = "",
            heroPainter: Painter? = null,
            captions: HeroCaptions? = null,
            transitionStyle: DetailTransitionStyle = DetailTransitionStyle.POSTER_CARD,
            heroTopAligned: Boolean = false
        ): PosterOriginBounds {
            return PosterOriginBounds(
                left = rect.left,
                top = rect.top,
                width = rect.width.coerceAtLeast(1f),
                height = rect.height.coerceAtLeast(1f),
                cornerRadiusDp = cornerRadiusDp,
                imageUrl = imageUrl,
                imageCacheKey = imageCacheKey,
                placeholderCacheKey = placeholderCacheKey,
                scopeKey = scopeKey,
                isFullBleedHero = isFullBleedHero,
                heroTopAligned = heroTopAligned,
                heroPainter = heroPainter,
                captions = captions,
                transitionStyle = transitionStyle
            )
        }
    }
}

private val StandardEmphasizedEasing = CubicBezierEasing(0.16f, 0.90f, 0.20f, 1.0f)
private val StandardExitEasing = CubicBezierEasing(0.24f, 0.08f, 0.16f, 1.0f)
private val HeroSceneEasing = CubicBezierEasing(0.24f, 0.10f, 0.22f, 1.0f)
private val HeroEnterEasing = CubicBezierEasing(0.20f, 0.0f, 0.0f, 1.0f)
private val CardEnterEasing = CubicBezierEasing(0.24f, 0.06f, 0.18f, 1f)
private val CardExitEasing = CubicBezierEasing(0.20f, 0.04f, 0.20f, 1f)

private fun mixRect(a: Rect, b: Rect, p: Float): Rect {
    val t = p.coerceIn(0f, 1f)
    fun mix(x: Float, y: Float) = x + (y - x) * t
    return Rect(mix(a.left, b.left), mix(a.top, b.top), mix(a.right, b.right), mix(a.bottom, b.bottom))
}

/**
 * 首页轮播 Hero 海报的独立全屏飞行层：
 * 只在屏幕空间里把源矩形插值到详情头图矩形，不缩放底层详情页，避免「先插值再套父层缩放」的二次变换。
 * 复用首页同一张图片的 Coil 缓存键，并用底部羽化遮罩与首页 / 详情头图对齐。
 */
@Composable
private fun HeroFlightPoster(
    origin: PosterOriginBounds,
    target: Rect?,
    progress: Float,
    alpha: Float,
    onImageReady: () -> Unit
) {
    if (origin.imageUrl.isBlank() && origin.heroPainter == null) return
    val context = LocalContext.current
    val request = remember(origin.imageUrl, origin.imageCacheKey, origin.placeholderCacheKey) {
        ImageRequest.Builder(context)
            .data(origin.imageUrl)
            .apply {
                if (origin.imageCacheKey.isNotBlank()) {
                    memoryCacheKey(origin.imageCacheKey)
                    diskCacheKey(origin.imageCacheKey)
                }
                if (origin.placeholderCacheKey.isNotBlank()) {
                    placeholderMemoryCacheKey(origin.placeholderCacheKey)
                }
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }
    val fallbackPainter = if (origin.heroPainter != null) null else coil.compose.rememberAsyncImagePainter(
        model = request,
        contentScale = ContentScale.Crop,
        filterQuality = FilterQuality.High
    )
    val painter: Painter = origin.heroPainter ?: fallbackPainter ?: return
    val painterState = fallbackPainter?.state
    val ready = origin.heroPainter != null ||
        painterState is coil.compose.AsyncImagePainter.State.Success ||
        painterState is coil.compose.AsyncImagePainter.State.Error
    val latestOnImageReady by rememberUpdatedState(onImageReady)
    LaunchedEffect(ready) {
        if (ready) latestOnImageReady()
    }
    val source = remember(origin.left, origin.top, origin.width, origin.height) {
        Rect(origin.left, origin.top, origin.left + origin.width, origin.top + origin.height)
    }
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
        if (alpha <= 0.001f) return@Canvas
        val frame = if (target != null) mixRect(source, target, progress) else source
        if (frame.width <= 1f || frame.height <= 1f) return@Canvas
        val intrinsic = painter.intrinsicSize
        if (intrinsic == Size.Unspecified || !intrinsic.width.isFinite() || !intrinsic.height.isFinite() ||
            intrinsic.width <= 0f || intrinsic.height <= 0f
        ) return@Canvas
        val clipLeft = kotlin.math.floor(frame.left)
        val clipTop = kotlin.math.floor(frame.top)
        val clipRight = kotlin.math.ceil(frame.right)
        val clipBottom = kotlin.math.floor(frame.bottom)
        if (clipRight <= clipLeft || clipBottom <= clipTop) return@Canvas
        val featherHeight = (clipBottom - clipTop).coerceAtLeast(1f)
        val drawBottom = kotlin.math.floor(clipTop + featherHeight * 0.999f).coerceAtLeast(clipTop + 1f)
        val fill = maxOf(frame.width / intrinsic.width, frame.height / intrinsic.height)
        val zoom = com.prism.player.core.player.HeroTransitionMath.posterZoomScale(progress)
        val drawn = Size(intrinsic.width * fill * zoom, intrinsic.height * fill * zoom)
        val shiftY = frame.height * com.prism.player.core.player.HeroTransitionMath.posterVerticalShiftFraction(
            progress,
            origin.heroTopAligned
        )
        val centeredY = frame.center.y - drawn.height / 2f
        val topAlignedY = frame.top
        val drawY = (if (origin.heroTopAligned) topAlignedY else centeredY) + shiftY
        clipRect(clipLeft, clipTop, clipRight, drawBottom) {
            translate(frame.center.x - drawn.width / 2f, drawY) {
                with(painter) { draw(drawn, alpha = alpha.coerceIn(0f, 1f)) }
            }
        }
        // 三重防线杜绝 1px 亚像素黑线：扩大 DstIn 覆盖矩形 + 底部硬件级 Clear 清空透明区。
        drawRect(
            brush = com.prism.player.ui.theme.HeroFeatherSpec.flightBottomMaskBrush(
                heroTopAligned = origin.heroTopAligned,
                progress = progress,
                startY = clipTop,
                endY = clipBottom
            ),
            topLeft = Offset(-2f, -2f),
            size = Size(this.size.width + 4f, this.size.height + 4f),
            blendMode = BlendMode.DstIn
        )
        val clearY = kotlin.math.floor(clipTop + featherHeight * 0.999f)
        if (clearY < this.size.height + 2f) {
            drawRect(
                color = Color.Transparent,
                topLeft = Offset(-2f, clearY),
                size = Size(this.size.width + 4f, (this.size.height - clearY + 4f).coerceAtLeast(0f)),
                blendMode = BlendMode.Clear
            )
        }
    }
}

/**
 * Single stack-entry Container Transform host used inside a true multi-level detail back stack.
 * - Expands smoothly from [origin] rect & corners.
 * - Android Predictive Back: TransformOrigin.Center uniform shrink (1.0f -> 0.85f) + 0dp -> 46dp continuous corners.
 * - Cards return to their bounds. The home carousel fades in place with a bottom-up wipe.
 * - `try/finally` strictly guarantees `isClosing` / `isRendered` cleanup so no invisible layer can ever freeze Home clicks.
 */
/** Shared 0..1 recession driver so the underlying page shrinks & dims smoothly as a Detail page opens. */
class DetailRecessionState {
    internal var progressProvider by mutableStateOf<(() -> Float)?>(null)
    fun currentProgress(): Float = progressProvider?.invoke()?.coerceIn(0f, 1f) ?: 0f
}

@Composable
fun ContainerTransformStackItem(
    entryKey: String,
    origin: PosterOriginBounds?,
    onDismissFinished: () -> Unit,
    modifier: Modifier = Modifier,
    backEnabled: Boolean = true,
    enterDurationMs: Int = 380,
    recessionState: DetailRecessionState? = null,
    onHeroFallbackExit: (Boolean) -> Unit = {},
    content: @Composable (requestClose: () -> Unit, isTransitionSettled: Boolean, onHeroTargetBounds: (Rect?) -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val bgColor = MaterialTheme.colorScheme.background

    var isRendered by remember(entryKey) { mutableStateOf(true) }
    var isClosing by remember(entryKey) { mutableStateOf(false) }
    var isSettled by remember(entryKey) { mutableStateOf(false) }
    var heroTargetRect by remember(entryKey) { mutableStateOf<Rect?>(null) }
    var heroImageReady by remember(entryKey) { mutableStateOf(false) }

    val expandProgress = remember(entryKey) { Animatable(0f) }
    val backProgress = remember(entryKey) { Animatable(0f) }
    var swipeEdgeDir by remember(entryKey) { mutableFloatStateOf(1f) }

    val fromSearch = origin?.scopeKey?.startsWith("search_") == true
    val isHeroOrigin = origin?.isFullBleedHero == true
    val isInPlaceOrigin = origin != null && !isHeroOrigin &&
        (origin.transitionStyle == DetailTransitionStyle.IN_PLACE_EXPAND || origin.width > origin.height * 1.08f)
    val latestEnterMs by rememberUpdatedState(enterDurationMs)
    val latestOnDismiss by rememberUpdatedState(onDismissFinished)
    val latestOnHeroFallbackExit by rememberUpdatedState(onHeroFallbackExit)
    fun heroEnterDurationMs(): Int = 360
    fun heroCloseDurationMs(): Int = 300
    fun transitionDurationMs(): Int = (latestEnterMs * 1.36f).roundToInt().coerceIn(490, 660)
    fun inPlaceEnterDurationMs(): Int = (latestEnterMs * 1.08f).roundToInt().coerceIn(360, 480)
    fun inPlaceCloseDurationMs(): Int = (latestEnterMs * 0.72f).roundToInt().coerceIn(240, 340)

    LaunchedEffect(entryKey) {
        isClosing = false
        isSettled = false
        heroTargetRect = null
        backProgress.snapTo(0f)
        expandProgress.snapTo(0f)
        try {
            if (isHeroOrigin) {
                // 等详情页头图完成首次布局，并且飞行海报复用到的图片已经可画，再开始展开；
                // 两者缺一时保持首页原样可见，避免中途缺图造成闪屏。超时兜底防止卡死。
                val imageProvided = origin?.heroPainter != null || origin?.imageUrl.isNullOrBlank() == true
                withTimeoutOrNull(500L) {
                    snapshotFlow {
                        heroTargetRect != null && (imageProvided || heroImageReady)
                    }.first { it }
                }
            }
            expandProgress.animateTo(
                targetValue = 1f,
                animationSpec = when {
                    fromSearch -> spring(dampingRatio = 0.92f, stiffness = 310f)
                    isHeroOrigin -> tween(durationMillis = heroEnterDurationMs(), easing = androidx.compose.animation.core.LinearEasing)
                    isInPlaceOrigin -> tween(durationMillis = inPlaceEnterDurationMs(), easing = HeroSceneEasing)
                    origin != null -> tween(latestEnterMs.coerceIn(320, 500), easing = CardEnterEasing)
                    else -> tween(durationMillis = transitionDurationMs(), easing = StandardEmphasizedEasing)
                }
            )
            isSettled = true
        } catch (_: CancellationException) {
            isSettled = true
        }
    }

    val performClose: () -> Unit = {
        if (!isClosing && isRendered) {
            isClosing = true
            if (origin == null) isSettled = false
            scope.launch {
                try {
                    val closeSpec: androidx.compose.animation.core.AnimationSpec<Float> = when {
                        fromSearch -> spring(dampingRatio = 0.96f, stiffness = 360f)
                        isHeroOrigin && origin != null -> {
                            // 有锚点返回：若详情页已轻微下滚，按滚动位移柔和拉长归位时长并走轻缓减速，避免跳动感。
                            val scrollShiftPx = (heroTargetRect?.top?.let { kotlin.math.abs(it - origin.top) } ?: 0f)
                            val extraMs = ((scrollShiftPx / 420f).coerceIn(0f, 1f) * 95f).roundToInt()
                            val full = heroCloseDurationMs() + extraMs
                            val remaining = expandProgress.value.coerceIn(0f, 1f)
                            val ms = (full * sqrt(remaining.toDouble()).toFloat()).roundToInt().coerceIn(80, full)
                            tween(
                                durationMillis = ms,
                                easing = if (extraMs > 12) androidx.compose.animation.core.CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
                                    else androidx.compose.animation.core.LinearEasing
                            )
                        }
                        isInPlaceOrigin -> tween(durationMillis = inPlaceCloseDurationMs(), easing = HeroSceneEasing)
                        origin != null -> {
                            val remaining = expandProgress.value * (1f - 0.78f * backProgress.value)
                            tween((latestEnterMs.coerceIn(340, 460) * sqrt(remaining.coerceIn(0f, 1f))).roundToInt().coerceAtLeast(90), easing = CardExitEasing)
                        }
                        else -> tween(durationMillis = (transitionDurationMs() * 0.70f).roundToInt().coerceIn(280, 380), easing = StandardExitEasing)
                    }
                    expandProgress.animateTo(targetValue = 0f, animationSpec = closeSpec)
                } finally {
                    isClosing = false
                    isRendered = false
                    latestOnDismiss()
                }
            }
        }
    }

    DisposableEffect(recessionState, entryKey, isRendered) {
        val provider: () -> Float = {
            if (!isRendered) 0f
            else expandProgress.value.coerceIn(0f, 1f) * (1f - 0.85f * backProgress.value.coerceIn(0f, 1f))
        }
        if (recessionState != null && isRendered) {
            recessionState.progressProvider = provider
        }
        onDispose {
            if (recessionState != null && recessionState.progressProvider === provider) {
                recessionState.progressProvider = null
            }
        }
    }

    if (!isRendered) return

    PredictiveBackHandler(enabled = backEnabled && !isClosing) { progressFlow ->
        try {
            progressFlow.collect { backEvent ->
                swipeEdgeDir = if (backEvent.swipeEdge == 0) 1f else -1f
                if (isHeroOrigin) {
                    // 首页 Hero：手势直接驱动同一进度，松手后可无缝衔接完成或取消动画。
                    expandProgress.snapTo((1f - backEvent.progress.coerceIn(0f, 1f)).coerceIn(0f, 1f))
                } else {
                    backProgress.snapTo(backEvent.progress.coerceIn(0f, 1f))
                }
            }
            performClose()
        } catch (_: CancellationException) {
            if (isHeroOrigin) {
                expandProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 1f, stiffness = 420f)
                )
            } else {
                backProgress.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)
                )
            }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val fullW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val fullH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        if (origin != null && origin.isFullBleedHero) {
            val hero = origin
            val hp = expandProgress.value.coerceIn(0f, 1f)
            val target = heroTargetRect
            val imageReadyForDraw = hero.heroPainter != null || heroImageReady
            val flightP = HeroEnterEasing.transform(
                com.prism.player.core.player.HeroTransitionMath.flightFraction(hp)
            )
            // Swap at identical geometry. Crossfading two masked posters darkens the feather.
            val overlayAlpha = if (hero.heroPainter != null && hero.captions != null && target != null) {
                if (hp < com.prism.player.core.player.HeroTransitionMath.FLIGHT_END_HP) 1f else 0f
            } else com.prism.player.core.player.HeroTransitionMath.overlayAlpha(hp, target != null, isClosing)
            val detailContentAlpha = if (hp >= 0.999f) 1f
                else if (isClosing) com.prism.player.core.player.HeroTransitionMath.detailCloseAlpha(hp)
                else com.prism.player.core.player.HeroTransitionMath.detailHeroAlpha(hp)
            val isFallbackScrollExit = target == null && (isClosing || (isSettled && hp < 0.999f))
            // 详情已滚离顶部/拿不到头图锚点时退回从下往上的渐变抹除退出，并通知首页恢复显示轮播海报；
            // 若预测性返回中途取消，则重新交还飞行层接管。
            SideEffect { latestOnHeroFallbackExit(isFallbackScrollExit) }
            val curtain = com.prism.player.ui.theme.LocalGlobalAmbientPalette.current?.ambientCanvas ?: bgColor
            Box(modifier = Modifier.fillMaxSize()) {
                // The foreground poster stays visible. Separate the two lists before revealing text.
                if (!isFallbackScrollExit && hp > 0f && hp < 1f) {
                    val coverAlpha = if (isClosing) com.prism.player.core.player.HeroTransitionMath.homeCloseCover(hp)
                        else com.prism.player.core.player.HeroTransitionMath.homeCover(hp)
                    Box(Modifier.fillMaxSize().background(curtain.copy(alpha = coverAlpha)))
                }
                val exitP = smoothStep(hp)
                val contentModifier = if (isFallbackScrollExit) {
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationY = -with(density) { 10.dp.toPx() } * (1f - exitP)
                            compositingStrategy = CompositingStrategy.Offscreen
                        }
                        .drawWithContent {
                            drawContent()
                            val feather = 78.dp.toPx()
                            val edge = lerp(0f, size.height + feather, exitP)
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(Color.Black, Color.Transparent),
                                    startY = (edge - feather).coerceAtLeast(0f),
                                    endY = edge.coerceAtLeast(1f)
                                ),
                                topLeft = Offset(-2f, -2f),
                                size = Size(size.width + 4f, size.height + 4f),
                                blendMode = BlendMode.DstIn
                            )
                            if (edge < size.height + 2f) {
                                val clearY = kotlin.math.floor(edge).coerceAtLeast(0f)
                                drawRect(
                                    color = Color.Transparent,
                                    topLeft = Offset(-2f, clearY),
                                    size = Size(size.width + 4f, (size.height - clearY + 4f).coerceAtLeast(0f)),
                                    blendMode = BlendMode.Clear
                                )
                            }
                        }
                } else {
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = detailContentAlpha
                        }
                        .drawWithContent {
                            drawContent()
                            if (hp > 0f && hp < 0.70f && detailContentAlpha in 0.001f..0.9999f) {
                                // The detail layer is already isolated by its alpha. Clear from the bottom on return.
                                val band = 80.dp.toPx()
                                val edge = lerp(size.height * 0.42f, size.height + band, detailContentAlpha)
                                drawRect(
                                    brush = Brush.verticalGradient(listOf(Color.Black, Color.Transparent), edge - band, edge),
                                    blendMode = BlendMode.DstIn
                                )
                            }
                        }
                }
                Box(modifier = contentModifier) {
                    val captionTransition = remember(hero.captions, expandProgress) {
                        hero.captions?.let { CaptionTransition(it) { expandProgress.value } }
                    }
                    androidx.compose.runtime.CompositionLocalProvider(LocalCaptionTransition provides captionTransition) {
                        content(performClose, isSettled) { heroTargetRect = it }
                    }
                }
                if (!isFallbackScrollExit && (if (hero.heroPainter != null) overlayAlpha > 0f else hero.imageUrl.isNotBlank())) {
                    // 复用点击时保存的 Painter 原地占位并飞入，返回时也由它接管，不重新取图、不闪空。
                    HeroFlightPoster(
                        origin = hero,
                        target = target,
                        progress = flightP,
                        alpha = if (imageReadyForDraw) overlayAlpha else 0f,
                        onImageReady = { heroImageReady = true }
                    )
                }
                if (!isFallbackScrollExit) hero.captions?.let { FlyingCaptions(it, hp, flightP) }
            }
            return@BoxWithConstraints
        }

        val gesture = backProgress.value.coerceIn(0f, 1f)
        val p = expandProgress.value.coerceIn(0f, 1f) * (1f - 0.78f * gesture)
        val bp = if (origin == null) gesture else 0f
        val o = origin

        val useInPlaceExpand = o != null &&
            (o.transitionStyle == DetailTransitionStyle.IN_PLACE_EXPAND || o.width > o.height * 1.08f)

        val scrimAlpha = if (o != null && !useInPlaceExpand) 0.08f * p else (0.28f * p * (1f - bp * 0.60f)).coerceIn(0f, 0.30f)
        if (scrimAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
            )
        }

        // 中心锚点 Predictive Back 均匀缩放 (1.0f -> 0.85f) + 四角连续圆角 (0dp -> 42dp)
        val backScale = 1f - 0.15f * bp
        val backTx = with(density) { (14.dp * bp * swipeEdgeDir).toPx() } * p
        val backTy = with(density) { (8.dp * bp).toPx() } * p

        // 展开、收起及预测性返回全程维持连续圆角，仅在完全静止贴边 (p > 0.94) 时才柔顺收至 0dp，杜绝缩小时出现尖角。
        val settleMask = 1f - smoothStep((p - 0.94f) / 0.06f)
        val baseCardCorner = o?.cornerRadiusDp ?: 18f
        val transitionCorner = lerp(baseCardCorner, 36f, kotlin.math.sin(p * Math.PI).toFloat().coerceIn(0f, 1f))
        val visibleRadius = maxOf(
            maxOf(baseCardCorner, transitionCorner) * settleMask,
            42f * maxOf(bp, gesture * 0.94f)
        )
        val elevationDp = if (p < 0.99f || bp > 0.01f) 24.dp else 0.dp

        if (useInPlaceExpand && o != null) {
            // 日历/收藏/16:9 横卡等已有信息流容器：类 Hero 顺势原地展开，不弹出畸变小方框，不压扁内容。
            val contentAlpha = if (p >= 0.99f) 1f else smoothStep((p / 0.36f).coerceIn(0f, 1f))
            val pivotY = ((o.top + o.height / 2f) / fullH).coerceIn(0.14f, 0.72f)
            val scale = (lerp(0.955f, 1f, p) * backScale).coerceAtLeast(0.01f)
            val glideY = with(density) { (26.dp.toPx() * (1f - p)) } + backTy
            val radiusPx = with(density) { visibleRadius.dp.toPx() }
            val outline = if (radiusPx <= 0.05f) {
                androidx.compose.ui.graphics.RectangleShape
            } else {
                androidx.compose.foundation.shape.GenericShape { size, _ ->
                    addRoundRect(
                        RoundRect(
                            0f, 0f, size.width, size.height,
                            CornerRadius(radiusPx / scale, radiusPx / scale)
                        )
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, pivotY)
                        scaleX = scale
                        scaleY = scale
                        translationX = backTx
                        translationY = glideY
                        alpha = if (p >= 0.995f) 1f else smoothStep((p / 0.22f).coerceIn(0f, 1f))
                    }
                    .then(
                        if (p < 0.995f) {
                            Modifier
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                .drawWithContent {
                                    drawContent()
                                    val anchorBottom = (o.top + o.height).coerceIn(size.height * 0.16f, size.height * 0.65f)
                                    val feather = 56.dp.toPx()
                                    val edge = lerp(anchorBottom, size.height + feather, p)
                                    drawRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(Color.Black.copy(alpha = contentAlpha), Color.Transparent),
                                            startY = edge - feather,
                                            endY = edge
                                        ),
                                        blendMode = BlendMode.DstIn
                                    )
                                }
                        } else Modifier
                    )
                    .shadow(elevation = elevationDp, shape = outline)
                    .clip(outline)
                    .background(bgColor)
            ) {
                content(performClose, isSettled, {})
            }
            return@BoxWithConstraints
        }

        // Clip the full-size detail to the moving card. A single scale keeps type and artwork undistorted.
        val frameWidth = lerp(o?.width ?: fullW * .9f, fullW, p)
        val frameHeight = lerp(o?.height ?: fullH * .9f, fullH, p)
        val scale = maxOf(frameWidth / fullW, frameHeight / fullH).coerceAtLeast(.001f)
        val radiusPx = with(density) { visibleRadius.dp.toPx() } / scale
        val outline = if (p >= 1f && bp == 0f) androidx.compose.ui.graphics.RectangleShape
        else androidx.compose.foundation.shape.GenericShape { size, _ ->
            val inset = (size.width - frameWidth / scale) * .5f
            addRoundRect(RoundRect(inset, 0f, size.width - inset, frameHeight / scale, CornerRadius(radiusPx)))
        }
        val centerX = o?.let { it.left + it.width * .5f } ?: fullW * .5f
        val top = o?.top ?: fullH * .05f
        Box(
            modifier = Modifier.fillMaxSize().graphicsLayer {
                transformOrigin = TransformOrigin(.5f, 0f)
                scaleX = scale * backScale
                scaleY = scaleX
                translationX = (centerX - fullW * .5f) * (1f - p) + backTx
                translationY = top * (1f - p) + backTy + frameHeight * (1f - backScale) * .5f
                alpha = if (o == null) p else smoothStep(p / .055f)
                shape = outline
                clip = true
                shadowElevation = 12.dp.toPx() * kotlin.math.sin(p * Math.PI).toFloat().coerceAtLeast(0f)
            }.background(bgColor)
        ) {
            content(performClose, isSettled, {})

            // Keep the exact tapped cover. Blend near the source, not across the entire screen.
            if (o != null && (o.heroPainter != null || o.imageUrl.isNotBlank()) && p < .52f) {
                val painter = o.heroPainter ?: coil.compose.rememberAsyncImagePainter(
                    model = o.imageUrl, contentScale = ContentScale.Crop
                )
                androidx.compose.foundation.Image(
                    painter = painter, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.align(Alignment.TopCenter)
                        .layout { measurable, constraints ->
                            val w = (frameWidth / scale).roundToInt().coerceIn(1, constraints.maxWidth)
                            val h = (frameHeight / scale).roundToInt().coerceIn(1, constraints.maxHeight)
                            val cover = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                            layout(w, h) { cover.place(0, 0) }
                        }
                        .graphicsLayer { alpha = 1f - smoothStep((p - .10f) / .42f) }
                )
            }
        }
    }
}

/**
 * Legacy single-item wrapper kept for compatibility.
 */
@Composable
fun ContainerTransformHost(
    visible: Boolean,
    origin: PosterOriginBounds?,
    onDismissFinished: () -> Unit,
    modifier: Modifier = Modifier,
    enterDurationMs: Int = 380,
    content: @Composable (requestClose: () -> Unit, isTransitionSettled: Boolean) -> Unit
) {
    if (!visible) return
    ContainerTransformStackItem(
        entryKey = origin?.scopeKey ?: "single_detail",
        origin = origin,
        onDismissFinished = onDismissFinished,
        modifier = modifier,
        enterDurationMs = enterDurationMs
    ) { requestClose, isTransitionSettled, _ ->
        content(requestClose, isTransitionSettled)
    }
}


private val CinemaTransitionEasing = CubicBezierEasing(0.32f, 0.0f, 0.20f, 1.0f)
private val CoverExpandEasing = CubicBezierEasing(0.22f, 0.0f, 0.16f, 1.0f)

internal fun smoothStep(x: Float): Float {
    val c = x.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

/**
 * Single-shot last-frame capturer for seamless reverse playback collapse.
 * Runs PixelCopy on a short-lived background HandlerThread with a bounded timeout.
 */
class PlaybackFrameCapturer {
    @Volatile
    var surfaceView: SurfaceView? = null

    @Volatile
    var controlsVisible: Boolean = false

    @Volatile
    var controlsLayer: androidx.compose.ui.graphics.layer.GraphicsLayer? = null

    suspend fun captureLastFrame(activity: Activity? = null, maxLongSide: Int = 960): ImageBitmap? {
        // 1) 先通过 SurfaceView PixelCopy 截取真实的视频最后一帧（避免 Activity Window PixelCopy 把 SurfaceView 挖成纯黑洞）
        val view = surfaceView ?: return null
        if (!view.isAttachedToWindow || !view.holder.surface.isValid || view.width <= 0 || view.height <= 0) {
            return null
        }

        val decor = activity?.window?.decorView?.takeIf { it.isAttachedToWindow && it.width > 0 && it.height > 0 }
        val baseW = (decor?.width ?: view.width).toFloat()
        val baseH = (decor?.height ?: view.height).toFloat()
        val scale = (maxLongSide.toFloat() / maxOf(baseW, baseH)).coerceAtMost(1f)
        val outW = (baseW * scale).roundToInt().coerceAtLeast(16)
        val outH = (baseH * scale).roundToInt().coerceAtLeast(16)

        val vw = view.width.toFloat()
        val vh = view.height.toFloat()
        val videoW = (vw * scale).roundToInt().coerceAtLeast(16)
        val videoH = (vh * scale).roundToInt().coerceAtLeast(16)

        val videoBmp = try {
            Bitmap.createBitmap(videoW, videoH, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            return null
        }
        val thread = HandlerThread("PrismExitFrameCapture").apply { start() }
        val handler = Handler(thread.looper)
        val copyStatus = try {
            withTimeoutOrNull(180L) {
                suspendCancellableCoroutine { cont ->
                    try {
                        PixelCopy.request(view, videoBmp, { res ->
                            if (cont.isActive) cont.resume(res)
                        }, handler)
                    } catch (_: IllegalArgumentException) {
                        if (cont.isActive) cont.resume(PixelCopy.ERROR_SOURCE_INVALID)
                    }
                }
            }
        } finally {
            thread.quitSafely()
        }
        if (copyStatus != PixelCopy.SUCCESS) {
            // 仅在同步/出错结束时立刻回收；超时情况下交由 GC 回收避免拷贝中踩内存
            if (copyStatus != null) videoBmp.recycle()
            return null
        }

        val outBmp = try {
            Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            return videoBmp.asImageBitmap()
        }

        val canvas = android.graphics.Canvas(outBmp)
        canvas.drawColor(android.graphics.Color.BLACK)
        val paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.ANTI_ALIAS_FLAG)

        val leftPx: Float
        val topPx: Float
        if (decor != null) {
            val viewLoc = IntArray(2)
            val decorLoc = IntArray(2)
            view.getLocationInWindow(viewLoc)
            decor.getLocationInWindow(decorLoc)
            leftPx = (viewLoc[0] - decorLoc[0]) * scale
            topPx = (viewLoc[1] - decorLoc[1]) * scale
        } else {
            leftPx = 0f
            topPx = 0f
        }
        val dstVideoRect = android.graphics.RectF(leftPx, topPx, leftPx + vw * scale, topPx + vh * scale)
        canvas.drawBitmap(videoBmp, null, dstVideoRect, paint)
        videoBmp.recycle()

        // 2) 若当前播放控制界面正处于弹出状态（例如点左上角返回），把透明背景的控制层合成叠画到视频帧上方
        val layer = controlsLayer
        if (controlsVisible && layer != null) {
            val uiImg = runCatching {
                withTimeoutOrNull(140L) { layer.toImageBitmap() }
            }.getOrNull()
            if (uiImg != null) {
                runCatching {
                    val uiBmp = uiImg.asAndroidBitmap()
                    val dstUiRect = android.graphics.RectF(0f, 0f, outW.toFloat(), outH.toFloat())
                    canvas.drawBitmap(uiBmp, null, dstUiRect, paint)
                }
            }
        }

        return outBmp.asImageBitmap()
    }
}

@Suppress("DEPRECATION")
private fun currentDisplayRotation(activity: Activity): Int {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        activity.display?.rotation ?: Surface.ROTATION_0
    } else {
        activity.windowManager.defaultDisplay.rotation
    }
}

private fun DrawScope.drawCover(painter: androidx.compose.ui.graphics.painter.Painter, at: Offset, box: Size, opacity: Float) {
    val source = painter.intrinsicSize
    if (source == Size.Unspecified || source.width <= 0 || source.height <= 0) return
    val extent = source * maxOf(box.width / source.width, box.height / source.height)
    translate(at.x + (box.width - extent.width) / 2, at.y + (box.height - extent.height) / 2) {
        with(painter) { draw(extent, alpha = opacity) }
    }
}

private fun DrawScope.drawFittedFrame(
    frame: ImageBitmap,
    topLeft: Offset,
    boxSize: Size,
    fitToCropFactor: Float,
    alpha: Float
) {
    if (frame.width <= 0 || frame.height <= 0 || boxSize.width <= 0f || boxSize.height <= 0f) return
    val fitScale = minOf(boxSize.width / frame.width.toFloat(), boxSize.height / frame.height.toFloat())
    val cropScale = maxOf(boxSize.width / frame.width.toFloat(), boxSize.height / frame.height.toFloat())
    val scale = lerp(cropScale, fitScale, fitToCropFactor.coerceIn(0f, 1f))
    val drawW = (frame.width * scale).roundToInt().coerceAtLeast(1)
    val drawH = (frame.height * scale).roundToInt().coerceAtLeast(1)
    val dstX = (topLeft.x + (boxSize.width - drawW) * 0.5f).roundToInt()
    val dstY = (topLeft.y + (boxSize.height - drawH) * 0.5f).roundToInt()
    drawImage(
        image = frame,
        dstOffset = IntOffset(dstX, dstY),
        dstSize = IntSize(drawW, drawH),
        alpha = alpha.coerceIn(0f, 1f),
        filterQuality = FilterQuality.Medium
    )
}

internal enum class PlaybackTransitionPhase {
    IDLE,
    EXPANDING,
    WAITING_LANDSCAPE,
    PLAYING,
    WAITING_PORTRAIT,
    COLLAPSING
}

/** 顶层转场状态机的对外阶段（由 MainActivity 持有，用于统一观测/管理起播展开与退出收回）。 */
enum class PlayerTransitionPhase {
    IDLE,
    EXPANDING,
    PLAYING,
    WAIT_PORTRAIT,
    COLLAPSING
}

/**
 * 顶层转场状态快照：
 * - [phase]：当前阶段；
 * - [sourceBounds]：被点击卡片的精确屏幕坐标（展开起点 / 收回终点）；
 * - [coverUrl]：该卡片封面图地址（截帧失败时的回退画面）；
 * - [exitFrameBitmap]：退出播放时截取的视频最后一帧（收回转场画面）。
 */
data class PlayerTransitionState(
    val phase: PlayerTransitionPhase = PlayerTransitionPhase.IDLE,
    val sourceBounds: Rect = Rect.Zero,
    val coverUrl: String = "",
    val exitFrameBitmap: ImageBitmap? = null
)

/**
 * Snapshot of the clicked Play/Continue button or episode thumbnail card used for
 * the HarmonyOS-style 90° one-take rotate-and-expand playback transition.
 */
data class PlaybackSourceAnchor(
    val bounds: Rect,
    val isCard: Boolean,
    val cornerRadiusDp: Float,
    val label: String = "",
    val surfaceColor: Color = Color(0xFF141820),
    val contentColor: Color = Color.White,
    /** 仅「继续观看」封面使用：顶层封面独立旋转，底层首页保持竖屏静止。 */
    val coverFlight: Boolean = false,
    val imageUrl: String = "",
    val imageItemId: String = "",
    val imageType: String = "",
    val imageTag: String? = null,
    val imageSizeTier: String = "w780",
    val placeholderCacheKey: String? = null
)

internal fun Rect.isValidPlaybackAnchor(windowSize: IntSize): Boolean {
    return windowSize.width > 0 &&
        windowSize.height > 0 &&
        left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite() &&
        width > 4f && height > 4f &&
        right > 0f && left < windowSize.width.toFloat() &&
        bottom > 0f && top < windowSize.height.toFloat()
}

/**
 * Keeps hidden pages alive in composition (preserving LazyColumn/LazyRow scroll, season,
 * episode, and version selections) while completely skipping layout, landscape reflow,
 * onGloballyPositioned overwrites, drawing, and touch hit-testing.
 */
internal fun Modifier.freezeWhenHidden(hidden: Boolean): Modifier = this.layout { measurable, constraints ->
    if (hidden) {
        layout(0, 0) {}
    } else {
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            placeable.placeRelative(0, 0)
        }
    }
}

internal fun buildAnchorCoverRequest(
    context: Context,
    anchor: PlaybackSourceAnchor
): ImageRequest {
    return if (anchor.imageSizeTier.isNotBlank()) {
        ImageCacheHelper.buildCachedImageRequest(
            context = context,
            url = anchor.imageUrl,
            itemId = anchor.imageItemId,
            imageType = anchor.imageType,
            imageTag = anchor.imageTag,
            sizeTier = anchor.imageSizeTier,
            placeholderKey = anchor.placeholderCacheKey
        )
    } else {
        ImageRequest.Builder(context)
            .data(anchor.imageUrl)
            .apply {
                if (!anchor.placeholderCacheKey.isNullOrBlank()) {
                    placeholderMemoryCacheKey(anchor.placeholderCacheKey)
                }
            }
            .crossfade(false)
            .build()
    }
}

internal class PlaybackFlight(
    val id: Long = System.nanoTime(),
    val anchor: PlaybackSourceAnchor?,
    val portraitSize: IntSize,
    val rotate90: Boolean,
    val targetOrientation: Int,
    val previousOrientation: Int
) {
    val progress = Animatable(0f)   // 0f = source anchor, 1f = full-screen cinema black
    val veilAlpha = Animatable(1f)  // smooth fade into PlayerScreen & takeover on exit
    var phase by mutableStateOf(PlaybackTransitionPhase.EXPANDING)
    var resolveMs = 0L
    var openedAtNs: Long? = null
    var playerMounted by mutableStateOf(false)
    var hideUnderlying by mutableStateOf(false)
    var exitRequested by mutableStateOf(false)
    var cancelRequested by mutableStateOf(false)
    var capturedFrame by mutableStateOf<ImageBitmap?>(null)
    var collapseStartAngle by mutableFloatStateOf(90f)
}

private fun setWindowRotationJumpcut(activity: Activity): Int? {
    val win = activity.window ?: return null
    val attrs = win.attributes ?: return null
    val prev = attrs.rotationAnimation
    if (prev != WindowManager.LayoutParams.ROTATION_ANIMATION_JUMPCUT) {
        attrs.rotationAnimation = WindowManager.LayoutParams.ROTATION_ANIMATION_JUMPCUT
        win.attributes = attrs
    }
    return prev
}

private fun restoreWindowRotationAnimation(activity: Activity, saved: Int?) {
    if (saved == null) return
    val win = activity.window ?: return
    val attrs = win.attributes ?: return
    if (attrs.rotationAnimation != saved) {
        attrs.rotationAnimation = saved
        win.attributes = attrs
    }
}

private fun setSystemBarsVisible(activity: Activity, visible: Boolean) {
    val win = activity.window ?: return
    val ic = WindowCompat.getInsetsController(win, win.decorView)
    if (visible) {
        ic.show(WindowInsetsCompat.Type.systemBars())
    } else {
        ic.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ic.hide(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
internal fun PlaybackTransition(
    flight: PlaybackFlight,
    activity: Activity,
    windowSize: IntSize,
    isInPipMode: Boolean,
    onRequestMountPlayer: () -> Unit,
    onPauseAndReport: () -> Unit,
    onCaptureLastFrame: suspend () -> ImageBitmap?,
    onStopAndUnmountPlayer: () -> Unit,
    onFinished: () -> Unit,
    onStateChange: (PlayerTransitionState) -> Unit = {}
) {
    val currentSize by rememberUpdatedState(windowSize)
    val isInPipNow by rememberUpdatedState(isInPipMode)
    val isPortrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT
    val isPortraitNow by rememberUpdatedState(isPortrait)
    val latestMount by rememberUpdatedState(onRequestMountPlayer)
    val latestPauseAndReport by rememberUpdatedState(onPauseAndReport)
    val latestCaptureLastFrame by rememberUpdatedState(onCaptureLastFrame)
    val latestUnmount by rememberUpdatedState(onStopAndUnmountPlayer)
    val latestFinish by rememberUpdatedState(onFinished)
    val latestStateChange by rememberUpdatedState(onStateChange)
    val clipPath = remember { Path() }
    val context = LocalContext.current

    // 顶层状态机镜像：把引擎内部 6 阶段 + 截帧结果实时同步给 MainActivity 的 PlayerTransitionState。
    LaunchedEffect(flight.id) {
        snapshotFlow { flight.phase to flight.capturedFrame }.collect { (enginePhase, frame) ->
            val mapped = when (enginePhase) {
                PlaybackTransitionPhase.EXPANDING,
                PlaybackTransitionPhase.WAITING_LANDSCAPE -> PlayerTransitionPhase.EXPANDING
                PlaybackTransitionPhase.PLAYING -> PlayerTransitionPhase.PLAYING
                PlaybackTransitionPhase.WAITING_PORTRAIT -> PlayerTransitionPhase.WAIT_PORTRAIT
                PlaybackTransitionPhase.COLLAPSING -> PlayerTransitionPhase.COLLAPSING
                PlaybackTransitionPhase.IDLE -> PlayerTransitionPhase.IDLE
            }
            latestStateChange(
                PlayerTransitionState(
                    phase = mapped,
                    sourceBounds = flight.anchor?.bounds ?: Rect.Zero,
                    coverUrl = flight.anchor?.imageUrl.orEmpty(),
                    exitFrameBitmap = if (mapped == PlayerTransitionPhase.WAIT_PORTRAIT || mapped == PlayerTransitionPhase.COLLAPSING) frame else null
                )
            )
        }
    }

    val tabletModeEnabled = com.prism.player.ui.theme.LocalTabletModeEnabled.current
    LaunchedEffect(flight.id) {
        val savedRotationAnim = setWindowRotationJumpcut(activity)
        var finishedCleanly = false
        try {
            val isTabletDevice = tabletModeEnabled
            val expandAnchor = flight.anchor
            val canUseRotate = flight.rotate90 && expandAnchor != null
            val canDirectZoom = !flight.rotate90 &&
                expandAnchor != null &&
                expandAnchor.coverFlight &&
                !activity.isInMultiWindowMode &&
                !isInPipNow
            // 1. EXPANDING
            if (canUseRotate || canDirectZoom) {
                flight.phase = PlaybackTransitionPhase.EXPANDING
                flight.veilAlpha.snapTo(1f)
                flight.progress.snapTo(0f)
                coroutineScope {
                    val animJob = launch {
                        flight.progress.animateTo(
                            targetValue = 1f,
                            animationSpec = if (expandAnchor.coverFlight) {
                                // 封面直连转场：300ms 干脆利落同步驱动位置/尺寸/旋转/圆角；
                                // 展开期间保持竖屏与海报全清晰，落定后才切横屏，避免系统旋屏黑帧打断动画。
                                tween(durationMillis = 300, easing = CoverExpandEasing)
                            } else {
                                tween(durationMillis = 520, easing = CinemaTransitionEasing)
                            }
                        )
                    }
                    val watchJob = launch {
                        snapshotFlow { flight.cancelRequested || isInPipNow }.first { it }
                        animJob.cancel()
                    }
                    animJob.join()
                    watchJob.cancel()
                }
                if (isInPipNow) {
                    flight.hideUnderlying = true
                    flight.veilAlpha.snapTo(0f)
                    if (!flight.playerMounted) {
                        flight.playerMounted = true
                        latestMount()
                    }
                    flight.phase = PlaybackTransitionPhase.PLAYING
                } else if (flight.cancelRequested) {
                    flight.phase = PlaybackTransitionPhase.COLLAPSING
                    val remainingMs = (flight.progress.value * 300f).toInt().coerceIn(120, 300)
                    flight.progress.animateTo(
                        targetValue = 0f,
                        animationSpec = tween(durationMillis = remainingMs, easing = FastOutSlowInEasing)
                    )
                    flight.phase = PlaybackTransitionPhase.IDLE
                    finishedCleanly = true
                    latestFinish()
                    return@LaunchedEffect
                } else {
                    withFrameNanos { }
                    flight.hideUnderlying = true
                    setSystemBarsVisible(activity, visible = false)
                    flight.veilAlpha.snapTo(1f)

                    // 2. WAITING_LANDSCAPE：等横屏尺寸生效后立即挂载 PlayerScreen，同图交接 3 帧 + 120ms，
                    // 加载海报与渐进模糊融出全部交给 PlayerScreen 内部承载，保证加载期间控件 100% 可呼出可交互。
                    flight.phase = PlaybackTransitionPhase.WAITING_LANDSCAPE
                    if (canUseRotate) {
                        activity.requestedOrientation = flight.targetOrientation
                        withTimeoutOrNull(1000L) {
                            snapshotFlow { currentSize to isInPipNow }.first { (sz, pip) -> pip || sz.width > sz.height }
                        }
                    } else if (!isTabletDevice) {
                        activity.requestedOrientation = flight.targetOrientation
                    }
                    if (!flight.cancelRequested || isInPipNow) {
                        if (!flight.playerMounted) {
                            flight.playerMounted = true
                            latestMount()
                        }
                        if (!isInPipNow) {
                            repeat(3) { withFrameNanos { } }
                            flight.veilAlpha.animateTo(0f, tween(durationMillis = 120, easing = FastOutSlowInEasing))
                        } else {
                            flight.veilAlpha.snapTo(0f)
                        }
                        flight.phase = PlaybackTransitionPhase.PLAYING
                    }
                }
            } else {
                // 降级非旋转路径（竖屏锁定、跟随系统、已横屏、分屏、无效坐标）：同图无感交接给 PlayerScreen
                flight.phase = PlaybackTransitionPhase.WAITING_LANDSCAPE
                flight.progress.snapTo(1f)
                flight.veilAlpha.snapTo(0f)
                coroutineScope {
                    val animJob = launch {
                        flight.veilAlpha.animateTo(1f, tween(durationMillis = 140, easing = FastOutSlowInEasing))
                    }
                    val watchJob = launch {
                        snapshotFlow { flight.cancelRequested || isInPipNow }.first { it }
                        animJob.cancel()
                    }
                    animJob.join()
                    watchJob.cancel()
                }
                if (flight.cancelRequested && !isInPipNow) {
                    flight.phase = PlaybackTransitionPhase.COLLAPSING
                    flight.veilAlpha.animateTo(0f, tween(durationMillis = 140, easing = FastOutSlowInEasing))
                    flight.phase = PlaybackTransitionPhase.IDLE
                    finishedCleanly = true
                    latestFinish()
                    return@LaunchedEffect
                }
                flight.hideUnderlying = true
                setSystemBarsVisible(activity, visible = false)
                activity.requestedOrientation = flight.targetOrientation
                if (flight.targetOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE ||
                    flight.targetOrientation == ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE
                ) {
                    withTimeoutOrNull(800L) {
                        snapshotFlow { currentSize to isInPipNow }.first { (sz, pip) -> pip || sz.width > sz.height }
                    }
                }
                if (!flight.cancelRequested || isInPipNow) {
                    if (!flight.playerMounted) {
                        flight.playerMounted = true
                        latestMount()
                    }
                    if (!isInPipNow) {
                        repeat(3) { withFrameNanos { } }
                        flight.veilAlpha.animateTo(0f, tween(durationMillis = 120, easing = FastOutSlowInEasing))
                    } else {
                        flight.veilAlpha.snapTo(0f)
                    }
                    flight.phase = PlaybackTransitionPhase.PLAYING
                }
            }

            // 3. PLAYING (wait for exit or cancel)
            if (flight.phase == PlaybackTransitionPhase.PLAYING) {
                snapshotFlow { flight.exitRequested || flight.cancelRequested }.first { it }
            }

            // Pause & capture last live video frame BEFORE showing overlay (zero flash-to-black)
            latestPauseAndReport()
            flight.collapseStartAngle = com.prism.player.core.player.ExitTransitionAngleLogic
                .resolveCollapseStartAngle(currentDisplayRotation(activity))
            // 退出：优先截取当前播放最后一帧（PixelCopy），截帧失败或未出画面时回退封面图。
            val frozenFrame = if (!isInPipNow && flight.playerMounted) {
                latestCaptureLastFrame()
            } else {
                null
            }
            flight.capturedFrame = frozenFrame

            // 4. WAITING_PORTRAIT (seamless full-screen black + frozen frame takeover -> unmount player -> force portrait -> wait isPortrait)
            flight.phase = PlaybackTransitionPhase.WAITING_PORTRAIT
            flight.veilAlpha.snapTo(1f)
            flight.progress.snapTo(1f)
            if (!isInPipNow) {
                withFrameNanos { }
            }
            if (flight.playerMounted) {
                flight.playerMounted = false
                latestUnmount()
            }
            setSystemBarsVisible(activity, visible = true)
            if (isTabletDevice && !flight.rotate90) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
            if (flight.rotate90 && !activity.isInMultiWindowMode && !isInPipNow) {
                withTimeoutOrNull(1200L) {
                    snapshotFlow { isPortraitNow to currentSize }
                        .first { (portrait, sz) -> portrait && sz.height > sz.width }
                }
            }
            flight.hideUnderlying = false
            repeat(3) { withFrameNanos { } }

            // 5. COLLAPSING (only start reverse animation AFTER portrait orientation has settled!)
            flight.phase = PlaybackTransitionPhase.COLLAPSING
            val anchor = flight.anchor
            val canReverse90 = flight.rotate90 &&
                anchor != null &&
                !activity.isInMultiWindowMode &&
                !isInPipNow &&
                isPortraitNow &&
                currentSize.height > currentSize.width &&
                abs(currentSize.width - flight.portraitSize.width) <= 64 &&
                abs(currentSize.height - flight.portraitSize.height) <= 64 &&
                anchor.bounds.isValidPlaybackAnchor(currentSize)

            val canReverseDirectZoom = !flight.rotate90 &&
                anchor != null &&
                anchor.coverFlight &&
                !activity.isInMultiWindowMode &&
                !isInPipNow &&
                abs(currentSize.width - flight.portraitSize.width) <= 64 &&
                abs(currentSize.height - flight.portraitSize.height) <= 64 &&
                anchor.bounds.isValidPlaybackAnchor(currentSize)

            if (canReverse90 || canReverseDirectZoom) {
                flight.veilAlpha.snapTo(1f)
                flight.progress.snapTo(1f)
                flight.progress.animateTo(
                    targetValue = 0f,
                    animationSpec = if (anchor.coverFlight) {
                        tween(durationMillis = 340, easing = FastOutSlowInEasing)
                    } else {
                        tween(durationMillis = 520, easing = CinemaTransitionEasing)
                    }
                )
            } else {
                flight.progress.snapTo(1f)
                flight.veilAlpha.animateTo(0f, tween(durationMillis = 200, easing = FastOutSlowInEasing))
            }

            flight.capturedFrame = null
            activity.requestedOrientation = if (!isTabletDevice && flight.rotate90 && flight.previousOrientation == ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            } else if (isTabletDevice) {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            } else {
                flight.previousOrientation
            }
            flight.phase = PlaybackTransitionPhase.IDLE
            finishedCleanly = true
            latestFinish()
        } finally {
            flight.capturedFrame = null
            restoreWindowRotationAnimation(activity, savedRotationAnim)
            if (!finishedCleanly) {
                // 无论正常结束、取消还是协程中断，都强制释放转场层与播放器挂载，禁止残留遮挡首页。
                if (flight.playerMounted) {
                    flight.playerMounted = false
                    latestUnmount()
                }
                // Cleanup must also run in an already cancelled composition.
                flight.hideUnderlying = false
                setSystemBarsVisible(activity, visible = true)
                val isTabCleanup = tabletModeEnabled
                activity.requestedOrientation = if (!isTabCleanup && flight.rotate90 && flight.previousOrientation == ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                } else if (isTabCleanup) {
                    ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                } else {
                    flight.previousOrientation
                }
                flight.phase = PlaybackTransitionPhase.IDLE
                latestFinish()
            }
        }
    }

    val phase = flight.phase
    if (phase == PlaybackTransitionPhase.IDLE || phase == PlaybackTransitionPhase.PLAYING || isInPipMode) {
        return
    }

    if (phase == PlaybackTransitionPhase.EXPANDING || phase == PlaybackTransitionPhase.WAITING_LANDSCAPE) {
        BackHandler { flight.cancelRequested = true }
    } else {
        BackHandler { /* block duplicate back presses while collapsing */ }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(flight.id) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent().changes.forEach { it.consume() }
                }
            }
    ) {
        val density = LocalDensity.current
        val screenWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val screenHeightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
        val rootW = screenWidthPx
        val rootH = screenHeightPx
        val anchor = flight.anchor
        val twilightColor = Color(0xFF0D1119)

        // 无条件预先构建海报 Painter（与卡片/详情页/PlayerScreen 共享精确缓存键，交接零闪断）。
        val poster = if (anchor != null && anchor.imageUrl.isNotBlank()) {
            val request = remember(anchor.imageUrl, anchor.imageItemId, anchor.imageType, anchor.imageTag, anchor.imageSizeTier, anchor.placeholderCacheKey) {
                buildAnchorCoverRequest(context, anchor)
            }
            coil.compose.rememberAsyncImagePainter(request)
        } else null

        if (phase == PlaybackTransitionPhase.WAITING_LANDSCAPE) {
            val va = flight.veilAlpha.value.coerceIn(0f, 1f)
            val landscape = screenWidthPx > screenHeightPx
            val fullMod = if (landscape) Modifier.fillMaxSize() else Modifier.requiredSize(maxHeight, maxWidth)

            // 仅作 3 帧 + 120ms 同图无感交接（与 PlayerScreen 内置海报层像素完全一致）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = va }
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (poster != null) {
                    Image(
                        painter = poster,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = fullMod.graphicsLayer {
                            rotationZ = if (landscape) 0f else if (flight.rotate90) 90f else 0f
                        }
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.24f))
                )
            }
            return@BoxWithConstraints
        } else if (anchor != null && anchor.coverFlight) {
            val p = flight.progress.value.coerceIn(0f, 1f)
            val va = flight.veilAlpha.value.coerceIn(0f, 1f)
            val exitFrame = flight.capturedFrame

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                when {
                    // 子状态 A2：退出刚触发 / 等待竖屏稳定 -> 全屏纯黑底 + 满屏静止截图（横屏 0°、已竖屏按 collapseStartAngle 稳住，绝不跳帧闪烁！）
                    phase == PlaybackTransitionPhase.WAITING_PORTRAIT -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            val frozenMod = if (!isPortrait) {
                                Modifier.fillMaxSize()
                            } else {
                                Modifier
                                    .requiredSize(this@BoxWithConstraints.maxHeight, this@BoxWithConstraints.maxWidth)
                                    .graphicsLayer {
                                        rotationZ = flight.collapseStartAngle
                                        transformOrigin = TransformOrigin.Center
                                    }
                            }
                            if (exitFrame != null) {
                                Image(
                                    bitmap = exitFrame,
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    modifier = frozenMod
                                )
                            } else if (poster != null) {
                                Image(
                                    painter = poster,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = frozenMod
                                )
                            }
                        }
                    }

                    // 子状态 A3：竖屏 EXPANDING / WAIT_PORTRAIT(已竖屏) / COLLAPSING -> 严格居中公式 + requiredSize
                    else -> {
                        val isExpanding = phase == PlaybackTransitionPhase.EXPANDING
                        val scrimAlpha = if (isExpanding) {
                            smoothStep(p) * 0.96f
                        } else {
                            (p * va).coerceIn(0f, 1f)
                        }
                        // 全屏底层黑色弥散幕布（随进度平滑变黑 / 收回时淡出露出完整首页或详情页）
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = scrimAlpha))
                        )

                        val src = anchor.bounds
                        val startOffsetX = src.center.x - screenWidthPx / 2f
                        val startOffsetY = src.center.y - screenHeightPx / 2f
                        val curOffsetX = lerp(startOffsetX, 0f, p)
                        val curOffsetY = lerp(startOffsetY, 0f, p)
                        val targetW = if (flight.rotate90) screenHeightPx else screenWidthPx
                        val targetH = if (flight.rotate90) screenWidthPx else screenHeightPx
                        val curW = lerp(src.width, targetW, p)
                        val curH = lerp(src.height, targetH, p)
                        val cornerDp = (anchor.cornerRadiusDp * (1f - smoothStep((p - .38f) / .62f))).dp
                        val coverDarkAlpha = if (isExpanding) p * 0.24f else 0f
                        val activeExitFrame = if (!isExpanding) exitFrame else null
                        val cardAlpha = when {
                            isExpanding -> 1f
                            p < 0.12f -> (p / 0.12f).coerceIn(0f, 1f) * va
                            else -> va
                        }
                        val labelOverlayAlpha = if (isExpanding && !anchor.isCard && anchor.label.isNotBlank()) {
                            (1f - smoothStep(p / 0.18f)).coerceIn(0f, 1f)
                        } else 0f

                        Box(
                            modifier = Modifier
                                .requiredSize(
                                    width = with(density) { curW.toDp() },
                                    height = with(density) { curH.toDp() }
                                )
                                .graphicsLayer {
                                    translationX = curOffsetX
                                    translationY = curOffsetY
                                    rotationZ = if (!flight.rotate90) 0f else if (isExpanding) 90f * p else flight.collapseStartAngle * p
                                    transformOrigin = TransformOrigin.Center
                                    alpha = cardAlpha
                                    shape = RoundedCornerShape(cornerDp)
                                    clip = true
                                }
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            if (activeExitFrame != null) {
                                Image(
                                    bitmap = activeExitFrame,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else if (poster != null) {
                                Image(
                                    painter = poster,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            if (coverDarkAlpha > 0.005f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black.copy(alpha = coverDarkAlpha))
                                )
                            }
                            if (labelOverlayAlpha > 0.01f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { alpha = labelOverlayAlpha }
                                        .background(Color.Black.copy(alpha = 0.26f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = anchor.contentColor,
                                            modifier = Modifier.size(21.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = anchor.label,
                                            color = anchor.contentColor,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            return@BoxWithConstraints
        }

        // 分支 B：非封面转场（详情页播放按钮 / 单集卡片 / 降级路径）
        Canvas(modifier = Modifier.fillMaxSize()) {
            val t = flight.progress.value.coerceIn(0f, 1f)
            val va = flight.veilAlpha.value.coerceIn(0f, 1f)
            val snap = flight.capturedFrame
            val isCollapsingFlow = flight.phase == PlaybackTransitionPhase.WAITING_PORTRAIT ||
                flight.phase == PlaybackTransitionPhase.COLLAPSING

            // Case A: Full-screen holding phase (or degraded non-rotating path)
            if (t >= 0.999f || !flight.rotate90 || anchor == null) {
                drawRect(Color.Black.copy(alpha = va))
                if ((!isCollapsingFlow || snap == null) && poster != null && size.height > size.width) {
                    rotate(90f, center) {
                        drawCover(poster, center - Offset(size.height / 2, size.width / 2),
                            Size(size.height, size.width), .76f * va)
                    }
                }
                if (isCollapsingFlow && snap == null && poster != null && size.width >= size.height) {
                    drawCover(poster, Offset.Zero, size, .76f * va)
                }
                if (isCollapsingFlow && snap != null) {
                    if (size.width >= size.height) {
                        drawFittedFrame(snap, Offset.Zero, size, fitToCropFactor = 1f, alpha = va)
                    } else {
                        val rotBox = Size(size.height, size.width)
                        val rotTopLeft = Offset(
                            (size.width - rotBox.width) * 0.5f,
                            (size.height - rotBox.height) * 0.5f
                        )
                        rotate(degrees = flight.collapseStartAngle, pivot = center) {
                            drawFittedFrame(snap, rotTopLeft, rotBox, fitToCropFactor = 1f, alpha = va)
                        }
                    }
                }
                return@Canvas
            }

            // Case B: Active 90° rotating expand / last-frame reverse collapse
            val src = anchor.bounds
            drawRect(Color.Black.copy(alpha = smoothStep(t) * va))

            val pivot = Offset(
                lerp(src.center.x, size.width * 0.5f, t),
                lerp(src.center.y, size.height * 0.5f, t)
            )
            val boxW = lerp(src.width, size.height + 2f, t)
            val boxH = lerp(src.height, size.width + 2f, t)
            val startCornerPx = if (anchor.isCard) anchor.cornerRadiusDp.dp.toPx() else src.height * 0.5f
            // A capsule keeps its full end caps until the last part of the expansion.
            val cornerPx = (if (anchor.isCard) startCornerPx else minOf(boxW, boxH) * .5f) *
                (1f - smoothStep((t - .32f) / .68f))
            val angle = if (isCollapsingFlow) flight.collapseStartAngle * t else 90f * t

            // Intermediate cinema stage: glass surface (0.00..0.28) -> twilight slate (0.28..0.62) -> pure black (0.62..0.90)
            val fillColor = when {
                        anchor.coverFlight -> Color.Black
                t < 0.28f -> anchor.surfaceColor
                t < 0.62f -> androidx.compose.ui.graphics.lerp(
                    anchor.surfaceColor,
                    twilightColor,
                    smoothStep((t - 0.28f) / 0.34f)
                )
                else -> androidx.compose.ui.graphics.lerp(
                    twilightColor,
                    Color.Black,
                    smoothStep((t - 0.62f) / 0.28f)
                )
            }
            val edgeAlpha = when {
                isCollapsingFlow && t < 0.14f -> (t / 0.14f).coerceIn(0f, 1f)
                !isCollapsingFlow && t < 0.04f -> (t / 0.04f).coerceIn(0f, 1f)
                else -> 1f
            } * va
            val topLeft = pivot - Offset(boxW * 0.5f, boxH * 0.5f)
            val boxSize = Size(boxW, boxH)

            rotate(degrees = angle, pivot = pivot) {
                clipPath.reset()
                clipPath.addRoundRect(
                    RoundRect(
                        left = topLeft.x,
                        top = topLeft.y,
                        right = topLeft.x + boxW,
                        bottom = topLeft.y + boxH,
                        cornerRadius = CornerRadius(cornerPx, cornerPx)
                    )
                )
                clipPath(clipPath) {
                    drawRect(
                        color = fillColor.copy(alpha = edgeAlpha),
                        topLeft = topLeft,
                        size = boxSize
                    )
                    if (poster != null && (!isCollapsingFlow || snap == null)) {
                        val reveal = if (anchor.coverFlight || anchor.isCard) 1f else smoothStep((t - .26f) / .42f)
                        drawCover(poster, topLeft, boxSize, reveal * edgeAlpha * (1f - .24f * t))
                    }
                    if (isCollapsingFlow && snap != null) {
                        val frameAlpha = smoothStep((t - 0.12f) / 0.32f) * edgeAlpha
                        if (frameAlpha > 0.005f) {
                            drawFittedFrame(
                                frame = snap,
                                topLeft = topLeft,
                                boxSize = boxSize,
                                fitToCropFactor = smoothStep(t),
                                alpha = frameAlpha
                            )
                        }
                    }
                    if (!anchor.coverFlight && t < 0.55f) {
                        val sheenAlpha = (1f - t / 0.55f) * 0.20f * edgeAlpha
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = sheenAlpha), Color.Transparent),
                                startY = topLeft.y,
                                endY = topLeft.y + minOf(boxH * 0.45f, 24.dp.toPx())
                            ),
                            topLeft = topLeft,
                            size = Size(boxW, minOf(boxH * 0.45f, 24.dp.toPx()))
                        )
                    }
                }
            }
        }

        if (flight.rotate90 && anchor != null && (!anchor.isCard && anchor.label.isNotBlank() || anchor.isCard)) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .graphicsLayer {
                        val t = flight.progress.value.coerceIn(0f, 1f)
                        val va = flight.veilAlpha.value.coerceIn(0f, 1f)
                        val src = anchor.bounds
                        val isCollapsingFlow = flight.phase == PlaybackTransitionPhase.WAITING_PORTRAIT ||
                            flight.phase == PlaybackTransitionPhase.COLLAPSING
                        alpha = (1f - smoothStep((t - 0.14f) / 0.34f)) * va
                        translationX = lerp(src.center.x, rootW * 0.5f, t) - rootW * 0.5f
                        translationY = lerp(src.center.y, rootH * 0.5f, t) - rootH * 0.5f
                        rotationZ = if (isCollapsingFlow) flight.collapseStartAngle * t else 90f * t
                    },
                contentAlignment = Alignment.Center
            ) {
                if (!anchor.isCard && anchor.label.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = anchor.contentColor,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = anchor.label,
                            color = anchor.contentColor,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.90f),
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
        }
    }
}

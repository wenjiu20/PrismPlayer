package com.prism.player.ui.theme

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.blur
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.Coil
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

private val AmbientEaseOutCubic = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

data class AmbientPalette(
    val primaryGlow: Color,
    val secondaryGlow: Color,
    val baseTint: Color,
    val heroDeepBase: Color,
    /** v0.10.0：全页统一柔光画布色（严禁纯白 #FFFFFF），头图底部 100% 羽化到此色消除硬横杠。 */
    val ambientCanvas: Color = baseTint
) {
    companion object {
        val DefaultDark = AmbientPalette(
            primaryGlow = Color(0xFF1E3A8A),
            secondaryGlow = Color(0xFF312E81),
            baseTint = Color(0xFF0A0F1D),
            heroDeepBase = Color(0xFF0D1426),
            ambientCanvas = Color(0xFF0A0F1D)
        )
        val DefaultLight = AmbientPalette(
            primaryGlow = Color(0xFFCBD9F2),
            secondaryGlow = Color(0xFFE1D8F0),
            baseTint = Color(0xFFF1EFF5),
            heroDeepBase = Color(0xFF151C2C),
            ambientCanvas = Color(0xFFF1EFF5)
        )
    }
}

private val ambientCache = LruCache<String, AmbientPalette>(48)
private val heroRegionLumCache = LruCache<String, Float>(64)

/**
 * 方案 A：采样剧照标题落点区域的平均感知亮度（0f..1f），
 * 用于无艺术字 Logo 时在浅色/深色模式下自动切换最清晰的高对比度标题字色。
 * @return true 表示该区域偏暗，应使用纯白文字 + 柔和暗投影；false 表示该区域偏亮，应使用深色文字 + 轻亮投影。
 */
@Composable
fun rememberHeroTitleUseLightText(
    imageUrl: String?,
    isDark: Boolean,
    leftFrac: Float = 0.04f,
    rightFrac: Float = 0.56f,
    topFrac: Float = 0.52f,
    bottomFrac: Float = 0.80f
): Boolean {
    if (isDark) return true
    if (imageUrl.isNullOrBlank()) return false
    val context = LocalContext.current
    val key = "$imageUrl|$leftFrac|$rightFrac|$topFrac|$bottomFrac"
    val cached = remember(key) { heroRegionLumCache.get(key) }
    var avgLum by remember(key) { mutableStateOf(cached) }

    LaunchedEffect(key) {
        if (heroRegionLumCache.get(key) != null) {
            avgLum = heroRegionLumCache.get(key)
            return@LaunchedEffect
        }
        val sampled = withContext(Dispatchers.IO) {
            runCatching {
                val loader = Coil.imageLoader(context)
                val req = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(48, 48)
                    .allowHardware(false)
                    .build()
                val res = loader.execute(req) as? SuccessResult ?: return@runCatching null
                val bmp = res.drawable.toBitmap(32, 32, Bitmap.Config.ARGB_8888)
                val x0 = (bmp.width * leftFrac).toInt().coerceIn(0, bmp.width - 1)
                val x1 = (bmp.width * rightFrac).toInt().coerceIn(x0 + 1, bmp.width)
                val y0 = (bmp.height * topFrac).toInt().coerceIn(0, bmp.height - 1)
                val y1 = (bmp.height * bottomFrac).toInt().coerceIn(y0 + 1, bmp.height)
                var sum = 0.0
                var count = 0
                for (y in y0 until y1) {
                    for (x in x0 until x1) {
                        val px = bmp.getPixel(x, y)
                        val r = ((px shr 16) and 0xFF) / 255.0
                        val g = ((px shr 8) and 0xFF) / 255.0
                        val b = (px and 0xFF) / 255.0
                        sum += 0.299 * r + 0.587 * g + 0.114 * b
                        count++
                    }
                }
                if (count > 0) (sum / count).toFloat() else null
            }.getOrNull()
        }
        if (sampled != null) {
            heroRegionLumCache.put(key, sampled)
            avgLum = sampled
        }
    }
    // 电影剧照默认多偏暗，采样完成前先按偏暗（白字+轻暗投影）防黑字隐身；平均亮度 >= 0.62 时切深色字。
    return (avgLum ?: 0.35f) < 0.62f
}

/**
 * Pure-Kotlin 海报弥散 (Poster Ambient Diffusion) palette extractor.
 * Downsamples poster/backdrop bitmaps to 32x32, picks dominant vibrant colors from top & bottom halves,
 * and crossfades smoothly with animateColorAsState.
 */
@Composable
fun rememberPosterAmbient(
    imageUrl: String?,
    enabled: Boolean,
    isDark: Boolean,
    initialTunedPalette: AmbientPalette? = null
): AmbientPalette {
    val fallback = if (isDark) AmbientPalette.DefaultDark else AmbientPalette.DefaultLight
    val context = LocalContext.current
    val cachedInit = remember(imageUrl, isDark, enabled) {
        if (!enabled || imageUrl.isNullOrBlank()) null
        else ambientCache.get("$imageUrl|$isDark")
    }
    var extracted by remember(imageUrl, isDark, enabled) {
        mutableStateOf(cachedInit ?: fallback)
    }
    var hasExtracted by remember(imageUrl, isDark, enabled) {
        mutableStateOf(cachedInit != null)
    }

    LaunchedEffect(imageUrl, isDark, enabled) {
        if (!enabled || imageUrl.isNullOrBlank()) {
            extracted = fallback
            hasExtracted = false
            return@LaunchedEffect
        }
        val cacheKey = "$imageUrl|$isDark"
        ambientCache.get(cacheKey)?.let {
            extracted = it
            hasExtracted = true
            return@LaunchedEffect
        }
        val palette = withContext(Dispatchers.IO) {
            runCatching {
                val loader = Coil.imageLoader(context)
                val req = ImageRequest.Builder(context)
                    .data(imageUrl)
                    .size(48, 48)
                    .allowHardware(false)
                    .build()
                val res = loader.execute(req) as? SuccessResult ?: return@runCatching null
                val bmp = res.drawable.toBitmap(32, 32, Bitmap.Config.ARGB_8888)
                val pal = extractPalette(bmp, isDark)
                ambientCache.put(cacheKey, pal)
                pal
            }.getOrNull()
        }
        if (palette != null) {
            extracted = palette
            hasExtracted = true
        }
    }

    val options = LocalAmbientOptions.current
    val targetPalette = when {
        !enabled || imageUrl.isNullOrBlank() -> fallback
        hasExtracted -> tuneAmbientPalette(extracted, options, isDark)
        initialTunedPalette != null -> initialTunedPalette
        else -> tuneAmbientPalette(fallback, options, isDark)
    }
    val p by animateColorAsState(targetPalette.primaryGlow, tween(550, easing = AmbientEaseOutCubic), label = "ambientPrimary")
    val s by animateColorAsState(targetPalette.secondaryGlow, tween(550, easing = AmbientEaseOutCubic), label = "ambientSecondary")
    val b by animateColorAsState(targetPalette.baseTint, tween(550, easing = AmbientEaseOutCubic), label = "ambientBase")
    val h by animateColorAsState(targetPalette.heroDeepBase, tween(550, easing = AmbientEaseOutCubic), label = "ambientHeroDeep")
    val c by animateColorAsState(targetPalette.ambientCanvas, tween(550, easing = AmbientEaseOutCubic), label = "ambientCanvas")
    return AmbientPalette(p, s, b, h, c)
}

internal fun tuneAmbientPalette(
    raw: AmbientPalette,
    options: AmbientOptions,
    isDark: Boolean
): AmbientPalette {
    val pureNeutral = if (isDark) Color(0xFF0A0D14) else Color(0xFFF6F6F9)
    val fade = options.fade.coerceIn(0f, 1f)
    fun scaleSat(color: Color, k: Float): Color {
        val y = color.red * 0.299f + color.green * 0.587f + color.blue * 0.114f
        fun ch(v: Float) = (y + (v - y) * k).coerceIn(0f, 1f)
        return color.copy(red = ch(color.red), green = ch(color.green), blue = ch(color.blue))
    }
    // 0 = 轻度（清透淡雅），1 = 中度（自然均衡），2 = 重度（浓郁饱满）
    val satK = when (options.mode) {
        0 -> 0.62f
        2 -> 1.48f
        else -> 1.12f
    }
    val glowNeutralMix = when (options.mode) {
        0 -> if (isDark) 0.52f else 0.50f
        2 -> if (isDark) 0.12f else 0.08f
        else -> if (isDark) 0.28f else 0.24f
    }
    val canvasNeutralMix = when (options.mode) {
        0 -> if (isDark) 0.80f else 0.72f
        2 -> if (isDark) 0.34f else 0.28f
        else -> if (isDark) 0.58f else 0.48f
    }
    fun tuneGlow(color: Color): Color {
        val vivid = lerp(scaleSat(color, satK), pureNeutral, glowNeutralMix)
        return lerp(vivid, pureNeutral, fade)
    }
    fun tuneCanvas(color: Color): Color {
        val tinted = lerp(scaleSat(color, satK), pureNeutral, canvasNeutralMix)
        return lerp(tinted, pureNeutral, fade)
    }
    return AmbientPalette(
        primaryGlow = tuneGlow(raw.primaryGlow),
        secondaryGlow = tuneGlow(raw.secondaryGlow),
        baseTint = tuneCanvas(raw.baseTint),
        heroDeepBase = tuneGlow(raw.heroDeepBase),
        ambientCanvas = tuneCanvas(raw.ambientCanvas)
    )
}

/**
 * 模块二：全站「海报色柔光弥散」背景。
 * 在浅色/深色主题下都不再使用纯白 #FFFFFF / 纯色底，而是基于当前 Hero 或影片海报主色铺设
 * 低饱和、高通透的冰雾/柔光弥散渐变（雾蓝 + 浅紫灰 + 底部暖杏），随海报切换由 AmbientPalette 平滑变色。
 */
@Composable
fun AmbientDiffusionBackground(
    palette: AmbientPalette,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    warmAccent: Color? = null
) {
    val isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS
    // 无论浅色冰雾还是纯通透玻璃，始终保留低饱和海报氛围色相，绝不退化成生硬的 #FFFFFF 纯白
    val base = when {
        isPureGlass && isDark -> lerp(palette.ambientCanvas, Color(0xFF070A12), 0.42f)
        isPureGlass -> lerp(palette.ambientCanvas, Color(0xFFECEEF4), 0.14f)
        else -> palette.ambientCanvas
    }
    val topWash = when {
        isPureGlass && isDark -> lerp(base, palette.primaryGlow, 0.26f)
        isPureGlass -> lerp(base, palette.primaryGlow, 0.20f)
        isDark -> lerp(base, Color(0xFF0C111E), 0.28f)
        else -> lerp(base, palette.primaryGlow, 0.26f)
    }
    val midWash = when {
        isDark -> lerp(base, palette.secondaryGlow, 0.16f)
        else -> lerp(base, palette.secondaryGlow, 0.14f)
    }
    val bottomWash = when {
        isDark -> lerp(base, palette.primaryGlow, 0.20f)
        else -> lerp(base, palette.primaryGlow, 0.18f)
    }
    val glowPrimary = palette.primaryGlow
    val glowSecondary = palette.secondaryGlow
    val midGlow = lerp(palette.primaryGlow, palette.secondaryGlow, 0.55f)
    val warm = warmAccent ?: when {
        isDark -> lerp(palette.secondaryGlow, palette.primaryGlow, 0.35f)
        else -> lerp(palette.secondaryGlow, Color(0xFFF1E3D8), 0.34f)
    }
    val options = LocalAmbientOptions.current
    val modeAlphaMul = when (options.mode) {
        0 -> 0.52f
        2 -> 1.48f
        else -> 1.0f
    }
    val fadeFactor = (1f - options.fade.coerceIn(0f, 1f)).coerceIn(0f, 1f)
    val baseAlphaMul = modeAlphaMul * fadeFactor
    val g1 = ((if (isPureGlass) (if (isDark) 0.36f else 0.38f) else (if (isDark) 0.48f else 0.46f)) * baseAlphaMul).coerceIn(0f, 0.92f)
    val g2 = ((if (isPureGlass) (if (isDark) 0.28f else 0.32f) else (if (isDark) 0.38f else 0.38f)) * baseAlphaMul).coerceIn(0f, 0.86f)
    val g3 = ((if (isPureGlass) (if (isDark) 0.26f else 0.30f) else (if (isDark) 0.34f else 0.34f)) * baseAlphaMul).coerceIn(0f, 0.82f)
    val g4 = ((if (isPureGlass) (if (isDark) 0.24f else 0.28f) else (if (isDark) 0.30f else 0.32f)) * baseAlphaMul).coerceIn(0f, 0.78f)
    val blur = options.blur.coerceIn(0, 32)
    val blurT = blur / 32f
    val spread = 0.52f + blurT * 0.88f
    val canvasBlurDp = if (blur >= 6) (blur * 0.55f).dp else 0.dp
    Canvas(modifier = modifier.fillMaxSize().then(if (canvasBlurDp > 0.dp) Modifier.blur(canvasBlurDp) else Modifier)) {
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        drawRect(
            Brush.verticalGradient(
                0.00f to topWash,
                0.36f to base,
                0.70f to midWash,
                1.00f to bottomWash
            )
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(glowPrimary.copy(alpha = g1), glowPrimary.copy(alpha = 0f)),
                center = Offset(w * 0.14f, h * 0.12f),
                radius = w * (1.12f * spread)
            )
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(glowSecondary.copy(alpha = g2), glowSecondary.copy(alpha = 0f)),
                center = Offset(w * 0.88f, h * 0.30f),
                radius = w * (1.02f * spread)
            )
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(midGlow.copy(alpha = g3), midGlow.copy(alpha = 0f)),
                center = Offset(w * 0.18f, h * 0.62f),
                radius = w * (1.08f * spread)
            )
        )
        drawRect(
            Brush.radialGradient(
                colors = listOf(warm.copy(alpha = g4), warm.copy(alpha = 0f)),
                center = Offset(w * 0.62f, h * 0.90f),
                radius = w * (1.10f * spread)
            )
        )
    }
}

private fun extractPalette(bmp: Bitmap, isDark: Boolean): AmbientPalette {
    val w = bmp.width
    val h = bmp.height
    val bucketCount = 18
    val bucketWeight = FloatArray(bucketCount)
    val bucketR = FloatArray(bucketCount)
    val bucketG = FloatArray(bucketCount)
    val bucketB = FloatArray(bucketCount)
    val hsv = FloatArray(3)
    var totalR = 0f; var totalG = 0f; var totalB = 0f; var totalW = 0f

    for (y in 0 until h) {
        for (x in 0 until w) {
            val px = bmp.getPixel(x, y)
            val r = ((px shr 16) and 0xFF)
            val g = ((px shr 8) and 0xFF)
            val b = (px and 0xFF)
            android.graphics.Color.RGBToHSV(r, g, b, hsv)
            val sat = hsv[1]
            val valLum = hsv[2]
            if (valLum < 0.08f || (valLum > 0.96f && sat < 0.08f)) continue
            val wVal = (0.35f + sat * sat * 5.2f) * (if (valLum in 0.18f..0.88f) 1.8f else 0.65f)
            val bIdx = (((hsv[0] % 360f) + 360f) % 360f / (360f / bucketCount)).toInt().coerceIn(0, bucketCount - 1)
            bucketWeight[bIdx] += wVal
            bucketR[bIdx] += r * wVal
            bucketG[bIdx] += g * wVal
            bucketB[bIdx] += b * wVal
            totalR += r * wVal; totalG += g * wVal; totalB += b * wVal; totalW += wVal
        }
    }

    var bestIdx = 0
    for (i in 1 until bucketCount) {
        if (bucketWeight[i] > bucketWeight[bestIdx]) bestIdx = i
    }
    var secondIdx = -1
    var secondScore = 0f
    for (i in 0 until bucketCount) {
        val dist = kotlin.math.min(kotlin.math.abs(i - bestIdx), bucketCount - kotlin.math.abs(i - bestIdx))
        if (dist >= 2 && bucketWeight[i] > secondScore) {
            secondScore = bucketWeight[i]
            secondIdx = i
        }
    }

    fun bucketColor(idx: Int, fallback: Color): Color {
        val wt = bucketWeight.getOrElse(idx) { 0f }
        if (wt <= 0.001f) return fallback
        return Color((bucketR[idx] / wt / 255f).coerceIn(0f, 1f), (bucketG[idx] / wt / 255f).coerceIn(0f, 1f), (bucketB[idx] / wt / 255f).coerceIn(0f, 1f))
    }

    val avgColor = if (totalW > 0.001f) {
        Color((totalR / totalW / 255f).coerceIn(0f, 1f), (totalG / totalW / 255f).coerceIn(0f, 1f), (totalB / totalW / 255f).coerceIn(0f, 1f))
    } else Color(0xFF3B82F6)
    val rawTop = bucketColor(bestIdx, avgColor)
    val rawBot = if (secondIdx >= 0) bucketColor(secondIdx, avgColor) else lerp(rawTop, avgColor, 0.5f)
    val deepBase = lerp(lerp(rawTop, rawBot, 0.5f), Color(0xFF0A0D16), 0.50f)

    return if (isDark) {
        val canvas = lerp(lerp(rawTop, rawBot, 0.45f), Color(0xFF080B12), 0.42f)
        AmbientPalette(
            primaryGlow = rawTop,
            secondaryGlow = rawBot,
            baseTint = canvas,
            heroDeepBase = deepBase,
            ambientCanvas = canvas
        )
    } else {
        // 保留真实主色供 tuneAmbientPalette 按「轻/中/重」清晰分级，不再预混灰白洗淡
        val canvas = lerp(lerp(rawTop, rawBot, 0.45f), Color(0xFFF2F3F7), 0.30f)
        AmbientPalette(
            primaryGlow = rawTop,
            secondaryGlow = rawBot,
            baseTint = canvas,
            heroDeepBase = deepBase,
            ambientCanvas = canvas
        )
    }
}


internal data class AmbientOptions(val mode: Int = 0, val fade: Float = 0f, val blur: Int = 0)
internal val LocalAmbientOptions = androidx.compose.runtime.compositionLocalOf { AmbientOptions() }
internal val LocalGlobalAmbientPalette = androidx.compose.runtime.compositionLocalOf<AmbientPalette?> { null }

/**
 * 首页轮播、飞行转场与资源详情页共用的头图羽化 / 顶底轻雾参数，确保首页与详情视觉程度完全统一。
 */
object HeroFeatherSpec {
    val TOP_SCRIM_HEIGHT = 34.dp

    fun carouselHeight(screenHeightDp: Int, wide: Boolean) =
        if (wide) (screenHeightDp * 0.49f).dp.coerceIn(370.dp, 440.dp)
        else (screenHeightDp * 0.62f).dp.coerceIn(470.dp, 560.dp)

    const val HOME_PORTRAIT_START = 0.56f
    const val HOME_WIDE_START = 0.68f
    const val DETAIL_START = 0.59f
    const val DETAIL_WIDE_START = 0.66f
    const val FEATHER_ZERO_END = 0.998f

    private fun buildSmoothBottomMaskBrush(
        start: Float,
        end: Float = FEATHER_ZERO_END,
        startY: Float? = null,
        endY: Float? = null
    ): Brush {
        val safeStart = start.coerceIn(0f, end - 0.05f)
        val stops = buildList {
            add(0.00f to Color.Black)
            add(safeStart to Color.Black)
            val steps = 32
            for (i in 1..steps) {
                val u = i.toFloat() / steps.toFloat()
                val stop = safeStart + (end - safeStart) * u
                val a = (0.5 * (1.0 + kotlin.math.cos(Math.PI * u * (0.68 + 0.32 * u)))).toFloat().coerceIn(0f, 1f)
                add(stop to Color.Black.copy(alpha = a))
            }
            add(1.00f to Color.Transparent)
        }.toTypedArray()
        return if (startY != null && endY != null) {
            Brush.verticalGradient(colorStops = stops, startY = startY, endY = endY)
        } else {
            Brush.verticalGradient(colorStops = stops)
        }
    }

    fun homeBottomMaskBrush(isWideHero: Boolean, startY: Float? = null, endY: Float? = null): Brush =
        buildSmoothBottomMaskBrush(
            start = if (isWideHero) HOME_WIDE_START else HOME_PORTRAIT_START,
            startY = startY,
            endY = endY
        )

    fun detailBottomMaskBrush(
        isWideDetail: Boolean = false,
        startY: Float? = null,
        endY: Float? = null
    ): Brush =
        buildSmoothBottomMaskBrush(
            start = if (isWideDetail) DETAIL_WIDE_START else DETAIL_START,
            startY = startY,
            endY = endY
        )

    fun flightBottomMaskBrush(
        heroTopAligned: Boolean,
        progress: Float,
        startY: Float,
        endY: Float
    ): Brush {
        val t = progress.coerceIn(0f, 1f)
        val s0 = if (heroTopAligned) HOME_PORTRAIT_START else HOME_WIDE_START
        val s1 = if (heroTopAligned) DETAIL_START else DETAIL_WIDE_START
        val start = s0 + (s1 - s0) * t
        return buildSmoothBottomMaskBrush(
            start = start,
            end = FEATHER_ZERO_END,
            startY = startY,
            endY = endY
        )
    }

    fun topScrimBrush(isDark: Boolean, ambientCanvas: Color): Brush = Brush.verticalGradient(
        0.00f to (if (isDark) Color.Black.copy(alpha = 0.22f) else ambientCanvas.copy(alpha = 0.06f)),
        0.48f to (if (isDark) Color.Black.copy(alpha = 0.07f) else ambientCanvas.copy(alpha = 0.02f)),
        1.00f to Color.Transparent
    )

    fun homeBottomScrimFraction(isWideHero: Boolean): Float = if (isWideHero) 0.34f else 0.30f

    fun homeBottomScrimBrush(isDark: Boolean, ambientCanvas: Color): Brush = Brush.verticalGradient(
        0.00f to Color.Transparent,
        0.55f to ambientCanvas.copy(alpha = if (isDark) 0.10f else 0.08f),
        1.00f to Color.Transparent
    )
}

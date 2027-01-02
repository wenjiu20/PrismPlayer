package com.prism.player.core.settings

import android.content.Context
import com.prism.player.core.danmaku.DanmakuSource
import com.prism.player.core.player.CompatFailureKind
import com.prism.player.core.player.DeviceCompatRecord
import com.prism.player.core.player.DolbyOutputPolicy
import com.prism.player.core.player.EngineType
import com.prism.player.core.player.ExoDvToneMapMode
import com.prism.player.core.player.HwdecMode
import com.prism.player.core.player.MpvInterpolationMode
import com.prism.player.core.player.MpvSuperResMode
import com.prism.player.core.player.ResumeSeekMode
import com.prism.player.core.player.ToneMappingMode
import com.prism.player.ui.theme.AppThemeMode
import com.prism.player.ui.theme.VisualStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class TabletMode(val label: String) {
    AUTO("自动"), ON("开启"), OFF("关闭")
}

enum class HeroStyle(val label: String) {
    POSTER_PORTRAIT("竖屏海报"),
    BACKDROP_WIDE("宽屏剧照")
}

enum class BadgePackStyle(val label: String) {
    COLORFUL("彩色影院"),
    FROSTED("极简磨砂")
}

enum class DanmakuArea(val label: String, val fraction: Float) {
    TOP_THIRD("顶部 1/3", 0.34f),
    HALF("半屏", 0.52f),
    FULL("全屏", 0.85f)
}

enum class SourceSelectStrategy(val label: String) {
    NONE("无偏好"),
    HIGHEST_RESOLUTION("优先最高分辨率 (4K)"),
    HIGHEST_BITRATE("优先最高码率"),
    PREFER_DV_HDR("优先杜比视界/HDR"),
    LOWEST_BITRATE("优先低码率省流"),
    PREFERRED_SERVER("优先指定服务器")
}

enum class EnginePreference(val label: String, val description: String) {
    AUTO("智能双核（推荐）", "优先 ExoPlayer，无法播放或持续掉帧时切至 MPV 续播。原盘直通仍使用 MPV。"),
    MEDIA3("ExoPlayer (Media3)", "系统零拷贝硬解 + FFmpeg 音频软解 + libass 特效字幕 + BD-ISO 188B TS 代理直播"),
    MPV("MPV (libmpv)", "蓝光原盘 ISO 直通、多轨、ASS 特效字幕与杜比 P5 软解全能引擎")
}

enum class AssRenderMode(val label: String, val description: String) {
    CANVAS("Canvas（默认）", "使用 Android 画布绘制 ASS 字幕"),
    OPEN_GL("OpenGL", "使用 GPU 叠加 ASS 字幕，显示异常时可切回 Canvas")
}

enum class SkipBehavior(val label: String) {
    SHOW_BUTTON("仅显示跳过按钮"),
    AUTO_SKIP("自动跳过片头/片尾")
}

enum class PlayerOrientation(val label: String) {
    SENSOR_LANDSCAPE("锁定横屏"),
    AUTO_LANDSCAPE("智能横屏"),
    FOLLOW_SYSTEM("跟随系统"),
    PORTRAIT("竖屏锁定")
}

enum class IsoPlayMode(val label: String, val description: String) {
    AUTO_PROXY("智能 UDF 代理（推荐）", "自动识别蓝光 ISO / BDMV 并映射主正片流"),
    FORCE_PROXY("强制 UDF 代理", "遇到原盘始终走本地切片代理"),
    DIRECT_PASSTHROUGH("直连透传", "跳过本地代理，直接交由内核打开")
}

enum class TapAction(val label: String) { PLAY("播放 / 暂停"), BACK("快退"), FORWARD("快进"), OFF("关闭") }
enum class HoldAction(val label: String) { FAST("加速"), SLOW("慢放"), OFF("关闭") }

/** Per-server home page layout visibility (carousel + individual modules). */
data class ServerHomeLayoutPrefs(
    val showCarousel: Boolean = true,
    val hiddenModuleKeys: Set<String> = emptySet(),
    val moduleOrder: List<String> = emptyList()
)

data class PrismSettings(
    // Appearance & Transitions (Module 1)
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
    val visualStyle: VisualStyle = VisualStyle.ICE_MIST,
    val enablePosterDiffusion: Boolean = true,
    val glassLight: Int = 38,
    val ambientBlur: Int = 0,
    val ambientFade: Int = 0,
    val ambientMode: Int = 0,
    val glassBlur: Int = 0,
    val controlBlur: Int = 0,
    val glassLens: Int = 100,
    val enableLiquidGlass: Boolean = true,
    val autoCollapseDockOnScroll: Boolean = true,
    val showSearchOrb: Boolean = true,
    val tabletMode: TabletMode = TabletMode.AUTO,
    val enableListOverscroll: Boolean = false,
    val transitionDurationMs: Int = 380,
    // Home & Library
    val heroStyle: HeroStyle = HeroStyle.POSTER_PORTRAIT,
    val posterColumns: Int = 3,
    val showRatingBadge: Boolean = true,
    val showHomeHero: Boolean = true,
    val showHomeContinueWatching: Boolean = true,
    val playHomeContinueOnTap: Boolean = true,
    val showHomeCategoryShelves: Boolean = true,
    val showHomeCapabilities: Boolean = false,
    val hideFullServerDomain: Boolean = true,
    val serverHomeLayouts: Map<String, ServerHomeLayoutPrefs> = emptyMap(),
    // Detail & Badge Pack + Source Selection (Module 2)
    val badgePackStyle: BadgePackStyle = BadgePackStyle.COLORFUL,
    val activeBadgePackId: String = com.prism.player.core.metadata.BadgePackManager.DEFAULT_PACK_ID,
    val enableMediaBadges: Boolean = true,
    val showBadgesInPlayer: Boolean = true,
    val showBadgesInResourceCards: Boolean = true,
    val showRatingsBar: Boolean = true,
    val showDoubanRating: Boolean = true,
    val showServerAggregation: Boolean = true,
    val showDetailCast: Boolean = true,
    val showEpisodeSynopsis: Boolean = false,
    val showDetailGenres: Boolean = true,
    val showDetailArtworks: Boolean = true,
    val showDetailSimilar: Boolean = true,
    val showDetailExternalLinks: Boolean = true,
    val showDetailFileInfo: Boolean = true,
    val sourceSelectStrategy: SourceSelectStrategy = SourceSelectStrategy.HIGHEST_RESOLUTION,
    val preferredServerId: String = "",
    val versionSortPrefs: Map<String, String> = emptyMap(),
    // Playback Kernel & Audio (Module 3)
    val defaultEngine: EngineType = EngineType.MEDIA3,
    val enginePreference: EnginePreference = EnginePreference.AUTO,
    val mpvHwdecMode: HwdecMode = HwdecMode.AUTO,
    val mpvDeviceCompatRules: List<DeviceCompatRecord> = emptyList(),
    val dolbyOutputPolicy: DolbyOutputPolicy = DolbyOutputPolicy.AUTO,
    val exoDvToneMapMode: ExoDvToneMapMode = ExoDvToneMapMode.BT2390_ADAPTIVE,
    val p5Fast: Boolean = true,
    val mpvPreferHdrBase: Boolean = false,
    val toneMappingAlgorithm: ToneMappingMode = ToneMappingMode.OFF,
    val mpvSuperResMode: MpvSuperResMode = MpvSuperResMode.OFF,
    val mpvInterpolationMode: MpvInterpolationMode = MpvInterpolationMode.OFF,
    val defaultShowHud: Boolean = false,
    val diagnosticLoggingEnabled: Boolean = false,
    val audioDownmixStereo: Boolean = true,
    val bufferSizeMb: Int = 150,
    val maxBufferDurationSec: Int = 30,
    val diskCacheEnabled: Boolean = false,
    val diskCacheWifiOnly: Boolean = true,
    val diskCacheMaxMb: Int = 512,
    val instantStartEnabled: Boolean = true,
    val resumeSeekMode: ResumeSeekMode = ResumeSeekMode.FAST,
    val seekStepSeconds: Int = 10,
    val tapLeft: TapAction = TapAction.BACK,
    val tapRight: TapAction = TapAction.FORWARD,
    val holdLeft: HoldAction = HoldAction.FAST,
    val holdRight: HoldAction = HoldAction.FAST,
    val swipeLevels: Boolean = true,
    val swipeSeek: Boolean = true,
    val holdSlide: Boolean = true,
    val slowSpeed: Float = 0.5f,
    val introBase: String = "https://api.theintrodb.org",
    val doubleTapSeek: Boolean = true,
    val seekForwardSeconds: Int = 10,
    val seekBackwardSeconds: Int = 10,
    val playerOrientation: PlayerOrientation = PlayerOrientation.SENSOR_LANDSCAPE,
    val autoPlayNextLimit: Int = 0,
    val isoPlayMode: IsoPlayMode = IsoPlayMode.AUTO_PROXY,
    val autoEnterPipOnLeave: Boolean = true,
    val backgroundAudioPlayback: Boolean = false,
    // Subtitles & Audio Prefs
    val preferredAudioLang: String = "chi",
    val preferredSubLang: String = "chi",
    val rememberSeriesTracks: Boolean = true,
    val enableExternalSubtitles: Boolean = true,
    val enableEmbeddedSubtitles: Boolean = true,
    val subFontScale: Float = 1.0f,
    val fitBitmapSubs: Boolean = true,
    val assRenderMode: AssRenderMode = AssRenderMode.CANVAS,
    val subAssOverride: Boolean = false,
    val subTextColorHex: String = "#FFFFFF",
    val subBgColorHex: String = "#00000000",
    val subBorderSize: Float = 2.0f,
    val subOpacity: Float = 1.0f,
    val subBottomMargin: Int = 24,
    val subTopMargin: Int = 16,
    val subAvoidControls: Boolean = false,
    val subdlApiKey: String = "",
    val openSubtitlesApiKey: String = "",
    val assrtApiToken: String = "",
    // Cache
    val imageCacheLimitMb: Int = 250,
    // Skip Intro/Outro & Next Episode (Module 4)
    val skipSegmentsEnabled: Boolean = true,
    val skipBehavior: SkipBehavior = SkipBehavior.SHOW_BUTTON,
    val todbBaseUrl: String = "https://playback.theotherdb.org",
    val enableTodbFallback: Boolean = true,
    val enableTheIntroDbFallback: Boolean = true,
    val autoPlayNextEpisode: Boolean = true,
    val longPressSpeed: Float = 2.0f,
    // Danmaku (Module 4)
    val danmakuEnabled: Boolean = false,
    val danmakuOpacity: Float = 0.85f,
    val danmakuFontScale: Float = 1.0f,
    val danmakuAreaRatio: Float = 0f, // 0 retains legacy preset
    val danmakuArea: DanmakuArea = DanmakuArea.TOP_THIRD,
    val danmakuSpeed: Float = 1.0f,
    val danmakuApiUrl: String = "",
    /** 模块四：多弹幕源列表（优先于旧版单一 danmakuApiUrl） */
    val danmakuSources: List<DanmakuSource> = emptyList(),
    // Danmaku fine settings (Chapter 4.3)
    val danmakuTimeOffsetSec: Float = 0.0f,
    val danmakuMaxScrollLines: Int = 8,
    val danmakuMaxTopLines: Int = 4,
    val danmakuMaxBottomLines: Int = 4,
    val danmakuShowScroll: Boolean = true,
    val danmakuShowTop: Boolean = true,
    val danmakuShowBottom: Boolean = true,
    val danmakuShowColor: Boolean = true,
    val danmakuBold: Boolean = false,
    val danmakuStrokeWidth: Float = 1.5f,
    val danmakuShadowEnabled: Boolean = true,
    val danmakuLineSpacing: Float = 4.0f,
    val danmakuMergeDuplicates: Boolean = true,
    val danmakuPreventOverlap: Boolean = true,
    val danmakuAllowInLetterbox: Boolean = true,
    val danmakuShowHeatmap: Boolean = true,
    val danmakuBlockKeywords: String = "",
    val danmakuConvertToSimplified: Boolean = true,
    // Metadata APIs
    val mdbListApiKey: String = "",
    val tmdbApiKey: String = "",
    val tmdbApiBaseUrl: String = ""
) {
    /** 当前启用的弹幕源（旧版单源 URL 自动迁移为一个默认源）。 */
    fun effectiveDanmakuSources(): List<DanmakuSource> {
        if (danmakuSources.isNotEmpty()) return danmakuSources.filter { it.enabled && it.url.isNotBlank() }
        val legacy = danmakuApiUrl.trim()
        return if (legacy.isNotBlank()) {
            listOf(DanmakuSource(id = "legacy-default", name = "默认弹幕源", url = legacy, enabled = true))
        } else emptyList()
    }
}

class PrismPreferences(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("prism_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<PrismSettings> = _settings.asStateFlow()

    fun update(transform: (PrismSettings) -> PrismSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        save(next)
    }

    fun toJson(): JSONObject {
        val s = _settings.value
        return JSONObject().apply {
            put("themeMode", s.themeMode.name)
            put("visualStyle", s.visualStyle.name)
            put("enablePosterDiffusion", s.enablePosterDiffusion)
            put("glassLight", s.glassLight)
            put("ambientBlur", s.ambientBlur)
            put("ambientFade", s.ambientFade)
            put("ambientMode", s.ambientMode)
            put("glassBlur", s.glassBlur)
            put("controlBlur", s.controlBlur)
            put("glassLens", s.glassLens)
            put("enableLiquidGlass", s.enableLiquidGlass)
            put("autoCollapseDockOnScroll", s.autoCollapseDockOnScroll)
            put("showSearchOrb", s.showSearchOrb)
            put("tabletMode", s.tabletMode.name)
            put("enableListOverscroll", s.enableListOverscroll)
            put("transitionDurationMs", s.transitionDurationMs)
            put("heroStyle", s.heroStyle.name)
            put("posterColumns", s.posterColumns)
            put("showRatingBadge", s.showRatingBadge)
            put("showHomeHero", s.showHomeHero)
            put("showHomeContinueWatching", s.showHomeContinueWatching)
            put("playHomeContinueOnTap", s.playHomeContinueOnTap)
            put("showHomeCategoryShelves", s.showHomeCategoryShelves)
            put("showHomeCapabilities", s.showHomeCapabilities)
            put("hideFullServerDomain", s.hideFullServerDomain)
            put("serverHomeLayouts", serverHomeLayoutsToJson(s.serverHomeLayouts))
            put("badgePackStyle", s.badgePackStyle.name)
            put("activeBadgePackId", s.activeBadgePackId)
            put("enableMediaBadges", s.enableMediaBadges)
            put("showBadgesInPlayer", s.showBadgesInPlayer)
            put("showBadgesInResourceCards", s.showBadgesInResourceCards)
            put("showRatingsBar", s.showRatingsBar)
            put("showDoubanRating", s.showDoubanRating)
            put("showServerAggregation", s.showServerAggregation)
            put("showDetailCast", s.showDetailCast)
            put("showEpisodeSynopsis", s.showEpisodeSynopsis)
            put("showDetailGenres", s.showDetailGenres)
            put("showDetailArtworks", s.showDetailArtworks)
            put("showDetailSimilar", s.showDetailSimilar)
            put("showDetailExternalLinks", s.showDetailExternalLinks)
            put("showDetailFileInfo", s.showDetailFileInfo)
            put("sourceSelectStrategy", s.sourceSelectStrategy.name)
            put("preferredServerId", s.preferredServerId)
            put("versionSortPrefs", JSONObject().apply { s.versionSortPrefs.forEach { (k, v) -> put(k, v) } })
            put("defaultEngine", s.defaultEngine.name)
            put("enginePreference", s.enginePreference.name)
            put("mpvHwdecMode", s.mpvHwdecMode.name)
            put("mpvDeviceCompatRules", compatRulesToJson(s.mpvDeviceCompatRules))
            put("dolbyOutputPolicy", s.dolbyOutputPolicy.name)
            put("exoDvToneMapMode", s.exoDvToneMapMode.name)
            put("p5Fast", s.p5Fast)
            put("mpvPreferHdrBase", s.mpvPreferHdrBase)
            put("toneMappingAlgorithm", s.toneMappingAlgorithm.name)
            put("mpvSuperResMode", s.mpvSuperResMode.name)
            put("mpvInterpolationMode", s.mpvInterpolationMode.name)
            put("defaultShowHud", s.defaultShowHud)
            put("diagnosticLoggingEnabled", s.diagnosticLoggingEnabled)
            put("audioDownmixStereo", s.audioDownmixStereo)
            put("bufferSizeMb", s.bufferSizeMb)
            put("maxBufferDurationSec", s.maxBufferDurationSec)
            put("diskCacheEnabled", s.diskCacheEnabled)
            put("diskCacheWifiOnly", s.diskCacheWifiOnly)
            put("diskCacheMaxMb", s.diskCacheMaxMb)
            put("instantStartEnabled", s.instantStartEnabled)
            put("resumeSeekMode", s.resumeSeekMode.name)
            put("seekStepSeconds", s.seekStepSeconds)
            put("tapLeft", s.tapLeft.name)
            put("tapRight", s.tapRight.name)
            put("holdLeft", s.holdLeft.name)
            put("holdRight", s.holdRight.name)
            put("swipeLevels", s.swipeLevels)
            put("swipeSeek", s.swipeSeek)
            put("holdSlide", s.holdSlide)
            put("slowSpeed", s.slowSpeed.toDouble())
            put("introBase", s.introBase)
            put("doubleTapSeek", s.doubleTapSeek)
            put("seekForwardSeconds", s.seekForwardSeconds)
            put("seekBackwardSeconds", s.seekBackwardSeconds)
            put("playerOrientation", s.playerOrientation.name)
            put("autoPlayNextLimit", s.autoPlayNextLimit)
            put("isoPlayMode", s.isoPlayMode.name)
            put("autoEnterPipOnLeave", s.autoEnterPipOnLeave)
            put("backgroundAudioPlayback", s.backgroundAudioPlayback)
            put("preferredAudioLang", s.preferredAudioLang)
            put("preferredSubLang", s.preferredSubLang)
            put("rememberSeriesTracks", s.rememberSeriesTracks)
            put("enableExternalSubtitles", s.enableExternalSubtitles)
            put("enableEmbeddedSubtitles", s.enableEmbeddedSubtitles)
            put("subFontScale", s.subFontScale.toDouble())
            put("fitBitmapSubs", s.fitBitmapSubs)
            put("assRenderMode", s.assRenderMode.name)
            put("subAssOverride", s.subAssOverride)
            put("subTextColorHex", s.subTextColorHex)
            put("subBgColorHex", s.subBgColorHex)
            put("subBorderSize", s.subBorderSize.toDouble())
            put("subOpacity", s.subOpacity.toDouble())
            put("subBottomMargin", s.subBottomMargin)
            put("subTopMargin", s.subTopMargin)
            put("subAvoidControls", s.subAvoidControls)
            put("subdlApiKey", s.subdlApiKey)
            put("openSubtitlesApiKey", s.openSubtitlesApiKey)
            put("assrtApiToken", s.assrtApiToken)
            put("imageCacheLimitMb", s.imageCacheLimitMb)
            put("skipSegmentsEnabled", s.skipSegmentsEnabled)
            put("skipBehavior", s.skipBehavior.name)
            put("todbBaseUrl", s.todbBaseUrl)
            put("enableTodbFallback", s.enableTodbFallback)
            put("enableTheIntroDbFallback", s.enableTheIntroDbFallback)
            put("autoPlayNextEpisode", s.autoPlayNextEpisode)
            put("longPressSpeed", s.longPressSpeed.toDouble())
            put("danmakuEnabled", s.danmakuEnabled)
            put("danmakuOpacity", s.danmakuOpacity.toDouble())
            put("danmakuFontScale", s.danmakuFontScale.toDouble())
            put("danmakuAreaRatio", s.danmakuAreaRatio.toDouble())
            put("danmakuArea", s.danmakuArea.name)
            put("danmakuSpeed", s.danmakuSpeed.toDouble())
            put("danmakuApiUrl", s.danmakuApiUrl)
            put("danmakuSources", DanmakuSource.listToJson(s.danmakuSources))
            put("danmakuTimeOffsetSec", s.danmakuTimeOffsetSec.toDouble())
            put("danmakuMaxScrollLines", s.danmakuMaxScrollLines)
            put("danmakuMaxTopLines", s.danmakuMaxTopLines)
            put("danmakuMaxBottomLines", s.danmakuMaxBottomLines)
            put("danmakuShowScroll", s.danmakuShowScroll)
            put("danmakuShowTop", s.danmakuShowTop)
            put("danmakuShowBottom", s.danmakuShowBottom)
            put("danmakuShowColor", s.danmakuShowColor)
            put("danmakuBold", s.danmakuBold)
            put("danmakuStrokeWidth", s.danmakuStrokeWidth.toDouble())
            put("danmakuShadowEnabled", s.danmakuShadowEnabled)
            put("danmakuLineSpacing", s.danmakuLineSpacing.toDouble())
            put("danmakuMergeDuplicates", s.danmakuMergeDuplicates)
            put("danmakuPreventOverlap", s.danmakuPreventOverlap)
            put("danmakuAllowInLetterbox", s.danmakuAllowInLetterbox)
            put("danmakuShowHeatmap", s.danmakuShowHeatmap)
            put("danmakuBlockKeywords", s.danmakuBlockKeywords)
            put("danmakuConvertToSimplified", s.danmakuConvertToSimplified)
            put("mdbListApiKey", s.mdbListApiKey)
            put("tmdbApiKey", s.tmdbApiKey)
            put("tmdbApiBaseUrl", s.tmdbApiBaseUrl)
        }
    }

    fun applyFromJson(obj: JSONObject) {
        val cur = _settings.value
        val next = PrismSettings(
            themeMode = enumOrDefault(obj.optString("themeMode", cur.themeMode.name), cur.themeMode),
            visualStyle = enumOrDefault(obj.optString("visualStyle", cur.visualStyle.name), cur.visualStyle),
            enablePosterDiffusion = obj.optBoolean("enablePosterDiffusion", cur.enablePosterDiffusion),
            glassLight = obj.optInt("glassLight", cur.glassLight).coerceIn(0, 100),
            ambientBlur = obj.optInt("ambientBlur", cur.ambientBlur).coerceIn(0, 32),
            ambientFade = obj.optInt("ambientFade", cur.ambientFade).coerceIn(0, 100),
            ambientMode = obj.optInt("ambientMode", cur.ambientMode).coerceIn(0, 2),
            glassBlur = obj.optInt("glassBlur", cur.glassBlur).coerceIn(0, 40),
            controlBlur = obj.optInt("controlBlur", cur.controlBlur).coerceIn(0, 40),
            glassLens = obj.optInt("glassLens", cur.glassLens).coerceIn(0, 150),
            enableLiquidGlass = obj.optBoolean("enableLiquidGlass", cur.enableLiquidGlass),
            autoCollapseDockOnScroll = obj.optBoolean("autoCollapseDockOnScroll", cur.autoCollapseDockOnScroll),
            showSearchOrb = obj.optBoolean("showSearchOrb", cur.showSearchOrb),
            tabletMode = when (val mode = obj.optString("tabletMode")) {
                "true" -> TabletMode.ON
                "false" -> TabletMode.OFF
                else -> enumOrDefault(mode, cur.tabletMode)
            },
            enableListOverscroll = obj.optBoolean("enableListOverscroll", cur.enableListOverscroll),
            transitionDurationMs = obj.optInt("transitionDurationMs", cur.transitionDurationMs).coerceIn(240, 650),
            heroStyle = enumOrDefault(obj.optString("heroStyle", cur.heroStyle.name), cur.heroStyle),
            posterColumns = obj.optInt("posterColumns", cur.posterColumns).coerceIn(2, 4),
            showRatingBadge = obj.optBoolean("showRatingBadge", cur.showRatingBadge),
            showHomeHero = obj.optBoolean("showHomeHero", cur.showHomeHero),
            showHomeContinueWatching = obj.optBoolean("showHomeContinueWatching", cur.showHomeContinueWatching),
            playHomeContinueOnTap = obj.optBoolean("playHomeContinueOnTap", cur.playHomeContinueOnTap),
            showHomeCategoryShelves = obj.optBoolean("showHomeCategoryShelves", cur.showHomeCategoryShelves),
            showHomeCapabilities = obj.optBoolean("showHomeCapabilities", cur.showHomeCapabilities),
            hideFullServerDomain = obj.optBoolean("hideFullServerDomain", cur.hideFullServerDomain),
            serverHomeLayouts = if (obj.has("serverHomeLayouts")) serverHomeLayoutsFromJson(obj.optString("serverHomeLayouts")) else cur.serverHomeLayouts,
            badgePackStyle = enumOrDefault(obj.optString("badgePackStyle", cur.badgePackStyle.name), cur.badgePackStyle),
            activeBadgePackId = obj.optString("activeBadgePackId", cur.activeBadgePackId),
            enableMediaBadges = obj.optBoolean("enableMediaBadges", cur.enableMediaBadges),
            showBadgesInPlayer = obj.optBoolean("showBadgesInPlayer", cur.showBadgesInPlayer),
            showBadgesInResourceCards = obj.optBoolean("showBadgesInResourceCards", cur.showBadgesInResourceCards),
            showRatingsBar = obj.optBoolean("showRatingsBar", cur.showRatingsBar),
            showDoubanRating = obj.optBoolean("showDoubanRating", cur.showDoubanRating),
            showServerAggregation = obj.optBoolean("showServerAggregation", cur.showServerAggregation),
            showDetailCast = obj.optBoolean("showDetailCast", cur.showDetailCast),
            showEpisodeSynopsis = obj.optBoolean("showEpisodeSynopsis", obj.optBoolean("tabletShowEpisodeSynopsis", cur.showEpisodeSynopsis)),
            showDetailGenres = obj.optBoolean("showDetailGenres", cur.showDetailGenres),
            showDetailArtworks = obj.optBoolean("showDetailArtworks", cur.showDetailArtworks),
            showDetailSimilar = obj.optBoolean("showDetailSimilar", cur.showDetailSimilar),
            showDetailExternalLinks = obj.optBoolean("showDetailExternalLinks", cur.showDetailExternalLinks),
            showDetailFileInfo = obj.optBoolean("showDetailFileInfo", cur.showDetailFileInfo),
            sourceSelectStrategy = enumOrDefault(obj.optString("sourceSelectStrategy", cur.sourceSelectStrategy.name), cur.sourceSelectStrategy),
            preferredServerId = obj.optString("preferredServerId", cur.preferredServerId),
            versionSortPrefs = obj.optJSONObject("versionSortPrefs")?.let { mapObj ->
                buildMap {
                    val keys = mapObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = mapObj.optString(k)
                        if (v.isNotBlank()) put(k, v)
                    }
                }
            } ?: cur.versionSortPrefs,
            defaultEngine = enumOrDefault(obj.optString("defaultEngine", cur.defaultEngine.name), cur.defaultEngine),
            enginePreference = enumOrDefault(obj.optString("enginePreference", cur.enginePreference.name), cur.enginePreference),
            mpvHwdecMode = hwdecOrDefault(obj.optString("mpvHwdecMode", cur.mpvHwdecMode.name), cur.mpvHwdecMode),
            mpvDeviceCompatRules = if (obj.has("mpvDeviceCompatRules")) compatRulesFromJson(obj.optString("mpvDeviceCompatRules")) else cur.mpvDeviceCompatRules,
            dolbyOutputPolicy = enumOrDefault(obj.optString("dolbyOutputPolicy", cur.dolbyOutputPolicy.name), cur.dolbyOutputPolicy),
            exoDvToneMapMode = enumOrDefault(obj.optString("exoDvToneMapMode", cur.exoDvToneMapMode.name), cur.exoDvToneMapMode),
            p5Fast = obj.optBoolean("p5Fast", cur.p5Fast),
            mpvPreferHdrBase = obj.optBoolean("mpvPreferHdrBase", cur.mpvPreferHdrBase),
            toneMappingAlgorithm = enumOrDefault(obj.optString("toneMappingAlgorithm", cur.toneMappingAlgorithm.name), cur.toneMappingAlgorithm),
            mpvSuperResMode = parseMpvSuperResMode(obj.optString("mpvSuperResMode", cur.mpvSuperResMode.name), cur.mpvSuperResMode),
            mpvInterpolationMode = parseMpvInterpolationMode(obj.optString("mpvInterpolationMode", cur.mpvInterpolationMode.name), cur.mpvInterpolationMode),
            defaultShowHud = obj.optBoolean("defaultShowHud", cur.defaultShowHud),
            diagnosticLoggingEnabled = obj.optBoolean("diagnosticLoggingEnabled", cur.diagnosticLoggingEnabled),
            audioDownmixStereo = obj.optBoolean("audioDownmixStereo", cur.audioDownmixStereo),
            bufferSizeMb = obj.optInt("bufferSizeMb", cur.bufferSizeMb).coerceIn(32, 512),
            maxBufferDurationSec = obj.optInt("maxBufferDurationSec", cur.maxBufferDurationSec).coerceIn(10, 180),
            diskCacheEnabled = obj.optBoolean("diskCacheEnabled", cur.diskCacheEnabled),
            diskCacheWifiOnly = obj.optBoolean("diskCacheWifiOnly", cur.diskCacheWifiOnly),
            diskCacheMaxMb = obj.optInt("diskCacheMaxMb", cur.diskCacheMaxMb).coerceIn(128, 2048),
            instantStartEnabled = obj.optBoolean("instantStartEnabled", cur.instantStartEnabled),
            resumeSeekMode = enumOrDefault(obj.optString("resumeSeekMode", cur.resumeSeekMode.name), cur.resumeSeekMode),
            seekStepSeconds = obj.optInt("seekStepSeconds", cur.seekStepSeconds).coerceIn(5, 60),
            tapLeft = enumOrDefault(obj.optString("tapLeft", cur.tapLeft.name), cur.tapLeft),
            tapRight = enumOrDefault(obj.optString("tapRight", cur.tapRight.name), cur.tapRight),
            holdLeft = enumOrDefault(obj.optString("holdLeft", cur.holdLeft.name), cur.holdLeft),
            holdRight = enumOrDefault(obj.optString("holdRight", cur.holdRight.name), cur.holdRight),
            swipeLevels = obj.optBoolean("swipeLevels", cur.swipeLevels),
            swipeSeek = obj.optBoolean("swipeSeek", cur.swipeSeek),
            holdSlide = obj.optBoolean("holdSlide", cur.holdSlide),
            slowSpeed = obj.optDouble("slowSpeed", cur.slowSpeed.toDouble()).toFloat().coerceIn(0.25f, 0.9f),
            introBase = obj.optString("introBase", cur.introBase),
            doubleTapSeek = obj.optBoolean("doubleTapSeek", cur.doubleTapSeek),
            seekForwardSeconds = obj.optInt("seekForwardSeconds", cur.seekForwardSeconds).coerceIn(5, 60),
            seekBackwardSeconds = obj.optInt("seekBackwardSeconds", cur.seekBackwardSeconds).coerceIn(5, 60),
            playerOrientation = enumOrDefault(obj.optString("playerOrientation", cur.playerOrientation.name), cur.playerOrientation),
            autoPlayNextLimit = obj.optInt("autoPlayNextLimit", cur.autoPlayNextLimit).coerceIn(0, 20),
            isoPlayMode = enumOrDefault(obj.optString("isoPlayMode", cur.isoPlayMode.name), cur.isoPlayMode),
            autoEnterPipOnLeave = obj.optBoolean("autoEnterPipOnLeave", cur.autoEnterPipOnLeave),
            backgroundAudioPlayback = obj.optBoolean("backgroundAudioPlayback", cur.backgroundAudioPlayback),
            preferredAudioLang = obj.optString("preferredAudioLang", cur.preferredAudioLang),
            preferredSubLang = obj.optString("preferredSubLang", cur.preferredSubLang),
            rememberSeriesTracks = obj.optBoolean("rememberSeriesTracks", cur.rememberSeriesTracks),
            enableExternalSubtitles = obj.optBoolean("enableExternalSubtitles", cur.enableExternalSubtitles),
            enableEmbeddedSubtitles = obj.optBoolean("enableEmbeddedSubtitles", cur.enableEmbeddedSubtitles),
            subFontScale = obj.optDouble("subFontScale", cur.subFontScale.toDouble()).toFloat().coerceIn(0.6f, 1.8f),
            fitBitmapSubs = obj.optBoolean("fitBitmapSubs", cur.fitBitmapSubs),
            assRenderMode = enumOrDefault(obj.optString("assRenderMode", cur.assRenderMode.name), cur.assRenderMode),
            subAssOverride = obj.optBoolean("subAssOverride", cur.subAssOverride),
            subTextColorHex = obj.optString("subTextColorHex", cur.subTextColorHex),
            subBgColorHex = obj.optString("subBgColorHex", cur.subBgColorHex),
            subBorderSize = obj.optDouble("subBorderSize", cur.subBorderSize.toDouble()).toFloat().coerceIn(0f, 6f),
            subOpacity = obj.optDouble("subOpacity", cur.subOpacity.toDouble()).toFloat().coerceIn(0.2f, 1.0f),
            subBottomMargin = obj.optInt("subBottomMargin", cur.subBottomMargin).coerceIn(0, 120),
            subTopMargin = obj.optInt("subTopMargin", cur.subTopMargin).coerceIn(0, 100),
            subAvoidControls = obj.optBoolean("subAvoidControls", cur.subAvoidControls),
            subdlApiKey = obj.optString("subdlApiKey", cur.subdlApiKey),
            openSubtitlesApiKey = obj.optString("openSubtitlesApiKey", cur.openSubtitlesApiKey),
            assrtApiToken = obj.optString("assrtApiToken", cur.assrtApiToken),
            imageCacheLimitMb = obj.optInt("imageCacheLimitMb", cur.imageCacheLimitMb).coerceIn(100, 500),
            skipSegmentsEnabled = obj.optBoolean("skipSegmentsEnabled", cur.skipSegmentsEnabled),
            skipBehavior = enumOrDefault(obj.optString("skipBehavior", cur.skipBehavior.name), cur.skipBehavior),
            todbBaseUrl = obj.optString("todbBaseUrl", cur.todbBaseUrl),
            enableTodbFallback = obj.optBoolean("enableTodbFallback", cur.enableTodbFallback),
            enableTheIntroDbFallback = obj.optBoolean("enableTheIntroDbFallback", cur.enableTheIntroDbFallback),
            autoPlayNextEpisode = obj.optBoolean("autoPlayNextEpisode", cur.autoPlayNextEpisode),
            longPressSpeed = obj.optDouble("longPressSpeed", cur.longPressSpeed.toDouble()).toFloat().coerceIn(1.5f, 4.0f),
            danmakuEnabled = obj.optBoolean("danmakuEnabled", cur.danmakuEnabled),
            danmakuOpacity = obj.optDouble("danmakuOpacity", cur.danmakuOpacity.toDouble()).toFloat().coerceIn(0.2f, 1.0f),
            danmakuFontScale = obj.optDouble("danmakuFontScale", cur.danmakuFontScale.toDouble()).toFloat().coerceIn(10f / 14, 36f / 14),
            danmakuAreaRatio = obj.optDouble("danmakuAreaRatio", 0.0).toFloat().coerceIn(0f, 1f),
            danmakuArea = enumOrDefault(obj.optString("danmakuArea", cur.danmakuArea.name), cur.danmakuArea),
            danmakuSpeed = obj.optDouble("danmakuSpeed", cur.danmakuSpeed.toDouble()).toFloat().coerceIn(0.5f, 2.0f),
            danmakuApiUrl = obj.optString("danmakuApiUrl", cur.danmakuApiUrl),
            danmakuSources = if (obj.has("danmakuSources")) DanmakuSource.listFromJson(obj.optString("danmakuSources")) else cur.danmakuSources,
            danmakuTimeOffsetSec = obj.optDouble("danmakuTimeOffsetSec", cur.danmakuTimeOffsetSec.toDouble()).toFloat().coerceIn(-30f, 30f),
            danmakuMaxScrollLines = obj.optInt("danmakuMaxScrollLines", cur.danmakuMaxScrollLines).coerceIn(1, 20),
            danmakuMaxTopLines = obj.optInt("danmakuMaxTopLines", cur.danmakuMaxTopLines).coerceIn(1, 10),
            danmakuMaxBottomLines = obj.optInt("danmakuMaxBottomLines", cur.danmakuMaxBottomLines).coerceIn(1, 10),
            danmakuShowScroll = obj.optBoolean("danmakuShowScroll", cur.danmakuShowScroll),
            danmakuShowTop = obj.optBoolean("danmakuShowTop", cur.danmakuShowTop),
            danmakuShowBottom = obj.optBoolean("danmakuShowBottom", cur.danmakuShowBottom),
            danmakuShowColor = obj.optBoolean("danmakuShowColor", cur.danmakuShowColor),
            danmakuBold = obj.optBoolean("danmakuBold", cur.danmakuBold),
            danmakuStrokeWidth = obj.optDouble("danmakuStrokeWidth", cur.danmakuStrokeWidth.toDouble()).toFloat().coerceIn(0f, 4f),
            danmakuShadowEnabled = obj.optBoolean("danmakuShadowEnabled", cur.danmakuShadowEnabled),
            danmakuLineSpacing = obj.optDouble("danmakuLineSpacing", cur.danmakuLineSpacing.toDouble()).toFloat().coerceIn(0f, 16f),
            danmakuMergeDuplicates = obj.optBoolean("danmakuMergeDuplicates", cur.danmakuMergeDuplicates),
            danmakuPreventOverlap = obj.optBoolean("danmakuPreventOverlap", cur.danmakuPreventOverlap),
            danmakuAllowInLetterbox = obj.optBoolean("danmakuAllowInLetterbox", cur.danmakuAllowInLetterbox),
            danmakuShowHeatmap = obj.optBoolean("danmakuShowHeatmap", cur.danmakuShowHeatmap),
            danmakuBlockKeywords = obj.optString("danmakuBlockKeywords", cur.danmakuBlockKeywords),
            danmakuConvertToSimplified = obj.optBoolean("danmakuConvertToSimplified", cur.danmakuConvertToSimplified),
            mdbListApiKey = (obj.optString("mdbListApiKey", "").ifBlank { obj.optString("mdb_list_key", cur.mdbListApiKey) }).trim(),
            tmdbApiKey = obj.optString("tmdbApiKey", cur.tmdbApiKey),
            tmdbApiBaseUrl = obj.optString("tmdbApiBaseUrl", cur.tmdbApiBaseUrl)
        )
        _settings.value = next
        save(next)
    }

    private fun load(): PrismSettings {
        val defaultEngine = enumOrDefault(prefs.getString("default_engine", null), EngineType.MEDIA3)
        val migratedKernelV01566 = prefs.getBoolean("migrated_kernel_v01566", false)
        val rawHwdec = hwdecOrDefault(prefs.getString("mpv_hwdec_mode", null), HwdecMode.AUTO)
        val savedDolbyPolicy = prefs.getString("dolby_output_policy", null)
        val resolvedDolbyPolicy = enumOrDefault(savedDolbyPolicy, DolbyOutputPolicy.AUTO)
        val resolvedHwdec: HwdecMode = rawHwdec
        val tmAlgo: ToneMappingMode
        if (!migratedKernelV01566) {
            // v0.15.66 一次性清理：统一下线冗余色彩映射，MPV 色调映射恢复默认关闭（原生直出）
            tmAlgo = ToneMappingMode.OFF
            prefs.edit()
                .putString("tone_mapping_algo", ToneMappingMode.OFF.name)
                .putString("dolby_output_policy", resolvedDolbyPolicy.name)
                .putBoolean("migrated_kernel_v01566", true)
                .apply()
        } else {
            tmAlgo = enumOrDefault(prefs.getString("tone_mapping_algo", null), ToneMappingMode.OFF)
        }
        if (!prefs.getBoolean("migrated_hud_default_off_v1", false)) {
            prefs.edit()
                .putBoolean("default_hud", false)
                .putBoolean("migrated_hud_default_off_v1", true)
                .apply()
        }
        return PrismSettings(
            themeMode = enumOrDefault(prefs.getString("theme_mode", null), AppThemeMode.LIGHT),
            visualStyle = enumOrDefault(prefs.getString("visual_style", null), VisualStyle.ICE_MIST),
            enablePosterDiffusion = prefs.getBoolean("poster_diffusion", true),
            glassLight = prefs.getInt("glassLight", 38).coerceIn(0, 100),
            ambientBlur = prefs.getInt("ambientBlur", 0).coerceIn(0, 32),
            ambientFade = prefs.getInt("ambientFade", 0).coerceIn(0, 100),
            ambientMode = prefs.getInt("ambientMode", 0).coerceIn(0, 2),
            glassBlur = prefs.getInt("glassBlur", 0).coerceIn(0, 40),
            controlBlur = prefs.getInt("controlBlur", 0).coerceIn(0, 40),
            glassLens = prefs.getInt("glassLens", 100).coerceIn(0, 150),
            enableLiquidGlass = prefs.getBoolean("enable_liquid_glass", true),
            autoCollapseDockOnScroll = prefs.getBoolean("auto_collapse_dock", true),
            showSearchOrb = prefs.getBoolean("show_search_orb", true),
            // The old false default was also saved on every unrelated settings edit.
            tabletMode = enumOrDefault(
                prefs.getString("tablet_layout", null),
                if (prefs.getBoolean("tablet_mode", false)) TabletMode.ON else TabletMode.AUTO
            ),
            enableListOverscroll = prefs.getBoolean("enable_list_overscroll", false),
            transitionDurationMs = prefs.getInt("transition_duration_ms", 380).coerceIn(240, 650),
            heroStyle = enumOrDefault(prefs.getString("hero_style", null), HeroStyle.POSTER_PORTRAIT),
            posterColumns = prefs.getInt("poster_columns", 3).coerceIn(2, 4),
            showRatingBadge = prefs.getBoolean("show_rating_badge", true),
            showHomeHero = prefs.getBoolean("show_home_hero", true),
            showHomeContinueWatching = prefs.getBoolean("home_continue", true),
            playHomeContinueOnTap = prefs.getBoolean("play_home_continue_on_tap", true),
            showHomeCategoryShelves = prefs.getBoolean("home_shelves", true),
            showHomeCapabilities = prefs.getBoolean("home_capabilities", false),
            hideFullServerDomain = prefs.getBoolean("hide_full_domain", true),
            serverHomeLayouts = serverHomeLayoutsFromJson(prefs.getString("server_home_layouts", null)),
            badgePackStyle = enumOrDefault(prefs.getString("badge_pack_style", null), BadgePackStyle.COLORFUL),
            activeBadgePackId = prefs.getString("active_badge_pack_id", com.prism.player.core.metadata.BadgePackManager.DEFAULT_PACK_ID).orEmpty().ifBlank { com.prism.player.core.metadata.BadgePackManager.DEFAULT_PACK_ID },
            enableMediaBadges = prefs.getBoolean("enable_media_badges", true),
            showBadgesInPlayer = prefs.getBoolean("show_badges_in_player", true),
            showBadgesInResourceCards = prefs.getBoolean("show_badges_in_resource_cards", true),
            showRatingsBar = prefs.getBoolean("show_ratings", true),
            showDoubanRating = prefs.getBoolean("show_douban", true),
            showServerAggregation = prefs.getBoolean("show_agg", true),
            showDetailCast = prefs.getBoolean("detail_cast", true),
            showEpisodeSynopsis = prefs.getBoolean("show_episode_synopsis", false),
            showDetailGenres = prefs.getBoolean("detail_genres", true),
            showDetailArtworks = prefs.getBoolean("detail_artworks", true),
            showDetailSimilar = prefs.getBoolean("detail_similar", true),
            showDetailExternalLinks = prefs.getBoolean("detail_links", true),
            showDetailFileInfo = prefs.getBoolean("detail_file_info", true),
            sourceSelectStrategy = enumOrDefault(prefs.getString("source_select_strategy", null), SourceSelectStrategy.HIGHEST_RESOLUTION),
            preferredServerId = prefs.getString("preferred_server_id", "").orEmpty(),
            versionSortPrefs = run {
                val rawJson = prefs.getString("version_sort_prefs", null)
                if (!rawJson.isNullOrBlank()) {
                    runCatching {
                        val mapObj = JSONObject(rawJson)
                        buildMap {
                            val keys = mapObj.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                val v = mapObj.optString(k)
                                if (v.isNotBlank()) put(k, v)
                            }
                        }
                    }.getOrDefault(emptyMap())
                } else {
                    val legacyPrefs = appContext.getSharedPreferences("version_sort_v1", Context.MODE_PRIVATE)
                    val migrated = buildMap {
                        legacyPrefs.all.forEach { (k, v) -> if (v is String && v.isNotBlank()) put(k, v) }
                    }
                    if (migrated.isNotEmpty()) {
                        migrated
                    } else {
                        val strat = enumOrDefault(prefs.getString("source_select_strategy", null), SourceSelectStrategy.HIGHEST_RESOLUTION)
                        val prefSrv = prefs.getString("preferred_server_id", "").orEmpty()
                        com.prism.player.core.player.VersionSortLinkLogic.prefsFromStrategy(strat.name, prefSrv)
                    }
                }
            },
            defaultEngine = defaultEngine,
            enginePreference = enumOrDefault(prefs.getString("engine_preference", null), EnginePreference.AUTO),
            mpvHwdecMode = resolvedHwdec,
            mpvDeviceCompatRules = compatRulesFromJson(prefs.getString("mpv_device_compat_rules", null)),
            dolbyOutputPolicy = resolvedDolbyPolicy,
            exoDvToneMapMode = enumOrDefault(prefs.getString("exo_dv_tone_map_mode", null), ExoDvToneMapMode.BT2390_ADAPTIVE),
            p5Fast = prefs.getBoolean("p5_fast", true),
            mpvPreferHdrBase = prefs.getBoolean("mpv_prefer_hdr_base", false),
            toneMappingAlgorithm = tmAlgo,
            mpvSuperResMode = parseMpvSuperResMode(prefs.getString("mpv_super_res_mode", null), MpvSuperResMode.OFF),
            mpvInterpolationMode = parseMpvInterpolationMode(prefs.getString("mpv_interpolation_mode", null), MpvInterpolationMode.OFF),
            defaultShowHud = prefs.getBoolean("default_hud", false),
            diagnosticLoggingEnabled = prefs.getBoolean("diagnostic_logging_enabled", false),
            audioDownmixStereo = prefs.getBoolean("audio_stereo", true),
            bufferSizeMb = prefs.getInt("buffer_size_mb", 150).coerceIn(32, 512),
            maxBufferDurationSec = prefs.getInt("max_buffer_duration_sec", 30).coerceIn(10, 180),
            diskCacheEnabled = prefs.getBoolean("disk_cache_enabled", false),
            diskCacheWifiOnly = prefs.getBoolean("disk_cache_wifi_only", true),
            diskCacheMaxMb = prefs.getInt("disk_cache_max_mb", 512).coerceIn(128, 2048),
            instantStartEnabled = prefs.getBoolean("instant_start_enabled", true),
            resumeSeekMode = enumOrDefault(prefs.getString("resume_seek_mode", null), ResumeSeekMode.FAST),
            seekStepSeconds = prefs.getInt("seek_step_sec", 10).coerceIn(5, 60),
            tapLeft = enumOrDefault(prefs.getString("tapLeft", null), TapAction.BACK),
            tapRight = enumOrDefault(prefs.getString("tapRight", null), TapAction.FORWARD),
            holdLeft = enumOrDefault(prefs.getString("holdLeft", null), HoldAction.FAST),
            holdRight = enumOrDefault(prefs.getString("holdRight", null), HoldAction.FAST),
            swipeLevels = prefs.getBoolean("swipeLevels", true),
            swipeSeek = prefs.getBoolean("swipeSeek", true),
            holdSlide = prefs.getBoolean("holdSlide", true),
            slowSpeed = prefs.getFloat("slowSpeed", 0.5f).coerceIn(0.25f, 0.9f),
            introBase = prefs.getString("introBase", "https://api.theintrodb.org").orEmpty(),
            doubleTapSeek = prefs.getBoolean("double_tap_seek", true),
            seekForwardSeconds = prefs.getInt("seek_fwd_sec", 10).coerceIn(5, 60),
            seekBackwardSeconds = prefs.getInt("seek_bwd_sec", 10).coerceIn(5, 60),
            playerOrientation = enumOrDefault(prefs.getString("player_orientation", null), PlayerOrientation.SENSOR_LANDSCAPE),
            autoPlayNextLimit = prefs.getInt("auto_play_next_limit", 0).coerceIn(0, 20),
            isoPlayMode = enumOrDefault(prefs.getString("iso_play_mode", null), IsoPlayMode.AUTO_PROXY),
            autoEnterPipOnLeave = prefs.getBoolean("auto_enter_pip_on_leave", true),
            backgroundAudioPlayback = prefs.getBoolean("background_audio_playback", false),
            preferredAudioLang = prefs.getString("pref_audio_lang", "chi").orEmpty().ifBlank { "chi" },
            preferredSubLang = prefs.getString("pref_sub_lang", "chi").orEmpty().ifBlank { "chi" },
            rememberSeriesTracks = prefs.getBoolean("remember_series_tracks", true),
            enableExternalSubtitles = prefs.getBoolean("enable_ext_subs", true),
            enableEmbeddedSubtitles = prefs.getBoolean("enable_emb_subs", true),
            subFontScale = prefs.getFloat("sub_font_scale", 1.0f).coerceIn(0.6f, 1.8f),
            fitBitmapSubs = prefs.getBoolean("fit_bitmap_subs", true),
            assRenderMode = enumOrDefault(prefs.getString("ass_render_mode", null), AssRenderMode.CANVAS),
            subAssOverride = prefs.getBoolean("sub_ass_override", false),
            subTextColorHex = prefs.getString("sub_text_color", "#FFFFFF").orEmpty().ifBlank { "#FFFFFF" },
            subBgColorHex = prefs.getString("sub_bg_color", "#00000000").orEmpty().ifBlank { "#00000000" },
            subBorderSize = prefs.getFloat("sub_border_size", 2.0f).coerceIn(0f, 6f),
            subOpacity = prefs.getFloat("sub_opacity", 1.0f).coerceIn(0.2f, 1.0f),
            subBottomMargin = prefs.getInt("sub_bottom_margin", 24).coerceIn(0, 120),
            subTopMargin = prefs.getInt("sub_top_margin", 16).coerceIn(0, 100),
            subAvoidControls = if (prefs.getBoolean("sub_avoid_controls_v2_migrated", false)) prefs.getBoolean("sub_avoid_controls", false) else { prefs.edit().putBoolean("sub_avoid_controls", false).putBoolean("sub_avoid_controls_v2_migrated", true).apply(); false },
            subdlApiKey = prefs.getString("subdl_api_key", "").orEmpty(),
            openSubtitlesApiKey = prefs.getString("opensub_api_key", "").orEmpty(),
            assrtApiToken = prefs.getString("assrt_api_token", "").orEmpty(),
            imageCacheLimitMb = prefs.getInt("image_cache_limit_mb", 250).coerceIn(100, 500),
            skipSegmentsEnabled = prefs.getBoolean("skip_segments_enabled", true),
            skipBehavior = enumOrDefault(prefs.getString("skip_behavior", null), SkipBehavior.SHOW_BUTTON),
            todbBaseUrl = prefs.getString("todb_base_url", "https://playback.theotherdb.org").orEmpty(),
            enableTodbFallback = prefs.getBoolean("enable_todb_fallback", true),
            enableTheIntroDbFallback = prefs.getBoolean("enable_theintrodb_fallback", true),
            autoPlayNextEpisode = prefs.getBoolean("auto_play_next", true),
            longPressSpeed = prefs.getFloat("long_press_speed", 2.0f).coerceIn(1.5f, 4.0f),
            danmakuEnabled = prefs.getBoolean("danmaku_enabled", false),
            danmakuOpacity = prefs.getFloat("danmaku_opacity", 0.85f).coerceIn(0.2f, 1.0f),
            danmakuFontScale = prefs.getFloat("danmaku_font", 1.0f).coerceIn(10f / 14, 36f / 14),
            danmakuAreaRatio = prefs.getFloat("danmaku_area_ratio", 0f),
            danmakuArea = enumOrDefault(prefs.getString("danmaku_area", null), DanmakuArea.TOP_THIRD),
            danmakuSpeed = prefs.getFloat("danmaku_speed", 1.0f).coerceIn(0.5f, 2.0f),
            danmakuApiUrl = prefs.getString("danmaku_api", "").orEmpty(),
            danmakuSources = run {
                val saved = DanmakuSource.listFromJson(prefs.getString("danmaku_sources", null))
                if (saved.isNotEmpty()) saved else {
                    val legacy = prefs.getString("danmaku_api", "").orEmpty().trim()
                    if (legacy.isNotBlank()) listOf(DanmakuSource(id = "legacy-default", name = "默认弹幕源", url = legacy, enabled = true))
                    else emptyList()
                }
            },
            danmakuTimeOffsetSec = prefs.getFloat("danmaku_time_offset", 0.0f).coerceIn(-30f, 30f),
            danmakuMaxScrollLines = prefs.getInt("danmaku_max_scroll", 8).coerceIn(1, 20),
            danmakuMaxTopLines = prefs.getInt("danmaku_max_top", 4).coerceIn(1, 10),
            danmakuMaxBottomLines = prefs.getInt("danmaku_max_bottom", 4).coerceIn(1, 10),
            danmakuShowScroll = prefs.getBoolean("danmaku_show_scroll", true),
            danmakuShowTop = prefs.getBoolean("danmaku_show_top", true),
            danmakuShowBottom = prefs.getBoolean("danmaku_show_bottom", true),
            danmakuShowColor = prefs.getBoolean("danmaku_show_color", true),
            danmakuBold = prefs.getBoolean("danmaku_bold", false),
            danmakuStrokeWidth = prefs.getFloat("danmaku_stroke_w", 1.5f).coerceIn(0f, 4f),
            danmakuShadowEnabled = prefs.getBoolean("danmaku_shadow", true),
            danmakuLineSpacing = prefs.getFloat("danmaku_line_spacing", 4.0f).coerceIn(0f, 16f),
            danmakuMergeDuplicates = prefs.getBoolean("danmaku_merge_dup", true),
            danmakuPreventOverlap = prefs.getBoolean("danmaku_prevent_overlap", true),
            danmakuAllowInLetterbox = prefs.getBoolean("danmaku_allow_letterbox", true),
            danmakuShowHeatmap = prefs.getBoolean("danmaku_show_heatmap", true),
            danmakuBlockKeywords = prefs.getString("danmaku_block_kw", "").orEmpty(),
            danmakuConvertToSimplified = prefs.getBoolean("danmaku_convert_simp", true),
            mdbListApiKey = prefs.getString("mdb_list_key", "").orEmpty(),
            tmdbApiKey = prefs.getString("tmdb_api_key", "").orEmpty(),
            tmdbApiBaseUrl = prefs.getString("tmdb_api_base_url", "").orEmpty()
        )
    }

    private fun save(s: PrismSettings) {
        prefs.edit()
            .putString("theme_mode", s.themeMode.name)
            .putString("visual_style", s.visualStyle.name)
            .putBoolean("poster_diffusion", s.enablePosterDiffusion)
            .putInt("glassLight", s.glassLight)
            .putInt("ambientBlur", s.ambientBlur)
            .putInt("ambientFade", s.ambientFade)
            .putInt("ambientMode", s.ambientMode)
            .putInt("glassBlur", s.glassBlur)
            .putInt("controlBlur", s.controlBlur)
            .putInt("glassLens", s.glassLens)
            .putBoolean("enable_liquid_glass", s.enableLiquidGlass)
            .putBoolean("auto_collapse_dock", s.autoCollapseDockOnScroll)
            .putBoolean("show_search_orb", s.showSearchOrb)
            .putString("tablet_layout", s.tabletMode.name)
            .putBoolean("enable_list_overscroll", s.enableListOverscroll)
            .putInt("transition_duration_ms", s.transitionDurationMs.coerceIn(240, 650))
            .putString("hero_style", s.heroStyle.name)
            .putInt("poster_columns", s.posterColumns.coerceIn(2, 4))
            .putBoolean("show_rating_badge", s.showRatingBadge)
            .putBoolean("show_home_hero", s.showHomeHero)
            .putBoolean("home_continue", s.showHomeContinueWatching)
            .putBoolean("play_home_continue_on_tap", s.playHomeContinueOnTap)
            .putBoolean("home_shelves", s.showHomeCategoryShelves)
            .putBoolean("home_capabilities", s.showHomeCapabilities)
            .putBoolean("hide_full_domain", s.hideFullServerDomain)
            .putString("badge_pack_style", s.badgePackStyle.name)
            .putString("active_badge_pack_id", s.activeBadgePackId)
            .putBoolean("enable_media_badges", s.enableMediaBadges)
            .putBoolean("show_badges_in_player", s.showBadgesInPlayer)
            .putBoolean("show_badges_in_resource_cards", s.showBadgesInResourceCards)
            .putBoolean("show_ratings", s.showRatingsBar)
            .putBoolean("show_douban", s.showDoubanRating)
            .putBoolean("show_agg", s.showServerAggregation)
            .putBoolean("detail_cast", s.showDetailCast)
            .putBoolean("show_episode_synopsis", s.showEpisodeSynopsis)
            .putBoolean("detail_genres", s.showDetailGenres)
            .putBoolean("detail_artworks", s.showDetailArtworks)
            .putBoolean("detail_similar", s.showDetailSimilar)
            .putBoolean("detail_links", s.showDetailExternalLinks)
            .putBoolean("detail_file_info", s.showDetailFileInfo)
            .putString("source_select_strategy", s.sourceSelectStrategy.name)
            .putString("preferred_server_id", s.preferredServerId)
            .putString("version_sort_prefs", JSONObject().apply { s.versionSortPrefs.forEach { (k, v) -> put(k, v) } }.toString())
            .putString("default_engine", s.defaultEngine.name)
            .putString("engine_preference", s.enginePreference.name)
            .putString("mpv_hwdec_mode", s.mpvHwdecMode.name)
            .putString("mpv_device_compat_rules", compatRulesToJson(s.mpvDeviceCompatRules))
            .putString("dolby_output_policy", s.dolbyOutputPolicy.name)
            .putString("exo_dv_tone_map_mode", s.exoDvToneMapMode.name)
            .putBoolean("p5_fast", s.p5Fast)
            .putBoolean("mpv_prefer_hdr_base", s.mpvPreferHdrBase)
            .putString("tone_mapping_algo", s.toneMappingAlgorithm.name)
            .putString("mpv_super_res_mode", s.mpvSuperResMode.name)
            .putString("mpv_interpolation_mode", s.mpvInterpolationMode.name)
            .putBoolean("default_hud", s.defaultShowHud)
            .putBoolean("diagnostic_logging_enabled", s.diagnosticLoggingEnabled)
            .putBoolean("audio_stereo", s.audioDownmixStereo)
            .putInt("buffer_size_mb", s.bufferSizeMb.coerceIn(32, 512))
            .putInt("max_buffer_duration_sec", s.maxBufferDurationSec.coerceIn(10, 180))
            .putBoolean("disk_cache_enabled", s.diskCacheEnabled)
            .putBoolean("disk_cache_wifi_only", s.diskCacheWifiOnly)
            .putInt("disk_cache_max_mb", s.diskCacheMaxMb.coerceIn(128, 2048))
            .putBoolean("instant_start_enabled", s.instantStartEnabled)
            .putString("resume_seek_mode", s.resumeSeekMode.name)
            .putInt("seek_step_sec", s.seekStepSeconds.coerceIn(5, 60))
            .putString("tapLeft", s.tapLeft.name)
            .putString("tapRight", s.tapRight.name)
            .putString("holdLeft", s.holdLeft.name)
            .putString("holdRight", s.holdRight.name)
            .putBoolean("swipeLevels", s.swipeLevels)
            .putBoolean("swipeSeek", s.swipeSeek)
            .putBoolean("holdSlide", s.holdSlide)
            .putFloat("slowSpeed", s.slowSpeed)
            .putString("introBase", s.introBase)
            .putBoolean("double_tap_seek", s.doubleTapSeek)
            .putInt("seek_fwd_sec", s.seekForwardSeconds.coerceIn(5, 60))
            .putInt("seek_bwd_sec", s.seekBackwardSeconds.coerceIn(5, 60))
            .putString("player_orientation", s.playerOrientation.name)
            .putInt("auto_play_next_limit", s.autoPlayNextLimit.coerceIn(0, 20))
            .putString("iso_play_mode", s.isoPlayMode.name)
            .putBoolean("auto_enter_pip_on_leave", s.autoEnterPipOnLeave)
            .putBoolean("background_audio_playback", s.backgroundAudioPlayback)
            .putString("pref_audio_lang", s.preferredAudioLang)
            .putString("pref_sub_lang", s.preferredSubLang)
            .putBoolean("remember_series_tracks", s.rememberSeriesTracks)
            .putBoolean("enable_ext_subs", s.enableExternalSubtitles)
            .putBoolean("enable_emb_subs", s.enableEmbeddedSubtitles)
            .putFloat("sub_font_scale", s.subFontScale.coerceIn(0.6f, 1.8f))
            .putBoolean("fit_bitmap_subs", s.fitBitmapSubs)
            .putString("ass_render_mode", s.assRenderMode.name)
            .putBoolean("sub_ass_override", s.subAssOverride)
            .putString("sub_text_color", s.subTextColorHex)
            .putString("sub_bg_color", s.subBgColorHex)
            .putFloat("sub_border_size", s.subBorderSize.coerceIn(0f, 6f))
            .putFloat("sub_opacity", s.subOpacity.coerceIn(0.2f, 1.0f))
            .putInt("sub_bottom_margin", s.subBottomMargin.coerceIn(0, 120))
            .putInt("sub_top_margin", s.subTopMargin.coerceIn(0, 100))
            .putBoolean("sub_avoid_controls", s.subAvoidControls)
            .putString("subdl_api_key", s.subdlApiKey)
            .putString("opensub_api_key", s.openSubtitlesApiKey)
            .putString("assrt_api_token", s.assrtApiToken)
            .putInt("image_cache_limit_mb", s.imageCacheLimitMb.coerceIn(100, 500))
            .putBoolean("skip_segments_enabled", s.skipSegmentsEnabled)
            .putString("skip_behavior", s.skipBehavior.name)
            .putString("todb_base_url", s.todbBaseUrl)
            .putBoolean("enable_todb_fallback", s.enableTodbFallback)
            .putBoolean("enable_theintrodb_fallback", s.enableTheIntroDbFallback)
            .putBoolean("auto_play_next", s.autoPlayNextEpisode)
            .putFloat("long_press_speed", s.longPressSpeed)
            .putBoolean("danmaku_enabled", s.danmakuEnabled)
            .putFloat("danmaku_opacity", s.danmakuOpacity)
            .putFloat("danmaku_area_ratio", s.danmakuAreaRatio)
            .putFloat("danmaku_font", s.danmakuFontScale)
            .putString("danmaku_area", s.danmakuArea.name)
            .putFloat("danmaku_speed", s.danmakuSpeed)
            .putString("danmaku_api", s.danmakuApiUrl)
            .putString("danmaku_sources", DanmakuSource.listToJson(s.danmakuSources))
            .putFloat("danmaku_time_offset", s.danmakuTimeOffsetSec.coerceIn(-30f, 30f))
            .putInt("danmaku_max_scroll", s.danmakuMaxScrollLines.coerceIn(1, 20))
            .putInt("danmaku_max_top", s.danmakuMaxTopLines.coerceIn(1, 10))
            .putInt("danmaku_max_bottom", s.danmakuMaxBottomLines.coerceIn(1, 10))
            .putBoolean("danmaku_show_scroll", s.danmakuShowScroll)
            .putBoolean("danmaku_show_top", s.danmakuShowTop)
            .putBoolean("danmaku_show_bottom", s.danmakuShowBottom)
            .putBoolean("danmaku_show_color", s.danmakuShowColor)
            .putBoolean("danmaku_bold", s.danmakuBold)
            .putFloat("danmaku_stroke_w", s.danmakuStrokeWidth.coerceIn(0f, 4f))
            .putBoolean("danmaku_shadow", s.danmakuShadowEnabled)
            .putFloat("danmaku_line_spacing", s.danmakuLineSpacing.coerceIn(0f, 16f))
            .putBoolean("danmaku_merge_dup", s.danmakuMergeDuplicates)
            .putBoolean("danmaku_prevent_overlap", s.danmakuPreventOverlap)
            .putBoolean("danmaku_allow_letterbox", s.danmakuAllowInLetterbox)
            .putBoolean("danmaku_show_heatmap", s.danmakuShowHeatmap)
            .putString("danmaku_block_kw", s.danmakuBlockKeywords)
            .putBoolean("danmaku_convert_simp", s.danmakuConvertToSimplified)
            .putString("mdb_list_key", s.mdbListApiKey)
            .putString("tmdb_api_key", s.tmdbApiKey)
            .putString("tmdb_api_base_url", s.tmdbApiBaseUrl)
            .putString("server_home_layouts", serverHomeLayoutsToJson(s.serverHomeLayouts))
            .apply()
    }

    private fun serverHomeLayoutsToJson(map: Map<String, ServerHomeLayoutPrefs>): String {
        val root = JSONObject()
        map.forEach { (serverId, layout) ->
            if (serverId.isNotBlank()) {
                val obj = JSONObject().apply {
                    put("showCarousel", layout.showCarousel)
                    put("hiddenModuleKeys", JSONArray().apply { layout.hiddenModuleKeys.forEach { put(it) } })
                    put("moduleOrder", JSONArray().apply { layout.moduleOrder.forEach { put(it) } })
                }
                root.put(serverId, obj)
            }
        }
        return root.toString()
    }

    private fun serverHomeLayoutsFromJson(raw: String?): Map<String, ServerHomeLayoutPrefs> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            buildMap {
                val keys = root.keys()
                while (keys.hasNext()) {
                    val serverId = keys.next()
                    val obj = root.optJSONObject(serverId) ?: continue
                    val showCarousel = obj.optBoolean("showCarousel", true)
                    val hiddenArr = obj.optJSONArray("hiddenModuleKeys")
                    val hidden = buildSet {
                        if (hiddenArr != null) {
                            for (i in 0 until hiddenArr.length()) {
                                val k = hiddenArr.optString(i).trim()
                                if (k.isNotBlank()) add(k)
                            }
                        }
                    }
                    val orderArr = obj.optJSONArray("moduleOrder")
                    val order = buildList {
                        if (orderArr != null) {
                            for (i in 0 until orderArr.length()) {
                                val k = orderArr.optString(i).trim()
                                if (k.isNotBlank() && k !in this) add(k)
                            }
                        }
                    }
                    put(serverId, ServerHomeLayoutPrefs(showCarousel = showCarousel, hiddenModuleKeys = hidden, moduleOrder = order))
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun compatRulesToJson(rules: List<DeviceCompatRecord>): String {
        val arr = JSONArray()
        rules.takeLast(32).forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("deviceKey", r.deviceKey)
                    put("codec", r.codec)
                    put("kind", r.kind.name)
                    put("reason", r.reason)
                    put("recordedAtMs", r.recordedAtMs)
                }
            )
        }
        return arr.toString()
    }

    private fun compatRulesFromJson(raw: String?): List<DeviceCompatRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val kind = runCatching { enumValueOf<CompatFailureKind>(o.optString("kind")) }.getOrNull() ?: continue
                    val deviceKey = o.optString("deviceKey").trim()
                    if (deviceKey.isEmpty()) continue
                    add(
                        DeviceCompatRecord(
                            deviceKey = deviceKey,
                            codec = o.optString("codec", "*").ifBlank { "*" },
                            kind = kind,
                            reason = o.optString("reason", ""),
                            recordedAtMs = o.optLong("recordedAtMs", 0L)
                        )
                    )
                }
            }.takeLast(32)
        }.getOrDefault(emptyList())
    }

    private fun parseMpvSuperResMode(name: String?, fallback: MpvSuperResMode): MpvSuperResMode = when (name) {
        "ANIME4K_HQ" -> MpvSuperResMode.ANIME4K_MODE_A
        "CAS", "FSR" -> MpvSuperResMode.OFF
        else -> enumOrDefault(name, fallback)
    }

    private fun parseMpvInterpolationMode(name: String?, fallback: MpvInterpolationMode): MpvInterpolationMode = when (name) {
        "SMOOTH", "FLUID", "CINEMA" -> MpvInterpolationMode.SYNC_ONLY
        else -> enumOrDefault(name, fallback)
    }

    private fun hwdecOrDefault(name: String?, fallback: HwdecMode): HwdecMode {
        if (name.isNullOrBlank()) return fallback
        if (name == "AUTO_SAFE") return HwdecMode.MEDIACODEC_DIRECT
        return runCatching { enumValueOf<HwdecMode>(name) }.getOrDefault(fallback)
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, fallback: T): T {
        if (name.isNullOrBlank()) return fallback
        return runCatching { enumValueOf<T>(name) }.getOrDefault(fallback)
    }
}

package com.prism.player.core.player

import java.nio.ByteBuffer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.tanh

/**
 * Pure Kotlin kernel policy & math helpers (ZERO android.* / androidx.* / org.json.* imports)
 * so RangeProbe.ps1 can compile and unit-test the exact production logic directly with kotlinc.
 */

enum class DvProfile {
    NONE,
    PROFILE_5,
    PROFILE_7,
    PROFILE_8,
    OTHER_DV
}

enum class DvDecoderDecision {
    USE_DEFAULT,
    NATIVE_DV_ONLY,
    NATIVE_DV_THEN_HEVC_BASE,
    HEVC_BASE_ONLY,
    REJECT_UNSUPPORTED_P5
}

object DolbyVisionPolicyLogic {
    // A profile 8 codec suffix gives the level, not the base-layer compatibility ID.
    // Preserve the base transfer, never relabel HLG or SDR as PQ.
    fun effectivePolicy(policy: DolbyOutputPolicy, profile: DvProfile): DolbyOutputPolicy =
        if (policy == DolbyOutputPolicy.HDR_BASE_FALLBACK &&
            profile != DvProfile.PROFILE_7 && profile != DvProfile.PROFILE_8
        ) DolbyOutputPolicy.AUTO else policy

    fun useMpvBase(enabled: Boolean, profile: Int?, p5Protected: Boolean): Boolean =
        enabled && !p5Protected && (profile == 7 || profile == 8)

    fun classifyDvFormat(sampleMimeType: String?, codecs: String?): DvProfile {
        val mime = sampleMimeType.orEmpty().lowercase(Locale.US)
        val c = codecs.orEmpty().lowercase(Locale.US).trim()
        val isDvMime = mime == "video/dolby-vision"
        val isP5 = c.startsWith("dvhe.05") || c.startsWith("dvh1.05") ||
            c.contains(".dvhe.05") || c.contains(",dvhe.05") ||
            c.contains(".dvh1.05") || c.contains(",dvh1.05")
        if (isP5) return DvProfile.PROFILE_5

        val isP7 = c.startsWith("dvhe.07") || c.startsWith("dvh1.07") ||
            c.contains(",dvhe.07") || c.contains(",dvh1.07")
        if (isP7) return DvProfile.PROFILE_7

        val isP8 = c.startsWith("dvhe.08") || c.startsWith("dvh1.08") ||
            c.contains(",dvhe.08") || c.contains(",dvh1.08")
        if (isP8) return DvProfile.PROFILE_8

        if (isDvMime || c.startsWith("dvhe.") || c.startsWith("dvh1.") || c.startsWith("dvav.")) {
            return DvProfile.OTHER_DV
        }
        return DvProfile.NONE
    }

    fun selectDecoderStrategy(
        profile: DvProfile,
        policy: DolbyOutputPolicy,
        hasSupportedNativeDv: Boolean,
        hasHwHevc: Boolean
    ): DvDecoderDecision = when (profile) {
        DvProfile.NONE -> DvDecoderDecision.USE_DEFAULT
        // DV Profile 5 uses proprietary IPT-PQ-c2 with NO HEVC/HDR10 base layer.
        // Never allow wrapping ordinary HEVC — prevents green/purple screen completely.
        DvProfile.PROFILE_5 -> when {
            hasSupportedNativeDv -> DvDecoderDecision.NATIVE_DV_ONLY
            else -> DvDecoderDecision.REJECT_UNSUPPORTED_P5
        }
        DvProfile.PROFILE_7, DvProfile.PROFILE_8, DvProfile.OTHER_DV -> when {
            effectivePolicy(policy, profile) == DolbyOutputPolicy.HDR_BASE_FALLBACK && hasHwHevc -> DvDecoderDecision.HEVC_BASE_ONLY
            hasSupportedNativeDv && hasHwHevc -> DvDecoderDecision.NATIVE_DV_THEN_HEVC_BASE
            hasSupportedNativeDv -> DvDecoderDecision.NATIVE_DV_ONLY
            hasHwHevc -> DvDecoderDecision.HEVC_BASE_ONLY
            else -> DvDecoderDecision.USE_DEFAULT
        }
    }
}

object AudioDownmixMath {
    const val ENC_PCM_16BIT = 2
    const val ENC_PCM_24BIT = 21
    const val ENC_PCM_32BIT = 22
    const val ENC_PCM_FLOAT = 4

    fun isSupportedEncoding(encoding: Int): Boolean =
        encoding == ENC_PCM_16BIT ||
            encoding == ENC_PCM_FLOAT ||
            encoding == ENC_PCM_24BIT ||
            encoding == ENC_PCM_32BIT

    fun bytesPerSample(encoding: Int): Int = when (encoding) {
        ENC_PCM_16BIT -> 2
        ENC_PCM_24BIT -> 3
        ENC_PCM_32BIT, ENC_PCM_FLOAT -> 4
        else -> 0
    }

    /**
     * Smooth soft-knee anti-clipping limiter: linear below 0.85, tanh knee up to ±1.0.
     * Prevents hard clipping and integer wrap-around even when all channels hit 0 dBFS.
     */
    fun softLimit(sample: Float): Float {
        val a = abs(sample)
        if (a <= 0.85f) return sample
        val knee = 0.85f + 0.15f * tanh(((a - 0.85f) / 0.15f).toDouble()).toFloat()
        val clamped = knee.coerceAtMost(1.0f)
        return if (sample < 0f) -clamped else clamped
    }

    /**
     * Channel-layout-aware ITU-R BS.775 stereo downmix returning (left, right) in [-1f, 1f].
     * Expected order follows Android/FFmpeg/Media3 standard PCM layouts:
     * 3ch: FL, FR, C
     * 4ch: FL, FR, BL, BR
     * 5ch: FL, FR, C, BL, BR
     * 6ch (5.1): FL, FR, C, LFE, BL, BR
     * 7ch (6.1): FL, FR, C, LFE, BC, SL, SR
     * 8ch (7.1): FL, FR, C, LFE, BL, BR, SL, SR
     */
    fun mixFrameToStereo(samples: FloatArray, channelCount: Int): Pair<Float, Float> {
        if (channelCount <= 0) return 0f to 0f
        if (channelCount == 1) {
            val m = softLimit(samples[0])
            return m to m
        }
        val fl = samples[0]
        val fr = samples[1]
        if (channelCount == 2) return softLimit(fl) to softLimit(fr)

        var left = fl
        var right = fr
        when (channelCount) {
            3 -> {
                val c = samples[2] * 0.7071f
                left = (fl + c) * 0.5858f
                right = (fr + c) * 0.5858f
            }
            4 -> {
                val bl = samples[2] * 0.7071f
                val br = samples[3] * 0.7071f
                left = (fl + bl) * 0.5858f
                right = (fr + br) * 0.5858f
            }
            5 -> {
                val c = samples[2] * 0.7071f
                val bl = samples[3] * 0.7071f
                val br = samples[4] * 0.7071f
                left = (fl + c + bl) * 0.4142f
                right = (fr + c + br) * 0.4142f
            }
            6 -> {
                val c = samples[2] * 0.7071f
                val lfe = samples[3] * 0.30f
                val bl = samples[4] * 0.7071f
                val br = samples[5] * 0.7071f
                left = (fl + c + lfe + bl) * 0.368f
                right = (fr + c + lfe + br) * 0.368f
            }
            7 -> {
                val c = samples[2] * 0.7071f
                val lfe = samples[3] * 0.30f
                val bc = samples[4] * 0.5f
                val sl = samples[5] * 0.5f
                val sr = samples[6] * 0.5f
                left = (fl + c + lfe + bc + sl) * 0.33f
                right = (fr + c + lfe + bc + sr) * 0.33f
            }
            8 -> {
                val c = samples[2] * 0.7071f
                val lfe = samples[3] * 0.30f
                val bl = samples[4] * 0.5f
                val br = samples[5] * 0.5f
                val sl = samples[6] * 0.5f
                val sr = samples[7] * 0.5f
                left = (fl + c + lfe + bl + sl) * 0.33f
                right = (fr + c + lfe + br + sr) * 0.33f
            }
            else -> {
                val c = samples[2] * 0.7071f
                val lfe = samples[3] * 0.25f
                left = fl + c + lfe
                right = fr + c + lfe
                for (i in 4 until channelCount) {
                    if (i % 2 == 0) left += samples[i] * 0.5f else right += samples[i] * 0.5f
                }
                val norm = 1.0f / (1.9571f + ((channelCount - 4) * 0.25f))
                left *= norm
                right *= norm
            }
        }
        return softLimit(left) to softLimit(right)
    }

    fun downmixBuffer(
        inputBuffer: ByteBuffer,
        outputBuffer: ByteBuffer,
        channelCount: Int,
        encoding: Int,
        frameCount: Int,
        scratch: FloatArray
    ) {
        for (i in 0 until frameCount) {
            for (ch in 0 until channelCount) {
                scratch[ch] = readNormalizedSample(inputBuffer, encoding)
            }
            val (l, r) = mixFrameToStereo(scratch, channelCount)
            writeNormalizedSample(outputBuffer, encoding, l)
            writeNormalizedSample(outputBuffer, encoding, r)
        }
    }

    private fun readNormalizedSample(buf: ByteBuffer, encoding: Int): Float = when (encoding) {
        ENC_PCM_16BIT -> buf.short.toFloat() / 32768.0f
        ENC_PCM_FLOAT -> {
            val v = buf.float
            if (v.isNaN() || v.isInfinite()) 0f else v
        }
        ENC_PCM_24BIT -> {
            // Little-endian signed 24-bit integer
            val b0 = buf.get().toInt() and 0xFF
            val b1 = buf.get().toInt() and 0xFF
            val b2 = buf.get().toInt()
            val v = b0 or (b1 shl 8) or (b2 shl 16)
            v.toFloat() / 8388608.0f
        }
        ENC_PCM_32BIT -> (buf.int.toDouble() / 2147483648.0).toFloat()
        else -> 0f
    }

    private fun writeNormalizedSample(buf: ByteBuffer, encoding: Int, value: Float) {
        val c = value.coerceIn(-1.0f, 1.0f)
        when (encoding) {
            ENC_PCM_16BIT -> {
                val s = (c * 32767.0f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                buf.putShort(s)
            }
            ENC_PCM_FLOAT -> buf.putFloat(c)
            ENC_PCM_24BIT -> {
                val v = (c * 8388607.0f).toInt().coerceIn(-8388608, 8388607)
                buf.put((v and 0xFF).toByte())
                buf.put(((v ushr 8) and 0xFF).toByte())
                buf.put(((v ushr 16) and 0xFF).toByte())
            }
            ENC_PCM_32BIT -> {
                val v = (c.toDouble() * 2147483647.0).toLong().coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
                buf.putInt(v)
            }
        }
    }
}

object SubtitleTimingAndLayoutMath {
    /**
     * Shifts TextRenderer positionUs for positive/negative subtitle delay.
     * Positive delayUs -> subtitles appear later (feed earlier positionUs to TextRenderer).
     * Negative delayUs -> subtitles appear earlier (feed later positionUs to TextRenderer).
     */
    fun shiftRendererPositionUs(positionUs: Long, streamOffsetUs: Long, delayUs: Long): Long {
        val shifted = positionUs - delayUs
        return shifted.coerceAtLeast(streamOffsetUs)
    }

    fun bottomMarginPxToSubPos(bottomMarginPx: Int): Int {
        val margin = bottomMarginPx.coerceIn(0, 120)
        return (100 - kotlin.math.round(margin * 50f / 120f).toInt()).coerceIn(50, 100)
    }

    fun subPosToBottomMarginPx(subPos: Int): Int {
        val pos = subPos.coerceIn(50, 100)
        return kotlin.math.round((100 - pos) * 120f / 50f).toInt().coerceIn(0, 120)
    }

    /**
     * Single source of truth for bottom subtitle inset (dp).
     * Never stacks subPos and bottomMarginPx together; defaults to bottomMarginPxToSubPos(bottomMarginPx)
     * when subPos is at the neutral sentinel (100), keeping SRT/PGS/16:9/2.39:1 baselines aligned.
     */
    fun computeBottomPaddingDp(
        subPos: Int,
        bottomMarginPx: Int,
        avoidControls: Boolean,
        showControls: Boolean,
        isScreenLocked: Boolean
    ): Float {
        val effectivePos = if (subPos in 50..99) subPos else bottomMarginPxToSubPos(bottomMarginPx)
        val normalized = (100 - effectivePos).coerceIn(0, 50)
        val baseDp = 12f + normalized * 2.4f
        val controlsAvoidDp = if (avoidControls && showControls && !isScreenLocked) 88f else 0f
        return (baseDp + controlsAvoidDp).coerceAtLeast(12f)
    }

    fun computeTopPaddingDp(
        topMarginPx: Int,
        avoidControls: Boolean,
        showControls: Boolean,
        isScreenLocked: Boolean
    ): Float {
        val marginDp = (topMarginPx.coerceIn(0, 100)) * 0.5f
        val controlsAvoidDp = if (avoidControls && showControls && !isScreenLocked) 68f else 12f
        return (marginDp + controlsAvoidDp).coerceAtLeast(8f)
    }
}

/**
 * Pure Kotlin cross-engine track matching for Audio / Subtitle tracks.
 * Enforces strict language boundaries so two identically titled tracks in different languages
 * (e.g., eng "Commentary" vs jpn "Commentary") never cross-match across Media3 and libmpv.
 */
object TrackMatchingLogic {
    fun subtitlePreferenceScore(preference: String, language: String, title: String): Int {
        val wanted = normalizeLanguage(preference)
        if (wanted.isEmpty() || preference == "off") return 0
        val lang = normalizeLanguage(language)
        val text = "$language $title".lowercase(Locale.ROOT).replace('_', '-')
        if (wanted == "zh") {
            if (listOf("简体", "簡體", "简中", "簡中", "zh-cn", "zh-hans", "chs", "simplified", "gb2312").any { it in text }) return 3
            if (listOf("繁体", "繁體", "繁中", "zh-tw", "zh-hant", "cht", "traditional").any { it in text }) return 1
            return if (lang == "zh" || "中文" in text || "chinese" in text || "中英" in text) 2 else 0
        }
        return if (lang == wanted || (wanted == "en" && ("english" in text || "英文" in text))) 2 else 0
    }

    data class TrackCandidate(
        val id: String,
        val title: String,
        val rawTitle: String = "",
        val language: String = "",
        val codec: String = "",
        val isOff: Boolean = false
    )

    private val DISPLAY_PREFIX_REGEX = Regex("""^\[外挂]\s*""")
    private val DISPLAY_CODEC_SUFFIX_REGEX = Regex("""\s*\([^()]*\)\s*$""")
    private val DISPLAY_LANG_SUFFIX_REGEX = Regex("""\s*\[[^\[\]]*]\s*$""")

    fun normalizeLanguage(raw: String): String {
        val cleaned = raw.trim().lowercase(Locale.US).replace('_', '-')
        if (cleaned.isEmpty() || cleaned == "und" || cleaned == "unknown" || cleaned == "auto") return ""
        val primary = cleaned.substringBefore('-')
        return when (primary) {
            "zh", "zho", "chi", "cmn", "yue" -> "zh"
            "en", "eng" -> "en"
            "ja", "jpn" -> "ja"
            "ko", "kor" -> "ko"
            "fr", "fra", "fre" -> "fr"
            "de", "deu", "ger" -> "de"
            "es", "spa" -> "es"
            "ru", "rus" -> "ru"
            "it", "ita" -> "it"
            "pt", "por" -> "pt"
            "ar", "ara" -> "ar"
            "hi", "hin" -> "hi"
            "th", "tha" -> "th"
            "vi", "vie" -> "vi"
            else -> primary
        }
    }

    fun normalizeCodec(raw: String): String {
        val c = raw.trim().lowercase(Locale.US)
        if (c.isEmpty()) return ""
        return when {
            c.contains("eac3") || c.contains("ec-3") || c.contains("e-ac-3") -> "eac3"
            c.contains("truehd") || c.contains("true-hd") || c.contains("mlp") -> "truehd"
            c.contains("ac3") || c.contains("ac-3") -> "ac3"
            c.contains("dts") || c.contains("dca") -> "dts"
            c.contains("mp4a") || c == "aac" || c.endsWith("/aac") -> "aac"
            c.contains("flac") -> "flac"
            c.contains("opus") -> "opus"
            c.contains("vorbis") -> "vorbis"
            c.contains("alac") -> "alac"
            c.contains("ssa") || c.contains("ass") -> "ass"
            c.contains("subrip") || c == "srt" || c.endsWith("/srt") -> "srt"
            c.contains("pgs") -> "pgs"
            c.contains("vtt") -> "vtt"
            c.contains("dvd_subtitle") || c.contains("vobsub") -> "vobsub"
            c.contains("dvbsub") || c.contains("dvb_subtitle") -> "dvbsub"
            else -> c.substringAfter('/').trim()
        }
    }

    fun normalizeTitle(rawTitle: String, displayTitle: String = ""): String {
        val direct = rawTitle.trim()
        val base = if (direct.isNotEmpty()) {
            direct
        } else {
            displayTitle.trim()
                .replace(DISPLAY_PREFIX_REGEX, "")
                .replace(DISPLAY_CODEC_SUFFIX_REGEX, "")
                .replace(DISPLAY_LANG_SUFFIX_REGEX, "")
                .trim()
        }
        return base.lowercase(Locale.US).replace(Regex("""\s+"""), " ")
    }

    fun matchTrack(
        candidates: List<TrackCandidate>,
        targetLang: String,
        targetRawTitle: String,
        targetCodec: String,
        targetDisplayTitle: String = ""
    ): TrackCandidate? {
        val options = candidates.filterNot { it.isOff }
        if (options.isEmpty()) return null

        val normTargetLang = normalizeLanguage(targetLang)
        val normTargetTitle = normalizeTitle(targetRawTitle, targetDisplayTitle)
        val normTargetCodec = normalizeCodec(targetCodec)

        if (normTargetLang.isNotEmpty()) {
            // Strict language boundary: reject any candidate explicitly tagged with a different language.
            val sameLang = options.filter { normalizeLanguage(it.language) == normTargetLang }
            if (sameLang.isEmpty()) return null

            if (normTargetTitle.isNotEmpty()) {
                val titleMatches = sameLang.filter {
                    normalizeTitle(it.rawTitle, it.title) == normTargetTitle
                }
                if (titleMatches.size == 1) return titleMatches[0]
                if (titleMatches.size > 1 && normTargetCodec.isNotEmpty()) {
                    titleMatches.singleOrNull { normalizeCodec(it.codec) == normTargetCodec }?.let { return it }
                }
                if (titleMatches.isNotEmpty()) return null
            }

            if (normTargetCodec.isNotEmpty()) {
                sameLang.singleOrNull { normalizeCodec(it.codec) == normTargetCodec }?.let { return it }
            }

            return sameLang.singleOrNull()
        }

        // Target language unknown ("und"/empty): never guess across multiple unlabeled tracks blindly.
        if (normTargetTitle.isNotEmpty()) {
            val titleMatches = options.filter {
                normalizeTitle(it.rawTitle, it.title) == normTargetTitle
            }
            if (normTargetCodec.isNotEmpty()) {
                titleMatches.singleOrNull { normalizeCodec(it.codec) == normTargetCodec }?.let { return it }
            }
            if (titleMatches.size == 1) return titleMatches[0]
        }
        return null
    }
}

object DvToneMapLogic {
    fun targetNits(mode: ExoDvToneMapMode, sceneAvgNits: Float, sceneMaxNits: Float): Float =
        if (mode == ExoDvToneMapMode.BT2446A) 203f else computeAdaptiveTargetNits(sceneAvgNits, sceneMaxNits)

    fun computeAdaptiveTargetNits(sceneAvgNits: Float, sceneMaxNits: Float): Float {
        val raw = if (sceneAvgNits > 0f) {
            val t = ((sceneAvgNits - 10f) / 90f).coerceIn(0f, 1f)
            115f + 60f * t
        } else {
            if (sceneMaxNits in 1f..400f) 120f else 130f
        }
        return (kotlin.math.round(raw / 5f) * 5f).coerceIn(115f, 175f)
    }

    fun mapToneModeForGpu(mode: ExoDvToneMapMode): Int = when (mode) {
        ExoDvToneMapMode.BT2446A -> 1
        ExoDvToneMapMode.BT2390_ADAPTIVE -> 0
    }
}

object CalendarScheduleLogic {
    /**
     * Never trust an Episode item's providerIds.tmdbId as a /tv/{id} series ID.
     * Only accept entryTmdbId when entryType is "Series"; otherwise use fetchedSeriesTmdbId.
     */
    fun resolveSeriesTmdbId(
        entryType: String,
        entryTmdbId: String?,
        fetchedSeriesTmdbId: String?
    ): Int? {
        if (entryType.equals("Series", ignoreCase = true)) {
            entryTmdbId?.trim()?.toIntOrNull()?.takeIf { it > 0 }?.let { return it }
        }
        return fetchedSeriesTmdbId?.trim()?.toIntOrNull()?.takeIf { it > 0 }
    }

    /**
     * Picks the earliest scheduled episode with airDate >= todayIso.
     * Input tuple: (seasonNumber, episodeNumber, airDateISO).
     */
    fun pickNextAirDateLabel(
        scheduledEpisodes: List<Triple<Int, Int, String>>,
        todayIso: String
    ): Triple<Int, Int, String>? =
        scheduledEpisodes
            .filter { it.third.length >= 10 && it.third.take(10) >= todayIso }
            .minWithOrNull(compareBy({ it.third.take(10) }, { it.first }, { it.second }))

    /**
     * Ordered TMDB API host candidates: optional normalized custom mirror/proxy first,
     * followed by official alternate domain api.tmdb.org (better direct reachability in China),
     * then api.themoviedb.org as fallback.
     */
    fun tmdbHostCandidates(customBaseUrl: String? = null): List<String> {
        val raw = customBaseUrl?.trim().orEmpty()
        val normalizedCustom = if (raw.isNotBlank()) {
            var s = if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
                raw
            } else {
                "https://$raw"
            }
            s = s.trimEnd('/')
            if (s.endsWith("/3", ignoreCase = true)) {
                s = s.dropLast(2).trimEnd('/')
            }
            s.takeIf { it.length > 8 && it.contains('.') }
        } else null
        return buildList {
            if (normalizedCustom != null) add(normalizedCustom)
            add("https://api.tmdb.org")
            add("https://api.themoviedb.org")
        }.distinct()
    }

    /**
     * Returns true when a series is ended/canceled and has no scheduled future episode.
     */
    fun isSeriesEnded(status: String?, hasFutureEpisode: Boolean = false): Boolean {
        if (hasFutureEpisode) return false
        val norm = status?.trim()?.lowercase(Locale.US).orEmpty()
        return norm in setOf("ended", "canceled", "cancelled", "已完结", "已取消")
    }

    /**
     * Rolling two-month calendar window centered on today (inclusive epoch days).
     */
    fun rollingCalendarWindow(
        todayEpochDay: Long,
        daysBefore: Long = 30L,
        daysAfter: Long = 30L
    ): Pair<Long, Long> = (todayEpochDay - daysBefore) to (todayEpochDay + daysAfter)

    /**
     * Builds a concise, human-readable label for a media version card instead of raw file names.
     */
    fun formatCompactVersionLabel(
        resolution: String?,
        hdr: String?,
        codec: String?,
        fps: String?,
        isIso: Boolean,
        fallbackName: String? = null
    ): String {
        val tokens = buildList {
            if (isIso) {
                add("BD-ISO")
            }
            resolution?.trim()?.takeIf { it.isNotBlank() }?.let { res ->
                if (!(isIso && res.equals("BD-ISO", ignoreCase = true))) add(res)
            }
            hdr?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
            codec?.trim()?.takeIf { it.isNotBlank() }?.let { rawCodec ->
                val norm = when (rawCodec.uppercase(Locale.US)) {
                    "H265", "H.265", "X265" -> "HEVC"
                    "H264", "H.264", "X264" -> "AVC"
                    else -> rawCodec.uppercase(Locale.US)
                }
                add(norm)
            }
            val fpsNum = fps?.let { Regex("[0-9]+(?:\\.[0-9]+)?").find(it)?.value?.toDoubleOrNull() }
            if (fpsNum != null && fpsNum >= 48.0) {
                add("${kotlin.math.round(fpsNum).toInt()}FPS")
            }
        }.distinct()
        if (tokens.isNotEmpty()) return tokens.joinToString(" · ")
        val cleaned = fallbackName?.trim().orEmpty()
            .replace(Regex("https?://\\S+", RegexOption.IGNORE_CASE), "")
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringBefore('?')
            .trim()
        return cleaned.ifBlank { "默认版本" }
    }

    /**
     * Merges 1 or more (seasonNumber, episodeNumber) entries airing on the same day
     * for the same series into a concise display label.
     */
    fun formatEpisodeRangeSummary(episodes: List<Pair<Int?, Int?>>): String {
        if (episodes.isEmpty()) return ""
        if (episodes.size == 1) {
            val (s, e) = episodes.first()
            return listOfNotNull(s?.let { "第 $it 季" }, e?.let { "第 $it 集" }).joinToString(" · ")
                .ifBlank { "更新 1 集" }
        }
        val seasons = episodes.map { it.first }.distinct()
        val numbers = episodes.mapNotNull { it.second }.distinct().sorted()
        if (seasons.size == 1 && numbers.size == episodes.size) {
            val seasonPrefix = seasons.first()?.let { "第 $it 季 · " }.orEmpty()
            val isConsecutive = numbers.last() - numbers.first() == numbers.size - 1
            return when {
                isConsecutive -> "${seasonPrefix}第 ${numbers.first()}–${numbers.last()} 集（共 ${episodes.size} 集）"
                numbers.size <= 3 -> "${seasonPrefix}第 ${numbers.joinToString("、")} 集（共 ${episodes.size} 集）"
                else -> "${seasonPrefix}更新 ${episodes.size} 集"
            }
        }
        return "当日更新 ${episodes.size} 集"
    }
}

object VersionSortLinkLogic {
    fun prefsFromStrategy(strategyName: String, preferredServerId: String): Map<String, String> = when (strategyName) {
        "HIGHEST_RESOLUTION" -> mapOf("画质" to "最高")
        "HIGHEST_BITRATE" -> mapOf("码率" to "最高")
        "LOWEST_BITRATE" -> mapOf("码率" to "最低")
        "PREFER_DV_HDR" -> mapOf("动态范围" to "杜比视界")
        "PREFERRED_SERVER" -> if (preferredServerId.isNotBlank()) mapOf("服务器" to preferredServerId) else emptyMap()
        else -> emptyMap()
    }

    fun strategyNameFromPrefs(
        prefs: Map<String, String>,
        currentPreferredServerId: String
    ): Pair<String, String> {
        val srv = prefs["服务器"]?.takeIf { it.isNotBlank() }
        if (srv != null) return "PREFERRED_SERVER" to srv
        if (prefs["动态范围"] in setOf("杜比视界", "HDR")) return "PREFER_DV_HDR" to currentPreferredServerId
        if (prefs["画质"] == "最高") return "HIGHEST_RESOLUTION" to currentPreferredServerId
        if (prefs["码率"] == "最高") return "HIGHEST_BITRATE" to currentPreferredServerId
        if (prefs["码率"] == "最低") return "LOWEST_BITRATE" to currentPreferredServerId
        if (prefs.isEmpty()) return "NONE" to currentPreferredServerId
        return "HIGHEST_RESOLUTION" to currentPreferredServerId
    }
}

data class SoftDecodeTier(
    val active: Boolean,
    val highLoad: Boolean,
    val threads: Int,
    val skipLoopFilter: String,
    val framedrop: String,
    val skipFrame: String,
    val skipIdct: String
)

object BdavStreamMath {
    const val BDAV_PACKET_SIZE = 192
    const val TS_PACKET_SIZE = 188
    const val BDAV_HEADER_SIZE = 4
    const val TS_SYNC_BYTE: Byte = 0x47

    fun isBdav192Header(probe: ByteArray): Boolean =
        probe.size >= 197 &&
            probe[4] == TS_SYNC_BYTE &&
            probe[196] == TS_SYNC_BYTE &&
            (probe.size < 389 || probe[388] == TS_SYNC_BYTE)

    fun tsTotalSize(m2tsTotalSize: Long): Long =
        if (m2tsTotalSize < BDAV_PACKET_SIZE) 0L else (m2tsTotalSize / BDAV_PACKET_SIZE) * TS_PACKET_SIZE

    data class BdavRangeMapping(
        val firstPkt: Long,
        val firstInPkt: Int,
        val lastPkt: Long,
        val lastInPkt: Int,
        val m2tsStart: Long,
        val m2tsLength: Long
    )

    fun mapTsRangeToM2ts(tsStart: Long, tsEnd: Long): BdavRangeMapping {
        val firstPkt = tsStart / TS_PACKET_SIZE
        val firstInPkt = (tsStart % TS_PACKET_SIZE).toInt()
        val lastPkt = tsEnd / TS_PACKET_SIZE
        val lastInPkt = (tsEnd % TS_PACKET_SIZE).toInt()
        return BdavRangeMapping(
            firstPkt = firstPkt,
            firstInPkt = firstInPkt,
            lastPkt = lastPkt,
            lastInPkt = lastInPkt,
            m2tsStart = firstPkt * BDAV_PACKET_SIZE,
            m2tsLength = (lastPkt - firstPkt + 1L) * BDAV_PACKET_SIZE
        )
    }

    class BdavStripTransform(private val mapping: BdavRangeMapping) {
        private var pktIdx: Long = mapping.firstPkt
        private var posInPkt: Int = 0
        var emittedBytes: Long = 0L
            private set
        val targetBytes: Long =
            (mapping.lastPkt - mapping.firstPkt) * TS_PACKET_SIZE +
                (mapping.lastInPkt - mapping.firstInPkt) + 1L

        fun process(input: ByteArray, offset: Int, length: Int, emit: (ByteArray, Int, Int) -> Unit) {
            var cur = offset
            val end = offset + length
            while (cur < end && emittedBytes < targetBytes) {
                if (posInPkt < BDAV_HEADER_SIZE) {
                    val skip = minOf(BDAV_HEADER_SIZE - posInPkt, end - cur)
                    posInPkt += skip
                    cur += skip
                    continue
                }
                val payloadAvail = minOf(BDAV_PACKET_SIZE - posInPkt, end - cur)
                val payloadStart = posInPkt - BDAV_HEADER_SIZE
                val payloadEnd = payloadStart + payloadAvail - 1

                val clipStart = if (pktIdx == mapping.firstPkt) mapping.firstInPkt else 0
                val clipEnd = if (pktIdx == mapping.lastPkt) mapping.lastInPkt else TS_PACKET_SIZE - 1
                val sliceStart = maxOf(payloadStart, clipStart)
                val sliceEnd = minOf(payloadEnd, clipEnd)
                if (sliceEnd >= sliceStart) {
                    val sliceLen = sliceEnd - sliceStart + 1
                    val sliceOff = cur + (sliceStart - payloadStart)
                    emit(input, sliceOff, sliceLen)
                    emittedBytes += sliceLen
                }

                posInPkt += payloadAvail
                cur += payloadAvail
                if (posInPkt >= BDAV_PACKET_SIZE) {
                    posInPkt = 0
                    pktIdx++
                }
            }
        }
    }
}

object MpvSoftDecodeBudget {
    fun resolve(
        isSoftwareDecode: Boolean,
        p5Fast: Boolean,
        width: Int,
        height: Int,
        containerFps: Double,
        speed: Float,
        cpuCores: Int
    ): SoftDecodeTier {
        // Give 4K 90Mbps HEVC up to 6 threads on 8-core big.LITTLE SoCs while keeping 2 cores free for VO/Audio/UI.
        val threads = cpuCores.coerceIn(4, 6)
        if (!isSoftwareDecode) {
            return SoftDecodeTier(
                active = false,
                highLoad = false,
                threads = threads,
                skipLoopFilter = "default",
                framedrop = "vo",
                skipFrame = "default",
                skipIdct = "default"
            )
        }
        // Always report highLoad = true for soft-decode so heavy VO/queue/scaling options apply BEFORE loadfile
        // (even when video-params/w is still 0 at open time). Never mutate skipLoopFilter/skipFrame dynamically
        // on speed gestures because libmpv rebuilds the video decoder chain and queues an in-cache seek.
        return SoftDecodeTier(
            active = true,
            highLoad = true,
            threads = threads,
            skipLoopFilter = if (p5Fast) "all" else "nonref",
            framedrop = "decoder+vo",
            skipFrame = "default",
            skipIdct = "default"
        )
    }
}

object BluRayPesSubstreamLogic {
    const val STREAM_TYPE_BD_TRUEHD_AC3 = 0x83
    const val STREAM_TYPE_BD_EAC3 = 0x84
    const val PES_EXTENDED_STREAM_ID = 0xFD
    const val SUBSTREAM_BD_AC3_CORE = 0x76
    const val SUBSTREAM_BD_TRUEHD_MLP = 0x72
    const val SUBSTREAM_BD_EAC3_CORE = 0x71

    /**
     * Parses PES_extension_field_2 -> stream_id_extension (ISO/IEC 13818-1 Table 2-21)
     * from a PES header starting at [offset]. Returns -1 if not an extended PES header or truncated.
     */
    fun extractPesStreamIdExtension(data: ByteArray, offset: Int, limit: Int): Int {
        if (offset < 0 || offset + 9 > limit) return -1
        if (data[offset] != 0.toByte() || data[offset + 1] != 0.toByte() || data[offset + 2] != 1.toByte()) return -1
        val streamId = data[offset + 3].toInt() and 0xFF
        if (streamId != PES_EXTENDED_STREAM_ID) return -1
        if (((data[offset + 6].toInt() and 0xFF) ushr 6) != 2) return -1

        val flags = data[offset + 7].toInt() and 0xFF
        val headerDataLen = data[offset + 8].toInt() and 0xFF
        val headerEnd = minOf(limit, offset + 9 + headerDataLen)
        var pos = offset + 9

        val ptsDtsFlags = (flags ushr 6) and 0x03
        if (ptsDtsFlags == 2) pos += 5
        else if (ptsDtsFlags == 3) pos += 10
        if ((flags and 0x20) != 0) pos += 6 // ESCR
        if ((flags and 0x10) != 0) pos += 3 // ES_rate
        if ((flags and 0x08) != 0) pos += 1 // DSM_trick_mode
        if ((flags and 0x04) != 0) pos += 1 // additional_copy_info
        if ((flags and 0x02) != 0) pos += 2 // PES_CRC
        if ((flags and 0x01) == 0 || pos >= headerEnd) return -1 // PES_extension_flag

        val extFlags = data[pos++].toInt() and 0xFF
        if ((extFlags and 0x80) != 0) pos += 16 // PES_private_data
        if ((extFlags and 0x40) != 0) { // pack_header_field
            if (pos >= headerEnd) return -1
            pos += 1 + (data[pos].toInt() and 0xFF)
        }
        if ((extFlags and 0x20) != 0) pos += 2 // program_packet_sequence_counter
        if ((extFlags and 0x10) != 0) pos += 2 // P-STD_buffer
        if ((extFlags and 0x01) == 0 || pos + 2 > headerEnd) return -1 // PES_extension_flag_2

        val ext2Len = data[pos++].toInt() and 0x7F
        if (ext2Len < 1 || pos >= headerEnd) return -1
        val extByte = data[pos].toInt() and 0xFF
        if ((extByte and 0x80) != 0) return -1
        return extByte and 0x7F
    }

    /**
     * Filters Blu-ray multiplexed extended PES substreams so Ac3Reader only receives AC-3 / E-AC-3 core
     * packets and never scans raw TrueHD MLP (0x72) bytes as false sync words.
     */
    fun shouldAcceptPesPacket(streamType: Int, data: ByteArray, offset: Int, limit: Int): Boolean {
        if (offset < 0 || offset + 4 > limit) return true
        if (data[offset] != 0.toByte() ||
            data[offset + 1] != 0.toByte() ||
            data[offset + 2] != 1.toByte() ||
            (data[offset + 3].toInt() and 0xFF) != PES_EXTENDED_STREAM_ID
        ) {
            return true
        }
        return when (streamType) {
            STREAM_TYPE_BD_TRUEHD_AC3 -> extractPesStreamIdExtension(data, offset, limit) == SUBSTREAM_BD_AC3_CORE
            STREAM_TYPE_BD_EAC3 -> extractPesStreamIdExtension(data, offset, limit) == SUBSTREAM_BD_EAC3_CORE
            else -> true
        }
    }
}

object BluRayPgsAssembler {
    const val STREAM_TYPE_BD_PGS = 0x90
    const val SECTION_TYPE_END = 0x80
    const val MAX_DISPLAY_SET_BYTES = 1024 * 1024
    const val TIME_UNSET = Long.MIN_VALUE

    class Assembler {
        private val pesBuf = java.io.ByteArrayOutputStream()
        private val displaySetBuf = java.io.ByteArrayOutputStream()
        private var displaySetTimeUs: Long = TIME_UNSET
        private var inPacket: Boolean = false

        fun reset() {
            pesBuf.reset()
            displaySetBuf.reset()
            displaySetTimeUs = TIME_UNSET
            inPacket = false
        }

        fun onPacketStarted(pesTimeUs: Long) {
            pesBuf.reset()
            inPacket = true
            if (displaySetBuf.size() == 0 && pesTimeUs != TIME_UNSET) {
                displaySetTimeUs = pesTimeUs
            }
        }

        fun appendPesBytes(data: ByteArray, offset: Int, length: Int) {
            if (!inPacket || length <= 0) return
            if (displaySetBuf.size() + pesBuf.size() + length > MAX_DISPLAY_SET_BYTES) {
                reset()
                return
            }
            pesBuf.write(data, offset, length)
        }

        fun onPacketFinished(): Pair<Long, ByteArray>? {
            if (!inPacket) return null
            inPacket = false
            if (pesBuf.size() == 0) return null
            val bytes = pesBuf.toByteArray()
            pesBuf.reset()

            var pos = 0
            var hasEndSegment = false
            while (pos + 3 <= bytes.size) {
                val segType = bytes[pos].toInt() and 0xFF
                val segLen = ((bytes[pos + 1].toInt() and 0xFF) shl 8) or (bytes[pos + 2].toInt() and 0xFF)
                val nextPos = pos + 3 + segLen
                if (nextPos > bytes.size) break
                if (segType == SECTION_TYPE_END) hasEndSegment = true
                pos = nextPos
            }

            displaySetBuf.write(bytes, 0, bytes.size)
            if (hasEndSegment) {
                val pts = displaySetTimeUs
                val out = displaySetBuf.toByteArray()
                displaySetBuf.reset()
                displaySetTimeUs = TIME_UNSET
                return pts to out
            }
            return null
        }
    }
}

object MpvShaderAndInterpLogic {
    const val TEMPORAL_INTERP_MAX_FPS = 60f

    fun requiresGpuCopyPipeline(
        toneMappingOff: Boolean,
        superResOff: Boolean,
        interpolationOff: Boolean
    ): Boolean = !toneMappingOff || !superResOff || !interpolationOff

    fun buildGlslShadersArg(shaderPaths: List<String>): String =
        shaderPaths.map { it.trim() }.filter { it.isNotEmpty() }.joinToString(":")

    fun resolveDisplayFpsOverride(rawRefreshRate: Float): String {
        val fps = if (rawRefreshRate.isFinite() && rawRefreshRate in 24f..240f) rawRefreshRate else 60f
        return String.format(Locale.US, "%.2f", fps)
    }

    fun resolveTemporalDisplayFpsOverride(rawRefreshRate: Float): String {
        val fps = if (rawRefreshRate.isFinite() && rawRefreshRate in 24f..240f) {
            minOf(rawRefreshRate, TEMPORAL_INTERP_MAX_FPS)
        } else {
            TEMPORAL_INTERP_MAX_FPS
        }
        return String.format(Locale.US, "%.2f", fps)
    }

    fun resolveSurfaceHintFps(mode: MpvInterpolationMode, containerFps: Double): Float = when (mode) {
        MpvInterpolationMode.OFF -> 0f
        MpvInterpolationMode.SYNC_ONLY -> if (containerFps.isFinite() && containerFps in 10.0..120.0) {
            containerFps.toFloat()
        } else {
            0f
        }
    }

    fun resolveEffectiveInterpolation(requestedTscale: String, isSoftwareDecode: Boolean): Boolean =
        requestedTscale.isNotBlank() && !isSoftwareDecode
}

object PlaybackContentIdentityLogic {
    fun stableItemKey(source: MediaSource?): String? {
        if (source == null) return null
        val itemId = source.mediaItemId?.trim().orEmpty()
        if (itemId.isNotEmpty()) {
            return "item:${source.serverId?.trim().orEmpty()}|$itemId"
        }
        val raw = source.entryUri.ifBlank { source.uri }.trim().substringBefore('?')
        if (raw.isEmpty()) return null
        val normalized = if (raw.startsWith("http://127.0.0.1:", ignoreCase = true)) {
            raw.replace(Regex("/stream\\.(?:m2ts|ts)$", RegexOption.IGNORE_CASE), "/stream")
        } else {
            raw
        }
        return "uri:$normalized"
    }

    fun seriesScopeKey(source: MediaSource?): String? {
        if (source == null) return null
        val seriesId = source.seriesId?.trim().orEmpty()
        if (seriesId.isNotEmpty()) {
            return "series:${source.serverId?.trim().orEmpty()}|$seriesId"
        }
        return stableItemKey(source)
    }
}

object MpvEnhancementDiagLogic {
    const val UPSCALE_TRIGGER_RATIO = 1.20f

    fun is4kOrHigher(width: Int, height: Int): Boolean = width >= 3000 || height >= 1600

    fun computeScaleRatio(srcW: Int, srcH: Int, outW: Int, outH: Int): Float =
        if (srcW > 0 && srcH > 0 && outW > 0 && outH > 0) {
            minOf(outW.toFloat() / srcW.toFloat(), outH.toFloat() / srcH.toFloat())
        } else {
            0f
        }

    fun hasRestoreShader(shaderAssets: List<String>): Boolean =
        shaderAssets.any { it.contains("Restore", ignoreCase = true) }

    fun hasUpscaleShader(shaderAssets: List<String>): Boolean =
        shaderAssets.any { it.contains("Upscale", ignoreCase = true) }

    data class SuperResDiagResult(
        val summary: String,
        val isActive: Boolean,
        val isWarning: Boolean
    )

    fun evaluateSuperRes(
        mode: MpvSuperResMode,
        loadedCount: Int,
        expectedCount: Int,
        currentVo: String,
        srcW: Int,
        srcH: Int,
        outW: Int,
        outH: Int,
        isSoft: Boolean,
        isSpeedLimited: Boolean
    ): SuperResDiagResult {
        if (mode == MpvSuperResMode.OFF) {
            return SuperResDiagResult("关闭（原画直出）", isActive = false, isWarning = false)
        }
        if (is4kOrHigher(srcW, srcH)) {
            return SuperResDiagResult("已自动跳过（4K原生 ${srcW}x${srcH}）", isActive = false, isWarning = true)
        }
        if (isSoft) {
            return SuperResDiagResult("已暂停（软解）", isActive = false, isWarning = true)
        }
        if (isSpeedLimited) {
            return SuperResDiagResult("已暂停（倍速掉帧）", isActive = false, isWarning = true)
        }
        if (expectedCount > 0 && loadedCount < expectedCount) {
            return SuperResDiagResult(
                "未就绪（${loadedCount}/${expectedCount}着色器 | vo=$currentVo）",
                isActive = false,
                isWarning = true
            )
        }
        val ratio = computeScaleRatio(srcW, srcH, outW, outH)
        val hasRestore = hasRestoreShader(mode.shaderAssets)
        val hasUpscale = hasUpscaleShader(mode.shaderAssets)
        val dimText = if (srcW > 0 && outW > 0) {
            "${srcW}x${srcH}→${outW}x${outH} (${String.format(Locale.US, "%.2fx", ratio)})"
        } else {
            "${srcW}x${srcH}"
        }
        return when {
            !hasUpscale -> SuperResDiagResult(
                "已生效(${mode.shortLabel}) | ${loadedCount}/${expectedCount} | vo=$currentVo | $dimText 1:1线条锐化",
                isActive = true,
                isWarning = false
            )
            hasRestore && hasUpscale && ratio > 0f && ratio < UPSCALE_TRIGGER_RATIO -> SuperResDiagResult(
                "已生效(${mode.shortLabel}) | ${loadedCount}/${expectedCount} | vo=$currentVo | $dimText 1:1深度重构生效",
                isActive = true,
                isWarning = false
            )
            else -> SuperResDiagResult(
                "已生效(${mode.shortLabel}) | ${loadedCount}/${expectedCount} | vo=$currentVo | $dimText${if (ratio >= UPSCALE_TRIGGER_RATIO) " 重构+x2超分全开" else " 1:1深度重构生效"}",
                isActive = true,
                isWarning = false
            )
        }
    }

    fun formatSyncInterpDiag(
        mode: MpvInterpolationMode,
        isSoft: Boolean,
        isSpeedLimited: Boolean,
        containerFps: Double?,
        displayRate: Float,
        surfaceHintFps: Float,
        actualInterp: String,
        actualSync: String,
        actualTscale: String,
        actualFbo: String
    ): String {
        if (mode == MpvInterpolationMode.OFF) return ""
        return if (surfaceHintFps > 0f) {
            "帧率同步（原生锁刷 ${String.format(Locale.US, "%.2f", surfaceHintFps)}fps → 屏幕 ${displayRate.toInt()}Hz · 零闪屏）"
        } else {
            "帧率同步（等待片源帧率）"
        }
    }
}

object VideoTransformMath {
    fun normalizeRotationDeg(deg: Int): Int {
        val mod = ((deg % 360) + 360) % 360
        return when {
            mod in 45..134 -> 90
            mod in 135..224 -> 180
            mod in 225..314 -> 270
            else -> 0
        }
    }

    fun isSwappedAspect(rotationDeg: Int): Boolean {
        val norm = normalizeRotationDeg(rotationDeg)
        return norm == 90 || norm == 270
    }

    fun viewScaleForTransform(rotationDeg: Int, mirrorX: Boolean, zoom: Float): Pair<Float, Float> {
        val z = zoom.coerceIn(0.25f, 4.0f)
        val swapped = isSwappedAspect(rotationDeg)
        val sx = if (mirrorX && !swapped) -z else z
        val sy = if (mirrorX && swapped) -z else z
        return sx to sy
    }

    /**
     * Returns UV texture coordinates (u, v) for GL_TRIANGLE_STRIP quad corners
     * (-1,-1), (1,-1), (-1,1), (1,1) applying screen-space horizontal mirror after
     * clockwise rotation [rotationDeg] (0/90/180/270).
     */
    fun computeQuadTexCoords(rotationDeg: Int, mirrorX: Boolean): FloatArray {
        val norm = normalizeRotationDeg(rotationDeg)
        val corners = floatArrayOf(
            -0.5f, -0.5f,
             0.5f, -0.5f,
            -0.5f,  0.5f,
             0.5f,  0.5f
        )
        val out = FloatArray(8)
        for (i in 0 until 4) {
            var dx = corners[i * 2]
            val dy = corners[i * 2 + 1]
            if (mirrorX) dx = -dx
            val (u0, v0) = when (norm) {
                90 -> -dy to dx
                180 -> -dx to -dy
                270 -> dy to -dx
                else -> dx to dy
            }
            out[i * 2] = u0 + 0.5f
            out[i * 2 + 1] = v0 + 0.5f
        }
        return out
    }

    fun isManifestUrl(url: String): Boolean {
        val path = url.substringBefore('?').substringBefore('#')
        return path.endsWith(".m3u8", ignoreCase = true) ||
            path.endsWith(".mpd", ignoreCase = true)
    }
}

object MpvSubtitleViewportLogic {
    data class MpvSubViewportCompensation(
        val effectiveSubScale: Double,
        val effectiveSubPos: Int,
        val forceAssMargins: Boolean,
        val stretchImageSubs: Boolean
    )

    private val BITMAP_SUB_KEYWORDS = listOf(
        "pgs", "hdmv_pgs_subtitle", "dvd_subtitle", "dvb_subtitle", "vobsub", "xsub"
    )

    fun isBitmapSubtitleCodec(codec: String?): Boolean {
        val low = codec?.trim()?.lowercase(Locale.US).orEmpty()
        if (low.isEmpty()) return false
        return BITMAP_SUB_KEYWORDS.any { low.contains(it) }
    }

    fun resolveAssOverride(forceOverride: Boolean): String =
        if (forceOverride) "force" else "scale"

    fun shouldProtectCroppedSubtitles(isFillMode: Boolean, nativeZoomFactor: Float): Boolean =
        isFillMode || nativeZoomFactor > 1.01f

    // Never stretch 16:9 PGS/DVD bitmap subtitles to fill ultrawide 20:9 screens.
    fun resolveStretchImageSubs(fitBitmapSubs: Boolean, protectCropped: Boolean): Boolean = false

    fun computeViewportCompensation(
        scaleMode: VideoScaleMode,
        nativeZoomFactor: Float,
        rotationDeg: Int,
        videoW: Int,
        videoH: Int,
        surfaceW: Int,
        surfaceH: Int,
        userSubScale: Double,
        userSubPos: Int,
        fitBitmapSubs: Boolean,
        isBitmapSub: Boolean
    ): MpvSubViewportCompensation {
        val safeZoom = nativeZoomFactor.coerceIn(0.25f, 4.0f)
        val swapped = VideoTransformMath.isSwappedAspect(rotationDeg)
        val effVideoW = if (swapped) videoH else videoW
        val effVideoH = if (swapped) videoW else videoH

        val subSizeRatio: Double
        val verticalOverflowRatio: Double
        if (effVideoW > 0 && effVideoH > 0 && surfaceW > 0 && surfaceH > 0) {
            val videoAspect = effVideoW.toDouble() / effVideoH.toDouble()
            val screenAspect = surfaceW.toDouble() / surfaceH.toDouble()
            val fitDisplayH = if (videoAspect > screenAspect) {
                surfaceW.toDouble() / videoAspect
            } else {
                surfaceH.toDouble()
            }
            val modeDisplayH = when (scaleMode) {
                VideoScaleMode.FIT -> fitDisplayH
                VideoScaleMode.FILL -> if (videoAspect > screenAspect) {
                    surfaceH.toDouble()
                } else {
                    surfaceW.toDouble() / videoAspect
                }
                VideoScaleMode.STRETCH -> surfaceH.toDouble()
            }
            val displayH = modeDisplayH * safeZoom.toDouble()
            subSizeRatio = (displayH / fitDisplayH).coerceIn(0.25, 4.0)
            verticalOverflowRatio = (displayH / surfaceH.toDouble()).coerceAtLeast(1.0)
        } else {
            subSizeRatio = safeZoom.toDouble()
            verticalOverflowRatio = safeZoom.coerceAtLeast(1.0f).toDouble()
        }

        // 仅对位图字幕（PGS/VobSub）按画面放大比做反向缩放补偿；
        // 内封 ASS/SRT 等矢量文本字幕本身按窗口高度渲染，放大/填充画面时保持原字号不变，绝不随缩放变小。
        return if (fitBitmapSubs) {
            val effScale = if (isBitmapSub) {
                (userSubScale / subSizeRatio).coerceIn(0.35, 2.5)
            } else {
                userSubScale.coerceIn(0.4, 2.5)
            }
            val effPos = if (isBitmapSub && verticalOverflowRatio > 1.01) {
                kotlin.math.round(50.0 + (userSubPos - 50.0) / verticalOverflowRatio)
                    .toInt()
                    .coerceIn(30, 100)
            } else {
                userSubPos.coerceIn(40, 100)
            }
            MpvSubViewportCompensation(
                effectiveSubScale = effScale,
                effectiveSubPos = effPos,
                forceAssMargins = isBitmapSub,
                stretchImageSubs = false
            )
        } else {
            MpvSubViewportCompensation(
                effectiveSubScale = userSubScale.coerceIn(0.4, 2.5),
                effectiveSubPos = userSubPos.coerceIn(40, 100),
                forceAssMargins = false,
                stretchImageSubs = false
            )
        }
    }
}

object DanmakuSeriesBindingLogic {
    private val CN_DIGITS = mapOf(
        '零' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4,
        '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9
    )
    private val EP_CN_REGEX = Regex("第\\s*([0-9一二三四五六七八九十百零两]+)\\s*[集话回期]")
    private val EP_EN_REGEX = Regex("(?:S\\d+\\s*)?E(?:P)?\\s*0*(\\d{1,4})(?:\\b|[^\\d])", RegexOption.IGNORE_CASE)
    private val BRACKET_TAG_REGEX = Regex("[\\[【(（][^\\]】)）]*[\\]】)）]")
    private val YEAR_REGEX = Regex("\\b(19|20)\\d{2}\\b")
    private val EP_HEAD_REGEX = Regex("^\\s*0*(\\d{1,4})(?:\\s|[.\\-：:、]|$)")
    private val EP_TAIL_REGEX = Regex("(?:^|\\s|[.\\-：:、])0*(\\d{1,4})\\s*$")

    private fun parseCnOrArabicInt(raw: String): Int? {
        raw.trim().toIntOrNull()?.let { return it.takeIf { n -> n > 0 } }
        var total = 0
        var current = 0
        for (ch in raw.trim()) {
            when (ch) {
                '十' -> {
                    total += (if (current == 0) 1 else current) * 10
                    current = 0
                }
                '百' -> {
                    total += (if (current == 0) 1 else current) * 100
                    current = 0
                }
                else -> current = CN_DIGITS[ch] ?: return null
            }
        }
        return (total + current).takeIf { it > 0 }
    }

    fun extractEpisodeNumber(rawTitle: String): Int? {
        val t = rawTitle.trim()
        if (t.isEmpty()) return null
        EP_CN_REGEX.find(t)?.groupValues?.getOrNull(1)?.let { parseCnOrArabicInt(it) }?.let { return it }
        EP_EN_REGEX.find(t)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }?.let { return it }
        val stripped = YEAR_REGEX.replace(BRACKET_TAG_REGEX.replace(t, " "), " ").trim()
        if (stripped.isEmpty()) return null
        return EP_HEAD_REGEX.find(stripped)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
            ?: EP_TAIL_REGEX.find(stripped)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
    }

    fun pickEpisodeId(episodes: List<Pair<Long, String>>, targetEpisodeNumber: Int?): Long? {
        if (episodes.isEmpty()) return null
        if (targetEpisodeNumber == null || targetEpisodeNumber <= 0) {
            return episodes.first().first
        }
        val parsed = episodes.map { (id, title) -> Triple(id, title, extractEpisodeNumber(title)) }
        parsed.firstOrNull { it.third == targetEpisodeNumber }?.let { return it.first }
        val noneHaveExplicit = parsed.all { it.third == null }
        val byIndex = parsed.getOrNull(targetEpisodeNumber - 1)
        if (byIndex != null && (noneHaveExplicit || byIndex.third == null)) {
            return byIndex.first
        }
        return null
    }
}

object EpisodePlayedBatchLogic {
    /**
     * Returns episode IDs up to and including [targetId].
     * When [targetId] has a valid episode number, selects all numbered episodes with number <= targetNumber
     * (sorted ascending) plus [targetId]; otherwise falls back to list prefix up to [targetId]'s index.
     */
    fun episodesUpToTarget(episodes: List<Pair<String, Int?>>, targetId: String): List<String> {
        val targetIdx = episodes.indexOfFirst { it.first == targetId }
        if (targetIdx < 0) return emptyList()
        val targetNum = episodes[targetIdx].second
        return if (targetNum != null && targetNum > 0) {
            val numbered = episodes
                .filter { it.second != null && it.second!! <= targetNum }
                .sortedBy { it.second }
                .map { it.first }
                .distinct()
            if (targetId in numbered) numbered else (numbered + targetId).distinct()
        } else {
            episodes.take(targetIdx + 1).map { it.first }.distinct()
        }
    }
}

/**
 * Pure Kotlin decision & metadata formatting logic for System MediaSession, Lock-Screen Controls,
 * Bluetooth/Earbud media buttons, and throttled Binder PlaybackState updates.
 */
object PlaybackMediaSessionLogic {
    const val SEEK_STEP_MS = 15_000L
    private const val DRIFT_THRESHOLD_MS = 2_200L
    private const val HEARTBEAT_INTERVAL_MS = 15_000L

    data class SessionMetadataSpec(
        val title: String,
        val subtitle: String,
        val album: String,
        val artworkUrl: String,
        val durationMs: Long
    )

    enum class MediaSkipDecision {
        PREV_EPISODE,
        NEXT_EPISODE,
        SEEK_BACK_15S,
        SEEK_FWD_15S
    }

    private val GENERIC_EP_TITLE_REGEX = Regex("^第\\s*\\d+\\s*[集话期]$|^Episode\\s*\\d+$", RegexOption.IGNORE_CASE)

    fun buildMetadataSpec(
        itemTitle: String?,
        seriesName: String?,
        seasonNumber: Int?,
        episodeNumber: Int?,
        year: Int?,
        serverName: String?,
        artworkCandidates: List<String?>,
        durationMs: Long
    ): SessionMetadataSpec {
        val cleanSeries = seriesName?.trim().orEmpty()
        val cleanItem = itemTitle?.trim().orEmpty()
        val cleanServer = serverName?.trim().orEmpty()
        val isEpisodic = cleanSeries.isNotEmpty() || episodeNumber != null

        val title: String
        val subtitle: String
        if (isEpisodic) {
            title = cleanSeries.ifEmpty { cleanItem.ifEmpty { "棱镜播放中" } }
            val epCode = when {
                seasonNumber != null && episodeNumber != null -> "第 ${seasonNumber} 季 · 第 ${episodeNumber} 集"
                episodeNumber != null -> "第 ${episodeNumber} 集"
                else -> ""
            }
            val meaningfulEpTitle = cleanItem.takeIf {
                it.isNotEmpty() && it != title && !GENERIC_EP_TITLE_REGEX.matches(it)
            }
            subtitle = buildList {
                if (epCode.isNotEmpty()) add(epCode)
                if (meaningfulEpTitle != null) add(meaningfulEpTitle)
                if (cleanServer.isNotEmpty()) add(cleanServer)
            }.joinToString(" · ").ifEmpty { "正在播放" }
        } else {
            title = cleanItem.ifEmpty { "棱镜播放中" }
            subtitle = buildList {
                if (year != null && year > 1880) add(year.toString())
                if (cleanServer.isNotEmpty()) add(cleanServer)
            }.joinToString(" · ").ifEmpty { "电影" }
        }

        val art = artworkCandidates.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
        return SessionMetadataSpec(
            title = title,
            subtitle = subtitle,
            album = cleanServer,
            artworkUrl = art,
            durationMs = durationMs.coerceAtLeast(0L)
        )
    }

    fun decideSkipNext(hasNextEpisode: Boolean): MediaSkipDecision =
        if (hasNextEpisode) MediaSkipDecision.NEXT_EPISODE else MediaSkipDecision.SEEK_FWD_15S

    fun decideSkipPrevious(hasPrevEpisode: Boolean): MediaSkipDecision =
        if (hasPrevEpisode) MediaSkipDecision.PREV_EPISODE else MediaSkipDecision.SEEK_BACK_15S

    fun shouldPushPlaybackStateUpdate(
        prevPlaying: Boolean?,
        prevBuffering: Boolean?,
        prevSpeed: Float?,
        prevItemKey: String?,
        prevHasPrev: Boolean?,
        prevHasNext: Boolean?,
        prevPosMs: Long,
        prevElapsedMs: Long,
        nowPlaying: Boolean,
        nowBuffering: Boolean,
        nowSpeed: Float,
        nowItemKey: String?,
        nowHasPrev: Boolean,
        nowHasNext: Boolean,
        nowPosMs: Long,
        nowElapsedMs: Long
    ): Boolean {
        if (prevPlaying == null ||
            prevPlaying != nowPlaying ||
            prevBuffering != nowBuffering ||
            prevItemKey != nowItemKey ||
            prevHasPrev != nowHasPrev ||
            prevHasNext != nowHasNext ||
            prevSpeed == null ||
            kotlin.math.abs(prevSpeed - nowSpeed) > 0.01f
        ) {
            return true
        }
        val elapsedDelta = (nowElapsedMs - prevElapsedMs).coerceAtLeast(0L)
        if (elapsedDelta >= HEARTBEAT_INTERVAL_MS) return true
        val expectedPos = if (nowPlaying && !nowBuffering) {
            prevPosMs + (elapsedDelta * nowSpeed).toLong()
        } else {
            prevPosMs
        }
        return kotlin.math.abs(nowPosMs - expectedPos) >= DRIFT_THRESHOLD_MS
    }
}

/**
 * Pure Kotlin URL query & subtitle helpers for Detail page Cast/Director filmography
 * and Genre / Studio filtered exploration.
 */
object DetailExploreLogic {
    enum class ExploreKind {
        PERSON,
        GENRE,
        STUDIO
    }

    enum class ExploreMediaTypeFilter(val label: String, val includeItemTypes: String) {
        ALL("全部", "Movie,Series"),
        MOVIE("电影", "Movie"),
        SERIES("剧集", "Series")
    }

    fun buildExploreQueryParams(
        kind: ExploreKind,
        targetValue: String,
        typeFilter: ExploreMediaTypeFilter,
        sortBy: String,
        sortOrderApi: String,
        isRandom: Boolean,
        startIndex: Int,
        limit: Int
    ): String {
        val encodedTarget = java.net.URLEncoder.encode(targetValue.trim(), "UTF-8")
        val filterParam = when (kind) {
            ExploreKind.PERSON -> "PersonIds=$encodedTarget"
            ExploreKind.GENRE -> "Genres=$encodedTarget"
            ExploreKind.STUDIO -> "Studios=$encodedTarget"
        }
        val sortParam = if (isRandom) {
            "SortBy=Random"
        } else {
            "SortBy=$sortBy&SortOrder=$sortOrderApi"
        }
        return buildString {
            append(filterParam)
            append("&IncludeItemTypes=").append(typeFilter.includeItemTypes)
            append("&Recursive=true")
            append("&").append(sortParam)
            append("&StartIndex=").append(startIndex.coerceAtLeast(0))
            append("&Limit=").append(limit.coerceIn(1, 200))
            append("&EnableTotalRecordCount=true")
            append("&Fields=Overview,Genres,OfficialRating,ImageTags,CommunityRating,ProductionYear,RecursiveItemCount,ProviderIds,UserData,Status")
        }
    }

    fun formatPersonRoleSubtitle(role: String, personType: String, sourceTitle: String): String {
        val cleanRole = role.trim()
        val cleanSource = sourceTitle.trim()
        val typeLabel = when (personType.trim().lowercase(Locale.US)) {
            "director" -> "导演"
            "writer" -> "编剧"
            "producer" -> "制片人"
            "composer" -> "配乐"
            "gueststar" -> "客串出演"
            else -> "演员"
        }
        val normalizedRole = when (cleanRole.lowercase(Locale.US)) {
            "director" -> "导演"
            "writer" -> "编剧"
            "producer" -> "制片人"
            else -> cleanRole
        }
        return when {
            normalizedRole.isNotEmpty() && normalizedRole != typeLabel && cleanSource.isNotEmpty() ->
                if (personType.equals("Actor", true) || personType.equals("GuestStar", true)) {
                    "在《$cleanSource》中饰 $normalizedRole"
                } else {
                    "$typeLabel（$normalizedRole）·《$cleanSource》"
                }
            cleanSource.isNotEmpty() -> "$typeLabel ·《$cleanSource》"
            normalizedRole.isNotEmpty() -> normalizedRole
            else -> typeLabel
        }
    }
}

/**
 * Global monotonic counter for real remote HTTP bytes received (excluding 127.0.0.1 loopback proxy).
 */
object PrismNetworkMeter {
    private val remoteRxBytes = java.util.concurrent.atomic.AtomicLong(0L)

    fun recordRemoteBytes(bytes: Long) {
        if (bytes > 0L) {
            remoteRxBytes.addAndGet(bytes)
        }
    }

    fun totalRemoteBytes(): Long = remoteRxBytes.get()
}

/**
 * Pure Kotlin sliding-window + EMA network speed smoother.
 * Avoids instant 0 KB/s flashes on Range chunk gaps and first-tick 0-duration spikes.
 */
class NetworkSpeedSmoother(
    private val windowMs: Long = 2500L,
    private val holdZeroMs: Long = 1600L
) {
    private val samples = ArrayDeque<Pair<Long, Long>>()
    private var smoothedBps: Double = -1.0
    private var lastNonZeroMs: Long = -1L
    private var lastBytes: Long = -1L

    fun reset() {
        samples.clear()
        smoothedBps = -1.0
        lastNonZeroMs = -1L
        lastBytes = -1L
    }

    /**
     * Records a cumulative byte sample at [nowMs].
     * Returns `-1.0` on the initial baseline tick (measuring / connecting).
     */
    fun sample(nowMs: Long, cumulativeBytes: Long): Double {
        if (cumulativeBytes < 0L) return smoothedBps
        if (lastBytes < 0L) {
            lastBytes = cumulativeBytes
            samples.addLast(nowMs to cumulativeBytes)
            return -1.0
        }
        if (cumulativeBytes < lastBytes) {
            // Counter reset (e.g., new session / interface reset)
            samples.clear()
            lastBytes = cumulativeBytes
            samples.addLast(nowMs to cumulativeBytes)
            return smoothedBps
        }
        val prevSample = samples.lastOrNull()
        if (prevSample != null && nowMs - prevSample.first < 150L) {
            return smoothedBps
        }
        val instantDelta = cumulativeBytes - lastBytes
        lastBytes = cumulativeBytes
        samples.addLast(nowMs to cumulativeBytes)

        while (samples.size > 2 && nowMs - samples.first().first > windowMs) {
            samples.removeFirst()
        }

        val oldest = samples.first()
        val spanMs = (nowMs - oldest.first).coerceAtLeast(1L)
        val deltaBytes = (cumulativeBytes - oldest.second).coerceAtLeast(0L)
        val windowBps = deltaBytes * 1000.0 / spanMs

        if (instantDelta > 0L) {
            lastNonZeroMs = nowMs
            smoothedBps = if (smoothedBps <= 0.0) {
                windowBps
            } else {
                0.65 * smoothedBps + 0.35 * windowBps
            }
        } else {
            // Brief gap between Range chunks: hold a mildly decayed rate up to holdZeroMs
            if (lastNonZeroMs >= 0L && nowMs - lastNonZeroMs <= holdZeroMs && smoothedBps > 0.0) {
                smoothedBps *= 0.90
            } else {
                smoothedBps = windowBps
                if (smoothedBps < 1.0) smoothedBps = 0.0
            }
        }
        return smoothedBps
    }

    companion object {
        fun formatSpeed(bps: Double, isLoading: Boolean): String = when {
            bps < 0.0 -> if (isLoading) "连接中…" else ""
            bps >= 1024.0 * 1024.0 -> String.format(Locale.US, "%.1f MB/s", bps / (1024.0 * 1024.0))
            bps >= 1024.0 -> String.format(Locale.US, "%.0f KB/s", bps / 1024.0)
            bps > 0.0 -> "${bps.toInt()} B/s"
            isLoading -> "缓冲中…"
            else -> ""
        }
    }
}

/**
 * Pure Kotlin helper unifying default Chinese subtitle font family, weight, and outline
 * across ExoPlayer (Compose Text) and libmpv (libass).
 */
object SubtitleFontStyleLogic {
    data class UnifiedSubFontChoice(
        val mpvFamily: String,
        val fontFilePath: String?,
        val useBold: Boolean
    )

    private val CANDIDATES: List<Triple<String, String, Boolean>> = listOf(
        Triple("/system/fonts/MiSans-Medium.ttf", "MiSans", false),
        Triple("/system/fonts/MiSans-Regular.ttf", "MiSans", true),
        Triple("/system/fonts/MiSansVF.ttf", "MiSans", false),
        Triple("/system/fonts/HarmonyOS_Sans_SC_Medium.ttf", "HarmonyOS Sans SC", false),
        Triple("/system/fonts/HarmonyOS_Sans_SC_Regular.ttf", "HarmonyOS Sans SC", true),
        Triple("/system/fonts/OPPOSans-Medium.ttf", "OPPOSans", false),
        Triple("/system/fonts/NotoSansCJK-Regular.ttc", "Noto Sans CJK SC", true),
        Triple("/system/fonts/NotoSansSC-Regular.otf", "Noto Sans SC", true)
    )

    fun resolveSystemChineseFont(existingFiles: Set<String>): UnifiedSubFontChoice {
        for ((path, family, useBold) in CANDIDATES) {
            if (path in existingFiles) {
                return UnifiedSubFontChoice(mpvFamily = family, fontFilePath = path, useBold = useBold)
            }
        }
        return UnifiedSubFontChoice(mpvFamily = "Noto Sans CJK SC", fontFilePath = null, useBold = true)
    }

    fun mpvBorderSize(subBorderSize: Float): Double = (subBorderSize * 0.55).coerceIn(0.0, 3.2)
}

/**
 * Pure Kotlin calendar dot/bar and behind-episode indicator helpers.
 */
object CalendarIndicatorLogic {
    enum class CalendarDayIndicator {
        NONE,
        IN_LIBRARY_UNWATCHED,
        UPCOMING_ONLY,
        ALL_WATCHED
    }

    /**
     * [episodes] holds pairs of `(isMissingEpisode, isPlayed)`.
     */
    fun resolveDayIndicator(episodes: List<Pair<Boolean, Boolean>>): CalendarDayIndicator {
        if (episodes.isEmpty()) return CalendarDayIndicator.NONE
        if (episodes.any { (missing, played) -> !missing && !played }) {
            return CalendarDayIndicator.IN_LIBRARY_UNWATCHED
        }
        if (episodes.any { (missing, _) -> missing }) {
            return CalendarDayIndicator.UPCOMING_ONLY
        }
        return CalendarDayIndicator.ALL_WATCHED
    }

    /**
     * Counts in-library unwatched episodes that are waiting to be caught up.
     */
    fun countBehindEpisodes(episodes: List<Pair<Boolean, Boolean>>): Int {
        return episodes.count { (missing, played) -> !missing && !played }
    }
}

/**
 * Pure Kotlin dynamic seek scrubbing logic:
 * Slow/short drags give fine precision; faster, farther, or longer drags accelerate smoothly.
 */
object SeekScrubbingLogic {
    fun computeHorizontalSwipeDeltaMs(
        dragPx: Float,
        dtMs: Long,
        cumulativeDragPx: Float,
        dragElapsedMs: Long,
        viewportWidthPx: Float,
        durationMs: Long
    ): Double {
        if (dragPx == 0f || durationMs <= 0L) return 0.0
        val w = viewportWidthPx.coerceAtLeast(1f)
        val safeDtSec = dtMs.coerceIn(6L, 120L) / 1000f
        val speedNorm = (abs(dragPx) / w) / safeDtSec
        val distFrac = (abs(cumulativeDragPx) / w).coerceIn(0f, 2.0f)
        val timeBoost = ((dragElapsedMs - 500L).coerceAtLeast(0L) / 1400f).coerceIn(0f, 2.0f)
        val baseSpanMs = (durationMs.toFloat() * 0.045f).coerceIn(22_000f, 110_000f)
        val speedCurve = (0.32f + 1.45f * speedNorm.coerceIn(0f, 3.5f).pow(1.25f)).coerceIn(0.32f, 5.5f)
        val distCurve = 1f + 4.8f * distFrac.pow(1.65f)
        val timeCurve = 1f + 0.85f * timeBoost
        val multiplier = (speedCurve * distCurve * timeCurve).coerceIn(0.30f, 18.0f)
        return ((dragPx / w) * baseSpanMs * multiplier).toDouble()
    }

    fun computeSeekBarDeltaMs(
        dragPx: Float,
        dtMs: Long,
        cumulativeDragPx: Float,
        dragElapsedMs: Long,
        trackWidthPx: Float,
        durationMs: Long
    ): Double {
        if (dragPx == 0f || durationMs <= 0L) return 0.0
        val w = trackWidthPx.coerceAtLeast(1f)
        val safeDtSec = dtMs.coerceIn(6L, 120L) / 1000f
        val speedNorm = (abs(dragPx) / w) / safeDtSec
        val distFrac = (abs(cumulativeDragPx) / w).coerceIn(0f, 1.5f)
        val timeFactor = ((dragElapsedMs - 550L).coerceAtLeast(0L) / 1400f).coerceIn(0f, 1.4f)
        val speedScale = (0.28f + 1.40f * speedNorm.coerceIn(0f, 2.2f).pow(0.95f)).coerceIn(0.28f, 2.4f)
        val distScale = 1f + 1.15f * distFrac.pow(1.35f)
        val timeScale = 1f + 0.45f * timeFactor
        val gain = (speedScale * distScale * timeScale).coerceIn(0.28f, 2.8f)
        return ((dragPx / w) * durationMs.toDouble() * gain.toDouble())
    }
}

/**
 * Pure Kotlin helper that picks at most 4 key spec badges for the player HUD
 * (max 1 per category: resolution, dynamic range, video codec, audio codec).
 */
object PlayerBadgeLogic {
    fun selectTopBadges(
        specLine: String,
        hdrTag: String,
        defaultAudioCodecHint: String,
        videoWidth: Int,
        videoHeight: Int,
        activeAudioCodec: String,
        isDolbyVision: Boolean,
        maxCount: Int = 4
    ): List<String> {
        if (maxCount <= 0) return emptyList()
        val s = specLine.lowercase(Locale.US)
        val h = hdrTag.lowercase(Locale.US)
        val a = "$activeAudioCodec $defaultAudioCodecHint $specLine".lowercase(Locale.US)

        val resolution = when {
            videoWidth >= 7200 || videoHeight >= 4000 || s.contains("8k") || s.contains("4320p") -> "8K"
            videoWidth >= 3600 || videoHeight >= 2000 || s.contains("4k") || s.contains("2160") -> "4K"
            videoWidth >= 2500 || videoHeight >= 1400 || s.contains("1440p") -> "1440P"
            videoWidth >= 1800 || videoHeight >= 1000 || s.contains("1080") -> "1080P"
            videoWidth >= 1150 || videoHeight >= 680 || s.contains("720") -> "720P"
            videoHeight in 1..576 || s.contains("480") -> "480P"
            else -> null
        }

        val dynamicRange = when {
            isDolbyVision || h.contains("dolby") || h.contains("dv") || s.contains("dolby vision") || Regex("""\bdv\b""").containsMatchIn(s) -> "Dolby Vision"
            h.contains("hdr10+") || s.contains("hdr10+") || s.contains("hdr10plus") -> "HDR10+"
            h.contains("hdr10") || s.contains("hdr10") -> "HDR10"
            h.contains("hlg") || s.contains("hlg") -> "HLG"
            h.contains("hdr") || s.contains("hdr") -> "HDR"
            videoWidth > 0 || videoHeight > 0 || s.isNotBlank() -> "SDR"
            else -> null
        }

        val videoCodec = when {
            s.contains("av1") || s.contains("av01") -> "AV1"
            s.contains("vp9") -> "VP9"
            s.contains("vp8") -> "VP8"
            s.contains("mpeg2") || s.contains("mpeg-2") -> "MPEG-2"
            s.contains("vc-1") || s.contains("vc1") -> "VC-1"
            s.contains("hevc") || s.contains("h.265") || s.contains("h265") || s.contains("x265") -> "HEVC"
            s.contains("h.264") || s.contains("h264") || s.contains("avc") || s.contains("x264") -> "AVC"
            else -> null
        }

        val audioCodec = when {
            a.contains("atmos") -> "Atmos"
            a.contains("truehd") || a.contains("true hd") -> "TrueHD"
            a.contains("dts:x") || a.contains("dts-x") || a.contains("dtsx") -> "DTS:X"
            a.contains("dts-hd ma") || a.contains("dtshdma") || a.contains("master audio") -> "DTS-HD MA"
            a.contains("dts-hd") || a.contains("dtshd") -> "DTS-HD"
            a.contains("dts") -> "DTS"
            a.contains("eac3") || a.contains("e-ac-3") || a.contains("e-ac3") || a.contains("dd+") || a.contains("ddp") || a.contains("digital plus") || a.contains("digital+") -> "DD+"
            a.contains("ac3") || a.contains("ac-3") || a.contains("dolby digital") || Regex("""\bdd\b""").containsMatchIn(a) -> "DD"
            a.contains("flac") -> "FLAC"
            a.contains("opus") -> "OPUS"
            a.contains("aac") || a.contains("mp4a") -> "AAC"
            a.contains("alac") -> "ALAC"
            a.contains("pcm") -> "PCM"
            a.contains("vorbis") -> "Vorbis"
            a.contains("mp3") -> "MP3"
            else -> null
        }

        return listOfNotNull(resolution, dynamicRange, videoCodec, audioCodec)
            .distinct()
            .take(maxCount)
    }
}

/**
 * Pure Kotlin STRM detection & custom HTTP header parser (blocks Host / Content-Length).
 */
object StrmHeaderLogic {
    private val BLOCKED_HEADER_NAMES = setOf("host", "content-length", "connection", "transfer-encoding", "user-agent")

    fun parseCustomHeaders(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val out = LinkedHashMap<String, String>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEach
            val idx = trimmed.indexOf(':')
            if (idx <= 0) return@forEach
            val key = trimmed.substring(0, idx).trim()
            val value = trimmed.substring(idx + 1).trim()
            if (key.isEmpty() || value.isEmpty()) return@forEach
            if (key.lowercase(Locale.US) in BLOCKED_HEADER_NAMES) return@forEach
            if (key.any { it.isWhitespace() || it.code < 33 || it.code > 126 }) return@forEach
            out[key] = value
        }
        return out
    }

    fun isStrmMedia(pathHint: String?, containerHint: String?, displayName: String?): Boolean {
        val p = pathHint.orEmpty().trim().lowercase(Locale.US)
        val c = containerHint.orEmpty().trim().lowercase(Locale.US)
        val n = displayName.orEmpty().trim().lowercase(Locale.US)
        return c == "strm" || p.endsWith(".strm") || n.endsWith(".strm")
    }

    fun formatMpvHeaderFields(headers: Map<String, String>): String {
        if (headers.isEmpty()) return ""
        return headers.entries
            .filter { it.key.isNotBlank() && it.value.isNotBlank() }
            .joinToString(",") { (k, v) ->
                "${k.trim()}: ${v.trim().replace(",", " ")}"
            }
    }
}

/**
 * Pure Kotlin watch statistics analytics for the rich dashboard.
 */
object WatchStatsAnalytics {
    data class StatDayInput(
        val dateKey: String,
        val durationSec: Long,
        val itemCount: Int,
        val episodeCount: Int,
        val movieDurationSec: Long = 0L,
        val episodeDurationSec: Long = 0L,
        val hourlySec: Map<Int, Long> = emptyMap(),
        val serverDurationSec: Map<String, Long> = emptyMap()
    )

    data class DailyBarPoint(
        val dateKey: String,
        val shortLabel: String,
        val minutes: Long,
        val itemCount: Int,
        val episodeCount: Int
    )

    data class TimeSlotStat(
        val label: String,
        val minutes: Long,
        val ratio: Float,
        val seconds: Long = minutes * 60L
    )

    data class ServerRankEntry(
        val serverName: String,
        val minutes: Long,
        val ratio: Float,
        val seconds: Long = minutes * 60L
    )

    data class WatchDashboardSummary(
        val totalMinutes: Long,
        val totalItems: Int,
        val totalEpisodes: Int,
        val activeDays: Int,
        val avgMinutesPerActiveDay: Long,
        val currentStreakDays: Int,
        val longestStreakDays: Int,
        val dailyBars: List<DailyBarPoint>,
        val movieMinutes: Long,
        val episodeMinutes: Long,
        val movieRatio: Float,
        val episodeRatio: Float,
        val timeSlots: List<TimeSlotStat>,
        val personaTitle: String,
        val serverRanking: List<ServerRankEntry>
    )

    fun formatCompactDuration(seconds: Long): String = when {
        seconds <= 0L -> "0 分钟"
        seconds < 60L -> "<1 分钟"
        else -> "${seconds / 60L} 分钟"
    }

    fun formatCompactShort(seconds: Long): String = when {
        seconds <= 0L -> "0m"
        seconds < 60L -> "<1m"
        else -> "${seconds / 60L}m"
    }

    fun summarize(
        days: List<StatDayInput>,
        todayKey: String,
        rangeDays: Int?, // 7, 30, 365, or null for all-time
        serverFilter: String? = null
    ): WatchDashboardSummary {
        val sortedAllRaw = days.sortedBy { it.dateKey }
        val filteredRaw = if (rangeDays != null && rangeDays > 0) {
            val cutoff = shiftDateKey(todayKey, -(rangeDays - 1))
            sortedAllRaw.filter { it.dateKey >= cutoff && it.dateKey <= todayKey }
        } else {
            sortedAllRaw
        }

        // Server ranking is always computed from all filtered days so switching filter keeps full ranking visible.
        val serverMap = LinkedHashMap<String, Long>()
        filteredRaw.forEach { d ->
            d.serverDurationSec.forEach { (name, sec) ->
                if (name.isNotBlank() && sec > 0L) {
                    serverMap[name] = (serverMap[name] ?: 0L) + sec
                }
            }
        }
        val serverMax = (serverMap.values.maxOrNull() ?: 0L).coerceAtLeast(1L)
        val serverRanking = serverMap.entries
            .sortedByDescending { it.value }
            .take(5)
            .map { (name, sec) ->
                ServerRankEntry(
                    serverName = name,
                    minutes = sec / 60L,
                    ratio = sec.toFloat() / serverMax.toFloat(),
                    seconds = sec
                )
            }

        val cleanFilter = serverFilter?.trim()?.takeIf { it.isNotBlank() }
        val sortedAll = if (cleanFilter == null) sortedAllRaw else sortedAllRaw.map { d ->
            val srvSec = d.serverDurationSec[cleanFilter] ?: 0L
            val ratio = if (d.durationSec > 0L && srvSec > 0L) {
                (srvSec.toDouble() / d.durationSec.toDouble()).coerceIn(0.0, 1.0)
            } else 0.0
            val projItems = if (srvSec > 0L) {
                if (d.serverDurationSec.size <= 1) d.itemCount.coerceAtLeast(1)
                else (d.itemCount * ratio).toInt().coerceAtLeast(1)
            } else 0
            val projEps = if (srvSec > 0L) {
                if (d.serverDurationSec.size <= 1) d.episodeCount
                else (d.episodeCount * ratio).toInt()
            } else 0
            val projMovieSec = if (srvSec > 0L && d.durationSec > 0L) (d.movieDurationSec * ratio).toLong() else 0L
            val projEpSec = if (srvSec > 0L && d.durationSec > 0L) (d.episodeDurationSec * ratio).toLong() else 0L
            val projHourly = if (srvSec > 0L && d.durationSec > 0L) {
                d.hourlySec.mapValues { (_, hSec) -> (hSec * ratio).toLong() }.filterValues { it > 0L }
            } else emptyMap()
            d.copy(
                durationSec = srvSec,
                itemCount = projItems,
                episodeCount = projEps,
                movieDurationSec = projMovieSec,
                episodeDurationSec = projEpSec,
                hourlySec = projHourly
            )
        }
        val filtered = if (rangeDays != null && rangeDays > 0) {
            val cutoff = shiftDateKey(todayKey, -(rangeDays - 1))
            sortedAll.filter { it.dateKey >= cutoff && it.dateKey <= todayKey }
        } else {
            sortedAll
        }
        val activeList = filtered.filter { it.durationSec > 0L || it.itemCount > 0 }
        val totalSec = filtered.sumOf { it.durationSec.coerceAtLeast(0L) }
        val totalMinutes = totalSec / 60L
        val totalItems = filtered.sumOf { it.itemCount.coerceAtLeast(0) }
        val totalEpisodes = filtered.sumOf { it.episodeCount.coerceAtLeast(0) }
        val activeDays = activeList.size
        val avgMinutes = if (activeDays > 0) totalMinutes / activeDays else 0L

        val activeDatesSet = sortedAll
            .filter { it.durationSec > 0L || it.itemCount > 0 }
            .map { it.dateKey }
            .toSet()

        // Current streak (counting back from today, or yesterday if today has no watch yet)
        var currentStreak = 0
        var probe = if (todayKey in activeDatesSet) todayKey else shiftDateKey(todayKey, -1)
        while (probe in activeDatesSet) {
            currentStreak++
            probe = shiftDateKey(probe, -1)
        }

        // Longest streak across all history
        var longestStreak = 0
        var run = 0
        var prevDate: String? = null
        activeDatesSet.sorted().forEach { d ->
            run = if (prevDate != null && shiftDateKey(prevDate!!, 1) == d) run + 1 else 1
            if (run > longestStreak) longestStreak = run
            prevDate = d
        }

        // Daily bars: last 7 days for week view, last 14 days for others (compact & readable)
        val barCount = if (rangeDays == 7) 7 else 14
        val byKey = filtered.associateBy { it.dateKey }
        val bars = ((barCount - 1) downTo 0).map { offset ->
            val dk = shiftDateKey(todayKey, -offset)
            val d = byKey[dk]
            val short = if (dk.length >= 10) dk.substring(5) else dk
            DailyBarPoint(
                dateKey = dk,
                shortLabel = short,
                minutes = (d?.durationSec ?: 0L) / 60L,
                itemCount = d?.itemCount ?: 0,
                episodeCount = d?.episodeCount ?: 0
            )
        }

        // Movie vs Episode split: always account for legacy unsplit remainder so movieSec + epSec == totalSec
        var movieSec = 0L
        var epSec = 0L
        filtered.forEach { d ->
            val m = d.movieDurationSec.coerceAtLeast(0L)
            val e = d.episodeDurationSec.coerceAtLeast(0L)
            movieSec += m
            epSec += e
            val accounted = m + e
            if (d.durationSec > accounted) {
                val remainder = d.durationSec - accounted
                if (d.episodeCount > 0 && d.itemCount > 0) {
                    val epFrac = (d.episodeCount.toFloat() / d.itemCount.toFloat()).coerceIn(0f, 1f)
                    val remEp = (remainder * epFrac).toLong()
                    epSec += remEp
                    movieSec += remainder - remEp
                } else {
                    movieSec += remainder
                }
            }
        }
        val splitTotal = (movieSec + epSec).coerceAtLeast(1L)
        val movieRatio = if (movieSec + epSec > 0L) movieSec.toFloat() / splitTotal.toFloat() else 0f
        val episodeRatio = if (movieSec + epSec > 0L) epSec.toFloat() / splitTotal.toFloat() else 0f

        // 5 Time slots
        val slotSec = LongArray(5)
        filtered.forEach { d ->
            d.hourlySec.forEach { (h, sec) ->
                val idx = when (h) {
                    in 0..5 -> 0
                    in 6..11 -> 1
                    in 12..17 -> 2
                    in 18..21 -> 3
                    else -> 4
                }
                slotSec[idx] += sec.coerceAtLeast(0L)
            }
        }
        val slotLabels = listOf("凌晨", "上午", "下午", "晚间", "深夜")
        val maxSlot = (slotSec.maxOrNull() ?: 0L).coerceAtLeast(1L)
        val timeSlots = slotLabels.mapIndexed { i, lbl ->
            TimeSlotStat(
                label = lbl,
                minutes = slotSec[i] / 60L,
                ratio = if (slotSec[i] > 0L) slotSec[i].toFloat() / maxSlot.toFloat() else 0f,
                seconds = slotSec[i]
            )
        }
        val peakSlotIdx = slotSec.indices.maxByOrNull { slotSec[it] } ?: -1
        val personaTitle = when {
            totalMinutes == 0L -> "观影萌新"
            slotSec.sum() == 0L && episodeRatio >= 0.65f -> "连续追剧党"
            slotSec.sum() == 0L && movieRatio >= 0.65f -> "沉浸影迷"
            slotSec.sum() == 0L -> "光影探索家"
            peakSlotIdx == 0 || peakSlotIdx == 4 -> "深夜影迷"
            peakSlotIdx == 3 -> "晚间追剧党"
            peakSlotIdx == 2 -> "午后光影客"
            peakSlotIdx == 1 -> "早鸟鉴片人"
            else -> "全天候影迷"
        }

        return WatchDashboardSummary(
            totalMinutes = totalMinutes,
            totalItems = totalItems,
            totalEpisodes = totalEpisodes,
            activeDays = activeDays,
            avgMinutesPerActiveDay = avgMinutes,
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            dailyBars = bars,
            movieMinutes = movieSec / 60L,
            episodeMinutes = epSec / 60L,
            movieRatio = movieRatio,
            episodeRatio = episodeRatio,
            timeSlots = timeSlots,
            personaTitle = personaTitle,
            serverRanking = serverRanking
        )
    }

    private fun shiftDateKey(dateKey: String, deltaDays: Int): String {
        val parts = dateKey.split("-")
        if (parts.size != 3) return dateKey
        val y = parts[0].toIntOrNull() ?: return dateKey
        val m = parts[1].toIntOrNull() ?: return dateKey
        val d = parts[2].toIntOrNull() ?: return dateKey
        val cal = java.util.Calendar.getInstance()
        cal.clear()
        cal.set(y, m - 1, d, 12, 0, 0)
        cal.add(java.util.Calendar.DAY_OF_YEAR, deltaDays)
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(java.util.Calendar.YEAR),
            cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH)
        )
    }
}

object AssSurfaceSizeLogic {
    fun renderPixelLimit(widthPx: Int, heightPx: Int): Int =
        (widthPx.coerceAtLeast(1).toLong() * heightPx.coerceAtLeast(1))
            .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    fun resolveValidSurfaceSize(
        assOverlayW: Int,
        assOverlayH: Int,
        surfaceW: Int,
        surfaceH: Int,
        videoW: Int,
        videoH: Int
    ): Pair<Int, Int>? = when {
        assOverlayW > 0 && assOverlayH > 0 -> assOverlayW to assOverlayH
        surfaceW > 0 && surfaceH > 0 -> surfaceW to surfaceH
        videoW > 0 && videoH > 0 -> videoW to videoH
        else -> null
    }

    /**
     * Resolves the real subtitle MIME and friendly display tag even when Media3 wraps
     * parsed subtitles as `application/x-media3-cues` with the original MIME in `codecs`.
     */
    fun friendlySubtitleCodecLabel(sampleMimeType: String?, codecs: String?): Pair<String, String> {
        val rawMime = sampleMimeType?.trim().orEmpty()
        val rawCodecs = codecs?.trim().orEmpty()
        val effective = if (rawMime.equals("application/x-media3-cues", ignoreCase = true) && rawCodecs.isNotBlank()) {
            rawCodecs
        } else {
            rawMime.ifBlank { rawCodecs }
        }
        val lower = effective.lowercase(Locale.US)
        val tag = when {
            lower == "text/x-ssa" || lower == "text/x-ass" || lower == "application/x-ssa" -> "ASS"
            lower == "application/x-subrip" -> "SRT"
            lower == "text/vtt" -> "VTT"
            lower == "application/pgs" -> "PGS"
            lower == "application/vobsub" -> "VobSub"
            lower == "application/ttml+xml" -> "TTML"
            lower.contains('/') -> effective.substringAfter('/')
            else -> effective
        }
        return effective to tag
    }

    fun isAssMime(sampleMimeType: String?, codecs: String?): Boolean {
        val (effective, _) = friendlySubtitleCodecLabel(sampleMimeType, codecs)
        val lower = effective.lowercase(Locale.US)
        return lower == "text/x-ssa" || lower == "text/x-ass" || lower == "application/x-ssa"
    }
}

/**
 * Pure Kotlin helper for filtering top poster chips in Watch Calendar (`全部 / 已订阅 / 已入库`)
 * so they stay in sync with the episode schedule list below.
 */
/**
 * Pure Kotlin helper for upgrading Emby/Jellyfin image URL quality tiers
 * while preserving logo alpha (format=webp) and non-Emby URLs (Feiniu/TMDB/external).
 */
object PosterQualityLogic {
    const val HERO_PRIMARY_MAX_WIDTH = 1200
    const val HERO_BACKDROP_MAX_WIDTH = 1600
    const val CARD_PRIMARY_MAX_WIDTH = 600
    const val CARD_BACKDROP_MAX_WIDTH = 960

    private val MAX_WIDTH_REGEX = Regex("""([?&])maxWidth=(\d+)""", RegexOption.IGNORE_CASE)
    private val QUALITY_REGEX = Regex("""([?&])quality=(\d+)""", RegexOption.IGNORE_CASE)
    private val FORMAT_WEBP_REGEX = Regex("""([?&])format=webp(?:&|$)""", RegexOption.IGNORE_CASE)

    fun upgradeEmbyImageUrl(
        url: String,
        targetMaxWidth: Int,
        targetQuality: Int = 90,
        stripLossyWebp: Boolean = true
    ): String {
        if (url.isBlank()) return url
        val path = url.substringBefore('?')
        if (!path.contains("/Items/", ignoreCase = true) || !path.contains("/Images/", ignoreCase = true)) {
            return url
        }
        val isLogo = path.contains("/Images/Logo", ignoreCase = true)
        var out = url
        val mwMatch = MAX_WIDTH_REGEX.find(out)
        if (mwMatch != null) {
            val current = mwMatch.groupValues[2].toIntOrNull() ?: 0
            if (current < targetMaxWidth) {
                out = out.replaceRange(mwMatch.range, "${mwMatch.groupValues[1]}maxWidth=$targetMaxWidth")
            }
        } else {
            val sep = if (out.contains('?')) '&' else '?'
            out = "${out}${sep}maxWidth=$targetMaxWidth"
        }
        val qMatch = QUALITY_REGEX.find(out)
        if (qMatch != null) {
            val current = qMatch.groupValues[2].toIntOrNull() ?: 0
            if (current < targetQuality) {
                out = out.replaceRange(qMatch.range, "${qMatch.groupValues[1]}quality=$targetQuality")
            }
        } else {
            val sep = if (out.contains('?')) '&' else '?'
            out = "${out}${sep}quality=$targetQuality"
        }
        if (stripLossyWebp && !isLogo) {
            out = FORMAT_WEBP_REGEX.replace(out) { m ->
                val raw = m.value
                when {
                    raw.startsWith("?") && raw.endsWith("&") -> "?"
                    raw.startsWith("&") && raw.endsWith("&") -> "&"
                    else -> ""
                }
            }
        }
        return out
    }

    fun resolveHeroPrimaryUrl(heroPrimaryUrl: String, primaryUrl: String): String {
        val candidate = heroPrimaryUrl.ifBlank { primaryUrl }
        return upgradeEmbyImageUrl(
            url = candidate,
            targetMaxWidth = HERO_PRIMARY_MAX_WIDTH,
            targetQuality = 92,
            stripLossyWebp = true
        )
    }
}

object CalendarFilterLogic {
    data class ShowFilterEntry(
        val seriesId: String,
        val isSubscribed: Boolean,
        val isInLibrary: Boolean
    )

    data class CalendarShowCandidate(
        val seriesId: String,
        val itemType: String,
        val isEnded: Boolean,
        val isSubscribed: Boolean,
        val isContinuing: Boolean,
        val isInLibrary: Boolean,
        val nextUpcomingAirDate: String?,
        val latestPastAirDate: String?
    )

    fun filterShowIds(
        shows: List<ShowFilterEntry>,
        filterMode: Int
    ): List<String> = when (filterMode) {
        1 -> shows.filter { it.isSubscribed }.map { it.seriesId }
        2 -> shows.filter { it.isInLibrary }.map { it.seriesId }
        else -> shows.map { it.seriesId }
    }

    /**
     * Filters out movies, ended series, and old unsubscribed watched shows that have no episode
     * inside the active calendar window, then orders shows by calendar relevance:
     * 0 = upcoming air date soonest-first, 1 = recent past air date newest-first,
     * 2 = user-subscribed ongoing, 3 = server continuing.
     */
    fun selectAndSortShowIds(
        candidates: List<CalendarShowCandidate>,
        filterMode: Int
    ): List<String> {
        return candidates
            .withIndex()
            .filter { (_, c) ->
                !c.itemType.equals("Movie", ignoreCase = true) &&
                    !c.isEnded &&
                    (c.isSubscribed || c.isContinuing ||
                        !c.nextUpcomingAirDate.isNullOrBlank() ||
                        !c.latestPastAirDate.isNullOrBlank())
            }
            .filter { (_, c) ->
                when (filterMode) {
                    1 -> c.isSubscribed
                    2 -> c.isInLibrary
                    else -> true
                }
            }
            .sortedWith(
                compareBy<IndexedValue<CalendarShowCandidate>>(
                    { (_, c) ->
                        when {
                            !c.nextUpcomingAirDate.isNullOrBlank() -> 0
                            !c.latestPastAirDate.isNullOrBlank() -> 1
                            c.isSubscribed -> 2
                            else -> 3
                        }
                    },
                    { (_, c) ->
                        c.nextUpcomingAirDate?.takeIf { it.isNotBlank() } ?: "9999-99-99"
                    },
                    { (_, c) ->
                        // Descending lexicographical order for ISO dates via inverted chars
                        val d = c.latestPastAirDate?.takeIf { it.isNotBlank() } ?: "0000-00-00"
                        buildString(d.length) { d.forEach { append((Char.MAX_VALUE - it).toChar()) } }
                    },
                    { (_, c) -> if (c.isSubscribed) 0 else 1 },
                    { (idx, _) -> idx }
                )
            )
            .map { (_, c) -> c.seriesId }
    }

    fun resolveSelectedShowId(
        currentSelectedId: String?,
        visibleShowIds: Set<String>
    ): String? = currentSelectedId?.takeIf { it in visibleShowIds }
}

/**
 * Pure Kotlin policy deciding whether a playback stream should use the disk prefetch cache.
 */
object DiskCachePolicyLogic {
    fun shouldUseDiskCache(
        enabled: Boolean,
        wifiOnly: Boolean,
        isUnmeteredWifi: Boolean,
        isLocalUri: Boolean,
        isLoopbackProxy: Boolean,
        uri: String
    ): Boolean {
        if (!enabled) return false
        if (wifiOnly && !isUnmeteredWifi) return false
        if (isLocalUri || isLoopbackProxy) return false
        val lower = uri.lowercase(Locale.US).substringBefore('?').substringBefore('#')
        if (lower.endsWith(".m3u8") || lower.endsWith(".mpd") || lower.endsWith(".ism")) return false
        if (lower.startsWith("content://") || lower.startsWith("file://")) return false
        return true
    }
}

/**
 * Pure Kotlin parser extracting native opening/ending skip timestamps from Feiniu (fnOS Trim Media)
 * `/play/info` JSON responses (supports seconds and milliseconds across common field variants).
 */
object FeiniuSkipSegmentLogic {
    private val INTRO_PAIR_KEYS = listOf(
        "opening_start" to "opening_end",
        "intro_start" to "intro_end",
        "op_start" to "op_end",
        "skip_opening_start" to "skip_opening_end"
    )
    private val OUTRO_PAIR_KEYS = listOf(
        "ending_start" to "ending_end",
        "outro_start" to "outro_end",
        "credits_start" to "credits_end",
        "ed_start" to "ed_end",
        "skip_ending_start" to "skip_ending_end"
    )

    fun parseSkipSegmentsFromJson(rawJson: String): List<Triple<String, Long, Long>> {
        val text = rawJson.trim()
        if (!text.startsWith("{")) return emptyList()
        val numRegex = Regex("""\"([a-zA-Z0-9_]+)\"\s*:\s*(-?\d+(?:\.\d+)?)""")
        val values = HashMap<String, Double>()
        for (m in numRegex.findAll(text)) {
            val key = m.groupValues[1].lowercase(Locale.US)
            val num = m.groupValues[2].toDoubleOrNull() ?: continue
            if (!values.containsKey(key) || (values[key] == 0.0 && num > 0.0)) {
                values[key] = num
            }
        }
        if (values.isEmpty()) return emptyList()
        val durationMs = toMs(
            values["duration_ms"] ?: values["duration"],
            isExplicitMs = values.containsKey("duration_ms")
        )
        val out = mutableListOf<Triple<String, Long, Long>>()

        fun findPair(pairs: List<Pair<String, String>>): Pair<Long, Long>? {
            for ((sKey, eKey) in pairs) {
                val sRaw = values[sKey] ?: continue
                val eRaw = values[eKey] ?: continue
                val isMs = sKey.endsWith("_ms") || eKey.endsWith("_ms") || eRaw > 10_000.0
                val sMs = toMs(sRaw, isMs)
                val eMs = toMs(eRaw, isMs)
                if (sMs >= 0L && eMs > sMs + 2000L) return sMs to eMs
            }
            return null
        }

        findPair(INTRO_PAIR_KEYS)?.let { (s, e) ->
            out.add(Triple("INTRO", s, e))
        } ?: run {
            val skipOp = values["skip_opening"] ?: values["skip_opening_sec"] ?: values["opening_duration"]
            val opMs = toMs(skipOp, isExplicitMs = false)
            if (opMs > 2000L) out.add(Triple("INTRO", 0L, opMs))
        }

        findPair(OUTRO_PAIR_KEYS)?.let { (s, e) ->
            out.add(Triple("OUTRO", s, e))
        } ?: run {
            val skipEd = values["skip_ending"] ?: values["skip_ending_sec"] ?: values["ending_duration"]
            val edMs = toMs(skipEd, isExplicitMs = false)
            if (edMs > 2000L && durationMs > edMs + 5000L) {
                out.add(Triple("OUTRO", durationMs - edMs, durationMs))
            }
        }

        return out
    }

    private fun toMs(raw: Double?, isExplicitMs: Boolean): Long {
        if (raw == null || !raw.isFinite() || raw < 0.0) return -1L
        return if (isExplicitMs) raw.toLong() else (raw * 1000.0).toLong()
    }
}

/**
 * Pure Kotlin fallback chain resolver for calendar episode/show poster thumbnails.
 */
object CalendarPosterLogic {
    fun resolvePosterCandidates(
        epSeriesPoster: String,
        epPrimaryUrl: String,
        epBackdropUrl: String,
        showSeriesPoster: String,
        showPrimaryUrl: String,
        showBackdropUrl: String
    ): List<String> = listOf(
        epSeriesPoster,
        showSeriesPoster,
        epPrimaryUrl,
        showPrimaryUrl,
        showBackdropUrl,
        epBackdropUrl
    ).map { it.trim() }.filter { it.isNotBlank() }.distinct()
}

/**
 * Pure Kotlin policy preventing HDR/Dolby Vision PixelCopy washout on player exit.
 */
object ExitFrameCapturePolicy {
    private val HDR_TOKENS = listOf(
        "hdr", "pq", "hlg", "dolby", "dv", "bt.2020", "bt2020", "st2084", "arib-std-b67"
    )

    fun shouldCaptureLastFrame(
        firstFrameRendered: Boolean,
        hdrHint: String?,
        gamma: String?,
        primaries: String?,
        colormatrix: String?
    ): Boolean {
        if (!firstFrameRendered) return false
        val combined = listOfNotNull(hdrHint, gamma, primaries, colormatrix)
            .joinToString(" ")
            .lowercase(Locale.ROOT)
        if (combined.isBlank()) return true
        return HDR_TOKENS.none { token ->
            if (token == "dv") Regex("""\bdv\b""").containsMatchIn(combined) else combined.contains(token)
        }
    }
}

/**
 * Pure Kotlin three-layer seek bar progress math (played / RAM buffer / disk prefetch cache).
 */
object SeekBarBufferLogic {
    fun computeBarFractions(
        positionMs: Long,
        durationMs: Long,
        ramBufferedMs: Long,
        diskCachedMs: Long,
        diskCacheActive: Boolean
    ): Triple<Float, Float, Float> {
        if (durationMs <= 0L) return Triple(0f, 0f, 0f)
        val safeDur = durationMs.toFloat()
        val playedFrac = (positionMs.coerceAtLeast(0L).toFloat() / safeDur).coerceIn(0f, 1f)
        val ramFrac = (ramBufferedMs.coerceAtLeast(positionMs).toFloat() / safeDur).coerceIn(playedFrac, 1f)
        val diskFrac = if (diskCacheActive) {
            (diskCachedMs.coerceAtLeast(ramBufferedMs).toFloat() / safeDur).coerceIn(ramFrac, 1f)
        } else {
            0f
        }
        return Triple(playedFrac, ramFrac, diskFrac)
    }
}

/**
 * Pure Kotlin helpers for offline download filenames, HTTP Range resume headers, and progress display.
 */
object DownloadStorageLogic {
    fun sanitizeFileName(raw: String, maxLen: Int = 80): String {
        val cleaned = raw
            .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '.', '_')
        if (cleaned.isBlank()) return "prism_video"
        return if (cleaned.length > maxLen) cleaned.substring(0, maxLen).trim(' ', '.', '_') else cleaned
    }

    fun computeProgressFraction(downloadedBytes: Long, totalBytes: Long): Float {
        if (totalBytes <= 0L) return 0f
        return (downloadedBytes.coerceAtLeast(0L).toDouble() / totalBytes.toDouble())
            .toFloat()
            .coerceIn(0f, 1f)
    }

    fun buildResumeRangeHeader(existingBytes: Long): String? =
        if (existingBytes > 0L) "bytes=$existingBytes-" else null

    fun formatSpeedBytesPerSec(bytesPerSec: Long): String = when {
        bytesPerSec <= 0L -> "0 B/s"
        bytesPerSec < 1024L -> "$bytesPerSec B/s"
        bytesPerSec < 1024L * 1024L -> String.format(Locale.US, "%.1f KB/s", bytesPerSec / 1024.0)
        else -> String.format(Locale.US, "%.2f MB/s", bytesPerSec / (1024.0 * 1024.0))
    }
}

/**
 * Pure Kotlin helpers for background disk prefetch progress estimation & subtle HUD badge text.
 */
object DiskPrefetchLogic {
    const val MPV_STARTUP_READAHEAD_SECS = 15
    const val MPV_DISK_CACHE_READAHEAD_SECS = 3600

    fun shouldStartBackgroundPrefetch(
        firstFrameRendered: Boolean,
        playbackReady: Boolean,
        isPaused: Boolean,
        ramAheadMs: Long,
        minRamAheadMs: Long = 4_000L
    ): Boolean {
        if (!playbackReady) return false
        if (isPaused) return true
        return firstFrameRendered && ramAheadMs >= minRamAheadMs
    }

    fun formatCompactPrefetchBadge(cachedBytes: Long, isActive: Boolean): String {
        if (!isActive || cachedBytes < 256L * 1024L) return ""
        val mb = cachedBytes.toDouble() / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(Locale.US, "预读 %.2f GB", mb / 1024.0)
        } else {
            String.format(Locale.US, "预读 %.0f MB", mb)
        }
    }

    data class Media3DiskCacheSnapshot(
        val contiguousEndMs: Long,
        val contiguousForwardBytes: Long,
        val totalCachedBytes: Long,
        val normalizedRanges: List<Pair<Float, Float>>
    )

    fun mergeByteRanges(
        spans: List<Pair<Long, Long>>,
        gapToleranceBytes: Long = 256L * 1024L
    ): List<Pair<Long, Long>> {
        val sorted = spans
            .filter { it.second > it.first && it.second > 0L }
            .map { it.first.coerceAtLeast(0L) to it.second }
            .sortedWith(compareBy({ it.first }, { it.second }))
        if (sorted.isEmpty()) return emptyList()
        val out = ArrayList<Pair<Long, Long>>(sorted.size)
        var curStart = sorted[0].first
        var curEnd = sorted[0].second
        for (i in 1 until sorted.size) {
            val (s, e) = sorted[i]
            if (s <= curEnd + gapToleranceBytes) {
                if (e > curEnd) curEnd = e
            } else {
                out.add(curStart to curEnd)
                curStart = s
                curEnd = e
            }
        }
        out.add(curStart to curEnd)
        return out
    }

    fun computeMedia3DiskCacheState(
        positionMs: Long,
        durationMs: Long,
        ramBufferedMs: Long,
        spans: List<Pair<Long, Long>>,
        totalContentBytes: Long,
        bitrateBps: Long,
        readEndBytes: Long = -1L
    ): Media3DiskCacheSnapshot {
        if (durationMs <= 0L) {
            return Media3DiskCacheSnapshot(
                contiguousEndMs = ramBufferedMs,
                contiguousForwardBytes = 0L,
                totalCachedBytes = 0L,
                normalizedRanges = emptyList()
            )
        }
        val safeBitrate = bitrateBps.coerceAtLeast(1_500_000L)
        val effectiveTotalBytes = if (totalContentBytes > 0L) {
            totalContentBytes
        } else {
            (durationMs.toDouble() * safeBitrate.toDouble() / 8_000.0).toLong().coerceAtLeast(1L)
        }
        val merged = mergeByteRanges(spans, gapToleranceBytes = 0L)
        val totalCachedBytes = merged.sumOf { it.second - it.first }
        val ramEnd = ramBufferedMs.coerceIn(positionMs.coerceIn(0L, durationMs), durationMs)
        // Anchor the variable-bitrate timeline at the actual extractor read head.
        val anchored = readEndBytes > 0L && (totalContentBytes <= 0L || readEndBytes <= totalContentBytes)
        val cursor = if (anchored) readEndBytes else (ramEnd.toDouble() / durationMs * effectiveTotalBytes).toLong()
        fun timeAt(byte: Long): Long {
            val ms = when {
                byte == cursor -> ramEnd.toDouble()
                byte < cursor -> ramEnd * (byte.toDouble() / cursor)
                totalContentBytes > cursor -> ramEnd + (durationMs - ramEnd) *
                    ((byte - cursor).toDouble() / (totalContentBytes - cursor))
                else -> ramEnd + (byte - cursor) * 8000.0 / safeBitrate
            }
            return ms.toLong().coerceIn(0L, durationMs)
        }
        val normalizedRanges = merged.mapNotNull { (start, end) ->
            val sf = timeAt(start).toFloat() / durationMs
            val ef = timeAt(end).toFloat() / durationMs
            if (ef > sf) sf to ef else null
        }
        val hitEnd = merged.firstOrNull { (start, end) -> start <= cursor && cursor < end }?.second ?: cursor
        return Media3DiskCacheSnapshot(timeAt(hitEnd), hitEnd - cursor, totalCachedBytes, normalizedRanges)
    }

    private val MPV_RANGE_OBJ_REGEX = Regex("""\{[^}]*\}""")
    private val MPV_START_REGEX = Regex(""""start"\s*:\s*(-?\d+(?:\.\d+)?)""")
    private val MPV_END_REGEX = Regex(""""end"\s*:\s*(-?\d+(?:\.\d+)?)""")

    fun parseMpvSeekableRanges(rawJson: String?, durationMs: Long): List<Pair<Float, Float>> {
        if (rawJson.isNullOrBlank() || durationMs <= 0L) return emptyList()
        val durSec = durationMs / 1000.0
        val rawPairs = ArrayList<Pair<Long, Long>>()
        for (m in MPV_RANGE_OBJ_REGEX.findAll(rawJson)) {
            val obj = m.value
            val startSec = MPV_START_REGEX.find(obj)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
            val endSec = MPV_END_REGEX.find(obj)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: continue
            if (!startSec.isFinite() || !endSec.isFinite() || endSec <= startSec) continue
            val sMs = (startSec * 1000.0).toLong().coerceIn(0L, durationMs)
            val eMs = (endSec * 1000.0).toLong().coerceIn(0L, durationMs)
            if (eMs > sMs) rawPairs.add(sMs to eMs)
        }
        if (rawPairs.isEmpty()) return emptyList()
        val merged = mergeByteRanges(rawPairs, gapToleranceBytes = 0L)
        return merged.mapNotNull { (s, e) ->
            val sf = ((s / 1000.0) / durSec).toFloat().coerceIn(0f, 1f)
            val ef = ((e / 1000.0) / durSec).toFloat().coerceIn(0f, 1f)
            if (ef - sf >= 0.001f) sf to ef else null
        }
    }
}

/**
 * Pure Kotlin timing curve helpers keeping Home->Detail hero flight 1:1 aligned before cross-fade.
 */
object HeroTransitionMath {
    const val FLIGHT_END_HP = 0.70f
    const val CROSSFADE_START_HP = 0.74f
    const val CROSSFADE_END_HP = 0.94f

    private fun smoothStep(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    fun flightFraction(hp: Float): Float = (hp / FLIGHT_END_HP).coerceIn(0f, 1f)

    fun overlayAlpha(hp: Float, hasTarget: Boolean, isClosing: Boolean): Float {
        if (isClosing && !hasTarget) return 0f
        if (hp <= CROSSFADE_START_HP) return 1f
        val fade = ((hp - CROSSFADE_START_HP) / (CROSSFADE_END_HP - CROSSFADE_START_HP)).coerceIn(0f, 1f)
        return 1f - smoothStep(fade)
    }

    // Use the same progress for opening, predictive back and cancellation.
    // All transitions are strictly phased with zero body-text overlap and zero dead gap.
    fun captionReveal(hp: Float): Float = if (hp >= FLIGHT_END_HP) 1f else 0f
    fun captionArrival(hp: Float): Float = if (hp >= FLIGHT_END_HP) 1f else 0f
    fun secondaryFade(hp: Float): Float = 1f - smoothStep(hp / 0.22f)
    fun detailTextReveal(hp: Float): Float = smoothStep((hp - 0.22f) / 0.36f)

    // Mask home rows completely before detail hero/text appear. Reverse gestures use the same curve.
    fun homeCover(hp: Float): Float = smoothStep(hp / 0.22f)
    fun detailCloseAlpha(hp: Float): Float = smoothStep((hp - 0.32f) / 0.38f)
    fun homeCloseCover(hp: Float): Float = smoothStep(hp / 0.32f)
    fun pagerTextAlpha(offset: Float): Float = smoothStep((.50f - kotlin.math.abs(offset)) / .38f)

    fun detailHeroAlpha(hp: Float): Float = smoothStep((hp - 0.22f) / 0.24f)

    const val SETTLED_POSTER_ZOOM = 1.045f
    const val SETTLED_PORTRAIT_SHIFT_FRACTION = -0.028f
    const val SETTLED_WIDE_SHIFT_FRACTION = -0.016f

    /** 展开到详情页时的轻微聚焦放大（1.00 -> 1.045），详情页常驻同款变换确保零跳变，返回沿同一曲线缩回。 */
    fun posterZoomScale(flightP: Float): Float = 1f + (SETTLED_POSTER_ZOOM - 1f) * flightP.coerceIn(0f, 1f)

    /** 展开到详情页时的轻微上移焦点位移（竖版 -2.8% / 横版 -1.6%），详情页常驻同款位移确保零跳变。 */
    fun posterVerticalShiftFraction(flightP: Float, heroTopAligned: Boolean): Float {
        val t = flightP.coerceIn(0f, 1f)
        return (if (heroTopAligned) SETTLED_PORTRAIT_SHIFT_FRACTION else SETTLED_WIDE_SHIFT_FRACTION) * t
    }
}

/**
 * Pure Kotlin nearest-neighbor ordering for full-batch Home Hero carousel prefetching.
 */
object HeroPrefetchLogic {
    fun orderedPrefetchIndices(
        currentIndex: Int,
        totalCount: Int,
        maxPrefetch: Int = 12
    ): List<Int> {
        if (totalCount <= 1 || maxPrefetch <= 0) return emptyList()
        val safeCur = ((currentIndex % totalCount) + totalCount) % totalCount
        val limit = minOf(totalCount - 1, maxPrefetch)
        val out = ArrayList<Int>(limit)
        val seen = HashSet<Int>(limit + 1).apply { add(safeCur) }
        var step = 1
        while (out.size < limit && step < totalCount) {
            val right = (safeCur + step) % totalCount
            if (seen.add(right)) out.add(right)
            if (out.size >= limit) break
            val left = ((safeCur - step) % totalCount + totalCount) % totalCount
            if (seen.add(left)) out.add(left)
            step++
        }
        return out
    }
}

/**
 * Pure Kotlin integrity guard preventing truncated JPEG/PNG/WebP responses from reaching
 * BitmapFactory (which draws solid black bars at the cut line) or polluting Coil's disk cache.
 */
object ImageIntegrityLogic {
    private val IEND_BYTES = byteArrayOf(0x49, 0x45, 0x4E, 0x44) // "IEND"

    fun isCompleteImageBytes(
        bytes: ByteArray,
        contentType: String?,
        declaredContentLength: Long = -1L
    ): Boolean {
        if (bytes.isEmpty()) return false
        if (declaredContentLength > 0L && bytes.size.toLong() < declaredContentLength) {
            return false
        }
        val ct = contentType.orEmpty().lowercase(Locale.US)
        val isJpeg = (bytes.size >= 2 && (bytes[0].toInt() and 0xFF) == 0xFF && (bytes[1].toInt() and 0xFF) == 0xD8) ||
            ct.contains("jpeg") || ct.contains("jpg")
        if (isJpeg) {
            if (bytes.size < 4) return false
            var end = bytes.size - 1
            var zeros = 0
            while (end >= 1 && bytes[end] == 0.toByte() && zeros < 16) {
                end--
                zeros++
            }
            if (end >= 1 && (bytes[end - 1].toInt() and 0xFF) == 0xFF && (bytes[end].toInt() and 0xFF) == 0xD9) {
                return true
            }
            val start = (bytes.size - 16).coerceAtLeast(0)
            for (i in bytes.size - 2 downTo start) {
                if ((bytes[i].toInt() and 0xFF) == 0xFF && (bytes[i + 1].toInt() and 0xFF) == 0xD9) {
                    return true
                }
            }
            return false
        }
        val isPng = bytes.size >= 8 &&
            (bytes[0].toInt() and 0xFF) == 0x89 &&
            bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x4E.toByte() &&
            bytes[3] == 0x47.toByte()
        if (isPng) {
            if (bytes.size < 20) return false
            val start = (bytes.size - 24).coerceAtLeast(8)
            for (i in start..bytes.size - 4) {
                if (bytes[i] == IEND_BYTES[0] &&
                    bytes[i + 1] == IEND_BYTES[1] &&
                    bytes[i + 2] == IEND_BYTES[2] &&
                    bytes[i + 3] == IEND_BYTES[3]
                ) {
                    return true
                }
            }
            return false
        }
        val isWebp = bytes.size >= 12 &&
            bytes[0] == 'R'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == 'F'.code.toByte() &&
            bytes[8] == 'W'.code.toByte() && bytes[9] == 'E'.code.toByte() &&
            bytes[10] == 'B'.code.toByte() && bytes[11] == 'P'.code.toByte()
        if (isWebp) {
            val chunkSize = (bytes[4].toLong() and 0xFFL) or
                ((bytes[5].toLong() and 0xFFL) shl 8) or
                ((bytes[6].toLong() and 0xFFL) shl 16) or
                ((bytes[7].toLong() and 0xFFL) shl 24)
            return bytes.size.toLong() >= chunkSize + 8L
        }
        return true
    }
}

/**
 * Pure Kotlin server ping classification so untested (-1) and timed-out (-2) servers are never
 * mistakenly counted as reachable in speed-test summaries.
 */
object ServerPingSummaryLogic {
    const val PING_UNTESTED = -1L
    const val PING_UNREACHABLE = -2L

    fun isReachable(pingMs: Long): Boolean = pingMs >= 0L

    fun summarize(pingsMs: List<Long>): Pair<Int, Int> =
        pingsMs.count { isReachable(it) } to pingsMs.size
}

/**
 * Pure Kotlin helper matching exit collapse rotation direction to the active landscape display rotation.
 */
object ExitTransitionAngleLogic {
    // Surface.ROTATION_270 == 3
    fun resolveCollapseStartAngle(displayRotation: Int): Float =
        if (displayRotation == 3) -90f else 90f
}

/**
 * Pure Kotlin scheduler and batch selector for periodic Home Hero carousel refresh.
 */
object HeroBatchRefreshLogic {
    fun needsInitialLoad(hasHeroes: Boolean, hasShelves: Boolean) = !hasHeroes && !hasShelves

    const val DEFAULT_AUTO_REFRESH_INTERVAL_MS: Long = 10L * 60L * 1000L

    fun shouldAutoRefresh(
        lastRefreshElapsedMs: Long,
        nowElapsedMs: Long,
        intervalMs: Long = DEFAULT_AUTO_REFRESH_INTERVAL_MS,
        isHeroVisible: Boolean,
        isUserInteracting: Boolean,
        hasActiveServer: Boolean
    ): Boolean {
        if (!hasActiveServer || !isHeroVisible || isUserInteracting) return false
        if (lastRefreshElapsedMs <= 0L || nowElapsedMs < lastRefreshElapsedMs) return false
        return (nowElapsedMs - lastRefreshElapsedMs) >= intervalMs.coerceAtLeast(1L)
    }

    fun remainingDelayMs(
        lastRefreshElapsedMs: Long,
        nowElapsedMs: Long,
        intervalMs: Long = DEFAULT_AUTO_REFRESH_INTERVAL_MS
    ): Long {
        val safeInterval = intervalMs.coerceAtLeast(1L)
        if (lastRefreshElapsedMs <= 0L || nowElapsedMs < lastRefreshElapsedMs) return safeInterval
        val elapsed = nowElapsedMs - lastRefreshElapsedMs
        return (safeInterval - elapsed).coerceAtLeast(0L)
    }

    fun <T> selectNextBatch(
        candidates: List<T>,
        idOf: (T) -> String,
        excludeIds: Set<String>,
        targetSize: Int
    ): List<T> {
        if (candidates.isEmpty() || targetSize <= 0) return emptyList()
        val unique = candidates.distinctBy(idOf)
        val fresh = unique.filter { idOf(it) !in excludeIds }
        val repeated = unique.filter { idOf(it) in excludeIds }
        val out = ArrayList<T>(minOf(targetSize, unique.size))
        for (item in fresh) {
            if (out.size >= targetSize) break
            out.add(item)
        }
        if (out.size < targetSize) {
            for (item in repeated) {
                if (out.size >= targetSize) break
                out.add(item)
            }
        }
        return out
    }
}

/**
 * Pure Kotlin candidate ranking and JSON rate extraction for cookie-free public Douban APIs.
 */
object DoubanPublicLogic {
    data class DoubanSearchCandidate(
        val id: String,
        val title: String,
        val year: Int?,
        val targetType: String,
        val typeName: String,
        val inlineScore: Double?
    )

    private val ABSTRACT_RATE_REGEX = Regex(""""rate"\s*:\s*"?([0-9]+(?:\.[0-9]+)?)"?""")
    private val TV_TYPE_HINTS = listOf("电视剧", "剧集", "综艺", "番剧", "动漫")

    private fun normalized(v: String): String = v.lowercase().filter { it.isLetterOrDigit() }

    private fun isVideoCandidate(cand: DoubanSearchCandidate): Boolean {
        val tt = cand.targetType.trim().lowercase()
        val tn = cand.typeName.trim()
        if (tt in setOf("movie", "tv", "show")) return true
        return tn.contains("电影") || TV_TYPE_HINTS.any { tn.contains(it) }
    }

    private fun isTvCandidate(cand: DoubanSearchCandidate): Boolean {
        val tt = cand.targetType.trim().lowercase()
        val tn = cand.typeName.trim()
        return tt == "tv" || tt == "show" || TV_TYPE_HINTS.any { tn.contains(it) }
    }

    fun selectBestCandidate(
        candidates: List<DoubanSearchCandidate>,
        query: String,
        year: Int?,
        preferTv: Boolean?
    ): DoubanSearchCandidate? {
        val qTrim = query.trim()
        if (qTrim.isEmpty() || candidates.isEmpty()) return null
        val isImdb = qTrim.startsWith("tt", ignoreCase = true) && qTrim.length >= 6
        val targetNorm = normalized(qTrim)
        var best: DoubanSearchCandidate? = null
        var bestRank = Int.MIN_VALUE

        candidates.forEachIndexed { idx, cand ->
            if (cand.id.isBlank() || !isVideoCandidate(cand)) return@forEachIndexed
            var rank = if (isImdb) {
                100 - idx * 5
            } else {
                val tNorm = normalized(cand.title)
                if (targetNorm.isBlank() || tNorm.isBlank()) return@forEachIndexed
                when {
                    tNorm == targetNorm -> 120
                    targetNorm.length >= 2 && tNorm.contains(targetNorm) -> 70
                    tNorm.length >= 2 && targetNorm.contains(tNorm) -> 55
                    else -> return@forEachIndexed
                }
            }
            if (!isImdb && year != null && cand.year != null) {
                val diff = kotlin.math.abs(cand.year - year)
                if (diff > 2) return@forEachIndexed
                rank += when (diff) {
                    0 -> 100
                    1 -> 55
                    else -> 20
                }
            }
            if (preferTv != null) {
                val isTv = isTvCandidate(cand)
                rank += if (isTv == preferTv) 40 else -20
            }
            if (cand.inlineScore != null && cand.inlineScore.isFinite() && cand.inlineScore in 0.01..10.0) {
                rank += 5
            }
            if (rank > bestRank) {
                bestRank = rank
                best = cand
            }
        }
        return best
    }

    fun parseSubjectAbstractRate(rawJson: String?): Double? {
        if (rawJson.isNullOrBlank()) return null
        val match = ABSTRACT_RATE_REGEX.find(rawJson) ?: return null
        val score = match.groupValues.getOrNull(1)?.toDoubleOrNull() ?: return null
        return score.takeIf { it.isFinite() && it > 0.0 && it <= 10.0 }
    }
}

/** Sample decoder counters during uninterrupted playback, ignoring the first window after each reset. */
internal class SustainedFrameDrops {
    private var start = -1L
    private var rendered = 0
    private var dropped = 0
    private var ready = false
    private var streak = 0

    fun reset() {
        start = -1L
        ready = false
        streak = 0
    }

    fun sample(now: Long, renderedTotal: Int, droppedTotal: Int): Boolean {
        val elapsed = now - start
        if (start < 0 || elapsed !in 0L..3500L || renderedTotal < rendered || droppedTotal < dropped) {
            reset()
        } else if (elapsed < 2000L) {
            return false
        } else {
            val lost = droppedTotal - dropped
            val frames = renderedTotal - rendered + lost
            streak = if (ready && lost >= 5 && lost * 10L >= frames) streak + 1 else 0
            ready = true
        }
        start = now
        rendered = renderedTotal
        dropped = droppedTotal
        return streak == 3
    }
}

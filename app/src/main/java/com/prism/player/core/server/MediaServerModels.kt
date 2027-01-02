package com.prism.player.core.server

import java.util.Locale
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

enum class ServerProtocol(val label: String) {
    JELLYFIN("Jellyfin"),
    EMBY("Emby"),
    FEINIU("飞牛影视")
}

enum class LibrarySortOrder(val label: String, val apiValue: String) {
    DESCENDING("降序", "Descending"),
    ASCENDING("升序", "Ascending")
}

enum class LibrarySortMode(
    val label: String,
    val sortBy: String,
    val defaultOrder: LibrarySortOrder = LibrarySortOrder.DESCENDING
) {
    DATE_LAST_CONTENT_ADDED("最后一集添加日期", "DateLastContentAdded,DateCreated", LibrarySortOrder.DESCENDING),
    DATE_CREATED("加入时间", "DateCreated,SortName", LibrarySortOrder.DESCENDING),
    TITLE("按名称", "SortName", LibrarySortOrder.ASCENDING),
    PREMIERE_DATE("上映日期", "PremiereDate,ProductionYear,SortName", LibrarySortOrder.DESCENDING),
    YEAR("年份", "ProductionYear,PremiereDate,SortName", LibrarySortOrder.DESCENDING),
    RATING("按评分", "CommunityRating,SortName", LibrarySortOrder.DESCENDING),
    CRITIC_RATING("影评人评分", "CriticRating,SortName", LibrarySortOrder.DESCENDING),
    OFFICIAL_RATING("家长分级", "OfficialRating,SortName", LibrarySortOrder.ASCENDING),
    DATE_PLAYED("播放日期", "DatePlayed,SortName", LibrarySortOrder.DESCENDING),
    RUNTIME("播放时长", "Runtime,SortName", LibrarySortOrder.DESCENDING),
    RANDOM("随机", "Random", LibrarySortOrder.DESCENDING)
}

data class MediaServerConfig(
    val id: String,
    val name: String,
    val protocol: ServerProtocol,
    val baseUrl: String,
    val username: String,
    val userId: String,
    val accessToken: String,
    val lastPingMs: Long = -1L,
    val movieCount: Int = 0,
    val seriesCount: Int = 0,
    val episodeCount: Int = 0,
    val lastActiveAtMs: Long = 0L,
    /** 模块四：多条备用线路（主线路 baseUrl + 备用线路，如 IPv4 直连备用） */
    val backupUrls: List<String> = emptyList(),
    /** 0 = 主线路，1..N = 第 N 条备用线路 */
    val activeLineIndex: Int = 0,
    /** STRM 直链 / 路径前缀替换开关与规则（起播 URL 前缀 from → to） */
    val strmRewriteEnabled: Boolean = false,
    val strmRewriteFrom: String = "",
    val strmRewriteTo: String = "",
    /** STRM 极速直连：跳过服务端 /PlaybackInfo 探测，直接构造静态流地址减少起播耗时与网盘风控 */
    val strmSkipPlaybackInfo: Boolean = false,
    /** 自定义播放 User-Agent（留空使用棱镜默认 UA） */
    val customUserAgent: String = "",
    /** 自定义附加 HTTP 请求头（每行一项 `Key: Value`，如 Referer / Cookie） */
    val customHttpHeaders: String = "",
    /** 302 重定向开关：true = 播放内核直接跟随 302；false = 起播前先解析跳转后的最终直链再交给播放内核 */
    val follow302: Boolean = true,
    val publicServerId: String = "",
    val serverIcon: String = "",
    val autoFailover: Boolean = true,
    val remark: String = ""
) {
    val displayName: String
        get() {
            val label = name.trim()
            return if (label.isEmpty() || label.startsWith("${protocol.label} · ") ||
                label.contains("://") || label.matches(Regex("""[^ ]+:\d+(/.*)?"""))) protocol.label else label
        }

    // Poster and backdrop URLs are built repeatedly from the same immutable config.
    private val normalizedLines: List<String> by lazy {
        val primary = normalizeServerBaseUrl(baseUrl)
        val primaryScheme = when {
            primary.startsWith("http://", ignoreCase = true) -> "http"
            primary.startsWith("https://", ignoreCase = true) -> "https"
            else -> null
        }
        val normalizedBackups = backupUrls.map { normalizeServerBaseUrl(it, fallbackScheme = primaryScheme) }
        // Preserve indices of invalid saved lines.
        listOf(primary) + normalizedBackups
    }

    fun allLines(): List<String> = normalizedLines

    fun nextValidLineIndex(): Int? {
        val lines = allLines()
        val start = activeLineIndex.takeIf { lines.getOrNull(it)?.isNotEmpty() == true }
            ?: lines.indexOfFirst { it.isNotEmpty() }
        return (1 until lines.size).asSequence().map { (start + it) % lines.size }
            .firstOrNull { lines[it].isNotEmpty() }
    }

    fun effectiveBaseUrl(): String {
        val lines = allLines()
        return lines.getOrNull(activeLineIndex)?.takeIf { it.isNotEmpty() }
            ?: lines.firstOrNull { it.isNotEmpty() }.orEmpty()
    }
}

fun normalizeServerBaseUrl(raw: String, fallbackScheme: String? = null): String {
    val input = raw.trim().trimEnd('/')
    if (raw.trim().endsWith("://")) return ""
    if (input.isEmpty() || input.any { it.isWhitespace() || it.isISOControl() || it in "\\?#" }) return ""
    val explicit = input.substringBefore("://", "").lowercase(Locale.US)
    if ("://" in input && explicit != "http" && explicit != "https") return ""
    val rest = input.substringAfter("://")
    val authority = rest.substringBefore('/')
    if (authority.isEmpty() || '@' in authority) return ""
    val bareV6 = !authority.startsWith('[') && authority.count { it == ':' } > 1
    val hostPort = if (bareV6) "[$authority]" else authority
    if (hostPort.endsWith(':')) return ""
    val path = rest.removePrefix(authority)
    val host = "https://$hostPort$path".toHttpUrlOrNull()?.host ?: return ""
    val port = hostPort.substringAfterLast(':', "").toIntOrNull()
    val numeric = host.all { it.isDigit() || it == '.' }
    val ip = if (numeric) host.split('.').mapNotNull { it.toIntOrNull() } else emptyList()
    if (numeric && (ip.size != 4 || ip.any { it !in 0..255 })) return ""
    val local = host == "localhost" || host.endsWith(".local") || host.endsWith(".lan") ||
        (numeric && (ip[0] == 10 || ip[0] == 127 || (ip[0] == 192 && ip[1] == 168) ||
            (ip[0] == 172 && ip[1] in 16..31))) ||
        (':' in host && (host == "::1" || host.startsWith("fc") || host.startsWith("fd") || host.startsWith("fe80:")))
    val scheme = when {
        explicit.isNotEmpty() -> explicit
        port == 443 || port == 8443 || port == 8920 || port == 5667 -> "https"
        port == 80 || port == 8096 || port == 8097 || port == 5666 -> "http"
        local -> "http"
        fallbackScheme.equals("http", true) -> "http"
        else -> "https"
    }
    return "$scheme://$hostPort$path"
}

data class MediaLibraryView(
    val id: String,
    val name: String,
    val collectionType: String,
    val imageUrl: String
)

data class MediaPerson(
    val id: String,
    val name: String,
    val role: String = "",
    val type: String = "Actor",
    val imageUrl: String? = null
)

data class MediaProviderIds(
    val imdbId: String? = null,
    val tmdbId: String? = null,
    val doubanId: String? = null
)

data class MediaExternalLink(
    val name: String,
    val url: String
)

data class MediaStreamDetail(
    val type: String,
    val displayTitle: String,
    val codec: String? = null,
    val language: String? = null,
    val channels: String? = null,
    val profile: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val frameRate: Double? = null,
    val bitDepth: Int? = null,
    val videoRange: String? = null,
    val colorSpace: String? = null,
    val pixelFormat: String? = null,
    val bitrateBps: Long? = null,
    val sampleRate: Int? = null,
    val isDefault: Boolean = false,
    val isExternal: Boolean = false,
    val title: String? = null,
    val isInterlaced: Boolean? = null,
    val colorPrimaries: String? = null,
    val level: String? = null,
    val aspectRatio: String? = null,
    val channelCount: Int? = null,
    val isForced: Boolean = false,
    val displayLanguage: String? = null
)

data class MediaTechSpecs(
    val resolutionLabel: String? = null,
    val hdrLabel: String? = null,
    val fpsLabel: String? = null,
    val fileSizeLabel: String? = null,
    val bitDepth: Int? = null,
    val videoCodecLabel: String? = null,
    val audioLabel: String? = null,
    val container: String? = null,
    val mediaSourceId: String? = null,
    val directStreamUrl: String? = null,
    val isIso: Boolean = false
) {
    val badges: List<String>
        get() = listOfNotNull(
            resolutionLabel,
            hdrLabel,
            videoCodecLabel,
            fpsLabel,
            if (isIso) "BD-ISO" else container?.uppercase()?.takeIf { it.isNotBlank() && it != "UNKNOWN" },
            fileSizeLabel
        ).distinct()

    val compactSummary: String
        get() = listOfNotNull(resolutionLabel, hdrLabel, fileSizeLabel, container?.uppercase()).joinToString(" · ")
}

data class MediaSeason(
    val id: String,
    val name: String,
    val indexNumber: Int,
    val episodeCount: Int
)

data class MediaLibraryShelf(
    val view: MediaLibraryView,
    val totalCount: Int,
    val items: List<MediaItem>
)

data class PagedMediaResult(
    val items: List<MediaItem>,
    val totalCount: Int
)

data class AggregatedServerSource(
    val server: MediaServerConfig,
    val item: MediaItem,
    val specsSummary: String
)

data class MediaVersionOption(
    val id: String,
    val server: MediaServerConfig,
    val item: MediaItem,
    val mediaSourceId: String?,
    val versionName: String,
    val techSpecs: MediaTechSpecs,
    val bitrateMbps: Double? = null,
    val sizeBytes: Long = 0L,
    val filePath: String? = null,
    val streamDetails: List<MediaStreamDetail> = emptyList()
) {
    val resolutionRank: Int
        get() {
            val res = techSpecs.resolutionLabel?.uppercase(Locale.US).orEmpty()
            return when {
                res.contains("8K") || res.contains("4320") -> 4320
                res.contains("4K") || res.contains("2160") -> 2160
                res.contains("2K") || res.contains("1440") -> 1440
                res.contains("1080") -> 1080
                res.contains("720") -> 720
                res.contains("480") -> 480
                else -> 0
            }
        }

    val hasDolbyVision: Boolean
        get() = techSpecs.hdrLabel?.uppercase(Locale.US)?.contains("DV") == true

    val hasHdr: Boolean
        get() {
            val h = techSpecs.hdrLabel?.uppercase(Locale.US).orEmpty()
            return h.contains("HDR") || h.contains("DV") || h.contains("HLG")
        }

    val hasAtmos: Boolean
        get() = streamDetails.any {
            it.type.equals("Audio", true) &&
                (it.displayTitle.contains("Atmos", ignoreCase = true) ||
                    it.displayTitle.contains("TrueHD", ignoreCase = true))
        } || techSpecs.audioLabel?.contains("ATMOS", ignoreCase = true) == true ||
            techSpecs.audioLabel?.contains("TRUEHD", ignoreCase = true) == true

    val specBadges: List<String>
        get() = buildList {
            techSpecs.resolutionLabel?.let { add(it) }
            if (hasDolbyVision) add(techSpecs.hdrLabel ?: "DV")
            else techSpecs.hdrLabel?.let { add(it) }
            techSpecs.videoCodecLabel?.let { add(it) }
            if (techSpecs.audioLabel?.contains("ATMOS", true) == true ||
                streamDetails.any { it.type.equals("Audio", true) && it.displayTitle.contains("Atmos", true) }
            ) {
                add("Atmos")
            } else if (techSpecs.audioLabel?.contains("TRUEHD", true) == true) {
                add("TrueHD")
            }
            if (techSpecs.isIso) add("BD-ISO")
        }.distinct()

    val metaLine: String
        get() = buildList {
            val container = if (techSpecs.isIso) "ISO" else techSpecs.container?.uppercase(Locale.US)
            if (!container.isNullOrBlank() && container != "UNKNOWN") add(container)
            val sizeText = when {
                sizeBytes >= 1024L * 1024L * 1024L ->
                    String.format(Locale.US, "%.2f GB", sizeBytes / (1024.0 * 1024.0 * 1024.0))
                sizeBytes >= 1024L * 1024L ->
                    String.format(Locale.US, "%.0f MB", sizeBytes / (1024.0 * 1024.0))
                !techSpecs.fileSizeLabel.isNullOrBlank() -> techSpecs.fileSizeLabel
                else -> null
            }
            if (!sizeText.isNullOrBlank()) add(sizeText)
            if (bitrateMbps != null && bitrateMbps > 0.0) {
                add(String.format(Locale.US, "%.1f Mbps", bitrateMbps))
            }
        }.joinToString(" · ")
}

data class MediaItem(
    val id: String,
    val name: String,
    val type: String,
    val overview: String = "",
    val year: Int? = null,
    val rating: Double? = null,
    val runTimeTicks: Long = 0L,
    val playbackPositionTicks: Long = 0L,
    val seriesId: String? = null,
    val seriesName: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val backdropUrl: String = "",
    val heroBackdropUrl: String = "",
    val primaryUrl: String = "",
    val heroPrimaryUrl: String = "",
    val logoUrl: String? = null,
    val primaryTag: String? = null,
    val backdropTag: String? = null,
    val logoTag: String? = null,
    val officialRating: String? = null,
    val criticRating: Int? = null,
    val premiereDate: String? = null,
    val episodeCount: Int? = null,
    val seasonCount: Int? = null,
    val techSpecs: MediaTechSpecs? = null,
    val people: List<MediaPerson> = emptyList(),
    val providerIds: MediaProviderIds = MediaProviderIds(),
    val externalLinks: List<MediaExternalLink> = emptyList(),
    val filePath: String? = null,
    val bitrateMbps: Double? = null,
    val streamDetails: List<MediaStreamDetail> = emptyList(),
    val mediaVersions: List<MediaVersionOption> = emptyList(),
    val serverId: String = "",
    val genres: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val isPlayed: Boolean = false,
    val isFavorite: Boolean = false,
    val posterUpdateCount: Int = 0,
    val isMissingEpisode: Boolean = false,
    val seriesPoster: String = "",
    val lastPlayedAtMs: Long = 0L,
    val episodeBackdrop: String = "",
    val seasonPoster: String = "",
    val seriesStatus: String? = null,
    val dateCreated: String? = null,
    val canDownload: Boolean? = null
) {
    val durationMs: Long get() = runTimeTicks / 10_000L
    val resumeMs: Long get() = playbackPositionTicks / 10_000L
    val runtimeMinutes: Int get() = (durationMs / 60_000L).toInt()
    val remainingMinutes: Int
        get() = ((durationMs - resumeMs).coerceAtLeast(0L) / 60_000L).toInt()
    val progress: Float
        get() = if (durationMs > 0L) (resumeMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val subtitleLine: String
        get() = when {
            !seriesName.isNullOrBlank() && seasonNumber != null && episodeNumber != null ->
                "S$seasonNumber · E$episodeNumber"
            year != null && genres.isNotEmpty() -> "$year · ${genres.take(2).joinToString(" / ")}"
            year != null -> "$year"
            genres.isNotEmpty() -> genres.take(2).joinToString(" / ")
            else -> type
        }
}

sealed class DownloadResolveResult {
    data class Allowed(val source: com.prism.player.core.player.MediaSource) : DownloadResolveResult()
    data class Denied(val reason: String) : DownloadResolveResult()
    data class Failed(val reason: String) : DownloadResolveResult()
}

package com.prism.player.core.disc

import android.content.Context
import android.net.Uri
import android.util.Log
import com.prism.player.core.network.EntryOriginTag
import com.prism.player.core.network.PRISM_CORE_USER_AGENT
import com.prism.player.core.network.sameOrigin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale

enum class DiscKind {
    BD_ISO,
    DVD_ISO,
    BDMV_FOLDER,
    DVD_FOLDER,
    NONE
}

/**
 * 双重 ISO 识别（模块一）：
 *  1) 元数据线索：MediaSource.Container / Path / techSpecs.isIso / 名称后缀；
 *  2) 魔数探测：HTTP Range 读取偏移 0x8000 起 64KB，命中 CD001 / BEA01 / NSR02 / NSR03
 *     （ISO9660 主卷描述符 / UDF BEA01 / NSR02 / NSR03）即判定为蓝光原盘镜像。
 * Emby/Jellyfin 的 /Videos/{Id}/stream 直链不含 .iso 后缀，因此绝不能只靠后缀判断。
 */
object IsoMagicProbe {
    private const val TAG = "PrismISO"
    const val PROBE_OFFSET = 0x8000L
    const val PROBE_LENGTH = 64 * 1024
    private val MAGICS = listOf("CD001", "BEA01", "NSR02", "NSR03")
    private val NON_DISC_CONTAINERS = setOf(
        "mkv", "matroska", "mp4", "isom", "m4v", "mov", "webm", "avi", "flv", "wmv",
        "m3u8", "hls", "mpd", "dash", "asf", "rmvb"
    )
    private val ISO_CONTAINERS = setOf("iso", "bd-iso", "bdiso")
    private val DVD_ISO_CONTAINERS = setOf("dvd-iso", "dvdiso")
    private val ISO_TOKEN_REGEX = Regex(
        """(?:^|[\s._\-\[\]()/\\])(bd-?iso|iso)(?:$|[\s._\-\[\]()/\\])""",
        RegexOption.IGNORE_CASE
    )

    /**
     * 零开销纯内存光盘类型识别：区分蓝光 ISO、DVD ISO、BDMV 文件夹与 DVD 文件夹，
     * 兼容 Emby/Jellyfin/STRM 常见字段与带 `?sign=` 的直链路径。
     * 注意：`container` 使用精确 token 匹配（不匹配 MP4 的 `isom`），
     * 仅在无显式非光盘容器/扩展名时才对名称启用词边界 `ISO` 正则。
     */
    fun detectDiscKind(
        container: String? = null,
        path: String? = null,
        name: String? = null,
        videoType: String? = null,
        isoType: String? = null,
        fallbackPath: String? = null
    ): DiscKind {
        val tokens = container?.lowercase(Locale.US)?.trim().orEmpty()
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val vType = videoType?.trim()?.lowercase(Locale.US).orEmpty()
        val iType = isoType?.trim()?.lowercase(Locale.US).orEmpty()
        val cleanPath = path?.substringBefore('?')?.trim().orEmpty()
        val cleanFallback = fallbackPath?.substringBefore('?')?.trim().orEmpty()
        val cleanName = name?.substringBefore('?')?.trim().orEmpty()
        val isDvdHint = iType == "dvd" || vType == "dvd" || tokens.any { it in DVD_ISO_CONTAINERS }

        // 1) Explicit IsoType
        if (iType == "dvd") return DiscKind.DVD_ISO
        if (iType == "bluray" || iType == "blu-ray") return DiscKind.BD_ISO

        // 2) Exact container tokens (never matches MP4 "isom")
        if (tokens.any { it in DVD_ISO_CONTAINERS }) return DiscKind.DVD_ISO
        if (tokens.any { it in ISO_CONTAINERS }) {
            return if (isDvdHint) DiscKind.DVD_ISO else DiscKind.BD_ISO
        }

        // 3) Path / fallbackPath suffix & disc folder structure
        for (p in listOf(cleanPath, cleanFallback)) {
            if (p.isEmpty()) continue
            val lower = p.lowercase(Locale.US)
            if (lower.endsWith(".iso")) {
                return if (isDvdHint) DiscKind.DVD_ISO else DiscKind.BD_ISO
            }
            if (lower.contains("/bdmv/") || lower.contains("\\bdmv\\")) {
                return DiscKind.BDMV_FOLDER
            }
            if (lower.contains("/video_ts/") || lower.contains("\\video_ts\\")) {
                return DiscKind.DVD_FOLDER
            }
        }

        // 4) VideoType semantics in Emby/Jellyfin
        when (vType) {
            "iso" -> return DiscKind.BD_ISO
            "bluray", "blu-ray" -> return DiscKind.BDMV_FOLDER
            "dvd" -> return DiscKind.DVD_FOLDER
        }

        // 5) Word-boundary regex only when no explicit non-disc container/extension is present
        val hasExplicitNonDiscContainer = tokens.isNotEmpty() && tokens.all { it in NON_DISC_CONTAINERS }
        val hasNonDiscExt = listOf(cleanPath, cleanFallback, cleanName).any { raw ->
            raw.lowercase(Locale.US).substringAfterLast('.', missingDelimiterValue = "") in NON_DISC_CONTAINERS
        }
        if (!hasExplicitNonDiscContainer && !hasNonDiscExt) {
            val lastSegment = cleanPath.substringAfterLast('/').substringAfterLast('\\')
            for (candidate in listOf(cleanName, lastSegment)) {
                if (candidate.isEmpty()) continue
                if (candidate.endsWith(".iso", ignoreCase = true) || ISO_TOKEN_REGEX.containsMatchIn(candidate)) {
                    return if (isDvdHint) DiscKind.DVD_ISO else DiscKind.BD_ISO
                }
            }
        }
        return DiscKind.NONE
    }

    /**
     * 零开销纯内存元数据 ISO 识别：仅对真正的 ISO 镜像（BD_ISO / DVD_ISO）返回 true。
     */
    fun detectIsIsoMetadata(
        container: String? = null,
        path: String? = null,
        name: String? = null,
        videoType: String? = null,
        isoType: String? = null,
        fallbackPath: String? = null
    ): Boolean = detectDiscKind(
        container = container,
        path = path,
        name = name,
        videoType = videoType,
        isoType = isoType,
        fallbackPath = fallbackPath
    ).let { it == DiscKind.BD_ISO || it == DiscKind.DVD_ISO }

    /** 明确为非光盘常规封装时返回 true，跳过起播前的串行 64KB Range 探测，避免拖慢 Emby/Jellyfin 秒开。 */
    fun isDefinitelyNonDiscContainer(
        containerHint: String = "",
        pathHint: String = "",
        displayName: String = "",
        uri: String = ""
    ): Boolean {
        val cLower = containerHint.lowercase(Locale.US).trim()
        if (cLower.isNotEmpty()) {
            val tokens = cLower.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (tokens.any {
                    it in ISO_CONTAINERS || it in DVD_ISO_CONTAINERS ||
                        it.contains("bluray") || it.contains("blu-ray") ||
                        it.contains("bdmv") || it == "ts" || it == "m2ts" ||
                        it == "mpegts" || it == "udf"
                }
            ) {
                return false
            }
            if (tokens.isNotEmpty() && tokens.all { it in NON_DISC_CONTAINERS }) {
                return true
            }
        }
        val candidates = listOf(pathHint, displayName, uri.substringBefore('?'))
        for (raw in candidates) {
            val ext = raw.lowercase(Locale.US).substringAfterLast('.', missingDelimiterValue = "")
            if (ext in setOf("iso", "m2ts", "ts", "mpls")) return false
            if (ext in NON_DISC_CONTAINERS) return true
        }
        return false
    }

    /**
     * 仅基于元数据判断是否应进入蓝光 ISO/UDF 桥接链路（与 [detectDiscKind] 口径统一）。
     * DVD_ISO / BDMV_FOLDER / DVD_FOLDER 均返回 false，避免误走蓝光 UDF 解析。
     */
    fun looksLikeDiscByMetadata(
        isIsoHint: Boolean,
        displayName: String,
        uri: String,
        containerHint: String = "",
        pathHint: String = ""
    ): Boolean {
        val kind = detectDiscKind(
            container = containerHint,
            path = pathHint,
            name = displayName,
            fallbackPath = uri
        )
        if (kind == DiscKind.BD_ISO) return true
        if (kind == DiscKind.DVD_ISO || kind == DiscKind.BDMV_FOLDER || kind == DiscKind.DVD_FOLDER) {
            return false
        }
        val tokens = containerHint.lowercase(Locale.US).trim()
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.any { it == "udf" }) return true
        if (isIsoHint && !isDefinitelyNonDiscContainer(containerHint, pathHint, displayName, uri)) {
            return true
        }
        return false
    }

    fun hasIsoMagic(bytes: ByteArray): Boolean {
        if (bytes.size < 5) return false
        val text = String(bytes, Charsets.ISO_8859_1)
        return MAGICS.any { text.contains(it) }
    }

    /** HTTP Range 探测：读取 [PROBE_OFFSET] 起 [PROBE_LENGTH] 字节并做魔数匹配（含 1 次超时/IO 重试）。 */
    suspend fun probeRemote(
        client: OkHttpClient,
        url: String,
        headers: Map<String, String> = emptyMap()
    ): Boolean = withContext(Dispatchers.IO) {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return@withContext false
        val end = PROBE_OFFSET + PROBE_LENGTH - 1
        for (attempt in 1..2) {
            val startMs = System.currentTimeMillis()
            val result = runCatching {
                val reqBuilder = Request.Builder()
                    .url(url)
                    .tag(EntryOriginTag::class.java, EntryOriginTag(url))
                    .header("Range", "bytes=$PROBE_OFFSET-$end")
                    .header("Accept-Encoding", "identity")
                var hasUa = false
                headers.forEach { (k, v) ->
                    if (v.isBlank()) return@forEach
                    if (k.equals("Authorization", ignoreCase = true) && !sameOrigin(url, url)) return@forEach
                    if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
                    reqBuilder.header(k, v)
                }
                if (!hasUa) reqBuilder.header("User-Agent", PRISM_CORE_USER_AGENT)
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val cost = System.currentTimeMillis() - startMs
                    if (!resp.isSuccessful) {
                        Log.w("PrismHUD", "[ISO-PROBE] attempt=$attempt HTTP ${resp.code} (${cost}ms)")
                        return@use false
                    }
                    val body = resp.body ?: return@use false
                    val source = body.source()
                    if (resp.code == 206) {
                        val buf = ByteArray(PROBE_LENGTH)
                        var read = 0
                        while (read < PROBE_LENGTH) {
                            val n = source.read(buf, read, PROBE_LENGTH - read)
                            if (n <= 0) break
                            read += n
                        }
                        val hit = read >= 5 && hasIsoMagic(if (read == PROBE_LENGTH) buf else buf.copyOf(read))
                        Log.i("PrismHUD", "[ISO-PROBE] attempt=$attempt 206 read=${read}B hit=$hit (${cost}ms)")
                        return@use hit
                    } else {
                        var remaining = PROBE_OFFSET
                        val discard = ByteArray(8192)
                        while (remaining > 0) {
                            val n = source.read(discard, 0, minOf(discard.size.toLong(), remaining).toInt())
                            if (n <= 0) break
                            remaining -= n
                        }
                        if (remaining > 0) return@use false
                        val buf = ByteArray(PROBE_LENGTH)
                        var read = 0
                        while (read < PROBE_LENGTH) {
                            val n = source.read(buf, read, PROBE_LENGTH - read)
                            if (n <= 0) break
                            read += n
                        }
                        val hit = read >= 5 && hasIsoMagic(if (read == PROBE_LENGTH) buf else buf.copyOf(read))
                        Log.i("PrismHUD", "[ISO-PROBE] attempt=$attempt 200 read=${read}B hit=$hit (${cost}ms)")
                        return@use hit
                    }
                }
            }
            if (result.isSuccess) return@withContext result.getOrDefault(false)
            val err = result.exceptionOrNull()
            val cost = System.currentTimeMillis() - startMs
            Log.w("PrismHUD", "[ISO-PROBE] attempt=$attempt 失败 (${cost}ms): ${err?.javaClass?.simpleName}: ${err?.message}")
            Log.w(TAG, "ISO 魔数探测失败 attempt=$attempt: ${err?.javaClass?.simpleName}: ${err?.message}")
            if (attempt == 1) kotlinx.coroutines.delay(250L)
        }
        false
    }

    /** 本地 content:// 或 file:// 探测（同样读取 0x8000 偏移 64KB）。 */
    suspend fun probeLocal(context: Context, uri: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = Uri.parse(uri)
            if (parsed.scheme == "file") {
                val f = java.io.File(parsed.path ?: return@withContext false)
                if (!f.exists() || f.length() < PROBE_OFFSET + 64) return@withContext false
                java.io.RandomAccessFile(f, "r").use { raf ->
                    raf.seek(PROBE_OFFSET)
                    val buf = ByteArray(minOf(PROBE_LENGTH.toLong(), f.length() - PROBE_OFFSET).toInt())
                    val n = raf.read(buf)
                    n >= 5 && hasIsoMagic(if (n == buf.size) buf else buf.copyOf(n))
                }
            } else {
                val pfd = context.contentResolver.openFileDescriptor(parsed, "r")
                    ?: return@withContext false
                LocalPfdSource(pfd).use { src ->
                    if (src.totalSize < PROBE_OFFSET + 64) return@use false
                    hasIsoMagic(src.readRange(PROBE_OFFSET, PROBE_LENGTH))
                }
            }
        }.getOrElse { err ->
            Log.w(TAG, "本地 ISO 魔数探测失败: ${err.message}")
            false
        }
    }
}
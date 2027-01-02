package com.prism.player.core.metadata

import com.prism.player.core.network.PRISM_CORE_USER_AGENT
import android.content.Context
import android.util.Log
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.prism.player.ui.theme.LocalIsDarkTheme
import com.prism.player.ui.theme.LocalVisualStyle
import com.prism.player.ui.theme.VisualStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import androidx.compose.ui.graphics.ColorMatrix

data class BadgeRule(
    val matchKey: String,
    val pattern: String = "",
    val label: String = "",
    val bgHex: String = "#11131A",
    val textHex: String = "#FFFFFF",
    val borderHex: String = "",
    val iconUrl: String = ""
)

data class BadgePack(
    val id: String,
    val name: String,
    val description: String = "",
    val isBuiltIn: Boolean = false,
    val sourceUrl: String = "",
    val rules: List<BadgeRule> = emptyList()
)

data class ResolvedBadgeStyle(
    val label: String,
    val bgColor: Color,
    val textColor: Color,
    val borderColor: Color,
    val iconUrl: String,
    val isIconPrimary: Boolean = false,
    val iconTint: Color? = null
)

/**
 * v0.12.0：媒体徽章包管理器
 * - 极简黑白/深墨线框矢量质感默认徽章包（告别红绿蓝实心大方块）
 * - 支持社区 JSON 的 groups color/borderColor 继承（如 kingsizew/badges 的 #000000 黑底白图标）
 * - 预编译正则缓存 + 解析结果内存缓存 + 自定义包列表内存单例缓存（滚动 120fps 零掉帧）
 */
object BadgePackManager {
    val revision = androidx.compose.runtime.mutableIntStateOf(0)
    private const val PREFS = "prism_badge_packs"
    private const val KEY_CUSTOM_PACKS = "custom_packs_json"
    const val SPECTRUM_PACK_ID = "builtin_prism_spectrum"
    const val BORDERLESS_TYPE_PACK_ID = "builtin_prism_borderless"
    const val MONO_VECTOR_PACK_ID = "builtin_prism_mono"
    const val DEFAULT_PACK_ID = SPECTRUM_PACK_ID

    fun isBuiltInBorderlessPack(packId: String): Boolean =
        packId == BORDERLESS_TYPE_PACK_ID || packId == MONO_VECTOR_PACK_ID

    fun isBuiltInFullSpecPack(packId: String): Boolean =
        packId == SPECTRUM_PACK_ID || packId == BORDERLESS_TYPE_PACK_ID || packId == MONO_VECTOR_PACK_ID

    private val ARRAY_KEYS = listOf(
        "rules", "badges", "icons", "filters", "items", "data", "list", "tags", "mediaBadges", "badgeList"
    )
    private val META_KEYS = setOf(
        "id", "name", "title", "packName", "description", "desc", "version",
        "author", "homepage", "website", "repo", "baseUrl", "baseURL", "base_url",
        "iconBaseUrl", "groups", "schema", "\$schema", "updatedAt", "createdAt"
    )
    private val NORM_REGEX = Regex("[\\s._-]+")
    private val ALIAS_GROUPS: List<List<String>> = listOf(
        listOf("4k", "2160p", "2160", "uhd", "4k ultra hd", "4kultrahd"),
        listOf("1080p", "1080", "fhd", "1080p full hd", "1080pfullhd"),
        listOf("720p", "720", "hd", "720p hd", "720phd"),
        listOf("480p", "480", "sd", "480p sd", "480psd"),
        listOf("dolby vision", "dolbyvision", "dolby-vision", "dovi", "dv"),
        listOf("hdr10+", "hdr10plus", "hdr10", "hdr"),
        listOf("sdr"),
        listOf("10bit", "10-bit", "10 bit", "main10", "main 10"),
        listOf("12bit", "12-bit", "12 bit", "main12", "main 12"),
        listOf("blu-ray", "bluray", "blu-ray disc", "bluraydisc", "bdmv", "bd"),
        listOf("iso", "bd-iso", "bdiso"),
        listOf("remux", "bdremux"),
        listOf("web-dl", "webdl", "webrip", "web"),
        listOf("dts-hd", "dtshd", "dts-hd ma", "dtshdma", "dts-x", "dtsx", "dts"),
        listOf("atmos", "dolby atmos"),
        listOf("truehd", "true hd", "dolby truehd"),
        listOf("ddp", "dd+", "eac3", "e-ac-3", "e-ac3", "dolby digital+", "dolby digital plus"),
        listOf("dd", "ac3", "ac-3", "dolby digital"),
        listOf("aac", "mp4a"),
        listOf("flac"),
        listOf("opus"),
        listOf("hevc", "h265", "h.265", "x265"),
        listOf("h264", "h.264", "avc", "x264"),
        listOf("av1", "av01"),
        listOf("7.1", "71", "8ch", "7.1 audio", "71audio", "7.1audio"),
        listOf("5.1", "51", "6ch", "5.1 audio", "51audio", "5.1audio"),
        listOf("2.0", "20", "stereo", "2ch", "2.0 audio", "20audio", "2.0audio")
    )

    // 零卡顿内存缓存
    @Volatile
    private var cachedCustomPacks: List<BadgePack>? = null
    private val regexCache = ConcurrentHashMap<String, Regex>()
    private val badRegexPatterns = ConcurrentHashMap.newKeySet<String>()
    private val styleCache = ConcurrentHashMap<String, ResolvedBadgeStyle>()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    /** 流光色阶：100% 原创全彩缎面实心微章，画质光谱阶梯 + 全图标覆盖 */
    val spectrumPack = BadgePack(
        id = SPECTRUM_PACK_ID,
        name = "流光色阶",
        description = "全彩缎面画质色阶微章，分级图标清晰醒目",
        isBuiltIn = true,
        rules = emptyList()
    )

    /** 无界字标：100% 原创零外框影院级单行严格对齐纯排版字标 */
    val borderlessTypePack = BadgePack(
        id = BORDERLESS_TYPE_PACK_ID,
        name = "无界字标",
        description = "零外框单行对齐纯排版字标，随深浅主题自适应",
        isBuiltIn = true,
        rules = emptyList()
    )

    /** 线性图徽：100% 原创矢量线性图标 + 单色排版，全套无底框 */
    val monoVectorPack = BadgePack(
        id = MONO_VECTOR_PACK_ID,
        name = "线性图徽",
        description = "极简线性图标配单色文字，随深浅主题切换",
        isBuiltIn = true,
        rules = emptyList()
    )

    val defaultPack: BadgePack = spectrumPack

    fun builtInPacks(): List<BadgePack> = listOf(
        spectrumPack,
        borderlessTypePack,
        monoVectorPack
    )

    fun loadAllPacks(context: Context): List<BadgePack> = builtInPacks() + loadCustomPacks(context)

    fun loadCustomPacks(context: Context): List<BadgePack> {
        cachedCustomPacks?.let { return it }
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_PACKS, null) ?: return emptyList<BadgePack>().also { cachedCustomPacks = it }
        val parsed = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> parseStoredPack(arr.optJSONObject(i)) }
        }.getOrDefault(emptyList())
        cachedCustomPacks = parsed
        return parsed
    }

    fun exportCustomPacksJson(context: Context): JSONArray {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_PACKS, null).orEmpty()
        return runCatching { if (raw.isBlank()) JSONArray() else JSONArray(raw) }.getOrDefault(JSONArray())
    }

    fun importCustomPacksJson(context: Context, arr: JSONArray): Int {
        val parsed = (0 until arr.length()).mapNotNull { i -> parseStoredPack(arr.optJSONObject(i)) }
        if (parsed.isNotEmpty() || arr.length() == 0) {
            saveCustomPacks(context, parsed)
        }
        return parsed.size
    }

    fun getPackById(context: Context, packId: String): BadgePack {
        if (packId == "builtin_prism_text" || packId == "builtin_prism_frosted") return spectrumPack
        return loadAllPacks(context).firstOrNull { it.id == packId } ?: defaultPack
    }

    /** 拉取远程徽章包 JSON 并打印脱敏诊断日志到 PrismHUD。 */
    suspend fun importFromUrl(context: Context, rawUrl: String): Result<BadgePack> = withContext(Dispatchers.IO) {
        runCatching {
            val normalizedUrl = normalizeRemoteUrl(rawUrl.trim())
            require(normalizedUrl.startsWith("http://", true) || normalizedUrl.startsWith("https://", true)) {
                "请输入有效的 http:// 或 https:// JSON 链接"
            }
            val req = Request.Builder()
                .url(normalizedUrl)
                .header("User-Agent", PRISM_CORE_USER_AGENT)
                .get()
                .build()
            val (code, bodyText) = httpClient.newCall(req).execute().use { resp ->
                resp.code to resp.body?.string().orEmpty()
            }
            Log.i("PrismHUD", "[BADGE-IMPORT] HTTP $code len=${bodyText.length}")
            if (code !in 200..299) error("远程拉取失败 (HTTP $code)")

            val baseDir = normalizedUrl.substringBefore('?').substringBeforeLast('/') + "/"
            val guessName = normalizedUrl.substringAfterLast('/').substringBefore('?')
                .removeSuffix(".json")
                .ifBlank { "远程徽章包" }
            val pack = importJsonPack(
                context = context,
                rawJson = bodyText,
                sourceUrl = rawUrl.trim(),
                fallbackName = guessName,
                baseUrlHint = baseDir
            ).getOrThrow()
            Log.i("PrismHUD", "[BADGE-IMPORT] 解析成功: name=${pack.name}, rules=${pack.rules.size}, withIcon=${pack.rules.count { it.iconUrl.isNotBlank() }}")
            pack
        }.onFailure { err ->
            Log.w("PrismHUD", "[BADGE-IMPORT] 失败: ${err.message}")
        }
    }

    /** 容错解析：兼容 JSONArray、JSONObject、groups 配色继承、数组键、嵌套分类对象及相对图标路径。 */
    fun importJsonPack(
        context: Context,
        rawJson: String,
        sourceUrl: String = "",
        fallbackName: String = "自定义徽章包",
        baseUrlHint: String = ""
    ): Result<BadgePack> = runCatching {
        val cleaned = rawJson.trim().removePrefix("\uFEFF").trim()
        require(cleaned.isNotEmpty()) { "JSON 内容为空" }
        val parsedRoot = runCatching { JSONTokener(cleaned).nextValue() }
            .getOrElse { error("JSON 语法解析失败：${it.message}") }

        val effectiveBaseDir = baseUrlHint.ifBlank {
            if (sourceUrl.startsWith("http://", true) || sourceUrl.startsWith("https://", true)) {
                normalizeRemoteUrl(sourceUrl).substringBefore('?').substringBeforeLast('/') + "/"
            } else ""
        }

        val pack = when (parsedRoot) {
            is JSONArray -> {
                val rules = parseRulesArray(parsedRoot, effectiveBaseDir, emptyMap())
                require(rules.isNotEmpty()) { "数组格式 JSON 中未识别到有效规则（前 80 字：${cleaned.take(80)}）" }
                BadgePack(
                    id = "custom_${UUID.randomUUID().toString().take(8)}",
                    name = fallbackName.ifBlank { "远程徽章包" },
                    description = "数组格式 JSON（${rules.size} 条规则）",
                    isBuiltIn = false,
                    sourceUrl = sourceUrl,
                    rules = rules
                )
            }
            is JSONObject -> {
                val declaredBase = listOf("baseUrl", "baseURL", "base_url", "iconBaseUrl")
                    .firstNotNullOfOrNull { parsedRoot.optString(it).trim().takeIf { u -> u.startsWith("http", true) } }
                    ?.let { if (it.endsWith("/")) it else "$it/" }
                    ?: effectiveBaseDir

                // 提取 groups 样式映射（groupId -> colorHex to borderHex），确保如 kingsizew/badges 的黑底 #000000 正确继承
                val groupStyleMap = mutableMapOf<String, Pair<String, String>>()
                parsedRoot.optJSONArray("groups")?.let { groupsArr ->
                    for (i in 0 until groupsArr.length()) {
                        val g = groupsArr.optJSONObject(i) ?: continue
                        val gid = g.optString("id").trim()
                        if (gid.isEmpty()) continue
                        val gColor = g.optString("color", g.optString("tagColor", "")).trim()
                        val gBorder = g.optString("borderColor", "").trim()
                        if (gColor.isNotEmpty() || gBorder.isNotEmpty()) {
                            groupStyleMap[gid] = gColor to gBorder
                        }
                    }
                }

                val collected = mutableListOf<BadgeRule>()
                for (arrKey in ARRAY_KEYS) {
                    val arr = parsedRoot.optJSONArray(arrKey)
                    if (arr != null) {
                        collected.addAll(parseRulesArray(arr, declaredBase, groupStyleMap))
                    }
                }
                if (collected.isEmpty()) {
                    collectRulesRecursive(parsedRoot, declaredBase, groupStyleMap, collected, depth = 0)
                }
                val deduped = collected.distinctBy { "${it.matchKey.lowercase(Locale.US)}|${it.pattern}|${it.iconUrl}|${it.bgHex}" }
                if (deduped.isEmpty()) {
                    val keys = parsedRoot.keys().asSequence().take(12).joinToString(", ")
                    error("未识别到徽章规则（顶层字段：[$keys]）")
                }
                val packName = listOf("name", "title", "packName")
                    .firstNotNullOfOrNull { parsedRoot.optString(it).trim().takeIf(String::isNotEmpty) }
                    ?: fallbackName
                val desc = parsedRoot.optString("description", parsedRoot.optString("desc", "")).trim()
                val customId = parsedRoot.optString("id").trim().ifBlank { "custom_${UUID.randomUUID().toString().take(8)}" }
                BadgePack(
                    id = customId,
                    name = packName,
                    description = desc.ifBlank { "${deduped.size} 条规则" },
                    isBuiltIn = false,
                    sourceUrl = sourceUrl,
                    rules = deduped
                )
            }
            else -> error("JSON 根节点须为对象 {...} 或数组 [...]")
        }

        val updated = loadCustomPacks(context).filterNot { it.id == pack.id } + pack
        saveCustomPacks(context, updated)
        pack
    }

    fun deleteCustomPack(context: Context, packId: String) {
        val updated = loadCustomPacks(context).filterNot { it.id == packId }
        saveCustomPacks(context, updated)
    }

    fun sampleJsonTemplate(): String = """
        {
          "name": "我的自定义徽章包",
          "description": "兼容对象/数组/嵌套分类/groups 配色继承/正则与 SVG 图标",
          "rules": [
            { "match": "Dolby", "label": "Dolby Vision", "tagColor": "#000000", "textColor": "#FFFFFF", "borderColor": "#3F4656" },
            { "match": "4K", "label": "4K ULTRA HD", "tagColor": "#11131A", "textColor": "#FFFFFF" },
            { "match": "Atmos", "tagColor": "#000000", "textColor": "#FFFFFF" },
            { "match": "Blu-ray", "tagColor": "#181C26", "textColor": "#FFFFFF" }
          ]
        }
    """.trimIndent()

    private fun normalizeRemoteUrl(url: String): String {
        if (url.contains("github.com/", ignoreCase = true) && url.contains("/blob/", ignoreCase = true)) {
            return url
                .replace("https://github.com/", "https://raw.githubusercontent.com/")
                .replace("/blob/", "/")
        }
        if (url.contains("pastebin.com/", ignoreCase = true) && !url.contains("/raw/", ignoreCase = true)) {
            val id = url.substringAfterLast('/').substringBefore('?')
            if (id.isNotBlank()) return "https://pastebin.com/raw/$id"
        }
        return url
    }

    private fun resolveIconUrl(raw: String, baseDir: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        if (t.startsWith("http://", true) || t.startsWith("https://", true)) return t
        if (t.startsWith("//")) return "https:$t"
        val looksLikeIconFile = t.contains(".svg", true) || t.contains(".png", true) ||
            t.contains(".webp", true) || t.contains(".jpg", true) || t.contains(".jpeg", true)
        if (baseDir.isNotBlank() && (looksLikeIconFile || t.startsWith("./") || t.startsWith("/"))) {
            return if (t.startsWith("/")) {
                val origin = Regex("^https?://[^/]+").find(baseDir)?.value.orEmpty()
                "$origin$t"
            } else {
                baseDir + t.removePrefix("./")
            }
        }
        return ""
    }

    private fun saveCustomPacks(context: Context, list: List<BadgePack>) {
        cachedCustomPacks = list
        styleCache.clear()
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("description", p.description)
                    put("sourceUrl", p.sourceUrl)
                    put("rules", JSONArray().apply {
                        p.rules.forEach { r ->
                            put(
                                JSONObject().apply {
                                    put("match", r.matchKey)
                                    put("pattern", r.pattern)
                                    put("label", r.label)
                                    put("bg", r.bgHex)
                                    put("text", r.textHex)
                                    put("border", r.borderHex)
                                    put("iconUrl", r.iconUrl)
                                }
                            )
                        }
                    })
                }
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_CUSTOM_PACKS, arr.toString()).apply()
        revision.intValue++
    }

    private fun parseStoredPack(obj: JSONObject?): BadgePack? {
        if (obj == null) return null
        val rulesArr = obj.optJSONArray("rules") ?: return null
        val rules = parseRulesArray(rulesArr, "", emptyMap())
        return BadgePack(
            id = obj.optString("id", "custom_${UUID.randomUUID().toString().take(8)}"),
            name = obj.optString("name", "自定义徽章包").trim().ifBlank { "自定义徽章包" },
            description = obj.optString("description", "").trim(),
            isBuiltIn = false,
            sourceUrl = obj.optString("sourceUrl", "").trim(),
            rules = rules
        )
    }

    private fun collectRulesRecursive(
        obj: JSONObject,
        baseDir: String,
        groupStyleMap: Map<String, Pair<String, String>>,
        out: MutableList<BadgeRule>,
        depth: Int
    ) {
        if (depth > 4) return
        val localBase = listOf("baseUrl", "baseURL", "base_url", "iconBaseUrl")
            .firstNotNullOfOrNull { obj.optString(it).trim().takeIf { u -> u.startsWith("http", true) } }
            ?.let { if (it.endsWith("/")) it else "$it/" }
            ?: baseDir

        val iter = obj.keys()
        while (iter.hasNext()) {
            val key = iter.next()
            if (key in META_KEYS) continue
            val value = obj.opt(key) ?: continue
            when (value) {
                is JSONArray -> out.addAll(parseRulesArray(value, localBase, groupStyleMap))
                is JSONObject -> {
                    if (looksLikeRuleObject(value)) {
                        parseSingleRuleObject(value, localBase, groupStyleMap, fallbackMatchKey = key)?.let { out.add(it) }
                    } else {
                        collectRulesRecursive(value, localBase, groupStyleMap, out, depth + 1)
                    }
                }
                is String -> {
                    val icon = resolveIconUrl(value, localBase)
                    if (icon.isNotBlank()) {
                        out.add(BadgeRule(matchKey = key, iconUrl = icon, bgHex = "#11131A", textHex = "#FFFFFF"))
                    } else if (value.trim().startsWith("#")) {
                        out.add(BadgeRule(matchKey = key, bgHex = value.trim(), textHex = "#FFFFFF"))
                    }
                }
            }
        }
    }

    private fun looksLikeRuleObject(o: JSONObject): Boolean {
        val ruleIndicators = listOf(
            "iconUrl", "icon", "imageURL", "imageUrl", "imgSrc", "img", "image", "url", "src", "svg", "iconURL", "logoUrl", "logo", "asset",
            "bg", "bgHex", "bgColor", "tagColor", "background", "backgroundColor", "pattern", "regex", "match", "tag", "light", "dark"
        )
        return ruleIndicators.any { o.has(it) }
    }

    private fun parseRulesArray(
        arr: JSONArray,
        baseDir: String,
        groupStyleMap: Map<String, Pair<String, String>>
    ): List<BadgeRule> = buildList {
        for (i in 0 until arr.length()) {
            val raw = arr.opt(i) ?: continue
            if (raw is JSONObject) {
                parseSingleRuleObject(raw, baseDir, groupStyleMap)?.let { add(it) }
            }
        }
    }

    private fun parseSingleRuleObject(
        r: JSONObject,
        baseDir: String,
        groupStyleMap: Map<String, Pair<String, String>>,
        fallbackMatchKey: String = ""
    ): BadgeRule? {
        val pattern = listOf("pattern", "regex")
            .firstNotNullOfOrNull { r.optString(it).trim().takeIf(String::isNotEmpty) }
            .orEmpty()
        val key = listOf("match", "key", "tag", "keyword", "id", "code", "name", "title")
            .firstNotNullOfOrNull { r.optString(it).trim().takeIf(String::isNotEmpty) }
            ?: fallbackMatchKey.trim().ifBlank { pattern }
        if (key.isEmpty()) return null
        val label = listOf("label", "text", "title", "displayName", "name")
            .firstNotNullOfOrNull { k ->
                val v = r.optString(k).trim()
                if (v.isNotEmpty() && !(k == "text" && v.startsWith("#"))) v else null
            }.orEmpty()
        val gid = r.optString("groupId").trim()
        val gStyle = groupStyleMap[gid]
        val bg = listOf("tagColor", "bg", "bgHex", "bgColor", "background", "backgroundColor", "color")
            .firstNotNullOfOrNull { k ->
                r.optString(k).trim().takeIf {
                    it.startsWith("#") || (it.length in 6..8 && it.all { c -> c.isDigit() || c.lowercaseChar() in 'a'..'f' })
                }
            } ?: gStyle?.first?.takeIf { it.startsWith("#") }
            ?: "#11131A"
        val txt = listOf("textHex", "textColor", "fg", "fgColor", "text")
            .firstNotNullOfOrNull { k -> r.optString(k).trim().takeIf { it.startsWith("#") } }
            ?: "#FFFFFF"
        val border = listOf("border", "borderHex", "borderColor")
            .firstNotNullOfOrNull { k -> r.optString(k).trim().takeIf { it.startsWith("#") } }
            ?: gStyle?.second?.takeIf { it.startsWith("#") }
            ?: ""
        val icon = listOf("iconUrl", "icon", "imageURL", "imageUrl", "imgSrc", "img", "image", "url", "src", "svg", "iconURL", "logoUrl", "logo", "asset", "dark", "light")
            .firstNotNullOfOrNull { k -> resolveIconUrl(r.optString(k), baseDir).takeIf(String::isNotEmpty) }
            ?: ""
        return BadgeRule(
            matchKey = key,
            pattern = pattern,
            label = label,
            bgHex = bg,
            textHex = txt,
            borderHex = border,
            iconUrl = icon
        )
    }

    fun matchMedia(pack: BadgePack, raw: String, existing: List<String>): List<String> {
        val known = existing.mapNotNull { tag -> bestRule(pack, tag) }.toSet()
        val simple = raw.take(2048).lowercase(Locale.US).replace(NORM_REGEX, "")
        return pack.rules.asSequence().filter { it !in known }.filter { rule ->
            val key = rule.matchKey.lowercase(Locale.US).replace(NORM_REGEX, "")
            (key.length >= 3 && simple.contains(key)) ||
                (rule.pattern.isNotBlank() && ruleMatchesTag(rule, raw.take(2048)))
        }.map { it.matchKey }.distinct().take(8).toList()
    }

    fun hasIconRule(pack: BadgePack, tag: String): Boolean {
        return bestRule(pack, tag)?.iconUrl?.isNotBlank() == true
    }

    /** 供设置页预览与徽章包校验使用的标准影音核心规格槽位（与流影一致） */
    val STANDARD_SPEC_SLOTS: List<String> = listOf(
        "4K", "1080P", "720P", "480P",
        "REMUX", "Blu-ray", "WEB-DL", "WEBRip",
        "Dolby Vision", "HDR10+", "HDR10", "HDR", "HLG", "SDR", "10bit",
        "TrueHD", "Atmos", "DTS:X", "DTS-HD MA", "DTS-HD", "DTS",
        "Dolby Digital+", "Dolby Digital", "FLAC", "OPUS", "AAC",
        "7.1", "5.1", "2.0",
        "AV1", "HEVC", "AVC"
    )

    private val TIER_NUMBERED_RULE_REGEX = Regex("""^(web|remux|blu-?ray)\s*\d+$""", RegexOption.IGNORE_CASE)

    private fun isTierNumberedRule(rule: BadgeRule): Boolean {
        val lbl = rule.label.trim()
        val key = rule.matchKey.trim()
        return TIER_NUMBERED_RULE_REGEX.matches(lbl) || TIER_NUMBERED_RULE_REGEX.matches(key)
    }

    private fun bestRule(pack: BadgePack, tag: String): BadgeRule? {
        val lowerTag = tag.lowercase(Locale.US).trim()
        val normTag = lowerTag.replace(NORM_REGEX, "")
        if (normTag.isBlank()) return null

        val nonTierRules = pack.rules.filterNot { isTierNumberedRule(it) }

        // 1) 精确匹配 rule.label 或 rule.matchKey（如 "WEB-DL", "BluRay", "4K", "HEVC", "DD+"）
        nonTierRules.firstOrNull { r ->
            val nl = r.label.lowercase(Locale.US).replace(NORM_REGEX, "")
            val nk = r.matchKey.lowercase(Locale.US).replace(NORM_REGEX, "")
            nl == normTag || nk == normTag
        }?.let { return it }

        // 2) 同义词组精确相等匹配（绝不做模糊包含，避免 "WEB 1"/"BLU-RAY 1" 抢命中）
        val matchingGroups = ALIAS_GROUPS.filter { grp ->
            grp.any { alias ->
                val na = alias.replace(NORM_REGEX, "")
                lowerTag == alias || normTag == na
            }
        }
        if (matchingGroups.isNotEmpty()) {
            nonTierRules.firstOrNull { r ->
                val rl = r.label.lowercase(Locale.US).trim()
                val rnl = rl.replace(NORM_REGEX, "")
                val rk = r.matchKey.lowercase(Locale.US).trim()
                val rnk = rk.replace(NORM_REGEX, "")
                matchingGroups.any { grp ->
                    grp.any { alias ->
                        val na = alias.replace(NORM_REGEX, "")
                        rl == alias || rnl == na || rk == alias || rnk == na
                    }
                }
            }?.let { return it }
        }

        // 3) 若带括号细节（如 DV(P7)），回退匹配其主前缀（如 DV）
        if (lowerTag.startsWith("dv(") || lowerTag.contains("dolby vision")) {
            return bestRule(pack, "Dolby Vision")
        }

        // 4) 仅在非分档规则上做正则兜底
        return nonTierRules.firstOrNull { r ->
            r.pattern.isNotBlank() && r.pattern !in badRegexPatterns && run {
                val compiled = regexCache[r.pattern] ?: runCatching {
                    Regex(r.pattern, RegexOption.IGNORE_CASE)
                }.onFailure { badRegexPatterns.add(r.pattern) }.getOrNull()?.also { regexCache[r.pattern] = it }
                compiled != null && compiled.containsMatchIn(tag)
            }
        }
    }

    private fun ruleMatchesTag(rule: BadgeRule, tag: String): Boolean {
        val lowerTag = tag.lowercase(Locale.US)
        val normTag = lowerTag.replace(NORM_REGEX, "")
        if (rule.pattern.isNotBlank() && rule.pattern !in badRegexPatterns) {
            val compiled = regexCache[rule.pattern] ?: runCatching {
                Regex(rule.pattern, RegexOption.IGNORE_CASE)
            }.onFailure {
                badRegexPatterns.add(rule.pattern)
            }.getOrNull()?.also { regexCache[rule.pattern] = it }
            if (compiled != null && compiled.containsMatchIn(tag)) return true
        }
        val lowerKey = rule.matchKey.lowercase(Locale.US)
        val normKey = lowerKey.replace(NORM_REGEX, "")
        if (lowerKey.isNotBlank() && (lowerTag.contains(lowerKey) || normTag.contains(normKey))) return true

        for (group in ALIAS_GROUPS) {
            val tagInGroup = group.any { alias ->
                val na = alias.replace(NORM_REGEX, "")
                lowerTag == alias || normTag == na || lowerTag.contains(alias)
            }
            if (!tagInGroup) continue
            val keyInGroup = group.any { alias ->
                val na = alias.replace(NORM_REGEX, "")
                lowerKey == alias || normKey == na || lowerKey.contains(alias)
            }
            if (keyInGroup) return true
        }
        return false
    }

    fun resolveStyle(tag: String, pack: BadgePack, isDark: Boolean, isPureGlass: Boolean = false): ResolvedBadgeStyle {
        val cacheKey = "${pack.id}|${revision.intValue}|$isDark|$isPureGlass|$tag"
        styleCache[cacheKey]?.let { return it }

        val computed = computeStyle(tag, pack, isDark, isPureGlass)
        if (styleCache.size > 1024) styleCache.clear()
        styleCache[cacheKey] = computed
        return computed
    }

    private fun computeStyle(tag: String, pack: BadgePack, isDark: Boolean, isPureGlass: Boolean): ResolvedBadgeStyle {
        val matched = bestRule(pack, tag)
        if (matched != null) {
            val isIconPrimary = matched.iconUrl.isNotBlank()
            val parsedBg = parseColorHex(matched.bgHex, Color.Transparent)
            val isSolidPillIconPack = isIconPrimary &&
                matched.borderHex.isNotBlank() &&
                matched.bgHex.equals(matched.borderHex, ignoreCase = true) &&
                parsedBg.alpha > 0.1f
            // 透明图标包保持无底框；像实心药丸图标包这类黑字/黑图标+同色边框的包保留原实心彩色药丸底
            val bg = when {
                isSolidPillIconPack -> parsedBg
                isIconPrimary -> Color.Transparent
                !isDark && parsedBg.luminance() < 0.22f -> Color.White.copy(alpha = if (isPureGlass) 0.56f else 0.76f)
                else -> parsedBg.copy(alpha = if (isDark) 0.80f else 0.88f)
            }
            val txt = when {
                !isDark && parsedBg.luminance() < 0.22f -> Color(0xFF0F172A)
                else -> parseColorHex(matched.textHex, if (isDark) Color.White else Color(0xFF0F172A))
            }
            val bd = when {
                isIconPrimary && !isDark -> Color(0xFF1E293B).copy(alpha = 0.24f)
                isIconPrimary && isDark -> Color.White.copy(alpha = 0.24f)
                !isDark && parsedBg.luminance() < 0.22f -> Color(0xFF1E293B).copy(alpha = 0.36f)
                matched.borderHex.isNotBlank() -> parseColorHex(matched.borderHex, Color.White.copy(alpha = 0.26f))
                else -> bg.copy(alpha = if (isDark) 0.50f else 0.32f)
            }
            val iconTint: Color? = null
            return ResolvedBadgeStyle(
                label = matched.label.ifBlank { tag },
                bgColor = bg,
                textColor = txt,
                borderColor = bd,
                iconUrl = matched.iconUrl,
                isIconPrimary = isIconPrimary,
                iconTint = iconTint
            )
        }
        return ResolvedBadgeStyle(
            label = tag,
            bgColor = if (isDark) Color.White.copy(alpha = 0.11f) else Color.White.copy(alpha = if (isPureGlass) 0.44f else 0.62f),
            textColor = if (isDark) Color(0xFFE2E8F0) else Color(0xFF334155),
            borderColor = if (isDark) Color.White.copy(alpha = 0.18f) else Color(0xFF334155).copy(alpha = 0.20f),
            iconUrl = ""
        )
    }

    private fun parseColorHex(hex: String, fallback: Color): Color {
        return runCatching {
            val normalized = if (hex.startsWith("#")) hex else "#$hex"
            Color(android.graphics.Color.parseColor(normalized))
        }.getOrDefault(fallback)
    }

    /** 远程自定义徽章图标持久化目录（位于 filesDir，不受清理图片缓存影响）。 */
    fun resolvePersistentBadgeFile(context: Context, rawUrl: String): java.io.File {
        val dir = java.io.File(context.filesDir, "prism_badge_icons").apply { mkdirs() }
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(rawUrl.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(32)
        val ext = rawUrl.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.US)
            .takeIf { it in setOf("png", "webp", "jpg", "jpeg", "svg") } ?: "img"
        return java.io.File(dir, "$digest.$ext")
    }

    suspend fun fetchAndPersistRemoteBadge(context: Context, rawUrl: String): java.io.File? =
        withContext(Dispatchers.IO) {
            if (!rawUrl.startsWith("http://", true) && !rawUrl.startsWith("https://", true)) return@withContext null
            val target = resolvePersistentBadgeFile(context, rawUrl)
            if (target.exists() && target.length() > 64L) return@withContext target
            val candidates = buildList {
                add(rawUrl)
                if (rawUrl.startsWith("https://raw.githubusercontent.com/", true)) {
                    add("https://gh-proxy.com/$rawUrl")
                    add("https://ghfast.top/$rawUrl")
                }
            }
            for (u in candidates) {
                val ok = runCatching {
                    val req = Request.Builder()
                        .url(u)
                        .header("User-Agent", PRISM_CORE_USER_AGENT)
                        .get()
                        .build()
                    httpClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use false
                        val ct = resp.header("Content-Type").orEmpty().lowercase(Locale.US)
                        val bytes = resp.body?.bytes() ?: return@use false
                        if (bytes.size < 64) return@use false
                        val isImageCt = ct.startsWith("image/") || ct.contains("octet-stream") || ct.contains("svg")
                        val looksLikeHtml = bytes.take(16).toByteArray().decodeToString().trimStart().startsWith("<html", true) ||
                            bytes.take(16).toByteArray().decodeToString().trimStart().startsWith("<!doctype", true)
                        if (looksLikeHtml || (!isImageCt && !rawUrl.contains(".svg", true))) return@use false
                        val tmp = java.io.File(target.parentFile, target.name + ".tmp")
                        tmp.writeBytes(bytes)
                        tmp.renameTo(target)
                        true
                    }
                }.getOrDefault(false)
                if (ok) return@withContext target
            }
            null
        }
}

@Composable
fun PrismSpecBadge(
    tag: String,
    pack: BadgePack,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isDark = LocalIsDarkTheme.current
    if (pack.id == BadgePackManager.SPECTRUM_PACK_ID) {
        PrismSpectrumBadge(tag = tag, modifier = modifier, compact = compact, isDark = isDark)
        return
    }
    if (pack.id == BadgePackManager.BORDERLESS_TYPE_PACK_ID) {
        PrismBorderlessTypeBadge(tag = tag, modifier = modifier, compact = compact, isDark = isDark)
        return
    }
    if (pack.id == BadgePackManager.MONO_VECTOR_PACK_ID) {
        PrismMonoVectorBadge(tag = tag, modifier = modifier, compact = compact, isDark = isDark)
        return
    }
    val isPureGlass = LocalVisualStyle.current == VisualStyle.PURE_GLASS
    val style = remember(tag, pack, isDark, isPureGlass, BadgePackManager.revision.intValue) {
        BadgePackManager.resolveStyle(tag, pack, isDark, isPureGlass)
    }
    var iconLoadFailed by remember(style.iconUrl, BadgePackManager.revision.intValue) { mutableStateOf(false) }

    val isRemoteIcon = style.iconUrl.startsWith("http://", true) || style.iconUrl.startsWith("https://", true)
    val remotePersistentModel by androidx.compose.runtime.produceState<Any>(
        initialValue = style.iconUrl,
        style.iconUrl,
        isRemoteIcon,
        BadgePackManager.revision.intValue
    ) {
        if (!isRemoteIcon) {
            value = style.iconUrl
        } else {
            val cached = BadgePackManager.resolvePersistentBadgeFile(context, style.iconUrl)
            if (cached.exists() && cached.length() > 64L) {
                value = cached
            } else {
                value = style.iconUrl
                BadgePackManager.fetchAndPersistRemoteBadge(context, style.iconUrl)?.let {
                    value = it
                }
            }
        }
    }
    val resolvedIconModel: Any = if (isRemoteIcon) remotePersistentModel else style.iconUrl

    if (style.isIconPrimary && style.iconUrl.isNotBlank() && !iconLoadFailed) {
        val hasPillBg = style.bgColor.alpha > 0.1f
        val h = if (compact) (if (hasPillBg) 12.dp else 13.5.dp) else (if (hasPillBg) 15.dp else 18.5.dp)
        val brightnessFilter = remember(style.iconTint, isDark, hasPillBg) {
            style.iconTint?.let { ColorFilter.tint(it) } ?: if (isDark && !hasPillBg) {
                ColorFilter.colorMatrix(
                    ColorMatrix(
                        floatArrayOf(
                            1.18f, 0f, 0f, 0f, 12f,
                            0f, 1.18f, 0f, 0f, 12f,
                            0f, 0f, 1.18f, 0f, 12f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            } else null
        }
        val pillShape = RoundedCornerShape(if (compact) 4.dp else 5.dp)
        Row(
            modifier = modifier
                .then(
                    if (hasPillBg) {
                        Modifier
                            .clip(pillShape)
                            .background(style.bgColor)
                            .padding(horizontal = if (compact) 4.dp else 5.dp, vertical = if (compact) 1.6.dp else 2.dp)
                    } else {
                        Modifier.padding(horizontal = if (compact) 1.5.dp else 2.dp, vertical = 0.5.dp)
                    }
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = resolvedIconModel,
                contentDescription = style.label,
                contentScale = ContentScale.Fit,
                colorFilter = brightnessFilter,
                onError = { iconLoadFailed = true },
                modifier = Modifier.height(h).widthIn(min = h, max = if (compact) 48.dp else 78.dp)
            )
        }
        return
    }

    // 自定义/内置图标包中未命中图片图标的标签统一使用无底板透明排版标识，告别突兀黑框白框
    if (iconLoadFailed || (pack.rules.any { it.iconUrl.isNotBlank() } && style.iconUrl.isBlank())) {
        FormatMark(tag, modifier, compact, isDark)
        return
    }

    val shape = RoundedCornerShape(if (compact) 4.dp else 5.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(style.bgColor)
            .border(0.55.dp, style.borderColor, shape)
            .padding(
                horizontal = if (compact) 5.5.dp else 7.dp,
                vertical = if (compact) 2.dp else 2.5.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (style.iconUrl.isNotBlank() && !iconLoadFailed) {
            AsyncImage(
                model = style.iconUrl,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                onError = { iconLoadFailed = true },
                modifier = Modifier.size(if (compact) 10.dp else 12.dp)
            )
            Spacer(Modifier.width(3.dp))
        }
        Text(
            text = style.label,
            color = style.textColor,
            fontSize = if (compact) 8.8.sp else 9.8.sp,
            lineHeight = if (compact) 10.sp else 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.15.sp,
            maxLines = 1,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
        )
    }
}

// Width and path in a 24-unit cap height. Keep the counters transparent on both themes.
private val monoResolutionMarks = mapOf(
    "4K" to (57f to "M16 0H24L10 14H18L19 8L26 4L24 14H28L27 19H23L22 24H15L16 19H0L1 14Z M33 0H40L38.5 9H41L50 0H57L45 12L54 24H45L38.5 14H37.5L36 24H29Z"),
    "FHD" to (78f to "M4 0H27L23 5H10L9.3 10H22L21 15H8.5L7 24H0Z M29 0H36L34.5 9H44L45.5 0H52.5L48.5 24H41.5L43 14.5H33.5L32 24H25Z M56 0H70Q79 0 77.5 9L76.5 15Q75 24 66 24H52Z M62 5.5L60 18.5H65Q69 18.5 69.5 15L70.5 9Q71 5.5 67 5.5Z"),
    "720P" to (98f to "M3 0H25L24 5L9 24H1L16 5.5H2Z M28 0H45L48 3L46.5 12L30 16.5L29.5 19H45L44 24H22L24 13L40.5 8L41 5H27Z M55 0H70L73 4L70 20L66 24H50L47 20L50 4Z M56 5.5L54 18.5H64L66 5.5Z M77 0H95L98 3L96 14L92 17H81L80 24H73Z M83 5L82 12H90L91 5Z")
)

/**
 * 100% 原创矢量极简纯色媒体规格徽章：
 * 全部采用无底色单色字标，单行紧凑高度与图标垂直像素对齐。
 */
@Composable
private fun PrismMonoVectorBadge(
    tag: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    isDark: Boolean = true
) {
    val label = remember(tag) { MonoSpecs.label(tag) }
    val glyph = MonoSpecs.marks[label] ?: MonoGlyphKind.NONE
    val ink = if (isDark) Color(0xFFF6F7F9) else Color(0xFF171A21)
    val mark = monoResolutionMarks[label]
    if (mark != null) {
        val outline = remember(label) {
            PathParser().parsePathString(mark.second).toPath().apply {
                fillType = androidx.compose.ui.graphics.PathFillType.EvenOdd
            }
        }
        val cap = (if (label == "4K") 10.dp else 9.dp) * (if (compact) .86f else 1f)
        Row(modifier.height(if (compact) 15.dp else 18.dp).semantics { contentDescription = label },
            verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(cap * (mark.first / 24f), cap)) {
                scale(size.width / mark.first, size.height / 24f, pivot = Offset.Zero) {
                    drawPath(outline, ink)
                }
            }
        }
        return
    }
    val resolution = MonoSpecs.marks[label] == MonoGlyphKind.NONE
    val rowHeight = if (compact) 15.dp else 18.dp
    val iconSize = if (compact) 12.dp else 14.dp
    val fontSize = if (compact) 9.5.sp else 11.sp
    val gap = if (compact) 2.dp else 2.5.dp

    Row(
        modifier = modifier
            .height(rowHeight)
            .padding(horizontal = if (compact) 0.5.dp else 1.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (glyph != MonoGlyphKind.NONE) {
            Canvas(modifier = Modifier.size(if (glyph == MonoGlyphKind.DUAL_D) iconSize * 1.32f else iconSize, iconSize)) {
                val w = size.width
                val h = size.height
                val sw = (h * 0.105f).coerceAtLeast(1.1f)
                val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
                when (glyph) {
                    MonoGlyphKind.DUAL_D -> {
                        // Mirrored open counters keep the two lobes distinct at 12 dp.
                        for (side in listOf(1f, -1f)) {
                            fun x(u: Float) = w * (.5f + side * (u - .5f))
                            val lobe = Path().apply {
                                moveTo(x(.065f), .175f * h)
                                lineTo(x(.16f), .175f * h)
                                cubicTo(x(.505f), .175f * h, x(.505f), .825f * h, x(.16f), .825f * h)
                                lineTo(x(.065f), .825f * h)
                                close()
                            }
                            drawPath(lobe, ink, style = Stroke(sw, join = StrokeJoin.Round))
                        }
                    }
                    MonoGlyphKind.HDR_HALF -> {
                        // Split sun with a negative-space meridian.
                        drawArc(ink, 90f, 180f, true, Offset(.07f * w, .10f * h), Size(.78f * w, .80f * h))
                        drawArc(ink, -78f, 156f, false, Offset(.19f * w, .15f * h),
                            Size(.70f * w, .70f * h), style = stroke)
                    }
                    MonoGlyphKind.HLG_WAVE -> {
                        val wave = Path().apply {
                            moveTo(w * 0.08f, h * 0.62f)
                            cubicTo(w * 0.30f, h * 0.12f, w * 0.48f, h * 0.92f, w * 0.72f, h * 0.42f)
                            lineTo(w * 0.92f, h * 0.28f)
                        }
                        drawPath(wave, ink, style = stroke)
                    }
                    MonoGlyphKind.SDR_LANDSCAPE -> {
                        drawRoundRect(
                            ink, Offset(.06f * w, .14f * h), Size(.88f * w, .72f * h),
                            androidx.compose.ui.geometry.CornerRadius(.13f * w),
                            style = Stroke(sw * .85f)
                        )
                        drawCircle(ink, .09f * h, Offset(.31f * w, .38f * h))
                        drawPath(Path().apply {
                            moveTo(.11f * w, .72f * h)
                            lineTo(.32f * w, .54f * h)
                            lineTo(.45f * w, .63f * h)
                            lineTo(.67f * w, .37f * h)
                            lineTo(.90f * w, .64f * h)
                            lineTo(.87f * w, .83f * h)
                            lineTo(.14f * w, .83f * h)
                            close()
                        }, ink)
                    }
                    MonoGlyphKind.BIT_CHEVRON -> {
                        repeat(3) { i ->
                            val x = (.15f + .26f * i) * w
                            drawLine(ink.copy(alpha = .4f + .3f * i), Offset(x, .76f * h),
                                Offset(x + .18f * w, .24f * h), sw * 1.5f, StrokeCap.Round)
                        }
                    }
                    MonoGlyphKind.OPTICAL_DISC -> {
                        drawCircle(ink, radius = w * 0.40f, style = stroke)
                        drawCircle(ink, radius = w * 0.12f)
                        drawArc(
                            color = ink,
                            startAngle = -55f,
                            sweepAngle = 55f,
                            useCenter = false,
                            topLeft = Offset(w * 0.26f, h * 0.26f),
                            size = Size(w * 0.48f, h * 0.48f),
                            style = Stroke(width = sw * 0.8f, cap = StrokeCap.Round)
                        )
                    }
                    MonoGlyphKind.WEB_GLOBE -> {
                        drawCircle(ink, radius = w * 0.40f, style = stroke)
                        drawLine(ink, Offset(w * 0.10f, h * 0.50f), Offset(w * 0.90f, h * 0.50f), strokeWidth = sw * 0.85f)
                        drawOval(ink, Offset(w * 0.32f, h * 0.10f), Size(w * 0.36f, h * 0.80f), style = Stroke(width = sw * 0.85f))
                    }
                    MonoGlyphKind.ATMOS_ARC -> {
                        drawArc(ink, 195f, 150f, false, Offset(.07f * w, .13f * h),
                            Size(.86f * w, .82f * h), style = stroke)
                        for (i in -1..1) {
                            val x = (.5f + i * .26f) * w
                            drawLine(ink, Offset(x, (if (i == 0) .43f else .61f) * h),
                                Offset(x, .82f * h), sw * 1.35f, StrokeCap.Round)
                        }
                    }
                    MonoGlyphKind.WAVE_BARS -> {
                        val bars = floatArrayOf(0.34f, 0.72f, 1.0f, 0.62f, 0.30f)
                        bars.forEachIndexed { idx, frac ->
                            val x = w * (0.14f + idx * 0.18f)
                            val half = h * 0.39f * frac
                            drawLine(ink, Offset(x, h * 0.5f - half), Offset(x, h * 0.5f + half), strokeWidth = sw, cap = StrokeCap.Round)
                        }
                    }
                    MonoGlyphKind.SPEAKER -> {
                        val body = Path().apply {
                            moveTo(w * 0.10f, h * 0.36f)
                            lineTo(w * 0.30f, h * 0.36f)
                            lineTo(w * 0.54f, h * 0.18f)
                            lineTo(w * 0.54f, h * 0.82f)
                            lineTo(w * 0.30f, h * 0.64f)
                            lineTo(w * 0.10f, h * 0.64f)
                            close()
                        }
                        drawPath(body, ink)
                        drawArc(ink, -45f, 90f, false, Offset(w * 0.46f, h * 0.30f), Size(w * 0.30f, h * 0.40f), style = Stroke(sw * 0.9f, cap = StrokeCap.Round))
                        drawArc(ink, -48f, 96f, false, Offset(w * 0.42f, h * 0.16f), Size(w * 0.50f, h * 0.68f), style = Stroke(sw * 0.9f, cap = StrokeCap.Round))
                    }
                    MonoGlyphKind.DTS_BRACKET -> {
                        drawLine(ink, Offset(w * 0.22f, h * 0.20f), Offset(w * 0.22f, h * 0.80f), strokeWidth = sw * 1.1f, cap = StrokeCap.Round)
                        drawArc(ink, -75f, 150f, false, Offset(w * 0.16f, h * 0.18f), Size(w * 0.66f, h * 0.64f), style = stroke)
                        drawCircle(ink, radius = w * 0.11f, center = Offset(w * 0.47f, h * 0.50f))
                    }
                    MonoGlyphKind.FRAME -> {
                        drawRoundRect(ink, Offset(.08f * w, .19f * h), Size(.84f * w, .62f * h),
                            androidx.compose.ui.geometry.CornerRadius(.12f * w), style = stroke)
                        drawLine(ink, Offset(w * .32f, h * .2f), Offset(w * .32f, h * .8f), sw)
                    }
                    MonoGlyphKind.CODEC_HEX -> {
                        for (i in 0..1) {
                            val x = if (i == 0) .38f else .62f
                            val tip = if (i == 0) .09f else .91f
                            drawPath(Path().apply {
                                moveTo(w * x, h * .22f)
                                lineTo(w * tip, h * .50f)
                                lineTo(w * x, h * .78f)
                            }, ink, style = stroke)
                        }
                    }
                    MonoGlyphKind.NONE -> Unit
                }
            }
            Spacer(Modifier.width(gap))
        }
        Text(
            text = label,
            color = ink,
            fontSize = fontSize,
            lineHeight = fontSize,
            fontWeight = if (resolution) FontWeight.ExtraBold else FontWeight.Bold,
            fontStyle = if (resolution) androidx.compose.ui.text.font.FontStyle.Italic else null,
            letterSpacing = if (resolution) 0.25.sp else 0.05.sp,
            maxLines = 1,
            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false))
        )
    }
}

@Composable
private fun FormatMark(tag: String, modifier: Modifier, compact: Boolean, dark: Boolean) {
    val raw = tag.uppercase(Locale.US)
    val label = when {
        "2160" in raw || "4K" in raw -> "4K"
        "1080" in raw -> "1080P"
        "DOLBY VISION" in raw || raw.startsWith("DV") -> "VISION"
        raw.contains("ATMOS") -> "ATMOS"
        else -> raw
    }
    val audio = listOf("ATMOS", "DTS", "TRUEHD", "AAC", "AC3").any { it in label }
    val optical = label in listOf("BLU-RAY", "ISO", "REMUX")
    val hdr = label.contains("HDR") || label == "VISION"
    val ink = if (dark) Color(0xFFF6F7FB) else Color(0xFF17202C)
    val accent = when {
        audio -> if (dark) Color(0xFF8EE7D4) else Color(0xFF00675C)
        hdr -> if (dark) Color(0xFFFFD47B) else Color(0xFF884E00)
        else -> if (dark) Color(0xFF99CCFF) else Color(0xFF145C9A)
    }
    Row(modifier.height(if (compact) 16.dp else 20.dp).padding(horizontal = if (compact) 2.dp else 2.5.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (audio || hdr || optical || label == "WEB-DL") {
            Canvas(Modifier.size(if (compact) 11.dp else 13.5.dp)) {
                val s = size.width
                val stroke = Stroke(s * .095f)
                when {
                    audio -> listOf(.38f, .76f, 1f, .64f, .32f).forEachIndexed { index, v ->
                        val x = (.1f + index * .2f) * s
                        drawLine(accent, Offset(x, s * (.5f - v * .43f)), Offset(x, s * (.5f + v * .43f)), s * .11f)
                    }
                    optical -> {
                        drawCircle(accent, s * .42f, style = stroke)
                        drawCircle(accent, s * .13f)
                    }
                    hdr -> {
                        drawCircle(accent, s * .41f, style = stroke)
                        drawArc(accent, 90f, 180f, true, Offset(s * .09f, s * .09f), androidx.compose.ui.geometry.Size(s * .82f, s * .82f))
                    }
                    else -> {
                        drawCircle(accent, s * .41f, style = stroke)
                        drawLine(accent, Offset(0f, s / 2), Offset(s, s / 2), s * .08f)
                        drawOval(accent, Offset(s * .32f, s * .09f), androidx.compose.ui.geometry.Size(s * .36f, s * .82f), style = stroke)
                    }
                }
            }
            Spacer(Modifier.width(2.dp))
        }
        val font = if (compact) 9.5.sp else 9.5.sp
        // 纯无框文字排版：无底板、无方框线，与透明矢量图标视觉浑然一体
        Text(
            text = label,
            color = ink.copy(alpha = 0.88f),
            fontSize = font,
            lineHeight = font,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.3.sp,
            maxLines = 1
        )
    }
}

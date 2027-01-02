package com.prism.player.core.network

import okhttp3.Call
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.ProtocolException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Pure Kotlin + JDK + OkHttp shared signed-URL / 302 renewal & cross-origin auth core.
 * Keep ZERO android.* / org.json.* imports in this file so RangeProbe.ps1 compiles and
 * exercises the exact production implementation directly.
 */
private const val PRISM_FALLBACK_USER_AGENT = "Prism/0.15.127 (Android)"

@Volatile
private var configuredPrismCoreUserAgent: String = PRISM_FALLBACK_USER_AGENT

val PRISM_CORE_USER_AGENT: String
    get() = configuredPrismCoreUserAgent

fun configurePrismCoreUserAgent(userAgent: String) {
    val clean = userAgent.trim()
    if (clean.isNotEmpty()) {
        configuredPrismCoreUserAgent = clean
    }
}

data class EntryOriginTag(val entryUrl: String)

private object InternalProbeTag

private val SENSITIVE_PARAM_REGEX = Regex(
    """(?i)([?&](?:api_key|sign|token|auth|auth_key|key|signature|x-amz-signature|x-oss-signature|access_token|password)=)[^&#]*"""
)

fun redactSensitiveUrl(url: String): String {
    if (url.isBlank()) return url
    return SENSITIVE_PARAM_REGEX.replace(url) { match ->
        "${match.groupValues[1]}***"
    }
}

fun sameOrigin(urlA: String, urlB: String): Boolean {
    val a = urlA.toHttpUrlOrNull() ?: return false
    val b = urlB.toHttpUrlOrNull() ?: return false
    return a.scheme.equals(b.scheme, ignoreCase = true) &&
        a.host.equals(b.host, ignoreCase = true) &&
        a.port == b.port
}

fun normalizeStrongEtag(raw: String?): String? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    if (trimmed.startsWith("W/", ignoreCase = true)) return null
    return trimmed
}

private val CONTENT_RANGE_TOTAL_REGEX = Regex(
    """bytes\s+(\d+)-(\d+)/(\d+|\*)""",
    RegexOption.IGNORE_CASE
)

fun parseContentRangeTotal(header: String?): Long {
    val match = CONTENT_RANGE_TOTAL_REGEX.matchEntire(header.orEmpty().trim()) ?: return -1L
    return match.groupValues[3].toLongOrNull() ?: -1L
}

class CrossOriginAuthStrippingInterceptor(
    private val fallbackEntryUrl: (Request) -> String? = { null }
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val req = chain.request()
        val auth = req.header("Authorization")
        if (auth.isNullOrBlank()) return chain.proceed(req)
        val entryUrl = req.tag(EntryOriginTag::class.java)?.entryUrl?.takeIf { it.isNotBlank() }
            ?: fallbackEntryUrl(req)?.takeIf { it.isNotBlank() }
        if (entryUrl != null && !sameOrigin(req.url.toString(), entryUrl)) {
            return chain.proceed(req.newBuilder().removeHeader("Authorization").build())
        }
        return chain.proceed(req)
    }
}

object SignedUrlExpiry {
    private val EXPLICIT_EPOCH_KEYS = setOf(
        "expires", "expire", "exp", "expire_time", "expiretime", "x-oss-expires", "etime"
    )
    private val AMBIGUOUS_TS_KEYS = setOf("timestamp", "t", "ts")
    private val RELATIVE_TTL_KEYS = setOf("ttl", "valid", "duration", "expire_in", "timeout")
    private val HEX_LETTER_REGEX = Regex("[a-fA-F]")

    /**
     * Parses a signed URL's expiry epoch in milliseconds using case-insensitive parameter names
     * and parameter semantics so issue-time timestamps are never mistaken for expiry times.
     */
    fun parseExpiryEpochMs(
        url: String,
        resolvedAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): Long? {
        val parsed = url.toHttpUrlOrNull() ?: return null
        val params = LinkedHashMap<String, String>()
        for (name in parsed.queryParameterNames) {
            val value = parsed.queryParameter(name)?.trim().orEmpty()
            if (value.isNotEmpty()) {
                params.putIfAbsent(name.lowercase(Locale.US), value)
            }
        }
        if (params.isEmpty()) return null

        // 1. Explicit expiry epoch keys
        for (key in EXPLICIT_EPOCH_KEYS) {
            val raw = params[key] ?: continue
            parseEpochMsDecimal(raw)?.let { return it }
        }

        // 2. auth_key=<expiry>-<rand>-<uid>-<md5>
        params["auth_key"]?.let { raw ->
            val first = raw.substringBefore('-').trim()
            parseEpochMsDecimal(first)?.let { return it }
        }

        // 3. wsabstime=<hex-or-decimal seconds>
        params["wsabstime"]?.let { raw ->
            parseEpochMsHexOrDecimal(raw, allowPlainHexEpoch = true)?.let { return it }
        }

        // 4. x-amz-expires paired with x-amz-date (SigV4)
        val amzExpiresSec = params["x-amz-expires"]?.toLongOrNull()
        val amzDateRaw = params["x-amz-date"]
        if (amzExpiresSec != null && amzExpiresSec > 0L && !amzDateRaw.isNullOrBlank()) {
            parseAmzDateMs(amzDateRaw)?.let { dateMs ->
                return dateMs + amzExpiresSec * 1000L
            }
        }

        // 5. Ambiguous keys (timestamp, t, ts): avoid mistaking issue-time for expiry-time!
        val ttlSec = RELATIVE_TTL_KEYS.firstNotNullOfOrNull { k ->
            params[k]?.toLongOrNull()?.takeIf { it in 1L..30L * 86_400L }
        }
        for (key in AMBIGUOUS_TS_KEYS) {
            val raw = params[key] ?: continue
            val tsMs = if (key == "t") {
                parseEpochMsHexOrDecimal(raw, allowPlainHexEpoch = raw.length == 8)
            } else {
                parseEpochMsDecimal(raw)
            } ?: continue

            if (ttlSec != null) {
                return tsMs + ttlSec * 1000L
            }
            // Only accept an ambiguous timestamp as expiry if it is clearly in the future
            // relative to when this URL was resolved (not <= resolvedAtMs + 60s issue-time).
            val minFuture = resolvedAtMs + 60_000L
            val maxFuture = resolvedAtMs + 30L * 86_400_000L
            if (tsMs in minFuture..maxFuture) {
                return tsMs
            }
        }

        // Suppress unused parameter warning while keeping signature aligned for callers/tests
        @Suppress("UNUSED_EXPRESSION")
        nowMs
        return null
    }

    fun isNearExpiry(
        url: String,
        resolvedAtMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        leadMs: Long = 45_000L
    ): Boolean {
        val expMs = parseExpiryEpochMs(url, resolvedAtMs, nowMs) ?: return false
        return expMs - nowMs <= leadMs
    }

    private fun parseEpochMsDecimal(raw: String): Long? {
        val num = raw.toLongOrNull() ?: return null
        return normalizeEpochMs(num)
    }

    private fun parseEpochMsHexOrDecimal(raw: String, allowPlainHexEpoch: Boolean): Long? {
        val hasHexLetter = HEX_LETTER_REGEX.containsMatchIn(raw)
        if (hasHexLetter) {
            val num = raw.toLongOrNull(16) ?: return null
            return normalizeEpochMs(num)
        }
        if (allowPlainHexEpoch && raw.length == 8) {
            val dec = raw.toLongOrNull()
            if (dec != null && normalizeEpochMs(dec) != null) return normalizeEpochMs(dec)
            val hex = raw.toLongOrNull(16)
            if (hex != null && hex in 0x5900_0000L..0xFFFF_FFFFL) {
                return hex * 1000L
            }
        }
        return parseEpochMsDecimal(raw)
    }

    private fun normalizeEpochMs(num: Long): Long? = when (num) {
        in 1_500_000_000L..4_999_999_999L -> num * 1000L
        in 1_500_000_000_000L..4_999_999_999_999L -> num
        else -> null
    }

    private fun parseAmzDateMs(raw: String): Long? {
        return runCatching {
            val fmt = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            fmt.parse(raw)?.time
        }.getOrNull()
    }
}

class SignedUrlException(
    val kind: Kind,
    val httpCode: Int = 0,
    message: String,
    cause: Throwable? = null
) : IOException(message, cause) {
    enum class Kind {
        ORIGIN_AUTH_FAILURE,
        IDENTITY_MISMATCH,
        EXHAUSTED,
        CANCELLED,
        FAILED
    }
}

sealed class RefreshResult {
    data class Refreshed(val url: String, val totalSize: Long, val coalesced: Boolean) : RefreshResult()
    data class OriginAuthFailure(val code: Int, val message: String) : RefreshResult()
    data class IdentityMismatch(val message: String) : RefreshResult()
    data class Exhausted(val message: String) : RefreshResult()
    data object Cancelled : RefreshResult()
    data class Failed(val code: Int, val message: String) : RefreshResult()
}

data class DirectAuthProbeResult(
    val targetUrl: String,
    val allowAuthHeader: Boolean,
    val warningMessage: String? = null,
    val verifiedDirect: Boolean = false
)

class SignedUrlSession(
    private val client: OkHttpClient,
    val entryUrl: String,
    initialResolvedUrl: String = entryUrl,
    private val headers: Map<String, String> = emptyMap(),
    val mediaKey: String = "",
    private val requireStrictRangeProbe: Boolean = false,
    expectedInitialSize: Long = -1L,
    private val nowProvider: () -> Long = { System.currentTimeMillis() }
) {
    private val lock = Any()
    private val rangePattern = Regex("""bytes\s+(\d+)-(\d+)/(\d+)""", RegexOption.IGNORE_CASE)

    @Volatile
    var currentUrl: String = initialResolvedUrl.ifBlank { entryUrl }
        private set

    @Volatile
    var resolvedAtMs: Long = nowProvider()
        private set

    @Volatile
    var expectedSize: Long = expectedInitialSize
        private set

    @Volatile
    var expectedEtag: String? = null
        private set

    @Volatile
    var cancelled: Boolean = false
        private set

    private var lastProactiveRefreshAtMs: Long = 0L
    private var lastProducedUrl: String? = null
    private var lastProducedAtMs: Long = 0L
    @Volatile
    private var activeRefreshCall: Call? = null
    private val knownUrls = LinkedHashSet<String>().apply {
        add(entryUrl)
        if (initialResolvedUrl.isNotBlank()) add(initialResolvedUrl)
    }

    fun cancel() {
        cancelled = true
        val callToCancel = activeRefreshCall
        activeRefreshCall = null
        callToCancel?.let { runCatching { it.cancel() } }
    }

    fun isTrackedUrl(url: String): Boolean = synchronized(lock) {
        url == entryUrl || url == currentUrl || url in knownUrls
    }

    /**
     * Probes the entry URL through OkHttp (with CrossOriginAuthStrippingInterceptor + EntryOriginTag)
     * so non-OkHttp engines like libmpv/FFmpeg NEVER send a global Authorization header across a 302 redirect,
     * and resolves 302 chains upfront so FFmpeg/libmpv seeks reuse the final CDN URL directly.
     */
    fun resolveDirectUrlForPlayback(
        checkAuthHeader: Boolean = false,
        probeClient: OkHttpClient = client
    ): DirectAuthProbeResult {
        if (cancelled) {
            return DirectAuthProbeResult(currentUrl, allowAuthHeader = false)
        }
        val pathBeforeQuery = entryUrl.substringBefore('?').substringBefore('#')
        val isManifest = pathBeforeQuery.endsWith(".m3u8", ignoreCase = true) ||
            pathBeforeQuery.endsWith(".mpd", ignoreCase = true)
        if (isManifest) {
            return DirectAuthProbeResult(
                targetUrl = currentUrl,
                allowAuthHeader = checkAuthHeader && sameOrigin(currentUrl, entryUrl)
            )
        }
        if (!checkAuthHeader &&
            currentUrl != entryUrl &&
            !SignedUrlExpiry.isNearExpiry(currentUrl, resolvedAtMs)
        ) {
            return DirectAuthProbeResult(targetUrl = currentUrl, allowAuthHeader = false, verifiedDirect = true)
        }
        val req = Request.Builder().url(entryUrl).apply {
            tag(EntryOriginTag::class.java, EntryOriginTag(entryUrl))
            tag(InternalProbeTag::class.java, InternalProbeTag)
            var hasUa = false
            headers.forEach { (k, v) ->
                if (v.isBlank()) return@forEach
                if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
                header(k, v)
            }
            if (!hasUa) header("User-Agent", PRISM_CORE_USER_AGENT)
            header("Accept-Encoding", "identity")
            header("Range", "bytes=0-1")
        }.build()
        return try {
            probeClient.newCall(req).execute().use { resp ->
                if (cancelled) return DirectAuthProbeResult(currentUrl, allowAuthHeader = false)
                val finalUrl = resp.request.url.toString()
                val same = sameOrigin(finalUrl, entryUrl)
                val totalFromRange = parseContentRangeTotal(resp.header("Content-Range"))
                if (totalFromRange > 0L || !resp.header("ETag").isNullOrBlank()) {
                    recordObservedIdentity(totalFromRange, resp.header("ETag"))
                }
                if (!same) {
                    if (resp.code in 200..299 || resp.code in 401..410) {
                        recordResolvedUrl(finalUrl)
                    }
                    return DirectAuthProbeResult(
                        targetUrl = finalUrl,
                        allowAuthHeader = false,
                        warningMessage = if (checkAuthHeader) {
                            "检测到跨域 302 跳转，已自动剥离 MPV 全局 Authorization 请求头"
                        } else null,
                        verifiedDirect = resp.code in 200..299
                    )
                }
                if (resp.code == 200 || resp.code == 206) {
                    recordResolvedUrl(finalUrl)
                    return DirectAuthProbeResult(
                        targetUrl = finalUrl,
                        allowAuthHeader = checkAuthHeader,
                        verifiedDirect = true
                    )
                }
                DirectAuthProbeResult(
                    targetUrl = currentUrl,
                    allowAuthHeader = false,
                    warningMessage = if (checkAuthHeader) {
                        "无法确认直链是否发生跨域 302 跳转 (HTTP ${resp.code})，已禁止向 MPV 全局透传自定义 Authorization"
                    } else null
                )
            }
        } catch (e: IOException) {
            DirectAuthProbeResult(
                targetUrl = currentUrl,
                allowAuthHeader = false,
                warningMessage = if (checkAuthHeader) {
                    "无法确认直链是否发生跨域 302 跳转 (${e.javaClass.simpleName})，已禁止向 MPV 全局透传自定义 Authorization"
                } else null
            )
        }
    }

    // libmpv follows redirects internally. Its reported URL can still be the entry
    // even when the failed request went to a CDN. Recheck the entry once on error.
    @Volatile
    var nativeRedirects = false
        private set

    fun retryNativeOpen(): RefreshResult = synchronized(lock) {
        if (cancelled) return RefreshResult.Cancelled
        if (!nativeRedirects) return RefreshResult.Exhausted("Native redirect already retried")
        nativeRedirects = false
        resolveFromEntryLocked(isProactive = false, nowMs = nowProvider())
    }

    fun openWithNativeRedirects(): DirectAuthProbeResult = synchronized(lock) {
        check(currentUrl == entryUrl && headers.keys.all { it.equals("User-Agent", true) })
        nativeRedirects = true
        DirectAuthProbeResult(entryUrl, allowAuthHeader = false)
    }

    fun probeDirectAuthSafety(): DirectAuthProbeResult =
        resolveDirectUrlForPlayback(checkAuthHeader = true)

    fun recordObservedIdentity(totalSize: Long, etag: String?) {
        val strongEtag = normalizeStrongEtag(etag)
        if (totalSize <= 0L && strongEtag == null) return
        synchronized(lock) {
            if (totalSize > 0L && expectedSize <= 0L) {
                expectedSize = totalSize
            }
            if (strongEtag != null && expectedEtag == null) {
                expectedEtag = strongEtag
            }
        }
    }

    fun recordResolvedUrl(url: String, nowMs: Long = nowProvider()) {
        if (url.isBlank() || cancelled) return
        synchronized(lock) {
            if (cancelled) return
            if (url != currentUrl) {
                currentUrl = url
                resolvedAtMs = nowMs
            }
            rememberKnownUrlLocked(url)
        }
    }

    fun getActiveUrl(
        proactiveRefresh: Boolean = true,
        nowMs: Long = nowProvider()
    ): String {
        if (!cancelled && proactiveRefresh && SignedUrlExpiry.isNearExpiry(currentUrl, resolvedAtMs, nowMs)) {
            refreshProactively(nowMs)
        }
        return currentUrl
    }

    fun refreshProactively(nowMs: Long = nowProvider()): RefreshResult {
        synchronized(lock) {
            if (cancelled) return RefreshResult.Cancelled
            if (!SignedUrlExpiry.isNearExpiry(currentUrl, resolvedAtMs, nowMs)) {
                return RefreshResult.Refreshed(currentUrl, expectedSize, coalesced = true)
            }
            // Proactive 3s throttle applies ONLY here — never blocks forced 401/403/410 auth failure refreshes.
            if (lastProactiveRefreshAtMs > 0L && nowMs - lastProactiveRefreshAtMs < 3_000L) {
                return RefreshResult.Refreshed(currentUrl, expectedSize, coalesced = true)
            }
            return resolveFromEntryLocked(isProactive = true, nowMs = nowMs)
        }
    }

    fun refreshOnAuthFailure(
        failedUrl: String,
        httpCode: Int,
        nowMs: Long = nowProvider()
    ): RefreshResult {
        synchronized(lock) {
            if (cancelled) return RefreshResult.Cancelled
            // Distinguish origin server authentication failure vs redirected CDN signature failure.
            if (failedUrl == entryUrl && sameOrigin(failedUrl, entryUrl) && currentUrl == entryUrl) {
                if (nativeRedirects) {
                    nativeRedirects = false
                    return resolveFromEntryLocked(isProactive = false, nowMs = nowMs)
                }
                return RefreshResult.OriginAuthFailure(httpCode, "HTTP $httpCode from origin server")
            }
            // Single-flight coalescing: concurrent 403s for the same stale URL reuse the refreshed URL.
            if (currentUrl != failedUrl && !SignedUrlExpiry.isNearExpiry(currentUrl, resolvedAtMs, nowMs)) {
                return RefreshResult.Refreshed(currentUrl, expectedSize, coalesced = true)
            }
            // Prevent infinite 403 loops if the freshly produced CDN URL itself immediately fails.
            if (lastProducedUrl == failedUrl && nowMs - lastProducedAtMs < 30_000L) {
                return RefreshResult.Exhausted("Refreshed CDN URL still returned HTTP $httpCode")
            }
            return resolveFromEntryLocked(isProactive = false, nowMs = nowMs)
        }
    }

    private fun resolveFromEntryLocked(isProactive: Boolean, nowMs: Long): RefreshResult {
        if (cancelled) return RefreshResult.Cancelled
        val req = Request.Builder().url(entryUrl).apply {
            tag(EntryOriginTag::class.java, EntryOriginTag(entryUrl))
            tag(InternalProbeTag::class.java, InternalProbeTag)
            var hasUa = false
            headers.forEach { (k, v) ->
                if (v.isBlank()) return@forEach
                if (k.equals("User-Agent", ignoreCase = true)) hasUa = true
                header(k, v)
            }
            if (!hasUa) {
                header("User-Agent", PRISM_CORE_USER_AGENT)
            }
            header("Accept-Encoding", "identity")
            header("Range", "bytes=0-1")
        }.build()

        val call = client.newCall(req)
        activeRefreshCall = call
        if (cancelled) {
            activeRefreshCall = null
            runCatching { call.cancel() }
            return RefreshResult.Cancelled
        }
        return try {
            call.execute().use { resp ->
                if (cancelled) return RefreshResult.Cancelled
                val finalUrl = resp.request.url.toString()
                if (resp.code == 401 || resp.code == 403 || resp.code == 410) {
                    return if (sameOrigin(finalUrl, entryUrl)) {
                        RefreshResult.OriginAuthFailure(resp.code, "HTTP ${resp.code} from origin server")
                    } else {
                        RefreshResult.Failed(resp.code, "HTTP ${resp.code} from CDN after entry refresh")
                    }
                }
                val encoding = resp.header("Content-Encoding").orEmpty().ifEmpty { "identity" }
                val newSize = if (requireStrictRangeProbe) {
                    val parts = rangePattern.matchEntire(resp.header("Content-Range").orEmpty().trim())?.groupValues
                    val size = parts?.get(3)?.toLongOrNull() ?: -1L
                    val bodyLen = resp.body?.contentLength() ?: -1L
                    if (resp.code != 206 || parts == null || parts[1].toLongOrNull() != 0L ||
                        parts[2].toLongOrNull() != 1L || size <= 1L ||
                        (bodyLen >= 0L && bodyLen != 2L) ||
                        !encoding.equals("identity", ignoreCase = true)
                    ) {
                        return RefreshResult.Failed(
                            resp.code,
                            "Invalid HTTP ${resp.code} range probe on refresh"
                        )
                    }
                    resp.body?.source()?.readByteArray(2L)
                    size
                } else {
                    when (resp.code) {
                        206 -> {
                            val size = parseContentRangeTotal(resp.header("Content-Range"))
                            resp.body?.let { body ->
                                runCatching { body.source().request(2L) }
                            }
                            size
                        }
                        200 -> {
                            val cl = resp.body?.contentLength() ?: -1L
                            cl
                        }
                        else -> {
                            return RefreshResult.Failed(resp.code, "HTTP ${resp.code} refreshing entry URL")
                        }
                    }
                }

                val newEtag = normalizeStrongEtag(resp.header("ETag"))
                if (expectedSize > 0L && newSize > 0L && newSize != expectedSize) {
                    return RefreshResult.IdentityMismatch(
                        "Refreshed resource size mismatch: expected=$expectedSize got=$newSize"
                    )
                }
                if (expectedEtag != null && newEtag != null && expectedEtag != newEtag) {
                    return RefreshResult.IdentityMismatch(
                        "Refreshed resource ETag mismatch"
                    )
                }
                if (cancelled) return RefreshResult.Cancelled

                if (newSize > 0L && expectedSize <= 0L) expectedSize = newSize
                if (newEtag != null && expectedEtag == null) expectedEtag = newEtag

                val updatedAt = nowProvider().coerceAtLeast(nowMs)
                currentUrl = finalUrl
                resolvedAtMs = updatedAt
                lastProducedUrl = finalUrl
                lastProducedAtMs = updatedAt
                if (isProactive) {
                    lastProactiveRefreshAtMs = updatedAt
                }
                rememberKnownUrlLocked(finalUrl)
                RefreshResult.Refreshed(finalUrl, expectedSize, coalesced = false)
            }
        } catch (e: ProtocolException) {
            if (cancelled) RefreshResult.Cancelled else RefreshResult.Failed(0, e.message ?: "ProtocolException")
        } catch (e: IOException) {
            if (cancelled) RefreshResult.Cancelled else RefreshResult.Failed(0, e.message ?: e.javaClass.simpleName)
        } finally {
            activeRefreshCall = null
        }
    }

    private fun rememberKnownUrlLocked(url: String) {
        if (url.isBlank()) return
        knownUrls.remove(url)
        knownUrls.add(url)
        while (knownUrls.size > 16) {
            val first = knownUrls.iterator().next()
            knownUrls.remove(first)
        }
    }
}

class SignedUrlRenewalInterceptor(
    private val sessionProvider: () -> SignedUrlSession?
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val session = sessionProvider()
        val originalUrl = original.url.toString()

        if (original.tag(InternalProbeTag::class.java) != null ||
            session == null ||
            session.cancelled ||
            isMediaSegmentOrChildPlaylist(originalUrl, session.entryUrl, session.currentUrl) ||
            !session.isTrackedUrl(originalUrl)
        ) {
            return chain.proceed(original)
        }

        val targetUrl = session.getActiveUrl(proactiveRefresh = true)
        val firstReq = rewriteRequestForTarget(original, targetUrl, session.entryUrl)
        val firstResp = chain.proceed(firstReq)
        val code = firstResp.code

        if (code == 200 || code == 206) {
            val totalSize = if (code == 206) {
                parseContentRangeTotal(firstResp.header("Content-Range"))
            } else if (original.header("Range").isNullOrBlank()) {
                firstResp.body?.contentLength() ?: -1L
            } else {
                -1L
            }
            session.recordObservedIdentity(totalSize, firstResp.header("ETag"))
            session.recordResolvedUrl(firstResp.request.url.toString())
            return firstResp
        }

        if (code != 401 && code != 403 && code != 410) {
            return firstResp
        }

        val failedUrl = firstResp.request.url.toString()
        firstResp.close()

        return when (val refreshed = session.refreshOnAuthFailure(failedUrl, code)) {
            is RefreshResult.Refreshed -> {
                val retryReq = rewriteRequestForTarget(original, refreshed.url, session.entryUrl)
                val retryResp = chain.proceed(retryReq)
                if (retryResp.code == 401 || retryResp.code == 403 || retryResp.code == 410) {
                    val rc = retryResp.code
                    retryResp.close()
                    throw SignedUrlException(
                        SignedUrlException.Kind.EXHAUSTED,
                        rc,
                        "CDN_EXPIRED: Refreshed URL still returned HTTP $rc"
                    )
                }
                if (retryResp.code == 200 || retryResp.code == 206) {
                    val totalSize = if (retryResp.code == 206) {
                        parseContentRangeTotal(retryResp.header("Content-Range"))
                    } else if (original.header("Range").isNullOrBlank()) {
                        retryResp.body?.contentLength() ?: -1L
                    } else {
                        -1L
                    }
                    session.recordObservedIdentity(totalSize, retryResp.header("ETag"))
                }
                retryResp
            }
            is RefreshResult.OriginAuthFailure -> throw SignedUrlException(
                SignedUrlException.Kind.ORIGIN_AUTH_FAILURE,
                refreshed.code,
                "HTTP_AUTH_FAILED: ${refreshed.message}"
            )
            is RefreshResult.IdentityMismatch -> throw SignedUrlException(
                SignedUrlException.Kind.IDENTITY_MISMATCH,
                code,
                "IDENTITY_MISMATCH: ${refreshed.message}"
            )
            is RefreshResult.Exhausted -> throw SignedUrlException(
                SignedUrlException.Kind.EXHAUSTED,
                code,
                "CDN_EXPIRED: ${refreshed.message}"
            )
            RefreshResult.Cancelled -> throw SignedUrlException(
                SignedUrlException.Kind.CANCELLED,
                code,
                "Request cancelled during signed URL renewal"
            )
            is RefreshResult.Failed -> throw SignedUrlException(
                SignedUrlException.Kind.FAILED,
                refreshed.code,
                "CDN_EXPIRED: ${refreshed.message}"
            )
        }
    }

    private fun rewriteRequestForTarget(original: Request, targetUrl: String, entryUrl: String): Request {
        val builder = original.newBuilder()
            .url(targetUrl)
            .removeHeader("Host")
            .tag(EntryOriginTag::class.java, EntryOriginTag(entryUrl))
        if (!sameOrigin(targetUrl, entryUrl)) {
            builder.removeHeader("Authorization")
        }
        return builder.build()
    }

    private fun isMediaSegmentOrChildPlaylist(url: String, entryUrl: String, currentUrl: String): Boolean {
        if (url == entryUrl || url == currentUrl) return false
        val pathLower = url.toHttpUrlOrNull()?.encodedPath?.lowercase(Locale.US)
            ?: url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        return pathLower.endsWith(".ts") ||
            pathLower.endsWith(".m4s") ||
            pathLower.endsWith(".cmfv") ||
            pathLower.endsWith(".cmfa") ||
            pathLower.endsWith(".aac") ||
            pathLower.endsWith(".key") ||
            pathLower.endsWith(".vtt") ||
            pathLower.endsWith(".webvtt") ||
            (pathLower.endsWith(".m3u8") && url != entryUrl)
    }
}

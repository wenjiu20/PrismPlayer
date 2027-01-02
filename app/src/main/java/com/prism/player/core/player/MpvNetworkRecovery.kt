package com.prism.player.core.player

/** Keep specific transport errors even when mpv follows up with "Failed to open". */
internal data class MpvNetworkFailure(val status: Int?, val message: String, val redirect: Boolean = false) {
    val authCode get() = status?.takeIf { it == 401 || it == 403 || it == 410 }

    companion object {
        private val http = Regex("""\b(?:HTTP error|Server returned|HTTP/[0-9.]+)\s+([45]\d\d)\b""", RegexOption.IGNORE_CASE)
        private val redirectError = Regex(
            """\b(?:too many redirects?|redirect (?:failed|loop|limit exceeded)|invalid redirect(?:ion)?(?: url)?|failed to (?:follow|resolve) redirect)\b""",
            RegexOption.IGNORE_CASE
        )

        fun parse(text: String): MpvNetworkFailure? {
            val code = http.find(text)?.groupValues?.get(1)?.toIntOrNull()
            if (code != null) return MpvNetworkFailure(code, "HTTP $code")
            val lower = text.lowercase()
            return when {
                "failed to resolve hostname" in lower || "name or service not known" in lower ->
                    MpvNetworkFailure(null, "无法解析服务器域名")
                "timed out" in lower -> MpvNetworkFailure(null, "网络请求超时")
                "connection refused" in lower -> MpvNetworkFailure(null, "服务器拒绝连接")
                "connection reset" in lower -> MpvNetworkFailure(null, "网络连接被重置")
                redirectError.containsMatchIn(text) -> MpvNetworkFailure(null, "重定向失败", redirect = true)
                else -> null
            }
        }
    }
}

internal fun retryPaused(loaded: Boolean, requested: Boolean, actual: Boolean?, playing: Boolean): Boolean =
    if (loaded) actual ?: !playing else requested

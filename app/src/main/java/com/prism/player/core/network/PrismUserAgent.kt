package com.prism.player.core.network

import com.prism.player.BuildConfig

/**
 * Single source of truth for Prism's HTTP User-Agent across Jellyfin/Emby API requests,
 * image loading, playback engines (Media3 / libmpv), redirects, and downloads.
 */
object PrismUserAgent {
    val default: String = format(BuildConfig.VERSION_NAME)

    init {
        configurePrismCoreUserAgent(default)
    }

    fun init(): String {
        configurePrismCoreUserAgent(default)
        return default
    }

    fun format(versionName: String): String {
        val clean = versionName.trim().ifBlank { "0.0.0" }
        return "Prism/$clean (Android)"
    }

    // Older configurations may have stored UA only in the free-form headers.
    fun forServer(custom: String, headers: String): String {
        val dedicated = custom.trim()
        if (dedicated.isNotEmpty()) return resolve(dedicated)
        val legacy = headers.lineSequence()
            .filter { it.substringBefore(':').trim().equals("User-Agent", ignoreCase = true) }
            .map { it.substringAfter(':', "").trim() }
            .lastOrNull { it.isNotEmpty() }
        return resolve(legacy)
    }

    fun resolve(customUserAgent: String? = null): String {
        return customUserAgent?.trim()?.takeIf { it.isNotEmpty() && it.all { ch -> ch in ' '..'~' } } ?: default
    }
}

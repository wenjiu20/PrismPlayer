package com.prism.player.ui.screens

import com.prism.player.core.server.MediaSeason

/** 服务器可能用剧名作为季名。季号以选中季为准，避免切季加载时读到上一季的剧集。 */
internal fun List<MediaSeason>.seasonLabel(index: Int, episodeSeason: Int? = null): String {
    val number = getOrNull(index)?.indexNumber?.takeIf { it >= 0 }
        ?: episodeSeason?.takeIf { it >= 0 }
        ?: (index + 1).coerceAtLeast(1)
    return if (number == 0) "特别篇" else "第${number}季"
}

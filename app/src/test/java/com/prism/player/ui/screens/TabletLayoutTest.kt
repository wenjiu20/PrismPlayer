package com.prism.player.ui.screens

import com.prism.player.core.server.MediaItem
import com.prism.player.core.settings.TabletMode
import com.prism.player.ui.theme.enabledForWindow
import com.prism.player.ui.theme.prismAdaptiveInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TabletLayoutTest {
    private fun window(
        width: Int,
        height: Int,
        smallest: Int = minOf(width, height),
        mode: TabletMode = TabletMode.AUTO
    ) = prismAdaptiveInfo(width, height, smallest, mode.enabledForWindow(width, height, smallest))

    @Test fun autoModeUsesWindowSizeAndHonorsOverrides() {
        assertFalse(window(900, 412).tabletModeEnabled)
        assertTrue(window(840, 480).tabletModeEnabled)
        assertTrue(window(760, 480, mode = TabletMode.ON).useSplitPane)
        val disabled = window(1280, 800, mode = TabletMode.OFF)
        assertFalse(disabled.tabletModeEnabled)
        assertFalse(disabled.useSplitPane)
        assertEquals(1, disabled.episodeListColumns)
        assertEquals(3, disabled.posterColumns())
    }

    @Test fun episodeListAndLibraryKeepTheirColumnBreakpoints() {
        val narrow = window(520, 900, smallest = 800)
        assertFalse(narrow.isTabletActive)
        assertEquals(1, narrow.episodeListColumns)
        assertEquals(2, window(600, 800).episodeListColumns)
        val portrait = window(800, 1280)
        assertEquals(2, portrait.episodeListColumns)
        assertFalse(portrait.useSplitPane)
        val landscape = window(1280, 800)
        assertEquals(2, landscape.episodeListColumns)
        assertTrue(landscape.useSplitPane)
        assertTrue(landscape.posterColumns() > portrait.posterColumns())
    }

    @Test fun episodeGroupsUseFilteredPositionsAndKeepAnOddTail() {
        val episodes = (1..41 step 2).map {
            MediaItem(id = it.toString(), name = "Episode $it", type = "Episode", episodeNumber = it)
        }
        assertTrue(buildEpisodeRangeGroups(emptyList()).isEmpty())
        assertTrue(buildEpisodeRangeGroups(episodes.take(10)).isEmpty())
        val groups = buildEpisodeRangeGroups(episodes.reversed())
        assertEquals(listOf("41–23", "21–3", "1"), groups.map { it.label })
        assertEquals(listOf(0, 10, 20), groups.map { it.startListIndex })
        assertEquals(listOf(0, 1, 2), groups.map { it.groupIndex })
    }
}

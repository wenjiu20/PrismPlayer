package com.prism.player.ui.screens

import com.prism.player.core.server.MediaSeason
import org.junit.Assert.assertEquals
import org.junit.Test

class SeasonLabelTest {
    private fun season(number: Int) = MediaSeason(
        id = "s$number", name = "服务器返回的剧名", indexNumber = number, episodeCount = 12
    )

    @Test fun seasonNumberWinsOverTitleAndListPosition() {
        val seasons = listOf(season(2), season(5), season(0))
        assertEquals("第2季", seasons.seasonLabel(0))
        assertEquals("第5季", seasons.seasonLabel(1))
        assertEquals("特别篇", seasons.seasonLabel(2))
    }

    @Test fun switchingSeasonIgnoresEpisodesStillLoadingFromPreviousSeason() {
        val seasons = listOf(season(1), season(2))
        assertEquals("第2季", seasons.seasonLabel(1, episodeSeason = 1))
    }

    @Test fun missingSeasonUsesEpisodeThenPosition() {
        val seasons = emptyList<MediaSeason>()
        assertEquals("第2季", seasons.seasonLabel(0, episodeSeason = 2))
        assertEquals("第1季", seasons.seasonLabel(0))
        assertEquals("第3季", seasons.seasonLabel(2))
    }
}

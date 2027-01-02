package com.prism.player.core.danmaku

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DanmakuSessionTest {
    private val series = BoundDanmakuSeries("test", "https://example.org", 1L, "series", emptyList(), true)

    @Test fun matchesStayInOnePlayerSession() {
        DanmakuEngine().use { first ->
            first.bindSeries("series", series)
            DanmakuEngine().use { second -> assertNull(second.getBoundSeries("series")) }
            assertEquals(series, first.getBoundSeries("series"))
        }
    }

    @Test fun leavingClearsMatchesAndRejectsLateResults() {
        val engine = DanmakuEngine()
        engine.bindSeries("series", series)
        engine.close()
        assertNull(engine.getBoundSeries("series"))
        engine.bindSeries("series", series)
        assertNull(engine.getBoundSeries("series"))
    }
}

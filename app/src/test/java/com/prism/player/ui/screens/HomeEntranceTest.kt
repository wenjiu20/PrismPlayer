package com.prism.player.ui.screens

import androidx.compose.runtime.mutableStateOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeEntranceTest {
    @Test fun newTaskCanAnimateWithoutRestartingTheProcess() {
        val first = HomeLaunch(false)
        assertTrue(first.consumed.compareAndSet(false, true))
        assertTrue(first.consumed.get())
        assertTrue(!HomeLaunch(false).consumed.get())
        assertTrue(HomeLaunch(true).consumed.get())
    }

    @Test fun posterTimingIsStaggeredAndSettles() {
        val clock = mutableStateOf(0f)
        assertEquals(0f, homeEntranceFraction(clock, 70f, 390f), 0f)
        clock.value = 145f
        assertTrue(homeEntranceFraction(clock, 70f, 390f) > homeEntranceFraction(clock, 102f, 390f))
        clock.value = 730f
        assertEquals(1f, homeEntranceFraction(clock, 340f, 390f), 0f)
        assertEquals(1f, homeEntranceFraction(null, 340f, 390f), 0f)
    }
}

package com.prism.player.core.player

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticLogSwitchTest {

    @After
    fun tearDown() {
        PrismDiagLog.setEnabled(false, deleteExistingWhenDisabled = false)
        StartupHistory.setEnabled(false)
    }

    @Test
    fun prismDiagLogDefaultsOffAndTogglesCleanly() {
        assertFalse(PrismDiagLog.isEnabled)
        // Must be a harmless no-op while disabled
        PrismDiagLog.log("TEST", "should be ignored")
        PrismDiagLog.setEnabled(true)
        assertTrue(PrismDiagLog.isEnabled)
        PrismDiagLog.setEnabled(false, deleteExistingWhenDisabled = false)
        assertFalse(PrismDiagLog.isEnabled)
    }

    @Test
    fun startupHistoryDefaultsOffAndSkipsRecordingWhenDisabled() {
        assertFalse(StartupHistory.enabled)
        assertTrue(StartupHistory.reports.value.isEmpty())

        val startupOff = PlaybackStartup("测试") { 100L }
        assertNull(startupOff.begin(EngineType.MEDIA3))
        assertTrue(StartupHistory.reports.value.isEmpty())

        StartupHistory.setEnabled(true)
        var t = 100L
        val startupOn = PlaybackStartup("测试") { t }
        val attempt = startupOn.begin(EngineType.MEDIA3)
        assertNotNull(attempt)
        t = 250L
        attempt!!.firstFrame()
        assertEquals(1, StartupHistory.reports.value.size)
        assertEquals(150L, StartupHistory.reports.value.first().totalMs)

        StartupHistory.setEnabled(false)
        assertFalse(StartupHistory.enabled)
        assertTrue(StartupHistory.reports.value.isEmpty())
    }
}

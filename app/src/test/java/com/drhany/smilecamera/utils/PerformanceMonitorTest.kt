package com.drhany.smilecamera.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceMonitorTest {

    @Test
    fun thirtyFpsNeedsNoFrameSkipping() {
        val monitor = PerformanceMonitor()
        var t = 0L
        repeat(40) {
            t += 33L
            monitor.onFrame(t)
        }
        assertEquals(0, monitor.frameSkip)
        assertTrue(monitor.shouldRunDetection())
        assertEquals("High", monitor.qualityLabel())
    }

    @Test
    fun slowFramesReduceDetectionCadenceButKeepThePreview() {
        val monitor = PerformanceMonitor()
        var t = 0L
        repeat(40) {
            t += 90L
            monitor.onFrame(t)
        }
        assertTrue(monitor.frameSkip >= 1)
        assertEquals("Light", monitor.qualityLabel())
    }
}

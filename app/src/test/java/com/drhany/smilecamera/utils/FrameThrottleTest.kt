package com.drhany.smilecamera.utils

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameThrottleTest {

    @Test
    fun firstFrameAlwaysRuns() {
        val throttle = FrameThrottle(45)
        assertTrue(throttle.shouldRun(1000))
    }

    @Test
    fun framesInsideTheIntervalAreSkipped() {
        val throttle = FrameThrottle(45)
        assertTrue(throttle.shouldRun(1000))
        assertFalse(throttle.shouldRun(1020))
        assertFalse(throttle.shouldRun(1040))
        assertTrue(throttle.shouldRun(1050))
    }

    @Test
    fun resetLetsTheNextFrameThrough() {
        val throttle = FrameThrottle(45)
        throttle.shouldRun(1000)
        throttle.reset()
        assertTrue(throttle.shouldRun(1001))
    }
}

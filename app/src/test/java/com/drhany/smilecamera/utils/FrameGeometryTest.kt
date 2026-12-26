package com.drhany.smilecamera.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class FrameGeometryTest {

    @Test
    fun ninetyDegreesSwapsTheUprightSize() {
        val (w, h) = FrameGeometry.uprightSize(1280, 720, 90)
        assertEquals(720, w)
        assertEquals(1280, h)
    }

    @Test
    fun zeroDegreesKeepsTheSize() {
        val (w, h) = FrameGeometry.uprightSize(1280, 720, 0)
        assertEquals(1280, w)
        assertEquals(720, h)
    }

    @Test
    fun pointRotationFollowsTheFrame() {
        val (x, y) = FrameGeometry.toUpright(0.2f, 0.3f, 90)
        assertEquals(0.7f, x, 0.0001f)
        assertEquals(0.2f, y, 0.0001f)
    }

    @Test
    fun rotationIsNormalised() {
        assertEquals(90, FrameGeometry.normalizeRotation(450))
        assertEquals(270, FrameGeometry.normalizeRotation(-90))
    }
}

package com.drhany.smilecamera.dental_ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression guard for the bug that made the live effect invisible: landmarks are normalised to
 * the whole frame, so they must be scaled by the frame size before the crop offset is removed.
 */
class RoiMappingTest {

    @Test
    fun landmarkIsScaledByTheFrameThenOffsetByTheCrop() {
        val roi = PixelBounds(left = 400, top = 300, right = 800, bottom = 600)
        val point = FloatPoint(0.5f, 0.5f)
        val mapped = RoiMapping.toRoi(point, roi, 1280, 720)
        assertEquals(640f - 400f, mapped.x, 0.01f)
        assertEquals(360f - 300f, mapped.y, 0.01f)
    }

    @Test
    fun mouthPolygonLandsInsideTheCrop() {
        val roi = PixelBounds(left = 400, top = 300, right = 800, bottom = 600)
        val upper = listOf(FloatPoint(0.40f, 0.46f), FloatPoint(0.50f, 0.46f), FloatPoint(0.60f, 0.46f))
        val lower = listOf(FloatPoint(0.40f, 0.50f), FloatPoint(0.50f, 0.50f), FloatPoint(0.60f, 0.50f))
        val polygon = RoiMapping.mouthPolygon(upper, lower, roi, 1280, 720)
        val bounds = polygon.bounds
        assertTrue("polygon must sit inside the crop", bounds.left >= 0 && bounds.top >= 0)
        assertTrue(bounds.right <= roi.width)
        assertTrue(bounds.bottom <= roi.height)
        assertEquals(240f, (bounds.left + bounds.right) / 2f, 60f)
    }

    @Test
    fun degenerateRoiDoesNotThrow() {
        val polygon = RoiMapping.mouthPolygon(
            listOf(FloatPoint(0.1f, 0.1f)),
            listOf(FloatPoint(0.1f, 0.2f)),
            PixelBounds(0, 0, 0, 0),
            100,
            100
        )
        assertTrue(polygon.points.isNotEmpty())
    }
}

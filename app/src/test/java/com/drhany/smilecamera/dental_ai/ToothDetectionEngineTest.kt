package com.drhany.smilecamera.dental_ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToothDetectionEngineTest {

    private val engine = ToothDetectionEngine()

    @Test
    fun findsOneSegmentPerVisibleTooth() {
        val image = TestImages.mouth(toothCount = 4)
        val mask = TestImages.maskFor(image) { it == TestImages.TOOTH }
        val polygon = TestImages.fullPolygon(image.width, image.height)
        val result = engine.detect(mask, image, polygon)
        assertEquals(4, result.segments.size)
        assertTrue(result.segments.all { it.coverage > 0.5f })
    }

    @Test
    fun reportsNoSegmentsWhenTheMouthIsEmpty() {
        val image = TestImages.mouth(toothCount = 0)
        val mask = TestImages.maskFor(image) { it == TestImages.TOOTH }
        val result = engine.detect(mask, image, TestImages.fullPolygon(image.width, image.height))
        assertTrue(result.segments.isEmpty())
    }
}

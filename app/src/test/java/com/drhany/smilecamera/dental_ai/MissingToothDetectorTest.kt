package com.drhany.smilecamera.dental_ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MissingToothDetectorTest {

    private val detector = MissingToothDetector()

    @Test
    fun flagsAWideDarkGapBetweenTwoTeeth() {
        val image = TestImages.mouth(toothCount = 2, toothWidth = 16, gapWidth = 18)
        val mask = TestImages.maskFor(image) { it == TestImages.TOOTH }
        val engine = ToothDetectionEngine()
        val left = ToothSegment(10, 26, 5, 30, 30, TestImages.TOOTH, 0.95f, 0.95f)
        val right = ToothSegment(44, 60, 5, 30, 30, TestImages.TOOTH, 0.95f, 0.95f)
        val slots = detector.detect(listOf(left, right), mask, image, 5, 30)
        assertTrue("expected at least one missing slot", slots.isNotEmpty())
        assertTrue(slots.all { it.kind == SlotKind.MISSING })
    }

    @Test
    fun ignoresNormalContactBetweenNeighbours() {
        val image = TestImages.mouth(toothCount = 4, toothWidth = 18, gapWidth = 3)
        val mask = TestImages.maskFor(image) { it == TestImages.TOOTH }
        val engine = ToothDetectionEngine()
        val detected = engine.detect(mask, image, TestImages.fullPolygon(image.width, image.height))
        val slots = detector.detect(detected.segments, mask, image, detected.bandTop, detected.bandBottom)
        assertTrue(slots.isEmpty())
    }
}

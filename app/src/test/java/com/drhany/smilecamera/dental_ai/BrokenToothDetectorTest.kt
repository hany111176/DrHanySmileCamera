package com.drhany.smilecamera.dental_ai

import org.junit.Assert.assertEquals
import org.junit.Test

class BrokenToothDetectorTest {

    private val detector = BrokenToothDetector()
    private val estimator = ToothGeometryEstimator()

    @Test
    fun flagsAToothWhoseEdgeIsFarAboveTheArch() {
        val segments = listOf(
            ToothSegment(10, 28, 5, 30, 28, 0xFFF0EAE0.toInt(), 0.9f, 0.9f),
            ToothSegment(32, 50, 5, 30, 14, 0xFFF0EAE0.toInt(), 0.9f, 0.9f),
            ToothSegment(54, 72, 5, 30, 28, 0xFFF0EAE0.toInt(), 0.9f, 0.9f),
            ToothSegment(76, 94, 5, 30, 28, 0xFFF0EAE0.toInt(), 0.9f, 0.9f),
            ToothSegment(98, 116, 5, 30, 28, 0xFFF0EAE0.toInt(), 0.9f, 0.9f)
        )
        val arch = estimator.estimate(segments, emptyList(), 5, 30)
        val broken = detector.detect(segments, arch)
        assertEquals(1, broken.size)
        assertEquals(SlotKind.BROKEN, broken[0].kind)
    }

    @Test
    fun leavesAnEvenArchAlone() {
        val segments = listOf(
            ToothSegment(10, 28, 5, 30, 28, 0xFFF0EAE0.toInt(), 0.9f, 0.9f),
            ToothSegment(32, 50, 5, 30, 28, 0xFFF0EAE0.toInt(), 0.9f, 0.9f),
            ToothSegment(54, 72, 5, 30, 28, 0xFFF0EAE0.toInt(), 0.9f, 0.9f)
        )
        val arch = estimator.estimate(segments, emptyList(), 5, 30)
        assertEquals(0, detector.detect(segments, arch).size)
    }
}

package com.drhany.smilecamera.dental_ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToothGeometryEstimatorTest {

    private val estimator = ToothGeometryEstimator()

    private fun segment(left: Int, right: Int, edge: Int, color: Int = 0xFFF0EAE0.toInt()) =
        ToothSegment(left, right, 5, 30, edge, color, 0.9f, 0.9f)

    @Test
    fun keepsMeasuredTeethAndAddsTheMissingSlot() {
        val segments = listOf(
            segment(10, 28, 28),
            segment(48, 66, 29)
        )
        val missing = ToothSlot(28f, 48f, 5f, 28.5f, SlotKind.MISSING, 0xFFF0EAE0.toInt(), 0.8f)
        val arch = estimator.estimate(segments, listOf(missing), 5, 30)
        assertEquals(3, arch.slots.size)
        assertEquals(2, arch.slots.count { it.kind == SlotKind.EXISTING })
        assertEquals(1, arch.slots.count { it.kind == SlotKind.MISSING })
        assertEquals(18f, arch.medianWidth, 0.01f)
    }

    @Test
    fun archCurveFollowsTheMeasuredEdges() {
        val segments = listOf(
            segment(10, 28, 24),
            segment(32, 50, 27),
            segment(54, 72, 28),
            segment(76, 94, 27),
            segment(98, 116, 24)
        )
        val arch = estimator.estimate(segments, emptyList(), 5, 30)
        assertEquals(5, arch.slots.size)
        assertTrue(arch.curveY(54f) > arch.curveY(10f))
        assertTrue(arch.curveY(54f) > arch.curveY(110f))
    }
}

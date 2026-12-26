package com.drhany.smilecamera.tests

import com.drhany.smilecamera.dental_ai.SlotKind
import com.drhany.smilecamera.dental_ai.ToothGeometryEstimator
import com.drhany.smilecamera.dental_ai.ToothSegment
import com.drhany.smilecamera.dental_ai.ToothSlot
import com.drhany.smilecamera.effects.DentalEffects
import com.drhany.smilecamera.effects.DentalMode
import com.drhany.smilecamera.effects.ToothCustomization
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReconstructionTests {

    @Test
    fun everyModeProducesUsableParameters() {
        for (mode in DentalMode.values()) {
            val params = DentalEffects.of(mode).params(0.8f, ToothCustomization())
            assertTrue(params.widthScale > 0.5f)
            assertTrue(params.heightScale > 0.5f)
            assertTrue(params.whitening in 0f..0.8f)
        }
    }

    @Test
    fun reconstructionGeometryKeepsExistingTeethAndAddsTheSocket() {
        val segments = listOf(
            ToothSegment(10, 28, 5, 30, 28, 0xFFF0EAE0.toInt(), 0.9f, 0.9f),
            ToothSegment(52, 70, 5, 30, 29, 0xFFF0EAE0.toInt(), 0.9f, 0.9f)
        )
        val socket = ToothSlot(28f, 52f, 5f, 28f, SlotKind.MISSING, 0xFFF0EAE0.toInt(), 0.9f)
        val arch = ToothGeometryEstimator().estimate(segments, listOf(socket), 5, 30)
        assertEquals(3, arch.slots.size)
        assertEquals(1, arch.slots.count { it.kind == SlotKind.MISSING })
    }
}

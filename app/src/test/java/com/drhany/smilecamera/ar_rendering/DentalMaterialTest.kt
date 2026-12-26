package com.drhany.smilecamera.ar_rendering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DentalMaterialTest {

    @Test
    fun enamelKeepsTheNeighbourColourWhenNotWhitening() {
        val neighbour = DentalMaterial.argb(226, 214, 190)
        val enamel = DentalMaterial.enamel(listOf(neighbour), whitening = 0f, colorShift = 0f)
        assertEquals(226, DentalMaterial.channel(enamel, 16))
        assertEquals(214, DentalMaterial.channel(enamel, 8))
        assertEquals(190, DentalMaterial.channel(enamel, 0))
    }

    @Test
    fun whiteningLiftsTheShadeWithoutGoingPureWhite() {
        val neighbour = DentalMaterial.argb(210, 198, 176)
        val enamel = DentalMaterial.enamel(listOf(neighbour), whitening = 0.5f, colorShift = 0f)
        val red = DentalMaterial.channel(enamel, 16)
        assertTrue("should be lighter than the neighbour", red > 210)
        assertTrue("must not become pure white", red < 250)
    }

    @Test
    fun cervicalShadeIsDarkerThanTheIncisalShade() {
        val enamel = DentalMaterial.argb(240, 236, 228)
        val cervical = DentalMaterial.cervicalShade(enamel)
        val incisal = DentalMaterial.incisalShade(enamel)
        assertTrue(DentalMaterial.channel(cervical, 16) < DentalMaterial.channel(incisal, 16))
    }
}

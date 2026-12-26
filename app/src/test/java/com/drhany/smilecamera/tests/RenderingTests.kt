package com.drhany.smilecamera.tests

import com.drhany.smilecamera.ar_rendering.DentalMaterial
import com.drhany.smilecamera.effects.DentalMode
import com.drhany.smilecamera.effects.DentalEffects
import com.drhany.smilecamera.effects.ToothCustomization
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RenderingTests {

    @Test
    fun modesRenderDifferentEnamel() {
        val natural = DentalEffects.of(DentalMode.NATURAL_RESTORATION).params(0.8f, ToothCustomization())
        val hollywood = DentalEffects.of(DentalMode.HOLLYWOOD_SMILE).params(0.8f, ToothCustomization())
        assertTrue(hollywood.whitening > natural.whitening)
        assertNotEquals(hollywood.gloss, natural.gloss)
    }

    @Test
    fun enamelStaysWithinTheNeighbourPalette() {
        val neighbour = DentalMaterial.argb(224, 216, 198)
        val enamel = DentalMaterial.enamel(listOf(neighbour), whitening = 0.35f, colorShift = 0.1f)
        assertTrue(DentalMaterial.channel(enamel, 16) in 200..255)
        assertTrue(DentalMaterial.channel(enamel, 0) in 150..255)
    }
}

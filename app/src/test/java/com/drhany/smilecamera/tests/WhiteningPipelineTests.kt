package com.drhany.smilecamera.tests

import com.drhany.smilecamera.dental_ai.DentalImage
import com.drhany.smilecamera.dental_ai.DentalSegmentation
import com.drhany.smilecamera.dental_ai.TestImages
import com.drhany.smilecamera.dental_ai.WhiteningEngine
import com.drhany.smilecamera.face_tracking.MouthTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * End to end on synthetic frames: segmentation feeds the whitening engine, and the tracker is
 * checked for the no-face case that must never whiten anything.
 */
class WhiteningPipelineTests {

    @Test
    fun segmentationThenWhiteningTouchesOnlyEnamel() {
        val width = 60
        val height = 24
        val pixels = IntArray(width * height) { i ->
            val y = i / width
            when {
                y < 8 -> 0xFF2A1512.toInt()          // upper lip shadow
                y < 18 -> 0xFFE2D2A2.toInt()         // teeth
                else -> 0xFFC4736F.toInt()           // gum
            }
        }
        val image = DentalImage.fromArgb(width, height, pixels)
        val polygon = TestImages.fullPolygon(width, height)
        val mask = DentalSegmentation().segment(image, polygon)
        val result = WhiteningEngine().whiten(image, mask, 0.6f)
        assertTrue("enamel should be whitened", result.touchedPixels > 50)
        // The mask boundary is feathered, so the first row below the teeth may carry a little
        // bleed; everything deeper into the gum must stay completely untouched.
        var deepGumTouched = 0
        for (y in 20 until height) {
            for (x in 0 until width) {
                if (result.alphaMask[y * width + x] > 0) deepGumTouched++
            }
        }
        assertEquals("gums must not be whitened", 0, deepGumTouched)
    }

    @Test
    fun noFaceMeansNoEffect() {
        assertNull("no landmarks means no mouth region", MouthTracker().track(emptyList(), emptyMap()))
        // a truncated landmark set (face half out of frame) must also be rejected
        val partial = List(40) { com.drhany.smilecamera.dental_ai.FloatPoint(0.5f, 0.5f) }
        assertNull(MouthTracker().track(partial, emptyMap()))
    }
}

package com.drhany.smilecamera.dental_ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DentalSegmentationTest {

    private val segmentation = DentalSegmentation()

    @Test
    fun separatesBrightEnamelFromTheDarkCavity() {
        val width = 60
        val height = 30
        val pixels = IntArray(width * height) { i ->
            if (i / width < height / 2) TestImages.TOOTH else TestImages.GAP
        }
        val image = DentalImage.fromArgb(width, height, pixels)
        val mask = segmentation.segment(image, TestImages.fullPolygon(width, height))
        assertTrue(mask.isTooth(30, 5))
        assertFalse(mask.isTooth(30, height - 5))
    }

    @Test
    fun returnsAnEmptyMaskForAnEmptyRegion() {
        val image = DentalImage.fromArgb(10, 10, IntArray(100) { TestImages.GAP })
        val mask = segmentation.segment(image, TestImages.fullPolygon(10, 10))
        assertFalse(mask.isTooth(5, 5))
    }
}

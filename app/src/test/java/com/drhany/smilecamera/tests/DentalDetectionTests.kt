package com.drhany.smilecamera.tests

import com.drhany.smilecamera.dental_ai.TestImages
import com.drhany.smilecamera.dental_ai.ToothDetectionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DentalDetectionTests {

    @Test
    fun detectsEachToothInASyntheticMouth() {
        val image = TestImages.mouth(toothCount = 5, toothWidth = 16, gapWidth = 4)
        val mask = TestImages.maskFor(image) { it == TestImages.TOOTH }
        val result = ToothDetectionEngine().detect(mask, image, TestImages.fullPolygon(image.width, image.height))
        assertEquals(5, result.segments.size)
        assertTrue(result.segments.all { it.width > 5 })
    }
}

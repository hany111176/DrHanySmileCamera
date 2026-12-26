package com.drhany.smilecamera.dental_ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * With the mouth open the upper and lower teeth must be measured as two arches. When they were
 * treated as one strip the teeth merged into a single segment and a real gap disappeared.
 */
class ArchSplitTest {

    private fun openMouth(): DentalImage {
        val width = 160
        val height = 80
        val pixels = IntArray(width * height) { 0xFF3A1512.toInt() }
        for (y in 10..30) {
            for (x in 20..140) {
                val missing = x in 70..112
                if (!missing) pixels[y * width + x] = 0xFFEFE6CC.toInt()
            }
        }
        for (y in 46..66) {
            for (x in 20..140) {
                pixels[y * width + x] = 0xFFE8DFC4.toInt()
            }
        }
        return DentalImage.fromArgb(width, height, pixels)
    }

    @Test
    fun upperAndLowerArchesAreSeparatedAndTheGapSurvives() {
        val image = openMouth()
        val mask = TestImages.maskFor(image) { it != 0xFF3A1512.toInt() }
        val polygon = TestImages.fullPolygon(image.width, image.height)
        val result = ToothDetectionEngine().detect(mask, image, polygon)
        assertTrue("expected an arch split", result.archSplit)
        assertTrue("lower arch should be measured too", result.lowerSegments.isNotEmpty())
        assertTrue("upper arch must split around the gap", result.segments.size >= 2)
        assertTrue(
            "upper segments must not reach into the lower arch",
            result.segments.all { it.bottom < result.lowerBandTop }
        )
        val missing = ArchGapEstimator().estimate(
            result.segments,
            mask,
            image,
            result.bandTop,
            result.bandBottom
        ).slots
        println(
            "OPEN MOUTH COUNTERS: teeth=${result.segments.size} gaps=${missing.size} " +
                "lowerTeeth=${result.lowerSegments.size} band=${result.bandTop}..${result.bandBottom} " +
                "lowerBand=${result.lowerBandTop}..${result.lowerBandBottom} " +
                "upperWidths=${result.segments.map { it.right - it.left }}"
        )
        assertTrue("the gap between the two upper teeth must be detected", missing.isNotEmpty())
        assertEquals(SlotKind.MISSING, missing.first().kind)
    }
}

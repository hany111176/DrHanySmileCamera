package com.drhany.smilecamera.tests

import com.drhany.smilecamera.dental_ai.DentalImage
import com.drhany.smilecamera.dental_ai.DentalSegmentation
import com.drhany.smilecamera.dental_ai.FloatPoint
import com.drhany.smilecamera.dental_ai.ArchGapEstimator
import com.drhany.smilecamera.dental_ai.PixelBounds
import com.drhany.smilecamera.dental_ai.RoiMapping
import com.drhany.smilecamera.dental_ai.ToothDetectionEngine
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Walks the whole analysis chain the way the camera does: normalised landmarks -> mouth polygon
 * inside the crop -> tooth mask -> tooth segments -> missing slot.
 */
class PipelineEndToEndTest {

    private val frameWidth = 320
    private val frameHeight = 180

    private fun syntheticFrame(): DentalImage {
        val pixels = IntArray(frameWidth * frameHeight) { 0xFFB98A72.toInt() }
        // four teeth with thin contact lines and one wide socket where a tooth is missing
        val teeth = listOf(82..113, 117..148, 182..213, 217..240)
        for (y in 70..105) {
            for (range in teeth) {
                for (x in range) {
                    pixels[y * frameWidth + x] = 0xFFE6DCC0.toInt()
                }
            }
        }
        return DentalImage.fromArgb(frameWidth, frameHeight, pixels)
    }

    private fun mouthLandmarks(): Pair<List<FloatPoint>, List<FloatPoint>> {
        val left = 0.25f
        val right = 0.75f
        val top = 0.385f
        val bottom = 0.60f
        val upper = (0..4).map { i -> FloatPoint(left + (right - left) * i / 4f, top) }
        val lower = (0..4).map { i -> FloatPoint(left + (right - left) * i / 4f, bottom) }
        return Pair(upper, lower)
    }

    @Test
    fun landmarksProduceAMaskTeethAndAMissingSlot() {
        val frame = syntheticFrame()
        val (upper, lower) = mouthLandmarks()
        val roi = PixelBounds(left = 70, top = 60, right = 250, bottom = 120)
        val polygon = RoiMapping.mouthPolygon(upper, lower, roi, frameWidth, frameHeight)
        assertTrue("polygon must land inside the crop", polygon.bounds.left >= 0 && polygon.bounds.top >= 0)
        val roiImage = frame.subImage(roi.left, roi.top, roi.right, roi.bottom)
        val mask = DentalSegmentation().segment(roiImage, polygon)
        val maskPixels = mask.confidence.count { it >= 128 }
        assertTrue("the mask must not be empty (was $maskPixels px)", maskPixels > 500)
        val detection = ToothDetectionEngine().detect(mask, roiImage, polygon)
        assertTrue("expected teeth on both sides of the socket", detection.segments.size >= 2)
        val missing = ArchGapEstimator().estimate(
            detection.segments,
            mask,
            roiImage,
            detection.bandTop,
            detection.bandBottom
        ).slots
        assertTrue(
            "expected the socket to be detected as a missing tooth. segments=" +
                detection.segments.joinToString { "${it.left}-${it.right} w=${it.width}" } +
                " maskPixels=$maskPixels",
            missing.isNotEmpty()
        )
    }
}

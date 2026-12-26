package com.drhany.smilecamera.dental_ai

import com.drhany.smilecamera.ar_rendering.DentalLighting
import com.drhany.smilecamera.effects.RestorationParams
import com.drhany.smilecamera.effects.ToothCustomization
import com.drhany.smilecamera.face_tracking.MouthRegion

/**
 * The dental reconstruction pipeline, from the mouth landmarks to the drawn teeth.
 *
 * Each stage is its own module and reports what it measured, so the caller can show honest
 * counters and the reason nothing was drawn:
 *
 * 1. [MouthRoi] - mouth landmarks to region of interest and polygon.
 * 2. [DentalSegmentation] - enamel mask inside the polygon (Otsu per frame, no fixed threshold).
 * 3. [ToothDetectionEngine] - measured tooth segments, with the two arches separated.
 * 4. [ArchGapEstimator] - empty slots between measured teeth, validated by width, mask coverage
 *    and darkness, so a contact line or a healthy low-contrast tooth is never called missing.
 * 5. [BrokenToothDetector] - teeth whose incisal edge sits above the fitted arch curve.
 * 6. [ToothGeometryEstimator] - the arch curve every slot is placed on.
 * 7. [ToothShapeRenderer] - the actual drawn teeth, shaded from the neighbours.
 *
 * Nothing here touches Android, which is why the same code can run in the JVM harness on real
 * photographs.
 */
class DentalPipeline(
    private val segmentation: DentalSegmentation = DentalSegmentation(),
    private val detection: ToothDetectionEngine = ToothDetectionEngine(),
    private val gapEstimator: ArchGapEstimator = ArchGapEstimator(),
    private val brokenDetector: BrokenToothDetector = BrokenToothDetector(),
    private val geometry: ToothGeometryEstimator = ToothGeometryEstimator(),
    private val lighting: DentalLighting = DentalLighting(),
    private val renderer: ToothShapeRenderer = ToothShapeRenderer(),
    private val whitening: WhiteningEngine = WhiteningEngine()
) {

    data class Counts(
        val teeth: Int = 0,
        val missing: Int = 0,
        val broken: Int = 0,
        val maskPixels: Int = 0,
        val whitenedPixels: Int = 0,
        val narrowGaps: Int = 0
    )

    data class Result(
        val patchArgb: IntArray?,
        val roi: PixelBounds,
        val arch: DentalArch?,
        val counts: Counts,
        val reason: String?,
        val slotCount: Int = 0,
        val archSplit: Boolean = false,
        val lowerTeeth: Int = 0,
        val band: Pair<Int, Int> = 0 to 0
    )

    fun process(
        frame: DentalImage,
        mouth: MouthRegion,
        params: RestorationParams,
        custom: ToothCustomization
    ): Result {
        val roi = MouthRoi.regionOfInterest(frame.width, frame.height, mouth)
            ?: return Result(null, PixelBounds(0, 0, 0, 0), null, Counts(), "mouth is outside the frame")
        val roiImage = frame.subImage(roi.left, roi.top, roi.right, roi.bottom)
        val polygon = MouthRoi.polygon(mouth, roi, frame.width, frame.height)
        val mask = segmentation.segment(roiImage, polygon)
        val maskPixels = mask.confidence.count { it >= 128 }
        if (maskPixels < MIN_MASK_PIXELS) {
            return Result(
                null, roi, null, Counts(maskPixels = maskPixels), "too little enamel visible - move closer or add light"
            )
        }

        val whiteningLayer = if (params.whitening > 0.02f) {
            whitening.whiten(roiImage, mask, params.whitening)
        } else {
            null
        }

        val detected = detection.detect(mask, roiImage, polygon)
        val gaps = if (detected.segments.isEmpty()) {
            ArchGapEstimator.Measurement(emptyList(), 0, 0f)
        } else {
            gapEstimator.estimate(detected.segments, mask, roiImage, detected.bandTop, detected.bandBottom)
        }
        val archWithoutBroken = if (detected.segments.isEmpty()) {
            null
        } else {
            geometry.estimate(detected.segments, gaps.slots, detected.bandTop, detected.bandBottom)
        }
        val broken = if (archWithoutBroken == null) {
            emptyList()
        } else {
            brokenDetector.detect(detected.segments, archWithoutBroken)
        }
        val arch = when {
            archWithoutBroken == null -> null
            broken.isEmpty() -> archWithoutBroken
            else -> geometry.estimate(
                detected.segments,
                gaps.slots + broken,
                detected.bandTop,
                detected.bandBottom
            )
        }
        val estimate = lighting.estimate(roiImage, mask)
        val patch = if (arch == null) {
            null
        } else {
            renderer.render(roiImage, mask, arch, params, custom, estimate, whiteningLayer?.argb)
        }
        val counts = Counts(
            teeth = detected.segments.size,
            missing = gaps.slots.size,
            broken = broken.size,
            maskPixels = maskPixels,
            whitenedPixels = whiteningLayer?.touchedPixels ?: 0,
            narrowGaps = gaps.narrowGaps
        )
        return Result(
            patchArgb = patch,
            roi = roi,
            arch = arch,
            counts = counts,
            reason = reasonFor(counts, detected),
            slotCount = arch?.slots?.size ?: 0,
            archSplit = detected.archSplit,
            lowerTeeth = detected.lowerSegments.size,
            band = detected.bandTop to detected.bandBottom
        )
    }

    /** A plain sentence the screen can show when nothing was drawn. */
    private fun reasonFor(counts: Counts, detected: ToothDetectionEngine.Result): String? = when {
        counts.teeth == 0 -> "no tooth boundaries found - open your mouth in good light"
        counts.missing == 0 && counts.broken == 0 && counts.narrowGaps > 0 ->
            "${counts.teeth} teeth measured - gap narrower than a tooth, nothing to rebuild"
        counts.missing == 0 && counts.broken == 0 -> "${counts.teeth} teeth measured - no gap found"
        else -> null
    }

    companion object {
        /** Below this many enamel pixels the frame carries no usable dental information. */
        const val MIN_MASK_PIXELS = 240
    }
}

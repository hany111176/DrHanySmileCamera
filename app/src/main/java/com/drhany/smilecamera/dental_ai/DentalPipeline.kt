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
    private val whitening: WhiteningEngine = WhiteningEngine(),
    private val stabilizer: Stabilizer? = Stabilizer()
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
        val band: Pair<Int, Int> = 0 to 0,
        val stabilized: Boolean = false,
        val lockedFrames: Int = 0,
        val stabilizerState: StabilizerState = StabilizerState.SEARCH
    )

    fun process(
        frame: DentalImage,
        mouth: MouthRegion,
        params: RestorationParams,
        custom: ToothCustomization
    ): Result {
        if (mouth.openness < MIN_OPENNESS) {
            // A closed mouth has no teeth to measure: clear the lock so nothing from the last open
            // mouth is projected onto the lips.
            stabilizer?.reset()
            return Result(
                null, PixelBounds(0, 0, 0, 0), null, Counts(), "mouth is closed - open it to measure the teeth"
            )
        }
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
        // The measured slots are handed to the stabilizer, which decides whether this frame is
        // allowed to move the drawn tooth or whether the locked geometry is projected instead.
        val measuredFills = (gaps.slots + broken).map { slot ->
            ToothSlot(
                left = slot.left + roi.left,
                right = slot.right + roi.left,
                top = slot.top + roi.top,
                bottom = slot.bottom + roi.top,
                kind = slot.kind,
                color = slot.color,
                confidence = slot.confidence
            )
        }
        val stableFills = if (stabilizer == null) {
            measuredFills
        } else {
            stabilizer.onFrame(
                bounds = roi,
                mouthShape = floatArrayOf(
                    mouth.width.toFloat(),
                    mouth.openness,
                    (mouth.rightCorner.y - mouth.leftCorner.y)
                ),
                detection = if (detected.segments.isEmpty()) null else measuredFills
            )
        }
        val renderSlots = stableFills.map { slot ->
            ToothSlot(
                left = slot.left - roi.left,
                right = slot.right - roi.left,
                top = slot.top - roi.top,
                bottom = slot.bottom - roi.top,
                kind = slot.kind,
                color = slot.color,
                confidence = slot.confidence
            )
        }
        val renderArch = if (detected.segments.isEmpty()) {
            arch
        } else {
            geometry.estimate(detected.segments, renderSlots, detected.bandTop, detected.bandBottom)
        }
        val estimate = lighting.estimate(roiImage, mask)
        val patch = if (renderArch == null) {
            null
        } else {
            renderer.render(roiImage, mask, renderArch, params, custom, estimate, whiteningLayer?.argb)
        }
        val counts = Counts(
            teeth = detected.segments.size,
            missing = renderSlots.count { it.kind == SlotKind.MISSING },
            broken = renderSlots.count { it.kind == SlotKind.BROKEN },
            maskPixels = maskPixels,
            whitenedPixels = whiteningLayer?.touchedPixels ?: 0,
            narrowGaps = gaps.narrowGaps
        )
        return Result(
            patchArgb = patch,
            roi = roi,
            arch = renderArch,
            counts = counts,
            reason = reasonFor(counts, detected),
            slotCount = arch?.slots?.size ?: 0,
            archSplit = detected.archSplit,
            lowerTeeth = detected.lowerSegments.size,
            band = detected.bandTop to detected.bandBottom,
            stabilized = stabilizer?.isStabilized ?: false,
            lockedFrames = stabilizer?.lockedFrames ?: 0,
            stabilizerState = stabilizer?.state ?: StabilizerState.SEARCH
        )
    }

    /** Gives the stabilizer the proportions remembered from an earlier session. */
    fun seedProfile(profile: ToothProfile?) {
        stabilizer?.seed(profile)
    }

    /** The proportions the current lock confirmed, ready to be stored. */
    fun confirmedProfile(): ToothProfile? = stabilizer?.profile()

    /** Clears the locked teeth. Called when the face is lost or the mouth closes. */
    fun resetStabilization() {
        stabilizer?.reset()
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
        /** Mouth openness below which there is nothing to measure. */
        const val MIN_OPENNESS = 0.05f
    }
}

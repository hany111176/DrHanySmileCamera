package com.drhany.smilecamera.dental_ai

import android.graphics.Bitmap
import com.drhany.smilecamera.effects.RestorationParams
import com.drhany.smilecamera.effects.ToothCustomization
import com.drhany.smilecamera.face_tracking.MouthRegion
import kotlin.math.max
import kotlin.math.min

/**
 * Android adapter around [DentalPipeline].
 *
 * It only does what needs a Bitmap: copy the frame pixels into reusable buffers, run the pure
 * pipeline, and hand the drawn ROI back as a Bitmap the preview can composite. All the dental
 * decisions live in the pipeline so the phone and the JVM harness run exactly the same code.
 */
class DentalReconstructionEngine {

    data class Output(
        val patch: Bitmap?,
        val roi: PixelBounds,
        val arch: DentalArch?,
        val measuredTeeth: Int,
        val missingTeeth: Int,
        val brokenTeeth: Int,
        val whitenedPixels: Int = 0,
        val maskPixels: Int = 0,
        val reason: String? = null,
        val stabilized: Boolean = false,
        val lockedFrames: Int = 0,
        val stabilizerState: StabilizerState = StabilizerState.SEARCH
    ) {
        val hasGeometry: Boolean get() = arch != null
    }

    private val pipeline = DentalPipeline()

    private var argbBuffer = IntArray(0)
    private var lumBuffer = FloatArray(0)
    private var satBuffer = FloatArray(0)

    fun reconstruct(
        frame: Bitmap,
        mouth: MouthRegion,
        params: RestorationParams,
        custom: ToothCustomization
    ): Output {
        val image = toDentalImage(frame)
        val result = pipeline.process(image, mouth, params, custom)
        val roi = result.roi
        val patch = result.patchArgb?.let { argb ->
            if (roi.width > 0 && roi.height > 0 && argb.size == roi.width * roi.height) {
                Bitmap.createBitmap(argb, roi.width, roi.height, Bitmap.Config.ARGB_8888)
            } else {
                null
            }
        }
        return Output(
            patch = patch,
            roi = roi,
            arch = result.arch,
            measuredTeeth = result.counts.teeth,
            missingTeeth = result.counts.missing,
            brokenTeeth = result.counts.broken,
            whitenedPixels = result.counts.whitenedPixels,
            maskPixels = result.counts.maskPixels,
            reason = result.reason,
            stabilized = result.stabilized,
            lockedFrames = result.lockedFrames,
            stabilizerState = result.stabilizerState
        )
    }

    /** Gives the stabilizer the proportions remembered from an earlier session. */
    fun seedProfile(profile: ToothProfile?) {
        pipeline.seedProfile(profile)
    }

    /** The proportions the current lock confirmed, ready to be stored. */
    fun confirmedProfile(): ToothProfile? = pipeline.confirmedProfile()

    /** Clears the locked teeth; used when the face is lost or the mouth closes. */
    fun resetStabilization() {
        pipeline.resetStabilization()
    }

    fun release() {
        argbBuffer = IntArray(0)
        lumBuffer = FloatArray(0)
        satBuffer = FloatArray(0)
    }

    /** Copies the frame into reusable buffers so a frame costs no allocation. */
    private fun toDentalImage(frame: Bitmap): DentalImage {
        val width = frame.width
        val height = frame.height
        val count = width * height
        if (argbBuffer.size != count) {
            argbBuffer = IntArray(count)
            lumBuffer = FloatArray(count)
            satBuffer = FloatArray(count)
        }
        frame.getPixels(argbBuffer, 0, width, 0, 0, width, height)
        for (i in 0 until count) {
            val p = argbBuffer[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            lumBuffer[i] = 0.299f * r + 0.587f * g + 0.114f * b
            val mx = max(r, max(g, b)).toFloat()
            val mn = min(r, min(g, b)).toFloat()
            satBuffer[i] = if (mx <= 0f) 0f else (mx - mn) / mx
        }
        return DentalImage(width, height, argbBuffer, lumBuffer, satBuffer)
    }
}

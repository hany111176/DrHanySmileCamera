package com.drhany.smilecamera.dental_ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.drhany.smilecamera.ar_rendering.DentalLighting
import com.drhany.smilecamera.ar_rendering.ToothRenderer
import com.drhany.smilecamera.effects.RestorationParams
import com.drhany.smilecamera.effects.ToothCustomization
import com.drhany.smilecamera.face_tracking.MouthRegion
import kotlin.math.max
import kotlin.math.min

/**
 * The reconstruction pipeline: mouth region -> segmentation -> tooth detection -> missing and
 * broken analysis -> arch geometry -> rendered patch.
 *
 * Every stage reports what it found, so the UI can be honest about what is being drawn and the
 * engine never invents teeth where the image gives it nothing to measure.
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
        val reason: String? = null
    ) {
        val hasGeometry: Boolean get() = arch != null
    }

    private val segmentation = DentalSegmentation()
    private val detection = ToothDetectionEngine()
    private val missingDetector = MissingToothDetector()
    private val brokenDetector = BrokenToothDetector()
    private val geometry = ToothGeometryEstimator()
    private val lighting = DentalLighting()
    private val renderer = ToothRenderer()
    private val whitening = WhiteningEngine()

    private var roiBitmap: Bitmap? = null
    private var roiPixels: IntArray? = null
    private var roiPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    fun reconstruct(
        frame: Bitmap,
        mouth: MouthRegion,
        params: RestorationParams,
        custom: ToothCustomization
    ): Output {
        val roi = regionOfInterest(frame.width, frame.height, mouth)
            ?: return Output(null, PixelBounds(0, 0, 0, 0), null, 0, 0, 0, 0, 0, "mouth outside frame")
        val roiImage = crop(frame, roi) ?: return Output(null, roi, null, 0, 0, 0, 0, 0, "crop failed")
        val polygon = toRoiPolygon(mouth, roi, frame.width, frame.height)
        val mask = segmentation.segment(roiImage, polygon)
        val maskPixels = mask.confidence.count { it >= 128 }

        // Whitening works from the mask alone: it needs the enamel pixels, not tooth boundaries.
        val whitenResult = if (params.whitening > 0.001f) {
            whitening.whiten(roiImage, mask, params.whitening)
        } else {
            null
        }

        val detected = detection.detect(mask, roiImage, polygon)
        if (detected.segments.isEmpty() && whitenResult == null) {
            return Output(null, roi, null, 0, 0, 0, 0, maskPixels, "no teeth detected")
        }
        val missing = if (detected.segments.isEmpty()) {
            emptyList()
        } else {
            missingDetector.detect(detected.segments, mask, roiImage, detected.bandTop, detected.bandBottom)
        }
        val archWithoutBroken = if (detected.segments.isEmpty()) {
            null
        } else {
            geometry.estimate(detected.segments, missing, detected.bandTop, detected.bandBottom)
        }
        val broken = if (archWithoutBroken == null) emptyList() else brokenDetector.detect(detected.segments, archWithoutBroken)
        val arch = if (archWithoutBroken == null) {
            null
        } else if (broken.isEmpty()) {
            archWithoutBroken
        } else {
            geometry.estimate(detected.segments, missing + broken, detected.bandTop, detected.bandBottom)
        }
        val estimate = lighting.estimate(roiImage, mask)
        val emptyArch = arch ?: DentalArch(emptyList(), 0f, 0f, 0f, 1f, 1f)
        val patch = renderer.render(
            roiImage,
            mask,
            emptyArch,
            params,
            custom,
            estimate,
            whitenResult?.argb
        )
        return Output(
            patch = patch,
            roi = roi,
            arch = arch,
            measuredTeeth = detected.segments.size,
            missingTeeth = missing.size,
            brokenTeeth = broken.size,
            whitenedPixels = whitenResult?.touchedPixels ?: 0,
            maskPixels = maskPixels
        )
    }

    private fun regionOfInterest(width: Int, height: Int, mouth: MouthRegion): PixelBounds? {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        val points = mouth.innerUpper + mouth.innerLower
        if (points.isEmpty()) return null
        for (p in points) {
            val x = p.x * width
            val y = p.y * height
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        val marginX = (maxX - minX) * 0.14f + 6f
        val marginY = (maxY - minY) * 0.22f + 6f
        val left = (minX - marginX).toInt().coerceIn(0, width - 1)
        val top = (minY - marginY).toInt().coerceIn(0, height - 1)
        val right = (maxX + marginX).toInt().coerceIn(left + 1, width)
        val bottom = (maxY + marginY).toInt().coerceIn(top + 1, height)
        if (right - left < 24 || bottom - top < 12) return null
        return PixelBounds(left, top, right, bottom)
    }

    private fun toRoiPolygon(
        mouth: MouthRegion,
        roi: PixelBounds,
        frameWidth: Int,
        frameHeight: Int
    ): Polygon = RoiMapping.mouthPolygon(
        mouth.innerUpper,
        mouth.innerLower,
        roi,
        frameWidth,
        frameHeight
    )

    private fun crop(frame: Bitmap, roi: PixelBounds): DentalImage? {
        val target = roiBitmap?.takeIf { it.width == roi.width && it.height == roi.height && !it.isRecycled }
            ?: Bitmap.createBitmap(roi.width, roi.height, Bitmap.Config.ARGB_8888).also { roiBitmap = it }
        val canvas = Canvas(target)
        canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
        canvas.drawBitmap(
            frame,
            Rect(roi.left, roi.top, roi.right, roi.bottom),
            Rect(0, 0, roi.width, roi.height),
            roiPaint
        )
        val pixels = roiPixels?.takeIf { it.size == roi.width * roi.height } ?: IntArray(roi.width * roi.height).also { roiPixels = it }
        target.getPixels(pixels, 0, roi.width, 0, 0, roi.width, roi.height)
        return DentalImage.fromArgb(roi.width, roi.height, pixels)
    }

    fun release() {
        renderer.release()
        roiBitmap?.recycle()
        roiBitmap = null
        roiPixels = null
    }

    companion object {
        fun boundsOf(mouth: MouthRegion, width: Int, height: Int): PixelBounds {
            var minX = Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            for (p in mouth.innerUpper + mouth.innerLower) {
                val x = p.x * width
                val y = p.y * height
                minX = min(minX, x)
                maxX = max(maxX, x)
                minY = min(minY, y)
                maxY = max(maxY, y)
            }
            return PixelBounds(minX.toInt(), minY.toInt(), maxX.toInt(), maxY.toInt())
        }
    }
}

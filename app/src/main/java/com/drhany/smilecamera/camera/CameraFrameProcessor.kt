package com.drhany.smilecamera.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy

/**
 * Converts a CameraX frame into an upright ARGB bitmap.
 *
 * Analysis is requested in RGBA_8888 so this is a straight copy instead of a YUV conversion,
 * which is what keeps the pipeline inside the frame budget.
 */
class CameraFrameProcessor {

    fun toBitmap(image: ImageProxy): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width
        val rawWidth = image.width + rowPadding / pixelStride
        val raw = try {
            Bitmap.createBitmap(rawWidth, image.height, Bitmap.Config.ARGB_8888)
        } catch (t: Throwable) {
            return null
        }
        buffer.rewind()
        raw.copyPixelsFromBuffer(buffer)
        val cropped = if (rawWidth != image.width) {
            val c = Bitmap.createBitmap(raw, 0, 0, image.width, image.height)
            if (c !== raw) raw.recycle()
            c
        } else {
            raw
        }
        val rotation = image.imageInfo.rotationDegrees
        return if (rotation == 0) {
            cropped
        } else {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = Bitmap.createBitmap(cropped, 0, 0, cropped.width, cropped.height, matrix, true)
            if (rotated !== cropped) cropped.recycle()
            rotated
        }
    }
}

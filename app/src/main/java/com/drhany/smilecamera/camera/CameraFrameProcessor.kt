package com.drhany.smilecamera.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy

/**
 * Converts a CameraX frame into an upright ARGB bitmap.
 *
 * Analysis is requested as RGBA_8888, but not every device honours that, so the converter checks
 * how many planes it actually got: one plane is RGBA, three planes are YUV_420_888 and are
 * converted with the standard BT.601 coefficients. Treating the Y plane as if it were RGBA is what
 * makes a processed frame look almost black even in good light.
 */
class CameraFrameProcessor {

    var lastError: String? = null
        private set

    fun toBitmap(image: ImageProxy): Bitmap? {
        lastError = null
        val upright = try {
            when (image.planes.size) {
                1 -> fromRgba(image)
                3 -> fromYuv(image)
                else -> {
                    lastError = "Unsupported frame layout (${image.planes.size} planes)"
                    null
                }
            }
        } catch (t: Throwable) {
            lastError = "Frame conversion failed: ${t.message ?: t.javaClass.simpleName}"
            null
        } ?: return null
        return rotate(upright, image.imageInfo.rotationDegrees)
    }

    private fun fromRgba(image: ImageProxy): Bitmap? {
        val plane = image.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride.coerceAtLeast(1)
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width
        val rawWidth = image.width + rowPadding / pixelStride
        val expected = rawWidth * image.height * 4
        if (buffer.capacity() < expected) {
            lastError = "Frame buffer too small (${buffer.capacity()} < $expected)"
            return null
        }
        val raw = Bitmap.createBitmap(rawWidth, image.height, Bitmap.Config.ARGB_8888)
        buffer.rewind()
        raw.copyPixelsFromBuffer(buffer)
        return if (rawWidth != image.width) {
            val cropped = Bitmap.createBitmap(raw, 0, 0, image.width, image.height)
            if (cropped !== raw) raw.recycle()
            cropped
        } else {
            raw
        }
    }

    private fun fromYuv(image: ImageProxy): Bitmap {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val width = image.width
        val height = image.height
        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer
        val pixels = IntArray(width * height)
        for (row in 0 until height) {
            val yRow = row * yPlane.rowStride
            val uvRow = (row / 2)
            for (col in 0 until width) {
                val yIndex = yRow + col * yPlane.pixelStride
                if (yIndex >= yBuffer.capacity()) continue
                val y = (yBuffer.get(yIndex).toInt() and 0xFF) - 16
                val uIndex = uvRow * uPlane.rowStride + (col / 2) * uPlane.pixelStride
                val vIndex = uvRow * vPlane.rowStride + (col / 2) * vPlane.pixelStride
                val u = if (uIndex < uBuffer.capacity()) (uBuffer.get(uIndex).toInt() and 0xFF) - 128 else 0
                val v = if (vIndex < vBuffer.capacity()) (vBuffer.get(vIndex).toInt() and 0xFF) - 128 else 0
                pixels[row * width + col] = com.drhany.smilecamera.utils.ColorConversion.yuvToArgb(
                    (y + 16).coerceIn(0, 255),
                    (u + 128).coerceIn(0, 255),
                    (v + 128).coerceIn(0, 255)
                )
            }
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun rotate(bitmap: Bitmap, degrees: Int): Bitmap {
        if (degrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated !== bitmap) bitmap.recycle()
        return rotated
    }

    /** Mean luma of a frame, sampled sparsely so it stays cheap. */
    fun meanLuma(bitmap: Bitmap): Float {
        val stepX = (bitmap.width / 40).coerceAtLeast(1)
        val stepY = (bitmap.height / 40).coerceAtLeast(1)
        var sum = 0f
        var n = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val p = bitmap.getPixel(x, y)
                sum += com.drhany.smilecamera.utils.ColorConversion.luma(p)
                n++
                x += stepX
            }
            y += stepY
        }
        return if (n == 0) 0f else sum / n
    }
}

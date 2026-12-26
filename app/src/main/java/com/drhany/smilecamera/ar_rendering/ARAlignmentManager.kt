package com.drhany.smilecamera.ar_rendering

import android.graphics.RectF
import com.drhany.smilecamera.dental_ai.PixelBounds
import kotlin.math.max

/**
 * Maps the analysed mouth patch from camera-image space into preview-view space, using the same
 * fill-centre rule PreviewView uses, and mirrors it for the front camera. The result is smoothed
 * over time so the reconstruction sits still while the user talks.
 */
class ARAlignmentManager {

    private var smoothed: RectF? = null

    fun reset() {
        smoothed = null
    }

    fun mapRoi(
        bounds: PixelBounds,
        imageWidth: Int,
        imageHeight: Int,
        viewWidth: Int,
        viewHeight: Int,
        mirror: Boolean,
        smoothing: Float = 0.45f
    ): RectF {
        if (imageWidth <= 0 || imageHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) {
            return RectF(0f, 0f, 0f, 0f)
        }
        val scale = max(viewWidth.toFloat() / imageWidth, viewHeight.toFloat() / imageHeight)
        val offsetX = (viewWidth - imageWidth * scale) / 2f
        val offsetY = (viewHeight - imageHeight * scale) / 2f
        var left = offsetX + bounds.left * scale
        var right = offsetX + bounds.right * scale
        val top = offsetY + bounds.top * scale
        val bottom = offsetY + bounds.bottom * scale
        if (mirror) {
            val mirroredLeft = viewWidth - right
            val mirroredRight = viewWidth - left
            left = mirroredLeft
            right = mirroredRight
        }
        val target = RectF(left, top, right, bottom)
        val previous = smoothed
        val result = if (previous == null) {
            target
        } else {
            val t = smoothing.coerceIn(0f, 1f)
            RectF(
                previous.left + (target.left - previous.left) * t,
                previous.top + (target.top - previous.top) * t,
                previous.right + (target.right - previous.right) * t,
                previous.bottom + (target.bottom - previous.bottom) * t
            )
        }
        smoothed = result
        return result
    }
}

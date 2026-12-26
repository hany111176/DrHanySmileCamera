package com.drhany.smilecamera.utils

/**
 * Standard BT.601 YUV -> RGB, kept as a pure function so the conversion can be tested without a
 * camera. Reading the Y plane as if it were RGBA is what makes a processed frame look black.
 */
object ColorConversion {

    fun yuvToArgb(y: Int, u: Int, v: Int): Int {
        val yScaled = ((y - 16).coerceAtLeast(0)) * 1.164f
        val uCentered = u - 128
        val vCentered = v - 128
        val r = (yScaled + 1.596f * vCentered).toInt().coerceIn(0, 255)
        val g = (yScaled - 0.813f * vCentered - 0.391f * uCentered).toInt().coerceIn(0, 255)
        val b = (yScaled + 2.018f * uCentered).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun luma(argb: Int): Float {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return 0.299f * r + 0.587f * g + 0.114f * b
    }
}

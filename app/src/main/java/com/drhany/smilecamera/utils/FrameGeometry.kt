package com.drhany.smilecamera.utils

/**
 * Rotation bookkeeping for camera frames.
 *
 * CameraX hands us frames in sensor orientation with a rotation hint. The pipeline rotates the
 * bitmap upright before tracking, and this class is the single place that says what "upright"
 * means, so a rotated frame can never be silently mismatched with the preview.
 */
object FrameGeometry {

    fun normalizeRotation(degrees: Int): Int {
        val d = degrees % 360
        return if (d < 0) d + 360 else d
    }

    fun uprightSize(width: Int, height: Int, rotationDegrees: Int): Pair<Int, Int> {
        val r = normalizeRotation(rotationDegrees)
        return if (r == 90 || r == 270) Pair(height, width) else Pair(width, height)
    }

    /** Maps a normalised point from sensor space into upright space. */
    fun toUpright(x: Float, y: Float, rotationDegrees: Int): Pair<Float, Float> {
        return when (normalizeRotation(rotationDegrees)) {
            90 -> Pair(1f - y, x)
            180 -> Pair(1f - x, 1f - y)
            270 -> Pair(y, 1f - x)
            else -> Pair(x, y)
        }
    }
}

package com.drhany.smilecamera.dental_ai

import com.drhany.smilecamera.face_tracking.MouthRegion

/**
 * Turns the mouth landmarks into the region of interest the dental analysis works inside.
 *
 * The landmarks are normalised to the whole frame, so the ROI is computed in frame pixels and the
 * polygon is then translated into ROI coordinates. Keeping that conversion in one place is what
 * makes the mask land on the teeth instead of on empty space.
 */
object MouthRoi {

    fun regionOfInterest(frameWidth: Int, frameHeight: Int, mouth: MouthRegion): PixelBounds? {
        val points = mouth.innerUpper + mouth.innerLower
        if (points.isEmpty()) return null
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (p in points) {
            val x = p.x * frameWidth
            val y = p.y * frameHeight
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        val marginX = (maxX - minX) * 0.14f + 6f
        val marginY = (maxY - minY) * 0.22f + 6f
        val left = (minX - marginX).toInt().coerceIn(0, frameWidth - 1)
        val top = (minY - marginY).toInt().coerceIn(0, frameHeight - 1)
        val right = (maxX + marginX).toInt().coerceIn(left + 1, frameWidth)
        val bottom = (maxY + marginY).toInt().coerceIn(top + 1, frameHeight)
        if (right - left < 24 || bottom - top < 12) return null
        return PixelBounds(left, top, right, bottom)
    }

    fun polygon(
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
}

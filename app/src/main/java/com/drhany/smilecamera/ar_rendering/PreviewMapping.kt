package com.drhany.smilecamera.ar_rendering

/**
 * Pure geometry that maps camera-image coordinates into preview-view coordinates.
 *
 * PreviewView fills the view with the frame (centre-crop), so the mapping is a uniform scale plus
 * a centring offset, and the front camera mirrors horizontally. Kept free of Android types so the
 * maths can be unit tested on the JVM.
 */
object PreviewMapping {

    data class Mapping(
        val scale: Float,
        val offsetX: Float,
        val offsetY: Float,
        val mirror: Boolean,
        val viewWidth: Int,
        val viewHeight: Int
    )

    fun compute(
        imageWidth: Int,
        imageHeight: Int,
        viewWidth: Int,
        viewHeight: Int,
        mirror: Boolean
    ): Mapping {
        if (imageWidth <= 0 || imageHeight <= 0 || viewWidth <= 0 || viewHeight <= 0) {
            return Mapping(1f, 0f, 0f, mirror, viewWidth, viewHeight)
        }
        val scale = maxOf(viewWidth.toFloat() / imageWidth, viewHeight.toFloat() / imageHeight)
        val offsetX = (viewWidth - imageWidth * scale) / 2f
        val offsetY = (viewHeight - imageHeight * scale) / 2f
        return Mapping(scale, offsetX, offsetY, mirror, viewWidth, viewHeight)
    }

    fun mapX(imageX: Float, mapping: Mapping): Float {
        val x = mapping.offsetX + imageX * mapping.scale
        return if (mapping.mirror) mapping.viewWidth - x else x
    }

    fun mapY(imageY: Float, mapping: Mapping): Float = mapping.offsetY + imageY * mapping.scale

    /** Returns left, top, right, bottom in view coordinates. */
    fun mapRect(left: Float, top: Float, right: Float, bottom: Float, mapping: Mapping): FloatArray {
        val x1 = mapX(left, mapping)
        val x2 = mapX(right, mapping)
        return floatArrayOf(
            minOf(x1, x2),
            mapY(top, mapping),
            maxOf(x1, x2),
            mapY(bottom, mapping)
        )
    }
}

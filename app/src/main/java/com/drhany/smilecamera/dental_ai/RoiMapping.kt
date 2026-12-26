package com.drhany.smilecamera.dental_ai

/**
 * Converts landmarks that are normalised to the full frame into coordinates inside a crop.
 *
 * This is the step that used to be wrong: multiplying a normalised landmark by the crop size puts
 * the mouth in the wrong place inside the crop and the tooth mask comes out empty. Keeping the
 * maths here makes it testable on its own.
 */
object RoiMapping {

    fun toRoi(point: FloatPoint, roi: PixelBounds, frameWidth: Int, frameHeight: Int): FloatPoint =
        FloatPoint(point.x * frameWidth - roi.left, point.y * frameHeight - roi.top)

    fun mouthPolygon(
        innerUpper: List<FloatPoint>,
        innerLower: List<FloatPoint>,
        roi: PixelBounds,
        frameWidth: Int,
        frameHeight: Int
    ): Polygon {
        val upper = innerUpper.map { toRoi(it, roi, frameWidth, frameHeight) }
        val lower = innerLower.reversed().map { toRoi(it, roi, frameWidth, frameHeight) }
        return Polygon(upper + lower)
    }
}

package com.drhany.smilecamera.dental_ai

/** Soft tooth/gum classification inside the mouth polygon (0 = not a tooth, 255 = clearly a tooth). */
class ToothMask(
    val width: Int,
    val height: Int,
    val confidence: IntArray,
    val threshold: Float
) {
    fun at(x: Int, y: Int): Int = confidence[y * width + x]

    fun isTooth(x: Int, y: Int, minConfidence: Int = 128): Boolean {
        if (x < 0 || y < 0 || x >= width || y >= height) return false
        return confidence[y * width + x] >= minConfidence
    }
}

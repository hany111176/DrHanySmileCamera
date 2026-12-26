package com.drhany.smilecamera.ar_rendering

import com.drhany.smilecamera.dental_ai.DentalImage
import com.drhany.smilecamera.dental_ai.ToothMask

/**
 * Estimates how the mouth region is lit so the synthetic enamel carries the same brightness and
 * colour temperature as the face around it.
 */
class DentalLighting {

    data class Estimate(
        val meanLuminance: Float,
        val highlightLuminance: Float,
        val warmth: Float,
        val lightFromLeft: Boolean
    ) {
        val brightnessFactor: Float get() = (meanLuminance / 190f).coerceIn(0.75f, 1.18f)
    }

    fun estimate(image: DentalImage, mask: ToothMask): Estimate {
        var sum = 0f
        var n = 0
        var maxLum = 0f
        var leftSum = 0f
        var leftN = 0
        var rightSum = 0f
        var rightN = 0
        var warmSum = 0f
        val midX = image.width / 2
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                if (!mask.isTooth(x, y, 100)) continue
                val lum = image.lum(x, y)
                sum += lum
                n++
                if (lum > maxLum) maxLum = lum
                if (x < midX) {
                    leftSum += lum
                    leftN++
                } else {
                    rightSum += lum
                    rightN++
                }
                val p = image.argbAt(x, y)
                val r = (p shr 16) and 0xFF
                val b = p and 0xFF
                warmSum += (r - b).toFloat()
            }
        }
        if (n == 0) return Estimate(170f, 220f, 0f, true)
        val mean = sum / n
        val leftMean = if (leftN > 0) leftSum / leftN else mean
        val rightMean = if (rightN > 0) rightSum / rightN else mean
        return Estimate(
            meanLuminance = mean,
            highlightLuminance = maxLum,
            warmth = (warmSum / n) / 255f,
            lightFromLeft = leftMean >= rightMean
        )
    }
}

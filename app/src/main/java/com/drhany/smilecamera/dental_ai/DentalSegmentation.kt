package com.drhany.smilecamera.dental_ai

import kotlin.math.roundToInt

/**
 * Separates teeth from gums and the dark oral cavity inside the inner-lip polygon.
 *
 * Teeth are the bright, low-saturation class of the mouth region, so the split threshold is
 * computed per frame with Otsu's method on the luminance histogram of the polygon interior.
 * A fixed threshold would fail under different lighting.
 */
class DentalSegmentation {

    fun segment(image: DentalImage, mouth: Polygon): ToothMask {
        val b = mouth.bounds
        val width = image.width
        val height = image.height
        val confidence = IntArray(width * height)

        val hist = IntArray(BINS)
        var samples = 0
        val top = b.top.coerceAtLeast(0)
        val bottom = b.bottom.coerceAtMost(height)
        val left = b.left.coerceAtLeast(0)
        val right = b.right.coerceAtMost(width)
        // The histogram only needs a sample of the region: stepping every other pixel makes the
        // per-frame cost four times cheaper with no measurable change to the threshold.
        var y = top
        while (y < bottom) {
            var x = left
            while (x < right) {
                if (mouth.contains(x + 0.5f, y + 0.5f)) {
                    val bin = ((image.lum(x, y) / 255f) * (BINS - 1)).roundToInt().coerceIn(0, BINS - 1)
                    hist[bin]++
                    samples++
                }
                x += 2
            }
            y += 2
        }
        if (samples < MIN_SAMPLES) {
            return ToothMask(width, height, confidence, 0f)
        }
        val otsu = otsuThreshold(hist, samples)
        // In dim light the enamel sits only slightly above the gums, so a threshold taken from the
        // histogram alone ends up above the teeth and the mask collapses to a few hundred pixels.
        // The frame's own mean luminance caps the threshold, which keeps the enamel in the mask.
        var lumSum = 0f
        var lumCount = 0
        var y2 = top
        while (y2 < bottom) {
            var x2 = left
            while (x2 < right) {
                if (mouth.contains(x2 + 0.5f, y2 + 0.5f)) {
                    lumSum += image.lum(x2, y2)
                    lumCount++
                }
                x2 += 4
            }
            y2 += 4
        }
        val meanLuma = if (lumCount > 0) lumSum / lumCount else 128f
        val ceiling = (meanLuma * 0.92f).coerceIn(35f, 220f)
        val threshold = (otsu * 255f).coerceAtMost(ceiling).coerceIn(30f, 220f)

        for (y in top until bottom) {
            for (x in left until right) {
                if (!mouth.contains(x + 0.5f, y + 0.5f)) continue
                val lum = image.lum(x, y)
                val sat = image.sat(x, y)
                val bright = ((lum - threshold) / 32f).coerceIn(0f, 1f)
                val desaturated = ((MAX_TOOTH_SATURATION - sat) / 0.18f).coerceIn(0f, 1f)
                // Gums, lips and the tongue are red-dominant; enamel is neutral even when yellowed.
                val redness = redness(image.argbAt(x, y))
                val notGum = 1f - smoothStep(REDNESS_START, REDNESS_FULL, redness)
                val value = (bright * 0.75f + desaturated * 0.25f) * notGum * 255f
                confidence[y * width + x] = value.roundToInt().coerceIn(0, 255)
            }
        }
        return ToothMask(width, height, confidence, threshold)
    }

    private fun redness(argb: Int): Float {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return (r - (g + b) * 0.5f) / 255f
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun otsuThreshold(hist: IntArray, total: Int): Float {
        var sum = 0.0
        for (i in 0 until BINS) sum += i.toDouble() * hist[i]
        var sumB = 0.0
        var wB = 0
        var best = 0.0
        var bestBin = BINS / 2
        for (i in 0 until BINS) {
            wB += hist[i]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += i.toDouble() * hist[i]
            val mB = sumB / wB
            val mF = (sum - sumB) / wF
            val between = wB.toDouble() * wF * (mB - mF) * (mB - mF)
            if (between > best) {
                best = between
                bestBin = i
            }
        }
        return bestBin.toFloat() / (BINS - 1)
    }

    companion object {
        private const val BINS = 64
        private const val MIN_SAMPLES = 200
        const val MAX_TOOTH_SATURATION = 0.45f
        /** Red-dominance above which a pixel is treated as gum/lip, never as enamel. */
        const val REDNESS_START = 0.16f
        const val REDNESS_FULL = 0.30f
    }
}

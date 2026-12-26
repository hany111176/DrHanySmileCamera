package com.drhany.smilecamera.dental_ai

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Real per-pixel teeth whitening.
 *
 * The effect is computed from the frame itself: for every pixel inside the soft tooth mask it
 * lifts the low-frequency luminance toward a ceiling that is never pure white, cuts the yellow
 * component (red+green above blue), and then puts the original high-frequency detail back so the
 * enamel keeps its texture, pits and shading. Shadows and specular highlights are held back so the
 * tooth does not turn into a flat white sticker.
 *
 * The output is an ARGB layer whose alpha is the feathered mask times the intensity, so pixels
 * outside the teeth are untouched and the boundary fades instead of cutting.
 */
class WhiteningEngine(private val config: Config = Config()) {

    data class Config(
        val maxLuminance: Float = 243f,
        val brightenStrength: Float = 0.34f,
        val yellowReduction: Float = 0.45f,
        val texturePreserve: Float = 0.85f,
        val shadowFloor: Float = 42f,
        val shadowFull: Float = 92f,
        val highlightStart: Float = 214f,
        val highlightEnd: Float = 250f,
        val featherRadius: Int = 1,
        val minMaskConfidence: Int = 60
    )

    data class Result(
        val argb: IntArray,
        val alphaMask: IntArray,
        val touchedPixels: Int,
        val meanGain: Float
    )

    fun whiten(image: DentalImage, mask: ToothMask, intensity: Float): Result {
        val k = intensity.coerceIn(0f, 1f)
        val n = image.width * image.height
        val out = IntArray(n)
        val alphaOut = IntArray(n)
        if (k <= 0.001f) {
            return Result(out, alphaOut, 0, 0f)
        }
        val softMask = feather(mask.confidence, image.width, image.height, config.featherRadius)
        val localMean = boxBlurLuminance(image, 1)
        var touched = 0
        var gainSum = 0f

        for (i in 0 until n) {
            val conf = softMask[i]
            if (conf < config.minMaskConfidence) {
                out[i] = 0
                alphaOut[i] = 0
                continue
            }
            val p = image.argb[i]
            var r = ((p shr 16) and 0xFF).toFloat()
            var g = ((p shr 8) and 0xFF).toFloat()
            var b = (p and 0xFF).toFloat()
            val lum = image.luminance[i]
            val mean = localMean[i]
            val detail = lum - mean

            // 1) cut the yellow component without touching overall brightness yet
            val yellow = (((r + g) * 0.5f) - b).coerceAtLeast(0f)
            val cut = yellow * config.yellowReduction * k
            r -= cut * 0.35f
            g -= cut * 0.25f
            b += cut * 0.90f

            // 2) selective brightening of the smooth part only, detail is added back afterwards
            val headroom = (config.maxLuminance - mean).coerceAtLeast(0f)
            val brightenedMean = mean + headroom * config.brightenStrength * k
            val target = (brightenedMean + detail * config.texturePreserve).coerceIn(0f, config.maxLuminance)

            val lumAfterYellow = 0.299f * r + 0.587f * g + 0.114f * b
            val gain = if (lumAfterYellow > 1f) (target / lumAfterYellow).coerceIn(0.85f, 1.95f) else 1f
            r = (r * gain).coerceIn(0f, 255f)
            g = (g * gain).coerceIn(0f, 255f)
            b = (b * gain).coerceIn(0f, 255f)
            // never let a channel clip to pure white
            val peak = max(r, max(g, b))
            if (peak > config.maxLuminance) {
                val scale = config.maxLuminance / peak
                r *= scale
                g *= scale
                b *= scale
            }

            // 3) alpha: soft mask * intensity, damped in shadows and on specular highlights
            val shadow = smoothStep(config.shadowFloor, config.shadowFull, lum)
            val highlight = 1f - 0.65f * smoothStep(config.highlightStart, config.highlightEnd, lum)
            val alpha = (conf / 255f) * k * shadow * highlight
            val alpha255 = (alpha * 255f).roundToInt().coerceIn(0, 255)
            alphaOut[i] = alpha255
            if (alpha255 == 0) {
                out[i] = 0
                continue
            }
            out[i] = (alpha255 shl 24) or
                (r.roundToInt().coerceIn(0, 255) shl 16) or
                (g.roundToInt().coerceIn(0, 255) shl 8) or
                b.roundToInt().coerceIn(0, 255)
            touched++
            gainSum += gain
        }
        return Result(out, alphaOut, touched, if (touched > 0) gainSum / touched else 0f)
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /** Separable box blur over the confidence mask, which feathers the effect boundary. */
    private fun feather(confidence: IntArray, width: Int, height: Int, radius: Int): FloatArray {
        if (radius <= 0) return FloatArray(confidence.size) { confidence[it].toFloat() }
        val horizontal = FloatArray(confidence.size)
        for (y in 0 until height) {
            var sum = 0f
            var count = 0
            for (x in -radius..radius) {
                val xx = x.coerceIn(0, width - 1)
                sum += confidence[y * width + xx]
                count++
            }
            for (x in 0 until width) {
                horizontal[y * width + x] = sum / count
                val outX = (x - radius).coerceIn(0, width - 1)
                val inX = (x + radius + 1).coerceIn(0, width - 1)
                sum += confidence[y * width + inX] - confidence[y * width + outX]
            }
        }
        val result = FloatArray(confidence.size)
        for (x in 0 until width) {
            var sum = 0f
            var count = 0
            for (y in -radius..radius) {
                val yy = y.coerceIn(0, height - 1)
                sum += horizontal[yy * width + x]
                count++
            }
            for (y in 0 until height) {
                result[y * width + x] = sum / count
                val outY = (y - radius).coerceIn(0, height - 1)
                val inY = (y + radius + 1).coerceIn(0, height - 1)
                sum += horizontal[inY * width + x] - horizontal[outY * width + x]
            }
        }
        return result
    }

    /** Local mean luminance, the smooth component the brightening acts on. */
    private fun boxBlurLuminance(image: DentalImage, radius: Int): FloatArray {
        val width = image.width
        val height = image.height
        val lum = image.luminance
        val horizontal = FloatArray(lum.size)
        val window = radius * 2 + 1
        for (y in 0 until height) {
            var sum = 0f
            for (x in -radius..radius) sum += lum[y * width + x.coerceIn(0, width - 1)]
            for (x in 0 until width) {
                horizontal[y * width + x] = sum / window
                val outX = (x - radius).coerceIn(0, width - 1)
                val inX = (x + radius + 1).coerceIn(0, width - 1)
                sum += lum[y * width + inX] - lum[y * width + outX]
            }
        }
        val result = FloatArray(lum.size)
        for (x in 0 until width) {
            var sum = 0f
            for (y in -radius..radius) sum += horizontal[y.coerceIn(0, height - 1) * width + x]
            for (y in 0 until height) {
                result[y * width + x] = sum / window
                val outY = (y - radius).coerceIn(0, height - 1)
                val inY = (y + radius + 1).coerceIn(0, height - 1)
                sum += horizontal[inY * width + x] - horizontal[outY * width + x]
            }
        }
        return result
    }

    companion object {
        /** Convenience used by the UI to label the slider stops. */
        fun label(intensity: Float): String = when {
            intensity <= 0.02f -> "Original"
            intensity < 0.375f -> "Subtle"
            intensity < 0.625f -> "Natural"
            intensity < 0.875f -> "Strong"
            else -> "Maximum"
        }

        fun clampChannel(v: Float): Int = min(255, max(0, v.roundToInt()))
    }
}

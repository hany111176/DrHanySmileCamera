package com.drhany.smilecamera.dental_ai

import kotlin.math.max
import kotlin.math.min

/**
 * A plain-array image used by the dental analysis. Kept free of Android types so the whole
 * detection pipeline can be unit tested on the JVM.
 */
class DentalImage(
    val width: Int,
    val height: Int,
    val argb: IntArray,
    val luminance: FloatArray,
    val saturation: FloatArray
) {
    init {
        require(argb.size == width * height) { "argb size mismatch" }
        require(luminance.size == width * height) { "luminance size mismatch" }
        require(saturation.size == width * height) { "saturation size mismatch" }
    }

    fun index(x: Int, y: Int): Int = y * width + x

    fun lum(x: Int, y: Int): Float = luminance[index(x, y)]

    fun sat(x: Int, y: Int): Float = saturation[index(x, y)]

    fun argbAt(x: Int, y: Int): Int = argb[index(x, y)]

    fun subImage(left: Int, top: Int, right: Int, bottom: Int): DentalImage {
        val w = (right - left).coerceAtLeast(1)
        val h = (bottom - top).coerceAtLeast(1)
        val outArgb = IntArray(w * h)
        val outLum = FloatArray(w * h)
        val outSat = FloatArray(w * h)
        for (y in 0 until h) {
            val sy = min(height - 1, top + y)
            for (x in 0 until w) {
                val sx = min(width - 1, left + x)
                val si = sy * width + sx
                val di = y * w + x
                outArgb[di] = argb[si]
                outLum[di] = luminance[si]
                outSat[di] = saturation[si]
            }
        }
        return DentalImage(w, h, outArgb, outLum, outSat)
    }

    companion object {
        fun fromArgb(width: Int, height: Int, argb: IntArray): DentalImage {
            val lum = FloatArray(argb.size)
            val sat = FloatArray(argb.size)
            for (i in argb.indices) {
                val p = argb[i]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                lum[i] = 0.299f * r + 0.587f * g + 0.114f * b
                val mx = max(r, max(g, b)).toFloat()
                val mn = min(r, min(g, b)).toFloat()
                sat[i] = if (mx <= 0f) 0f else (mx - mn) / mx
            }
            return DentalImage(width, height, argb, lum, sat)
        }
    }
}

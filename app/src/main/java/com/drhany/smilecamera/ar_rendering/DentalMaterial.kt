package com.drhany.smilecamera.ar_rendering

import kotlin.math.max
import kotlin.math.min

/**
 * Enamel colour maths. Everything is derived from the user's own neighbouring teeth so the
 * reconstruction never looks like a pasted white block, then nudged by the mode's whitening.
 */
object DentalMaterial {

    fun channel(color: Int, shift: Int): Int = (color shr shift) and 0xFF

    fun argb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    fun average(colors: List<Int>): Int {
        if (colors.isEmpty()) return argb(232, 226, 214)
        var r = 0
        var g = 0
        var b = 0
        for (c in colors) {
            r += channel(c, 16)
            g += channel(c, 8)
            b += channel(c, 0)
        }
        val n = colors.size
        return argb(r / n, g / n, b / n)
    }

    fun blend(a: Int, b: Int, t: Float): Int {
        val tt = t.coerceIn(0f, 1f)
        return argb(
            (channel(a, 16) + (channel(b, 16) - channel(a, 16)) * tt).toInt(),
            (channel(a, 8) + (channel(b, 8) - channel(a, 8)) * tt).toInt(),
            (channel(a, 0) + (channel(b, 0) - channel(a, 0)) * tt).toInt()
        )
    }

    fun scale(color: Int, factor: Float): Int = argb(
        (channel(color, 16) * factor).toInt(),
        (channel(color, 8) * factor).toInt(),
        (channel(color, 0) * factor).toInt()
    )

    /**
     * Builds the enamel shade for a reconstructed tooth: the neighbours' colour, lifted toward
     * white by the mode's whitening, and kept warm so it never turns clinical blue-white.
     */
    fun enamel(neighbourColors: List<Int>, whitening: Float, colorShift: Float): Int {
        val base = average(neighbourColors)
        val target = argb(247, 244, 236)
        val lifted = blend(base, target, whitening.coerceIn(0f, 0.75f))
        val warm = argb(
            (channel(lifted, 16) + colorShift * 10f).toInt(),
            (channel(lifted, 8) + colorShift * 3f).toInt(),
            (channel(lifted, 0) - colorShift * 8f).toInt()
        )
        return warm
    }

    /** Cervical (gum-side) shade is darker and warmer; the incisal third is lighter and greyer. */
    fun cervicalShade(enamel: Int): Int = argb(
        (channel(enamel, 16) * 0.86f).toInt(),
        (channel(enamel, 8) * 0.85f).toInt(),
        (channel(enamel, 0) * 0.82f).toInt()
    )

    fun incisalShade(enamel: Int): Int = argb(
        min(255, (channel(enamel, 16) * 1.02f + 6).toInt()),
        min(255, (channel(enamel, 8) * 1.03f + 7).toInt()),
        min(255, (channel(enamel, 0) * 1.04f + 9).toInt())
    )

    fun interproximalShade(enamel: Int): Int = argb(
        (channel(enamel, 16) * 0.72f).toInt(),
        (channel(enamel, 8) * 0.71f).toInt(),
        (channel(enamel, 0) * 0.70f).toInt()
    )

    fun clampColor(v: Float): Int = max(0, min(255, v.toInt()))
}

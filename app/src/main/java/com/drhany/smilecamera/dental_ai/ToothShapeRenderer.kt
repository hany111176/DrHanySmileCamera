package com.drhany.smilecamera.dental_ai

import com.drhany.smilecamera.ar_rendering.DentalLighting
import com.drhany.smilecamera.ar_rendering.DentalMaterial
import com.drhany.smilecamera.effects.RestorationParams
import com.drhany.smilecamera.effects.ToothCustomization
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Draws the reconstructed teeth as real tooth shapes instead of pasted rectangles.
 *
 * The renderer is pure Kotlin on an ARGB array so the exact same code runs on the phone and in the
 * JVM harness that produces the before/after evidence. Each tooth gets its own outline (narrow at
 * the gum, widest at the middle third, rounded incisal edge), a cervical-to-incisal shade taken
 * from the neighbouring enamel, an interproximal contact shadow, a specular highlight placed by
 * the estimated light direction, a lip shadow at the gum line, and a translucent incisal third.
 */
class ToothShapeRenderer {

    fun render(
        image: DentalImage,
        mask: ToothMask,
        arch: DentalArch,
        params: RestorationParams,
        custom: ToothCustomization,
        lighting: DentalLighting.Estimate,
        whiteningLayer: IntArray? = null
    ): IntArray? {
        val fillable = arch.slots.filter { slot ->
            when (slot.kind) {
                SlotKind.MISSING -> params.fillMissingTeeth
                SlotKind.BROKEN -> params.repairBrokenTeeth
                SlotKind.EXISTING -> false
            }
        }
        val wantsWhitening = whiteningLayer != null || params.whitening > 0.02f
        if (fillable.isEmpty() && !wantsWhitening) return null

        val out = IntArray(image.width * image.height)
        if (whiteningLayer != null) {
            System.arraycopy(whiteningLayer, 0, out, 0, out.size)
        } else if (params.whitening > 0.02f) {
            paintWhitening(out, image, mask, params.whitening, lighting)
        }
        if (fillable.isEmpty()) return out

        val existing = arch.slots.filter { it.kind == SlotKind.EXISTING }
        for (slot in fillable) {
            // Shade from the teeth right next to the slot: the far side of the mouth is a different
            // colour, and averaging it in is what made the drawn tooth look like a separate object.
            val nearest = existing
                .sortedBy { kotlin.math.abs(it.centerX - slot.centerX) }
                .take(2)
                .map { it.color }
            drawTooth(out, image.width, image.height, slot, arch, nearest, params, custom, lighting)
        }
        return out
    }

    private fun paintWhitening(
        out: IntArray,
        image: DentalImage,
        mask: ToothMask,
        strength: Float,
        lighting: DentalLighting.Estimate
    ) {
        val tint = DentalMaterial.scale(
            DentalMaterial.argb(252, 250, 244),
            lighting.brightnessFactor
        )
        val tr = DentalMaterial.channel(tint, 16)
        val tg = DentalMaterial.channel(tint, 8)
        val tb = DentalMaterial.channel(tint, 0)
        for (i in out.indices) {
            val conf = mask.confidence[i]
            if (conf < 40) continue
            val alpha = (conf / 255f) * strength * 0.42f * 255f
            out[i] = (alpha.toInt().coerceIn(0, 255) shl 24) or (tr shl 16) or (tg shl 8) or tb
        }
    }

    private fun drawTooth(
        out: IntArray,
        width: Int,
        height: Int,
        slot: ToothSlot,
        arch: DentalArch,
        neighbours: List<Int>,
        params: RestorationParams,
        custom: ToothCustomization,
        lighting: DentalLighting.Estimate
    ) {
        val enamelBase = DentalMaterial.enamel(
            if (neighbours.isEmpty()) listOf(slot.color) else neighbours,
            params.whitening,
            custom.colorShift()
        )
        val enamel = DentalMaterial.scale(enamelBase, lighting.brightnessFactor)

        // A socket can be wider than a tooth (an extraction plus a diastema). The drawn tooth keeps
        // natural proportions and stays centred in the space instead of stretching to fill it.
        val naturalWidth = if (arch.medianWidth > 2f) arch.medianWidth else slot.width
        val toothWidth = minOf(slot.width, naturalWidth * 1.18f) * params.widthScale * custom.sizeScale()
        val centreX = slot.centerX
        val topY = slot.top + (slot.bottom - slot.top) * 0.04f
        val bottomY = slot.bottom
        val toothHeight = (bottomY - topY) * params.heightScale * custom.sizeScale()
        if (toothWidth < 3f || toothHeight < 3f) return

        val cervical = DentalMaterial.cervicalShade(enamel)
        val incisal = DentalMaterial.incisalShade(enamel)
        val contact = DentalMaterial.interproximalShade(enamel)
        val highlight = if (lighting.lightFromLeft) -0.24f else 0.24f

        val firstRow = max(0, topY.toInt())
        val lastRow = min(height - 1, (topY + toothHeight).toInt() + 1)
        for (y in firstRow..lastRow) {
            val t = ((y - topY) / toothHeight).coerceIn(0f, 1f)
            val half = toothWidth * 0.5f * widthProfile(t)
            if (half <= 0.5f) continue
            val rowFeather = edgeFeather(y.toFloat(), topY, topY + toothHeight)
            if (rowFeather <= 0.02f) continue
            var rowColor = rowShade(t, cervical, enamel, incisal, params.translucency)
            // The cervical margin sits in the shadow of the lip; the incisal third catches the light.
            if (t < 0.20f) rowColor = DentalMaterial.scale(rowColor, 1f - (0.20f - t) * 0.75f)
            val xL = centreX - half
            val xR = centreX + half
            val firstX = max(0, xL.toInt() - 1)
            val lastX = min(width - 1, xR.toInt() + 1)
            for (x in firstX..lastX) {
                val cov = horizontalCoverage(x.toFloat(), xL, xR)
                if (cov <= 0.02f) continue
                var color = rowColor
                // Interproximal shadow: the sides of a tooth are darker where it meets its neighbour.
                val edgeZone = max(1f, toothWidth * 0.16f)
                val edgeDist = min(x - xL, xR - x) / edgeZone
                if (edgeDist < 1f) {
                    color = DentalMaterial.blend(color, contact, (1f - edgeDist) * 0.5f)
                }
                // Specular streak: a soft vertical gloss band, brighter toward the incisal half.
                val across = (x - centreX) / max(1f, half) - highlight
                val gloss = params.gloss * 0.5f * exp(-(across * across) / 0.06f) *
                    smoothBump(t, 0.15f, 0.85f)
                if (gloss > 0.01f) color = addLight(color, gloss)
                val alpha = (ALPHA * cov * rowFeather).toInt().coerceIn(0, 255)
                if (alpha <= 2) continue
                compositeOver(out, y * width + x, color, alpha)
            }
        }
    }

    /** 0 at both ends, 1 in the middle third: where a specular streak is actually visible. */
    private fun smoothBump(t: Float, from: Float, to: Float): Float {
        if (t <= from || t >= to) return 0f
        val k = (t - from) / (to - from)
        return (k * (1f - k) * 4f).coerceIn(0f, 1f)
    }

    /** Relative half-width of the tooth at depth [t]: narrow at the gum, widest at the middle. */
    private fun widthProfile(t: Float): Float {
        val points = PROFILE
        if (t <= points[0].first) return points[0].second
        for (i in 0 until points.size - 1) {
            val a = points[i]
            val b = points[i + 1]
            if (t <= b.first) {
                val span = (b.first - a.first).coerceAtLeast(1e-4f)
                val k = (t - a.first) / span
                val eased = k * k * (3f - 2f * k)
                return a.second + (b.second - a.second) * eased
            }
        }
        return points.last().second
    }

    private fun rowShade(t: Float, cervical: Int, enamel: Int, incisal: Int, translucency: Float): Int {
        return when {
            t < 0.45f -> DentalMaterial.blend(cervical, enamel, t / 0.45f)
            t < 0.80f -> DentalMaterial.blend(enamel, incisal, (t - 0.45f) / 0.35f)
            else -> {
                val grey = DentalMaterial.argb(196, 214, 220)
                DentalMaterial.blend(incisal, grey, (translucency * 0.35f * ((t - 0.80f) / 0.20f)).coerceIn(0f, 0.4f))
            }
        }
    }

    private fun edgeFeather(y: Float, y0: Float, y1: Float): Float {
        val top = ((y - y0) / FEATHER_PX).coerceIn(0f, 1f)
        val bottom = ((y1 - y) / FEATHER_PX).coerceIn(0f, 1f)
        return min(top, bottom)
    }

    private fun horizontalCoverage(x: Float, xL: Float, xR: Float): Float {
        val left = max(x, xL)
        val right = min(x + 1f, xR)
        return (right - left).coerceIn(0f, 1f)
    }

    private fun addLight(color: Int, amount: Float): Int = DentalMaterial.argb(
        (DentalMaterial.channel(color, 16) + (255 - DentalMaterial.channel(color, 16)) * amount).toInt(),
        (DentalMaterial.channel(color, 8) + (255 - DentalMaterial.channel(color, 8)) * amount).toInt(),
        (DentalMaterial.channel(color, 0) + (255 - DentalMaterial.channel(color, 0)) * amount).toInt()
    )

    private fun compositeOver(out: IntArray, index: Int, src: Int, alpha: Int) {
        if (alpha >= 255) {
            out[index] = (0xFF shl 24) or (src and 0x00FFFFFF)
            return
        }
        val dst = out[index]
        val dstA = (dst ushr 24) and 0xFF
        if (dstA == 0) {
            out[index] = (alpha shl 24) or (src and 0x00FFFFFF)
            return
        }
        val sa = alpha / 255f
        val da = dstA / 255f
        val outA = sa + da * (1f - sa)
        if (outA <= 0f) {
            out[index] = 0
            return
        }
        fun mix(s: Int, d: Int): Int = ((s * sa + d * da * (1f - sa)) / outA).toInt().coerceIn(0, 255)
        val r = mix((src shr 16) and 0xFF, (dst shr 16) and 0xFF)
        val g = mix((src shr 8) and 0xFF, (dst shr 8) and 0xFF)
        val b = mix(src and 0xFF, dst and 0xFF)
        out[index] = ((outA * 255f).toInt().coerceIn(0, 255) shl 24) or (r shl 16) or (g shl 8) or b
    }

    companion object {
        private const val FEATHER_PX = 2.4f
        private const val ALPHA = 236f

        /** Half-width as a fraction of the widest point, from the gum line (0) to the edge (1). */
        private val PROFILE = arrayOf(
            0.00f to 0.78f,
            0.18f to 0.90f,
            0.42f to 0.99f,
            0.66f to 1.00f,
            0.86f to 0.97f,
            0.96f to 0.92f,
            1.00f to 0.86f
        )
    }
}

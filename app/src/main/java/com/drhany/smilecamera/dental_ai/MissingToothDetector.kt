package com.drhany.smilecamera.dental_ai

/**
 * Finds slots between two measured teeth that are too wide for a normal contact and whose pixels
 * are darker than the neighbouring enamel. That combination is what a missing or extracted tooth
 * looks like from the camera; a healthy but low-contrast tooth stays dark-free and is not filled.
 */
class MissingToothDetector {

    fun detect(
        segments: List<ToothSegment>,
        mask: ToothMask,
        image: DentalImage,
        bandTop: Int,
        bandBottom: Int
    ): List<ToothSlot> {
        if (segments.size < 2) return emptyList()
        val widths = segments.map { it.width.toFloat() }.sorted()
        val medianWidth = widths[widths.size / 2]
        if (medianWidth <= 1f) return emptyList()

        val slots = ArrayList<ToothSlot>()
        for (i in 0 until segments.size - 1) {
            val a = segments[i]
            val b = segments[i + 1]
            val gap = (b.left - a.right).toFloat()
            if (gap < medianWidth * MIN_GAP_RATIO) continue
            val count = Math.round(gap / medianWidth).coerceIn(1, MAX_SLOTS_PER_GAP)
            val slotWidth = gap / count
            val neighbourLum = (toothLuminance(image, mask, a) + toothLuminance(image, mask, b)) / 2f
            for (k in 0 until count) {
                val left = a.right + slotWidth * k
                val right = left + slotWidth
                val gapLum = regionLuminance(image, mask, left, right, bandTop, bandBottom)
                if (gapLum > neighbourLum * MAX_RELATIVE_LUMINANCE) continue
                val top = ((a.top + b.top) / 2).toFloat()
                val bottom = ((a.edgeY + b.edgeY) / 2).toFloat()
                val color = blend(a.meanColor, b.meanColor)
                slots.add(
                    ToothSlot(
                        left = left,
                        right = right,
                        top = top,
                        bottom = bottom,
                        kind = SlotKind.MISSING,
                        color = color,
                        confidence = ((neighbourLum - gapLum) / neighbourLum.coerceAtLeast(1f)).coerceIn(0.2f, 1f)
                    )
                )
            }
        }
        return slots
    }

    private fun toothLuminance(image: DentalImage, mask: ToothMask, s: ToothSegment): Float {
        var sum = 0f
        var n = 0
        for (y in s.top..s.bottom) {
            for (x in s.left until s.right) {
                if (!mask.isTooth(x, y, 180)) continue
                sum += image.lum(x, y)
                n++
            }
        }
        return if (n == 0) 180f else sum / n
    }

    private fun regionLuminance(
        image: DentalImage,
        mask: ToothMask,
        left: Float,
        right: Float,
        top: Int,
        bottom: Int
    ): Float {
        var sum = 0f
        var n = 0
        val x0 = left.toInt().coerceAtLeast(0)
        val x1 = right.toInt().coerceAtMost(image.width - 1)
        for (y in top..bottom) {
            for (x in x0..x1) {
                if (y < 0 || y >= image.height) continue
                sum += image.lum(x, y)
                n++
            }
        }
        return if (n == 0) 0f else sum / n
    }

    private fun blend(a: Int, b: Int): Int {
        val ar = (a shr 16) and 0xFF
        val ag = (a shr 8) and 0xFF
        val ab = a and 0xFF
        val br = (b shr 16) and 0xFF
        val bg = (b shr 8) and 0xFF
        val bb = b and 0xFF
        return (0xFF shl 24) or (((ar + br) / 2) shl 16) or (((ag + bg) / 2) shl 8) or ((ab + bb) / 2)
    }

    companion object {
        const val MIN_GAP_RATIO = 0.45f
        const val MAX_RELATIVE_LUMINANCE = 0.82f
        private const val MAX_SLOTS_PER_GAP = 3
    }
}

package com.drhany.smilecamera.dental_ai

import com.drhany.smilecamera.ar_rendering.DentalMaterial

/**
 * Finds the tooth slots that are genuinely empty.
 *
 * A slot counts as missing only when three independent measurements agree: the space between two
 * measured teeth is wide enough for a tooth, the enamel mask does not cover that space, and the
 * pixels inside it are darker than the enamel on both sides. A contact line between two touching
 * teeth fails the width test, a diastema fails it too (it is narrower than a third of a tooth),
 * and a bright but low-contrast tooth fails the darkness test. That is what stops healthy teeth
 * from being reported as missing.
 */
class ArchGapEstimator {

    data class Measurement(
        val slots: List<ToothSlot>,
        val narrowGaps: Int,
        val toothWidth: Float
    )

    fun estimate(
        segments: List<ToothSegment>,
        mask: ToothMask,
        image: DentalImage,
        bandTop: Int,
        bandBottom: Int
    ): Measurement {
        if (segments.size < 2) return Measurement(emptyList(), 0, 0f)
        val ordered = segments.sortedBy { it.left }
        val widths = ordered.map { it.width.toFloat() }.sorted()
        val pitch = widths[widths.size / 2]
        if (pitch <= 2f) return Measurement(emptyList(), 0, pitch)

        val slots = ArrayList<ToothSlot>()
        var narrow = 0
        for (i in 0 until ordered.size - 1) {
            val a = ordered[i]
            val b = ordered[i + 1]
            val gap = (b.left - a.right).toFloat()
            if (gap <= 1f) continue
            // With only one tooth on each side of the hole there is no better reference than the
            // narrower of the two, which is what a real extraction leaves behind.
            val reference = if (ordered.size <= 2) {
                minOf(a.width, b.width).toFloat()
            } else {
                pitch
            }
            if (gap < reference * MIN_SLOT_RATIO) {
                narrow++
                continue
            }
            // A removed tooth is about one pitch wide; only a clearly wider hole holds two.
            val count = Math.round(gap / (pitch * 1.15f)).coerceIn(1, MAX_SLOTS_PER_GAP)
            val slotWidth = gap / count
            val enamelLum = (enamelLuminance(image, mask, a) + enamelLuminance(image, mask, b)) / 2f
            for (k in 0 until count) {
                val left = a.right + slotWidth * k
                val right = left + slotWidth
                val coverage = maskCoverage(mask, left, right, bandTop, bandBottom)
                val slotLum = regionLuminance(image, left, right, bandTop, bandBottom)
                if (coverage > MAX_SLOT_COVERAGE) continue
                if (slotLum > enamelLum * MAX_RELATIVE_LUMINANCE) continue
                slots.add(
                    ToothSlot(
                        left = left,
                        right = right,
                        top = bandTop.toFloat(),
                        bottom = ((a.edgeY + b.edgeY) / 2).toFloat(),
                        kind = SlotKind.MISSING,
                        color = DentalMaterial.blend(a.meanColor, b.meanColor, 0.5f),
                        confidence = (
                            (1f - coverage) * 0.6f +
                                (1f - slotLum / enamelLum.coerceAtLeast(1f)) * 0.4f
                            ).coerceIn(0.2f, 1f)
                    )
                )
            }
        }
        return Measurement(slots, narrow, pitch)
    }

    private fun maskCoverage(mask: ToothMask, left: Float, right: Float, top: Int, bottom: Int): Float {
        val x0 = left.toInt().coerceAtLeast(0)
        val x1 = right.toInt().coerceAtMost(mask.width - 1)
        if (x1 < x0) return 1f
        var tooth = 0
        var total = 0
        for (y in top..bottom) {
            if (y < 0 || y >= mask.height) continue
            for (x in x0..x1) {
                total++
                if (mask.isTooth(x, y, 128)) tooth++
            }
        }
        return if (total == 0) 1f else tooth.toFloat() / total
    }

    private fun regionLuminance(image: DentalImage, left: Float, right: Float, top: Int, bottom: Int): Float {
        val x0 = left.toInt().coerceAtLeast(0)
        val x1 = right.toInt().coerceAtMost(image.width - 1)
        var sum = 0f
        var n = 0
        for (y in top..bottom) {
            if (y < 0 || y >= image.height) continue
            for (x in x0..x1) {
                sum += image.lum(x, y)
                n++
            }
        }
        return if (n == 0) 0f else sum / n
    }

    private fun enamelLuminance(image: DentalImage, mask: ToothMask, s: ToothSegment): Float {
        var sum = 0f
        var n = 0
        for (y in s.top..s.bottom) {
            for (x in s.left until s.right) {
                if (!mask.isTooth(x, y, 180)) continue
                sum += image.lum(x, y)
                n++
            }
        }
        return if (n == 0) 170f else sum / n
    }

    companion object {
        /** A slot narrower than this fraction of a tooth is a contact or a diastema, not a hole. */
        const val MIN_SLOT_RATIO = 0.45f
        /** More enamel than this inside the slot means a tooth is there after all. */
        const val MAX_SLOT_COVERAGE = 0.35f
        const val MAX_RELATIVE_LUMINANCE = 0.92f
        private const val MAX_SLOTS_PER_GAP = 2
    }
}

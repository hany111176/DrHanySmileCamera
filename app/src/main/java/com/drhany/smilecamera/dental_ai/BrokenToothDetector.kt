package com.drhany.smilecamera.dental_ai

import kotlin.math.abs

/**
 * Flags teeth whose incisal edge sits clearly above the arch the other teeth follow: a chipped,
 * worn or broken edge.
 *
 * The reference is a curve fitted to the healthy teeth, with one outlier rejection pass. Comparing
 * a tooth with its immediate neighbours alone was not enough: real arches are irregular (a lateral
 * incisor really is shorter than a central one), so a healthy short tooth next to a chipped one
 * hid the damage. Fitting the arch and rejecting the worst outlier finds the tooth that does not
 * belong to the curve.
 */
class BrokenToothDetector {

    fun detect(segments: List<ToothSegment>, arch: DentalArch?): List<ToothSlot> {
        if (segments.size < 3) return emptyList()
        val heights = segments.map { it.height.toFloat() }.sorted()
        val medianHeight = heights[heights.size / 2]
        if (medianHeight <= 1f) return emptyList()

        // Only teeth the mask actually covers take part in the fit; a sliver at the edge of the
        // mouth would drag the curve with it.
        val usable = segments.filter { it.coverage >= MIN_FIT_COVERAGE }.sortedBy { it.left }
        if (usable.size < 3) return emptyList()

        var curve = fit(usable)
        val worst = usable.maxByOrNull { curve(it.centerX) - it.edgeY }
        if (worst != null) {
            val worstShortfall = curve(worst.centerX) - worst.edgeY
            if (worstShortfall > medianHeight * OUTLIER_RATIO) {
                val withoutWorst = usable.filter { it !== worst }
                if (withoutWorst.size >= 3) curve = fit(withoutWorst)
            }
        }

        val results = ArrayList<ToothSlot>()
        for (s in usable) {
            val expected = curve(s.centerX)
            val shortfall = expected - s.edgeY
            if (shortfall > medianHeight * MIN_SHORTFALL_RATIO) {
                results.add(
                    ToothSlot(
                        left = s.left.toFloat(),
                        right = s.right.toFloat(),
                        top = s.top.toFloat(),
                        bottom = expected,
                        kind = SlotKind.BROKEN,
                        color = s.meanColor,
                        confidence = (shortfall / medianHeight).coerceIn(0.2f, 1f)
                    )
                )
            }
        }
        return results
    }

    /** Least-squares quadratic through the incisal edges; linear if there are only three teeth. */
    private fun fit(segments: List<ToothSegment>): (Float) -> Float {
        val n = segments.size
        if (n < 3) {
            val mean = segments.map { it.edgeY.toFloat() }.average().toFloat()
            return { _ -> mean }
        }
        var sx = 0.0
        var sx2 = 0.0
        var sx3 = 0.0
        var sx4 = 0.0
        var sy = 0.0
        var sxy = 0.0
        var sx2y = 0.0
        for (s in segments) {
            val x = s.centerX.toDouble()
            val y = s.edgeY.toDouble()
            sx += x
            sx2 += x * x
            sx3 += x * x * x
            sx4 += x * x * x * x
            sy += y
            sxy += x * y
            sx2y += x * x * y
        }
        val m = arrayOf(
            doubleArrayOf(n.toDouble(), sx, sx2),
            doubleArrayOf(sx, sx2, sx3),
            doubleArrayOf(sx2, sx3, sx4)
        )
        val v = doubleArrayOf(sy, sxy, sx2y)
        val det = det3(m)
        if (abs(det) < 1e-6) {
            val mean = segments.map { it.edgeY.toFloat() }.average().toFloat()
            return { _ -> mean }
        }
        val a = det3(replace(m, 0, v)) / det
        val b = det3(replace(m, 1, v)) / det
        val c = det3(replace(m, 2, v)) / det
        return { x -> (a + b * x + c * x * x).toFloat() }
    }

    private fun replace(m: Array<DoubleArray>, column: Int, v: DoubleArray): Array<DoubleArray> {
        val copy = Array(3) { m[it].copyOf() }
        for (r in 0 until 3) copy[r][column] = v[r]
        return copy
    }

    private fun det3(m: Array<DoubleArray>): Double =
        m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) -
            m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0]) +
            m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0])

    companion object {
        /** How far above the fitted arch an edge has to sit to count as broken. */
        const val MIN_SHORTFALL_RATIO = 0.12f
        /** A tooth this far above the first fit is the outlier the curve is refitted without. */
        const val OUTLIER_RATIO = 0.15f
        private const val MIN_FIT_COVERAGE = 0.45f
    }
}

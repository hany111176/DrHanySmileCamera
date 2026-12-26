package com.drhany.smilecamera.dental_ai

/**
 * Fits a quadratic dental arch through the measured incisal edges and produces the slot geometry
 * the renderer needs: where each tooth sits, how wide it is and how deep its edge should be.
 */
class ToothGeometryEstimator {

    fun estimate(
        segments: List<ToothSegment>,
        extraSlots: List<ToothSlot>,
        bandTop: Int,
        bandBottom: Int
    ): DentalArch {
        if (segments.isEmpty()) {
            return DentalArch(extraSlots, 0f, 0f, 0f, 1f, 1f)
        }
        val widths = segments.map { it.width.toFloat() }.sorted()
        val heights = segments.map { it.height.toFloat() }.sorted()
        val medianWidth = widths[widths.size / 2].coerceAtLeast(1f)
        val medianHeight = heights[heights.size / 2].coerceAtLeast(1f)

        val n = segments.size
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
        val a: Float
        val b: Float
        val c: Float
        if (n >= 4) {
            // Solve the 3x3 normal equations with Cramer's rule.
            val m = arrayOf(
                doubleArrayOf(n.toDouble(), sx, sx2),
                doubleArrayOf(sx, sx2, sx3),
                doubleArrayOf(sx2, sx3, sx4)
            )
            val v = doubleArrayOf(sy, sxy, sx2y)
            val det = det3(m)
            if (kotlin.math.abs(det) > 1e-6) {
                a = (det3(replace(m, 0, v)) / det).toFloat()
                b = (det3(replace(m, 1, v)) / det).toFloat()
                c = (det3(replace(m, 2, v)) / det).toFloat()
            } else {
                a = medianEdge(segments)
                b = 0f
                c = 0f
            }
        } else {
            a = medianEdge(segments)
            b = 0f
            c = 0f
        }

        val slots = ArrayList<ToothSlot>()
        for (s in segments) {
            slots.add(
                ToothSlot(
                    left = s.left.toFloat(),
                    right = s.right.toFloat(),
                    top = s.top.toFloat(),
                    bottom = s.edgeY.toFloat(),
                    kind = SlotKind.EXISTING,
                    color = s.meanColor,
                    confidence = s.confidence
                )
            )
        }
        for (slot in extraSlots) {
            // A slot that arrives with its own geometry keeps it. The stabilizer locks that geometry
            // in the mouth's coordinates, and letting the fitted curve overwrite it again is what
            // made the drawn tooth jump between two heights from frame to frame.
            val hasGeometry = slot.bottom > slot.top + 1f
            val bottom = if (!hasGeometry && slot.kind == SlotKind.MISSING) {
                a + b * slot.centerX + c * slot.centerX * slot.centerX
            } else {
                slot.bottom
            }
            val top = if (hasGeometry) slot.top else bandTop.toFloat()
            slots.add(slot.copy(top = top, bottom = bottom))
        }
        slots.sortBy { it.centerX }
        return DentalArch(slots, a, b, c, medianWidth, medianHeight)
    }

    private fun medianEdge(segments: List<ToothSegment>): Float {
        val edges = segments.map { it.edgeY.toFloat() }.sorted()
        return edges[edges.size / 2]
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
}

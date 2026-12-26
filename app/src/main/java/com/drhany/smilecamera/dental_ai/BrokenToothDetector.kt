package com.drhany.smilecamera.dental_ai

/**
 * Flags teeth whose incisal edge sits clearly above the smoothed arch curve, which is the
 * signature of a chipped, worn or broken edge.
 */
class BrokenToothDetector {

    fun detect(segments: List<ToothSegment>, arch: DentalArch?): List<ToothSlot> {
        if (segments.size < 3) return emptyList()
        val heights = segments.map { it.height.toFloat() }.sorted()
        val medianHeight = heights[heights.size / 2]
        if (medianHeight <= 1f) return emptyList()

        val results = ArrayList<ToothSlot>()
        for (s in segments) {
            val expected = arch?.curveY(s.centerX) ?: medianEdge(segments)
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

    private fun medianEdge(segments: List<ToothSegment>): Float {
        val edges = segments.map { it.edgeY.toFloat() }.sorted()
        return edges[edges.size / 2]
    }

    companion object {
        const val MIN_SHORTFALL_RATIO = 0.18f
    }
}

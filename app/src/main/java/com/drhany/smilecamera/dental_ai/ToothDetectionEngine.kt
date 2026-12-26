package com.drhany.smilecamera.dental_ai

import kotlin.math.abs

/**
 * Turns the soft tooth mask into measured tooth segments.
 *
 * The approach is deliberately geometric rather than model based: it finds the band of rows that
 * actually holds teeth, then splits that band into teeth at the dark interproximal lines between
 * them. That is what lets the reconstruction keep the user's real teeth and only fill what is
 * genuinely absent.
 */
class ToothDetectionEngine {

    data class Result(
        val segments: List<ToothSegment>,
        val bandTop: Int,
        val bandBottom: Int,
        val spanLeft: Int,
        val spanRight: Int
    )

    fun detect(mask: ToothMask, image: DentalImage, mouth: Polygon): Result {
        val b = mouth.bounds
        val left = b.left.coerceAtLeast(0)
        val right = b.right.coerceAtMost(image.width)
        val top = b.top.coerceAtLeast(0)
        val bottom = b.bottom.coerceAtMost(image.height)
        if (right - left < MIN_SPAN || bottom - top < MIN_SPAN) {
            return Result(emptyList(), top, bottom, left, right)
        }

        val rowCoverage = IntArray(image.height)
        for (y in top until bottom) {
            var count = 0
            for (x in left until right) {
                if (mask.isTooth(x, y)) count++
            }
            rowCoverage[y] = count
        }
        var peakRow = top
        var peak = 0
        for (y in top until bottom) {
            if (rowCoverage[y] > peak) {
                peak = rowCoverage[y]
                peakRow = y
            }
        }
        if (peak < MIN_SPAN) return Result(emptyList(), top, bottom, left, right)

        val rowFloor = (peak * 0.35f).toInt()
        var bandTop = peakRow
        while (bandTop > top && rowCoverage[bandTop - 1] >= rowFloor) bandTop--
        var bandBottom = peakRow
        while (bandBottom < bottom - 1 && rowCoverage[bandBottom + 1] >= rowFloor) bandBottom++
        val bandHeight = (bandBottom - bandTop + 1).coerceAtLeast(1)

        val columnCount = IntArray(image.width)
        val columnTop = IntArray(image.width) { -1 }
        val columnBottom = IntArray(image.width) { -1 }
        for (x in left until right) {
            var count = 0
            var first = -1
            var last = -1
            for (y in bandTop..bandBottom) {
                if (mask.isTooth(x, y)) {
                    count++
                    if (first < 0) first = y
                    last = y
                }
            }
            columnCount[x] = count
            columnTop[x] = first
            columnBottom[x] = last
        }

        val minColumn = (bandHeight * 0.30f).toInt().coerceAtLeast(1)
        var spanLeft = left
        while (spanLeft < right && columnCount[spanLeft] < minColumn) spanLeft++
        var spanRight = right - 1
        while (spanRight > spanLeft && columnCount[spanRight] < minColumn) spanRight--
        if (spanRight - spanLeft < MIN_SPAN) {
            return Result(emptyList(), bandTop, bandBottom, spanLeft, spanRight)
        }

        val boundaries = findBoundaries(image, mask, bandTop, bandBottom, spanLeft, spanRight)
        val segments = ArrayList<ToothSegment>()
        for (i in 0 until boundaries.size - 1) {
            val segLeft = boundaries[i]
            val segRight = boundaries[i + 1]
            if (segRight - segLeft < 2) continue
            var sumColor = 0L
            var colorSamples = 0
            var coveredColumns = 0
            var edge = bandTop
            for (x in segLeft until segRight) {
                if (columnCount[x] >= minColumn) coveredColumns++
                if (columnBottom[x] > edge) edge = columnBottom[x]
                for (y in bandTop..bandBottom) {
                    if (mask.isTooth(x, y, 180)) {
                        sumColor += image.argbAt(x, y).toLong()
                        colorSamples++
                    }
                }
            }
            if (colorSamples == 0) continue
            val meanColor = averageColor(image, segLeft, segRight, bandTop, bandBottom, mask)
            segments.add(
                ToothSegment(
                    left = segLeft,
                    right = segRight,
                    top = bandTop,
                    bottom = bandBottom,
                    edgeY = edge,
                    meanColor = meanColor,
                    coverage = coveredColumns.toFloat() / (segRight - segLeft).toFloat(),
                    confidence = (coveredColumns.toFloat() / (segRight - segLeft).toFloat()).coerceIn(0f, 1f)
                )
            )
        }
        return Result(segments, bandTop, bandBottom, spanLeft, spanRight)
    }

    private fun averageColor(
        image: DentalImage,
        left: Int,
        right: Int,
        top: Int,
        bottom: Int,
        mask: ToothMask
    ): Int {
        var r = 0L
        var g = 0L
        var b = 0L
        var n = 0
        for (y in top..bottom) {
            for (x in left until right) {
                if (!mask.isTooth(x, y, 180)) continue
                val p = image.argbAt(x, y)
                r += (p shr 16) and 0xFF
                g += (p shr 8) and 0xFF
                b += p and 0xFF
                n++
            }
        }
        if (n == 0) return 0xFFE8E2D6.toInt()
        return (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
    }

    /** Splits the tooth band at the dark vertical lines between neighbouring teeth. */
    private fun findBoundaries(
        image: DentalImage,
        mask: ToothMask,
        bandTop: Int,
        bandBottom: Int,
        spanLeft: Int,
        spanRight: Int
    ): List<Int> {
        val width = spanRight - spanLeft + 1
        val profile = FloatArray(width)
        for (i in 0 until width) {
            val x = spanLeft + i
            var sum = 0f
            var n = 0
            for (y in bandTop..bandBottom) {
                if (mask.isTooth(x, y, 100)) {
                    sum += image.lum(x, y)
                    n++
                }
            }
            profile[i] = if (n > 0) sum / n else 0f
        }
        val smoothed = FloatArray(width)
        val radius = 2
        for (i in 0 until width) {
            var sum = 0f
            var n = 0
            for (k in -radius..radius) {
                val idx = i + k
                if (idx in 0 until width) {
                    sum += profile[idx]
                    n++
                }
            }
            smoothed[i] = if (n > 0) sum / n else 0f
        }

        val minSeparation = (width / MAX_VISIBLE_TEETH).coerceAtLeast(3)
        val candidates = ArrayList<Int>()
        var last = -minSeparation
        for (i in 3 until width - 3) {
            val local = smoothed[i]
            if (local <= 0f) continue
            var localMean = 0f
            var n = 0
            for (k in -6..6) {
                val idx = i + k
                if (idx in 0 until width) {
                    localMean += smoothed[idx]
                    n++
                }
            }
            if (n == 0) continue
            localMean /= n
            val isMin = smoothed[i] < smoothed[i - 2] && smoothed[i] < smoothed[i + 2]
            val prominence = localMean - local
            if (isMin && prominence > 6f && abs(i - last) >= minSeparation) {
                candidates.add(spanLeft + i)
                last = i
            }
        }

        val boundaries = ArrayList<Int>()
        boundaries.add(spanLeft)
        boundaries.addAll(candidates)
        boundaries.add(spanRight + 1)
        return boundaries
    }

    companion object {
        private const val MIN_SPAN = 6
        private const val MAX_VISIBLE_TEETH = 12
    }
}

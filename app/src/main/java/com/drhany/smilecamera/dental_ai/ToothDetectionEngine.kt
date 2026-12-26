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
        val spanRight: Int,
        val lowerSegments: List<ToothSegment> = emptyList(),
        val lowerBandTop: Int = 0,
        val lowerBandBottom: Int = 0,
        val archSplit: Boolean = false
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

        // The band spans every row that carries teeth, so an open mouth keeps both arches inside
        // it; the dark rows between the arches are found afterwards and used to split it.
        val rowFloor = (peak * 0.35f).toInt()
        var bandTop = -1
        var bandBottom = -1
        for (y in top until bottom) {
            if (rowCoverage[y] >= rowFloor) {
                if (bandTop < 0) bandTop = y
                bandBottom = y
            }
        }
        if (bandTop < 0) return Result(emptyList(), top, bottom, left, right)
        val bandHeight = (bandBottom - bandTop + 1).coerceAtLeast(1)

        // With the mouth open the upper and lower teeth are separated by a dark row band. Without
        // splitting them the two arches merge into one strip and a real gap disappears.
        var upperBottom = bandBottom
        var lowerTop = -1
        var lowerBottom = -1
        val separator = findArchSeparator(rowCoverage, bandTop, bandBottom, peak)
        if (separator != null) {
            upperBottom = separator.first - 1
            lowerTop = separator.second + 1
            lowerBottom = bandBottom
        }

        val columnCount = IntArray(image.width)
        val columnTop = IntArray(image.width) { -1 }
        val columnBottom = IntArray(image.width) { -1 }
        for (x in left until right) {
            var count = 0
            var first = -1
            var last = -1
            for (y in bandTop..upperBottom) {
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

        val upperHeight = (upperBottom - bandTop + 1).coerceAtLeast(1)
        val minColumn = (upperHeight * 0.30f).toInt().coerceAtLeast(1)
        var spanLeft = left
        while (spanLeft < right && columnCount[spanLeft] < minColumn) spanLeft++
        var spanRight = right - 1
        while (spanRight > spanLeft && columnCount[spanRight] < minColumn) spanRight--
        if (spanRight - spanLeft < MIN_SPAN) {
            return Result(emptyList(), bandTop, bandBottom, spanLeft, spanRight)
        }

        // Teeth form contiguous covered columns; a wide dark socket separates two runs and must
        // stay a gap instead of being merged into one long "tooth".
        val runs = coverageRuns(columnCount, spanLeft, spanRight, minColumn)
        if (runs.isEmpty()) {
            return Result(emptyList(), bandTop, bandBottom, spanLeft, spanRight)
        }
        val segments = ArrayList<ToothSegment>()
        for (run in runs) {
            val boundaries = boundariesWithinRun(image, mask, bandTop, upperBottom, run.first, run.second)
            for (i in 0 until boundaries.size - 1) {
                val segLeft = boundaries[i]
                val segRight = boundaries[i + 1]
                if (segRight - segLeft < 2) continue
                var coveredColumns = 0
                var edge = bandTop
                for (x in segLeft until segRight) {
                    if (columnCount[x] >= minColumn) coveredColumns++
                    if (columnBottom[x] > edge) edge = columnBottom[x]
                }
                val coverage = coveredColumns.toFloat() / (segRight - segLeft).toFloat()
                segments.add(
                    ToothSegment(
                        left = segLeft,
                        right = segRight,
                        top = bandTop,
                        bottom = upperBottom,
                        edgeY = edge,
                        meanColor = averageColor(image, segLeft, segRight, bandTop, upperBottom, mask),
                        coverage = coverage,
                        confidence = coverage.coerceIn(0f, 1f)
                    )
                )
            }
        }
        val lowerSegments = if (lowerTop in 0..lowerBottom && lowerBottom < image.height) {
            segmentsForBand(image, mask, lowerTop, lowerBottom, spanLeft, spanRight)
        } else {
            emptyList()
        }
        return Result(
            segments = segments,
            bandTop = bandTop,
            bandBottom = upperBottom,
            spanLeft = spanLeft,
            spanRight = spanRight,
            lowerSegments = lowerSegments,
            lowerBandTop = if (lowerTop >= 0) lowerTop else 0,
            lowerBandBottom = if (lowerBottom >= 0) lowerBottom else 0,
            archSplit = separator != null
        )
    }

    /** Rows inside the band where almost nothing is tooth: the gap between the arches. */
    private fun findArchSeparator(
        rowCoverage: IntArray,
        bandTop: Int,
        bandBottom: Int,
        peak: Int
    ): Pair<Int, Int>? {
        val threshold = (peak * 0.18f).toInt().coerceAtLeast(1)
        val minThickness = ((bandBottom - bandTop) * 0.06f).toInt().coerceAtLeast(2)
        val searchTop = bandTop + (bandBottom - bandTop) / 4
        val searchBottom = bandBottom - (bandBottom - bandTop) / 4
        var start = -1
        var best: Pair<Int, Int>? = null
        var bestThickness = 0
        for (y in searchTop..searchBottom) {
            val empty = rowCoverage[y] < threshold
            if (empty && start < 0) start = y
            if (!empty && start >= 0) {
                val thickness = y - start
                if (thickness > bestThickness) {
                    bestThickness = thickness
                    best = Pair(start, y - 1)
                }
                start = -1
            }
        }
        if (start >= 0) {
            val thickness = searchBottom - start + 1
            if (thickness > bestThickness) {
                bestThickness = thickness
                best = Pair(start, searchBottom)
            }
        }
        return if (best != null && bestThickness >= minThickness) best else null
    }

    /** Segments for one horizontal band, reused for the upper and the lower arch. */
    private fun segmentsForBand(
        image: DentalImage,
        mask: ToothMask,
        bandTop: Int,
        bandBottom: Int,
        spanLeft: Int,
        spanRight: Int
    ): List<ToothSegment> {
        val bandHeight = (bandBottom - bandTop + 1).coerceAtLeast(1)
        val columnCount = IntArray(image.width)
        val columnBottom = IntArray(image.width) { -1 }
        for (x in spanLeft..spanRight) {
            var count = 0
            var last = -1
            for (y in bandTop..bandBottom) {
                if (mask.isTooth(x, y)) {
                    count++
                    last = y
                }
            }
            columnCount[x] = count
            columnBottom[x] = last
        }
        val minColumn = (bandHeight * 0.30f).toInt().coerceAtLeast(1)
        val runs = coverageRuns(columnCount, spanLeft, spanRight, minColumn)
        val segments = ArrayList<ToothSegment>()
        for (run in runs) {
            val boundaries = boundariesWithinRun(image, mask, bandTop, bandBottom, run.first, run.second)
            for (i in 0 until boundaries.size - 1) {
                val segLeft = boundaries[i]
                val segRight = boundaries[i + 1]
                if (segRight - segLeft < 2) continue
                var coveredColumns = 0
                var edge = bandTop
                for (x in segLeft until segRight) {
                    if (columnCount[x] >= minColumn) coveredColumns++
                    if (columnBottom[x] > edge) edge = columnBottom[x]
                }
                val coverage = coveredColumns.toFloat() / (segRight - segLeft).toFloat()
                segments.add(
                    ToothSegment(
                        left = segLeft,
                        right = segRight,
                        top = bandTop,
                        bottom = bandBottom,
                        edgeY = edge,
                        meanColor = averageColor(image, segLeft, segRight, bandTop, bandBottom, mask),
                        coverage = coverage,
                        confidence = coverage.coerceIn(0f, 1f)
                    )
                )
            }
        }
        return segments
    }

    /** Column ranges (end exclusive) where enough of the band is tooth, separated by real gaps. */
    private fun coverageRuns(
        columnCount: IntArray,
        spanLeft: Int,
        spanRight: Int,
        minColumn: Int
    ): List<Pair<Int, Int>> {
        val runs = ArrayList<Pair<Int, Int>>()
        var start = -1
        for (x in spanLeft..spanRight) {
            val covered = columnCount[x] >= minColumn
            if (covered && start < 0) start = x
            if (!covered && start >= 0) {
                runs.add(Pair(start, x))
                start = -1
            }
        }
        if (start >= 0) runs.add(Pair(start, spanRight + 1))
        return runs.filter { it.second - it.first >= 3 }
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

    /** Splits one covered run at the dark vertical lines between neighbouring teeth. */
    private fun boundariesWithinRun(
        image: DentalImage,
        mask: ToothMask,
        bandTop: Int,
        bandBottom: Int,
        runStart: Int,
        runEnd: Int
    ): List<Int> {
        val width = runEnd - runStart
        if (width < 3) return listOf(runStart, runEnd)
        val profile = FloatArray(width)
        for (i in 0 until width) {
            val x = runStart + i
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
        for (i in 0 until width) {
            var sum = 0f
            var n = 0
            for (k in -1..1) {
                val idx = i + k
                if (idx in 0 until width) {
                    sum += profile[idx]
                    n++
                }
            }
            smoothed[i] = if (n > 0) sum / n else 0f
        }
        val minSeparation = (width / MAX_VISIBLE_TEETH).coerceAtLeast(3)
        val boundaries = ArrayList<Int>()
        boundaries.add(runStart)
        var last = -minSeparation
        for (i in 2 until width - 2) {
            val local = smoothed[i]
            if (local <= 0f) continue
            var localMean = 0f
            var n = 0
            for (k in -4..4) {
                val idx = i + k
                if (idx in 0 until width) {
                    localMean += smoothed[idx]
                    n++
                }
            }
            if (n == 0) continue
            localMean /= n
            val isMin = smoothed[i] <= smoothed[i - 1] && smoothed[i] <= smoothed[i + 1]
            if (isMin && localMean - local > 5f && i - last >= minSeparation) {
                boundaries.add(runStart + i)
                last = i
            }
        }
        boundaries.add(runEnd)
        return boundaries.distinct().sorted()
    }

    companion object {
        private const val MIN_SPAN = 6
        private const val MAX_VISIBLE_TEETH = 12
    }
}

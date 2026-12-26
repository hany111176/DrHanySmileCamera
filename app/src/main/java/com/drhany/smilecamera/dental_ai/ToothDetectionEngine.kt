package com.drhany.smilecamera.dental_ai

import kotlin.math.abs
import kotlin.math.max

/**
 * Turns the soft tooth mask into measured tooth segments.
 *
 * The approach is geometric rather than model based, and it works from the mask itself instead of
 * from raw brightness:
 *
 * 1. Row coverage inside the mouth polygon finds the *bands* that actually hold teeth. With the
 *    mouth open there are two of them, one per arch, separated by the dark gap between the teeth;
 *    with the mouth closed there is one. That is what stops the upper and lower teeth from being
 *    measured as a single strip.
 * 2. Inside a band, column coverage finds the teeth: a tooth is a run of columns where most of the
 *    band is enamel, and a contact line between two teeth is a dip in that coverage.
 * 3. A run that is clearly wider than one tooth is split at its deepest dips, so a wide incisor is
 *    not mistaken for two teeth and two touching teeth are not merged into one.
 *
 * Everything is measured, nothing is assumed: a band with no enamel, or a run shorter than a
 * tooth, produces no segment at all.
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
        val bounds = mouth.bounds
        val left = bounds.left.coerceAtLeast(0)
        val right = bounds.right.coerceAtMost(image.width)
        val top = bounds.top.coerceAtLeast(0)
        val bottom = bounds.bottom.coerceAtMost(image.height)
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
        var peak = 0
        for (y in top until bottom) if (rowCoverage[y] > peak) peak = rowCoverage[y]
        if (peak < MIN_SPAN) return Result(emptyList(), top, bottom, left, right)

        val bands = bands(rowCoverage, top, bottom, peak)
        if (bands.isEmpty()) return Result(emptyList(), top, bottom, left, right)

        val upper = bands.first()
        val lower = bands.getOrNull(1)
        val upperSegments = segmentsInBand(mask, image, upper.first, upper.second)
        if (upperSegments.isEmpty()) {
            return Result(emptyList(), upper.first, upper.second, left, right)
        }
        val spanLeft = upperSegments.minOf { it.left }
        val spanRight = upperSegments.maxOf { it.right }
        val lowerSegments = if (lower != null) {
            segmentsInBand(mask, image, lower.first, lower.second)
        } else {
            emptyList()
        }
        return Result(
            segments = upperSegments,
            bandTop = upper.first,
            bandBottom = upper.second,
            spanLeft = spanLeft,
            spanRight = spanRight,
            lowerSegments = lowerSegments,
            lowerBandTop = lower?.first ?: 0,
            lowerBandBottom = lower?.second ?: 0,
            archSplit = lower != null
        )
    }

    /** Contiguous row ranges where the mask actually covers teeth, thinnest ones dropped. */
    private fun bands(rowCoverage: IntArray, top: Int, bottom: Int, peak: Int): List<Pair<Int, Int>> {
        val threshold = (peak * BAND_RATIO).toInt().coerceAtLeast(MIN_SPAN)
        val found = ArrayList<Pair<Int, Int>>()
        var start = -1
        var lastHit = -1
        for (y in top until bottom) {
            val covered = rowCoverage[y] >= threshold
            if (covered) {
                if (start < 0) start = y
                lastHit = y
            } else if (start >= 0 && y - lastHit > BAND_GAP_ROWS) {
                found.add(Pair(start, lastHit))
                start = -1
            }
        }
        if (start >= 0) found.add(Pair(start, lastHit))
        val solid = found.filter { it.second - it.first + 1 >= MIN_BAND_HEIGHT }
        val out = ArrayList<Pair<Int, Int>>()
        for (band in solid) {
            out.addAll(splitSaddle(rowCoverage, band))
        }
        return out
    }

    /**
     * Splits a band that holds both arches.
     *
     * When the upper and lower teeth touch, the two arches still leave a row of lower coverage
     * where the incisal edges meet. That saddle is measured against the band's own outer rows, so
     * no absolute brightness is assumed: a band that holds a single arch has no saddle and stays
     * whole.
     */
    private fun splitSaddle(rowCoverage: IntArray, band: Pair<Int, Int>): List<Pair<Int, Int>> {
        val top = band.first
        val bottom = band.second
        val height = bottom - top + 1
        if (height < MIN_BAND_HEIGHT * 3) return listOf(band)
        val from = top + (height * 0.28f).toInt()
        val to = bottom - (height * 0.28f).toInt()
        var saddleRow = -1
        var saddleValue = Int.MAX_VALUE
        for (y in from..to) {
            if (rowCoverage[y] < saddleValue) {
                saddleValue = rowCoverage[y]
                saddleRow = y
            }
        }
        if (saddleRow < 0) return listOf(band)
        val upperOuter = averageCoverage(rowCoverage, top, top + height / 4)
        val lowerOuter = averageCoverage(rowCoverage, bottom - height / 4, bottom)
        val outer = (upperOuter + lowerOuter) / 2f
        if (outer - saddleValue < outer * SADDLE_DROP_RATIO) return listOf(band)
        val first = Pair(top, saddleRow - 1)
        val second = Pair(saddleRow + 1, bottom)
        if (first.second - first.first + 1 < MIN_BAND_HEIGHT) return listOf(band)
        if (second.second - second.first + 1 < MIN_BAND_HEIGHT) return listOf(band)
        return listOf(first, second)
    }

    private fun averageCoverage(rowCoverage: IntArray, from: Int, to: Int): Float {
        var sum = 0f
        var n = 0
        for (y in from..to) {
            sum += rowCoverage[y]
            n++
        }
        return if (n == 0) 0f else sum / n
    }

    /** Teeth inside one band, split at the contact lines between them. */
    private fun segmentsInBand(
        mask: ToothMask,
        image: DentalImage,
        bandTop: Int,
        bandBottom: Int
    ): List<ToothSegment> {
        val rows = (bandBottom - bandTop + 1).coerceAtLeast(1)
        val raw = FloatArray(image.width)
        val edge = IntArray(image.width) { -1 }
        val coverage = FloatArray(image.width)
        for (x in 0 until image.width) {
            var covered = 0
            var lowest = -1
            var sumLum = 0f
            var n = 0
            for (y in bandTop..bandBottom) {
                if (mask.isTooth(x, y, 96)) {
                    covered++
                    lowest = y
                    sumLum += image.lum(x, y)
                    n++
                }
            }
            coverage[x] = covered.toFloat() / rows
            edge[x] = lowest
            val meanLum = if (n > 0) sumLum / n / 255f else 0f
            raw[x] = coverage[x] * 0.70f + meanLum * 0.30f
        }

        val signal = FloatArray(image.width)
        for (x in 0 until image.width) {
            var acc = 0f
            var n = 0
            for (k in -2..2) {
                val idx = x + k
                if (idx in 0 until image.width) {
                    acc += raw[idx]
                    n++
                }
            }
            signal[x] = acc / n
        }

        val spanLeft = signal.indexOfFirst { it >= COLUMN_RATIO }
        val spanRight = signal.indexOfLast { it >= COLUMN_RATIO }
        if (spanLeft < 0 || spanRight - spanLeft < MIN_TOOTH_WIDTH) return emptyList()
        val width = spanRight - spanLeft + 1
        val minSeparation = (width / MAX_VISIBLE_TEETH).coerceAtLeast(4)

        val valleys = ArrayList<Int>()
        for (x in spanLeft + 2..spanRight - 2) {
            if (!(signal[x] <= signal[x - 1] && signal[x] <= signal[x + 1])) continue
            var leftMax = 0f
            var rightMax = 0f
            for (k in 1..8) {
                val l = x - k
                if (l >= spanLeft && signal[l] > leftMax) leftMax = signal[l]
                val r = x + k
                if (r <= spanRight && signal[r] > rightMax) rightMax = signal[r]
            }
            val prominence = minOf(leftMax, rightMax) - signal[x]
            if (prominence >= MIN_PROMINENCE) valleys.add(x)
        }

        val picked = ArrayList<Int>()
        var index = 0
        while (index < valleys.size) {
            var deepest = valleys[index]
            var j = index
            while (j + 1 < valleys.size && valleys[j + 1] - deepest < minSeparation) {
                j++
                if (signal[valleys[j]] < signal[deepest]) deepest = valleys[j]
            }
            if (picked.isEmpty() || deepest - picked.last() >= minSeparation) picked.add(deepest)
            index = j + 1
        }

        // A hole - an empty socket - breaks the arch: no tooth may be measured across it.
        val holeLevel = COLUMN_RATIO * 0.6f
        val cuts = ArrayList<Int>()
        cuts.add(spanLeft)
        cuts.addAll(picked)
        cuts.add(spanRight + 1)
        // Aspect-ratio guard: an incisor is roughly as wide as the visible band is tall. A segment
        // far wider than that is several teeth merged by a faint contact line, so it is split at
        // its deepest dips until every piece is tooth sized.
        val expectedWidth = (rows * TOOTH_ASPECT).coerceAtLeast(4f)
        val guarded = ArrayList<Int>()
        guarded.add(cuts.first())
        for (i in 0 until cuts.size - 1) {
            val a = cuts[i]
            val b = cuts[i + 1]
            val widthPx = b - a
            val pieces = if (widthPx > expectedWidth * 1.45f) {
                Math.round(widthPx / expectedWidth).coerceAtLeast(2)
            } else {
                1
            }
            if (pieces > 1) {
                val dips = (a + 2 until b - 2)
                    .sortedBy { signal[it] }
                    .take(pieces - 1)
                    .sorted()
                guarded.addAll(dips)
            }
            guarded.add(b)
        }
        cuts.clear()
        cuts.addAll(guarded.distinct().sorted())
        var holeStart = -1
        for (x in spanLeft..spanRight + 1) {
            val empty = x <= spanRight && signal[x] < holeLevel
            if (empty && holeStart < 0) {
                holeStart = x
            } else if (!empty && holeStart >= 0) {
                if (x - holeStart >= MIN_HOLE_WIDTH) {
                    cuts.add(holeStart)
                    cuts.add(x)
                }
                holeStart = -1
            }
        }
        cuts.sort()

        val segments = ArrayList<ToothSegment>()
        for (i in 0 until cuts.size - 1) {
            val segLeft = cuts[i]
            val segRight = cuts[i + 1]
            if (segRight - segLeft < MIN_TOOTH_WIDTH) continue
            var edgeSum = 0
            var edgeCount = 0
            var coverageSum = 0f
            for (x in segLeft until segRight) {
                if (edge[x] >= 0) {
                    edgeSum += edge[x]
                    edgeCount++
                }
                coverageSum += coverage[x]
            }
            val edgeY = if (edgeCount > 0) edgeSum / edgeCount else bandBottom
            val meanCoverage = coverageSum / (segRight - segLeft)
            if (meanCoverage < COLUMN_RATIO * 0.85f) continue
            segments.add(
                ToothSegment(
                    left = segLeft,
                    right = segRight,
                    top = bandTop,
                    bottom = bandBottom,
                    edgeY = edgeY,
                    meanColor = averageColor(image, mask, segLeft, segRight, bandTop, bandBottom),
                    coverage = meanCoverage,
                    confidence = meanCoverage.coerceIn(0f, 1f)
                )
            )
        }
        return segments
    }

    /** Cuts a too-wide run at its deepest coverage dips, one cut per expected tooth. */
    private fun splitRun(
        coverage: FloatArray,
        left: Int,
        right: Int,
        pieces: Int,
        medianWidth: Float
    ): List<Int> {
        val cuts = ArrayList<Int>()
        cuts.add(left)
        val step = (right - left + 1).toFloat() / pieces
        for (piece in 1 until pieces) {
            val expected = left + (step * piece).toInt()
            val window = max(2, (medianWidth * 0.35f).toInt())
            var bestX = expected
            var best = Float.MAX_VALUE
            for (x in max(left + 1, expected - window)..minOf(right - 1, expected + window)) {
                if (coverage[x] < best) {
                    best = coverage[x]
                    bestX = x
                }
            }
            cuts.add(bestX)
        }
        cuts.add(right + 1)
        return cuts.distinct().sorted()
    }

    private fun averageColor(
        image: DentalImage,
        mask: ToothMask,
        left: Int,
        right: Int,
        top: Int,
        bottom: Int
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

    companion object {
        private const val MIN_SPAN = 6
        /** A row belongs to a tooth band when this much of the polygon is enamel. */
        private const val BAND_RATIO = 0.30f
        /** Rows of dark mouth between two arches: any small gap still counts as a separation. */
        private const val BAND_GAP_ROWS = 2
        private const val MIN_BAND_HEIGHT = 5
        /** A column belongs to a tooth when this much of the band is enamel. */
        private const val COLUMN_RATIO = 0.35f
        private const val BRIDGE_COLUMNS = 1
        private const val MIN_TOOTH_WIDTH = 4
        private const val MAX_VISIBLE_TEETH = 14
        /** A hole narrower than this is a contact line, not a socket. */
        private const val MIN_HOLE_WIDTH = 3
        /** How far a contact line has to sit below the teeth on both sides to split them. */
        private const val MIN_PROMINENCE = 0.040f
        /** Visible width of an incisor relative to the height of its band. */
        private const val TOOTH_ASPECT = 0.85f
        /** How far the middle of a two-arch band has to dip below its outer rows to be split. */
        private const val SADDLE_DROP_RATIO = 0.18f
    }
}

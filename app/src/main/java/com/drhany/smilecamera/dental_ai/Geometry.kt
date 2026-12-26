package com.drhany.smilecamera.dental_ai

/** A point in image space (pixels, origin top-left). */
data class FloatPoint(val x: Float, val y: Float)

/** Integer pixel bounds, right/bottom exclusive. */
data class PixelBounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val isEmpty: Boolean get() = width <= 0 || height <= 0
}

/** A closed polygon used as the mouth / teeth region of interest. */
class Polygon(val points: List<FloatPoint>) {

    val bounds: PixelBounds = run {
        if (points.isEmpty()) {
            PixelBounds(0, 0, 0, 0)
        } else {
            var minX = Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            for (p in points) {
                if (p.x < minX) minX = p.x
                if (p.y < minY) minY = p.y
                if (p.x > maxX) maxX = p.x
                if (p.y > maxY) maxY = p.y
            }
            PixelBounds(
                minX.toInt().coerceAtLeast(0),
                minY.toInt().coerceAtLeast(0),
                (maxX.toInt() + 1).coerceAtLeast(1),
                (maxY.toInt() + 1).coerceAtLeast(1)
            )
        }
    }

    val area: Float = run {
        var sum = 0f
        for (i in points.indices) {
            val a = points[i]
            val b = points[(i + 1) % points.size]
            sum += a.x * b.y - b.x * a.y
        }
        kotlin.math.abs(sum) / 2f
    }

    /** Even-odd ray casting test. */
    fun contains(x: Float, y: Float): Boolean {
        if (points.size < 3) return false
        var inside = false
        var j = points.size - 1
        for (i in points.indices) {
            val pi = points[i]
            val pj = points[j]
            val dy = pj.y - pi.y
            val intersects = ((pi.y > y) != (pj.y > y)) &&
                (x < (pj.x - pi.x) * (y - pi.y) / (if (dy != 0f) dy else 1e-6f) + pi.x)
            if (intersects) inside = !inside
            j = i
        }
        return inside
    }
}

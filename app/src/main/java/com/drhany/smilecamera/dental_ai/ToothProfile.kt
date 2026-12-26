package com.drhany.smilecamera.dental_ai

/**
 * The size and shade of the teeth this face actually has, kept between sessions.
 *
 * Re-measuring from nothing every time the app starts means the first drawn tooth is wrong for a
 * second or two: it is drawn at the size of the socket and the shade of whatever the first frame
 * happened to catch. Remembering the confirmed proportions (as fractions of the mouth, so they do
 * not depend on how close the face is to the camera) gives the next lock a sensible starting point.
 */
data class ToothProfile(
    /** Tooth width as a fraction of the mouth width. */
    val widthRatio: Float,
    /** Tooth height as a fraction of the mouth height. */
    val heightRatio: Float,
    /** Mean enamel colour of the confirmed teeth. */
    val color: Int,
    /** How many measurements went into this profile. */
    val samples: Int
) {
    companion object {

        fun from(slots: List<ToothSlot>, bounds: PixelBounds): ToothProfile? {
            val teeth = slots.filter { it.kind == SlotKind.EXISTING }
            if (teeth.isEmpty() || bounds.width <= 0 || bounds.height <= 0) return null
            val widthRatio = teeth.map { it.width / bounds.width }.average().toFloat()
            val heightRatio = teeth.map { it.height / bounds.height }.average().toFloat()
            var r = 0L
            var g = 0L
            var b = 0L
            for (slot in teeth) {
                r += (slot.color shr 16) and 0xFF
                g += (slot.color shr 8) and 0xFF
                b += slot.color and 0xFF
            }
            val n = teeth.size
            val color = (0xFF shl 24) or
                ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
            return ToothProfile(
                widthRatio = widthRatio.coerceIn(0.04f, 0.45f),
                heightRatio = heightRatio.coerceIn(0.08f, 0.85f),
                color = color,
                samples = n
            )
        }
    }
}

package com.drhany.smilecamera.dental_ai

/** One visible tooth measured in the mouth region of interest. */
data class ToothSegment(
    val left: Int,
    val right: Int,
    val top: Int,
    val bottom: Int,
    val edgeY: Int,
    val meanColor: Int,
    val coverage: Float,
    val confidence: Float
) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
}

enum class SlotKind { EXISTING, MISSING, BROKEN }

/** A tooth slot the renderer may draw into. */
data class ToothSlot(
    val left: Float,
    val right: Float,
    val top: Float,
    val bottom: Float,
    val kind: SlotKind,
    val color: Int,
    val confidence: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2f
}

/** The fitted dental arch plus every slot on it. */
data class DentalArch(
    val slots: List<ToothSlot>,
    val curveA: Float,
    val curveB: Float,
    val curveC: Float,
    val medianWidth: Float,
    val medianHeight: Float
) {
    fun curveY(x: Float): Float = curveA + curveB * x + curveC * x * x
}

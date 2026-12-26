package com.drhany.smilecamera.effects

/**
 * What a mode asks the reconstruction engine to do. Every value is in 0..1 unless noted,
 * so the renderer can blend them with the measured geometry instead of replacing it.
 */
data class RestorationParams(
    val fillMissingTeeth: Boolean,
    val repairBrokenTeeth: Boolean,
    val alignTeeth: Boolean,
    val whiten: Boolean,
    val widthScale: Float,
    val heightScale: Float,
    val gapClosure: Float,
    val whitening: Float,
    val translucency: Float,
    val enamelPreservation: Float,
    val gloss: Float
)

/** User-facing customisation sliders, all 0..1 with 0.5 as the neutral middle. */
data class ToothCustomization(
    val color: Float = 0.5f,
    val size: Float = 0.5f,
    val width: Float = 0.5f,
    val length: Float = 0.5f,
    val alignment: Float = 0.5f
) {
    fun sizeScale(): Float = 0.9f + size * 0.2f
    fun widthScale(): Float = 0.88f + width * 0.24f
    fun lengthScale(): Float = 0.9f + length * 0.2f
    fun alignmentScale(): Float = alignment
    fun colorShift(): Float = (color - 0.5f) * 2f
}

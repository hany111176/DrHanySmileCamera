package com.drhany.smilecamera.face_tracking

import com.drhany.smilecamera.dental_ai.FloatPoint

/** The mouth as measured from the face landmarks, in normalised image coordinates (0..1). */
data class MouthRegion(
    val innerUpper: List<FloatPoint>,
    val innerLower: List<FloatPoint>,
    val leftCorner: FloatPoint,
    val rightCorner: FloatPoint,
    val openness: Float,
    val yaw: Float,
    val pitch: Float,
    val roll: Float
) {
    val width: Float get() = kotlin.math.abs(rightCorner.x - leftCorner.x)
}

/** One analysed frame: what the tracker saw and how the jaw was moving. */
data class FaceFrame(
    val mouth: MouthRegion?,
    val timestampMs: Long,
    val jawOpenness: Float,
    val talking: Boolean,
    val blendshapes: Map<String, Float>
)

package com.drhany.smilecamera.face_tracking

import com.drhany.smilecamera.dental_ai.FloatPoint
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Reads the lips, jaw and head rotation out of the landmark set. The inner-lip contour is what
 * bounds the visible teeth, so it is the region the reconstruction is anchored to.
 */
class MouthTracker {

    fun track(landmarks: List<FloatPoint>, blendshapes: Map<String, Float>): MouthRegion? {
        if (landmarks.size < 468) return null
        val innerUpper = INNER_UPPER.toList().mapNotNull { landmarks.getOrNull(it) }
        val innerLower = INNER_LOWER.toList().mapNotNull { landmarks.getOrNull(it) }
        if (innerUpper.size < 5 || innerLower.size < 5) return null
        val left = landmarks.getOrNull(LEFT_CORNER) ?: return null
        val right = landmarks.getOrNull(RIGHT_CORNER) ?: return null

        val upperMid = innerUpper[innerUpper.size / 2]
        val lowerMid = innerLower[innerLower.size / 2]
        val mouthWidth = hypot(right.x - left.x, right.y - left.y).coerceAtLeast(1e-4f)
        val openness = (abs(lowerMid.y - upperMid.y) / mouthWidth).coerceIn(0f, 1.5f)

        val leftEye = landmarks.getOrNull(33)
        val rightEye = landmarks.getOrNull(263)
        val roll = if (leftEye != null && rightEye != null) {
            Math.toDegrees(atan2((rightEye.y - leftEye.y).toDouble(), (rightEye.x - leftEye.x).toDouble())).toFloat()
        } else 0f
        val nose = landmarks.getOrNull(1)
        val chin = landmarks.getOrNull(152)
        val pitch = if (nose != null && chin != null) (chin.y - nose.y) / mouthWidth else 0f
        val yaw = blendshapes["jawLeft"]?.minus(blendshapes["jawRight"] ?: 0f) ?: 0f

        return MouthRegion(
            innerUpper = innerUpper,
            innerLower = innerLower,
            leftCorner = left,
            rightCorner = right,
            openness = openness,
            yaw = yaw,
            pitch = pitch,
            roll = roll
        )
    }

    companion object {
        // MediaPipe Face Mesh inner-lip contour indices.
        val INNER_UPPER = intArrayOf(78, 191, 80, 81, 82, 13, 312, 311, 310, 415, 308)
        val INNER_LOWER = intArrayOf(78, 95, 88, 178, 87, 14, 317, 402, 318, 324, 308)
        const val LEFT_CORNER = 78
        const val RIGHT_CORNER = 308
    }
}

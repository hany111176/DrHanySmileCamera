package com.drhany.smilecamera.dental_ai

import com.drhany.smilecamera.face_tracking.FaceFrame
import com.drhany.smilecamera.face_tracking.MouthRegion

/**
 * Decides whether the current frame still has a face the dental pipeline may act on.
 *
 * The tracker keeps its last result until a new one arrives, so a frame without a face used to
 * keep the old counts and the old patch on screen and the app claimed to see teeth that were no
 * longer there. This gate makes the absence explicit: no mouth, or a result older than
 * [maxAgeMs], means absent, and the caller clears every face dependent number and patch.
 */
class FaceGate(private val maxAgeMs: Long = 700L) {

    data class State(val present: Boolean, val mouth: MouthRegion?, val reason: String?)

    fun evaluate(frame: FaceFrame?, nowMs: Long): State {
        if (frame == null) return State(false, null, "no face detected - look straight at the camera")
        val mouth = frame.mouth
            ?: return State(false, null, "no face detected - look straight at the camera")
        val age = nowMs - frame.timestampMs
        if (age > maxAgeMs) {
            return State(false, null, "face lost - come back into the frame")
        }
        if (mouth.innerUpper.size < 5 || mouth.innerLower.size < 5) {
            return State(false, null, "lips not tracked - look straight at the camera")
        }
        return State(true, mouth, null)
    }
}

package com.drhany.smilecamera.face_tracking

import android.graphics.Bitmap

/**
 * Single entry point for tracking: runs the landmark detector and folds the result into a
 * [FaceFrame] the reconstruction engine can consume.
 */
class FaceTrackingManager(private val detector: FaceLandmarkDetector) {

    private val mouthTracker = MouthTracker()
    private val jawTracker = JawMovementTracker()
    private var latest: FaceFrame = FaceFrame(null, 0L, 0f, false, emptyMap())

    var onFrame: ((FaceFrame) -> Unit)? = null

    fun initialize(): Boolean {
        detector.onDetection = { detection ->
            val mouth = mouthTracker.track(detection.landmarks, detection.blendshapes)
            val timestamp = System.currentTimeMillis()
            val talking = mouth != null && jawTracker.update(mouth.openness, timestamp)
            val frame = FaceFrame(
                mouth = mouth,
                timestampMs = timestamp,
                jawOpenness = mouth?.openness ?: 0f,
                talking = talking,
                blendshapes = detection.blendshapes
            )
            latest = frame
            onFrame?.invoke(frame)
        }
        return detector.initialize()
    }

    fun analyze(bitmap: Bitmap, timestampMs: Long) {
        detector.detect(bitmap, timestampMs)
    }

    fun latestFrame(): FaceFrame = latest

    fun isReady(): Boolean = detector.isReady

    fun lastError(): String? = detector.lastError

    fun close() {
        detector.close()
        jawTracker.reset()
    }
}

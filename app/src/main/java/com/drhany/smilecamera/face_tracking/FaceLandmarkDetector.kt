package com.drhany.smilecamera.face_tracking

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.drhany.smilecamera.dental_ai.FloatPoint
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult

/**
 * MediaPipe Face Landmarker in live-stream mode: 478 landmarks plus 52 blendshapes per frame.
 * Falls back from the GPU delegate to the CPU delegate when the device cannot initialise GPU.
 */
class FaceLandmarkDetector(private val context: Context) {

    data class Detection(
        val landmarks: List<FloatPoint>,
        val blendshapes: Map<String, Float>
    )

    private var landmarker: FaceLandmarker? = null
    private var lastTimestampMs = 0L
    private var useGpu = true
    var lastError: String? = null
        private set

    val isReady: Boolean get() = landmarker != null

    fun initialize(modelAssetPath: String = MODEL_ASSET): Boolean {
        landmarker?.close()
        landmarker = build(modelAssetPath, useGpu)
        if (landmarker == null && useGpu) {
            useGpu = false
            landmarker = build(modelAssetPath, useGpu)
        }
        return landmarker != null
    }

    private fun build(modelAssetPath: String, gpu: Boolean): FaceLandmarker? {
        return try {
            val base = BaseOptions.builder()
                .setModelAssetPath(modelAssetPath)
                .setDelegate(if (gpu) Delegate.GPU else Delegate.CPU)
                .build()
            val options = FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(base)
                .setRunningMode(RunningMode.LIVE_STREAM)
                .setNumFaces(1)
                .setMinFaceDetectionConfidence(0.4f)
                .setMinFacePresenceConfidence(0.4f)
                .setMinTrackingConfidence(0.4f)
                .setOutputFaceBlendshapes(true)
                .setResultListener { result: FaceLandmarkerResult, _: com.google.mediapipe.framework.image.MPImage ->
                    onResult(result)
                }
                .setErrorListener { error ->
                    lastError = error.message
                    Log.w(TAG, "Face landmarker error: ${error.message}")
                }
                .build()
            FaceLandmarker.createFromOptions(context, options)
        } catch (t: Throwable) {
            lastError = t.message
            Log.w(TAG, "Could not create face landmarker (gpu=$gpu): ${t.message}")
            null
        }
    }

    var onDetection: ((Detection) -> Unit)? = null

    private fun onResult(result: FaceLandmarkerResult) {
        val faces = result.faceLandmarks()
        if (faces.isEmpty()) {
            onDetection?.invoke(Detection(emptyList(), emptyMap()))
            return
        }
        val points = faces[0].map { FloatPoint(it.x(), it.y()) }
        val shapes = HashMap<String, Float>()
        result.faceBlendshapes().ifPresent { all ->
            if (all.isNotEmpty()) {
                for (category in all[0]) {
                    shapes[category.categoryName()] = category.score()
                }
            }
        }
        onDetection?.invoke(Detection(points, shapes))
    }

    fun detect(bitmap: Bitmap, timestampMs: Long) {
        val detector = landmarker ?: return
        try {
            // MediaPipe live stream rejects a timestamp that does not strictly increase.
            val safeTimestamp = if (timestampMs > lastTimestampMs) timestampMs else lastTimestampMs + 1
            lastTimestampMs = safeTimestamp
            val image = BitmapImageBuilder(bitmap).build()
            detector.detectAsync(image, safeTimestamp)
        } catch (t: Throwable) {
            lastError = t.message
        }
    }

    fun close() {
        landmarker?.close()
        landmarker = null
    }

    companion object {
        private const val TAG = "FaceLandmarkDetector"
        const val MODEL_ASSET = "face_landmarker.task"
    }
}

package com.drhany.smilecamera.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Rect
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.view.PreviewView
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.drhany.smilecamera.camera.CameraFrameProcessor
import com.drhany.smilecamera.camera.CameraManager
import com.drhany.smilecamera.dental_ai.DentalReconstructionEngine
import com.drhany.smilecamera.effects.DentalEffects
import com.drhany.smilecamera.effects.DentalMode
import com.drhany.smilecamera.effects.ToothCustomization
import com.drhany.smilecamera.face_tracking.FaceTrackingManager
import com.drhany.smilecamera.face_tracking.FaceLandmarkDetector
import com.drhany.smilecamera.face_tracking.MouthRegion
import com.drhany.smilecamera.models.DentalModelManager
import com.drhany.smilecamera.utils.ImageProcessingUtils
import com.drhany.smilecamera.utils.ImageSaver
import com.drhany.smilecamera.utils.PerformanceMonitor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Owns the camera pipeline and exposes one immutable state object to the UI.
 *
 * Frames are processed on CameraX's analysis executor. The UI thread only receives state.
 */
class SmileCameraViewModel(application: Application) : AndroidViewModel(application) {

    private val state = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = state.asStateFlow()

    private val cameraManager = CameraManager(application)
    private val tracking = FaceTrackingManager(FaceLandmarkDetector(application))
    private val engine = DentalReconstructionEngine()
    private val frameProcessor = CameraFrameProcessor()
    private val performance = PerformanceMonitor()
    private val modelManager = DentalModelManager(application)

    private var previewView: PreviewView? = null
    private var mouth: MouthRegion? = null
    private var lastFrame: Bitmap? = null
    private var trackingReady = false

    val analyzer = ImageAnalysis.Analyzer { image: ImageProxy ->
        processFrame(image)
    }

    fun attachPreview(view: PreviewView) {
        previewView = view
    }

    fun startCamera() {
        val view = previewView ?: return
        if (!trackingReady) {
            trackingReady = tracking.initialize()
            if (!trackingReady) {
                state.update {
                    it.copy(
                        modelMissing = true,
                        status = "Face tracking model missing. The preview still works; restoration is off."
                    )
                }
            }
        }
        val lifecycleOwner = view.findViewTreeLifecycleOwner()
        if (lifecycleOwner == null) {
            state.update { it.copy(status = "Camera is not attached to the screen yet") }
            return
        }
        cameraManager.start(lifecycleOwner, view, analyzer)
        state.update { it.copy(status = if (trackingReady) "Looking for your face" else it.status) }
    }

    private fun processFrame(image: ImageProxy) {
        var bitmap: Bitmap? = null
        try {
            bitmap = frameProcessor.toBitmap(image) ?: return
            val timestamp = image.imageInfo.timestamp / 1_000_000L
            performance.onFrame(timestamp)
            lastFrame = bitmap
            if (trackingReady && performance.shouldRunDetection()) {
                tracking.analyze(bitmap, timestamp)
            }
            mouth = tracking.latestFrame().mouth
            val current = state.value
            val region = mouth
            if (region == null) {
                state.update {
                    it.copy(
                        fps = performance.fps,
                        quality = performance.qualityLabel(),
                        faceDetected = false,
                        patch = null,
                        status = "No face detected - look straight at the camera"
                    )
                }
                return
            }
            if (!current.restorationRunning || !trackingReady) {
                state.update {
                    it.copy(
                        fps = performance.fps,
                        quality = performance.qualityLabel(),
                        faceDetected = true,
                        mouthOpenness = region.openness,
                        patch = null,
                        status = if (current.restorationRunning) "Restoration unavailable" else "Restoration paused"
                    )
                }
                return
            }
            val params = DentalEffects.of(current.mode).params(current.intensity, current.customization)
            val output = engine.reconstruct(bitmap, region, params, current.customization)
            state.update {
                it.copy(
                    fps = performance.fps,
                    quality = performance.qualityLabel(),
                    faceDetected = true,
                    mouthOpenness = region.openness,
                    patch = if (it.showOriginal) null else output.patch,
                    patchRoi = output.roi,
                    frameWidth = bitmap.width,
                    frameHeight = bitmap.height,
                    mirror = cameraManager.lensFacing == androidx.camera.core.CameraSelector.LENS_FACING_FRONT,
                    measuredTeeth = output.measuredTeeth,
                    whitenedPixels = output.whitenedPixels,
                    missingTeeth = output.missingTeeth,
                    brokenTeeth = output.brokenTeeth,
                    status = output.reason ?: if (params.whiten) {
                        val label = com.drhany.smilecamera.dental_ai.WhiteningEngine.label(current.intensity)
                        if (output.whitenedPixels > 0) {
                            "Whitening ${(current.intensity * 100).toInt()}% ($label) - ${output.whitenedPixels} px"
                        } else {
                            "No teeth in view - smile so the enamel is visible"
                        }
                    } else {
                        statusFor(output.measuredTeeth, output.missingTeeth, output.brokenTeeth)
                    }
                )
            }
        } catch (t: Throwable) {
            state.update { it.copy(status = "Frame skipped: ${t.message ?: "processing error"}") }
        } finally {
            image.close()
        }
    }

    private fun statusFor(measured: Int, missing: Int, broken: Int): String = when {
        measured == 0 -> "Mouth visible but no teeth found - open your smile a little"
        missing > 0 -> "Rebuilding $missing missing tooth slot(s)"
        broken > 0 -> "Repairing $broken broken edge(s)"
        else -> "$measured teeth measured - no gaps found"
    }

    fun setMode(mode: DentalMode) = state.update { it.copy(mode = mode) }

    /** Reset effect: back to the whitening mode at a natural 50%, restoration running. */
    fun resetEffect() = state.update {
        it.copy(
            mode = DentalMode.MISSING_TEETH,
            intensity = 0.5f,
            customization = ToothCustomization(),
            restorationRunning = true,
            showOriginal = false,
            status = "Reset to missing-teeth restoration"
        )
    }

    fun setIntensity(value: Float) = state.update { it.copy(intensity = value.coerceIn(0f, 1f)) }

    fun setCustomization(custom: ToothCustomization) = state.update { it.copy(customization = custom) }

    fun toggleRestoration() = state.update { it.copy(restorationRunning = !it.restorationRunning) }

    fun toggleBeforeAfter() = state.update { it.copy(showOriginal = !it.showOriginal) }

    fun switchCamera() {
        val view = previewView ?: return
        val owner = view.findViewTreeLifecycleOwner() ?: return
        cameraManager.switchCamera(owner, view, analyzer)
        state.update { it.copy(status = "Switching camera") }
    }

    fun capture() {
        val current = state.value
        val frame = lastFrame ?: return
        val original = frame.copy(Bitmap.Config.ARGB_8888, false)
        val roi = current.patchRoi
        val restored = if (current.patch != null && !roi.isEmpty) {
            ImageProcessingUtils.composite(original, current.patch, Rect(roi.left, roi.top, roi.right, roi.bottom))
        } else {
            original
        }
        state.update { it.copy(beforeImage = original, afterImage = restored, savedPath = null) }
    }

    fun saveComparison() {
        val current = state.value
        val before = current.beforeImage
        val after = current.afterImage
        if (before == null || after == null) return
        val combined = ImageProcessingUtils.sideBySide(before, after)
        val name = "smile_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        viewModelScope.launch {
            val path = withContext(Dispatchers.IO) { ImageSaver.save(getApplication(), combined, name) }
            state.update { it.copy(savedPath = path) }
        }
    }

    fun dismissComparison() = state.update { it.copy(beforeImage = null, afterImage = null) }

    fun downloadModel() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { modelManager.downloadFaceModel() }
            if (result.isSuccess) {
                trackingReady = tracking.initialize()
                state.update { it.copy(modelMissing = !trackingReady, status = if (trackingReady) "Model installed" else "Model still unavailable") }
            } else {
                state.update { it.copy(status = "Model download failed: ${result.exceptionOrNull()?.message}") }
            }
        }
    }

    fun onPermissionDenied() = state.update { it.copy(permissionDenied = true, status = "Camera permission denied") }

    override fun onCleared() {
        super.onCleared()
        cameraManager.stop()
        tracking.close()
        engine.release()
        lastFrame = null
    }
}

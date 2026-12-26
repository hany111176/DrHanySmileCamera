package com.drhany.smilecamera.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Rect
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.view.PreviewView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.drhany.smilecamera.camera.CameraFrameProcessor
import com.drhany.smilecamera.camera.CameraManager
import com.drhany.smilecamera.camera.Lens
import com.drhany.smilecamera.dental_ai.DentalReconstructionEngine
import com.drhany.smilecamera.dental_ai.FaceGate
import com.drhany.smilecamera.dental_ai.PixelBounds
import com.drhany.smilecamera.dental_ai.TemporalSmoother
import com.drhany.smilecamera.dental_ai.WhiteningEngine
import com.drhany.smilecamera.effects.DentalEffects
import com.drhany.smilecamera.effects.DentalMode
import com.drhany.smilecamera.effects.ToothCustomization
import com.drhany.smilecamera.face_tracking.FaceLandmarkDetector
import com.drhany.smilecamera.face_tracking.FaceTrackingManager
import com.drhany.smilecamera.face_tracking.MouthRegion
import com.drhany.smilecamera.models.DentalModelManager
import com.drhany.smilecamera.utils.FrameThrottle
import com.drhany.smilecamera.utils.ImageProcessingUtils
import com.drhany.smilecamera.utils.ImageSaver
import com.drhany.smilecamera.utils.PerformanceMonitor
import com.drhany.smilecamera.utils.ToothProfileStore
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
 * The camera is started from the screen once the preview surface exists and the permission is
 * granted; the face model loads in the background so it can never hold the preview back, and every
 * failure ends up on screen instead of being swallowed.
 */
class SmileCameraViewModel(application: Application) : AndroidViewModel(application) {

    private val state = MutableStateFlow(CameraUiState())
    val uiState: StateFlow<CameraUiState> = state.asStateFlow()

    private val cameraManager = CameraManager(application)
    private val tracking = FaceTrackingManager(FaceLandmarkDetector(application))
    private val engine = DentalReconstructionEngine()
    private val frameProcessor = CameraFrameProcessor()
    private val performance = PerformanceMonitor()
    private val profileStore = ToothProfileStore(application)
    private var savedProfileSamples = -1
    private val modelManager = DentalModelManager(application)
    private val processingThrottle = FrameThrottle(PROCESS_INTERVAL_MS)
    private val gate = FaceGate()
    private val smoother = TemporalSmoother()

    /** One worker for the heavy stages: the camera thread never waits for them. */
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val busy = java.util.concurrent.atomic.AtomicBoolean(false)

    private var previewView: PreviewView? = null
    private var lifecycleOwner: LifecycleOwner? = null
    private var mouth: MouthRegion? = null
    private var lastFrame: Bitmap? = null
    private var trackingReady = false
    private var modelLoadStarted = false
    private var cameraStarted = false
    private var framesProcessed = 0L

    val analyzer = ImageAnalysis.Analyzer { image: ImageProxy ->
        // The analyzer runs on CameraX's single analysis thread. Handing the work to a worker and
        // dropping frames while it is busy keeps the preview smooth: a slow frame can no longer
        // queue up behind it and drag the whole camera down to one frame per second.
        if (!busy.compareAndSet(false, true)) {
            try {
                image.close()
            } catch (t: Throwable) {
                // already closed
            }
            return@Analyzer
        }
        worker.execute {
            try {
                processFrame(image)
            } catch (t: Throwable) {
                state.update { it.copy(status = "Frame skipped: " + (t.message ?: "processing error")) }
            } finally {
                busy.set(false)
            }
        }
    }

    init {
        // The proportions this face confirmed last time are the starting point for this one.
        val saved = profileStore.load()
        if (saved != null) {
            engine.seedProfile(saved)
            savedProfileSamples = saved.samples
        }
    }

    fun attachPreview(view: PreviewView) {
        previewView = view
    }

    /** Called by the screen when the preview surface and the camera permission are both ready. */
    fun startCamera(owner: LifecycleOwner) {
        lifecycleOwner = owner
        val view = previewView ?: return
        if (cameraStarted) return
        cameraStarted = true
        loadModelInBackground()
        bindCamera(owner, view)
    }

    private fun loadModelInBackground() {
        if (modelLoadStarted) return
        modelLoadStarted = true
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) { tracking.initialize() }
            trackingReady = ok
            state.update {
                it.copy(
                    modelMissing = !ok,
                    status = if (!ok) "Preview running - face model unavailable, effect off" else it.status
                )
            }
        }
    }

    private fun bindCamera(owner: LifecycleOwner, view: PreviewView) {
        state.update { it.copy(status = "Opening the camera") }
        cameraManager.start(
            lifecycleOwner = owner,
            previewView = view,
            analyzer = analyzer,
            preferFront = true,
            onReady = { lens ->
                state.update {
                    it.copy(
                        cameraReady = true,
                        cameraError = null,
                        mirror = lens == Lens.FRONT,
                        status = if (trackingReady) "Camera ready - looking for your face" else "Camera ready"
                    )
                }
            },
            onError = { message ->
                state.update {
                    it.copy(
                        cameraReady = false,
                        cameraError = message,
                        status = "Camera error: $message"
                    )
                }
            }
        )
    }

    fun retryCamera() {
        val owner = lifecycleOwner ?: return
        val view = previewView ?: return
        cameraStarted = false
        cameraManager.stop()
        state.update { it.copy(cameraError = null, status = "Retrying the camera") }
        cameraStarted = true
        bindCamera(owner, view)
    }

    private fun processFrame(image: ImageProxy) {
        try {
            val bitmap = frameProcessor.toBitmap(image)
            if (bitmap == null) {
                state.update { it.copy(status = frameProcessor.lastError ?: "Frame could not be read") }
                return
            }
            val luma = frameProcessor.meanLuma(bitmap)
            val timestamp = image.imageInfo.timestamp / 1_000_000L
            framesProcessed++
            performance.onFrame(timestamp)
            lastFrame = bitmap
            if (trackingReady && performance.shouldRunDetection()) {
                tracking.analyze(bitmap, timestamp)
            }
            if (!processingThrottle.shouldRun(timestamp)) return

            val current = state.value
            val gateState = gate.evaluate(tracking.latestFrame(), System.currentTimeMillis())
            if (!gateState.present) {
                // No face means no measurements. Every face dependent number and the patch are
                // cleared on this frame, so nothing from the last face stays on screen.
                smoother.reset()
                engine.resetStabilization()
                state.update {
                    it.copy(
                        fps = performance.fps,
                        quality = performance.qualityLabel(),
                        faceDetected = false,
                        mouthOpenness = 0f,
                        patch = null,
                        patchRoi = PixelBounds(0, 0, 0, 0),
                        measuredTeeth = 0,
                        missingTeeth = 0,
                        brokenTeeth = 0,
                        maskPixels = 0,
                        whitenedPixels = 0,
                        stabilized = false,
                        lockedFrames = 0,
                        stabilizerState = "SEARCH",
                        framesProcessed = framesProcessed,
                        frameLuma = luma,
                        status = if (luma < LOW_LIGHT_LUMA) {
                            "Low light (luma ${luma.toInt()}) - move somewhere brighter"
                        } else {
                            gateState.reason ?: "No face detected - look straight at the camera"
                        }
                    )
                }
                return
            }
            val region = gateState.mouth ?: return
            if (!current.restorationRunning || !trackingReady) {
                state.update {
                    it.copy(
                        fps = performance.fps,
                        quality = performance.qualityLabel(),
                        faceDetected = true,
                        mouthOpenness = region.openness,
                        patch = null,
                        patchRoi = PixelBounds(0, 0, 0, 0),
                        framesProcessed = framesProcessed,
                        frameLuma = luma,
                        status = if (!trackingReady) "Preview only - face model unavailable" else "Restoration paused"
                    )
                }
                return
            }
            val params = DentalEffects.of(current.mode).params(current.intensity, current.customization)
            val output = engine.reconstruct(bitmap, region, params, current.customization)
            val smoothed = smoother.update(
                TemporalSmoother.Snapshot(
                    teeth = output.measuredTeeth,
                    missing = output.missingTeeth,
                    broken = output.brokenTeeth
                )
            )
            persistProfileIfConfirmed(output.lockedFrames, output.stabilized)
            val wantsFill = smoothed.missing + smoothed.broken > 0
            val patch = if (wantsFill || output.whitenedPixels > 0) output.patch else null
            state.update {
                it.copy(
                    fps = performance.fps,
                    quality = performance.qualityLabel(),
                    faceDetected = true,
                    mouthOpenness = region.openness,
                    patch = if (it.showOriginal) null else patch,
                    patchRoi = if (patch != null) output.roi else PixelBounds(0, 0, 0, 0),
                    frameWidth = bitmap.width,
                    frameHeight = bitmap.height,
                    frameLuma = luma,
                    measuredTeeth = smoothed.teeth,
                    whitenedPixels = output.whitenedPixels,
                    maskPixels = output.maskPixels,
                    framesProcessed = framesProcessed,
                    missingTeeth = smoothed.missing,
                    brokenTeeth = smoothed.broken,
                    stabilized = output.stabilized,
                    lockedFrames = output.lockedFrames,
                    stabilizerState = output.stabilizerState.name,
                    status = if (luma < LOW_LIGHT_LUMA) {
                        "Low light (luma ${luma.toInt()}) - move somewhere brighter"
                    } else {
                        output.reason ?: statusFor(smoothed.teeth, smoothed.missing, smoothed.broken)
                    }
                )
            }
        } catch (t: Throwable) {
            state.update { it.copy(status = "Frame skipped: " + (t.message ?: "processing error")) }
        } finally {
            try {
                image.close()
            } catch (t: Throwable) {
                // nothing useful to do if the proxy is already closed
            }
        }
    }

    /** Stores the confirmed proportions once a lock has held for a while, not on every frame. */
    private fun persistProfileIfConfirmed(lockedFrames: Int, stabilized: Boolean) {
        if (!stabilized || lockedFrames < PROFILE_SAVE_AFTER_FRAMES) return
        val profile = engine.confirmedProfile() ?: return
        if (profile.samples == savedProfileSamples) return
        profileStore.save(profile)
        savedProfileSamples = profile.samples
    }

    private fun statusFor(measured: Int, missing: Int, broken: Int): String = when {
        measured == 0 -> "Mouth visible but no teeth found - smile a little wider"
        missing > 0 -> "Rebuilding $missing missing tooth slot(s)"
        broken > 0 -> "Repairing $broken broken edge(s)"
        else -> "$measured teeth measured - no gaps found"
    }

    fun setMode(mode: DentalMode) = state.update { it.copy(mode = mode) }

    fun setIntensity(value: Float) = state.update { it.copy(intensity = value.coerceIn(0f, 1f)) }

    fun setCustomization(custom: ToothCustomization) = state.update { it.copy(customization = custom) }

    /** Reset effect: back to the missing-teeth restoration at a natural 50%, effect running. */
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

    fun toggleRestoration() = state.update { it.copy(restorationRunning = !it.restorationRunning) }

    fun toggleBeforeAfter() = state.update { it.copy(showOriginal = !it.showOriginal) }

    fun switchCamera() {
        val owner = lifecycleOwner ?: return
        val view = previewView ?: return
        cameraManager.switchCamera(
            lifecycleOwner = owner,
            previewView = view,
            analyzer = analyzer,
            onReady = { lens ->
                state.update {
                    it.copy(
                        cameraReady = true,
                        cameraError = null,
                        mirror = lens == Lens.FRONT,
                        status = "Switched to the ${lens.name.lowercase()} camera"
                    )
                }
            },
            onError = { message ->
                state.update { it.copy(cameraError = message, status = "Camera error: $message") }
            }
        )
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
                trackingReady = withContext(Dispatchers.Default) { tracking.initialize() }
                state.update {
                    it.copy(
                        modelMissing = !trackingReady,
                        status = if (trackingReady) "Model installed" else "Model still unavailable"
                    )
                }
            } else {
                state.update { it.copy(status = "Model download failed: ${result.exceptionOrNull()?.message}") }
            }
        }
    }

    fun onPermissionDenied() = state.update {
        it.copy(permissionDenied = true, status = "Camera permission denied")
    }

    override fun onCleared() {
        super.onCleared()
        cameraManager.stop()
        worker.shutdownNow()
        tracking.close()
        engine.release()
        lastFrame = null
    }

    companion object {
        private const val PROCESS_INTERVAL_MS = 66L

        /** How long a lock has to hold before its proportions are worth keeping. */
        private const val PROFILE_SAVE_AFTER_FRAMES = 20

        /** Below this mean luma the frame is too dark for the enamel to be measured reliably. */
        const val LOW_LIGHT_LUMA = 55f
    }
}

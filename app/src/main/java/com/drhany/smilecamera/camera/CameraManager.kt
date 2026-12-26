package com.drhany.smilecamera.camera

import android.content.Context
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Owns the CameraX binding.
 *
 * Binding is done only after the preview surface exists, every failure is reported instead of
 * swallowed, and a missing front camera falls back to the back camera so the app never opens on a
 * black screen when a lens is unavailable.
 */
class CameraManager(private val context: Context) {

    private var cameraProvider: ProcessCameraProvider? = null
    private var analysisExecutor: ExecutorService? = null
    var lens: Lens = Lens.FRONT
        private set
    var lastError: String? = null
        private set

    fun start(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        analyzer: ImageAnalysis.Analyzer,
        preferFront: Boolean = true,
        onReady: (Lens) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = try {
                future.get()
            } catch (t: Throwable) {
                val message = describe(t, "Camera provider did not start")
                lastError = message
                onError(message)
                return@addListener
            }
            cameraProvider = provider
            val hasFront = hasCamera(provider, CameraSelector.LENS_FACING_FRONT)
            val hasBack = hasCamera(provider, CameraSelector.LENS_FACING_BACK)
            val order = CameraStartupPolicy.order(hasFront, hasBack, preferFront)
            if (order.isEmpty()) {
                val message = "No camera found on this device"
                lastError = message
                onError(message)
                return@addListener
            }
            var failure: String? = null
            for (candidate in order) {
                try {
                    bind(provider, lifecycleOwner, previewView, analyzer, candidate)
                    lens = candidate
                    lastError = null
                    onReady(candidate)
                    return@addListener
                } catch (t: Throwable) {
                    failure = describe(t, "Camera ${candidate.name.lowercase()} failed to start")
                }
            }
            lastError = failure
            onError(failure ?: "Camera failed to start")
        }, ContextCompat.getMainExecutor(context))
    }

    private fun hasCamera(provider: ProcessCameraProvider, facing: Int): Boolean = try {
        provider.hasCamera(CameraSelector.Builder().requireLensFacing(facing).build())
    } catch (t: Throwable) {
        false
    }

    private fun bind(
        provider: ProcessCameraProvider,
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        analyzer: ImageAnalysis.Analyzer,
        candidate: Lens
    ) {
        val executor = analysisExecutor ?: Executors.newSingleThreadExecutor().also { analysisExecutor = it }
        val preview = Preview.Builder()
            .build()
            .also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
            .setTargetResolution(Size(ANALYSIS_WIDTH, ANALYSIS_HEIGHT))
            .build()
        analysis.setAnalyzer(executor, analyzer)
        val selector = CameraSelector.Builder()
            .requireLensFacing(if (candidate == Lens.FRONT) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK)
            .build()
        provider.unbindAll()
        provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
    }

    fun switchCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        analyzer: ImageAnalysis.Analyzer,
        onReady: (Lens) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val preferFront = lens != Lens.FRONT
        start(lifecycleOwner, previewView, analyzer, preferFront, onReady, onError)
    }

    fun stop() {
        try {
            cameraProvider?.unbindAll()
        } catch (t: Throwable) {
            lastError = t.message
        }
        analysisExecutor?.shutdown()
        analysisExecutor = null
    }

    private fun describe(t: Throwable, prefix: String): String {
        val detail = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
        return "$prefix: $detail"
    }

    companion object {
        private const val ANALYSIS_WIDTH = 1280
        private const val ANALYSIS_HEIGHT = 720
    }
}

enum class Lens { FRONT, BACK }

/** Pure decision of which lens to try, in order, so the fallback is testable. */
object CameraStartupPolicy {
    fun order(hasFront: Boolean, hasBack: Boolean, preferFront: Boolean): List<Lens> {
        val preferred = if (preferFront) listOf(Lens.FRONT, Lens.BACK) else listOf(Lens.BACK, Lens.FRONT)
        return preferred.filter { lens ->
            when (lens) {
                Lens.FRONT -> hasFront
                Lens.BACK -> hasBack
            }
        }
    }
}

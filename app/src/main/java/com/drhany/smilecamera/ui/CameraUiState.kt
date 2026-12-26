package com.drhany.smilecamera.ui

import android.graphics.Bitmap
import com.drhany.smilecamera.dental_ai.PixelBounds
import com.drhany.smilecamera.effects.DentalMode
import com.drhany.smilecamera.effects.ToothCustomization

data class CameraUiState(
    val mode: DentalMode = DentalMode.MISSING_TEETH,
    val intensity: Float = 0.5f,
    val customization: ToothCustomization = ToothCustomization(),
    val restorationRunning: Boolean = true,
    val showOriginal: Boolean = false,
    val fps: Float = 0f,
    val quality: String = "Balanced",
    val status: String = "Starting camera",
    val faceDetected: Boolean = false,
    val mouthOpenness: Float = 0f,
    val measuredTeeth: Int = 0,
    val missingTeeth: Int = 0,
    val brokenTeeth: Int = 0,
    val whitenedPixels: Int = 0,
    val framesProcessed: Long = 0,
    val maskPixels: Int = 0,
    val frameLuma: Float = 0f,
    val patch: Bitmap? = null,
    val patchRoi: PixelBounds = PixelBounds(0, 0, 0, 0),
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val mirror: Boolean = true,
    val beforeImage: Bitmap? = null,
    val afterImage: Bitmap? = null,
    val permissionDenied: Boolean = false,
    val cameraReady: Boolean = false,
    val cameraError: String? = null,
    val modelMissing: Boolean = false,
    val stabilized: Boolean = false,
    val lockedFrames: Int = 0,
    val stabilizerState: String = "SEARCH",
    val savedPath: String? = null
)

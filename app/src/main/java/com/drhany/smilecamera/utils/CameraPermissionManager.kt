package com.drhany.smilecamera.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat

object CameraPermissionManager {

    fun hasCameraPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    val CAMERA_PERMISSION: String = Manifest.permission.CAMERA

    fun messageFor(state: PermissionState): String = when (state) {
        PermissionState.GRANTED -> "Camera ready"
        PermissionState.DENIED -> "Camera permission is needed to preview your smile. You can grant it from the prompt or from Android settings."
        PermissionState.UNAVAILABLE -> "No camera is available on this device."
    }
}

enum class PermissionState { GRANTED, DENIED, UNAVAILABLE }

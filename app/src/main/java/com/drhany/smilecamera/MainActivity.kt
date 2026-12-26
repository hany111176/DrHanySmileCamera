package com.drhany.smilecamera

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import com.drhany.smilecamera.ui.MainCameraScreen
import com.drhany.smilecamera.ui.SmileCameraViewModel
import com.drhany.smilecamera.ui.theme.DrHanySmileCameraTheme
import com.drhany.smilecamera.utils.CameraPermissionManager

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            DrHanySmileCameraTheme {
                val viewModel: SmileCameraViewModel = viewModel()
                var granted by remember { mutableStateOf(CameraPermissionManager.hasCameraPermission(this)) }
                val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { result ->
                    granted = result
                    if (!result) viewModel.onPermissionDenied()
                }
                MainCameraScreen(
                    viewModel = viewModel,
                    permissionGranted = granted,
                    onRequestPermission = { launcher.launch(CameraPermissionManager.CAMERA_PERMISSION) }
                )
            }
        }
    }
}

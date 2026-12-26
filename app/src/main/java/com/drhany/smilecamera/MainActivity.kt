package com.drhany.smilecamera

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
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
                val activityLifecycle = LocalLifecycleOwner.current.lifecycle
                androidx.compose.runtime.DisposableEffect(activityLifecycle) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            val now = CameraPermissionManager.hasCameraPermission(this@MainActivity)
                            if (now != granted) granted = now
                        }
                    }
                    activityLifecycle.addObserver(observer)
                    onDispose { activityLifecycle.removeObserver(observer) }
                }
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

package com.drhany.smilecamera.ui

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.drhany.smilecamera.ar_rendering.ARAlignmentManager
import com.drhany.smilecamera.ar_rendering.DentalOverlay
import com.drhany.smilecamera.ui.theme.CoolSilver
import com.drhany.smilecamera.ui.theme.ElectricCyan
import com.drhany.smilecamera.ui.theme.MidnightNavy
import com.drhany.smilecamera.ui.theme.PureWhite
import com.drhany.smilecamera.ui.theme.RoyalMedicalBlue

@Composable
fun MainCameraScreen(
    viewModel: SmileCameraViewModel,
    permissionGranted: Boolean,
    onRequestPermission: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var showSettings by remember { mutableStateOf(false) }
    var showCustomization by remember { mutableStateOf(false) }
    val alignment = remember { ARAlignmentManager() }

    val before = state.beforeImage
    val after = state.afterImage
    if (before != null && after != null) {
        BeforeAfterComparison(
            before = before,
            after = after,
            onSave = { viewModel.saveComparison() },
            onClose = { viewModel.dismissComparison() },
            savedPath = state.savedPath
        )
        return
    }
    if (showSettings) {
        SettingsScreen(
            modelInstalled = !state.modelMissing,
            dentalModelAvailable = false,
            onDownloadModel = { viewModel.downloadModel() },
            onBack = { showSettings = false }
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize().background(MidnightNavy)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("DR HANY SMILE CAMERA", color = PureWhite, fontSize = 15.sp)
                Text("AI dental restoration preview", color = CoolSilver, fontSize = 11.sp)
            }
            Button(
                onClick = { showSettings = true },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF123058))
            ) { Text("Settings", color = CoolSilver, fontSize = 12.sp) }
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f).onSizeChanged { viewSize = it }) {
            if (permissionGranted) {
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            viewModel.attachPreview(this)
                        }
                    },
                    update = { view -> viewModel.attachPreview(view) },
                    modifier = Modifier.fillMaxSize()
                )
                LaunchedEffect(Unit) { viewModel.startCamera() }
                val destination: RectF? = if (
                    state.patch != null &&
                    !state.patchRoi.isEmpty &&
                    state.frameWidth > 0 &&
                    viewSize.width > 0
                ) {
                    alignment.mapRoi(
                        bounds = state.patchRoi,
                        imageWidth = state.frameWidth,
                        imageHeight = state.frameHeight,
                        viewWidth = viewSize.width,
                        viewHeight = viewSize.height,
                        mirror = state.mirror
                    )
                } else {
                    null
                }
                DentalOverlay(
                    patch = state.patch,
                    destination = destination,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Camera permission is needed to preview your smile.",
                        color = CoolSilver,
                        fontSize = 14.sp
                    )
                    Button(
                        onClick = onRequestPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                        modifier = Modifier.padding(top = 12.dp)
                    ) { Text("Allow camera", color = MidnightNavy) }
                }
            }

            StatusPill(
                text = state.status,
                fps = state.fps,
                quality = state.quality,
                modifier = Modifier.align(Alignment.TopStart).padding(12.dp)
            )
        }

        Column(modifier = Modifier.fillMaxWidth().background(Color(0xFF0B2447)).padding(12.dp)) {
            DentalModeSelector(
                selected = state.mode,
                onSelect = { viewModel.setMode(it) },
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Intensity", color = CoolSilver, fontSize = 12.sp)
                Slider(
                    value = state.intensity,
                    onValueChange = { viewModel.setIntensity(it) },
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                )
                Text(
                    "${(state.intensity * 100).toInt()}%",
                    color = CoolSilver,
                    fontSize = 12.sp
                )
            }
            if (showCustomization) {
                RestorationControls(
                    custom = state.customization,
                    onChange = { viewModel.setCustomization(it) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActionButton(
                    label = if (state.restorationRunning) "Stop" else "Start",
                    primary = true,
                    modifier = Modifier.weight(1f)
                ) { viewModel.toggleRestoration() }
                ActionButton(
                    label = if (state.showOriginal) "After" else "Before",
                    primary = false,
                    modifier = Modifier.weight(1f)
                ) { viewModel.toggleBeforeAfter() }
                ActionButton(label = "Reset", primary = false, modifier = Modifier.weight(1f)) {
                    viewModel.resetEffect()
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActionButton(label = "Flip camera", primary = false, modifier = Modifier.weight(1f)) {
                    viewModel.switchCamera()
                }
                ActionButton(label = "Capture", primary = false, modifier = Modifier.weight(1f)) {
                    viewModel.capture()
                }
                ActionButton(label = "Tune", primary = false, modifier = Modifier.weight(1f)) {
                    showCustomization = !showCustomization
                }
            }
            Text(
                text = if (state.whitenedPixels > 0) {
                    "Whitening ${state.whitenedPixels} px - measured ${state.measuredTeeth} teeth"
                } else {
                    "Measured ${state.measuredTeeth} teeth - missing ${state.missingTeeth} - broken ${state.brokenTeeth}"
                },
                color = CoolSilver,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun ActionButton(
    label: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(42.dp).clip(RoundedCornerShape(12.dp)),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (primary) ElectricCyan else Color(0xFF123058)
        )
    ) {
        Text(label, color = if (primary) MidnightNavy else PureWhite, fontSize = 12.sp)
    }
}

@Composable
private fun StatusPill(text: String, fps: Float, quality: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xCC071B3A))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(text, color = PureWhite, fontSize = 11.sp)
        Text("${fps.toInt()} fps - $quality", color = CoolYellow, fontSize = 10.sp)
    }
}

private val CoolYellow = Color(0xFF9FE8F2)

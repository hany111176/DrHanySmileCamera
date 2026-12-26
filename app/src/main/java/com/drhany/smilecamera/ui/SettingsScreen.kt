package com.drhany.smilecamera.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drhany.smilecamera.models.ModelVersionManager
import com.drhany.smilecamera.ui.theme.CoolSilver
import com.drhany.smilecamera.ui.theme.ElectricCyan
import com.drhany.smilecamera.ui.theme.MidnightNavy
import com.drhany.smilecamera.ui.theme.PureWhite

@Composable
fun SettingsScreen(
    modelInstalled: Boolean,
    dentalModelAvailable: Boolean,
    onDownloadModel: () -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MidnightNavy)
            .padding(16.dp)
    ) {
        Text("Settings", color = PureWhite, fontSize = 20.sp)
        Spacer(16)
        Text("Privacy", color = ElectricCyan, fontSize = 14.sp)
        Text(
            "Every frame is processed on this phone. Nothing is uploaded, and no photo is stored unless you tap Capture. Saved photos can be deleted from the phone gallery.",
            color = CoolSilver,
            fontSize = 13.sp
        )
        Spacer(16)
        Text("Face tracking model", color = ElectricCyan, fontSize = 14.sp)
        Text(
            "MediaPipe Face Landmarker ${ModelVersionManager.FACE_LANDMARKER.version}, ${ModelVersionManager.FACE_LANDMARKER.license}. Installed: ${if (modelInstalled) "yes" else "no"}.",
            color = CoolSilver,
            fontSize = 13.sp
        )
        Button(
            onClick = onDownloadModel,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF123058)),
            modifier = Modifier.padding(vertical = 8.dp)
        ) { Text("Download / repair model", color = CoolSilver) }
        Spacer(16)
        Text("Dental segmentation model", color = ElectricCyan, fontSize = 14.sp)
        Text(
            if (dentalModelAvailable) {
                "A trained dental model is installed."
            } else {
                "No trained dental segmentation model is installed in this build. Reconstruction uses the built-in image analysis pipeline; the model interface and its expected tensors are documented in the repository."
            },
            color = CoolSilver,
            fontSize = 13.sp
        )
        Spacer(16)
        Text("Version 0.2.0", color = CoolSilver, fontSize = 13.sp)
        Button(
            onClick = onBack,
            colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
            modifier = Modifier.padding(top = 16.dp)
        ) { Text("Back", color = MidnightNavy) }
    }
}

@Composable
private fun Spacer(height: Int) {
    androidx.compose.foundation.layout.Spacer(modifier = Modifier.fillMaxWidth().padding(top = height.dp))
}

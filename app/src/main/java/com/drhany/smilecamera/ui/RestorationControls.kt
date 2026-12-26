package com.drhany.smilecamera.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drhany.smilecamera.effects.ToothCustomization
import com.drhany.smilecamera.ui.theme.CoolSilver
import com.drhany.smilecamera.ui.theme.ElectricCyan

@Composable
fun RestorationControls(
    custom: ToothCustomization,
    onChange: (ToothCustomization) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        SliderRow("Tooth colour", custom.color) { onChange(custom.copy(color = it)) }
        SliderRow("Tooth size", custom.size) { onChange(custom.copy(size = it)) }
        SliderRow("Tooth width", custom.width) { onChange(custom.copy(width = it)) }
        SliderRow("Tooth length", custom.length) { onChange(custom.copy(length = it)) }
        SliderRow("Alignment", custom.alignment) { onChange(custom.copy(alignment = it)) }
    }
}

@Composable
fun SliderRow(label: String, value: Float, onChange: (Float) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp)) {
            Text(text = label, color = CoolSilver, fontSize = 12.sp)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            colors = SliderDefaults.colors(
                thumbColor = ElectricCyan,
                activeTrackColor = ElectricCyan
            )
        )
    }
}

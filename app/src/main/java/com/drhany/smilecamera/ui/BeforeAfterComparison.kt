package com.drhany.smilecamera.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drhany.smilecamera.ui.theme.CoolSilver
import com.drhany.smilecamera.ui.theme.ElectricCyan
import com.drhany.smilecamera.ui.theme.MidnightNavy
import com.drhany.smilecamera.ui.theme.PureWhite
import kotlin.math.roundToInt

/**
 * Split-screen comparison: the restored capture on the left of the divider and the untouched
 * capture on the right, with a draggable divider.
 */
@Composable
fun BeforeAfterComparison(
    before: Bitmap,
    after: Bitmap,
    onSave: () -> Unit,
    onClose: () -> Unit,
    savedPath: String?
) {
    var split by remember { mutableStateOf(0.5f) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    Column(modifier = Modifier.fillMaxSize().background(MidnightNavy)) {
        Text(
            text = "Before / After",
            color = PureWhite,
            fontSize = 18.sp,
            modifier = Modifier.padding(16.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onSizeChanged { size = it }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val beforeImage = before.asImageBitmap()
                val afterImage = after.asImageBitmap()
                drawImage(
                    image = afterImage,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(after.width, after.height),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width, size.height)
                )
                val splitX = (size.width * split).roundToInt()
                clipRect(right = splitX.toFloat()) {
                    drawImage(
                        image = beforeImage,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(before.width, before.height),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(size.width, size.height)
                    )
                }
                drawLine(
                    color = ElectricCyan,
                    start = Offset(splitX.toFloat(), 0f),
                    end = Offset(splitX.toFloat(), size.height.toFloat()),
                    strokeWidth = 3f
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { split = (split - 0.1f).coerceIn(0.05f, 0.95f) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF123058))
            ) { Text("<-", color = CoolSilver) }
            Button(
                onClick = { split = (split + 0.1f).coerceIn(0.05f, 0.95f) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF123058))
            ) { Text("->", color = CoolSilver) }
            Button(
                onClick = onSave,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan)
            ) { Text("Save comparison", color = MidnightNavy) }
            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF123058))
            ) { Text("Close", color = CoolSilver) }
        }
        if (savedPath != null) {
            Text(
                text = "Saved to $savedPath",
                color = CoolSilver,
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

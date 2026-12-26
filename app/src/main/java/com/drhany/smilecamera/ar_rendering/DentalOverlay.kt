package com.drhany.smilecamera.ar_rendering

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

/**
 * Draws the reconstructed mouth patch over the live preview at the position the tracker reported.
 */
@Composable
fun DentalOverlay(
    patch: Bitmap?,
    destination: RectF?,
    modifier: Modifier = Modifier
) {
    if (patch == null || destination == null || destination.width() <= 1f || destination.height() <= 1f) {
        return
    }
    val image = remember(patch) { patch.asImageBitmap() }
    val left = destination.left.roundToInt()
    val top = destination.top.roundToInt()
    val width = destination.width().roundToInt().coerceAtLeast(1)
    val height = destination.height().roundToInt().coerceAtLeast(1)
    Canvas(modifier = modifier) {
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(patch.width, patch.height),
            dstOffset = IntOffset(left, top),
            dstSize = IntSize(width, height),
            filterQuality = FilterQuality.Low
        )
    }
}

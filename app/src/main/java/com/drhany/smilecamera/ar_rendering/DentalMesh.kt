package com.drhany.smilecamera.ar_rendering

import android.graphics.Path
import android.graphics.RectF

/**
 * Builds the outline of a single tooth. Real incisors are not rectangles: they are narrower at the
 * cervical margin, flare toward the contact points and end in a slightly curved incisal edge.
 */
object DentalMesh {

    fun toothPath(rect: RectF, curvature: Float = 0.16f): Path {
        val path = Path()
        val w = rect.width()
        val h = rect.height()
        val cervicalInset = w * 0.12f
        val shoulder = h * 0.12f
        val edgeCurve = h * curvature

        path.moveTo(rect.left + cervicalInset, rect.top)
        path.lineTo(rect.right - cervicalInset, rect.top)
        path.cubicTo(
            rect.right - cervicalInset * 0.2f, rect.top + shoulder,
            rect.right, rect.top + h * 0.35f,
            rect.right, rect.top + h * 0.62f
        )
        path.cubicTo(
            rect.right, rect.bottom - edgeCurve * 0.6f,
            rect.right - w * 0.18f, rect.bottom,
            rect.centerX() + w * 0.10f, rect.bottom - edgeCurve * 0.15f
        )
        path.cubicTo(
            rect.centerX(), rect.bottom - edgeCurve,
            rect.centerX() - w * 0.10f, rect.bottom - edgeCurve,
            rect.left + w * 0.18f, rect.bottom
        )
        path.cubicTo(
            rect.left, rect.bottom - edgeCurve * 0.6f,
            rect.left, rect.top + h * 0.62f,
            rect.left, rect.top + h * 0.35f
        )
        path.cubicTo(
            rect.left, rect.top + shoulder,
            rect.left + cervicalInset * 0.2f, rect.top,
            rect.left + cervicalInset, rect.top
        )
        path.close()
        return path
    }
}

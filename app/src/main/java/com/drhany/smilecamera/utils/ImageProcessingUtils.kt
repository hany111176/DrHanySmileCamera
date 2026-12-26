package com.drhany.smilecamera.utils

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect

object ImageProcessingUtils {

    fun rotate(bitmap: Bitmap, degrees: Float): Bitmap {
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        return rotated
    }

    fun mirror(bitmap: Bitmap): Bitmap {
        val matrix = Matrix().apply { postScale(-1f, 1f) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /** Composites the restored patch over the original frame; used for the saved comparison. */
    fun composite(base: Bitmap, patch: Bitmap, roi: Rect): Bitmap {
        val output = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawBitmap(base, 0f, 0f, null)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(patch, Rect(0, 0, patch.width, patch.height), roi, paint)
        return output
    }

    fun sideBySide(left: Bitmap, right: Bitmap, gap: Int = 8): Bitmap {
        val height = maxOf(left.height, right.height)
        val width = left.width + right.width + gap
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(0xFF071B3A.toInt())
        canvas.drawBitmap(left, 0f, ((height - left.height) / 2f), null)
        canvas.drawBitmap(right, (left.width + gap).toFloat(), ((height - right.height) / 2f), null)
        return output
    }
}

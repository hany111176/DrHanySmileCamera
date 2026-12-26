package com.drhany.smilecamera.ar_rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.drhany.smilecamera.dental_ai.DentalArch
import com.drhany.smilecamera.dental_ai.DentalImage
import com.drhany.smilecamera.dental_ai.SlotKind
import com.drhany.smilecamera.dental_ai.ToothMask
import com.drhany.smilecamera.dental_ai.ToothSlot
import com.drhany.smilecamera.effects.RestorationParams
import com.drhany.smilecamera.effects.ToothCustomization

/**
 * Draws the reconstructed teeth into a transparent patch the size of the mouth region.
 *
 * Nothing here is a white rectangle: each slot gets a real tooth outline, a cervical-to-incisal
 * gradient taken from the neighbouring enamel, an interproximal contact shadow, a specular
 * highlight placed by the estimated light direction, and a soft shadow under the upper lip.
 */
class ToothRenderer {

    private var cachedBitmap: Bitmap? = null
    private var cachedPixels: IntArray? = null

    fun render(
        image: DentalImage,
        mask: ToothMask,
        arch: DentalArch,
        params: RestorationParams,
        custom: ToothCustomization,
        lighting: DentalLighting.Estimate,
        whiteningLayer: IntArray? = null
    ): Bitmap? {
        val fillable = arch.slots.filter { slot ->
            when (slot.kind) {
                SlotKind.MISSING -> params.fillMissingTeeth
                SlotKind.BROKEN -> params.repairBrokenTeeth
                SlotKind.EXISTING -> false
            }
        }
        val wantsWhitening = whiteningLayer != null || params.whitening > 0.02f
        if (fillable.isEmpty() && !wantsWhitening) return null

        val bitmap = obtainBitmap(image.width, image.height)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)

        if (whiteningLayer != null) {
            bitmap.setPixels(whiteningLayer, 0, image.width, 0, 0, image.width, image.height)
        } else if (params.whitening > 0.02f) {
            paintWhitening(bitmap, image, mask, params.whitening, lighting)
        }
        if (fillable.isNotEmpty()) {
            val existingColors = arch.slots.filter { it.kind == SlotKind.EXISTING }.map { it.color }
            for (slot in fillable) {
                drawTooth(canvas, slot, existingColors, params, custom, lighting)
            }
        }
        return bitmap
    }

    private fun obtainBitmap(width: Int, height: Int): Bitmap {
        val existing = cachedBitmap
        if (existing != null && existing.width == width && existing.height == height && !existing.isRecycled) {
            return existing
        }
        val created = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        cachedBitmap = created
        cachedPixels = IntArray(width * height)
        return created
    }

    private fun paintWhitening(
        bitmap: Bitmap,
        image: DentalImage,
        mask: ToothMask,
        strength: Float,
        lighting: DentalLighting.Estimate
    ) {
        val pixels = cachedPixels ?: IntArray(image.width * image.height).also { cachedPixels = it }
        val tint = DentalMaterial.scale(
            DentalMaterial.argb(252, 250, 244),
            lighting.brightnessFactor
        )
        val tr = DentalMaterial.channel(tint, 16)
        val tg = DentalMaterial.channel(tint, 8)
        val tb = DentalMaterial.channel(tint, 0)
        for (i in pixels.indices) {
            val conf = mask.confidence[i]
            if (conf < 40) {
                pixels[i] = 0
                continue
            }
            val alpha = (conf / 255f) * strength * 0.42f * 255f
            pixels[i] = (alpha.toInt().coerceIn(0, 255) shl 24) or (tr shl 16) or (tg shl 8) or tb
        }
        bitmap.setPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
    }

    private fun drawTooth(
        canvas: Canvas,
        slot: ToothSlot,
        neighbourColors: List<Int>,
        params: RestorationParams,
        custom: ToothCustomization,
        lighting: DentalLighting.Estimate
    ) {
        val enamel = DentalMaterial.scale(
            DentalMaterial.enamel(
                if (neighbourColors.isEmpty()) listOf(slot.color) else neighbourColors,
                params.whitening,
                custom.colorShift()
            ),
            lighting.brightnessFactor
        )
        val width = slot.width * params.widthScale * custom.sizeScale()
        val height = slot.height * params.heightScale * custom.sizeScale()
        if (width < 2f || height < 2f) return
        val rect = RectF(slot.centerX - width / 2f, slot.top, slot.centerX + width / 2f, slot.top + height)
        val path = DentalMesh.toothPath(rect)

        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(
                rect.left, rect.top, rect.left, rect.bottom,
                intArrayOf(
                    DentalMaterial.cervicalShade(enamel),
                    enamel,
                    DentalMaterial.incisalShade(enamel)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            alpha = (200 + 55 * slot.confidence).toInt().coerceIn(0, 255)
        }
        canvas.drawPath(path, fill)

        // Specular highlight: a soft gloss where the light hits the labial surface.
        val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            val hx = if (lighting.lightFromLeft) rect.left + width * 0.34f else rect.right - width * 0.34f
            shader = RadialGradient(
                hx, rect.top + height * 0.42f, width * 0.55f,
                intArrayOf(
                    ((params.gloss * 120).toInt().coerceIn(0, 255) shl 24) or 0x00FFFFFF,
                    0x00FFFFFF
                ),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.save()
        canvas.clipPath(path)
        canvas.drawRect(rect, highlightPaint)

        // Shadow under the upper lip so the tooth does not float on the gum line.
        val lipShadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                rect.left, rect.top, rect.left, rect.top + height * 0.18f,
                intArrayOf(0x50000000, 0x00000000),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(rect, lipShadow)
        canvas.restore()

        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.1f
            color = DentalMaterial.interproximalShade(enamel)
            alpha = 110
        }
        canvas.drawPath(path, edge)

        if (params.translucency > 0.1f) {
            val incisal = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                shader = LinearGradient(
                    rect.left, rect.bottom - height * 0.22f, rect.left, rect.bottom,
                    intArrayOf(0x00FFFFFF, ((params.translucency * 90).toInt() shl 24) or 0x00BFD4D8),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.save()
            canvas.clipPath(path)
            canvas.drawRect(rect, incisal)
            canvas.restore()
        }
    }

    fun release() {
        cachedBitmap?.recycle()
        cachedBitmap = null
        cachedPixels = null
    }
}

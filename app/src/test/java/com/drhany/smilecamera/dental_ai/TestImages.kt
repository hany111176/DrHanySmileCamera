package com.drhany.smilecamera.dental_ai

/** Builds synthetic frames so the detection pipeline can be tested without a camera. */
object TestImages {

    const val TOOTH = 0xFFF2EEE4.toInt()
    const val GAP = 0xFF2A1512.toInt()
    const val GUM = 0xFFC4736F.toInt()

    /** A mouth with [toothCount] teeth, each [toothWidth] wide, separated by [gapWidth] dark lines. */
    fun mouth(
        width: Int = 120,
        height: Int = 40,
        toothCount: Int = 4,
        toothWidth: Int = 18,
        gapWidth: Int = 4,
        startX: Int = 10,
        toothTop: Int = 5,
        toothBottom: Int = 30
    ): DentalImage {
        val pixels = IntArray(width * height) { GAP }
        var x = startX
        repeat(toothCount) {
            for (tx in x until (x + toothWidth).coerceAtMost(width)) {
                for (ty in toothTop..toothBottom) {
                    pixels[ty * width + tx] = TOOTH
                }
            }
            x += toothWidth + gapWidth
        }
        return DentalImage.fromArgb(width, height, pixels)
    }

    fun maskFor(image: DentalImage, isTooth: (Int) -> Boolean): ToothMask {
        val confidence = IntArray(image.argb.size) { if (isTooth(image.argb[it])) 255 else 0 }
        return ToothMask(image.width, image.height, confidence, 128f)
    }

    fun fullPolygon(width: Int, height: Int): Polygon = Polygon(
        listOf(
            FloatPoint(0f, 0f),
            FloatPoint(width.toFloat(), 0f),
            FloatPoint(width.toFloat(), height.toFloat()),
            FloatPoint(0f, height.toFloat())
        )
    )
}

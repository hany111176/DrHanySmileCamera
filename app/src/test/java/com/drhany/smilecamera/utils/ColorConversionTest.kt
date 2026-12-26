package com.drhany.smilecamera.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorConversionTest {

    @Test
    fun neutralGrayStaysGrayAndBright() {
        val argb = ColorConversion.yuvToArgb(y = 126, u = 128, v = 128)
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        assertTrue("gray must not come out black", r > 100 && r < 140)
        assertTrue("r and g must match for neutral gray", kotlin.math.abs(r - g) <= 3)
        assertTrue("r and b must match for neutral gray", kotlin.math.abs(r - b) <= 3)
    }

    @Test
    fun whiteAndBlackAreNotSwapped() {
        val white = ColorConversion.yuvToArgb(235, 128, 128)
        val black = ColorConversion.yuvToArgb(16, 128, 128)
        assertTrue(ColorConversion.luma(white) > 200f)
        assertTrue(ColorConversion.luma(black) < 20f)
    }

    @Test
    fun yellowAndBlueKeepTheirDirection() {
        val yellow = ColorConversion.yuvToArgb(160, 100, 180)
        val blue = ColorConversion.yuvToArgb(160, 200, 60)
        assertTrue(((yellow shr 16) and 0xFF) > (yellow and 0xFF))
        assertTrue((blue and 0xFF) > ((blue shr 16) and 0xFF))
    }

    @Test
    fun lumaMatchesPerceivedBrightness() {
        assertEquals(255f, ColorConversion.luma(0xFFFFFFFF.toInt()), 1f)
        assertEquals(0f, ColorConversion.luma(0xFF000000.toInt()), 1f)
    }
}

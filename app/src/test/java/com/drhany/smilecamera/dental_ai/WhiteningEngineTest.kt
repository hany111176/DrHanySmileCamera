package com.drhany.smilecamera.dental_ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WhiteningEngineTest {

    private val engine = WhiteningEngine()

    private fun yellowishMouth(width: Int = 40, height: Int = 20): DentalImage {
        val pixels = IntArray(width * height) { i ->
            val x = i % width
            if (x in 8..31) 0xFFE1D2A0.toInt() else 0xFF3A1A16.toInt()
        }
        return DentalImage.fromArgb(width, height, pixels)
    }

    private fun toothMask(image: DentalImage): ToothMask {
        val conf = IntArray(image.argb.size) { i ->
            val x = i % image.width
            if (x in 8..31) 255 else 0
        }
        return ToothMask(image.width, image.height, conf, 128f)
    }

    private fun meanLuminance(image: DentalImage, argb: IntArray, alpha: IntArray): Float {
        var sum = 0f
        var n = 0
        for (i in argb.indices) {
            if (alpha[i] < 40) continue
            val p = argb[i]
            sum += 0.299f * ((p shr 16) and 0xFF) + 0.587f * ((p shr 8) and 0xFF) + 0.114f * (p and 0xFF)
            n++
        }
        return if (n == 0) 0f else sum / n
    }

    @Test
    fun zeroIntensityLeavesTheFrameUntouched() {
        val image = yellowishMouth()
        val result = engine.whiten(image, toothMask(image), 0f)
        assertEquals(0, result.touchedPixels)
        assertTrue(result.alphaMask.all { it == 0 })
    }

    @Test
    fun whiteningBrightensTeethAndCutsYellow() {
        val image = yellowishMouth()
        val result = engine.whiten(image, toothMask(image), 1f)
        assertTrue("expected whitened pixels", result.touchedPixels > 0)
        val before = meanLuminance(image, image.argb, result.alphaMask)
        val after = meanLuminance(image, result.argb, result.alphaMask)
        assertTrue("whitened pixels should be brighter ($before -> $after)", after > before + 4f)

        var blueBefore = 0f
        var redBefore = 0f
        var blueAfter = 0f
        var redAfter = 0f
        var n = 0
        for (i in result.argb.indices) {
            if (result.alphaMask[i] < 200) continue
            val p0 = image.argb[i]
            val p1 = result.argb[i]
            redBefore += (p0 shr 16) and 0xFF
            blueBefore += p0 and 0xFF
            redAfter += (p1 shr 16) and 0xFF
            blueAfter += p1 and 0xFF
            n++
        }
        assertTrue(n > 0)
        val ratioBefore = blueBefore / redBefore
        val ratioAfter = blueAfter / redAfter
        assertTrue("yellow cast should drop ($ratioBefore -> $ratioAfter)", ratioAfter > ratioBefore)
    }

    @Test
    fun neverProducesPureWhite() {
        val image = yellowishMouth()
        val result = engine.whiten(image, toothMask(image), 1f)
        for (i in result.argb.indices) {
            if (result.alphaMask[i] == 0) continue
            val p = result.argb[i]
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            assertTrue("channel clipped to pure white: $r,$g,$b", maxOf(r, g, b) <= 246)
        }
    }

    @Test
    fun leavesPixelsOutsideTheMaskAlone() {
        val image = yellowishMouth()
        val result = engine.whiten(image, toothMask(image), 1f)
        for (i in result.alphaMask.indices) {
            val x = i % image.width
            if (x in 8..31) continue
            assertEquals("outside the mask must stay untouched", 0, result.alphaMask[i])
        }
    }

    @Test
    fun intensityIsMonotonic() {
        val image = yellowishMouth()
        val mask = toothMask(image)
        val quarter = meanLuminance(image, engine.whiten(image, mask, 0.25f).argb, engine.whiten(image, mask, 0.25f).alphaMask)
        val half = meanLuminance(image, engine.whiten(image, mask, 0.5f).argb, engine.whiten(image, mask, 0.5f).alphaMask)
        val full = meanLuminance(image, engine.whiten(image, mask, 1f).argb, engine.whiten(image, mask, 1f).alphaMask)
        assertTrue(quarter < half)
        assertTrue(half < full)
    }

    @Test
    fun keepsEnamelTextureInsteadOfFlatteningIt() {
        val width = 20
        val height = 6
        val pixels = IntArray(width * height) { i ->
            val x = i % width
            val shade = if (x % 2 == 0) 0xFFD8C79A.toInt() else 0xFFC9B583.toInt()
            shade
        }
        val image = DentalImage.fromArgb(width, height, pixels)
        val conf = IntArray(pixels.size) { 255 }
        val mask = ToothMask(width, height, conf, 128f)
        val result = engine.whiten(image, mask, 0.8f)
        var even = 0f
        var odd = 0f
        var evenN = 0
        var oddN = 0
        for (i in result.argb.indices) {
            if (result.alphaMask[i] == 0) continue
            val p = result.argb[i]
            val lum = 0.299f * ((p shr 16) and 0xFF) + 0.587f * ((p shr 8) and 0xFF) + 0.114f * (p and 0xFF)
            if ((i % width) % 2 == 0) {
                even += lum
                evenN++
            } else {
                odd += lum
                oddN++
            }
        }
        assertTrue(evenN > 0 && oddN > 0)
        val contrast = (even / evenN) - (odd / oddN)
        assertTrue("texture contrast should survive ($contrast)", contrast > 2f)
    }

    @Test
    fun shadowedEnamelIsWhitenedLessThanLitEnamel() {
        val width = 20
        val height = 4
        val pixels = IntArray(width * height) { i ->
            val x = i % width
            if (x < width / 2) 0xFF4A4238.toInt() else 0xFFE6D8B4.toInt()
        }
        val image = DentalImage.fromArgb(width, height, pixels)
        val mask = ToothMask(width, height, IntArray(pixels.size) { 255 }, 128f)
        val result = engine.whiten(image, mask, 1f)
        var darkAlpha = 0
        var litAlpha = 0
        var darkN = 0
        var litN = 0
        for (i in result.alphaMask.indices) {
            val x = i % width
            if (x < width / 2) {
                darkAlpha += result.alphaMask[i]
                darkN++
            } else {
                litAlpha += result.alphaMask[i]
                litN++
            }
        }
        assertTrue(darkN > 0 && litN > 0)
        assertTrue("shadows must be protected", darkAlpha / darkN < litAlpha / litN)
    }
}

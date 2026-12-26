package com.drhany.smilecamera.ar_rendering

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewMappingTest {

    @Test
    fun centreOfTheFrameMapsToCentreOfTheView() {
        val mapping = PreviewMapping.compute(1280, 720, 1080, 1920, mirror = false)
        assertEquals(540f, PreviewMapping.mapX(640f, mapping), 0.5f)
        assertEquals(960f, PreviewMapping.mapY(360f, mapping), 0.5f)
    }

    @Test
    fun fillCentreUsesTheLargerScale() {
        val mapping = PreviewMapping.compute(1280, 720, 1080, 1920, mirror = false)
        assertEquals(1920f / 720f, mapping.scale, 0.001f)
        assertTrue(mapping.offsetX < 0f)
        assertEquals(0f, mapping.offsetY, 0.001f)
    }

    @Test
    fun frontCameraMirrorsHorizontally() {
        val plain = PreviewMapping.compute(1280, 720, 1080, 1920, mirror = false)
        val mirrored = PreviewMapping.compute(1280, 720, 1080, 1920, mirror = true)
        val x = PreviewMapping.mapX(100f, plain)
        val mx = PreviewMapping.mapX(100f, mirrored)
        assertEquals(1080f - x, mx, 0.01f)
        // a mirrored rect keeps left < right
        val rect = PreviewMapping.mapRect(100f, 200f, 400f, 500f, mirrored)
        assertTrue(rect[0] < rect[2])
    }

    @Test
    fun rectMappingIsConsistentWithPointMapping() {
        val mapping = PreviewMapping.compute(640, 480, 1080, 1920, mirror = false)
        val rect = PreviewMapping.mapRect(100f, 50f, 300f, 150f, mapping)
        assertEquals(PreviewMapping.mapX(100f, mapping), rect[0], 0.01f)
        assertEquals(PreviewMapping.mapX(300f, mapping), rect[2], 0.01f)
        assertEquals(PreviewMapping.mapY(50f, mapping), rect[1], 0.01f)
        assertEquals(PreviewMapping.mapY(150f, mapping), rect[3], 0.01f)
    }

    @Test
    fun degenerateSizesDoNotCrash() {
        val mapping = PreviewMapping.compute(0, 0, 0, 0, mirror = true)
        assertEquals(1f, mapping.scale, 0.001f)
    }
}

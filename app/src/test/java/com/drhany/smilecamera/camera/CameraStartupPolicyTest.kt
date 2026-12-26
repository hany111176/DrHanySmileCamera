package com.drhany.smilecamera.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraStartupPolicyTest {

    @Test
    fun prefersTheFrontCameraWhenBothExist() {
        val order = CameraStartupPolicy.order(hasFront = true, hasBack = true, preferFront = true)
        assertEquals(listOf(Lens.FRONT, Lens.BACK), order)
    }

    @Test
    fun fallsBackToTheBackCameraWhenThereIsNoFrontOne() {
        val order = CameraStartupPolicy.order(hasFront = false, hasBack = true, preferFront = true)
        assertEquals(listOf(Lens.BACK), order)
    }

    @Test
    fun fallsBackToTheFrontCameraWhenThereIsNoBackOne() {
        val order = CameraStartupPolicy.order(hasFront = true, hasBack = false, preferFront = false)
        assertEquals(listOf(Lens.FRONT), order)
    }

    @Test
    fun reportsNoLensWhenTheDeviceHasNoCamera() {
        assertTrue(CameraStartupPolicy.order(false, false, true).isEmpty())
    }

    @Test
    fun switchingFlipsThePreference() {
        val order = CameraStartupPolicy.order(hasFront = true, hasBack = true, preferFront = false)
        assertEquals(Lens.BACK, order.first())
    }
}

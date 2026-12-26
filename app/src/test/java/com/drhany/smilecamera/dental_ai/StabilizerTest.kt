package com.drhany.smilecamera.dental_ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/**
 * The drawn tooth must not shake. These tests drive the stabilizer directly with a jittery
 * detection and check that the geometry it hands back is steadier than the input, that a slot
 * survives a couple of missed detections, and that losing the face clears it.
 */
class StabilizerTest {

    private val bounds = PixelBounds(0, 0, 400, 200)

    private fun slot(centerX: Float, top: Float, bottom: Float, kind: SlotKind = SlotKind.MISSING) =
        ToothSlot(
            left = centerX - 40f,
            right = centerX + 40f,
            top = top,
            bottom = bottom,
            kind = kind,
            color = 0xFFE8DFC4.toInt(),
            confidence = 0.8f
        )

    @Test
    fun jitteryDetectionIsSmoothed() {
        val stabilizer = Stabilizer(alpha = 0.3f, redetectInterval = 1, graceDetections = 2)
        val random = Random(11)
        var rawJitter = 0f
        var stableJitter = 0f
        var previousRaw = Float.NaN
        var previousStable = Float.NaN
        for (frame in 0 until 40) {
            val centre = 200f + random.nextFloat() * 8f - 4f
            val out = stabilizer.onFrame(bounds, floatArrayOf(400f, 0.4f, 0f), listOf(slot(centre, 40f, 140f)))
            val stable = out.first().centerX
            if (!previousRaw.isNaN()) {
                rawJitter += abs(centre - previousRaw)
                stableJitter += abs(stable - previousStable)
            }
            previousRaw = centre
            previousStable = stable
        }
        assertTrue("the stabilized tooth must shake less than the raw detection", stableJitter < rawJitter * 0.6f)
    }

    @Test
    fun aConfirmedToothSurvivesAFewMissedDetections() {
        val stabilizer = Stabilizer(alpha = 0.3f, redetectInterval = 1, graceDetections = 2)
        stabilizer.onFrame(bounds, floatArrayOf(400f, 0.4f, 0f), listOf(slot(200f, 40f, 140f)))
        assertTrue("the first detection must lock", stabilizer.isStabilized)
        // Two detections without the tooth: it is kept.
        stabilizer.onFrame(bounds, floatArrayOf(400f, 0.4f, 0f), emptyList())
        assertTrue(stabilizer.isStabilized)
        stabilizer.onFrame(bounds, floatArrayOf(400f, 0.4f, 0f), emptyList())
        assertTrue(stabilizer.isStabilized)
        // The third miss drops it.
        val out = stabilizer.onFrame(bounds, floatArrayOf(400f, 0.4f, 0f), emptyList())
        assertTrue(out.isEmpty())
        assertFalse(stabilizer.isStabilized)
    }

    @Test
    fun theLockFollowsTheMouthAndNotTheFrame() {
        val stabilizer = Stabilizer(alpha = 0.3f, redetectInterval = 18, graceDetections = 2)
        stabilizer.onFrame(bounds, floatArrayOf(400f, 0.4f, 0f), listOf(slot(200f, 40f, 140f)))
        // The whole mouth moves 100 px to the right; no new measurement arrives.
        val moved = PixelBounds(100, 0, 500, 200)
        val out = stabilizer.onFrame(moved, floatArrayOf(400f, 0.4f, 0f), listOf(slot(300f, 40f, 140f)))
        assertEquals(
            "the tooth must move with the mouth",
            300f,
            out.first().centerX,
            6f
        )
    }

    @Test
    fun resetClearsEverything() {
        val stabilizer = Stabilizer()
        stabilizer.onFrame(bounds, floatArrayOf(400f, 0.4f, 0f), listOf(slot(200f, 40f, 140f)))
        assertTrue(stabilizer.isStabilized)
        stabilizer.reset()
        assertFalse(stabilizer.isStabilized)
        assertEquals(0, stabilizer.lockedFrames)
        assertTrue(stabilizer.onFrame(bounds, floatArrayOf(400f, 0.4f, 0f), emptyList()).isEmpty())
    }
}

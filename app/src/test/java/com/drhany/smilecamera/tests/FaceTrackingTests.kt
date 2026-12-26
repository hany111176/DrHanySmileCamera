package com.drhany.smilecamera.tests

import com.drhany.smilecamera.dental_ai.FloatPoint
import com.drhany.smilecamera.face_tracking.MouthTracker
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceTrackingTests {

    private val tracker = MouthTracker()

    private fun face(openness: Float): List<FloatPoint> {
        val points = MutableList(478) { FloatPoint(0.5f, 0.5f) }
        val indices = (MouthTracker.INNER_UPPER.toList() + MouthTracker.INNER_LOWER.toList()).distinct()
        for ((i, index) in indices.withIndex()) {
            val t = i.toFloat() / indices.size
            points[index] = FloatPoint(0.35f + 0.3f * t, if (index in MouthTracker.INNER_UPPER.toList()) 0.6f else 0.6f + openness)
        }
        points[MouthTracker.LEFT_CORNER] = FloatPoint(0.35f, 0.62f)
        points[MouthTracker.RIGHT_CORNER] = FloatPoint(0.65f, 0.62f)
        return points
    }

    @Test
    fun readsMouthOpennessFromTheLipLandmarks() {
        val closed = tracker.track(face(0f), emptyMap())
        val open = tracker.track(face(0.15f), emptyMap())
        assertNotNull(closed)
        assertNotNull(open)
        assertTrue(open!!.openness > closed!!.openness)
    }

    @Test
    fun returnsNullWhenNoFaceIsPresent() {
        assertNull(tracker.track(emptyList(), emptyMap()))
    }
}

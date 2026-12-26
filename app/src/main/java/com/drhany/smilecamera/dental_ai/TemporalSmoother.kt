package com.drhany.smilecamera.dental_ai

import kotlin.math.roundToInt

/**
 * Keeps the reported numbers stable from frame to frame.
 *
 * The measured counts flicker when a contact line or a lip shadow moves by a pixel, and a tooth
 * that appears for one frame and disappears the next is worse than no tooth at all: it reads as a
 * bug and the drawing flashes. Counts are therefore smoothed, and a change in the number of gaps
 * or broken teeth has to hold for [confirmFrames] frames before it is reported. [reset] is called
 * whenever the face is lost, so nothing from a previous face survives.
 */
class TemporalSmoother(
    private val alpha: Float = 0.45f,
    private val confirmFrames: Int = 2
) {

    data class Snapshot(
        val teeth: Int = 0,
        val missing: Int = 0,
        val broken: Int = 0
    )

    private var smoothedTeeth = -1f
    private var reportedMissing = 0
    private var reportedBroken = 0
    private var pendingMissing = -1
    private var pendingBroken = -1
    private var pendingMissingFrames = 0
    private var pendingBrokenFrames = 0

    fun update(raw: Snapshot): Snapshot {
        smoothedTeeth = if (smoothedTeeth < 0f) {
            raw.teeth.toFloat()
        } else {
            smoothedTeeth + (raw.teeth - smoothedTeeth) * alpha
        }
        val missing = confirm(raw.missing, reportedMissing, pendingMissing, pendingMissingFrames)
        reportedMissing = missing.first
        pendingMissing = missing.second
        pendingMissingFrames = missing.third
        val broken = confirm(raw.broken, reportedBroken, pendingBroken, pendingBrokenFrames)
        reportedBroken = broken.first
        pendingBroken = broken.second
        pendingBrokenFrames = broken.third
        return Snapshot(
            teeth = smoothedTeeth.roundToInt().coerceAtLeast(0),
            missing = reportedMissing,
            broken = reportedBroken
        )
    }

    fun reset() {
        smoothedTeeth = -1f
        reportedMissing = 0
        reportedBroken = 0
        pendingMissing = -1
        pendingBroken = -1
        pendingMissingFrames = 0
        pendingBrokenFrames = 0
    }

    private fun confirm(raw: Int, reported: Int, pending: Int, frames: Int): Triple<Int, Int, Int> {
        if (raw == reported) return Triple(reported, -1, 0)
        val nextFrames = if (pending == raw) frames + 1 else 1
        return if (nextFrames >= confirmFrames) {
            Triple(raw, -1, 0)
        } else {
            Triple(reported, raw, nextFrames)
        }
    }
}

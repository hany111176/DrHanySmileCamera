package com.drhany.smilecamera.utils

/**
 * Caps how often the expensive part of the pipeline runs. CameraX delivers frames as fast as it
 * can; the reconstruction is allowed to run at a lower rate so the preview never stutters.
 */
class FrameThrottle(private val minIntervalMs: Long) {

    private var lastRunMs = 0L

    fun shouldRun(timestampMs: Long): Boolean {
        if (lastRunMs != 0L && timestampMs - lastRunMs < minIntervalMs) return false
        lastRunMs = timestampMs
        return true
    }

    fun reset() {
        lastRunMs = 0L
    }
}

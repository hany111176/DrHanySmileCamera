package com.drhany.smilecamera.utils

/**
 * Tracks the real frame rate and decides how much work each frame may do. On a slow device the
 * preview keeps running at full speed and the reconstruction simply updates less often, which is
 * far better than freezing the camera.
 */
class PerformanceMonitor(
    private val targetFps: Float = 30f,
    private val lowFpsThreshold: Float = 20f
) {
    private var emaFps: Float = targetFps
    private var lastFrameMs: Long = 0L
    private var framesSinceDetection = 0

    var frameSkip: Int = 0
        private set

    val fps: Float get() = emaFps

    fun onFrame(timestampMs: Long) {
        if (lastFrameMs != 0L) {
            val delta = (timestampMs - lastFrameMs).coerceAtLeast(1L)
            val instant = 1000f / delta
            emaFps = emaFps * 0.9f + instant * 0.1f
        }
        lastFrameMs = timestampMs
        frameSkip = when {
            emaFps >= targetFps * 0.8f -> 0
            emaFps >= lowFpsThreshold -> 1
            else -> 2
        }
    }

    fun shouldRunDetection(): Boolean {
        if (frameSkip == 0) return true
        framesSinceDetection++
        if (framesSinceDetection > frameSkip) {
            framesSinceDetection = 0
            return true
        }
        return false
    }

    fun qualityLabel(): String = when {
        emaFps >= 26f -> "High"
        emaFps >= 18f -> "Balanced"
        else -> "Light"
    }
}

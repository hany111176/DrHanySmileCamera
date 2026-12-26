package com.drhany.smilecamera.face_tracking

/**
 * Keeps a short history of mouth openness so the engine knows whether the user is talking, smiling
 * or holding still, and can avoid re-fitting geometry on every tiny movement.
 */
class JawMovementTracker {

    private val history = ArrayDeque<Float>()
    private var lastTimestamp = 0L

    var jawVelocity: Float = 0f
        private set

    fun update(openness: Float, timestampMs: Long): Boolean {
        history.addLast(openness)
        while (history.size > WINDOW) history.removeFirst()
        val dt = if (lastTimestamp == 0L) 0L else timestampMs - lastTimestamp
        lastTimestamp = timestampMs
        if (dt > 0) {
            val previous = history.elementAtOrNull(history.size - 2) ?: openness
            jawVelocity = (openness - previous) / (dt / 1000f)
        }
        val mean = history.average().toFloat()
        val spread = history.maxOrNull()?.minus(history.minOrNull() ?: 0f) ?: 0f
        return spread > TALKING_SPREAD && mean > MIN_OPENNESS
    }

    fun reset() {
        history.clear()
        lastTimestamp = 0L
        jawVelocity = 0f
    }

    companion object {
        private const val WINDOW = 8
        private const val TALKING_SPREAD = 0.035f
        private const val MIN_OPENNESS = 0.02f
    }
}

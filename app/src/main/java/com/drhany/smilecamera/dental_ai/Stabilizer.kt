package com.drhany.smilecamera.dental_ai

import kotlin.math.abs
import kotlin.math.max

/**
 * Holds the reconstructed teeth still.
 *
 * A tooth that is measured from scratch on every frame shakes: the enamel mask moves by a pixel,
 * the contact line lands one pixel to the side, and the drawn tooth jumps with it. The fix is not
 * to smooth harder - a heavy filter lags behind the mouth and the tooth swims when the head moves -
 * but to separate two things:
 *
 * 1. **Where the tooth is** is locked in the mouth's own coordinates: the centre and size are stored
 *    as fractions of the mouth polygon, so the tooth follows the lips exactly as the head moves,
 *    with no filter lag at all.
 * 2. **What the tooth looks like** is only re-measured every [redetectInterval] frames, or as soon
 *    as the mouth changes shape (opening, smiling, turning). Between measurements the locked tooth
 *    is projected into the current frame.
 *
 * A new measurement has to disagree with the lock by more than [moveThreshold] before the lock
 * moves, which is the hysteresis that stops it twitching between two positions. A tooth that the
 * detector misses for a frame or two is kept for [graceDetections] detections, because a contact
 * line closing over a socket for one frame is not a tooth appearing. [reset] clears everything when
 * the face is lost or the mouth closes.
 */
/** What the stabilizer is doing: looking for a tooth, or holding one that is already confirmed. */
enum class StabilizerState { SEARCH, LOCKED }

class Stabilizer(
    private val alpha: Float = 0.30f,
    private val redetectInterval: Int = 18,
    private val graceDetections: Int = 2,
    private val moveThreshold: Float = 0.02f
) {

    private class Locked(
        var nx: Float,
        var ny: Float,
        var nw: Float,
        var nh: Float,
        var kind: SlotKind,
        var color: Int,
        var confidence: Float,
        var missed: Int = 0,
        var bornFrame: Long = 0,
        var absolute: ToothSlot? = null
    )

    /** Proportions remembered from an earlier session, used as the starting point of a new lock. */
    private var seed: ToothProfile? = null

    private val locked = ArrayList<Locked>()
    private var frame = 0L
    private var lastDetectionFrame = -1_000L
    private var shape: FloatArray? = null

    var lockedFrames: Int = 0
        private set
    var isStabilized: Boolean = false
        private set

    /** SEARCH until a tooth is confirmed, LOCKED while the drawn tooth is held in mouth space. */
    var state: StabilizerState = StabilizerState.SEARCH
        private set

    fun seed(profile: ToothProfile?) {
        seed = profile
    }

    /** The confirmed proportions of the teeth currently locked, or null when nothing is locked. */
    fun profile(): ToothProfile? {
        if (locked.isEmpty()) return null
        val width = locked.map { it.nw }.average().toFloat()
        val height = locked.map { it.nh }.average().toFloat()
        var r = 0L
        var g = 0L
        var b = 0L
        for (lock in locked) {
            r += (lock.color shr 16) and 0xFF
            g += (lock.color shr 8) and 0xFF
            b += lock.color and 0xFF
        }
        val n = locked.size
        return ToothProfile(
            widthRatio = width,
            heightRatio = height,
            color = (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt(),
            samples = n
        )
    }

    fun reset() {
        locked.clear()
        frame = 0L
        lastDetectionFrame = -1_000L
        shape = null
        lockedFrames = 0
        isStabilized = false
        state = StabilizerState.SEARCH
    }

    /**
     * Folds one frame in and returns the slots that should be drawn, in region-of-interest pixels.
     *
     * @param bounds the mouth polygon bounds in the same pixel space as the slots.
     * @param mouthShape a small vector that changes when the mouth itself changes shape.
     * @param detection the slots this frame's own measurement produced, or null if the pipeline
     *        found nothing to draw.
     */
    fun onFrame(bounds: PixelBounds, mouthShape: FloatArray, detection: List<ToothSlot>?): List<ToothSlot> {
        frame++
        val shapeChanged = shapeChanged(mouthShape)
        val due = detection != null && (
            locked.isEmpty() ||
                frame - lastDetectionFrame >= redetectInterval ||
                shapeChanged
            )
        if (due) {
            applyDetection(detection ?: emptyList(), bounds)
            lastDetectionFrame = frame
            shape = mouthShape.copyOf()
        }
        if (locked.isEmpty()) {
            isStabilized = false
            lockedFrames = 0
            state = StabilizerState.SEARCH
            return emptyList()
        }
        isStabilized = true
        state = StabilizerState.LOCKED
        lockedFrames = locked.maxOf { (frame - it.bornFrame).toInt() }
        return project(bounds)
    }

    private fun shapeChanged(current: FloatArray): Boolean {
        val previous = shape ?: return true
        if (previous.size != current.size) return true
        for (i in current.indices) {
            val scale = max(1e-3f, abs(previous[i]).coerceAtLeast(abs(current[i])))
            if (abs(current[i] - previous[i]) / scale > SHAPE_TOLERANCE) return true
        }
        return false
    }

    private fun applyDetection(detected: List<ToothSlot>, bounds: PixelBounds) {
        val width = bounds.width.coerceAtLeast(1).toFloat()
        val height = bounds.height.coerceAtLeast(1).toFloat()
        val existingCount = locked.size
        val used = BooleanArray(existingCount)
        for (slot in detected) {
            val nx = (slot.centerX - bounds.left) / width
            val ny = ((slot.top + slot.bottom) / 2f - bounds.top) / height
            val nw = slot.width / width
            val nh = slot.height / height
            var best = -1
            var bestDistance = Float.MAX_VALUE
            for (i in 0 until existingCount) {
                if (used[i]) continue
                val lock = locked[i]
                if (lock.kind != slot.kind) continue
                val distance = abs(lock.nx - nx) + abs(lock.ny - ny)
                if (distance < bestDistance) {
                    bestDistance = distance
                    best = i
                }
            }
            // Only an existing lock inside the hysteresis window is moved; anything further away is
            // a different tooth, and the old one is left to age out through the grace period.
            if (best >= 0 && bestDistance <= moveThreshold) {
                val lock = locked[best]
                used[best] = true
                lock.nx = smooth(lock.nx, nx)
                lock.ny = smooth(lock.ny, ny)
                lock.nw = smooth(lock.nw, nw)
                lock.nh = smooth(lock.nh, nh)
                lock.color = blendColor(lock.color, slot.color)
                lock.confidence = lock.confidence + (slot.confidence - lock.confidence) * alpha
                lock.missed = 0
            } else {
                // A brand new lock starts from what this face measured before, so the first frames
                // already show a tooth of the right size and shade instead of the socket's.
                val hint = seed
                val seededWidth = if (hint != null && hint.samples >= 2) {
                    (nw + hint.widthRatio) / 2f
                } else {
                    nw
                }
                val seededHeight = if (hint != null && hint.samples >= 2) {
                    (nh + hint.heightRatio) / 2f
                } else {
                    nh
                }
                val seededColor = if (hint != null && hint.samples >= 2) {
                    blendColor(hint.color, slot.color)
                } else {
                    slot.color
                }
                locked.add(
                    Locked(
                        nx = nx,
                        ny = ny,
                        nw = seededWidth,
                        nh = seededHeight,
                        kind = slot.kind,
                        color = seededColor,
                        confidence = slot.confidence,
                        bornFrame = frame
                    )
                )
            }
        }
        for (i in locked.indices.reversed()) {
            // Locks added during this pass are fresh and cannot have missed a detection.
            if (i >= existingCount) continue
            if (used[i]) continue
            val lock = locked[i]
            lock.missed++
            if (lock.missed > graceDetections) locked.removeAt(i)
        }
    }

    private fun project(bounds: PixelBounds): List<ToothSlot> {
        val width = bounds.width.coerceAtLeast(1).toFloat()
        val height = bounds.height.coerceAtLeast(1).toFloat()
        val out = ArrayList<ToothSlot>(locked.size)
        for (lock in locked) {
            val cx = bounds.left + lock.nx * width
            val cy = bounds.top + lock.ny * height
            val w = lock.nw * width
            val h = lock.nh * height
            val target = ToothSlot(
                left = cx - w / 2f,
                right = cx + w / 2f,
                top = cy - h / 2f,
                bottom = cy + h / 2f,
                kind = lock.kind,
                color = lock.color,
                confidence = lock.confidence
            )
            // The lock is already in mouth coordinates, so projecting it is exact: the tooth moves
            // with the lips and nothing lags behind a head movement. The smoothing that removes the
            // measurement noise happens when the lock itself is updated, not here.
            lock.absolute = target
            out.add(target)
        }
        return out
    }

    private fun smooth(previous: Float, next: Float): Float = previous + (next - previous) * alpha

    private fun blendColor(previous: Int, next: Int): Int {
        fun channel(color: Int, shift: Int) = (color shr shift) and 0xFF
        fun mix(a: Int, b: Int) = (a + (b - a) * alpha).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or
            (mix(channel(previous, 16), channel(next, 16)) shl 16) or
            (mix(channel(previous, 8), channel(next, 8)) shl 8) or
            mix(channel(previous, 0), channel(next, 0))
    }

    companion object {
        /** Relative change in the mouth shape that forces a fresh measurement. */
        const val SHAPE_TOLERANCE = 0.06f
    }
}

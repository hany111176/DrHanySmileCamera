package com.drhany.smilecamera.models

/**
 * Contract for an optional learned dental segmentation model.
 *
 * v0.2.0 ships without a trained dental model. This interface is the integration point for one,
 * and it states exactly what such a model must accept and return so nobody has to guess later.
 *
 * Expected input:  Float32 tensor [1, H, W, 3], RGB, normalised to 0..1, H and W multiples of 32
 *                  (recommended 256 x 256), cropped to the mouth region of interest.
 * Expected output: Float32 tensor [1, H, W, 4] softmax over {background, tooth, gum, oral cavity}.
 * Runtime:         TensorFlow Lite (GPU delegate where available) or ONNX Runtime Mobile.
 * Licence:         must be recorded in MODELS.md before any binary is added.
 */
interface DentalModelProvider {
    val id: String
    val version: String
    val isAvailable: Boolean
    val inputSpec: String
    val outputSpec: String

    /** Returns a per-pixel tooth probability in 0..1, or null when no model is installed. */
    fun toothProbability(pixels: IntArray, width: Int, height: Int): FloatArray?
}

/** Used until a trained model is added; reports itself as unavailable instead of pretending. */
object UnavailableDentalModel : DentalModelProvider {
    override val id: String = "none"
    override val version: String = "0.0.0"
    override val isAvailable: Boolean = false
    override val inputSpec: String = "float32 [1,256,256,3] RGB 0..1"
    override val outputSpec: String = "float32 [1,256,256,4] softmax (background, tooth, gum, cavity)"
    override fun toothProbability(pixels: IntArray, width: Int, height: Int): FloatArray? = null
}

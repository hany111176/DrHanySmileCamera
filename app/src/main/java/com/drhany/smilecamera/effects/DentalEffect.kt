package com.drhany.smilecamera.effects

/** Maps a mode plus intensity and customisation into engine parameters. */
interface DentalEffect {
    val mode: DentalMode
    fun params(intensity: Float, custom: ToothCustomization): RestorationParams
}

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun clamp01(v: Float): Float = if (v < 0f) 0f else if (v > 1f) 1f else v

open class BaseEffect(override val mode: DentalMode) : DentalEffect {
    override fun params(intensity: Float, custom: ToothCustomization): RestorationParams {
        val i = clamp01(intensity)
        return RestorationParams(
            fillMissingTeeth = true,
            repairBrokenTeeth = true,
            alignTeeth = true,
            whiten = false,
            widthScale = custom.widthScale() * lerp(1f, 1.03f, i),
            heightScale = custom.lengthScale() * lerp(1f, 1.02f, i),
            gapClosure = lerp(0f, 0.45f, i),
            whitening = lerp(0f, 0.25f, i),
            translucency = lerp(0.35f, 0.5f, i),
            enamelPreservation = lerp(1f, 0.9f, i),
            gloss = lerp(0.3f, 0.45f, i)
        )
    }
}

object NaturalRestorationEffect : BaseEffect(DentalMode.NATURAL_RESTORATION)

object HollywoodSmileEffect : BaseEffect(DentalMode.HOLLYWOOD_SMILE) {
    override fun params(intensity: Float, custom: ToothCustomization): RestorationParams {
        val i = clamp01(intensity)
        val base = super.params(intensity, custom)
        return base.copy(
            widthScale = custom.widthScale() * lerp(1.02f, 1.12f, i),
            heightScale = custom.lengthScale() * lerp(1f, 1.06f, i),
            gapClosure = lerp(0.25f, 0.85f, i),
            whitening = lerp(0.18f, 0.5f, i),
            gloss = lerp(0.45f, 0.7f, i),
            translucency = lerp(0.3f, 0.42f, i)
        )
    }
}

object VeneersEffect : BaseEffect(DentalMode.VENEERS) {
    override fun params(intensity: Float, custom: ToothCustomization): RestorationParams {
        val i = clamp01(intensity)
        val base = super.params(intensity, custom)
        return base.copy(
            gapClosure = lerp(0.15f, 0.6f, i),
            whitening = lerp(0.15f, 0.45f, i),
            gloss = lerp(0.5f, 0.75f, i),
            translucency = lerp(0.4f, 0.55f, i),
            enamelPreservation = lerp(0.95f, 0.75f, i)
        )
    }
}

object CrownsEffect : BaseEffect(DentalMode.CROWNS) {
    override fun params(intensity: Float, custom: ToothCustomization): RestorationParams {
        val i = clamp01(intensity)
        val base = super.params(intensity, custom)
        return base.copy(
            widthScale = custom.widthScale() * lerp(1f, 1.05f, i),
            heightScale = custom.lengthScale() * lerp(1.02f, 1.1f, i),
            gapClosure = lerp(0.2f, 0.7f, i),
            whitening = lerp(0.1f, 0.35f, i),
            gloss = lerp(0.35f, 0.55f, i),
            translucency = lerp(0.15f, 0.25f, i),
            enamelPreservation = lerp(0.9f, 0.8f, i)
        )
    }
}

object MissingTeethEffect : BaseEffect(DentalMode.MISSING_TEETH) {
    override fun params(intensity: Float, custom: ToothCustomization): RestorationParams {
        val base = super.params(intensity, custom)
        return base.copy(
            repairBrokenTeeth = false,
            alignTeeth = false,
            gapClosure = 0f,
            whitening = 0f,
            translucency = 0.42f
        )
    }
}

object BrokenTeethEffect : BaseEffect(DentalMode.BROKEN_TEETH) {
    override fun params(intensity: Float, custom: ToothCustomization): RestorationParams {
        val base = super.params(intensity, custom)
        return base.copy(
            fillMissingTeeth = false,
            alignTeeth = false,
            gapClosure = 0f,
            whitening = 0f,
            translucency = 0.4f
        )
    }
}

object WhiteningEffect : BaseEffect(DentalMode.WHITENING) {
    override fun params(intensity: Float, custom: ToothCustomization): RestorationParams {
        val i = clamp01(intensity)
        val base = super.params(intensity, custom)
        return base.copy(
            fillMissingTeeth = false,
            repairBrokenTeeth = false,
            alignTeeth = false,
            whiten = true,
            gapClosure = 0f,
            // The whitening slider is the effect itself: 0% must leave the frame untouched.
            whitening = i,
            gloss = lerp(0.35f, 0.5f, i)
        )
    }
}

object DentalEffects {
    fun of(mode: DentalMode): DentalEffect = when (mode) {
        DentalMode.NATURAL_RESTORATION -> NaturalRestorationEffect
        DentalMode.HOLLYWOOD_SMILE -> HollywoodSmileEffect
        DentalMode.VENEERS -> VeneersEffect
        DentalMode.CROWNS -> CrownsEffect
        DentalMode.MISSING_TEETH -> MissingTeethEffect
        DentalMode.BROKEN_TEETH -> BrokenTeethEffect
        DentalMode.WHITENING -> WhiteningEffect
    }
}

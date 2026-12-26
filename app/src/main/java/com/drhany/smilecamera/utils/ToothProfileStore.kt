package com.drhany.smilecamera.utils

import android.content.Context
import com.drhany.smilecamera.dental_ai.ToothProfile

/**
 * Keeps the confirmed tooth proportions on the device.
 *
 * Only four numbers and a colour, in shared preferences: no image, nothing that identifies the
 * face. It exists so the second session does not have to re-measure from nothing.
 */
class ToothProfileStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): ToothProfile? {
        val samples = prefs.getInt(KEY_SAMPLES, 0)
        if (samples <= 0) return null
        val width = prefs.getFloat(KEY_WIDTH, 0f)
        val height = prefs.getFloat(KEY_HEIGHT, 0f)
        if (width <= 0f || height <= 0f) return null
        return ToothProfile(
            widthRatio = width,
            heightRatio = height,
            color = prefs.getInt(KEY_COLOR, 0xFFE8E2D6.toInt()),
            samples = samples
        )
    }

    fun save(profile: ToothProfile) {
        prefs.edit()
            .putFloat(KEY_WIDTH, profile.widthRatio)
            .putFloat(KEY_HEIGHT, profile.heightRatio)
            .putInt(KEY_COLOR, profile.color)
            .putInt(KEY_SAMPLES, profile.samples)
            .apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val PREFS = "drhany_tooth_profile"
        const val KEY_WIDTH = "tooth_width_ratio"
        const val KEY_HEIGHT = "tooth_height_ratio"
        const val KEY_COLOR = "tooth_color"
        const val KEY_SAMPLES = "tooth_samples"
    }
}

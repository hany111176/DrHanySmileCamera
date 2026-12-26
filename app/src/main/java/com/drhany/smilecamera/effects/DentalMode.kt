package com.drhany.smilecamera.effects

/** The seven selectable cosmetic restoration modes. */
enum class DentalMode(
    val id: String,
    val title: String,
    val shortTitle: String
) {
    NATURAL_RESTORATION("natural", "Natural Restoration", "Natural"),
    HOLLYWOOD_SMILE("hollywood", "Hollywood Smile", "Hollywood"),
    VENEERS("veneers", "Dental Veneers", "Veneers"),
    CROWNS("crowns", "Dental Crowns", "Crowns"),
    MISSING_TEETH("missing", "Missing Teeth", "Missing"),
    BROKEN_TEETH("broken", "Broken Teeth", "Broken"),
    WHITENING("whitening", "Whitening", "Whitening");

    companion object {
        fun fromId(id: String): DentalMode = values().firstOrNull { it.id == id } ?: NATURAL_RESTORATION
    }
}

package com.server.brewing.engine

/**
 * Harvest quality tier.
 */
enum class QualityTier(val displayName: String) {
    /** Effective extraction time is below the minimum steep threshold. */
    RAW("Raw"),

    /** Effective extraction time is between the steep threshold and the ideal time. */
    WEAK("Weak"),

    /** Effective extraction time is inside the ripening window. */
    ARTISAN("Artisan"),

    /** Effective extraction time is past the ripening window, or the session is ruined. */
    BURNT("Burnt Sludge")
}

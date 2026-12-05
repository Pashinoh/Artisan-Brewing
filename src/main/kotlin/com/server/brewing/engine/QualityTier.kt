package com.server.brewing.engine

/**
 * Harvest quality tier.
 */
enum class QualityTier {
    /** Effective extraction time is below the minimum steep threshold. */
    RAW,

    /** Effective extraction time is between the steep threshold and the ideal time. */
    WEAK,

    /** Effective extraction time is inside the ripening window. */
    ARTISAN,

    /** Effective extraction time is past the ripening window, or the session is ruined. */
    BURNT
}

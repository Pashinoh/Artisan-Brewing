package com.server.brewing.engine

import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Extraction time calculation, quality tier, and score.
 *
 * This class is pure: it doesn't touch Bukkit or the server, so rules in
 * specs/brew-extraction-loop can be tested without a server.
 */
object ExtractionEngine {

    /**
     * Effective extraction time = real time since recipe locked multiplied by heat multiplier.
     *
     * @param elapsedNanos   real time since recipe locked, from [System.nanoTime]
     * @param heatMultiplier heat multiplier
     */
    @JvmStatic
    fun effectiveElapsedSeconds(elapsedNanos: Long, heatMultiplier: Double): Double =
        (elapsedNanos / 1_000_000_000.0) * heatMultiplier

    /**
     * Quality tier based on effective extraction time relative to the ripening window.
     *
     * The ripening window spans from the ideal second to `ideal + window`. Time below
     * `ideal * minSteepRatio` is not steep enough to harvest at all and is assessed as
     * `RAW`. Time from the threshold up to the ideal second means not ripe, time within
     * the window means ripe, and time past the window means burnt.
     *
     * @param windowSeconds  effective ripening window, already scaled by the heat window multiplier
     * @param minSteepRatio  share of the ideal time that has to pass before a harvest is allowed
     */
    @JvmStatic
    fun tier(
        effectiveSeconds: Double,
        idealSeconds: Int,
        windowSeconds: Double,
        ruined: Boolean,
        minSteepRatio: Double
    ): QualityTier {
        if (ruined || isBurnt(effectiveSeconds, idealSeconds, windowSeconds)) {
            return QualityTier.BURNT
        }
        if (effectiveSeconds >= idealSeconds) {
            return QualityTier.ARTISAN
        }
        if (effectiveSeconds >= idealSeconds * minSteepRatio) {
            return QualityTier.WEAK
        }
        return QualityTier.RAW
    }

    /**
     * True when the brew burned through its ripening window.
     *
     * The window ends at `ideal + window`; everything past it is burnt.
     */
    @JvmStatic
    fun isBurnt(effectiveSeconds: Double, idealSeconds: Int, windowSeconds: Double): Boolean =
        effectiveSeconds > idealSeconds + windowSeconds

    /**
     * Whole seconds left before the brew reaches the weak tier.
     *
     * The countdown rounds up, so it still shows one second while the brew is
     * nearly steep enough, and zero once the brew is weak enough to harvest.
     *
     * @param minSteepRatio share of the ideal time that has to pass before a harvest is allowed
     */
    @JvmStatic
    fun secondsUntilWeak(effectiveSeconds: Double, idealSeconds: Int, minSteepRatio: Double): Int {
        val remaining = idealSeconds * minSteepRatio - effectiveSeconds
        return if (remaining <= 0.0) 0 else ceil(remaining).toInt()
    }

    /**
     * Score 0-100 of a harvest, aligned with the tier bands.
     *
     * A burnt or ruined brew has no score at all. A weak brew climbs from 40
     * at the steep threshold to 69 at the ideal time, and an artisan brew
     * falls from 100 at the ideal time to 70 at the end of the ripening
     * window. A brew that is not steep enough to harvest has no score either.
     *
     * @param effectiveSeconds effective extraction time
     * @param idealSeconds     ideal extraction time of the recipe
     * @param windowSeconds    effective ripening window
     * @param minSteepRatio    share of the ideal time that has to pass before a harvest is allowed
     */
    @JvmStatic
    fun score(
        tier: QualityTier,
        effectiveSeconds: Double,
        idealSeconds: Int,
        windowSeconds: Double,
        minSteepRatio: Double
    ): Int {
        if (tier == QualityTier.BURNT || idealSeconds <= 0) {
            return 0
        }
        val minSteep = idealSeconds * minSteepRatio
        return when (tier) {
            QualityTier.RAW -> 0
            QualityTier.WEAK -> {
                val span = idealSeconds - minSteep
                val ratio = if (span <= 0.0) {
                    1.0
                } else {
                    ((effectiveSeconds - minSteep) / span).coerceIn(0.0, 1.0)
                }
                (40.0 + 29.0 * ratio).roundToInt().coerceIn(40, 69)
            }
            QualityTier.ARTISAN -> {
                val ratio = if (windowSeconds <= 0.0) {
                    0.0
                } else {
                    ((effectiveSeconds - idealSeconds) / windowSeconds).coerceIn(0.0, 1.0)
                }
                (100.0 - 30.0 * ratio).roundToInt().coerceIn(70, 100)
            }
            QualityTier.BURNT -> 0
        }
    }
}

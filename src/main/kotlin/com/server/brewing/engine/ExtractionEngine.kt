package com.server.brewing.engine

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min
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
     * Score 0-100 indicating how close the effective extraction time is to the ideal time.
     *
     * Score 100 is achieved exactly at the ideal time; score 0 when the difference reaches or
     * exceeds the ideal duration.
     */
    @JvmStatic
    fun score(effectiveSeconds: Double, idealSeconds: Int): Int {
        if (idealSeconds <= 0) {
            return 0
        }
        val deviation = abs(effectiveSeconds - idealSeconds) / idealSeconds
        return (100.0 * (1.0 - min(1.0, deviation))).roundToInt()
    }
}

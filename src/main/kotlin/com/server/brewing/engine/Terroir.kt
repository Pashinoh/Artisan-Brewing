package com.server.brewing.engine

import org.bukkit.Particle
import org.bukkit.World

/**
 * The environmental traits of a brew.
 *
 * Every trait answers with a particle of its own, so the lock of a recipe shows
 * the player what the world around the cauldron contributed to the brew.
 */
enum class TerroirTrait(val displayName: String, val particle: Particle) {
    /** The cauldron stands in a nether world: faster extraction, narrower window. */
    NETHER("Nether", Particle.SOUL_FIRE_FLAME),

    /** The water of the cauldron is rain water: a wider ripening window. */
    RAINWATER("Rainwater", Particle.FALLING_WATER),

    /** The cauldron stands high above the world: a wider ripening window. */
    HIGH_ALTITUDE("High Altitude", Particle.SNOWFLAKE),

    /** The night of the world is a full moon: a sharper score. */
    FULL_MOON("Full Moon", Particle.END_ROD),

    /** A thunderstorm is active over the world: a sharper score. */
    THUNDERSTORM("Thunderstorm", Particle.ELECTRIC_SPARK);

    companion object {
        /**
         * The trait of that name, or null when the name is unknown.
         */
        @JvmStatic
        fun byName(name: String?): TerroirTrait? {
            if (name.isNullOrBlank()) {
                return null
            }
            return entries.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
        }
    }
}

/**
 * The environment of a brew, sampled once when the recipe locks.
 *
 * The sample is frozen: the storm that starts in the middle of a brew does not
 * change it. Every modifier lands inside the band of the tier it was assessed
 * in, so no trait ever promotes a brew to another tier.
 *
 * @param traits the traits that were active at the lock
 */
data class TerroirSample(val traits: Set<TerroirTrait>) {

    /**
     * The extraction speed multiplier of the sample.
     */
    val speedMultiplier: Double
        get() = if (TerroirTrait.NETHER in traits) NETHER_SPEED_MULTIPLIER else 1.0

    /**
     * The ripening window multiplier of the sample.
     *
     * The two timing traits widen the window by a quarter each, but together
     * they never widen it by more than a third and a half. The nether narrows
     * the window on top of that.
     */
    val windowMultiplier: Double
        get() {
            var timing = 1.0
            for (trait in traits) {
                if (trait == TerroirTrait.RAINWATER || trait == TerroirTrait.HIGH_ALTITUDE) {
                    timing *= TIMING_WINDOW_MULTIPLIER
                }
            }
            timing = timing.coerceAtMost(MAX_TIMING_WINDOW_MULTIPLIER)
            return if (TerroirTrait.NETHER in traits) {
                timing * NETHER_WINDOW_MULTIPLIER
            } else {
                timing
            }
        }

    /**
     * The score bonus the quality traits of the sample grant.
     *
     * The full moon and the thunderstorm sharpen the score inside the band of
     * the tier, and together they never add more than five points.
     */
    val scoreBonus: Int
        get() {
            var quality = 0
            for (trait in traits) {
                if (trait == TerroirTrait.FULL_MOON || trait == TerroirTrait.THUNDERSTORM) {
                    quality++
                }
            }
            return (quality * SCORE_BONUS_PER_QUALITY_TRAIT).coerceAtMost(MAX_SCORE_BONUS)
        }

    /**
     * The duration multiplier bonus the nether grants.
     */
    val potencyBonus: Double
        get() = if (TerroirTrait.NETHER in traits) NETHER_POTENCY_BONUS else 0.0

    /**
     * The score bonus the sample grants to a brew of that tier.
     *
     * The nether pays its score bonus only to a brew that reached the artisan
     * tier: a weak brew of the nether carries the difficulty and nothing else.
     */
    fun scoreBonusFor(tier: QualityTier): Int {
        val base = scoreBonus
        return if (tier == QualityTier.ARTISAN && TerroirTrait.NETHER in traits) {
            base + NETHER_SCORE_BONUS
        } else {
            base
        }
    }

    /**
     * The duration multiplier bonus the sample grants to a brew of that tier.
     */
    fun potencyBonusFor(tier: QualityTier): Double =
        if (tier == QualityTier.ARTISAN) potencyBonus else 0.0

    /**
     * The names of the traits, in the order the traits are declared.
     */
    fun names(): List<String> = traits.sortedBy { it.ordinal }.map { it.name }

    companion object {
        /** The window multiplier of one timing trait. */
        const val TIMING_WINDOW_MULTIPLIER = 1.25

        /** The window multiplier the two timing traits never pass. */
        const val MAX_TIMING_WINDOW_MULTIPLIER = 1.35

        /** The extraction speed multiplier of the nether. */
        const val NETHER_SPEED_MULTIPLIER = 1.25

        /** The window multiplier of the nether. */
        const val NETHER_WINDOW_MULTIPLIER = 0.75

        /** The score bonus of one quality trait. */
        const val SCORE_BONUS_PER_QUALITY_TRAIT = 3

        /** The score bonus the two quality traits never pass. */
        const val MAX_SCORE_BONUS = 5

        /** The score bonus the nether pays to an artisan brew. */
        const val NETHER_SCORE_BONUS = 3

        /** The duration multiplier bonus the nether pays to an artisan brew. */
        const val NETHER_POTENCY_BONUS = 0.15

        /** The sample of a cauldron without any trait. */
        @JvmStatic
        val EMPTY: TerroirSample = TerroirSample(emptySet())
    }
}

/**
 * Samples the traits of a cauldron from the world around it.
 *
 * The sampler is pure: it reads the facts of the world and returns the sample,
 * so the rules can be tested without a running server.
 */
object TerroirSampler {

    /** The number of days between two full moons. */
    const val FULL_MOON_DAYS = 8L

    /** The number of ticks in one day. */
    const val TICKS_PER_DAY = 24000L

    /**
     * The day count of a world.
     */
    @JvmStatic
    fun dayCount(fullTime: Long): Long = fullTime.floorDiv(TICKS_PER_DAY)

    /**
     * Samples the traits around a cauldron.
     *
     * @param environment    environment of the world
     * @param rainwater      true when the cauldron holds rain water
     * @param cauldronY      height of the cauldron
     * @param highAltitudeY  height at which a cauldron counts as high
     * @param fullTime       age of the world in ticks
     * @param thunderstorm   true when a thunderstorm is active
     */
    @JvmStatic
    fun sample(
        environment: World.Environment,
        rainwater: Boolean,
        cauldronY: Int,
        highAltitudeY: Int,
        fullTime: Long,
        thunderstorm: Boolean
    ): TerroirSample {
        val traits = mutableSetOf<TerroirTrait>()
        if (environment == World.Environment.NETHER) {
            traits.add(TerroirTrait.NETHER)
        }
        if (rainwater) {
            traits.add(TerroirTrait.RAINWATER)
        }
        if (cauldronY >= highAltitudeY) {
            traits.add(TerroirTrait.HIGH_ALTITUDE)
        }
        if (dayCount(fullTime) % FULL_MOON_DAYS == 0L) {
            traits.add(TerroirTrait.FULL_MOON)
        }
        if (thunderstorm) {
            traits.add(TerroirTrait.THUNDERSTORM)
        }
        return TerroirSample(traits)
    }
}

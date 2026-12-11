package com.server.brewing.engine

import org.bukkit.Color
import kotlin.math.roundToInt

/**
 * Diegetic feedback helpers: acoustic pitch, particle geometry, and liquid colors.
 *
 * Every function is a pure function of its arguments so the behaviour can be
 * verified without a running server. Every sound volume, sound pitch, particle
 * offset, and particle count of the plugin lives here, so one place decides how
 * the machine feels and looks.
 */
object SensoryCues {

    /** Murky brown of a burnt or ruined brew. */
    val BURNT_COLOR: Color = Color.fromRGB(74, 59, 44)

    /** White used to pale a recipe color for the weak tiers. */
    val WHITE: Color = Color.WHITE

    /** Low bubble pitch while the brew is too raw to harvest. */
    const val RAW_PITCH = 0.6f

    /** Bubble pitch at the start of the weak band. */
    const val WEAK_PITCH_LOW = 0.9f

    /** Bubble pitch at the end of the weak band. */
    const val WEAK_PITCH_HIGH = 1.4f

    /** Crisp bubble pitch inside the ripe window. */
    const val ARTISAN_PITCH = 1.6f

    /** Bubble pitch of a brew that burned through its window. */
    const val BURNT_PITCH = 0.5f

    /** Fraction of the ripe window that warns the player before the brew burns. */
    const val WARNING_WINDOW_FRACTION = 0.15

    /** Pitch of the splash that answers an accepted ingredient. */
    const val SPLASH_PITCH_BASE = 1.1f

    /** Pitch the splash gains per collected ingredient. */
    const val SPLASH_PITCH_STEP = 0.15f

    /** Ticks between two smoke wisps of a burnt or ruined brew. */
    const val SMOKE_INTERVAL_TICKS = 30L

    /** Ticks between two celebration pulses of a ripe brew. */
    const val ARTISAN_PULSE_INTERVAL_TICKS = 20L

    /** Ticks between two bubbles of an idle heated cauldron. */
    const val IDLE_BUBBLE_INTERVAL_TICKS = 20

    /** Ticks between two bubbles of an idle cauldron in a crowded chunk. */
    const val IDLE_BUBBLE_LOD_INTERVAL_TICKS = 40

    /** Volume of the splash that answers an accepted ingredient. */
    const val SPLASH_VOLUME = 0.35f

    /** Volume of the simmer that answers a locked recipe. */
    const val RECIPE_LOCK_VOLUME = 0.45f

    /** Pitch of the simmer that answers a locked recipe. */
    const val RECIPE_LOCK_PITCH = 0.85f

    /** Volume of the hiss that refuses an ingredient on a spoiled batch. */
    const val RUINED_LOCK_VOLUME = 0.25f

    /** Volume of the sounds that answer a dumped batch. */
    const val BUCKET_VOLUME = 0.4f

    /** Volume of the ambient bubbling of a brewing brew. */
    const val AMBIENT_VOLUME = 0.3f

    /** Volume of the warning pop before a brew burns. */
    const val WARNING_VOLUME = 0.4f

    /** Volume of the quiet bubbling of an idle heated cauldron. */
    const val IDLE_BUBBLE_VOLUME = 0.15f

    /** Pitch of the quiet bubbling of an idle heated cauldron. */
    const val IDLE_BUBBLE_PITCH = 0.7f

    /** Volume of the splash that answers a touch on an idle cauldron. */
    const val IDLE_TOUCH_VOLUME = 0.25f

    /** Pitch of the splash that answers a touch on an idle cauldron. */
    const val IDLE_TOUCH_PITCH = 1.2f

    /** Volume of the sound of a hand stirring the liquid. */
    const val STIR_VOLUME = 0.25f

    /** Pitch of the sound of a hand stirring the liquid. */
    const val STIR_PITCH = 1.0f

    /** Volume of the tap of a glass bottle on an unfinished brew. */
    const val GLASS_TAP_VOLUME = 0.4f

    /** Pitch of the tap of a glass bottle on an unfinished brew. */
    const val GLASS_TAP_PITCH = 0.7f

    /** Volume of the hiss of a scalded player. */
    const val SCALD_VOLUME = 0.2f

    /** Pitch of the hiss of a scalded player. */
    const val SCALD_PITCH = 1.8f

    /** Damage of one scald tick. */
    const val SCALD_DAMAGE = 1.0

    /** Bubbles of one scald tick. */
    const val SCALD_BUBBLE_COUNT = 1

    /** Offset of a surface particle on the x axis. */
    const val SURFACE_OFFSET_X = 0.16

    /** Offset of a surface particle on the y axis. */
    const val SURFACE_OFFSET_Y = 0.02

    /** Offset of a surface particle on the z axis. */
    const val SURFACE_OFFSET_Z = 0.16

    /** Offset of a disposal puff, used when a batch is thrown away. */
    const val PUFF_OFFSET = 0.3

    /** Extra data of a wisp particle, kept inside the cauldron rim. */
    const val WISP_EXTRA = 0.01

    /** Happy villagers of the burst that marks the ripe window. */
    const val ARTISAN_BURST = 4

    /** Pip of a sip that is still present. */
    const val PIP_FILLED = "◉"

    /** Pip of a sip that was already taken. */
    const val PIP_EMPTY = "○"

    /** Motes of daylight that answer the smell of a brew. */
    const val AROMA_DUST_COUNT = 6

    /** Size of one mote of daylight. */
    const val AROMA_DUST_SIZE = 1.35f

    /** Wisps that answer the smell of a brew. */
    const val AROMA_WISP_COUNT = 3

    /** Distance in front of the frame the aroma motes float at. */
    const val AROMA_OFFSET = 0.35

    /** Spread of the motes around the point in front of the frame. */
    const val AROMA_SPREAD = 0.12

    /** Particles of one trait when several traits answer together. */
    const val TERROIR_PARTICLES_PER_TRAIT = 2

    /** Particles of the one trait that answers alone. */
    const val TERROIR_PARTICLES_SINGLE = 3

    /** The most particles the answer of the traits ever shows. */
    const val TERROIR_PARTICLE_MAX = 9

    /** Spread of the particles that answer the traits. */
    const val TERROIR_SPREAD = 0.18

    /**
     * The particles of one trait of the answer.
     *
     * @param trait trait that answers
     * @param count particles of the type of that trait
     */
    data class TraitBurst(val trait: TerroirTrait, val count: Int)

    /**
     * The particles that answer a set of traits.
     *
     * Two particles of the type of every trait answer a brew with several
     * traits, three answer a brew with a single trait, and the answer never
     * shows more than nine particles in total.
     *
     * @param traits traits that were sampled at the lock
     */
    @JvmStatic
    fun terroirBurst(traits: Collection<TerroirTrait>): List<TraitBurst> {
        if (traits.isEmpty()) {
            return emptyList()
        }
        val perTrait = if (traits.size == 1) {
            TERROIR_PARTICLES_SINGLE
        } else {
            TERROIR_PARTICLES_PER_TRAIT
        }
        val bursts = mutableListOf<TraitBurst>()
        var remaining = TERROIR_PARTICLE_MAX
        for (trait in traits.sortedBy { it.ordinal }) {
            if (remaining <= 0) {
                break
            }
            val count = minOf(perTrait, remaining)
            bursts.add(TraitBurst(trait, count))
            remaining -= count
        }
        return bursts
    }

    /**
     * Time between two answers of the same player, in nanoseconds.
     *
     * The frame stays locked while the cooldown runs, so a rapid click never
     * floods the screen with wisps.
     */
    const val AROMA_COOLDOWN_NANOS = 500_000_000L

    /**
     * The pip line of a drink: one pip per sip of the drink, a filled pip for
     * every sip that is still present and an empty pip for every sip that was
     * taken.
     *
     * @param sipsLeft  sips still present
     * @param sipsTotal pip slots the drink shows
     */
    @JvmStatic
    fun pips(sipsLeft: Int, sipsTotal: Int): String {
        if (sipsTotal <= 0) {
            return ""
        }
        val left = sipsLeft.coerceIn(0, sipsTotal)
        val builder = StringBuilder()
        for (sip in 0 until sipsTotal) {
            if (sip > 0) {
                builder.append(' ')
            }
            builder.append(if (sip < left) PIP_FILLED else PIP_EMPTY)
        }
        return builder.toString()
    }

    /**
     * Splash pitch for the ingredient that was just accepted.
     *
     * The pitch rises with every collected ingredient, so the sound alone tells
     * the player how far the brew has come.
     *
     * @param collectedCount number of ingredients collected after the acceptance
     */
    @JvmStatic
    fun splashPitch(collectedCount: Int): Float =
        SPLASH_PITCH_BASE + collectedCount * SPLASH_PITCH_STEP

    /**
     * True when a burnt or ruined brew has to release a smoke wisp.
     */
    @JvmStatic
    fun smokeDue(ticks: Long): Boolean =
        ticks > 0L && ticks % SMOKE_INTERVAL_TICKS == 0L

    /**
     * True when a ripe brew has to release a celebration pulse.
     */
    @JvmStatic
    fun artisanPulseDue(ticks: Long): Boolean =
        ticks > 0L && ticks % ARTISAN_PULSE_INTERVAL_TICKS == 0L

    /**
     * Bubble pitch for a tier.
     *
     * @param bandProgress progress inside the current band, from 0 to 1
     */
    @JvmStatic
    fun pitchFor(tier: QualityTier, bandProgress: Double): Float = when (tier) {
        QualityTier.RAW -> RAW_PITCH
        QualityTier.WEAK -> {
            val progress = bandProgress.coerceIn(0.0, 1.0).toFloat()
            WEAK_PITCH_LOW + (WEAK_PITCH_HIGH - WEAK_PITCH_LOW) * progress
        }
        QualityTier.ARTISAN -> ARTISAN_PITCH
        QualityTier.BURNT -> BURNT_PITCH
    }

    /**
     * Progress inside the band between [from] and [to], from 0 to 1.
     */
    @JvmStatic
    fun bandProgress(effective: Double, from: Double, to: Double): Double {
        if (to <= from) {
            return 0.0
        }
        return ((effective - from) / (to - from)).coerceIn(0.0, 1.0)
    }

    /**
     * True while the brew sits in the last part of its ripe window and is about
     * to burn.
     */
    @JvmStatic
    fun warningCue(effective: Double, ideal: Double, window: Double): Boolean {
        if (window <= 0.0) {
            return false
        }
        val start = ideal + window * (1.0 - WARNING_WINDOW_FRACTION)
        return effective in start..(ideal + window)
    }

    /**
     * Recipe color blended [ratio] toward white.
     */
    @JvmStatic
    fun blendTowardWhite(color: Color, ratio: Double): Color = blend(color, WHITE, ratio)

    /**
     * Average of the given colors, or white when there is none.
     */
    @JvmStatic
    fun blendColors(colors: List<Color>): Color {
        if (colors.isEmpty()) {
            return WHITE
        }
        var red = 0
        var green = 0
        var blue = 0
        for (color in colors) {
            red += color.red
            green += color.green
            blue += color.blue
        }
        val count = colors.size
        return Color.fromRGB(red / count, green / count, blue / count)
    }

    /**
     * Liquid color shown on the surface of the cauldron.
     *
     * While a brew is infusing the surface mixes the colors of the recipes that
     * still match. A brewing brew shows its own color, pales while it is weak,
     * and turns murky once it burns.
     */
    @JvmStatic
    fun surfaceColor(
        tier: QualityTier?,
        recipeColor: Color?,
        candidateColors: List<Color>
    ): Color = when {
        tier == null -> blendColors(candidateColors)
        tier == QualityTier.ARTISAN -> recipeColor ?: WHITE
        tier == QualityTier.BURNT -> BURNT_COLOR
        else -> blendTowardWhite(recipeColor ?: WHITE, 0.5)
    }

    private fun blend(base: Color, target: Color, factor: Double): Color = Color.fromRGB(
        mix(base.red, target.red, factor),
        mix(base.green, target.green, factor),
        mix(base.blue, target.blue, factor)
    )

    private fun mix(from: Int, to: Int, factor: Double): Int =
        (from + (to - from) * factor).roundToInt()
}

package com.server.brewing.engine

import org.bukkit.Color
import kotlin.math.roundToInt

/**
 * Diegetic feedback helpers: acoustic pitch, progress bars, and liquid colors.
 *
 * Every function is a pure function of its arguments so the behaviour can be
 * verified without a running server.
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
     * Progress bar of a tier. The bar carries no numbers, so it never spoils how
     * far a brew has come.
     */
    @JvmStatic
    fun progressBar(tier: QualityTier): String = when (tier) {
        QualityTier.RAW -> "▰▰▱▱▱"
        QualityTier.WEAK -> "▰▰▰▰▱"
        QualityTier.ARTISAN -> "✦ ▰▰▰▰▰ ✦"
        QualityTier.BURNT -> "▱▱▱▱▱"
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

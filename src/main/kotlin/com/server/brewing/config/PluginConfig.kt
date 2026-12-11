package com.server.brewing.config

import com.server.brewing.engine.HeatSource
import java.util.EnumMap
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.FileConfiguration

/**
 * Global settings from `config.yml`.
 */
data class PluginConfig(
    val visualTaskIntervalTicks: Int,
    val maxActiveCauldronsPerChunk: Int,
    val visualRadiusBlocks: Int,
    val heatMultipliers: Map<HeatSource, Double>,
    val heatWindowMultipliers: Map<HeatSource, Double>,
    val minSteepRatio: Double,
    val highPrecisionThreshold: Int,
    val highPrecisionDurationMultiplier: Double,
    val highAltitudeY: Int
) {

    companion object {
        const val DEFAULT_VISUAL_TASK_INTERVAL_TICKS = 10
        const val DEFAULT_MAX_ACTIVE_CAULDRONS_PER_CHUNK = 16
        const val DEFAULT_VISUAL_RADIUS_BLOCKS = 24
        const val DEFAULT_MIN_STEEP_RATIO = 0.5
        const val DEFAULT_HIGH_PRECISION_THRESHOLD = 95
        const val DEFAULT_HIGH_PRECISION_DURATION_MULTIPLIER = 1.25
        const val DEFAULT_HIGH_ALTITUDE_Y = 200

        @JvmStatic
        fun load(config: FileConfiguration): PluginConfig {
            val multipliers = EnumMap<HeatSource, Double>(HeatSource::class.java)
            val windowMultipliers = EnumMap<HeatSource, Double>(HeatSource::class.java)
            for (source in HeatSource.entries) {
                multipliers[source] = source.defaultMultiplier
                windowMultipliers[source] = source.defaultWindowMultiplier
            }
            val section: ConfigurationSection? = config.getConfigurationSection("heat-multipliers")
            if (section != null) {
                for (source in HeatSource.entries) {
                    multipliers[source] = section.getDouble(source.name, source.defaultMultiplier)
                }
            }
            val windowSection: ConfigurationSection? =
                config.getConfigurationSection("heat-window-multipliers")
            if (windowSection != null) {
                for (source in HeatSource.entries) {
                    windowMultipliers[source] =
                        windowSection.getDouble(source.name, source.defaultWindowMultiplier)
                }
            }
            return PluginConfig(
                maxOf(1, config.getInt("visual-task-interval-ticks", DEFAULT_VISUAL_TASK_INTERVAL_TICKS)),
                maxOf(1, config.getInt("max-active-cauldrons-per-chunk", DEFAULT_MAX_ACTIVE_CAULDRONS_PER_CHUNK)),
                maxOf(1, config.getInt("visual-radius-blocks", DEFAULT_VISUAL_RADIUS_BLOCKS)),
                multipliers.toMap(),
                windowMultipliers.toMap(),
                config.getDouble("min-steep-ratio", DEFAULT_MIN_STEEP_RATIO).coerceIn(0.0, 1.0),
                config.getInt("high-precision-threshold", DEFAULT_HIGH_PRECISION_THRESHOLD).coerceIn(0, 100),
                config.getDouble(
                    "high-precision-duration-multiplier",
                    DEFAULT_HIGH_PRECISION_DURATION_MULTIPLIER
                ).coerceAtLeast(1.0),
                config.getInt("terroir.high-altitude-y", DEFAULT_HIGH_ALTITUDE_Y)
            )
        }
    }

    fun multiplier(source: HeatSource): Double = heatMultipliers[source] ?: source.defaultMultiplier

    fun windowMultiplier(source: HeatSource): Double =
        heatWindowMultipliers[source] ?: source.defaultWindowMultiplier
}

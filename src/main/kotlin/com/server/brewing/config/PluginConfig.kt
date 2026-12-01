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
    val heatMultipliers: Map<HeatSource, Double>
) {

    companion object {
        const val DEFAULT_VISUAL_TASK_INTERVAL_TICKS = 10
        const val DEFAULT_MAX_ACTIVE_CAULDRONS_PER_CHUNK = 16
        const val DEFAULT_VISUAL_RADIUS_BLOCKS = 24

        @JvmStatic
        fun load(config: FileConfiguration): PluginConfig {
            val multipliers = EnumMap<HeatSource, Double>(HeatSource::class.java)
            for (source in HeatSource.entries) {
                multipliers[source] = source.defaultMultiplier
            }
            val section: ConfigurationSection? = config.getConfigurationSection("heat-multipliers")
            if (section != null) {
                for (source in HeatSource.entries) {
                    multipliers[source] = section.getDouble(source.name, source.defaultMultiplier)
                }
            }
            return PluginConfig(
                maxOf(1, config.getInt("visual-task-interval-ticks", DEFAULT_VISUAL_TASK_INTERVAL_TICKS)),
                maxOf(1, config.getInt("max-active-cauldrons-per-chunk", DEFAULT_MAX_ACTIVE_CAULDRONS_PER_CHUNK)),
                maxOf(1, config.getInt("visual-radius-blocks", DEFAULT_VISUAL_RADIUS_BLOCKS)),
                multipliers.toMap()
            )
        }
    }

    fun multiplier(source: HeatSource): Double = heatMultipliers[source] ?: source.defaultMultiplier
}

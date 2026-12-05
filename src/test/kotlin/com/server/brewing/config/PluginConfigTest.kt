package com.server.brewing.config

import com.server.brewing.engine.HeatSource
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PluginConfigTest {

    @Test
    fun defaultsAreUsedWhenEmpty() {
        val configuration = YamlConfiguration()

        val config = PluginConfig.load(configuration)

        assertEquals(PluginConfig.DEFAULT_VISUAL_TASK_INTERVAL_TICKS, config.visualTaskIntervalTicks)
        assertEquals(PluginConfig.DEFAULT_MAX_ACTIVE_CAULDRONS_PER_CHUNK, config.maxActiveCauldronsPerChunk)
        assertEquals(PluginConfig.DEFAULT_VISUAL_RADIUS_BLOCKS, config.visualRadiusBlocks)
        assertEquals(1.0, config.multiplier(HeatSource.CAMPFIRE), 0.0001)
        assertEquals(0.75, config.multiplier(HeatSource.SOUL_CAMPFIRE), 0.0001)
        assertEquals(1.4, config.multiplier(HeatSource.MAGMA_BLOCK), 0.0001)
        assertEquals(1.0, config.windowMultiplier(HeatSource.CAMPFIRE), 0.0001)
        assertEquals(1.25, config.windowMultiplier(HeatSource.SOUL_CAMPFIRE), 0.0001)
        assertEquals(0.75, config.windowMultiplier(HeatSource.MAGMA_BLOCK), 0.0001)
        assertEquals(PluginConfig.DEFAULT_MIN_STEEP_RATIO, config.minSteepRatio, 0.0001)
        assertEquals(PluginConfig.DEFAULT_HIGH_PRECISION_THRESHOLD, config.highPrecisionThreshold)
        assertEquals(
            PluginConfig.DEFAULT_HIGH_PRECISION_DURATION_MULTIPLIER,
            config.highPrecisionDurationMultiplier,
            0.0001
        )
    }

    @Test
    fun configurationValuesOverrideDefaults() {
        val configuration = YamlConfiguration()
        configuration.loadFromString(
            """
            visual-task-interval-ticks: 20
            max-active-cauldrons-per-chunk: 4
            visual-radius-blocks: 12
            min-steep-ratio: 0.8
            high-precision-threshold: 90
            high-precision-duration-multiplier: 2.0
            heat-multipliers:
              CAMPFIRE: 1.5
              SOUL_CAMPFIRE: 0.5
              MAGMA_BLOCK: 2.0
            heat-window-multipliers:
              CAMPFIRE: 2.0
              SOUL_CAMPFIRE: 0.5
              MAGMA_BLOCK: 1.5
            """.trimIndent()
        )

        val config = PluginConfig.load(configuration)

        assertEquals(20, config.visualTaskIntervalTicks)
        assertEquals(4, config.maxActiveCauldronsPerChunk)
        assertEquals(12, config.visualRadiusBlocks)
        assertEquals(1.5, config.multiplier(HeatSource.CAMPFIRE), 0.0001)
        assertEquals(0.5, config.multiplier(HeatSource.SOUL_CAMPFIRE), 0.0001)
        assertEquals(2.0, config.multiplier(HeatSource.MAGMA_BLOCK), 0.0001)
        assertEquals(2.0, config.windowMultiplier(HeatSource.CAMPFIRE), 0.0001)
        assertEquals(0.5, config.windowMultiplier(HeatSource.SOUL_CAMPFIRE), 0.0001)
        assertEquals(1.5, config.windowMultiplier(HeatSource.MAGMA_BLOCK), 0.0001)
        assertEquals(0.8, config.minSteepRatio, 0.0001)
        assertEquals(90, config.highPrecisionThreshold)
        assertEquals(2.0, config.highPrecisionDurationMultiplier, 0.0001)
    }
}

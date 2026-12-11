package com.server.brewing.config

import com.server.brewing.engine.HeatSource
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PluginConfigDefaultsTest {

    @Test
    fun emptyConfigYieldsAllBuiltInDefaults() {
        val config = YamlConfiguration()

        val pluginConfig = PluginConfig.load(config)

        assertEquals(PluginConfig.DEFAULT_VISUAL_TASK_INTERVAL_TICKS, pluginConfig.visualTaskIntervalTicks)
        assertEquals(PluginConfig.DEFAULT_MAX_ACTIVE_CAULDRONS_PER_CHUNK, pluginConfig.maxActiveCauldronsPerChunk)
        assertEquals(PluginConfig.DEFAULT_VISUAL_RADIUS_BLOCKS, pluginConfig.visualRadiusBlocks)
        assertEquals(PluginConfig.DEFAULT_MIN_STEEP_RATIO, pluginConfig.minSteepRatio)
        assertEquals(PluginConfig.DEFAULT_HIGH_PRECISION_THRESHOLD, pluginConfig.highPrecisionThreshold)
        assertEquals(PluginConfig.DEFAULT_HIGH_PRECISION_DURATION_MULTIPLIER, pluginConfig.highPrecisionDurationMultiplier)
    }

    @Test
    fun heatSourceMultipliersUseDefaults() {
        val config = YamlConfiguration()

        val pluginConfig = PluginConfig.load(config)

        assertEquals(1.0, pluginConfig.multiplier(HeatSource.CAMPFIRE))
        assertEquals(1.0, pluginConfig.windowMultiplier(HeatSource.CAMPFIRE))

        assertEquals(0.75, pluginConfig.multiplier(HeatSource.SOUL_CAMPFIRE))
        assertEquals(1.25, pluginConfig.windowMultiplier(HeatSource.SOUL_CAMPFIRE))

        assertEquals(1.4, pluginConfig.multiplier(HeatSource.MAGMA_BLOCK))
        assertEquals(0.75, pluginConfig.windowMultiplier(HeatSource.MAGMA_BLOCK))
    }

    @Test
    fun theHighAltitudeHeightUsesItsDefault() {
        val config = YamlConfiguration()

        val pluginConfig = PluginConfig.load(config)

        assertEquals(PluginConfig.DEFAULT_HIGH_ALTITUDE_Y, pluginConfig.highAltitudeY)
        assertEquals(200, pluginConfig.highAltitudeY)
    }

    @Test
    fun theHighAltitudeHeightIsReadFromTheConfig() {
        val config = YamlConfiguration()
        config.set("terroir.high-altitude-y", 320)

        val pluginConfig = PluginConfig.load(config)

        assertEquals(320, pluginConfig.highAltitudeY)
    }
}
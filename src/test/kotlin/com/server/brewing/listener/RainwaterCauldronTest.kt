package com.server.brewing.listener

import com.server.brewing.PluginTestBase
import com.server.brewing.state.PackedBlockPos
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.data.Levelled
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.CauldronLevelChangeEvent
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RainwaterCauldronTest : PluginTestBase() {

    private fun createWaterCauldron(level: Int = 1): Block {
        val block = world.getBlockAt(0, 64, 0)
        block.type = Material.WATER_CAULDRON
        val data = block.blockData as Levelled
        data.level = level
        block.blockData = data
        return block
    }

    @Test
    fun aStormFillOfAnExposedCauldronMarksItAsRainwater() {
        val block = createWaterCauldron(level = 1)
        world.setStorm(true)
        world.setThundering(true)

        val newState = block.blockData.createBlockState()
        val event = CauldronLevelChangeEvent(block, null, CauldronLevelChangeEvent.ChangeReason.NATURAL_FILL, newState)
        server.pluginManager.callEvent(event)

        assertTrue(plugin.sessions().isRainwater(world.uid, PackedBlockPos.of(block)))
    }

    @Test
    fun aNaturalFillWithoutAStormDoesNotMarkIt() {
        val block = createWaterCauldron(level = 1)
        world.setStorm(false)

        val newState = block.blockData.createBlockState()
        val event = CauldronLevelChangeEvent(block, null, CauldronLevelChangeEvent.ChangeReason.NATURAL_FILL, newState)
        server.pluginManager.callEvent(event)

        assertFalse(plugin.sessions().isRainwater(world.uid, PackedBlockPos.of(block)))
    }

    @Test
    fun aNaturalFillUnderADripstoneBlockDoesNotMarkIt() {
        val cauldron = createWaterCauldron(level = 1)
        world.setStorm(true)
        world.setThundering(true)

        // Put a solid block above the cauldron to simulate dripstone
        world.getBlockAt(0, 65, 0).type = Material.STONE
        assertTrue(world.getHighestBlockYAt(cauldron.location) > cauldron.y)

        val newState = cauldron.blockData.createBlockState()
        val event = CauldronLevelChangeEvent(cauldron, null, CauldronLevelChangeEvent.ChangeReason.NATURAL_FILL, newState)
        server.pluginManager.callEvent(event)

        assertFalse(plugin.sessions().isRainwater(world.uid, PackedBlockPos.of(cauldron)))
    }

    @Test
    fun aBucketFillDoesNotMarkIt() {
        val block = createWaterCauldron(level = 1)
        world.setStorm(true)
        world.setThundering(true)

        val newState = block.blockData.createBlockState()
        val event = CauldronLevelChangeEvent(block, null, CauldronLevelChangeEvent.ChangeReason.BUCKET_FILL, newState)
        server.pluginManager.callEvent(event)

        assertFalse(plugin.sessions().isRainwater(world.uid, PackedBlockPos.of(block)))
    }

    @Test
    fun theMarkEndsWhenTheCauldronEmpties() {
        val block = createWaterCauldron(level = 1)
        world.setStorm(true)
        world.setThundering(true)

        // First, mark it as rainwater via natural fill
        val markState = block.blockData.createBlockState()
        val markEvent = CauldronLevelChangeEvent(block, null, CauldronLevelChangeEvent.ChangeReason.NATURAL_FILL, markState)
        server.pluginManager.callEvent(markEvent)
        assertTrue(plugin.sessions().isRainwater(world.uid, PackedBlockPos.of(block)))

        // Then, empty it via bucket empty - set the cauldron to empty (CAULDRON material, not WATER_CAULDRON)
        block.type = Material.CAULDRON
        val emptyEvent = CauldronLevelChangeEvent(block, null, CauldronLevelChangeEvent.ChangeReason.BUCKET_EMPTY, block.blockData.createBlockState())
        server.pluginManager.callEvent(emptyEvent)

        assertFalse(plugin.sessions().isRainwater(world.uid, PackedBlockPos.of(block)))
    }

    @Test
    fun theMarkEndsWhenTheCauldronIsBroken() {
        val block = createWaterCauldron(level = 1)
        world.setStorm(true)
        world.setThundering(true)

        // First, mark it as rainwater via natural fill
        val markState = block.blockData.createBlockState()
        val markEvent = CauldronLevelChangeEvent(block, null, CauldronLevelChangeEvent.ChangeReason.NATURAL_FILL, markState)
        server.pluginManager.callEvent(markEvent)
        assertTrue(plugin.sessions().isRainwater(world.uid, PackedBlockPos.of(block)))

        // Then, break the cauldron
        val breakEvent = BlockBreakEvent(block, player)
        server.pluginManager.callEvent(breakEvent)

        assertFalse(plugin.sessions().isRainwater(world.uid, PackedBlockPos.of(block)))
    }

    @Test
    fun theMarkEndsWhenTheCauldronReceivesPlainWaterFromABucket() {
        val block = createWaterCauldron(level = 1)
        world.setStorm(true)
        world.setThundering(true)

        // First, mark it as rainwater via natural fill
        val markState = block.blockData.createBlockState()
        val markEvent = CauldronLevelChangeEvent(block, null, CauldronLevelChangeEvent.ChangeReason.NATURAL_FILL, markState)
        server.pluginManager.callEvent(markEvent)
        assertTrue(plugin.sessions().isRainwater(world.uid, PackedBlockPos.of(block)))

        // Then, fill it with a bucket (plain water)
        val fillData = block.blockData as Levelled
        fillData.level = 3
        val fillState = fillData.createBlockState()
        val fillEvent = CauldronLevelChangeEvent(block, null, CauldronLevelChangeEvent.ChangeReason.BUCKET_FILL, fillState)
        server.pluginManager.callEvent(fillEvent)

        assertFalse(plugin.sessions().isRainwater(world.uid, PackedBlockPos.of(block)))
    }
}
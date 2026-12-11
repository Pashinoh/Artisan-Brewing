package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.engine.BrewStation
import com.server.brewing.engine.SensoryCues
import com.server.brewing.state.PackedBlockPos
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockIgniteEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.block.CauldronLevelChangeEvent

/**
 * Handles breaking the cauldron or heat source, plus the idle station bookkeeping.
 *
 * Chunks removed from server memory do not remove sessions; only cancellation, harvest,
 * and plugin disable remove registry entries.
 */
class CauldronProtectionListener(private val plugin: BrewingPlugin) : Listener {

    @EventHandler
    fun onBlockBreak(event: BlockBreakEvent) {
        val broken = event.block
        val position = PackedBlockPos.of(broken)

        // A broken cauldron holds no water any more, so its origin is gone.
        plugin.sessions().clearRainwater(broken.world.uid, position)

        if (plugin.sessions().at(broken.world.uid, position) != null) {
            cancelSession(broken)
        } else {
            for (context in plugin.sessions().all()) {
                if (context.world == broken.world.uid
                    && context.position.x() == position.x()
                    && context.position.y() == position.y() + 1
                    && context.position.z() == position.z()
                ) {
                    val block = plugin.blockOf(context)
                    if (block != null) {
                        cancelSession(block)
                    }
                }
            }
        }

        // The broken block and the cauldron above a broken heat source are gone.
        plugin.sessions().clearIdle(broken.world.uid, position)
        plugin.sessions().clearIdle(
            broken.world.uid,
            PackedBlockPos.of(broken.getRelative(BlockFace.UP))
        )
    }

    @EventHandler
    fun onBlockPlace(event: BlockPlaceEvent) {
        val placed = event.block
        if (BrewStation.heatSourceAt(placed) != null) {
            // A heat source under a water cauldron wakes the station.
            plugin.refreshIdleStation(placed.getRelative(BlockFace.UP))
        }
        if (BrewStation.isWaterCauldron(placed)) {
            plugin.refreshIdleStation(placed)
        }
    }

    @EventHandler
    fun onBlockIgnite(event: BlockIgniteEvent) {
        // The campfire is lit right after this event, so the cauldron above it is
        // registered as idle right away. A cancelled ignition is dropped by the
        // self healing check of the visual task.
        val above = event.block.getRelative(BlockFace.UP)
        if (BrewStation.isWaterCauldron(above)) {
            plugin.sessions().markIdle(above.world.uid, PackedBlockPos.of(above))
        }
    }

    @EventHandler
    fun onCauldronLevelChange(event: CauldronLevelChangeEvent) {
        val block = event.block
        val position = PackedBlockPos.of(block)
        val level = BrewStation.waterLevel(event.newState.blockData)
        val heated = BrewStation.heatSourceOf(block) != null
        val idle = level >= 1 && heated && plugin.sessions().at(block) == null
        trackRainwater(block, position, event, level)
        if (idle) {
            plugin.sessions().markIdle(block.world.uid, position)
            if (event.reason == CauldronLevelChangeEvent.ChangeReason.BUCKET_EMPTY) {
                // Water poured over the fire: the station wakes up.
                block.world.spawnParticle(
                    Particle.SPLASH,
                    block.location.add(0.5, level / 3.0, 0.5),
                    12,
                    SensoryCues.SURFACE_OFFSET_X,
                    SensoryCues.SURFACE_OFFSET_Y,
                    SensoryCues.SURFACE_OFFSET_Z
                )
                block.world.playSound(
                    block.location,
                    Sound.ENTITY_GENERIC_SPLASH,
                    SensoryCues.IDLE_TOUCH_VOLUME,
                    SensoryCues.IDLE_TOUCH_PITCH
                )
            }
            return
        }
        plugin.sessions().clearIdle(block.world.uid, position)
    }

    /**
     * Keeps the rain water mark of a cauldron in step with its water.
     *
     * A cauldron is marked only on a natural fill during a storm while it
     * stands under the open sky: the reason excludes the bucket and the
     * bottle, the storm excludes a fair weather fill, and the height excludes
     * the dripstone, which is the highest block of its own column. The mark
     * ends when the cauldron empties or when it receives water that is not
     * rain water.
     */
    private fun trackRainwater(
        block: Block,
        position: PackedBlockPos,
        event: CauldronLevelChangeEvent,
        level: Int
    ) {
        val reason = event.reason
        if (reason == CauldronLevelChangeEvent.ChangeReason.NATURAL_FILL) {
            if (block.world.hasStorm() &&
                block.world.getHighestBlockYAt(block.location) <= block.y
            ) {
                plugin.sessions().markRainwater(block.world.uid, position)
            } else {
                plugin.sessions().clearRainwater(block.world.uid, position)
            }
            return
        }
        if (reason == CauldronLevelChangeEvent.ChangeReason.BUCKET_FILL ||
            reason == CauldronLevelChangeEvent.ChangeReason.BOTTLE_FILL
        ) {
            // Water that is not rain water arrived.
            plugin.sessions().clearRainwater(block.world.uid, position)
            return
        }
        if (level <= 0) {
            // The cauldron is empty.
            plugin.sessions().clearRainwater(block.world.uid, position)
        }
    }

    private fun cancelSession(block: Block) {
        plugin.sessions().remove(block.world.uid, PackedBlockPos.of(block))
        block.world.spawnParticle(
            Particle.SMOKE,
            block.location.add(0.5, 1.0, 0.5),
            20,
            SensoryCues.PUFF_OFFSET,
            SensoryCues.PUFF_OFFSET,
            SensoryCues.PUFF_OFFSET
        )
        block.world.playSound(block.location, Sound.BLOCK_FIRE_EXTINGUISH, 1.0f, 1.0f)
        plugin.refreshIdleStation(block)
    }
}

package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.engine.BrewStation
import com.server.brewing.state.BlockKey
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.CauldronLevelChangeEvent
import org.bukkit.event.block.CauldronLevelChangeEvent.ChangeReason

/**
 * Handles breaking the cauldron or heat source, plus feedback when cauldron is filled.
 *
 * Chunks removed from server memory do not remove sessions; only cancellation, harvest,
 * and plugin disable remove registry entries.
 */
class CauldronProtectionListener(private val plugin: BrewingPlugin) : Listener {

    @EventHandler
    fun onBlockBreak(event: BlockBreakEvent) {
        val broken = event.block
        val key = BlockKey.of(broken)

        if (plugin.sessions().at(key) != null) {
            cancelSession(broken)
            return
        }

        for (context in plugin.sessions().all()) {
            val cauldron = context.key
            if (cauldron.world == key.world
                && cauldron.x == key.x
                && cauldron.y == key.y + 1
                && cauldron.z == key.z
            ) {
                val block = plugin.blockOf(context)
                if (block != null) {
                    cancelSession(block)
                }
            }
        }
    }

    @EventHandler
    fun onCauldronLevelChange(event: CauldronLevelChangeEvent) {
        if (event.reason != ChangeReason.BUCKET_FILL) {
            return
        }
        val player = event.entity as? Player ?: return
        val block = event.block
        val heat = BrewStation.heatSourceOf(block) ?: return
        if (BrewStation.waterLevel(event.newState.blockData) < 1) {
            return
        }
        plugin.messages().send(player, "station-active", Placeholder.unparsed("heat", heat.name))
    }

    private fun cancelSession(block: Block) {
        plugin.sessions().remove(BlockKey.of(block))
        block.world.spawnParticle(
            Particle.SMOKE,
            block.location.add(0.5, 1.0, 0.5),
            20,
            0.3,
            0.3,
            0.3,
            0
        )
        block.world.playSound(block.location, Sound.BLOCK_FIRE_EXTINGUISH, 1.0f, 1.0f)
    }
}

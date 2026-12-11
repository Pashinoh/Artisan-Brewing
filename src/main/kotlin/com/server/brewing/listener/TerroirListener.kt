package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.engine.BrewStation
import com.server.brewing.engine.SensoryCues
import com.server.brewing.event.BrewLockedEvent
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener

/**
 * Answers the lock of a recipe with the traits around the cauldron.
 *
 * Every trait has a particle of its own, so the lock shows the player what
 * the world contributed to the brew. A brew without a trait stays quiet.
 */
class TerroirListener(private val plugin: BrewingPlugin) : Listener {

    @EventHandler
    fun onBrewLocked(event: BrewLockedEvent) {
        val bursts = SensoryCues.terroirBurst(event.traits)
        if (bursts.isEmpty()) {
            return
        }
        val block = plugin.blockAt(event.world, event.position) ?: return
        val surface = BrewStation.surfaceLocation(block)
        for (burst in bursts) {
            block.world.spawnParticle(
                burst.trait.particle,
                surface,
                burst.count,
                SensoryCues.TERROIR_SPREAD,
                SensoryCues.TERROIR_SPREAD,
                SensoryCues.TERROIR_SPREAD
            )
        }
    }
}

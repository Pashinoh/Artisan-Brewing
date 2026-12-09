package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.api.BrewSippedEvent
import com.server.brewing.config.PortionState
import com.server.brewing.engine.SensoryCues
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerItemConsumeEvent
import org.bukkit.inventory.ItemStack

/**
 * Answers a consumed sip.
 *
 * The consumed item is replaced by the same drink with one sip fewer, and the
 * last sip of a custom vessel leaves the empty vessel instead of a plain
 * glass bottle, so a vessel is never lost to vanilla.
 */
class SipConsumeListener(private val plugin: BrewingPlugin) : Listener {

    @EventHandler
    fun onConsume(event: PlayerItemConsumeEvent) {
        val player = event.player
        val item = event.item
        val payload = plugin.beverages().payloadOf(item) ?: return
        val portion = plugin.beverages().portionOf(item, plugin.vessels().capacities())
        if (portion == null) {
            return
        }
        if (portion.isWater) {
            drinkWater(player, event, portion)
            return
        }
        if (payload.recipeId == null || portion.sipsLeft <= 0) {
            // An empty vessel is not a drink, so it is refused instead of drunk.
            event.isCancelled = true
            player.playSound(
                player.location,
                Sound.BLOCK_GLASS_HIT,
                SensoryCues.GLASS_TAP_VOLUME,
                SensoryCues.GLASS_TAP_PITCH
            )
            plugin.messages().actionBar(player, "feedback.vessel-empty")
            plugin.visualTask().holdHud(player)
            return
        }
        val vessel = plugin.vessels().byId(portion.vesselId)
        val recipe = plugin.recipes().byId(payload.recipeId)
        val tier = payload.qualityTier()

        val replacement = if (portion.sipsLeft > 1) {
            // The drink is built again, so the item never keeps the state of
            // the one it replaces.
            plugin.beverages().createDrink(
                payload,
                tier,
                portion.copy(sipsLeft = portion.sipsLeft - 1),
                recipe,
                vessel
            )
        } else if (vessel != null) {
            // The last sip leaves the empty vessel behind.
            plugin.vessels().createEmptyVessel(vessel)
        } else {
            ItemStack(Material.GLASS_BOTTLE)
        }
        event.setReplacement(replacement)

        val view = plugin.brewData(item)
        if (view != null) {
            plugin.server.pluginManager.callEvent(BrewSippedEvent(view, event.player))
        }
    }

    /**
     * Drinks a vessel of clean water.
     *
     * The water puts a fire out and grants no effect at all. The vessel loses
     * one pip, and the last pip leaves the empty vessel behind.
     */
    private fun drinkWater(
        player: Player,
        event: PlayerItemConsumeEvent,
        portion: PortionState
    ) {
        if (portion.sipsLeft <= 0) {
            event.isCancelled = true
            player.playSound(
                player.location,
                Sound.BLOCK_GLASS_HIT,
                SensoryCues.GLASS_TAP_VOLUME,
                SensoryCues.GLASS_TAP_PITCH
            )
            plugin.messages().actionBar(player, "feedback.vessel-empty")
            plugin.visualTask().holdHud(player)
            return
        }
        val vessel = plugin.vessels().byId(portion.vesselId) ?: return
        val left = portion.sipsLeft - 1
        val replacement = if (left <= 0) {
            plugin.vessels().createEmptyVessel(vessel)
        } else {
            plugin.beverages().createWaterVessel(vessel, left)
        }
        event.setReplacement(replacement)
        if (player.fireTicks > 0) {
            player.setFireTicks(0)
        }
    }
}

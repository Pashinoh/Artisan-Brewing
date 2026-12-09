package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.api.BrewSippedEvent
import org.bukkit.Material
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
        val item = event.item
        val payload = plugin.beverages().payloadOf(item) ?: return
        if (payload.recipeId == null) {
            // An empty vessel carries a payload but no brew.
            return
        }
        val portion = plugin.beverages().portionOf(item, plugin.vessels().ids()) ?: return
        val vessel = plugin.vessels().byId(portion.vesselId)
        val recipe = plugin.recipes().byId(payload.recipeId)
        val tier = payload.qualityTier()

        val replacement = if (portion.sipsLeft > 1) {
            plugin.beverages().createDrink(
                payload,
                tier,
                portion.copy(sipsLeft = portion.sipsLeft - 1),
                recipe,
                vessel
            )
        } else if (vessel != null) {
            plugin.beverages().createVessel(vessel)
        } else {
            ItemStack(Material.GLASS_BOTTLE)
        }
        event.setReplacement(replacement)

        val view = plugin.brewData(item)
        if (view != null) {
            plugin.server.pluginManager.callEvent(BrewSippedEvent(view, event.player))
        }
    }
}

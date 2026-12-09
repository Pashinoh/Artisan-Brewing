package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.SensoryCues
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.ItemFrame
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.inventory.EquipmentSlot

/**
 * Lets a player smell a brew that hangs in an item frame.
 *
 * The answer is diegetic: two subtle wisps in the tint of the recipe, a quiet
 * inhale, and a qualitative hint on the Action Bar. A sneaking player keeps
 * the vanilla frame behavior, so placing and rotating a frame still works.
 */
class AromaInspectListener(private val plugin: BrewingPlugin) : Listener {

    @EventHandler(ignoreCancelled = true)
    fun onInteractEntity(event: PlayerInteractEntityEvent) {
        // Paper fires this event and its PlayerInteractAtEntityEvent variant for
        // one click, and the off hand fires an event of its own. Only the main
        // hand answer runs, so one click never smells twice.
        if (event is PlayerInteractAtEntityEvent || event.hand != EquipmentSlot.HAND) {
            return
        }
        val player = event.player
        if (player.isSneaking) {
            return
        }
        val frame = event.rightClicked as? ItemFrame ?: return
        val item = frame.item
        if (item.type == Material.AIR) {
            return
        }
        val payload = plugin.beverages().payloadOf(item) ?: return
        val recipeId = payload.recipeId ?: return
        val recipe = plugin.recipes().byId(recipeId) ?: return
        val tier = payload.qualityTier() ?: return
        val heat = HeatSource.entries.firstOrNull { it.name == payload.heatSource } ?: return

        event.isCancelled = true
        val location = frame.location
        frame.world.spawnParticle(
            Particle.EFFECT,
            location,
            SensoryCues.AROMA_WISP_COUNT,
            SensoryCues.AROMA_OFFSET,
            SensoryCues.AROMA_OFFSET,
            SensoryCues.AROMA_OFFSET,
            recipe.spell
        )
        player.playSound(
            location,
            Sound.ENTITY_PLAYER_BREATH,
            SensoryCues.AROMA_VOLUME,
            SensoryCues.AROMA_PITCH
        )
        plugin.messages().actionBar(
            player,
            "aroma.hint",
            Placeholder.component("recipe", plugin.messages().render(recipe.displayName)),
            Placeholder.unparsed("tier", tier.displayName),
            Placeholder.unparsed("heat", heat.displayName)
        )
        plugin.visualTask().holdHud(player)
    }
}

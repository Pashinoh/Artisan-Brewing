package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.BrewPayload
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.SensoryCues
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Color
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

        // The frame never turns: the click is answered, not passed on.
        event.isCancelled = true

        val recipe = plugin.recipes().byId(recipeId)
        val color = recipe?.color ?: Color.WHITE
        val location = frame.location.add(frame.facing.direction.multiply(SensoryCues.AROMA_OFFSET))
        frame.world.spawnParticle(
            Particle.EFFECT,
            location,
            SensoryCues.AROMA_WISP_COUNT,
            0.0,
            0.0,
            0.0,
            Particle.Spell(color, 1.0f)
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
            Placeholder.component(
                "recipe",
                recipe?.displayName?.let { plugin.messages().render(it) }
                    ?: Component.text(recipeId)
            ),
            Placeholder.unparsed("tier", tierNameOf(payload)),
            Placeholder.unparsed("heat", heatNameOf(payload))
        )
        plugin.visualTask().holdHud(player)
    }

    /**
     * The tier of a payload as a word, or a plain word when the tier is gone.
     */
    private fun tierNameOf(payload: BrewPayload): String =
        payload.qualityTier()?.displayName ?: payload.quality ?: "Unknown"

    /**
     * The heat source of a payload as a word, or a plain word when it is gone.
     */
    private fun heatNameOf(payload: BrewPayload): String =
        HeatSource.entries.firstOrNull { it.name == payload.heatSource }?.displayName
            ?: payload.heatSource
            ?: "Unknown"
}

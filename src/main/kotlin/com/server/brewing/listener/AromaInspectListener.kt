package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.BrewPayload
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.SensoryCues
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent.ItemFrameChangeAction
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.ItemFrame
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.inventory.EquipmentSlot
import java.util.UUID

/**
 * Lets a player smell a brew that hangs in an item frame.
 *
 * The answer is diegetic: subtle wisps in the tint of the recipe, an inhale,
 * and a qualitative hint on the Action Bar. A sneaking player keeps the
 * vanilla frame behavior, so placing and rotating a frame still works.
 */
class AromaInspectListener(private val plugin: BrewingPlugin) : Listener {

    /**
     * The last answer of every player, so a rapid click never floods the
     * screen with wisps and never repeats the inhale.
     */
    private val lastAnswerNanos = Long2LongOpenHashMap()

    /**
     * The frame never turns while it shows a brew.
     *
     * A rotation would turn the aroma to the wall, so the click that would
     * turn the frame is refused. A sneaking player keeps the vanilla behavior.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun onFrameChange(event: PlayerItemFrameChangeEvent) {
        if (event.action != ItemFrameChangeAction.ROTATE) {
            return
        }
        if (event.player.isSneaking) {
            return
        }
        val payload = plugin.beverages().payloadOf(event.itemFrame.item) ?: return
        if (payload.recipeId == null) {
            return
        }
        event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun onInteractEntity(event: PlayerInteractEntityEvent) {
        val player = event.player
        val frame = event.rightClicked as? ItemFrame ?: return
        val item = frame.item
        if (item.type == Material.AIR) {
            return
        }
        val payload = plugin.beverages().payloadOf(item) ?: return
        val recipeId = payload.recipeId ?: return
        if (player.isSneaking) {
            return
        }

        // The frame never turns: the click is answered, not passed on.
        event.isCancelled = true

        // Paper fires this event and its PlayerInteractAtEntityEvent variant
        // for one click, and the off hand fires an event of its own. Only the
        // main hand of the click shows the aroma, so one click never smells
        // twice.
        if (event is PlayerInteractAtEntityEvent || event.hand != EquipmentSlot.HAND) {
            return
        }

        // The frame stays locked in any case, but a rapid click does not
        // repeat the wisps and the inhale.
        if (!mayAnswer(player)) {
            return
        }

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
        // The hint owns the Action Bar for a moment, so the status of a
        // brewing station cannot overwrite it on the next tick.
        plugin.visualTask().holdHud(player)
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
    }

    /**
     * True when the player may be answered again.
     *
     * The answer of a player is held back for a moment, so a rapid click never
     * floods the screen with wisps and never repeats the inhale.
     */
    private fun mayAnswer(player: Player): Boolean {
        val now = System.nanoTime()
        val key = keyFor(player.uniqueId)
        if (lastAnswerNanos.containsKey(key)) {
            val last = lastAnswerNanos.get(key)
            if (now - last < SensoryCues.AROMA_COOLDOWN_NANOS) {
                return false
            }
        }
        lastAnswerNanos.put(key, now)
        return true
    }

    /**
     * Compact key of a player id, so the cooldown keeps no [UUID] alive.
     */
    private fun keyFor(uuid: UUID): Long = uuid.mostSignificantBits xor uuid.leastSignificantBits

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

package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.BrewPayload
import com.server.brewing.config.Recipe
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.SensoryCues
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent.ItemFrameChangeAction
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap
import it.unimi.dsi.fastutil.longs.LongArrayList
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Color
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import java.util.UUID

/**
 * Lets a player smell a brew that hangs in an item frame.
 *
 * The inspection lives in the frame change event alone: the rotation of a
 * frame that shows a brew is refused, and the click is answered with the
 * motes of the recipe, an inhale, and a qualitative hint on the Action Bar.
 * A sneaking player keeps the vanilla frame behavior, so placing and rotating
 * a frame still works.
 */
class AromaInspectListener(private val plugin: BrewingPlugin) : Listener {

    /**
     * The last answer of every player, so a rapid click never floods the
     * screen with motes and never repeats the inhale.
     */
    private val lastAnswerNanos = Long2LongOpenHashMap()

    // Reused by every sweep, so the cleanup never boxes a key.
    private val expired = LongArrayList()

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun onItemFrameChange(event: PlayerItemFrameChangeEvent) {
        if (event.action != ItemFrameChangeAction.ROTATE) {
            return
        }
        if (event.player.isSneaking) {
            return
        }
        val payload = plugin.beverages().payloadOf(event.itemStack) ?: return
        val recipeId = payload.recipeId ?: return

        // The frame never turns while it shows a brew.
        event.isCancelled = true

        val now = System.nanoTime()
        if (!mayAnswer(event.player, now)) {
            // The click is still refused, but the answer is already on screen.
            return
        }

        val player = event.player
        val frame = event.itemFrame
        val recipe = recipeOf(recipeId)
        val displayName = recipe?.displayName ?: humanName(recipeId)
        val color = recipe?.color ?: FALLBACK_COLOR
        val location = frame.location.clone().add(frame.facing.direction.multiply(SensoryCues.AROMA_OFFSET))

        frame.world.spawnParticle(
            Particle.DUST,
            location,
            SensoryCues.AROMA_DUST_COUNT,
            SensoryCues.AROMA_SPREAD,
            SensoryCues.AROMA_SPREAD,
            SensoryCues.AROMA_SPREAD,
            Particle.DustOptions(color, SensoryCues.AROMA_DUST_SIZE)
        )
        frame.world.spawnParticle(
            Particle.EFFECT,
            location,
            SensoryCues.AROMA_WISP_COUNT,
            SensoryCues.AROMA_SPREAD,
            SensoryCues.AROMA_SPREAD,
            SensoryCues.AROMA_SPREAD,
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
            Placeholder.component("recipe", plugin.messages().render(displayName)),
            Placeholder.unparsed("tier", tierNameOf(payload)),
            Placeholder.unparsed("heat", heatNameOf(payload))
        )
    }

    /**
     * True when the player may be answered again.
     *
     * The answer of a player is held back for a moment, so a rapid click never
     * floods the screen with motes and never repeats the inhale.
     */
    private fun mayAnswer(player: Player, now: Long): Boolean {
        val key = keyFor(player.uniqueId)
        if (lastAnswerNanos.containsKey(key)) {
            val last = lastAnswerNanos.get(key)
            if (now - last < SensoryCues.AROMA_COOLDOWN_NANOS) {
                return false
            }
        }
        lastAnswerNanos.put(key, now)
        sweep(now)
        return true
    }

    /**
     * Drops the answers that fell out of the cooldown window.
     *
     * The sweep only runs when more players answered than the map should
     * carry, so it never costs anything in the common case.
     */
    private fun sweep(now: Long) {
        if (lastAnswerNanos.size <= MAX_TRACKED_PLAYERS) {
            return
        }
        expired.clear()
        val keys = lastAnswerNanos.keys.longIterator()
        while (keys.hasNext()) {
            val key = keys.nextLong()
            if (now - lastAnswerNanos.get(key) >= SensoryCues.AROMA_COOLDOWN_NANOS) {
                expired.add(key)
            }
        }
        for (index in 0 until expired.size) {
            lastAnswerNanos.remove(expired.getLong(index))
        }
    }

    /**
     * The recipe of a brew, looked up without regard to case.
     */
    private fun recipeOf(recipeId: String): Recipe? {
        val direct = plugin.recipes().byId(recipeId)
        if (direct != null) {
            return direct
        }
        return plugin.recipes().all().firstOrNull { it.id.equals(recipeId, ignoreCase = true) }
    }

    /**
     * The name of a recipe that the registry does not know, spelled out for
     * the player.
     */
    private fun humanName(recipeId: String): String =
        recipeId.split('_', '-', ' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }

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

    /**
     * Compact key of a player id, so the cooldown keeps no [UUID] alive.
     */
    private fun keyFor(uuid: UUID): Long = uuid.mostSignificantBits xor uuid.leastSignificantBits

    private companion object {
        /** Warm amber, used when the registry does not know the recipe. */
        private val FALLBACK_COLOR = Color.fromRGB(0xD9, 0x82, 0x2B)

        /** How many players the cooldown map carries before it is swept. */
        private const val MAX_TRACKED_PLAYERS = 64
    }
}

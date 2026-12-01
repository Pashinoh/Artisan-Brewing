package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.RecipeRegistry
import com.server.brewing.engine.BrewStation
import com.server.brewing.engine.ExtractionEngine
import com.server.brewing.state.BlockKey
import com.server.brewing.state.BrewContext
import com.server.brewing.state.BrewState
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack

/**
 * Handles all player interactions on a cauldron that becomes a brewing station.
 *
 * Vanilla interactions are always cancelled; the plugin routes actions to brewing.
 */
class CauldronInteractListener(private val plugin: BrewingPlugin) : Listener {

    @EventHandler
    fun onInteract(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_BLOCK || event.hand != EquipmentSlot.HAND) {
            return
        }
        val block = event.clickedBlock ?: return
        if (!BrewStation.isWaterCauldron(block)) {
            return
        }
        val heat = BrewStation.heatSourceOf(block) ?: return
        event.isCancelled = true

        val player = event.player
        val item = event.item ?: return
        when (item.type) {
            Material.GLASS_BOTTLE -> harvest(player, block)
            Material.BUCKET -> cancelSession(block, player)
            else -> addIngredient(player, block, item)
        }
    }

    private fun addIngredient(player: Player, block: Block, item: ItemStack) {
        val material = item.type
        var existing = plugin.sessions().at(block)
        if (existing == null) {
            if (plugin.recipes().evaluate(emptyList(), material).match != RecipeRegistry.Match.ACCEPTED) {
                plugin.messages().send(
                    player,
                    "ingredient-rejected",
                    Placeholder.unparsed("ingredient", material.name)
                )
                return
            }
            if (!plugin.sessions().hasCapacity(block)) {
                plugin.messages().send(
                    player,
                    "cauldron-limit",
                    Placeholder.unparsed("limit", plugin.sessions().maxPerChunk().toString())
                )
                return
            }
            val created = BrewContext(BlockKey.of(block))
            created.setStarter(player.uniqueId, player.name)
            plugin.sessions().register(created)
            existing = created
        }

        val context = existing
        val collected = context.ingredients().toMutableList()
        val result = if (context.state() == BrewState.INFUSING) {
            plugin.recipes().evaluate(collected, material)
        } else {
            RecipeRegistry.MatchResult(RecipeRegistry.Match.MISMATCH, null)
        }

        consumeOne(player)
        if (result.match == RecipeRegistry.Match.COMPLETE) {
            val recipe = result.recipe!!
            context.addIngredient(material)
            context.lock(recipe, BrewStation.heatSourceOf(block)!!)
            player.playSound(
                block.location,
                Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT,
                1.0f,
                1.0f
            )
            plugin.messages().send(
                player,
                "recipe-locked",
                Placeholder.unparsed("recipe", recipe.displayName)
            )
            return
        }
        if (result.match == RecipeRegistry.Match.ACCEPTED) {
            context.addIngredient(material)
            player.playSound(
                block.location,
                Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT,
                1.0f,
                1.0f
            )
            plugin.messages().send(
                player,
                "ingredient-accepted",
                Placeholder.unparsed("ingredient", material.name)
            )
            return
        }
        context.ruin()
        ruinedFeedback(player, block)
    }

    private fun harvest(player: Player, block: Block) {
        val context = plugin.sessions().at(block) ?: run {
            plugin.messages().send(player, "no-session")
            return
        }
        if (context.state() == BrewState.INFUSING) {
            plugin.messages().send(player, "harvest-rejected")
            return
        }

        val recipe = context.recipe()
        val heat = context.heatSource()
        val beverage = if (recipe == null || heat == null) {
            plugin.beverages().createRuined(player)
        } else {
            val effective = ExtractionEngine.effectiveElapsedSeconds(
                context.elapsedNanos(),
                plugin.pluginConfig().multiplier(heat)
            )
            val tier = ExtractionEngine.tier(
                effective,
                recipe.idealTimeSeconds,
                recipe.windowTimeSeconds,
                context.state() == BrewState.RUINED
            )
            val score = ExtractionEngine.score(effective, recipe.idealTimeSeconds)
            plugin.beverages().create(recipe, tier, score, player, heat)
        }

        consumeOne(player)
        player.inventory.addItem(beverage)
        block.type = Material.CAULDRON
        plugin.sessions().remove(BlockKey.of(block))
        context.harvest()
        plugin.messages().send(player, "harvest-done")
    }

    private fun cancelSession(block: Block, player: Player) {
        val context = plugin.sessions().remove(BlockKey.of(block)) ?: return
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
        plugin.messages().send(player, "session-cancelled")
    }

    private fun ruinedFeedback(player: Player, block: Block) {
        block.world.spawnParticle(
            Particle.LARGE_SMOKE,
            block.location.add(0.5, 1.0, 0.5),
            10,
            0.3,
            0.3,
            0.3,
            0
        )
        plugin.messages().send(player, "session-ruined")
    }

    private fun consumeOne(player: Player) {
        val hand = player.inventory.itemInMainHand
        if (hand.amount <= 1) {
            player.inventory.setItemInMainHand(null)
        } else {
            hand.amount = hand.amount - 1
        }
    }
}

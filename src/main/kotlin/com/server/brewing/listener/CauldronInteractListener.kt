package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.RecipeRegistry
import com.server.brewing.engine.BrewStation
import com.server.brewing.engine.ExtractionEngine
import com.server.brewing.engine.QualityTier
import com.server.brewing.event.BrewHarvestedEvent
import com.server.brewing.event.BrewLockedEvent
import com.server.brewing.event.BrewRuinedEvent
import com.server.brewing.state.BrewContext
import com.server.brewing.state.BrewState
import com.server.brewing.state.PackedBlockPos
import java.util.Locale
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.block.data.Levelled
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
        val item = event.item
        if (item == null || item.type == Material.AIR) {
            aromaCheck(player, block)
            return
        }
        when (item.type) {
            Material.GLASS_BOTTLE -> harvest(player, block)
            Material.BUCKET -> cancelSession(block, player)
            Material.WATER_BUCKET -> refillBlocked(player)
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
            val created = BrewContext(block.world.uid, PackedBlockPos.of(block))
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
            plugin.messages().actionBar(
                player,
                "recipe-locked",
                Placeholder.unparsed("recipe", recipe.displayName)
            )
            plugin.server.pluginManager.callEvent(
                BrewLockedEvent(context.world, context.position, recipe.id)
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
            plugin.messages().actionBar(
                player,
                "ingredient-accepted",
                Placeholder.unparsed("ingredient", material.name)
            )
            return
        }
        context.ruin()
        plugin.server.pluginManager.callEvent(
            BrewRuinedEvent(context.world, context.position, context.recipe()?.id)
        )
        ruinedFeedback(player, block)
    }

    /**
     * Reports the matching recipes and whether the off-hand item can continue the
     * ingredient list. Nothing about the session changes.
     */
    private fun aromaCheck(player: Player, block: Block) {
        val context = plugin.sessions().at(block)
        if (context == null || context.state() != BrewState.INFUSING) {
            plugin.messages().actionBar(player, "aroma-check-idle")
            return
        }
        val collected = context.ingredients()
        val candidates = plugin.recipes().candidatesFor(collected)
        val offHand = player.inventory.itemInOffHand.type
        val usable = offHand != Material.AIR && candidates.any { recipe ->
            recipe.ingredients.size > collected.size &&
                recipe.ingredients[collected.size] == offHand
        }
        plugin.messages().actionBar(
            player,
            if (usable) "aroma-check-match" else "aroma-check-mismatch",
            Placeholder.unparsed("count", candidates.size.toString())
        )
    }

    private fun refillBlocked(player: Player) {
        plugin.messages().actionBar(player, "refill-blocked")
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
        var tier = QualityTier.BURNT
        var score = 0
        var highPrecision = false
        var durationMultiplier = 1.0
        if (recipe != null && heat != null) {
            val config = plugin.pluginConfig()
            val effective = ExtractionEngine.effectiveElapsedSeconds(
                context.elapsedNanos(),
                config.multiplier(heat)
            )
            val window = recipe.windowTimeSeconds * config.windowMultiplier(heat)
            tier = ExtractionEngine.tier(
                effective,
                recipe.idealTimeSeconds,
                window,
                context.state() == BrewState.RUINED,
                config.minSteepRatio
            )
            if (tier == QualityTier.RAW) {
                val steepRemaining =
                    maxOf(0.0, recipe.idealTimeSeconds * config.minSteepRatio - effective)
                plugin.messages().actionBar(
                    player,
                    "harvest-too-early",
                    Placeholder.unparsed("remaining", String.format(Locale.ROOT, "%.0f", steepRemaining))
                )
                return
            }
            score = ExtractionEngine.score(effective, recipe.idealTimeSeconds)
            highPrecision = tier == QualityTier.ARTISAN && score >= config.highPrecisionThreshold
            if (highPrecision) {
                durationMultiplier = config.highPrecisionDurationMultiplier
            }
        }

        val batchIndex = context.nextBatchIndex()
        val beverage = if (recipe == null || heat == null) {
            plugin.beverages().createRuined(player, batchIndex)
        } else {
            plugin.beverages().create(
                recipe,
                tier,
                score,
                player,
                heat,
                batchIndex,
                highPrecision,
                durationMultiplier
            )
        }

        consumeOne(player)
        player.inventory.addItem(beverage)
        context.recordHarvest()
        if (drainOneWaterLevel(block)) {
            plugin.sessions().remove(context.world, context.position)
            context.harvest()
        }
        plugin.server.pluginManager.callEvent(
            BrewHarvestedEvent(
                context.world,
                context.position,
                recipe?.id,
                tier,
                score,
                player.uniqueId,
                player.name,
                batchIndex
            )
        )
        plugin.messages().send(player, "harvest-done")
    }

    /**
     * Removes one water level from the cauldron.
     *
     * @return true when the cauldron ran empty and the session has to be closed
     */
    private fun drainOneWaterLevel(block: Block): Boolean {
        val data = block.blockData
        if (data !is Levelled) {
            block.type = Material.CAULDRON
            return true
        }
        if (BrewStation.waterLevel(data) <= 1) {
            block.type = Material.CAULDRON
            return true
        }
        data.level = BrewStation.waterLevel(data) - 1
        block.blockData = data
        return false
    }

    private fun cancelSession(block: Block, player: Player) {
        plugin.sessions().remove(block.world.uid, PackedBlockPos.of(block)) ?: return
        block.type = Material.CAULDRON
        block.world.spawnParticle(
            Particle.SMOKE,
            block.location.add(0.5, 1.0, 0.5),
            20,
            0.3,
            0.3,
            0.3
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
            0.3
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

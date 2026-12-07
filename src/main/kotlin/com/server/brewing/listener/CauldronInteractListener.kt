package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.Recipe
import com.server.brewing.config.RecipeRegistry
import com.server.brewing.engine.BrewStation
import com.server.brewing.engine.ExtractionEngine
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.QualityTier
import com.server.brewing.engine.SensoryCues
import com.server.brewing.event.BrewHarvestedEvent
import com.server.brewing.event.BrewLockedEvent
import com.server.brewing.event.BrewRuinedEvent
import com.server.brewing.state.BrewContext
import com.server.brewing.state.BrewState
import com.server.brewing.state.PackedBlockPos
import java.util.Locale
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Particle.DustOptions
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Levelled
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.PotionMeta
import org.bukkit.potion.PotionType

/**
 * Handles all player interactions on a cauldron that becomes a brewing station.
 *
 * Vanilla interactions are always cancelled; the plugin routes actions to brewing.
 */
class CauldronInteractListener(private val plugin: BrewingPlugin) : Listener {

    @EventHandler
    fun onInteract(event: PlayerInteractEvent) {
        val block = event.clickedBlock ?: return
        if (!BrewStation.isWaterCauldron(block)) {
            return
        }
        val player = event.player

        if (event.hand == EquipmentSlot.OFF_HAND) {
            // The off hand never feeds the machine. Cancelling it keeps vanilla
            // from scooping or refilling with the off hand item.
            if (BrewStation.isValidStation(block)) {
                event.isCancelled = true
            }
            return
        }
        if (event.action != Action.RIGHT_CLICK_BLOCK) {
            return
        }

        // Only the main hand feeds the machine. The off hand is used for the
        // resonance check and is never consumed.
        val held = player.inventory.itemInMainHand
        val material = held.type

        if (material == Material.AIR) {
            // An empty hand inspects, stirs, or resonates with the station.
            event.isCancelled = true
            inspect(player, block)
            return
        }

        if (!BrewStation.isValidStation(block)) {
            return
        }
        event.isCancelled = true

        if (player.isSneaking && !isBrewingAction(material)) {
            // Builders place blocks around a station without disturbing the brew.
            return
        }

        when {
            material == Material.GLASS_BOTTLE -> harvest(player, block)
            material == Material.BUCKET -> cancelSession(block, player)
            material == Material.WATER_BUCKET -> refillBlocked(player)
            material == Material.POTION && isWaterPotion(held) && !plugin.recipes().isIngredient(material) ->
                refillBlocked(player)
            else -> addIngredient(player, block, material)
        }
    }

    /**
     * Inspects the station with an empty hand. What happens depends on the state
     * of the session: an idle station is checked, an infusing one resonates with
     * the off hand, a brewing one is stirred, and a ruined one is cleared.
     */
    private fun inspect(player: Player, block: Block) {
        val context = plugin.sessions().at(block)
        when {
            context == null -> idleInspect(player, block)
            context.state() == BrewState.INFUSING -> resonance(player, block, context)
            context.state() == BrewState.BREWING -> stir(player, block, context)
            context.state() == BrewState.RUINED -> ruinedReminder(player, block)
            else -> idleInspect(player, block)
        }
    }

    /**
     * A station without a session: the water is warm and ready, or the heat
     * source below is missing.
     */
    private fun idleInspect(player: Player, block: Block) {
        if (BrewStation.heatSourceOf(block) == null) {
            val below = block.getRelative(BlockFace.DOWN)
            val key = if (HeatSource.byMaterial(below.type) != null) {
                "station-unheated"
            } else {
                "station-no-heat"
            }
            feedback(player, key)
            return
        }
        block.world.spawnParticle(
            Particle.SPLASH,
            BrewStation.surfaceLocation(block),
            12,
            0.25,
            0.1,
            0.25
        )
        player.playSound(block.location, Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_INSIDE, 0.4f, 1.0f)
        feedback(player, "station-ready")
    }

    /**
     * Off hand resonance of an infusing brew. The off hand item is only tested,
     * never consumed, and the session is never changed.
     */
    private fun resonance(player: Player, block: Block, context: BrewContext) {
        val offHand = player.inventory.itemInOffHand
        if (offHand.type == Material.AIR) {
            val count = plugin.recipes().candidatesFor(context.ingredients()).size
            feedback(player, "aroma-check-candidates", Placeholder.unparsed("count", count.toString()))
            return
        }
        val surface = BrewStation.surfaceLocation(block)
        if (plugin.recipes().isValidPrefix(context.ingredients() + offHand.type)) {
            block.world.spawnParticle(Particle.WAX_ON, surface, 10, 0.25, 0.15, 0.25)
            block.world.spawnParticle(Particle.HAPPY_VILLAGER, surface, 4, 0.2, 0.1, 0.2)
            player.playSound(
                block.location,
                Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT,
                0.5f,
                1.5f
            )
            feedback(player, "aroma-check-match")
        } else {
            block.world.spawnParticle(Particle.SMOKE, surface, 8, 0.2, 0.15, 0.2)
            player.playSound(block.location, Sound.BLOCK_FIRE_EXTINGUISH, 0.3f, 1.6f)
            feedback(player, "aroma-check-mismatch")
        }
    }

    /**
     * Tactile stir of a brewing brew: the liquid turns and the progress bar shows
     * how far the brew has come.
     */
    private fun stir(player: Player, block: Block, context: BrewContext) {
        val recipe = context.recipe() ?: return
        val heat = context.heatSource() ?: return
        val config = plugin.pluginConfig()
        val effective = ExtractionEngine.effectiveElapsedSeconds(
            context.elapsedNanos(),
            config.multiplier(heat)
        )
        val window = recipe.windowTimeSeconds * config.windowMultiplier(heat)
        val tier = ExtractionEngine.tier(
            effective,
            recipe.idealTimeSeconds,
            window,
            false,
            config.minSteepRatio
        )
        val color = SensoryCues.surfaceColor(tier, recipe.color, emptyList())
        val surface = BrewStation.surfaceLocation(block)
        block.world.spawnParticle(
            Particle.DUST,
            surface,
            12,
            0.3,
            0.05,
            0.3,
            DustOptions(color, Recipe.DUST_SIZE)
        )
        block.world.spawnParticle(Particle.ENTITY_EFFECT, surface, 6, 0.2, 0.1, 0.2, color)
        player.playSound(block.location, Sound.ENTITY_GENERIC_SWIM, 0.3f, 1.0f)
        feedback(player, "stir-feedback", Placeholder.unparsed("bar", SensoryCues.progressBar(tier)))
    }

    /**
     * Reminds the player how to get rid of a ruined batch.
     */
    private fun ruinedReminder(player: Player, block: Block) {
        block.world.spawnParticle(
            Particle.SMOKE,
            BrewStation.surfaceLocation(block),
            10,
            0.25,
            0.15,
            0.25
        )
        feedback(player, "ruined-clear-hint")
    }

    /**
     * Adds an ingredient to the session on the cauldron.
     *
     * Items outside the global ingredient pool are foreign to the machine: they
     * are rejected without being consumed and never ruin a running session.
     */
    private fun addIngredient(player: Player, block: Block, material: Material) {
        if (!plugin.recipes().isIngredient(material)) {
            feedback(
                player,
                "ingredient-rejected",
                Placeholder.unparsed("ingredient", material.name)
            )
            return
        }

        val context = plugin.sessions().at(block)
        if (context == null) {
            val opening = plugin.recipes().evaluate(emptyList(), material)
            if (opening.match != RecipeRegistry.Match.ACCEPTED) {
                feedback(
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
            insert(player, block, created, material, opening)
            return
        }

        if (!context.acceptsInput(System.nanoTime(), INPUT_DEBOUNCE_NANOS)) {
            // A mouse bounce must not ruin a freshly locked batch.
            return
        }
        val result = if (context.state() == BrewState.INFUSING) {
            plugin.recipes().evaluate(context.ingredients(), material)
        } else {
            RecipeRegistry.MatchResult(RecipeRegistry.Match.MISMATCH, null)
        }
        insert(player, block, context, material, result)
    }

    /**
     * Consumes the ingredient and applies the match result to the session.
     */
    private fun insert(
        player: Player,
        block: Block,
        context: BrewContext,
        material: Material,
        result: RecipeRegistry.MatchResult
    ) {
        consumeOne(player)
        giveRemainder(player, material)
        if (result.match == RecipeRegistry.Match.COMPLETE) {
            val recipe = result.recipe!!
            context.addIngredient(material)
            context.lock(recipe, BrewStation.heatSourceOf(block)!!)
            context.markInput(System.nanoTime())
            player.playSound(
                block.location,
                Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT,
                1.0f,
                1.0f
            )
            feedback(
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
            context.markInput(System.nanoTime())
            player.playSound(
                block.location,
                Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT,
                1.0f,
                1.0f
            )
            feedback(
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
                feedback(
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

    /**
     * Tells the player that the cauldron cannot be refilled.
     */
    private fun refillBlocked(player: Player) {
        feedback(player, "refill-blocked")
    }

    /**
     * Sends a transient interaction message and holds the Action Bar so the
     * station status does not overwrite it.
     */
    private fun feedback(player: Player, key: String, vararg placeholders: TagResolver) {
        plugin.messages().actionBar(player, key, *placeholders)
        plugin.visualTask().holdHud(player)
    }

    /**
     * True when the material can be used at a brewing station at all.
     */
    private fun isBrewingAction(material: Material): Boolean =
        material == Material.GLASS_BOTTLE ||
            material == Material.BUCKET ||
            material == Material.WATER_BUCKET ||
            plugin.recipes().isIngredient(material)

    /**
     * True when the potion is a plain water potion that would refill the cauldron
     * in vanilla.
     */
    private fun isWaterPotion(item: ItemStack): Boolean {
        val meta = item.itemMeta as? PotionMeta ?: return false
        return when (meta.basePotionType) {
            PotionType.WATER, PotionType.MUNDANE, PotionType.THICK, PotionType.AWKWARD -> true
            else -> false
        }
    }

    /**
     * Returns the container of a consumed ingredient, for example the glass bottle
     * of a honey bottle. The remainder is dropped when the inventory is full.
     */
    private fun giveRemainder(player: Player, material: Material) {
        val remainder = material.craftingRemainingItem ?: return
        if (remainder == Material.AIR) {
            return
        }
        val leftover = player.inventory.addItem(ItemStack(remainder))
        for ((_, stack) in leftover) {
            player.world.dropItemNaturally(player.location, stack)
        }
    }

    private fun consumeOne(player: Player) {
        val hand = player.inventory.itemInMainHand
        if (hand.amount <= 1) {
            player.inventory.setItemInMainHand(null)
        } else {
            hand.amount = hand.amount - 1
        }
    }

    companion object {
        /** Nanoseconds an ingredient input is ignored after an accepted one. */
        const val INPUT_DEBOUNCE_NANOS = 250_000_000L
    }
}

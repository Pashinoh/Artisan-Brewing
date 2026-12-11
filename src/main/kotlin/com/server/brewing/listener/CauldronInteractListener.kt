package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.Recipe
import com.server.brewing.config.RecipeRegistry
import com.server.brewing.engine.BrewStation
import com.server.brewing.engine.ExtractionEngine
import com.server.brewing.engine.QualityTier
import com.server.brewing.engine.SensoryCues
import com.server.brewing.engine.TerroirSample
import com.server.brewing.engine.TerroirSampler
import com.server.brewing.event.BrewHarvestedEvent
import com.server.brewing.event.BrewLockedEvent
import com.server.brewing.event.BrewRuinedEvent
import com.server.brewing.state.BrewContext
import com.server.brewing.state.BrewState
import com.server.brewing.state.PackedBlockPos
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Particle.DustOptions
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.block.data.Levelled
import org.bukkit.entity.Player
import org.bukkit.event.Event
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
 * The machine answers with sound and particles instead of text. The only words a
 * player reads come from the Action Bar, and only for the short refusals that
 * cannot be shown otherwise.
 */
class CauldronInteractListener(private val plugin: BrewingPlugin) : Listener {

    @EventHandler
    fun onInteract(event: PlayerInteractEvent) {
        // The vessel listener runs first and cancels the interaction it
        // answers, so a vessel never reaches the machine as an ingredient.
        if (event.useInteractedBlock() == Event.Result.DENY) {
            return
        }
        val block = event.clickedBlock ?: return
        if (!BrewStation.isWaterCauldron(block)) {
            return
        }
        val player = event.player

        if (BrewStation.isValidStation(block)) {
            // The first touch of the machine opens the recipe book of the
            // player, once for the whole server life of that player.
            plugin.discoverRecipesOnce(player)
        }

        if (event.hand == EquipmentSlot.HAND &&
            plugin.vessels().isVessel(player.inventory.itemInMainHand)
        ) {
            // A vessel is a container: it never scoops the water of a cauldron
            // and it never harvests a brew.
            event.isCancelled = true
            feedback(player, "feedback.vessel-blocked")
            return
        }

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

        // Only the main hand feeds the machine.
        val held = player.inventory.itemInMainHand
        val material = held.type
        // The matcher resolves the item into its ingredient key, so a prepared
        // item and its raw counterpart are two different ingredients.
        val key = plugin.matcher().keyOf(held)

        if (material == Material.AIR) {
            val context = plugin.sessions().at(block)
            if (context == null) {
                // An idle station: the touch answers with water, never with text.
                plugin.refreshIdleStation(block)
                if (BrewStation.isValidStation(block)) {
                    event.isCancelled = true
                    idleTouch(player, block)
                }
                return
            }
            event.isCancelled = true
            touch(player, block, context)
            return
        }

        if (!BrewStation.isValidStation(block)) {
            return
        }

        val context = plugin.sessions().at(block)
        if (context == null && isIdleWaterAction(material, held, key)) {
            // An idle station is not a brewing machine yet: vanilla keeps the
            // water flowing in and out of it.
            plugin.refreshIdleStation(block)
            return
        }

        event.isCancelled = true

        if (player.isSneaking && !isBrewingAction(material, key)) {
            // Builders place blocks around a station without disturbing the brew.
            return
        }

        when {
            material == Material.GLASS_BOTTLE -> harvest(player, block)
            material == Material.BUCKET -> dumpBatch(block, player)
            material == Material.WATER_BUCKET -> refillBlocked(player)
            material == Material.POTION && isWaterPotion(held) && !plugin.recipes().isIngredient(key) ->
                refillBlocked(player)
            else -> addIngredient(player, block, material, key)
        }
    }

    /**
     * True when the held item only moves water in or out of the cauldron.
     *
     * On a station without a session these actions stay vanilla: a bucket and a
     * bottle take the clean water, a water bucket and a water potion pour it
     * back in.
     */
    private fun isIdleWaterAction(material: Material, held: ItemStack, key: String?): Boolean =
        material == Material.BUCKET ||
            material == Material.GLASS_BOTTLE ||
            material == Material.WATER_BUCKET ||
            (
                material == Material.POTION &&
                    isWaterPotion(held) &&
                    !plugin.recipes().isIngredient(key)
                )

    /**
     * Touches the liquid of a running session: the surface turns and the brew
     * answers with a swim sound. No word is shown, so nothing is spoiled.
     */
    private fun touch(player: Player, block: Block, context: BrewContext) {
        when (context.state()) {
            BrewState.INFUSING, BrewState.BREWING -> stir(player, block, context)
            BrewState.RUINED -> ruinedPuff(block)
            BrewState.HARVESTED -> {
                // HARVESTED has already been removed from the registry.
            }
        }
    }

    /**
     * A touch on an idle heated cauldron: the warm water answers with a splash.
     */
    private fun idleTouch(player: Player, block: Block) {
        block.world.spawnParticle(
            Particle.SPLASH,
            BrewStation.surfaceLocation(block),
            12,
            SensoryCues.SURFACE_OFFSET_X,
            SensoryCues.SURFACE_OFFSET_Y,
            SensoryCues.SURFACE_OFFSET_Z
        )
        player.playSound(
            block.location,
            Sound.ENTITY_GENERIC_SPLASH,
            SensoryCues.IDLE_TOUCH_VOLUME,
            SensoryCues.IDLE_TOUCH_PITCH
        )
    }

    /**
     * Tactile stir of a brew: the liquid turns and carries the color of the
     * session.
     */
    private fun stir(player: Player, block: Block, context: BrewContext) {
        val color = stirTint(context)
        val surface = BrewStation.surfaceLocation(block)
        block.world.spawnParticle(
            Particle.DUST,
            surface,
            12,
            SensoryCues.SURFACE_OFFSET_X,
            SensoryCues.SURFACE_OFFSET_Y,
            SensoryCues.SURFACE_OFFSET_Z,
            DustOptions(color, Recipe.DUST_SIZE)
        )
        block.world.spawnParticle(
            Particle.ENTITY_EFFECT,
            surface,
            6,
            SensoryCues.SURFACE_OFFSET_X,
            SensoryCues.SURFACE_OFFSET_Y,
            SensoryCues.SURFACE_OFFSET_Z,
            color
        )
        player.playSound(
            block.location,
            Sound.ENTITY_GENERIC_SWIM,
            SensoryCues.STIR_VOLUME,
            SensoryCues.STIR_PITCH
        )
    }

    /**
     * Color of the liquid while it is stirred.
     *
     * An infusing brew shows the blend of the recipes that still match, a brewing
     * brew shows the color of its own tier.
     */
    private fun stirTint(context: BrewContext): Color {
        val recipe = context.recipe()
        val heat = context.heatSource()
        if (recipe == null || heat == null) {
            val candidates = plugin.recipes().candidatesFor(context.ingredients())
            return SensoryCues.surfaceColor(null, null, candidates.map { it.color })
        }
        val config = plugin.pluginConfig()
        val effective = context.effectiveSeconds(config)
        val window = context.windowSeconds(config)
        val tier = if (context.isSpoiled(effective, recipe.idealTimeSeconds, window)) {
            QualityTier.BURNT
        } else {
            ExtractionEngine.tier(
                effective,
                recipe.idealTimeSeconds,
                window,
                false,
                config.minSteepRatio
            )
        }
        return SensoryCues.surfaceColor(tier, recipe.color, emptyList())
    }

    /**
     * Adds an ingredient to the session on the cauldron.
     *
     * Items outside the global ingredient pool are foreign to the machine: they
     * are rejected without being consumed and never ruin a running session. A
     * session that is already ruined or burnt refuses every ingredient without
     * consuming it, so the player keeps the item.
     *
     * @param material material of the held item, for the remainder it leaves
     * @param key      ingredient key of the held item, null when it is not an ingredient
     */
    private fun addIngredient(
        player: Player,
        block: Block,
        material: Material,
        key: String?
    ) {
        val context = plugin.sessions().at(block)
        val refusal = if (context == null) null else spoilRefusal(context)
        if (refusal != null) {
            feedback(player, refusal)
            player.playSound(
                block.location,
                Sound.BLOCK_FIRE_EXTINGUISH,
                SensoryCues.RUINED_LOCK_VOLUME,
                1.0f
            )
            return
        }
        if (key == null || !plugin.recipes().isIngredient(key)) {
            // A foreign item is refused silently: the item stays in the hand.
            return
        }

        if (context == null) {
            val opening = plugin.recipes().evaluate(emptyList(), key)
            if (opening.match != RecipeRegistry.Match.ACCEPTED) {
                return
            }
            if (!plugin.sessions().hasCapacity(block)) {
                feedback(
                    player,
                    "feedback.cauldron-limit",
                    Placeholder.unparsed("limit", plugin.sessions().maxPerChunk().toString())
                )
                return
            }
            val created = BrewContext(block.world.uid, PackedBlockPos.of(block))
            created.setStarter(player.uniqueId, player.name)
            plugin.sessions().register(created)
            insert(player, block, created, material, key, opening)
            return
        }

        if (!context.acceptsInput(System.nanoTime(), INPUT_DEBOUNCE_NANOS)) {
            // A mouse bounce must not ruin a freshly locked batch.
            return
        }
        val result = if (context.state() == BrewState.INFUSING) {
            plugin.recipes().evaluate(context.ingredients(), key)
        } else {
            RecipeRegistry.MatchResult(RecipeRegistry.Match.MISMATCH, null)
        }
        insert(player, block, context, material, key, result)
    }

    /**
     * The environment of the cauldron, sampled at the lock.
     *
     * The sample reads the world around the cauldron and the mark of the rain
     * water, so the brew carries the world it was made in.
     */
    private fun sampleTerroir(block: Block): TerroirSample {
        val world = block.world
        val rainwater = plugin.sessions().isRainwater(world.uid, PackedBlockPos.of(block))
        return TerroirSampler.sample(
            world.environment,
            rainwater,
            block.y,
            plugin.pluginConfig().highAltitudeY,
            world.fullTime,
            world.isThundering
        )
    }

    /**
     * The message key of the refusal when the session refuses new ingredients,
     * or null when the session still accepts them.
     *
     * A ruined batch was spoiled by a wrong ingredient, a burnt batch by the
     * extraction window, and the player is told which one it was.
     */
    private fun spoilRefusal(context: BrewContext): String? {
        if (context.state() == BrewState.RUINED) {
            return "feedback.ruined-locked"
        }
        val recipe = context.recipe() ?: return null
        val config = plugin.pluginConfig()
        val effective = context.effectiveSeconds(config)
        val window = context.windowSeconds(config)
        return if (context.isSpoiled(effective, recipe.idealTimeSeconds, window)) {
            "feedback.burnt-locked"
        } else {
            null
        }
    }

    /**
     * Consumes the ingredient and applies the match result to the session.
     *
     * @param material material of the held item, for the remainder it leaves
     * @param key      ingredient key of the held item
     */
    private fun insert(
        player: Player,
        block: Block,
        context: BrewContext,
        material: Material,
        key: String,
        result: RecipeRegistry.MatchResult
    ) {
        if (result.match == RecipeRegistry.Match.COMPLETE) {
            val recipe = result.recipe ?: return
            val heat = BrewStation.heatSourceOf(block) ?: return
            consumeOne(player)
            giveRemainder(player, material)
            context.addIngredient(key)
            // The environment is sampled once, at the lock, and frozen with
            // the session.
            val sample = sampleTerroir(block)
            context.lock(recipe, heat, sample)
            context.markInput(System.nanoTime())
            player.playSound(
                block.location,
                Sound.BLOCK_BUBBLE_COLUMN_WHIRLPOOL_AMBIENT,
                SensoryCues.RECIPE_LOCK_VOLUME,
                SensoryCues.RECIPE_LOCK_PITCH
            )
            plugin.server.pluginManager.callEvent(
                BrewLockedEvent(context.world, context.position, recipe.id, sample.traits)
            )
            return
        }
        consumeOne(player)
        giveRemainder(player, material)
        if (result.match == RecipeRegistry.Match.ACCEPTED) {
            context.addIngredient(key)
            context.markInput(System.nanoTime())
            player.playSound(
                block.location,
                Sound.ENTITY_GENERIC_SPLASH,
                SensoryCues.SPLASH_VOLUME,
                SensoryCues.splashPitch(context.ingredients().size)
            )
            player.spawnParticle(
                Particle.BUBBLE_POP,
                BrewStation.surfaceLocation(block),
                2,
                SensoryCues.SURFACE_OFFSET_X,
                SensoryCues.SURFACE_OFFSET_Y,
                SensoryCues.SURFACE_OFFSET_Z,
                0.0
            )
            return
        }
        context.ruin()
        plugin.server.pluginManager.callEvent(
            BrewRuinedEvent(context.world, context.position, context.recipe()?.id)
        )
        ruinedPuff(block)
    }

    private fun harvest(player: Player, block: Block) {
        val context = plugin.sessions().at(block) ?: return
        if (context.state() == BrewState.INFUSING) {
            // The recipe is not complete yet: the bottle only taps the glass.
            player.playSound(
                block.location,
                Sound.BLOCK_GLASS_HIT,
                SensoryCues.GLASS_TAP_VOLUME,
                SensoryCues.GLASS_TAP_PITCH
            )
            return
        }

        val recipe = context.recipe()
        val heat = context.heatSource()
        val config = plugin.pluginConfig()
        var tier = QualityTier.BURNT
        var score = 0
        var highPrecision = false
        var spoiled = context.state() == BrewState.RUINED
        if (recipe != null && heat != null) {
            val effective = context.effectiveSeconds(config)
            val window = context.windowSeconds(config)
            spoiled = context.isSpoiled(effective, recipe.idealTimeSeconds, window)
            tier = if (spoiled) {
                QualityTier.BURNT
            } else {
                ExtractionEngine.tier(
                    effective,
                    recipe.idealTimeSeconds,
                    window,
                    false,
                    config.minSteepRatio
                )
            }
            if (tier == QualityTier.RAW) {
                // The brew is still simmering, so the extraction attempt is
                // cancelled. The word carries no countdown, so the player has
                // to read the brew itself.
                feedback(player, "feedback.too-early")
                return
            }
            score = ExtractionEngine.score(
                tier,
                effective,
                recipe.idealTimeSeconds,
                window,
                config.minSteepRatio,
                context.terroir()
            )
            highPrecision = tier == QualityTier.ARTISAN && score >= config.highPrecisionThreshold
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
                config.highPrecisionDurationMultiplier,
                spoiled,
                context.terroir()
            )
        }

        consumeOne(player)
        player.inventory.addItem(beverage)
        context.recordHarvest()
        if (drainOneWaterLevel(block)) {
            plugin.sessions().remove(context.world, context.position)
            context.harvest()
        }
        plugin.refreshIdleStation(block)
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

    /**
     * Dumps the batch on the cauldron.
     *
     * The water is infused or burnt, so it cannot be taken back as clean water:
     * the bucket stays empty and the cauldron ends up empty.
     */
    private fun dumpBatch(block: Block, player: Player) {
        plugin.sessions().remove(block.world.uid, PackedBlockPos.of(block)) ?: return
        block.type = Material.CAULDRON
        block.world.spawnParticle(
            Particle.SMOKE,
            block.location.add(0.5, 1.0, 0.5),
            20,
            SensoryCues.PUFF_OFFSET,
            SensoryCues.PUFF_OFFSET,
            SensoryCues.PUFF_OFFSET
        )
        player.playSound(
            block.location,
            Sound.ITEM_BUCKET_EMPTY,
            SensoryCues.BUCKET_VOLUME,
            1.0f
        )
        player.playSound(
            block.location,
            Sound.BLOCK_FIRE_EXTINGUISH,
            SensoryCues.BUCKET_VOLUME,
            1.0f
        )
        plugin.refreshIdleStation(block)
        feedback(player, "feedback.batch-dumped")
    }

    /**
     * The ash puff of a ruined batch.
     */
    private fun ruinedPuff(block: Block) {
        block.world.spawnParticle(
            Particle.LARGE_SMOKE,
            block.location.add(0.5, 1.0, 0.5),
            10,
            SensoryCues.PUFF_OFFSET,
            SensoryCues.PUFF_OFFSET,
            SensoryCues.PUFF_OFFSET
        )
    }

    /**
     * Tells the player that the cauldron cannot be refilled.
     */
    private fun refillBlocked(player: Player) {
        feedback(player, "feedback.refill-blocked")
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
     *
     * @param key ingredient key of the held item, null when it is not an ingredient
     */
    private fun isBrewingAction(material: Material, key: String?): Boolean =
        material == Material.GLASS_BOTTLE ||
            material == Material.BUCKET ||
            material == Material.WATER_BUCKET ||
            plugin.recipes().isIngredient(key)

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

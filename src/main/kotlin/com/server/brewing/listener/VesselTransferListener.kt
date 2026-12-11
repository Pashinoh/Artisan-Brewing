package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.BrewPayload
import com.server.brewing.config.PortionState
import com.server.brewing.config.VesselPreset
import com.server.brewing.engine.BrewStation
import com.server.brewing.engine.QualityTier
import com.server.brewing.engine.SensoryCues
import com.server.brewing.engine.SipEngine
import com.server.brewing.state.PackedBlockPos
import org.bukkit.FluidCollisionMode
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.block.data.Levelled
import org.bukkit.block.data.Waterlogged
import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack

/**
 * Pours a bottle into a vessel and decants a vessel into a bottle.
 *
 * Both directions are one decision, because the two hands make it one: the
 * vessel and the bottle may sit in either hand. The listener runs at the
 * lowest priority and cancels the interaction it answers, so the brewing
 * station never sees a vessel as an ingredient.
 *
 * A vessel also carries clean water: it takes a pip from a water source or
 * from an idle cauldron, and it gives a pip back to a cauldron that can take
 * it. Water and brew never share a vessel.
 */
class VesselTransferListener(private val plugin: BrewingPlugin) : Listener {

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun onInteract(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_AIR && event.action != Action.RIGHT_CLICK_BLOCK) {
            return
        }
        val player = event.player
        val main = player.inventory.itemInMainHand
        val off = player.inventory.itemInOffHand

        // One click is one transfer: the event of the off hand never moves
        // liquid. It only keeps vanilla from taking the vessel apart.
        if (event.hand != EquipmentSlot.HAND) {
            if (holdsVessel(main, off) && touchesWater(player, event)) {
                deny(event)
            }
            return
        }

        val mainVessel = vesselOf(main)
        val offVessel = vesselOf(off)
        if (mainVessel == null && offVessel == null) {
            return
        }
        val vesselInMain = mainVessel != null
        val preset = mainVessel ?: offVessel ?: return
        val vesselItem = if (vesselInMain) main else off
        val vesselPayload = plugin.beverages().payloadOf(vesselItem) ?: return
        val bottleItem = if (vesselInMain) off else main

        // The other hand never carries a vessel into a transfer: a vessel is
        // the container, never the bottle.
        val bottleIsVessel = plugin.vessels().isVessel(bottleItem)
        val bottlePayload = if (bottleIsVessel) null else plugin.beverages().payloadOf(bottleItem)
        val brewedBottle = bottlePayload != null && bottlePayload.recipeId != null

        if (brewedBottle) {
            pour(
                player,
                event,
                preset,
                vesselItem,
                vesselPayload,
                bottleItem,
                bottlePayload,
                vesselInMain
            )
            return
        }

        // Clean water: the vessel takes it from the world or gives it back.
        if (waterTransfer(player, event, preset, vesselItem, vesselPayload, vesselInMain)) {
            return
        }

        // Only a plain bottle takes a decant: a vessel is a container, never a
        // bottle.
        if (bottleItem.type == Material.GLASS_BOTTLE && !bottleIsVessel) {
            val portion = plugin.beverages()
                .portionOf(vesselItem, plugin.vessels().capacities())
                ?: return
            if (portion.sipsLeft <= 0) {
                // Both hands hold an empty container: nothing moves and nothing
                // is said.
                return
            }
            decant(player, event, preset, vesselItem, vesselPayload, bottleItem, vesselInMain, portion)
        }
    }

    /**
     * True when the player looks at water within reach.
     */
    private fun reachesWater(player: Player): Boolean {
        val hit = player.rayTraceBlocks(RAY_TRACE_DISTANCE, FluidCollisionMode.SOURCE_ONLY)
            ?: return false
        val block = hit.hitBlock ?: return false
        if (block.type == Material.WATER) {
            return true
        }
        val data = block.blockData
        return data is Waterlogged && data.isWaterlogged
    }

    /**
     * True when the click touches water: a source, a waterlogged block or a
     * cauldron.
     */
    private fun touchesWater(player: Player, event: PlayerInteractEvent): Boolean {
        val block = event.clickedBlock
        if (block != null && (block.type == Material.WATER_CAULDRON || block.type == Material.CAULDRON)) {
            return true
        }
        return reachesWater(player)
    }

    /**
     * True when one of the hands carries a vessel.
     */
    private fun holdsVessel(main: ItemStack, off: ItemStack): Boolean =
        plugin.vessels().isVessel(main) || plugin.vessels().isVessel(off)

    /**
     * The preset of the vessel an item holds, or null when it holds none.
     */
    private fun vesselOf(item: ItemStack): VesselPreset? {
        val payload = plugin.beverages().payloadOf(item) ?: return null
        val id = payload.vesselId() ?: return null
        return plugin.vessels().byId(id)
    }

    /**
     * Pours a brewed bottle into the vessel of the other hand.
     */
    private fun pour(
        player: Player,
        event: PlayerInteractEvent,
        preset: VesselPreset,
        vesselItem: ItemStack,
        vesselPayload: BrewPayload,
        bottleItem: ItemStack,
        bottlePayload: BrewPayload,
        vesselInMain: Boolean
    ) {
        val capacities = plugin.vessels().capacities()
        val vesselPortion = plugin.beverages().portionOf(vesselItem, capacities) ?: return
        val bottlePortion = plugin.beverages().portionOf(bottleItem, capacities) ?: return
        if (bottlePortion.sipsLeft < bottlePortion.sipsTotal) {
            // A bottle that is already partly drunk cannot be poured.
            refuse(player, event, "feedback.vessel-partial")
            return
        }
        val vesselEmpty = vesselPortion.sipsLeft <= 0
        if (!vesselEmpty) {
            if (vesselPortion.isWater) {
                // Clean water and a brew never share a vessel.
                refuse(player, event, "feedback.vessel-water-mixed")
                return
            }
            if (vesselPayload.recipeId != bottlePayload.recipeId) {
                refuse(player, event, "feedback.vessel-mixed")
                return
            }
        }
        if (vesselPortion.sipsLeft + preset.sipsPerBottle > preset.maxSips) {
            refuse(player, event, "feedback.vessel-full")
            return
        }

        val poured = SipEngine.pour(vesselPortion.sipsLeft, preset.sipsPerBottle, preset.maxSips)
        val payload = if (vesselEmpty) {
            bottlePayload
        } else {
            blend(vesselPayload, bottlePayload, vesselPortion.sipsLeft, preset.sipsPerBottle)
        }
        val base = if (vesselEmpty) {
            bottlePortion.baseDurationTicks
        } else {
            // The dose of a mix is the weighted average of the doses it holds.
            SipEngine.blendDuration(
                vesselPortion.baseDurationTicks,
                vesselPortion.sipsLeft,
                bottlePortion.baseDurationTicks,
                preset.sipsPerBottle
            )
        }
        val portion = PortionState(preset.id, poured.sipsLeft, poured.sipsTotal, base)
        // The brew keeps its own payload, so the quality and the effects of the
        // bottle survive the pour.
        val filled = plugin.beverages().createDrink(
            payload,
            payload.qualityTier(),
            portion,
            plugin.recipes().byId(payload.recipeId),
            preset
        )
        setItem(player, vesselInMain, filled)
        // The bottle hand loses exactly one bottle to the pour.
        if (bottleItem.amount > 1) {
            val remaining = bottleItem.clone()
            remaining.amount = remaining.amount - 1
            setItem(player, !vesselInMain, remaining)
            give(player, ItemStack(Material.GLASS_BOTTLE))
        } else {
            setItem(player, !vesselInMain, ItemStack(Material.GLASS_BOTTLE))
        }
        player.playSound(
            player.location,
            Sound.ENTITY_GENERIC_SPLASH,
            SensoryCues.SPLASH_VOLUME,
            SensoryCues.SPLASH_PITCH_BASE
        )
        // The brewing station never sees the bottle of the other hand.
        event.setUseInteractedBlock(Event.Result.DENY)
    }

    /**
     * The payload of a vessel after another bottle was poured into it.
     *
     * The score of the vessel is the average of both scores, weighted by the
     * doses, and the quality follows the weaker of the two brews. The precision
     * bonus follows the blended score of an artisan brew, and a vessel that
     * was diluted to the weak tier carries no bonus at all.
     */
    private fun blend(
        vessel: BrewPayload,
        bottle: BrewPayload,
        oldSips: Int,
        addedSips: Int
    ): BrewPayload {
        val score = SipEngine.blendScore(vessel.score, oldSips, bottle.score, addedSips)
        val quality = SipEngine.blendQuality(vessel.qualityTier(), bottle.qualityTier())
        val config = plugin.pluginConfig()
        val precise = quality == QualityTier.ARTISAN && score >= config.highPrecisionThreshold
        val ext = LinkedHashMap<String, Any>(vessel.ext.orEmpty())
        if (precise) {
            ext[BrewPayload.EXT_POTENCY_BONUS] = config.highPrecisionDurationMultiplier
        } else {
            ext.remove(BrewPayload.EXT_POTENCY_BONUS)
        }
        return vessel.copy(score = score, quality = quality.name, ext = ext)
    }

    /**
     * Moves clean water between the vessel and the world.
     *
     * The vessel takes a pip from a water source or from an idle cauldron, and
     * it gives a pip back to a cauldron that can take it. A brew never shares
     * a vessel with clean water, so a brew is refused at the water.
     *
     * @return true when the interaction was answered
     */
    private fun waterTransfer(
        player: Player,
        event: PlayerInteractEvent,
        preset: VesselPreset,
        vesselItem: ItemStack,
        vesselPayload: BrewPayload,
        vesselInMain: Boolean
    ): Boolean {
        val portion = plugin.beverages()
            .portionOf(vesselItem, plugin.vessels().capacities())
            ?: return false
        val holdsBrew = vesselPayload.recipeId != null
        val holdsWater = portion.isWater && portion.sipsLeft > 0
        val block = event.clickedBlock

        // An empty cauldron only takes water back.
        if (block != null && block.type == Material.CAULDRON) {
            if (holdsWater) {
                refillCauldron(player, event, preset, vesselItem, vesselInMain, block)
                return true
            }
            return false
        }

        val cauldron = idleCauldron(block)
        if (cauldron == null && !reachesWater(player)) {
            return false
        }
        if (holdsBrew) {
            // Clean water never joins a brew.
            refuse(player, event, "feedback.vessel-water-mixed")
            return true
        }
        if (cauldron != null) {
            val level = BrewStation.waterLevel(cauldron)
            if (holdsWater && level < 3) {
                // The vessel gives a pip back to the cauldron.
                refillCauldron(player, event, preset, vesselItem, vesselInMain, cauldron)
                return true
            }
            if (level >= 1 && portion.sipsLeft < preset.maxSips) {
                scoopFromCauldron(player, event, preset, vesselItem, vesselInMain, cauldron)
                return true
            }
            if (holdsWater) {
                // Both the vessel and the cauldron are full.
                refuse(player, event, "feedback.vessel-full")
                return true
            }
            return false
        }
        if (portion.sipsLeft >= preset.maxSips) {
            refuse(player, event, "feedback.vessel-full")
            return true
        }
        // A water source: the vessel takes a pip.
        setItem(player, vesselInMain, plugin.beverages().createWaterVessel(preset, portion.sipsLeft + 1))
        player.playSound(
            player.location,
            Sound.ITEM_BOTTLE_FILL,
            SensoryCues.GLASS_TAP_VOLUME,
            SensoryCues.GLASS_TAP_PITCH
        )
        deny(event)
        return true
    }

    /**
     * The cauldron of a block when it holds clean water and no brew.
     */
    private fun idleCauldron(block: Block?): Block? {
        if (block == null || block.type != Material.WATER_CAULDRON) {
            return null
        }
        if (BrewStation.waterLevel(block) < 1) {
            return null
        }
        // A cauldron with a session holds brew water, not clean water.
        if (plugin.sessions().at(block) != null) {
            return null
        }
        return block
    }

    /**
     * Takes one pip of water out of an idle cauldron.
     *
     * The origin of the water follows the vessel: a pip scooped from a rain
     * water cauldron makes an empty vessel rain water, but a pip of plain
     * water that joins rain water ends the rain water.
     */
    private fun scoopFromCauldron(
        player: Player,
        event: PlayerInteractEvent,
        preset: VesselPreset,
        vesselItem: ItemStack,
        vesselInMain: Boolean,
        cauldron: Block
    ) {
        val portion = plugin.beverages()
            .portionOf(vesselItem, plugin.vessels().capacities())
            ?: return
        val cauldronRain = plugin.sessions().isRainwater(cauldron.world.uid, PackedBlockPos.of(cauldron))
        val rainwater = mixedRainwater(portion.sipsLeft > 0, holdsRainwater(vesselItem), cauldronRain)
        setCauldronLevel(cauldron, BrewStation.waterLevel(cauldron) - 1)
        setItem(
            player,
            vesselInMain,
            plugin.beverages().createWaterVessel(preset, portion.sipsLeft + 1, rainwater)
        )
        player.playSound(
            player.location,
            Sound.ITEM_BOTTLE_FILL,
            SensoryCues.GLASS_TAP_VOLUME,
            SensoryCues.GLASS_TAP_PITCH
        )
        deny(event)
    }

    /**
     * Pours one pip of water from the vessel back into a cauldron.
     *
     * The cauldron takes the origin of the water with it, so a rain water
     * vessel fills a rain water cauldron. A vessel of plain water ends the
     * rain water of the cauldron it joins.
     */
    private fun refillCauldron(
        player: Player,
        event: PlayerInteractEvent,
        preset: VesselPreset,
        vesselItem: ItemStack,
        vesselInMain: Boolean,
        cauldron: Block
    ) {
        val portion = plugin.beverages()
            .portionOf(vesselItem, plugin.vessels().capacities())
            ?: return
        val vesselRain = holdsRainwater(vesselItem)
        val cauldronRain = plugin.sessions().isRainwater(cauldron.world.uid, PackedBlockPos.of(cauldron))
        val level = BrewStation.waterLevel(cauldron)
        val rainwater = mixedRainwater(level > 0, cauldronRain, vesselRain)
        val left = portion.sipsLeft - 1
        setCauldronLevel(cauldron, level + 1)
        if (rainwater) {
            plugin.sessions().markRainwater(cauldron.world.uid, PackedBlockPos.of(cauldron))
        } else {
            plugin.sessions().clearRainwater(cauldron.world.uid, PackedBlockPos.of(cauldron))
        }
        val item = if (left <= 0) {
            plugin.vessels().createEmptyVessel(preset)
        } else {
            plugin.beverages().createWaterVessel(preset, left, vesselRain)
        }
        setItem(player, vesselInMain, item)
        player.playSound(
            player.location,
            Sound.ITEM_BOTTLE_EMPTY,
            SensoryCues.GLASS_TAP_VOLUME,
            SensoryCues.GLASS_TAP_PITCH
        )
        deny(event)
    }

    /**
     * The origin of the water after two waters meet.
     *
     * Rain water stays rain water only when both waters are rain water: a mix
     * with plain water drops the origin. An empty container takes the origin
     * of the water that arrives.
     *
     * @param targetHasWater true when the container already holds water
     * @param targetRain     true when the water of the container is rain water
     * @param sourceRain     true when the water that arrives is rain water
     */
    private fun mixedRainwater(
        targetHasWater: Boolean,
        targetRain: Boolean,
        sourceRain: Boolean
    ): Boolean = if (!targetHasWater) sourceRain else targetRain && sourceRain

    /**
     * True when the item carries rain water.
     */
    private fun holdsRainwater(item: ItemStack): Boolean =
        plugin.beverages().payloadOf(item)?.isRainwater() == true

    /**
     * Sets the water level of a cauldron.
     */
    private fun setCauldronLevel(cauldron: Block, level: Int) {
        if (level <= 0) {
            cauldron.type = Material.CAULDRON
            return
        }
        cauldron.type = Material.WATER_CAULDRON
        val data = cauldron.blockData as? Levelled ?: return
        data.level = level.coerceIn(1, 3)
        cauldron.blockData = data
    }

    /**
     * Decants sips from the vessel of the other hand into an empty bottle.
     */
    private fun decant(
        player: Player,
        event: PlayerInteractEvent,
        preset: VesselPreset,
        vesselItem: ItemStack,
        vesselPayload: BrewPayload,
        bottleItem: ItemStack,
        vesselInMain: Boolean,
        portion: PortionState
    ) {
        val decant = SipEngine.decant(portion.sipsLeft, preset.sipsPerBottle)
        if (decant.movedSips <= 0) {
            return
        }
        val recipe = plugin.recipes().byId(vesselPayload.recipeId)
        // The bottle leaves as a full dose: a decant never cuts the power.
        val bottlePortion = PortionState(null, 1, 1, portion.baseDurationTicks)
        val rainwater = vesselPayload.isRainwater()
        val bottle = if (portion.isWater) {
            // Clean water leaves as a plain water bottle that keeps its origin.
            plugin.beverages().createWaterBottle(rainwater)
        } else {
            plugin.beverages().createDrink(
                vesselPayload,
                vesselPayload.qualityTier(),
                bottlePortion,
                recipe,
                null
            )
        }
        val vessel = if (decant.vesselSipsLeft <= 0) {
            // The vessel is empty again, so it becomes the empty vessel.
            plugin.vessels().createEmptyVessel(preset)
        } else if (portion.isWater) {
            plugin.beverages().createWaterVessel(preset, decant.vesselSipsLeft, rainwater)
        } else {
            plugin.beverages().createDrink(
                vesselPayload,
                vesselPayload.qualityTier(),
                portion.copy(sipsLeft = decant.vesselSipsLeft),
                recipe,
                preset
            )
        }
        setItem(player, vesselInMain, vessel)
        // A stack of bottles loses exactly one bottle to the decant.
        val stack = bottleItem.clone()
        if (stack.amount > 1) {
            stack.amount = stack.amount - 1
            setItem(player, !vesselInMain, stack)
            give(player, bottle)
        } else {
            setItem(player, !vesselInMain, bottle)
        }
        player.playSound(
            player.location,
            Sound.BLOCK_GLASS_HIT,
            SensoryCues.GLASS_TAP_VOLUME,
            SensoryCues.GLASS_TAP_PITCH
        )
        event.setUseInteractedBlock(Event.Result.DENY)
    }

    /**
     * Puts an item into the main or the off hand.
     */
    private fun setItem(player: Player, inMain: Boolean, item: ItemStack) {
        if (inMain) {
            player.inventory.setItemInMainHand(item)
        } else {
            player.inventory.setItemInOffHand(item)
        }
    }

    /**
     * Puts an item into the inventory, or drops it when the inventory is full.
     */
    private fun give(player: Player, item: ItemStack) {
        for ((_, leftover) in player.inventory.addItem(item)) {
            player.world.dropItemNaturally(player.location, leftover)
        }
    }

    /**
     * Shows a refusal in the Action Bar and holds it there.
     *
     * The interaction is cancelled, so the player does not start drinking the
     * bottle that was refused.
     */
    private fun refuse(player: Player, event: PlayerInteractEvent, key: String) {
        deny(event)
        plugin.messages().actionBar(player, key)
        plugin.visualTask().holdHud(player)
    }

    /**
     * Cancels an interaction and denies the use of the item and of the block.
     */
    private fun deny(event: PlayerInteractEvent) {
        event.isCancelled = true
        event.setUseItemInHand(Event.Result.DENY)
        event.setUseInteractedBlock(Event.Result.DENY)
    }

    companion object {
        /** How far the player looks for water before a vessel is used. */
        private const val RAY_TRACE_DISTANCE = 5.0
    }
}

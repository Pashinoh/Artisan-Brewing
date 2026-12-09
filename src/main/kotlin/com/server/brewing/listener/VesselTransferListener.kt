package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.BrewPayload
import com.server.brewing.config.PortionState
import com.server.brewing.config.VesselPreset
import com.server.brewing.engine.QualityTier
import com.server.brewing.engine.SensoryCues
import com.server.brewing.engine.SipEngine
import org.bukkit.FluidCollisionMode
import org.bukkit.Material
import org.bukkit.Sound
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

        // A vessel is a container: it never scoops the water of the world. The
        // guard answers both hands, so vanilla never turns the vessel into a
        // plain water bottle.
        if ((plugin.vessels().isVessel(main) || plugin.vessels().isVessel(off)) &&
            reachesWater(player)
        ) {
            deny(event)
            return
        }

        // One click is one transfer: the event of the off hand never moves
        // liquid.
        if (event.hand != EquipmentSlot.HAND) {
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
        // Only a plain bottle takes a decant: a vessel is a container, never a
        // bottle.
        val plainBottle = bottleItem.type == Material.GLASS_BOTTLE && !bottleIsVessel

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
        if (plainBottle) {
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
            val sameRecipe = vesselPayload.recipeId == bottlePayload.recipeId
            val sameQuality = vesselPayload.quality == bottlePayload.quality
            if (!sameRecipe || !sameQuality) {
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
            vesselPortion.baseDurationTicks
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
     * The payload of a vessel after another bottle of the same brew was poured
     * into it.
     *
     * The score of the vessel is the average of both scores, weighted by the
     * doses, and the precision bonus follows the blended score.
     */
    private fun blend(
        vessel: BrewPayload,
        bottle: BrewPayload,
        oldSips: Int,
        addedSips: Int
    ): BrewPayload {
        val score = SipEngine.blendScore(vessel.score, oldSips, bottle.score, addedSips)
        val config = plugin.pluginConfig()
        val precise = vessel.qualityTier() == QualityTier.ARTISAN &&
            score >= config.highPrecisionThreshold
        val ext = LinkedHashMap<String, Any>(vessel.ext.orEmpty())
        if (precise) {
            ext[BrewPayload.EXT_POTENCY_BONUS] = config.highPrecisionDurationMultiplier
        } else {
            ext.remove(BrewPayload.EXT_POTENCY_BONUS)
        }
        return vessel.copy(score = score, ext = ext)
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
        val bottle = plugin.beverages().createDrink(
            vesselPayload,
            vesselPayload.qualityTier(),
            bottlePortion,
            recipe,
            null
        )
        val vessel = if (decant.vesselSipsLeft <= 0) {
            // The vessel is empty again, so it becomes the empty vessel.
            plugin.vessels().createEmptyVessel(preset)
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

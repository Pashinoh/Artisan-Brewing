package com.server.brewing.listener

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.BrewPayload
import com.server.brewing.config.PortionState
import com.server.brewing.config.VesselPreset
import com.server.brewing.engine.SensoryCues
import com.server.brewing.engine.SipEngine
import org.bukkit.Material
import org.bukkit.Sound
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
        if (event.hand != EquipmentSlot.HAND) {
            return
        }
        if (event.action != Action.RIGHT_CLICK_AIR && event.action != Action.RIGHT_CLICK_BLOCK) {
            return
        }
        val player = event.player
        val main = player.inventory.itemInMainHand
        val off = player.inventory.itemInOffHand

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

        val bottlePayload = plugin.beverages().payloadOf(bottleItem)
        val hasBottle = (bottlePayload != null && bottlePayload.recipeId != null) ||
            bottleItem.type == Material.GLASS_BOTTLE
        // A vessel is a container, so it never interacts with the world, and
        // the brewing station never sees the bottle of the other hand.
        if (vesselInMain || hasBottle) {
            event.setUseInteractedBlock(Event.Result.DENY)
        }

        if (bottlePayload != null && bottlePayload.recipeId != null) {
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
        if (bottleItem.type == Material.GLASS_BOTTLE) {
            decant(player, event, preset, vesselItem, vesselPayload, bottleItem, vesselInMain)
        }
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
        val vesselPortion = plugin.beverages().portionOf(vesselItem, plugin.vessels().ids())
            ?: return
        val bottlePortion = plugin.beverages().portionOf(bottleItem, plugin.vessels().ids())
            ?: return
        if (bottlePortion.sipsLeft < bottlePortion.sipsTotal) {
            // A bottle that is already partly drunk cannot be poured.
            refuse(player, "feedback.vessel-partial")
            return
        }
        if (vesselPortion.sipsLeft > 0) {
            val sameRecipe = vesselPayload.recipeId == bottlePayload.recipeId
            val sameQuality = vesselPayload.quality == bottlePayload.quality
            if (!sameRecipe || !sameQuality) {
                refuse(player, "feedback.vessel-mixed")
                return
            }
        }
        if (vesselPortion.sipsLeft + preset.sipsPerBottle > preset.maxSips) {
            refuse(player, "feedback.vessel-full")
            return
        }

        val content = SipEngine.liquidDurations(
            bottlePortion.baseDurationTicks,
            bottlePortion.sipsTotal,
            bottlePortion.sipsLeft
        )
        val poured = SipEngine.pour(
            vesselPortion.baseDurationTicks,
            vesselPortion.sipsTotal,
            vesselPortion.sipsLeft,
            content,
            preset.sipsPerBottle
        )
        val portion = PortionState(preset.id, poured.sipsLeft, poured.sipsTotal, poured.base)
        // The brew keeps its own payload, so the quality and the effects of the
        // bottle survive the pour.
        val payload = if (vesselPortion.sipsLeft > 0) vesselPayload else bottlePayload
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
        event.setUseInteractedBlock(Event.Result.DENY)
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
        vesselInMain: Boolean
    ) {
        val portion = plugin.beverages().portionOf(vesselItem, plugin.vessels().ids()) ?: return
        if (portion.sipsLeft <= 0) {
            // An empty vessel stays empty.
            return
        }
        val decant = SipEngine.decant(
            portion.baseDurationTicks,
            portion.sipsTotal,
            portion.sipsLeft,
            preset.sipsPerBottle
        )
        if (decant.bottleSips <= 0) {
            return
        }
        val bottlePortion = PortionState(null, decant.bottleSips, decant.bottleSips, decant.bottleBase)
        val recipe = plugin.recipes().byId(vesselPayload.recipeId)
        val bottle = plugin.beverages().createDrink(
            vesselPayload,
            vesselPayload.qualityTier(),
            bottlePortion,
            recipe,
            null
        )
        val vessel = plugin.beverages().createDrink(
            vesselPayload,
            vesselPayload.qualityTier(),
            portion.copy(sipsLeft = decant.vesselSipsLeft),
            recipe,
            preset
        )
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
     */
    private fun refuse(player: Player, key: String) {
        plugin.messages().actionBar(player, key)
        plugin.visualTask().holdHud(player)
    }
}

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
 * vessel is in the main hand and the bottle is in the other hand. The listener
 * runs at the lowest priority and cancels the interaction it answers, so the
 * brewing station never sees a vessel as an ingredient.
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
        val vesselItem = player.inventory.itemInMainHand
        val vesselPayload = plugin.beverages().payloadOf(vesselItem) ?: return
        val vesselId = vesselPayload.vesselId() ?: return
        val preset = plugin.vessels().byId(vesselId) ?: return

        // A vessel is a container, so it never interacts with the world.
        event.setUseInteractedBlock(Event.Result.DENY)

        val offHand = player.inventory.itemInOffHand
        val offPayload = plugin.beverages().payloadOf(offHand)
        if (offPayload != null && offPayload.recipeId != null) {
            pour(player, event, preset, vesselItem, vesselPayload, offHand, offPayload)
            return
        }
        if (offHand.type == Material.GLASS_BOTTLE) {
            decant(player, event, preset, vesselItem, vesselPayload)
        }
    }

    /**
     * Pours a brewed bottle into the vessel of the main hand.
     */
    private fun pour(
        player: Player,
        event: PlayerInteractEvent,
        preset: VesselPreset,
        vesselItem: ItemStack,
        vesselPayload: BrewPayload,
        bottle: ItemStack,
        bottlePayload: BrewPayload
    ) {
        val vesselPortion = plugin.beverages().portionOf(vesselItem, plugin.vessels().ids())
            ?: return
        val bottlePortion = plugin.beverages().portionOf(bottle, plugin.vessels().ids())
            ?: return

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
        val payload = if (vesselPortion.sipsLeft > 0) vesselPayload else bottlePayload
        val filled = plugin.beverages().createDrink(
            payload,
            payload.qualityTier(),
            portion,
            plugin.recipes().byId(payload.recipeId),
            preset
        )
        player.inventory.setItemInMainHand(filled)
        player.inventory.setItemInOffHand(ItemStack(Material.GLASS_BOTTLE))
        player.playSound(
            player.location,
            Sound.ENTITY_GENERIC_SPLASH,
            SensoryCues.SPLASH_VOLUME,
            SensoryCues.SPLASH_PITCH_BASE
        )
        event.setUseInteractedBlock(Event.Result.DENY)
    }

    /**
     * Decants sips of the vessel of the main hand into an empty glass bottle.
     */
    private fun decant(
        player: Player,
        event: PlayerInteractEvent,
        preset: VesselPreset,
        vesselItem: ItemStack,
        vesselPayload: BrewPayload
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
        val bottle = plugin.beverages().createDrink(
            vesselPayload,
            vesselPayload.qualityTier(),
            bottlePortion,
            plugin.recipes().byId(vesselPayload.recipeId),
            null
        )
        val vessel = plugin.beverages().createDrink(
            vesselPayload,
            vesselPayload.qualityTier(),
            portion.copy(sipsLeft = decant.vesselSipsLeft),
            plugin.recipes().byId(vesselPayload.recipeId),
            preset
        )
        player.inventory.setItemInMainHand(vessel)
        player.inventory.setItemInOffHand(bottle)
        player.playSound(
            player.location,
            Sound.BLOCK_GLASS_HIT,
            SensoryCues.GLASS_TAP_VOLUME,
            SensoryCues.GLASS_TAP_PITCH
        )
        event.setUseInteractedBlock(Event.Result.DENY)
    }

    /**
     * Shows a refusal in the Action Bar and holds it there.
     */
    private fun refuse(player: Player, key: String) {
        plugin.messages().actionBar(player, key)
        plugin.visualTask().holdHud(player)
    }
}

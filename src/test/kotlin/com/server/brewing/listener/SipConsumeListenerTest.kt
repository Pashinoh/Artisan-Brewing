package com.server.brewing.listener

import com.server.brewing.PluginTestBase
import com.server.brewing.api.BrewData
import com.server.brewing.api.BrewSippedEvent
import com.server.brewing.config.PortionState
import com.server.brewing.engine.QualityTier
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerItemConsumeEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.PotionMeta
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SipConsumeListenerTest : PluginTestBase() {

    private var sips = 0
    private var lastBrew: BrewData? = null

    private fun watchSips() {
        server.pluginManager.registerEvents(
            object : Listener {
                @EventHandler
                fun onSipped(event: BrewSippedEvent) {
                    sips++
                    lastBrew = event.brew
                }
            },
            plugin
        )
    }

    /**
     * A drink that was divided into four sips and still holds two of them.
     */
    private fun dividedDrink(): ItemStack {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val portion = PortionState(null, 2, 4, mapOf("REGENERATION" to 1200, "RESISTANCE" to 1200))
        return plugin.beverages().createDrink(payload, QualityTier.ARTISAN, portion, recipe, null)
    }

    /**
     * A vessel that holds the last sip of a brew.
     */
    private fun vesselWithOneSip(): ItemStack {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        val preset = requireNotNull(plugin.vessels().byId("carafe"))
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val portion = PortionState("carafe", 1, 3, mapOf("REGENERATION" to 1200))
        return plugin.beverages().createDrink(payload, QualityTier.ARTISAN, portion, recipe, preset)
    }

    private fun consume(item: ItemStack): PlayerItemConsumeEvent {
        player.inventory.setItemInMainHand(item)
        val event = PlayerItemConsumeEvent(player, item, EquipmentSlot.HAND)
        server.pluginManager.callEvent(event)
        return event
    }

    @Test
    fun aDrinkWithMoreThanOneSipIsReplacedWithOneSipLess() {
        val event = consume(dividedDrink())

        val replacement = requireNotNull(event.replacement)
        val portion = portionOf(replacement)
        assertEquals(1, portion.sipsLeft)
        assertEquals(4, portion.sipsTotal)
    }

    @Test
    fun theReplacementShowsTheUpdatedPips() {
        val event = consume(dividedDrink())

        val lore = requireNotNull(event.replacement?.itemMeta as? org.bukkit.inventory.meta.PotionMeta)
            .lore()
            .orEmpty()
        val plain = lore.map { PlainTextComponentSerializer.plainText().serialize(it) }
        assertEquals("◉ ○ ○ ○", plain.last())
    }

    @Test
    fun aSipInTheOffHandIsAnsweredToo() {
        val drink = dividedDrink()
        player.inventory.setItemInOffHand(drink)
        val event = PlayerItemConsumeEvent(player, drink, EquipmentSlot.OFF_HAND)
        server.pluginManager.callEvent(event)

        assertNotNull(event.replacement)
        assertEquals(1, portionOf(requireNotNull(event.replacement)).sipsLeft)
    }

    @Test
    fun theLastSipOfAVesselLeavesTheEmptyVessel() {
        val event = consume(vesselWithOneSip())

        val replacement = requireNotNull(event.replacement)
        assertEquals(Material.GLASS_BOTTLE, replacement.type)
        val payload = requireNotNull(plugin.beverages().payloadOf(replacement))
        assertEquals("carafe", payload.vesselId())
        assertEquals(0, payload.sipsLeft())
    }

    @Test
    fun aStandardDrinkLeavesAPlainGlassBottle() {
        val event = consume(bottle())

        val replacement = requireNotNull(event.replacement)
        assertEquals(Material.GLASS_BOTTLE, replacement.type)
        assertNull(plugin.beverages().payloadOf(replacement))
    }

    @Test
    fun anEmptyVesselCarriesNoBrew() {
        val empty = vessel()

        assertEquals(Material.GLASS_BOTTLE, empty.type)
        val payload = requireNotNull(plugin.beverages().payloadOf(empty))
        assertNull(payload.recipeId)
        assertNull(payload.quality)
        assertEquals(0, payload.sipsLeft())
    }

    @Test
    fun anEmptyVesselCannotBeDrunk() {
        watchSips()

        val event = consume(vessel())

        assertTrue(event.isCancelled)
        assertNull(event.replacement)
        assertNotNull(player.nextActionBar())
        assertEquals(0, sips)
    }

    @Test
    fun anEmptyVesselPlaysTheDullTap() {
        consume(vessel())

        assertTrue(
            player.getHeardSounds().any { it.sound.contains("glass", ignoreCase = true) },
            player.getHeardSounds().toString()
        )
    }

    @Test
    fun aConsumedSipPublishesTheEvent() {
        watchSips()

        consume(dividedDrink())

        assertEquals(1, sips)
        assertEquals("honey_sweet_tea", requireNotNull(lastBrew).recipeId)
        assertEquals(player.uniqueId, requireNotNull(lastBrew).brewerUuid)
    }

    @Test
    fun theLastSipOfAVesselPublishesTheEventToo() {
        watchSips()

        consume(vesselWithOneSip())

        assertEquals(1, sips)
    }

    @Test
    fun anItemWithoutAPayloadPublishesNothing() {
        watchSips()

        consume(ItemStack(Material.POTION))

        assertEquals(0, sips)
        assertNull(lastBrew)
    }

    @Test
    fun anEmptyVesselPublishesNothing() {
        watchSips()

        consume(vessel())

        assertEquals(0, sips)
        assertTrue(plugin.beverages().payloadOf(vessel())?.recipeId == null)
    }

    @Test
    fun drinkingWaterPutsTheFireOut() {
        player.setFireTicks(200)

        consume(waterVessel(sipsLeft = 1))

        assertEquals(0, player.fireTicks)
    }

    @Test
    fun theLastPipOfWaterLeavesTheEmptyVessel() {
        val event = consume(waterVessel(sipsLeft = 1))

        val replacement = requireNotNull(event.replacement)
        assertEquals(Material.GLASS_BOTTLE, replacement.type)
        val payload = requireNotNull(plugin.beverages().payloadOf(replacement))
        assertEquals("carafe", payload.vesselId())
        assertEquals(0, payload.sipsLeft())
    }

    @Test
    fun aWaterVesselKeepsItsPips() {
        val event = consume(waterVessel(sipsLeft = 2))

        val replacement = requireNotNull(event.replacement)
        val portion = portionOf(replacement)
        assertTrue(portion.isWater)
        assertEquals(1, portion.sipsLeft)
    }

    @Test
    fun waterCarriesNoEffect() {
        val vessel = waterVessel(sipsLeft = 1)

        val meta = requireNotNull(vessel.itemMeta as? PotionMeta)
        assertTrue(meta.customEffects.isEmpty())
    }

    @Test
    fun waterPublishesNoSip() {
        watchSips()

        consume(waterVessel(sipsLeft = 1))

        assertEquals(0, sips)
    }
}

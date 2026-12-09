package com.server.brewing.listener

import com.server.brewing.PluginTestBase
import com.server.brewing.config.PortionState
import com.server.brewing.engine.QualityTier
import org.bukkit.Material
import org.bukkit.block.BlockFace
import org.bukkit.event.Event
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VesselTransferListenerTest : PluginTestBase() {

    private fun interact(): PlayerInteractEvent {
        val block = world.getBlockAt(0, 64, 0)
        return PlayerInteractEvent(
            player,
            Action.RIGHT_CLICK_BLOCK,
            player.inventory.itemInMainHand,
            block,
            BlockFace.SELF,
            EquipmentSlot.HAND
        )
    }

    private fun pour(bottle: ItemStack = bottle()) {
        player.inventory.setItemInOffHand(bottle)
        server.pluginManager.callEvent(interact())
    }

    @Test
    fun aBottleIsPouredIntoAnEmptyCarafe() {
        player.inventory.setItemInMainHand(vessel())

        pour()

        val portion = portionOf(player.inventory.itemInMainHand)
        assertEquals("carafe", portion.vesselId)
        assertEquals(2, portion.sipsLeft)
        assertEquals(2, portion.sipsTotal)
        assertEquals(Material.GLASS_BOTTLE, player.inventory.itemInOffHand.type)
    }

    @Test
    fun aVesselIsFilledToItsLimit() {
        player.inventory.setItemInMainHand(vessel())

        pour()
        pour()

        val portion = portionOf(player.inventory.itemInMainHand)
        assertEquals(4, portion.sipsLeft)
        assertEquals(4, portion.sipsTotal)
    }

    @Test
    fun aPourThatWouldOverflowIsRefused() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        pour()
        val filled = player.inventory.itemInMainHand.clone()

        pour(bottle())

        assertEquals(4, portionOf(player.inventory.itemInMainHand).sipsLeft)
        assertEquals(Material.POTION, player.inventory.itemInOffHand.type)
        assertTrue(filled.isSimilar(player.inventory.itemInMainHand))
        assertNotNull(player.nextActionBar())
    }

    @Test
    fun aPourOfAnotherRecipeIsRefused() {
        player.inventory.setItemInMainHand(vessel())
        pour()

        pour(bottle("ember_tonic"))

        assertEquals(2, portionOf(player.inventory.itemInMainHand).sipsLeft)
        assertEquals(Material.POTION, player.inventory.itemInOffHand.type)
        assertNotNull(player.nextActionBar())
    }

    @Test
    fun aPourOfAnotherQualityIsRefused() {
        player.inventory.setItemInMainHand(vessel())
        pour()

        pour(bottle(tier = QualityTier.WEAK))

        assertEquals(2, portionOf(player.inventory.itemInMainHand).sipsLeft)
        assertEquals(Material.POTION, player.inventory.itemInOffHand.type)
        assertNotNull(player.nextActionBar())
    }

    @Test
    fun aVesselIsDecantedIntoABottle() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        pour()
        player.inventory.setItemInOffHand(ItemStack(Material.GLASS_BOTTLE))

        server.pluginManager.callEvent(interact())

        val bottlePortion = portionOf(player.inventory.itemInOffHand)
        assertNull(bottlePortion.vesselId)
        assertEquals(2, bottlePortion.sipsLeft)
        assertEquals(2, bottlePortion.sipsTotal)
        val vesselPortion = portionOf(player.inventory.itemInMainHand)
        assertEquals(2, vesselPortion.sipsLeft)
        assertEquals(4, vesselPortion.sipsTotal)
    }

    @Test
    fun theLastSipsAreDecanted() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        player.inventory.setItemInOffHand(ItemStack(Material.GLASS_BOTTLE))

        server.pluginManager.callEvent(interact())

        assertEquals(2, portionOf(player.inventory.itemInOffHand).sipsLeft)
        assertEquals(0, portionOf(player.inventory.itemInMainHand).sipsLeft)
    }

    @Test
    fun anEmptyVesselIsNotDecanted() {
        player.inventory.setItemInMainHand(vessel())
        player.inventory.setItemInOffHand(ItemStack(Material.GLASS_BOTTLE))

        server.pluginManager.callEvent(interact())

        assertEquals(Material.GLASS_BOTTLE, player.inventory.itemInOffHand.type)
        assertEquals(0, portionOf(player.inventory.itemInMainHand).sipsLeft)
    }

    @Test
    fun aVesselInTheMainHandNeverReachesTheBrewingStation() {
        world.getBlockAt(0, 64, 0).type = Material.WATER_CAULDRON
        world.getBlockAt(0, 63, 0).type = Material.MAGMA_BLOCK
        player.inventory.setItemInMainHand(vessel())

        val event = interact()
        server.pluginManager.callEvent(event)

        assertEquals(Event.Result.DENY, event.useInteractedBlock())
        assertTrue(plugin.sessions().all().isEmpty())
        // The station never answered, so it never showed its own refusal.
        assertNull(player.nextActionBar())
    }

    @Test
    fun noCraftingRecipeMovesLiquid() {
        val recipes = server.recipeIterator()
        var index = 0
        while (recipes.hasNext()) {
            val recipe = recipes.next()
            val payload = plugin.beverages().payloadOf(recipe.result)
            assertNull(payload?.recipeId, "the recipe $index moves a brew")
            assertEquals(0, payload?.sipsLeft() ?: 0, "the recipe $index moves sips")
            index++
        }
    }

    @Test
    fun aBottleIsPouredIntoAVesselOfTheOtherHand() {
        player.inventory.setItemInMainHand(bottle())
        player.inventory.setItemInOffHand(vessel())

        server.pluginManager.callEvent(interact())

        val portion = portionOf(player.inventory.itemInOffHand)
        assertEquals("carafe", portion.vesselId)
        assertEquals(2, portion.sipsLeft)
        assertEquals(Material.GLASS_BOTTLE, player.inventory.itemInMainHand.type)
    }

    @Test
    fun aVesselOfTheOtherHandIsDecantedIntoABottle() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        player.inventory.setItemInOffHand(player.inventory.itemInMainHand)
        player.inventory.setItemInMainHand(ItemStack(Material.GLASS_BOTTLE))

        server.pluginManager.callEvent(interact())

        val bottlePortion = portionOf(player.inventory.itemInMainHand)
        assertNull(bottlePortion.vesselId)
        assertEquals(2, bottlePortion.sipsLeft)
        assertEquals(0, portionOf(player.inventory.itemInOffHand).sipsLeft)
    }

    @Test
    fun aPartlyDrunkBottleIsRefused() {
        player.inventory.setItemInMainHand(vessel())
        player.inventory.setItemInOffHand(dividedBottle())

        server.pluginManager.callEvent(interact())

        assertEquals(0, portionOf(player.inventory.itemInMainHand).sipsLeft)
        assertEquals(Material.POTION, player.inventory.itemInOffHand.type)
        assertNotNull(player.nextActionBar())
    }

    @Test
    fun aStackOfBottlesLosesExactlyOneBottleToADecant() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        player.inventory.setItemInOffHand(ItemStack(Material.GLASS_BOTTLE, 3))

        server.pluginManager.callEvent(interact())

        assertEquals(Material.GLASS_BOTTLE, player.inventory.itemInOffHand.type)
        assertEquals(2, player.inventory.itemInOffHand.amount)
        val filled = player.inventory.contents.filterNotNull().firstOrNull { item ->
            val payload = plugin.beverages().payloadOf(item)
            payload?.recipeId != null && payload.vesselId() == null
        }
        assertNotNull(filled, "the decant did not fill a bottle")
        assertEquals(2, portionOf(requireNotNull(filled)).sipsLeft)
    }

    /**
     * A bottle that was already partly drunk.
     */
    private fun dividedBottle(): ItemStack {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val portion = PortionState(null, 1, 2, mapOf("REGENERATION" to 1200))
        return plugin.beverages().createDrink(payload, QualityTier.ARTISAN, portion, recipe, null)
    }
}

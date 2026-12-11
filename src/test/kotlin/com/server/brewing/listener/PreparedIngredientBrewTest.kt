package com.server.brewing.listener

import com.server.brewing.PluginTestBase
import com.server.brewing.config.Preparation
import com.server.brewing.state.BrewState
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Levelled
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/**
 * Brewing with a prepared ingredient: the machine speaks the full key of the
 * recipe, so a raw wheat never stands in for a crushed one.
 */
class PreparedIngredientBrewTest : PluginTestBase() {

    /**
     * A brewing station: a full cauldron over a magma block.
     */
    private fun station(): Block {
        val cauldron = world.getBlockAt(0, 64, 0)
        cauldron.type = Material.WATER_CAULDRON
        val data = requireNotNull(cauldron.blockData as? Levelled)
        data.level = 3
        cauldron.blockData = data
        world.getBlockAt(0, 63, 0).type = Material.MAGMA_BLOCK
        return cauldron
    }

    private fun interact(block: Block) {
        val event = PlayerInteractEvent(
            player,
            Action.RIGHT_CLICK_BLOCK,
            player.inventory.itemInMainHand,
            block,
            BlockFace.SELF,
            EquipmentSlot.HAND
        )
        server.pluginManager.callEvent(event)
    }

    /**
     * The prepared item of a tag, as the preparation registry builds it.
     */
    private fun prepared(tag: String): ItemStack {
        val preparation = requireNotNull(plugin.preparations().byTag(tag)) { "unknown preparation: $tag" }
        return plugin.preparations().resultOf(preparation)
    }

    @Test
    fun aPreparedWheatOpensTheSession() {
        val cauldron = station()
        player.inventory.setItemInMainHand(prepared("wheat_crushed"))

        interact(cauldron)

        val context = requireNotNull(plugin.sessions().at(cauldron))
        assertEquals(listOf("WHEAT:crushed"), context.ingredients())
        assertEquals(Material.AIR, player.inventory.itemInMainHand.type)
    }

    @Test
    fun aPreparedWheatAndHoneyLockTheCrushedTea() {
        val cauldron = station()
        player.inventory.setItemInMainHand(prepared("wheat_crushed"))
        interact(cauldron)

        // The guard against a mouse bounce is only there for the server, not
        // for the test.
        requireNotNull(plugin.sessions().at(cauldron)).markInput(0L)
        player.inventory.setItemInMainHand(ItemStack(Material.HONEY_BOTTLE))
        interact(cauldron)

        val context = requireNotNull(plugin.sessions().at(cauldron))
        assertEquals("crushed_honey_tea", context.recipe()?.id)
        assertEquals(listOf("WHEAT:crushed", "HONEY_BOTTLE"), context.ingredients())
    }

    @Test
    fun theRawWheatIsNoIngredient() {
        val cauldron = station()
        player.inventory.setItemInMainHand(ItemStack(Material.WHEAT))

        interact(cauldron)

        assertNull(plugin.sessions().at(cauldron))
        assertEquals(Material.WHEAT, player.inventory.itemInMainHand.type)
    }

    @Test
    fun theRawWheatNeverLocksTheCrushedTea() {
        val cauldron = station()
        player.inventory.setItemInMainHand(ItemStack(Material.WHEAT))

        interact(cauldron)

        assertNull(plugin.sessions().at(cauldron)?.recipe())
    }

    @Test
    fun aPreparedWheatTwiceRuinsTheBatch() {
        val cauldron = station()
        player.inventory.setItemInMainHand(prepared("wheat_crushed"))
        interact(cauldron)

        requireNotNull(plugin.sessions().at(cauldron)).markInput(0L)
        player.inventory.setItemInMainHand(prepared("wheat_crushed"))
        interact(cauldron)

        val context = requireNotNull(plugin.sessions().at(cauldron))
        assertEquals(BrewState.RUINED, context.state())
    }

    @Test
    fun theKeyOfThePreparedItemNamesItsPreparation() {
        val item = prepared("wheat_crushed")

        assertEquals("WHEAT:crushed", plugin.matcher().keyOf(item))
    }

    @Test
    fun aPreparedItemWithAnUnknownTagIsNoIngredient() {
        val preparation = Preparation(
            material = Material.APPLE,
            kind = Preparation.Kind.CRUSHED,
            stations = listOf(Preparation.Station.CRAFTING_TABLE),
            tag = "apple_crushed",
            itemModel = null
        )
        val item = plugin.preparations().resultOf(preparation)

        // The registry knows no apple_crushed, so the item stays foreign.
        assertNull(plugin.matcher().keyOf(item))
    }
}

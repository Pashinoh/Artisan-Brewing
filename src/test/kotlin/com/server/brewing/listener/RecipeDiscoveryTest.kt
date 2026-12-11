package com.server.brewing.listener

import com.server.brewing.PluginTestBase
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.block.data.Levelled
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RecipeDiscoveryTest : PluginTestBase() {

    private fun buildStation(): org.bukkit.block.Block {
        val cauldron = world.getBlockAt(0, 64, 0)
        cauldron.type = Material.WATER_CAULDRON
        val cauldronData = cauldron.blockData as Levelled
        cauldronData.level = 3
        cauldron.blockData = cauldronData

        val magma = world.getBlockAt(0, 63, 0)
        magma.type = Material.MAGMA_BLOCK

        return cauldron
    }

    private fun interactWith(block: org.bukkit.block.Block) {
        player.inventory.setItemInMainHand(ItemStack(Material.WATER_BUCKET))
        val event = PlayerInteractEvent(
            player,
            Action.RIGHT_CLICK_BLOCK,
            player.inventory.itemInMainHand,
            block,
            org.bukkit.block.BlockFace.SELF,
            EquipmentSlot.HAND
        )
        server.pluginManager.callEvent(event)
    }

    @Test
    fun firstInteractionWithBrewingStationDiscoversRecipes() {
        val cauldron = buildStation()
        interactWith(cauldron)

        val keys = player.discoveredRecipes
        val artisanKeys = keys.filter { it.namespace == "artisanbrewing" }
        assertTrue(artisanKeys.isNotEmpty(), "Should have discovered artisanbrewing recipes")

        val vesselKeys = artisanKeys.filter { it.key.startsWith("vessel_") }
        val prepKeys = artisanKeys.filter { it.key.startsWith("prep_") }

        assertTrue(vesselKeys.isNotEmpty(), "Should have discovered vessel_ recipes")
        assertTrue(prepKeys.isNotEmpty(), "Should have discovered prep_ recipes")
    }

    @Test
    fun secondInteractionDiscoversNothingAgain() {
        val cauldron = buildStation()

        val initialCount = player.discoveredRecipes.size

        interactWith(cauldron)

        val afterFirstCount = player.discoveredRecipes.size
        assertTrue(afterFirstCount > initialCount, "First interaction should discover recipes")

        interactWith(cauldron)

        val afterSecondCount = player.discoveredRecipes.size
        assertEquals(afterFirstCount, afterSecondCount, "Second interaction should not discover more recipes")
    }

    @Test
    fun theDiscoveryFlagLiveInPlayerPersistentDataContainer() {
        buildStation()

        val container = player.persistentDataContainer
        val discoveryKey = requireNotNull(NamespacedKey.fromString("artisanbrewing:recipes_discovered"))

        assertFalse(container.has(discoveryKey, PersistentDataType.BYTE),
            "Initially, discovery flag should not exist")

        val cauldron = world.getBlockAt(0, 64, 0)
        cauldron.type = Material.WATER_CAULDRON
        val cauldronData = cauldron.blockData as Levelled
        cauldronData.level = 3
        cauldron.blockData = cauldronData

        interactWith(cauldron)

        assertTrue(container.has(discoveryKey, PersistentDataType.BYTE),
            "After interaction, discovery flag should exist")

        val value = container.get(discoveryKey, PersistentDataType.BYTE)
        assertEquals(1.toByte(), value, "Discovery flag should be set to 1")
    }
}
package com.server.brewing

import io.papermc.paper.datacomponent.DataComponentTypes
import java.io.File
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VesselConfigAndRecipesTest : PluginTestBase() {

    private fun key(id: String): NamespacedKey =
        requireNotNull(NamespacedKey.fromString("artisanbrewing:vessel_$id"))

    private fun writeVesselFile(text: String) {
        File(plugin.dataFolder, "vessels.yml").writeText(text)
    }

    @Test
    fun theVesselFileIsWrittenIntoTheDataFolder() {
        assertTrue(
            File(plugin.dataFolder, "vessels.yml").exists(),
            "The data folder holds no vessels.yml."
        )
    }

    @Test
    fun aReloadPicksUpAChangedVesselFile() {
        writeVesselFile(
            """
            vessels:
              - id: jug
                display_name: "Jug"
                max_sips: 3
                sips_per_bottle: 1
                ingredients: [GLASS_BOTTLE]
            """.trimIndent()
        )

        plugin.reload()

        assertEquals(listOf("jug"), plugin.vessels().ids().toList())
    }

    @Test
    fun everyPresetHasACraftingRecipe() {
        for (preset in plugin.vessels().all()) {
            assertNotNull(
                server.getRecipe(key(preset.id)),
                "The preset '${preset.id}' has no recipe."
            )
        }
    }

    @Test
    fun theRecipeOfARemovedPresetIsGoneAfterAReload() {
        writeVesselFile(
            """
            vessels:
              - id: carafe
                display_name: "Carafe"
                max_sips: 4
                sips_per_bottle: 2
                ingredients: [GLASS_BOTTLE, AMETHYST_SHARD]
            """.trimIndent()
        )

        plugin.reload()

        assertNotNull(server.getRecipe(key("carafe")))
        assertNull(server.getRecipe(key("travelers_flask")))
    }

    @Test
    fun noVesselRecipeIsLeftAfterADisable() {
        server.pluginManager.disablePlugin(plugin)

        assertNull(server.getRecipe(key("carafe")))
        assertNull(server.getRecipe(key("travelers_flask")))
    }

    @Test
    fun anEmptyVesselNeverStacks() {
        val item = vessel()

        assertEquals(1, item.getData(DataComponentTypes.MAX_STACK_SIZE))
    }

    @Test
    fun aFilledVesselNeverStacks() {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        val preset = requireNotNull(plugin.vessels().byId("carafe"))
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val portion = com.server.brewing.config.PortionState(
            "carafe",
            2,
            2,
            mapOf("REGENERATION" to 1200)
        )

        val filled = plugin.beverages().createDrink(
            payload,
            com.server.brewing.engine.QualityTier.ARTISAN,
            portion,
            recipe,
            preset
        )

        assertEquals(1, filled.getData(DataComponentTypes.MAX_STACK_SIZE))
    }

    @Test
    fun theEmptyVesselOfARecipeIsAPotion() {
        val item = vessel()

        assertEquals(Material.POTION, item.type)
        assertEquals("carafe", plugin.beverages().payloadOf(item)?.vesselId())
    }
}

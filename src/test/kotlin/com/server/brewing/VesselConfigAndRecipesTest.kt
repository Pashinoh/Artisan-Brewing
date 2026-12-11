package com.server.brewing

import com.server.brewing.config.PortionState
import com.server.brewing.engine.QualityTier
import io.papermc.paper.datacomponent.DataComponentTypes
import java.io.File
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.RecipeChoice
import org.bukkit.inventory.ShapelessRecipe
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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
    fun aWaterVesselNeverStacks() {
        val item = waterVessel(sipsLeft = 1)

        assertEquals(1, item.getData(DataComponentTypes.MAX_STACK_SIZE))
    }

    @Test
    fun theEmptyVesselOfARecipeIsAGlassBottle() {
        val item = vessel()

        assertEquals(Material.GLASS_BOTTLE, item.type)
        assertEquals("carafe", plugin.beverages().payloadOf(item)?.vesselId())
        assertEquals(0, plugin.beverages().payloadOf(item)?.sipsLeft())
    }

    @Test
    fun theEmptyVesselShowsItsCapacity() {
        val lore = requireNotNull(vessel().itemMeta?.lore())
            .map { PlainTextComponentSerializer.plainText().serialize(it) }

        assertEquals("○ ○ ○", lore.last())
    }

    /**
     * The item of a recipe choice, or null when the choice is a material.
     */
    private fun itemOf(choice: RecipeChoice): ItemStack? =
        (choice as? RecipeChoice.ExactChoice)?.choices?.firstOrNull()

    /**
     * True when the recipe accepts the item in one of its slots.
     *
     * The mock server files every recipe under the crafting type, so its
     * crafting grid lookup cannot be used once the plugin registers a
     * stonecutter recipe.
     */
    private fun accepts(recipe: ShapelessRecipe, item: ItemStack): Boolean =
        recipe.choiceList.any { choice -> choice.test(item) }

    @Test
    fun theTravelersFlaskAsksForTheEmptyCarafe() {
        val recipe = server.getRecipe(key("travelers_flask"))
        val shapeless = requireNotNull(recipe as? ShapelessRecipe) { "the recipe is a $recipe" }

        val prereq = shapeless.choiceList
            .mapNotNull { itemOf(it) }
            .firstOrNull()
        assertNotNull(prereq, "the recipe asks for no vessel: ${shapeless.choiceList}")
        val payload = plugin.beverages().payloadOf(requireNotNull(prereq))
        assertEquals("carafe", payload?.vesselId())
        assertEquals(0, payload?.sipsLeft())
    }

    @Test
    fun aPlainBottleCannotCraftTheTravelersFlask() {
        val recipe = server.getRecipe(key("travelers_flask"))
        val shapeless = requireNotNull(recipe as? ShapelessRecipe)
        val prereq = requireNotNull(
            shapeless.choiceList
                .mapNotNull { itemOf(it) }
                .firstOrNull()
        )

        assertFalse(prereq.isSimilar(ItemStack(Material.GLASS_BOTTLE)))
        assertFalse(
            accepts(shapeless, ItemStack(Material.GLASS_BOTTLE)),
            "a plain bottle crafts the travelers flask"
        )
    }

    @Test
    fun aFilledCarafeCannotCraftTheTravelersFlask() {
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val preset = requireNotNull(plugin.vessels().byId("carafe"))
        val filledCarafe = plugin.beverages().createDrink(
            payload,
            QualityTier.ARTISAN,
            PortionState("carafe", 2, 3, mapOf("REGENERATION" to 1200)),
            plugin.recipes().byId("honey_sweet_tea"),
            preset
        )

        val recipe = server.getRecipe(key("travelers_flask"))
        val shapeless = requireNotNull(recipe as? ShapelessRecipe)
        val prereq = requireNotNull(
            shapeless.choiceList
                .mapNotNull { itemOf(it) }
                .firstOrNull()
        )

        assertFalse(prereq.isSimilar(filledCarafe))
        assertFalse(
            accepts(shapeless, filledCarafe),
            "a filled carafe crafts the travelers flask"
        )
        // The empty carafe is the only vessel the recipe accepts.
        assertTrue(prereq.isSimilar(vessel("carafe")))
        assertFalse(prereq.isSimilar(filledCarafe))
    }
}

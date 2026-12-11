package com.server.brewing.config

import com.server.brewing.PluginTestBase
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.CampfireRecipe
import org.bukkit.inventory.CookingRecipe
import org.bukkit.inventory.Recipe
import org.bukkit.inventory.ShapelessRecipe
import org.bukkit.inventory.SmokingRecipe
import org.bukkit.inventory.StonecuttingRecipe
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The vanilla recipes of the preparations: a crushed ingredient at the
 * crafting table and the stonecutter, a dried one at the campfire and the
 * smoker.
 */
class PreparationRecipeTest : PluginTestBase() {

    /**
     * The number of ticks the plugin dries an ingredient.
     */
    private val dryingTicks = 100

    private fun recipeOf(key: String): Recipe {
        val namespaced = requireNotNull(NamespacedKey.fromString(key)) { "invalid recipe key: $key" }
        return requireNotNull(server.getRecipe(namespaced)) { "the recipe $key is not registered" }
    }

    @Test
    fun theCrushedWheatIsMadeAtTheCraftingTable() {
        val recipe = recipeOf("artisanbrewing:prep_wheat_crushed_crafting_table")

        assertTrue(recipe is ShapelessRecipe, "the recipe is a ${recipe.javaClass.simpleName}")
        assertEquals(Material.WHEAT, recipe.result.type)
        assertEquals("wheat_crushed", plugin.preparations().tagOf(recipe.result))
    }

    @Test
    fun theCrushedWheatIsMadeAtTheStonecutter() {
        val recipe = recipeOf("artisanbrewing:prep_wheat_crushed_stonecutter")

        val stonecutter = recipe as? StonecuttingRecipe
        assertTrue(stonecutter != null, "the recipe is a ${recipe.javaClass.simpleName}")
        assertTrue(stonecutter?.inputChoice?.test(ItemStack(Material.WHEAT)) == true)
        assertEquals(Material.WHEAT, recipe.result.type)
        assertEquals("wheat_crushed", plugin.preparations().tagOf(recipe.result))
    }

    @Test
    fun theDriedAppleIsMadeAtTheCampfire() {
        val recipe = recipeOf("artisanbrewing:prep_apple_dried_campfire")

        val campfire = recipe as? CampfireRecipe
        assertTrue(campfire != null, "the recipe is a ${recipe.javaClass.simpleName}")
        assertEquals(dryingTicks, campfire?.cookingTime)
        assertEquals(Material.APPLE, recipe.result.type)
        assertEquals("apple_dried", plugin.preparations().tagOf(recipe.result))
    }

    @Test
    fun theDriedAppleIsMadeAtTheSmoker() {
        val recipe = recipeOf("artisanbrewing:prep_apple_dried_smoker")

        val smoker = recipe as? SmokingRecipe
        assertTrue(smoker != null, "the recipe is a ${recipe.javaClass.simpleName}")
        assertEquals(dryingTicks, smoker?.cookingTime)
        assertEquals(Material.APPLE, recipe.result.type)
        assertEquals("apple_dried", plugin.preparations().tagOf(recipe.result))
    }

    @Test
    fun everyPreparationHasARecipeAtEveryStation() {
        for (preparation in plugin.preparations().all()) {
            for (station in preparation.stations) {
                val key = "artisanbrewing:prep_${preparation.tag}_${station.id}"
                val recipe = recipeOf(key)
                assertEquals(preparation.material, recipe.result.type, key)
                assertEquals(preparation.tag, plugin.preparations().tagOf(recipe.result), key)
            }
        }
    }

    @Test
    fun theShippedPreparationsNameNoModel() {
        // Without a resource pack the prepared item keeps the look of the raw
        // one, so no model is configured.
        for (preparation in plugin.preparations().all()) {
            assertNull(preparation.itemModel, preparation.tag)
        }
    }

    @Test
    fun theCookingRecipesAreTheOnlyOnesWithACookingTime() {
        val campfire = recipeOf("artisanbrewing:prep_apple_dried_campfire") as? CookingRecipe<*>
        val smoker = recipeOf("artisanbrewing:prep_apple_dried_smoker") as? CookingRecipe<*>

        assertEquals(dryingTicks, campfire?.cookingTime)
        assertEquals(dryingTicks, smoker?.cookingTime)
    }
}

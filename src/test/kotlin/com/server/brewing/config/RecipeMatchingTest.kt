package com.server.brewing.config

import com.server.brewing.config.RecipeRegistry.Match
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Unit tests for ingredient matching rules from task 6.3, without server.
 */
class RecipeMatchingTest {

    private fun registry(): RecipeRegistry {
        val yaml = YamlConfiguration()
        yaml.loadFromString(
            """
            recipes:
              - id: tea
                ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                ideal_time_seconds: 60
                window_seconds: 15
                color_hex: "#E0A33C"
              - id: tonic
                ingredients: [NETHER_WART, GLOWSTONE_DUST]
                ideal_time_seconds: 90
                window_seconds: 20
                color_hex: "#B03A2E"
            """.trimIndent()
        )
        return RecipeRegistry().apply { load(yaml) }
    }

    @Test
    fun firstValidIngredientOpensSession() {
        assertEquals(Match.ACCEPTED, registry().evaluate(emptyList(), "HONEY_BOTTLE").match)
    }

    @Test
    fun secondIngredientInOrderLocksRecipe() {
        val result = registry().evaluate(listOf("HONEY_BOTTLE"), "SWEET_BERRIES")

        assertEquals(Match.COMPLETE, result.match)
        assertEquals("tea", requireNotNull(result.recipe).id)
    }

    @Test
    fun wrongIngredientMidOrderBecomesMismatch() {
        val result = registry().evaluate(listOf("HONEY_BOTTLE"), "GLOWSTONE_DUST")

        assertEquals(Match.MISMATCH, result.match)
    }

    @Test
    fun thirdIngredientOnTwoIngredientRecipeBecomesMismatch() {
        val result = registry().evaluate(
            listOf("HONEY_BOTTLE", "SWEET_BERRIES"),
            "NETHER_WART"
        )

        assertEquals(Match.MISMATCH, result.match)
    }

    @Test
    fun nonIngredientMaterialCannotOpenSession() {
        assertEquals(Match.NOT_INGREDIENT, registry().evaluate(emptyList(), "DIRT").match)
    }

    @Test
    fun nonIngredientMaterialStillRuinsRunningSession() {
        val result = registry().evaluate(listOf("HONEY_BOTTLE"), "DIRT")

        assertEquals(Match.NOT_INGREDIENT, result.match)
    }

    @Test
    fun aPreparedIngredientLocksItsRecipe() {
        val prepared = registryWithPrepared()

        val result = prepared.evaluate(listOf("WHEAT:crushed"), "HONEY_BOTTLE")

        assertEquals(Match.COMPLETE, result.match)
        assertEquals("ground_tea", requireNotNull(result.recipe).id)
    }

    @Test
    fun theRawItemNeverLocksThePreparedRecipe() {
        val prepared = registryWithPrepared()

        // The raw wheat never continues the crushed recipe: the honey bottle
        // that follows it finds no recipe and the batch is ruined.
        val result = prepared.evaluate(listOf("WHEAT"), "HONEY_BOTTLE")

        assertEquals(Match.MISMATCH, result.match)
        assertNull(result.recipe)
    }

    @Test
    fun theRawVariantOfAPreparedIngredientStaysInThePool() {
        val prepared = registryWithBothVariants()

        assertTrue(prepared.isIngredient("WHEAT"))
        assertTrue(prepared.isIngredient("WHEAT:crushed"))
        assertFalse(prepared.isIngredient("WHEAT:dried"))
    }

    /**
     * A registry with one prepared recipe.
     */
    private fun registryWithPrepared(): RecipeRegistry {
        val yaml = YamlConfiguration()
        yaml.loadFromString(
            """
            recipes:
              - id: ground_tea
                ingredients: [WHEAT:crushed, HONEY_BOTTLE]
                ideal_time_seconds: 60
                window_seconds: 15
                color_hex: "#E0A33C"
            """.trimIndent()
        )
        return RecipeRegistry().apply { load(yaml) }
    }

    /**
     * A registry with one raw and one prepared recipe.
     */
    private fun registryWithBothVariants(): RecipeRegistry {
        val yaml = YamlConfiguration()
        yaml.loadFromString(
            """
            recipes:
              - id: ground_tea
                ingredients: [WHEAT:crushed, HONEY_BOTTLE]
                ideal_time_seconds: 60
                window_seconds: 15
                color_hex: "#E0A33C"
              - id: raw_tea
                ingredients: [WHEAT, HONEY_BOTTLE]
                ideal_time_seconds: 60
                window_seconds: 15
                color_hex: "#E0A33C"
            """.trimIndent()
        )
        return RecipeRegistry().apply { load(yaml) }
    }
}

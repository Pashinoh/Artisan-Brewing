package com.server.brewing.config

import com.server.brewing.config.RecipeRegistry.Match
import org.bukkit.Material
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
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
        assertEquals(Match.ACCEPTED, registry().evaluate(emptyList(), Material.HONEY_BOTTLE).match)
    }

    @Test
    fun secondIngredientInOrderLocksRecipe() {
        val result = registry().evaluate(listOf(Material.HONEY_BOTTLE), Material.SWEET_BERRIES)

        assertEquals(Match.COMPLETE, result.match)
        assertEquals("tea", requireNotNull(result.recipe).id)
    }

    @Test
    fun wrongIngredientMidOrderBecomesMismatch() {
        val result = registry().evaluate(listOf(Material.HONEY_BOTTLE), Material.GLOWSTONE_DUST)

        assertEquals(Match.MISMATCH, result.match)
    }

    @Test
    fun thirdIngredientOnTwoIngredientRecipeBecomesMismatch() {
        val result = registry().evaluate(
            listOf(Material.HONEY_BOTTLE, Material.SWEET_BERRIES),
            Material.NETHER_WART
        )

        assertEquals(Match.MISMATCH, result.match)
    }

    @Test
    fun nonIngredientMaterialCannotOpenSession() {
        assertEquals(Match.NOT_INGREDIENT, registry().evaluate(emptyList(), Material.DIRT).match)
    }

    @Test
    fun nonIngredientMaterialStillRuinsRunningSession() {
        val result = registry().evaluate(listOf(Material.HONEY_BOTTLE), Material.DIRT)

        assertEquals(Match.NOT_INGREDIENT, result.match)
    }
}

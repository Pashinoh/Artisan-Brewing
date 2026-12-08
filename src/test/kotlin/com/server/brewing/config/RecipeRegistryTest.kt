package com.server.brewing.config

import com.server.brewing.config.RecipeRegistry.Match
import org.bukkit.Material
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RecipeRegistryTest {

    private fun yaml(content: String): YamlConfiguration {
        val configuration = YamlConfiguration()
        configuration.loadFromString(content)
        return configuration
    }

    @Test
    fun presetWithoutAmbiguityLoadsEntirely() {
        val registry = RecipeRegistry()
        val result = registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    display_name: "Tea"
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                  - id: tonic
                    display_name: "Tonic"
                    ingredients: [NETHER_WART, GLOWSTONE_DUST]
                    ideal_time_seconds: 90
                    window_seconds: 20
                    color_hex: "#B03A2E"
                """.trimIndent()
            )
        )

        assertTrue(result.errors.isEmpty()) { "error: ${result.errors}" }
        assertEquals(2, result.recipes.size)
    }

    @Test
    fun presetWithPrefixIsRejectedAndNamesBothIds() {
        val registry = RecipeRegistry()
        val result = registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                  - id: herbal_tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES, GLOW_BERRIES]
                    ideal_time_seconds: 90
                    window_seconds: 20
                    color_hex: "#8E7CC3"
                """.trimIndent()
            )
        )

        assertEquals(0, result.recipes.size)
        assertEquals(1, result.errors.size)
        val error = result.errors[0]
        assertTrue(error.contains("tea"), error)
        assertTrue(error.contains("herbal_tea"), error)
    }

    @Test
    fun duplicateIdIsRejected() {
        val registry = RecipeRegistry()
        val result = registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                  - id: tea
                    ingredients: [NETHER_WART, GLOWSTONE_DUST]
                    ideal_time_seconds: 90
                    window_seconds: 20
                    color_hex: "#B03A2E"
                """.trimIndent()
            )
        )

        assertEquals(1, result.recipes.size)
        assertEquals(1, result.errors.size)
        assertTrue(result.errors[0].contains("tea"), result.errors[0])
    }

    @Test
    fun unknownMaterialIsRejected() {
        val registry = RecipeRegistry()
        val result = registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE, CHAMOMILE]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                """.trimIndent()
            )
        )

        assertEquals(0, result.recipes.size)
        assertTrue(result.errors[0].contains("CHAMOMILE"), result.errors[0])
    }

    @Test
    fun ingredientCountOutsideRangeIsRejected() {
        val tooFew = RecipeRegistry().load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                """.trimIndent()
            )
        )
        val result = RecipeRegistry().load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES, GLOW_BERRIES, PINK_PETALS]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                """.trimIndent()
            )
        )

        assertEquals(0, tooFew.recipes.size)
        assertEquals(0, result.recipes.size)
    }

    @Test
    fun invalidDurationIsRejected() {
        val registry = RecipeRegistry()
        val result = registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 0
                    window_seconds: -5
                    color_hex: "#E0A33C"
                """.trimIndent()
            )
        )

        assertEquals(0, result.recipes.size)
        assertEquals(1, result.errors.size)
    }

    @Test
    fun corruptFileDoesNotStopValidRecipes() {
        val registry = RecipeRegistry()
        val result = registry.load(
            yaml(
                """
                recipes:
                  - id: corrupted
                    ingredients: [HONEY_BOTTLE, CHAMOMILE]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                  - id: tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                """.trimIndent()
            )
        )

        assertEquals(1, result.recipes.size)
        assertTrue(result.recipes.containsKey("tea"))
    }

    @Test
    fun globalIngredientPoolContainsOnlyAcceptedRecipes() {
        val registry = RecipeRegistry()
        val result = registry.load(
            yaml(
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
        )

        assertEquals(2, result.recipes.size)
        assertEquals(
            setOf(
                Material.HONEY_BOTTLE,
                Material.SWEET_BERRIES,
                Material.NETHER_WART,
                Material.GLOWSTONE_DUST
            ),
            registry.globalIngredientPool
        )
    }

    @Test
    fun rejectedPresetContributesNothingToThePool() {
        val registry = RecipeRegistry()
        val result = registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                  - id: herbal_tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES, GLOW_BERRIES]
                    ideal_time_seconds: 90
                    window_seconds: 20
                    color_hex: "#8E7CC3"
                """.trimIndent()
            )
        )

        // Both presets are rejected because one ingredient list is a prefix of the other.
        assertEquals(0, result.recipes.size)
        assertTrue(registry.globalIngredientPool.isEmpty())
    }

    @Test
    fun poolKeepsTheAcceptedRecipeWhenOnlyOnePresetIsRejected() {
        val registry = RecipeRegistry()
        registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                  - id: herbal_tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES, GLOW_BERRIES]
                    ideal_time_seconds: 90
                    window_seconds: 20
                    color_hex: "#8E7CC3"
                  - id: tonic
                    ingredients: [NETHER_WART, GLOWSTONE_DUST]
                    ideal_time_seconds: 90
                    window_seconds: 20
                    color_hex: "#B03A2E"
                """.trimIndent()
            )
        )

        assertFalse(registry.globalIngredientPool.contains(Material.GLOW_BERRIES))
        assertTrue(registry.globalIngredientPool.contains(Material.NETHER_WART))
    }

    @Test
    fun isIngredientReturnsTrueForPoolMaterials() {
        val registry = RecipeRegistry()
        registry.load(
            yaml(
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
        )

        assertTrue(registry.isIngredient(Material.HONEY_BOTTLE))
        assertTrue(registry.isIngredient(Material.SWEET_BERRIES))
        assertTrue(registry.isIngredient(Material.NETHER_WART))
        assertTrue(registry.isIngredient(Material.GLOWSTONE_DUST))
    }

    @Test
    fun isIngredientReturnsFalseForNonPoolMaterials() {
        val registry = RecipeRegistry()
        registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                """.trimIndent()
            )
        )

        assertFalse(registry.isIngredient(Material.DIRT))
        assertFalse(registry.isIngredient(Material.NETHER_WART))
    }

    @Test
    fun evaluateReturnsNotIngredientForForeignMaterial() {
        val registry = RecipeRegistry()
        registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                """.trimIndent()
            )
        )

        val resultEmpty = registry.evaluate(emptyList(), Material.DIRT)
        assertEquals(Match.NOT_INGREDIENT, resultEmpty.match)

        val resultPartial = registry.evaluate(listOf(Material.HONEY_BOTTLE), Material.DIRT)
        assertEquals(Match.NOT_INGREDIENT, resultPartial.match)
    }

    @Test
    fun isValidPrefixAcceptsValidNextIngredient() {
        val registry = RecipeRegistry()
        registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                """.trimIndent()
            )
        )

        assertTrue(registry.isValidPrefix(listOf(Material.HONEY_BOTTLE)))
        assertTrue(registry.isValidPrefix(listOf(Material.HONEY_BOTTLE, Material.SWEET_BERRIES)))
    }

    @Test
    fun isValidPrefixAcceptsCompleteIngredientList() {
        val registry = RecipeRegistry()
        registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                """.trimIndent()
            )
        )

        assertTrue(registry.isValidPrefix(listOf(Material.HONEY_BOTTLE, Material.SWEET_BERRIES)))
    }

    @Test
    fun isValidPrefixRejectsWrongIngredient() {
        val registry = RecipeRegistry()
        registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                """.trimIndent()
            )
        )

        assertFalse(registry.isValidPrefix(listOf(Material.NETHER_WART)))
        assertFalse(registry.isValidPrefix(listOf(Material.SWEET_BERRIES)))
    }

    @Test
    fun isValidPrefixDoesNotMutateIngredientList() {
        val registry = RecipeRegistry()
        registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                """.trimIndent()
            )
        )

        val collected = mutableListOf(Material.HONEY_BOTTLE)
        registry.isValidPrefix(collected + Material.NETHER_WART)

        assertEquals(listOf(Material.HONEY_BOTTLE), collected)
        assertEquals(Match.COMPLETE, registry.evaluate(collected, Material.SWEET_BERRIES).match)
    }

    @Test
    fun emptyPrefixIsValid() {
        val registry = RecipeRegistry()
        registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                """.trimIndent()
            )
        )

        assertTrue(registry.isValidPrefix(emptyList()))
    }

    @Test
    fun recipeSpellColorMatchesRecipeColor() {
        val registry = RecipeRegistry()
        val result = registry.load(
            yaml(
                """
                recipes:
                  - id: tea
                    display_name: "Tea"
                    ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                    ideal_time_seconds: 60
                    window_seconds: 15
                    color_hex: "#E0A33C"
                """.trimIndent()
            )
        )

        val recipe = requireNotNull(result.recipes["tea"])
        assertEquals(recipe.color.red, recipe.spell.getColor().red)
        assertEquals(recipe.color.green, recipe.spell.getColor().green)
        assertEquals(recipe.color.blue, recipe.spell.getColor().blue)
        assertEquals(1.0f, recipe.spell.getPower())
    }
}

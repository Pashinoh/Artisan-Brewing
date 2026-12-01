package com.server.brewing.config

import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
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
}

package com.server.brewing.config

import java.io.InputStreamReader
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ShippedRecipesTest {

    @Test
    fun shippedRecipesLoadWithoutErrors() {
        val stream = requireNotNull(RecipeRegistry::class.java.getResourceAsStream("/recipes.yml"))
        val yaml = YamlConfiguration()
        yaml.load(InputStreamReader(stream))

        val registry = RecipeRegistry()
        val result = registry.load(yaml)

        assertTrue(result.errors.isEmpty(), "Expected no errors, but got: ${result.errors}")
        assertTrue(result.recipes.size in 5..8, "Expected 5-8 recipes, but got ${result.recipes.size}")
    }

    @Test
    fun recipesContainIngredientVariety() {
        val stream = requireNotNull(RecipeRegistry::class.java.getResourceAsStream("/recipes.yml"))
        val yaml = YamlConfiguration()
        yaml.load(InputStreamReader(stream))

        val registry = RecipeRegistry()
        val result = registry.load(yaml)

        val ingredientCounts = result.recipes.values.map { it.ingredients.size }
        assertTrue(ingredientCounts.contains(2), "Expected at least one recipe with 2 ingredients")
        assertTrue(ingredientCounts.contains(3), "Expected at least one recipe with 3 ingredients")
    }

    @Test
    fun idealTimesSpanSufficientRange() {
        val stream = requireNotNull(RecipeRegistry::class.java.getResourceAsStream("/recipes.yml"))
        val yaml = YamlConfiguration()
        yaml.load(InputStreamReader(stream))

        val registry = RecipeRegistry()
        val result = registry.load(yaml)

        val idealTimes = result.recipes.values.map { it.idealTimeSeconds }
        val range = idealTimes.maxOf { it } - idealTimes.minOf { it }
        assertTrue(range >= 45, "Expected ideal time range >= 45 seconds, but got $range")
    }

    @Test
    fun allRecipesHaveMultipleEffects() {
        val stream = requireNotNull(RecipeRegistry::class.java.getResourceAsStream("/recipes.yml"))
        val yaml = YamlConfiguration()
        yaml.load(InputStreamReader(stream))

        val registry = RecipeRegistry()
        val result = registry.load(yaml)

        for ((id, recipe) in result.recipes) {
            assertTrue(recipe.effects.size >= 2, "Recipe '$id' should have at least 2 effects, but has ${recipe.effects.size}")
        }
    }

    @Test
    fun aShippedRecipeNamesAPreparedIngredient() {
        val stream = requireNotNull(RecipeRegistry::class.java.getResourceAsStream("/recipes.yml"))
        val yaml = YamlConfiguration()
        yaml.load(InputStreamReader(stream))

        val registry = RecipeRegistry()
        val result = registry.load(yaml)

        val prepared = result.recipes.values.flatMap { it.ingredients }.filter { ":" in it }
        assertTrue(prepared.isNotEmpty(), "no shipped recipe names a prepared ingredient")
    }
}
package com.server.brewing.engine

import com.server.brewing.config.MessageConfig
import com.server.brewing.config.Recipe
import org.bukkit.Color
import org.bukkit.Material
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BeverageFactoryTest {

    private fun recipe(): Recipe = Recipe(
        "tea",
        "Tea",
        listOf(Material.HONEY_BOTTLE, Material.SWEET_BERRIES),
        60,
        15,
        Color.fromRGB(224, 163, 60),
        emptyList(),
        emptyList(),
        null,
        null
    )

    @Test
    fun artisanUsesFullRecipeColor() {
        assertEquals(recipe().color, colorFor(recipe(), QualityTier.ARTISAN))
    }

    @Test
    fun weakUsesPalerColor() {
        val result = colorFor(recipe(), QualityTier.WEAK)

        assertEquals(240, result.red)
        assertEquals(209, result.green)
        assertEquals(158, result.blue)
    }

    @Test
    fun burntUsesMurkyBrown() {
        assertEquals(Color.fromRGB(74, 59, 44), colorFor(recipe(), QualityTier.BURNT))
    }

    private fun colorFor(recipe: Recipe, tier: QualityTier): Color =
        BeverageFactory(MessageConfig()).colorFor(recipe, tier)
}

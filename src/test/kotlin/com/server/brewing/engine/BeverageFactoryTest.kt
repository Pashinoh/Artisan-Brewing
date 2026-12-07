package com.server.brewing.engine

import com.server.brewing.config.MessageConfig
import com.server.brewing.config.PotionEffectSpec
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
        listOf(
            PotionEffectSpec("REGENERATION", 60, 0),
            PotionEffectSpec("RESISTANCE", 30, 1)
        ),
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
    fun rawUsesTheSamePalerColorAsWeak() {
        assertEquals(colorFor(recipe(), QualityTier.WEAK), colorFor(recipe(), QualityTier.RAW))
    }

    @Test
    fun burntUsesMurkyBrown() {
        assertEquals(Color.fromRGB(74, 59, 44), colorFor(recipe(), QualityTier.BURNT))
    }

    @Test
    fun weakBrewCarriesOnlyTheFirstEffect() {
        val plan = BeverageFactory.effectPlan(recipe(), QualityTier.WEAK, 1.0)

        assertEquals(1, plan.size)
        assertEquals("REGENERATION", plan[0].type)
        assertEquals(600, plan[0].durationTicks)
    }

    @Test
    fun artisanBrewCarriesEveryEffect() {
        val plan = BeverageFactory.effectPlan(recipe(), QualityTier.ARTISAN, 1.0)

        assertEquals(2, plan.size)
        assertEquals("REGENERATION", plan[0].type)
        assertEquals(1200, plan[0].durationTicks)
        assertEquals("RESISTANCE", plan[1].type)
        assertEquals(600, plan[1].durationTicks)
    }

    @Test
    fun highPrecisionBrewExtendsEveryEffect() {
        val plan = BeverageFactory.effectPlan(recipe(), QualityTier.ARTISAN, 1.25)

        assertEquals(2, plan.size)
        assertEquals(1500, plan[0].durationTicks)
        assertEquals(750, plan[1].durationTicks)
    }

    @Test
    fun burntBrewCarriesOnlyNausea() {
        val plan = BeverageFactory.effectPlan(recipe(), QualityTier.BURNT, 1.0)

        assertEquals(1, plan.size)
        assertEquals("NAUSEA", plan[0].type)
    }

    @Test
    fun batchIndexIsAlwaysRecorded() {
        val ext = BeverageFactory.extensionEntries(2, false, 1.0)

        assertEquals(2, ext["batch_index"])
        assertEquals(null, ext["potency_bonus"])
    }

    @Test
    fun potencyBonusIsRecordedForHighPrecision() {
        val ext = BeverageFactory.extensionEntries(1, true, 1.25)

        assertEquals(1, ext["batch_index"])
        assertEquals(1.25, ext["potency_bonus"])
    }

    @Test
    fun spoiledBatchAlwaysYieldsTheBurntPotion() {
        assertEquals(QualityTier.BURNT, BeverageFactory.tierFor(true, QualityTier.ARTISAN))
        assertEquals(QualityTier.ARTISAN, BeverageFactory.tierFor(false, QualityTier.ARTISAN))

        val burntPlan = BeverageFactory.effectPlan(recipe(), QualityTier.BURNT, 1.0)
        assertEquals(1, burntPlan.size)
        assertEquals("NAUSEA", burntPlan[0].type)
    }

    private fun colorFor(recipe: Recipe, tier: QualityTier): Color =
        BeverageFactory(MessageConfig()).colorFor(recipe, tier)
}

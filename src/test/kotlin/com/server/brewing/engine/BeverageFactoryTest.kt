package com.server.brewing.engine

import com.server.brewing.config.MessageConfig
import com.server.brewing.config.PotionEffectSpec
import com.server.brewing.config.Recipe
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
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

    private fun recipeWithLore(): Recipe = Recipe(
        "tea",
        "Tea",
        listOf(Material.HONEY_BOTTLE, Material.SWEET_BERRIES),
        60,
        15,
        Color.fromRGB(224, 163, 60),
        listOf("<gray>Sweet and warm, perfect for the evening."),
        listOf(
            PotionEffectSpec("REGENERATION", 60, 0),
            PotionEffectSpec("RESISTANCE", 30, 1)
        ),
        null,
        null
    )

    private fun plainText(component: Component): String =
        PlainTextComponentSerializer.plainText().serialize(component)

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
        assertEquals(300, plan[0].durationTicks)
    }

    @Test
    fun rawTierPlanCarriesNauseaFor300Ticks() {
        val plan = BeverageFactory.effectPlan(recipe(), QualityTier.RAW, 1.0)

        assertEquals(1, plan.size)
        assertEquals("NAUSEA", plan[0].type)
        assertEquals(300, plan[0].durationTicks)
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

    @Test
    fun brewedItemHasFiveLoreLinesInOrder() {
        val factory = BeverageFactory(messages())
        val lore = factory.lore(recipeWithLore(), QualityTier.ARTISAN, 87, HeatSource.CAMPFIRE, "TestBrewer", false)

        assertEquals(5, lore.size)
        assertTrue(lore[0].hasDecoration(TextDecoration.ITALIC))
        assertEquals(Component.empty(), lore[1])
        assertEquals("Artisan • 87/100", plainText(lore[2]))
        assertEquals("Heat: Campfire", plainText(lore[3]))
        assertEquals("Brewed by TestBrewer", plainText(lore[4]))
        // Quality, heat, and brewer lines should not be italic
        assertFalse(lore[2].hasDecoration(TextDecoration.ITALIC))
        assertFalse(lore[3].hasDecoration(TextDecoration.ITALIC))
        assertFalse(lore[4].hasDecoration(TextDecoration.ITALIC))
    }

    @Test
    fun highPrecisionBonusAppendedToQualityLine() {
        val factory = BeverageFactory(messages())
        val lore = factory.lore(recipeWithLore(), QualityTier.ARTISAN, 87, HeatSource.CAMPFIRE, "TestBrewer", true)

        assertEquals(5, lore.size)
        assertEquals("Artisan • 87/100 (★ High Precision)", plainText(lore[2]))
    }

    @Test
    fun loreContainsNoCountdownSeconds() {
        val factory = BeverageFactory(messages())
        val lore = factory.lore(recipeWithLore(), QualityTier.ARTISAN, 87, HeatSource.CAMPFIRE, "TestBrewer", false)

        val countdownPattern = Regex("""\d+\s*s""")
        for (line in lore) {
            val text = plainText(line)
            assertFalse(countdownPattern.containsMatchIn(text), "Lore line should not contain seconds countdown: $text")
        }
    }

    @Test
    fun ruinedItemHasNoFlavorLineAndNoBlankLine() {
        val factory = BeverageFactory(messages())
        val lore = factory.lore(null, QualityTier.BURNT, 0, null, "TestBrewer", false)

        assertEquals(2, lore.size)
        assertEquals("Burnt Sludge • 0/100", plainText(lore[0]))
        assertEquals("Brewed by TestBrewer", plainText(lore[1]))
    }

    private fun colorFor(recipe: Recipe, tier: QualityTier): Color =
        BeverageFactory(MessageConfig()).colorFor(recipe, tier)

    private fun messages(): MessageConfig {
        val config = MessageConfig()
        val resourceStream = MessageConfig::class.java.getResourceAsStream("/messages.yml")
            ?: throw IllegalStateException("messages.yml not found on classpath")
        config.load(YamlConfiguration.loadConfiguration(resourceStream.bufferedReader()))
        return config
    }
}

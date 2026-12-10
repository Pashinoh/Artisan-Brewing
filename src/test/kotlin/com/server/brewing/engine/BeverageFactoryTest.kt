package com.server.brewing.engine

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.PortionState
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock

class BeverageFactoryTest {

    private lateinit var server: ServerMock
    private lateinit var plugin: BrewingPlugin
    private lateinit var player: PlayerMock

    @BeforeEach
    fun setUp() {
        server = MockBukkit.mock()
        plugin = MockBukkit.load(BrewingPlugin::class.java)
        player = server.addPlayer()
    }

    @AfterEach
    fun tearDown() {
        MockBukkit.unmock()
    }

    private fun bottle(): org.bukkit.inventory.ItemStack {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        return plugin.beverages().create(
            recipe,
            QualityTier.ARTISAN,
            97,
            player,
            HeatSource.CAMPFIRE,
            1,
            false,
            1.25,
            false
        )
    }

    @Test
    fun aDividedDrinkCarriesTheWholeDoseOfEveryEffect() {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val portion = PortionState(null, 2, 4, mapOf("REGENERATION" to 1200, "RESISTANCE" to 1200))

        val divided = plugin.beverages().createDrink(payload, QualityTier.ARTISAN, portion, recipe, null)

        val effects = requireNotNull(divided.itemMeta as? org.bukkit.inventory.meta.PotionMeta)
            .customEffects
        assertEquals(2, effects.size)
        for (effect in effects) {
            // A sip is one full dose, so the duration is never cut.
            assertEquals(1200, effect.duration)
        }
    }

    @Test
    fun aDrinkWithoutItsRecipeKeepsItsStoredDose() {
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val portion = PortionState(null, 1, 1, mapOf("SPEED" to 3000))

        val orphan = plugin.beverages().createDrink(payload, QualityTier.ARTISAN, portion, null, null)

        val effect = requireNotNull(orphan.itemMeta as? org.bukkit.inventory.meta.PotionMeta)
            .customEffects
            .first()
        assertEquals(3000, effect.duration)
    }

    @Test
    fun theEffectOfADividedDrinkStaysVisible() {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val portion = PortionState(null, 2, 4, mapOf("REGENERATION" to 1200))

        val divided = plugin.beverages().createDrink(payload, QualityTier.ARTISAN, portion, recipe, null)

        val effect = requireNotNull(divided.itemMeta as? org.bukkit.inventory.meta.PotionMeta)
            .customEffects
            .first()
        assertFalse(effect.isAmbient)
        assertTrue(effect.hasParticles())
        assertTrue(effect.hasIcon())
    }

    @Test
    fun theLoreOfADividedDrinkShowsThePips() {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val portion = PortionState(null, 2, 4, mapOf("REGENERATION" to 1200, "RESISTANCE" to 1200))

        val divided = plugin.beverages().createDrink(payload, QualityTier.ARTISAN, portion, recipe, null)

        val lore = loreOf(divided)
        assertEquals("◉ ◉ ○ ○", lore.last())
    }

    @Test
    fun aFreshBottleIsOneSipInOneSlot() {
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))

        assertEquals(1, payload.sipsLeft())
        assertEquals(1, payload.sipsTotal())
    }

    @Test
    fun anUndividedDrinkKeepsItsLore() {
        val plain = loreOf(bottle())

        // Every brewed item shows the pips, even a plain bottle.
        assertEquals("◉", plain.last())
        assertTrue(plain.any { it.contains("Sweet and warm") })
        assertTrue(plain.any { it.contains("Campfire") })
        assertTrue(plain.any { it.contains(player.name) })
    }

    @Test
    fun noLoreLineShowsADuration() {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val portion = PortionState(null, 2, 4, mapOf("REGENERATION" to 1200))

        val divided = plugin.beverages().createDrink(payload, QualityTier.ARTISAN, portion, recipe, null)

        for (line in loreOf(divided) + loreOf(bottle())) {
            assertFalse(
                Regex("\\d+\\s*(s|sec|secs|seconds)\\b").containsMatchIn(line),
                "The lore line '$line' shows a duration."
            )
        }
    }

    @Test
    fun thePortionStateIsWrittenIntoThePayload() {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val portion = PortionState(
            "carafe",
            2,
            4,
            mapOf("REGENERATION" to 1200, "RESISTANCE" to 600)
        )

        val divided = plugin.beverages().createDrink(payload, QualityTier.ARTISAN, portion, recipe, null)

        val written = requireNotNull(plugin.beverages().payloadOf(divided))
        assertEquals("carafe", written.vesselId())
        assertEquals(2, written.sipsLeft())
        assertEquals(4, written.sipsTotal())
        // The drink carries the duration of its dose, never a share of it.
        assertEquals(
            mapOf("REGENERATION" to 1200, "RESISTANCE" to 600),
            written.baseDurationByEffect()
        )
        assertEquals(1, written.batchIndex())
    }

    @Test
    fun aFreshDrinkIsBuiltFromScratch() {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val portion = PortionState("carafe", 1, 3, mapOf("REGENERATION" to 1200))

        val filled = plugin.beverages().createDrink(payload, QualityTier.ARTISAN, portion, recipe, null)
        val meta = requireNotNull(filled.itemMeta as? org.bukkit.inventory.meta.PotionMeta)
        meta.addCustomEffect(
            org.bukkit.potion.PotionEffect(
                org.bukkit.potion.PotionEffectType.SLOWNESS,
                600,
                0,
                false,
                true,
                true
            ),
            true
        )
        filled.itemMeta = meta

        val rebuilt = plugin.beverages().createDrink(payload, QualityTier.ARTISAN, portion, recipe, null)

        val effects = requireNotNull(rebuilt.itemMeta as? org.bukkit.inventory.meta.PotionMeta)
            .customEffects
        assertEquals(2, effects.size)
        assertTrue(effects.none { it.type == org.bukkit.potion.PotionEffectType.SLOWNESS })
    }

    @Test
    fun theScoreDecidesTheDurationOfAnArtisanBrew() {
        assertEquals(1500, artisanDuration(100))
        assertEquals(1080, artisanDuration(70))
        assertEquals(1290, artisanDuration(85))
    }

    @Test
    fun theArtisanScaleHasNoGap() {
        assertEquals(0.90, BeverageFactory.artisanMultiplier(70, 1.25), 0.0001)
        assertEquals(1.25, BeverageFactory.artisanMultiplier(100, 1.25), 0.0001)
        assertEquals(1.075, BeverageFactory.artisanMultiplier(85, 1.25), 0.0001)
    }

    /**
     * The duration of the first effect of an artisan brew with a score.
     */
    private fun artisanDuration(score: Int): Int {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        val bottle = plugin.beverages().create(
            recipe,
            QualityTier.ARTISAN,
            score,
            player,
            HeatSource.CAMPFIRE,
            1,
            false,
            1.25,
            false
        )
        val effect = requireNotNull(bottle.itemMeta as? org.bukkit.inventory.meta.PotionMeta)
            .customEffects
            .first()
        return effect.duration
    }

    private fun loreOf(item: org.bukkit.inventory.ItemStack): List<String> {
        val meta = requireNotNull(item.itemMeta as? org.bukkit.inventory.meta.PotionMeta)
        return meta.lore().orEmpty().map { PlainTextComponentSerializer.plainText().serialize(it) }
    }
}

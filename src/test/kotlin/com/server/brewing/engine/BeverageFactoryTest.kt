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
            1.0,
            false
        )
    }

    @Test
    fun aDividedDrinkCarriesThePerSipDurationOfEveryEffect() {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val portion = PortionState(null, 2, 4, mapOf("REGENERATION" to 1200, "RESISTANCE" to 1200))

        val divided = plugin.beverages().createDrink(payload, QualityTier.ARTISAN, portion, recipe, null)

        val effects = requireNotNull(divided.itemMeta as? org.bukkit.inventory.meta.PotionMeta)
            .customEffects
        assertEquals(2, effects.size)
        for (effect in effects) {
            assertEquals(300, effect.duration)
        }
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
    fun anUndividedDrinkKeepsItsLore() {
        val plain = loreOf(bottle())

        assertFalse(plain.any { it.contains("◉") || it.contains("○") })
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
        assertEquals(mapOf("REGENERATION" to 1200, "RESISTANCE" to 600), written.baseDurationByEffect())
        assertEquals(1, written.batchIndex())
    }

    private fun loreOf(item: org.bukkit.inventory.ItemStack): List<String> {
        val meta = requireNotNull(item.itemMeta as? org.bukkit.inventory.meta.PotionMeta)
        return meta.lore().orEmpty().map { PlainTextComponentSerializer.plainText().serialize(it) }
    }
}

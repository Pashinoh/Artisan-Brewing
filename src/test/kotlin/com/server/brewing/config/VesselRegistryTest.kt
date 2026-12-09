package com.server.brewing.config

import com.server.brewing.engine.BeverageFactory
import org.bukkit.Material
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VesselRegistryTest {

    private fun yaml(text: String): YamlConfiguration {
        val yaml = YamlConfiguration()
        yaml.loadFromString(text)
        return yaml
    }

    private fun registry(): VesselRegistry = VesselRegistry(BeverageFactory(MessageConfig()))

    @Test
    fun validPresetsLoad() {
        val registry = registry()

        val result = registry.load(
            yaml(
                """
                vessels:
                  - id: carafe
                    display_name: "Carafe"
                    max_sips: 4
                    sips_per_bottle: 2
                    ingredients: [GLASS_BOTTLE, AMETHYST_SHARD]
                """
            )
        )

        assertTrue(result.errors.isEmpty(), "Expected no errors, but got: ${result.errors}")
        val preset = requireNotNull(registry.byId("carafe"))
        assertEquals(4, preset.maxSips)
        assertEquals(2, preset.sipsPerBottle)
        assertEquals(
            listOf(Material.GLASS_BOTTLE, Material.AMETHYST_SHARD),
            preset.ingredients
        )
        assertEquals("Carafe", preset.displayName)
        assertEquals(null, preset.itemModel)
        assertEquals(null, preset.customModelData)
    }

    @Test
    fun aPresetWithoutAnIdIsSkipped() {
        val registry = registry()

        val result = registry.load(
            yaml(
                """
                vessels:
                  - display_name: "Nameless"
                    max_sips: 4
                    sips_per_bottle: 2
                    ingredients: [GLASS_BOTTLE]
                """
            )
        )

        assertTrue(registry.all().isEmpty())
        assertEquals(1, result.errors.size)
        assertTrue(result.errors.first().contains("id"), result.errors.first())
    }

    @Test
    fun aPresetWithABrokenSipLimitIsSkipped() {
        val registry = registry()

        val result = registry.load(
            yaml(
                """
                vessels:
                  - id: zero
                    max_sips: 0
                    sips_per_bottle: 2
                    ingredients: [GLASS_BOTTLE]
                  - id: too_many
                    max_sips: 2
                    sips_per_bottle: 3
                    ingredients: [GLASS_BOTTLE]
                """
            )
        )

        assertTrue(registry.all().isEmpty())
        assertEquals(2, result.errors.size)
        assertTrue(result.errors.any { it.contains("zero") }, result.errors.toString())
        assertTrue(result.errors.any { it.contains("too_many") }, result.errors.toString())
    }

    @Test
    fun validPresetsLoadBesideAnInvalidOne() {
        val registry = registry()

        val result = registry.load(
            yaml(
                """
                vessels:
                  - id: carafe
                    max_sips: 4
                    sips_per_bottle: 2
                    ingredients: [GLASS_BOTTLE]
                  - id: broken
                    max_sips: -1
                    sips_per_bottle: 2
                    ingredients: [GLASS_BOTTLE]
                """
            )
        )

        assertEquals(1, registry.all().size)
        assertEquals(listOf("carafe"), registry.ids().toList())
        assertEquals(1, result.errors.size)
    }
}

package com.server.brewing.config

import com.server.brewing.engine.BeverageFactory
import java.io.InputStreamReader
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ShippedVesselPresetsTest {

    private fun loadShipped(): VesselRegistry {
        val stream = requireNotNull(VesselRegistry::class.java.getResourceAsStream("/vessels.yml"))
        val yaml = YamlConfiguration()
        yaml.load(InputStreamReader(stream))

        val registry = VesselRegistry(BeverageFactory(MessageConfig()))
        val result = registry.load(yaml)
        assertTrue(result.errors.isEmpty(), "Expected no errors, but got: ${result.errors}")
        return registry
    }

    @Test
    fun theCarafeIsShipped() {
        val preset = requireNotNull(loadShipped().byId("carafe"))

        assertEquals(3, preset.maxSips)
        assertEquals(1, preset.sipsPerBottle)
        assertEquals(3, preset.ingredients.size)
        assertTrue(
            preset.ingredients.all { it is VesselIngredient.Material },
            preset.ingredients.toString()
        )
    }

    @Test
    fun theTravelersFlaskIsShipped() {
        val preset = requireNotNull(loadShipped().byId("travelers_flask"))

        assertEquals(6, preset.maxSips)
        assertEquals(1, preset.sipsPerBottle)
        assertEquals(4, preset.ingredients.size)
        assertEquals(VesselIngredient.Vessel("carafe"), preset.ingredients.first())
    }

    @Test
    fun bothPresetsAreShipped() {
        assertEquals(2, loadShipped().all().size)
    }
}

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

        assertEquals(4, preset.maxSips)
        assertEquals(2, preset.sipsPerBottle)
        assertEquals(2, preset.ingredients.size)
    }

    @Test
    fun theTravelersFlaskIsShipped() {
        val preset = requireNotNull(loadShipped().byId("travelers_flask"))

        assertEquals(6, preset.maxSips)
        assertEquals(2, preset.sipsPerBottle)
        assertEquals(2, preset.ingredients.size)
    }

    @Test
    fun bothPresetsAreShipped() {
        assertEquals(2, loadShipped().all().size)
    }
}

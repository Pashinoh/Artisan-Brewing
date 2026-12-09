package com.server.brewing.config

import com.server.brewing.engine.BeverageFactory
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BrewPayloadGoldenFixtureTest {

    private val goldenPayloadJson = """{"v":1,"recipe_id":"honey_sweet_tea","quality":"ARTISAN","score":97,"brewer_uuid":"00000000-0000-0000-0000-000000000000","brewer_name":"Pashinoh","brewed_at_epoch":1796028420,"heat_source":"CAMPFIRE","ext":{"batch_index":1,"potency_bonus":1.25,"future_key":"future_value"}}"""

    @Test
    fun goldenV080PayloadParsesWithAllFields() {
        val payload = requireNotNull(BrewPayload.parse(goldenPayloadJson))

        assertEquals(1, payload.version)
        assertEquals("honey_sweet_tea", payload.recipeId)
        assertEquals("ARTISAN", payload.quality)
        assertEquals(97, payload.score)
        assertEquals("00000000-0000-0000-0000-000000000000", payload.brewerUuid)
        assertEquals("Pashinoh", payload.brewerName)
        assertEquals(1796028420L, payload.brewedAtEpoch)
        assertEquals("CAMPFIRE", payload.heatSource)

        val ext = requireNotNull(payload.ext)
        assertEquals(1.0, ext["batch_index"])
        assertEquals(1.25, ext["potency_bonus"])
        assertEquals("future_value", ext["future_key"])
    }

    @Test
    fun currentVersionIsOne() {
        assertEquals(1, BrewPayload.CURRENT_VERSION)
    }

    @Test
    fun theWrittenPortionEntriesAreStoredInTheExtensionObject() {
        val entries = BeverageFactory.portionEntries(
            PortionState("carafe", 2, 4, mapOf("SPEED" to 240))
        )

        assertEquals("carafe", entries[BrewPayload.EXT_VESSEL_ID])
        assertEquals(2, entries[BrewPayload.EXT_SIPS_LEFT])
        assertEquals(4, entries[BrewPayload.EXT_SIPS_TOTAL])
        // Every effect lasts the same, so the undivided duration is one number.
        assertEquals(240, entries[BrewPayload.EXT_BASE_DURATION_TICKS])
    }

    @Test
    fun differingEffectDurationsAreStoredAsAMap() {
        val entries = BeverageFactory.portionEntries(
            PortionState("carafe", 2, 4, mapOf("SPEED" to 240, "REGENERATION" to 120))
        )

        assertEquals(
            mapOf("SPEED" to 240, "REGENERATION" to 120),
            entries[BrewPayload.EXT_BASE_DURATION_TICKS]
        )
    }

    @Test
    fun theHarvestEntriesStayUntouched() {
        val entries = BeverageFactory.extensionEntries(3, true, 1.25)

        assertEquals(3, entries[BrewPayload.EXT_BATCH_INDEX])
        assertEquals(1.25, entries[BrewPayload.EXT_POTENCY_BONUS])
        assertTrue(!entries.containsKey(BrewPayload.EXT_VESSEL_ID))
        assertTrue(!entries.containsKey(BrewPayload.EXT_SIPS_LEFT))
        assertTrue(!entries.containsKey(BrewPayload.EXT_SIPS_TOTAL))
        assertTrue(!entries.containsKey(BrewPayload.EXT_BASE_DURATION_TICKS))
    }
}
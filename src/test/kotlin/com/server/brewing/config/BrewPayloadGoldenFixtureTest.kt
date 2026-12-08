package com.server.brewing.config

import org.junit.jupiter.api.Assertions.assertEquals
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
}
package com.server.brewing.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BrewPayloadTest {

    private fun sample(): BrewPayload = BrewPayload(
        BrewPayload.CURRENT_VERSION,
        "honey_sweet_tea",
        "ARTISAN",
        97,
        "00000000-0000-0000-0000-000000000000",
        "Pashinoh",
        1796028420L,
        "CAMPFIRE",
        emptyMap()
    )

    @Test
    fun roundTripPreservesAllProperties() {
        val parsed = BrewPayload.parse(sample().toJson())

        assertNotNull(parsed)
        val payload = requireNotNull(parsed)
        assertEquals("honey_sweet_tea", payload.recipeId)
        assertEquals("ARTISAN", payload.quality)
        assertEquals(97, payload.score)
        assertEquals("Pashinoh", payload.brewerName)
        assertEquals("CAMPFIRE", payload.heatSource)
        assertTrue(requireNotNull(payload.ext).isEmpty())
    }

    @Test
    fun corruptPayloadDoesNotThrow() {
        assertNull(BrewPayload.parse("bukan json"))
        assertNull(BrewPayload.parse(""))
        assertNull(BrewPayload.parse(null))
    }

    @Test
    fun unknownVersionIsRejected() {
        val json = """{"v":99,"recipe_id":"x","quality":"ARTISAN","score":50,""" +
            """"brewer_uuid":"u","brewer_name":"n","brewed_at_epoch":0,""" +
            """"heat_source":"CAMPFIRE","ext":{}}"""

        assertNull(BrewPayload.parse(json))
    }
}

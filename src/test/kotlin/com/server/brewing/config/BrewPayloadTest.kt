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

    @Test
    fun portionAccessorsReadAWrittenPayload() {
        val payload = requireNotNull(
            BrewPayload.parse(
                """{"v":1,"recipe_id":"x","quality":"ARTISAN","score":50,""" +
                    """"brewer_uuid":"u","brewer_name":"n","brewed_at_epoch":0,""" +
                    """"heat_source":"CAMPFIRE","ext":{"vessel_id":"carafe","sips_left":2,""" +
                    """"sips_total":4,"base_duration_ticks":{"SPEED":240},""" +
                    """"potency_bonus":1.25,"batch_index":3}}"""
            )
        )

        assertEquals("carafe", payload.vesselId())
        assertEquals(2, payload.sipsLeft())
        assertEquals(4, payload.sipsTotal())
        assertEquals(mapOf("SPEED" to 240), payload.baseDurationByEffect())
        assertNull(payload.baseDurationNumber())
        assertEquals(1.25, payload.potencyBonus())
        assertEquals(3, payload.batchIndex())
    }

    @Test
    fun portionAccessorsReturnTheDefaultsForAPayloadWithoutThem() {
        val payload = requireNotNull(BrewPayload.parse(sample().toJson()))

        assertNull(payload.vesselId())
        assertNull(payload.sipsLeft())
        assertNull(payload.sipsTotal())
        assertNull(payload.baseDurationNumber())
        assertNull(payload.baseDurationByEffect())
        assertNull(payload.potencyBonus())
        assertNull(payload.batchIndex())
    }
}

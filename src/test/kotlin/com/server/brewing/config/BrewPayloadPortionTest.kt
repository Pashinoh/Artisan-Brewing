package com.server.brewing.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class BrewPayloadPortionTest {

    private val legacyJson = """{"v":1,"recipe_id":"honey_sweet_tea","quality":"ARTISAN","score":97,""" +
        """"brewer_uuid":"00000000-0000-0000-0000-000000000000","brewer_name":"Pashinoh",""" +
        """"brewed_at_epoch":1796028420,"heat_source":"CAMPFIRE","ext":{"batch_index":1}}"""

    private val dividedJson = """{"v":1,"recipe_id":"honey_sweet_tea","quality":"ARTISAN","score":97,""" +
        """"brewer_uuid":"00000000-0000-0000-0000-000000000000","brewer_name":"Pashinoh",""" +
        """"brewed_at_epoch":1796028420,"heat_source":"CAMPFIRE","ext":{""" +
        """"vessel_id":"carafe","sips_left":2,"sips_total":4,""" +
        """"base_duration_ticks":{"SPEED":240,"REGENERATION":120}}}"""

    @Test
    fun legacyPayloadReadsAsOneSipInAStandardBottle() {
        val payload = requireNotNull(BrewPayload.parse(legacyJson))

        val portion = PortionState.resolve(payload, mapOf("carafe" to 3))

        assertNull(portion.vesselId)
        assertEquals(1, portion.sipsLeft)
        assertEquals(1, portion.sipsTotal)
    }

    @Test
    fun unknownVesselFallsBackToTheStandardBottle() {
        val payload = requireNotNull(BrewPayload.parse(dividedJson))

        val portion = PortionState.resolve(payload, mapOf("travelers_flask" to 6))

        assertNull(portion.vesselId)
        assertEquals(1, portion.sipsLeft)
        assertEquals(1, portion.sipsTotal)
    }

    @Test
    fun knownVesselKeepsItsSips() {
        val payload = requireNotNull(BrewPayload.parse(dividedJson))

        val portion = PortionState.resolve(payload, mapOf("carafe" to 4))

        assertEquals("carafe", portion.vesselId)
        assertEquals(2, portion.sipsLeft)
        assertEquals(4, portion.sipsTotal)
        assertEquals(mapOf("SPEED" to 240, "REGENERATION" to 120), portion.baseDurationTicks)
    }

    @Test
    fun theSlotsOfAVesselAreItsCapacity() {
        val payload = requireNotNull(BrewPayload.parse(dividedJson))

        val portion = PortionState.resolve(payload, mapOf("carafe" to 3))

        assertEquals(3, portion.sipsTotal)
        assertEquals(2, portion.sipsLeft)
    }

    @Test
    fun aValueThatIsNotANumberIsTreatedAsAbsent() {
        val json = """{"v":1,"recipe_id":"x","quality":"ARTISAN","score":1,""" +
            """"brewer_uuid":"u","brewer_name":"n","brewed_at_epoch":0,""" +
            """"heat_source":"CAMPFIRE","ext":{"sips_left":"many","sips_total":4}}"""

        val payload = requireNotNull(BrewPayload.parse(json))

        assertNull(payload.sipsLeft())
        assertEquals(4, payload.sipsTotal())
        assertEquals(1, PortionState.resolve(payload, emptyMap()).sipsLeft)
    }
}

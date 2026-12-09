package com.server.brewing.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SipEngineTest {

    @Test
    fun proportionalSplit() {
        assertEquals(30, SipEngine.perSipTicks(120, 4))
        assertEquals(60, SipEngine.perSipTicks(120, 2))
    }

    @Test
    fun shareBelowOneSecondIsLiftedToOneSecond() {
        assertEquals(20, SipEngine.perSipTicks(20, 4))
        assertEquals(20, SipEngine.perSipTicks(40, 8))
    }

    @Test
    fun shortEffectKeepsOneTickPerSip() {
        assertEquals(1, SipEngine.perSipTicks(4, 8))
        assertEquals(2, SipEngine.perSipTicks(8, 4))
    }

    @Test
    fun singleSipKeepsTheWholeDuration() {
        assertEquals(120, SipEngine.perSipTicks(120, 1))
        assertEquals(20, SipEngine.perSipTicks(20, 1))
    }

    @Test
    fun noSipIsStrongerThanTheDrink() {
        for (total in 1..12) {
            for (base in 1..400) {
                val share = SipEngine.perSipTicks(base, total)
                assertTrue(share <= base, "a sip of $base ticks over $total sips carried $share ticks")
                assertTrue(share >= 1 || base <= 0)
            }
        }
    }

    @Test
    fun pourIntoAnEmptyVessel() {
        val result = SipEngine.pour(
            emptyMap(),
            0,
            0,
            mapOf("SPEED" to 240),
            2
        )

        assertEquals(mapOf("SPEED" to 240), result.base)
        assertEquals(2, result.sipsTotal)
        assertEquals(2, result.sipsLeft)
    }

    @Test
    fun pourIntoAPartlyFilledVessel() {
        val result = SipEngine.pour(
            mapOf("SPEED" to 240),
            2,
            2,
            mapOf("SPEED" to 240),
            2
        )

        assertEquals(mapOf("SPEED" to 480), result.base)
        assertEquals(4, result.sipsTotal)
        assertEquals(4, result.sipsLeft)
    }

    @Test
    fun decantLeavesSipsBehind() {
        val result = SipEngine.decant(mapOf("SPEED" to 480), 4, 4, 2)

        assertEquals(mapOf("SPEED" to 240), result.bottleBase)
        assertEquals(2, result.bottleSips)
        assertEquals(2, result.vesselSipsLeft)
    }

    @Test
    fun decantEmptiesTheVessel() {
        val result = SipEngine.decant(mapOf("SPEED" to 120), 2, 1, 2)

        assertEquals(mapOf("SPEED" to 60), result.bottleBase)
        assertEquals(1, result.bottleSips)
        assertEquals(0, result.vesselSipsLeft)
    }

    @Test
    fun theBaseOfADividedLiquidNeverChanges() {
        val vesselBase = mapOf("SPEED" to 480, "REGENERATION" to 240)
        val result = SipEngine.decant(vesselBase, 4, 4, 2)

        // The vessel keeps its division basis, so the sips that stay carry the
        // same share as before and the liquid loses no remainder.
        assertEquals(120, SipEngine.perSipTicks(vesselBase.getValue("SPEED"), 4))
        assertEquals(2, result.vesselSipsLeft)
        assertEquals(mapOf("SPEED" to 240, "REGENERATION" to 120), result.bottleBase)
    }

    @Test
    fun theContentOfABottleIsItsRemainingSips() {
        val content = SipEngine.liquidDurations(mapOf("SPEED" to 120), 2, 1)

        assertEquals(mapOf("SPEED" to 60), content)
    }
}

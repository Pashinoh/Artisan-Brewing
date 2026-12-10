package com.server.brewing.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SipEngineTest {

    @Test
    fun aSipIsTheWholeDose() {
        assertEquals(3000, SipEngine.doseTicks(3000))
        assertEquals(120, SipEngine.doseTicks(120))
    }

    @Test
    fun aNegativeDurationIsNoDuration() {
        assertEquals(0, SipEngine.doseTicks(-5))
    }

    @Test
    fun pourIntoAnEmptyVessel() {
        val result = SipEngine.pour(0, 1, 3)

        assertEquals(1, result.sipsLeft)
        assertEquals(3, result.sipsTotal)
    }

    @Test
    fun pourIntoAPartlyFilledVessel() {
        val result = SipEngine.pour(2, 1, 3)

        assertEquals(3, result.sipsLeft)
        assertEquals(3, result.sipsTotal)
    }

    @Test
    fun aPourNeverExceedsTheCapacity() {
        val result = SipEngine.pour(3, 1, 3)

        assertEquals(3, result.sipsLeft)
        assertEquals(3, result.sipsTotal)
    }

    @Test
    fun theSlotsOfAVesselNeverGrow() {
        for (left in 0..5) {
            for (added in 0..5) {
                val result = SipEngine.pour(left, added, 3)

                assertEquals(3, result.sipsTotal)
                assertTrue(result.sipsLeft in 0..3)
            }
        }
    }

    @Test
    fun decantLeavesSipsBehind() {
        val result = SipEngine.decant(3, 1)

        assertEquals(1, result.movedSips)
        assertEquals(2, result.vesselSipsLeft)
    }

    @Test
    fun decantEmptiesTheVessel() {
        val result = SipEngine.decant(1, 1)

        assertEquals(1, result.movedSips)
        assertEquals(0, result.vesselSipsLeft)
    }

    @Test
    fun anEmptyVesselMovesNothing() {
        val result = SipEngine.decant(0, 1)

        assertEquals(0, result.movedSips)
        assertEquals(0, result.vesselSipsLeft)
    }

    @Test
    fun theScoreOfAPourIsTheWeightedAverage() {
        assertEquals(91, SipEngine.blendScore(97, 2, 80, 1))
        assertEquals(85, SipEngine.blendScore(90, 1, 80, 1))
        assertEquals(84, SipEngine.blendScore(97, 1, 80, 3))
    }

    @Test
    fun theScoreOfAPourIsCutDownAndNeverRoundedUp() {
        assertEquals(98, SipEngine.blendScore(98, 1, 99, 1))
        assertEquals(94, SipEngine.blendScore(94, 1, 95, 1))
        assertEquals(99, SipEngine.blendScore(99, 1, 99, 1))
    }

    @Test
    fun theScoreOfAnEmptyBlendIsTheScoreOfTheVessel() {
        assertEquals(97, SipEngine.blendScore(97, 0, 80, 0))
    }

    @Test
    fun theDurationOfAPourIsTheWeightedAverage() {
        assertEquals(1000, SipEngine.blendDuration(1200, 2, 600, 1))
        assertEquals(900, SipEngine.blendDuration(1200, 1, 600, 1))
    }

    @Test
    fun theDurationOfAPourIsCutDownAndNeverRoundedUp() {
        assertEquals(1290, SipEngine.blendDuration(1500, 1, 1080, 1))
        assertEquals(1079, SipEngine.blendDuration(1200, 1, 959, 1))
    }

    @Test
    fun everyEffectBlendsOnItsOwn() {
        val blended = SipEngine.blendDuration(
            mapOf("REGENERATION" to 1200, "RESISTANCE" to 600),
            1,
            mapOf("REGENERATION" to 600, "SPEED" to 300),
            1
        )

        assertEquals(mapOf("REGENERATION" to 900, "RESISTANCE" to 300, "SPEED" to 150), blended)
    }

    @Test
    fun theSameQualitySurvivesAPour() {
        assertEquals(QualityTier.ARTISAN, SipEngine.blendQuality(QualityTier.ARTISAN, QualityTier.ARTISAN))
        assertEquals(QualityTier.WEAK, SipEngine.blendQuality(QualityTier.WEAK, QualityTier.WEAK))
    }

    @Test
    fun aDifferentQualityDilutesTheVessel() {
        assertEquals(QualityTier.WEAK, SipEngine.blendQuality(QualityTier.ARTISAN, QualityTier.WEAK))
        assertEquals(QualityTier.WEAK, SipEngine.blendQuality(QualityTier.WEAK, QualityTier.ARTISAN))
    }
}

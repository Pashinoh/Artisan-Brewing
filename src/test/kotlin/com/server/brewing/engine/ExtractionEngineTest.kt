package com.server.brewing.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExtractionEngineTest {

    @Test
    fun heatMultiplierAppliesToEffectiveTime() {
        val elapsed = 40_000_000_000L

        assertEquals(40.0, ExtractionEngine.effectiveElapsedSeconds(elapsed, 1.0), 0.0001)
        assertEquals(30.0, ExtractionEngine.effectiveElapsedSeconds(elapsed, 0.75), 0.0001)
        assertEquals(56.0, ExtractionEngine.effectiveElapsedSeconds(elapsed, 1.4), 0.0001)
    }

    @Test
    fun tierBelowTheSteepThresholdIsRaw() {
        assertEquals(QualityTier.RAW, ExtractionEngine.tier(29.9, 60, 15.0, false, 0.5))
    }

    @Test
    fun tierAtTheSteepThresholdIsWeak() {
        assertEquals(QualityTier.WEAK, ExtractionEngine.tier(30.0, 60, 15.0, false, 0.5))
    }

    @Test
    fun tierBeforeIdealIsWeak() {
        assertEquals(QualityTier.WEAK, ExtractionEngine.tier(59.9, 60, 15.0, false, 0.5))
    }

    @Test
    fun tierInsideWindowIsArtisan() {
        assertEquals(QualityTier.ARTISAN, ExtractionEngine.tier(60.0, 60, 15.0, false, 0.5))
        assertEquals(QualityTier.ARTISAN, ExtractionEngine.tier(75.0, 60, 15.0, false, 0.5))
    }

    @Test
    fun tierAfterWindowIsBurnt() {
        assertEquals(QualityTier.BURNT, ExtractionEngine.tier(75.1, 60, 15.0, false, 0.5))
    }

    @Test
    fun ruinedSessionIsAlwaysBurnt() {
        assertEquals(QualityTier.BURNT, ExtractionEngine.tier(10.0, 60, 15.0, true, 0.5))
    }

    @Test
    fun widenedWindowKeepsALateBrewInsideTheWindow() {
        assertEquals(QualityTier.ARTISAN, ExtractionEngine.tier(78.0, 60, 15.0 * 1.25, false, 0.5))
    }

    @Test
    fun narrowedWindowTurnsTheSameBrewIntoBurnt() {
        assertEquals(QualityTier.BURNT, ExtractionEngine.tier(78.0, 60, 15.0 * 0.75, false, 0.5))
    }

    @Test
    fun scoreIsExactlyOneHundredAtIdealTime() {
        assertEquals(100, ExtractionEngine.score(60.0, 60))
    }

    @Test
    fun scoreDropsWithDistanceFromIdealTime() {
        assertEquals(95, ExtractionEngine.score(63.0, 60))
        assertEquals(50, ExtractionEngine.score(30.0, 60))
        assertEquals(0, ExtractionEngine.score(120.0, 60))
    }

    @Test
    fun burntBandStartsAfterTheEndOfTheWindow() {
        assertFalse(ExtractionEngine.isBurnt(75.0, 60, 15.0))
        assertTrue(ExtractionEngine.isBurnt(75.1, 60, 15.0))
    }

    @Test
    fun countdownRoundingUpToWholeSeconds() {
        // threshold = 60 * 0.5 = 30 seconds
        assertEquals(2, ExtractionEngine.secondsUntilWeak(28.9, 60, 0.5))
        assertEquals(2, ExtractionEngine.secondsUntilWeak(28.5, 60, 0.5))
        assertEquals(5, ExtractionEngine.secondsUntilWeak(25.9, 60, 0.5))
    }

    @Test
    fun countdownIsZeroAtAndAfterWeakBoundary() {
        assertEquals(0, ExtractionEngine.secondsUntilWeak(30.0, 60, 0.5))
        assertEquals(0, ExtractionEngine.secondsUntilWeak(35.0, 60, 0.5))
        assertEquals(0, ExtractionEngine.secondsUntilWeak(50.0, 60, 0.5))
    }
}

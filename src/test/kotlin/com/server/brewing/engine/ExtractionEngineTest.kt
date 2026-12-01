package com.server.brewing.engine

import org.junit.jupiter.api.Assertions.assertEquals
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
    fun tierBeforeIdealIsWeak() {
        assertEquals(QualityTier.WEAK, ExtractionEngine.tier(59.9, 60, 15, false))
    }

    @Test
    fun tierInsideWindowIsArtisan() {
        assertEquals(QualityTier.ARTISAN, ExtractionEngine.tier(60.0, 60, 15, false))
        assertEquals(QualityTier.ARTISAN, ExtractionEngine.tier(75.0, 60, 15, false))
    }

    @Test
    fun tierAfterWindowIsBurnt() {
        assertEquals(QualityTier.BURNT, ExtractionEngine.tier(75.1, 60, 15, false))
    }

    @Test
    fun ruinedSessionIsAlwaysBurnt() {
        assertEquals(QualityTier.BURNT, ExtractionEngine.tier(10.0, 60, 15, true))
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
}

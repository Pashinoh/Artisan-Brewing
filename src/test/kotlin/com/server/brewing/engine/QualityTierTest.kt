package com.server.brewing.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class QualityTierTest {

    @Test
    fun rawDisplayName() {
        assertEquals("Raw", QualityTier.RAW.displayName)
    }

    @Test
    fun weakDisplayName() {
        assertEquals("Weak", QualityTier.WEAK.displayName)
    }

    @Test
    fun artisanDisplayName() {
        assertEquals("Artisan", QualityTier.ARTISAN.displayName)
    }

    @Test
    fun burntDisplayName() {
        assertEquals("Burnt Sludge", QualityTier.BURNT.displayName)
    }
}

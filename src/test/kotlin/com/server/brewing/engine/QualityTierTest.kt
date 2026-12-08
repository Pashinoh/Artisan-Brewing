package com.server.brewing.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class QualityTierTest {

    @Test
    fun harvestableUpperCaseReturnsMatchingTier() {
        assertEquals(QualityTier.WEAK, QualityTier.harvestable("WEAK"))
    }

    @Test
    fun harvestableNameIgnoresCase() {
        assertEquals(QualityTier.ARTISAN, QualityTier.harvestable("artisan"))
    }

    @Test
    fun harvestableBurntReturnsBurntTier() {
        assertEquals(QualityTier.BURNT, QualityTier.harvestable("BURNT"))
    }

    @Test
    fun harvestableRawReturnsNull() {
        assertNull(QualityTier.harvestable("RAW"))
    }

    @Test
    fun harvestableUnknownReturnsNull() {
        assertNull(QualityTier.harvestable("unknown"))
    }
}
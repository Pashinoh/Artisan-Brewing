package com.server.brewing.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class HeatSourceTest {

    @Test
    fun campfireDisplayName() {
        assertEquals("Campfire", HeatSource.CAMPFIRE.displayName)
    }

    @Test
    fun soulCampfireDisplayName() {
        assertEquals("Soul Campfire", HeatSource.SOUL_CAMPFIRE.displayName)
    }

    @Test
    fun magmaBlockDisplayName() {
        assertEquals("Magma Block", HeatSource.MAGMA_BLOCK.displayName)
    }
}

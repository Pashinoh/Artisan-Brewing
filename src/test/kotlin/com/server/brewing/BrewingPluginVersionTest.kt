package com.server.brewing

import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BrewingPluginVersionTest {

    @Test
    fun versionWithinMatrixShowsNoWarning() {
        assertNull(BrewingPlugin.detectUntestedVersion("26.1"))
        assertNull(BrewingPlugin.detectUntestedVersion("26.2"))
    }

    @Test
    fun versionAboveMatrixIsRejectedAndNamesTheVersion() {
        val warning = BrewingPlugin.detectUntestedVersion("26.3")!!

        assertTrue(warning.contains("26.3"), warning)
        assertTrue(warning.contains("26.2"), warning)
    }

    @Test
    fun versionWithoutNumberShowsNoWarning() {
        assertNull(BrewingPlugin.detectUntestedVersion(null))
        assertNull(BrewingPlugin.detectUntestedVersion(""))
    }
}

package com.server.brewing.engine

import org.bukkit.GameMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BrewStationTest {

    @Test
    fun scaldsFeetDetectsPlayerInsideWater() {
        assertTrue(BrewStation.scaldsFeet(0.0, 0.0))
        assertTrue(BrewStation.scaldsFeet(0.0, 0.9))
    }

    @Test
    fun scaldsFeetReturnsFalseWhenAboveOrBelow() {
        assertFalse(BrewStation.scaldsFeet(0.0, 1.0))
        assertFalse(BrewStation.scaldsFeet(0.0, -0.5))
    }

    @Test
    fun takesScaldReturnsTrueForPlainSurvivalPlayer() {
        assertTrue(BrewStation.takesScald(false, GameMode.SURVIVAL, false, false))
    }

    @Test
    fun takesScaldReturnsFalseWhenSneaking() {
        assertFalse(BrewStation.takesScald(true, GameMode.SURVIVAL, false, false))
    }

    @Test
    fun takesScaldReturnsFalseInCreativeMode() {
        assertFalse(BrewStation.takesScald(false, GameMode.CREATIVE, false, false))
    }

    @Test
    fun takesScaldReturnsFalseInSpectatorMode() {
        assertFalse(BrewStation.takesScald(false, GameMode.SPECTATOR, false, false))
    }

    @Test
    fun takesScaldReturnsFalseWhenFireResistant() {
        assertFalse(BrewStation.takesScald(false, GameMode.SURVIVAL, true, false))
    }

    @Test
    fun takesScaldReturnsFalseWithFrostWalkerBoots() {
        assertFalse(BrewStation.takesScald(false, GameMode.SURVIVAL, false, true))
    }

    @Test
    fun lipReachIsZeroPointOne() {
        assertEquals(0.1, BrewStation.LIP_REACH, 0.001)
    }
}

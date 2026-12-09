package com.server.brewing.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SensoryCuesTest {

    @Test
    fun thePipCharactersAreExposed() {
        assertEquals("◉", SensoryCues.PIP_FILLED)
        assertEquals("○", SensoryCues.PIP_EMPTY)
    }

    @Test
    fun everySipGetsAPip() {
        assertEquals("◉ ◉ ○ ○", SensoryCues.pips(2, 4))
        assertEquals("◉ ◉ ◉ ◉", SensoryCues.pips(4, 4))
        assertEquals("○ ○ ○ ○", SensoryCues.pips(0, 4))
    }

    @Test
    fun aDrinkWithoutSipsHasNoPips() {
        assertEquals("◉", SensoryCues.pips(1, 1))
        assertEquals("", SensoryCues.pips(0, 0))
    }
}

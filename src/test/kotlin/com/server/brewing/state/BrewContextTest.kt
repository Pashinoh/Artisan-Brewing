package com.server.brewing.state

import com.server.brewing.config.Recipe
import com.server.brewing.engine.HeatSource
import java.util.UUID
import org.bukkit.Color
import org.bukkit.Material
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BrewContextTest {

    private fun recipe(): Recipe = Recipe(
        "tea",
        "Tea",
        listOf(Material.HONEY_BOTTLE, Material.SWEET_BERRIES),
        60,
        15,
        Color.fromRGB(224, 163, 60),
        emptyList(),
        emptyList(),
        null,
        null
    )

    private fun context(): BrewContext = BrewContext(BlockKey(UUID.randomUUID(), 0, 64, 0))

    @Test
    fun newSessionIsInfusingAndTimerHasNotStarted() {
        val context = context()

        assertEquals(BrewState.INFUSING, context.state())
        assertEquals(0L, context.elapsedNanos())
    }

    @Test
    fun lockingRecipeMovesStateToBrewingAndStartsTimer() {
        val context = context()
        context.addIngredient(Material.HONEY_BOTTLE)
        context.lock(recipe(), HeatSource.CAMPFIRE)

        assertEquals(BrewState.BREWING, context.state())
        assertTrue(context.elapsedNanos() > 0L)
    }

    @Test
    fun ruinedSessionFreezesTimeAndCannotRecover() {
        val context = context()
        context.addIngredient(Material.HONEY_BOTTLE)
        context.lock(recipe(), HeatSource.CAMPFIRE)
        context.ruin()
        val frozen = context.elapsedNanos()

        assertEquals(BrewState.RUINED, context.state())
        assertEquals(frozen, context.elapsedNanos())
    }

    @Test
    fun harvestMarksSessionAsFinished() {
        val context = context()
        context.harvest()

        assertEquals(BrewState.HARVESTED, context.state())
    }
}

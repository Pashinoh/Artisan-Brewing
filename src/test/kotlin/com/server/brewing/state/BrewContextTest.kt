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

    private fun context(): BrewContext =
        BrewContext(UUID.randomUUID(), PackedBlockPos.of(0, 64, 0))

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

    @Test
    fun batchIndexCountsTheHarvestedBottles() {
        val context = context()

        assertEquals(0, context.bottlesHarvested())
        assertEquals(1, context.nextBatchIndex())

        context.recordHarvest()

        assertEquals(1, context.bottlesHarvested())
        assertEquals(2, context.nextBatchIndex())
    }

    @Test
    fun restoredSessionContinuesFromTheStoredElapsedTime() {
        val context = context()
        val elapsed = 30_000_000_000L

        context.restoreBrewing(
            recipe(),
            HeatSource.CAMPFIRE,
            listOf(Material.HONEY_BOTTLE),
            1,
            elapsed
        )

        assertEquals(BrewState.BREWING, context.state())
        assertEquals(1, context.bottlesHarvested())
        assertTrue(context.elapsedNanos() >= elapsed)
    }

    @Test
    fun restoredInfusionKeepsTheCollectedIngredients() {
        val context = context()

        context.restoreInfusion(listOf(Material.HONEY_BOTTLE), 0)

        assertEquals(BrewState.INFUSING, context.state())
        assertEquals(listOf(Material.HONEY_BOTTLE), context.ingredients())
        assertEquals(0L, context.elapsedNanos())
    }
}

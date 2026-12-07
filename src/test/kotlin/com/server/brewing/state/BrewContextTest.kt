package com.server.brewing.state

import com.server.brewing.config.Recipe
import com.server.brewing.config.RecipeRegistry
import com.server.brewing.config.RecipeRegistry.Match
import com.server.brewing.engine.BeverageFactory
import com.server.brewing.engine.HeatSource
import com.server.brewing.listener.CauldronInteractListener
import java.util.UUID
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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

    @Test
    fun firstInputIsAlwaysAccepted() {
        val context = context()

        assertTrue(context.acceptsInput(1L, CauldronInteractListener.INPUT_DEBOUNCE_NANOS))
    }

    @Test
    fun inputOneNanosecondAfterRejected() {
        val context = context()
        val now = 1_000_000_000L

        context.markInput(now)
        assertFalse(context.acceptsInput(now + 1L, CauldronInteractListener.INPUT_DEBOUNCE_NANOS))
    }

    @Test
    fun inputAtExactlyDebounceWindowIsAccepted() {
        val context = context()
        val now = 1_000_000_000L

        context.markInput(now)
        assertTrue(context.acceptsInput(now + CauldronInteractListener.INPUT_DEBOUNCE_NANOS, CauldronInteractListener.INPUT_DEBOUNCE_NANOS))
    }

    @Test
    fun inputAfterDebounceWindowIsAccepted() {
        val context = context()
        val now = 1_000_000_000L

        context.markInput(now)
        assertTrue(context.acceptsInput(now + CauldronInteractListener.INPUT_DEBOUNCE_NANOS + 1L, CauldronInteractListener.INPUT_DEBOUNCE_NANOS))
    }

    @Test
    fun acceptsInputReturnsTrueWhenLastInputIsZero() {
        val context = context()

        assertTrue(context.acceptsInput(1L, CauldronInteractListener.INPUT_DEBOUNCE_NANOS))
    }

    @Test
    fun offHandProbeDoesNotChangeTheSession() {
        val registry = RecipeRegistry()
        registry.load(
            YamlConfiguration().apply {
                loadFromString(
                    """
                    recipes:
                      - id: tea
                        ingredients: [HONEY_BOTTLE, SWEET_BERRIES]
                        ideal_time_seconds: 60
                        window_seconds: 15
                        color_hex: "#E0A33C"
                    """.trimIndent()
                )
            }
        )
        val context = context()
        context.addIngredient(Material.HONEY_BOTTLE)

        // The off hand holds the ingredient that would complete the recipe.
        assertTrue(registry.isValidPrefix(context.ingredients() + Material.SWEET_BERRIES))
        // A foreign off hand item does not continue any recipe.
        assertFalse(registry.isValidPrefix(context.ingredients() + Material.DIRT))

        assertEquals(BrewState.INFUSING, context.state())
        assertEquals(listOf(Material.HONEY_BOTTLE), context.ingredients())
        assertEquals(
            Match.COMPLETE,
            registry.evaluate(context.ingredients(), Material.SWEET_BERRIES).match
        )
    }

    @Test
    fun ruinedSessionIsSpoiled() {
        val context = context()
        context.addIngredient(Material.HONEY_BOTTLE)
        context.lock(recipe(), HeatSource.CAMPFIRE)
        context.ruin()

        val ingredientsBefore = context.ingredients()
        val stateBefore = context.state()

        assertTrue(context.isSpoiled(70.0, 60, 15.0))

        assertEquals(ingredientsBefore, context.ingredients())
        assertEquals(stateBefore, context.state())
    }

    @Test
    fun brewingSessionPastWindowIsSpoiled() {
        val context = context()
        context.addIngredient(Material.HONEY_BOTTLE)
        context.lock(recipe(), HeatSource.CAMPFIRE)

        assertTrue(context.isSpoiled(100.0, 60, 15.0))
    }

    @Test
    fun brewingSessionInsideWindowIsNotSpoiled() {
        val context = context()
        context.addIngredient(Material.HONEY_BOTTLE)
        context.lock(recipe(), HeatSource.CAMPFIRE)

        assertFalse(context.isSpoiled(70.0, 60, 15.0))
    }

    @Test
    fun infusingSessionIsNotSpoiled() {
        val context = context()

        assertFalse(context.isSpoiled(50.0, 60, 15.0))
    }

    @Test
    fun batchIndexCountsUpOnAPartialCauldron() {
        // Level 3 water cauldron yields indices 1, 2, 3
        val context3 = BrewContext(UUID.randomUUID(), PackedBlockPos.of(0, 3, 0))
        assertEquals(1, context3.nextBatchIndex())
        val ext3a = BeverageFactory.extensionEntries(context3.nextBatchIndex(), false, 1.0)
        assertEquals(1, ext3a["batch_index"])
        context3.recordHarvest()
        val ext3b = BeverageFactory.extensionEntries(context3.nextBatchIndex(), false, 1.0)
        assertEquals(2, ext3b["batch_index"])
        context3.recordHarvest()
        val ext3c = BeverageFactory.extensionEntries(context3.nextBatchIndex(), false, 1.0)
        assertEquals(3, ext3c["batch_index"])

        // Level 2 water cauldron yields indices 1, 2
        val context2 = BrewContext(UUID.randomUUID(), PackedBlockPos.of(0, 2, 0))
        assertEquals(1, context2.nextBatchIndex())
        val ext2a = BeverageFactory.extensionEntries(context2.nextBatchIndex(), false, 1.0)
        assertEquals(1, ext2a["batch_index"])
        context2.recordHarvest()
        val ext2b = BeverageFactory.extensionEntries(context2.nextBatchIndex(), false, 1.0)
        assertEquals(2, ext2b["batch_index"])

        // Level 1 water cauldron yields index 1
        val context1 = BrewContext(UUID.randomUUID(), PackedBlockPos.of(0, 1, 0))
        assertEquals(1, context1.nextBatchIndex())
    }

    @Test
    fun advanceVisualTicksAccumulatesMonotonically() {
        val context = context()

        val first = context.advanceVisualTicks(10)
        val second = context.advanceVisualTicks(20)

        assertEquals(10L, first)
        assertEquals(30L, second)
        assertTrue(first > 0L)
        assertTrue(second > first)
    }
}

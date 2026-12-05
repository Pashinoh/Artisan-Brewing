package com.server.brewing.state

import com.server.brewing.config.Recipe
import com.server.brewing.engine.HeatSource
import java.io.File
import java.nio.file.Files
import java.util.UUID
import org.bukkit.Color
import org.bukkit.Material
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class SessionPersistenceTest {

    private lateinit var directory: File
    private val world: UUID = UUID.randomUUID()

    @BeforeEach
    fun setUp() {
        directory = Files.createTempDirectory("artisan-sessions").toFile()
    }

    @AfterEach
    fun tearDown() {
        directory.deleteRecursively()
    }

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

    @Test
    fun savedSessionIsReadBackAndTheFileIsConsumed() {
        val context = BrewContext(world, PackedBlockPos.of(1, 64, -2))
        context.addIngredient(Material.HONEY_BOTTLE)
        context.lock(recipe(), HeatSource.CAMPFIRE)
        context.recordHarvest()

        val persistence = SessionPersistence(directory)
        assertTrue(persistence.save(listOf(context)))
        assertTrue(persistence.file().exists())

        val loaded = persistence.load()

        assertEquals(1, loaded.size)
        val record = loaded[0]
        assertEquals(world.toString(), record.world)
        assertEquals(1, record.x)
        assertEquals(64, record.y)
        assertEquals(-2, record.z)
        assertEquals("BREWING", record.state)
        assertEquals("tea", record.recipeId)
        assertEquals("CAMPFIRE", record.heatSource)
        assertEquals(listOf("HONEY_BOTTLE"), record.ingredients)
        assertEquals(1, record.bottlesHarvested)
        assertTrue((record.elapsedNanos ?: 0L) > 0L)
        assertFalse(persistence.file().exists())
    }

    @Test
    fun restoredSessionContinuesThePausedTimer() {
        val context = BrewContext(world, PackedBlockPos.of(4, 70, 8))
        context.addIngredient(Material.HONEY_BOTTLE)
        context.lock(recipe(), HeatSource.CAMPFIRE)
        val elapsed = context.elapsedNanos()

        val persistence = SessionPersistence(directory)
        persistence.save(listOf(context))
        val record = persistence.load()[0]

        val restored = BrewContext(world, PackedBlockPos.of(4, 70, 8))
        restored.restoreBrewing(
            recipe(),
            HeatSource.CAMPFIRE,
            listOf(Material.HONEY_BOTTLE),
            0,
            record.elapsedNanos ?: 0L
        )

        assertTrue(restored.elapsedNanos() >= elapsed)
    }

    @Test
    fun infusionIsPersistedWithoutAnExtractionTimer() {
        val context = BrewContext(world, PackedBlockPos.of(0, 64, 0))
        context.addIngredient(Material.HONEY_BOTTLE)

        val persistence = SessionPersistence(directory)
        persistence.save(listOf(context))
        val record = persistence.load()[0]

        assertEquals("INFUSING", record.state)
        assertEquals(0L, record.elapsedNanos ?: -1L)
        assertEquals(null, record.recipeId)
    }

    @Test
    fun loadingWithoutAFileReturnsNothing() {
        val persistence = SessionPersistence(directory)

        assertTrue(persistence.load().isEmpty())
    }
}

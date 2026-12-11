package com.server.brewing.state

import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ActiveCauldronRegistryTest {

    private val world: UUID = UUID.randomUUID()
    private val otherWorld: UUID = UUID.randomUUID()

    private fun position(x: Int, y: Int, z: Int): PackedBlockPos = PackedBlockPos.of(x, y, z)

    @Test
    fun unloadChunkDoesNotRemoveEntry() {
        val registry = ActiveCauldronRegistry(16)
        val key = position(4, 64, 8)
        registry.register(BrewContext(world, key))

        // No chunk unload listener: entries only disappear via remove.
        assertNotNull(registry.at(world, key))
        assertEquals(1, registry.all().size)
    }

    @Test
    fun perChunkCapRejectsNewSession() {
        val registry = ActiveCauldronRegistry(2)
        registry.register(BrewContext(world, position(0, 64, 0)))
        registry.register(BrewContext(world, position(15, 64, 15)))

        assertFalse(registry.hasCapacity(world, position(8, 64, 8).chunk()))
        assertTrue(registry.hasCapacity(world, position(16, 64, 0).chunk()))
    }

    @Test
    fun removingSessionClearsTheKey() {
        val registry = ActiveCauldronRegistry(16)
        val key = position(1, 2, 3)
        registry.register(BrewContext(world, key))

        assertNotNull(registry.remove(world, key))
        assertNull(registry.at(world, key))
        assertTrue(registry.all().isEmpty())
    }

    @Test
    fun chunkCountsAreKeptPerWorld() {
        val registry = ActiveCauldronRegistry(1)
        registry.register(BrewContext(world, position(0, 64, 0)))

        assertFalse(registry.hasCapacity(world, position(8, 64, 8).chunk()))
        assertTrue(registry.hasCapacity(otherWorld, position(8, 64, 8).chunk()))
        assertEquals(1, registry.countInChunk(world, position(8, 64, 8).chunk()))
        assertEquals(0, registry.countInChunk(otherWorld, position(8, 64, 8).chunk()))
    }

    @Test
    fun removingOneSessionFreesOneChunkSlot() {
        val registry = ActiveCauldronRegistry(2)
        registry.register(BrewContext(world, position(0, 64, 0)))
        registry.register(BrewContext(world, position(15, 64, 15)))

        registry.remove(world, position(0, 64, 0))

        assertEquals(1, registry.countInChunk(world, position(8, 64, 8).chunk()))
        assertTrue(registry.hasCapacity(world, position(8, 64, 8).chunk()))
    }

    @Test
    fun idleCauldronIsRegisteredAndCleared() {
        val registry = ActiveCauldronRegistry(16)
        val pos = position(0, 64, 0)

        registry.markIdle(world, pos)
        assertTrue(registry.isIdle(world, pos))

        registry.clearIdle(world, pos)
        assertFalse(registry.isIdle(world, pos))
        assertEquals(0, registry.idlePositions(world).size)
    }

    @Test
    fun idleCauldronsAreCountedPerChunk() {
        val registry = ActiveCauldronRegistry(4)
        // Two idle cauldrons in chunk 0,0
        registry.markIdle(world, position(0, 64, 0))
        registry.markIdle(world, position(8, 64, 8))
        // One active session in chunk 0,0
        registry.register(BrewContext(world, position(4, 64, 4)))
        // One idle cauldron in chunk 2,2
        registry.markIdle(world, position(32, 64, 32))
        val chunk00 = position(0, 64, 0).chunk()
        val chunk22 = position(32, 64, 32).chunk()

        assertEquals(2, registry.idleCountInChunk(world, chunk00))
        assertEquals(1, registry.idleCountInChunk(world, chunk22))
        // cauldronsInChunk adds active sessions + idle cauldrons
        assertEquals(3, registry.cauldronsInChunk(world, chunk00))
        assertEquals(1, registry.cauldronsInChunk(world, chunk22))
    }

    @Test
    fun idleStationsAreKeptPerWorld() {
        val registry = ActiveCauldronRegistry(16)
        val pos = position(0, 64, 0)

        registry.markIdle(world, pos)
        assertTrue(registry.isIdle(world, pos))
        assertFalse(registry.isIdle(otherWorld, pos))

        registry.clearIdle(otherWorld, pos)
        assertTrue(registry.isIdle(world, pos))
    }

    @Test
    fun clearingAnUnknownIdleCauldronDoesNothing() {
        val registry = ActiveCauldronRegistry(16)
        val pos = position(0, 64, 0)

        // Clear without marking shouldn't throw or change counts
        registry.clearIdle(world, pos)
        assertEquals(0, registry.idleCountInChunk(world, pos.chunk()))
        assertEquals(0, registry.cauldronsInChunk(world, pos.chunk()))
    }

    @Test
    fun rainWaterCauldronsAreMarkedAndCleared() {
        val registry = ActiveCauldronRegistry(16)
        val pos = position(0, 64, 0)

        assertFalse(registry.isRainwater(world, pos))

        registry.markRainwater(world, pos)
        assertTrue(registry.isRainwater(world, pos))
        // The mark belongs to its world.
        assertFalse(registry.isRainwater(otherWorld, pos))

        registry.clearRainwater(world, pos)
        assertFalse(registry.isRainwater(world, pos))
    }

    @Test
    fun clearingTheRegistryForgetsTheRainWater() {
        val registry = ActiveCauldronRegistry(16)
        val pos = position(0, 64, 0)
        registry.markRainwater(world, pos)

        registry.clear()

        assertFalse(registry.isRainwater(world, pos))
    }
}

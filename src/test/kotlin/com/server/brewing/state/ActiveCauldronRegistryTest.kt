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
}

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

    private fun key(x: Int, y: Int, z: Int): BlockKey = BlockKey(world, x, y, z)

    @Test
    fun unloadChunkDoesNotRemoveEntry() {
        val registry = ActiveCauldronRegistry(16)
        val key = key(4, 64, 8)
        registry.register(BrewContext(key))

        // No chunk unload listener: entries only disappear via remove.
        assertNotNull(registry.at(key))
        assertEquals(1, registry.all().size)
    }

    @Test
    fun perChunkCapRejectsNewSession() {
        val registry = ActiveCauldronRegistry(2)
        registry.register(BrewContext(key(0, 64, 0)))
        registry.register(BrewContext(key(15, 64, 15)))

        assertFalse(registry.hasCapacity(key(8, 64, 8)))
        assertTrue(registry.hasCapacity(key(16, 64, 0)))
    }

    @Test
    fun removingSessionClearsTheKey() {
        val registry = ActiveCauldronRegistry(16)
        val key = key(1, 2, 3)
        registry.register(BrewContext(key))

        assertNotNull(registry.remove(key))
        assertNull(registry.at(key))
        assertTrue(registry.all().isEmpty())
    }
}

package com.server.brewing.state

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class PackedPosTest {

    @Test
    fun blockPositionRoundTripsPositiveCoordinates() {
        val position = PackedBlockPos.of(100, 64, 200)

        assertEquals(100, position.x())
        assertEquals(64, position.y())
        assertEquals(200, position.z())
    }

    @Test
    fun blockPositionRoundTripsNegativeCoordinates() {
        val position = PackedBlockPos.of(-100, -64, -200)

        assertEquals(-100, position.x())
        assertEquals(-64, position.y())
        assertEquals(-200, position.z())
    }

    @Test
    fun blockPositionRoundTripsTheWorldBorder() {
        val position = PackedBlockPos.of(-30_000_000, 320, 30_000_000)

        assertEquals(-30_000_000, position.x())
        assertEquals(320, position.y())
        assertEquals(30_000_000, position.z())
    }

    @Test
    fun differentPositionsDoNotCollide() {
        val first = PackedBlockPos.of(1, 2, 3)
        val second = PackedBlockPos.of(3, 2, 1)

        assertNotEquals(first.packed, second.packed)
    }

    @Test
    fun chunkPositionFollowsTheBlockPosition() {
        val chunk = PackedBlockPos.of(17, 64, -33).chunk()

        assertEquals(1, chunk.chunkX())
        assertEquals(-3, chunk.chunkZ())
    }

    @Test
    fun chunkPositionRoundTripsNegativeCoordinates() {
        val chunk = PackedChunkPos.of(-1_875_000, 1_875_000)

        assertEquals(-1_875_000, chunk.chunkX())
        assertEquals(1_875_000, chunk.chunkZ())
    }
}

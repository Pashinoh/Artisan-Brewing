package com.server.brewing.task

import java.util.UUID
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HudPriorityLockTest {

    private val lock = HudPriorityLock()
    private val uuid1 = UUID.randomUUID()
    private val uuid2 = UUID.randomUUID()

    @Test
    fun keyForCombinesUuidBits() {
        val expected = uuid1.mostSignificantBits xor uuid1.leastSignificantBits

        assertEquals(expected, lock.keyFor(uuid1))
    }

    @Test
    fun isHeldReturnsFalseWhenNoHold() {
        assertFalse(lock.isHeld(uuid1, 1_000_000_000L))
    }

    @Test
    fun isHeldReturnsTrueBeforeExpiry() {
        val now = System.nanoTime()
        lock.hold(uuid1, now, CauldronVisualTask.HUD_HOLD_NANOS)

        assertTrue(lock.isHeld(uuid1, now + CauldronVisualTask.HUD_HOLD_NANOS - 1L))
    }

    @Test
    fun isHeldReturnsFalseAtExpiry() {
        val now = System.nanoTime()
        lock.hold(uuid1, now, CauldronVisualTask.HUD_HOLD_NANOS)

        assertFalse(lock.isHeld(uuid1, now + CauldronVisualTask.HUD_HOLD_NANOS))
    }

    @Test
    fun isHeldReturnsFalseAfterExpiry() {
        val now = System.nanoTime()
        lock.hold(uuid1, now, CauldronVisualTask.HUD_HOLD_NANOS)

        assertFalse(lock.isHeld(uuid1, now + CauldronVisualTask.HUD_HOLD_NANOS + 1_000_000_000L))
    }

    @Test
    fun secondHoldExtendsExpiry() {
        val now = System.nanoTime()
        lock.hold(uuid1, now, CauldronVisualTask.HUD_HOLD_NANOS)
        lock.hold(uuid1, now + 1_000_000_000L, CauldronVisualTask.HUD_HOLD_NANOS)

        // Original expiry was at now + HUD_HOLD_NANOS
        // New expiry should be at now + 1_000_000_000 + HUD_HOLD_NANOS
        val newExpiry = (now + 1_000_000_000L) + CauldronVisualTask.HUD_HOLD_NANOS
        assertTrue(lock.isHeld(uuid1, newExpiry - 1L))
    }

    @Test
    fun pruneRemovesExpiredHolds() {
        val now = System.nanoTime()
        lock.hold(uuid1, now, 1_000_000_000L)  // Expires at now + 1_000_000_000
        lock.hold(uuid2, now + 5_000_000_000L, 1_000_000_000L)  // Expires at now + 6_000_000_000

        // Prune at now + 2_000_000_000 - should remove uuid1's hold
        lock.prune(now + 2_000_000_000L)

        assertFalse(lock.isHeld(uuid1, now + 2_000_000_000L))
        assertTrue(lock.isHeld(uuid2, now + 5_500_000_000L))
    }

    @Test
    fun differentPlayersHoldIndependently() {
        val now = System.nanoTime()
        lock.hold(uuid1, now, CauldronVisualTask.HUD_HOLD_NANOS)
        lock.hold(uuid2, now + 1_000_000_000L, CauldronVisualTask.HUD_HOLD_NANOS)

        // uuid1's hold expires at now + HUD_HOLD_NANOS
        // uuid2's hold expires at now + 1_000_000_000 + HUD_HOLD_NANOS

        assertFalse(lock.isHeld(uuid1, now + CauldronVisualTask.HUD_HOLD_NANOS + 1_000_000_000L))
        assertTrue(lock.isHeld(uuid2, now + 1_000_000_000L + CauldronVisualTask.HUD_HOLD_NANOS - 1L))
    }
}
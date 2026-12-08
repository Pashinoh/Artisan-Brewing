package com.server.brewing.task

import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap
import it.unimi.dsi.fastutil.longs.LongArrayList
import java.util.UUID

/**
 * Holds the Action Bar of a player for a moment so the visual task does not
 * overwrite an interaction message with the station status.
 *
 * The map is keyed by a compact player key so no [UUID] object is kept alive by
 * the lock itself.
 */
class HudPriorityLock {

    private val hudHoldUntilNano = Long2LongOpenHashMap()

    // Reused by every prune, so the sweep never boxes a key and never
    // allocates.
    private val expired = LongArrayList()

    /**
     * Compact key of a player id.
     */
    fun keyFor(uuid: UUID): Long = uuid.mostSignificantBits xor uuid.leastSignificantBits

    /**
     * Holds the HUD of the player until [now] plus [durationNanos].
     */
    fun hold(uuid: UUID, now: Long, durationNanos: Long) {
        hudHoldUntilNano.put(keyFor(uuid), now + durationNanos)
    }

    /**
     * True while the HUD of the player is held.
     */
    fun isHeld(uuid: UUID, now: Long): Boolean {
        val key = keyFor(uuid)
        if (!hudHoldUntilNano.containsKey(key)) {
            return false
        }
        return now < hudHoldUntilNano.get(key)
    }

    /**
     * Drops holds that expired.
     */
    fun prune(now: Long) {
        expired.clear()
        val keys = hudHoldUntilNano.keys.longIterator()
        while (keys.hasNext()) {
            val key = keys.nextLong()
            if (hudHoldUntilNano.get(key) <= now) {
                expired.add(key)
            }
        }
        for (index in 0 until expired.size) {
            hudHoldUntilNano.remove(expired.getLong(index))
        }
    }
}

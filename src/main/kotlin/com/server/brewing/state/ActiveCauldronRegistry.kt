package com.server.brewing.state

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import it.unimi.dsi.fastutil.longs.LongOpenHashSet
import java.util.UUID
import org.bukkit.block.Block

/**
 * Registry of active brewing sessions, keyed by packed cauldron coordinates.
 *
 * Sessions are grouped per world so that a lookup is one primitive map access and a
 * per-chunk count is one counter read. Chunks removed from server memory do not remove
 * entries: players have consumed ingredients so sessions must persist until the chunk
 * reloads.
 *
 * The registry also tracks the *idle* heated cauldrons: water cauldrons above a lit heat
 * source that carry no session. Their positions live in a primitive set per world, so the
 * visual task can bubble on them without scanning the world for blocks.
 *
 * The registry also tracks the cauldrons that hold *rain water*: a storm fills an exposed
 * cauldron, and the origin of that water follows the vessel it is scooped into. The marks
 * live in memory only, so a restart forgets them and no second file is written.
 */
class ActiveCauldronRegistry(private val maxPerChunk: Int) {

    private class WorldSessions {
        val sessions = Long2ObjectOpenHashMap<BrewContext>()
        val chunkCounts = Long2IntOpenHashMap()
        val idle = LongOpenHashSet()
        val idleChunkCounts = Long2IntOpenHashMap()
        val rainwater = LongOpenHashSet()
    }

    private val worlds = HashMap<UUID, WorldSessions>()

    fun at(block: Block): BrewContext? = at(block.world.uid, PackedBlockPos.of(block))

    fun at(world: UUID, position: PackedBlockPos): BrewContext? =
        worlds[world]?.sessions?.get(position.packed)

    fun register(context: BrewContext) {
        val sessions = worlds.getOrPut(context.world) { WorldSessions() }
        val previous = sessions.sessions.put(context.position.packed, context)
        if (previous == null) {
            sessions.chunkCounts.addTo(context.position.chunk().packed, 1)
        }
    }

    fun remove(world: UUID, position: PackedBlockPos): BrewContext? {
        val sessions = worlds[world] ?: return null
        val removed = sessions.sessions.remove(position.packed) ?: return null
        val chunk = position.chunk().packed
        val remaining = sessions.chunkCounts.get(chunk) - 1
        if (remaining <= 0) {
            sessions.chunkCounts.remove(chunk)
        } else {
            sessions.chunkCounts.put(chunk, remaining)
        }
        return removed
    }

    fun all(): Collection<BrewContext> {
        val result = ArrayList<BrewContext>()
        for (sessions in worlds.values) {
            sessions.sessions.values.forEach { result.add(it) }
        }
        return result
    }

    fun countInChunk(block: Block): Int =
        countInChunk(block.world.uid, PackedBlockPos.of(block).chunk())

    fun countInChunk(world: UUID, chunk: PackedChunkPos): Int =
        worlds[world]?.chunkCounts?.getOrDefault(chunk.packed, 0) ?: 0

    /**
     * True if the cauldron chunk still has capacity for a new session.
     */
    fun hasCapacity(block: Block): Boolean =
        hasCapacity(block.world.uid, PackedBlockPos.of(block).chunk())

    fun hasCapacity(world: UUID, chunk: PackedChunkPos): Boolean =
        countInChunk(world, chunk) < maxPerChunk

    fun maxPerChunk(): Int = maxPerChunk

    /**
     * Registers a heated cauldron without a session as an idle station.
     */
    fun markIdle(world: UUID, position: PackedBlockPos) {
        val sessions = worlds.getOrPut(world) { WorldSessions() }
        if (sessions.idle.add(position.packed)) {
            sessions.idleChunkCounts.addTo(position.chunk().packed, 1)
        }
    }

    /**
     * Drops an idle station, for example when its water runs out or its heat dies.
     */
    fun clearIdle(world: UUID, position: PackedBlockPos) {
        val sessions = worlds[world] ?: return
        if (!sessions.idle.remove(position.packed)) {
            return
        }
        val chunk = position.chunk().packed
        val remaining = sessions.idleChunkCounts.get(chunk) - 1
        if (remaining <= 0) {
            sessions.idleChunkCounts.remove(chunk)
        } else {
            sessions.idleChunkCounts.put(chunk, remaining)
        }
    }

    /**
     * True when the cauldron is registered as an idle heated station.
     */
    fun isIdle(world: UUID, position: PackedBlockPos): Boolean =
        worlds[world]?.idle?.contains(position.packed) ?: false

    /**
     * Packed positions of the idle heated cauldrons of one world.
     */
    fun idlePositions(world: UUID): LongArray =
        worlds[world]?.idle?.toLongArray() ?: LongArray(0)

    /**
     * Idle heated cauldrons in one chunk.
     */
    fun idleCountInChunk(world: UUID, chunk: PackedChunkPos): Int =
        worlds[world]?.idleChunkCounts?.getOrDefault(chunk.packed, 0) ?: 0

    /**
     * Brewing sessions and idle heated cauldrons in one chunk.
     */
    fun cauldronsInChunk(world: UUID, chunk: PackedChunkPos): Int =
        countInChunk(world, chunk) + idleCountInChunk(world, chunk)

    /**
     * Marks a cauldron as holding rain water.
     *
     * The origin of the water lives in memory only: it is a property of the
     * weather right now, so a restart forgets it and no file is written.
     */
    fun markRainwater(world: UUID, position: PackedBlockPos) {
        worlds.getOrPut(world) { WorldSessions() }.rainwater.add(position.packed)
    }

    /**
     * Drops the rain water mark of a cauldron.
     */
    fun clearRainwater(world: UUID, position: PackedBlockPos) {
        worlds[world]?.rainwater?.remove(position.packed)
    }

    /**
     * True when the cauldron is registered as holding rain water.
     *
     * The answer is one set lookup, so no block of the world is ever scanned.
     */
    fun isRainwater(world: UUID, position: PackedBlockPos): Boolean =
        worlds[world]?.rainwater?.contains(position.packed) ?: false

    fun clear() {
        worlds.clear()
    }
}

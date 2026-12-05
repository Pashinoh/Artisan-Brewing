package com.server.brewing.state

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import java.util.UUID
import org.bukkit.block.Block

/**
 * Registry of active brewing sessions, keyed by packed cauldron coordinates.
 *
 * Sessions are grouped per world so that a lookup is one primitive map access and a
 * per-chunk count is one counter read. Chunks removed from server memory do not remove
 * entries: players have consumed ingredients so sessions must persist until the chunk
 * reloads.
 */
class ActiveCauldronRegistry(private val maxPerChunk: Int) {

    private class WorldSessions {
        val sessions = Long2ObjectOpenHashMap<BrewContext>()
        val chunkCounts = Long2IntOpenHashMap()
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

    fun clear() {
        worlds.clear()
    }
}

package com.server.brewing.state

import org.bukkit.block.Block

/**
 * Registry of active brewing sessions, keyed by cauldron coordinates.
 *
 * Chunks removed from server memory do not remove entries: players have consumed
 * ingredients so sessions must persist until the chunk reloads.
 */
class ActiveCauldronRegistry(private val maxPerChunk: Int) {

    private val sessions = HashMap<BlockKey, BrewContext>()

    fun at(block: Block): BrewContext? = sessions[BlockKey.of(block)]

    fun at(key: BlockKey): BrewContext? = sessions[key]

    fun register(context: BrewContext) {
        sessions[context.key] = context
    }

    fun remove(key: BlockKey): BrewContext? = sessions.remove(key)

    fun all(): Collection<BrewContext> = sessions.values.toList()

    fun countInChunk(block: Block): Int = countInChunk(BlockKey.of(block))

    fun countInChunk(key: BlockKey): Int {
        var count = 0
        for (context in sessions.values) {
            if (context.key.world == key.world
                && context.key.chunkX() == key.chunkX()
                && context.key.chunkZ() == key.chunkZ()
            ) {
                count++
            }
        }
        return count
    }

    /**
     * True if the cauldron chunk still has capacity for a new session.
     */
    fun hasCapacity(block: Block): Boolean = hasCapacity(BlockKey.of(block))

    fun hasCapacity(key: BlockKey): Boolean = countInChunk(key) < maxPerChunk

    fun maxPerChunk(): Int = maxPerChunk

    fun clear() {
        sessions.clear()
    }
}

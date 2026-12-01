package com.server.brewing.state

import java.util.UUID
import org.bukkit.block.Block

/**
 * Block coordinate key for brewing session registry.
 */
data class BlockKey(val world: UUID, val x: Int, val y: Int, val z: Int) {

    companion object {
        @JvmStatic
        fun of(block: Block): BlockKey =
            BlockKey(block.world.uid, block.x, block.y, block.z)
    }

    fun chunkX(): Long = x.toLong() shr 4

    fun chunkZ(): Long = z.toLong() shr 4
}

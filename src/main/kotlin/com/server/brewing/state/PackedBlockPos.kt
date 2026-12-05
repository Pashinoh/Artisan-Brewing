package com.server.brewing.state

import org.bukkit.block.Block

/**
 * Block position packed into a single `Long`.
 *
 * X uses 26 bits, Z uses 26 bits, and Y uses 12 bits, each stored with a signed
 * offset so that negative coordinates round-trip unchanged.
 */
@JvmInline
value class PackedBlockPos(val packed: Long) {

    /** Block X coordinate. */
    fun x(): Int = ((packed ushr X_SHIFT).toInt() and COORDINATE_MASK) - COORDINATE_OFFSET

    /** Block Y coordinate. */
    fun y(): Int = (packed.toInt() and Y_MASK) - Y_OFFSET

    /** Block Z coordinate. */
    fun z(): Int = ((packed ushr Z_SHIFT).toInt() and COORDINATE_MASK) - COORDINATE_OFFSET

    /** Chunk that holds this position. */
    fun chunk(): PackedChunkPos = PackedChunkPos.of(x() shr 4, z() shr 4)

    companion object {
        private const val X_SHIFT = 38
        private const val Z_SHIFT = 12
        private const val COORDINATE_MASK = 0x3FFFFFF
        private const val Y_MASK = 0xFFF
        private const val COORDINATE_OFFSET = 1 shl 25
        private const val Y_OFFSET = 1 shl 11

        /** Packs block coordinates into one value. */
        fun of(x: Int, y: Int, z: Int): PackedBlockPos {
            val packedX = (x + COORDINATE_OFFSET).toLong().shl(X_SHIFT)
            val packedZ = (z + COORDINATE_OFFSET).toLong().shl(Z_SHIFT)
            val packedY = (y + Y_OFFSET).toLong()
            return PackedBlockPos(packedX or packedZ or packedY)
        }

        /** Packs the position of a block. */
        fun of(block: Block): PackedBlockPos = of(block.x, block.y, block.z)
    }
}

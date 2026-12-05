package com.server.brewing.state

/**
 * Chunk position packed into a single `Long`.
 *
 * The chunk X coordinate occupies the high half and the chunk Z coordinate the
 * low half, so both keep their full signed 32-bit range.
 */
@JvmInline
value class PackedChunkPos(val packed: Long) {

    /** Chunk X coordinate. */
    fun chunkX(): Int = (packed ushr 32).toInt()

    /** Chunk Z coordinate. */
    fun chunkZ(): Int = packed.toInt()

    companion object {
        /** Packs chunk coordinates into one value. */
        fun of(chunkX: Int, chunkZ: Int): PackedChunkPos =
            PackedChunkPos(chunkX.toLong() shl 32 or (chunkZ.toLong() and 0xFFFFFFFFL))
    }
}

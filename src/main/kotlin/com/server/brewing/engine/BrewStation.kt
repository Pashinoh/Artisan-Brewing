package com.server.brewing.engine

import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.BlockData
import org.bukkit.block.data.Levelled
import org.bukkit.block.data.Lightable

/**
 * Detects brewing stations: water cauldron above a lit heat source.
 */
object BrewStation {

    /**
     * True if block is a water cauldron with at least 1 water level.
     */
    @JvmStatic
    fun isWaterCauldron(block: Block): Boolean =
        block.type == Material.WATER_CAULDRON && waterLevel(block) >= 1

    /**
     * Water level of cauldron (1-3). Block data read directly because
     * `org.bukkit.block.Cauldron` was removed in 26.1.
     */
    @JvmStatic
    fun waterLevel(block: Block): Int = waterLevel(block.blockData)

    /**
     * Water level from block data. Level 3 is full and level 1 is the minimum
     * level that still counts as a brewing station.
     */
    @JvmStatic
    fun waterLevel(data: BlockData): Int = (data as? Levelled)?.level ?: 0

    /**
     * Single heat source block directly below the cauldron, or null if none.
     */
    @JvmStatic
    fun heatSourceOf(cauldron: Block): HeatSource? = heatSourceAt(cauldron.getRelative(BlockFace.DOWN))

    /**
     * Heat source at a block, or null if the block is not a lit heat source.
     */
    @JvmStatic
    fun heatSourceAt(block: Block): HeatSource? {
        val source = HeatSource.byMaterial(block.type) ?: return null
        if (source == HeatSource.MAGMA_BLOCK) {
            return source
        }
        val data = block.blockData
        if (data is Lightable && data.isLit) {
            return source
        }
        return null
    }

    /**
     * True if the cauldron is a valid brewing station.
     */
    @JvmStatic
    fun isValidStation(cauldron: Block): Boolean =
        isWaterCauldron(cauldron) && heatSourceOf(cauldron) != null

    /**
     * Position of the water surface of the cauldron, derived from its level.
     *
     * A full cauldron reaches the top of the block, an empty one a third of it.
     */
    @JvmStatic
    fun surfaceLocation(cauldron: Block): Location =
        cauldron.location.add(0.5, waterLevel(cauldron).coerceAtLeast(1) / 3.0, 0.5)

    /**
     * True when feet standing at [feetY] are inside the water or on the rim of
     * a cauldron whose block starts at [baseY].
     *
     * The rim reaches a little above the top of the block, so a player who
     * steps on the edge of the cauldron is caught as well.
     *
     * @param baseY  y coordinate of the cauldron block
     * @param feetY  y coordinate of the feet of the player
     */
    @JvmStatic
    fun scaldsFeet(baseY: Double, feetY: Double): Boolean =
        feetY >= baseY && feetY <= baseY + RIM_REACH

    /**
     * True when a player is exposed to the heat of a cauldron.
     *
     * Only a protected or creative player is spared: sneaking does not help,
     * because the brew keeps boiling.
     *
     * @param mode             game mode of the player
     * @param fireResistant    the player has fire resistance
     * @param frostWalkerBoots the boots of the player carry frost walker
     */
    @JvmStatic
    fun takesScald(
        mode: GameMode,
        fireResistant: Boolean,
        frostWalkerBoots: Boolean
    ): Boolean = mode != GameMode.CREATIVE &&
        mode != GameMode.SPECTATOR &&
        !fireResistant &&
        !frostWalkerBoots

    /** Height above the block where the rim of the cauldron ends. */
    const val RIM_REACH = 1.05
}

package com.server.brewing.engine

import org.bukkit.Material

/**
 * Recognized heat sources and their extraction time multipliers.
 */
enum class HeatSource(val material: Material, val defaultMultiplier: Double) {
    CAMPFIRE(Material.CAMPFIRE, 1.0),
    SOUL_CAMPFIRE(Material.SOUL_CAMPFIRE, 0.75),
    MAGMA_BLOCK(Material.MAGMA_BLOCK, 1.4);

    companion object {
        fun byMaterial(material: Material): HeatSource? =
            entries.firstOrNull { it.material == material }
    }
}

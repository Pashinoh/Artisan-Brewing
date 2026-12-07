package com.server.brewing.engine

import org.bukkit.Material

/**
 * Recognized heat sources, their extraction time multipliers, and their
 * ripening window multipliers.
 */
enum class HeatSource(
    val material: Material,
    val defaultMultiplier: Double,
    val defaultWindowMultiplier: Double,
    val displayName: String
) {
    CAMPFIRE(Material.CAMPFIRE, 1.0, 1.0, "Campfire"),
    SOUL_CAMPFIRE(Material.SOUL_CAMPFIRE, 0.75, 1.25, "Soul Campfire"),
    MAGMA_BLOCK(Material.MAGMA_BLOCK, 1.4, 0.75, "Magma Block");

    companion object {
        fun byMaterial(material: Material): HeatSource? =
            entries.firstOrNull { it.material == material }
    }
}

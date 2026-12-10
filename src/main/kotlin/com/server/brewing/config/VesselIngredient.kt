package com.server.brewing.config

/**
 * One ingredient of a vessel recipe.
 *
 * An ingredient is either a plain material or the empty vessel of another
 * preset, which upgrades one vessel into another.
 */
sealed interface VesselIngredient {

    /** A plain material, such as `GLASS_BOTTLE`. */
    data class Material(val material: org.bukkit.Material) : VesselIngredient

    /** The empty vessel of another preset, named as `vessel:<id>`. */
    data class Vessel(val vesselId: String) : VesselIngredient
}

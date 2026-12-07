package com.server.brewing.config

import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.Particle

/**
 * One recipe loaded from `recipes.yml`.
 */
data class Recipe(
    val id: String,
    val displayName: String,
    val ingredients: List<Material>,
    val idealTimeSeconds: Int,
    val windowTimeSeconds: Int,
    val color: Color,
    val lore: List<String>,
    val effects: List<PotionEffectSpec>,
    val itemModel: String?,
    val customModelData: Int?
) {

    /**
     * Particle data of the effect wisp, built once with the recipe.
     *
     * The artisan tint is the recipe color itself, so the wisp of a ripe brew
     * reuses this object instead of building one per tick.
     */
    val spell: Particle.Spell = Particle.Spell(color, 1.0f)

    companion object {
        /** Minimum ingredient count per recipe. */
        const val MIN_INGREDIENTS = 2

        /** Maximum ingredient count per recipe. */
        const val MAX_INGREDIENTS = 3

        /** Particle size of the liquid surface dust. */
        const val DUST_SIZE = 1.0f
    }

    /**
     * True if the collected ingredient list exactly matches this recipe's list.
     */
    fun matchesExactly(collected: List<Material>): Boolean = ingredients == collected

    /**
     * True if [prefix] is a prefix of this recipe's ingredient list.
     */
    fun startsWith(prefix: List<Material>): Boolean {
        if (prefix.size > ingredients.size) {
            return false
        }
        return ingredients.subList(0, prefix.size) == prefix
    }
}

package com.server.brewing.config

import java.util.Locale
import org.bukkit.Material
import org.bukkit.inventory.ItemStack

/**
 * Turns an item into the ingredient key of the brewing machine.
 *
 * The key of a raw item is its material, the key of a prepared item is its
 * material and the kind of its preparation, separated by a colon:
 *
 * ```
 * WHEAT            raw item
 * WHEAT:crushed    item with the preparation tag of a crushed wheat
 * ```
 *
 * The matcher is the single place that resolves an item, so the session, the
 * validation of the recipes, and the pool of the ingredients all speak the
 * same key.
 */
class IngredientMatcher(private val preparations: PreparationRegistry) {

    /**
     * The key of an item, or null when the item is not an ingredient.
     *
     * An item that carries a tag the plugin does not know is not an
     * ingredient: it never opens a session and it never ruins one.
     *
     * @param item item that may carry a preparation tag
     */
    fun keyOf(item: ItemStack): String? {
        val material = item.type
        if (material == Material.AIR) {
            return null
        }
        val tag = preparations.tagOf(item) ?: return material.name
        val preparation = preparations.byTag(tag) ?: return null
        if (preparation.material != material) {
            return null
        }
        return keyOf(material, preparation.kind)
    }

    companion object {
        /** The separator between the material and the preparation kind. */
        const val SEPARATOR = ":"

        /**
         * The key of a material and a preparation kind.
         */
        @JvmStatic
        fun keyOf(material: Material, kind: Preparation.Kind): String =
            "${material.name}$SEPARATOR${kind.id}"

        /**
         * The canonical form of a key, or null when the key is not known.
         *
         * The canonical form uses the name of the material and the id of the
         * kind, so `wheat:CRUSHED` and `WHEAT:crushed` are the same key.
         */
        @JvmStatic
        fun normalize(key: String): String? {
            val text = key.trim()
            if (text.isEmpty()) {
                return null
            }
            val parts = text.split(SEPARATOR)
            return when (parts.size) {
                1 -> Material.matchMaterial(parts[0].trim().uppercase(Locale.ROOT))?.name
                2 -> {
                    val material = Material.matchMaterial(parts[0].trim().uppercase(Locale.ROOT))
                        ?: return null
                    val kind = Preparation.Kind.byId(parts[1].trim()) ?: return null
                    "${material.name}$SEPARATOR${kind.id}"
                }
                else -> null
            }
        }

        /**
         * True when the key names a known material and a known kind.
         */
        @JvmStatic
        fun isValidKey(key: String): Boolean = normalize(key) != null

        /**
         * The material of a key, or null when the material is unknown.
         */
        @JvmStatic
        fun materialOf(key: String): Material? {
            val name = key.substringBefore(SEPARATOR).trim()
            return Material.matchMaterial(name.uppercase(Locale.ROOT))
        }

        /**
         * The kind of a key, or null when the key names a raw material or an
         * unknown kind.
         */
        @JvmStatic
        fun kindOf(key: String): Preparation.Kind? {
            val parts = key.split(SEPARATOR)
            if (parts.size != 2) {
                return null
            }
            return Preparation.Kind.byId(parts[1].trim())
        }
    }
}

package com.server.brewing.config

import java.util.Locale
import org.bukkit.NamespacedKey
import org.bukkit.Registry
import org.bukkit.potion.PotionEffectType

/**
 * Potion effect that sticks to harvested drink items.
 */
data class PotionEffectSpec(val type: String, val durationSeconds: Int, val amplifier: Int) {

    companion object {
        /**
         * Find [PotionEffectType] from name in `recipes.yml`.
         *
         * `PotionEffectType.getByName` was deprecated-for-removal, so lookup uses
         * Paper's registry.
         */
        @JvmStatic
        fun resolveType(name: String?): PotionEffectType? {
            if (name.isNullOrBlank()) {
                return null
            }
            val path = name.trim().lowercase(Locale.ROOT)
            return Registry.EFFECT.stream()
                .filter { effect -> effect.key.key == path }
                .findFirst()
                .orElse(null)
        }

        /**
         * Convert effect name on `recipes.yml` to [NamespacedKey] registry.
         */
        @JvmStatic
        fun keyOf(name: String?): NamespacedKey? = resolveType(name)?.key
    }
}

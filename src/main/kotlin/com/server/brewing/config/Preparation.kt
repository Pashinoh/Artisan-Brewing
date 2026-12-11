package com.server.brewing.config

import org.bukkit.Material
import org.bukkit.NamespacedKey

/**
 * One preparation of an ingredient.
 *
 * A preparation names the material it is made of, the kind of preparation, the
 * vanilla stations that produce it, the tag the prepared item carries, and the
 * model that tells the prepared item apart from the raw one.
 *
 * @param material  material the preparation is made of
 * @param kind      kind of the preparation
 * @param stations  vanilla stations that produce the preparation
 * @param tag       tag the prepared item carries
 * @param itemModel model of the prepared item, or null when it has none
 */
data class Preparation(
    val material: Material,
    val kind: Kind,
    val stations: List<Station>,
    val tag: String,
    val itemModel: NamespacedKey?
) {

    /**
     * The kind of a preparation.
     */
    enum class Kind(val id: String) {
        /** A preparation that is crushed at a crafting table or a stonecutter. */
        CRUSHED("crushed"),

        /** A preparation that is dried at a campfire or a smoker. */
        DRIED("dried");

        companion object {
            /**
             * The kind of that name, ignoring case, or null when it is unknown.
             */
            @JvmStatic
            fun byId(id: String?): Kind? {
                if (id.isNullOrBlank()) {
                    return null
                }
                val text = id.trim()
                return entries.firstOrNull { it.id.equals(text, ignoreCase = true) }
            }
        }
    }

    /**
     * The vanilla station that produces a preparation.
     */
    enum class Station(val id: String) {
        /** The vanilla crafting table. */
        CRAFTING_TABLE("crafting_table"),

        /** The vanilla stonecutter. */
        STONECUTTER("stonecutter"),

        /** The vanilla campfire. */
        CAMPFIRE("campfire"),

        /** The vanilla smoker. */
        SMOKER("smoker");

        companion object {
            /**
             * The station of that name, ignoring case, or null when it is
             * unknown.
             */
            @JvmStatic
            fun byName(name: String?): Station? {
                if (name.isNullOrBlank()) {
                    return null
                }
                val text = name.trim().uppercase()
                return entries.firstOrNull { it.name == text }
            }
        }
    }

    companion object {
        /**
         * The stations that produce a preparation of that kind.
         *
         * A crushed ingredient is made at a crafting table or a stonecutter, a
         * dried one at a campfire or a smoker.
         */
        @JvmStatic
        fun stationsOf(kind: Kind): Set<Station> = when (kind) {
            Kind.CRUSHED -> setOf(Station.CRAFTING_TABLE, Station.STONECUTTER)
            Kind.DRIED -> setOf(Station.CAMPFIRE, Station.SMOKER)
        }
    }
}

package com.server.brewing.config

/**
 * The portion state of a drink: the vessel that holds it, the doses that are
 * present, the pip slots the drink shows, and the duration of one dose.
 *
 * A sip is one full dose: the duration of a sip is the undivided duration of
 * the bottle it came from, so a vessel never cuts the power of a brew. The
 * number of pip slots is the capacity of the vessel, and it never grows.
 *
 * The state is stored in the extension object of the payload, so every drink
 * knows how many doses it holds and how many pip slots it shows.
 *
 * @param vesselId         id of the vessel that holds the drink, or null
 * @param sipsLeft         doses that are still present
 * @param sipsTotal        pip slots the drink shows
 * @param baseDurationTicks duration of one dose, per effect type
 * @param isWater          true when the vessel holds clean water, not a brew
 */
data class PortionState(
    val vesselId: String?,
    val sipsLeft: Int,
    val sipsTotal: Int,
    val baseDurationTicks: Map<String, Int>,
    val isWater: Boolean = false
) {

    companion object {
        /**
         * The state of a plain bottle: one dose in one slot.
         */
        val UNDIVIDED = PortionState(null, 1, 1, emptyMap())

        /**
         * Reads the portion state of a payload.
         *
         * A payload without sip entries reads as one dose in one slot, so a
         * bottle of an earlier release keeps working. A payload whose vessel
         * is not loaded falls back to a standard bottle with one dose, so a
         * removed vessel never breaks the item that carries it. The slots of a
         * vessel are always the capacity of its preset, so the pip count can
         * never grow beyond it.
         *
         * @param payload    payload of the item, or null
         * @param capacities capacity of every loaded vessel, by id
         */
        @JvmStatic
        fun resolve(payload: BrewPayload?, capacities: Map<String, Int>): PortionState {
            if (payload == null) {
                return UNDIVIDED
            }
            val vesselId = payload.vesselId()
            val base = payload.baseDurationByEffect().orEmpty()
            val water = payload.isWater()
            if (vesselId != null && !capacities.containsKey(vesselId)) {
                return PortionState(null, 1, 1, base, water)
            }
            val slots = vesselId?.let { capacities[it] } ?: (payload.sipsTotal() ?: 1)
            val total = slots.coerceAtLeast(0)
            val left = (payload.sipsLeft() ?: 1).coerceIn(0, total)
            return PortionState(vesselId, left, total, base, water)
        }
    }
}

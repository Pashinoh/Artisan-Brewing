package com.server.brewing.config

/**
 * The portion state of a drink: the vessel that holds it, the sips it was
 * divided into, the sips still present, and the undivided duration of its
 * effects.
 *
 * The state is stored in the extension object of the payload, so a drink that
 * was never divided carries no portion entries at all.
 */
data class PortionState(
    val vesselId: String?,
    val sipsLeft: Int,
    val sipsTotal: Int,
    val baseDurationTicks: Map<String, Int>
) {

    /**
     * True when the drink was divided into more than one sip.
     */
    val divided: Boolean get() = sipsTotal > 1

    companion object {
        /**
         * The state of a drink that was never divided.
         */
        val UNDIVIDED = PortionState(null, 1, 1, emptyMap())

        /**
         * Reads the portion state of a payload.
         *
         * A payload without sip entries reads as one sip out of one, so a
         * bottle of an earlier release keeps working. A payload whose vessel
         * is not loaded falls back to a standard bottle with one sip, so a
         * removed vessel never breaks the item that carries it.
         *
         * @param payload         payload of the item, or null
         * @param knownVesselIds  ids of the vessels the server has loaded
         */
        @JvmStatic
        fun resolve(payload: BrewPayload?, knownVesselIds: Set<String>): PortionState {
            if (payload == null) {
                return UNDIVIDED
            }
            val vesselId = payload.vesselId()
            val base = payload.baseDurationByEffect().orEmpty()
            if (vesselId != null && !knownVesselIds.contains(vesselId)) {
                return PortionState(null, 1, 1, base)
            }
            val total = (payload.sipsTotal() ?: 1).coerceAtLeast(0)
            val left = (payload.sipsLeft() ?: 1).coerceIn(0, total)
            return PortionState(vesselId, left, total, base)
        }
    }
}

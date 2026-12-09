package com.server.brewing.engine

/**
 * The division rules of a drink and the arithmetic of the vessels.
 *
 * Every function is a pure function of its arguments, so the rules can be
 * verified without a running server.
 */
object SipEngine {

    /**
     * Smallest duration one sip carries when the undivided drink lasts at
     * least a second.
     */
    const val MIN_PER_SIP_TICKS = 20

    /**
     * The duration one sip of an effect carries.
     *
     * The share of the undivided duration is rounded down and lifted to
     * [MIN_PER_SIP_TICKS] when the undivided duration reaches that mark, so an
     * effect never becomes invisible because it was divided. A drink shorter
     * than a second keeps at least one tick per sip. No sip ever carries more
     * effect time than the undivided drink did.
     *
     * @param baseTicks  undivided duration of the effect, in ticks
     * @param sipsTotal  number of sips the drink was divided into
     */
    @JvmStatic
    fun perSipTicks(baseTicks: Int, sipsTotal: Int): Int {
        if (baseTicks <= 0) {
            return 0
        }
        if (sipsTotal <= 1) {
            return baseTicks
        }
        val share = baseTicks / sipsTotal
        return if (baseTicks >= MIN_PER_SIP_TICKS) {
            share.coerceAtLeast(MIN_PER_SIP_TICKS).coerceAtMost(baseTicks)
        } else {
            share.coerceAtLeast(1).coerceAtMost(baseTicks)
        }
    }

    /**
     * The duration every effect carries after the division.
     */
    @JvmStatic
    fun perSipDurations(base: Map<String, Int>, sipsTotal: Int): Map<String, Int> =
        base.mapValues { (_, ticks) -> perSipTicks(ticks, sipsTotal) }

    /**
     * The undivided duration of the liquid that [sips] sips carry.
     *
     * @param base      undivided duration of every effect
     * @param sipsTotal number of sips the liquid is divided into
     * @param sips      sips that are taken out of the liquid
     */
    @JvmStatic
    fun liquidDurations(base: Map<String, Int>, sipsTotal: Int, sips: Int): Map<String, Int> =
        base.mapValues { (_, ticks) -> perSipTicks(ticks, sipsTotal) * sips }

    /**
     * The numbers of a vessel after a bottle was poured into it.
     *
     * The division basis of the vessel grows with the sips the bottle
     * contributes, so every sip of the vessel carries the same share of the
     * liquid it holds.
     *
     * @param vesselBase    undivided duration of the effects in the vessel
     * @param vesselTotal   sips the liquid in the vessel is divided into
     * @param vesselLeft    sips still present in the vessel
     * @param bottleContent undivided duration of the liquid the bottle carries
     * @param sipsPerBottle sips the vessel takes from one bottle
     */
    @JvmStatic
    fun pour(
        vesselBase: Map<String, Int>,
        vesselTotal: Int,
        vesselLeft: Int,
        bottleContent: Map<String, Int>,
        sipsPerBottle: Int
    ): PourResult = PourResult(
        merge(vesselBase, bottleContent),
        vesselTotal + sipsPerBottle,
        vesselLeft + sipsPerBottle
    )

    /**
     * The numbers of a decant: the bottle that leaves and what stays in the
     * vessel.
     *
     * The division basis of the vessel never changes, so the sips that stay
     * keep the power they had and the liquid never loses a remainder.
     *
     * @param vesselBase   undivided duration of the effects in the vessel
     * @param vesselTotal  sips the liquid in the vessel is divided into
     * @param vesselLeft   sips still present in the vessel
     * @param sipsPerBottle sips the vessel takes from one bottle
     */
    @JvmStatic
    fun decant(
        vesselBase: Map<String, Int>,
        vesselTotal: Int,
        vesselLeft: Int,
        sipsPerBottle: Int
    ): DecantResult {
        val moved = minOf(sipsPerBottle, vesselLeft)
        return DecantResult(
            liquidDurations(vesselBase, vesselTotal, moved),
            moved,
            vesselLeft - moved
        )
    }

    /**
     * The numbers of a vessel after a pour.
     */
    data class PourResult(
        val base: Map<String, Int>,
        val sipsTotal: Int,
        val sipsLeft: Int
    )

    /**
     * The numbers of a decant: the bottle that leaves and the sips left in the
     * vessel.
     */
    data class DecantResult(
        val bottleBase: Map<String, Int>,
        val bottleSips: Int,
        val vesselSipsLeft: Int
    )

    private fun merge(base: Map<String, Int>, added: Map<String, Int>): Map<String, Int> {
        val merged = LinkedHashMap<String, Int>(base)
        for ((key, ticks) in added) {
            merged[key] = (merged[key] ?: 0) + ticks
        }
        return merged
    }
}

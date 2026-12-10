package com.server.brewing.engine

/**
 * The arithmetic of the vessels.
 *
 * A sip is one full dose: the duration of a sip is the undivided duration of
 * the bottle it came from, so neither a pour nor a decant ever cuts the power
 * of a brew. A vessel holds a number of doses and shows a fixed number of pip
 * slots, the capacity of its preset.
 *
 * Every function is a pure function of its arguments, so the rules can be
 * verified without a running server.
 */
object SipEngine {

    /**
     * The duration one dose of an effect carries: the undivided duration of
     * the bottle the dose came from.
     *
     * @param baseTicks undivided duration of the effect, in ticks
     */
    @JvmStatic
    fun doseTicks(baseTicks: Int): Int = baseTicks.coerceAtLeast(0)

    /**
     * The numbers of a vessel after a bottle was poured into it.
     *
     * The slots of the vessel never grow: they are the capacity of the preset,
     * and the doses that are present never exceed them.
     *
     * @param vesselSipsLeft doses that were present in the vessel
     * @param addedSips      doses the bottle contributes
     * @param capacity       pip slots of the vessel
     */
    @JvmStatic
    fun pour(vesselSipsLeft: Int, addedSips: Int, capacity: Int): PourResult {
        val slots = capacity.coerceAtLeast(0)
        val left = (vesselSipsLeft.coerceAtLeast(0) + addedSips.coerceAtLeast(0))
            .coerceAtMost(slots)
        return PourResult(left, slots)
    }

    /**
     * The numbers of a decant: the doses that move and the doses that stay.
     *
     * @param vesselSipsLeft doses that were present in the vessel
     * @param sipsPerBottle  doses the vessel takes from one bottle
     */
    @JvmStatic
    fun decant(vesselSipsLeft: Int, sipsPerBottle: Int): DecantResult {
        val left = vesselSipsLeft.coerceAtLeast(0)
        val moved = minOf(sipsPerBottle.coerceAtLeast(0), left)
        return DecantResult(moved, left - moved)
    }

    /**
     * The score of a vessel after another bottle of the same brew was poured
     * into it: the average of the scores, weighted by the doses.
     *
     * The average is cut down, never rounded up, so a vessel never reaches a
     * score that its bottles did not reach.
     *
     * @param oldScore   score of the brew in the vessel
     * @param oldSips    doses that were present in the vessel
     * @param addedScore score of the brew that was poured in
     * @param addedSips  doses that were poured in
     */
    @JvmStatic
    fun blendScore(oldScore: Int, oldSips: Int, addedScore: Int, addedSips: Int): Int {
        val old = oldSips.coerceAtLeast(0)
        val added = addedSips.coerceAtLeast(0)
        val total = old + added
        if (total <= 0) {
            return oldScore.coerceIn(0, 100)
        }
        val weight = oldScore.coerceIn(0, 100).toLong() * old +
            addedScore.coerceIn(0, 100).toLong() * added
        return (weight / total).toInt().coerceIn(0, 100)
    }

    /**
     * The duration of one dose after another bottle was poured into the
     * vessel: the average of both durations, weighted by the doses.
     *
     * The average is cut down, never rounded up, so a vessel never reaches a
     * duration that its bottles did not reach.
     *
     * @param oldTicks   duration of the dose in the vessel, in ticks
     * @param oldSips    doses that were present in the vessel
     * @param addedTicks duration of the dose that was poured in, in ticks
     * @param addedSips  doses that were poured in
     */
    @JvmStatic
    fun blendDuration(oldTicks: Int, oldSips: Int, addedTicks: Int, addedSips: Int): Int {
        val old = oldSips.coerceAtLeast(0)
        val added = addedSips.coerceAtLeast(0)
        val total = old + added
        if (total <= 0) {
            return oldTicks.coerceAtLeast(0)
        }
        val weight = oldTicks.toLong() * old + addedTicks.toLong() * added
        return (weight / total).toInt().coerceAtLeast(0)
    }

    /**
     * The duration of every effect after another bottle was poured into the
     * vessel: each effect is blended on its own.
     *
     * An effect that only one side carries is blended as if the other side
     * carried none of it, so the doses that lack it dilute it.
     *
     * @param oldTicks   duration of every effect in the vessel, in ticks
     * @param oldSips    doses that were present in the vessel
     * @param addedTicks duration of every effect that was poured in, in ticks
     * @param addedSips  doses that were poured in
     */
    @JvmStatic
    fun blendDuration(
        oldTicks: Map<String, Int>,
        oldSips: Int,
        addedTicks: Map<String, Int>,
        addedSips: Int
    ): Map<String, Int> {
        val old = oldSips.coerceAtLeast(0)
        val added = addedSips.coerceAtLeast(0)
        if (old + added <= 0) {
            return oldTicks
        }
        val blended = LinkedHashMap<String, Int>()
        for (type in oldTicks.keys + addedTicks.keys) {
            blended[type] = blendDuration(
                oldTicks[type] ?: 0,
                old,
                addedTicks[type] ?: 0,
                added
            )
        }
        return blended
    }

    /**
     * The quality of a vessel after another bottle was poured into it.
     *
     * Two brews of the same quality keep that quality. Two brews of a
     * different quality dilute each other, so the vessel holds the weak tier:
     * a strong brew mixed with a weak one is not a strong brew any more.
     *
     * @param oldTier   tier of the brew in the vessel
     * @param addedTier tier of the brew that was poured in
     */
    @JvmStatic
    fun blendQuality(oldTier: QualityTier?, addedTier: QualityTier?): QualityTier {
        if (oldTier == null) {
            return addedTier ?: QualityTier.WEAK
        }
        if (addedTier == null) {
            return oldTier
        }
        return if (oldTier == addedTier) oldTier else QualityTier.WEAK
    }

    /**
     * The numbers of a vessel after a pour.
     */
    data class PourResult(
        val sipsLeft: Int,
        val sipsTotal: Int
    )

    /**
     * The numbers of a decant: the doses that leave and the doses that stay.
     */
    data class DecantResult(
        val movedSips: Int,
        val vesselSipsLeft: Int
    )
}

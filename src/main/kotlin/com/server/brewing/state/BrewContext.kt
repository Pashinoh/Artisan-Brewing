package com.server.brewing.state

import com.server.brewing.config.Recipe
import com.server.brewing.engine.ExtractionEngine
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.QualityTier
import java.util.UUID
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.Particle

/**
 * One brewing session in memory at a single cauldron coordinates.
 *
 * Extraction time is measured with monotonic clock [System.nanoTime] so system
 * clock jumps don't affect brewing results.
 */
class BrewContext(val world: UUID, val position: PackedBlockPos) {

    private val id: UUID = UUID.randomUUID()
    private val ingredients = mutableListOf<Material>()
    private val createdAtNanos: Long = System.nanoTime()

    private var state = BrewState.INFUSING
    private var recipe: Recipe? = null
    private var heatSource: HeatSource? = null
    private var lockedAtNanos: Long = 0
    private var frozenElapsedNanos: Long = 0
    private var peakAnnounced: Boolean = false
    private var starterUuid: UUID? = null
    private var starterName: String? = null
    private var bottlesHarvested: Int = 0
    private var lastInputNano: Long = 0L
    private var surfaceTint: SurfaceTint? = null
    private var visualTicks: Long = 0L

    fun id(): UUID = id

    fun state(): BrewState = state

    fun ingredients(): List<Material> = ingredients.toList()

    fun recipe(): Recipe? = recipe

    fun heatSource(): HeatSource? = heatSource

    fun peakAnnounced(): Boolean = peakAnnounced

    fun markPeakAnnounced() {
        peakAnnounced = true
    }

    fun starterUuid(): UUID? = starterUuid

    fun starterName(): String? = starterName

    fun setStarter(uuid: UUID, name: String) {
        starterUuid = uuid
        starterName = name
    }

    /** Number of bottles already drawn from this batch. */
    fun bottlesHarvested(): Int = bottlesHarvested

    /** 1-based index of the next bottle of this batch. */
    fun nextBatchIndex(): Int = bottlesHarvested + 1

    /**
     * Counts one harvested bottle and returns the new batch size.
     */
    fun recordHarvest(): Int {
        bottlesHarvested++
        return bottlesHarvested
    }

    /**
     * Adds ingredient to the collected list.
     */
    fun addIngredient(material: Material) {
        ingredients.add(material)
        invalidateSurfaceTint()
    }

    /**
     * Nanosecond timestamp of the last accepted ingredient input.
     */
    fun lastInputNano(): Long = lastInputNano

    /**
     * Records an accepted ingredient input.
     */
    fun markInput(now: Long) {
        lastInputNano = now
    }

    /**
     * True when an ingredient input is allowed at [now].
     *
     * Inputs within [windowNanos] of the last accepted one are ignored, so a
     * mouse bounce cannot ruin a freshly locked batch.
     */
    fun acceptsInput(now: Long, windowNanos: Long): Boolean =
        lastInputNano == 0L || now - lastInputNano >= windowNanos

    /**
     * Cached liquid surface tint of this session.
     */
    fun surfaceTint(): SurfaceTint? = surfaceTint

    /**
     * Stores the liquid surface tint so the visual task allocates no color per tick.
     */
    fun cacheSurfaceTint(tint: SurfaceTint) {
        surfaceTint = tint
    }

    /**
     * Drops the cached surface tint, for example when the ingredient list changed.
     */
    fun invalidateSurfaceTint() {
        surfaceTint = null
    }

    /**
     * Counts one visual task cycle and returns the ticks counted for this session.
     *
     * The visual task uses the counter to throttle the smoke and celebration
     * effects, so their cadence stays the same whatever the task interval is.
     */
    fun advanceVisualTicks(intervalTicks: Int): Long {
        visualTicks += maxOf(1, intervalTicks)
        return visualTicks
    }

    /**
     * True when the batch can no longer be saved.
     *
     * A ruined session is closed for good, and a brew that burned through its
     * ripening window can no longer be corrected. The check never touches the
     * session, so the item stays in the player's hand.
     *
     * This is the single definition of "spoiled": the ingredient guard, the
     * surface color, the status word, and the burnt potion all read it.
     *
     * @param effectiveSeconds effective extraction time of the brew
     * @param idealSeconds     ideal time of the locked recipe
     * @param windowSeconds    effective ripening window of the brew
     */
    fun isSpoiled(
        effectiveSeconds: Double,
        idealSeconds: Int,
        windowSeconds: Double
    ): Boolean {
        if (state == BrewState.RUINED) {
            return true
        }
        if (state != BrewState.BREWING) {
            return false
        }
        return ExtractionEngine.isBurnt(effectiveSeconds, idealSeconds, windowSeconds)
    }

    /**
     * Locks the recipe and starts extraction time calculation.
     */
    fun lock(lockedRecipe: Recipe, source: HeatSource) {
        recipe = lockedRecipe
        heatSource = source
        lockedAtNanos = System.nanoTime()
        state = BrewState.BREWING
    }

    /**
     * Ruins the session. Extraction time is frozen at the value when ruin occurred.
     */
    fun ruin() {
        if (state == BrewState.RUINED) {
            return
        }
        frozenElapsedNanos = if (state == BrewState.INFUSING) {
            0L
        } else {
            System.nanoTime() - lockedAtNanos
        }
        state = BrewState.RUINED
    }

    fun harvest() {
        state = BrewState.HARVESTED
    }

    /**
     * Real time since recipe locked, in nanoseconds.
     */
    fun elapsedNanos(): Long = when (state) {
        BrewState.BREWING -> System.nanoTime() - lockedAtNanos
        BrewState.RUINED, BrewState.HARVESTED -> frozenElapsedNanos
        else -> 0L
    }

    fun ageNanos(): Long = System.nanoTime() - createdAtNanos

    /**
     * Restores a persisted infusion without starting the extraction timer.
     */
    fun restoreInfusion(materials: List<Material>, harvested: Int) {
        ingredients.clear()
        ingredients.addAll(materials)
        bottlesHarvested = harvested
        state = BrewState.INFUSING
    }

    /**
     * Restores a persisted brew. The lock timestamp is rebuilt from the stored elapsed
     * time so that the extraction clock continues where it stopped instead of restarting.
     */
    fun restoreBrewing(
        lockedRecipe: Recipe,
        source: HeatSource,
        materials: List<Material>,
        harvested: Int,
        elapsedNanos: Long
    ) {
        ingredients.clear()
        ingredients.addAll(materials)
        bottlesHarvested = harvested
        recipe = lockedRecipe
        heatSource = source
        lockedAtNanos = System.nanoTime() - elapsedNanos
        state = BrewState.BREWING
    }
}

/**
 * Liquid surface tint of a brewing session.
 *
 * @param tier       tier of the brew, null while the session is infusing
 * @param candidates recipes that still match an infusing session
 * @param color      liquid color shown on the surface
 * @param spell      particle data of the effect wisp, built once with the tint
 */
data class SurfaceTint(
    val tier: QualityTier?,
    val candidates: List<Recipe>,
    val color: Color,
    val spell: Particle.Spell = Particle.Spell(color, 1.0f)
)

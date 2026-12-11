package com.server.brewing.state

import com.server.brewing.config.PluginConfig
import com.server.brewing.config.Recipe
import com.server.brewing.engine.ExtractionEngine
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.QualityTier
import com.server.brewing.engine.TerroirSample
import java.util.UUID
import org.bukkit.Color
import org.bukkit.Particle

/**
 * One brewing session in memory at a single cauldron coordinates.
 *
 * Extraction time is measured with monotonic clock [System.nanoTime] so system
 * clock jumps don't affect brewing results.
 */
class BrewContext(val world: UUID, val position: PackedBlockPos) {

    private val id: UUID = UUID.randomUUID()
    private val ingredients = mutableListOf<String>()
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
    private var terroir: TerroirSample = TerroirSample.EMPTY

    fun id(): UUID = id

    fun state(): BrewState = state

    /**
     * The ingredient keys collected so far.
     */
    fun ingredients(): List<String> = ingredients.toList()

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
     *
     * @param key ingredient key of the item that was added
     */
    fun addIngredient(key: String) {
        ingredients.add(key)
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
     *
     * The environment of the cauldron is sampled at this moment and frozen with
     * the session, so a storm that starts later never changes the brew.
     *
     * @param lockedRecipe the recipe that was completed
     * @param source       the heat source under the cauldron
     * @param sample       the environment sampled at the lock
     */
    fun lock(
        lockedRecipe: Recipe,
        source: HeatSource,
        sample: TerroirSample = TerroirSample.EMPTY
    ) {
        recipe = lockedRecipe
        heatSource = source
        terroir = sample
        lockedAtNanos = System.nanoTime()
        state = BrewState.BREWING
    }

    /**
     * The environment sampled at the lock of this session.
     */
    fun terroir(): TerroirSample = terroir

    /**
     * The effective extraction time of this session.
     *
     * The heat of the cauldron and the traits of the environment both stretch
     * the extraction, so every reader of the time uses the same value.
     *
     * @param config the settings of the plugin
     */
    fun effectiveSeconds(config: PluginConfig): Double {
        val source = heatSource ?: return 0.0
        return ExtractionEngine.effectiveElapsedSeconds(
            elapsedNanos(),
            config.multiplier(source) * terroir.speedMultiplier
        )
    }

    /**
     * The ripening window of this session.
     *
     * @param config the settings of the plugin
     */
    fun windowSeconds(config: PluginConfig): Double {
        val locked = recipe ?: return 0.0
        val source = heatSource ?: return locked.windowTimeSeconds.toDouble()
        return locked.windowTimeSeconds * config.windowMultiplier(source) * terroir.windowMultiplier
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
     *
     * @param keys      ingredient keys of the session
     * @param harvested bottles already drawn from the batch
     */
    fun restoreInfusion(keys: List<String>, harvested: Int) {
        ingredients.clear()
        ingredients.addAll(keys)
        bottlesHarvested = harvested
        state = BrewState.INFUSING
    }

    /**
     * Restores a persisted brew. The lock timestamp is rebuilt from the stored elapsed
     * time so that the extraction clock continues where it stopped instead of restarting.
     *
     * The sampled environment is restored with the session, so a brew that locked
     * with active traits keeps them after the restart.
     *
     * @param keys      ingredient keys of the session
     * @param harvested bottles already drawn from the batch
     * @param sample    environment sampled at the lock
     */
    fun restoreBrewing(
        lockedRecipe: Recipe,
        source: HeatSource,
        keys: List<String>,
        harvested: Int,
        elapsedNanos: Long,
        sample: TerroirSample = TerroirSample.EMPTY
    ) {
        ingredients.clear()
        ingredients.addAll(keys)
        bottlesHarvested = harvested
        recipe = lockedRecipe
        heatSource = source
        terroir = sample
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

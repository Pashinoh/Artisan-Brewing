package com.server.brewing.state

import com.server.brewing.config.Recipe
import com.server.brewing.engine.HeatSource
import java.util.UUID
import org.bukkit.Material

/**
 * One brewing session in memory at a single cauldron coordinates.
 *
 * Extraction time is measured with monotonic clock [System.nanoTime] so system
 * clock jumps don't affect brewing results.
 */
class BrewContext(val key: BlockKey) {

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

    /**
     * Adds ingredient to the collected list.
     */
    fun addIngredient(material: Material) {
        ingredients.add(material)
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
}

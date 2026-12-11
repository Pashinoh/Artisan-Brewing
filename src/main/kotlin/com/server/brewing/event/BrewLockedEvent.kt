package com.server.brewing.event

import com.server.brewing.engine.TerroirTrait
import com.server.brewing.state.PackedBlockPos
import java.util.UUID
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Published when the collected ingredient list completes a recipe.
 *
 * @param world   world of the cauldron
 * @param position position of the cauldron
 * @param recipeId id of the recipe that locked
 * @param traits  environment traits that were sampled at the lock
 */
class BrewLockedEvent(
    val world: UUID,
    val position: PackedBlockPos,
    val recipeId: String,
    val traits: Set<TerroirTrait> = emptySet()
) : Event() {
    override fun getHandlers(): HandlerList = HANDLERS

    companion object {
        private val HANDLERS = HandlerList()

        @JvmStatic
        fun getHandlerList(): HandlerList = HANDLERS
    }
}

package com.server.brewing.event

import com.server.brewing.state.PackedBlockPos
import java.util.UUID
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Published when the collected ingredient list completes a recipe.
 */
class BrewLockedEvent(
    val world: UUID,
    val position: PackedBlockPos,
    val recipeId: String
) : Event() {

    override fun getHandlers(): HandlerList = HANDLERS

    companion object {
        private val HANDLERS = HandlerList()

        @JvmStatic
        fun getHandlerList(): HandlerList = HANDLERS
    }
}

package com.server.brewing.event

import com.server.brewing.engine.QualityTier
import com.server.brewing.state.PackedBlockPos
import java.util.UUID
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Published when one bottle is harvested from a brewing session.
 */
class BrewHarvestedEvent(
    val world: UUID,
    val position: PackedBlockPos,
    val recipeId: String?,
    val tier: QualityTier,
    val score: Int,
    val brewerUuid: UUID,
    val brewerName: String,
    val batchIndex: Int
) : Event() {

    override fun getHandlers(): HandlerList = HANDLERS

    companion object {
        private val HANDLERS = HandlerList()

        @JvmStatic
        fun getHandlerList(): HandlerList = HANDLERS
    }
}

package com.server.brewing.api

import org.bukkit.entity.Player
import org.bukkit.event.Event
import org.bukkit.event.HandlerList

/**
 * Published whenever a player consumes a sip of a brew.
 *
 * The event carries the view of the brew that was sipped and the player who
 * drank it.
 */
class BrewSippedEvent(
    val brew: BrewData,
    val player: Player
) : Event() {

    override fun getHandlers(): HandlerList = HANDLERS

    companion object {
        private val HANDLERS = HandlerList()

        @JvmStatic
        fun getHandlerList(): HandlerList = HANDLERS
    }
}

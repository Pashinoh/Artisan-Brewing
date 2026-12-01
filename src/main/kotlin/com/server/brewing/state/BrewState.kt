package com.server.brewing.state

/**
 * Session brewing state at a single cauldron.
 */
enum class BrewState {
    /** Ingredients still being collected; extraction timer has not started. */
    INFUSING,

    /** Recipe locked; extraction timer running. */
    BREWING,

    /** Wrong ingredient added; session cannot be recovered. */
    RUINED,

    /** Session already harvested and closed. */
    HARVESTED
}

package com.server.brewing.api

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.BrewPayload
import com.server.brewing.config.PortionState
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.QualityTier
import java.util.UUID
import org.bukkit.Bukkit
import org.bukkit.inventory.ItemStack

/**
 * A read-only view of one brew.
 *
 * The view reports what the brew is, never how to change it: it exposes no
 * item, no payload, and no operation that writes.
 */
interface BrewData {

    /** Id of the recipe the brew was made from. */
    val recipeId: String

    /** Quality tier of the brew. */
    val quality: QualityTier

    /** Score of the brew, 0-100. */
    val score: Int

    /** Heat source the brew was brewed with. */
    val heatSource: HeatSource

    /** Uuid of the brewer. */
    val brewerUuid: UUID

    /** Name of the brewer. */
    val brewerName: String

    /** Sips still present. */
    val sipsLeft: Int

    /** Pip slots the drink shows: the capacity of its vessel, or one for a bottle. */
    val sipsTotal: Int

    /** Duration multiplier of a high precision brew, 1.0 for every other brew. */
    val potencyBonus: Double

    companion object {
        /** Name of the plugin that serves the API. */
        private const val PLUGIN_ID = "ArtisanBrewing"

        /**
         * The view of the brew that [item] carries, or null when the item
         * carries no brew.
         */
        @JvmStatic
        fun of(item: ItemStack): BrewData? {
            val plugin = Bukkit.getPluginManager().getPlugin(PLUGIN_ID) as? BrewingPlugin
                ?: return null
            return plugin.brewData(item)
        }
    }
}

/**
 * The view of a brew that a payload carries.
 */
internal class BrewView(
    override val recipeId: String,
    override val quality: QualityTier,
    override val score: Int,
    override val heatSource: HeatSource,
    override val brewerUuid: UUID,
    override val brewerName: String,
    override val sipsLeft: Int,
    override val sipsTotal: Int,
    override val potencyBonus: Double
) : BrewData {

    companion object {
        /**
         * The view of a payload, or null when the payload carries no brew.
         */
        @JvmStatic
        fun of(payload: BrewPayload?, portion: PortionState): BrewData? {
            if (payload == null) {
                return null
            }
            val recipeId = payload.recipeId ?: return null
            val quality = payload.qualityTier() ?: return null
            val heatSource = HeatSource.entries.firstOrNull { it.name == payload.heatSource }
                ?: return null
            val brewerUuid = payload.brewerUuid?.let { text ->
                try {
                    UUID.fromString(text)
                } catch (e: IllegalArgumentException) {
                    null
                }
            } ?: return null
            return BrewView(
                recipeId,
                quality,
                payload.score,
                heatSource,
                brewerUuid,
                payload.brewerName ?: "",
                portion.sipsLeft,
                portion.sipsTotal,
                payload.potencyBonus() ?: 1.0
            )
        }
    }
}

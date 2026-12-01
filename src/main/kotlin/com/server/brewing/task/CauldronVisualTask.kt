package com.server.brewing.task

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.Recipe
import com.server.brewing.engine.BrewStation
import com.server.brewing.engine.ExtractionEngine
import com.server.brewing.engine.QualityTier
import com.server.brewing.state.BlockKey
import com.server.brewing.state.BrewContext
import com.server.brewing.state.BrewState
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.entity.Player

/**
 * Repeating task for visual indicators, action bar status, and session consistency sweep.
 *
 * Particles and sounds are only sent to players within the configured radius.
 */
class CauldronVisualTask(private val plugin: BrewingPlugin) : Runnable {

    override fun run() {
        for (context in plugin.sessions().all()) {
            val cauldron = plugin.blockOf(context) ?: continue
            val heat = BrewStation.heatSourceOf(cauldron)
            if (!BrewStation.isWaterCauldron(cauldron) || heat == null) {
                cancelSession(cauldron)
                continue
            }
            when (context.state()) {
                BrewState.INFUSING -> showInfusing(cauldron, context)
                BrewState.BREWING -> showBrewing(cauldron, context, heat)
                BrewState.RUINED -> showRuined(cauldron)
                BrewState.HARVESTED -> {
                    // HARVESTED has already been removed from the registry.
                }
            }
        }
    }

    private fun showInfusing(cauldron: Block, context: BrewContext) {
        val candidates = plugin.recipes().candidatesFor(context.ingredients())
        var remaining = "?"
        if (candidates.size == 1) {
            val recipe: Recipe = candidates[0]
            val nextIndex = context.ingredients().size
            remaining = recipe.ingredients.subList(nextIndex, nextIndex + 1).joinToString(", ") { it.name }
        }
        for (viewer in viewers(cauldron)) {
            plugin.messages().actionBar(
                viewer,
                "status.infusing",
                Placeholder.unparsed("remaining", remaining)
            )
        }
    }

    private fun showBrewing(cauldron: Block, context: BrewContext, heat: com.server.brewing.engine.HeatSource) {
        val recipe = context.recipe() ?: return
        val effective = ExtractionEngine.effectiveElapsedSeconds(
            context.elapsedNanos(),
            plugin.pluginConfig().multiplier(heat)
        )
        val tier = ExtractionEngine.tier(
            effective,
            recipe.idealTimeSeconds,
            recipe.windowTimeSeconds,
            false
        )
        val remaining = maxOf(0.0, recipe.idealTimeSeconds + recipe.windowTimeSeconds - effective)

        if (tier == QualityTier.ARTISAN) {
            if (!context.peakAnnounced()) {
                context.markPeakAnnounced()
                for (viewer in viewers(cauldron)) {
                    viewer.playSound(cauldron.location, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.2f)
                }
            }
            for (viewer in viewers(cauldron)) {
                viewer.spawnParticle(
                    Particle.HAPPY_VILLAGER,
                    cauldron.location.add(0.5, 1.0, 0.5),
                    4,
                    0.3,
                    0.2,
                    0.3
                )
            }
        } else if (tier == QualityTier.WEAK) {
            for (viewer in viewers(cauldron)) {
                viewer.spawnParticle(
                    Particle.CLOUD,
                    cauldron.location.add(0.5, 1.0, 0.5),
                    6,
                    0.3,
                    0.2,
                    0.3
                )
            }
        } else {
            for (viewer in viewers(cauldron)) {
                viewer.spawnParticle(
                    Particle.SMOKE,
                    cauldron.location.add(0.5, 1.0, 0.5),
                    6,
                    0.3,
                    0.2,
                    0.3
                )
            }
        }

        for (viewer in viewers(cauldron)) {
            plugin.messages().actionBar(
                viewer,
                "status.brewing",
                Placeholder.unparsed("tier", tier.name),
                Placeholder.unparsed("remaining", String.format("%.0f", remaining))
            )
        }
    }

    private fun showRuined(cauldron: Block) {
        for (viewer in viewers(cauldron)) {
            viewer.spawnParticle(
                Particle.SMOKE,
                cauldron.location.add(0.5, 1.0, 0.5),
                6,
                0.3,
                0.2,
                0.3
            )
        }
        for (viewer in viewers(cauldron)) {
            plugin.messages().actionBar(viewer, "status.ruined")
        }
    }

    private fun cancelSession(cauldron: Block) {
        plugin.sessions().remove(BlockKey.of(cauldron))
        cauldron.world.spawnParticle(
            Particle.SMOKE,
            cauldron.location.add(0.5, 1.0, 0.5),
            20,
            0.3,
            0.3,
            0.3,
            0
        )
        cauldron.world.playSound(cauldron.location, Sound.BLOCK_FIRE_EXTINGUISH, 1.0f, 1.0f)
    }

    private fun viewers(cauldron: Block): List<Player> {
        val center: Location = cauldron.location.add(0.5, 0.5, 0.5)
        val radius = plugin.pluginConfig().visualRadiusBlocks.toDouble()
        return cauldron.world.getNearbyEntitiesByType(Player::class.java, center, radius).toList()
    }
}

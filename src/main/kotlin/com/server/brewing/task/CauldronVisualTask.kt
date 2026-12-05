package com.server.brewing.task

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.Recipe
import com.server.brewing.engine.BrewStation
import com.server.brewing.engine.ExtractionEngine
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.QualityTier
import com.server.brewing.state.BrewContext
import com.server.brewing.state.BrewState
import com.server.brewing.state.PackedBlockPos
import java.util.Locale
import java.util.UUID
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.entity.Player

/**
 * Repeating task for visual indicators, action bar status, and session consistency sweep.
 *
 * Particles and sounds are only sent to players within the configured radius. The status
 * line is only sent to players whose crosshair targets that cauldron.
 */
class CauldronVisualTask(private val plugin: BrewingPlugin) : Runnable {

    override fun run() {
        val sessions = plugin.sessions().all()
        if (sessions.isEmpty()) {
            return
        }
        val targeted = targetedViewers()
        for (context in sessions) {
            val cauldron = plugin.blockOf(context) ?: continue
            val heat = BrewStation.heatSourceOf(cauldron)
            if (!BrewStation.isWaterCauldron(cauldron) || heat == null) {
                cancelSession(cauldron)
                continue
            }
            val watchers = targeted[cauldron.world.uid]?.get(PackedBlockPos.of(cauldron)).orEmpty()
            when (context.state()) {
                BrewState.INFUSING -> showInfusing(cauldron, context, watchers)
                BrewState.BREWING -> showBrewing(cauldron, context, heat, watchers)
                BrewState.RUINED -> showRuined(cauldron, watchers)
                BrewState.HARVESTED -> {
                    // HARVESTED has already been removed from the registry.
                }
            }
        }
    }

    /**
     * Players grouped by the cauldron they are looking at, per world.
     */
    private fun targetedViewers(): Map<UUID, Map<PackedBlockPos, List<Player>>> {
        val result = HashMap<UUID, Map<PackedBlockPos, List<Player>>>()
        for (world in plugin.server.worlds) {
            val perWorld = HashMap<PackedBlockPos, MutableList<Player>>()
            for (player in world.players) {
                val target = player.getTargetBlockExact(INTERACTION_RANGE) ?: continue
                perWorld.getOrPut(PackedBlockPos.of(target)) { mutableListOf() }.add(player)
            }
            if (perWorld.isNotEmpty()) {
                result[world.uid] = perWorld
            }
        }
        return result
    }

    private fun showInfusing(cauldron: Block, context: BrewContext, watchers: List<Player>) {
        val collected = context.ingredients()
        val candidates = plugin.recipes().candidatesFor(collected)
        var remaining = "?"
        if (candidates.size == 1) {
            val recipe: Recipe = candidates[0]
            val nextIndex = collected.size
            remaining = recipe.ingredients.subList(nextIndex, nextIndex + 1).joinToString(", ") { it.name }
        }
        for (viewer in watchers) {
            plugin.messages().actionBar(
                viewer,
                "status.infusing",
                Placeholder.unparsed("remaining", remaining)
            )
        }
    }

    private fun showBrewing(
        cauldron: Block,
        context: BrewContext,
        heat: HeatSource,
        watchers: List<Player>
    ) {
        val recipe = context.recipe() ?: return
        val config = plugin.pluginConfig()
        val effective = ExtractionEngine.effectiveElapsedSeconds(
            context.elapsedNanos(),
            config.multiplier(heat)
        )
        val window = recipe.windowTimeSeconds * config.windowMultiplier(heat)
        val tier = ExtractionEngine.tier(
            effective,
            recipe.idealTimeSeconds,
            window,
            false,
            config.minSteepRatio
        )
        val remaining = maxOf(0.0, recipe.idealTimeSeconds + window - effective)
        val nearby = viewers(cauldron)

        if (tier == QualityTier.ARTISAN) {
            if (!context.peakAnnounced()) {
                context.markPeakAnnounced()
                for (viewer in nearby) {
                    viewer.playSound(cauldron.location, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.2f)
                }
            }
            for (viewer in nearby) {
                viewer.spawnParticle(
                    Particle.HAPPY_VILLAGER,
                    cauldron.location.add(0.5, 1.0, 0.5),
                    4,
                    0.3,
                    0.2,
                    0.3
                )
            }
        } else if (tier == QualityTier.WEAK || tier == QualityTier.RAW) {
            for (viewer in nearby) {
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
            for (viewer in nearby) {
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

        if (tier == QualityTier.RAW) {
            val steepRemaining = maxOf(0.0, recipe.idealTimeSeconds * config.minSteepRatio - effective)
            for (viewer in watchers) {
                plugin.messages().actionBar(
                    viewer,
                    "status.steeping",
                    Placeholder.unparsed("remaining", String.format(Locale.ROOT, "%.0f", steepRemaining))
                )
            }
            return
        }
        for (viewer in watchers) {
            plugin.messages().actionBar(
                viewer,
                "status.brewing",
                Placeholder.unparsed("tier", tier.name),
                Placeholder.unparsed("remaining", String.format(Locale.ROOT, "%.0f", remaining))
            )
        }
    }

    private fun showRuined(cauldron: Block, watchers: List<Player>) {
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
        for (viewer in watchers) {
            plugin.messages().actionBar(viewer, "status.ruined")
        }
    }

    private fun cancelSession(cauldron: Block) {
        plugin.sessions().remove(cauldron.world.uid, PackedBlockPos.of(cauldron))
        cauldron.world.spawnParticle(
            Particle.SMOKE,
            cauldron.location.add(0.5, 1.0, 0.5),
            20,
            0.3,
            0.3,
            0.3
        )
        cauldron.world.playSound(cauldron.location, Sound.BLOCK_FIRE_EXTINGUISH, 1.0f, 1.0f)
    }

    private fun viewers(cauldron: Block): List<Player> {
        val center: Location = cauldron.location.add(0.5, 0.5, 0.5)
        val radius = plugin.pluginConfig().visualRadiusBlocks.toDouble()
        return cauldron.world.getNearbyEntitiesByType(Player::class.java, center, radius).toList()
    }

    companion object {
        /** Distance in blocks a player has to look at the cauldron to get its status line. */
        const val INTERACTION_RANGE = 5
    }
}

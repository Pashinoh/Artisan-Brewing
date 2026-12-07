package com.server.brewing.task

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.Recipe
import com.server.brewing.engine.BrewStation
import com.server.brewing.engine.ExtractionEngine
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.QualityTier
import com.server.brewing.engine.SensoryCues
import com.server.brewing.state.BrewContext
import com.server.brewing.state.BrewState
import com.server.brewing.state.PackedBlockPos
import com.server.brewing.state.SurfaceTint
import java.util.Locale
import java.util.UUID
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.bukkit.Location
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.block.Block
import org.bukkit.entity.Player

/**
 * Repeating task for visual indicators, action bar status, and session consistency sweep.
 *
 * Particles and sounds are only sent to players within the configured radius. The status
 * line is only sent to players whose crosshair targets that cauldron, and never while a
 * transient interaction message owns the Action Bar.
 */
class CauldronVisualTask(private val plugin: BrewingPlugin) : Runnable {

    private val hudLock = HudPriorityLock()

    override fun run() {
        val sessions = plugin.sessions().all()
        if (sessions.isEmpty()) {
            return
        }
        hudLock.prune(System.nanoTime())
        val targeted = targetedViewers()
        val interval = plugin.pluginConfig().visualTaskIntervalTicks
        for (context in sessions) {
            val cauldron = plugin.blockOf(context) ?: continue
            val heat = BrewStation.heatSourceOf(cauldron)
            if (!BrewStation.isWaterCauldron(cauldron) || heat == null) {
                cancelSession(cauldron)
                continue
            }
            val position = PackedBlockPos.of(cauldron)
            val watchers = targeted[cauldron.world.uid]?.get(position).orEmpty()
            val surfaceCount = surfaceParticleCount(cauldron, position)
            val ticks = context.advanceVisualTicks(interval)
            when (context.state()) {
                BrewState.INFUSING -> showInfusing(cauldron, context, watchers, surfaceCount)
                BrewState.BREWING ->
                    showBrewing(cauldron, context, heat, watchers, surfaceCount, ticks)
                BrewState.RUINED ->
                    showRuined(cauldron, context, watchers, surfaceCount, ticks)
                BrewState.HARVESTED -> {
                    // HARVESTED has already been removed from the registry.
                }
            }
        }
    }

    /**
     * Holds the Action Bar of the player so the station status does not overwrite
     * a transient interaction message.
     */
    fun holdHud(player: Player) {
        hudLock.hold(player.uniqueId, System.nanoTime(), HUD_HOLD_NANOS)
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

    private fun showInfusing(
        cauldron: Block,
        context: BrewContext,
        watchers: List<Player>,
        surfaceCount: Int
    ) {
        val candidates = plugin.recipes().candidatesFor(context.ingredients())
        val tint = surfaceTint(context, null, candidates)
        val surface = BrewStation.surfaceLocation(cauldron)
        for (viewer in viewers(cauldron)) {
            viewer.spawnParticle(
                Particle.ENTITY_EFFECT,
                surface,
                surfaceCount,
                SURFACE_OFFSET_X,
                SURFACE_OFFSET_Y,
                SURFACE_OFFSET_Z,
                tint.color
            )
            viewer.spawnParticle(
                Particle.BUBBLE_POP,
                surface,
                1,
                SURFACE_OFFSET_X,
                SURFACE_OFFSET_Y,
                SURFACE_OFFSET_Z,
                0.0
            )
        }
        for (viewer in watchers) {
            sendStatus(viewer, "hud.infusing")
        }
    }

    private fun showBrewing(
        cauldron: Block,
        context: BrewContext,
        heat: HeatSource,
        watchers: List<Player>,
        surfaceCount: Int,
        ticks: Long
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
        val nearby = viewers(cauldron)
        val tint = surfaceTint(context, tier, emptyList())
        val surface = BrewStation.surfaceLocation(cauldron)

        when (tier) {
            QualityTier.ARTISAN -> {
                val entering = !context.peakAnnounced()
                if (entering) {
                    context.markPeakAnnounced()
                }
                if (entering || SensoryCues.artisanPulseDue(ticks)) {
                    for (viewer in nearby) {
                        viewer.spawnParticle(
                            Particle.ENTITY_EFFECT,
                            surface,
                            surfaceCount,
                            SURFACE_OFFSET_X,
                            SURFACE_OFFSET_Y,
                            SURFACE_OFFSET_Z,
                            tint.color
                        )
                        viewer.spawnParticle(
                            Particle.HAPPY_VILLAGER,
                            surface,
                            if (entering) ARTISAN_BURST else 1,
                            SURFACE_OFFSET_X,
                            SURFACE_OFFSET_Y,
                            SURFACE_OFFSET_Z
                        )
                    }
                }
                if (entering) {
                    for (viewer in nearby) {
                        viewer.playSound(cauldron.location, Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.2f)
                    }
                }
            }
            QualityTier.WEAK -> {
                for (viewer in nearby) {
                    viewer.spawnParticle(
                        Particle.ENTITY_EFFECT,
                        surface,
                        surfaceCount,
                        SURFACE_OFFSET_X,
                        SURFACE_OFFSET_Y,
                        SURFACE_OFFSET_Z,
                        tint.color
                    )
                    viewer.spawnParticle(
                        Particle.EFFECT,
                        surface,
                        1,
                        SURFACE_OFFSET_X,
                        SURFACE_OFFSET_Y,
                        SURFACE_OFFSET_Z,
                        WISP_EXTRA
                    )
                }
            }
            QualityTier.RAW -> {
                for (viewer in nearby) {
                    viewer.spawnParticle(
                        Particle.ENTITY_EFFECT,
                        surface,
                        surfaceCount,
                        SURFACE_OFFSET_X,
                        SURFACE_OFFSET_Y,
                        SURFACE_OFFSET_Z,
                        tint.color
                    )
                    viewer.spawnParticle(
                        Particle.BUBBLE_POP,
                        surface,
                        1,
                        SURFACE_OFFSET_X,
                        SURFACE_OFFSET_Y,
                        SURFACE_OFFSET_Z,
                        0.0
                    )
                }
            }
            QualityTier.BURNT -> {
                for (viewer in nearby) {
                    viewer.spawnParticle(
                        Particle.ENTITY_EFFECT,
                        surface,
                        surfaceCount,
                        SURFACE_OFFSET_X,
                        SURFACE_OFFSET_Y,
                        SURFACE_OFFSET_Z,
                        tint.color
                    )
                }
                if (SensoryCues.smokeDue(ticks)) {
                    for (viewer in nearby) {
                        viewer.spawnParticle(
                            Particle.SMOKE,
                            surface,
                            1,
                            SURFACE_OFFSET_X,
                            SURFACE_OFFSET_Y,
                            SURFACE_OFFSET_Z,
                            WISP_EXTRA
                        )
                    }
                }
            }
        }

        if (tier != QualityTier.BURNT) {
            val progress = SensoryCues.bandProgress(
                effective,
                recipe.idealTimeSeconds * config.minSteepRatio,
                recipe.idealTimeSeconds.toDouble()
            )
            val pitch = SensoryCues.pitchFor(tier, progress)
            for (viewer in nearby) {
                viewer.playSound(
                    cauldron.location,
                    Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT,
                    AMBIENT_VOLUME,
                    pitch
                )
            }
            if (tier == QualityTier.ARTISAN &&
                SensoryCues.warningCue(effective, recipe.idealTimeSeconds.toDouble(), window)
            ) {
                for (viewer in nearby) {
                    viewer.playSound(cauldron.location, Sound.BLOCK_LAVA_POP, WARNING_VOLUME, 1.0f)
                }
            }
        }

        for (viewer in watchers) {
            if (tier == QualityTier.RAW) {
                val remaining = maxOf(
                    0.0,
                    recipe.idealTimeSeconds * config.minSteepRatio - effective
                )
                sendStatus(
                    viewer,
                    "hud.steeping",
                    Placeholder.unparsed("remaining", String.format(Locale.ROOT, "%.0f", remaining))
                )
            } else {
                val remaining = maxOf(0.0, recipe.idealTimeSeconds + window - effective)
                sendStatus(
                    viewer,
                    "hud.brewing",
                    Placeholder.unparsed("tier", tier.name),
                    Placeholder.unparsed("bar", SensoryCues.progressBar(tier)),
                    Placeholder.unparsed("remaining", String.format(Locale.ROOT, "%.0f", remaining))
                )
            }
        }
    }

    private fun showRuined(
        cauldron: Block,
        context: BrewContext,
        watchers: List<Player>,
        surfaceCount: Int,
        ticks: Long
    ) {
        val tint = surfaceTint(context, QualityTier.BURNT, emptyList())
        val surface = BrewStation.surfaceLocation(cauldron)
        for (viewer in viewers(cauldron)) {
            viewer.spawnParticle(
                Particle.ENTITY_EFFECT,
                surface,
                surfaceCount,
                SURFACE_OFFSET_X,
                SURFACE_OFFSET_Y,
                SURFACE_OFFSET_Z,
                tint.color
            )
        }
        if (SensoryCues.smokeDue(ticks)) {
            for (viewer in viewers(cauldron)) {
                viewer.spawnParticle(
                    Particle.SMOKE,
                    surface,
                    1,
                    SURFACE_OFFSET_X,
                    SURFACE_OFFSET_Y,
                    SURFACE_OFFSET_Z,
                    WISP_EXTRA
                )
            }
        }
        for (viewer in watchers) {
            sendStatus(viewer, "hud.ruined")
        }
    }

    /**
     * Liquid color of the cauldron surface, cached on the session so no color is
     * allocated per tick.
     */
    private fun surfaceTint(
        context: BrewContext?,
        tier: QualityTier?,
        candidates: List<Recipe>
    ): SurfaceTint {
        val cached = context?.surfaceTint()
        if (cached != null && cached.tier == tier && sameCandidates(cached.candidates, candidates)) {
            return cached
        }
        val recipe = context?.recipe()
        val color = SensoryCues.surfaceColor(tier, recipe?.color, candidates.map { it.color })
        val tint = SurfaceTint(tier, candidates, color)
        context?.cacheSurfaceTint(tint)
        return tint
    }

    private fun sameCandidates(cached: List<Recipe>, current: List<Recipe>): Boolean {
        if (cached.size != current.size) {
            return false
        }
        for (index in cached.indices) {
            if (cached[index].id != current[index].id) {
                return false
            }
        }
        return true
    }

    /**
     * Surface particles per cauldron. Crowded chunks get fewer particles so a
     * dense cafe keeps its frame rate.
     */
    private fun surfaceParticleCount(cauldron: Block, position: PackedBlockPos): Int {
        val active = plugin.sessions().countInChunk(cauldron.world.uid, position.chunk())
        return if (active > LOD_CHUNK_LIMIT) LOD_SURFACE_PARTICLES else SURFACE_PARTICLES
    }

    private fun sendStatus(viewer: Player, key: String, vararg placeholders: TagResolver) {
        if (hudLock.isHeld(viewer.uniqueId, System.nanoTime())) {
            return
        }
        plugin.messages().actionBar(viewer, key, *placeholders)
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

        /** Nanoseconds a transient interaction message owns the Action Bar. */
        const val HUD_HOLD_NANOS = 1_500_000_000L

        /** Surface particles per cauldron in a normal chunk. */
        const val SURFACE_PARTICLES = 4

        /** Surface particles per cauldron in a crowded chunk. */
        const val LOD_SURFACE_PARTICLES = 1

        /** Active cauldrons in one chunk that switch the particle count down. */
        const val LOD_CHUNK_LIMIT = 6

        /** Volume of the ambient bubbling. */
        const val AMBIENT_VOLUME = 0.3f

        /** Volume of the warning pop before a brew burns. */
        const val WARNING_VOLUME = 0.4f

        /** Offset of a surface particle on the x axis. */
        const val SURFACE_OFFSET_X = 0.16

        /** Offset of a surface particle on the y axis. */
        const val SURFACE_OFFSET_Y = 0.02

        /** Offset of a surface particle on the z axis. */
        const val SURFACE_OFFSET_Z = 0.16

        /** Extra data of a wisp particle, kept inside the cauldron rim. */
        const val WISP_EXTRA = 0.01

        /** Happy villagers of the burst that marks the ripe window. */
        const val ARTISAN_BURST = 4
    }
}

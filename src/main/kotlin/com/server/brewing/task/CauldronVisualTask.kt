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
import java.util.UUID
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffectType

/**
 * Repeating task for visual indicators, action bar status, and session consistency sweep.
 *
 * Particles and sounds are only sent to players within the configured radius. The status
 * line is only sent to players whose crosshair targets that cauldron, and never while a
 * transient interaction message owns the Action Bar.
 *
 * Idle heated cauldrons bubble on their own, without a brewing session.
 */
class CauldronVisualTask(private val plugin: BrewingPlugin) : Runnable {

    private val hudLock = HudPriorityLock()

    override fun run() {
        hudLock.prune(System.nanoTime())
        // The world list and the player list are copied by the server API, so
        // they are read once per tick and shared by the passes below.
        val worlds = plugin.server.worlds
        val players = worlds.flatMap { it.players }
        val targeted = targetedViewers(players)
        val interval = plugin.pluginConfig().visualTaskIntervalTicks
        for (context in plugin.sessions().all()) {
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
        showIdleStations(worlds)
        scaldPlayers(players)
    }

    /**
     * Holds the Action Bar of the player so the station status does not overwrite
     * a transient interaction message.
     */
    fun holdHud(player: Player) {
        hudLock.hold(player.uniqueId, System.nanoTime(), HUD_HOLD_NANOS)
    }

    /**
     * True while the Action Bar of the player is held by an interaction
     * message, so the station status cannot overwrite it.
     */
    fun isHudHeld(player: Player): Boolean = hudLock.isHeld(player.uniqueId, System.nanoTime())

    /**
     * Players grouped by the cauldron they are looking at, per world.
     */
    private fun targetedViewers(players: List<Player>): Map<UUID, Map<PackedBlockPos, List<Player>>> {
        val result = HashMap<UUID, HashMap<PackedBlockPos, MutableList<Player>>>()
        for (player in players) {
            val target = player.getTargetBlockExact(INTERACTION_RANGE) ?: continue
            val perWorld = result.getOrPut(player.world.uid) { HashMap() }
            perWorld.getOrPut(PackedBlockPos.of(target)) { mutableListOf() }.add(player)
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
                SensoryCues.SURFACE_OFFSET_X,
                SensoryCues.SURFACE_OFFSET_Y,
                SensoryCues.SURFACE_OFFSET_Z,
                tint.color
            )
            viewer.spawnParticle(
                Particle.BUBBLE_POP,
                surface,
                1,
                SensoryCues.SURFACE_OFFSET_X,
                SensoryCues.SURFACE_OFFSET_Y,
                SensoryCues.SURFACE_OFFSET_Z,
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
        val tier = if (context.isSpoiled(effective, recipe.idealTimeSeconds, window)) {
            QualityTier.BURNT
        } else {
            ExtractionEngine.tier(
                effective,
                recipe.idealTimeSeconds,
                window,
                false,
                config.minSteepRatio
            )
        }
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
                            SensoryCues.SURFACE_OFFSET_X,
                            SensoryCues.SURFACE_OFFSET_Y,
                            SensoryCues.SURFACE_OFFSET_Z,
                            tint.color
                        )
                        viewer.spawnParticle(
                            Particle.HAPPY_VILLAGER,
                            surface,
                            if (entering) SensoryCues.ARTISAN_BURST else 1,
                            SensoryCues.SURFACE_OFFSET_X,
                            SensoryCues.SURFACE_OFFSET_Y,
                            SensoryCues.SURFACE_OFFSET_Z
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
                        SensoryCues.SURFACE_OFFSET_X,
                        SensoryCues.SURFACE_OFFSET_Y,
                        SensoryCues.SURFACE_OFFSET_Z,
                        tint.color
                    )
                    viewer.spawnParticle(
                        Particle.EFFECT,
                        surface,
                        1,
                        SensoryCues.SURFACE_OFFSET_X,
                        SensoryCues.SURFACE_OFFSET_Y,
                        SensoryCues.SURFACE_OFFSET_Z,
                        tint.spell
                    )
                }
            }
            QualityTier.RAW -> {
                for (viewer in nearby) {
                    viewer.spawnParticle(
                        Particle.ENTITY_EFFECT,
                        surface,
                        surfaceCount,
                        SensoryCues.SURFACE_OFFSET_X,
                        SensoryCues.SURFACE_OFFSET_Y,
                        SensoryCues.SURFACE_OFFSET_Z,
                        tint.color
                    )
                    viewer.spawnParticle(
                        Particle.BUBBLE_POP,
                        surface,
                        1,
                        SensoryCues.SURFACE_OFFSET_X,
                        SensoryCues.SURFACE_OFFSET_Y,
                        SensoryCues.SURFACE_OFFSET_Z,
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
                        SensoryCues.SURFACE_OFFSET_X,
                        SensoryCues.SURFACE_OFFSET_Y,
                        SensoryCues.SURFACE_OFFSET_Z,
                        tint.color
                    )
                }
                if (SensoryCues.smokeDue(ticks)) {
                    for (viewer in nearby) {
                        viewer.spawnParticle(
                            Particle.SMOKE,
                            surface,
                            1,
                            SensoryCues.SURFACE_OFFSET_X,
                            SensoryCues.SURFACE_OFFSET_Y,
                            SensoryCues.SURFACE_OFFSET_Z,
                            SensoryCues.WISP_EXTRA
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
                    SensoryCues.AMBIENT_VOLUME,
                    pitch
                )
            }
            if (tier == QualityTier.ARTISAN &&
                SensoryCues.warningCue(effective, recipe.idealTimeSeconds.toDouble(), window)
            ) {
                for (viewer in nearby) {
                    viewer.playSound(
                        cauldron.location,
                        Sound.BLOCK_LAVA_POP,
                        SensoryCues.WARNING_VOLUME,
                        1.0f
                    )
                }
            }
        }

        for (viewer in watchers) {
            val key = statusKey(tier)
            if (tier == QualityTier.RAW) {
                // The countdown tells the player how long the brew still simmers.
                val remaining = ExtractionEngine.secondsUntilWeak(
                    effective,
                    recipe.idealTimeSeconds,
                    config.minSteepRatio
                )
                sendStatus(viewer, key, Placeholder.unparsed("remaining", remaining.toString()))
            } else {
                sendStatus(viewer, key)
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
                SensoryCues.SURFACE_OFFSET_X,
                SensoryCues.SURFACE_OFFSET_Y,
                SensoryCues.SURFACE_OFFSET_Z,
                tint.color
            )
        }
        if (SensoryCues.smokeDue(ticks)) {
            for (viewer in viewers(cauldron)) {
                viewer.spawnParticle(
                    Particle.SMOKE,
                    surface,
                    1,
                    SensoryCues.SURFACE_OFFSET_X,
                    SensoryCues.SURFACE_OFFSET_Y,
                    SensoryCues.SURFACE_OFFSET_Z,
                    SensoryCues.WISP_EXTRA
                )
            }
        }
        for (viewer in watchers) {
            sendStatus(viewer, "hud.ruined")
        }
    }

    /**
     * The status word of a tier.
     *
     * Only the raw brew counts down. From the weak band up to the end of the
     * ripening window every tier shows the same word, so the timing has to be
     * guessed by ear and by eye. A brew that burned through its window says so.
     */
    private fun statusKey(tier: QualityTier): String = when (tier) {
        QualityTier.RAW -> "hud.simmering"
        QualityTier.WEAK, QualityTier.ARTISAN -> "hud.ready"
        QualityTier.BURNT -> "hud.burnt"
    }

    /**
     * Hot cauldrons scald the players who stand in them.
     *
     * The check lives in the visual task loop instead of a move event, so the
     * cost stays one block lookup per player and tick.
     */
    private fun scaldPlayers(players: List<Player>) {
        for (player in players) {
            if (!takesScald(player)) {
                continue
            }
            val feet = player.location
            val cauldron = feet.block
            if (cauldron.type != Material.WATER_CAULDRON) {
                continue
            }
            if (BrewStation.waterLevel(cauldron) < 1) {
                continue
            }
            if (BrewStation.heatSourceOf(cauldron) == null) {
                continue
            }
            if (!BrewStation.scaldsFeet(cauldron.location.y, feet.y)) {
                continue
            }
            player.damage(SensoryCues.SCALD_DAMAGE)
            player.playSound(
                feet,
                Sound.BLOCK_FIRE_EXTINGUISH,
                SensoryCues.SCALD_VOLUME,
                SensoryCues.SCALD_PITCH
            )
            player.spawnParticle(
                Particle.BUBBLE_POP,
                feet,
                SensoryCues.SCALD_BUBBLE_COUNT,
                0.0,
                0.0,
                0.0
            )
        }
    }

    /**
     * True when the player is exposed to the heat of a cauldron.
     */
    private fun takesScald(player: Player): Boolean {
        val boots = player.inventory.boots
        return BrewStation.takesScald(
            mode = player.gameMode,
            fireResistant = player.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE),
            frostWalkerBoots = boots.getEnchantmentLevel(Enchantment.FROST_WALKER) > 0
        )
    }

    /**
     * Bubbles on the idle heated cauldrons.
     *
     * The idle set is self healing: an entry that lost its water, its heat, or its
     * cauldron is dropped instead of bubbling forever.
     */
    private fun showIdleStations(worlds: List<World>) {
        val tick = Bukkit.getCurrentTick()
        for (world in worlds) {
            for (packed in plugin.sessions().idlePositions(world.uid)) {
                val position = PackedBlockPos(packed)
                if (!world.isChunkLoaded(position.x() shr 4, position.z() shr 4)) {
                    continue
                }
                val cauldron = world.getBlockAt(position.x(), position.y(), position.z())
                if (!BrewStation.isValidStation(cauldron) ||
                    plugin.sessions().at(world.uid, position) != null
                ) {
                    plugin.sessions().clearIdle(world.uid, position)
                    continue
                }
                val crowded = plugin.sessions().cauldronsInChunk(world.uid, position.chunk()) >
                    LOD_CHUNK_LIMIT
                val interval = if (crowded) {
                    SensoryCues.IDLE_BUBBLE_LOD_INTERVAL_TICKS
                } else {
                    SensoryCues.IDLE_BUBBLE_INTERVAL_TICKS
                }
                if (tick % interval != 0) {
                    continue
                }
                showIdleBubbles(cauldron, crowded)
            }
        }
    }

    /**
     * One bubble pop on an idle cauldron, with a quiet bubbling sound.
     *
     * A crowded chunk gets the bubble without the sound.
     */
    private fun showIdleBubbles(cauldron: Block, crowded: Boolean) {
        val surface = BrewStation.surfaceLocation(cauldron)
        for (viewer in viewers(cauldron)) {
            viewer.spawnParticle(
                Particle.BUBBLE_POP,
                surface,
                1,
                SensoryCues.SURFACE_OFFSET_X,
                SensoryCues.SURFACE_OFFSET_Y,
                SensoryCues.SURFACE_OFFSET_Z,
                0.0
            )
            if (!crowded) {
                viewer.playSound(
                    cauldron.location,
                    Sound.BLOCK_BUBBLE_COLUMN_UPWARDS_AMBIENT,
                    SensoryCues.IDLE_BUBBLE_VOLUME,
                    SensoryCues.IDLE_BUBBLE_PITCH
                )
            }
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
        // The ripe tint is the recipe color itself, so its wisp reuses the
        // particle data that was built with the recipe.
        val spell = if (tier == QualityTier.ARTISAN && recipe != null) {
            recipe.spell
        } else {
            Particle.Spell(color, 1.0f)
        }
        val tint = SurfaceTint(tier, candidates, color, spell)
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
            SensoryCues.PUFF_OFFSET,
            SensoryCues.PUFF_OFFSET,
            SensoryCues.PUFF_OFFSET
        )
        cauldron.world.playSound(cauldron.location, Sound.BLOCK_FIRE_EXTINGUISH, 1.0f, 1.0f)
        plugin.refreshIdleStation(cauldron)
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
    }
}

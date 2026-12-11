package com.server.brewing

import com.server.brewing.api.BrewData
import com.server.brewing.api.BrewView
import com.server.brewing.command.BrewCommand
import com.server.brewing.config.IngredientMatcher
import com.server.brewing.config.MessageConfig
import com.server.brewing.config.PluginConfig
import com.server.brewing.config.PotionEffectSpec
import com.server.brewing.config.Preparation
import com.server.brewing.config.PreparationRegistry
import com.server.brewing.config.Recipe
import com.server.brewing.config.RecipeRegistry
import com.server.brewing.config.VesselIngredient
import com.server.brewing.config.VesselRegistry
import com.server.brewing.engine.BeverageFactory
import com.server.brewing.engine.BrewStation
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.TerroirSample
import com.server.brewing.engine.TerroirTrait
import com.server.brewing.listener.AromaInspectListener
import com.server.brewing.listener.CauldronInteractListener
import com.server.brewing.listener.CauldronProtectionListener
import com.server.brewing.listener.SipConsumeListener
import com.server.brewing.listener.TerroirListener
import com.server.brewing.listener.VesselTransferListener
import com.server.brewing.state.ActiveCauldronRegistry
import com.server.brewing.state.BrewContext
import com.server.brewing.state.BrewState
import com.server.brewing.state.PackedBlockPos
import com.server.brewing.state.SessionPersistence
import com.server.brewing.task.CauldronVisualTask
import java.io.File
import java.util.UUID
import java.util.logging.Level
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.command.PluginCommand
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.inventory.CampfireRecipe
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.RecipeChoice
import org.bukkit.inventory.ShapelessRecipe
import org.bukkit.inventory.SmokingRecipe
import org.bukkit.inventory.StonecuttingRecipe
import org.bukkit.persistence.PersistentDataType
import org.bukkit.plugin.java.JavaPlugin

/**
 * Entry point for Artisan Brewing plugin.
 */
open class BrewingPlugin : JavaPlugin() {

    // The loader and the registry are filled by onEnable before any listener or
    // task can reach them. The session registry and the persistence stay
    // nullable because onDisable also runs after a failed enable.
    private lateinit var pluginConfig: PluginConfig
    private lateinit var messages: MessageConfig
    private lateinit var recipes: RecipeRegistry
    private lateinit var vessels: VesselRegistry
    private lateinit var beverages: BeverageFactory
    private lateinit var visualTask: CauldronVisualTask
    private lateinit var preparations: PreparationRegistry
    private lateinit var matcher: IngredientMatcher
    private var sessions: ActiveCauldronRegistry? = null
    private var persistence: SessionPersistence? = null

    /**
     * The crafting recipes of the vessel presets that are registered right now.
     */
    private val vesselRecipeKeys = mutableListOf<NamespacedKey>()

    /**
     * The crafting recipes of the preparations that are registered right now.
     */
    private val preparationRecipeKeys = mutableListOf<NamespacedKey>()

    /**
     * The flag that says a player already found the recipes of the plugin.
     */
    private val discoveryKey: NamespacedKey =
        requireNotNull(NamespacedKey.fromString("artisanbrewing:recipes_discovered")) {
            "invalid discovery key"
        }

    override fun onEnable() {
        saveDefaultConfig()
        saveResourceIfMissing("messages.yml")
        saveResourceIfMissing("recipes.yml")
        saveResourceIfMissing("vessels.yml")
        saveResourceIfMissing("preparations.yml")

        val loadedMessages = MessageConfig()
        val loadedRecipes = RecipeRegistry()
        messages = loadedMessages
        recipes = loadedRecipes
        beverages = BeverageFactory(loadedMessages)
        vessels = VesselRegistry(beverages)
        preparations = PreparationRegistry()
        matcher = IngredientMatcher(preparations)
        reload()

        sessions = ActiveCauldronRegistry(pluginConfig.maxActiveCauldronsPerChunk)
        persistence = SessionPersistence(dataFolder)
        val restored = restoreSessions()

        server.pluginManager.registerEvents(CauldronInteractListener(this), this)
        server.pluginManager.registerEvents(CauldronProtectionListener(this), this)
        server.pluginManager.registerEvents(SipConsumeListener(this), this)
        server.pluginManager.registerEvents(VesselTransferListener(this), this)
        server.pluginManager.registerEvents(AromaInspectListener(this), this)
        server.pluginManager.registerEvents(TerroirListener(this), this)

        val command: PluginCommand? = getCommand("brew")
        if (command != null) {
            val brewCommand = BrewCommand(this)
            command.setExecutor(brewCommand)
            command.tabCompleter = brewCommand
        }

        val interval = pluginConfig.visualTaskIntervalTicks
        val task = CauldronVisualTask(this)
        visualTask = task
        Bukkit.getScheduler().runTaskTimer(this, task, interval.toLong(), interval.toLong())

        warnOnUnknownServerVersion()
        logger.info(
            "Artisan Brewing active (${pluginMeta.version}, ${loadedRecipes.all().size} recipes loaded, " +
                "${loadedRecipes.ingredientPoolSize()} ingredients in the pool, $restored sessions restored)."
        )
    }

    override fun onDisable() {
        removeVesselRecipes()
        removePreparationRecipes()
        val registry = sessions
        val store = persistence
        if (registry != null && store != null) {
            if (!store.save(registry.all())) {
                logger.warning("Could not write active brewing sessions to ${store.file().name}.")
            }
        }
        sessions?.clear()
    }

    /**
     * Restores the sessions that were active when the server was last stopped.
     *
     * @return the number of restored sessions
     */
    private fun restoreSessions(): Int {
        val registry = sessions ?: return 0
        val store = persistence ?: return 0
        var restored = 0
        for (record in store.load()) {
            val context = restoreContext(record) ?: continue
            registry.register(context)
            restored++
        }
        return restored
    }

    /**
     * Rebuilds one persisted session, or returns null when it can no longer be resumed.
     */
    private fun restoreContext(record: SessionPersistence.PersistedSession): BrewContext? {
        val worldId = record.world?.let { text ->
            try {
                UUID.fromString(text)
            } catch (e: IllegalArgumentException) {
                null
            }
        } ?: return null
        val x = record.x ?: return null
        val y = record.y ?: return null
        val z = record.z ?: return null
        val sessionState = record.state ?: return null
        val world = Bukkit.getWorld(worldId) ?: return null
        val ingredients = record.ingredients.orEmpty().mapNotNull { key -> IngredientMatcher.normalize(key) }
        val harvested = record.bottlesHarvested ?: 0
        if (world.isChunkLoaded(x shr 4, z shr 4) && !isRestorableBlock(world, x, y, z)) {
            return null
        }
        val context = BrewContext(worldId, PackedBlockPos.of(x, y, z))
        if (sessionState == BrewState.BREWING.name) {
            val recipe = recipes.byId(record.recipeId) ?: return null
            val heatName = record.heatSource ?: return null
            val heat = HeatSource.entries.firstOrNull { it.name == heatName } ?: return null
            context.restoreBrewing(
                recipe,
                heat,
                ingredients,
                harvested,
                record.elapsedNanos ?: 0L,
                sampleOf(record)
            )
            return context
        }
        if (sessionState == BrewState.INFUSING.name) {
            context.restoreInfusion(ingredients, harvested)
            return context
        }
        return null
    }

    /**
     * The environment of a persisted session.
     *
     * A session of the previous schema version carries no traits, so it is
     * restored with an empty environment.
     */
    private fun sampleOf(record: SessionPersistence.PersistedSession): TerroirSample {
        val traits = record.traits.orEmpty().mapNotNull { TerroirTrait.byName(it) }
        return TerroirSample(traits.toSet())
    }

    /**
     * True when the cauldron still stands and still has a heat source.
     */
    private fun isRestorableBlock(world: World, x: Int, y: Int, z: Int): Boolean {
        val block: Block = world.getBlockAt(x, y, z)
        return BrewStation.isWaterCauldron(block) && BrewStation.heatSourceOf(block) != null
    }

    /**
     * Saves default files only if they don't exist. `saveResource` logs a warning
     * when the destination file already exists, so the call is handled carefully here.
     */
    private fun saveResourceIfMissing(name: String) {
        if (!File(dataFolder, name).exists()) {
            saveResource(name, false)
        }
    }

    /**
     * Reloads `config.yml`, `messages.yml`, `recipes.yml`, `vessels.yml`, and
     * `preparations.yml`.
     *
     * @return true if all files loaded successfully
     */
    fun reload(): Boolean {
        reloadConfig()
        pluginConfig = PluginConfig.load(config)

        val missingMessages = messages.load(readYaml("messages.yml"))
        if (missingMessages > 0) {
            logger.warning(
                "messages.yml is missing $missingMessages key(s); the packaged messages are used for them."
            )
        }

        val recipesYaml = readYaml("recipes.yml")
        val result = recipes.load(recipesYaml)
        for (error in result.errors) {
            logger.severe(error)
        }

        val vesselsYaml = readYaml("vessels.yml")
        val vesselResult = vessels.load(vesselsYaml)
        for (error in vesselResult.errors) {
            logger.severe(error)
        }
        registerVesselRecipes()

        val preparationsYaml = readYaml("preparations.yml")
        val preparationResult = preparations.load(preparationsYaml)
        for (error in preparationResult.errors) {
            logger.severe(error)
        }
        registerPreparationRecipes()

        warnUnknownEffectTypes()
        return result.errors.isEmpty() && vesselResult.errors.isEmpty() &&
            preparationResult.errors.isEmpty()
    }

    /**
     * Registers the crafting recipe of every loaded vessel preset.
     *
     * The recipes of the presets that are no longer loaded are removed first,
     * so a reload never leaves a duplicate or an orphaned recipe behind.
     */
    private fun registerVesselRecipes() {
        removeVesselRecipes()
        for (preset in vessels.all()) {
            val key = NamespacedKey.fromString("artisanbrewing:vessel_${preset.id}")
            if (key == null) {
                logger.severe("Vessel '${preset.id}' skipped: the recipe key is invalid.")
                continue
            }
            val recipe = ShapelessRecipe(key, vessels.createEmptyVessel(preset))
            var complete = true
            for (ingredient in preset.ingredients) {
                when (ingredient) {
                    is VesselIngredient.Material -> recipe.addIngredient(ingredient.material)
                    is VesselIngredient.Vessel -> {
                        val prerequisite = vessels.byId(ingredient.vesselId)
                        if (prerequisite == null) {
                            logger.severe(
                                "Vessel '${preset.id}' skipped: the prerequisite vessel " +
                                    "'${ingredient.vesselId}' is not loaded."
                            )
                            complete = false
                            continue
                        }
                        // The prerequisite has to be the empty vessel, so a filled
                        // one can never be consumed to upgrade a vessel.
                        recipe.addIngredient(
                            RecipeChoice.ExactChoice(vessels.createEmptyVessel(prerequisite))
                        )
                    }
                }
            }
            if (!complete) {
                continue
            }
            server.addRecipe(recipe)
            vesselRecipeKeys.add(key)
        }
    }

    /**
     * Removes every vessel recipe that is registered right now.
     */
    private fun removeVesselRecipes() {
        for (key in vesselRecipeKeys) {
            server.removeRecipe(key)
        }
        vesselRecipeKeys.clear()
    }

    /**
     * Registers the vanilla recipe of every loaded preparation.
     *
     * A crushed ingredient is made at a crafting table or a stonecutter, a
     * dried one at a campfire or a smoker. Every recipe carries the key
     * `artisanbrewing:prep_*`, so it can be found in the recipe book of the
     * player.
     */
    private fun registerPreparationRecipes() {
        removePreparationRecipes()
        for (preparation in preparations.all()) {
            val result = preparations.resultOf(preparation)
            for (station in preparation.stations) {
                val key = NamespacedKey.fromString("artisanbrewing:prep_${preparation.tag}_${station.id}")
                if (key == null) {
                    logger.severe(
                        "Preparation '${preparation.tag}' skipped: the recipe key is invalid."
                    )
                    continue
                }
                val recipe = when (station) {
                    Preparation.Station.CRAFTING_TABLE ->
                        ShapelessRecipe(key, result).also { it.addIngredient(preparation.material) }
                    Preparation.Station.STONECUTTER ->
                        StonecuttingRecipe(key, result, preparation.material)
                    Preparation.Station.CAMPFIRE ->
                        CampfireRecipe(key, result, preparation.material, 0.0f, DRYING_TICKS)
                    Preparation.Station.SMOKER ->
                        SmokingRecipe(key, result, preparation.material, 0.0f, DRYING_TICKS)
                }
                server.addRecipe(recipe)
                preparationRecipeKeys.add(key)
            }
        }
    }

    /**
     * Removes every preparation recipe that is registered right now.
     */
    private fun removePreparationRecipes() {
        for (key in preparationRecipeKeys) {
            server.removeRecipe(key)
        }
        preparationRecipeKeys.clear()
    }

    /**
     * One-line summary of the loaded state for the console log.
     */
    fun stateSummary(): String {
        val loaded = recipes.all().size
        val pool = recipes.ingredientPoolSize()
        val presets = vessels.all().size
        val active = sessions?.all()?.size ?: 0
        return "$loaded recipes loaded, $pool ingredients in the pool, " +
            "$presets vessel presets loaded, $active active sessions"
    }

    /**
     * Warning for unknown potion effect types. This check uses Paper's registry
     * so it only works on an active server.
     */
    private fun warnUnknownEffectTypes() {
        for (recipe in recipes.all()) {
            for (effect in recipe.effects) {
                if (PotionEffectSpec.resolveType(effect.type) == null) {
                    logger.warning(
                        "Recipe '${recipe.id}' uses unknown effect '${effect.type}'; " +
                            "the effect will not be applied."
                    )
                }
            }
        }
    }

    private fun readYaml(name: String): YamlConfiguration {
        val file = File(dataFolder, name)
        val yaml = YamlConfiguration()
        if (!file.exists()) {
            logger.warning("File $name not found, using defaults.")
            return yaml
        }
        try {
            yaml.load(file)
        } catch (e: Exception) {
            logger.log(Level.SEVERE, "Failed to read $name: ${e.message}")
        }
        return yaml
    }

    /**
     * Warns administrators if the server is newer than the tested release.
     */
    private fun warnOnUnknownServerVersion() {
        detectUntestedVersion(Bukkit.getMinecraftVersion())?.let { message -> logger.warning(message) }
    }

    /**
     * The cauldron block of a session, or null if the world or the chunk is
     * not loaded.
     */
    fun blockOf(context: BrewContext): Block? = blockAt(context.world, context.position)

    /**
     * The block of a position, or null if the world or the chunk is not loaded.
     *
     * Unloaded chunks should not trigger cancellation by sweep task because sessions
     * must persist until the chunk reloads.
     */
    fun blockAt(world: UUID, position: PackedBlockPos): Block? {
        val target: World? = Bukkit.getWorld(world)
        if (target == null) {
            return null
        }
        if (!target.isChunkLoaded(position.x() shr 4, position.z() shr 4)) {
            return null
        }
        return target.getBlockAt(position.x(), position.y(), position.z())
    }

    /**
     * Discovers the recipes of the plugin in the recipe book of a player.
     *
     * The discovery runs once per player: the flag lives in the persistent data
     * container of the player, so a second interaction discovers nothing again.
     * No interface of the plugin is opened.
     */
    fun discoverRecipesOnce(player: Player) {
        val container = player.persistentDataContainer
        if (container.has(discoveryKey, PersistentDataType.BYTE)) {
            return
        }
        container.set(discoveryKey, PersistentDataType.BYTE, 1.toByte())
        val keys = vesselRecipeKeys + preparationRecipeKeys
        if (keys.isNotEmpty()) {
            player.discoverRecipes(keys)
        }
    }

    fun pluginConfig(): PluginConfig = pluginConfig

    fun messages(): MessageConfig = messages

    fun recipes(): RecipeRegistry = recipes

    fun vessels(): VesselRegistry = vessels

    /**
     * The matcher that resolves an item into its ingredient key.
     */
    fun matcher(): IngredientMatcher = matcher

    /**
     * The preparations that are loaded right now.
     */
    fun preparations(): PreparationRegistry = preparations

    /**
     * The view of the brew an item carries, or null when it carries none.
     */
    fun brewData(item: ItemStack): BrewData? {
        val payload = beverages.payloadOf(item) ?: return null
        val portion = beverages.portionOf(item, vessels.capacities()) ?: return null
        return BrewView.of(payload, portion)
    }

    fun sessions(): ActiveCauldronRegistry =
        sessions ?: error("the brewing registry is not ready")

    fun beverages(): BeverageFactory = beverages

    /**
     * The visual task, which owns the Action Bar priority lock.
     */
    fun visualTask(): CauldronVisualTask = visualTask

    /**
     * Registers or clears the idle heated cauldron entry of a block.
     *
     * A cauldron is idle when it holds water, stands above a lit heat source, and
     * carries no brewing session. The idle set is the only place the visual task
     * learns about warm water, so it is refreshed whenever one of those three
     * changes.
     */
    fun refreshIdleStation(block: Block) {
        val registry = sessions ?: return
        val position = PackedBlockPos.of(block)
        val idle = BrewStation.isWaterCauldron(block) &&
            BrewStation.heatSourceOf(block) != null &&
            registry.at(block) == null
        if (idle) {
            registry.markIdle(block.world.uid, position)
        } else {
            registry.clearIdle(block.world.uid, position)
        }
    }

    companion object {
        /**
         * Highest Paper release verified with full testing (smoke test 26.1–26.3 only
         * shows loading, not full behavior). Releases above this show a warning.
         */
        const val HIGHEST_TESTED_VERSION = "26.3"

        /** The ticks a dried preparation needs in a campfire or a smoker. */
        const val DRYING_TICKS = 100

        @JvmStatic
        internal fun detectUntestedVersion(version: String?): String? {
            if (version.isNullOrBlank() || compareVersions(version, HIGHEST_TESTED_VERSION) <= 0) {
                return null
            }
            return "Server Paper $version is newer than the highest tested version " +
                "($HIGHEST_TESTED_VERSION). Plugin behavior is not guaranteed on this release."
        }

        fun compareVersions(left: String, right: String): Int {
            val a = left.split(".")
            val b = right.split(".")
            for (i in 0 until maxOf(a.size, b.size)) {
                val av = if (i < a.size) parseInt(a[i]) else 0
                val bv = if (i < b.size) parseInt(b[i]) else 0
                if (av != bv) {
                    return Integer.compare(av, bv)
                }
            }
            return 0
        }

        fun parseInt(value: String): Int = try {
            value.toInt()
        } catch (e: NumberFormatException) {
            0
        }
    }
}

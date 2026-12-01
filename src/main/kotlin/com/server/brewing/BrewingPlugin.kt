package com.server.brewing

import com.server.brewing.command.BrewCommand
import com.server.brewing.config.MessageConfig
import com.server.brewing.config.PluginConfig
import com.server.brewing.config.PotionEffectSpec
import com.server.brewing.config.Recipe
import com.server.brewing.config.RecipeRegistry
import com.server.brewing.engine.BeverageFactory
import com.server.brewing.listener.CauldronInteractListener
import com.server.brewing.listener.CauldronProtectionListener
import com.server.brewing.state.ActiveCauldronRegistry
import com.server.brewing.state.BrewContext
import com.server.brewing.task.CauldronVisualTask
import java.io.File
import java.util.logging.Level
import org.bukkit.Bukkit
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.command.PluginCommand
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.plugin.java.JavaPlugin

/**
 * Entry point for Artisan Brewing plugin.
 */
class BrewingPlugin : JavaPlugin() {

    private var pluginConfig: PluginConfig? = null
    private var messages: MessageConfig? = null
    private var recipes: RecipeRegistry? = null
    private var sessions: ActiveCauldronRegistry? = null
    private var beverages: BeverageFactory? = null

    override fun onEnable() {
        saveDefaultConfig()
        saveResourceIfMissing("messages.yml")
        saveResourceIfMissing("recipes.yml")

        val loadedMessages = MessageConfig()
        val loadedRecipes = RecipeRegistry()
        messages = loadedMessages
        recipes = loadedRecipes
        reload()

        sessions = ActiveCauldronRegistry(pluginConfig!!.maxActiveCauldronsPerChunk)
        beverages = BeverageFactory(loadedMessages)

        server.pluginManager.registerEvents(CauldronInteractListener(this), this)
        server.pluginManager.registerEvents(CauldronProtectionListener(this), this)

        val command: PluginCommand? = getCommand("brew")
        if (command != null) {
            command.setExecutor(BrewCommand(this))
        }

        val interval = pluginConfig!!.visualTaskIntervalTicks
        Bukkit.getScheduler().runTaskTimer(this, CauldronVisualTask(this), interval.toLong(), interval.toLong())

        warnOnUnknownServerVersion()
        logger.info("Artisan Brewing active (${loadedRecipes.all().size} recipes loaded).")
    }

    override fun onDisable() {
        sessions?.clear()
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
     * Reloads `config.yml`, `messages.yml`, and `recipes.yml`.
     *
     * @return true if all files loaded successfully
     */
    fun reload(): Boolean {
        reloadConfig()
        pluginConfig = PluginConfig.load(config)

        messages!!.load(readYaml("messages.yml"))

        val recipesYaml = readYaml("recipes.yml")
        val result = recipes!!.load(recipesYaml)
        for (error in result.errors) {
            logger.severe(error)
        }
        if (result.errors.isEmpty()) {
            logger.info("Recipes loaded: ${result.recipes.size} valid recipes.")
        }
        warnUnknownEffectTypes()
        return result.errors.isEmpty()
    }

    /**
     * Warning for unknown potion effect types. This check uses Paper's registry
     * so it only works on an active server.
     */
    private fun warnUnknownEffectTypes() {
        for (recipe in recipes!!.all()) {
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
     * Cauldron block key for a session, or null if the world/chunk is not loaded.
     *
     * Unloaded chunks should not trigger cancellation by sweep task because sessions
     * must persist until the chunk reloads.
     */
    fun blockOf(context: BrewContext): Block? {
        val key = context.key
        val world: World? = Bukkit.getWorld(key.world)
        if (world == null || !world.isChunkLoaded(key.chunkX().toInt(), key.chunkZ().toInt())) {
            return null
        }
        return world.getBlockAt(key.x, key.y, key.z)
    }

    fun pluginConfig(): PluginConfig = pluginConfig!!

    fun messages(): MessageConfig = messages!!

    fun recipes(): RecipeRegistry = recipes!!

    fun sessions(): ActiveCauldronRegistry = sessions!!

    fun beverages(): BeverageFactory = beverages!!

    companion object {
        /**
         * Highest Paper release verified with full testing (smoke test 26.1–26.3 only
         * shows loading, not full behavior). Releases above this show a warning.
         */
        const val HIGHEST_TESTED_VERSION = "26.2"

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

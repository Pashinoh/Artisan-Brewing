package com.server.brewing.command

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.BrewPayload
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.QualityTier
import java.util.Locale
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.NamespacedKey
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player
import org.bukkit.persistence.PersistentDataType

/**
 * Command `/brew reload`, `/brew give <recipe> <tier> [player]`, and `/brew info`.
 */
class BrewCommand(private val plugin: BrewingPlugin) : CommandExecutor, TabCompleter {

    override fun onCommand(
        sender: CommandSender,
        command: Command,
        label: String,
        args: Array<out String>
    ): Boolean {
        if (!sender.hasPermission(PERMISSION)) {
            plugin.messages().send(sender, "command.no-permission")
            return true
        }
        if (args.isEmpty() || !SUBCOMMANDS.contains(args[0].lowercase(Locale.ROOT))) {
            plugin.messages().send(sender, "command.usage")
            return true
        }
        return when {
            args[0].equals("reload", ignoreCase = true) -> reload(sender)
            args[0].equals("give", ignoreCase = true) -> give(sender, args)
            else -> info(sender)
        }
    }

    override fun onTabComplete(
        sender: CommandSender,
        command: Command,
        label: String,
        args: Array<out String>
    ): List<String> {
        if (!sender.hasPermission(PERMISSION)) {
            return emptyList()
        }
        val isGive = args.isNotEmpty() && args[0].equals("give", ignoreCase = true)
        return when (args.size) {
            1 -> matching(args[0], SUBCOMMANDS)
            2 -> if (isGive) matching(args[1], recipeIds()) else emptyList()
            3 -> if (isGive) matching(args[2], TIER_NAMES) else emptyList()
            4 -> if (isGive) matching(args[3], playerNames()) else emptyList()
            else -> emptyList()
        }
    }

    private fun reload(sender: CommandSender): Boolean {
        val clean = plugin.reload()
        plugin.messages().send(
            sender,
            if (clean) "command.reload-ok" else "command.reload-fail",
            Placeholder.unparsed("count", plugin.recipes().all().size.toString())
        )
        plugin.logger.info("Artisan Brewing configuration reloaded (${plugin.stateSummary()}).")
        return true
    }

    /**
     * Shows the payload of the item in the sender's main hand.
     */
    private fun info(sender: CommandSender): Boolean {
        val player = sender as? Player
        if (player == null) {
            plugin.messages().send(sender, "command.info-player-required")
            return true
        }
        val meta = player.inventory.itemInMainHand.itemMeta
        val json = meta?.persistentDataContainer?.get(PAYLOAD_KEY, PersistentDataType.STRING)
        val payload = BrewPayload.parse(json)
        if (payload == null) {
            plugin.messages().send(sender, "command.info-not-brew")
            return true
        }
        plugin.messages().send(sender, "command.info-header")
        infoField(sender, "recipe_id", payload.recipeId)
        infoField(sender, "quality", payload.quality)
        infoField(sender, "score", payload.score.toString())
        infoField(sender, "heat_source", payload.heatSource)
        infoField(sender, "brewer_name", payload.brewerName)
        val ext = payload.ext.orEmpty()
        if (ext.isEmpty()) {
            plugin.messages().send(sender, "command.info-empty")
        } else {
            for (key in ext.keys.sorted()) {
                if (key == BrewPayload.EXT_ENV) {
                    // The environment is a group of fields, so every one of
                    // them is printed on a line of its own.
                    for ((field, value) in payload.environment().orEmpty()) {
                        infoField(sender, "env.$field", formatValue(value))
                    }
                    continue
                }
                infoField(sender, key, formatValue(ext[key]))
            }
        }
        return true
    }

    /**
     * One payload field in the chat.
     */
    private fun infoField(sender: CommandSender, field: String, value: String?) {
        plugin.messages().send(
            sender,
            "command.info-field",
            Placeholder.unparsed("field", field),
            Placeholder.unparsed("value", value ?: "-")
        )
    }

    /**
     * A readable form of an extension value; JSON numbers arrive as doubles.
     */
    private fun formatValue(value: Any?): String = when (value) {
        null -> "-"
        is Double -> if (value == value.toLong().toDouble()) value.toLong().toString() else value.toString()
        is List<*> -> value.joinToString(", ") { entry -> entry.toString() }
        else -> value.toString()
    }

    /**
     * Gives a bottle of a recipe to a player.
     *
     * The bottle is built by the beverage factory, so it carries the same
     * payload, lore, and potion flags as a bottle taken from a cauldron.
     */
    private fun give(sender: CommandSender, args: Array<out String>): Boolean {
        if (args.size < 3) {
            plugin.messages().send(sender, "command.give-usage")
            return true
        }
        val recipeId = args[1]
        val recipe = plugin.recipes().byId(recipeId)
        if (recipe == null) {
            plugin.messages().send(
                sender,
                "command.give-unknown-recipe",
                Placeholder.unparsed("recipe", recipeId)
            )
            return true
        }
        val tier = QualityTier.harvestable(args[2])
        if (tier == null) {
            plugin.messages().send(
                sender,
                "command.give-unknown-tier",
                Placeholder.unparsed("tier", args[2])
            )
            return true
        }
        val target = resolveTarget(sender, args) ?: return true

        val config = plugin.pluginConfig()
        val score = scoreFor(tier)
        val highPrecision = tier == QualityTier.ARTISAN && score >= config.highPrecisionThreshold
        val item = plugin.beverages().create(
            recipe = recipe,
            tier = tier,
            score = score,
            brewer = target,
            heat = HeatSource.CAMPFIRE,
            batchIndex = 1,
            highPrecision = highPrecision,
            highPrecisionDurationMultiplier = config.highPrecisionDurationMultiplier,
            spoiled = tier == QualityTier.BURNT
        )
        for ((_, leftover) in target.inventory.addItem(item)) {
            target.world.dropItemNaturally(target.location, leftover)
        }
        plugin.messages().send(
            sender,
            "command.give-ok",
            Placeholder.unparsed("recipe", recipe.id),
            Placeholder.unparsed("tier", tier.name),
            Placeholder.unparsed("player", target.name)
        )
        return true
    }

    /**
     * The player who receives the bottle, or null when the target cannot be
     * resolved. The sender receives it when no name is given, and the console
     * must name one.
     */
    private fun resolveTarget(sender: CommandSender, args: Array<out String>): Player? {
        if (args.size >= 4) {
            val name = args[3]
            val player = plugin.server.getPlayerExact(name)
            if (player == null) {
                plugin.messages().send(
                    sender,
                    "command.give-unknown-player",
                    Placeholder.unparsed("player", name)
                )
            }
            return player
        }
        if (sender is Player) {
            return sender
        }
        plugin.messages().send(sender, "command.give-player-required")
        return null
    }

    /**
     * Representative score of a tier.
     *
     * The weak band runs from 40 to 69, the artisan band from 70 to 100.
     */
    private fun scoreFor(tier: QualityTier): Int = when (tier) {
        QualityTier.WEAK -> 55
        QualityTier.ARTISAN -> 100
        else -> 0
    }

    private fun recipeIds(): List<String> = plugin.recipes().all().map { it.id }

    private fun playerNames(): List<String> = plugin.server.onlinePlayers.map { it.name }

    /**
     * The options that start with the typed prefix.
     */
    private fun matching(prefix: String, options: Collection<String>): List<String> {
        val lower = prefix.lowercase(Locale.ROOT)
        return options.filter { it.lowercase(Locale.ROOT).startsWith(lower) }
    }

    private companion object {
        const val PERMISSION = "brewing.admin"

        val SUBCOMMANDS = listOf("reload", "give", "info")

        val TIER_NAMES = listOf("WEAK", "ARTISAN", "BURNT")

        val PAYLOAD_KEY: NamespacedKey =
            requireNotNull(NamespacedKey.fromString(BrewPayload.PAYLOAD_KEY)) {
                "invalid payload key: ${BrewPayload.PAYLOAD_KEY}"
            }
    }
}

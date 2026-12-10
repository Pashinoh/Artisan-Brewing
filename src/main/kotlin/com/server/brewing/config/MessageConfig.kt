package com.server.brewing.config

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.bukkit.command.CommandSender
import org.bukkit.configuration.file.FileConfiguration
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player

/**
 * All player-facing text from `messages.yml`, rendered with MiniMessage.
 *
 * Messages without placeholders are compiled once per load into immutable
 * components, so the Action Bar of the visual task costs no parsing per tick.
 * Messages with placeholders are rendered on demand with a tag resolver.
 *
 * No message strings are written directly in plugin classes.
 */
class MessageConfig {

    private val miniMessage = MiniMessage.miniMessage()
    private val standardTags = miniMessage.tags()
    private val raw = mutableMapOf<String, String>()
    private val compiled = mutableMapOf<String, Component>()

    /**
     * Loads the messages of the server file.
     *
     * Every key the server file misses is taken from the messages packaged with
     * the plugin, so a file written for an older release keeps working when a
     * new release adds messages.
     *
     * @return the number of keys taken from the packaged messages
     */
    fun load(config: FileConfiguration): Int {
        raw.clear()
        compiled.clear()
        val serverKeys = mutableSetOf<String>()
        for (key in config.getKeys(true)) {
            if (!config.isString(key)) {
                continue
            }
            val text = config.getString(key, "") ?: ""
            if (text.isBlank() && alwaysAnswered(key)) {
                // A blank aroma hint would silence the answer, so the
                // packaged text is used instead.
                continue
            }
            serverKeys.add(key)
            raw[key] = text
        }
        var filled = 0
        for ((key, text) in packagedMessages()) {
            if (serverKeys.contains(key)) {
                continue
            }
            raw[key] = text
            filled++
        }
        for ((key, text) in BUILT_IN) {
            if (raw.containsKey(key)) {
                continue
            }
            raw[key] = text
        }
        for ((key, text) in raw) {
            if (!hasPlaceholder(text)) {
                compiled[key] = miniMessage.deserialize(text)
            }
        }
        return filled
    }

    fun has(key: String): Boolean = raw.containsKey(key) || BUILT_IN.containsKey(key)

    /**
     * True when the message has no placeholder and is compiled once per load.
     */
    fun isPrecompiled(key: String): Boolean = compiled.containsKey(key)

    fun get(key: String, vararg placeholders: TagResolver): Component {
        val precompiled = compiled[key]
        if (precompiled != null) {
            return precompiled
        }
        val text = textOf(key) ?: return Component.text(key)
        return miniMessage.deserialize(text, *placeholders)
    }

    /**
     * The text of a message: the server file, then the packaged file, then the
     * built-in text.
     *
     * A key the plugin always answers with never stays blank, so a server file
     * that empties it cannot silence the answer.
     */
    private fun textOf(key: String): String? {
        val stored = raw[key]
        if (stored != null && !(stored.isBlank() && alwaysAnswered(key))) {
            return stored
        }
        return BUILT_IN[key] ?: stored
    }

    /**
     * True for the keys the plugin always answers with: the aroma hint and
     * every built-in text.
     */
    private fun alwaysAnswered(key: String): Boolean =
        key.startsWith("aroma.") || BUILT_IN.containsKey(key)

    /**
     * Renders raw MiniMessage text, for example lore taken from `recipes.yml`.
     */
    fun render(raw: String?, vararg placeholders: TagResolver): Component {
        if (raw == null) {
            return Component.empty()
        }
        return miniMessage.deserialize(raw, *placeholders)
    }

    fun send(target: CommandSender, key: String, vararg placeholders: TagResolver) {
        target.sendMessage(get(key, *placeholders))
    }

    fun actionBar(target: Player, key: String, vararg placeholders: TagResolver) {
        target.sendActionBar(get(key, *placeholders))
    }

    /**
     * The messages packaged with the plugin, used as the fallback for a server
     * file that misses a key.
     */
    private fun packagedMessages(): Map<String, String> {
        val stream = MessageConfig::class.java.getResourceAsStream("/messages.yml") ?: return emptyMap()
        return stream.bufferedReader().use { reader ->
            val yaml = YamlConfiguration()
            yaml.load(reader)
            yaml.getKeys(true)
                .filter { yaml.isString(it) }
                .associateWith { yaml.getString(it, "") ?: "" }
        }
    }

    /**
     * True when the text carries a tag that MiniMessage does not know, so it is
     * a placeholder that has to be filled by a tag resolver.
     */
    private fun hasPlaceholder(text: String): Boolean =
        TAG_PATTERN.findAll(text).any {
            val name = it.groupValues[1]
            !standardTags.has(name) || name in RESERVED_PLACEHOLDERS
        }

    private companion object {
        /** MiniMessage tag with a plain name, for example `<remaining>`. */
        val TAG_PATTERN = Regex("<([a-zA-Z0-9_-]+)>")

        /** Tags MiniMessage knows, but the plugin fills as placeholders. */
        val RESERVED_PLACEHOLDERS = setOf("score")

        /**
         * Texts the plugin always has.
         *
         * They are the last fallback: a messages file of an older release
         * misses them, and even a broken packaged file cannot take them away.
         */
        val BUILT_IN = mapOf(
            "aroma.hint" to "<gray>Aroma:</gray> <recipe> <dark_gray>•</dark_gray> <tier> <dark_gray>•</dark_gray> <heat>",
            "feedback.vessel-water-mixed" to "<red>Clean water and brew cannot share a vessel.",
            "item.water-name" to "<#B0E0FF>Clean Water"
        )
    }
}

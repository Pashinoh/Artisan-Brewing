package com.server.brewing.config

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.bukkit.command.CommandSender
import org.bukkit.configuration.file.FileConfiguration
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

    fun load(config: FileConfiguration) {
        raw.clear()
        compiled.clear()
        for (key in config.getKeys(true)) {
            if (!config.isString(key)) {
                continue
            }
            val text = config.getString(key, "") ?: ""
            raw[key] = text
            if (!hasPlaceholder(text)) {
                compiled[key] = miniMessage.deserialize(text)
            }
        }
    }

    fun has(key: String): Boolean = raw.containsKey(key)

    /**
     * True when the message has no placeholder and is compiled once per load.
     */
    fun isPrecompiled(key: String): Boolean = compiled.containsKey(key)

    fun get(key: String, vararg placeholders: TagResolver): Component {
        val precompiled = compiled[key]
        if (precompiled != null) {
            return precompiled
        }
        val text = raw[key] ?: return Component.text(key)
        return miniMessage.deserialize(text, *placeholders)
    }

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
    }
}

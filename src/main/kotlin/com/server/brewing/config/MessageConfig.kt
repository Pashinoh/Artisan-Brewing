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
 * No message strings are written directly in plugin classes.
 */
class MessageConfig {

    private val miniMessage = MiniMessage.miniMessage()
    private val messages = mutableMapOf<String, String>()

    fun load(config: FileConfiguration) {
        messages.clear()
        for (key in config.getKeys(true)) {
            if (config.isString(key)) {
                messages[key] = config.getString(key, "")!!
            }
        }
    }

    fun has(key: String): Boolean = messages.containsKey(key)

    fun get(key: String, vararg placeholders: TagResolver): Component {
        val raw = messages[key] ?: return Component.text(key)
        return miniMessage.deserialize(raw, *placeholders)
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
}

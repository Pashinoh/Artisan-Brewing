package com.server.brewing.command

import com.server.brewing.BrewingPlugin
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter

/**
 * Command `/brew reload`.
 */
class BrewCommand(private val plugin: BrewingPlugin) : CommandExecutor, TabCompleter {

    override fun onCommand(
        sender: CommandSender,
        command: Command,
        label: String,
        args: Array<out String>
    ): Boolean {
        if (args.isEmpty() || !args[0].equals("reload", ignoreCase = true)) {
            plugin.messages().send(sender, "command.usage")
            return true
        }
        if (!sender.hasPermission(PERMISSION)) {
            plugin.messages().send(sender, "command.no-permission")
            return true
        }
        val clean = plugin.reload()
        plugin.messages().send(
            sender,
            if (clean) "command.reload-ok" else "command.reload-fail",
            Placeholder.unparsed("count", plugin.recipes().all().size.toString())
        )
        return true
    }

    override fun onTabComplete(
        sender: CommandSender,
        command: Command,
        label: String,
        args: Array<out String>
    ): List<String> {
        if (args.size == 1 && sender.hasPermission(PERMISSION)) {
            return listOf("reload")
        }
        return emptyList()
    }

    private companion object {
        const val PERMISSION = "brewing.admin"
    }
}

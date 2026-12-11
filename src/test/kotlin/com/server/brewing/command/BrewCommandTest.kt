package com.server.brewing.command

import com.server.brewing.PluginTestBase
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.QualityTier
import com.server.brewing.engine.TerroirSample
import com.server.brewing.engine.TerroirTrait
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockbukkit.mockbukkit.entity.PlayerMock

/**
 * The output of `/brew info`, the window onto the payload of a bottle.
 */
class BrewCommandTest : PluginTestBase() {

    /**
     * The chat lines the player received, in plain text.
     */
    private fun messagesOf(player: PlayerMock): List<String> {
        val lines = mutableListOf<String>()
        while (true) {
            val component = player.nextComponentMessage() ?: break
            lines.add(PlainTextComponentSerializer.plainText().serialize(component))
        }
        return lines
    }

    private fun bottleWithTerroir(): org.bukkit.inventory.ItemStack {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        return plugin.beverages().create(
            recipe,
            QualityTier.ARTISAN,
            97,
            player,
            HeatSource.CAMPFIRE,
            1,
            false,
            1.25,
            false,
            TerroirSample(setOf(TerroirTrait.NETHER, TerroirTrait.FULL_MOON))
        )
    }

    @Test
    fun theInfoCommandPrintsEveryFieldOfTheEnvironment() {
        player.addAttachment(plugin, "brewing.admin", true)
        player.inventory.setItemInMainHand(bottleWithTerroir())

        server.dispatchCommand(player, "brew info")

        val lines = messagesOf(player)
        for (field in listOf(
            "env.traits",
            "env.speed_multiplier",
            "env.window_multiplier",
            "env.score_bonus",
            "env.potency_bonus"
        )) {
            assertTrue(lines.any { it.contains(field) }, "the output misses $field: $lines")
        }
        assertTrue(lines.any { it.contains("NETHER") }, "the output misses the traits: $lines")
        assertTrue(lines.any { it.contains("FULL_MOON") }, "the output misses the traits: $lines")
    }

    @Test
    fun theInfoCommandPrintsOneFieldPerLine() {
        player.addAttachment(plugin, "brewing.admin", true)
        player.inventory.setItemInMainHand(bottleWithTerroir())

        server.dispatchCommand(player, "brew info")

        val lines = messagesOf(player)
        for (field in listOf(
            "env.traits",
            "env.speed_multiplier",
            "env.window_multiplier",
            "env.score_bonus",
            "env.potency_bonus"
        )) {
            val matches = lines.filter { it.contains(field) }
            assertTrue(matches.size == 1, "the field $field is printed ${matches.size} times: $lines")
        }
    }
}

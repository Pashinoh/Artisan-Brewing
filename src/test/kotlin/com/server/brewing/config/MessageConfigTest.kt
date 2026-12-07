package com.server.brewing.config

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MessageConfigTest {

    @Test
    fun staticMessageIsCompiledOnceAndReused() {
        val config = YamlConfiguration().apply {
            set("hud.infusing", "<gray>The brew is steeping quietly.")
        }

        val messageConfig = MessageConfig()
        messageConfig.load(config)

        assertTrue(messageConfig.isPrecompiled("hud.infusing"))
        val first = messageConfig.get("hud.infusing")
        val second = messageConfig.get("hud.infusing")
        assertSame(first, second)
    }

    @Test
    fun messageWithPlaceholderIsRenderedOnDemand() {
        val config = YamlConfiguration().apply {
            set("hud.brewing", "<gray>Tier <white><tier>")
        }

        val messageConfig = MessageConfig()
        messageConfig.load(config)

        assertFalse(messageConfig.isPrecompiled("hud.brewing"))
        assertTrue(messageConfig.has("hud.brewing"))

        val component = messageConfig.get("hud.brewing", Placeholder.unparsed("tier", "ARTISAN"))
        val plain = PlainTextComponentSerializer.plainText().serialize(component)
        assertTrue(plain.contains("ARTISAN"))
    }

    @Test
    fun styleTagsDoNotMakeAMessageDynamic() {
        val config = YamlConfiguration().apply {
            set("hud.test", "<gray>hello <bold>world")
        }

        val messageConfig = MessageConfig()
        messageConfig.load(config)

        assertTrue(messageConfig.isPrecompiled("hud.test"))
    }

    @Test
    fun shippedMessagesUseTheFourSectionLayout() {
        val resourceStream = MessageConfigTest::class.java.getResourceAsStream("/messages.yml")
            ?: throw IllegalStateException("messages.yml not found on classpath")
        val config = YamlConfiguration.loadConfiguration(resourceStream.bufferedReader())

        val messageConfig = MessageConfig()
        messageConfig.load(config)

        // All required keys present
        assertTrue(messageConfig.has("hud.infusing"))
        assertTrue(messageConfig.has("hud.simmering"))
        assertTrue(messageConfig.has("hud.ready"))
        assertTrue(messageConfig.has("hud.ruined"))
        assertTrue(messageConfig.has("feedback.too-early"))
        assertTrue(messageConfig.has("feedback.refill-blocked"))
        assertTrue(messageConfig.has("feedback.batch-dumped"))
        assertTrue(messageConfig.has("feedback.ruined-locked"))
        assertTrue(messageConfig.has("feedback.cauldron-limit"))
        assertTrue(messageConfig.has("command.no-permission"))
        assertTrue(messageConfig.has("command.usage"))
        assertTrue(messageConfig.has("command.reload-ok"))
        assertTrue(messageConfig.has("command.reload-fail"))
        assertTrue(messageConfig.has("item.ruined-name"))
        assertTrue(messageConfig.has("item.precision-prefix"))
        assertTrue(messageConfig.has("item.lore.quality"))
        assertTrue(messageConfig.has("item.lore.brewer"))
        assertTrue(messageConfig.has("item.lore.heat"))
        assertTrue(messageConfig.has("item.lore.precision"))

        // Exactly four top-level sections
        val sections = config.getKeys(false)
        assertEquals(setOf("hud", "feedback", "command", "item"), sections)

        // No old sections survive
        assertFalse(messageConfig.has("action.ingredient-rejected"))
        assertFalse(messageConfig.has("action.ruined-locked"))
        assertFalse(messageConfig.has("action.batch-dumped"))
        assertFalse(messageConfig.has("action.too-early"))
        assertFalse(messageConfig.has("action.harvest-done"))
        assertFalse(messageConfig.has("action.no-session"))
        assertFalse(messageConfig.has("action.session-ruined"))
        assertFalse(messageConfig.has("action.harvest-rejected"))
        assertFalse(messageConfig.has("inspect.ready"))
        assertFalse(messageConfig.has("inspect.unheated"))
        assertFalse(messageConfig.has("inspect.no-heat"))
        assertFalse(messageConfig.has("inspect.stir-feedback"))
        assertFalse(messageConfig.has("inspect.ruined-clear-hint"))
        assertFalse(messageConfig.has("inspect.aroma-candidates"))
        assertFalse(messageConfig.has("inspect.aroma-match"))
        assertFalse(messageConfig.has("inspect.aroma-mismatch"))
        assertFalse(messageConfig.has("system.cauldron-limit"))
        assertFalse(messageConfig.has("system.usage"))
        assertFalse(messageConfig.has("system.no-permission"))
        assertFalse(messageConfig.has("system.reload-ok"))
        assertFalse(messageConfig.has("system.reload-failed"))

        // Pruned legacy flat keys gone
        assertFalse(messageConfig.has("station-ready"))
        assertFalse(messageConfig.has("station-unheated"))
        assertFalse(messageConfig.has("stir"))
        assertFalse(messageConfig.has("not-locked"))
        assertFalse(messageConfig.has("harvested"))
        assertFalse(messageConfig.has("ingredient-accepted"))
        assertFalse(messageConfig.has("recipe-locked"))
        assertFalse(messageConfig.has("station-active"))

        // Precompiled HUD words (no placeholders)
        assertTrue(messageConfig.isPrecompiled("hud.infusing"))
        assertTrue(messageConfig.isPrecompiled("hud.ready"))
        assertTrue(messageConfig.isPrecompiled("hud.ruined"))

        // hud.simmering carries <remaining> so it is NOT precompiled
        assertFalse(messageConfig.isPrecompiled("hud.simmering"))

        // item.lore.quality uses <score> as plugin placeholder, so NOT precompiled
        assertFalse(messageConfig.isPrecompiled("item.lore.quality"))

        // feedback.too-early is now placeholder-free and precompiled
        assertTrue(messageConfig.isPrecompiled("feedback.too-early"))
        assertFalse(messageConfig.isPrecompiled("feedback.cauldron-limit"))
        assertFalse(messageConfig.isPrecompiled("command.reload-ok"))
    }

    @Test
    fun shippedMessagesRenderToExpectedPlainText() {
        val resourceStream = MessageConfigTest::class.java.getResourceAsStream("/messages.yml")
            ?: throw IllegalStateException("messages.yml not found on classpath")
        val config = YamlConfiguration.loadConfiguration(resourceStream.bufferedReader())

        val messageConfig = MessageConfig()
        messageConfig.load(config)

        assertEquals("Ruined • Burnt", plainText(messageConfig.get("hud.ruined")))
        assertEquals("Brewing • Ready to bottle", plainText(messageConfig.get("hud.ready")))
        assertEquals("Still simmering", plainText(messageConfig.get("feedback.too-early")))
    }

    @Test
    fun hudMessagesContainNoCountdownSeconds() {
        val resourceStream = MessageConfigTest::class.java.getResourceAsStream("/messages.yml")
            ?: throw IllegalStateException("messages.yml not found on classpath")
        val config = YamlConfiguration.loadConfiguration(resourceStream.bufferedReader())

        val messageConfig = MessageConfig()
        messageConfig.load(config)

        val countdownPattern = Regex("""\d+\s*s""")
        assertFalse(countdownPattern.containsMatchIn(plainText(messageConfig.get("hud.ruined"))))
        assertFalse(countdownPattern.containsMatchIn(plainText(messageConfig.get("hud.ready"))))
        assertFalse(countdownPattern.containsMatchIn(plainText(messageConfig.get("feedback.too-early"))))
        // hud.simmering is the only HUD word that may carry seconds
        val simmering = messageConfig.get("hud.simmering", Placeholder.unparsed("remaining", "5"))
        assertTrue(countdownPattern.containsMatchIn(plainText(simmering)))
    }

    @Test
    fun scorePlaceholderResolvesToRawNumber() {
        val resourceStream = MessageConfigTest::class.java.getResourceAsStream("/messages.yml")
            ?: throw IllegalStateException("messages.yml not found on classpath")
        val config = YamlConfiguration.loadConfiguration(resourceStream.bufferedReader())

        val messageConfig = MessageConfig()
        messageConfig.load(config)

        assertFalse(messageConfig.isPrecompiled("item.lore.quality"))
        val component = messageConfig.get(
            "item.lore.quality",
            Placeholder.unparsed("tier", "Artisan"),
            Placeholder.unparsed("score", "87")
        )
        val plain = PlainTextComponentSerializer.plainText().serialize(component)
        assertEquals("Artisan • 87/100", plain)
        assertFalse(plain.contains("<score>"))
    }

    private fun plainText(component: Component): String =
        PlainTextComponentSerializer.plainText().serialize(component)
}

package com.server.brewing.config

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.configuration.file.YamlConfiguration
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
    fun shippedMessagesUseTheSectionedLayout() {
        val resourceStream = MessageConfigTest::class.java.getResourceAsStream("/messages.yml")
            ?: throw IllegalStateException("messages.yml not found on classpath")
        val config = YamlConfiguration.loadConfiguration(resourceStream.bufferedReader())

        val messageConfig = MessageConfig()
        messageConfig.load(config)

        assertTrue(messageConfig.has("action.ruined-locked"))
        assertTrue(messageConfig.has("action.batch-dumped"))
        assertTrue(messageConfig.has("hud.infusing"))
        assertTrue(messageConfig.has("inspect.ready"))
        assertTrue(messageConfig.has("system.reload-ok"))
        assertTrue(messageConfig.has("item.lore.tier"))

        assertFalse(messageConfig.has("ingredient-accepted"))
        assertFalse(messageConfig.has("recipe-locked"))
        assertFalse(messageConfig.has("station-active"))
        assertFalse(messageConfig.has("status.infusing"))
    }
}
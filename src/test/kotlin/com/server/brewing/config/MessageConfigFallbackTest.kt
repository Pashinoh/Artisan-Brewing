package com.server.brewing.config

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MessageConfigFallbackTest {

    @Test
    fun serverFileWithOneCustomKeyHasPackagedKeysFilled() {
        val config = YamlConfiguration()
        config.set("command.info-header", "<red>Custom Header")

        val messageConfig = MessageConfig()
        val filledCount = messageConfig.load(config)

        assertTrue(filledCount > 0, "Should have filled some keys from packaged messages")
    }

    @Test
    fun packagedKeyInfoHeaderExistsAndResolves() {
        val config = YamlConfiguration()

        val messageConfig = MessageConfig()
        messageConfig.load(config)

        assertTrue(messageConfig.has("command.info-header"))
        val component = messageConfig.get("command.info-header")
        val plainText = PlainTextComponentSerializer.plainText().serialize(component)
        assertTrue(plainText.isNotEmpty() && plainText != "command.info-header")
    }

    @Test
    fun serverFileKeyWinsOverPackagedDefault() {
        val customText = "<red>Custom Info Header"
        val config = YamlConfiguration()
        config.set("command.info-header", customText)

        val messageConfig = MessageConfig()
        messageConfig.load(config)

        assertTrue(messageConfig.has("command.info-header"))
        val component = messageConfig.get("command.info-header")
        val plainText = PlainTextComponentSerializer.plainText().serialize(component)
        assertEquals("Custom Info Header", plainText)
    }

    @Test
    fun theAromaHintSurvivesAnOlderMessagesFile() {
        val config = YamlConfiguration()
        config.set("command.info-header", "<red>Custom Header")

        val messageConfig = MessageConfig()
        messageConfig.load(config)

        assertTrue(messageConfig.has("aroma.hint"))
        val plainText = PlainTextComponentSerializer.plainText().serialize(messageConfig.get("aroma.hint"))
        assertTrue(plainText.contains("Aroma of"), plainText)
    }

    @Test
    fun theAromaHintIsThereWithoutAnyFile() {
        val messageConfig = MessageConfig()

        assertTrue(messageConfig.has("aroma.hint"))
        val plainText = PlainTextComponentSerializer.plainText().serialize(messageConfig.get("aroma.hint"))
        assertTrue(plainText.contains("Aroma of"), plainText)
    }
}

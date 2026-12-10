package com.server.brewing.listener

import com.server.brewing.PluginTestBase
import com.server.brewing.config.BrewPayload
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.QualityTier
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent.ItemFrameChangeAction
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.block.BlockFace
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.ItemFrame
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockbukkit.mockbukkit.entity.ItemFrameMock

class AromaInspectListenerTest : PluginTestBase() {

    private fun frameWith(item: ItemStack): ItemFrame {
        val frame = world.spawn(
            world.getBlockAt(0, 64, 0).location,
            ItemFrameMock::class.java
        )
        frame.setFacingDirection(BlockFace.NORTH)
        frame.setItem(item)
        return frame
    }

    /**
     * The click that vanilla uses to turn a frame: the rotation event carries
     * the item that hangs in the frame.
     */
    private fun turn(frame: ItemFrame, item: ItemStack): PlayerItemFrameChangeEvent {
        val event = PlayerItemFrameChangeEvent(player, frame, item, ItemFrameChangeAction.ROTATE)
        server.pluginManager.callEvent(event)
        return event
    }

    private fun smell(item: ItemStack): PlayerItemFrameChangeEvent = turn(frameWith(item), item)

    /**
     * A bottle that carries a payload of its own, so a recipe id that the
     * registry does not know can be framed.
     */
    private fun payloadItem(recipeId: String): ItemStack {
        val payload = BrewPayload(
            version = BrewPayload.CURRENT_VERSION,
            recipeId = recipeId,
            quality = QualityTier.ARTISAN.name,
            score = 90,
            brewerUuid = null,
            brewerName = null,
            brewedAtEpoch = 0L,
            heatSource = HeatSource.CAMPFIRE.name,
            ext = null
        )
        val item = ItemStack(Material.POTION)
        val meta = requireNotNull(item.itemMeta)
        meta.persistentDataContainer.set(
            requireNotNull(NamespacedKey.fromString(BrewPayload.PAYLOAD_KEY)),
            PersistentDataType.STRING,
            payload.toJson()
        )
        item.itemMeta = meta
        return item
    }

    private fun actionBarText(): String = PlainTextComponentSerializer.plainText()
        .serialize(requireNotNull(player.nextActionBar()))

    @Test
    fun aFramedBrewIsSmelled() {
        val event = smell(bottle())

        assertTrue(event.isCancelled)
        val particles = world.spawnedParticles
        assertEquals(2, particles.size)
        assertEquals(Particle.DUST, particles[0].particle())
        assertEquals(6, particles[0].count())
        assertEquals(Particle.EFFECT, particles[1].particle())
        assertEquals(3, particles[1].count())
    }

    @Test
    fun theInspectionIsSilent() {
        smell(bottle())

        // A sound of the world is heard by the player that stands in it, so an
        // empty list of heard sounds covers the player and the world.
        assertTrue(player.getHeardSounds().isEmpty(), player.getHeardSounds().toString())
    }

    @Test
    fun theMotesCarryTheColorOfTheRecipe() {
        smell(bottle())

        val recipeColor = requireNotNull(plugin.recipes().byId("honey_sweet_tea")).color
        val dust = world.spawnedParticles[0].data() as Particle.DustOptions
        assertEquals(recipeColor, dust.color)
        assertEquals(1.35f, dust.size)
        val spell = world.spawnedParticles[1].data() as Particle.Spell
        assertEquals(recipeColor, spell.color)
        assertEquals(1.0f, spell.power)
    }

    @Test
    fun theMotesFloatInFrontOfTheFrame() {
        val frame = frameWith(bottle())

        turn(frame, bottle())

        val mote = world.spawnedParticles.first()
        val expected = frame.location.add(BlockFace.NORTH.direction.multiply(0.35))
        assertEquals(expected.x, mote.x(), 0.0001)
        assertEquals(expected.y, mote.y(), 0.0001)
        assertEquals(expected.z, mote.z(), 0.0001)
    }

    @Test
    fun aFrameWithoutABrewIsUntouched() {
        val item = ItemStack(Material.DIAMOND)

        val event = smell(item)

        assertFalse(event.isCancelled)
        assertTrue(world.spawnedParticles.isEmpty())
        assertTrue(player.getHeardSounds().isEmpty())
    }

    @Test
    fun anEmptyVesselInAFrameIsUntouched() {
        val event = smell(vessel())

        assertFalse(event.isCancelled)
        assertTrue(world.spawnedParticles.isEmpty())
        assertTrue(player.getHeardSounds().isEmpty())
    }

    @Test
    fun aSneakingPlayerIsNotAnswered() {
        player.isSneaking = true

        val event = smell(bottle())

        assertFalse(event.isCancelled)
        assertTrue(world.spawnedParticles.isEmpty())
        assertTrue(player.getHeardSounds().isEmpty())
    }

    @Test
    fun theHintNamesTheBrewAndCarriesNoNumber() {
        smell(bottle())

        val plain = actionBarText()
        assertTrue(plain.contains("Sunset Honey"), plain)
        assertTrue(plain.contains("Artisan"), plain)
        assertTrue(plain.contains("Campfire"), plain)
        assertFalse(Regex("\\d").containsMatchIn(plain), plain)
    }

    @Test
    fun theHintHoldsTheActionBar() {
        smell(bottle())

        assertTrue(plugin.visualTask().isHudHeld(player))
    }

    @Test
    fun aRapidClickIsCancelledButNotAnsweredAgain() {
        val frame = frameWith(bottle())

        turn(frame, bottle())
        val second = turn(frame, bottle())

        // The frame stays locked, but the motes do not repeat.
        assertTrue(second.isCancelled)
        assertEquals(2, world.spawnedParticles.size)
        assertTrue(player.getHeardSounds().isEmpty())
    }

    @Test
    fun theAnswerComesBackAfterTheCooldown() {
        val frame = frameWith(bottle())
        turn(frame, bottle())

        Thread.sleep(550)
        turn(frame, bottle())

        assertEquals(4, world.spawnedParticles.size)
        assertTrue(player.getHeardSounds().isEmpty())
    }

    @Test
    fun anUnknownRecipeStillAnswers() {
        val event = smell(payloadItem("mystery_brew"))

        assertTrue(event.isCancelled)
        val plain = actionBarText()
        assertTrue(plain.contains("Mystery Brew"), plain)
        val dust = world.spawnedParticles[0].data() as Particle.DustOptions
        assertEquals(Color.fromRGB(0xD9, 0x82, 0x2B), dust.color)
    }

    @Test
    fun aRecipeIsFoundWhateverItsCase() {
        smell(payloadItem("Honey_Sweet_Tea"))

        val plain = actionBarText()
        assertTrue(plain.contains("Sunset Honey"), plain)
    }

    @Test
    fun theHintSurvivesAnOlderMessagesFile() {
        val config = YamlConfiguration()
        config.set("command.info-header", "<red>Custom Header")
        plugin.messages().load(config)

        smell(bottle())

        val plain = actionBarText()
        assertTrue(plain.contains("Aroma:"), plain)
        assertTrue(plain.contains("Sunset Honey"), plain)
    }

    @Test
    fun theHintSurvivesABlankMessagesFile() {
        val config = YamlConfiguration()
        config.set("aroma.hint", "")
        plugin.messages().load(config)

        smell(bottle())

        val plain = actionBarText()
        assertTrue(plain.contains("Aroma:"), plain)
        assertTrue(plain.contains("Sunset Honey"), plain)
    }
}

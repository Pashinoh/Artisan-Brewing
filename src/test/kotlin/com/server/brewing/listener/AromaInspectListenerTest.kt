package com.server.brewing.listener

import com.server.brewing.PluginTestBase
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent.ItemFrameChangeAction
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.block.BlockFace
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.ItemFrame
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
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

    private fun smell(frame: ItemFrame): PlayerInteractEntityEvent {
        val event = PlayerInteractEntityEvent(player, frame, EquipmentSlot.HAND)
        server.pluginManager.callEvent(event)
        return event
    }

    private fun smellOffHand(frame: ItemFrame): PlayerInteractEntityEvent {
        val event = PlayerInteractEntityEvent(player, frame, EquipmentSlot.OFF_HAND)
        server.pluginManager.callEvent(event)
        return event
    }

    @Test
    fun aFramedBrewIsSmelled() {
        val event = smell(frameWith(bottle()))

        assertTrue(event.isCancelled)
        val particles = world.spawnedParticles
        assertEquals(1, particles.size)
        assertEquals(Particle.EFFECT, particles.first().particle())
        assertEquals(4, particles.first().count())
        assertTrue(
            player.getHeardSounds().any { it.sound.contains("breath", ignoreCase = true) },
            player.getHeardSounds().toString()
        )
    }

    @Test
    fun theWispCarriesTheSpellOfTheRecipe() {
        smell(frameWith(bottle()))

        val data = world.spawnedParticles.first().data()
        assertTrue(data is Particle.Spell, "The particle data is $data")
        val spell = data as Particle.Spell
        assertEquals(requireNotNull(plugin.recipes().byId("honey_sweet_tea")).color, spell.color)
        assertEquals(1.0f, spell.power)
    }

    @Test
    fun theWispFloatsInFrontOfTheFrame() {
        val frame = frameWith(bottle())

        smell(frame)

        val wisp = world.spawnedParticles.first()
        val expected = frame.location.add(BlockFace.NORTH.direction.multiply(0.25))
        assertEquals(expected.x, wisp.x(), 0.0001)
        assertEquals(expected.y, wisp.y(), 0.0001)
        assertEquals(expected.z, wisp.z(), 0.0001)
    }

    @Test
    fun aFrameWithoutABrewIsUntouched() {
        val event = smell(frameWith(ItemStack(Material.DIAMOND)))

        assertFalse(event.isCancelled)
        assertTrue(world.spawnedParticles.isEmpty())
        assertTrue(player.getHeardSounds().isEmpty())
    }

    @Test
    fun anEmptyVesselInAFrameIsUntouched() {
        val event = smell(frameWith(vessel()))

        assertFalse(event.isCancelled)
        assertTrue(world.spawnedParticles.isEmpty())
        assertTrue(player.getHeardSounds().isEmpty())
    }

    @Test
    fun aSneakingPlayerIsNotAnswered() {
        player.isSneaking = true

        val event = smell(frameWith(bottle()))

        assertFalse(event.isCancelled)
        assertTrue(world.spawnedParticles.isEmpty())
        assertTrue(player.getHeardSounds().isEmpty())
    }

    @Test
    fun theOffHandIsCancelledButSilent() {
        val event = smellOffHand(frameWith(bottle()))

        assertTrue(event.isCancelled)
        assertTrue(world.spawnedParticles.isEmpty())
        assertTrue(player.getHeardSounds().isEmpty())
    }

    @Test
    fun theAtEntityVariantIsCancelledButSilent() {
        val frame = frameWith(bottle())
        val event = PlayerInteractAtEntityEvent(
            player,
            frame,
            player.location.direction,
            EquipmentSlot.HAND
        )

        server.pluginManager.callEvent(event)

        assertTrue(event.isCancelled)
        assertTrue(world.spawnedParticles.isEmpty())
        assertTrue(player.getHeardSounds().isEmpty())
    }

    @Test
    fun aFramedBrewIsNeverRotated() {
        val frame = frameWith(bottle())
        val event = PlayerItemFrameChangeEvent(
            player,
            frame,
            bottle(),
            ItemFrameChangeAction.ROTATE
        )

        server.pluginManager.callEvent(event)

        assertTrue(event.isCancelled)
    }

    @Test
    fun aSneakingPlayerMayRotateTheFrame() {
        player.isSneaking = true
        val frame = frameWith(bottle())
        val event = PlayerItemFrameChangeEvent(
            player,
            frame,
            bottle(),
            ItemFrameChangeAction.ROTATE
        )

        server.pluginManager.callEvent(event)

        assertFalse(event.isCancelled)
    }

    @Test
    fun aFrameWithoutABrewMayRotate() {
        val frame = frameWith(ItemStack(Material.DIAMOND))
        val event = PlayerItemFrameChangeEvent(
            player,
            frame,
            ItemStack(Material.DIAMOND),
            ItemFrameChangeAction.ROTATE
        )

        server.pluginManager.callEvent(event)

        assertFalse(event.isCancelled)
    }

    @Test
    fun oneClickSmellsOnce() {
        val frame = frameWith(bottle())

        smell(frame)
        val atEntity = PlayerInteractAtEntityEvent(
            player,
            frame,
            player.location.direction,
            EquipmentSlot.HAND
        )
        server.pluginManager.callEvent(atEntity)

        assertEquals(1, world.spawnedParticles.size)
        assertEquals(1, player.getHeardSounds().size)
    }

    @Test
    fun theHintNamesTheBrewAndCarriesNoNumber() {
        smell(frameWith(bottle()))

        val bar = requireNotNull(player.nextActionBar())
        val plain = PlainTextComponentSerializer.plainText().serialize(bar)
        assertTrue(plain.contains("Sunset Honey"), plain)
        assertTrue(plain.contains("Artisan"), plain)
        assertTrue(plain.contains("Campfire"), plain)
        assertFalse(Regex("\\d").containsMatchIn(plain), plain)
    }

    @Test
    fun theHintHoldsTheActionBar() {
        smell(frameWith(bottle()))

        assertTrue(plugin.visualTask().isHudHeld(player))
    }

    @Test
    fun aRapidClickIsCancelledButNotAnsweredAgain() {
        val frame = frameWith(bottle())

        smell(frame)
        val second = smell(frame)

        // The frame stays locked, but the wisps and the inhale do not repeat.
        assertTrue(second.isCancelled)
        assertEquals(1, world.spawnedParticles.size)
        assertEquals(1, player.getHeardSounds().size)
    }

    @Test
    fun theAnswerComesBackAfterTheCooldown() {
        val frame = frameWith(bottle())
        smell(frame)

        Thread.sleep(550)
        smell(frame)

        assertEquals(2, world.spawnedParticles.size)
        assertEquals(2, player.getHeardSounds().size)
    }

    @Test
    fun theHintSurvivesAnOlderMessagesFile() {
        val config = YamlConfiguration()
        config.set("command.info-header", "<red>Custom Header")
        plugin.messages().load(config)

        smell(frameWith(bottle()))

        val plain = PlainTextComponentSerializer.plainText()
            .serialize(requireNotNull(player.nextActionBar()))
        assertTrue(plain.contains("Aroma of"), plain)
        assertTrue(plain.contains("Sunset Honey"), plain)
    }

    @Test
    fun theHintSurvivesABlankMessagesFile() {
        val config = YamlConfiguration()
        config.set("aroma.hint", "")
        plugin.messages().load(config)

        smell(frameWith(bottle()))

        val plain = PlainTextComponentSerializer.plainText()
            .serialize(requireNotNull(player.nextActionBar()))
        assertTrue(plain.contains("Aroma of"), plain)
        assertTrue(plain.contains("Sunset Honey"), plain)
    }
}

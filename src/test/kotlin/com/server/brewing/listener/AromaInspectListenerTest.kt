package com.server.brewing.listener

import com.server.brewing.PluginTestBase
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.entity.ItemFrame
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
        frame.setItem(item)
        return frame
    }

    private fun smell(frame: ItemFrame): PlayerInteractEntityEvent {
        val event = PlayerInteractEntityEvent(player, frame, EquipmentSlot.HAND)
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
        assertEquals(2, particles.first().count())
        assertEquals(
            requireNotNull(plugin.recipes().byId("honey_sweet_tea")).color,
            particles.first().data()
        )
        assertTrue(
            player.getHeardSounds().any { it.sound.contains("breath", ignoreCase = true) },
            player.getHeardSounds().toString()
        )
    }

    @Test
    fun aFrameWithoutABrewIsUntouched() {
        val event = smell(frameWith(ItemStack(Material.DIAMOND)))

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
    fun theHintNamesTheBrewAndCarriesNoNumber() {
        smell(frameWith(bottle()))

        val bar = requireNotNull(player.nextActionBar())
        val plain = PlainTextComponentSerializer.plainText().serialize(bar)
        assertTrue(plain.contains("Sunset Honey"), plain)
        assertTrue(plain.contains("Artisan"), plain)
        assertTrue(plain.contains("Campfire"), plain)
        assertFalse(Regex("\\d").containsMatchIn(plain), plain)
    }
}

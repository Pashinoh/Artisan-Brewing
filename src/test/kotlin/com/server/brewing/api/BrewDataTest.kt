package com.server.brewing.api

import com.server.brewing.PluginTestBase
import com.server.brewing.config.PortionState
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.QualityTier
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BrewDataTest : PluginTestBase() {

    @Test
    fun theViewReportsTheBrew() {
        val view = requireNotNull(BrewData.of(bottle()))

        assertEquals("honey_sweet_tea", view.recipeId)
        assertEquals(QualityTier.ARTISAN, view.quality)
        assertEquals(97, view.score)
        assertEquals(HeatSource.CAMPFIRE, view.heatSource)
        assertEquals(player.uniqueId, view.brewerUuid)
        assertEquals(player.name, view.brewerName)
        assertEquals(1, view.sipsLeft)
        assertEquals(1, view.sipsTotal)
        assertEquals(1.0, view.potencyBonus)
    }

    @Test
    fun theViewReportsTheSipsOfADividedDrink() {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val portion = PortionState(null, 2, 4, mapOf("REGENERATION" to 1200))
        val divided = plugin.beverages().createDrink(payload, QualityTier.ARTISAN, portion, recipe, null)

        val view = requireNotNull(BrewData.of(divided))

        assertEquals(2, view.sipsLeft)
        assertEquals(4, view.sipsTotal)
    }

    @Test
    fun anItemWithoutAPayloadHasNoView() {
        assertNull(BrewData.of(ItemStack(Material.POTION)))
        assertNull(BrewData.of(ItemStack(Material.AIR)))
    }

    @Test
    fun theViewCannotChangeTheBrew() {
        val methods = BrewData::class.java.methods.filter { it.declaringClass == BrewData::class.java }

        assertTrue(methods.none { it.name.startsWith("set") }, methods.toString())
        assertTrue(methods.none { it.name.startsWith("put") }, methods.toString())
        assertTrue(methods.none { it.name.startsWith("remove") }, methods.toString())
        assertTrue(methods.all { it.returnType != Void.TYPE }, methods.toString())
    }

    @Test
    fun theSippedEventHasAHandlerList() {
        val event = BrewSippedEvent(requireNotNull(BrewData.of(bottle())), player)

        assertNotNull(event.handlers)
        assertEquals(BrewSippedEvent.getHandlerList(), event.handlers)
    }
}

package com.server.brewing.listener

import com.server.brewing.PluginTestBase
import com.server.brewing.config.BrewPayload
import com.server.brewing.config.PortionState
import com.server.brewing.engine.BrewStation
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.QualityTier
import com.server.brewing.state.BrewContext
import com.server.brewing.state.PackedBlockPos
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Levelled
import org.bukkit.block.data.Waterlogged
import org.bukkit.event.Event
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.PotionMeta
import org.bukkit.potion.PotionType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class VesselTransferListenerTest : PluginTestBase() {

    private fun interact(): PlayerInteractEvent {
        val block = world.getBlockAt(0, 64, 0)
        return PlayerInteractEvent(
            player,
            Action.RIGHT_CLICK_BLOCK,
            player.inventory.itemInMainHand,
            block,
            BlockFace.SELF,
            EquipmentSlot.HAND
        )
    }

    private fun pour(bottle: ItemStack = bottle()) {
        player.inventory.setItemInOffHand(bottle)
        server.pluginManager.callEvent(interact())
    }

    private fun decant() {
        player.inventory.setItemInOffHand(ItemStack(Material.GLASS_BOTTLE))
        server.pluginManager.callEvent(interact())
    }

    private fun loreOf(item: ItemStack): List<String> {
        val meta = requireNotNull(item.itemMeta as? PotionMeta)
        return meta.lore().orEmpty().map { PlainTextComponentSerializer.plainText().serialize(it) }
    }

    private fun effectsOf(item: ItemStack): List<String> {
        val meta = requireNotNull(item.itemMeta as? PotionMeta)
        return meta.customEffects.map { it.type.key.key.uppercase() }
    }

    private fun scoredBottle(score: Int, highPrecision: Boolean = false): ItemStack {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        return plugin.beverages().create(
            recipe,
            QualityTier.ARTISAN,
            score,
            player,
            HeatSource.CAMPFIRE,
            1,
            highPrecision,
            1.25,
            false
        )
    }

    /**
     * A drink whose effect lasts two and a half minutes, a brew that is no
     * longer in the recipe book.
     */
    private fun longDrink(): ItemStack {
        val payload = BrewPayload(
            BrewPayload.CURRENT_VERSION,
            "long_brew",
            QualityTier.ARTISAN.name,
            90,
            player.uniqueId.toString(),
            player.name,
            0L,
            HeatSource.CAMPFIRE.name,
            mapOf()
        )
        return plugin.beverages().createDrink(
            payload,
            QualityTier.ARTISAN,
            PortionState(null, 1, 1, mapOf("SPEED" to 3000)),
            null,
            null
        )
    }

    /**
     * A cauldron with clean water and no brew.
     */
    private fun idleCauldron(level: Int): Block {
        val block = world.getBlockAt(0, 64, 0)
        block.type = Material.WATER_CAULDRON
        val data = requireNotNull(block.blockData as? Levelled)
        data.level = level
        block.blockData = data
        return block
    }

    /**
     * A cauldron with a running brew: its water is brew water, not clean
     * water.
     */
    private fun brewingCauldron(): Block {
        val block = idleCauldron(3)
        world.getBlockAt(0, 63, 0).type = Material.MAGMA_BLOCK
        plugin.sessions().register(BrewContext(world.uid, PackedBlockPos.of(block)))
        return block
    }

    @Test
    fun aBottleIsPouredIntoAnEmptyCarafe() {
        player.inventory.setItemInMainHand(vessel())

        pour()

        val portion = portionOf(player.inventory.itemInMainHand)
        assertEquals("carafe", portion.vesselId)
        assertEquals(1, portion.sipsLeft)
        assertEquals(3, portion.sipsTotal)
        assertEquals(Material.GLASS_BOTTLE, player.inventory.itemInOffHand.type)
    }

    @Test
    fun thePipsShowTheCapacityOfTheCarafe() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        pour()

        assertEquals("◉ ◉ ○", loreOf(player.inventory.itemInMainHand).last())
    }

    @Test
    fun aVesselIsFilledToItsLimit() {
        player.inventory.setItemInMainHand(vessel())

        pour()
        pour()
        pour()

        val portion = portionOf(player.inventory.itemInMainHand)
        assertEquals(3, portion.sipsLeft)
        assertEquals(3, portion.sipsTotal)
    }

    @Test
    fun aPourThatWouldOverflowIsRefused() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        pour()
        pour()
        val filled = player.inventory.itemInMainHand.clone()

        pour(bottle())

        assertEquals(3, portionOf(player.inventory.itemInMainHand).sipsLeft)
        assertEquals(Material.POTION, player.inventory.itemInOffHand.type)
        assertTrue(filled.isSimilar(player.inventory.itemInMainHand))
        assertNotNull(player.nextActionBar())
    }

    @Test
    fun thePipCountNeverExceedsTheCapacity() {
        player.inventory.setItemInMainHand(vessel())

        repeat(5) {
            pour()
            val portion = portionOf(player.inventory.itemInMainHand)
            assertEquals(3, portion.sipsTotal)
            assertTrue(portion.sipsLeft in 0..3, "the vessel held ${portion.sipsLeft} sips")
        }

        repeat(5) {
            decant()
            val portion = portionOf(player.inventory.itemInMainHand)
            assertEquals(3, portion.sipsTotal)
            assertTrue(portion.sipsLeft in 0..3, "the vessel held ${portion.sipsLeft} sips")
        }
    }

    @Test
    fun aPourOfAnotherRecipeIsRefused() {
        player.inventory.setItemInMainHand(vessel())
        pour()

        pour(bottle("ember_tonic"))

        assertEquals(1, portionOf(player.inventory.itemInMainHand).sipsLeft)
        assertEquals(Material.POTION, player.inventory.itemInOffHand.type)
        assertNotNull(player.nextActionBar())
    }

    @Test
    fun aPourOfAnotherQualityDilutesTheBrew() {
        player.inventory.setItemInMainHand(vessel())
        pour()

        pour(bottle(tier = QualityTier.WEAK))

        val payload = requireNotNull(plugin.beverages().payloadOf(player.inventory.itemInMainHand))
        assertEquals(QualityTier.WEAK.name, payload.quality)
        assertEquals(2, portionOf(player.inventory.itemInMainHand).sipsLeft)
    }

    @Test
    fun ninetyNineAndNinetySevenBlendToNinetyEight() {
        player.inventory.setItemInMainHand(vessel())

        pour(scoredBottle(99))
        pour(scoredBottle(97))

        val payload = requireNotNull(plugin.beverages().payloadOf(player.inventory.itemInMainHand))
        assertEquals(98, payload.score)
    }

    @Test
    fun ninetyEightAndNinetyNineBlendToNinetyEight() {
        player.inventory.setItemInMainHand(vessel())

        pour(scoredBottle(98))
        pour(scoredBottle(99))

        val payload = requireNotNull(plugin.beverages().payloadOf(player.inventory.itemInMainHand))
        assertEquals(98, payload.score)
    }

    @Test
    fun aWeakBrewTakesThePrecisionBonusAway() {
        player.inventory.setItemInMainHand(vessel())
        pour(scoredBottle(99, highPrecision = true))
        val before = requireNotNull(plugin.beverages().payloadOf(player.inventory.itemInMainHand))
        assertEquals(1.25, before.potencyBonus())

        pour(bottle(tier = QualityTier.WEAK))

        val after = requireNotNull(plugin.beverages().payloadOf(player.inventory.itemInMainHand))
        assertEquals(QualityTier.WEAK.name, after.quality)
        assertNull(after.potencyBonus())
    }

    @Test
    fun twoArtisanBrewsKeepTheArtisanTier() {
        player.inventory.setItemInMainHand(vessel())

        pour(scoredBottle(97))
        pour(scoredBottle(97))

        val payload = requireNotNull(plugin.beverages().payloadOf(player.inventory.itemInMainHand))
        assertEquals(QualityTier.ARTISAN.name, payload.quality)
    }

    @Test
    fun aVesselIsDecantedIntoABottle() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        pour()
        decant()

        val bottlePortion = portionOf(player.inventory.itemInOffHand)
        assertNull(bottlePortion.vesselId)
        assertEquals(1, bottlePortion.sipsLeft)
        assertEquals(1, bottlePortion.sipsTotal)
        val vesselPortion = portionOf(player.inventory.itemInMainHand)
        assertEquals(1, vesselPortion.sipsLeft)
        assertEquals(3, vesselPortion.sipsTotal)
    }

    @Test
    fun theLastSipsAreDecanted() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        decant()

        assertEquals(1, portionOf(player.inventory.itemInOffHand).sipsLeft)
        assertEquals(0, portionOf(player.inventory.itemInMainHand).sipsLeft)
        assertEquals(Material.GLASS_BOTTLE, player.inventory.itemInMainHand.type)
    }

    @Test
    fun anEmptyVesselIsNotDecanted() {
        player.inventory.setItemInMainHand(vessel())
        player.inventory.setItemInOffHand(ItemStack(Material.GLASS_BOTTLE))

        server.pluginManager.callEvent(interact())

        assertEquals(Material.GLASS_BOTTLE, player.inventory.itemInOffHand.type)
        assertEquals(0, portionOf(player.inventory.itemInMainHand).sipsLeft)
    }

    @Test
    fun aVesselIsRefusedAtTheBrewingStation() {
        brewingCauldron()
        player.inventory.setItemInMainHand(vessel())

        val event = interact()
        server.pluginManager.callEvent(event)

        assertTrue(plugin.sessions().all().isNotEmpty())
        // The station answered with its own refusal.
        val bar = requireNotNull(player.nextActionBar())
        val plain = PlainTextComponentSerializer.plainText().serialize(bar)
        assertTrue(plain.contains("Bottle the brew first"), plain)
    }

    @Test
    fun aVesselScoopsWaterFromASource() {
        val water = world.getBlockAt(0, 64, 0)
        water.type = Material.WATER
        player.tracedBlock = water
        player.inventory.setItemInMainHand(vessel())

        server.pluginManager.callEvent(interact())

        val filled = player.inventory.itemInMainHand
        assertEquals(Material.POTION, filled.type)
        val meta = requireNotNull(filled.itemMeta as? PotionMeta)
        assertEquals(PotionType.WATER, meta.basePotionType)
        assertTrue(meta.customEffects.isEmpty())
        val portion = portionOf(filled)
        assertTrue(portion.isWater)
        assertEquals(1, portion.sipsLeft)
        assertEquals("◉ ○ ○", loreOf(filled).last())
        val name = PlainTextComponentSerializer.plainText()
            .serialize(requireNotNull(filled.itemMeta?.displayName()))
        assertTrue(name.contains("Carafe"), name)
        assertTrue(name.contains("Clean Water"), name)
    }

    @Test
    fun aVesselScoopsWaterFromAnIdleCauldron() {
        val cauldron = idleCauldron(3)
        player.inventory.setItemInMainHand(vessel())

        server.pluginManager.callEvent(interact())

        assertEquals(1, portionOf(player.inventory.itemInMainHand).sipsLeft)
        assertEquals(2, BrewStation.waterLevel(cauldron))
    }

    @Test
    fun aWaterVesselRefillsACauldron() {
        val cauldron = world.getBlockAt(0, 64, 0)
        cauldron.type = Material.CAULDRON
        player.inventory.setItemInMainHand(waterVessel(sipsLeft = 1))

        server.pluginManager.callEvent(interact())

        assertEquals(1, BrewStation.waterLevel(cauldron))
        assertEquals(Material.GLASS_BOTTLE, player.inventory.itemInMainHand.type)
        assertEquals(0, portionOf(player.inventory.itemInMainHand).sipsLeft)
    }

    @Test
    fun aWaterVesselKeepsItsPipsWhenItRefillsACauldron() {
        idleCauldron(1)
        player.inventory.setItemInMainHand(waterVessel(sipsLeft = 2))

        server.pluginManager.callEvent(interact())

        val portion = portionOf(player.inventory.itemInMainHand)
        assertTrue(portion.isWater)
        assertEquals(1, portion.sipsLeft)
    }

    @Test
    fun aBrewVesselRefusesWater() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        val water = world.getBlockAt(0, 64, 0)
        water.type = Material.WATER
        player.tracedBlock = water

        server.pluginManager.callEvent(interact())

        val portion = portionOf(player.inventory.itemInMainHand)
        assertFalse(portion.isWater)
        assertEquals(1, portion.sipsLeft)
        assertNotNull(player.nextActionBar())
    }

    @Test
    fun aWaterVesselRefusesABrew() {
        player.inventory.setItemInMainHand(waterVessel(sipsLeft = 1))
        player.inventory.setItemInOffHand(bottle())

        server.pluginManager.callEvent(interact())

        val portion = portionOf(player.inventory.itemInMainHand)
        assertTrue(portion.isWater)
        assertEquals(1, portion.sipsLeft)
        assertEquals(Material.POTION, player.inventory.itemInOffHand.type)
        assertNotNull(player.nextActionBar())
    }

    @Test
    fun aWaterVesselIsDecantedIntoAWaterBottle() {
        player.inventory.setItemInMainHand(waterVessel(sipsLeft = 2))
        player.inventory.setItemInOffHand(ItemStack(Material.GLASS_BOTTLE))

        server.pluginManager.callEvent(interact())

        val bottle = player.inventory.itemInOffHand
        assertEquals(Material.POTION, bottle.type)
        val meta = requireNotNull(bottle.itemMeta as? PotionMeta)
        assertEquals(PotionType.WATER, meta.basePotionType)
        assertEquals(1, portionOf(player.inventory.itemInMainHand).sipsLeft)
    }

    @Test
    fun aVesselNeverFillsItselfWithWater() {
        val water = world.getBlockAt(0, 64, 0)
        water.type = Material.WATER
        player.tracedBlock = water
        player.inventory.setItemInMainHand(vessel())

        val event = interact()
        server.pluginManager.callEvent(event)

        assertEquals(Event.Result.DENY, event.useInteractedBlock())
        assertEquals(Event.Result.DENY, event.useItemInHand())
    }

    @Test
    fun aVesselNeverFillsItselfWithAWaterloggedBlock() {
        val block = world.getBlockAt(0, 64, 0)
        block.type = Material.OAK_STAIRS
        val data = requireNotNull(block.blockData as? Waterlogged)
        data.setWaterlogged(true)
        block.blockData = data
        player.tracedBlock = block
        player.inventory.setItemInMainHand(vessel())

        val event = interact()
        server.pluginManager.callEvent(event)

        assertEquals(Event.Result.DENY, event.useInteractedBlock())
    }

    @Test
    fun aVesselInTheOffHandNeverFillsItselfWithWater() {
        val water = world.getBlockAt(0, 64, 0)
        water.type = Material.WATER
        player.tracedBlock = water
        player.inventory.setItemInOffHand(vessel())

        val event = interact()
        server.pluginManager.callEvent(event)

        assertEquals(Event.Result.DENY, event.useInteractedBlock())
        assertEquals(Event.Result.DENY, event.useItemInHand())
    }

    @Test
    fun aRefusedPourCancelsTheInteraction() {
        player.inventory.setItemInMainHand(vessel())
        repeat(3) { pour() }
        player.inventory.setItemInOffHand(bottle())

        val event = interact()
        server.pluginManager.callEvent(event)

        // The player does not start drinking the bottle that was refused.
        assertEquals(Event.Result.DENY, event.useItemInHand())
        assertEquals(3, portionOf(player.inventory.itemInMainHand).sipsLeft)
    }

    @Test
    fun aRefusedDecantCancelsTheInteraction() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        player.inventory.setItemInOffHand(bottle("ember_tonic"))

        val event = interact()
        server.pluginManager.callEvent(event)

        assertEquals(Event.Result.DENY, event.useItemInHand())
        assertEquals(1, portionOf(player.inventory.itemInMainHand).sipsLeft)
    }

    @Test
    fun twoEmptyContainersDoNothingAndSayNothing() {
        player.inventory.setItemInMainHand(vessel())
        player.inventory.setItemInOffHand(ItemStack(Material.GLASS_BOTTLE))

        val event = interact()
        server.pluginManager.callEvent(event)

        assertNotEquals(Event.Result.DENY, event.useInteractedBlock())
        assertNull(player.nextActionBar())
        assertEquals(0, portionOf(player.inventory.itemInMainHand).sipsLeft)
    }

    @Test
    fun theOffHandNeverMovesLiquid() {
        player.inventory.setItemInMainHand(vessel())
        player.inventory.setItemInOffHand(bottle())

        val event = PlayerInteractEvent(
            player,
            Action.RIGHT_CLICK_BLOCK,
            player.inventory.itemInMainHand,
            world.getBlockAt(0, 64, 0),
            BlockFace.SELF,
            EquipmentSlot.OFF_HAND
        )
        server.pluginManager.callEvent(event)

        assertEquals(0, portionOf(player.inventory.itemInMainHand).sipsLeft)
        assertEquals(Material.POTION, player.inventory.itemInOffHand.type)
    }

    @Test
    fun noCraftingRecipeMovesLiquid() {
        val recipes = server.recipeIterator()
        var index = 0
        while (recipes.hasNext()) {
            val recipe = recipes.next()
            val payload = plugin.beverages().payloadOf(recipe.result)
            assertNull(payload?.recipeId, "the recipe $index moves a brew")
            assertEquals(0, payload?.sipsLeft() ?: 0, "the recipe $index moves sips")
            index++
        }
    }

    @Test
    fun aBottleIsPouredIntoAVesselOfTheOtherHand() {
        player.inventory.setItemInMainHand(bottle())
        player.inventory.setItemInOffHand(vessel())

        server.pluginManager.callEvent(interact())

        val portion = portionOf(player.inventory.itemInOffHand)
        assertEquals("carafe", portion.vesselId)
        assertEquals(1, portion.sipsLeft)
        assertEquals(Material.GLASS_BOTTLE, player.inventory.itemInMainHand.type)
    }

    @Test
    fun aVesselOfTheOtherHandIsDecantedIntoABottle() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        player.inventory.setItemInOffHand(player.inventory.itemInMainHand)
        player.inventory.setItemInMainHand(ItemStack(Material.GLASS_BOTTLE))

        server.pluginManager.callEvent(interact())

        val bottlePortion = portionOf(player.inventory.itemInMainHand)
        assertNull(bottlePortion.vesselId)
        assertEquals(1, bottlePortion.sipsLeft)
        assertEquals(0, portionOf(player.inventory.itemInOffHand).sipsLeft)
    }

    @Test
    fun aVesselIsNeverDecantedIntoAnotherVessel() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        player.inventory.setItemInOffHand(vessel())

        server.pluginManager.callEvent(interact())

        assertEquals(1, portionOf(player.inventory.itemInMainHand).sipsLeft)
        assertEquals(0, portionOf(player.inventory.itemInOffHand).sipsLeft)
    }

    @Test
    fun aPartlyDrunkBottleIsRefused() {
        player.inventory.setItemInMainHand(vessel())
        player.inventory.setItemInOffHand(dividedBottle())

        server.pluginManager.callEvent(interact())

        assertEquals(0, portionOf(player.inventory.itemInMainHand).sipsLeft)
        assertEquals(Material.POTION, player.inventory.itemInOffHand.type)
        assertNotNull(player.nextActionBar())
    }

    @Test
    fun aStackOfBottlesLosesExactlyOneBottleToADecant() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        player.inventory.setItemInOffHand(ItemStack(Material.GLASS_BOTTLE, 3))

        server.pluginManager.callEvent(interact())

        assertEquals(Material.GLASS_BOTTLE, player.inventory.itemInOffHand.type)
        assertEquals(2, player.inventory.itemInOffHand.amount)
        val filled = player.inventory.contents.filterNotNull().firstOrNull { item ->
            val payload = plugin.beverages().payloadOf(item)
            payload?.recipeId != null && payload.vesselId() == null
        }
        assertNotNull(filled, "the decant did not fill a bottle")
        assertEquals(1, portionOf(requireNotNull(filled)).sipsLeft)
    }

    @Test
    fun theDurationSurvivesAPourAndADecant() {
        player.inventory.setItemInMainHand(vessel())
        player.inventory.setItemInOffHand(longDrink())

        server.pluginManager.callEvent(interact())

        val vessel = player.inventory.itemInMainHand
        val effect = requireNotNull(vessel.itemMeta as? PotionMeta).customEffects.first()
        assertEquals(3000, effect.duration)

        decant()

        val bottle = player.inventory.itemInOffHand
        val decanted = requireNotNull(bottle.itemMeta as? PotionMeta).customEffects.first()
        assertEquals(3000, decanted.duration)
    }

    @Test
    fun anEmptiedVesselTakesOnlyTheNewRecipe() {
        player.inventory.setItemInMainHand(vessel())
        pour()
        decant()
        assertEquals(0, portionOf(player.inventory.itemInMainHand).sipsLeft)

        pour(bottle("ember_tonic"))

        val vessel = player.inventory.itemInMainHand
        assertEquals(listOf("FIRE_RESISTANCE", "STRENGTH"), effectsOf(vessel))
    }

    @Test
    fun theScoreOfAPourIsTheWeightedAverage() {
        player.inventory.setItemInMainHand(vessel())
        pour(scoredBottle(97))
        pour(scoredBottle(61))

        val payload = requireNotNull(plugin.beverages().payloadOf(player.inventory.itemInMainHand))
        assertEquals(79, payload.score)
    }

    @Test
    fun aBlendedScoreBelowTheThresholdDropsThePrecisionBonus() {
        player.inventory.setItemInMainHand(vessel())
        pour(scoredBottle(97, highPrecision = true))
        val before = requireNotNull(plugin.beverages().payloadOf(player.inventory.itemInMainHand))
        assertEquals(1.25, before.potencyBonus())

        pour(scoredBottle(61))

        val after = requireNotNull(plugin.beverages().payloadOf(player.inventory.itemInMainHand))
        assertEquals(79, after.score)
        assertNull(after.potencyBonus())
    }

    @Test
    fun aBlendedScoreAboveTheThresholdWinsThePrecisionBonus() {
        player.inventory.setItemInMainHand(vessel())
        pour(scoredBottle(97))
        val before = requireNotNull(plugin.beverages().payloadOf(player.inventory.itemInMainHand))
        assertNull(before.potencyBonus())

        pour(scoredBottle(97))

        val after = requireNotNull(plugin.beverages().payloadOf(player.inventory.itemInMainHand))
        assertEquals(97, after.score)
        assertEquals(1.25, after.potencyBonus())
    }

    @Test
    fun theDurationOfAVesselIsTheWeightedAverage() {
        player.inventory.setItemInMainHand(vessel())
        pour(scoredBottle(100))
        pour(scoredBottle(70))

        val effect = requireNotNull(player.inventory.itemInMainHand.itemMeta as? PotionMeta).customEffects.first()
        assertEquals(1290, effect.duration)
    }

    @Test
    fun aDilutedVesselCarriesTheBlendedDuration() {
        player.inventory.setItemInMainHand(vessel())
        pour(scoredBottle(100))
        pour(bottle(tier = QualityTier.WEAK))

        val effect = requireNotNull(player.inventory.itemInMainHand.itemMeta as? PotionMeta).customEffects.first()
        assertEquals(1050, effect.duration)
    }

    @Test
    fun aFilledVesselCarriesTheNameOfItsRecipe() {
        player.inventory.setItemInMainHand(vessel())

        pour()

        val name = requireNotNull(player.inventory.itemInMainHand.itemMeta?.displayName())
        val plain = PlainTextComponentSerializer.plainText().serialize(name)
        assertTrue(plain.contains("Carafe"), plain)
        assertTrue(plain.contains("Sunset Honey"), plain)
    }

    /**
     * A cauldron with clean rain water and no brew.
     */
    private fun rainCauldron(level: Int): Block {
        val block = idleCauldron(level)
        plugin.sessions().markRainwater(world.uid, PackedBlockPos.of(block))
        return block
    }

    /**
     * A vessel that holds rain water.
     */
    private fun rainWaterVessel(sipsLeft: Int = 1): ItemStack {
        val preset = requireNotNull(plugin.vessels().byId("carafe"))
        return plugin.beverages().createWaterVessel(preset, sipsLeft, true)
    }

    @Test
    fun aVesselScoopsRainWaterFromARainCauldron() {
        rainCauldron(3)
        player.inventory.setItemInMainHand(vessel())

        server.pluginManager.callEvent(interact())

        val payload = requireNotNull(plugin.beverages().payloadOf(player.inventory.itemInMainHand))
        assertTrue(payload.isRainwater())
        assertEquals("rainwater", payload.waterOrigin())
    }

    @Test
    fun plainWaterEndsTheRainWaterOfTheVessel() {
        rainCauldron(3)
        player.inventory.setItemInMainHand(waterVessel(sipsLeft = 1))

        server.pluginManager.callEvent(interact())

        val payload = requireNotNull(plugin.beverages().payloadOf(player.inventory.itemInMainHand))
        assertFalse(payload.isRainwater())
        assertNull(payload.waterOrigin())
        assertEquals(2, portionOf(player.inventory.itemInMainHand).sipsLeft)
    }

    @Test
    fun aRainWaterVesselRefillsACauldron() {
        val cauldron = world.getBlockAt(0, 64, 0)
        cauldron.type = Material.CAULDRON
        player.inventory.setItemInMainHand(rainWaterVessel(sipsLeft = 1))

        server.pluginManager.callEvent(interact())

        assertTrue(plugin.sessions().isRainwater(world.uid, PackedBlockPos.of(cauldron)))
    }

    @Test
    fun aPlainWaterVesselEndsTheRainWaterOfTheCauldron() {
        val cauldron = rainCauldron(1)
        player.inventory.setItemInMainHand(waterVessel(sipsLeft = 1))

        server.pluginManager.callEvent(interact())

        assertFalse(plugin.sessions().isRainwater(world.uid, PackedBlockPos.of(cauldron)))
    }

    @Test
    fun aRainWaterVesselIsDecantedIntoARainWaterBottle() {
        player.inventory.setItemInMainHand(rainWaterVessel(sipsLeft = 2))
        player.inventory.setItemInOffHand(ItemStack(Material.GLASS_BOTTLE))

        server.pluginManager.callEvent(interact())

        val payload = requireNotNull(plugin.beverages().payloadOf(player.inventory.itemInOffHand))
        assertTrue(payload.isRainwater())
    }

    @Test
    fun aPlainWaterBottleCarriesNoOrigin() {
        player.inventory.setItemInMainHand(waterVessel(sipsLeft = 2))
        player.inventory.setItemInOffHand(ItemStack(Material.GLASS_BOTTLE))

        server.pluginManager.callEvent(interact())

        // A plain water bottle carries no payload at all, so it has no origin.
        assertNull(plugin.beverages().payloadOf(player.inventory.itemInOffHand))
    }

    /**
     * A bottle that was already partly drunk.
     */
    private fun dividedBottle(): ItemStack {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))
        val portion = PortionState(null, 1, 2, mapOf("REGENERATION" to 1200))
        return plugin.beverages().createDrink(payload, QualityTier.ARTISAN, portion, recipe, null)
    }
}

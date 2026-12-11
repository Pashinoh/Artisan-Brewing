package com.server.brewing.engine

import org.bukkit.World
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TerroirTest {

    @Test
    fun netherGivesNetherTrait() {
        // Use fullTime = 24001L (day 1) to avoid FULL_MOON (1 % 8 != 0)
        val sample = TerroirSampler.sample(
            environment = World.Environment.NETHER,
            rainwater = false,
            cauldronY = 0,
            highAltitudeY = 200,
            fullTime = 24001L,
            thunderstorm = false
        )

        assertEquals(setOf(TerroirTrait.NETHER), sample.traits)
    }

    @Test
    fun rainwaterGivesRainwaterTrait() {
        // Use fullTime = 24001L (day 1) to avoid FULL_MOON (1 % 8 != 0)
        val sample = TerroirSampler.sample(
            environment = World.Environment.NORMAL,
            rainwater = true,
            cauldronY = 0,
            highAltitudeY = 200,
            fullTime = 24001L,
            thunderstorm = false
        )

        assertEquals(setOf(TerroirTrait.RAINWATER), sample.traits)
    }

    @Test
    fun highAltitudeGivesHighAltitudeTrait() {
        // Use fullTime = 24001L (day 1) to avoid FULL_MOON (1 % 8 != 0)
        val sample = TerroirSampler.sample(
            environment = World.Environment.NORMAL,
            rainwater = false,
            cauldronY = 200,
            highAltitudeY = 200,
            fullTime = 24001L,
            thunderstorm = false
        )

        assertEquals(setOf(TerroirTrait.HIGH_ALTITUDE), sample.traits)
    }

    @Test
    fun fullMoonWhenDayCountMultipleOfEight() {
        // fullTime = 192000L gives dayCount = 8, and 8 % 8 = 0 -> FULL_MOON
        val sample = TerroirSampler.sample(
            environment = World.Environment.NORMAL,
            rainwater = false,
            cauldronY = 0,
            highAltitudeY = 200,
            fullTime = 192000L,
            thunderstorm = false
        )

        assertEquals(setOf(TerroirTrait.FULL_MOON), sample.traits)
    }

    @Test
    fun thunderstormGivesThunderstormTrait() {
        // Use fullTime = 24001L (day 1) to avoid FULL_MOON (1 % 8 != 0)
        val sample = TerroirSampler.sample(
            environment = World.Environment.NORMAL,
            rainwater = false,
            cauldronY = 0,
            highAltitudeY = 200,
            fullTime = 24001L,
            thunderstorm = true
        )

        assertEquals(setOf(TerroirTrait.THUNDERSTORM), sample.traits)
    }

    @Test
    fun plainOverworldAtSeaLevelHasNoTraits() {
        // Use fullTime = 24001L (day 1) to avoid FULL_MOON (1 % 8 != 0)
        val sample = TerroirSampler.sample(
            environment = World.Environment.NORMAL,
            rainwater = false,
            cauldronY = 0,
            highAltitudeY = 200,
            fullTime = 24001L,
            thunderstorm = false
        )

        assertEquals(setOf<TerroirTrait>(), sample.traits)
    }

    @Test
    fun emptyTraitSetHasSpeedMultiplierOne() {
        val emptySample = TerroirSample(emptySet())
        assertEquals(1.0, emptySample.speedMultiplier, 0.0001)
    }

    @Test
    fun netherTraitGivesSpeedMultiplierOnePointTwentyFive() {
        val sample = TerroirSample(setOf(TerroirTrait.NETHER))
        assertEquals(1.25, sample.speedMultiplier, 0.0001)
    }

    @Test
    fun emptyTraitSetHasWindowMultiplierOne() {
        val emptySample = TerroirSample(emptySet())
        assertEquals(1.0, emptySample.windowMultiplier, 0.0001)
    }

    @Test
    fun singleTimingTraitGivesWindowMultiplierOnePointTwentyFive() {
        val sample = TerroirSample(setOf(TerroirTrait.RAINWATER))
        assertEquals(1.25, sample.windowMultiplier, 0.0001)
    }

    @Test
    fun bothTimingTraitsGiveWindowMultiplierOnePointThirtyFive() {
        val sample = TerroirSample(setOf(TerroirTrait.RAINWATER, TerroirTrait.HIGH_ALTITUDE))
        assertEquals(1.35, sample.windowMultiplier, 0.0001)
    }

    @Test
    fun netherAloneGivesWindowMultiplierZeroPointSeventyFive() {
        val sample = TerroirSample(setOf(TerroirTrait.NETHER))
        assertEquals(0.75, sample.windowMultiplier, 0.0001)
    }

    @Test
    fun netherWithBothTimingTraitsGiveWindowMultiplierOnePointTwentyFiveTimesZeroPointSeventyFive() {
        val sample = TerroirSample(setOf(TerroirTrait.NETHER, TerroirTrait.RAINWATER, TerroirTrait.HIGH_ALTITUDE))
        assertEquals(1.35 * 0.75, sample.windowMultiplier, 0.0001)
    }

    @Test
    fun emptyTraitSetHasScoreBonusZero() {
        val emptySample = TerroirSample(emptySet())
        assertEquals(0, emptySample.scoreBonus)
    }

    @Test
    fun oneQualityTraitGivesScoreBonusThree() {
        val sample = TerroirSample(setOf(TerroirTrait.FULL_MOON))
        assertEquals(3, sample.scoreBonus)
    }

    @Test
    fun bothQualityTraitsGiveScoreBonusAtMostFive() {
        val sample = TerroirSample(setOf(TerroirTrait.FULL_MOON, TerroirTrait.THUNDERSTORM))
        assertEquals(5, sample.scoreBonus)
    }

    @Test
    fun emptyTraitSetHasPotencyBonusZero() {
        val emptySample = TerroirSample(emptySet())
        assertEquals(0.0, emptySample.potencyBonus, 0.0001)
    }

    @Test
    fun netherTraitGivesPotencyBonusZeroPointFifteen() {
        val sample = TerroirSample(setOf(TerroirTrait.NETHER))
        assertEquals(0.15, sample.potencyBonus, 0.0001)
    }

    @Test
    fun scoreBonusForArtisanIncludesNetherBonus() {
        val sample = TerroirSample(setOf(TerroirTrait.NETHER))
        assertEquals(3, sample.scoreBonusFor(QualityTier.ARTISAN))
    }

    @Test
    fun scoreBonusForWeakDoesNotIncludeNetherBonus() {
        val sample = TerroirSample(setOf(TerroirTrait.NETHER))
        assertEquals(0, sample.scoreBonusFor(QualityTier.WEAK))
    }

    @Test
    fun potencyBonusForWeakIsZero() {
        val sample = TerroirSample(setOf(TerroirTrait.NETHER))
        assertEquals(0.0, sample.potencyBonusFor(QualityTier.WEAK), 0.0001)
    }

    @Test
    fun potencyBonusForArtisanIsZeroPointFifteen() {
        val sample = TerroirSample(setOf(TerroirTrait.NETHER))
        assertEquals(0.15, sample.potencyBonusFor(QualityTier.ARTISAN), 0.0001)
    }

    @Test
    fun namesReturnsTraitNamesInDeclarationOrder() {
        val sample = TerroirSample(setOf(
            TerroirTrait.NETHER,
            TerroirTrait.RAINWATER,
            TerroirTrait.HIGH_ALTITUDE,
            TerroirTrait.FULL_MOON,
            TerroirTrait.THUNDERSTORM
        ))

        assertEquals(listOf("NETHER", "RAINWATER", "HIGH_ALTITUDE", "FULL_MOON", "THUNDERSTORM"), sample.names())
    }
}
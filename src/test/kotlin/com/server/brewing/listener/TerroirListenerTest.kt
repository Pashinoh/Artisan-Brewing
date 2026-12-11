package com.server.brewing.listener

import com.server.brewing.PluginTestBase
import com.server.brewing.engine.TerroirTrait
import com.server.brewing.event.BrewLockedEvent
import com.server.brewing.state.PackedBlockPos
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.block.data.Levelled
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TerroirListenerTest : PluginTestBase() {

    private fun lockWith(vararg traits: TerroirTrait) {
        world.loadChunk(0, 0)
        val block = world.getBlockAt(0, 64, 0)
        block.type = Material.WATER_CAULDRON
        val data = block.blockData as Levelled
        data.level = 1
        block.blockData = data
        server.pluginManager.callEvent(
            BrewLockedEvent(world.uid, PackedBlockPos.of(block), "tea", traits.toSet())
        )
    }

    @Test
    fun aLockWithExactlyOneTraitShowsThreeParticlesOfItsType() {
        lockWith(TerroirTrait.NETHER)

        val particles = world.spawnedParticles
        assertEquals(1, particles.size)
        assertEquals(Particle.SOUL_FIRE_FLAME, particles[0].particle())
        assertEquals(3, particles[0].count())
    }

    @Test
    fun aLockWithSeveralTraitsShowsTwoParticlesOfEachType() {
        lockWith(TerroirTrait.NETHER, TerroirTrait.RAINWATER, TerroirTrait.HIGH_ALTITUDE)

        val particles = world.spawnedParticles
        assertEquals(3, particles.size)

        val particleTypes = particles.map { it.particle() }.toSet()
        assertTrue(particleTypes.contains(Particle.SOUL_FIRE_FLAME))
        assertTrue(particleTypes.contains(Particle.FALLING_WATER))
        assertTrue(particleTypes.contains(Particle.SNOWFLAKE))

        particles.forEach { particle ->
            assertEquals(2, particle.count())
        }

        val totalParticles = particles.sumOf { it.count() }
        assertTrue(totalParticles <= 9, "Total particles should not exceed 9, got $totalParticles")
    }

    @Test
    fun aLockWithoutTraitsShowsNoTraitParticle() {
        lockWith()

        assertTrue(world.spawnedParticles.isEmpty())
    }

    @Test
    fun theOffsetsOfBurstArePointOneEight() {
        lockWith(TerroirTrait.NETHER)

        val particles = world.spawnedParticles
        assertEquals(0.18, particles[0].offsetX(), 0.001)
        assertEquals(0.18, particles[0].offsetY(), 0.001)
        assertEquals(0.18, particles[0].offsetZ(), 0.001)
    }

    @Test
    fun netherTraitParticleIsSoulFireFlame() {
        lockWith(TerroirTrait.NETHER)
        assertEquals(Particle.SOUL_FIRE_FLAME, world.spawnedParticles[0].particle())
    }

    @Test
    fun rainwaterTraitParticleIsFallingWater() {
        lockWith(TerroirTrait.RAINWATER)
        assertEquals(Particle.FALLING_WATER, world.spawnedParticles[0].particle())
    }

    @Test
    fun highAltitudeTraitParticleIsSnowflake() {
        lockWith(TerroirTrait.HIGH_ALTITUDE)
        assertEquals(Particle.SNOWFLAKE, world.spawnedParticles[0].particle())
    }

    @Test
    fun fullMoonTraitParticleIsEndRod() {
        lockWith(TerroirTrait.FULL_MOON)
        assertEquals(Particle.END_ROD, world.spawnedParticles[0].particle())
    }

    @Test
    fun thunderstormTraitParticleIsElectricSpark() {
        lockWith(TerroirTrait.THUNDERSTORM)
        assertEquals(Particle.ELECTRIC_SPARK, world.spawnedParticles[0].particle())
    }
}
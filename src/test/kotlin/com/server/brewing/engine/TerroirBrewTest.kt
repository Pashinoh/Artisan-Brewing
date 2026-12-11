package com.server.brewing.engine

import com.server.brewing.BrewingPlugin
import com.server.brewing.config.BrewPayload
import com.server.brewing.state.BrewContext
import com.server.brewing.state.PackedBlockPos
import java.util.UUID
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock

/**
 * The terroir of a brew: the frozen sample of a session, the environment entry
 * of a bottle, the bands of the score, and the lore line that names the traits.
 */
class TerroirBrewTest {

    private lateinit var server: ServerMock
    private lateinit var plugin: BrewingPlugin
    private lateinit var player: PlayerMock

    @BeforeEach
    fun setUp() {
        server = MockBukkit.mock()
        plugin = MockBukkit.load(BrewingPlugin::class.java)
        player = server.addPlayer()
    }

    @AfterEach
    fun tearDown() {
        MockBukkit.unmock()
    }

    private fun context(): BrewContext =
        BrewContext(UUID.randomUUID(), PackedBlockPos.of(0, 64, 0))

    private fun sample(vararg traits: TerroirTrait): TerroirSample =
        TerroirSample(traits.toSet())

    private fun bottle(
        tier: QualityTier = QualityTier.ARTISAN,
        score: Int = 97,
        sample: TerroirSample = TerroirSample.EMPTY
    ): org.bukkit.inventory.ItemStack {
        val recipe = requireNotNull(plugin.recipes().byId("honey_sweet_tea"))
        return plugin.beverages().create(
            recipe,
            tier,
            score,
            player,
            HeatSource.CAMPFIRE,
            1,
            false,
            1.25,
            false,
            sample
        )
    }

    @Test
    fun theSampleIsFrozenWithTheSession() {
        val context = context()
        context.lock(
            requireNotNull(plugin.recipes().byId("honey_sweet_tea")),
            HeatSource.CAMPFIRE,
            sample(TerroirTrait.NETHER)
        )

        // The weather changes after the lock, but the brew keeps its traits.
        assertEquals(setOf(TerroirTrait.NETHER), context.terroir().traits)
        assertEquals(1.25, context.terroir().speedMultiplier, 0.0001)
    }

    @Test
    fun theSampleDrivesTheSpeedAndTheWindowOfTheSession() {
        val context = context()
        val config = plugin.pluginConfig()
        context.lock(
            requireNotNull(plugin.recipes().byId("honey_sweet_tea")),
            HeatSource.CAMPFIRE,
            sample(TerroirTrait.NETHER)
        )

        // The nether extracts faster and ripens in a narrower window.
        assertEquals(1.25, config.multiplier(HeatSource.CAMPFIRE) * context.terroir().speedMultiplier, 0.0001)
        assertEquals(15.0 * 0.75, context.windowSeconds(config), 0.0001)
    }

    @Test
    fun aBottleCarriesTheEnvironmentOfItsBrew() {
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle(sample = sample(TerroirTrait.NETHER))))

        assertEquals(1, payload.version)
        val environment = requireNotNull(payload.environment())
        assertEquals(listOf("NETHER"), environment["traits"])
        assertEquals(1.25, (environment["speed_multiplier"] as Number).toDouble(), 0.0001)
        assertEquals(0.75, (environment["window_multiplier"] as Number).toDouble(), 0.0001)
        assertEquals(0, (environment["score_bonus"] as Number).toInt())
        assertEquals(0.15, (environment["potency_bonus"] as Number).toDouble(), 0.0001)
    }

    @Test
    fun aBrewWithoutTraitsCarriesNoEnvironment() {
        val payload = requireNotNull(plugin.beverages().payloadOf(bottle()))

        assertNull(payload.environment())
        assertNull(payload.ext?.get(BrewPayload.EXT_ENV))
    }

    @Test
    fun aWeakBrewStaysInsideItsBand() {
        val quality = sample(TerroirTrait.FULL_MOON, TerroirTrait.THUNDERSTORM)

        val score = ExtractionEngine.score(QualityTier.WEAK, 60.0, 60, 15.0, 0.5, quality)

        assertTrue(score <= 69, "the weak score $score leaves its band")
        assertTrue(score >= 40, "the weak score $score leaves its band")
    }

    @Test
    fun anArtisanBrewStaysInsideItsBand() {
        val quality = sample(TerroirTrait.FULL_MOON, TerroirTrait.THUNDERSTORM, TerroirTrait.NETHER)

        val score = ExtractionEngine.score(QualityTier.ARTISAN, 60.0, 60, 15.0, 0.5, quality)

        assertTrue(score <= 100, "the artisan score $score leaves its band")
        assertTrue(score >= 70, "the artisan score $score leaves its band")
    }

    @Test
    fun theNetherBonusStaysInsideThePotencyCap() {
        val nether = sample(TerroirTrait.NETHER)

        val multiplier = BeverageFactory.durationMultiplier(QualityTier.ARTISAN, 100, 1.25, nether)

        assertEquals(1.40, multiplier, 0.0001)
    }

    @Test
    fun aWeakBrewNeverCarriesThePotencyBonus() {
        val nether = sample(TerroirTrait.NETHER)

        val multiplier = BeverageFactory.durationMultiplier(QualityTier.WEAK, 55, 1.25, nether)

        assertEquals(1.0, multiplier, 0.0001)
    }

    @Test
    fun theLoreNamesTheTraitsWithoutANumber() {
        val lore = loreOf(bottle(sample = sample(TerroirTrait.NETHER, TerroirTrait.FULL_MOON)))

        val line = requireNotNull(lore.firstOrNull { it.contains("Terroir") }) {
            "the lore names no terroir: $lore"
        }
        assertTrue(line.contains("Nether"), line)
        assertTrue(line.contains("Full Moon"), line)
        assertFalse(Regex("\\d").containsMatchIn(line), "the terroir line shows a number: $line")
    }

    @Test
    fun aBrewWithoutTraitsHasNoTerroirLine() {
        val lore = loreOf(bottle())

        assertFalse(lore.any { it.contains("Terroir") }, "the lore names a terroir: $lore")
    }

    private fun loreOf(item: org.bukkit.inventory.ItemStack): List<String> {
        val meta = requireNotNull(item.itemMeta as? org.bukkit.inventory.meta.PotionMeta)
        return meta.lore().orEmpty().map { PlainTextComponentSerializer.plainText().serialize(it) }
    }
}

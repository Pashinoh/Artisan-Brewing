package com.server.brewing

import com.server.brewing.config.PortionState
import com.server.brewing.engine.HeatSource
import com.server.brewing.engine.QualityTier
import org.bukkit.FluidCollisionMode
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.inventory.ItemStack
import org.bukkit.util.RayTraceResult
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.mockbukkit.mockbukkit.MockBukkit
import org.mockbukkit.mockbukkit.ServerMock
import org.mockbukkit.mockbukkit.entity.PlayerMock
import org.mockbukkit.mockbukkit.world.WorldMock

/**
 * A plugin that runs inside the mock server of the tests.
 */
abstract class PluginTestBase {

    protected lateinit var server: ServerMock
    protected lateinit var plugin: BrewingPlugin
    protected lateinit var player: RayTracePlayerMock
    protected lateinit var world: WorldMock

    @BeforeEach
    fun startServer() {
        server = MockBukkit.mock()
        plugin = MockBukkit.load(BrewingPlugin::class.java)
        player = RayTracePlayerMock(server, "Player")
        server.addPlayer(player)
        world = server.addSimpleWorld("world")
    }

    @AfterEach
    fun stopServer() {
        MockBukkit.unmock()
    }

    /**
     * A brewed bottle of a recipe.
     */
    protected fun bottle(
        recipeId: String = "honey_sweet_tea",
        tier: QualityTier = QualityTier.ARTISAN
    ): ItemStack {
        val recipe = requireNotNull(plugin.recipes().byId(recipeId))
        return plugin.beverages().create(
            recipe,
            tier,
            97,
            player,
            HeatSource.CAMPFIRE,
            1,
            false,
            1.25,
            false
        )
    }

    /**
     * An empty vessel of a preset.
     */
    protected fun vessel(presetId: String = "carafe"): ItemStack {
        val preset = requireNotNull(plugin.vessels().byId(presetId))
        return plugin.vessels().createEmptyVessel(preset)
    }

    /**
     * A vessel that holds clean water.
     */
    protected fun waterVessel(presetId: String = "carafe", sipsLeft: Int = 1): ItemStack {
        val preset = requireNotNull(plugin.vessels().byId(presetId))
        return plugin.beverages().createWaterVessel(preset, sipsLeft)
    }

    /**
     * The portion state of an item.
     */
    protected fun portionOf(item: ItemStack): PortionState =
        requireNotNull(plugin.beverages().portionOf(item, plugin.vessels().capacities()))
}

/**
 * A player whose ray trace can be aimed, so that the water guard of the
 * vessels can be tested.
 */
class RayTracePlayerMock(server: ServerMock, name: String) : PlayerMock(server, name) {

    /**
     * The block the ray trace hits, or null when the trace hits nothing.
     */
    var tracedBlock: Block? = null

    override fun rayTraceBlocks(
        maxDistance: Double,
        fluidCollisionMode: FluidCollisionMode
    ): RayTraceResult? {
        val block = tracedBlock ?: return null
        return RayTraceResult(block.location.toVector(), block, BlockFace.SOUTH)
    }
}

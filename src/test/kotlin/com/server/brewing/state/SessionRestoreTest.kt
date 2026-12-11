package com.server.brewing.state

import com.server.brewing.PluginTestBase
import com.server.brewing.engine.TerroirTrait
import java.io.File
import org.bukkit.Material
import org.bukkit.block.data.Levelled
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test

/**
 * The plugin restores the sessions of the last run from the session file.
 */
class SessionRestoreTest : PluginTestBase() {

    /**
     * A brewing station at (0, 64, 0): a full cauldron over a magma block.
     */
    private fun station() {
        world.loadChunk(0, 0)
        val cauldron = world.getBlockAt(0, 64, 0)
        cauldron.type = Material.WATER_CAULDRON
        val data = requireNotNull(cauldron.blockData as? Levelled)
        data.level = 3
        cauldron.blockData = data
        world.getBlockAt(0, 63, 0).type = Material.MAGMA_BLOCK
    }

    /**
     * Writes a session file of that schema version.
     */
    private fun writeSession(version: Int, traits: String): File {
        val file = File(plugin.dataFolder, SessionPersistence.FILE_NAME)
        file.writeText(
            """
            {
              "v": $version,
              "sessions": [
                {
                  "world": "${world.uid}",
                  "x": 0,
                  "y": 64,
                  "z": 0,
                  "state": "BREWING",
                  "recipe_id": "honey_sweet_tea",
                  "heat_source": "CAMPFIRE",
                  "ingredients": ["HONEY_BOTTLE", "SWEET_BERRIES"],
                  "bottles_harvested": 0,
                  "elapsed_nanos": 0,
                  "traits": $traits
                }
              ]
            }
            """.trimIndent()
        )
        return file
    }

    @Test
    fun aSessionOfTheSecondSchemaIsRestoredWithItsTraits() {
        station()
        val file = writeSession(2, "[\"NETHER\"]")

        plugin.onEnable()

        val context = plugin.sessions().at(world.uid, PackedBlockPos.of(0, 64, 0))
        assertNotNull(context, "the session was not restored")
        assertEquals(setOf(TerroirTrait.NETHER), context?.terroir()?.traits)
        // The file is consumed on load, so a crash can never restore it twice.
        assertFalse(file.exists())
    }

    @Test
    fun aSessionOfTheFirstSchemaIsRestoredWithAnEmptyEnvironment() {
        station()
        writeSession(1, "null")

        plugin.onEnable()

        val context = plugin.sessions().at(world.uid, PackedBlockPos.of(0, 64, 0))
        assertNotNull(context, "the session was not restored")
        assertEquals(emptySet<TerroirTrait>(), context?.terroir()?.traits)
    }
}

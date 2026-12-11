package com.server.brewing.config

import com.server.brewing.PluginTestBase
import io.papermc.paper.datacomponent.DataComponentTypes
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.persistence.PersistentDataType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PreparationRegistryTest : PluginTestBase() {

    private fun yaml(text: String): YamlConfiguration {
        val yaml = YamlConfiguration()
        yaml.loadFromString(text)
        return yaml
    }

    @Test
    fun aCompleteEntryLoads() {
        val registry = PreparationRegistry()
        val result = registry.load(
            yaml(
                """
                preparations:
                  - material: WHEAT
                    kind: crushed
                    stations: [CRAFTING_TABLE, STONECUTTER]
                    tag: wheat_crushed
                    item_model: "artisanbrewing:item/crushed_wheat"
                """
            )
        )

        assertTrue(result.errors.isEmpty(), "Expected no errors, but got: ${result.errors}")
        val preparation = requireNotNull(result.preparations["wheat_crushed"])

        assertEquals(Material.WHEAT, preparation.material)
        assertEquals(Preparation.Kind.CRUSHED, preparation.kind)
        assertEquals(
            listOf(Preparation.Station.CRAFTING_TABLE, Preparation.Station.STONECUTTER),
            preparation.stations
        )
        assertEquals("wheat_crushed", preparation.tag)
        assertEquals(
            NamespacedKey.fromString("artisanbrewing:item/crushed_wheat"),
            preparation.itemModel
        )
    }

    @Test
    fun anEntryWithUnknownMaterialIsSkipped() {
        val registry = PreparationRegistry()
        val result = registry.load(
            yaml(
                """
                preparations:
                  - material: NOT_A_MATERIAL
                    kind: crushed
                    stations: [CRAFTING_TABLE]
                    tag: not_a_material_crushed
                    item_model: "artisanbrewing:item/not_a_material_crushed"
                """
            )
        )

        assertTrue(result.preparations.isEmpty())
        assertTrue(result.errors.isNotEmpty())
        assertTrue(result.errors.first().contains("NOT_A_MATERIAL"))
    }

    @Test
    fun anEntryWithUnknownKindIsSkipped() {
        val registry = PreparationRegistry()
        val result = registry.load(
            yaml(
                """
                preparations:
                  - material: WHEAT
                    kind: burnt
                    stations: [CRAFTING_TABLE]
                    tag: wheat_burnt
                    item_model: "artisanbrewing:item/wheat_burnt"
                """
            )
        )

        assertTrue(result.preparations.isEmpty())
        assertTrue(result.errors.isNotEmpty())
        // The error message says "the preparation kind is not known" for unknown kinds
        assertTrue(result.errors.first().contains("kind is not known"))
    }

    @Test
    fun anEntryWithInvalidStationIsSkipped() {
        val registry = PreparationRegistry()
        val result = registry.load(
            yaml(
                """
                preparations:
                  - material: WHEAT
                    kind: crushed
                    stations: [CAMPFIRE]
                    tag: wheat_crushed
                    item_model: "artisanbrewing:item/crushed_wheat"
                """
            )
        )

        assertTrue(result.preparations.isEmpty())
        assertTrue(result.errors.isNotEmpty())
        assertTrue(result.errors.first().contains("CAMPFIRE"))
        assertTrue(result.errors.first().contains("crushed"))
    }

    @Test
    fun aDuplicateTagIsSkipped() {
        val registry = PreparationRegistry()
        val result = registry.load(
            yaml(
                """
                preparations:
                  - material: WHEAT
                    kind: crushed
                    stations: [CRAFTING_TABLE]
                    tag: wheat_crushed
                  - material: CARROT
                    kind: crushed
                    stations: [CRAFTING_TABLE]
                    tag: wheat_crushed
                """
            )
        )

        // The first entry loads, the second (duplicate) is skipped
        assertTrue(result.preparations.size == 1)
        assertTrue(result.preparations.containsKey("wheat_crushed"))
        assertEquals(Material.WHEAT, result.preparations["wheat_crushed"]?.material)
        assertTrue(result.errors.isNotEmpty())
        assertTrue(result.errors.first().contains("duplicates"))
    }

    @Test
    fun resultOfReturnsTaggedItem() {
        val registry = PreparationRegistry()
        val preparation = Preparation(
            material = Material.WHEAT,
            kind = Preparation.Kind.CRUSHED,
            stations = listOf(Preparation.Station.CRAFTING_TABLE),
            tag = "wheat_crushed",
            itemModel = null
        )
        val item = registry.resultOf(preparation)

        assertEquals(Material.WHEAT, item.type)
        val tagKey = requireNotNull(NamespacedKey.fromString(PreparationRegistry.TAG_KEY))
        val tag = item.itemMeta?.persistentDataContainer?.get(tagKey, PersistentDataType.STRING)
        assertEquals("wheat_crushed", tag)
    }

    @Test
    fun resultOfSetsItemModelWhenConfigured() {
        val registry = PreparationRegistry()
        val modelKey = requireNotNull(NamespacedKey.fromString("artisanbrewing:item/crushed_wheat"))
        val preparation = Preparation(
            material = Material.WHEAT,
            kind = Preparation.Kind.CRUSHED,
            stations = listOf(Preparation.Station.CRAFTING_TABLE),
            tag = "wheat_crushed",
            itemModel = modelKey
        )
        val item = registry.resultOf(preparation)

        assertEquals(
            modelKey,
            item.getData(DataComponentTypes.ITEM_MODEL)
        )
    }

    @Test
    fun labelOfReturnsReadableName() {
        val registry = PreparationRegistry()
        val preparation = Preparation(
            material = Material.WHEAT,
            kind = Preparation.Kind.CRUSHED,
            stations = listOf(Preparation.Station.CRAFTING_TABLE),
            tag = "wheat_crushed",
            itemModel = null
        )

        assertEquals("Crushed Wheat", registry.labelOf(preparation))
    }
}
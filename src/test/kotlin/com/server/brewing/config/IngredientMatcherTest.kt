package com.server.brewing.config

import com.server.brewing.PluginTestBase
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class IngredientMatcherTest : PluginTestBase() {

    private fun yaml(text: String): YamlConfiguration {
        val yaml = YamlConfiguration()
        yaml.loadFromString(text)
        return yaml
    }

    @Test
    fun rawItemResolvesToMaterialName() {
        val registry = PreparationRegistry()
        registry.load(yaml("preparations: []"))
        val matcher = IngredientMatcher(registry)

        val item = ItemStack(Material.WHEAT)
        assertEquals("WHEAT", matcher.keyOf(item))
    }

    @Test
    fun preparedItemResolvesToMaterialAndKind() {
        val registry = PreparationRegistry()
        // Load the preparation so the registry knows about it
        registry.load(
            yaml(
                """
                preparations:
                  - material: WHEAT
                    kind: crushed
                    stations: [CRAFTING_TABLE]
                    tag: wheat_crushed
                """
            )
        )
        val matcher = IngredientMatcher(registry)

        // Create an item with the preparation tag
        val preparation = Preparation(
            material = Material.WHEAT,
            kind = Preparation.Kind.CRUSHED,
            stations = listOf(Preparation.Station.CRAFTING_TABLE),
            tag = "wheat_crushed",
            itemModel = null
        )
        val item = registry.resultOf(preparation)

        assertEquals("WHEAT:crushed", matcher.keyOf(item))
    }

    @Test
    fun itemWithUnknownTagResolvesToNull() {
        val registry = PreparationRegistry()
        registry.load(yaml("preparations: []"))

        val item = ItemStack(Material.WHEAT)
        val meta = requireNotNull(item.itemMeta)
        meta.persistentDataContainer.set(
            NamespacedKey.fromString("artisanbrewing:preparation")!!,
            PersistentDataType.STRING,
            "unknown_tag"
        )
        item.itemMeta = meta

        val matcher = IngredientMatcher(registry)
        assertNull(matcher.keyOf(item))
    }

    @Test
    fun tagFromAnotherMaterialResolvesToNull() {
        val registry = PreparationRegistry()
        // Load a preparation for wheat
        val result = registry.load(
            yaml(
                """
                preparations:
                  - material: WHEAT
                    kind: crushed
                    stations: [CRAFTING_TABLE]
                    tag: wheat_crushed
                """
            )
        )
        // Create an item with carrot as material but wheat's crushed tag
        val item = ItemStack(Material.CARROT)
        val meta = requireNotNull(item.itemMeta)
        meta.persistentDataContainer.set(
            NamespacedKey.fromString("artisanbrewing:preparation")!!,
            PersistentDataType.STRING,
            "wheat_crushed"
        )
        item.itemMeta = meta

        val matcher = IngredientMatcher(registry)
        // The tag "wheat_crushed" maps to WHEAT, not CARROT, so it should return null
        assertNull(matcher.keyOf(item))
    }

    @Test
    fun normalizeLowercaseMaterialAndMixedKind() {
        assertEquals("WHEAT:crushed", IngredientMatcher.normalize("wheat:CRUSHED"))
        assertEquals("DIRT", IngredientMatcher.normalize("DIRT"))
    }

    @Test
    fun normalizeUnknownMaterialReturnsNull() {
        assertNull(IngredientMatcher.normalize("NOT_A_MATERIAL"))
    }

    @Test
    fun normalizeInvalidKindReturnsNull() {
        // WHEAT:burnt - burnt is not a valid kind (only crushed and dried)
        assertNull(IngredientMatcher.normalize("WHEAT:burnt"))
        // WHEAT:crushed:extra - too many parts
        assertNull(IngredientMatcher.normalize("WHEAT:crushed:extra"))
    }
}
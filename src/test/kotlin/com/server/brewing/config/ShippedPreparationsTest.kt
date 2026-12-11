package com.server.brewing.config

import java.io.InputStreamReader
import org.bukkit.configuration.file.YamlConfiguration
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The preparations that ship with the plugin.
 */
class ShippedPreparationsTest {

    private fun shippedYaml(): YamlConfiguration {
        val stream = requireNotNull(PreparationRegistry::class.java.getResourceAsStream("/preparations.yml")) {
            "the plugin ships no preparations.yml"
        }
        val yaml = YamlConfiguration()
        yaml.load(InputStreamReader(stream))
        return yaml
    }

    @Test
    fun thePreparationResourceShips() {
        assertNotNull(PreparationRegistry::class.java.getResourceAsStream("/preparations.yml"))
    }

    @Test
    fun theShippedPreparationsLoadWithoutErrors() {
        val registry = PreparationRegistry()

        val result = registry.load(shippedYaml())

        assertTrue(result.errors.isEmpty()) { "error: ${result.errors}" }
        assertTrue(result.preparations.isNotEmpty())
    }

    @Test
    fun theShippedPreparationsCoverBothKinds() {
        val registry = PreparationRegistry()

        registry.load(shippedYaml())

        val kinds = registry.all().map { it.kind }.toSet()
        assertEquals(setOf(Preparation.Kind.CRUSHED, Preparation.Kind.DRIED), kinds)
    }

    @Test
    fun everyShippedPreparationHasAValidTag() {
        val registry = PreparationRegistry()

        registry.load(shippedYaml())

        for (preparation in registry.all()) {
            assertTrue(preparation.tag.matches(Regex("[a-z0-9_-]+")), preparation.tag)
            assertNotNull(
                org.bukkit.NamespacedKey.fromString("artisanbrewing:prep_${preparation.tag}"),
                preparation.tag
            )
        }
    }
}

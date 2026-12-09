package com.server.brewing.config

import com.server.brewing.engine.BeverageFactory
import java.util.Locale
import org.bukkit.Material
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.MemoryConfiguration
import org.bukkit.inventory.ItemStack

/**
 * Loads and validates `vessels.yml`.
 *
 * A faulty preset does not crash the server: it is skipped, the valid presets
 * load, and every error is returned for logging.
 */
class VesselRegistry(private val beverages: BeverageFactory) {

    private val presets = LinkedHashMap<String, VesselPreset>()

    /**
     * Loads the presets of the `vessels` section of `vessels.yml`.
     */
    fun load(root: ConfigurationSection): LoadResult {
        val parsed = LinkedHashMap<String, VesselPreset>()
        val errors = mutableListOf<String>()

        for (entry in root.getMapList("vessels")) {
            val section = MemoryConfiguration().createSection("vessel", entry)
            val id = section.getString("id", "")?.trim()?.lowercase(Locale.ROOT) ?: ""
            if (id.isEmpty()) {
                errors.add("Vessel without an 'id' field was skipped.")
                continue
            }
            if (parsed.containsKey(id)) {
                errors.add("Vessel '$id' skipped: id duplicates an earlier preset.")
                continue
            }
            try {
                parsed[id] = parsePreset(id, section)
            } catch (e: InvalidVesselException) {
                errors.add("Vessel '$id' skipped: ${e.message}")
            }
        }

        presets.clear()
        presets.putAll(parsed)
        return LoadResult(presets.toMap(), errors.toList())
    }

    /**
     * Every loaded preset.
     */
    fun all(): List<VesselPreset> = presets.values.toList()

    /**
     * The ids of the loaded presets.
     */
    fun ids(): Set<String> = presets.keys.toSet()

    /**
     * The preset with that id, or null.
     */
    fun byId(id: String?): VesselPreset? {
        if (id == null) {
            return null
        }
        return presets[id.lowercase(Locale.ROOT)]
    }

    /**
     * The empty vessel of a preset: a potion with no effect at all.
     *
     * The vessel never carries a tier, so it never carries the nausea of a
     * burnt brew.
     */
    fun createEmptyVessel(preset: VesselPreset): ItemStack = beverages.createVessel(preset)

    /**
     * Load result: accepted presets and list of errors.
     */
    data class LoadResult(val presets: Map<String, VesselPreset>, val errors: List<String>)

    private class InvalidVesselException(message: String) : RuntimeException(message) {
        private companion object {
            const val serialVersionUID = 1L
        }
    }

    companion object {
        private fun parsePreset(id: String, section: ConfigurationSection): VesselPreset {
            val maxSips = section.getInt("max_sips", 0)
            if (maxSips <= 0) {
                throw InvalidVesselException(
                    "max_sips must be greater than zero (max_sips=$maxSips)"
                )
            }
            val sipsPerBottle = section.getInt("sips_per_bottle", 0)
            if (sipsPerBottle <= 0) {
                throw InvalidVesselException(
                    "sips_per_bottle must be greater than zero (sips_per_bottle=$sipsPerBottle)"
                )
            }
            if (sipsPerBottle > maxSips) {
                throw InvalidVesselException(
                    "sips_per_bottle cannot be greater than max_sips " +
                        "(sips_per_bottle=$sipsPerBottle, max_sips=$maxSips)"
                )
            }
            val ingredients = parseIngredients(id, section)
            val displayName = section.getString("display_name", "")?.trim()?.ifEmpty { null }
                ?: id
            val itemModel = section.getString("item_model", "")?.trim()?.ifEmpty { null }
            val customModelData = section.getInt("custom_model_data", 0)

            return VesselPreset(
                id,
                displayName,
                maxSips,
                sipsPerBottle,
                ingredients,
                itemModel,
                if (customModelData > 0) customModelData else null
            )
        }

        private fun parseIngredients(id: String, section: ConfigurationSection): List<Material> {
            val raw = section.getStringList("ingredients")
            if (raw.isEmpty()) {
                throw InvalidVesselException("a vessel needs at least one ingredient")
            }
            val ingredients = mutableListOf<Material>()
            for (name in raw) {
                val material = Material.matchMaterial(name.trim())
                    ?: throw InvalidVesselException(
                        "ingredient '$name' is not a known Minecraft material"
                    )
                ingredients.add(material)
            }
            return ingredients
        }
    }
}

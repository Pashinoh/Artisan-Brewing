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
     *
     * The load runs in two passes: the first pass reads every preset with its
     * raw ingredients, the second pass resolves the ingredients, so a preset
     * may name a prerequisite that is defined later in the file.
     */
    fun load(root: ConfigurationSection): LoadResult {
        val errors = mutableListOf<String>()
        val raw = LinkedHashMap<String, RawPreset>()

        for (entry in root.getMapList("vessels")) {
            val section = MemoryConfiguration().createSection("vessel", entry)
            val id = section.getString("id", "")?.trim()?.lowercase(Locale.ROOT) ?: ""
            if (id.isEmpty()) {
                errors.add("Vessel without an 'id' field was skipped.")
                continue
            }
            if (raw.containsKey(id)) {
                errors.add("Vessel '$id' skipped: id duplicates an earlier preset.")
                continue
            }
            try {
                raw[id] = parseRaw(id, section)
            } catch (e: InvalidVesselException) {
                errors.add("Vessel '$id' skipped: ${e.message}")
            }
        }

        val parsed = LinkedHashMap<String, VesselPreset>()
        val cycles = findCycles(raw)
        for ((id, preset) in raw) {
            try {
                parsed[id] = preset.resolve(raw, cycles)
            } catch (e: InvalidVesselException) {
                errors.add("Vessel '$id' skipped: ${e.message}")
            }
        }
        dropBrokenPrerequisites(parsed, errors)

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
     * The empty vessel of a preset: a glass bottle that carries the id of the
     * vessel and the capacity of its preset.
     *
     * The vessel never carries a tier, so it never carries the nausea of a
     * burnt brew.
     */
    fun createEmptyVessel(preset: VesselPreset): ItemStack = beverages.createEmptyVessel(preset)

    /**
     * True when the item is a vessel of a loaded preset.
     *
     * @param item item that may carry a vessel
     */
    fun isVessel(item: ItemStack): Boolean {
        val id = beverages.payloadOf(item)?.vesselId() ?: return false
        return byId(id) != null
    }

    /**
     * The capacity of every loaded vessel: the number of pip slots it shows.
     */
    fun capacities(): Map<String, Int> = presets.values.associate { it.id to it.maxSips }

    /**
     * Drops every preset whose prerequisite was itself dropped.
     *
     * A vessel that needs a vessel that does not exist cannot be crafted, so
     * it is skipped as well.
     */
    private fun dropBrokenPrerequisites(
        parsed: MutableMap<String, VesselPreset>,
        errors: MutableList<String>
    ) {
        var dropped = true
        while (dropped) {
            dropped = false
            for ((id, preset) in parsed.toMap()) {
                val missing = preset.ingredients
                    .filterIsInstance<VesselIngredient.Vessel>()
                    .firstOrNull { it.vesselId !in parsed }
                    ?: continue
                parsed.remove(id)
                errors.add(
                    "Vessel '$id' skipped: the prerequisite vessel " +
                        "'${missing.vesselId}' was skipped as well."
                )
                dropped = true
            }
        }
    }

    /**
     * Load result: accepted presets and list of errors.
     */
    data class LoadResult(val presets: Map<String, VesselPreset>, val errors: List<String>)

    private class InvalidVesselException(message: String) : RuntimeException(message) {
        private companion object {
            const val serialVersionUID = 1L
        }
    }

    /**
     * One preset before its ingredients are resolved.
     */
    private class RawPreset(
        val id: String,
        val displayName: String,
        val maxSips: Int,
        val sipsPerBottle: Int,
        val rawIngredients: List<String>,
        val itemModel: String?,
        val customModelData: Int?
    ) {
        /**
         * The ids of the prerequisite vessels of this preset.
         */
        fun prerequisites(): List<String> = rawIngredients
            .map { it.trim() }
            .filter { it.startsWith(PREREQUISITE_PREFIX) }
            .map { it.removePrefix(PREREQUISITE_PREFIX).lowercase(Locale.ROOT) }

        /**
         * The preset with its ingredients resolved.
         *
         * @param all    every preset of the first pass, so a prerequisite that
         *               is defined later in the file is found as well
         * @param cycles the vessels that are part of a prerequisite cycle
         */
        fun resolve(all: Map<String, RawPreset>, cycles: Set<String>): VesselPreset {
            val ingredients = rawIngredients.map { ingredient ->
                val name = ingredient.trim()
                if (name.startsWith(PREREQUISITE_PREFIX)) {
                    val prerequisite = name.removePrefix(PREREQUISITE_PREFIX).lowercase(Locale.ROOT)
                    if (prerequisite == id) {
                        throw InvalidVesselException(
                            "the prerequisite vessel '$prerequisite' is the vessel itself"
                        )
                    }
                    if (!all.containsKey(prerequisite)) {
                        throw InvalidVesselException(
                            "the prerequisite vessel '$prerequisite' is not loaded"
                        )
                    }
                    if (prerequisite in cycles || id in cycles) {
                        throw InvalidVesselException(
                            "the prerequisite vessels form a cycle " +
                                "(${Companion.cycleChain(all, id)})"
                        )
                    }
                    VesselIngredient.Vessel(prerequisite)
                } else {
                    val material = Material.matchMaterial(name)
                        ?: throw InvalidVesselException(
                            "ingredient '$name' is not a known Minecraft material"
                        )
                    VesselIngredient.Material(material)
                }
            }
            return VesselPreset(
                id,
                displayName,
                maxSips,
                sipsPerBottle,
                ingredients,
                itemModel,
                customModelData
            )
        }
    }

    /**
     * The vessels that are part of a prerequisite cycle.
     *
     * Every vessel that reaches itself through its prerequisites is reported,
     * so a cycle is never loaded and never registered as a recipe.
     */
    private fun findCycles(raw: Map<String, RawPreset>): Set<String> {
        val cycles = mutableSetOf<String>()
        val state = mutableMapOf<String, Int>()

        fun visit(id: String, stack: MutableList<String>) {
            state[id] = 1
            stack.add(id)
            for (next in raw[id]?.prerequisites().orEmpty()) {
                if (!raw.containsKey(next)) {
                    continue
                }
                val mark = state[next]
                if (mark == null) {
                    visit(next, stack)
                } else if (mark == 1) {
                    // The vessel is on the current path, so the path closes.
                    cycles.addAll(stack.subList(stack.indexOf(next), stack.size))
                }
            }
            stack.removeAt(stack.size - 1)
            state[id] = 2
        }

        for (id in raw.keys) {
            if (state[id] == null) {
                visit(id, mutableListOf())
            }
        }
        return cycles
    }

    companion object {
        /** Prefix that names a prerequisite vessel in the ingredient list. */
        const val PREREQUISITE_PREFIX = "vessel:"

        /**
         * The prerequisite chain of a vessel, for the error message of a cycle.
         */
        private fun cycleChain(raw: Map<String, RawPreset>, id: String): String {
            val chain = mutableListOf(id)
            var current = id
            while (true) {
                val next = raw[current]?.prerequisites().orEmpty()
                    .firstOrNull { raw.containsKey(it) }
                    ?: break
                if (next in chain) {
                    chain.add(next)
                    break
                }
                chain.add(next)
                current = next
            }
            return chain.joinToString(" -> ")
        }

        private fun parseRaw(id: String, section: ConfigurationSection): RawPreset {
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
            val ingredients = section.getStringList("ingredients")
            if (ingredients.isEmpty()) {
                throw InvalidVesselException("a vessel needs at least one ingredient")
            }
            val displayName = section.getString("display_name", "")?.trim()?.ifEmpty { null }
                ?: id
            val itemModel = section.getString("item_model", "")?.trim()?.ifEmpty { null }
            val customModelData = section.getInt("custom_model_data", 0)

            return RawPreset(
                id,
                displayName,
                maxSips,
                sipsPerBottle,
                ingredients,
                itemModel,
                if (customModelData > 0) customModelData else null
            )
        }
    }
}

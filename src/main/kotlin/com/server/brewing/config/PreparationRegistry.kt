package com.server.brewing.config

import io.papermc.paper.datacomponent.DataComponentTypes
import java.util.Locale
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.MemoryConfiguration
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

/**
 * Loads and validates `preparations.yml`.
 *
 * A faulty preparation does not crash the server: it is skipped, the valid
 * preparations load, and every error is returned for logging.
 */
class PreparationRegistry {

    private val preparations = LinkedHashMap<String, Preparation>()

    /**
     * The key the prepared item carries its tag under.
     */
    private val tagKey: NamespacedKey =
        requireNotNull(NamespacedKey.fromString(TAG_KEY)) { "invalid preparation tag key: $TAG_KEY" }

    /**
     * Loads the preparations of the `preparations` section of `preparations.yml`.
     */
    fun load(root: ConfigurationSection): LoadResult {
        val errors = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val parsed = LinkedHashMap<String, Preparation>()

        for (entry in root.getMapList("preparations")) {
            val section = MemoryConfiguration().createSection("preparation", entry)
            val materialName = section.getString("material", "")?.trim()?.uppercase(Locale.ROOT) ?: ""
            if (materialName.isEmpty()) {
                errors.add("Preparation without a 'material' field was skipped.")
                continue
            }
            val material = Material.matchMaterial(materialName)
            if (material == null) {
                errors.add(
                    "Preparation '$materialName' skipped: the material is not a known Minecraft material."
                )
                continue
            }
            val kind = Preparation.Kind.byId(section.getString("kind", ""))
            if (kind == null) {
                errors.add(
                    "Preparation '$materialName' skipped: the preparation kind is not known."
                )
                continue
            }
            val named = section.getStringList("stations")
            if (named.isEmpty()) {
                errors.add("Preparation '$materialName' skipped: it names no known station.")
                continue
            }
            val stations = mutableListOf<Preparation.Station>()
            var faulty = false
            for (station in named) {
                val known = Preparation.Station.byName(station)
                if (known == null) {
                    errors.add(
                        "Preparation '$materialName' skipped: the station '$station' is not known."
                    )
                    faulty = true
                    continue
                }
                if (!Preparation.stationsOf(kind).contains(known)) {
                    errors.add(
                        "Preparation '$materialName' skipped: the station '$station' cannot make a " +
                            "'${kind.id}' preparation."
                    )
                    faulty = true
                    continue
                }
                if (!stations.contains(known)) {
                    stations.add(known)
                }
            }
            if (faulty || stations.isEmpty()) {
                continue
            }
            val tag = section.getString("tag", "")?.trim()?.lowercase(Locale.ROOT) ?: ""
            if (tag.isEmpty()) {
                errors.add("Preparation '$materialName' skipped: it has no 'tag' field.")
                continue
            }
            if (!TAG_PATTERN.matches(tag)) {
                errors.add(
                    "Preparation '$materialName' skipped: the tag '$tag' may only hold lowercase " +
                        "letters, digits, dashes and underscores."
                )
                continue
            }
            if (parsed.containsKey(tag)) {
                errors.add("Preparation '$tag' skipped: the tag duplicates an earlier preparation.")
                continue
            }
            val model = section.getString("item_model", "")?.trim()?.ifEmpty { null }
            val modelKey = model?.let { NamespacedKey.fromString(it) }
            if (model != null && modelKey == null) {
                errors.add("Preparation '$tag' skipped: the item model is not a valid key.")
                continue
            }
            parsed[tag] = Preparation(material, kind, stations, tag, modelKey)
        }

        preparations.clear()
        preparations.putAll(parsed)
        return LoadResult(preparations.toMap(), errors.toList(), warnings.toList())
    }

    /**
     * Every loaded preparation.
     */
    fun all(): List<Preparation> = preparations.values.toList()

    /**
     * The preparation with that tag, or null.
     */
    fun byTag(tag: String?): Preparation? {
        if (tag.isNullOrBlank()) {
            return null
        }
        return preparations[tag.trim()]
    }

    /**
     * The tag an item carries, or null when it carries none.
     */
    fun tagOf(item: ItemStack): String? {
        val meta = item.itemMeta ?: return null
        val tag = meta.persistentDataContainer.get(tagKey, PersistentDataType.STRING) ?: return null
        return tag.trim().ifEmpty { null }
    }

    /**
     * The item of a preparation: the base material with the tag, the name and
     * the model of the preparation.
     */
    fun resultOf(preparation: Preparation): ItemStack {
        val item = ItemStack(preparation.material)
        val meta = item.itemMeta
        if (meta != null) {
            meta.persistentDataContainer.set(tagKey, PersistentDataType.STRING, preparation.tag)
            meta.displayName(
                Component.text(labelOf(preparation), NamedTextColor.WHITE)
            )
            item.itemMeta = meta
        }
        preparation.itemModel?.let { model ->
            item.setData(DataComponentTypes.ITEM_MODEL, Key.key(model.namespace, model.key))
        }
        return item
    }

    /**
     * The readable name of a prepared item, for example `Crushed Wheat`.
     */
    fun labelOf(preparation: Preparation): String {
        val kind = when (preparation.kind) {
            Preparation.Kind.CRUSHED -> "Crushed"
            Preparation.Kind.DRIED -> "Dried"
        }
        val material = preparation.material.name
            .lowercase(Locale.ROOT)
            .replace('_', ' ')
            .replaceFirstChar { it.uppercase() }
        return "$kind $material"
    }

    /**
     * Load result: accepted preparations, list of errors, list of warnings.
     */
    data class LoadResult(
        val preparations: Map<String, Preparation>,
        val errors: List<String>,
        val warnings: List<String>
    )

    companion object {
        /** The key the prepared item carries its tag under. */
        const val TAG_KEY = "artisanbrewing:preparation"

        /** The shape a tag may take, so it can become part of a recipe key. */
        private val TAG_PATTERN = Regex("[a-z0-9_-]+")
    }
}

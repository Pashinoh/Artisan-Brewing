package com.server.brewing.config

import java.util.Locale
import org.bukkit.Color
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.MemoryConfiguration

/**
 * Loads and validates `recipes.yml`.
 *
 * Problematic presets do not crash the server: invalid recipes are skipped,
 * valid recipes load, and each error is returned for logging.
 */
class RecipeRegistry {

    private val recipes = LinkedHashMap<String, Recipe>()

    /**
     * Every ingredient key declared in at least one loaded recipe.
     *
     * Keys outside this pool are foreign to the brewing machine: they are
     * rejected without being consumed and without ruining a running session.
     */
    var globalIngredientPool: Set<String> = emptySet()
        private set

    /**
     * Loads recipes from the `recipes` section of `recipes.yml`.
     */
    fun load(root: ConfigurationSection): LoadResult {
        val parsed = LinkedHashMap<String, Recipe>()
        val errors = mutableListOf<String>()

        val entries = root.getMapList("recipes")
        if (entries.isEmpty()) {
            errors.add("recipes.yml does not contain a recipe list.")
        }

        for (entry in entries) {
            val section = MemoryConfiguration().createSection("recipe", entry)
            val id = section.getString("id", "")?.trim()?.lowercase(Locale.ROOT) ?: ""
            if (id.isEmpty()) {
                errors.add("Recipe without an 'id' field was skipped.")
                continue
            }
            if (parsed.containsKey(id)) {
                errors.add("Recipe '$id' skipped: id duplicates an earlier recipe.")
                continue
            }
            try {
                parsed[id] = parseRecipe(id, section)
            } catch (e: InvalidRecipeException) {
                errors.add("Recipe '$id' skipped: ${e.message}")
            }
        }

        val accepted = parsed.values.toMutableList()
        val ambiguous = mutableListOf<Recipe>()
        for (i in accepted.indices) {
            for (j in i + 1 until accepted.size) {
                val a = accepted[i]
                val b = accepted[j]
                if (a.startsWith(b.ingredients) || b.startsWith(a.ingredients)) {
                    ambiguous.add(a)
                    ambiguous.add(b)
                    errors.add(
                        "Recipes '${a.id}' and '${b.id}' skipped: one ingredient list is a prefix " +
                            "of the other (ambiguous recipes)."
                    )
                }
            }
        }
        accepted.removeAll(ambiguous.toSet())

        recipes.clear()
        for (recipe in accepted) {
            recipes[recipe.id] = recipe
        }
        globalIngredientPool = accepted.flatMapTo(LinkedHashSet()) { it.ingredients }
        return LoadResult(recipes.toMap(), errors.toList())
    }

    fun all(): List<Recipe> = recipes.values.toList()

    /**
     * Number of distinct ingredients in the pool of the loaded recipes.
     */
    fun ingredientPoolSize(): Int = globalIngredientPool.size

    fun byId(id: String?): Recipe? {
        if (id == null) {
            return null
        }
        return recipes[id.lowercase(Locale.ROOT)]
    }

    /**
     * Recipes with ingredient lists starting with [collected] and still having
     * remaining ingredients. Used to determine if the next ingredient can still continue the session.
     */
    fun candidatesFor(collected: List<String>): List<Recipe> {
        val candidates = mutableListOf<Recipe>()
        for (recipe in recipes.values) {
            if (recipe.ingredients.size > collected.size && recipe.startsWith(collected)) {
                candidates.add(recipe)
            }
        }
        return candidates
    }

    /**
     * True if the given list is a prefix of at least one recipe's ingredient list.
     *
     * Used to test an off hand item without touching the session: a list that is
     * a prefix of a recipe can still become a brew.
     */
    fun isValidPrefix(candidate: List<String>): Boolean {
        for (recipe in recipes.values) {
            if (recipe.startsWith(candidate)) {
                return true
            }
        }
        return false
    }

    /**
     * Match result for one ingredient against the list of collected ingredients.
     */
    enum class Match {
        /**
         * Material is not an ingredient in any recipe. It cannot open a session
         * and it never ruins one: a foreign item is rejected without being
         * consumed.
         */
        NOT_INGREDIENT,

        /** Material continues the ingredient list, but the recipe is not complete. */
        ACCEPTED,

        /** Material completes the ingredient list and locks the recipe. */
        COMPLETE,

        /** Material is a known ingredient but doesn't match the recipe order. */
        MISMATCH
    }

    /**
     * Match result with the recipe applied if any.
     *
     * @param match  match type
     * @param recipe recipe when [Match.COMPLETE], otherwise null
     */
    data class MatchResult(val match: Match, val recipe: Recipe?)

    /**
     * Determines if [key] can continue the list of collected ingredients.
     *
     * A key that is not an ingredient in any recipe is foreign to the brewing
     * machine and is rejected without being consumed. A key that is a known
     * ingredient but doesn't match the recipe order makes the session ruined.
     *
     * @param collected ingredient keys collected so far
     * @param key       ingredient key of the item that was added
     */
    fun evaluate(collected: List<String>, key: String): MatchResult {
        if (!isIngredient(key)) {
            return MatchResult(Match.NOT_INGREDIENT, null)
        }
        for (recipe in recipes.values) {
            if (recipe.ingredients.size > collected.size
                && recipe.startsWith(collected)
                && recipe.ingredients[collected.size] == key
            ) {
                val next = collected + key
                if (recipe.matchesExactly(next)) {
                    return MatchResult(Match.COMPLETE, recipe)
                }
                return MatchResult(Match.ACCEPTED, recipe)
            }
        }
        return MatchResult(Match.MISMATCH, null)
    }

    /**
     * True if the key is used as an ingredient in at least one recipe.
     */
    fun isIngredient(key: String?): Boolean =
        key != null && globalIngredientPool.contains(key)

    /**
     * Recipe with ingredient lists exactly matching [collected].
     */
    fun exactMatch(collected: List<String>): Recipe? {
        for (recipe in recipes.values) {
            if (recipe.matchesExactly(collected)) {
                return recipe
            }
        }
        return null
    }

    /**
     * Load result: accepted recipes and list of errors.
     */
    data class LoadResult(val recipes: Map<String, Recipe>, val errors: List<String>)

    private class InvalidRecipeException(message: String) : RuntimeException(message) {
        private companion object {
            const val serialVersionUID = 1L
        }
    }

    companion object {
        private fun parseRecipe(id: String, section: ConfigurationSection): Recipe {
            val ingredients = parseIngredients(section)
            val idealTime = section.getInt("ideal_time_seconds", 0)
            if (idealTime <= 0) {
                throw InvalidRecipeException(
                    "ideal time must be greater than zero (ideal_time_seconds=$idealTime)"
                )
            }
            val window = section.getInt("window_seconds", 0)
            if (window < 0) {
                throw InvalidRecipeException(
                    "the ripening window must not be negative (window_seconds=$window)"
                )
            }
            val color = parseColor(section.getString("color_hex", "#FFFFFF") ?: "#FFFFFF")
            val displayName = section.getString("display_name", id) ?: id
            val lore = section.getStringList("lore").toMutableList()
            val effects = parseEffects(section)
            val itemModel = section.getString("item_model", "")?.trim() ?: ""
            val customModelData = section.getInt("custom_model_data", 0)

            return Recipe(
                id,
                displayName,
                ingredients.toList(),
                idealTime,
                window,
                color,
                lore.toList(),
                effects,
                itemModel.ifEmpty { null },
                if (customModelData > 0) customModelData else null
            )
        }

        private fun parseIngredients(section: ConfigurationSection): List<String> {
            val raw = section.getStringList("ingredients")
            if (raw.size < Recipe.MIN_INGREDIENTS || raw.size > Recipe.MAX_INGREDIENTS) {
                throw InvalidRecipeException(
                    "ingredient count must be between ${Recipe.MIN_INGREDIENTS} " +
                        "and ${Recipe.MAX_INGREDIENTS} (found ${raw.size})"
                )
            }
            val ingredients = mutableListOf<String>()
            for (name in raw) {
                val key = IngredientMatcher.normalize(name)
                    ?: throw InvalidRecipeException(
                        "ingredient '$name' is not a known ingredient key"
                    )
                ingredients.add(key)
            }
            return ingredients
        }

        private fun parseEffects(section: ConfigurationSection): List<PotionEffectSpec> {
            val effects = mutableListOf<PotionEffectSpec>()
            for (raw in section.getMapList("effects")) {
                val effect = MemoryConfiguration().createSection("effect", raw)
                val type = effect.getString("type", "")?.trim() ?: ""
                if (type.isEmpty()) {
                    throw InvalidRecipeException("potion effect without a 'type' field")
                }
                effects.add(
                    PotionEffectSpec(
                        type.uppercase(Locale.ROOT),
                        effect.getInt("duration_seconds", 0),
                        effect.getInt("amplifier", 0)
                    )
                )
            }
            return effects
        }

        private fun parseColor(hex: String): Color {
            var value = hex.trim()
            if (value.startsWith("#")) {
                value = value.substring(1)
            }
            if (value.length != 6) {
                throw InvalidRecipeException("color '#RRGGBB' is invalid (color_hex=$hex)")
            }
            try {
                return Color.fromRGB(
                    value.substring(0, 2).toInt(16),
                    value.substring(2, 4).toInt(16),
                    value.substring(4, 6).toInt(16)
                )
            } catch (e: NumberFormatException) {
                throw InvalidRecipeException("color '#RRGGBB' is invalid (color_hex=$hex)")
            }
        }
    }
}

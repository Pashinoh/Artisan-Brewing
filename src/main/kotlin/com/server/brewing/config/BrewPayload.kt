package com.server.brewing.config

import com.server.brewing.engine.QualityTier
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.annotations.SerializedName

/**
 * Versioned payload stored on drink items via a single PDC key.
 *
 * JSON format is used so that adding properties in future updates doesn't change
 * the schema: new properties go in `ext`.
 */
data class BrewPayload(
    @SerializedName("v") val version: Int,
    @SerializedName("recipe_id") val recipeId: String?,
    @SerializedName("quality") val quality: String?,
    @SerializedName("score") val score: Int,
    @SerializedName("brewer_uuid") val brewerUuid: String?,
    @SerializedName("brewer_name") val brewerName: String?,
    @SerializedName("brewed_at_epoch") val brewedAtEpoch: Long,
    @SerializedName("heat_source") val heatSource: String?,
    @SerializedName("ext") val ext: Map<String, Any>?
) {

    companion object {
        /** Supported payload schema version. */
        const val CURRENT_VERSION = 1

        /** PDC key the payload is stored under. */
        const val PAYLOAD_KEY = "brewing:payload"

        /** Extension entry that names the vessel holding the drink. */
        const val EXT_VESSEL_ID = "vessel_id"

        /** Extension entry that counts the sips still present. */
        const val EXT_SIPS_LEFT = "sips_left"

        /** Extension entry that counts the pip slots the drink shows. */
        const val EXT_SIPS_TOTAL = "sips_total"

        /** Extension entry that holds the undivided effect time of the drink. */
        const val EXT_BASE_DURATION_TICKS = "base_duration_ticks"

        /** Extension entry that holds the 1-based batch index of a bottle. */
        const val EXT_BATCH_INDEX = "batch_index"

        /** Extension entry that holds the duration multiplier of a high precision brew. */
        const val EXT_POTENCY_BONUS = "potency_bonus"

        /** Extension entry that marks a vessel that holds clean water. */
        const val EXT_IS_WATER = "is_water"

        /** Extension entry that holds the sampled environment of a brew. */
        const val EXT_ENV = "env"

        /** Extension entry that holds the origin of the water of a drink. */
        const val EXT_WATER_ORIGIN = "water_origin"

        /** The origin of rain water. */
        const val WATER_ORIGIN_RAINWATER = "rainwater"

        private val GSON: Gson = GsonBuilder().serializeNulls().create()

        /**
         * Parse payload. Corrupt payloads or unknown versions are rejected as
         * "no payload", not as a fatal error.
         */
        @JvmStatic
        fun parse(json: String?): BrewPayload? {
            if (json.isNullOrBlank()) {
                return null
            }
            return try {
                val payload = GSON.fromJson(json, BrewPayload::class.java)
                if (payload == null || payload.version != CURRENT_VERSION) {
                    null
                } else {
                    payload
                }
            } catch (e: RuntimeException) {
                null
            }
        }
    }

    fun toJson(): String = GSON.toJson(this)

    /**
     * Quality tier stored on the payload.
     */
    fun qualityTier(): QualityTier? {
        val name = quality ?: return null
        return try {
            QualityTier.valueOf(name)
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    /**
     * The id of the vessel that holds the drink, or null when it is not in one.
     */
    fun vesselId(): String? {
        val value = ext?.get(EXT_VESSEL_ID) as? String ?: return null
        return value.trim().ifEmpty { null }
    }

    /**
     * The sips still present, or null when the payload carries no sip count.
     */
    fun sipsLeft(): Int? = extensionNumber(EXT_SIPS_LEFT)?.toInt()

    /**
     * The number of pip slots the drink shows, or null.
     */
    fun sipsTotal(): Int? = extensionNumber(EXT_SIPS_TOTAL)?.toInt()

    /**
     * The undivided effect time of the drink when every effect lasts the same.
     *
     * The value is null when the payload stores a map instead, because only the
     * drink itself knows which effects a single number belongs to.
     */
    fun baseDurationNumber(): Int? = extensionNumber(EXT_BASE_DURATION_TICKS)?.toInt()

    /**
     * The undivided effect time of every effect of the drink, or null when the
     * payload stores a single number instead.
     */
    fun baseDurationByEffect(): Map<String, Int>? {
        val entries = ext?.get(EXT_BASE_DURATION_TICKS) as? Map<*, *> ?: return null
        val durations = LinkedHashMap<String, Int>()
        for ((key, ticks) in entries) {
            val name = key as? String ?: continue
            val number = ticks as? Number ?: continue
            durations[name] = number.toInt()
        }
        return durations
    }

    /**
     * The duration multiplier of a high precision brew, or null.
     */
    fun potencyBonus(): Double? = extensionNumber(EXT_POTENCY_BONUS)

    /**
     * The 1-based batch index of the bottle, or null.
     */
    fun batchIndex(): Int? = extensionNumber(EXT_BATCH_INDEX)?.toInt()

    /**
     * The sampled environment of the brew, or null when it carries none.
     *
     * The extension object is parsed into untyped values, so the entry arrives
     * as a map of strings to untyped numbers and lists.
     */
    fun environment(): Map<String, Any>? {
        val entries = ext?.get(EXT_ENV) as? Map<*, *> ?: return null
        val environment = LinkedHashMap<String, Any>()
        for ((key, value) in entries) {
            val name = key as? String ?: continue
            environment[name] = value ?: continue
        }
        return environment
    }

    /**
     * The origin of the water of the drink, or null when it carries none.
     */
    fun waterOrigin(): String? {
        val value = ext?.get(EXT_WATER_ORIGIN) as? String ?: return null
        return value.trim().ifEmpty { null }
    }

    /**
     * True when the water of the drink is rain water.
     */
    fun isRainwater(): Boolean = waterOrigin() == WATER_ORIGIN_RAINWATER

    /**
     * True when the vessel holds clean water instead of a brew.
     *
     * The extension object is parsed into untyped values, so the flag arrives
     * as a boolean, as a number or as a word. Anything that is not a clear
     * "yes" means the vessel holds a brew.
     */
    fun isWater(): Boolean = when (val value = ext?.get(EXT_IS_WATER)) {
        is Boolean -> value
        is Number -> value.toInt() != 0
        is String -> {
            val text = value.trim().lowercase()
            text == "true" || text == "1" || text == "yes"
        }
        else -> false
    }

    /**
     * A number of the extension object.
     *
     * The extension object is parsed into untyped values, so a number arrives
     * as a double. A value that is not a number is treated as absent instead
     * of breaking the item that carries it.
     */
    private fun extensionNumber(key: String): Double? = when (val value = ext?.get(key)) {
        is Number -> value.toDouble()
        is String -> value.trim().toDoubleOrNull()
        else -> null
    }
}

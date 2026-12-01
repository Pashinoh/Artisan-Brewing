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
}

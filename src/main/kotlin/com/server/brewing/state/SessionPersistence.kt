package com.server.brewing.state

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.annotations.SerializedName
import java.io.File
import java.io.IOException

/**
 * Reads and writes the active-session file that survives a server restart.
 *
 * The file is consumed on load: it is read and then deleted immediately, so a crash
 * during startup can never restore the same batch twice.
 */
class SessionPersistence(private val directory: File) {

    /**
     * Writes the given sessions to `active-sessions.json`.
     *
     * @return true when the file was written
     */
    fun save(sessions: Collection<BrewContext>): Boolean {
        val records = sessions.mapNotNull { recordOf(it) }
        val document = Document(CURRENT_VERSION, records)
        return try {
            directory.mkdirs()
            file().writeText(GSON.toJson(document), Charsets.UTF_8)
            true
        } catch (e: IOException) {
            false
        }
    }

    /**
     * Reads `active-sessions.json` and deletes it right away.
     *
     * @return the persisted sessions, empty when the file is missing or unreadable
     */
    fun load(): List<PersistedSession> {
        val target = file()
        if (!target.exists()) {
            return emptyList()
        }
        val text = try {
            target.readText(Charsets.UTF_8)
        } catch (e: IOException) {
            return emptyList()
        }
        target.delete()
        val document = try {
            GSON.fromJson(text, Document::class.java)
        } catch (e: RuntimeException) {
            return emptyList()
        }
        if (document == null || document.version != CURRENT_VERSION) {
            return emptyList()
        }
        return document.sessions.orEmpty()
    }

    /** Location of the session file. */
    fun file(): File = File(directory, FILE_NAME)

    private fun recordOf(context: BrewContext): PersistedSession? {
        val sessionState = context.state()
        if (sessionState != BrewState.INFUSING && sessionState != BrewState.BREWING) {
            return null
        }
        return PersistedSession(
            context.world.toString(),
            context.position.x(),
            context.position.y(),
            context.position.z(),
            sessionState.name,
            context.recipe()?.id,
            context.heatSource()?.name,
            context.ingredients().map { it.name },
            context.bottlesHarvested(),
            context.elapsedNanos()
        )
    }

    /**
     * One persisted brewing session.
     */
    data class PersistedSession(
        @SerializedName("world") val world: String?,
        @SerializedName("x") val x: Int?,
        @SerializedName("y") val y: Int?,
        @SerializedName("z") val z: Int?,
        @SerializedName("state") val state: String?,
        @SerializedName("recipe_id") val recipeId: String?,
        @SerializedName("heat_source") val heatSource: String?,
        @SerializedName("ingredients") val ingredients: List<String>?,
        @SerializedName("bottles_harvested") val bottlesHarvested: Int?,
        @SerializedName("elapsed_nanos") val elapsedNanos: Long?
    )

    private data class Document(
        @SerializedName("v") val version: Int?,
        @SerializedName("sessions") val sessions: List<PersistedSession>?
    )

    companion object {
        /** Schema version of the session file. */
        const val CURRENT_VERSION = 1

        /** File name inside the plugin data folder. */
        const val FILE_NAME = "active-sessions.json"

        private val GSON: Gson = GsonBuilder().serializeNulls().create()
    }
}

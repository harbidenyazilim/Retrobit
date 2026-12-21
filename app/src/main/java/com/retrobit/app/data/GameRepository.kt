package com.retrobit.app.data

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.text.Normalizer
import java.util.Locale

class GameRepository(context: Context) {

    private val json = Json { ignoreUnknownKeys = true }

    private data class CatalogData(
        val games: List<CatalogGame>,
        val sourceFields: Map<String, JsonObject>,
        val byId: Map<String, CatalogGame>
    )

    private val appAssets = context.applicationContext.assets

    // Parse games.json once lazily instead of eagerly double-parsing on Application.onCreate main thread.
    private val catalogData: CatalogData by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val catalogText = runCatching {
            appAssets.open("games.json").bufferedReader().use { it.readText() }
        }.getOrDefault("[]")
        val parsed = runCatching { json.parseToJsonElement(catalogText).jsonArray }.getOrNull()
        if (parsed == null) {
            CatalogData(emptyList(), emptyMap(), emptyMap())
        } else {
            val loadedGames = ArrayList<CatalogGame>(parsed.size)
            val fieldsMap = HashMap<String, JsonObject>(parsed.size)
            val idMap = HashMap<String, CatalogGame>(parsed.size)
            for (element in parsed) {
                val obj = element.jsonObject
                val id = obj["id"]?.jsonPrimitive?.contentOrNull
                if (id != null) fieldsMap[id] = obj
                runCatching { json.decodeFromJsonElement(CatalogGame.serializer(), obj) }.getOrNull()?.let { game ->
                    loadedGames += game
                    idMap[game.id] = game
                }
            }
            CatalogData(loadedGames, fieldsMap, idMap)
        }
    }

    val games: List<CatalogGame>
        get() = catalogData.games

    // Keep source fields, not CatalogGame's legacy default action/1/4.5 values, for metadata UI.
    private val sourceFields: Map<String, JsonObject>
        get() = catalogData.sourceFields

    fun explicitMetadata(id: String): GameMetadata? {
        val fields = sourceFields[id] ?: return null
        fun text(name: String) = fields[name]?.jsonPrimitive?.contentOrNull
            ?.trim()?.takeIf { it.isNotBlank() && it.lowercase(Locale.ROOT) !in setOf("unknown", "n/a", "—") }
        return GameMetadata(
            year = text("year")?.toIntOrNull()?.takeIf { it in 1950..2100 },
            genre = text("genre"),
            developer = text("developer"),
            players = text("players")?.takeIf { Regex("[1-9]\\d?(?:[-–][1-9]\\d?)?").matches(it) },
            source = "catalog"
        ).takeIf { it.hasDetails }
    }

    private val byId: Map<String, CatalogGame>
        get() = catalogData.byId

    fun findById(id: String?): CatalogGame? = id?.let { byId[it] }

    // Preserve the original byId iteration order for ambiguous prefixes.
    private val normalizedTitles by lazy { byId.values.map { normalize(it.title) to it } }

    fun matchByTitle(rawTitle: String, consoleId: String? = null): CatalogGame? {
        val wanted = normalize(rawTitle)
        if (wanted.isBlank()) return null
        normalizedTitles.firstOrNull { (title, game) -> title == wanted && (consoleId == null || game.consoleId == consoleId) }?.let { return it.second }
        return normalizedTitles.firstOrNull { (titled, game) ->
            if (consoleId != null && game.consoleId != consoleId) return@firstOrNull false
            if (titled.length < 4) return@firstOrNull false
            val longer = if (wanted.length >= titled.length) wanted else titled
            val shorter = if (wanted.length >= titled.length) titled else wanted
            // "Golden Axe II" must not inherit the first game's title and cover.
            longer.startsWith(shorter) && !SEQUEL_START.containsMatchIn(longer.removePrefix(shorter).trim())
        }?.second
    }

    companion object {
        internal val SEQUEL_START = Regex("^(\\d+|ii|iii|iv|v|vi|vii|viii|ix|x)\\b")

        fun normalize(value: String): String {
            val stripped = value
                .replace(Regex("\\s*[\\(\\[].*?[\\)\\]]"), " ")
                .replace(Regex("\\b(the|a|an)\\b", RegexOption.IGNORE_CASE), " ")
            val ascii = Normalizer.normalize(stripped, Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
            return ascii.lowercase(Locale.ROOT)
                .replace(Regex("[^a-z0-9]+"), " ")
                .trim()
                .replace(Regex("\\s+"), " ")
        }
    }
}

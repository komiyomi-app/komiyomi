// Ported from TachiyomiSY source-api/src/main/kotlin/xyz/nulldev/ts/api/http/serializer/FilterSerializer.kt
// and FilterSerializerModels.kt @ c66aa22 (C2). Writes the same JSON as SY (so SY backups restore),
// but without kotlin-reflect, and for both manga `Filter`s and anime `AnimeFilter`s.
package komiyomi.browse

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import logcat.LogPriority
import tachiyomi.core.common.util.system.logcat

object KomiFilterSerializer {
    private const val TYPE = "_type"
    private const val CLASS_MAPPINGS = "_cmaps"
    private const val NAME = "name"
    private const val STATE = "state"
    private const val VALUES = "values"

    private const val STRING = "java.lang.String"
    private const val INT = "java.lang.Integer"
    private const val BOOLEAN = "java.lang.Boolean"

    // ---- Shared JSON building ----

    /** name (+ optional primitive state) mappings, then `_cmaps` and `_type`, in SY's order. */
    private fun JsonObjectBuilder.finish(type: String, name: String, state: Pair<String, String>? = null) {
        put(NAME, name)
        state?.let { put(STATE, it.first) }
        putJsonObject(CLASS_MAPPINGS) {
            put(NAME, STRING)
            state?.let { put(STATE, it.second) }
        }
        put(TYPE, type)
    }

    private fun JsonObjectBuilder.sortState(index: Int?, ascending: Boolean?) {
        if (index == null || ascending == null) {
            put(STATE, JsonNull)
        } else {
            putJsonObject(STATE) {
                put("index", index)
                put("ascending", ascending)
            }
        }
    }

    private fun JsonObject.type() = this[TYPE]?.jsonPrimitive?.content
    private fun JsonObject.stateText() = this[STATE]?.jsonPrimitive?.content
    private fun JsonObject.sortIndex() = (this[STATE] as? JsonObject)?.get("index")?.jsonPrimitive?.int
    private fun JsonObject.sortAscending() = (this[STATE] as? JsonObject)?.get("ascending")?.jsonPrimitive?.boolean

    fun parse(json: String?): JsonArray? = try {
        json?.let { Json.parseToJsonElement(it).jsonArray }
    } catch (e: Exception) {
        logcat(LogPriority.WARN, e) { "Bad saved search filters" }
        null
    }

    // ---- Manga filters ----

    fun serialize(filters: FilterList): String = buildJsonArray {
        filters.forEach { add(serialize(it)) }
    }.toString()

    private fun serialize(filter: Filter<*>): JsonElement = buildJsonObject {
        when (filter) {
            is Filter.Header -> finish("HEADER", filter.name)
            is Filter.Separator -> finish("SEPARATOR", filter.name)
            is Filter.Select<*> -> {
                putJsonArray(VALUES) { filter.values.forEach { add(it.toString()) } }
                finish("SELECT", filter.name, filter.state.toString() to INT)
            }
            is Filter.Text -> finish("TEXT", filter.name, filter.state to STRING)
            is Filter.CheckBox -> finish("CHECKBOX", filter.name, filter.state.toString() to BOOLEAN)
            is Filter.TriState -> finish("TRISTATE", filter.name, filter.state.toString() to INT)
            is Filter.Group<*> -> {
                putJsonArray(STATE) {
                    filter.state.forEach { add(if (it is Filter<*>) serialize(it) else JsonNull) }
                }
                finish("GROUP", filter.name)
            }
            is Filter.Sort -> {
                putJsonArray(VALUES) { filter.values.forEach { add(it) } }
                sortState(filter.state?.index, filter.state?.ascending)
                finish("SORT", filter.name)
            }
        }
    }

    /** Copies the saved state in [json] into a fresh [filters] list from the source. */
    fun deserialize(filters: FilterList, json: JsonArray) {
        filters.zip(json).forEach { (filter, element) ->
            (element as? JsonObject)?.let { deserialize(filter, it) }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun deserialize(filter: Filter<*>, json: JsonObject) {
        try {
            when (filter) {
                is Filter.Select<*> -> if (json.type() ==
                    "SELECT"
                ) {
                    json.stateText()?.toIntOrNull()?.let { filter.state = it }
                }
                is Filter.Text -> if (json.type() == "TEXT") json.stateText()?.let { filter.state = it }
                is Filter.CheckBox -> if (json.type() ==
                    "CHECKBOX"
                ) {
                    json.stateText()?.toBooleanStrictOrNull()?.let { filter.state = it }
                }
                is Filter.TriState -> if (json.type() ==
                    "TRISTATE"
                ) {
                    json.stateText()?.toIntOrNull()?.let { filter.state = it }
                }
                is Filter.Group<*> -> if (json.type() == "GROUP") {
                    json[STATE]?.jsonArray?.forEachIndexed { index, element ->
                        val child = filter.state.getOrNull(index) as? Filter<*>
                        if (child != null && element is JsonObject) deserialize(child, element)
                    }
                }
                is Filter.Sort -> if (json.type() == "SORT") {
                    val index = json.sortIndex()
                    val ascending = json.sortAscending()
                    filter.state =
                        if (index != null && ascending != null) Filter.Sort.Selection(index, ascending) else null
                }
                else -> Unit
            }
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Could not restore filter ${filter.name}" }
        }
    }

    // ---- Anime filters (same JSON) ----

    fun serialize(filters: AnimeFilterList): String = buildJsonArray {
        filters.forEach { add(serialize(it)) }
    }.toString()

    private fun serialize(filter: AnimeFilter<*>): JsonElement = buildJsonObject {
        when (filter) {
            is AnimeFilter.Header -> finish("HEADER", filter.name)
            is AnimeFilter.Separator -> finish("SEPARATOR", filter.name)
            is AnimeFilter.Select<*> -> {
                putJsonArray(VALUES) { filter.values.forEach { add(it.toString()) } }
                finish("SELECT", filter.name, filter.state.toString() to INT)
            }
            is AnimeFilter.Text -> finish("TEXT", filter.name, filter.state to STRING)
            is AnimeFilter.CheckBox -> finish("CHECKBOX", filter.name, filter.state.toString() to BOOLEAN)
            is AnimeFilter.TriState -> finish("TRISTATE", filter.name, filter.state.toString() to INT)
            is AnimeFilter.Group<*> -> {
                putJsonArray(STATE) {
                    filter.state.forEach { add(if (it is AnimeFilter<*>) serialize(it) else JsonNull) }
                }
                finish("GROUP", filter.name)
            }
            is AnimeFilter.Sort -> {
                putJsonArray(VALUES) { filter.values.forEach { add(it) } }
                sortState(filter.state?.index, filter.state?.ascending)
                finish("SORT", filter.name)
            }
        }
    }

    fun deserialize(filters: AnimeFilterList, json: JsonArray) {
        filters.zip(json).forEach { (filter, element) ->
            (element as? JsonObject)?.let { deserialize(filter, it) }
        }
    }

    private fun deserialize(filter: AnimeFilter<*>, json: JsonObject) {
        try {
            when (filter) {
                is AnimeFilter.Select<*> -> if (json.type() ==
                    "SELECT"
                ) {
                    json.stateText()?.toIntOrNull()?.let { filter.state = it }
                }
                is AnimeFilter.Text -> if (json.type() == "TEXT") json.stateText()?.let { filter.state = it }
                is AnimeFilter.CheckBox -> if (json.type() ==
                    "CHECKBOX"
                ) {
                    json.stateText()?.toBooleanStrictOrNull()?.let { filter.state = it }
                }
                is AnimeFilter.TriState -> if (json.type() ==
                    "TRISTATE"
                ) {
                    json.stateText()?.toIntOrNull()?.let { filter.state = it }
                }
                is AnimeFilter.Group<*> -> if (json.type() == "GROUP") {
                    json[STATE]?.jsonArray?.forEachIndexed { index, element ->
                        val child = filter.state.getOrNull(index) as? AnimeFilter<*>
                        if (child != null && element is JsonObject) deserialize(child, element)
                    }
                }
                is AnimeFilter.Sort -> if (json.type() == "SORT") {
                    val index = json.sortIndex()
                    val ascending = json.sortAscending()
                    filter.state =
                        if (index != null && ascending != null) AnimeFilter.Sort.Selection(index, ascending) else null
                }
                else -> Unit
            }
        } catch (e: Exception) {
            logcat(LogPriority.WARN, e) { "Could not restore filter ${filter.name}" }
        }
    }
}

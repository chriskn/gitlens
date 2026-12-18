package com.github.chriskn.gitlens.export.table

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/** Version of the output contract, written into every JSON file and the summary (PLAN-PRD §2.1). */
const val SCHEMA_VERSION = 1

/**
 * CSV as the contract wants it: UTF-8 without BOM, comma, dot as decimal separator, `\n`, rows sorted by the join key.
 */
object CsvWriter {

    fun <R> render(table: TableDef<R>, rows: List<R>): String {
        val sb = StringBuilder()
        sb.append(table.header.joinToString(",") { quote(it) }).append('\n')
        for (row in rows.sortedWith(table.order)) {
            sb.append(table.columns.joinToString(",") { quote(MetricText.cell(it.value(row))) }).append('\n')
        }
        return sb.toString()
    }

    @Suppress("UNCHECKED_CAST")
    fun writeAny(dir: Path, table: TableDef<*>, rows: List<*>): Path = write(
        dir,
        table as TableDef<Any?>,
        rows as List<Any?>
    )

    fun <R> write(dir: Path, table: TableDef<R>, rows: List<R>): Path {
        val file = dir.resolve(table.fileBase + ".csv")
        Files.writeString(file, render(table, rows), StandardCharsets.UTF_8)
        return file
    }

    /** A field in double quotes, with inner quotes doubled, when it holds a comma, a quote or a line break. */
    fun quote(text: String): String =
        if (text.any { it in CSV_SPECIAL }) "\"" + text.replace("\"", "\"\"") + "\"" else text
}

private const val CSV_SPECIAL = ",\"\n\r"

/** JSON with the same columns, the same order and the same rounding as the CSV. */
object JsonTableWriter {

    private val json = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    fun <R> render(table: TableDef<R>, rows: List<R>): String {
        val doc = JsonObject(
            linkedMapOf(
                "schema_version" to JsonPrimitive(SCHEMA_VERSION),
                "table" to JsonPrimitive(table.fileBase.removePrefix("gitlens_")),
                "columns" to JsonArray(
                    table.columns.map {
                        JsonObject(
                            linkedMapOf(
                                "name" to JsonPrimitive(it.name),
                                "type" to JsonPrimitive(it.type.name.lowercase())
                            )
                        )
                    }
                ),
                "rows" to JsonArray(
                    rows.sortedWith(table.order).map { row ->
                        JsonObject(
                            table.columns.associateTo(linkedMapOf<String, JsonElement>()) {
                                it.name to element(it.value(row))
                            }
                        )
                    }
                ),
            )
        )
        return json.encodeToString(JsonElement.serializer(), doc) + "\n"
    }

    @Suppress("UNCHECKED_CAST")
    fun writeAny(dir: Path, table: TableDef<*>, rows: List<*>): Path = write(
        dir,
        table as TableDef<Any?>,
        rows as List<Any?>
    )

    fun <R> write(dir: Path, table: TableDef<R>, rows: List<R>): Path {
        val file = dir.resolve(table.fileBase + ".json")
        Files.writeString(file, render(table, rows), StandardCharsets.UTF_8)
        return file
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun element(value: Any?): JsonElement = when (value) {
        null -> JsonNull
        is Double -> MetricText.jsonDecimal(value)
        is Float -> MetricText.jsonDecimal(value.toDouble())
        is Int -> JsonPrimitive(value)
        is Long -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        is Boolean -> JsonPrimitive(value)
        is Enum<*> -> JsonPrimitive(value.name)
        else -> JsonPrimitive(value.toString())
    }
}

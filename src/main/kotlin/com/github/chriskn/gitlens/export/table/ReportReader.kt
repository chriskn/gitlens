package com.github.chriskn.gitlens.export.table

import com.github.chriskn.gitlens.model.Metric
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/**
 * A report directory cannot be read: missing summary, a file that is not valid JSON, or a file of another schema
 * version.
 */
class ReportException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

/**
 * The result of an earlier run, read back from its directory: `gitlens_summary.json` and every `gitlens_<table>.json`.
 * `check`, `diff` and `offboard` work on this and need no repository (PLAN-PRD, D4). A table is addressed by its name
 * without the `gitlens_` prefix, for example `classes` or `insight_truck_factor`; a table that the run did not write is
 * null.
 */
class Report(val dir: Path, val summary: JsonObject, private val tables: Map<String, List<JsonObject>>) {

    fun summaryValue(metric: Metric): String? = summaryValue(metric.key)

    fun table(name: String): List<JsonObject>? = tables[name]

    /** The text of a path in the summary such as `config.insights.truckFactor.coverage`, or null. */
    fun summaryValue(path: String): String? {
        var node: kotlinx.serialization.json.JsonElement = summary
        for (part in path.split('.')) node = (node as? JsonObject)?.get(part) ?: return null
        return (node as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** [dir] is the output directory of a run; its tables and the summary are read from `json/`. */
        fun load(dir: Path): Report {
            val jsonDir = jsonDirOf(dir)
            val summary = readSummary(jsonDir)
            val tables = readTables(jsonDir)
            if (tables.isEmpty()) {
                throw ReportException(
                    "$jsonDir has a summary but no gitlens_<table>.json; write the report with -f json (the default " +
                        "csv,json) so that check, diff and offboard can read it."
                )
            }
            return Report(dir, summary, tables)
        }

        private fun jsonDirOf(dir: Path): Path {
            if (!Files.isDirectory(dir)) throw ReportException("The report directory $dir does not exist.")
            val jsonDir = dir.resolve("json")
            if (!Files.isDirectory(jsonDir) && Files.isRegularFile(dir.resolve(SummaryWriter.FILE_NAME))) {
                throw ReportException(
                    "$dir holds a report of gitlens 0.3.x (the files are not in json/); run gitlens again."
                )
            }
            return jsonDir
        }

        private fun summaryFileOf(dir: Path): Path {
            val summaryFile = dir.resolve(SummaryWriter.FILE_NAME)
            if (!Files.isRegularFile(summaryFile)) {
                throw ReportException("$dir has no ${SummaryWriter.FILE_NAME}; it is not a gitlens report.")
            }
            return summaryFile
        }

        private fun readSummary(dir: Path): JsonObject {
            val summaryFile = summaryFileOf(dir)
            val summary = parseObject(summaryFile)
            val version = summary[Metric.SCHEMA_VERSION.key]?.asIntOrNull()
            if (version != SCHEMA_VERSION) {
                throw ReportException(
                    "$summaryFile has schemaVersion $version; this gitlens reads version $SCHEMA_VERSION. " +
                        "Run gitlens again to write a report of this version."
                )
            }
            return summary
        }

        private fun readTables(dir: Path): Map<String, List<JsonObject>> {
            val tables = HashMap<String, List<JsonObject>>()
            Files.list(dir).use { files ->
                files.filter {
                    val n = it.fileName.toString()
                    n.startsWith("gitlens_") && n.endsWith(".json") && n != SummaryWriter.FILE_NAME
                }
                    .forEach { file ->
                        val doc = parseObject(file)
                        val rows = doc["rows"] as? JsonArray ?: throw ReportException("$file has no rows array.")
                        val tableName = file.fileName.toString().removePrefix("gitlens_").removeSuffix(".json")
                        tables[tableName] = rows.map {
                            it as? JsonObject ?: throw ReportException("$file has a row that is not a JSON object.")
                        }
                    }
            }
            return tables
        }

        private fun parseObject(file: Path): JsonObject =
            parse(file) as? JsonObject ?: throw ReportException("$file is not a JSON object.")

        private fun parse(file: Path) = try {
            json.parseToJsonElement(Files.readString(file, Charsets.UTF_8))
        } catch (e: IOException) {
            throw ReportException("Cannot read $file: ${e.message}", e)
        } catch (e: kotlinx.serialization.SerializationException) {
            throw ReportException("$file is not valid JSON: ${e.message?.take(SHOWN_ERROR_LENGTH)}", e)
        }

        private fun kotlinx.serialization.json.JsonElement.asIntOrNull(): Int? =
            (this as? JsonPrimitive)?.intOrNull
    }
}

/** Typed access to a row of a table; null for an empty cell. */
fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
fun JsonObject.int(key: String): Int? = (get(key) as? JsonPrimitive)?.intOrNull
fun JsonObject.number(key: String): Double? = (get(key) as? JsonPrimitive)?.doubleOrNull
fun JsonObject.flag(key: String): Boolean = (get(key) as? JsonPrimitive)?.booleanOrNull ?: false
fun JsonObject.text(metric: Metric): String? = text(metric.key)
fun JsonObject.int(metric: Metric): Int? = int(metric.key)
fun JsonObject.number(metric: Metric): Double? = number(metric.key)
fun JsonObject.flag(metric: Metric): Boolean = flag(metric.key)

private const val SHOWN_ERROR_LENGTH = 120

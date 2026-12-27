package com.github.chriskn.gitlens.export.report

import com.github.chriskn.gitlens.export.table.JsonTableWriter
import com.github.chriskn.gitlens.export.table.SummaryWriter
import com.github.chriskn.gitlens.export.table.TableData
import com.github.chriskn.gitlens.export.table.TableDef
import com.github.chriskn.gitlens.export.table.Tables
import com.github.chriskn.gitlens.model.CheckOutcome
import com.github.chriskn.gitlens.model.ReportContext
import com.github.chriskn.gitlens.model.Summary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.nio.file.Path

/**
 * The data of the report, one script per file in `data/`: every table with its columns once and its rows as lists, in
 * the order and with the values of the JSON files, a table that did not run with `available` false, the summary and
 * the checks. The trace has its own writer.
 */
object ReportDataWriter {

    /** The ways between issue key, commit and class are in the report as positions, see [TraceWriter]. */
    private val AS_TRACE = setOf(Tables.featureClasses, Tables.featureCommits, Tables.commitClasses)
    private val TABLES: List<TableDef<*>> = Tables.all.filter { it !in AS_TRACE }

    /** The names of all data files, whatever ran. */
    val names: List<String> = TABLES.map(::nameOf) + listOf("summary", "checks", TraceWriter.NAME)

    fun write(dir: Path, summary: Summary, tables: List<TableData<*>>, context: ReportContext): List<Path> {
        val ran = tables.associateBy { it.table }
        val files = LinkedHashMap<String, JsonElement>()
        for (table in TABLES) files[nameOf(table)] = ran[table]?.let(::content) ?: missing(table)
        files["summary"] = summary(summary, context)
        files["checks"] = checks(context.checks)
        return files.map { (name, content) -> ScriptFile.write(dir, name, content) }
    }

    private fun nameOf(table: TableDef<*>): String = table.fileBase.removePrefix("gitlens_")

    private fun <R> content(data: TableData<R>): JsonObject = table(
        data.table,
        data.rows.sortedWith(data.table.order).map { row ->
            JsonArray(data.table.columns.map { JsonTableWriter.element(it.value(row)) })
        },
        available = true
    )

    private fun missing(table: TableDef<*>): JsonObject = table(table, emptyList(), available = false)

    private fun table(table: TableDef<*>, rows: List<JsonElement>, available: Boolean) = ScriptFile.document(
        "available" to JsonPrimitive(available),
        "columns" to JsonArray(table.columns.map { JsonPrimitive(it.key) }),
        "rows" to JsonArray(rows)
    )

    private fun summary(summary: Summary, context: ReportContext) = ScriptFile.document(
        "repository" to JsonPrimitive(context.repository),
        "rootPackage" to JsonPrimitive(context.rootPackage),
        "summary" to Json.parseToJsonElement(SummaryWriter.render(summary))
    )

    private fun checks(outcomes: List<CheckOutcome>) = ScriptFile.document(
        "checks" to JsonArray(
            outcomes.map {
                JsonObject(
                    linkedMapOf(
                        "rule" to JsonPrimitive(it.rule.id),
                        "result" to JsonPrimitive(it.result.name),
                        "value" to JsonTableWriter.element(it.value),
                        "limit" to JsonTableWriter.element(it.limit),
                    )
                )
            }
        )
    )
}

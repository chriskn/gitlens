package com.github.chriskn.gitlens.export.report

import com.github.chriskn.gitlens.export.table.Tables
import com.github.chriskn.gitlens.model.InsightResults
import com.github.chriskn.gitlens.model.KeySource
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import java.nio.file.Path

/** The traces of the report: positions in the tables instead of keys, which is a tenth of the size. */
object TraceWriter {

    const val NAME = "trace"

    /**
     * The trace from issue key to commit to class, by the positions of the three in their files, and for every issue
     * key the position of the setting that gives its address, or -1.
     */
    fun write(dir: Path, classes: List<String>, insights: InsightResults, links: Map<String, Int>): Path {
        val work = insights.work
        val commit = positions(work.commitMessages.orEmpty().sortedWith(Tables.commitMessages.order)) { it.commitSha }
        val item = positions(work.features.orEmpty().sortedWith(Tables.features.order)) { it.issueKey }
        val path = positions(classes) { it }
        val itemCommits = List(item.size) { ArrayList<JsonElement>() }
        for (row in work.featureCommits.orEmpty().sortedWith(Tables.featureCommits.order)) {
            val at = commit[row.commitSha] ?: continue
            // a commit that has the key from its merge is stored as -position - 1
            val value = if (row.source == KeySource.MERGE) -at - 1 else at
            itemCommits[item.getValue(row.issueKey)].add(JsonPrimitive(value))
        }
        val commitClasses = List(commit.size) { ArrayList<JsonElement>() }
        for (row in work.commitClasses.orEmpty().sortedWith(Tables.commitClasses.order)) {
            commit[row.commitSha]?.let { commitClasses[it].add(JsonPrimitive(path.getValue(row.repoPath))) }
        }
        return ScriptFile.write(
            dir,
            NAME,
            ScriptFile.document(
                "itemCommits" to lists(itemCommits),
                "commitClasses" to lists(commitClasses),
                "itemLinks" to JsonArray(item.keys.map { JsonPrimitive(links[it] ?: -1) })
            )
        )
    }

    private fun <T> positions(rows: List<T>, key: (T) -> String): Map<String, Int> =
        rows.withIndex().associate { (i, row) -> key(row) to i }

    private fun lists(values: List<List<JsonElement>>) = JsonArray(values.map { JsonArray(it) })
}

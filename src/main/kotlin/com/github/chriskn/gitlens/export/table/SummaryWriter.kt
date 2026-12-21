package com.github.chriskn.gitlens.export.table

import com.github.chriskn.gitlens.model.Metric
import com.github.chriskn.gitlens.model.Summary
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit

object SummaryWriter {

    const val FILE_NAME = "gitlens_summary.json"

    private val json =
        Json {
            prettyPrint = true
            prettyPrintIndent = "  "
            explicitNulls = true
            encodeDefaults = true
        }

    @OptIn(ExperimentalSerializationApi::class)
    fun render(summary: Summary): String {
        // The ratio keeps three decimals like every other metric; the generic encoder would print 0.5 as 0.5.
        val tree = json.encodeToJsonElement(Summary.serializer(), summary).jsonObject.toMutableMap()
        val ratioKey = Metric.COMMITS_WITH_ISSUE_KEY_RATIO.key
        summary.commitsWithIssueKeyRatio?.let { tree[ratioKey] = MetricText.jsonDecimal(it) }
        return json.encodeToString(JsonElement.serializer(), JsonObject(tree)) + "\n"
    }

    fun write(dir: Path, summary: Summary): Path {
        val file = dir.resolve(FILE_NAME)
        Files.writeString(file, render(summary), StandardCharsets.UTF_8)
        return file
    }

    /** ISO-8601 in UTC with whole seconds, from an injectable clock so golden tests stay stable. */
    fun timestamp(clock: Clock): String = Instant.now(clock).truncatedTo(ChronoUnit.SECONDS).toString()
}

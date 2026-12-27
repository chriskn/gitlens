package com.github.chriskn.gitlens.cli

import com.github.chriskn.gitlens.export.table.JsonTableWriter
import com.github.chriskn.gitlens.export.table.Report
import com.github.chriskn.gitlens.export.table.SummaryWriter
import com.github.chriskn.gitlens.export.table.Tables
import com.github.chriskn.gitlens.fixtures.Summaries
import com.github.chriskn.gitlens.model.OwnershipRow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/**
 * `offboard` against the cases that the simulation on the page Ownership is tested against too
 * (`report-ui/test/offboard.test.ts`): both must give the same numbers.
 */
class OffboardCasesTest {

    @Test
    fun `the command gives the results of the shared cases`(@TempDir tmp: Path) {
        val cases = Json.parseToJsonElement(
            Files.readString(Path.of("src/test/resources/offboard/offboard-cases.json"))
        )
        assertThat(cases.jsonArray).hasSizeGreaterThan(3)
        cases.jsonArray.forEachIndexed { i, case -> check(case.jsonObject, tmp.resolve("$i")) }
    }

    private fun texts(value: JsonElement) = value.jsonArray.map { it.jsonPrimitive.content }

    private fun check(case: JsonObject, dir: Path) {
        val name = case.getValue("name").jsonPrimitive.content
        val rows = case.getValue("files").jsonObject.map { (path, authors) ->
            val names = texts(authors)
            OwnershipRow(path, "p", path, names[0], 4.0, names.size, names.joinToString(";"), false, false, null, null)
        }
        val coverage = JsonObject(mapOf("coverage" to JsonPrimitive(case.getValue("coverage").jsonPrimitive.double)))
        val config = JsonObject(mapOf("insights" to JsonObject(mapOf("truckFactor" to coverage))))
        val json = Files.createDirectories(dir.resolve("json"))
        JsonTableWriter.write(json, Tables.ownershipDoa, rows)
        JsonTableWriter.write(json, Tables.classes, emptyList())
        SummaryWriter.write(json, Summaries.summary("sha", "2026-01-01").copy(config = config))

        val result = Offboarding.simulate(Report.load(dir), texts(case.getValue("removed")).toSet())

        val orphaned = result.rows.filter { it.orphaned }.map { it.repoPath }
        assertThat(result.rows.map { it.repoPath }).describedAs(name).isEqualTo(texts(case.getValue("affected")))
        assertThat(orphaned).describedAs(name).isEqualTo(texts(case.getValue("orphaned")))
        assertThat(listOf(result.truckFactorBefore, result.truckFactorAfter)).describedAs(name)
            .containsExactly(case.getValue("before").jsonPrimitive.int, case.getValue("after").jsonPrimitive.int)
    }
}

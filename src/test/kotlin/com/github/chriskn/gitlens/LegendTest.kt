package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.export.table.Tables
import com.github.chriskn.gitlens.fixtures.TestRepo
import com.github.chriskn.gitlens.model.Metric
import com.github.chriskn.gitlens.model.MetricLevel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** D40: the legend is always written and says what every column of the run's tables and every summary field means. */
class LegendTest {

    private val clock = Clock.fixed(Instant.parse("2026-11-26T12:00:00Z"), ZoneOffset.UTC)

    private fun run(vararg args: String): Int {
        val oldOut = System.out
        val oldErr = System.err
        System.setOut(PrintStream(ByteArrayOutputStream(), true, Charsets.UTF_8))
        System.setErr(PrintStream(ByteArrayOutputStream(), true, Charsets.UTF_8))
        try {
            return runCli(GitlensCommand(clock), args.toList())
        } finally {
            System.setOut(oldOut)
            System.setErr(oldErr)
        }
    }

    private fun legendRows(out: Path): List<Map<String, String>> {
        val doc = Json.parseToJsonElement(Files.readString(out.resolve("json/gitlens_metrics_legend.json"))).jsonObject
        return doc.getValue("rows").jsonArray.map { row -> row.jsonObject.mapValues { it.value.jsonPrimitive.content } }
    }

    @Test
    fun `the legend has one line for every column of the written tables and every summary field`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--insights", "none")).isEqualTo(0)
        val written =
            listOf(
                Tables.classes,
                Tables.packages,
                Tables.changeCouplingClasses,
                Tables.changeCouplingPackages,
                Tables.legend
            )
        val summaryFields = Metric.entries.count { it.level == MetricLevel.SUMMARY }

        val rows = legendRows(out)

        assertThat(rows).hasSize(written.sumOf { it.columns.size } + summaryFields)
        assertThat(rows.map { it.getValue("table") }.distinct())
            .containsExactly(
                "classes",
                "packages",
                "change_coupling_classes",
                "change_coupling_packages",
                "metrics_legend",
                "summary"
            )
    }

    @Test
    fun `every line carries the description of the registry entry of its own column`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--insights", "none")).isEqualTo(0)
        val byColumn = Tables.classes.columns.associate { it.name to it.metric }

        val classLines = legendRows(out).filter { it.getValue("table") == "classes" }

        assertThat(classLines.map { it.getValue("column") }).isEqualTo(Tables.classes.header)
        for (line in classLines) {
            val metric = byColumn.getValue(line.getValue("column"))
            assertThat(line.getValue("description")).isEqualTo(metric.description)
            assertThat(line.getValue("type")).isEqualTo(metric.type.name.lowercase())
            assertThat(line.getValue("unit")).isEqualTo(metric.unit.name.lowercase())
        }
    }

    @Test
    fun `a table that did not run has no lines and the csv has the same lines as the json`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--insights", "churn_size")).isEqualTo(0)

        val tables = legendRows(out).map { it.getValue("table") }.toSet()
        val csvLines = Files.readAllLines(out.resolve("csv/gitlens_metrics_legend.csv"))

        assertThat(tables).contains("insight_churn_size").doesNotContain("insight_ownership_doa", "insight_commit_risk")
        assertThat(csvLines.first()).isEqualTo("table,column,type,unit,description")
        assertThat(csvLines.size - 1).isEqualTo(legendRows(out).size)
    }

    @Test
    fun `the legend is part of the xlsx workbook and the html report`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(
            run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "xlsx,html", "--insights", "none")
        ).isEqualTo(0)

        assertThat(
            Files.readString(out.resolve("html/index.html"))
        ).contains("metrics_legend").contains(Metric.COMMIT_COUNT_TOTAL.description)
        assertThat(Files.size(out.resolve("gitlens_report.xlsx"))).isGreaterThan(0)
        java.util.zip.ZipFile(out.resolve("gitlens_report.xlsx").toFile()).use { zip ->
            val workbook = String(zip.getInputStream(zip.getEntry("xl/workbook.xml")).readBytes(), Charsets.UTF_8)
            assertThat(workbook).contains("metrics_legend")
        }
    }
}

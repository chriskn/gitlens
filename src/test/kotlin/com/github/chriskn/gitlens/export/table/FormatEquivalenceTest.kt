package com.github.chriskn.gitlens.export.table

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import com.github.chriskn.gitlens.model.ChurnSizeRow
import com.github.chriskn.gitlens.model.ClassRow
import com.github.chriskn.gitlens.model.ColumnType
import com.github.chriskn.gitlens.model.CouplingRow
import com.github.chriskn.gitlens.model.CouplingType
import com.github.chriskn.gitlens.model.FilteredByReason
import com.github.chriskn.gitlens.model.Metric
import com.github.chriskn.gitlens.model.PackageRow
import com.github.chriskn.gitlens.model.Summary
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/** CSV, JSON, Excel and HTML must show the same values, because all four read the same column definitions. */
class FormatEquivalenceTest {

    private val classes = listOf(
        ClassRow(
            "a.B",
            "a",
            "src/a/B.java",
            3,
            10,
            2,
            12,
            1,
            1.0 / 3,
            64,
            5,
            2,
            "Ann <ann@x.test>",
            0.6666666,
            1,
            1.0,
            0.4444,
            30
        ),
        ClassRow(
            "a.\"Odd, name\" & " +
                "<co>",
            "a", "src/a/Odd,Name.java", 0, 0, 0, 0, 0, null, null, null, 0, null, null, null, null, null, 0
        ),
    )
    private val packages = listOf(
        PackageRow("a", 2, 3, 12, 1, 2, 1, 1, 30, 4, 1.0 / 3),
        PackageRow("(default)", 1, 0, 0, 0, 0, null, 0, 0, null, null)
    )
    private val coupling = listOf(CouplingRow("a.B", "b.C", 4, 5, 6, 4 / 5.5, 4.0 / 7, CouplingType.CROSS_PACKAGE))

    private val summary = Summary(
        1, "0.2.0", "0123456789abcdef", "main", "2026-11-27T10:00:00Z", null, "2026-11-26", 10, 2,
        FilteredByReason(1, 1),
        0, 3, 1, 0.5, 2,
        4, 3, 5, 1, 7, 2, 3, 2, 3, 1, 9, null,
        listOf("churn_size"), "pseudonymize", "salt1", "hash", JsonObject(emptyMap()),
    )

    /** An insight table: a decimal that needs rounding, a boolean, a rank and empty cells. */
    private val churn = listOf(
        ChurnSizeRow("a.B", "a", 120, 3, 5, 2.0 / 3.0, true, 12.34567, 1, 0.1234, 0.5),
        ChurnSizeRow("a.C", "a", 10, 0, null, null, false, 0.0, 2),
    )

    private val tables: List<TableData<*>> = listOf(
        TableData(Tables.classes, classes),
        TableData(Tables.packages, packages),
        TableData(Tables.changeCouplingClasses, coupling),
        TableData(Tables.changeCouplingPackages, emptyList()),
        TableData(Tables.churnSize, churn),
    )

    /** RFC 4180 reader for the test. */
    private fun parseCsv(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                quoted && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> {
                    cell.append('"')
                    i++
                }
                quoted && c == '"' -> quoted = false
                quoted -> cell.append(c)
                c == '"' -> quoted = true
                c == ',' -> {
                    row.add(cell.toString())
                    cell.setLength(0)
                }
                c == '\n' -> {
                    row.add(cell.toString())
                    cell.setLength(0)
                    rows.add(row)
                    row = ArrayList()
                }
                else -> cell.append(c)
            }
            i++
        }
        return rows
    }

    private fun unescape(s: String) = s.replace(
        "&lt;",
        "<"
    ).replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")

    /** The cells of the HTML table with this id, row by row, header included. */
    private fun htmlRows(html: String, id: String): List<List<String>> {
        val body = Regex(
            "<table[^>]*id=\"$id\"[^>]*>(.*?)</table>",
            RegexOption.DOT_MATCHES_ALL
        ).find(html)!!.groupValues[1]
        return Regex("<tr>(.*?)</tr>", RegexOption.DOT_MATCHES_ALL).findAll(body).map { tr ->
            Regex(
                "<t[dh][^>]*>(.*?)</t[dh]>",
                RegexOption.DOT_MATCHES_ALL
            ).findAll(tr.groupValues[1]).map { unescape(it.groupValues[1]) }.toList()
        }.toList()
    }

    @Test
    fun `all four formats carry the same cells`(@TempDir dir: Path) {
        val excel = ExcelWriter.write(dir, summary, tables)
        val html = HtmlReportWriter.render(summary, tables)
        XSSFWorkbook(Files.newInputStream(excel)).use { wb ->
            for (data in tables) assertSameCells(wb, html, data)
            assertThat(wb.getSheetAt(0).sheetName).isEqualTo("summary")
        }
    }

    private fun <R> assertSameCells(wb: XSSFWorkbook, html: String, data: TableData<R>) {
        val def = data.table
        val rows = data.rows
        val csv = parseCsv(CsvWriter.render(def, rows))
        val name = def.fileBase.removePrefix("gitlens_")
        assertThat(csv[0]).describedAs(name).isEqualTo(def.header)

        // JSON: text of every value, empty for null
        val json = Json.parseToJsonElement(JsonTableWriter.render(def, rows)).jsonObject["rows"]!!.jsonArray
        assertThat(json).describedAs(name).hasSize(csv.size - 1)
        json.forEachIndexed { r, obj ->
            def.columns.forEachIndexed { c, col ->
                val v = obj.jsonObject[col.key]!!
                val text = if (v is JsonNull) "" else v.jsonPrimitive.content
                assertThat(text).describedAs("json $name row $r ${col.label}").isEqualTo(csv[r + 1][c])
            }
        }

        // Excel: numbers compare equal to the CSV text as numbers, text equal, empty cell for null
        val sheet = wb.getSheet(name)
        assertThat(sheet.physicalNumberOfRows).describedAs(name).isEqualTo(csv.size)
        csv.drop(1).forEachIndexed { r, line ->
            line.forEachIndexed { c, text ->
                val cell = sheet.getRow(r + 1).getCell(c)
                val col = def.columns[c]
                when {
                    text.isEmpty() -> assertThat(
                        cell == null || cell.cellType == CellType.BLANK
                    ).describedAs("excel $name $r ${col.label}").isTrue()
                    col.type == ColumnType.INTEGER || col.type == ColumnType.DECIMAL -> assertThat(
                        cell.numericCellValue
                    ).describedAs("excel $name $r ${col.label}").isEqualTo(text.toDouble())
                    else -> assertThat(
                        cell.stringCellValue
                    ).describedAs("excel $name $r ${col.label}").isEqualTo(text)
                }
            }
        }

        // HTML
        val shown = def.columns.map {
            val numeric = it.type == ColumnType.INTEGER || it.type == ColumnType.DECIMAL
            if (numeric) it.metric.shortLabel ?: it.label else it.label
        }
        assertThat(htmlRows(html, "t-$name")).describedAs("html $name").isEqualTo(listOf(shown) + csv.drop(1))
    }

    @Test
    fun `a header cell carries the description as comment, tooltip and the short label in a number column`(
        @TempDir dir: Path
    ) {
        val file = ExcelWriter.write(dir, summary, tables)
        XSSFWorkbook(Files.newInputStream(file)).use { wb ->
            val header = wb.getSheet("classes").getRow(0)
            assertThat(header.getCell(0).cellComment.string.string).isEqualTo(Metric.CLASS_FQN.description)
            assertThat(header.getCell(1).cellComment.string.string).isEqualTo(Metric.PACKAGE_NAME.description)
        }
        val html = HtmlReportWriter.render(summary, tables)
        assertThat(html).contains("title=\"Class: ${Metric.CLASS_FQN.description}\"")
        assertThat(html).contains(">Churn</th>").contains("title=\"Lines Churned: ")
    }

    @Test
    fun `the limits of the run name the configured values of the insights that ran`() {
        val config = Json.parseToJsonElement(
            "{\"insights\":{\"stableMeanPeriod\":\"90d\",\"churnSize\":{\"halfLife\":\"180d\"}," +
                "\"historyRisk\":{\"refactorAbove\":7.0,\"superviseAbove\":4.0}}}"
        )
        val limits = RunLimits.of(summary.copy(insightsRun = listOf("churn_size"), config = config)).toMap()
        assertThat(limits).containsEntry(Metric.STABLE.label, "A class is stable from a mean gap of 90d")
            .containsEntry(Metric.CHURN_SIZE_SCORE.label, "Half-life of 180d")
            .doesNotContainKeys(Metric.HISTORY_RISK_CLASS.label, Metric.BIG_BANG.label)
    }

    @Test
    fun `html escapes every value and carries no external resource`() {
        val html = HtmlReportWriter.render(summary, tables)
        assertThat(html).doesNotContain("<co>").contains("&lt;co&gt;").startsWith("<!DOCTYPE html>")
        assertThat(html).doesNotContainPattern("(src|href)=\"https?:")
    }

    @Test
    fun `the html overview shows the summary and the row counts`() {
        val html = HtmlReportWriter.render(summary, tables)
        assertThat(html).contains("Commit 0123456789 on main", "classes: 2 rows", "change_coupling_packages: 0 rows")
    }

    @Test
    fun `an empty table still has a header sheet and a header row`(@TempDir dir: Path) {
        val empty: List<TableData<*>> = listOf(TableData(Tables.classes, emptyList<ClassRow>()))
        val file = ExcelWriter.write(dir, summary, empty)
        XSSFWorkbook(Files.newInputStream(file)).use { wb ->
            assertThat(wb.getSheet("classes").getRow(0).physicalNumberOfCells).isEqualTo(18)
        }
        assertThat(HtmlReportWriter.render(summary, empty)).contains("File Path")
    }

    @Test
    fun `a run removes the reports of an earlier run that it does not write`(@TempDir dir: Path, @TempDir tmp: Path) {
        TestRepo.twoCommits(dir)
        val home = tmp.resolve("home")
        val out = tmp.resolve("out")
        CliRun.analyse(home, dir, out, "--blame", "-f", "csv,json,xlsx,html")
        val foreign = listOf("csv/gitlens_notes.csv", "csv/gitlens_offboarding.csv", "gitlens_anon_mapping.csv")
        foreign.forEach { Files.writeString(out.resolve(it), "mine") }

        CliRun.analyse(home, dir, out, "-f", "json")

        assertThat(out.resolve("json/gitlens_insight_ownership_doa.json")).doesNotExist()
        assertThat(out.resolve("csv/gitlens_classes.csv")).doesNotExist()
        assertThat(out.resolve("gitlens_report.xlsx")).doesNotExist()
        assertThat(out.resolve("html/index.html")).doesNotExist()
        foreign.forEach { assertThat(out.resolve(it)).exists() }
        assertThat(CliRun.run("check", "-i", out.toString()).out).contains("SKIP  truck-factor-min")
    }

    @Test
    fun `an index page that is no report stays`(@TempDir dir: Path, @TempDir tmp: Path) {
        TestRepo.twoCommits(dir)
        val page = tmp.resolve("out/html/index.html")
        Files.createDirectories(page.parent)
        Files.writeString(page, "<title>My site</title>")

        CliRun.analyse(tmp.resolve("home"), dir, tmp.resolve("out"), "-f", "csv")

        assertThat(page).exists()
    }

    @Test
    fun `a text too long for a cell is cut in the workbook only`(@TempDir dir: Path, @TempDir tmp: Path) {
        val repo = TestRepo(dir)
        repo.write("p/Foo.java", "package p;\nclass Foo {}\n")
        val message = tmp.resolve("message.txt")
        Files.writeString(message, "release\n\n" + (10000..14000).joinToString("\n") { "PROJ-$it" })
        repo.git("add", "-A")
        repo.git("commit", "-q", "-F", message.toString(), date = "2025-01-01T10:00:00Z")
        val out = tmp.resolve("out")

        CliRun.analyse(tmp.resolve("home"), dir, out, "-f", "json,xlsx")

        val whole = CliRun.rows(out, "insight_commit_messages").single().text("issueKeys")!!
        assertThat(whole).hasSizeGreaterThan(32_767).endsWith("PROJ-14000")
        XSSFWorkbook(out.resolve("gitlens_report.xlsx").toFile()).use { wb ->
            val sheet = wb.getSheet("insight_commit_messages")
            val column = sheet.getRow(0).indexOfFirst { it.stringCellValue == "Issue Keys" }
            val cell = sheet.getRow(1).getCell(column).stringCellValue
            assertThat(cell).hasSize(32_767).endsWith("...")
        }
    }

    @Test
    fun `a limit is listed when an insight that shows its column ran`(@TempDir dir: Path, @TempDir tmp: Path) {
        TestRepo.twoCommits(dir)
        fun page(insight: String): String {
            val out = tmp.resolve(insight)
            CliRun.analyse(tmp.resolve("home"), dir, out, "--insights", insight, "-f", "html")
            return Files.readString(out.resolve("html/index.html"))
        }

        assertThat(page("commit_messages")).contains("<th>Big Bang Commit</th>")
        assertThat(page("author_graphs")).contains("of the local time of the author</td>")
    }

    @Test
    fun `the html report calls the read period by its name`(@TempDir dir: Path, @TempDir tmp: Path) {
        TestRepo.twoCommits(dir)
        val out = tmp.resolve("out")

        CliRun.analyse(tmp.resolve("home"), dir, out, "-f", "html")

        assertThat(Files.readString(out.resolve("html/index.html")))
            .contains(", read period ").doesNotContain(", window ")
    }
}

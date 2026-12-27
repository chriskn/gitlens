package com.github.chriskn.gitlens.export.table

import com.github.chriskn.gitlens.model.ClassRow
import com.github.chriskn.gitlens.model.CouplingRow
import com.github.chriskn.gitlens.model.CouplingType
import com.github.chriskn.gitlens.model.PackageRow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.Collections

class TablesTest {

    private fun classRow(
        fqn: String = "de.firma.billing.InvoiceService",
        repoPath: String = "src/main/java/de/firma/billing/InvoiceService.java",
        ratio: Double? = 0.25,
    ) = ClassRow(
        classFqn = fqn, packageName = fqn.substringBeforeLast('.'), repoPath = repoPath,
        commitCountTotal = 12, linesAdded = 400, linesDeleted = 150, linesChurned = 550,
        bugfixCommitCount = 3, bugfixRatio = ratio, daysSinceFirstCommit = 700, daysSinceLastChange = 12,
        distinctAuthorsTotal = 4, mainAuthor = "author-1a2b3c4d", ownershipRatio = 0.5,
        classMajorityAuthors = 2, activeAuthorsRatio = 1.0, fractalValue = 0.625, loc = 120,
    )

    // ------------------------------------------------------------------ the contract

    @Test
    fun `the class table has the 18 columns of the contract in order`() {
        assertThat(Tables.classes.header).isEqualTo(
            listOf(
                "Class", "Package", "File Path", "Commits", "Lines Added",
                "Lines Deleted", "Lines Churned", "Bugfix Commits", "Bugfix Commit Ratio", "Days Since First Commit",
                "Days Since Last Change", "Authors", "Main Author By Commits",
                "Main Author Commit Ratio", "Majority Author Count", "Active Authors Ratio", "Fractal Value",
                "Lines of Code",
            )
        )
    }

    @Test
    fun `the package table has the columns of the contract in order`() {
        assertThat(Tables.packages.header).isEqualTo(
            listOf(
                "Package",
                "Classes",
                "Commits",
                "Lines Churned",
                "Bugfix Commits",
                "Authors",
                "Majority Author Count",
                "Co-Changed Packages",
                "Lines of Code",
                "Days Since Last Change",
                "Bugfix Commit Ratio",
            )
        )
    }

    @Test
    fun `both change coupling tables have the columns of the contract in order`() {
        val expected = listOf(
            "Source",
            "Target",
            "Shared Commits",
            "Commits Of Source",
            "Commits Of Target",
            "Coupling Degree",
            "Jaccard Index",
            "Coupling Type",
        )
        assertThat(Tables.changeCouplingClasses.header).isEqualTo(expected)
        assertThat(Tables.changeCouplingPackages.header).isEqualTo(expected)
    }

    @Test
    fun `file names follow the contract`() {
        assertThat(Tables.classes.fileBase).isEqualTo("gitlens_classes")
        assertThat(Tables.packages.fileBase).isEqualTo("gitlens_packages")
        assertThat(Tables.changeCouplingClasses.fileBase).isEqualTo("gitlens_change_coupling_classes")
        assertThat(Tables.changeCouplingPackages.fileBase).isEqualTo("gitlens_change_coupling_packages")
    }

    @Test
    fun `no column carries a name from the old vocabulary`() {
        val all = (Tables.classes.header + Tables.packages.header + Tables.changeCouplingClasses.header).joinToString(
            " "
        )
        listOf("bus_factor", "temporal", "net_lines_changed", "age_days").forEach {
            assertThat(!all.contains(it)).describedAs("%s", it).isTrue()
        }
    }

    // ------------------------------------------------------------------ CSV

    @Test
    fun `an empty table is just the header`() {
        assertThat(
            CsvWriter.render(Tables.packages, emptyList())
        ).isEqualTo(Tables.packages.header.joinToString(",") + "\n")
    }

    @Test
    fun `decimals have three places and a dot, integers have none`() {
        val csv = CsvWriter.render(Tables.classes, listOf(classRow())).lines()[1]
        assertThat(csv.contains(",0.250,")).describedAs("%s", csv).isTrue()
        assertThat(csv.contains(",0.500,")).describedAs("%s", csv).isTrue()
        assertThat(csv.endsWith(",1.000,0.625,120")).describedAs("%s", csv).isTrue()
        assertThat(csv.contains(",400,150,550,")).describedAs("%s", csv).isTrue()
    }

    @Test
    fun `a missing value is an empty cell`() {
        val row = classRow(
            ratio = null
        ).copy(mainAuthor = null, classMajorityAuthors = null, daysSinceFirstCommit = null)
        val cells = CsvWriter.render(Tables.classes, listOf(row)).lines()[1].split(",")
        assertThat(cells[Tables.classes.header.indexOf("Bugfix Commit Ratio")]).isEqualTo("")
        assertThat(cells[Tables.classes.header.indexOf("Main Author By Commits")]).isEqualTo("")
        assertThat(cells[Tables.classes.header.indexOf("Majority Author Count")]).isEqualTo("")
        assertThat(cells[Tables.classes.header.indexOf("Days Since First Commit")]).isEqualTo("")
    }

    @Test
    fun `rows are sorted by the join key regardless of input order`() {
        val a = classRow(fqn = "a.A", repoPath = "a/A.java")
        val b = classRow(fqn = "b.B", repoPath = "b/B.java")
        val c = classRow(fqn = "c.C", repoPath = "c/C.java")
        assertThat(
            CsvWriter.render(Tables.classes, listOf(c, a, b))
        ).isEqualTo(CsvWriter.render(Tables.classes, listOf(a, b, c)))
        assertThat(CsvWriter.render(Tables.classes, listOf(c, a, b)).lines()[1]).startsWith("a.A,")
    }

    @Test
    fun `fields with comma, quote or line break are quoted`() {
        val row = classRow(repoPath = "dir/with,comma \"quoted\".java")
        val line = CsvWriter.render(Tables.classes, listOf(row)).lines()[1]
        assertThat(line.contains("\"dir/with,comma \"\"quoted\"\".java\"")).describedAs("%s", line).isTrue()
    }

    @Test
    fun `non ascii text is written as UTF-8 without a byte order mark`(@TempDir dir: Path) {
        val file = CsvWriter.write(
            dir,
            Tables.classes,
            listOf(classRow(fqn = "de.firma.Größe", repoPath = "src/Größe.java"))
        )
        val bytes = Files.readAllBytes(file)
        assertThat(String(bytes, Charsets.UTF_8)).contains("Größe")
        assertThat(!(bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte())).isTrue()
    }

    @Test
    fun `lines end with a line feed only`() {
        assertThat(!CsvWriter.render(Tables.classes, listOf(classRow())).contains('\r')).isTrue()
    }

    @Test
    fun `two renderings are byte equal`() {
        val rows = listOf(classRow(fqn = "x.X", repoPath = "x/X.java"), classRow(fqn = "a.A", repoPath = "a/A.java"))
        assertThat(CsvWriter.render(Tables.classes, rows)).isEqualTo(CsvWriter.render(Tables.classes, rows))
    }

    @Test
    fun `coupling rows write the enum name`() {
        val row = CouplingRow("a.A", "b.B", 5, 10, 8, 0.5555, 0.4, CouplingType.CROSS_PACKAGE)
        val line = CsvWriter.render(Tables.changeCouplingClasses, listOf(row)).lines()[1]
        assertThat(line).isEqualTo("a.A,b.B,5,10,8,0.556,0.400,CROSS_PACKAGE")
    }

    // ------------------------------------------------------------------ JSON

    private fun parse(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun `json carries the schema version, the table name, the columns and the rows`() {
        val doc = parse(
            JsonTableWriter.render(Tables.packages, listOf(PackageRow("a.b", 3, 10, 500, 2, 4, 2, 1, 900, 5, 0.2)))
        )
        assertThat(doc["schemaVersion"]!!.jsonPrimitive.content.toInt()).isEqualTo(SCHEMA_VERSION)
        assertThat(doc["table"]!!.jsonPrimitive.content).isEqualTo("packages")
        assertThat(
            doc["columns"]!!.jsonArray.map {
                it.jsonObject["label"]!!.jsonPrimitive.content
            }
        ).isEqualTo(Tables.packages.header)
        assertThat(doc["rows"]!!.jsonArray.size).isEqualTo(1)
    }

    @Test
    fun `json rows keep the column order and use null for a missing value`() {
        val row = classRow().copy(mainAuthor = null, fractalValue = null)
        val first = parse(JsonTableWriter.render(Tables.classes, listOf(row)))["rows"]!!.jsonArray[0].jsonObject
        assertThat(first.keys.toList()).isEqualTo(Tables.classes.columns.map { it.key })
        assertThat(first["mainAuthorByCommits"]).isEqualTo(JsonNull)
        assertThat(first["fractalValue"]).isEqualTo(JsonNull)
    }

    @Test
    fun `json numbers keep three decimals`() {
        val text = JsonTableWriter.render(Tables.classes, listOf(classRow()))
        assertThat(text.contains("\"bugfixCommitRatio\": 0.250")).describedAs("%s", text).isTrue()
        assertThat(text.contains("\"linesChurned\": 550")).describedAs("%s", text).isTrue()
    }

    @Test
    fun `an empty json table has an empty rows array`() {
        val doc = parse(JsonTableWriter.render(Tables.changeCouplingPackages, emptyList()))
        assertThat(doc["rows"]).isEqualTo(JsonArray(emptyList()))
    }

    @Test
    fun `csv and json hold the same values`() {
        val row = classRow()
        val csv = CsvWriter.render(Tables.classes, listOf(row)).lines()[1].split(",")
        val json = parse(JsonTableWriter.render(Tables.classes, listOf(row)))["rows"]!!.jsonArray[0].jsonObject
        Tables.classes.columns.forEachIndexed { i, column ->
            assertThat(
                json[column.key]!!.jsonPrimitive.content
            ).describedAs("%s", column.label).isEqualTo(csv[i])
        }
    }

    // ------------------------------------------------------------------ text rules

    @Test
    fun `rounding is half up on the decimal text`() {
        assertThat(MetricText.decimal(0.0005)).isEqualTo("0.001")
        assertThat(MetricText.decimal(0.1234)).isEqualTo("0.123")
        assertThat(MetricText.decimal(1.0)).isEqualTo("1.000")
    }

    @Test
    fun `negative zero is written as zero`() {
        assertThat(MetricText.decimal(-0.0001)).isEqualTo("0.000")
        assertThat(MetricText.decimal(-0.0)).isEqualTo("0.000")
    }

    @Test
    fun `a metric that is not a number fails loudly`() {
        assertThrows<IllegalArgumentException> { MetricText.decimal(Double.NaN) }
        assertThrows<IllegalArgumentException> { MetricText.decimal(Double.POSITIVE_INFINITY) }
    }

    @Test
    fun `a table that does not fit into a sheet is named`() {
        val row = PackageRow("a", 1, 1, 1, 0, 1, 1, 0, 1, 0, 0.0)
        val fits = TableData(Tables.packages, Collections.nCopies(1_048_575, row))
        val tooLong = TableData(Tables.packages, Collections.nCopies(1_048_576, row))

        assertThat(ExcelWriter.cutTables(listOf(fits))).isEmpty()
        assertThat(ExcelWriter.cutTables(listOf(tooLong))).containsExactly("packages")
    }
}

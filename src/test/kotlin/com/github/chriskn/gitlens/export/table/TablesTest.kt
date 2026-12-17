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

class TablesTest {

    private fun classRow(
        fqn: String = "de.firma.billing.InvoiceService",
        repoPath: String = "src/main/java/de/firma/billing/InvoiceService.java",
        ratio: Double? = 0.25,
    ) = ClassRow(
        classFqn = fqn, packageName = fqn.substringBeforeLast('.'), repoPath = repoPath,
        commitCountTotal = 12, commitCountWindow = 12, linesAdded = 400, linesDeleted = 150, linesChurned = 550,
        bugfixCommitCount = 3, bugfixRatio = ratio, daysSinceFirstCommit = 700, daysSinceLastChange = 12,
        distinctAuthorsTotal = 4, distinctAuthorsWindow = 4, mainAuthor = "author-1a2b3c4d", ownershipRatio = 0.5,
        classMajorityAuthors = 2, activeAuthorsRatio = 1.0, fractalValue = 0.625,
    )

    // ------------------------------------------------------------------ the contract

    @Test
    fun `the class table has the 19 columns of PRD 3_1 in order`() {
        assertThat(Tables.classes.header).isEqualTo(
            listOf(
                "class_fqn", "package_name", "repo_path", "commit_count_total", "commit_count_window", "lines_added",
                "lines_deleted", "lines_churned", "bugfix_commit_count", "bugfix_ratio", "days_since_first_commit",
                "days_since_last_change", "distinct_authors_total", "distinct_authors_window", "main_author",
                "ownership_ratio", "class_majority_authors", "active_authors_ratio", "fractal_value",
            )
        )
    }

    @Test
    fun `the package table has the columns of PRD 3_3 in order`() {
        assertThat(Tables.packages.header).isEqualTo(
            listOf(
                "package_name",
                "class_count",
                "package_commit_count",
                "package_churn_lines",
                "package_bugfix_commits",
                "package_distinct_authors",
                "package_majority_authors",
                "co_changed_packages_count",
            )
        )
    }

    @Test
    fun `both change coupling tables have the columns of PRD 3_4 in order`() {
        val expected = listOf(
            "source_id",
            "target_id",
            "shared_commits",
            "source_commits",
            "target_commits",
            "coupling_degree",
            "jaccard_index",
            "coupling_type",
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
        assertThat(csv.endsWith(",1.000,0.625")).describedAs("%s", csv).isTrue()
        assertThat(csv.contains(",400,150,550,")).describedAs("%s", csv).isTrue()
    }

    @Test
    fun `a missing value is an empty cell`() {
        val row = classRow(
            ratio = null
        ).copy(mainAuthor = null, classMajorityAuthors = null, daysSinceFirstCommit = null)
        val cells = CsvWriter.render(Tables.classes, listOf(row)).lines()[1].split(",")
        assertThat(cells[Tables.classes.header.indexOf("bugfix_ratio")]).isEqualTo("")
        assertThat(cells[Tables.classes.header.indexOf("main_author")]).isEqualTo("")
        assertThat(cells[Tables.classes.header.indexOf("class_majority_authors")]).isEqualTo("")
        assertThat(cells[Tables.classes.header.indexOf("days_since_first_commit")]).isEqualTo("")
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
        val doc = parse(JsonTableWriter.render(Tables.packages, listOf(PackageRow("a.b", 3, 10, 500, 2, 4, 2, 1))))
        assertThat(doc["schema_version"]!!.jsonPrimitive.content.toInt()).isEqualTo(SCHEMA_VERSION)
        assertThat(doc["table"]!!.jsonPrimitive.content).isEqualTo("packages")
        assertThat(
            doc["columns"]!!.jsonArray.map {
                it.jsonObject["name"]!!.jsonPrimitive.content
            }
        ).isEqualTo(Tables.packages.header)
        assertThat(doc["rows"]!!.jsonArray.size).isEqualTo(1)
    }

    @Test
    fun `json rows keep the column order and use null for a missing value`() {
        val row = classRow().copy(mainAuthor = null, fractalValue = null)
        val first = parse(JsonTableWriter.render(Tables.classes, listOf(row)))["rows"]!!.jsonArray[0].jsonObject
        assertThat(first.keys.toList()).isEqualTo(Tables.classes.header)
        assertThat(first["main_author"]).isEqualTo(JsonNull)
        assertThat(first["fractal_value"]).isEqualTo(JsonNull)
    }

    @Test
    fun `json numbers keep three decimals`() {
        val text = JsonTableWriter.render(Tables.classes, listOf(classRow()))
        assertThat(text.contains("\"bugfix_ratio\": 0.250")).describedAs("%s", text).isTrue()
        assertThat(text.contains("\"lines_churned\": 550")).describedAs("%s", text).isTrue()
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
        Tables.classes.header.forEachIndexed { i, name ->
            assertThat(
                json[name]!!.jsonPrimitive.content
            ).describedAs("%s", name).isEqualTo(csv[i])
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
}

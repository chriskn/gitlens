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
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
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
        assertEquals(
            listOf(
                "class_fqn", "package_name", "repo_path", "commit_count_total", "commit_count_window", "lines_added",
                "lines_deleted", "lines_churned", "bugfix_commit_count", "bugfix_ratio", "days_since_first_commit",
                "days_since_last_change", "distinct_authors_total", "distinct_authors_window", "main_author",
                "ownership_ratio", "class_majority_authors", "active_authors_ratio", "fractal_value",
            ),
            Tables.classes.header,
        )
    }

    @Test
    fun `the package table has the columns of PRD 3_3 in order`() {
        assertEquals(
            listOf(
                "package_name", "class_count", "package_commit_count", "package_churn_lines", "package_bugfix_commits",
                "package_distinct_authors", "package_majority_authors", "co_changed_packages_count",
            ),
            Tables.packages.header,
        )
    }

    @Test
    fun `both change coupling tables have the columns of PRD 3_4 in order`() {
        val expected = listOf(
            "source_id", "target_id", "shared_commits", "source_commits", "target_commits",
            "coupling_degree", "jaccard_index", "coupling_type",
        )
        assertEquals(expected, Tables.changeCouplingClasses.header)
        assertEquals(expected, Tables.changeCouplingPackages.header)
    }

    @Test
    fun `file names follow the contract`() {
        assertEquals("gitlens_classes", Tables.classes.fileBase)
        assertEquals("gitlens_packages", Tables.packages.fileBase)
        assertEquals("gitlens_change_coupling_classes", Tables.changeCouplingClasses.fileBase)
        assertEquals("gitlens_change_coupling_packages", Tables.changeCouplingPackages.fileBase)
    }

    @Test
    fun `no column carries a name from the old vocabulary`() {
        val all = (Tables.classes.header + Tables.packages.header + Tables.changeCouplingClasses.header).joinToString(" ")
        listOf("bus_factor", "temporal", "net_lines_changed", "age_days").forEach { assertTrue(!all.contains(it), it) }
    }

    // ------------------------------------------------------------------ CSV

    @Test
    fun `an empty table is just the header`() {
        assertEquals(Tables.packages.header.joinToString(",") + "\n", CsvWriter.render(Tables.packages, emptyList()))
    }

    @Test
    fun `decimals have three places and a dot, integers have none`() {
        val csv = CsvWriter.render(Tables.classes, listOf(classRow())).lines()[1]
        assertTrue(csv.contains(",0.250,"), csv)
        assertTrue(csv.contains(",0.500,"), csv)
        assertTrue(csv.endsWith(",1.000,0.625"), csv)
        assertTrue(csv.contains(",400,150,550,"), csv)
    }

    @Test
    fun `a missing value is an empty cell`() {
        val row = classRow(ratio = null).copy(mainAuthor = null, classMajorityAuthors = null, daysSinceFirstCommit = null)
        val cells = CsvWriter.render(Tables.classes, listOf(row)).lines()[1].split(",")
        assertEquals("", cells[Tables.classes.header.indexOf("bugfix_ratio")])
        assertEquals("", cells[Tables.classes.header.indexOf("main_author")])
        assertEquals("", cells[Tables.classes.header.indexOf("class_majority_authors")])
        assertEquals("", cells[Tables.classes.header.indexOf("days_since_first_commit")])
    }

    @Test
    fun `rows are sorted by the join key regardless of input order`() {
        val a = classRow(fqn = "a.A", repoPath = "a/A.java")
        val b = classRow(fqn = "b.B", repoPath = "b/B.java")
        val c = classRow(fqn = "c.C", repoPath = "c/C.java")
        assertEquals(CsvWriter.render(Tables.classes, listOf(a, b, c)), CsvWriter.render(Tables.classes, listOf(c, a, b)))
        assertTrue(CsvWriter.render(Tables.classes, listOf(c, a, b)).lines()[1].startsWith("a.A,"))
    }

    @Test
    fun `fields with comma, quote or line break are quoted`() {
        val row = classRow(repoPath = "dir/with,comma \"quoted\".java")
        val line = CsvWriter.render(Tables.classes, listOf(row)).lines()[1]
        assertTrue(line.contains("\"dir/with,comma \"\"quoted\"\".java\""), line)
    }

    @Test
    fun `non ascii text is written as UTF-8 without a byte order mark`(@TempDir dir: Path) {
        val file = CsvWriter.write(dir, Tables.classes, listOf(classRow(fqn = "de.firma.Größe", repoPath = "src/Größe.java")))
        val bytes = Files.readAllBytes(file)
        assertTrue(String(bytes, Charsets.UTF_8).contains("Größe"))
        assertTrue(!(bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte()))
    }

    @Test
    fun `lines end with a line feed only`() {
        assertTrue(!CsvWriter.render(Tables.classes, listOf(classRow())).contains('\r'))
    }

    @Test
    fun `two renderings are byte equal`() {
        val rows = listOf(classRow(fqn = "x.X", repoPath = "x/X.java"), classRow(fqn = "a.A", repoPath = "a/A.java"))
        assertEquals(CsvWriter.render(Tables.classes, rows), CsvWriter.render(Tables.classes, rows))
    }

    @Test
    fun `coupling rows write the enum name`() {
        val row = CouplingRow("a.A", "b.B", 5, 10, 8, 0.5555, 0.4, CouplingType.CROSS_PACKAGE)
        val line = CsvWriter.render(Tables.changeCouplingClasses, listOf(row)).lines()[1]
        assertEquals("a.A,b.B,5,10,8,0.556,0.400,CROSS_PACKAGE", line)
    }

    // ------------------------------------------------------------------ JSON

    private fun parse(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    @Test
    fun `json carries the schema version, the table name, the columns and the rows`() {
        val doc = parse(JsonTableWriter.render(Tables.packages, listOf(PackageRow("a.b", 3, 10, 500, 2, 4, 2, 1))))
        assertEquals(SCHEMA_VERSION, doc["schema_version"]!!.jsonPrimitive.content.toInt())
        assertEquals("packages", doc["table"]!!.jsonPrimitive.content)
        assertEquals(Tables.packages.header, doc["columns"]!!.jsonArray.map { it.jsonObject["name"]!!.jsonPrimitive.content })
        assertEquals(1, doc["rows"]!!.jsonArray.size)
    }

    @Test
    fun `json rows keep the column order and use null for a missing value`() {
        val row = classRow().copy(mainAuthor = null, fractalValue = null)
        val first = parse(JsonTableWriter.render(Tables.classes, listOf(row)))["rows"]!!.jsonArray[0].jsonObject
        assertEquals(Tables.classes.header, first.keys.toList())
        assertEquals(JsonNull, first["main_author"])
        assertEquals(JsonNull, first["fractal_value"])
    }

    @Test
    fun `json numbers keep three decimals`() {
        val text = JsonTableWriter.render(Tables.classes, listOf(classRow()))
        assertTrue(text.contains("\"bugfix_ratio\": 0.250"), text)
        assertTrue(text.contains("\"lines_churned\": 550"), text)
    }

    @Test
    fun `an empty json table has an empty rows array`() {
        val doc = parse(JsonTableWriter.render(Tables.changeCouplingPackages, emptyList()))
        assertEquals(JsonArray(emptyList()), doc["rows"])
    }

    @Test
    fun `csv and json hold the same values`() {
        val row = classRow()
        val csv = CsvWriter.render(Tables.classes, listOf(row)).lines()[1].split(",")
        val json = parse(JsonTableWriter.render(Tables.classes, listOf(row)))["rows"]!!.jsonArray[0].jsonObject
        Tables.classes.header.forEachIndexed { i, name -> assertEquals(csv[i], json[name]!!.jsonPrimitive.content, name) }
    }

    // ------------------------------------------------------------------ text rules

    @Test
    fun `rounding is half up on the decimal text`() {
        assertEquals("0.001", MetricText.decimal(0.0005))
        assertEquals("0.123", MetricText.decimal(0.1234))
        assertEquals("1.000", MetricText.decimal(1.0))
    }

    @Test
    fun `negative zero is written as zero`() {
        assertEquals("0.000", MetricText.decimal(-0.0001))
        assertEquals("0.000", MetricText.decimal(-0.0))
    }

    @Test
    fun `a metric that is not a number fails loudly`() {
        assertThrows<IllegalArgumentException> { MetricText.decimal(Double.NaN) }
        assertThrows<IllegalArgumentException> { MetricText.decimal(Double.POSITIVE_INFINITY) }
    }
}

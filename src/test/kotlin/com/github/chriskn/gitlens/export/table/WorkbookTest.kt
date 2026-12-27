package com.github.chriskn.gitlens.export.table

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.xssf.usermodel.XSSFSheet
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.Path

/** What a run writes besides the plain values of the tables: types and limits in the workbook, order, removed files. */
class WorkbookTest {

    @TempDir
    lateinit var tmp: Path

    private val out get() = tmp.resolve("out")
    private val repo by lazy { TestRepo(Files.createDirectories(tmp.resolve("repo"))) }

    private fun analyse(vararg args: String) = CliRun.analyse(tmp.resolve("home"), repo.dir, out, *args)

    private fun <T> workbook(read: (XSSFWorkbook) -> T): T =
        XSSFWorkbook(Files.newInputStream(out.resolve("gitlens_report.xlsx"))).use(read)

    private fun XSSFSheet.value(key: String) = first { it.getCell(0)?.stringCellValue == key }.getCell(1)

    private fun java(name: String, value: Int = 1) = "package p;\nclass $name { int v = $value; }\n"

    @Test
    fun `the summary sheet has numbers, texts and empty cells`() {
        repo.commit("PROJ-1 one", mapOf("p/A.java" to java("A")), date = "2026-01-01T10:00:00Z")
        repo.commit("two", mapOf("p/A.java" to java("A", 2)), date = "2026-01-02T10:00:00Z")
        analyse("-f", "xlsx")
        workbook { wb ->
            val sheet = wb.getSheet("summary")
            assertThat(sheet.value("Total Commits Scanned").numericCellValue).isEqualTo(2.0)
            assertThat(sheet.value("Commits With Issue Key Ratio").numericCellValue).isEqualTo(0.5)
            assertThat(sheet.value("Branch").stringCellValue).isEqualTo("HEAD")
            assertThat(sheet.value("Read Period Start")).isNull()
        }
    }

    @Test
    fun `a name that looks like an escape of Excel stays as it is`() {
        repo.commit("one", mapOf("p/_x0041_Foo.java" to java("Foo")), date = "2026-01-01T10:00:00Z")
        analyse("-f", "xlsx")
        workbook { wb ->
            assertThat(wb.getSheet("classes").getRow(1).getCell(0).stringCellValue).isEqualTo("p._x0041_Foo")
        }
    }

    @Test
    fun `an empty list of names is no cell`() {
        repo.commit("old", mapOf("p/A.java" to java("A")), date = "2020-01-01T10:00:00Z")
        repo.commit("new", mapOf("p/B.java" to java("B")), date = "2026-01-01T10:00:00Z")
        analyse("--since", "90d", "--blame", "-f", "json,xlsx")
        workbook { wb ->
            val sheet = wb.getSheet("insight_ownership_doa")
            val column = sheet.getRow(0).first { it.stringCellValue == "DoA Authors" }.columnIndex
            val cell = sheet.first { it.getCell(2).stringCellValue == "p/A.java" }.getCell(column)
            assertThat(cell == null || cell.cellType == CellType.BLANK).isTrue()
        }
    }

    @Test
    fun `the limits name the largest number of pairs only when it is set`() {
        for (i in 1..4) {
            val files = listOf("A", "B", "C").associate { "p/$it.java" to java(it, i) }
            repo.commit("c$i", files, date = "2026-01-0${i}T10:00:00Z")
        }
        val config = Files.writeString(tmp.resolve("g.yml"), "changeCoupling:\n  maxPairs: 1\n")
        fun limits() = workbook { wb ->
            wb.getSheet("summary").mapNotNull { it.getCell(1) }.filter { it.cellType == CellType.STRING }
                .map { it.stringCellValue }
        }

        analyse("-f", "xlsx")
        assertThat(limits()).noneMatch { "pairs with the highest degree" in it }
        analyse("-f", "xlsx", "-c", config.toString())
        assertThat(limits()).contains("Each table lists at most the 1 pairs with the highest degree")
    }

    @Test
    fun `the classes of a commit are sorted by their path`() {
        val files = mapOf("m1/Z.java" to "package z;\nclass Z {}\n", "m2/A.java" to "package a;\nclass A {}\n")
        repo.commit("add", files, date = "2026-01-01T10:00:00Z")
        analyse()
        assertThat(CliRun.rows(out, "insight_commit_classes").map { it.text("filePath") })
            .containsExactly("m1/Z.java", "m2/A.java")
    }

    @Test
    fun `the rows of the Truck Factor name a package`() {
        val files = mapOf("p/A.java" to java("A"), "README.md" to "hi\n", "B.java" to "class B {}\n")
        repo.commit("add", files, date = "2026-01-01T10:00:00Z")
        analyse("--blame")
        assertThat(CliRun.rows(out, "insight_truck_factor").map { it.text("scopeName") to it.text("files") })
            .containsExactlyInAnyOrder("(project)" to "3", "p" to "1", "(default)" to "1")
    }

    @Test
    fun `a report whose removal failed once is removed by the next run`() {
        repo.commit("add", mapOf("p/A.java" to java("A")), date = "2026-01-01T10:00:00Z")
        analyse("-f", "json,html")
        // Windows refuses to delete an open file; elsewhere the first run already removes everything
        RandomAccessFile(out.resolve("html/data/classes.js").toFile(), "r").use {
            val input = repo.dir.toString()
            CliRun.run("-i", input, "-o", out.toString(), "-f", "json", "--no-cache", "--anonymize", "off")
        }

        analyse("-f", "json")

        val left = Files.walk(out.resolve("html")).use { files -> files.filter { Files.isRegularFile(it) }.toList() }
        assertThat(left).isEmpty()
    }
}

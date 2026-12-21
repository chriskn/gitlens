package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.model.Metric
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * The column table of the README is written by hand; this test keeps it and the registry in step. It reads the Key
 * and Columns cells of the table under "Output files" and compares the names in backticks with the labels of [Metric].
 */
class ReadmeColumnsTest {

    private val name = Regex("""`([A-Z][A-Za-z0-9 -]*)`""")

    private fun readmeColumns(): Set<String> {
        val lines = Files.readAllLines(Path.of("README.md"))
        val start = lines.indexOfFirst { it.startsWith("| File | Key | Columns |") }
        check(start >= 0) { "README.md has no table that starts with | File | Key | Columns |" }
        val rows = lines.drop(start + 2).takeWhile { it.startsWith("|") }
        return rows.flatMap { row ->
            val cells = row.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
            check(cells.size == 3) { "Not a row of three cells: $row" }
            cells.drop(1).flatMap { cell -> name.findAll(cell).map { it.groupValues[1] }.toList() }
        }.toSet()
    }

    @Test
    fun `every column of the registry is named in the README table`() {
        val missing = Metric.entries.map { it.label }.toSet() - readmeColumns()
        assertThat(missing).describedAs("columns of the registry that the README table does not name").isEmpty()
    }

    @Test
    fun `every column the README table names is in the registry`() {
        val unknown = readmeColumns() - Metric.entries.map { it.label }.toSet()
        assertThat(unknown).describedAs("names in the README table that the registry does not know").isEmpty()
    }
}

package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.config.KNOWN_INSIGHTS
import com.github.chriskn.gitlens.model.Metric
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path
import kotlin.streams.asSequence

/**
 * The column table of the documentation is written by hand; this test keeps it and the registry in step. It reads the
 * Key and Columns cells of the table in `docs/reports/files.md` and compares the names in backticks with the labels of
 * [Metric]. A second test keeps the pages free of names that are not for readers.
 */
class DocsColumnsTest {

    private val name = Regex("""`([A-Z][A-Za-z0-9 -]*)`""")

    /** The target of a link to another site: its address may hold a word like `research`. */
    private val links = Regex("""\]\(https?://[^)]*\)""")

    private fun docColumns(): Set<String> {
        val lines = Files.readAllLines(Path.of("docs/reports/files.md"))
        val start = lines.indexOfFirst { it.startsWith("| File | Key | Columns |") }
        check(start >= 0) { "docs/reports/files.md has no table that starts with | File | Key | Columns |" }
        val rows = lines.drop(start + 2).takeWhile { it.startsWith("|") }
        return rows.flatMap { row ->
            val cells = row.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
            check(cells.size == 3) { "Not a row of three cells: $row" }
            cells.drop(1).flatMap { cell -> name.findAll(cell).map { it.groupValues[1] }.toList() }
        }.toSet()
    }

    @Test
    fun `every column of the registry is named in the documentation table`() {
        val missing = Metric.entries.map { it.label }.toSet() - docColumns()
        assertThat(missing).describedAs("columns of the registry that the table does not name").isEmpty()
    }

    @Test
    fun `every column the documentation table names is in the registry`() {
        val unknown = docColumns() - Metric.entries.map { it.label }.toSet()
        assertThat(unknown).describedAs("names in the table that the registry does not know").isEmpty()
    }

    // docs/changelog.md is a copy of CHANGELOG.md, made to build the site; the history names the old column ids
    private fun pages(): List<Path> {
        val changelogCopy = Path.of("docs", "changelog.md")
        return Files.walk(Path.of("docs")).use {
            it.asSequence().filter { p -> p.toString().endsWith(".md") && p != changelogCopy }.toList()
        }
    }

    @Test
    fun `no page names a planning file, a decision, a local path or an old column id`() {
        val oldIds = Metric.entries.map { it.id }.filter { '_' in it && it !in KNOWN_INSIGHTS }.toSet()
        val internal = listOf("PLAN-PRD", ".planning", "research/", "STATE.md", "CONVENTIONS", "ROADMAP", "CLAUDE.md")
        val patterns = listOf(
            Regex("""\bD[0-9]{1,2}\b"""),
            Regex("""[A-Za-z]:\\"""),
            Regex("""(?i)prototype|phase [0-9]"""),
        )
        val offences = pages().flatMap { page ->
            val text = Files.readString(page).replace(links, "")
            val found = internal.filter { it in text } + patterns.mapNotNull { it.find(text)?.value } +
                oldIds.filter { Regex("""\b$it\b""").containsMatchIn(text) }
            found.map { "${page.fileName}: $it" }
        }
        assertThat(offences).isEmpty()
    }
}

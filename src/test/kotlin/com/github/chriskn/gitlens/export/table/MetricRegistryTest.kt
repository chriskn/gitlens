package com.github.chriskn.gitlens.export.table

import com.github.chriskn.gitlens.model.Metric
import com.github.chriskn.gitlens.model.MetricLevel
import com.github.chriskn.gitlens.model.Summary
import com.github.chriskn.gitlens.model.camelKey
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Every value of the output has one entry with a description. */
class MetricRegistryTest {

    /** Written by `gitlens offboard`, which has its own table outside [Tables]. */
    private val offboarding = setOf(Metric.AUTHORS_BEFORE, Metric.AUTHORS_AFTER, Metric.LEFT_WITHOUT_AUTHOR)

    /** The fields of the summary, in file order: the serial names of [Summary] and of the object inside it. */
    private fun summaryFields(): List<String> {
        val descriptor = Summary.serializer().descriptor
        return (0 until descriptor.elementsCount).flatMap { i ->
            val name = descriptor.getElementName(i)
            if (name == "commitsFilteredOutByReason") {
                val inner = descriptor.getElementDescriptor(i)
                listOf(name) + (0 until inner.elementsCount).map { inner.getElementName(it) }
            } else {
                listOf(name)
            }
        }
    }

    @Test
    fun `every metric has a description that says more than its id and no two metrics share one`() {
        for (m in Metric.entries) {
            assertThat(m.description).describedAs(m.name).isNotBlank().isNotEqualTo(m.id)
            assertThat(
                m.description.trim().split(Regex("""\s+""")).size
            ).describedAs("${m.name} needs a sentence, not a label").isGreaterThanOrEqualTo(4)
        }
        val shared = Metric.entries.groupBy { it.description }.filterValues { it.size > 1 }
        assertThat(
            shared
        ).describedAs("metrics with the same description, give each its own meaning or share one entry").isEmpty()
    }

    @Test
    fun `no description names an internal decision or a file the legend does not describe`() {
        val internal = Regex("""\(D\d+\)""")
        for (m in Metric.entries) {
            assertThat(
                internal.containsMatchIn(m.description)
            ).describedAs("${m.name} names an internal decision number, say the reason instead").isFalse()
            assertThat(
                m.description
            ).describedAs(
                "${m.name} points at a table that the legend does not describe"
            ).doesNotContain("gitlens_offboarding")
        }
    }

    @Test
    fun `a description names no own label, file, option, internal id or fixed limit`() {
        val internalId = Regex("""\b[a-z]+_[a-z_]+\b""")
        val file = Regex("""gitlens_|\.(csv|json|yml|xlsx)\b""")
        val option = Regex("""\b(analysis|filters|insights|changeCoupling|anonymize)\.[a-zA-Z]|--[a-z]""")
        val limit = Regex(
            """(?i)\bdefault \d|\bby default\b|\b(at least|at most|more than|less than|below|above|top) \d|\d+ ?%"""
        )
        val rules = mapOf("an id" to internalId, "a file" to file, "an option" to option, "a limit" to limit)
        val offences = Metric.entries.flatMap { m ->
            listOfNotNull(
                "${m.name} starts with its label".takeIf { m.description.startsWith(m.label, ignoreCase = true) }
            ) + rules.mapNotNull { (what, rule) ->
                rule.find(m.description)?.let { "${m.name} names $what: ${it.value}" }
            }
        }
        assertThat(offences).isEmpty()
    }

    @Test
    fun `every column of every table reads a metric of its own name and type`() {
        for (table in Tables.all) for (c in table.columns) {
            assertThat(c.type).isEqualTo(c.metric.type)
        }
        assertThat(Tables.all.map { it.fileBase }).doesNotHaveDuplicates()
    }

    @Test
    fun `every metric appears in a table, in the summary or in the offboarding table`() {
        val inTables = Tables.all.flatMap { t -> t.columns.map { it.metric } }.toSet()
        val summary = summaryFields().toSet()
        val unused = Metric.entries.filter {
            it !in inTables && it !in offboarding && !(it.level == MetricLevel.SUMMARY && it.key in summary)
        }
        assertThat(
            unused
        ).describedAs("metrics that no output writes; remove them or name the exception in this test").isEmpty()
    }

    @Test
    fun `the labels and the keys derived from them are unique within a table, the summary and the offboarding table`() {
        val groups = Tables.all.associate { it.fileBase to it.columns.map { c -> c.metric } } +
            ("summary" to Metric.entries.filter { it.level == MetricLevel.SUMMARY }) +
            ("offboarding" to offboarding.toList())
        for ((name, metrics) in groups) {
            assertThat(metrics.map { it.label }).describedAs("labels of $name").doesNotHaveDuplicates()
            assertThat(metrics.map { it.key }).describedAs("keys of $name").doesNotHaveDuplicates()
        }
    }

    @Test
    fun `every label is written in title case, its key is a camel word and a short label is shorter`() {
        for (m in Metric.entries) {
            assertThat(m.label).describedAs(m.name).matches("[A-Z][A-Za-z0-9]*(?:[ -][A-Za-z0-9]+)*")
            assertThat(m.key).describedAs(m.name).matches("[a-z][A-Za-z0-9]*")
            m.shortLabel?.let { assertThat(it.length).describedAs("${m.name} short label").isLessThan(m.label.length) }
        }
    }

    @Test
    fun `the key of a label is the label in camel case, acronyms included`() {
        assertThat(camelKey("Lines Added")).isEqualTo("linesAdded")
        assertThat(Metric.GIT_COMMIT_SHA.key).isEqualTo("gitCommitSha")
        assertThat(Metric.DOA_MAIN_AUTHOR.key).isEqualTo("doaMainAuthor")
        assertThat(Metric.LOC.key).isEqualTo("linesOfCode")
        assertThat(Metric.CO_COMMITS.key).isEqualTo("coAuthoredCommits")
        assertThat(Metric.LATE_NIGHT_RATIO.key).isEqualTo("lateNightCommitRatio")
        assertThat(Metric.CLASS_FQN.key).isEqualTo("class")
    }

    @Test
    fun `the summary fields are the metrics of the summary level, in file order`() {
        assertThat(Metric.entries.filter { it.level == MetricLevel.SUMMARY }.map { it.key }).isEqualTo(summaryFields())
    }

    @Test
    fun `the descriptions use one term for one thing and no word is cut by a line break of the source`() {
        val cut = Regex("""\w- [a-zA-Z]""")
        val other = listOf("bug-fix", "bug fix", "ticket key", "himself")

        val wrong = Metric.entries.filter { m ->
            cut.containsMatchIn(m.description) || other.any { m.description.contains(it, ignoreCase = true) }
        }

        assertThat(wrong.map { it.name }).isEmpty()
    }
}

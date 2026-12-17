package com.github.chriskn.gitlens.export.table

import com.github.chriskn.gitlens.model.Metric
import com.github.chriskn.gitlens.model.MetricLevel
import com.github.chriskn.gitlens.model.Summary
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** R2: every value of the output has one entry with a description (16-03). */
class MetricRegistryTest {

    /** Written by `gitlens offboard`, which has its own table outside [Tables]. */
    private val offboarding = setOf(Metric.AUTHORS_BEFORE, Metric.AUTHORS_AFTER, Metric.LEFT_WITHOUT_AUTHOR)

    /** The fields of the summary, in file order: the serial names of [Summary] and of the object inside it. */
    private fun summaryFields(): List<String> {
        val descriptor = Summary.serializer().descriptor
        return (0 until descriptor.elementsCount).flatMap { i ->
            val name = descriptor.getElementName(i)
            if (name == "commits_filtered_out_by_reason") {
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
    fun `every column of every table reads a metric of its own name and type`() {
        for (table in Tables.all) for (c in table.columns) {
            assertThat(c.name).describedAs("${table.fileBase}.${c.metric.name}").isEqualTo(c.metric.id)
            assertThat(c.type).isEqualTo(c.metric.type)
        }
        assertThat(Tables.all.map { it.fileBase }).doesNotHaveDuplicates()
    }

    @Test
    fun `every metric appears in a table, in the summary or in the offboarding table`() {
        val inTables = Tables.all.flatMap { t -> t.columns.map { it.metric } }.toSet()
        val summary = summaryFields().toSet()
        val unused = Metric.entries.filter {
            it !in inTables && it !in offboarding && !(it.level == MetricLevel.SUMMARY && it.id in summary)
        }
        assertThat(
            unused
        ).describedAs("metrics that no output writes; remove them or name the exception in this test").isEmpty()
    }

    @Test
    fun `the summary fields are the metrics of the summary level, in file order`() {
        assertThat(Metric.entries.filter { it.level == MetricLevel.SUMMARY }.map { it.id }).isEqualTo(summaryFields())
    }
}

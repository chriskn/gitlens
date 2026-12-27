package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.config.IssueTypeSettings
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** The CSV of a tracker: its separators, quotes and line breaks, and the errors that end the run. */
class IssueTypeFileTest {

    private val settings = IssueTypeSettings("types.csv", "Issue key", "Issue Type", listOf("Bug"))

    private fun types(text: String) = IssueTypeFile.parse(text.toByteArray(), settings).byKey

    @Test
    fun `the two columns are found by their name, in any order and among others`() {
        val expected = mapOf("A-1" to "Bug", "A-2" to "New Feature")
        assertThat(types("Issue key,Issue Type\nA-1,Bug\nA-2,New Feature\n")).isEqualTo(expected)
        assertThat(types("Summary;issue type;Issue Key\r\nx, y;Bug;a-1\r\nz;New Feature;A-2")).isEqualTo(expected)
        assertThat(types("\uFEFFIssue key,Issue Type\nA-1,Bug\nA-2,New Feature")).isEqualTo(expected)
    }

    @Test
    fun `a quoted field holds the separator, quotes and line breaks`() {
        val text = "Summary,Issue key,Issue Type\n\"a, \"\"b\"\"\nA-9,Epic\",A-1,\"Bug\"\n\"\",A-2,Task\n"
        assertThat(types(text)).isEqualTo(mapOf("A-1" to "Bug", "A-2" to "Task"))
    }

    @Test
    fun `rows without a key or a type are left out and a repeated row counts once`() {
        assertThat(
            types("Issue key,Issue Type\nA-1,Bug\n\nA-2,\n,Bug\nA-3\nA-1,Bug\n")
        ).isEqualTo(mapOf("A-1" to "Bug"))
    }

    @Test
    fun `a missing column, a key with two types and an open quote are errors`() {
        fun message(text: String) = assertThrows<IssueTypeException> { types(text) }.message
        assertThat(message("")).contains("no column 'Issue key'")
        assertThat(message("Issue key,Type\nA-1,Bug\n")).contains("no column 'Issue Type'")
        assertThat(message("Issue key,Issue Type\nA-1,Bug\nA-1,Task\n")).contains("A-1 has two types")
        assertThat(message("Issue key,Issue Type\nA-1,\"Bug\n")).contains("quoted field")
    }

    @Test
    fun `the hash follows the content`() {
        fun hash(text: String) = IssueTypeFile.parse(text.toByteArray(), settings).contentHash
        val one = "Issue key,Issue Type\nA-1,Bug\n"
        assertThat(hash(one)).isEqualTo(hash(one)).isNotEqualTo(hash(one.replace("Bug", "Task")))
    }

    @Test
    fun `commas and line breaks in the name of another column do not hide the semicolon`() {
        val expected = mapOf("A-1" to "Bug")
        assertThat(types("Issue key;Issue Type;\"Field (Team, Area, Unit)\"\nA-1;Bug;x\n")).isEqualTo(expected)
        assertThat(types("Issue key;Issue Type;Field (Team, Area, Unit)\nA-1;Bug;x\n")).isEqualTo(expected)
        assertThat(types("\"Custom\nfield\";Issue key;Issue Type\nx;A-1;Bug\n")).isEqualTo(expected)
    }
}

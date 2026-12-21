package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.model.ChangeType
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.StringReader
import java.time.Instant

class LogParserTest {

    private fun record(
        sha: String,
        parents: String,
        message: String,
        raw: List<String>,
        numstat: List<String>,
        date: String = "2023-11-14T23:13:20+01:00",
        authorDate: String = "2023-11-14T20:00:00-05:00"
    ): String {
        val header = listOf(sha, "Ann", "ann@x.test", "1700000000", date, "1699999000", authorDate, parents)
        val files = if (raw.isEmpty()) {
            ""
        } else {
            "\n" + raw.joinToString("\u0000") + "\u0000" +
                numstat.joinToString("\u0000") + "\u0000"
        }
        return "\u0001" + header.joinToString("\u0000") + "\u0000" + message + "\u0002\u0000" + files
    }

    private fun parse(text: String) = LogParser.parse(StringReader(text))

    @Test
    fun `the parser reads a header, a message and the raw and numstat entries`() {
        val out = record(
            "abc",
            "p1",
            "subject\n\nbody",
            listOf(":000000 100644 0000000 1111111 A", "src/A.java", ":100644 100644 2222222 3333333 M", "img.png"),
            listOf("3\t1\tsrc/A.java", "-\t-\timg.png")
        )
        val c = parse(out).single()
        assertThat(c.sha).isEqualTo("abc")
        assertThat(c.message).isEqualTo("subject\n\nbody")
        assertThat(c.committed.offsetSeconds).isEqualTo(3600)
        assertThat(c.changes[0].changeType).isEqualTo(ChangeType.ADDED)
        assertThat(c.changes[0].linesAdded).isEqualTo(3)
        assertThat(c.changes[1].changeType).isEqualTo(ChangeType.MODIFIED)
        assertThat(c.changes[1].isBinary).isTrue()
        assertThat(c.isMerge).isFalse()
    }

    @Test
    fun `the parser reads the offset of the committer, also the largest Java accepts`() {
        fun offsetOf(date: String) = parse(record("abc", "p1", "m", emptyList(), emptyList(), date)).single().committed
        assertThat(offsetOf("2023-11-14T23:13:20+01:00").offsetSeconds).isEqualTo(3600)
        assertThat(offsetOf("2023-11-14T23:13:20-08:30").offsetSeconds).isEqualTo(-30600)
        assertThat(offsetOf("2023-11-14T23:13:20+18:00").offsetSeconds).isEqualTo(18 * 3600)
        assertThat(offsetOf("2023-11-14T23:13:20-18:00").offsetSeconds).isEqualTo(-18 * 3600)
    }

    @Test
    fun `the parser reads the author time and its offset apart from the committer time`() {
        val c = parse(record("abc", "p1", "m", emptyList(), emptyList())).single()

        assertThat(c.committed.instant).isEqualTo(Instant.ofEpochSecond(1_700_000_000))
        assertThat(c.committed.offsetSeconds).isEqualTo(3600)
        assertThat(c.authored.instant).isEqualTo(Instant.ofEpochSecond(1_699_999_000))
        assertThat(c.authored.offsetSeconds).isEqualTo(-5 * 3600)
    }

    @Test
    fun `an author offset beyond 18 hours is taken as UTC and counted`() {
        val c = parse(
            record("a", "p1", "m", emptyList(), emptyList(), authorDate = "2023-11-14T20:00:00+19:30")
        ).single()

        assertThat(c.authored.offsetSeconds).isEqualTo(0)
        assertThat(c.offsetOutOfRange).isTrue()
    }

    @Test
    fun `the parser takes an offset beyond 18 hours as UTC and says so`() {
        val commits = parse(
            record("a", "p1", "m", emptyList(), emptyList(), "2023-11-14T23:13:20+19:30") +
                record("b", "p1", "m", emptyList(), emptyList(), "2023-11-14T23:13:20-23:00") +
                record("c", "p1", "m", emptyList(), emptyList(), "2023-11-14T23:13:20+01:00")
        )
        assertThat(commits.map { it.committed.offsetSeconds }).containsExactly(0, 0, 3600)
        assertThat(commits.map { it.offsetOutOfRange }).containsExactly(true, true, false)
    }

    @Test
    fun `the parser rejects a date without an offset`() {
        assertThatThrownBy { parse(record("a", "p1", "m", emptyList(), emptyList(), "yesterday")) }
            .isInstanceOf(GitException::class.java)
    }

    @Test
    fun `the parser reads a rename with its two paths, a deletion and a type change`() {
        val out = record(
            "abc",
            "",
            "m",
            listOf(
                ":100644 100644 1111111 1111111 R087",
                "a/old.txt",
                "b/new.txt",
                ":100644 000000 2222222 0000000 D",
                "gone.txt",
                ":100644 120000 3333333 4444444 T",
                "link"
            ),
            listOf("2\t1\t", "a/old.txt", "b/new.txt", "0\t4\tgone.txt", "1\t0\tlink")
        )
        val changes = parse(out).single().changes
        assertThat(changes.map { it.changeType }).containsExactly(
            ChangeType.RENAMED,
            ChangeType.DELETED,
            ChangeType.MODIFIED
        )
        assertThat(changes[0].oldPath).isEqualTo("a/old.txt")
        assertThat(changes[0].path).isEqualTo("b/new.txt")
        assertThat(changes[1].linesDeleted).isEqualTo(4)
    }

    @Test
    fun `the parser reads commits without files between commits with files`() {
        val out = record("c1", "p", "one", listOf(":000000 100644 0 1 A", "a.txt"), listOf("1\t0\ta.txt")) +
            record("c2", "p", "two", emptyList(), emptyList()) +
            record("c3", "p q", "three", listOf(":100644 100644 1 2 M", "b.txt"), listOf("0\t0\tb.txt"))
        val commits = parse(out)
        assertThat(commits.map { it.sha }).containsExactly("c1", "c2", "c3")
        assertThat(commits.map { it.changes.size }).containsExactly(1, 0, 1)
        assertThat(commits[2].isMerge).isTrue()
    }

    @Test
    fun `a tab in a path does not move the counts`() {
        val out = record("c1", "p", "m", listOf(":100644 100644 1 2 M", "a\tb.txt"), listOf("5\t2\ta\tb.txt"))
        val change = parse(out).single().changes.single()
        assertThat(change.path).isEqualTo("a\tb.txt")
        assertThat(change.linesAdded).isEqualTo(5)
        assertThat(change.linesDeleted).isEqualTo(2)
    }

    @Test
    fun `a message with carriage returns has plain line ends`() {
        val out = record("c1", "p", "subject\r\n\r\nbody\rlast", emptyList(), emptyList())
        assertThat(parse(out).single().message).isEqualTo("subject\n\nbody\nlast")
    }

    @Test
    fun `a record that is cut off or does not fit is an error that says so`() {
        val whole = record("c1", "p", "m", listOf(":100644 100644 1 2 M", "a.txt"), listOf("1\t0\ta.txt"))
        assertThrows<GitException> { parse(whole.dropLast(8)) }
        assertThrows<GitException> { parse("no marker\u0000") }
        val shifted = record("c1", "p", "m", listOf(":100644 100644 1 2 M", "a.txt"), listOf("1\t0\tother.txt"))
        assertThat(assertThrows<GitException> { parse(shifted) }.message).contains("do not belong to a.txt")
        val unknown = record("c1", "p", "m", listOf(":100644 100644 1 2 X", "a.txt"), listOf("1\t0\ta.txt"))
        assertThat(assertThrows<GitException> { parse(unknown) }.message).contains("'X'")
    }
}

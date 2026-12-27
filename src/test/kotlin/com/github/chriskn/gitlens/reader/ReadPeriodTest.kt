package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.Instant
import java.time.LocalDate

class ReadPeriodTest {

    private val tip = LocalDate.parse("2026-03-31")

    @Test
    fun `without since and until the period ends at the tip and reads everything`() {
        val period = ReadPeriod.resolve(tip, null, null)
        assertThat(period.start).isNull()
        assertThat(period.end).isEqualTo(tip)
        assertThat(period.window.since).isNull()
        assertThat(period.window.until).isNull()
    }

    @Test
    fun `a since duration counts back from the tip and starts at midnight UTC`() {
        val period = ReadPeriod.resolve(tip, "30d", null)
        assertThat(period.start).isEqualTo(LocalDate.parse("2026-03-01"))
        assertThat(period.window.since).isEqualTo(Instant.parse("2026-03-01T00:00:00Z"))
        assertThat(period.window.until).isNull()
    }

    @Test
    fun `an until date includes its whole UTC day`() {
        val period = ReadPeriod.resolve(tip, null, "2026-03-15")
        assertThat(period.end).isEqualTo(LocalDate.parse("2026-03-15"))
        assertThat(period.window.until).isEqualTo(Instant.parse("2026-03-15T23:59:59Z"))
    }

    @Test
    fun `an until date after the tip ends the period at the tip and still limits the commits`() {
        val period = ReadPeriod.resolve(tip, null, "2027-01-01")
        assertThat(period.end).isEqualTo(tip)
        assertThat(period.window.until).isEqualTo(Instant.parse("2027-01-01T23:59:59Z"))
    }

    @Test
    fun `a since date after the end is an empty period`() {
        val e = assertThrows<EmptyReadPeriodException> { ReadPeriod.resolve(tip, "2026-03-20", "2026-03-10") }
        assertThat(e.message).isEqualTo(
            "The read period is empty: since (2026-03-20) is after the end of the period (2026-03-10)."
        )
    }

    @Test
    fun `a since at or before 1970 reads the whole history`(@TempDir dir: Path, @TempDir tmp: Path) {
        TestRepo.twoCommits(dir)
        for ((name, since) in listOf("epoch" to "1970-01-01", "sixty-years" to "60y")) {
            val out = tmp.resolve(name)

            CliRun.analyse(tmp.resolve("home"), dir, out, "--since", since, "--blame")

            assertThat(CliRun.summary(out).text("totalCommitsScanned")).describedAs(since).isEqualTo("2")
            assertThat(CliRun.rows(out, "classes").single().text("commits")).describedAs(since).isEqualTo("2")
        }
    }

    /** A branch that was still open on 2025-01-05 and is merged later. */
    private fun repoWithOpenBranch(dir: Path): TestRepo {
        val repo = TestRepo(dir)
        fun source(name: String) = mapOf("p/$name.java" to "package p;\nclass $name {}\n")
        repo.commit("foo", source("Foo"), date = "2025-01-01T10:00:00Z")
        repo.git("branch", "side")
        repo.commit("bar", source("Bar"), date = "2025-01-03T10:00:00Z")
        repo.git("checkout", "-q", "side")
        repo.commit("side", source("Side"), date = "2025-01-04T10:00:00Z")
        repo.git("checkout", "-q", "main")
        repo.git("merge", "-q", "--no-ff", "side", "-m", "merge", date = "2025-01-10T10:00:00Z")
        return repo
    }

    @Test
    fun `until takes the files and commits of the analysed branch only`(@TempDir dir: Path, @TempDir tmp: Path) {
        repoWithOpenBranch(dir)
        val out = tmp.resolve("out")

        CliRun.analyse(tmp.resolve("home"), dir, out, "--until", "2025-01-05")

        assertThat(CliRun.rows(out, "classes").map { it.text("class") }).containsExactlyInAnyOrder("p.Foo", "p.Bar")
        assertThat(CliRun.summary(out).text("totalCommitsScanned")).isEqualTo("2")
    }

    @Test
    fun `with until the summary names the commit whose files are described`(@TempDir dir: Path, @TempDir tmp: Path) {
        val repo = TestRepo(dir)
        val old = repo.commit("foo", mapOf("p/Foo.java" to "class Foo {}\n"), date = "2025-01-01T10:00:00Z")
        repo.commit("bar", mapOf("p/Bar.java" to "class Bar {}\n"), date = "2025-02-01T10:00:00Z")
        val out = tmp.resolve("out")

        CliRun.analyse(tmp.resolve("home"), dir, out, "--until", "2025-01-05")

        assertThat(CliRun.summary(out).text("gitCommitSha")).isEqualTo(old)
    }

    @Test
    fun `an until before the first commit is reported and ends with exit code 1`(
        @TempDir dir: Path,
        @TempDir tmp: Path
    ) {
        TestRepo.twoCommits(dir)

        val run = CliRun.run("-i", dir.toString(), "-o", tmp.resolve("out").toString(), "--until", "2020-01-01")

        assertThat(run.exit).isEqualTo(1)
        assertThat(run.out + run.err).contains("No commit up to 2020-01-01")
    }
}

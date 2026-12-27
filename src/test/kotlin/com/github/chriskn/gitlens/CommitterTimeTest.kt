package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.fixtures.TestRepo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/**
 * Which time of a commit decides what. The period, `readPeriodEnd` and the ages follow the committer date; the hour
 * of the day, the day of the week and the dates of the people follow the author date and the author's offset. The
 * author dates of the repository are far from the committer dates, so a run on the wrong time gives other values.
 */
class CommitterTimeTest {

    private val clock = Clock.fixed(Instant.parse("2026-11-26T12:00:00Z"), ZoneOffset.UTC)
    private var oldHome: String? = null

    @BeforeEach
    fun isolateHome(@TempDir tmp: Path) {
        oldHome = System.getProperty("gitlens.home")
        System.setProperty("gitlens.home", tmp.resolve("home").toString())
    }

    @AfterEach
    fun restoreHome() {
        if (oldHome != null) System.setProperty("gitlens.home", oldHome!!) else System.clearProperty("gitlens.home")
    }

    private fun run(vararg args: String): Int {
        val oldOut = System.out
        val oldErr = System.err
        System.setOut(PrintStream(ByteArrayOutputStream(), true, Charsets.UTF_8))
        System.setErr(PrintStream(ByteArrayOutputStream(), true, Charsets.UTF_8))
        try {
            return runCli(GitlensCommand(clock), args.toList())
        } finally {
            System.setOut(oldOut)
            System.setErr(oldErr)
        }
    }

    private fun lines(path: Path) = Files.readString(path).replace("\r\n", "\n").lines().filter { it.isNotEmpty() }

    /**
     * Ann adds `A` (Saturday 10 January), then `M` (Saturday 03:00 UTC as author, Monday 12:00 UTC as committer); Bob
     * adds `C` at 03:30 in Tokyo on Tuesday, which is Monday 18:30 UTC, and wrote it on Friday 2 January at 15:30 in
     * Tokyo.
     */
    private fun repo(dir: Path): TestRepo {
        val repo = TestRepo(dir)
        repo.commit(
            "feat: a",
            mapOf("src/p/A.java" to "package p;\nclass A {}\n"),
            author = "Ann",
            email = "ann@x.test",
            date = "2026-01-10T10:00:00Z",
            committer = TestRepo.Committer(date = "2026-03-02T10:00:00Z")
        )
        repo.commit(
            "feat: m",
            mapOf("src/p/M.java" to "package p;\nclass M {}\n"),
            author = "Ann",
            email = "ann@x.test",
            date = "2026-03-07T03:00:00Z",
            committer = TestRepo.Committer(date = "2026-03-09T12:00:00Z")
        )
        repo.commit(
            "feat: c",
            mapOf("src/p/C.java" to "package p;\nclass C {}\n"),
            author = "Bob",
            email = "bob@x.test",
            date = "2026-01-02T15:30:00+0900",
            committer = TestRepo.Committer(date = "2026-03-17T03:30:00+0900")
        )
        return repo
    }

    private fun analyse(repo: TestRepo, out: Path, vararg more: String) {
        val args = listOf(
            "-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv,json",
            "--insights", "authors,churn_size,author_graphs", *more
        )
        assertThat(run(*args.toTypedArray())).isEqualTo(0)
    }

    @Test
    fun `the end of the period is the committer date of the tip`(@TempDir dir: Path, @TempDir out: Path) {
        analyse(repo(dir), out)
        assertThat(Files.readString(out.resolve("json/gitlens_summary.json")).replace(" ", "")).contains(
            "\"readPeriodEnd\":\"2026-03-16\""
        )
    }

    @Test
    fun `the days since the last change count from the committer date`(@TempDir dir: Path, @TempDir out: Path) {
        analyse(repo(dir), out)
        val rows = lines(out.resolve("csv/gitlens_insight_churn_size.csv")).drop(1)
        fun daysOf(fqn: String) = rows.single { it.startsWith("$fqn,") }.split(",")[4]
        assertThat(daysOf("p.A")).isEqualTo("14")
        assertThat(daysOf("p.M")).isEqualTo("7")
        assertThat(daysOf("p.C")).isEqualTo("0")
    }

    @Test
    fun `the first and last date of an author are author dates in UTC`(@TempDir dir: Path, @TempDir out: Path) {
        analyse(repo(dir), out)
        assertThat(lines(out.resolve("csv/gitlens_insight_authors.csv")).drop(1)).containsExactly(
            "Ann,2026-01-10,2026-03-07,2,2,false",
            "Bob,2026-01-02,2026-01-02,1,1,false"
        )
    }

    @Test
    fun `since reads the commits by committer date`(@TempDir dir: Path, @TempDir out: Path) {
        analyse(repo(dir), out, "--since", "2026-03-03")
        assertThat(lines(out.resolve("csv/gitlens_insight_authors.csv")).drop(1)).containsExactly(
            "Ann,2026-03-07,2026-03-07,1,1,false",
            "Bob,2026-01-02,2026-01-02,1,1,false"
        )
    }

    @Test
    fun `until reads the commits by committer date`(@TempDir dir: Path, @TempDir out: Path) {
        analyse(repo(dir), out, "--until", "2026-03-10")
        assertThat(lines(out.resolve("csv/gitlens_insight_authors.csv")).drop(1)).containsExactly(
            "Ann,2026-01-10,2026-03-07,2,2,false"
        )
    }

    @Test
    fun `late night and weekend follow the author's local time`(@TempDir dir: Path, @TempDir out: Path) {
        analyse(repo(dir), out)
        val rows = lines(out.resolve("csv/gitlens_insight_late_night_commits.csv")).drop(1)
        assertThat(rows).containsExactly("Ann,2,1,0.500,2", "Bob,1,0,0.000,0")
    }
}

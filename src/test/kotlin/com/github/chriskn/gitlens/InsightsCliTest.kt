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

/** The insight files of a run: which ones are written, in which formats, and what the summary says about them. */
class InsightsCliTest {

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

    private fun text(path: Path) = Files.readString(path).replace("\r\n", "\n")

    @Test
    fun `the standard insights are written next to the tables and named in the summary`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(
            run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv,json")
        ).isEqualTo(0)
        assertThat(out.resolve("csv/gitlens_insight_churn_size.csv")).isRegularFile()
        assertThat(out.resolve("json/gitlens_insight_churn_size.json")).isRegularFile()
        assertThat(out.resolve("csv/gitlens_insight_repeat_offenders.csv")).isRegularFile()
        assertThat(out.resolve("csv/gitlens_insight_bugfix_storms.csv")).isRegularFile()
        val csv = text(out.resolve("csv/gitlens_insight_churn_size.csv")).lines()
        assertThat(
            csv[0]
        ).isEqualTo(
            "Class,Package,Lines of Code,Commits,Days Since Last Change,Mean Days Between Changes,Stable Class," +
                "Churn Size Score,Churn Size Rank,Avg Commit Risk Score,Max Commit Risk Score"
        )
        assertThat(csv[1]).startsWith("a.Invoice,a,").contains(",2,")
        assertThat(
            text(out.resolve("json/gitlens_summary.json"))
        ).containsPattern(
            "\"insightsRun\":\\s*\\[\\s*\"churn_size\",\\s*\"repeat_offenders\",\\s*\"bugfix_storms\"," +
                "\\s*\"commit_risk\""
        )
    }

    @Test
    fun `the work insights are written by default and the join table has the contract header`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv")).isEqualTo(0)
        val names = out.resolve("csv").toFile().list()!!.filter { it.startsWith("gitlens_insight_") }.sorted()
        assertThat(names).containsExactly(
            "gitlens_insight_author_graph.csv",
            "gitlens_insight_authors.csv",
            "gitlens_insight_bugfix_storms.csv",
            "gitlens_insight_churn_size.csv",
            "gitlens_insight_commit_classes.csv",
            "gitlens_insight_commit_messages.csv",
            "gitlens_insight_commit_risk.csv",
            "gitlens_insight_cross_owner_changes.csv",
            "gitlens_insight_feature_classes.csv",
            "gitlens_insight_feature_commits.csv",
            "gitlens_insight_features.csv",
            "gitlens_insight_late_night_commits.csv",
            "gitlens_insight_repeat_offenders.csv",
        )
        assertThat(
            text(out.resolve("csv/gitlens_insight_feature_classes.csv")).lines()[0]
        ).isEqualTo("Issue Key,Class,Package,Commits")
        assertThat(
            text(out.resolve("csv/gitlens_insight_commit_risk.csv")).lines().filter { it.isNotEmpty() }
        ).hasSize(3)
        assertThat(
            text(out.resolve("csv/gitlens_insight_authors.csv")).lines().drop(1).filter {
                it.isNotEmpty()
            }.map { it.substringBefore(",") }
        ).contains("Other Author")
    }

    @Test
    fun `insights none writes no insight file and an empty insightsRun`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--insights", "none", "-f", "csv")).isEqualTo(0)
        assertThat(out.resolve("csv").toFile().list()!!.filter { it.startsWith("gitlens_insight_") }).isEmpty()
        assertThat(text(out.resolve("json/gitlens_summary.json"))).containsPattern("\"insightsRun\":\\s*\\[\\s*\\]")
    }

    @Test
    fun `blame adds ownership, truck factor and history risk and fills the blame columns`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(
            run("-i", repo.dir.toString(), "-o", out.toString(), "--blame", "--anonymize", "off", "-f", "csv")
        ).isEqualTo(0)
        val owner = text(out.resolve("csv/gitlens_insight_ownership_doa.csv")).lines()
        assertThat(
            owner[0]
        ).isEqualTo(
            "Class,Package,File Path,DoA Main Author,DoA Main Author Value,DoA Author Count,DoA Authors," +
                "DoA Main Author Inactive,Single Author File,Blame Minor Contributors,Blame Lines"
        )
        val invoice = owner.first { it.startsWith("a.Invoice,") }.split(",")
        assertThat(invoice[10].toInt()).isGreaterThan(0)
        assertThat(text(out.resolve("csv/gitlens_insight_truck_factor.csv"))).contains("PROJECT,(project),")
        assertThat(
            text(out.resolve("csv/gitlens_insight_history_risk_score.csv")).lines()[1]
        ).startsWith("a.Invoice,a,")
        assertThat(
            text(out.resolve("json/gitlens_summary.json"))
        ).contains("\"ownership_doa\"", "\"history_risk_score\"")
        assertThat(
            Files.list(Path.of(System.getProperty("gitlens.home"), "cache")).use { s ->
                s.map {
                    it.fileName.toString()
                }.toList()
            }
        ).anyMatch { it.startsWith("blame-") }
    }

    @Test
    fun `with no cache no blame cache file is written`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(
            run("-i", repo.dir.toString(), "-o", out.toString(), "--blame", "--no-cache", "-f", "csv")
        ).isEqualTo(0)
        val cache = Path.of(System.getProperty("gitlens.home"), "cache")
        assertThat(
            if (Files.isDirectory(cache)) {
                Files.list(cache).use { s ->
                    s.map {
                        it.fileName.toString()
                    }.toList()
                }
            } else {
                emptyList()
            }
        ).noneMatch { it.startsWith("blame-") }
    }

    @Test
    fun `a pseudonymized blame run has no names in the ownership file`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(
            run("-i", repo.dir.toString(), "-o", out.toString(), "--blame", "-f", "csv,json,xlsx,html")
        ).isEqualTo(0)
        val owner = text(out.resolve("csv/gitlens_insight_ownership_doa.csv"))
        assertThat(owner).contains("author-").doesNotContain("example.test")
    }

    @Test
    fun `a chosen insight replaces the standard set`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(
            run("-i", repo.dir.toString(), "-o", out.toString(), "--insights", "bugfix_storms", "-f", "csv")
        ).isEqualTo(0)
        assertThat(
            relativeFiles(out).filter {
                it.startsWith("csv/gitlens_insight_")
            }
        ).containsExactly("csv/gitlens_insight_bugfix_storms.csv")
    }

    @Test
    fun `insights appear in the workbook and the html report`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "xlsx,html")).isEqualTo(0)
        assertThat(text(out.resolve("html/index.html"))).contains("data/insight_churn_size.js")
        assertThat(text(out.resolve("html/data/insight_churn_size.js"))).contains("\"available\":true", "a.Invoice")
        org.apache.poi.xssf.usermodel.XSSFWorkbook(Files.newInputStream(out.resolve("gitlens_report.xlsx"))).use { wb ->
            assertThat(
                (0 until wb.numberOfSheets).map {
                    wb.getSheetName(it)
                }
            ).contains("insight_churn_size", "insight_repeat_offenders", "insight_bugfix_storms")
        }
    }
}

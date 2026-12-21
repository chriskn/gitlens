package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.fixtures.TestRepo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class CommandLineTest {

    private val clock = Clock.fixed(Instant.parse("2026-11-26T12:00:00Z"), ZoneOffset.UTC)

    private class Result(val exit: Int, val out: String, val err: String) {
        val all: String get() = out + err
    }

    private fun run(vararg args: String): Result {
        val oldOut = System.out
        val oldErr = System.err
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        System.setOut(PrintStream(out, true, Charsets.UTF_8))
        System.setErr(PrintStream(err, true, Charsets.UTF_8))
        try {
            val exit = runCli(GitlensCommand(clock), args.toList())
            return Result(exit, out.toString(Charsets.UTF_8), err.toString(Charsets.UTF_8))
        } finally {
            System.setOut(oldOut)
            System.setErr(oldErr)
        }
    }

    private fun summary(out: Path): JsonObject = Json.parseToJsonElement(
        Files.readString(out.resolve("gitlens_summary.json"))
    ).jsonObject

    // ------------------------------------------------------------------ exit codes

    @Test
    fun `a missing input is a usage error with exit code 2`(@TempDir out: Path) {
        val r = run("-o", out.toString())
        assertThat(r.exit).isEqualTo(2)
        assertThat(r.all.contains("--input")).describedAs("%s", r.all).isTrue()
    }

    @Test
    fun `a missing output is a usage error with exit code 2`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val r = run("-i", repo.dir.toString())
        assertThat(r.exit).isEqualTo(2)
        assertThat(r.all.contains("--output")).describedAs("%s", r.all).isTrue()
    }

    @Test
    fun `an input path that does not exist is exit code 2`(@TempDir out: Path) {
        assertThat(run("-i", out.resolve("nope").toString(), "-o", out.toString()).exit).isEqualTo(2)
    }

    @Test
    fun `an invalid duration on the command line is exit code 2 and names the value`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = TestRepo.twoCommits(dir)
        val r = run("-i", repo.dir.toString(), "-o", out.toString(), "-s", "2 months")
        assertThat(r.exit).isEqualTo(2)
        assertThat(r.all.contains("2 months")).describedAs("%s", r.all).isTrue()
    }

    @Test
    fun `an invalid pattern on the command line is exit code 2`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(
            run("-i", repo.dir.toString(), "-o", out.toString(), "--bugfix-pattern", "(unclosed").exit
        ).isEqualTo(2)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--issue-key-pattern", "[").exit).isEqualTo(2)
    }

    @Test
    fun `an unknown format or insight is exit code 2`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "xml").exit).isEqualTo(2)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--insights", "hotspots").exit).isEqualTo(2)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "maybe").exit).isEqualTo(2)
    }

    @Test
    fun `a configuration file that does not exist is exit code 2`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(
            run("-i", repo.dir.toString(), "-o", out.toString(), "-c", out.resolve("nope.yml").toString()).exit
        ).isEqualTo(2)
    }

    @Test
    fun `an invalid configuration is exit code 1 and names the key`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        Files.writeString(repo.dir.resolve("gitlens.yml"), "analysis:\n  sinc: 6m\n")
        val r = run("-i", repo.dir.toString(), "-o", out.toString())
        assertThat(r.exit).isEqualTo(1)
        assertThat(r.err.contains("sinc")).describedAs("%s", r.err).isTrue()
        assertThat(!Files.exists(out.resolve("gitlens_summary.json"))).isTrue()
    }

    @Test
    fun `the older format name excel is an unknown format and the message names xlsx`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = TestRepo.twoCommits(dir)
        val r = run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "excel")
        assertThat(r.exit).isEqualTo(2)
        assertThat(r.err.contains("xlsx")).describedAs("%s", r.err).isTrue()
    }

    @Test
    fun `a directory that is not a repository is exit code 1`(@TempDir dir: Path, @TempDir out: Path) {
        val r = run("-i", dir.toString(), "-o", out.toString())
        assertThat(r.exit).isEqualTo(1)
        assertThat(r.err.contains("git")).describedAs("%s", r.err).isTrue()
    }

    @Test
    fun `an unknown branch is exit code 1`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "-b", "does-not-exist").exit).isEqualTo(1)
    }

    @Test
    fun `xlsx and html are written next to the other formats`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        val r = run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv,xlsx,html")
        assertThat(r.exit).isEqualTo(0)
        assertThat(out.resolve("gitlens_report.xlsx")).isRegularFile()
        assertThat(out.resolve("gitlens_report.html")).isRegularFile()
        assertThat(out.resolve("gitlens_classes.json")).doesNotExist()
    }

    @Test
    fun `a since after the end of the period is exit code 1`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "-s", "2026-12-01").exit).isEqualTo(1)
    }

    @Test
    fun `help and version are exit code 0`() {
        assertThat(run("--help").exit).isEqualTo(0)
        assertThat(run("--version").exit).isEqualTo(0)
        assertThat(run("scan", "--help").exit).isEqualTo(0)
    }

    // ------------------------------------------------------------------ the files

    @Test
    fun `a run without insights writes the summary, the four tables and the legend`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = TestRepo.twoCommits(dir)
        val r = run("-i", repo.dir.toString(), "-o", out.toString(), "--insights", "none")
        assertThat(r.exit).describedAs("%s", r.all).isEqualTo(0)
        val names = Files.list(out).use { s -> s.map { it.fileName.toString() }.sorted().toList() }
        assertThat(names).isEqualTo(
            listOf(
                "gitlens_change_coupling_classes.csv", "gitlens_change_coupling_classes.json",
                "gitlens_change_coupling_packages.csv", "gitlens_change_coupling_packages.json",
                "gitlens_classes.csv",
                "gitlens_classes.json",
                "gitlens_metrics_legend.csv",
                "gitlens_metrics_legend.json",
                "gitlens_packages.csv", "gitlens_packages.json", "gitlens_summary.json",
            )
        )
    }

    @Test
    fun `only the requested format is written, the summary always`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertThat(
            run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv", "--insights", "none").exit
        ).isEqualTo(0)
        val names = Files.list(out).use { s -> s.map { it.fileName.toString() }.toList() }
        assertThat(names).contains("gitlens_summary.json")
        assertThat(names.none { it.endsWith(".json") && it != "gitlens_summary.json" }).isTrue()
        assertThat(names.size).isEqualTo(6)
    }

    @Test
    fun `the tables carry the contract header and the one class of the fixture`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = TestRepo.twoCommits(dir)
        run("-i", repo.dir.toString(), "-o", out.toString())
        val csv = Files.readString(out.resolve("gitlens_classes.csv"))
        assertThat(csv).startsWith("class_fqn,package_name,repo_path,commit_count_total,")
        assertThat(csv.lines().filter { it.isNotEmpty() }.size).isEqualTo(2)
        assertThat(
            csv.lines()[1].startsWith("a.Invoice,a,src/main/java/a/Invoice.java,2,2,")
        ).describedAs("%s", csv).isTrue()
        // The change coupling tables stay empty until Phase 12.
        assertThat(
            Json.parseToJsonElement(
                Files.readString(out.resolve("gitlens_change_coupling_packages.json"))
            ).jsonObject["rows"]!!.jsonArray.size
        ).isEqualTo(0)
    }

    @Test
    fun `the summary names the commit, the branch, the period and the tool`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        run("-i", repo.dir.toString(), "-o", out.toString())
        val s = summary(out)
        assertThat(s["git_commit_sha"]!!.jsonPrimitive.content).isEqualTo(repo.head())
        assertThat(s["branch"]!!.jsonPrimitive.content).isEqualTo("HEAD")
        assertThat(s["analysis_timestamp"]!!.jsonPrimitive.content).isEqualTo("2026-11-26T12:00:00Z")
        assertThat(s["window_start_date"]).isEqualTo(JsonNull)
        assertThat(s["window_end_date"]!!.jsonPrimitive.content).isEqualTo("2026-03-31")
        assertThat(s["schema_version"]!!.jsonPrimitive.content).isEqualTo("1")
        assertThat(s["anonymization_mode"]!!.jsonPrimitive.content).isEqualTo("pseudonymize")
        assertThat(s["config_hash"]!!.jsonPrimitive.content.length).isEqualTo(64)
        assertThat(s["bugfix_pattern_count"]!!.jsonPrimitive.content).isEqualTo("3")
        assertThat(
            s["insights_run"]!!.jsonArray.map { it.jsonPrimitive.content }
        ).containsExactly(
            "churn_size",
            "repeat_offenders",
            "bugfix_storms",
            "commit_risk",
            "commit_messages",
            "features",
            "authors",
            "author_graphs"
        )
        assertThat(
            s["config"]!!.jsonObject["analysis"]!!.jsonObject["activeAuthorPeriod"]!!.jsonPrimitive.content
        ).isEqualTo("2m")
    }

    @Test
    fun `since counts back from the analysed commit and not from the clock`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "-s", "6m")
        assertThat(summary(out)["window_start_date"]!!.jsonPrimitive.content).isEqualTo("2025-09-30")
        run("-i", repo.dir.toString(), "-o", out.toString(), "-s", "1m")
        assertThat(summary(out)["window_start_date"]!!.jsonPrimitive.content).isEqualTo("2026-02-28")
        run("-i", repo.dir.toString(), "-o", out.toString(), "-s", "2025-01-15")
        assertThat(summary(out)["window_start_date"]!!.jsonPrimitive.content).isEqualTo("2025-01-15")
    }

    @Test
    fun `until before the tip ends the period earlier`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "--until", "2025-12-31")
        assertThat(summary(out)["window_end_date"]!!.jsonPrimitive.content).isEqualTo("2025-12-31")
    }

    @Test
    fun `a branch or commit can be chosen`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        val first = repo.git("rev-list", "--max-parents=0", "HEAD").trim()
        run("-i", repo.dir.toString(), "-o", out.toString(), "-b", first)
        val s = summary(out)
        assertThat(s["git_commit_sha"]!!.jsonPrimitive.content).isEqualTo(first)
        assertThat(s["window_end_date"]!!.jsonPrimitive.content).isEqualTo("2025-03-31")
    }

    // ------------------------------------------------------------------ precedence

    @Test
    fun `the command line wins over gitlens yml in the input directory`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        Files.writeString(
            repo.dir.resolve("gitlens.yml"),
            "analysis:\n  since: 1m\nfilters:\n  bugfixPatterns:\n    - 'one'\n    - 'two'\n"
        )
        run("-i", repo.dir.toString(), "-o", out.toString())
        assertThat(summary(out)["window_start_date"]!!.jsonPrimitive.content).isEqualTo("2026-02-28")
        assertThat(summary(out)["bugfix_pattern_count"]!!.jsonPrimitive.content).isEqualTo("2")
        run("-i", repo.dir.toString(), "-o", out.toString(), "-s", "6m", "--bugfix-pattern", "x")
        assertThat(summary(out)["window_start_date"]!!.jsonPrimitive.content).isEqualTo("2025-09-30")
        assertThat(summary(out)["bugfix_pattern_count"]!!.jsonPrimitive.content).isEqualTo("1")
    }

    @Test
    fun `the insights option replaces the set and blame adds two`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        fun enabled() = summary(
            out
        )["config"]!!.jsonObject["insights"]!!.jsonObject["enabled"]!!.jsonArray.map { it.jsonPrimitive.content }
        run("-i", repo.dir.toString(), "-o", out.toString(), "--insights", "none")
        assertThat(enabled()).isEqualTo(emptyList<String>())
        run("-i", repo.dir.toString(), "-o", out.toString(), "--insights", "features,authors")
        assertThat(enabled()).isEqualTo(listOf("features", "authors"))
        run("-i", repo.dir.toString(), "-o", out.toString(), "--insights", "features", "--blame")
        assertThat(enabled()).isEqualTo(listOf("features", "ownership_doa", "history_risk_score"))
    }

    @Test
    fun `an explicit configuration file is used`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        val file = Files.writeString(out.resolve("custom.yml"), "analysis:\n  activeAuthorPeriod: 8w\n")
        run("-i", repo.dir.toString(), "-o", out.resolve("result").toString(), "-c", file.toString())
        assertThat(
            summary(
                out.resolve("result")
            )["config"]!!.jsonObject["analysis"]!!.jsonObject["activeAuthorPeriod"]!!.jsonPrimitive.content
        ).isEqualTo("8w")
    }

    @Test
    fun `the configuration hash follows the effective configuration`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        run("-i", repo.dir.toString(), "-o", out.resolve("a").toString())
        run("-i", repo.dir.toString(), "-o", out.resolve("b").toString())
        run("-i", repo.dir.toString(), "-o", out.resolve("c").toString(), "-s", "6m")
        val a = summary(out.resolve("a"))["config_hash"]!!.jsonPrimitive.content
        val b = summary(out.resolve("b"))["config_hash"]!!.jsonPrimitive.content
        val c = summary(out.resolve("c"))["config_hash"]!!.jsonPrimitive.content
        assertThat(b).isEqualTo(a)
        assertThat(a != c).isTrue()
    }

    // ------------------------------------------------------------------ determinism

    @Test
    fun `two runs with the same clock write byte equal files`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        val first = out.resolve("one")
        val second = out.resolve("two")
        run("-i", repo.dir.toString(), "-o", first.toString())
        run("-i", repo.dir.toString(), "-o", second.toString())
        Files.list(first).use { s ->
            s.forEach { f ->
                assertThat(
                    Files.readAllBytes(f).contentEquals(Files.readAllBytes(second.resolve(f.fileName)))
                ).describedAs("%s", f.fileName.toString()).isTrue()
            }
        }
    }

    @Test
    fun `the output directory is created when missing`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        val target = out.resolve("deep/er/result")
        assertThat(run("-i", repo.dir.toString(), "-o", target.toString()).exit).isEqualTo(0)
        assertThat(Files.exists(target.resolve("gitlens_summary.json"))).isTrue()
    }
}

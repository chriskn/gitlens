package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.fixtures.TestRepo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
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

    private fun summary(out: Path): JsonObject = Json.parseToJsonElement(Files.readString(out.resolve("gitlens_summary.json"))).jsonObject

    // ------------------------------------------------------------------ exit codes

    @Test
    fun `a missing input is a usage error with exit code 2`(@TempDir out: Path) {
        val r = run("-o", out.toString())
        assertEquals(2, r.exit)
        assertTrue(r.all.contains("--input"), r.all)
    }

    @Test
    fun `a missing output is a usage error with exit code 2`(@TempDir dir: Path) {
        val repo = TestRepo.twoCommits(dir)
        val r = run("-i", repo.dir.toString())
        assertEquals(2, r.exit)
        assertTrue(r.all.contains("--output"), r.all)
    }

    @Test
    fun `an input path that does not exist is exit code 2`(@TempDir out: Path) {
        assertEquals(2, run("-i", out.resolve("nope").toString(), "-o", out.toString()).exit)
    }

    @Test
    fun `an invalid duration on the command line is exit code 2 and names the value`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        val r = run("-i", repo.dir.toString(), "-o", out.toString(), "-s", "2 months")
        assertEquals(2, r.exit)
        assertTrue(r.all.contains("2 months"), r.all)
    }

    @Test
    fun `an invalid pattern on the command line is exit code 2`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertEquals(2, run("-i", repo.dir.toString(), "-o", out.toString(), "--bugfix-pattern", "(unclosed").exit)
        assertEquals(2, run("-i", repo.dir.toString(), "-o", out.toString(), "--issue-key-pattern", "[").exit)
    }

    @Test
    fun `an unknown format or insight is exit code 2`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertEquals(2, run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "xml").exit)
        assertEquals(2, run("-i", repo.dir.toString(), "-o", out.toString(), "--insights", "hotspots").exit)
        assertEquals(2, run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "maybe").exit)
    }

    @Test
    fun `a configuration file that does not exist is exit code 2`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertEquals(2, run("-i", repo.dir.toString(), "-o", out.toString(), "-c", out.resolve("nope.yml").toString()).exit)
    }

    @Test
    fun `an invalid configuration is exit code 1 and names the key`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        Files.writeString(repo.dir.resolve("gitlens.yml"), "analysis:\n  sinc: 6m\n")
        val r = run("-i", repo.dir.toString(), "-o", out.toString())
        assertEquals(1, r.exit)
        assertTrue(r.err.contains("sinc"), r.err)
        assertTrue(!Files.exists(out.resolve("gitlens_summary.json")))
    }

    @Test
    fun `a directory that is not a repository is exit code 1`(@TempDir dir: Path, @TempDir out: Path) {
        val r = run("-i", dir.toString(), "-o", out.toString())
        assertEquals(1, r.exit)
        assertTrue(r.err.contains("git"), r.err)
    }

    @Test
    fun `an unknown branch is exit code 1`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertEquals(1, run("-i", repo.dir.toString(), "-o", out.toString(), "-b", "does-not-exist").exit)
    }

    @Test
    fun `excel and html are written next to the other formats`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        val r = run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv,excel,html")
        assertThat(r.exit).isEqualTo(0)
        assertThat(out.resolve("gitlens_report.xlsx")).isRegularFile()
        assertThat(out.resolve("gitlens_report.html")).isRegularFile()
        assertThat(out.resolve("gitlens_classes.json")).doesNotExist()
    }

    @Test
    fun `a since after the end of the period is exit code 1`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertEquals(1, run("-i", repo.dir.toString(), "-o", out.toString(), "-s", "2026-12-01").exit)
    }

    @Test
    fun `help and version are exit code 0`() {
        assertEquals(0, run("--help").exit)
        assertEquals(0, run("--version").exit)
        assertEquals(0, run("scan", "--help").exit)
    }

    // ------------------------------------------------------------------ the files

    @Test
    fun `a run writes the summary and the eight tables`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        val r = run("-i", repo.dir.toString(), "-o", out.toString())
        assertEquals(0, r.exit, r.all)
        val names = Files.list(out).use { s -> s.map { it.fileName.toString() }.sorted().toList() }
        assertEquals(
            listOf(
                "gitlens_change_coupling_classes.csv", "gitlens_change_coupling_classes.json",
                "gitlens_change_coupling_packages.csv", "gitlens_change_coupling_packages.json",
                "gitlens_classes.csv", "gitlens_classes.json", "gitlens_packages.csv", "gitlens_packages.json",
                "gitlens_summary.json",
            ),
            names,
        )
    }

    @Test
    fun `only the requested format is written, the summary always`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv").exit)
        val names = Files.list(out).use { s -> s.map { it.fileName.toString() }.toList() }
        assertTrue(names.contains("gitlens_summary.json"))
        assertTrue(names.none { it.endsWith(".json") && it != "gitlens_summary.json" })
        assertEquals(5, names.size)
    }

    @Test
    fun `the tables carry the contract header and the one class of the fixture`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        run("-i", repo.dir.toString(), "-o", out.toString())
        val csv = Files.readString(out.resolve("gitlens_classes.csv"))
        assertTrue(csv.startsWith("class_fqn,package_name,repo_path,commit_count_total,"))
        assertEquals(2, csv.lines().filter { it.isNotEmpty() }.size)
        assertTrue(csv.lines()[1].startsWith("a.Invoice,a,src/main/java/a/Invoice.java,2,2,"), csv)
        // The change coupling tables stay empty until Phase 12.
        assertEquals(0, Json.parseToJsonElement(Files.readString(out.resolve("gitlens_change_coupling_packages.json"))).jsonObject["rows"]!!.jsonArray.size)
    }

    @Test
    fun `the summary names the commit, the branch, the period and the tool`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        run("-i", repo.dir.toString(), "-o", out.toString())
        val s = summary(out)
        assertEquals(repo.head(), s["git_commit_sha"]!!.jsonPrimitive.content)
        assertEquals("HEAD", s["branch"]!!.jsonPrimitive.content)
        assertEquals("2026-11-26T12:00:00Z", s["analysis_timestamp"]!!.jsonPrimitive.content)
        assertEquals(JsonNull, s["window_start_date"])
        assertEquals("2026-03-31", s["window_end_date"]!!.jsonPrimitive.content)
        assertEquals("1", s["schema_version"]!!.jsonPrimitive.content)
        assertEquals("pseudonymize", s["anonymization_mode"]!!.jsonPrimitive.content)
        assertEquals(64, s["config_hash"]!!.jsonPrimitive.content.length)
        assertEquals("3", s["bugfix_pattern_count"]!!.jsonPrimitive.content)
        assertEquals(0, s["insights_run"]!!.jsonArray.size)
        assertEquals("2m", s["config"]!!.jsonObject["analysis"]!!.jsonObject["activeAuthorPeriod"]!!.jsonPrimitive.content)
    }

    @Test
    fun `since counts back from the analysed commit and not from the clock`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "-s", "6m")
        assertEquals("2025-09-30", summary(out)["window_start_date"]!!.jsonPrimitive.content)
        run("-i", repo.dir.toString(), "-o", out.toString(), "-s", "1m")
        assertEquals("2026-02-28", summary(out)["window_start_date"]!!.jsonPrimitive.content)
        run("-i", repo.dir.toString(), "-o", out.toString(), "-s", "2025-01-15")
        assertEquals("2025-01-15", summary(out)["window_start_date"]!!.jsonPrimitive.content)
    }

    @Test
    fun `until before the tip ends the period earlier`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "--until", "2025-12-31")
        assertEquals("2025-12-31", summary(out)["window_end_date"]!!.jsonPrimitive.content)
    }

    @Test
    fun `a branch or commit can be chosen`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        val first = repo.git("rev-list", "--max-parents=0", "HEAD").trim()
        run("-i", repo.dir.toString(), "-o", out.toString(), "-b", first)
        val s = summary(out)
        assertEquals(first, s["git_commit_sha"]!!.jsonPrimitive.content)
        assertEquals("2025-03-31", s["window_end_date"]!!.jsonPrimitive.content)
    }

    // ------------------------------------------------------------------ precedence

    @Test
    fun `the command line wins over gitlens yml in the input directory`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        Files.writeString(repo.dir.resolve("gitlens.yml"), "analysis:\n  since: 1m\nfilters:\n  bugfixPatterns:\n    - 'one'\n    - 'two'\n")
        run("-i", repo.dir.toString(), "-o", out.toString())
        assertEquals("2026-02-28", summary(out)["window_start_date"]!!.jsonPrimitive.content)
        assertEquals("2", summary(out)["bugfix_pattern_count"]!!.jsonPrimitive.content)
        run("-i", repo.dir.toString(), "-o", out.toString(), "-s", "6m", "--bugfix-pattern", "x")
        assertEquals("2025-09-30", summary(out)["window_start_date"]!!.jsonPrimitive.content)
        assertEquals("1", summary(out)["bugfix_pattern_count"]!!.jsonPrimitive.content)
    }

    @Test
    fun `the insights option replaces the set and blame adds two`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        fun enabled() = summary(out)["config"]!!.jsonObject["insights"]!!.jsonObject["enabled"]!!.jsonArray.map { it.jsonPrimitive.content }
        run("-i", repo.dir.toString(), "-o", out.toString(), "--insights", "none")
        assertEquals(emptyList<String>(), enabled())
        run("-i", repo.dir.toString(), "-o", out.toString(), "--insights", "features,authors")
        assertEquals(listOf("features", "authors"), enabled())
        run("-i", repo.dir.toString(), "-o", out.toString(), "--insights", "features", "--blame")
        assertEquals(listOf("features", "ownership_doa", "history_risk_score"), enabled())
    }

    @Test
    fun `an explicit configuration file is used`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        val file = Files.writeString(out.resolve("custom.yml"), "analysis:\n  activeAuthorPeriod: 8w\n")
        run("-i", repo.dir.toString(), "-o", out.resolve("result").toString(), "-c", file.toString())
        assertEquals("8w", summary(out.resolve("result"))["config"]!!.jsonObject["analysis"]!!.jsonObject["activeAuthorPeriod"]!!.jsonPrimitive.content)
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
        assertEquals(a, b)
        assertTrue(a != c)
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
                assertTrue(Files.readAllBytes(f).contentEquals(Files.readAllBytes(second.resolve(f.fileName))), f.fileName.toString())
            }
        }
    }

    @Test
    fun `the output directory is created when missing`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = TestRepo.twoCommits(dir)
        val target = out.resolve("deep/er/result")
        assertEquals(0, run("-i", repo.dir.toString(), "-o", target.toString()).exit)
        assertTrue(Files.exists(target.resolve("gitlens_summary.json")))
    }
}

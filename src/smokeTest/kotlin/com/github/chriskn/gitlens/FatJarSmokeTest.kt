package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.fixtures.TestRepo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path
import java.util.concurrent.TimeUnit

private const val TIMEOUT_SECONDS = 120L

/** Output of the fat JAR run as a process. */
private class ProcessResult(val exitCode: Int, val stdout: String, val stderr: String)

/**
 * The packaged fat JAR (`build/libs/gitlens-<version>.jar`) started as a process: it fails when `Main-Class`, a service
 * file or a resource is missing, or when a run prints anything to stderr. The JAR comes from the `shadowJar` task
 * through system properties.
 */
class FatJarSmokeTest {

    private val fatJar = File(checkNotNull(System.getProperty("gitlens.fatJar")) { "gitlens.fatJar is not set" })
    private val version = checkNotNull(System.getProperty("gitlens.version")) { "gitlens.version is not set" }

    @TempDir
    lateinit var work: Path

    private var runs = 0

    private fun runFatJar(args: List<String>): ProcessResult {
        val java = File(System.getProperty("java.home"), "bin/java").path
        val run = runs++
        val stdout = work.resolve("stdout-$run.txt").toFile()
        val stderr = work.resolve("stderr-$run.txt").toFile()
        val process = ProcessBuilder(listOf(java, "-jar", fatJar.path) + args)
            .redirectOutput(stdout)
            .redirectError(stderr)
            .start()
        check(process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            "The fat JAR did not finish in $TIMEOUT_SECONDS s: $args"
        }
        return ProcessResult(process.exitValue(), stdout.readText(), stderr.readText())
    }

    @Test
    fun `the fat jar exists and --version prints the version of the build`() {
        assertThat(fatJar).isFile()

        val result = runFatJar(listOf("--version"))

        assertThat(result.exitCode).isEqualTo(ExitCode.OK)
        assertThat(result.stdout).contains(version)
        assertThat(result.stderr).isEmpty()
    }

    @Test
    fun `--help lists the options and prints nothing to stderr`() {
        val result = runFatJar(listOf("--help"))

        assertThat(result.exitCode).isEqualTo(ExitCode.OK)
        assertThat(result.stdout).contains("--input", "--output")
        assertThat(result.stderr).isEmpty()
    }

    @Test
    fun `names outside the code page of the system are UTF-8 in a file`() {
        val repo = TestRepo(work.resolve("names").also { it.toFile().mkdirs() })
        val name = "Łukasz Müller"
        repo.commit("a", mapOf("a.txt" to "1\n"), name, "l1@example.test", "2025-01-01T10:00:00Z")
        repo.commit("b", mapOf("a.txt" to "2\n"), name, "l2@example.test", "2025-01-02T10:00:00Z")

        val result = runFatJar(listOf("suggest-mailmap", "--input", repo.dir.toString()))

        assertThat(result.stdout).contains("$name <l1@example.test> $name <l2@example.test>")
    }

    @Test
    fun `a run on a repository writes the files and prints nothing to stderr`() {
        val repo = TestRepo.twoCommits(work.resolve("repo").also { it.toFile().mkdirs() })
        val out = work.resolve("out")

        val result = runFatJar(listOf("--input", repo.dir.toString(), "--output", out.toString()))

        assertThat(result.exitCode).isEqualTo(ExitCode.OK)
        assertThat(out).isNotEmptyDirectory()
        assertThat(result.stderr).isEmpty()
    }

    @Test
    fun `a run with every format and the blame writes every file and prints nothing to stderr`() {
        val repo = TestRepo.twoCommits(work.resolve("repo").also { it.toFile().mkdirs() })
        val out = work.resolve("out")

        val result = runFatJar(
            listOf("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv,json,xlsx,html", "--blame")
        )

        assertThat(result.exitCode).isEqualTo(ExitCode.OK)
        assertThat(result.stderr).isEmpty()
        val files = out.toFile().walkTopDown().filter { it.isFile }
            .associateBy { it.relativeTo(out.toFile()).invariantSeparatorsPath }
        assertThat(files.keys).contains(
            "csv/gitlens_classes.csv", "json/gitlens_classes.json", "csv/gitlens_packages.csv",
            "json/gitlens_summary.json", "csv/gitlens_metrics_legend.csv", "csv/gitlens_insight_ownership_doa.csv",
            "json/gitlens_insight_churn_size.json", "gitlens_report.xlsx", "html/index.html", "html/work-items.html",
            "html/assets/index.js", "html/assets/NOTICE", "html/data/classes.js", "html/data/trace.js"
        )
        assertThat(files.values.filter { it.length() == 0L }).isEmpty()
        assertThat(
            files.getValue("gitlens_report.xlsx").readBytes().take(2)
        ).containsExactly('P'.code.toByte(), 'K'.code.toByte())
        assertThat(files.getValue("html/index.html").readText()).contains("<title>Summary - GitLens</title>")
        // every file that a page names is in the folder
        val pages = files.filterKeys { it.startsWith("html/") && it.endsWith(".html") }
        assertThat(pages).hasSize(9)
        val named = Regex("(?:src|href)=\"((?:data|assets)/[^\"]+)\"")
        val used = pages.values.flatMap { page -> named.findAll(page.readText()).map { "html/" + it.groupValues[1] } }
        assertThat(files.keys).containsAll(used)
    }

    @Test
    fun `scan prints the numbers of the history`() {
        val repo = TestRepo.twoCommits(work.resolve("repo").also { it.toFile().mkdirs() })

        val result = runFatJar(listOf("scan", "-i", repo.dir.toString()))

        assertThat(result.exitCode).isEqualTo(ExitCode.OK)
        assertThat(result.stdout).contains("Commits    : 2", "Authors    : 2")
        assertThat(result.stderr).isEmpty()
    }

    @Test
    fun `diff compares two reports and check gives a verdict on one`() {
        val repo = TestRepo.twoCommits(work.resolve("repo").also { it.toFile().mkdirs() })
        val first = work.resolve("first")
        val second = work.resolve("second")
        for (out in listOf(first, second)) {
            val written = runFatJar(listOf("-i", repo.dir.toString(), "-o", out.toString(), "--blame"))
            assertThat(written.exitCode).isEqualTo(ExitCode.OK)
        }

        val diff = runFatJar(listOf("diff", first.toString(), second.toString()))
        val check = runFatJar(listOf("check", "-i", second.toString()))

        assertThat(diff.exitCode).isEqualTo(ExitCode.OK)
        assertThat(diff.stdout).contains("gitlens diff", "Classes:")
        assertThat(diff.stderr).isEmpty()
        assertThat(check.exitCode).isIn(ExitCode.OK, ExitCode.ERROR)
        assertThat(check.stdout).containsAnyOf("All checked limits passed", "failure(s)")
        assertThat(check.stderr).isEmpty()
    }

    @Test
    fun `a missing repository is a usage error and names the path`() {
        val missing = work.resolve("missing").toString()

        val result = runFatJar(listOf("--input", missing, "--output", work.resolve("none").toString()))

        assertThat(result.exitCode).isEqualTo(ExitCode.USAGE)
        assertThat(result.stdout + result.stderr).contains("missing")
    }

    @Test
    fun `an unknown option is a usage error`() {
        val result = runFatJar(listOf("--no-such-option"))

        assertThat(result.exitCode).isEqualTo(ExitCode.USAGE)
        assertThat(result.stderr).contains("--no-such-option")
    }

    @Test
    fun `an analysis that finds no commit is an error with exit code 1`() {
        val repo = TestRepo.twoCommits(work.resolve("repo").also { it.toFile().mkdirs() })

        val result = runFatJar(
            listOf("--input", repo.dir.toString(), "--output", work.resolve("out").toString(), "--since", "2099-01-01")
        )

        assertThat(result.exitCode).isEqualTo(ExitCode.ERROR)
    }
}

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
    fun `a run on a repository writes the files and prints nothing to stderr`() {
        val repo = TestRepo.twoCommits(work.resolve("repo").also { it.toFile().mkdirs() })
        val out = work.resolve("out")

        val result = runFatJar(listOf("--input", repo.dir.toString(), "--output", out.toString()))

        assertThat(result.exitCode).isEqualTo(ExitCode.OK)
        assertThat(out).isNotEmptyDirectory()
        assertThat(result.stderr).isEmpty()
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

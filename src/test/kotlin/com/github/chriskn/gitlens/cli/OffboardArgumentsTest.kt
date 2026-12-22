package com.github.chriskn.gitlens.cli

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.TestRepo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

/** Who `offboard` accepts as the author to remove, and what it leaves alone. */
class OffboardArgumentsTest {

    @Test
    fun `offboard creates no salt file when the given one does not exist`(@TempDir dir: Path, @TempDir tmp: Path) {
        TestRepo.twoCommits(dir)
        val out = tmp.resolve("out")
        CliRun.analyse(tmp.resolve("home"), dir, out, "--blame", "--anonymize", "pseudonymize")
        val typo = tmp.resolve("typo/salt")

        val result = CliRun.run(
            "offboard",
            "-i",
            out.toString(),
            "--remove",
            "test@example.test",
            "--anon-salt",
            typo.toString()
        )

        assertThat(result.exit).isEqualTo(1)
        assertThat(result.err).contains("does not exist")
        assertThat(typo).doesNotExist()
    }

    @Test
    fun `offboard finds an author whose name has a semicolon or a comma`(@TempDir dir: Path, @TempDir tmp: Path) {
        val repo = TestRepo(dir)
        val (foo, bar) = "p/Foo.java" to "p/Bar.java"
        repo.commit("a", mapOf(foo to "class Foo {}\n"), "Smith; Ann", "ann@x.test", "2025-01-01T10:00:00Z")
        repo.commit("b", mapOf(bar to "class Bar {}\n"), "Lee, Bob", "bob@x.test", "2025-01-02T10:00:00Z")
        val out = tmp.resolve("out")
        CliRun.analyse(tmp.resolve("home"), dir, out, "--blame")

        for (name in listOf("Smith; Ann", "Lee, Bob")) {
            val result = CliRun.run("offboard", "-i", out.toString(), "--remove", name)

            assertThat(result.exit).describedAs(result.err).isEqualTo(0)
            assertThat(result.out).contains("Files left without an author:            1")
        }
    }
}

package com.github.chriskn.gitlens.filter

import com.github.chriskn.gitlens.config.InvalidValueException
import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.TestRepo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class PathFilterTest {

    private fun matches(pattern: String, path: String) = GlobPattern(pattern).matches(path)

    @Test
    fun `a double star slash prefix matches zero or more directories`() {
        assertThat(matches("**/src/test/**", "src/test/A.java")).isTrue()
        assertThat(matches("**/src/test/**", "mod/src/test/A.java")).isTrue()
        assertThat(matches("**/src/test/**", "a/b/src/test/x/A.java")).isTrue()
        assertThat(matches("**/src/test/**", "src/main/A.java")).isFalse()
    }

    @Test
    fun `the java path matcher gap is closed for the root directory`() {
        // java.nio PathMatcher("glob:**/src/test/**") does not match "src/test/A.java"; this one must.
        assertThat(matches("**/generated/**", "generated/A.java")).isTrue()
        assertThat(matches("**/build/**", "build/classes/A.class")).isTrue()
    }

    @Test
    fun `a single star does not cross a slash`() {
        assertThat(matches("src/*/A.java", "src/main/A.java")).isTrue()
        assertThat(matches("src/*/A.java", "src/main/java/A.java")).isFalse()
        assertThat(matches("*.md", "README.md")).isTrue()
        assertThat(matches("*.md", "docs/README.md")).isFalse()
    }

    @Test
    fun `a question mark matches one character`() {
        assertThat(matches("src/?.java", "src/A.java")).isTrue()
        assertThat(matches("src/?.java", "src/AB.java")).isFalse()
        assertThat(matches("src/?.java", "src//.java")).isFalse()
    }

    @Test
    fun `character classes and their negation`() {
        assertThat(matches("src/[Tt]est/A.java", "src/test/A.java")).isTrue()
        assertThat(matches("src/[Tt]est/A.java", "src/Test/A.java")).isTrue()
        assertThat(matches("src/[Tt]est/A.java", "src/best/A.java")).isFalse()
        assertThat(matches("src/[!a]/X.java", "src/b/X.java")).isTrue()
        assertThat(matches("src/[!a]/X.java", "src/a/X.java")).isFalse()
        assertThat(matches("v[0-9]/X", "v7/X")).isTrue()
    }

    @Test
    fun `a directory pattern covers everything below`() {
        assertThat(matches("**/build", "build/x/Y.java")).isTrue()
        assertThat(matches("**/build", "mod/build/x/Y.java")).isTrue()
        assertThat(matches("src/main", "src/main/java/A.java")).isTrue()
        assertThat(matches("src/main", "src/mainframe/A.java")).isFalse()
        assertThat(matches("src/main/", "src/main/java/A.java")).isTrue()
    }

    @Test
    fun `a pattern without wildcard also matches the exact file`() {
        assertThat(matches("pom.xml", "pom.xml")).isTrue()
        assertThat(matches("pom.xml", "sub/pom.xml")).isFalse()
    }

    @Test
    fun `a lone double star matches everything`() {
        assertThat(matches("**", "a/b/c.txt")).isTrue()
        assertThat(matches("**", "c.txt")).isTrue()
    }

    @Test
    fun `matching is case sensitive`() {
        assertThat(matches("src/Main", "src/main/A.java")).isFalse()
    }

    @Test
    fun `regular expression characters in a pattern are literal`() {
        assertThat(matches("lib/a+b(1).txt", "lib/a+b(1).txt")).isTrue()
        assertThat(matches("lib/a.txt", "lib/aXtxt")).isFalse()
        assertThat(matches("a\\*b", "a*b")).isTrue()
    }

    @Test
    fun `an empty pattern or an unclosed bracket is rejected`() {
        assertThrows<InvalidValueException> { GlobPattern("") }
        assertThrows<InvalidValueException> { GlobPattern("src/[abc") }
    }

    // ------------------------------------------------------------------ include and exclude together

    @Test
    fun `an empty include list accepts everything that is not excluded`() {
        val f = PathFilter(emptyList(), listOf("**/build/**"))
        assertThat(f.accepts("src/A.java")).isTrue()
        assertThat(f.accepts("x/build/A.class")).isFalse()
    }

    @Test
    fun `include narrows and exclude wins`() {
        val f = PathFilter(listOf("src/main"), listOf("**/generated/**"))
        assertThat(f.accepts("src/main/java/A.java")).isTrue()
        assertThat(f.accepts("src/test/java/A.java")).isFalse()
        assertThat(f.accepts("src/main/generated/G.java")).isFalse()
    }

    @Test
    fun `the default exclude paths leave out tests, generated code and build output`() {
        val f = PathFilter(emptyList(), SettingsLoader.defaults().analysis.excludePaths)
        assertThat(f.accepts("src/test/java/ATest.java")).isFalse()
        assertThat(f.accepts("module/src/test/java/ATest.java")).isFalse()
        assertThat(f.accepts("module/src/testFixtures/F.java")).isFalse()
        assertThat(f.accepts("module/src/integrationTest/I.java")).isFalse()
        assertThat(f.accepts("api/generated/G.java")).isFalse()
        assertThat(f.accepts("build/classes/A.class")).isFalse()
        assertThat(f.accepts("web/node_modules/x/index.js")).isFalse()
        assertThat(f.accepts("src/main/java/A.java")).isTrue()
        assertThat(f.accepts("module/src/main/kotlin/B.kt")).isTrue()
        assertThat(f.accepts("docs/guide.md")).isTrue()
    }

    @Test
    fun `a backslash in a path is not a separator`() {
        assertThat(PathFilter(emptyList(), listOf("src/test/**")).accepts("src\\test\\A.java")).isTrue()
    }

    @Test
    fun `a pattern that cannot be compiled is reported with its key and position`(
        @TempDir dir: Path,
        @TempDir tmp: Path
    ) {
        TestRepo.twoCommits(dir)
        for (bad in listOf("src/[abc", "src/[z-a]", "", " ")) {
            val config = tmp.resolve("c.yml")
            Files.writeString(config, "analysis:\n  excludePaths: ['ok/**', '$bad']\n")
            val out = tmp.resolve("out")

            val run = CliRun.run("-i", dir.toString(), "-o", out.toString(), "-c", config.toString())

            assertThat(run.exit).describedAs(bad).isEqualTo(1)
            assertThat(run.err).describedAs(bad).contains("analysis.excludePaths[1]")
        }
    }

    @Test
    fun `no character class matches a slash`() {
        for (pattern in listOf("src/a[!x]b/*", "src/a[^x]b/*", "src/a[+-0]b/*", "src/a[/]b/*")) {
            assertThat(GlobPattern(pattern).matches("src/a/b/C.java")).describedAs(pattern).isFalse()
        }
        assertThat(GlobPattern("src/a[!x]b/*").matches("src/ayb/C.java")).isTrue()
    }
}

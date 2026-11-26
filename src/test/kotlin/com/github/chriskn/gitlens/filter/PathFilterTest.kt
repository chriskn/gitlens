package com.github.chriskn.gitlens.filter

import com.github.chriskn.gitlens.config.InvalidValueException
import com.github.chriskn.gitlens.config.SettingsLoader
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class PathFilterTest {

    private fun matches(pattern: String, path: String) = GlobPattern(pattern).matches(path)

    @Test
    fun `a double star slash prefix matches zero or more directories`() {
        assertTrue(matches("**/src/test/**", "src/test/A.java"))
        assertTrue(matches("**/src/test/**", "mod/src/test/A.java"))
        assertTrue(matches("**/src/test/**", "a/b/src/test/x/A.java"))
        assertFalse(matches("**/src/test/**", "src/main/A.java"))
    }

    @Test
    fun `the java path matcher gap is closed for the root directory`() {
        // java.nio PathMatcher("glob:**/src/test/**") does not match "src/test/A.java"; this one must.
        assertTrue(matches("**/generated/**", "generated/A.java"))
        assertTrue(matches("**/build/**", "build/classes/A.class"))
    }

    @Test
    fun `a single star does not cross a slash`() {
        assertTrue(matches("src/*/A.java", "src/main/A.java"))
        assertFalse(matches("src/*/A.java", "src/main/java/A.java"))
        assertTrue(matches("*.md", "README.md"))
        assertFalse(matches("*.md", "docs/README.md"))
    }

    @Test
    fun `a question mark matches one character`() {
        assertTrue(matches("src/?.java", "src/A.java"))
        assertFalse(matches("src/?.java", "src/AB.java"))
        assertFalse(matches("src/?.java", "src//.java"))
    }

    @Test
    fun `character classes and their negation`() {
        assertTrue(matches("src/[Tt]est/A.java", "src/test/A.java"))
        assertTrue(matches("src/[Tt]est/A.java", "src/Test/A.java"))
        assertFalse(matches("src/[Tt]est/A.java", "src/best/A.java"))
        assertTrue(matches("src/[!a]/X.java", "src/b/X.java"))
        assertFalse(matches("src/[!a]/X.java", "src/a/X.java"))
        assertTrue(matches("v[0-9]/X", "v7/X"))
    }

    @Test
    fun `a directory pattern covers everything below`() {
        assertTrue(matches("**/build", "build/x/Y.java"))
        assertTrue(matches("**/build", "mod/build/x/Y.java"))
        assertTrue(matches("src/main", "src/main/java/A.java"))
        assertFalse(matches("src/main", "src/mainframe/A.java"))
        assertTrue(matches("src/main/", "src/main/java/A.java"))
    }

    @Test
    fun `a pattern without wildcard also matches the exact file`() {
        assertTrue(matches("pom.xml", "pom.xml"))
        assertFalse(matches("pom.xml", "sub/pom.xml"))
    }

    @Test
    fun `a lone double star matches everything`() {
        assertTrue(matches("**", "a/b/c.txt"))
        assertTrue(matches("**", "c.txt"))
    }

    @Test
    fun `matching is case sensitive`() {
        assertFalse(matches("src/Main", "src/main/A.java"))
    }

    @Test
    fun `regular expression characters in a pattern are literal`() {
        assertTrue(matches("lib/a+b(1).txt", "lib/a+b(1).txt"))
        assertFalse(matches("lib/a.txt", "lib/aXtxt"))
        assertTrue(matches("a\\*b", "a*b"))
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
        assertTrue(f.accepts("src/A.java"))
        assertFalse(f.accepts("x/build/A.class"))
    }

    @Test
    fun `include narrows and exclude wins`() {
        val f = PathFilter(listOf("src/main"), listOf("**/generated/**"))
        assertTrue(f.accepts("src/main/java/A.java"))
        assertFalse(f.accepts("src/test/java/A.java"))
        assertFalse(f.accepts("src/main/generated/G.java"))
    }

    @Test
    fun `the default exclude paths leave out tests, generated code and build output`() {
        val f = PathFilter(emptyList(), SettingsLoader.defaults().analysis.excludePaths)
        assertFalse(f.accepts("src/test/java/ATest.java"))
        assertFalse(f.accepts("module/src/test/java/ATest.java"))
        assertFalse(f.accepts("module/src/testFixtures/F.java"))
        assertFalse(f.accepts("module/src/integrationTest/I.java"))
        assertFalse(f.accepts("api/generated/G.java"))
        assertFalse(f.accepts("build/classes/A.class"))
        assertFalse(f.accepts("web/node_modules/x/index.js"))
        assertTrue(f.accepts("src/main/java/A.java"))
        assertTrue(f.accepts("module/src/main/kotlin/B.kt"))
        assertTrue(f.accepts("docs/guide.md"))
    }

    @Test
    fun `a backslash in a path is not a separator`() {
        assertTrue(PathFilter(emptyList(), listOf("src/test/**")).accepts("src\\test\\A.java"))
    }
}

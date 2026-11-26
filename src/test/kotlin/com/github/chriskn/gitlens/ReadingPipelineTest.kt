package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.fixtures.TestRepo
import com.github.chriskn.gitlens.reader.CachedHistory
import com.github.chriskn.gitlens.reader.SnapshotCache
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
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
import java.util.zip.GZIPInputStream

/** The reading side of the pipeline from the command line: counters, cache, pseudonyms and the leak test of PLAN-PRD §12.4. */
class ReadingPipelineTest {

    private val clock = Clock.fixed(Instant.parse("2026-11-26T12:00:00Z"), ZoneOffset.UTC)
    private lateinit var home: Path
    private var oldHome: String? = null

    @BeforeEach
    fun isolateHome(@TempDir tmp: Path) {
        oldHome = System.getProperty("gitlens.home")
        home = tmp.resolve("home")
        System.setProperty("gitlens.home", home.toString())
    }

    @AfterEach
    fun restoreHome() {
        if (oldHome != null) System.setProperty("gitlens.home", oldHome!!) else System.clearProperty("gitlens.home")
    }

    private class Result(val exit: Int, val out: String, val err: String)

    private fun run(vararg args: String): Result {
        val oldOut = System.out
        val oldErr = System.err
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        System.setOut(PrintStream(out, true, Charsets.UTF_8))
        System.setErr(PrintStream(err, true, Charsets.UTF_8))
        try {
            return Result(runCli(GitlensCommand(clock), args.toList()), out.toString(Charsets.UTF_8), err.toString(Charsets.UTF_8))
        } finally {
            System.setOut(oldOut)
            System.setErr(oldErr)
        }
    }

    private fun summary(out: Path): JsonObject = Json.parseToJsonElement(Files.readString(out.resolve("gitlens_summary.json"))).jsonObject

    private fun num(o: JsonObject, key: String) = o[key]!!.jsonPrimitive.content

    /** Five commits: two features with ticket keys, a fix, a merged branch and a commit that the ignore pattern drops. */
    private fun repoWithEverything(dir: Path): TestRepo {
        val repo = TestRepo(dir)
        repo.commit("feat: add export PROJ-1", mapOf("src/main/java/A.java" to "class A {}\n"), author = "Zora Zebra", email = "zora.zebra@example.test", date = "2026-01-01T10:00:00Z")
        repo.commit("fix: crash in export PROJ-2", mapOf("src/main/java/A.java" to "class A { int x; }\n"), author = "Bob Builder", email = "bob.builder@example.test", date = "2026-01-02T10:00:00Z")
        repo.git("checkout", "-q", "-b", "feature")
        repo.commit("work on the feature", mapOf("src/main/java/B.java" to "class B {}\n"), author = "Zora Zebra", email = "zora.zebra@example.test", date = "2026-01-03T10:00:00Z")
        repo.git("checkout", "-q", "main")
        repo.git("merge", "-q", "--no-ff", "feature", "-m", "Merge branch feature", date = "2026-01-04T10:00:00Z")
        repo.commit("Merge pull request #7 from org/other", mapOf("README.md" to "hi\n"), author = "Bob Builder", email = "bob.builder@example.test", date = "2026-01-05T10:00:00Z")
        return repo
    }

    // ------------------------------------------------------------------ counters

    @Test
    fun `the summary counts commits, merges, ignored commits, bug fixes and ticket keys`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString()).exit)
        val s = summary(out)
        assertEquals("5", num(s, "total_commits_scanned"))
        assertEquals("2", num(s, "commits_filtered_out"))
        assertEquals("1", num(s["commits_filtered_out_by_reason"]!!.jsonObject, "merges"))
        assertEquals("1", num(s["commits_filtered_out_by_reason"]!!.jsonObject, "ignored_messages"))
        assertEquals("1", num(s, "bugfix_commits_matched"))
        assertEquals("0.667", num(s, "commits_with_issue_key_ratio"))
    }

    @Test
    fun `a project bug fix pattern changes the count`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "--bugfix-pattern", "feature")
        assertEquals("1", num(summary(out), "bugfix_commits_matched"))
        run("-i", repo.dir.toString(), "-o", out.toString(), "--bugfix-pattern", "nothing matches this")
        assertEquals("0", num(summary(out), "bugfix_commits_matched"))
    }

    @Test
    fun `a project ticket pattern changes the ratio`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "--issue-key-pattern", "PROJ-2")
        assertEquals("0.333", num(summary(out), "commits_with_issue_key_ratio"))
    }

    @Test
    fun `merges can be kept with ignoreMergeCommits false`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        Files.writeString(repo.dir.resolve("gitlens.yml"), "filters:\n  ignoreMergeCommits: false\n")
        run("-i", repo.dir.toString(), "-o", out.toString())
        val s = summary(out)
        assertEquals("1", num(s, "commits_filtered_out"))
        assertEquals("0", num(s["commits_filtered_out_by_reason"]!!.jsonObject, "merges"))
    }

    @Test
    fun `an empty period gives zero counters and no ratio`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "--until", "2025-01-01", "-b", repo.git("rev-list", "--max-parents=0", "HEAD").trim())
        // The first commit is from 2026, so a period ending in 2025 is empty.
        val s = summary(out)
        assertEquals("0", num(s, "total_commits_scanned"))
        assertEquals(JsonNull, s["commits_with_issue_key_ratio"])
    }

    // ------------------------------------------------------------------ pseudonyms

    @Test
    fun `a pseudonymized run reports the salt id and the mode`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString())
        val s = summary(out)
        assertEquals("pseudonymize", num(s, "anonymization_mode"))
        assertTrue(Regex("[0-9a-f]{8}").matches(num(s, "salt_id")))
        assertTrue(Files.exists(home.resolve("salt")), "the salt is created in the user directory")
    }

    @Test
    fun `the salt id is the same in every run and differs for another salt file`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.resolve("a").toString())
        run("-i", repo.dir.toString(), "-o", out.resolve("b").toString())
        val other = Files.writeString(home.resolveSibling("other-salt"), "another salt")
        run("-i", repo.dir.toString(), "-o", out.resolve("c").toString(), "--anon-salt", other.toString())
        assertEquals(num(summary(out.resolve("a")), "salt_id"), num(summary(out.resolve("b")), "salt_id"))
        assertNotEquals(num(summary(out.resolve("a")), "salt_id"), num(summary(out.resolve("c")), "salt_id"))
    }

    @Test
    fun `no salt id without pseudonyms`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off")
        assertEquals(JsonNull, summary(out)["salt_id"])
        assertFalse(Files.exists(home.resolve("salt")))
    }

    @Test
    fun `a salt file inside the repository is refused with exit code 1`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        val r = run("-i", repo.dir.toString(), "-o", out.toString(), "--anon-salt", repo.dir.resolve(".gitlens-salt").toString())
        assertEquals(1, r.exit)
        assertTrue(r.err.contains("salt"), r.err)
        assertFalse(Files.exists(repo.dir.resolve(".gitlens-salt")))
    }

    @Test
    fun `the mapping is written only when asked for`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.resolve("without").toString())
        assertFalse(Files.exists(out.resolve("without/gitlens_anon_mapping.csv")))
        val r = run("-i", repo.dir.toString(), "-o", out.resolve("with").toString(), "--write-mapping")
        assertEquals(0, r.exit, r.err)
        val csv = Files.readAllLines(out.resolve("with/gitlens_anon_mapping.csv"))
        assertEquals("pseudonym,name,email", csv[0])
        assertEquals(2, csv.size - 1)
        assertTrue(csv.any { it.contains("Zora Zebra,zora.zebra@example.test") }, csv.toString())
        assertTrue(csv.all { it.startsWith("author-") || it.startsWith("pseudonym") })
    }

    @Test
    fun `a run that writes the mapping does not put names into the cache`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "--write-mapping")
        assertFalse(cacheText().contains("Zora"))
    }

    // ------------------------------------------------------------------ cache

    private fun cacheFiles(): List<Path> = if (Files.isDirectory(home.resolve("cache"))) Files.list(home.resolve("cache")).use { s -> s.filter { it.toString().endsWith(".glc") }.toList() } else emptyList()

    private fun cacheText(): String = cacheFiles().joinToString("\n") { f ->
        GZIPInputStream(Files.newInputStream(f)).use { String(it.readAllBytes(), Charsets.ISO_8859_1) }
    }

    @Test
    fun `the second run takes the history from the cache`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.resolve("a").toString())
        val file = cacheFiles().single()
        val key = file.fileName.toString().removeSuffix(".glc")
        val cache = SnapshotCache(home.resolve("cache"))
        val real = cache.load(key)!!
        cache.store(key, CachedHistory(real.commits, totalCommits = 999, mergeCommits = real.mergeCommits, shallow = false))
        run("-i", repo.dir.toString(), "-o", out.resolve("b").toString())
        assertEquals("999", num(summary(out.resolve("b")), "total_commits_scanned"))
        run("-i", repo.dir.toString(), "-o", out.resolve("c").toString(), "--no-cache")
        assertEquals("5", num(summary(out.resolve("c")), "total_commits_scanned"))
    }

    @Test
    fun `no cache means no cache file`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "--no-cache")
        assertTrue(cacheFiles().isEmpty())
    }

    @Test
    fun `a changed pattern uses a new cache file`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString())
        run("-i", repo.dir.toString(), "-o", out.toString(), "--bugfix-pattern", "x")
        assertEquals(2, cacheFiles().size)
    }

    @Test
    fun `a corrupt cache file is replaced and the run goes on`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.resolve("a").toString())
        Files.write(cacheFiles().single(), byteArrayOf(9, 9, 9))
        val r = run("-i", repo.dir.toString(), "-o", out.resolve("b").toString())
        assertEquals(0, r.exit, r.err)
        assertEquals("5", num(summary(out.resolve("b")), "total_commits_scanned"))
        assertTrue(r.err.contains("Cache file"), r.err)
    }

    // ------------------------------------------------------------------ shallow clone

    @Test
    fun `a shallow clone gives a warning, not an error`(@TempDir dir: Path, @TempDir other: Path, @TempDir out: Path) {
        val origin = repoWithEverything(dir)
        val clone = other.resolve("clone")
        val p = ProcessBuilder("git", "clone", "-q", "--depth", "1", dir.toUri().toString(), clone.toString()).redirectErrorStream(true).start()
        p.inputStream.readAllBytes()
        assertEquals(0, p.waitFor())
        val r = run("-i", clone.toString(), "-o", out.toString())
        assertEquals(0, r.exit, r.err)
        assertTrue(r.err.contains("shallow"), r.err)
        assertEquals(origin.head(), summary(out)["git_commit_sha"]!!.jsonPrimitive.content)
    }

    // ------------------------------------------------------------------ the leak test of PLAN-PRD 12.4

    private val secrets = listOf("Zora", "Zebra", "zora.zebra", "example.test", "Bob", "Builder", "bob.builder", "export PROJ", "crash in export", "work on the feature", "from org/other")

    private fun allBytes(dir: Path): String = Files.walk(dir).use { s ->
        s.filter { Files.isRegularFile(it) }.map { String(Files.readAllBytes(it), Charsets.ISO_8859_1) }.toList().joinToString("\n")
    }

    @Test
    fun `no name, e mail address or commit text reaches the output, the console or the cache`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        val r = run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv,json")
        assertEquals(0, r.exit, r.err)
        val everything = allBytes(out) + "\n" + r.out + "\n" + r.err + "\n" + allBytes(home) + "\n" + cacheText()
        secrets.forEach { assertFalse(everything.contains(it), "found '$it' in the output, the console, the salt or the cache") }
    }

    @Test
    fun `counter probe - with anonymization off the same search finds the names in the cache`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off").exit)
        val text = cacheText()
        assertTrue(text.contains("Zora Zebra"), "the probe must be able to find names, or the leak test proves nothing")
        assertTrue(text.contains("crash in export"))
    }

    @Test
    fun `role only leaves no names either`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        assertEquals(0, run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "role-only").exit)
        val everything = allBytes(out) + "\n" + cacheText()
        secrets.forEach { assertFalse(everything.contains(it), "found '$it'") }
    }
}

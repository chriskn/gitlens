package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MessageFeatures
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

class SnapshotCacheTest {

    private val repo = Path.of("C:/some/repo")
    private val window = ReadWindow(Instant.parse("2025-01-01T00:00:00Z"), null)
    private val defaults = SettingsLoader.defaults()

    private fun key(
        settings: com.github.chriskn.gitlens.config.Settings = defaults,
        tool: String = "1.0", schema: Int = 1, repoPath: Path = repo, sha: String = "abc", w: ReadWindow = window,
        mailmap: String = "none", salt: String? = "12345678",
    ) = CacheKey.of(tool, schema, repoPath, sha, w, settings, mailmap, salt)

    private fun yaml(text: String) = SettingsLoader.load(text, "gitlens.yml")

    // ------------------------------------------------------------------ the key

    @Test
    fun `the same inputs give the same key`() {
        assertEquals(key(), key())
        assertTrue(Regex("[0-9a-f]{64}").matches(key()))
    }

    @Test
    fun `every input that changes the cached state changes the key`() {
        val base = key()
        val changed = mapOf(
            "tool version" to key(tool = "2.0"),
            "schema version" to key(schema = 2),
            "repository" to key(repoPath = Path.of("C:/other/repo")),
            "commit" to key(sha = "abd"),
            "since" to key(w = ReadWindow(Instant.parse("2025-02-01T00:00:00Z"), null)),
            "until" to key(w = ReadWindow(window.since, Instant.parse("2026-01-01T00:00:00Z"))),
            "merge handling" to key(yaml("filters:\n  ignoreMergeCommits: false\n")),
            "include paths" to key(yaml("analysis:\n  includePaths: [src]\n")),
            "exclude paths" to key(yaml("analysis:\n  excludePaths: []\n")),
            "bugfix patterns" to key(yaml("filters:\n  bugfixPatterns: ['x']\n")),
            "ignore patterns" to key(yaml("filters:\n  ignoreCommitMessages: []\n")),
            "issue key patterns" to key(yaml("insights:\n  issueKeyPatterns: ['K-\\\\d+']\n")),
            "commit types" to key(yaml("insights:\n  conventionalCommits:\n    types: [feat]\n")),
            "feature tags" to key(yaml("insights:\n  featureTags:\n    a: [b]\n")),
            "mailmap" to key(mailmap = "ffff"),
            "anonymization mode" to key(yaml("anonymize:\n  mode: role-only\n")),
            "salt" to key(salt = "87654321"),
        )
        changed.forEach { (what, k) -> assertNotEquals(base, k, "the key must change with $what") }
        assertEquals(changed.size, changed.values.toSet().size, "each change gives its own key")
    }

    @Test
    fun `settings that do not change the cached state do not change the key`() {
        assertEquals(key(), key(yaml("analysis:\n  activeAuthorPeriod: 8w\n")))
        assertEquals(key(), key(yaml("changeCoupling:\n  minSharedCommits: 9\n")))
    }

    @Test
    fun `the mailmap hash follows the file`(@TempDir dir: Path) {
        assertEquals("none", CacheKey.mailmapHash(dir))
        Files.writeString(dir.resolve(".mailmap"), "A <a@x.test> <b@x.test>\n")
        val one = CacheKey.mailmapHash(dir)
        Files.writeString(dir.resolve(".mailmap"), "A <a@x.test> <c@x.test>\n")
        assertNotEquals(one, CacheKey.mailmapHash(dir))
    }

    // ------------------------------------------------------------------ the file

    private fun history(): CachedHistory {
        val long = "x".repeat(200_000) + " äöü ß 日本語 \uD83D\uDE00"
        val commits = listOf(
            HistoryCommit(
                "c1", Identity("author-1a2b3c4d", null), Instant.parse("2026-03-31T10:00:00Z"), 32400, false, long,
                MessageFeatures(false, true, listOf("PROJ-1", "#2"), "fix", listOf(Identity("author-aaaaaaaa", null), Identity("Bob", "bob@x.test")), 7, true),
                listOf(
                    FileChange("src/Größe.java", null, ChangeType.ADDED, 10, 0, false),
                    FileChange("src/New.java", "src/Old.java", ChangeType.RENAMED, 1, 2, false),
                    FileChange("img.png", null, ChangeType.MODIFIED, 0, 0, true),
                ),
            ),
            HistoryCommit(
                "c2", Identity("Ann", "ann@x.test"), Instant.parse("2025-01-01T00:00:00Z"), -28800, true, null,
                MessageFeatures(true, false, emptyList(), null, emptyList(), 0, false), emptyList(),
            ),
        )
        return CachedHistory(commits, totalCommits = 1234, mergeCommits = 12, shallow = true)
    }

    @Test
    fun `a stored history is read back exactly`(@TempDir dir: Path) {
        val cache = SnapshotCache(dir)
        cache.store("k1", history())
        assertEquals(history(), cache.load("k1"))
    }

    @Test
    fun `a missing key is a miss without a warning`(@TempDir dir: Path) {
        val warnings = mutableListOf<String>()
        assertNull(SnapshotCache(dir) { warnings += it }.load("nope"))
        assertTrue(warnings.isEmpty())
    }

    @Test
    fun `a corrupt file is discarded with a warning`(@TempDir dir: Path) {
        val warnings = mutableListOf<String>()
        val cache = SnapshotCache(dir) { warnings += it }
        cache.store("k1", history())
        Files.write(dir.resolve("k1.glc"), byteArrayOf(1, 2, 3, 4, 5))
        assertNull(cache.load("k1"))
        assertEquals(1, warnings.size)
        assertFalse(Files.exists(dir.resolve("k1.glc")))
    }

    @Test
    fun `a truncated file is discarded`(@TempDir dir: Path) {
        val warnings = mutableListOf<String>()
        val cache = SnapshotCache(dir) { warnings += it }
        cache.store("k1", history())
        val bytes = Files.readAllBytes(dir.resolve("k1.glc"))
        Files.write(dir.resolve("k1.glc"), bytes.copyOf(bytes.size / 2))
        assertNull(cache.load("k1"))
        assertTrue(warnings.isNotEmpty())
    }

    @Test
    fun `storing twice replaces the file and leaves no temporary file`(@TempDir dir: Path) {
        val cache = SnapshotCache(dir)
        cache.store("k1", history())
        cache.store("k1", history().copy(totalCommits = 1))
        assertEquals(1, cache.load("k1")!!.totalCommits)
        assertEquals(listOf("k1.glc"), Files.list(dir).use { s -> s.map { it.fileName.toString() }.toList() })
    }

    @Test
    fun `an unwritable cache directory only warns`(@TempDir dir: Path) {
        val blocker = Files.writeString(dir.resolve("file"), "x")
        val warnings = mutableListOf<String>()
        SnapshotCache(blocker.resolve("cache")) { warnings += it }.store("k1", history())
        assertEquals(1, warnings.size)
    }
}

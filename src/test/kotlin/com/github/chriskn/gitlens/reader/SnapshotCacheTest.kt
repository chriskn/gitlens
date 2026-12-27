package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import com.github.chriskn.gitlens.model.CachedHistory
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.GitTime
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MainBranch
import com.github.chriskn.gitlens.model.MessageFeatures
import com.github.chriskn.gitlens.model.ReadWindow
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.time.Instant

class SnapshotCacheTest {

    private val repo = Path.of("C:/some/repo")
    private val window = ReadWindow(Instant.parse("2025-01-01T00:00:00Z"), null)
    private val defaults = SettingsLoader.defaults()

    private fun key(
        settings: com.github.chriskn.gitlens.config.Settings = defaults,
        tool: String = "1.0",
        schema: Int = 1,
        repoPath: Path = repo,
        sha: String = "abc",
        w: ReadWindow = window,
        mailmap: String = "none",
        git: String = "git version 2.45.1",
        salt: String? = "12345678",
    ) = CacheKey.of(
        ToolVersion(tool, schema),
        HistorySource(repoPath, sha, w),
        settings,
        ReaderEnvironment(mailmap, git),
        salt
    )

    private fun yaml(text: String) = SettingsLoader.load(text, "gitlens.yml")

    // ------------------------------------------------------------------ the key

    @Test
    fun `the same inputs give the same key`() {
        assertThat(key()).isEqualTo(key())
        assertThat(Regex("[0-9a-f]{64}").matches(key())).isTrue()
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
            "automation patterns" to key(yaml("insights:\n  automationPatterns: ['robot']\n")),
            "issue key patterns" to key(yaml("insights:\n  issueKeyPatterns: ['K-\\\\d+']\n")),
            "commit types" to key(yaml("insights:\n  conventionalCommits:\n    types: [feat]\n")),
            "mailmap" to key(mailmap = "ffff"),
            "git version" to key(git = "git version 2.46.0"),
            "anonymization mode" to key(yaml("anonymize:\n  mode: role-only\n")),
            "salt" to key(salt = "87654321"),
        )
        changed.forEach { (what, k) -> assertThat(k).describedAs("the key must change with $what").isNotEqualTo(base) }
        assertThat(changed.values.toSet().size).describedAs("each change gives its own key").isEqualTo(changed.size)
    }

    @Test
    fun `settings that do not change the cached state do not change the key`() {
        assertThat(key(yaml("analysis:\n  activeAuthorPeriod: 8w\n"))).isEqualTo(key())
        assertThat(key(yaml("changeCoupling:\n  minSharedCommits: 9\n"))).isEqualTo(key())
    }

    @Test
    fun `the mailmap hash follows the file`(@TempDir dir: Path) {
        assertThat(CacheKey.mailmapHash(dir)).isEqualTo("none")
        Files.writeString(dir.resolve(".mailmap"), "A <a@x.test> <b@x.test>\n")
        val one = CacheKey.mailmapHash(dir)
        Files.writeString(dir.resolve(".mailmap"), "A <a@x.test> <c@x.test>\n")
        assertThat(CacheKey.mailmapHash(dir)).isNotEqualTo(one)
    }

    // ------------------------------------------------------------------ the file

    private fun history(): CachedHistory {
        val long = "x".repeat(200_000) + " äöü ß 日本語 \uD83D\uDE00"
        val commits = listOf(
            HistoryCommit(
                "c1",
                Identity("author-1a2b3c4d", null),
                GitTime(Instant.parse("2026-03-31T10:00:00Z"), 32400),
                GitTime(Instant.parse("2026-03-31T10:00:00Z"), 32400),
                false,
                long,
                MessageFeatures(
                    false,
                    true,
                    listOf("PROJ-1", "#2"),
                    "fix",
                    listOf(Identity("author-aaaaaaaa", null), Identity("Bob", "bob@x.test")),
                    7,
                    true
                ),
                listOf(
                    FileChange("src/Größe.java", null, ChangeType.ADDED, 10, 0, false),
                    FileChange("src/New.java", "src/Old.java", ChangeType.RENAMED, 1, 2, false),
                    FileChange("img.png", null, ChangeType.MODIFIED, 0, 0, true),
                ),
                mergeKeys = listOf("#12"),
                pullRequests = setOf("#2", "#12"),
                automated = true,
            ),
            HistoryCommit(
                "c2",
                Identity("Ann", "ann@x.test"),
                GitTime(Instant.parse("2025-01-01T00:00:00Z"), -28800),
                GitTime(Instant.parse("2025-01-01T00:00:00Z"), -28800),
                true,
                null,
                MessageFeatures(true, false, emptyList(), null, emptyList(), 0, false),
                emptyList(),
            ),
        )
        return CachedHistory(
            commits,
            totalCommits = 1234,
            mergeCommits = 12,
            shallow = true,
            timesNotReadable = 3,
            renameDetectionSkipped = true,
            mainBranch = MainBranch(commits = 9, merges = 4, squashes = 3)
        )
    }

    @Test
    fun `a stored history is read back exactly`(@TempDir dir: Path) {
        val cache = SnapshotCache(dir)
        cache.store("k1", history())
        assertThat(cache.load("k1")).isEqualTo(history())
    }

    @Test
    fun `a missing key is a miss without a warning`(@TempDir dir: Path) {
        val warnings = mutableListOf<String>()
        assertThat(SnapshotCache(dir) { warnings += it }.load("nope")).isNull()
        assertThat(warnings).isEmpty()
    }

    @Test
    fun `a corrupt file is discarded with a warning`(@TempDir dir: Path) {
        val warnings = mutableListOf<String>()
        val cache = SnapshotCache(dir) { warnings += it }
        cache.store("k1", history())
        Files.write(dir.resolve("k1.glc"), byteArrayOf(1, 2, 3, 4, 5))
        assertThat(cache.load("k1")).isNull()
        assertThat(warnings.size).isEqualTo(1)
        assertThat(Files.exists(dir.resolve("k1.glc"))).isFalse()
    }

    @Test
    fun `a truncated file is discarded`(@TempDir dir: Path) {
        val warnings = mutableListOf<String>()
        val cache = SnapshotCache(dir) { warnings += it }
        cache.store("k1", history())
        val bytes = Files.readAllBytes(dir.resolve("k1.glc"))
        Files.write(dir.resolve("k1.glc"), bytes.copyOf(bytes.size / 2))
        assertThat(cache.load("k1")).isNull()
        assertThat(warnings.isNotEmpty()).isTrue()
    }

    @Test
    fun `storing twice replaces the file and leaves no temporary file`(@TempDir dir: Path) {
        val cache = SnapshotCache(dir)
        cache.store("k1", history())
        cache.store("k1", history().copy(totalCommits = 1))
        assertThat(cache.load("k1")!!.totalCommits).isEqualTo(1)
        assertThat(Files.list(dir).use { s -> s.map { it.fileName.toString() }.toList() }).isEqualTo(listOf("k1.glc"))
    }

    @Test
    fun `an unwritable cache directory only warns`(@TempDir dir: Path) {
        val blocker = Files.writeString(dir.resolve("file"), "x")
        val warnings = mutableListOf<String>()
        SnapshotCache(blocker.resolve("cache")) { warnings += it }.store("k1", history())
        assertThat(warnings.size).isEqualTo(1)
    }

    @Test
    fun `a clone that is no longer shallow is read and blamed again`(@TempDir dir: Path, @TempDir tmp: Path) {
        val repo = TestRepo(dir)
        val path = "src/main/java/p/Foo.java"
        for (i in 1..3) {
            val lines = (1..i).joinToString("") { "  int f$it;\n" }
            val text = "package p;\nclass Foo {\n$lines}\n"
            repo.commit("c$i", mapOf(path to text), date = "2025-01-0${i}T10:00:00Z")
        }
        val clone = tmp.resolve("clone")
        repo.git("clone", "-q", "--depth", "1", dir.toUri().toString(), clone.toString())
        val home = tmp.resolve("home")
        CliRun.analyse(home, clone, tmp.resolve("shallow"), "--blame")

        repo.git("-C", clone.toString(), "fetch", "-q", "--unshallow")
        CliRun.analyse(home, clone, tmp.resolve("full"), "--blame")
        CliRun.analyse(home, clone, tmp.resolve("fresh"), "--blame", "--no-cache")

        assertThat(CliRun.rows(tmp.resolve("full"), "classes").single().text("commits")).isEqualTo("3")
        assertThat(CliRun.rows(tmp.resolve("full"), "insight_ownership_doa"))
            .isEqualTo(CliRun.rows(tmp.resolve("fresh"), "insight_ownership_doa"))
    }

    @Test
    fun `a file with changed bytes is never fatal and never used`(@TempDir dir: Path) {
        val history = history()
        SnapshotCache(dir).store("k", history)
        val file = dir.resolve("k.glc")
        val good = Files.readAllBytes(file)
        for (at in 10 until good.size) for (mask in listOf(0x01, 0x80)) {
            Files.write(file, good.copyOf().also { it[at] = (it[at].toInt() xor mask).toByte() })
            val loaded = SnapshotCache(dir).load("k")
            assertThat(loaded == null || loaded == history).describedAs("byte $at, mask $mask").isTrue()
        }
    }

    @Test
    fun `the file of a run that was killed is removed once it is old`(@TempDir dir: Path) {
        val old = Files.writeString(dir.resolve("k1.tmp"), "half")
        Files.setLastModifiedTime(old, FileTime.from(Instant.now().minusSeconds(2 * 24 * 3600)))
        val fresh = Files.writeString(dir.resolve("k2.tmp"), "half")

        SnapshotCache(dir).store("k", history())

        assertThat(Files.list(dir).use { files -> files.map { it.fileName.toString() }.toList() })
            .containsExactlyInAnyOrder("k.glc", fresh.fileName.toString())
    }
}

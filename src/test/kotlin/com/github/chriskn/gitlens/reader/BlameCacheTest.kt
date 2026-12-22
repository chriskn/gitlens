package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import com.github.chriskn.gitlens.model.ReadWindow
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

class BlameCacheTest {

    @Test
    fun `entries survive a round trip and a different period is another cache`(@TempDir dir: Path) {
        val cache = BlameCache(dir.resolve("c"))
        val repo = dir.resolve("repo")
        cache.store(
            repo,
            null,
            mapOf(
                "a/B.java" to BlameCache.Entry("k1", mapOf("s1" to 3, "s2" to 4)),
                "C.java" to BlameCache.Entry("k2", emptyMap())
            )
        )
        val loaded = cache.load(repo, null)
        assertThat(loaded.getValue("a/B.java").key).isEqualTo("k1")
        assertThat(loaded.getValue("a/B.java").lines).containsExactlyInAnyOrderEntriesOf(mapOf("s1" to 3, "s2" to 4))
        assertThat(loaded.getValue("C.java").lines).isEmpty()
        assertThat(cache.load(repo, Instant.parse("2026-01-01T00:00:00Z"))).isEmpty()
    }

    @Test
    fun `a missing or damaged cache file gives an empty cache`(@TempDir dir: Path) {
        val warnings = ArrayList<String>()
        val cache = BlameCache(dir) { warnings.add(it) }
        assertThat(cache.load(dir.resolve("repo"), null)).isEmpty()
        cache.store(dir.resolve("repo"), null, mapOf("A.java" to BlameCache.Entry("k", mapOf("s" to 1))))
        val file = Files.list(
            dir
        ).use { s -> s.filter { it.fileName.toString().startsWith("blame-") }.toList() }.single()
        Files.write(file, byteArrayOf(1, 2, 3, 4))
        assertThat(cache.load(dir.resolve("repo"), null)).isEmpty()
        assertThat(warnings).hasSize(1)
    }

    @Test
    fun `a second run takes the file from the cache and a new commit on the file blames it again`(
        @TempDir dir: Path,
        @TempDir home: Path
    ) {
        val repo = TestRepo(dir)
        repo.commit("one", mapOf("A.java" to "x\ny\n", "B.java" to "z\n"), date = "2026-01-01T10:00:00Z")
        val first = repo.head()
        val cache = BlameCache(home)
        val keys = mapOf<String, String?>("A.java" to first, "B.java" to first)

        val run1 = GitBlame.blameCached(HistorySource(repo.dir, first, ReadWindow(null, null)), keys, 2, cache)
        assertThat(run1.blamed).isEqualTo(2)
        assertThat(run1.fromCache).isEqualTo(0)

        val run2 = GitBlame.blameCached(HistorySource(repo.dir, first, ReadWindow(null, null)), keys, 2, cache)
        assertThat(run2.blamed).isEqualTo(0)
        assertThat(run2.fromCache).isEqualTo(2)
        assertThat(run2.linesByCommit).isEqualTo(run1.linesByCommit)

        repo.commit("two", mapOf("A.java" to "x\ny\nw\n"), date = "2026-02-01T10:00:00Z")
        val second = repo.head()
        val run3 = GitBlame.blameCached(
            HistorySource(repo.dir, second, ReadWindow(null, null)),
            mapOf<String, String?>("A.java" to second, "B.java" to first),
            2,
            cache
        )
        assertThat(run3.blamed).isEqualTo(1)
        assertThat(run3.fromCache).isEqualTo(1)
        assertThat(
            run3.linesByCommit.getValue("A.java")
        ).containsExactlyInAnyOrderEntriesOf(mapOf(first to 2, second to 1))
    }

    @Test
    fun `a merge that brings in an older change blames the file again`(@TempDir dir: Path, @TempDir tmp: Path) {
        val repo = TestRepo(dir)
        val path = "src/main/java/p/Foo.java"
        val base = "package p;\nclass Foo {\n" + (1..60).joinToString("") { "  int f$it = $it;\n" } + "}\n"
        repo.commit("add", mapOf(path to base), "Ann", "ann@x.test", "2025-01-01T10:00:00Z")
        repo.git("checkout", "-q", "-b", "side")
        val side = base.replace("f2 = 2", "f2 = 22")
        repo.commit("side", mapOf(path to side), "Bob", "bob@x.test", "2025-01-05T10:00:00Z")
        repo.git("checkout", "-q", "main")
        val late = base.replace("f59 = 59", "f59 = 0")
        repo.commit("late", mapOf(path to late), "Ann", "ann@x.test", "2025-01-10T10:00:00Z")
        fun minor(name: String, vararg args: String): String? {
            val out = tmp.resolve(name)
            CliRun.analyse(tmp.resolve("home"), dir, out, "--blame", *args)
            return CliRun.rows(out, "insight_ownership_doa").single().text("blameMinorContributors")
        }
        minor("before")
        repo.git("merge", "-q", "--no-ff", "side", "-m", "merge side", date = "2025-01-12T10:00:00Z")

        val fresh = minor("fresh", "--no-cache")

        assertThat(fresh).isEqualTo("1")
        assertThat(minor("cached")).isEqualTo(fresh)
    }

    @Test
    fun `without a cache every file is blamed and nothing is written`(@TempDir dir: Path, @TempDir home: Path) {
        val repo = TestRepo(dir)
        repo.commit("one", mapOf("A.java" to "x\n"), date = "2026-01-01T10:00:00Z")
        val scan = GitBlame.blameCached(
            HistorySource(repo.dir, repo.head(), ReadWindow(null, null)),
            mapOf<String, String?>("A.java" to repo.head()),
            1,
            null
        )
        assertThat(scan.blamed).isEqualTo(1)
        assertThat(home.toFile().list()).isEmpty()
    }

    @Test
    fun `a file without a key is always blamed`(@TempDir dir: Path, @TempDir home: Path) {
        val repo = TestRepo(dir)
        repo.commit("one", mapOf("A.java" to "x\n"), date = "2026-01-01T10:00:00Z")
        val cache = BlameCache(home)
        val keys = mapOf<String, String?>("A.java" to null)
        GitBlame.blameCached(HistorySource(repo.dir, repo.head(), ReadWindow(null, null)), keys, 1, cache)
        assertThat(
            GitBlame.blameCached(HistorySource(repo.dir, repo.head(), ReadWindow(null, null)), keys, 1, cache).blamed
        ).isEqualTo(1)
    }
}

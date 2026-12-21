package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.fixtures.TestRepo
import com.github.chriskn.gitlens.model.CachedHistory
import com.github.chriskn.gitlens.reader.SnapshotCache
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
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

/**
 * The reading side of the pipeline from the command line: counters, cache, pseudonyms and the leak test of PLAN-PRD
 * §12.4.
 */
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
            return Result(
                runCli(GitlensCommand(clock), args.toList()),
                out.toString(Charsets.UTF_8),
                err.toString(Charsets.UTF_8)
            )
        } finally {
            System.setOut(oldOut)
            System.setErr(oldErr)
        }
    }

    private fun summary(out: Path): JsonObject = Json.parseToJsonElement(
        Files.readString(out.resolve("gitlens_summary.json"))
    ).jsonObject

    private fun num(o: JsonObject, key: String) = o[key]!!.jsonPrimitive.content

    /**
     * Five commits: two features with ticket keys, a fix, a merged branch and a commit that the ignore pattern drops.
     */
    private fun repoWithEverything(dir: Path): TestRepo {
        val repo = TestRepo(dir)
        repo.commit(
            "feat: add export PROJ-1",
            mapOf("src/main/java/A.java" to "class A {}\n"),
            author = "Zora Zebra",
            email = "zora.zebra@example.test",
            date = "2026-01-01T10:00:00Z"
        )
        repo.commit(
            "fix: crash in export PROJ-2",
            mapOf("src/main/java/A.java" to "class A { int x; }\n"),
            author = "Bob Builder",
            email = "bob.builder@example.test",
            date = "2026-01-02T10:00:00Z"
        )
        repo.git("checkout", "-q", "-b", "feature")
        repo.commit(
            "work on the feature",
            mapOf("src/main/java/B.java" to "class B {}\n"),
            author = "Zora Zebra",
            email = "zora.zebra@example.test",
            date = "2026-01-03T10:00:00Z"
        )
        repo.git("checkout", "-q", "main")
        repo.git("merge", "-q", "--no-ff", "feature", "-m", "Merge branch feature", date = "2026-01-04T10:00:00Z")
        repo.commit(
            "Merge pull request #7 from org/other",
            mapOf("README.md" to "hi\n"),
            author = "Bob Builder",
            email = "bob.builder@example.test",
            date = "2026-01-05T10:00:00Z"
        )
        return repo
    }

    // ------------------------------------------------------------------ counters

    @Test
    fun `the summary counts commits, merges, ignored commits, bug fixes and ticket keys`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = repoWithEverything(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString()).exit).isEqualTo(0)
        val s = summary(out)
        assertThat(num(s, "total_commits_scanned")).isEqualTo("5")
        assertThat(num(s, "commits_filtered_out")).isEqualTo("2")
        assertThat(num(s["commits_filtered_out_by_reason"]!!.jsonObject, "merges")).isEqualTo("1")
        assertThat(num(s["commits_filtered_out_by_reason"]!!.jsonObject, "ignored_messages")).isEqualTo("1")
        assertThat(num(s, "bugfix_commits_matched")).isEqualTo("1")
        assertThat(num(s, "commits_with_issue_key_ratio")).isEqualTo("0.667")
    }

    @Test
    fun `a project bug fix pattern changes the count`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "--bugfix-pattern", "feature")
        assertThat(num(summary(out), "bugfix_commits_matched")).isEqualTo("1")
        run("-i", repo.dir.toString(), "-o", out.toString(), "--bugfix-pattern", "nothing matches this")
        assertThat(num(summary(out), "bugfix_commits_matched")).isEqualTo("0")
    }

    @Test
    fun `a project ticket pattern changes the ratio`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "--issue-key-pattern", "PROJ-2")
        assertThat(num(summary(out), "commits_with_issue_key_ratio")).isEqualTo("0.333")
    }

    @Test
    fun `merges can be kept with ignoreMergeCommits false`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        Files.writeString(repo.dir.resolve("gitlens.yml"), "filters:\n  ignoreMergeCommits: false\n")
        run("-i", repo.dir.toString(), "-o", out.toString())
        val s = summary(out)
        assertThat(num(s, "commits_filtered_out")).isEqualTo("1")
        assertThat(num(s["commits_filtered_out_by_reason"]!!.jsonObject, "merges")).isEqualTo("0")
    }

    @Test
    fun `an empty period gives zero counters and no ratio`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run(
            "-i",
            repo.dir.toString(),
            "-o",
            out.toString(),
            "--until",
            "2025-01-01",
            "-b",
            repo.git("rev-list", "--max-parents=0", "HEAD").trim()
        )
        // The first commit is from 2026, so a period ending in 2025 is empty.
        val s = summary(out)
        assertThat(num(s, "total_commits_scanned")).isEqualTo("0")
        assertThat(s["commits_with_issue_key_ratio"]).isEqualTo(JsonNull)
    }

    // ------------------------------------------------------------------ pseudonyms

    @Test
    fun `a pseudonymized run reports the salt id and the mode`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString())
        val s = summary(out)
        assertThat(num(s, "anonymization_mode")).isEqualTo("pseudonymize")
        assertThat(Regex("[0-9a-f]{8}").matches(num(s, "salt_id"))).isTrue()
        assertThat(Files.exists(home.resolve("salt"))).describedAs("the salt is created in the user directory").isTrue()
    }

    @Test
    fun `the salt id is the same in every run and differs for another salt file`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.resolve("a").toString())
        run("-i", repo.dir.toString(), "-o", out.resolve("b").toString())
        val other = Files.writeString(home.resolveSibling("other-salt"), "another salt")
        run("-i", repo.dir.toString(), "-o", out.resolve("c").toString(), "--anon-salt", other.toString())
        assertThat(num(summary(out.resolve("b")), "salt_id")).isEqualTo(num(summary(out.resolve("a")), "salt_id"))
        assertThat(num(summary(out.resolve("c")), "salt_id")).isNotEqualTo(num(summary(out.resolve("a")), "salt_id"))
    }

    @Test
    fun `no salt id without pseudonyms`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off")
        assertThat(summary(out)["salt_id"]).isEqualTo(JsonNull)
        assertThat(Files.exists(home.resolve("salt"))).isFalse()
    }

    @Test
    fun `a salt file inside the repository is refused with exit code 1`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        val r = run(
            "-i",
            repo.dir.toString(),
            "-o",
            out.toString(),
            "--anon-salt",
            repo.dir.resolve(".gitlens-salt").toString()
        )
        assertThat(r.exit).isEqualTo(1)
        assertThat(r.err.contains("salt")).describedAs("%s", r.err).isTrue()
        assertThat(Files.exists(repo.dir.resolve(".gitlens-salt"))).isFalse()
    }

    @Test
    fun `the mapping is written only when asked for`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.resolve("without").toString())
        assertThat(Files.exists(out.resolve("without/gitlens_anon_mapping.csv"))).isFalse()
        val r = run("-i", repo.dir.toString(), "-o", out.resolve("with").toString(), "--write-mapping")
        assertThat(r.exit).describedAs("%s", r.err).isEqualTo(0)
        val csv = Files.readAllLines(out.resolve("with/gitlens_anon_mapping.csv"))
        assertThat(csv[0]).isEqualTo("pseudonym,name,email")
        assertThat(csv.size - 1).isEqualTo(2)
        assertThat(
            csv.any { it.contains("Zora Zebra,zora.zebra@example.test") }
        ).describedAs("%s", csv.toString()).isTrue()
        assertThat(csv.all { it.startsWith("author-") || it.startsWith("pseudonym") }).isTrue()
    }

    @Test
    fun `a run that writes the mapping does not put names into the cache`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "--write-mapping")
        assertThat(cacheText()).doesNotContain("Zora")
    }

    // ------------------------------------------------------------------ cache

    private fun cacheFiles(): List<Path> = if (Files.isDirectory(
            home.resolve("cache")
        )
    ) {
        Files.list(
            home.resolve("cache")
        ).use { s -> s.filter { it.toString().endsWith(".glc") }.toList() }
    } else {
        emptyList()
    }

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
        cache.store(
            key,
            CachedHistory(real.commits, totalCommits = 999, mergeCommits = real.mergeCommits, shallow = false)
        )
        run("-i", repo.dir.toString(), "-o", out.resolve("b").toString())
        assertThat(num(summary(out.resolve("b")), "total_commits_scanned")).isEqualTo("999")
        run("-i", repo.dir.toString(), "-o", out.resolve("c").toString(), "--no-cache")
        assertThat(num(summary(out.resolve("c")), "total_commits_scanned")).isEqualTo("5")
    }

    @Test
    fun `no cache means no cache file`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString(), "--no-cache")
        assertThat(cacheFiles()).isEmpty()
    }

    @Test
    fun `a changed pattern uses a new cache file`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.toString())
        run("-i", repo.dir.toString(), "-o", out.toString(), "--bugfix-pattern", "x")
        assertThat(cacheFiles().size).isEqualTo(2)
    }

    @Test
    fun `a corrupt cache file is replaced and the run goes on`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        run("-i", repo.dir.toString(), "-o", out.resolve("a").toString())
        Files.write(cacheFiles().single(), byteArrayOf(9, 9, 9))
        val r = run("-i", repo.dir.toString(), "-o", out.resolve("b").toString())
        assertThat(r.exit).describedAs("%s", r.err).isEqualTo(0)
        assertThat(num(summary(out.resolve("b")), "total_commits_scanned")).isEqualTo("5")
        assertThat(r.err.contains("Cache file")).describedAs("%s", r.err).isTrue()
    }

    // ------------------------------------------------------------------ shallow clone

    @Test
    fun `a shallow clone gives a warning, not an error`(@TempDir dir: Path, @TempDir other: Path, @TempDir out: Path) {
        val origin = repoWithEverything(dir)
        val clone = other.resolve("clone")
        val p = ProcessBuilder(
            "git",
            "clone",
            "-q",
            "--depth",
            "1",
            dir.toUri().toString(),
            clone.toString()
        ).redirectErrorStream(true).start()
        p.inputStream.readAllBytes()
        assertThat(p.waitFor()).isEqualTo(0)
        val r = run("-i", clone.toString(), "-o", out.toString())
        assertThat(r.exit).describedAs("%s", r.err).isEqualTo(0)
        assertThat(r.err.contains("shallow")).describedAs("%s", r.err).isTrue()
        assertThat(summary(out)["git_commit_sha"]!!.jsonPrimitive.content).isEqualTo(origin.head())
    }

    // ------------------------------------------------------------------ an offset beyond what Java holds

    @Test
    fun `an offset beyond 18 hours is a warning with the count, also from the cache`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = TestRepo(dir)
        repeat(2) {
            repo.commit(
                "feat: $it",
                mapOf("src/p/C$it.java" to "package p;\nclass C$it {}\n"),
                date = "2026-03-0${it + 1}T10:00:00Z",
                committer = TestRepo.Committer(date = "2026-03-0${it + 1}T10:00:00+19:30")
            )
        }
        repo.commit(
            "feat: normal",
            mapOf("src/p/D.java" to "package p;\nclass D {}\n"),
            date = "2026-03-05T10:00:00Z",
            committer = TestRepo.Committer(date = "2026-03-05T10:00:00+01:00")
        )
        val first = run("-i", repo.dir.toString(), "-o", out.resolve("a").toString())
        assertThat(first.exit).describedAs("%s", first.err).isEqualTo(0)
        assertThat(first.err).contains("2 commits have a time zone offset beyond")
        val second = run("-i", repo.dir.toString(), "-o", out.resolve("b").toString())
        assertThat(second.err).contains("2 commits have a time zone offset beyond")
    }

    // ------------------------------------------------------------------ one key for a person

    private fun column(csv: String, name: String): List<String> {
        val lines = csv.replace("\r\n", "\n").lines().filter { it.isNotEmpty() }
        val index = lines.first().split(",").indexOf(name)
        return lines.drop(1).map { it.split(",")[index] }
    }

    @Test
    fun `a person with two spellings is one person in every table, also without anonymization`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = TestRepo(dir)
        val people = listOf(
            Triple("Ann Smith", "ann@example.test", "2026-01-01T10:00:00Z"),
            Triple("A. Smith", "ANN@example.test", "2026-01-02T10:00:00Z"),
            Triple("Ann Smith", "ann@example.test", "2026-01-03T10:00:00Z"),
        )
        for ((i, p) in people.withIndex()) {
            repo.commit(
                "work $i",
                mapOf("src/p/A.java" to "package p;\nclass A { int v$i; }\n"),
                author = p.first,
                email = p.second,
                date = p.third
            )
        }
        repo.commit(
            "other",
            mapOf("src/p/B.java" to "package p;\nclass B {}\n"),
            author = "Ann Smith",
            email = "other@example.test",
            date = "2026-01-04T10:00:00Z"
        )
        val r = run(
            "-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off", "-f", "csv",
            "--insights", "authors,author_graphs"
        )
        assertThat(r.exit).describedAs("%s", r.err).isEqualTo(0)

        val classes = Files.readString(out.resolve("gitlens_classes.csv"))
        val byClass = column(classes, "class_fqn").zip(column(classes, "distinct_authors_total")).toMap()
        assertThat(byClass["p.A"]).isEqualTo("1")
        val authors = Files.readString(out.resolve("gitlens_insight_authors.csv"))
        assertThat(column(authors, "author")).containsExactlyInAnyOrder("Ann Smith", "Ann Smith")
        assertThat(column(authors, "commit_count")).containsExactlyInAnyOrder("3", "1")
    }

    // ------------------------------------------------------------------ the leak test of PLAN-PRD 12.4

    private val secrets =
        listOf(
            "Zora",
            "Zebra",
            "zora.zebra",
            "example.test",
            "Bob",
            "Builder",
            "bob.builder",
            "export PROJ",
            "crash in export",
            "work on the feature",
            "from org/other"
        )

    private fun allBytes(dir: Path): String = Files.walk(dir).use { s ->
        s.filter {
            Files.isRegularFile(
                it
            )
        }.map { String(Files.readAllBytes(it), Charsets.ISO_8859_1) }.toList().joinToString("\n")
    }

    @Test
    fun `no name, e mail address or commit text reaches the output, the console or the cache`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = repoWithEverything(dir)
        val r = run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv,json")
        assertThat(r.exit).describedAs("%s", r.err).isEqualTo(0)
        val everything = allBytes(out) + "\n" + r.out + "\n" + r.err + "\n" + allBytes(home) + "\n" + cacheText()
        secrets.forEach {
            assertThat(
                everything.contains(it)
            ).describedAs("found '$it' in the output, the console, the salt or the cache").isFalse()
        }
    }

    @Test
    fun `counter probe - with anonymization off the same search finds the names in the cache`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = repoWithEverything(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "off").exit).isEqualTo(0)
        val text = cacheText()
        assertThat(
            text.contains("Zora Zebra")
        ).describedAs("the probe must be able to find names, or the leak test proves nothing").isTrue()
        assertThat(text).contains("crash in export")
    }

    @Test
    fun `role only leaves no names either`(@TempDir dir: Path, @TempDir out: Path) {
        val repo = repoWithEverything(dir)
        assertThat(run("-i", repo.dir.toString(), "-o", out.toString(), "--anonymize", "role-only").exit).isEqualTo(0)
        val everything = allBytes(out) + "\n" + cacheText()
        secrets.forEach { assertThat(everything.contains(it)).describedAs("found '$it'").isFalse() }
    }

    // ------------------------------------------------------------------ all formats, all insights, blame (PLAN-PRD
    // phase 15)

    /** Every file of [dir] as text; a workbook is unzipped, because its text is compressed. */
    private fun allText(dir: Path): String = Files.walk(dir).use { s ->
        s.filter { Files.isRegularFile(it) }.map { f ->
            if (f.fileName.toString().endsWith(".xlsx")) {
                java.util.zip.ZipFile(
                    f.toFile()
                ).use { zip ->
                    zip.entries().asSequence().joinToString(
                        "\n"
                    ) { e -> String(zip.getInputStream(e).readBytes(), Charsets.UTF_8) }
                }
            } else {
                String(Files.readAllBytes(f), Charsets.UTF_8)
            }
        }.toList().joinToString("\n")
    }

    @Test
    fun `no name or commit text reaches any format of a run with every insight and blame`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = repoWithEverything(dir)
        val r = run("-i", repo.dir.toString(), "-o", out.toString(), "-f", "csv,json,excel,html", "--blame")
        assertThat(r.exit).describedAs("%s", r.err).isEqualTo(0)
        assertThat(out.resolve("gitlens_insight_ownership_doa.csv")).isRegularFile()
        assertThat(out.resolve("gitlens_report.xlsx")).isRegularFile()
        val everything = allText(out) + "\n" + r.out + "\n" + r.err + "\n" + allText(home) + "\n" + cacheText()
        secrets.forEach {
            assertThat(
                everything.contains(it)
            ).describedAs("found '$it' in a format, the console, the salt or the cache").isFalse()
        }
    }

    @Test
    fun `counter probe - with anonymization off the names are in the html and the workbook`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = repoWithEverything(dir)
        assertThat(
            run(
                "-i",
                repo.dir.toString(),
                "-o",
                out.toString(),
                "--anonymize",
                "off",
                "-f",
                "excel,html",
                "--blame"
            ).exit
        ).isEqualTo(0)
        val html = Files.readString(out.resolve("gitlens_report.html"))
        assertThat(html).contains("Zora Zebra")
        assertThat(allText(out)).contains("Bob Builder")
    }

    @Test
    fun `two runs give the same files, byte for byte, apart from the creation time inside a workbook`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = repoWithEverything(dir)
        val args = arrayOf("-i", repo.dir.toString(), "-f", "csv,json,html,excel", "--blame")
        assertThat(run(*args, "-o", out.resolve("a").toString()).exit).isEqualTo(0)
        assertThat(run(*args, "-o", out.resolve("b").toString()).exit).isEqualTo(0)
        val names = Files.list(out.resolve("a")).use { s -> s.map { it.fileName.toString() }.sorted().toList() }
        assertThat(
            Files.list(out.resolve("b")).use { s -> s.map { it.fileName.toString() }.sorted().toList() }
        ).isEqualTo(names)
        assertThat(names).hasSizeGreaterThan(20)
        for (n in names) {
            val a = out.resolve("a").resolve(n)
            val b = out.resolve("b").resolve(n)
            if (n.endsWith(".xlsx")) {
                // the workbook stores its creation time in docProps/core.xml; every other part must be equal
                fun parts(f: Path) = java.util.zip.ZipFile(
                    f.toFile()
                ).use { zip ->
                    zip.entries().asSequence().filter {
                        it.name != "docProps/core.xml"
                    }.associate { it.name to zip.getInputStream(it).readBytes().toList() }
                }
                assertThat(parts(b)).describedAs(n).isEqualTo(parts(a))
            } else {
                assertThat(Files.readAllBytes(b).toList()).describedAs(n).isEqualTo(Files.readAllBytes(a).toList())
            }
        }
    }

    private fun cacheState(): Map<String, List<Byte>> = Files.list(home.resolve("cache")).use { s ->
        s.toList().associate { it.fileName.toString() to Files.readAllBytes(it).toList() }
    }

    private fun files(dir: Path): Map<String, List<Byte>> = Files.list(dir).use { s ->
        s.toList().associate { it.fileName.toString() to Files.readAllBytes(it).toList() }
    }

    @Test
    fun `a cache miss, a cache hit and a run without cache give the same output and the same cache key`(
        @TempDir dir: Path,
        @TempDir out: Path
    ) {
        val repo = repoWithEverything(dir)
        val args = arrayOf("-i", repo.dir.toString(), "-f", "csv,json", "--blame")
        assertThat(run(*args, "-o", out.resolve("miss").toString()).exit).isEqualTo(0)
        val afterMiss = cacheState()
        assertThat(afterMiss.keys).anyMatch { it.endsWith(".glc") }.anyMatch { it.startsWith("blame-") }

        assertThat(run(*args, "-o", out.resolve("hit").toString()).exit).isEqualTo(0)
        // the same key: no new file, and the snapshot is not written again
        assertThat(cacheState().keys).isEqualTo(afterMiss.keys)
        assertThat(
            cacheState().filterKeys { it.endsWith(".glc") }
        ).isEqualTo(afterMiss.filterKeys { it.endsWith(".glc") })

        assertThat(run(*args, "--no-cache", "-o", out.resolve("none").toString()).exit).isEqualTo(0)
        assertThat(files(out.resolve("hit"))).describedAs("hit against miss").isEqualTo(files(out.resolve("miss")))
        assertThat(
            files(out.resolve("none"))
        ).describedAs("no cache against miss").isEqualTo(files(out.resolve("miss")))
    }
}

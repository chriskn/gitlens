package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.CouplingRow
import com.github.chriskn.gitlens.model.CouplingType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.GitTime
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MessageFeatures
import com.github.chriskn.gitlens.model.SourceFile
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.time.LocalDate

/** Change Coupling on small histories whose pairs were counted by hand. */
class CouplingAnalyzerTest {

    private val ann = Identity("Ann", null)
    private val twoShared = "changeCoupling:\n  minSharedCommits: 2\n  minCouplingDegree: 0.3\n"

    private fun mod(path: String) = FileChange(path, null, ChangeType.MODIFIED, 1, 0, false)
    private fun add(path: String) = FileChange(path, null, ChangeType.ADDED, 1, 0, false)
    private fun del(path: String) = FileChange(path, null, ChangeType.DELETED, 0, 1, false)
    private fun renamed(from: String, to: String) = FileChange(to, from, ChangeType.RENAMED, 0, 0, false)

    private fun commit(sha: String, vararg changes: FileChange) = HistoryCommit(
        sha,
        ann,
        GitTime(Instant.parse("2026-03-01T10:00:00Z"), 0),
        GitTime(Instant.parse("2026-03-01T10:00:00Z"), 0),
        false,
        null,
        MessageFeatures(false, false, emptyList(), null, emptyList(), 5, false),
        changes.toList(),
    )

    private fun file(path: String, pkg: String) = SourceFile(
        path,
        pkg,
        "$pkg.${path.substringAfterLast('/').substringBeforeLast('.')}",
        10
    )

    private fun run(
        commits: List<HistoryCommit>,
        files: List<SourceFile>,
        other: List<String> = emptyList(),
        yaml: String = twoShared
    ): CouplingResult {
        val settings = SettingsLoader.load(yaml, "gitlens.yml")
        val facts = FactsBuilder.build(
            files,
            FileHistory.build(
                commits,
                (
                    files.map {
                        it.path
                    } + other
                    ).toSet()
            ),
            commits,
            settings,
            LocalDate.parse("2026-03-31")
        )
        return CouplingAnalyzer(settings).analyze(files, other, facts)
    }

    private fun CouplingRow.key() = "$sourceId|$targetId"

    @Test
    fun `a pair of classes in one package is counted by hand`() {
        val commits = listOf(
            commit("c4", mod("A.java")),
            commit("c3", mod("A.java"), mod("B.java"), mod("db/s.sql")),
            commit("c2", mod("A.java"), mod("B.java")),
            commit("c1", mod("A.java"), mod("B.java"), mod("C.java")),
        )
        val r = run(commits, listOf(file("A.java", "p"), file("B.java", "p"), file("C.java", "q")), listOf("db/s.sql"))
        val row = r.classes.single()
        assertThat(row.key()).isEqualTo("p.A|p.B")
        assertThat(row.sharedCommits).isEqualTo(3)
        assertThat(row.sourceCommits).isEqualTo(4)
        assertThat(row.targetCommits).isEqualTo(3)
        assertThat(row.couplingDegree).isCloseTo(3 / 3.5, within(1e-9))
        assertThat(row.jaccardIndex).isCloseTo(3.0 / 4, within(1e-9))
        assertThat(row.couplingType).isEqualTo(CouplingType.INTRA_PACKAGE)
        assertThat(r.packages).isEmpty()
    }

    @Test
    fun `classes of two packages are cross package and a file without a class is cross tech`() {
        val commits = listOf(
            commit("c5", mod("A.java"), mod("db/s.sql")),
            commit("c4", mod("A.java"), mod("db/s.sql")),
            commit("c3", mod("A.java"), mod("C.java")),
            commit("c2", mod("A.java"), mod("C.java")),
            commit("c1", mod("A.java"), mod("C.java")),
        )
        val r = run(commits, listOf(file("A.java", "p"), file("C.java", "q")), listOf("db/s.sql"))
        assertThat(r.classes.map { it.key() }).isEqualTo(listOf("db/s.sql|p.A", "p.A|q.C"))
        val tech = r.classes[0]
        assertThat(tech.couplingType).isEqualTo(CouplingType.CROSS_TECH)
        assertThat(tech.sharedCommits).isEqualTo(2)
        assertThat(tech.couplingDegree).isCloseTo(2.0 / ((2 + 5) / 2.0), within(1e-9))
        assertThat(tech.jaccardIndex).isCloseTo(2.0 / 5, within(1e-9))
        val cross = r.classes[1]
        assertThat(cross.couplingType).isEqualTo(CouplingType.CROSS_PACKAGE)
        assertThat(cross.sharedCommits).isEqualTo(3)
        assertThat(cross.couplingDegree).isCloseTo(0.75, within(1e-9))
        assertThat(cross.jaccardIndex).isCloseTo(0.6, within(1e-9))
    }

    @Test
    fun `packages are coupled by commits, not by pairs of files`() {
        // One commit touches two classes of p and one of q: it is one shared commit of the packages, not two.
        val commits = listOf(
            commit("c2", mod("A.java"), mod("B.java"), mod("C.java")),
            commit("c1", mod("A.java"), mod("B.java"), mod("C.java")),
        )
        val r = run(commits, listOf(file("A.java", "p"), file("B.java", "p"), file("C.java", "q")))
        val row = r.packages.single()
        assertThat(row.key()).isEqualTo("p|q")
        assertThat(row.sharedCommits).isEqualTo(2)
        assertThat(row.sourceCommits).isEqualTo(2)
        assertThat(row.targetCommits).isEqualTo(2)
        assertThat(row.couplingDegree).isCloseTo(1.0, within(1e-9))
        assertThat(row.jaccardIndex).isCloseTo(1.0, within(1e-9))
        assertThat(r.coChangedPackages).isEqualTo(mapOf("p" to 1, "q" to 1))
    }

    @Test
    fun `a commit with too many files counts nowhere in the coupling and is counted as excluded`() {
        val commits = listOf(
            commit("c4", mod("A.java"), mod("B.java"), mod("C.java"), mod("db/s.sql")),
            commit("c3", mod("A.java"), mod("B.java")),
            commit("c2", mod("A.java"), mod("B.java")),
            commit("c1", mod("A.java"), mod("B.java")),
        )
        val yaml = "filters:\n  maxFilesPerCommit: 3\nchangeCoupling:\n  minSharedCommits: 3\n  minCouplingDegree: " +
            "0.3\n"
        val r = run(
            commits,
            listOf(file("A.java", "p"), file("B.java", "p"), file("C.java", "q")),
            listOf("db/s.sql"),
            yaml
        )
        val row = r.classes.single()
        assertThat(row.sharedCommits).isEqualTo(3)
        assertThat(row.sourceCommits).isEqualTo(3)
        assertThat(row.targetCommits).isEqualTo(3)
        assertThat(r.excludedCommits).isEqualTo(1)
    }

    @Test
    fun `a file is followed across a rename and a deleted file does not appear`() {
        val commits = listOf(
            commit("c4", del("D.java"), mod("X.java")),
            commit("c3", renamed("A.java", "B.java"), mod("X.java"), mod("D.java")),
            commit("c2", mod("A.java"), mod("X.java"), mod("D.java")),
            commit("c1", add("A.java"), add("X.java"), add("D.java")),
        )
        val r = run(commits, listOf(file("B.java", "p"), file("X.java", "p")))
        val row = r.classes.single()
        assertThat(row.key()).isEqualTo("p.B|p.X")
        assertThat(row.sharedCommits).isEqualTo(3)
        assertThat(row.sourceCommits).isEqualTo(3)
        assertThat(row.targetCommits).isEqualTo(4)
    }

    @Test
    fun `two files without a class are coupled as cross tech`() {
        val commits = listOf(
            commit("c2", mod("db/s.sql"), mod("conf/a.yml")),
            commit("c1", mod("db/s.sql"), mod("conf/a.yml")),
        )
        val r = run(commits, emptyList(), listOf("db/s.sql", "conf/a.yml"))
        assertThat(r.classes.map { it.key() }).isEqualTo(listOf("conf/a.yml|db/s.sql"))
        assertThat(r.classes.single().couplingType).isEqualTo(CouplingType.CROSS_TECH)
    }

    @Test
    fun `thresholds leave out weak pairs`() {
        val commits = listOf(
            commit("c3", mod("A.java"), mod("B.java")),
            commit("c2", mod("A.java"), mod("B.java")),
            commit("c1", mod("A.java")),
            commit("c0", mod("A.java")),
            commit("c00", mod("A.java")),
            commit("c000", mod("A.java")),
            commit("c0000", mod("A.java")),
            commit("c00000", mod("A.java")),
        )
        // shared 2, A 8 commits, B 2: degree 2 / 5 = 0.4 passes 0.3 ...
        assertThat(run(commits, listOf(file("A.java", "p"), file("B.java", "p"))).classes.size).isEqualTo(1)
        // ... but not 0.5
        val strict = "changeCoupling:\n  minSharedCommits: 2\n  minCouplingDegree: 0.5\n"
        assertThat(run(commits, listOf(file("A.java", "p"), file("B.java", "p")), yaml = strict).classes).isEmpty()
        // and not three shared commits
        val three = "changeCoupling:\n  minSharedCommits: 3\n  minCouplingDegree: 0.3\n"
        assertThat(run(commits, listOf(file("A.java", "p"), file("B.java", "p")), yaml = three).classes).isEmpty()
    }

    @Test
    fun `max pairs keeps the strongest pairs in id order`() {
        val commits = listOf(
            commit("c3", mod("A.java"), mod("B.java"), mod("C.java")),
            commit("c2", mod("A.java"), mod("B.java"), mod("C.java")),
            commit("c1", mod("C.java")),
        )
        val yaml = "changeCoupling:\n  minSharedCommits: 2\n  minCouplingDegree: 0.3\n  maxPairs: 1\n"
        val r = run(commits, listOf(file("A.java", "p"), file("B.java", "p"), file("C.java", "p")), yaml = yaml)
        // A-B has degree 1.0, A-C and B-C 2 / 2.5 = 0.8
        assertThat(r.classes.map { it.key() }).isEqualTo(listOf("p.A|p.B"))
    }

    @Test
    fun `pairs are sorted by source and target and listed once`() {
        val commits = listOf(
            commit("c2", mod("Z.java"), mod("A.java"), mod("M.java")),
            commit("c1", mod("M.java"), mod("Z.java"), mod("A.java")),
        )
        val r = run(commits, listOf(file("Z.java", "p"), file("A.java", "p"), file("M.java", "p")))
        assertThat(r.classes.map { it.key() }).isEqualTo(listOf("p.A|p.M", "p.A|p.Z", "p.M|p.Z"))
    }

    @Test
    fun `without commits the tables are empty`() {
        val r = run(emptyList(), listOf(file("A.java", "p")))
        assertThat(r.classes.isEmpty() && r.packages.isEmpty()).isTrue()
        assertThat(r.excludedCommits).isEqualTo(0)
    }

    @Test
    fun `a mass commit is excluded also when its files were moved in from an excluded path`(
        @TempDir dir: Path,
        @TempDir tmp: Path
    ) {
        val repo = TestRepo(dir)
        val names = (10..49).map { "C$it" }
        for (n in 1..3) {
            val files = names.associate { name ->
                val fields = (1..12).joinToString("") { "  int $name$it = 1;\n" }
                "src/test/java/p/$name.java" to "package p;\nclass $name {\n$fields  int v = $n;\n}\n"
            }
            repo.commit("Change $n", files, date = "2026-01-0${n}T10:00:00Z")
        }
        Files.createDirectories(dir.resolve("src/main"))
        repo.git("mv", "src/test/java", "src/main/java")
        repo.commitAll("Move", date = "2026-01-05T10:00:00Z")
        val out = tmp.resolve("out")

        CliRun.analyse(tmp.resolve("home"), dir, out)

        assertThat(CliRun.rows(out, "classes").map { it.text("commits") }.toSet()).containsExactly("4")
        assertThat(CliRun.rows(out, "change_coupling_classes")).isEmpty()
        assertThat(CliRun.summary(out).text("couplingCommitsExcluded")).isEqualTo("4")
    }
}

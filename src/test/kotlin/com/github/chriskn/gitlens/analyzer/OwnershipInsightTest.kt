package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.export.table.MetricText
import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import com.github.chriskn.gitlens.model.AuthorStats
import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.GitTime
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.HistoryRiskClass
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MessageFeatures
import com.github.chriskn.gitlens.model.SourceFile
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.Instant
import java.time.LocalDate
import kotlin.math.ln

/** DoA, Truck Factor, the ownership flags and the history risk, worked out by hand after Avelino et al. (2016). */
class OwnershipInsightTest {

    private val ann = Identity("Ann", null)
    private val bob = Identity("Bob", null)
    private val cy = Identity("Cy", null)
    private val end = LocalDate.parse("2026-03-31")
    private val settings = SettingsLoader.defaults()

    private var counter = 0
    private fun commit(path: String, author: Identity, date: String, lines: Int = 1) = HistoryCommit(
        "sha${counter++}",
        author,
        GitTime(Instant.parse("${date}T10:00:00Z"), 0),
        GitTime(Instant.parse("${date}T10:00:00Z"), 0),
        false,
        null,
        MessageFeatures(false, false, emptyList(), null, emptyList(), 5, false),
        listOf(FileChange(path, null, ChangeType.MODIFIED, lines, 0, false)),
    )

    private fun el(path: String, pkg: String = "p") = OwnershipElement("$pkg.${path.removeSuffix(".java")}", pkg, path)

    private fun run(
        commits: List<HistoryCommit>,
        elements: List<OwnershipElement>,
        blame: Map<String, Map<Identity, Int>>? = null,
        yaml: String? = null
    ): OwnershipInsightResult {
        val s = if (yaml == null) settings else SettingsLoader.load(yaml, "gitlens.yml")
        val history = FactsBuilder.build(
            emptyList(),
            FileHistory.build(
                commits.sortedByDescending {
                    it.committed.instant
                },
                elements.map { it.path }.toSet()
            ),
            commits,
            settings,
            end
        )
        return OwnershipInsight(s, end).analyze(elements, history, blame)
    }

    // ------------------------------------------------------------------ DoA

    @Test
    fun `the creator with one change and no other author has a DoA of 4,555`() {
        val r = run(listOf(commit("A.java", ann, "2026-01-01")), listOf(el("A.java")))
        val row = r.rows.single()
        assertThat(row.doaMainAuthor).isEqualTo("Ann")
        assertThat(row.doaMainValue).isCloseTo(3.293 + 1.098 + 0.164, within(1e-9))
        assertThat(row.doaAuthorCount).isEqualTo(1)
        assertThat(row.singleAuthorFile).isTrue()
    }

    @Test
    fun `an author with less than three quarters of the highest DoA is no author of the file`() {
        val commits =
            listOf(
                commit("A.java", ann, "2026-01-01"),
                commit("A.java", ann, "2026-01-02"),
                commit("A.java", bob, "2026-01-03")
            )
        val row = run(commits, listOf(el("A.java"))).rows.single()
        // Ann: 3.293 + 1.098 + 2 * 0.164 - 0.321 * ln(2); Bob: 3.293 + 0.164 - 0.321 * ln(3) is below 0.75 * Ann
        assertThat(row.doaMainValue).isCloseTo(3.293 + 1.098 + 0.328 - 0.321 * ln(2.0), within(1e-9))
        assertThat(row.doaAuthors).isEqualTo("Ann")
        assertThat(row.singleAuthorFile).isFalse()
    }

    @Test
    fun `two authors with similar DoA are both authors of the file`() {
        val commits = listOf(commit("A.java", ann, "2026-01-01")) + (2..5).map { commit("A.java", bob, "2026-01-0$it") }
        val row = run(commits, listOf(el("A.java"))).rows.single()
        // Ann 3.293 + 1.098 + 0.164 - 0.321 * ln(5) = 4.0384; Bob 3.293 + 4 * 0.164 - 0.321 * ln(2) = 3.7265, which is
        // 0.92 of Ann
        assertThat(row.doaAuthorCount).isEqualTo(2)
        assertThat(row.doaAuthors).isEqualTo("Ann;Bob")
        assertThat(row.doaMainAuthor).isEqualTo("Ann")
    }

    @Test
    fun `an author whose DoA is below 3,293 is no author even when alone with the highest value`() {
        // Bob changes a file Ann created and Ann changed ten times: Bob has DoA 3.293 + 0.164 - 0.321 * ln(11) < 3.293
        val commits = (1..10).map { commit("A.java", ann, "2026-01-%02d".format(it)) } + commit(
            "A.java",
            bob,
            "2026-02-01"
        )
        val row = run(commits, listOf(el("A.java"))).rows.single()
        assertThat(row.doaAuthors).isEqualTo("Ann")
    }

    @Test
    fun `the first change of the read period gives the creator bonus`() {
        val commits = listOf(commit("A.java", bob, "2026-01-01"), commit("A.java", ann, "2026-01-02"))
        val row = run(commits, listOf(el("A.java"))).rows.single()
        assertThat(row.doaMainAuthor).isEqualTo("Bob")
    }

    @Test
    fun `a file without commits has an empty row`() {
        val row = run(emptyList(), listOf(el("A.java"))).rows.single()
        assertThat(row.doaMainAuthor).isNull()
        assertThat(row.doaAuthorCount).isEqualTo(0)
        assertThat(row.singleAuthorFile).isFalse()
        assertThat(row.mainAuthorInactive).isFalse()
    }

    // ------------------------------------------------------------------ Truck Factor

    @Test
    fun `two authors with two files each have a Truck Factor of 2`() {
        val commits = listOf(
            commit("F1.java", ann, "2026-01-01"),
            commit("F2.java", ann, "2026-01-02"),
            commit("F3.java", bob, "2026-01-03"),
            commit("F4.java", bob, "2026-01-04"),
        )
        val r = run(commits, listOf("F1", "F2", "F3", "F4").map { el("$it.java") })
        val project = r.truckFactors.single { it.scope == "PROJECT" }
        // removing Ann leaves 2 of 4 files covered, which is exactly the coverage of 0.5, so Bob goes too
        assertThat(project.truckFactor).isEqualTo(2)
        assertThat(project.fileCount).isEqualTo(4)
        assertThat(project.authorCount).isEqualTo(2)
    }

    @Test
    fun `one author with most of the files gives a Truck Factor of 1`() {
        val commits = listOf(
            commit("F1.java", ann, "2026-01-01"),
            commit("F2.java", ann, "2026-01-02"),
            commit("F3.java", ann, "2026-01-03"),
            commit("F4.java", bob, "2026-01-04"),
        )
        val r = run(commits, listOf("F1", "F2", "F3", "F4").map { el("$it.java") })
        assertThat(r.truckFactors.single { it.scope == "PROJECT" }.truckFactor).isEqualTo(1)
    }

    @Test
    fun `the Truck Factor is also given per package`() {
        val commits = listOf(commit("a/X.java", ann, "2026-01-01"), commit("b/Y.java", bob, "2026-01-02"))
        val r = run(commits, listOf(el("a/X.java", "a"), el("b/Y.java", "b")))
        assertThat(
            r.truckFactors.map {
                it.scope to it.name
            }
        ).containsExactly("PROJECT" to "(project)", "PACKAGE" to "a", "PACKAGE" to "b")
        assertThat(r.truckFactors.single { it.name == "a" }.truckFactor).isEqualTo(1)
    }

    @Test
    fun `without files the Truck Factor is 0`() {
        assertThat(run(emptyList(), emptyList()).truckFactors.single().truckFactor).isEqualTo(0)
    }

    // ------------------------------------------------------------------ inactive main author

    @Test
    fun `a main author without a commit in the period is inactive, on the border day not yet`() {
        val cutoff = LocalDate.parse("2026-03-31").minusMonths(12)
        val onBorder = run(listOf(commit("A.java", ann, cutoff.toString())), listOf(el("A.java"))).rows.single()
        assertThat(onBorder.mainAuthorInactive).isFalse()
        val before = run(
            listOf(commit("A.java", ann, cutoff.minusDays(1).toString())),
            listOf(el("A.java"))
        ).rows.single()
        assertThat(before.mainAuthorInactive).isTrue()
    }

    @Test
    fun `a commit of the author anywhere in the repository keeps them active`() {
        val old = commit("A.java", ann, "2024-01-01")
        val elsewhere = commit("B.java", ann, "2026-03-01")
        val row = run(listOf(old, elsewhere), listOf(el("A.java"))).rows.single()
        assertThat(row.mainAuthorInactive).isFalse()
    }

    @Test
    fun `the period is read from the configuration`() {
        val c = commit("A.java", ann, "2026-02-01")
        val row = run(
            listOf(c),
            listOf(el("A.java")),
            yaml = "insights:\n  mainAuthorInactivePeriod: 30d\n"
        ).rows.single()
        assertThat(row.mainAuthorInactive).isTrue()
    }

    // ------------------------------------------------------------------ blame

    @Test
    fun `authors with less than 5 percent of the blame lines are minor contributors`() {
        val commits = listOf(commit("A.java", ann, "2026-01-01"))
        val blame = mapOf("A.java" to mapOf(ann to 96, bob to 3, cy to 1))
        val row = run(commits, listOf(el("A.java")), blame).rows.single()
        assertThat(row.minorContributorsBlame).isEqualTo(2)
        assertThat(row.blameLines).isEqualTo(100)
    }

    @Test
    fun `exactly 5 percent is not minor`() {
        val commits = listOf(commit("A.java", ann, "2026-01-01"))
        val blame = mapOf("A.java" to mapOf(ann to 95, bob to 5))
        assertThat(run(commits, listOf(el("A.java")), blame).rows.single().minorContributorsBlame).isEqualTo(0)
    }

    @Test
    fun `without blame the blame columns are empty`() {
        val row = run(listOf(commit("A.java", ann, "2026-01-01")), listOf(el("A.java"))).rows.single()
        assertThat(row.minorContributorsBlame).isNull()
        assertThat(row.blameLines).isNull()
    }

    @Test
    fun `blame lines go to the author of the commit and unknown commits are left out`() {
        val c1 = commit("A.java", ann, "2026-01-01")
        val c2 = commit("A.java", bob, "2026-01-02")
        val result = blameByAuthor(mapOf("A.java" to mapOf(c1.sha to 7, c2.sha to 3, "unknown" to 50)), listOf(c1, c2))
        assertThat(result.getValue("A.java")).containsExactlyInAnyOrderEntriesOf(mapOf(ann to 7, bob to 3))
    }

    // ------------------------------------------------------------------ history risk

    private fun file(name: String, loc: Int) = SourceFile("$name.java", "p", "p.$name", loc)

    @Test
    fun `the class with all risk components high gets the highest score and the calm one the lowest`() {
        val risky = file("Risky", 10)
        val calm = file("Calm", 1000)
        val commits = (1..6).map {
            commit("Risky.java", if (it % 2 == 0) ann else bob, "2026-01-0$it", lines = 20)
        } + commit("Calm.java", ann, "2026-02-01")
        val files = listOf(risky, calm)
        val history = FactsBuilder.build(
            files,
            FileHistory.build(
                commits.sortedByDescending {
                    it.committed.instant
                },
                files.map { it.path }.toSet()
            ),
            commits,
            settings,
            end
        )
        val ownership = OwnershipInsight(settings, end).analyze(
            files.map {
                OwnershipElement(it.classFqn, "p", it.path)
            },
            history,
            mapOf("Risky.java" to mapOf(ann to 5, bob to 5, cy to 1))
        )
        val rows = HistoryRiskInsight(settings).analyze(
            files,
            history,
            ownership.rows.associateBy {
                it.classFqn
            }
        ).associateBy { it.classFqn }
        assertThat(rows.getValue("p.Risky").historyRiskScore).isCloseTo(10.0, within(1e-9))
        assertThat(rows.getValue("p.Risky").historyRiskClass).isEqualTo(HistoryRiskClass.REFACTOR)
        assertThat(rows.getValue("p.Calm").historyRiskScore).isCloseTo(0.0, within(1e-9))
        assertThat(rows.getValue("p.Calm").historyRiskClass).isEqualTo(HistoryRiskClass.OK)
        assertThat(rows.getValue("p.Risky").relChurn).isCloseTo(120.0 / 10, within(1e-9))
    }

    @Test
    fun `a score above a limit of the run is in the class of that limit`() {
        val files = listOf(file("Risky", 10), file("Calm", 1000))
        val commits = (1..6).map { commit("Risky.java", if (it % 2 == 0) ann else bob, "2026-01-0$it", lines = 20) } +
            commit("Calm.java", ann, "2026-02-01")
        val history = FactsBuilder.build(
            files,
            FileHistory.build(commits, files.map { it.path }.toSet()),
            commits,
            settings,
            end
        )
        fun classOf(refactorAbove: Double, superviseAbove: Double): Map<String, HistoryRiskClass> {
            val limits = settings.insights.historyRisk.copy(
                refactorAbove = refactorAbove,
                superviseAbove = superviseAbove
            )
            val own = settings.copy(insights = settings.insights.copy(historyRisk = limits))
            return HistoryRiskInsight(
                own
            ).analyze(files, history, emptyMap()).associate { it.classFqn to it.historyRiskClass }
        }
        assertThat(
            classOf(7.0, 4.0)
        ).containsEntry("p.Risky", HistoryRiskClass.REFACTOR).containsEntry("p.Calm", HistoryRiskClass.OK)
        assertThat(classOf(10.0, 4.0)).containsEntry("p.Risky", HistoryRiskClass.SUPERVISE)
        assertThat(classOf(10.0, 10.0)).containsEntry("p.Risky", HistoryRiskClass.OK)
    }

    @Test
    fun `a single class has the calmest score`() {
        val a = file("A", 10)
        val c = listOf(commit("A.java", ann, "2026-01-01"))
        val history = FactsBuilder.build(listOf(a), FileHistory.build(c, setOf("A.java")), c, settings, end)
        val row = HistoryRiskInsight(settings).analyze(listOf(a), history, emptyMap()).single()
        assertThat(row.historyRiskScore).isCloseTo(0.0, within(1e-9))
    }

    @Test
    fun `the history risk leaves a value empty that is not defined`(@TempDir dir: Path, @TempDir tmp: Path) {
        val repo = TestRepo(dir)
        repo.commit(
            "old",
            mapOf("p/Old.java" to "package p;\nclass Old {}\n"),
            "Ann",
            "ann@x.test",
            "2023-01-01T10:00:00Z"
        )
        repo.commit(
            "new",
            mapOf("p/New.java" to "package p;\nclass New {}\n"),
            "Bob",
            "bob@x.test",
            "2025-01-01T10:00:00Z"
        )
        val out = tmp.resolve("out")
        CliRun.analyse(tmp.resolve("home"), dir, out, "--blame", "--since", "2024-01-01")

        fun values(table: String, key: String) =
            CliRun.rows(out, table).associate { it.text("class") to it[key].toString() }

        val minor = values("insight_history_risk_score", "blameMinorContributors")
        val fractal = values("insight_history_risk_score", "fractalValue")
        assertThat(fractal).containsEntry("p.Old", "null").containsEntry("p.New", "0.000")
        assertThat(fractal).isEqualTo(values("classes", "fractalValue"))
        assertThat(minor).containsEntry("p.Old", "null").containsEntry("p.New", "0")
        assertThat(minor).isEqualTo(values("insight_ownership_doa", "blameMinorContributors"))
    }

    @Test
    fun `no classes give no rows`() {
        assertThat(
            HistoryRiskInsight(
                settings
            ).analyze(emptyList(), FactsBuilder.build(emptyList(), emptyMap(), emptyList(), settings, end), emptyMap())
        ).isEmpty()
    }

    /** Two modules with a class of the same name: Ann wrote the one and left, Bob still works on the other. */
    private fun analyseTwins(dir: Path, tmp: Path): Path {
        val repo = TestRepo(dir)
        val (a, b) = "a/p/Foo.java" to "b/p/Foo.java"
        fun source(n: Int) = "package p;\nclass Foo {\n" + (1..n).joinToString("") { "  int f$it;\n" } + "}\n"
        repo.commit("PROJ-1 a", mapOf(a to source(5)), "Ann", "ann@x.test", "2023-01-01T10:00:00Z")
        repo.commit("PROJ-1 b", mapOf(b to source(9)), "Bob", "bob@x.test", "2023-01-02T10:00:00Z")
        for (i in 1..9) repo.commit("b $i", mapOf(b to source(9 + i)), "Bob", "bob@x.test", "2025-01-0${i}T10:00:00Z")
        val out = tmp.resolve("out")
        CliRun.analyse(tmp.resolve("home"), dir, out, "--blame")
        return out
    }

    @Test
    fun `the truck factor counts two files with one class name as two files`(@TempDir dir: Path, @TempDir tmp: Path) {
        val out = analyseTwins(dir, tmp)

        val project = CliRun.rows(out, "insight_truck_factor").first { it.text("scope") == "PROJECT" }

        assertThat(project.text("files")).isEqualTo("2")
    }

    @Test
    fun `the history risk of a file uses the ownership of that file`(@TempDir dir: Path, @TempDir tmp: Path) {
        val out = analyseTwins(dir, tmp)

        fun inactive(table: String) = CliRun.rows(out, table).map { it.text("doaMainAuthorInactive") }

        assertThat(inactive("insight_history_risk_score"))
            .containsExactlyInAnyOrderElementsOf(inactive("insight_ownership_doa"))
    }

    @Test
    fun `an author and a ticket count two files with one class name alike`(@TempDir dir: Path, @TempDir tmp: Path) {
        val out = analyseTwins(dir, tmp)

        val bob = CliRun.rows(out, "insight_authors").single { it.text("author") == "Bob" }
        val ticket = CliRun.rows(out, "insight_features").single()
        val ann = CliRun.rows(out, "insight_authors").single { it.text("author") == "Ann" }

        assertThat(ticket.text("classes")).isEqualTo("2")
        assertThat(listOf(ann.text("classes"), bob.text("classes"))).containsExactly("1", "1")
    }

    @Test
    fun `offboard tells two files with one class name apart`(@TempDir dir: Path, @TempDir tmp: Path) {
        val out = analyseTwins(dir, tmp)

        val run = CliRun.run("offboard", "-i", out.toString(), "--remove", "Ann")

        assertThat(run.out).contains("Files with an author in the removed set: 1 of 2", "(a/p/Foo.java)")
    }

    @Test
    fun `an author with exactly the major share is not minor`() {
        // 7 of 100 are 0.07, but 0.07 * 100 is a little more than 7 as a floating point number
        val r = run(
            listOf(commit("A.java", ann, "2026-01-01")),
            listOf(el("A.java")),
            mapOf("A.java" to mapOf(ann to 93, bob to 7)),
            "insights:\n  ownership:\n    majorCutoff: 0.07\n"
        )
        assertThat(r.rows.single().minorContributorsBlame).isEqualTo(0)
    }

    @Test
    fun `a file without a commit that counts has no blamed lines`() {
        val r = run(emptyList(), listOf(el("A.java")), mapOf("A.java" to emptyMap()))
        assertThat(r.rows.single().blameLines).isNull()
    }

    @Test
    fun `the Fractal Value of an exact half is rounded up`() {
        // 37, 1, 1 and 1 of 40 commits: 1 - 1372 / 1600 = 0.1425
        val people = List(37) { ann } + bob + cy + Identity("Di", null)
        val stats = AuthorStats.of(people.map { commit("A.java", it, "2026-01-01") })
        assertThat(MetricText.decimal(stats.fractalValue!!)).isEqualTo("0.143")
    }
}

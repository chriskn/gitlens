package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.ShopRepo
import kotlinx.serialization.json.JsonObject
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.within
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The values of a run follow the words of their description. A ratio, a rank, a score or a count is computed again from
 * the other columns, for the whole history and for a period in which a class has no commit. A value that needs Git is
 * compared with a number worked out by hand on [ShopRepo].
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DescriptionTest {

    private lateinit var shas: List<String>
    private lateinit var full: Path
    private lateinit var runs: List<Path>

    @BeforeAll
    fun analyse(@TempDir tmp: Path) {
        val repo = tmp.resolve("repo").also { it.toFile().mkdirs() }
        shas = ShopRepo.build(repo)
        full = tmp.resolve("full")
        val late = tmp.resolve("late")
        CliRun.analyse(tmp.resolve("home"), repo, full, "--blame", "-f", "json")
        CliRun.analyse(tmp.resolve("home"), repo, late, "--blame", "--since", "2026-03-29", "-f", "json")
        val typed = tmp.resolve("typed")
        val types = tmp.resolve(
            "types.csv"
        ).also { Files.writeString(it, "Issue key,Issue Type\nSHOP-1,Bug\nSHOP-2,Task\n") }
        val config = tmp.resolve("types.yml")
        Files.writeString(config, "insights:\n  issueTypes:\n    file: '${types.toString().replace('\\', '/')}'\n")
        CliRun.analyse(tmp.resolve("home"), repo, typed, "--blame", "-c", config.toString(), "-f", "json")
        runs = listOf(full, late, typed)
    }

    private fun JsonObject.num(key: String): Double? = text(key)?.toDouble()
    private fun JsonObject.value(key: String): Double = num(key)!!
    private fun JsonObject.flag(key: String): Boolean = text(key).toBoolean()

    private fun near(actual: Double?, expected: Double?, what: String, tolerance: Double = ROUNDED) {
        if (expected == null) {
            assertThat(actual).describedAs(what).isNull()
        } else {
            assertThat(actual).describedAs(what).isCloseTo(expected, within(tolerance))
        }
    }

    /** Runs [check] on every row of [table] in both runs; a table without a row in the full run proves nothing. */
    private fun each(table: String, check: (JsonObject, Path) -> Unit) {
        assertThat(CliRun.rows(full, table)).describedAs(table).isNotEmpty()
        for (run in runs) CliRun.rows(run, table).forEach { check(it, run) }
    }

    // ---------------------------------------------------------------- computed again from the other columns

    @Test
    fun `ratios and sums of a class`() {
        each("classes") { r, run ->
            val commits = r.value("commits")
            near(r.num("bugfixCommitRatio"), if (commits == 0.0) null else r.value("bugfixCommits") / commits, "ratio")
            assertThat(r.value("linesChurned")).isEqualTo(r.value("linesAdded") + r.value("linesDeleted"))
            val trace = CliRun.rows(run, "insight_commit_classes").filter { it.text("filePath") == r.text("filePath") }
            assertThat(commits).isEqualTo(trace.size.toDouble())
            val fixes = CliRun.rows(run, "insight_commit_messages").filter { it.text("fixSource") != null }
                .map { it.text("commitSha") }
            assertThat(r.value("bugfixCommits")).isEqualTo(trace.count { it.text("commitSha") in fixes }.toDouble())
        }
    }

    @Test
    fun `counts and sums of a package`() {
        each("packages") { r, run ->
            val classes = CliRun.rows(run, "classes").filter { it.text("package") == r.text("package") }
            val pairs = CliRun.rows(run, "change_coupling_packages")
                .count { r.text("package") in listOf(it.text("source"), it.text("target")) }
            assertThat(r.value("classes")).isEqualTo(classes.size.toDouble())
            assertThat(r.value("linesChurned")).isEqualTo(classes.sumOf { it.value("linesChurned") })
            assertThat(r.value("coChangedPackages")).isEqualTo(pairs.toDouble())
            assertThat(r.value("linesOfCode")).isEqualTo(classes.sumOf { it.value("linesOfCode") })
            assertThat(r.num("daysSinceLastChange"))
                .isEqualTo(classes.mapNotNull { it.num("daysSinceLastChange") }.minOrNull())
            val commits = r.value("commits")
            near(r.num("bugfixCommitRatio"), if (commits == 0.0) null else r.value("bugfixCommits") / commits, "ratio")
        }
    }

    @Test
    fun `degree and index of Change Coupling`() {
        for (table in listOf("change_coupling_classes", "change_coupling_packages")) each(table) { r, _ ->
            val shared = r.value("sharedCommits")
            val both = r.value("commitsOfSource") + r.value("commitsOfTarget")
            near(r.num("couplingDegree"), shared / (both / 2), "degree")
            near(r.num("jaccardIndex"), shared / (both - shared), "index")
            assertThat(r.text("source")!!).isLessThan(r.text("target")!!)
        }
    }

    @Test
    fun `score, rank and stable mark of the churn and size of a class`() {
        each("insight_churn_size") { r, _ ->
            val idle = r.num("daysSinceLastChange")
            val score = if (idle == null) {
                0.0
            } else {
                r.value("commits") * ln(1 + r.value("linesOfCode")) * 2.0.pow(-idle / HALF_LIFE)
            }
            val mean = r.num("meanDaysBetweenChanges")
            near(r.num("churnSizeScore"), score, "score")
            assertThat(r.flag("stableClass")).isEqualTo(mean != null && mean >= STABLE_PERIOD)
        }
        for (run in runs) {
            val ranked = CliRun.rows(run, "insight_churn_size").sortedBy { it.value("churnSizeRank") }
            assertThat(ranked.map { it.value("churnSizeRank") }).isEqualTo(List(ranked.size) { it + 1.0 })
            assertThat(ranked).isSortedAccordingTo(
                compareBy({ -it.value("churnSizeScore") }, { it.text("class") })
            )
        }
    }

    @Test
    fun `rank and limits of the repeat offenders`() {
        each("insight_repeat_offenders") { r, _ ->
            near(r.num("bugfixCommitRatio"), r.value("bugfixCommits") / r.value("commits"), "ratio")
            assertThat(r.value("commits")).isGreaterThanOrEqualTo(3.0)
            assertThat(r.value("bugfixCommits")).isGreaterThanOrEqualTo(1.0)
        }
        assertThat(CliRun.rows(full, "insight_repeat_offenders").sortedBy { it.value("repeatOffenderRank") })
            .isSortedAccordingTo(
                compareBy({ -it.value("bugfixCommits") }, { -it.value("bugfixCommitRatio") }, { it.text("class") })
            )
    }

    @Test
    fun `flags of a commit message`() {
        each("insight_commit_messages") { r, _ ->
            assertThat(
                r.flag("bigBangCommit")
            ).isEqualTo(r.value("filesChanged") > 20 || r.value("linesChanged") > 1000)
            assertThat(r.flag("shortSubject")).isEqualTo(r.value("subjectLength") < 10)
            assertThat(r.flag("hasIssueKey")).isEqualTo(r.text("issueKeys") != "")
            assertThat(r.flag("bugfix")).isEqualTo(r.text("fixSource") != null)
        }
    }

    @Test
    fun `the risk score of a commit is the sum of the weights of its flags`() {
        val weights = mapOf(
            "bigBangCommit" to 3.0,
            "lateNight" to 2.0,
            "touchesTopChurnSizeClass" to 2.0,
            "noIssueKey" to 1.5,
            "authorNewToModule" to 1.5,
        )
        each("insight_commit_risk") { r, _ ->
            near(r.num("commitRiskScore"), weights.filterKeys { r.flag(it) }.values.sum(), "score")
        }
    }

    @Test
    fun `counts of a feature and of an author`() {
        each("insight_features") { r, run ->
            val classes = CliRun.rows(run, "insight_feature_classes")
                .filter { it.text("issueKey") == r.text("issueKey") }
            assertThat(r.value("classes")).isEqualTo(classes.size.toDouble())
            assertThat(r.value("packages")).isEqualTo(classes.map { it.text("package") }.toSet().size.toDouble())
            val trace = CliRun.rows(run, "insight_feature_commits").filter { it.text("issueKey") == r.text("issueKey") }
            val fixes = CliRun.rows(run, "insight_commit_messages").filter { it.flag("bugfix") }
                .map { it.text("commitSha") }
            assertThat(r.value("commits")).isEqualTo(trace.size.toDouble())
            assertThat(r.value("commits")).isEqualTo(r.value("commitsFromMessage") + r.value("commitsFromMerge"))
            assertThat(r.value("commitsFromMerge"))
                .isEqualTo(trace.count { it.text("keySource") == "MERGE" }.toDouble())
            assertThat(r.value("bugfixCommits")).isEqualTo(trace.count { it.text("commitSha") in fixes }.toDouble())
        }
        each("insight_authors") { r, run ->
            val commits = CliRun.rows(run, "insight_commit_messages").count { it.text("author") == r.text("author") }
            assertThat(r.value("commits")).isEqualTo(commits.toDouble())
        }
        each("insight_late_night_commits") { r, run ->
            val late = CliRun.rows(run, "insight_commit_risk")
                .count { it.text("author") == r.text("author") && it.flag("lateNight") }
            assertThat(r.value("lateNightCommits")).isEqualTo(late.toDouble())
            near(r.num("lateNightCommitRatio"), late / r.value("commits"), "ratio")
        }
        each("insight_author_graph") { r, _ ->
            val together = maxOf(1.0, r.value("coAuthoredCommits"))
            near(r.num("coordinationGapRatio"), r.value("sharedFiles") / together, "ratio")
            assertThat(r.text("authorA")!!).isLessThan(r.text("authorB")!!)
        }
    }

    @Test
    fun `the number of authors by DoA and the relative churn`() {
        each("insight_ownership_doa") { r, _ ->
            val names = r.text("doaAuthors").orEmpty().split(";").filter { it.isNotEmpty() }
            assertThat(r.value("doaAuthorCount")).isEqualTo(names.size.toDouble())
        }
        each("insight_history_risk_score") { r, run ->
            val churned = classRow(run, "classes", r).value("linesChurned")
            val size = classRow(run, "insight_churn_size", r).value("linesOfCode")
            near(r.num("relativeChurn"), churned / maxOf(1.0, size), "relative churn")
        }
    }

    @Test
    fun `the history risk score is the weighted Z-scores between the worst and the best class`() {
        for (run in runs) {
            val rows = CliRun.rows(run, "insight_history_risk_score")
            val parts = listOf<Pair<Double, (JsonObject) -> Double>>(
                0.3 to { it.num("relativeChurn") ?: 0.0 },
                0.3 to { it.num("blameMinorContributors") ?: 0.0 },
                0.2 to { 1 / maxOf(1.0, it.value("doaAuthorCount")) },
                0.1 to { it.num("fractalValue") ?: 0.0 },
                0.1 to { if (it.flag("doaMainAuthorInactive")) 1.0 else 0.0 },
            )
            val scores = parts.map { (weight, part) -> zScores(rows.map(part)).map { weight * it } }
            val sums = rows.indices.map { i -> scores.sumOf { it[i] } }
            rows.forEachIndexed { i, r ->
                val score = 10 * (sums[i] - sums.min()) / (sums.max() - sums.min())
                near(r.num("historyRiskScore"), score, "score", FROM_ROUNDED_COLUMNS)
                val risk = r.value("historyRiskScore")
                val expected = if (risk > 7) "REFACTOR" else if (risk > 4) "SUPERVISE" else "OK"
                assertThat(r.text("historyRiskClass")).isEqualTo(expected)
            }
        }
    }

    private fun zScores(values: List<Double>): List<Double> {
        val mean = values.average()
        val deviation = sqrt(values.sumOf { (it - mean) * (it - mean) } / values.size)
        return values.map { if (deviation == 0.0) 0.0 else (it - mean) / deviation }
    }

    @Test
    fun `the summary counts what the commit table lists`() {
        for (run in runs) {
            val summary = CliRun.summary(run)
            val commits = CliRun.rows(run, "insight_commit_messages")
            val keyed = commits.count { it.flag("hasIssueKey") }
            assertThat(summary.value("bugfixCommitsMatched")).isEqualTo(commits.count { it.flag("bugfix") }.toDouble())
            val main = listOf("Merge", "Squash", "Direct").sumOf { summary.value("mainBranch${it}Commits") }
            assertThat(main).isEqualTo(summary.value("mainBranchCommits"))
            assertThat(summary.value("commitsWithAnyKey")).isEqualTo(keyed + summary.value("commitsKeyedByMerge"))
            assertThat(summary.value("commitsByAutomatedAuthors"))
                .isEqualTo(commits.count { it.flag("automatedAuthor") }.toDouble())
            near(summary.num("commitsWithIssueKeyRatio"), keyed.toDouble() / commits.size, "ratio")
            assertThat(summary.value("totalCommitsScanned") - summary.value("commitsFilteredOut"))
                .isEqualTo(commits.size.toDouble())
        }
    }

    // ---------------------------------------------------------------- worked out by hand from the history

    private fun classRow(run: Path, table: String, like: JsonObject) =
        CliRun.rows(run, table).single { it.text("class") == like.text("class") }

    /** The [columns] of every row of the full run as one text, by the value of [key]. */
    private fun byKey(table: String, key: String, vararg columns: String): Map<String?, String> =
        CliRun.rows(full, table).associate { r -> r.text(key) to columns.joinToString(" ") { r.text(it).toString() } }

    @Test
    fun `commits, dates and authors of a class`() {
        val actual = byKey(
            "classes", "class", "commits", "linesAdded", "linesDeleted", "bugfixCommits", "daysSinceFirstCommit",
            "daysSinceLastChange", "authors", "mainAuthorByCommits", "mainAuthorCommitRatio", "majorityAuthorCount",
            "activeAuthorsRatio", "fractalValue", "linesOfCode"
        )
        assertThat(actual).isEqualTo(
            mapOf(
                "shop.order.Basket" to "3 5 0 0 813 2 2 Bob 0.667 1 0.500 0.444 5",
                "shop.order.Order" to "4 7 0 1 813 2 3 Bob 0.500 2 0.667 0.625 7",
                "shop.pay.Bank" to "4 7 0 3 813 70 3 Ann 0.500 2 0.667 0.625 7",
                "shop.pay.Payment" to "6 9 1 4 148 2 2 Ann 0.500 2 1.000 0.500 8",
            )
        )
    }

    @Test
    fun `commits, fixes and authors of a package`() {
        assertThat(
            byKey("packages", "package", "commits", "bugfixCommits", "authors", "majorityAuthorCount")
        ).isEqualTo(
            mapOf("shop.order" to "5 1 3 1", "shop.pay" to "7 4 3 2")
        )
    }

    @Test
    fun `the storm of fixes of a class`() {
        val actual =
            byKey("insight_bugfix_storms", "class", "bugfixStorms", "bugfixCommits", "firstStormStart", "lastStormEnd")
        val storm = "2026-01-12 2026-01-20"
        assertThat(actual).isEqualTo(
            mapOf("shop.pay.Bank" to "1 3 $storm", "shop.pay.Payment" to "1 4 $storm")
        )
    }

    @Test
    fun `authorship by DoA and blame`() {
        val actual = byKey(
            "insight_ownership_doa", "class", "doaMainAuthor", "doaMainAuthorValue", "doaAuthors",
            "doaMainAuthorInactive", "singleAuthorFile", "blameMinorContributors", "blameLines"
        )
        assertThat(actual).isEqualTo(
            mapOf(
                "shop.order.Basket" to "Cem 4.202 Bob;Cem true false 0 5",
                "shop.order.Order" to "Cem 4.110 Cem true false 0 7",
                "shop.pay.Bank" to "Cem 4.110 Cem true false 0 7",
                "shop.pay.Payment" to "Ann 4.438 Ann;Bob false false 0 8",
                "manual.md" to "Ann 4.332 Ann false false 1 1101",
            )
        )
    }

    /** Cem leaves with three files, then Ann and Bob have two each and the name decides: Ann; two of five are left. */
    @Test
    fun `the Truck Factor of the project and of a package`() {
        assertThat(byKey("insight_truck_factor", "scopeName", "files", "truckFactor", "authors")).containsAllEntriesOf(
            mapOf(
                "(project)" to "5 2 3",
                "shop.order" to "2 2 2",
                "shop.pay" to "2 3 3",
            )
        )
    }

    @Test
    fun `the time of day of a commit and the experience of its author`() {
        val rows = CliRun.rows(full, "insight_commit_risk").associateBy { it.text("commitSha") }
        fun numbers(flag: String) = shas.indices.filter { rows.getValue(shas[it]).flag(flag) }.map { it + 1 }
        assertThat(numbers("lateNight")).containsExactly(4, 8)
        assertThat(numbers("bigBangCommit")).containsExactly(9)
        assertThat(numbers("noIssueKey")).containsExactly(1, 7, 8, 9, 10)
        assertThat(numbers("touchesTopChurnSizeClass")).containsExactly(1, 2, 3, 4, 5, 6, 7, 8)
        assertThat(numbers("authorNewToModule")).containsExactly(1, 2, 3, 9, 10)
        assertThat(rows.getValue(shas[7]).text("commitDate")).isEqualTo("2026-03-29")
    }

    @Test
    fun `features, authors and the work between them`() {
        assertThat(byKey("insight_features", "issueKey", "commits", "authors", "firstCommitDate", "lastCommitDate"))
            .isEqualTo(
                mapOf(
                    "SHOP-1" to "2 2 2025-11-03 2025-11-08",
                    "SHOP-2" to "2 1 2026-01-12 2026-01-14",
                    "SHOP-3" to "1 1 2026-01-20 2026-01-20",
                )
            )
        assertThat(byKey("insight_features", "issueKey", "issueKeyKind", "bugfixCommits", "commitsFromMessage"))
            .isEqualTo(mapOf("SHOP-1" to "TICKET 1 2", "SHOP-2" to "TICKET 2 2", "SHOP-3" to "TICKET 1 1"))
        assertThat(byKey("insight_authors", "author", "firstCommitDate", "lastCommitDate", "commits", "classes"))
            .isEqualTo(
                mapOf(
                    "Ann" to "2025-11-03 2026-03-30 4 3",
                    "Bob" to "2025-11-08 2026-03-31 5 4",
                    "Cem" to "2024-01-08 2024-01-08 1 3",
                )
            )
        assertThat(byKey("insight_late_night_commits", "author", "lateNightCommits", "weekendCommits"))
            .isEqualTo(mapOf("Ann" to "1 0", "Bob" to "1 1", "Cem" to "0 0"))
        val edges = CliRun.rows(full, "insight_author_graph")
            .map { r -> listOf("authorA", "authorB", "sharedFiles", "coAuthoredCommits").map { r.text(it) } }
        assertThat(edges).containsExactlyInAnyOrder(listOf("Ann", "Bob", "4", "1"), listOf("Bob", "Cem", "3", "0"))
        val cross = CliRun.rows(full, "insight_cross_owner_changes")
            .map { r -> listOf("author", "fileOwner", "commitsOnOwnedFiles").map { r.text(it) } }
        assertThat(cross).containsExactlyInAnyOrder(
            listOf("Ann", "Bob", "1"),
            listOf("Bob", "Ann", "4"),
            listOf("Cem", "Ann", "1"),
            listOf("Cem", "Bob", "1"),
        )
    }

    private companion object {
        /** Three decimals are written. */
        const val ROUNDED = 0.00051

        /** A score computed again from columns that are rounded themselves. */
        const val FROM_ROUNDED_COLUMNS = 0.02
        const val HALF_LIFE = 180.0
        const val STABLE_PERIOD = 90.0
    }
}

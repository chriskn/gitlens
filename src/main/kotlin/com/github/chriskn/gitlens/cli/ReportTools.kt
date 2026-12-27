package com.github.chriskn.gitlens.cli

import com.github.chriskn.gitlens.analyzer.CheckRules
import com.github.chriskn.gitlens.analyzer.TruckFactorCalculator
import com.github.chriskn.gitlens.export.table.Report
import com.github.chriskn.gitlens.export.table.flag
import com.github.chriskn.gitlens.export.table.int
import com.github.chriskn.gitlens.export.table.number
import com.github.chriskn.gitlens.export.table.text
import com.github.chriskn.gitlens.model.CheckInput
import com.github.chriskn.gitlens.model.CheckOutcome
import com.github.chriskn.gitlens.model.CheckThresholds
import com.github.chriskn.gitlens.model.Metric
import com.github.chriskn.gitlens.model.OwnershipFlags
import kotlinx.serialization.json.JsonObject

/**
 * `gitlens check`: limits on the numbers of a report. The rules need `ownership_doa` (a run with `--blame`). A rule
 * whose insight is not in the report is skipped and named, it is not passed silently.
 */
class ReportChecker(private val report: Report, private val limits: CheckThresholds) {

    fun check(): List<CheckOutcome> = CheckRules(limits).check(
        CheckInput(
            truckFactor = report.table("insight_truck_factor")?.firstOrNull { it.text(Metric.SCOPE) == "PROJECT" }
                ?.let { it.int(Metric.TRUCK_FACTOR) ?: 0 },
            ownership = report.table("insight_ownership_doa")?.filter { it.text(Metric.DOA_MAIN_AUTHOR) != null }
                ?.map { OwnershipFlags(it.flag(Metric.MAIN_AUTHOR_INACTIVE), it.flag(Metric.SINGLE_AUTHOR_FILE)) },
        )
    )
}

private fun projectTruckFactor(report: Report): Int? = report.table("insight_truck_factor")
    ?.firstOrNull { it.text(Metric.SCOPE) == "PROJECT" }?.int(Metric.TRUCK_FACTOR)

/** A value in report A and in report B. */
class BeforeAfter<T>(val before: T, val after: T)

/** The classes whose main author is inactive only in report B and those whose main author no longer is. */
class InactiveMovement(val new: List<String>, val resolved: List<String>)

/** The numbers of the summary of `gitlens diff`, each in report A and in report B. */
class SummaryChange(val classes: BeforeAfter<Int>, val truckFactor: BeforeAfter<Int?>)

/** What changed between two reports of the same repository (`gitlens diff`). */
class ReportDelta(
    val labels: BeforeAfter<String>,
    val notes: List<String>,
    val summary: SummaryChange,
    val inactive: InactiveMovement,
    val churnGainers: List<Triple<String, Long, Long>>,
)

/**
 * `gitlens diff`: compares two report directories. A class is new with an inactive main author when that holds in B
 * but not in A (or it did not exist there); resolved is the opposite. The biggest churn gainers are the classes with
 * the largest rise of `Lines Churned`. The classes are compared by name: the files of one name are one class with the
 * sum of their churn, and one file with an inactive main author is enough. The summary counts every file. Reports of
 * different periods are compared as they are and the note says so.
 */
class ReportDiff(private val a: Report, private val b: Report) {

    private fun label(r: Report) =
        "${r.summaryValue(Metric.GIT_COMMIT_SHA)?.take(SHORT_SHA_LENGTH)} (${r.summaryValue(Metric.WINDOW_END_DATE)})"

    /** The churn of every class name. */
    private fun churnOf(r: Report): Map<String, Long> = r.table("classes").orEmpty()
        .groupBy { it.text(Metric.CLASS_FQN)!! }
        .mapValues { (_, files) -> files.sumOf { it.number(Metric.LINES_CHURNED)?.toLong() ?: 0L } }

    /** Whether the main author of a file is inactive, by class name or path with an entry for every file. */
    private fun inactive(r: Report): Map<String, List<Boolean>>? = r.table("insight_ownership_doa")
        ?.groupBy({ it.text(Metric.CLASS_FQN)!! }, { it.flag(Metric.MAIN_AUTHOR_INACTIVE) })

    fun diff(): ReportDelta {
        val inactiveA = inactive(a)
        val inactiveB = inactive(b)
        val notes = notes(inactiveA == null || inactiveB == null)

        return ReportDelta(
            labels = BeforeAfter(label(a), label(b)),
            notes = notes,
            summary = SummaryChange(
                classes = BeforeAfter(a.table("classes").orEmpty().size, b.table("classes").orEmpty().size),
                truckFactor = BeforeAfter(projectTruckFactor(a), projectTruckFactor(b)),
            ),
            inactive = movement(inactiveA, inactiveB),
            churnGainers = gainers(churnOf(a), churnOf(b)),
        )
    }

    private fun notes(ownershipMissing: Boolean): List<String> {
        val notes = ArrayList<String>()
        if (a.summaryValue(Metric.WINDOW_START_DATE) != b.summaryValue(Metric.WINDOW_START_DATE)) {
            notes.add("The periods start on different days; churn values are not directly comparable.")
        }
        if (ownershipMissing) {
            notes.add("Ownership is not in both reports; inactive main authors are left out.")
        }
        return notes
    }

    /** What became inactive and what stopped being so although it still exists; nothing without both tables. */
    private fun movement(before: Map<String, List<Boolean>>?, after: Map<String, List<Boolean>>?): InactiveMovement {
        if (before == null || after == null) return InactiveMovement(emptyList(), emptyList())
        fun Map<String, List<Boolean>>.isInactive(name: String) = this[name].orEmpty().any { it }
        return InactiveMovement(
            new = after.keys.filter { after.isInactive(it) && !before.isInactive(it) }.sorted(),
            resolved = before.keys.filter { before.isInactive(it) && it in after && !after.isInactive(it) }.sorted(),
        )
    }

    private fun gainers(before: Map<String, Long>, after: Map<String, Long>) = after.mapNotNull { (cls, churn) ->
        val old = before[cls] ?: 0L
        if (churn > old) Triple(cls, old, churn) else null
    }.sortedWith(compareBy({ -(it.third - it.second) }, { it.first })).take(LISTED_GAINERS)
}

/** One file of the offboarding simulation. */
class OffboardRow(
    val classFqn: String,
    val repoPath: String,
    val ownersBefore: List<String>,
    val ownersAfter: List<String>
) {
    val orphaned: Boolean get() = ownersBefore.isNotEmpty() && ownersAfter.isEmpty()
}

class OffboardResult(
    val removed: Set<String>,
    val rows: List<OffboardRow>,
    /** Computed from the names of the authors; [truckFactorOfReport] knows people of one name apart. */
    val truckFactorBefore: Int,
    val truckFactorAfter: Int,
    val files: Int,
    val truckFactorOfReport: Int?
)

/**
 * `gitlens offboard`: what if these authors left? Works on the authors by Avelino et al. of every file (`doa_authors`
 * of `gitlens_insight_ownership_doa`). A file is orphaned when all its authors are in the removed set. The Truck Factor
 * is computed again with the same greedy procedure as the insight and the coverage from the summary of the report.
 */
object Offboarding {

    fun simulate(report: Report, removed: Set<String>): OffboardResult {
        val table = report.table("insight_ownership_doa") ?: throw OffboardException(
            "The report has no " +
                "json/gitlens_insight_ownership_doa.json; run gitlens with --blame first."
        )
        val withHistory = table.filter { it.text(Metric.DOA_MAIN_AUTHOR) != null }
        val names = removed + withHistory.mapNotNull { it.text(Metric.DOA_MAIN_AUTHOR) }
        fun authorsOf(row: JsonObject) = authorsOf(row, names)
        val owners: Map<String, Set<String>> =
            withHistory.associate { it.text(Metric.REPO_PATH)!! to authorsOf(it).toSet() }
        val ids = owners.keys.sorted()
        val coverage = report.summaryValue("config.insights.truckFactor.coverage")?.toDoubleOrNull() ?: DEFAULT_COVERAGE
        val before = TruckFactorCalculator.count(ids, owners, coverage, naturalOrder())
        val after = TruckFactorCalculator.count(
            ids,
            owners.mapValues { (_, o) -> o - removed },
            coverage,
            naturalOrder()
        )
        val rows = withHistory.filter { authorsOf(it).any { a -> a in removed } }
            .map {
                OffboardRow(
                    it.text(Metric.CLASS_FQN)!!,
                    it.text(Metric.REPO_PATH).orEmpty(),
                    authorsOf(it),
                    authorsOf(it).filter { a -> a !in removed }
                )
            }
            .sortedWith(compareBy({ it.classFqn }, { it.repoPath }))
        return OffboardResult(removed, rows, before, after, withHistory.size, projectTruckFactor(report))
    }

    /** The names of the authors of every file, or an empty set for a report without them. */
    fun knownAuthors(report: Report, asked: Collection<String> = emptyList()): Set<String> =
        report.table("insight_ownership_doa").orEmpty().flatMap { authorsOf(it, asked) }.toSet()

    /** Whether [name] stands as a whole among the authors of a file. */
    fun isAuthor(report: Report, name: String): Boolean = name.isNotEmpty() &&
        report.table("insight_ownership_doa").orEmpty().any { ";${it.text(Metric.DOA_AUTHORS)};".contains(";$name;") }

    /** The authors of a file; the names in [whole] stay one author although they hold the separator. */
    private fun authorsOf(row: JsonObject, whole: Collection<String>): List<String> {
        var rest = ";${row.text(Metric.DOA_AUTHORS).orEmpty()};"
        val found = whole.filter { ';' in it && rest.contains(";$it;") }
        found.forEach { rest = rest.replace(";$it;", ";") }
        return (found + rest.split(';').filter { it.isNotEmpty() }).sorted()
    }
}

private const val SHORT_SHA_LENGTH = 8
private const val LISTED_GAINERS = 10
private const val DEFAULT_COVERAGE = 0.5

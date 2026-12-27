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
 * `gitlens check`: limits on the numbers of a report. `truck-factor-min` and the inactive and single-author ratios need
 * `ownership_doa` (a run with `--blame`), `history-risk-refactor-ratio` needs `history_risk_score`. A rule whose
 * insight is not in the report is skipped and named, it is not passed silently.
 */
class ReportChecker(private val report: Report, private val limits: CheckThresholds) {

    fun check(): List<CheckOutcome> = CheckRules(limits).check(
        CheckInput(
            truckFactor = report.table("insight_truck_factor")?.firstOrNull { it.text(Metric.SCOPE) == "PROJECT" }
                ?.let { it.int(Metric.TRUCK_FACTOR) ?: 0 },
            ownership = report.table("insight_ownership_doa")?.filter { it.text(Metric.DOA_MAIN_AUTHOR) != null }
                ?.map { OwnershipFlags(it.flag(Metric.MAIN_AUTHOR_INACTIVE), it.flag(Metric.SINGLE_AUTHOR_FILE)) },
            refactor = report.table("insight_history_risk_score")
                ?.map { it.text(Metric.HISTORY_RISK_CLASS) == "REFACTOR" },
        )
    )
}

/** A value in report A and in report B. */
class BeforeAfter<T>(val before: T, val after: T)

/** The classes that became a risk in report B and the classes that stopped being one. */
class RiskMovement(val new: List<String>, val resolved: List<String>)

/** The numbers of the summary of `gitlens diff`, each in report A and in report B. */
class SummaryChange(val classes: BeforeAfter<Int>, val truckFactor: BeforeAfter<Int?>, val refactor: BeforeAfter<Int?>)

/** What changed between two reports of the same repository (`gitlens diff`). */
class ReportDelta(
    val labels: BeforeAfter<String>,
    val notes: List<String>,
    val summary: SummaryChange,
    val risk: RiskMovement,
    val churnGainers: List<Triple<String, Long, Long>>,
)

/**
 * `gitlens diff`: compares two report directories. A class is a new risk when it is REFACTOR in B but was not in A (or
 * did not exist) or when its main author is inactive in B but was not in A; resolved is the opposite. The biggest churn
 * gainers are the classes with the largest rise of `Lines Churned`. Reports of different periods are compared as they
 * are and the note says so.
 */
class ReportDiff(private val a: Report, private val b: Report) {

    private fun label(r: Report) =
        "${r.summaryValue(Metric.GIT_COMMIT_SHA)?.take(SHORT_SHA_LENGTH)} (${r.summaryValue(Metric.WINDOW_END_DATE)})"

    private fun classesOf(r: Report): Map<String, JsonObject> =
        r.table("classes").orEmpty().associateBy { it.text(Metric.CLASS_FQN)!! }

    private fun truckFactor(r: Report) =
        r.table("insight_truck_factor")?.firstOrNull { it.text(Metric.SCOPE) == "PROJECT" }?.int(Metric.TRUCK_FACTOR)

    private fun risk(r: Report) =
        r.table(
            "insight_history_risk_score"
        )?.associate { it.text(Metric.CLASS_FQN)!! to it.text(Metric.HISTORY_RISK_CLASS) }

    private fun inactive(r: Report) = r.table("insight_ownership_doa")
        ?.filter { it.flag(Metric.MAIN_AUTHOR_INACTIVE) }?.map { it.text(Metric.CLASS_FQN)!! }?.toSet()

    fun diff(): ReportDelta {
        val classesA = classesOf(a)
        val classesB = classesOf(b)
        val riskA = risk(a)
        val riskB = risk(b)
        val inactiveA = inactive(a)
        val inactiveB = inactive(b)
        val notes = notes(riskA == null || riskB == null, inactiveA == null || inactiveB == null)

        val newRisk = sortedSetOf<String>()
        val resolved = sortedSetOf<String>()
        if (riskA != null && riskB != null) refactorMovements(riskA, riskB, newRisk, resolved)
        if (inactiveA != null && inactiveB != null) {
            for (cls in inactiveB) if (cls !in inactiveA) newRisk.add(cls)
            for (cls in inactiveA) if (cls !in inactiveB && cls in classesB) resolved.add(cls)
        }

        return ReportDelta(
            labels = BeforeAfter(label(a), label(b)),
            notes = notes,
            summary = SummaryChange(
                classes = BeforeAfter(classesA.size, classesB.size),
                truckFactor = BeforeAfter(truckFactor(a), truckFactor(b)),
                refactor = BeforeAfter(
                    riskA?.values?.count { it == "REFACTOR" },
                    riskB?.values?.count { it == "REFACTOR" }
                ),
            ),
            risk = RiskMovement(newRisk.toList(), resolved.toList()),
            churnGainers = gainers(classesA, classesB),
        )
    }

    private fun notes(riskMissing: Boolean, ownershipMissing: Boolean): List<String> {
        val notes = ArrayList<String>()
        if (a.summaryValue(Metric.WINDOW_START_DATE) != b.summaryValue(Metric.WINDOW_START_DATE)) {
            notes.add("The periods start on different days; churn values are not directly comparable.")
        }
        if (riskMissing) {
            notes.add("History risk is not in both reports; REFACTOR counts and risk changes are left out.")
        }
        if (ownershipMissing) {
            notes.add("Ownership is not in both reports; inactive main authors are left out.")
        }
        return notes
    }

    private fun refactorMovements(
        riskA: Map<String, String?>,
        riskB: Map<String, String?>,
        newRisk: MutableSet<String>,
        resolved: MutableSet<String>,
    ) {
        for ((cls, c) in riskB) if (c == "REFACTOR" && riskA[cls] != "REFACTOR") newRisk.add(cls)
        for ((cls, c) in riskA) if (c == "REFACTOR" && riskB[cls] != null && riskB[cls] != "REFACTOR") resolved.add(cls)
    }

    private fun gainers(
        classesA: Map<String, JsonObject>,
        classesB: Map<String, JsonObject>,
    ): List<Triple<String, Long, Long>> = classesB.mapNotNull { (cls, row) ->
        val after = row.number(Metric.LINES_CHURNED)?.toLong() ?: return@mapNotNull null
        val before = classesA[cls]?.number(Metric.LINES_CHURNED)?.toLong() ?: 0L
        if (after > before) Triple(cls, before, after) else null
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
    val truckFactorBefore: Int,
    val truckFactorAfter: Int,
    val files: Int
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
        return OffboardResult(removed, rows, before, after, withHistory.size)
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

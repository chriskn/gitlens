package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.Facts
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.OwnershipRow
import com.github.chriskn.gitlens.model.TruckFactorRow
import java.time.LocalDate
import kotlin.math.ln

/**
 * A file of the ownership insight: [id] is the `class_fqn` or, without a JVM class, the `repo_path`. Two files can have
 * the same `class_fqn`, so inside the insight a file is known by its [path].
 */
class OwnershipElement(val id: String, val packageName: String, val path: String)

class OwnershipInsightResult(
    val rows: List<OwnershipRow>,
    val truckFactors: List<TruckFactorRow>,
    /** The authors by Avelino et al. of every element, by its path. */
    val owners: Map<String, Set<Identity>>,
)

/**
 * The blame lines per author of every blamed file, from the lines per commit. A commit that is not in [commits] is left
 * out.
 */
fun blameByAuthor(
    linesByCommit: Map<String, Map<String, Int>>,
    commits: List<HistoryCommit>
): Map<String, Map<Identity, Int>> {
    val author = commits.associate { it.sha to it.author }
    return linesByCommit.mapValues { (_, bySha) ->
        val byAuthor = HashMap<Identity, Int>()
        for ((sha, n) in bySha) author[sha]?.let { byAuthor.merge(it, n, Int::plus) }
        byAuthor
    }
}

/**
 * DoA and Truck Factor exactly after Avelino et al. (2016), `ownership_doa`:
 * `DoA = 3.293 + 1.098·FA + 0.164·DL − 0.321·ln(1 + AC)` with `FA` = 1 for the author of the first change in the read
 * period (the creator when the whole history is read), `DL` the number of changes by the author and `AC` the number of
 * changes by all others. An author of a file has a DoA of at least 3.293 and more than 0.75 of the highest DoA of the
 * file. The Truck Factor is found greedily: while at least `insights.truckFactor.coverage` of the files still have an
 * author, the author with the most files is removed and counted.
 *
 * `main_author_inactive`: the author with the highest DoA made no commit anywhere in the repository within
 * `insights.mainAuthorInactivePeriod` before the end of the period. `single_author_file`: one author changed the file
 * in the read period. `minor_contributors_blame`: authors with less than `insights.ownership.majorCutoff` of the blame
 * lines (Bird et al. count commits, hence the suffix); only given for a blamed file.
 */
class OwnershipInsight(private val settings: Settings, windowEnd: LocalDate) {

    private val inactiveBefore: LocalDate = settings.typed.mainAuthorInactivePeriod.before(windowEnd)

    private class Doa(val author: Identity, val value: Double)

    fun analyze(
        elements: List<OwnershipElement>,
        facts: Facts,
        blame: Map<String, Map<Identity, Int>>?
    ): OwnershipInsightResult {
        val lastCommitOf = facts.authors.associate { it.author to it.lastCommit }
        val rows = ArrayList<OwnershipRow>()
        val owners = HashMap<String, Set<Identity>>()
        val withHistory = HashSet<String>()
        for (e in elements) {
            val f = facts[e.path]
            val commits = f.commits
            val doa = doas(commits)
            val max = doa.maxOfOrNull { it.value }
            val main = doa.minWithOrNull(compareBy({ -it.value }, { it.author.name }, { it.author.email.orEmpty() }))
            val ownerSet = if (max == null) {
                emptySet()
            } else {
                doa.filter {
                    it.value / max > MAIN_OWNER_SHARE && it.value >= BASE
                }.map { it.author }.toSet()
            }
            owners[e.path] = ownerSet
            if (commits.isNotEmpty()) withHistory.add(e.path)
            val lines = blame?.get(e.path)
            val total = lines?.values?.sum()
            rows.add(
                OwnershipRow(
                    classFqn = e.id, packageName = e.packageName, repoPath = e.path,
                    doaMainAuthor = main?.author?.name, doaMainValue = main?.value,
                    doaAuthorCount = ownerSet.size,
                    doaAuthors = ownerSet.map { it.name }.sorted().joinToString(";"),
                    mainAuthorInactive = main?.let {
                        (lastCommitOf[it.author] ?: LocalDate.MIN).isBefore(inactiveBefore)
                    } ?: false,
                    singleAuthorFile = f.authors.distinctAuthors == 1,
                    minorContributorsBlame = if (lines == null || total == null || total == 0) {
                        null
                    } else {
                        lines.values.count {
                            it.toDouble() / total < settings.insights.ownership.majorCutoff
                        }
                    },
                    blameLines = total.takeIf { commits.isNotEmpty() },
                ),
            )
        }
        val byPath = elements.associateBy { it.path }
        val truck = ArrayList<TruckFactorRow>()
        val all = withHistory.toList()
        truck.add(truckFactor("PROJECT", "(project)", all, owners))
        // files without a class have no package; they count for the project only
        val byPackage = all.groupBy { byPath.getValue(it).packageName }.filterKeys { it.isNotEmpty() }
        for ((pkg, ids) in byPackage.toSortedMap()) truck.add(truckFactor("PACKAGE", pkg, ids, owners))
        return OwnershipInsightResult(rows, truck, owners)
    }

    private fun doas(commits: List<HistoryCommit>): List<Doa> {
        if (commits.isEmpty()) return emptyList()
        val creator = commits.first().author // the first change in history, whatever its clock said
        val own = commits.groupingBy { it.author }.eachCount()
        return own.map { (author, dl) ->
            val ac = commits.size - dl
            Doa(
                author,
                BASE + FIRST_AUTHOR_WEIGHT * (if (author == creator) 1 else 0) + DELIVERIES_WEIGHT * dl -
                    ACCEPTANCES_WEIGHT * ln(1.0 + ac)
            )
        }
    }

    private fun truckFactor(
        scope: String,
        name: String,
        ids: List<String>,
        owners: Map<String, Set<Identity>>
    ): TruckFactorRow {
        val authors = ids.flatMap { owners[it].orEmpty() }.toSet()
        val count = TruckFactorCalculator.count(
            ids,
            owners,
            settings.insights.truckFactor.coverage,
            compareBy<Identity>({ it.name }, { it.email.orEmpty() })
        )
        return TruckFactorRow(scope, name, ids.size, count, authors.size)
    }

    private companion object {
        const val BASE = 3.293
    }
}

private const val MAIN_OWNER_SHARE = 0.75
private const val FIRST_AUTHOR_WEIGHT = 1.098
private const val DELIVERIES_WEIGHT = 0.164
private const val ACCEPTANCES_WEIGHT = 0.321

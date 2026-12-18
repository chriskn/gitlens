package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.CouplingRow
import com.github.chriskn.gitlens.model.CouplingType
import com.github.chriskn.gitlens.model.Facts
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.SourceFile

/**
 * The Change Coupling tables of PRD 3.4 and the number of coupled packages per package (`co_changed_packages_count`).
 */
class CouplingResult(
    val classes: List<CouplingRow>,
    val packages: List<CouplingRow>,
    /** Commits with more than `filters.maxFilesPerCommit` files; they are left out here and only here (D24). */
    val excludedCommits: Int,
    val coChangedPackages: Map<String, Int>,
)

/**
 * Change Coupling after Code Maat (Tornhill): two elements are coupled by the commits that change both.
 * `shared_commits`, `source_commits` and `target_commits` are counted in the same set of commits, those with at most
 * `maxFilesPerCommit` files (D24). `coupling_degree = shared / average(source_commits, target_commits)` (D8),
 * `jaccard_index = shared / (source + target - shared)`. An element is a class (`class_fqn`) or, for a file without a
 * JVM class, the `repo_path`; only files of the analysed commit take part, along their renames. A pair is listed once,
 * `source_id < target_id`. A pair of packages is counted in commits, not derived from pairs of files.
 *
 * `coupling_type`: both elements are classes of one package: INTRA_PACKAGE; classes of two packages: CROSS_PACKAGE;
 * anything else (a file without a JVM class on either side, for example SQL, YAML or XML): CROSS_TECH.
 */
class CouplingAnalyzer(private val settings: Settings) {

    fun analyze(
        commits: List<HistoryCommit>,
        files: List<SourceFile>,
        otherPaths: Collection<String>,
        facts: Facts,
    ): CouplingResult {
        val limit = settings.filters.maxFilesPerCommit
        val excluded = commits.count { it.changes.size > limit }

        // element id -> the commits (sha) that touched it
        val packageOf = HashMap<String, String?>()
        val touchedBy = HashMap<String, MutableSet<String>>()
        fun add(id: String, pkg: String?, path: String) {
            packageOf.putIfAbsent(id, pkg)
            val set = touchedBy.getOrPut(id) { HashSet() }
            set.addAll(facts[path].couplingCommits)
        }
        for (f in files) add(f.classFqn, f.packageName, f.path)
        for (p in otherPaths) add(p, null, p)

        val classPairs = pairs(touchedBy) { a, b ->
            val pa = packageOf[a]
            val pb = packageOf[b]
            if (pa == null || pb == null) {
                CouplingType.CROSS_TECH
            } else if (pa == pb) {
                CouplingType.INTRA_PACKAGE
            } else {
                CouplingType.CROSS_PACKAGE
            }
        }

        val byPackage = HashMap<String, MutableSet<String>>()
        for ((id, shas) in touchedBy) packageOf[id]?.let { byPackage.getOrPut(it) { HashSet() }.addAll(shas) }
        val packagePairs = pairs(byPackage) { _, _ -> CouplingType.CROSS_PACKAGE }
        val coChanged = HashMap<String, Int>()
        for (row in packagePairs) {
            coChanged.merge(row.sourceId, 1, Int::plus)
            coChanged.merge(row.targetId, 1, Int::plus)
        }
        return CouplingResult(cap(classPairs), cap(packagePairs), excluded, coChanged)
    }

    /** All pairs that reach `minSharedCommits` and `minCouplingDegree`, in id order. */
    private fun pairs(touchedBy: Map<String, Set<String>>, type: (String, String) -> CouplingType): List<CouplingRow> {
        val ids = touchedBy.filterValues { it.isNotEmpty() }.keys.sorted()
        val index = HashMap<String, Int>(ids.size * 2)
        ids.forEachIndexed { i, id -> index[id] = i }
        // commit -> the elements it touched, as indices in id order
        val byCommit = HashMap<String, MutableList<Int>>()
        for ((id, shas) in touchedBy) {
            val i = index[id] ?: continue
            for (sha in shas) byCommit.getOrPut(sha) { ArrayList() }.add(i)
        }
        val keys = pairKeys(byCommit)
        return rowsOf(keys.keys, keys.size, ids, touchedBy, type)
    }

    /** The sorted keys (smaller id in the high bits, larger id in the low bits) of every pair that changed together. */
    private fun pairKeys(byCommit: Map<String, MutableList<Int>>): PairKeys {
        val keys = PairKeys()
        for (members in byCommit.values) {
            if (members.size < 2) continue
            members.sort()
            for (a in 0 until members.size) for (b in a + 1 until members.size) {
                keys.add((members[a].toLong() shl ID_BITS) or members[b].toLong())
            }
        }
        java.util.Arrays.sort(keys.keys, 0, keys.size)
        return keys
    }

    /** A growing array of primitive longs: the pair keys are too many to box. */
    private class PairKeys {
        var keys = LongArray(INITIAL_PAIR_CAPACITY)
        var size = 0

        fun add(key: Long) {
            if (size == keys.size) keys = keys.copyOf(size * 2)
            keys[size++] = key
        }
    }

    /** The rows for the sorted pair keys: a run of equal keys is the number of commits the pair shares. */
    private fun rowsOf(
        keys: LongArray,
        n: Int,
        ids: List<String>,
        touchedBy: Map<String, Set<String>>,
        type: (String, String) -> CouplingType,
    ): List<CouplingRow> {
        val rows = ArrayList<CouplingRow>()
        var i = 0
        while (i < n) {
            var j = i
            while (j < n && keys[j] == keys[i]) j++
            val shared = j - i
            val a = ids[(keys[i] ushr ID_BITS).toInt()]
            val b = ids[(keys[i] and LOW_ID_MASK).toInt()]
            val sa = touchedBy.getValue(a).size
            val sb = touchedBy.getValue(b).size
            val degree = shared / ((sa + sb) / 2.0)
            if (shared >= settings.changeCoupling.minSharedCommits &&
                degree >= settings.changeCoupling.minCouplingDegree
            ) {
                rows.add(CouplingRow(a, b, shared, sa, sb, degree, shared.toDouble() / (sa + sb - shared), type(a, b)))
            }
            i = j
        }
        return rows
    }

    /**
     * `changeCoupling.maxPairs`: keeps the pairs with the highest degree (then most shared commits), in id order again.
     */
    private fun cap(rows: List<CouplingRow>): List<CouplingRow> {
        val max = settings.changeCoupling.maxPairs
        if (max == null || rows.size <= max) return rows
        return rows.sortedWith(
            compareBy<CouplingRow>({ -it.couplingDegree }, { -it.sharedCommits }, { it.sourceId }, { it.targetId })
        )
            .take(max).sortedWith(compareBy({ it.sourceId }, { it.targetId }))
    }
}

private const val INITIAL_PAIR_CAPACITY = 1024
private const val ID_BITS = 32
private const val LOW_ID_MASK = 0xffffffffL

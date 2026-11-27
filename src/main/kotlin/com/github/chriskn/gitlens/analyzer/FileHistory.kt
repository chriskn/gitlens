package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import java.time.LocalDate
import java.time.ZoneOffset

/** One change of one file in one commit. */
class Touch(val commit: HistoryCommit, val change: FileChange)

/**
 * The history of the files of the analysed commit along their renames (PLAN-PRD §4: "Metriken laufen über die Rename-Kette
 * der Datei"). The commits are replayed from the oldest to the newest; a rename moves the identity of the file from the old
 * path to the new one, a deletion ends it, and a path that is added again is a new file. The chain ends at the start of
 * the read period: a rename before `since` is not seen (PLAN-PRD §2.3, point 5).
 *
 * [commitsNewestFirst] must list a parent after its children (`git rev-list --date-order`, Phase 10).
 */
object FileHistory {

    fun build(commitsNewestFirst: List<HistoryCommit>, tipPaths: Set<String>): Map<String, List<Touch>> {
        val idByPath = HashMap<String, Int>()
        val touches = ArrayList<MutableList<Touch>>()
        fun newId(): Int { touches.add(ArrayList()); return touches.size - 1 }

        for (commit in commitsNewestFirst.asReversed()) {
            for (change in commit.changes) {
                val id = when (change.changeType) {
                    ChangeType.ADDED, ChangeType.COPIED -> newId().also { idByPath[change.path] = it }
                    ChangeType.RENAMED -> {
                        val id = change.oldPath?.let { idByPath.remove(it) } ?: newId()
                        idByPath[change.path] = id
                        id
                    }
                    ChangeType.DELETED -> idByPath.remove(change.path) ?: newId()
                    ChangeType.MODIFIED -> idByPath.getOrPut(change.path) { newId() }
                }
                touches[id].add(Touch(commit, change))
            }
        }
        return tipPaths.associateWith { path -> idByPath[path]?.let { touches[it] } ?: emptyList() }
    }
}

/**
 * Who made how many of a set of commits: the main author, the smallest group with more than half of the commits and the
 * fragmentation of Fractal Figures (D'Ambros, Lanza, Gall 2005): `1 - sum of squares of the commit shares`.
 * Ties are decided by name and then e-mail, so the result does not depend on the order of the input.
 */
class AuthorStats private constructor(val total: Int, private val ranked: List<Pair<Identity, Int>>) {

    val authors: List<Identity> get() = ranked.map { it.first }
    val distinctAuthors: Int get() = ranked.size
    val mainAuthor: Identity? get() = ranked.firstOrNull()?.first
    val ownershipRatio: Double? get() = if (total == 0) null else ranked[0].second.toDouble() / total

    /** The smallest number of authors whose commits are more than 50 % of all; null without commits. */
    val majorityAuthors: Int?
        get() {
            if (total == 0) return null
            var sum = 0
            for ((i, a) in ranked.withIndex()) {
                sum += a.second
                if (sum * 2 > total) return i + 1
            }
            return ranked.size
        }

    val fractalValue: Double?
        get() = if (total == 0) null else 1.0 - ranked.sumOf { val p = it.second.toDouble() / total; p * p }

    companion object {
        fun of(commits: Collection<HistoryCommit>): AuthorStats {
            val counts = HashMap<Identity, Int>()
            for (c in commits) counts.merge(c.author, 1, Int::plus)
            val ranked = counts.entries.map { it.key to it.value }
                .sortedWith(compareBy<Pair<Identity, Int>>({ -it.second }, { it.first.name }, { it.first.email.orEmpty() }))
            return AuthorStats(commits.size, ranked)
        }
    }
}

fun HistoryCommit.utcDate(): LocalDate = committedAt.atOffset(ZoneOffset.UTC).toLocalDate()

package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.HistoryCommit
import java.time.LocalDate
import java.time.ZoneOffset

/** One change of one file in one commit. */
class Touch(val commit: HistoryCommit, val change: FileChange)

/**
 * The history of the files of the analysed commit along their renames (PLAN-PRD §4: "Metriken laufen über die
 * Rename-Kette der Datei"). The commits are replayed from the oldest to the newest; a rename moves the identity of the
 * file from the old path to the new one, a deletion ends it, and a path that is added again is a new file. The chain
 * ends at the start of the read period: a rename before `since` is not seen (PLAN-PRD §2.3, point 5).
 *
 * [commitsNewestFirst] must list a parent after its children (`git rev-list --date-order`, Phase 10).
 */
object FileHistory {

    fun build(commitsNewestFirst: List<HistoryCommit>, tipPaths: Set<String>): Map<String, List<Touch>> {
        val idByPath = HashMap<String, Int>()
        val touches = ArrayList<MutableList<Touch>>()
        fun newId(): Int {
            touches.add(ArrayList())
            return touches.size - 1
        }

        for (commit in commitsNewestFirst.asReversed()) {
            for (change in commit.changes) touches[idOf(change, idByPath, ::newId)].add(Touch(commit, change))
        }
        return tipPaths.associateWith { path -> idByPath[path]?.let { touches[it] } ?: emptyList() }
    }

    /** The id of the file a change belongs to; a rename keeps the id of the old path. */
    private fun idOf(change: FileChange, idByPath: MutableMap<String, Int>, newId: () -> Int): Int =
        when (change.changeType) {
            ChangeType.ADDED, ChangeType.COPIED -> newId().also { idByPath[change.path] = it }
            ChangeType.RENAMED -> {
                val id = change.oldPath?.let { idByPath.remove(it) } ?: newId()
                idByPath[change.path] = id
                id
            }
            ChangeType.DELETED -> idByPath.remove(change.path) ?: newId()
            ChangeType.MODIFIED -> idByPath.getOrPut(change.path) { newId() }
        }
}

fun HistoryCommit.utcDate(): LocalDate = committedAt.atOffset(ZoneOffset.UTC).toLocalDate()

package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.HistoryCommit
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One change of one file in one commit. */
class Touch(val commit: HistoryCommit, val change: FileChange)

/**
 * The history of the files of the analysed commit along their renames: the metrics follow the rename chain of a
 * file. The commits are replayed from the oldest to the newest; a rename moves the identity of the file from the old
 * path to the new one. A path that is added again after a deletion is a new file, while an add on a second branch of a
 * path that is alive belongs to the same file. The chain ends at the start of the read period: a rename before `since`
 * is not seen.
 *
 * [commitsNewestFirst] must list a parent after its children (`git rev-list --date-order`).
 */
object FileHistory {

    fun build(commitsNewestFirst: List<HistoryCommit>, tipPaths: Set<String>): Map<String, List<Touch>> {
        val ids = Ids()
        val touches = ArrayList<MutableList<Touch>>()

        for (commit in commitsNewestFirst.asReversed()) {
            for (change in commit.changes) {
                val id = ids.idOf(change) {
                    touches.add(ArrayList())
                    touches.size - 1
                }
                touches[id].add(Touch(commit, change))
            }
        }
        return tipPaths.associateWith { path -> ids.current(path)?.let { touches[it] } ?: emptyList() }
    }

    /**
     * The file ids by path. A path that a rename or a deletion removed is remembered: a commit on another branch,
     * listed later, can still change, delete or rename it, and a merge can keep a file that a branch deleted.
     */
    private class Ids {
        private val byPath = HashMap<String, Int>()
        private val renamedAway = HashMap<String, Int>()
        private val deleted = HashMap<String, Int>()

        /** The id of a path that exists in the analysed commit. */
        fun current(path: String): Int? = byPath[path] ?: deleted[path]

        /** The id of the file a change belongs to; a rename keeps the id of the old path. */
        fun idOf(change: FileChange, newId: () -> Int): Int = when (change.changeType) {
            ChangeType.ADDED -> (byPath[change.path] ?: newId()).also { start(change.path, it) }
            ChangeType.RENAMED -> rename(change, newId)
            ChangeType.DELETED -> delete(change.path, newId)
            ChangeType.MODIFIED -> modify(change.path, newId)
        }

        private fun rename(change: FileChange, newId: () -> Int): Int {
            val old = change.oldPath
            val id = old?.let { byPath.remove(it) ?: renamedAway[it] ?: deleted.remove(it) } ?: newId()
            if (old != null) renamedAway[old] = id
            start(change.path, id)
            return id
        }

        private fun delete(path: String, newId: () -> Int): Int {
            val id = byPath.remove(path) ?: return renamedAway[path] ?: deleted[path] ?: newId()
            deleted[path] = id
            return id
        }

        private fun modify(path: String, newId: () -> Int): Int =
            byPath[path] ?: renamedAway[path] ?: (deleted[path] ?: newId()).also { start(path, it) }

        private fun start(path: String, id: Int) {
            byPath[path] = id
            renamedAway.remove(path)
            deleted.remove(path)
        }
    }
}

fun HistoryCommit.utcDate(): LocalDate = committed.utcDate()

/** The whole days from [date] to [end]; a date after [end] (a commit with a clock that is ahead) counts as 0. */
fun daysBefore(date: LocalDate, end: LocalDate): Int = ChronoUnit.DAYS.between(date, end).toInt().coerceAtLeast(0)

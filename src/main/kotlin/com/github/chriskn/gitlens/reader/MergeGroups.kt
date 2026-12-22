package com.github.chriskn.gitlens.reader

/** A merge commit with the keys that `insights.issueKeyPatterns` found in its message. */
class MergeKeys(val sha: String, val committedEpoch: Long, val keys: List<String>)

/**
 * Which commits a merge brought into the history. The mainline is the chain of first parents from the analysed commit.
 * The commits of a merge with keys are those reachable from its second and further parents that are not on the
 * mainline: the walk stops at a mainline commit, at a commit outside the read period and at a commit that an inner
 * merge took before. Merges are handled oldest first, so a branch merged into a branch keeps the keys of the inner
 * merge. A merge without keys takes nothing, and a merge of the mainline into a branch takes nothing, because its
 * second parent is on the mainline.
 */
object MergeGroups {

    /** The keys of the merge that took a commit, for every commit that a merge with keys took. */
    fun keysByCommit(
        tip: String,
        parents: Map<String, List<String>>,
        merges: List<MergeKeys>
    ): Map<String, List<String>> {
        val mainline = mainline(tip, parents)
        val taken = HashMap<String, List<String>>()
        for (merge in merges.filter { it.keys.isNotEmpty() }.sortedWith(compareBy({ it.committedEpoch }, { it.sha }))) {
            val sides = parents[merge.sha].orEmpty().drop(1)
            val pending = ArrayDeque(sides)
            while (pending.isNotEmpty()) {
                val sha = pending.removeLast()
                val inside = sha in parents && sha !in mainline && sha !in taken
                if (inside) {
                    taken[sha] = merge.keys
                    pending.addAll(parents.getValue(sha))
                }
            }
        }
        return taken
    }

    private fun mainline(tip: String, parents: Map<String, List<String>>): Set<String> {
        val line = LinkedHashSet<String>()
        var current: String? = tip
        while (current != null && current in parents && line.add(current)) {
            current = parents.getValue(current).firstOrNull()
        }
        return line
    }
}

/** What the read of a history says about its merges: the analysed commit, the parents and the merges with messages. */
class MergeStructure(val tip: String, val parents: Map<String, List<String>>, val merges: List<RawMerge>) {
    companion object {
        val NONE = MergeStructure("", emptyMap(), emptyList())
    }
}

package com.github.chriskn.gitlens.reader

/** A merge commit with the keys that `insights.issueKeyPatterns` found in its message. */
class MergeKeys(val sha: String, val keys: List<String>)

/**
 * Which commits a merge brought into the history. The mainline is the chain of first parents from the analysed commit.
 * The commits of a merge with keys are those reachable from its second and further parents that are not on the
 * mainline and that no inner merge took before; a merge off the mainline (a branch merged into a branch) also leaves
 * out what its first parent already reaches, because the branch had those commits before. An inner merge is handled
 * before the outer one, by the parents and not by the dates, so a branch merged into a branch keeps the keys of the
 * inner merge. A merge without keys takes nothing, and a merge of the mainline into a branch takes nothing, because its
 * second parent is on the mainline.
 */
object MergeGroups {

    /**
     * The keys of the merge that took a commit, for every commit that a merge with keys took. [parents] lists the
     * children before their parents, as `git rev-list` does.
     */
    fun keysByCommit(
        tip: String,
        parents: Map<String, List<String>>,
        merges: List<MergeKeys>
    ): Map<String, List<String>> {
        val withKeys = merges.filter { it.keys.isNotEmpty() && it.sha in parents }
        if (withKeys.isEmpty()) return emptyMap()
        val position = HashMap<String, Int>(parents.size * 2)
        parents.keys.forEach { position[it] = position.size }
        val mainline = mainline(tip, parents)
        val taken = HashMap<String, List<String>>()
        for (merge in withKeys.sortedByDescending { position.getValue(it.sha) }) {
            val ancestry = parents.getValue(merge.sha)
            val reached = reach(ancestry.drop(1), parents) { it !in mainline }
            val own = reached.filter { it !in taken }
            val before = if (merge.sha in mainline || own.isEmpty()) {
                emptySet()
            } else {
                // a parent stands after its children, so nothing behind the last own commit leads to one of them
                val last = own.maxOf { position.getValue(it) }
                reach(ancestry.take(1), parents) { position.getValue(it) <= last }
            }
            for (sha in own) if (sha !in before) taken[sha] = merge.keys
        }
        return taken
    }

    /** The commits reachable from [starts] through commits that are in the list and that [follow] accepts. */
    private fun reach(
        starts: List<String>,
        parents: Map<String, List<String>>,
        follow: (String) -> Boolean
    ): Set<String> {
        val found = LinkedHashSet<String>()
        val pending = ArrayDeque(starts)
        while (pending.isNotEmpty()) {
            val sha = pending.removeLast()
            if (sha in parents && follow(sha) && found.add(sha)) pending.addAll(parents.getValue(sha))
        }
        return found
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

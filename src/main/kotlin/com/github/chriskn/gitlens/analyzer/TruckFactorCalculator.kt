package com.github.chriskn.gitlens.analyzer

/**
 * The Truck Factor after Avelino et al. (2016), greedy: while at least [coverage] of the files still have an author,
 * the author with the most files is removed and counted. One implementation for the insight and for `gitlens offboard`,
 * so both give the same number for the same data. Ties are decided by [order].
 */
object TruckFactorCalculator {

    fun <A> count(ids: List<String>, owners: Map<String, Set<A>>, coverage: Double, order: Comparator<A>): Int {
        val authors = ids.flatMap { owners[it].orEmpty() }.toSet()
        val removed = HashSet<A>()
        var count = 0
        fun covered() = if (ids.isEmpty()) {
            0.0
        } else {
            ids.count { id ->
                owners[id].orEmpty().any {
                    it !in removed
                }
            }.toDouble() / ids.size
        }
        while (covered() >= coverage) {
            val next = authors.filter { it !in removed }
                .minWithOrNull(compareBy<A> { a -> -ids.count { a in owners[it].orEmpty() } }.then(order)) ?: break
            removed.add(next)
            count++
        }
        return count
    }
}

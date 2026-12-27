package com.github.chriskn.gitlens.model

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
        get() = if (total == 0) {
            null
        } else {
            // one division of whole numbers: shares that are added up can miss an exact half
            val all = total.toLong() * total
            (all - ranked.sumOf { it.second.toLong() * it.second }).toDouble() / all
        }

    companion object {
        fun of(commits: Collection<HistoryCommit>): AuthorStats {
            val counts = HashMap<Identity, Int>()
            for (c in commits) counts.merge(c.author, 1, Int::plus)
            val ranked = counts.entries.map { it.key to it.value }
                .sortedWith(
                    compareBy<Pair<Identity, Int>>({ -it.second }, { it.first.name }, { it.first.email.orEmpty() })
                )
            return AuthorStats(commits.size, ranked)
        }
    }
}

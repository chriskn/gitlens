package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity

/**
 * One person has one [Identity] in the whole history: the same key everywhere, so a table that counts people, a table
 * that names them and the pseudonyms agree. The name shown is the most frequent one of the key, a tie goes to the
 * name that sorts first; the e-mail address is lower case.
 */
object PersonKeys {

    fun unify(commits: List<HistoryCommit>): List<HistoryCommit> {
        val counts = HashMap<String, HashMap<String, Int>>()
        fun count(id: Identity) {
            counts.getOrPut(id.key()) { HashMap() }.merge(id.name, 1, Int::plus)
        }
        for (c in commits) {
            count(c.author)
            c.features.coAuthors.forEach(::count)
        }
        val shown = counts.mapValues { (_, names) ->
            names.entries.sortedWith(compareBy({ -it.value }, { it.key })).first().key
        }

        fun unified(id: Identity) = Identity(shown.getValue(id.key()), id.email?.trim()?.lowercase()?.ifEmpty { null })

        return commits.map {
            it.copy(
                author = unified(it.author),
                features = it.features.copy(coAuthors = it.features.coAuthors.map(::unified).distinct())
            )
        }
    }
}

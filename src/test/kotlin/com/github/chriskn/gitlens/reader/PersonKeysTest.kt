package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.model.ChangeType
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.GitTime
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MessageFeatures
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant

class PersonKeysTest {

    private var counter = 0

    private fun commit(author: Identity, vararg coAuthors: Identity) = HistoryCommit(
        "sha${counter++}",
        author,
        GitTime(Instant.parse("2026-01-01T10:00:00Z"), 0),
        GitTime(Instant.parse("2026-01-01T10:00:00Z"), 0),
        false,
        null,
        MessageFeatures(false, false, emptyList(), null, coAuthors.toList(), 5, false),
        listOf(FileChange("A.java", null, ChangeType.MODIFIED, 1, 0, false)),
    )

    @Test
    fun `the key is the lower-case e-mail, else the lower-case name`() {
        assertThat(Identity("Ann", " ANN@X.test ").key()).isEqualTo("ann@x.test")
        assertThat(Identity("Ann", "").key()).isEqualTo("ann")
        assertThat(Identity(" Ann Smith ", null).key()).isEqualTo("ann smith")
    }

    @Test
    fun `one e-mail in two spellings is one person with the most frequent name`() {
        val commits = listOf(
            commit(Identity("A. Smith", "ANN@x.test")),
            commit(Identity("Ann Smith", "ann@x.test")),
            commit(Identity("Ann Smith", "ann@x.test")),
        )

        val authors = PersonKeys.unify(commits).map { it.author }

        assertThat(authors.toSet()).containsExactly(Identity("Ann Smith", "ann@x.test"))
    }

    @Test
    fun `a tie in the names is broken by the name`() {
        val commits = listOf(commit(Identity("Zed", "z@x.test")), commit(Identity("Abe", "z@x.test")))

        assertThat(PersonKeys.unify(commits).map { it.author.name }.toSet()).containsExactly("Abe")
    }

    @Test
    fun `two people with the same name and different e-mails stay two people`() {
        val commits = listOf(commit(Identity("Ann", "a@x.test")), commit(Identity("Ann", "b@x.test")))

        assertThat(PersonKeys.unify(commits).map { it.author }.toSet()).hasSize(2)
    }

    @Test
    fun `without an e-mail the name is the key, in any case`() {
        val commits =
            listOf(commit(Identity("ann", null)), commit(Identity("Ann", null)), commit(Identity("Ann", null)))

        assertThat(PersonKeys.unify(commits).map { it.author }.toSet()).containsExactly(Identity("Ann", null))
    }

    @Test
    fun `the co-authors follow the same names`() {
        val commits = listOf(
            commit(Identity("Ann Smith", "ann@x.test")),
            commit(Identity("Ann Smith", "ann@x.test")),
            commit(Identity("Bob", "bob@x.test"), Identity("A. Smith", "ANN@x.test")),
        )

        val coAuthor = PersonKeys.unify(commits)[2].features.coAuthors.single()

        assertThat(coAuthor).isEqualTo(Identity("Ann Smith", "ann@x.test"))
    }
}

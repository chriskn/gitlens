package com.github.chriskn.gitlens.anonymizer

import com.github.chriskn.gitlens.config.ConfigException
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.GitTime
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MessageFeatures
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors

class PseudonymizerTest {

    private val salt = "salt-one".toByteArray()

    private fun commit(
        sha: String,
        name: String,
        email: String?,
        day: Int,
        co: List<Identity> = emptyList(),
        message: String? = "secret subject of $name"
    ) =
        HistoryCommit(
            sha = sha,
            author = Identity(name, email),
            committed = GitTime(Instant.parse("2026-01-%02dT10:00:00Z".format(day)), 0),
            authored = GitTime(Instant.parse("2026-01-%02dT10:00:00Z".format(day)), 0),
            isMerge = false,
            message = message,
            features = MessageFeatures(false, false, emptyList(), null, co, 5, false),
            changes = listOf(
                FileChange("a.txt", null, com.github.chriskn.gitlens.model.ChangeType.MODIFIED, 1, 0, false)
            ),
        )

    private val zora = Identity("Zora Zebra", "zora.zebra@example.test")

    // ------------------------------------------------------------------ pseudonymize

    @Test
    fun `a pseudonym has the form author and eight hex characters`() {
        val out = Pseudonymizer("pseudonymize", salt).apply(listOf(commit("c1", zora.name, zora.email, 1)))
        assertThat(
            Regex("author-[0-9a-f]{8}").matches(out.commits[0].author.name)
        ).describedAs("%s", out.commits[0].author.name).isTrue()
    }

    @Test
    fun `name, e mail and message are gone`() {
        val out = Pseudonymizer("pseudonymize", salt).apply(
            listOf(commit("c1", zora.name, zora.email, 1, co = listOf(Identity("Bob Builder", "bob@example.test"))))
        )
        val c = out.commits[0]
        assertThat(c.author.email).isNull()
        assertThat(c.message).isNull()
        val text = c.toString()
        listOf(
            "Zora",
            "Zebra",
            "zora.zebra",
            "example.test",
            "Bob",
            "Builder",
            "secret subject"
        ).forEach { assertThat(text.contains(it)).describedAs("$it in $text").isFalse() }
    }

    @Test
    fun `the same person gets the same pseudonym everywhere, also as co author`() {
        val out = Pseudonymizer("pseudonymize", salt).apply(
            listOf(
                commit("c1", zora.name, zora.email, 1),
                commit("c2", "Bob", "bob@example.test", 2, co = listOf(zora)),
                commit("c3", "Zora Z.", "ZORA.ZEBRA@example.test", 3),
            )
        )
        val a = out.commits[0].author
        assertThat(out.commits[1].features.coAuthors.single()).isEqualTo(a)
        assertThat(out.commits[2].author).isEqualTo(a)
        assertThat(out.commits[1].author).isNotEqualTo(a)
    }

    @Test
    fun `the same salt gives the same pseudonyms in every run`() {
        val a = Pseudonymizer("pseudonymize", salt).apply(listOf(commit("c1", zora.name, zora.email, 1)))
        val b = Pseudonymizer("pseudonymize", salt).apply(listOf(commit("x9", zora.name, zora.email, 5)))
        assertThat(b.commits[0].author).isEqualTo(a.commits[0].author)
    }

    @Test
    fun `another salt gives other pseudonyms`() {
        val a = Pseudonymizer("pseudonymize", salt).apply(listOf(commit("c1", zora.name, zora.email, 1)))
        val b = Pseudonymizer(
            "pseudonymize",
            "salt-two".toByteArray()
        ).apply(listOf(commit("c1", zora.name, zora.email, 1)))
        assertThat(b.commits[0].author).isNotEqualTo(a.commits[0].author)
    }

    @Test
    fun `without an e mail the name decides`() {
        val out = Pseudonymizer(
            "pseudonymize",
            salt
        ).apply(listOf(commit("c1", "No Mail", null, 1), commit("c2", "no mail", "", 2)))
        assertThat(out.commits[1].author).isEqualTo(out.commits[0].author)
    }

    @Test
    fun `the mapping lists each pseudonym once with the person`() {
        val out = Pseudonymizer(
            "pseudonymize",
            salt
        ).apply(listOf(commit("c1", zora.name, zora.email, 1), commit("c2", zora.name, zora.email, 2)))
        assertThat(out.mapping.size).isEqualTo(1)
        assertThat(out.mapping[0].name).isEqualTo(zora.name)
        assertThat(out.mapping[0].email).isEqualTo(zora.email)
        assertThat(out.mapping[0].pseudonym).isEqualTo(out.commits[0].author.name)
    }

    @Test
    fun `the order of the commits is kept`() {
        val input =
            listOf(commit("c3", "C", "c@x.test", 3), commit("c2", "B", "b@x.test", 2), commit("c1", "A", "a@x.test", 1))
        assertThat(
            Pseudonymizer("pseudonymize", salt).apply(input).commits.map { it.sha }
        ).isEqualTo(listOf("c3", "c2", "c1"))
    }

    // ------------------------------------------------------------------ role only

    @Test
    fun `role only numbers authors by their first appearance in time`() {
        val out = Pseudonymizer("role-only", salt).apply(
            listOf(
                commit("c3", "Carl", "carl@x.test", 3),
                commit("c2", "Bea", "bea@x.test", 2),
                commit("c1", "Ann", "ann@x.test", 1),
                commit("c4", "Bea", "bea@x.test", 4)
            )
        )
        val byName = out.commits.associate { it.sha to it.author.name }
        assertThat(byName["c1"]).isEqualTo("author-1")
        assertThat(byName["c2"]).isEqualTo("author-2")
        assertThat(byName["c3"]).isEqualTo("author-3")
        assertThat(byName["c4"]).isEqualTo("author-2")
    }

    @Test
    fun `role only removes the raw text too`() {
        val out = Pseudonymizer("role-only", salt).apply(listOf(commit("c1", zora.name, zora.email, 1)))
        assertThat(out.commits[0].message).isNull()
        assertThat(out.commits[0].author.email).isNull()
    }

    // ------------------------------------------------------------------ off

    @Test
    fun `off changes nothing and has no mapping`() {
        val input = listOf(commit("c1", zora.name, zora.email, 1))
        val out = Pseudonymizer("off", salt).apply(input)
        assertThat(out.commits).isEqualTo(input)
        assertThat(out.mapping).isEmpty()
    }

    // ------------------------------------------------------------------ the salt

    @Test
    fun `a missing salt file is created outside repository and output and reused`(
        @TempDir home: Path,
        @TempDir repo: Path,
        @TempDir out: Path
    ) {
        val salt = home.resolve("salt").toString()
        val first = SaltStore.load(salt, repo, out)
        assertThat(Files.exists(home.resolve("salt"))).isTrue()
        assertThat(first.isNotEmpty()).isTrue()
        assertThat(SaltStore.load(salt, repo, out).toList()).isEqualTo(first.toList())
    }

    @Test
    fun `a salt file inside the repository is refused`(@TempDir repo: Path, @TempDir out: Path) {
        val e = assertThrows<ConfigException> { SaltStore.load(repo.resolve(".gitlens-salt").toString(), repo, out) }
        assertThat(e.message!!.contains("repository")).describedAs("%s", e.message).isTrue()
        assertThat(Files.exists(repo.resolve(".gitlens-salt"))).isFalse()
    }

    @Test
    fun `a salt file inside the output directory is refused`(@TempDir repo: Path, @TempDir out: Path) {
        val e = assertThrows<ConfigException> { SaltStore.load(out.resolve("sub/salt").toString(), repo, out) }
        assertThat(e.message!!.contains("output")).describedAs("%s", e.message).isTrue()
    }

    @Test
    fun `an empty salt file is an error`(@TempDir home: Path, @TempDir repo: Path, @TempDir out: Path) {
        val file = Files.writeString(home.resolve("salt"), "  \n")
        assertThrows<ConfigException> { SaltStore.load(file.toString(), repo, out) }
    }

    @Test
    fun `the salt id is eight hex characters and follows the salt`() {
        val id = SaltStore.id("abc".toByteArray())
        assertThat(Regex("[0-9a-f]{8}").matches(id)).isTrue()
        assertThat(SaltStore.id("abc".toByteArray())).isEqualTo(id)
        assertThat(SaltStore.id("abd".toByteArray())).isNotEqualTo(id)
    }

    @Test
    fun `the home directory can be redirected and tilde paths follow it`() {
        System.setProperty("gitlens.home", "C:/some/where")
        try {
            assertThat(GitlensHome.expand("~/.gitlens/salt")).isEqualTo(Path.of("C:/some/where/salt"))
            assertThat(GitlensHome.dir()).isEqualTo(Path.of("C:/some/where"))
            assertThat(GitlensHome.expand("rel/salt")).isEqualTo(Path.of("rel/salt"))
        } finally {
            System.setProperty("gitlens.home", Path.of("build/test-home").toAbsolutePath().toString())
        }
    }

    @Test
    fun `runs that start at the same time share a new salt`(
        @TempDir home: Path,
        @TempDir repo: Path,
        @TempDir out: Path
    ) {
        val pool = Executors.newFixedThreadPool(PARALLEL)
        try {
            repeat(20) { round ->
                val gate = CyclicBarrier(PARALLEL)
                val salts = List(PARALLEL) {
                    pool.submit<String> {
                        gate.await()
                        String(SaltStore.load(home.resolve("salt$round").toString(), repo, out))
                    }
                }.map { it.get() }
                assertThat(salts.toSet()).hasSize(1)
            }
        } finally {
            pool.shutdown()
        }
    }

    @Test
    fun `a salt file that is no text or a directory is an error that names it`(
        @TempDir home: Path,
        @TempDir repo: Path,
        @TempDir out: Path
    ) {
        val binary = Files.write(home.resolve("binary"), byteArrayOf(-1, -2, 0, 5))
        val directory = Files.createDirectories(home.resolve("directory"))
        for (file in listOf(binary, directory)) {
            val e = assertThrows<ConfigException> { SaltStore.load(file.toString(), repo, out) }
            assertThat(e.message).startsWith("anonymize.saltFile: ").contains(file.toString())
        }
    }

    private companion object {
        const val PARALLEL = 6
    }
}

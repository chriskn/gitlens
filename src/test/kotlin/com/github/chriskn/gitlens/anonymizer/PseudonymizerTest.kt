package com.github.chriskn.gitlens.anonymizer

import com.github.chriskn.gitlens.config.ConfigException
import com.github.chriskn.gitlens.model.FileChange
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MessageFeatures
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant

class PseudonymizerTest {

    private val salt = "salt-one".toByteArray()

    private fun commit(sha: String, name: String, email: String?, day: Int, co: List<Identity> = emptyList(), message: String? = "secret subject of $name") =
        HistoryCommit(
            sha = sha, author = Identity(name, email), committedAt = Instant.parse("2026-01-%02dT10:00:00Z".format(day)),
            zoneOffsetSeconds = 0, isMerge = false, message = message,
            features = MessageFeatures(false, false, emptyList(), null, co, 5, false),
            changes = listOf(FileChange("a.txt", null, com.github.chriskn.gitlens.model.ChangeType.MODIFIED, 1, 0, false)),
        )

    private val zora = Identity("Zora Zebra", "zora.zebra@example.test")

    // ------------------------------------------------------------------ pseudonymize

    @Test
    fun `a pseudonym has the form author and eight hex characters`() {
        val out = Pseudonymizer("pseudonymize", salt).apply(listOf(commit("c1", zora.name, zora.email, 1)))
        assertTrue(Regex("author-[0-9a-f]{8}").matches(out.commits[0].author.name), out.commits[0].author.name)
    }

    @Test
    fun `name, e mail and message are gone`() {
        val out = Pseudonymizer("pseudonymize", salt).apply(listOf(commit("c1", zora.name, zora.email, 1, co = listOf(Identity("Bob Builder", "bob@example.test")))))
        val c = out.commits[0]
        assertNull(c.author.email)
        assertNull(c.message)
        val text = c.toString()
        listOf("Zora", "Zebra", "zora.zebra", "example.test", "Bob", "Builder", "secret subject").forEach { assertFalse(text.contains(it), "$it in $text") }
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
        assertEquals(a, out.commits[1].features.coAuthors.single())
        assertEquals(a, out.commits[2].author)
        assertNotEquals(a, out.commits[1].author)
    }

    @Test
    fun `the same salt gives the same pseudonyms in every run`() {
        val a = Pseudonymizer("pseudonymize", salt).apply(listOf(commit("c1", zora.name, zora.email, 1)))
        val b = Pseudonymizer("pseudonymize", salt).apply(listOf(commit("x9", zora.name, zora.email, 5)))
        assertEquals(a.commits[0].author, b.commits[0].author)
    }

    @Test
    fun `another salt gives other pseudonyms`() {
        val a = Pseudonymizer("pseudonymize", salt).apply(listOf(commit("c1", zora.name, zora.email, 1)))
        val b = Pseudonymizer("pseudonymize", "salt-two".toByteArray()).apply(listOf(commit("c1", zora.name, zora.email, 1)))
        assertNotEquals(a.commits[0].author, b.commits[0].author)
    }

    @Test
    fun `without an e mail the name decides`() {
        val out = Pseudonymizer("pseudonymize", salt).apply(listOf(commit("c1", "No Mail", null, 1), commit("c2", "no mail", "", 2)))
        assertEquals(out.commits[0].author, out.commits[1].author)
    }

    @Test
    fun `the mapping lists each pseudonym once with the person`() {
        val out = Pseudonymizer("pseudonymize", salt).apply(listOf(commit("c1", zora.name, zora.email, 1), commit("c2", zora.name, zora.email, 2)))
        assertEquals(1, out.mapping.size)
        assertEquals(zora.name, out.mapping[0].name)
        assertEquals(zora.email, out.mapping[0].email)
        assertEquals(out.commits[0].author.name, out.mapping[0].pseudonym)
    }

    @Test
    fun `the order of the commits is kept`() {
        val input = listOf(commit("c3", "C", "c@x.test", 3), commit("c2", "B", "b@x.test", 2), commit("c1", "A", "a@x.test", 1))
        assertEquals(listOf("c3", "c2", "c1"), Pseudonymizer("pseudonymize", salt).apply(input).commits.map { it.sha })
    }

    // ------------------------------------------------------------------ role only

    @Test
    fun `role only numbers authors by their first appearance in time`() {
        val out = Pseudonymizer("role-only", salt).apply(
            listOf(commit("c3", "Carl", "carl@x.test", 3), commit("c2", "Bea", "bea@x.test", 2), commit("c1", "Ann", "ann@x.test", 1), commit("c4", "Bea", "bea@x.test", 4))
        )
        val byName = out.commits.associate { it.sha to it.author.name }
        assertEquals("author-1", byName["c1"])
        assertEquals("author-2", byName["c2"])
        assertEquals("author-3", byName["c3"])
        assertEquals("author-2", byName["c4"])
    }

    @Test
    fun `role only removes the raw text too`() {
        val out = Pseudonymizer("role-only", salt).apply(listOf(commit("c1", zora.name, zora.email, 1)))
        assertNull(out.commits[0].message)
        assertNull(out.commits[0].author.email)
    }

    // ------------------------------------------------------------------ off

    @Test
    fun `off changes nothing and has no mapping`() {
        val input = listOf(commit("c1", zora.name, zora.email, 1))
        val out = Pseudonymizer("off", salt).apply(input)
        assertEquals(input, out.commits)
        assertTrue(out.mapping.isEmpty())
    }

    // ------------------------------------------------------------------ the salt

    @Test
    fun `a missing salt file is created outside repository and output and reused`(@TempDir home: Path, @TempDir repo: Path, @TempDir out: Path) {
        val salt = home.resolve("salt").toString()
        val first = SaltStore.load(salt, repo, out)
        assertTrue(Files.exists(home.resolve("salt")))
        assertTrue(first.isNotEmpty())
        assertEquals(first.toList(), SaltStore.load(salt, repo, out).toList())
    }

    @Test
    fun `a salt file inside the repository is refused`(@TempDir home: Path, @TempDir repo: Path, @TempDir out: Path) {
        val e = assertThrows<ConfigException> { SaltStore.load(repo.resolve(".gitlens-salt").toString(), repo, out) }
        assertTrue(e.message!!.contains("repository"), e.message)
        assertFalse(Files.exists(repo.resolve(".gitlens-salt")))
    }

    @Test
    fun `a salt file inside the output directory is refused`(@TempDir repo: Path, @TempDir out: Path) {
        val e = assertThrows<ConfigException> { SaltStore.load(out.resolve("sub/salt").toString(), repo, out) }
        assertTrue(e.message!!.contains("output"), e.message)
    }

    @Test
    fun `an empty salt file is an error`(@TempDir home: Path, @TempDir repo: Path, @TempDir out: Path) {
        val file = Files.writeString(home.resolve("salt"), "  \n")
        assertThrows<ConfigException> { SaltStore.load(file.toString(), repo, out) }
    }

    @Test
    fun `the salt id is eight hex characters and follows the salt`() {
        val id = SaltStore.id("abc".toByteArray())
        assertTrue(Regex("[0-9a-f]{8}").matches(id))
        assertEquals(id, SaltStore.id("abc".toByteArray()))
        assertNotEquals(id, SaltStore.id("abd".toByteArray()))
    }

    @Test
    fun `the home directory can be redirected and tilde paths follow it`() {
        System.setProperty("gitlens.home", "C:/some/where")
        try {
            assertEquals(Path.of("C:/some/where/salt"), GitlensHome.expand("~/.gitlens/salt"))
            assertEquals(Path.of("C:/some/where"), GitlensHome.dir())
            assertEquals(Path.of("rel/salt"), GitlensHome.expand("rel/salt"))
        } finally {
            System.setProperty("gitlens.home", Path.of("build/test-home").toAbsolutePath().toString())
        }
    }
}

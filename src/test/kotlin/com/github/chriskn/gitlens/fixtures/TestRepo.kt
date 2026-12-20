package com.github.chriskn.gitlens.fixtures

import java.nio.file.Files
import java.nio.file.Path

/**
 * A real Git repository with fixed identities and dates, for tests of the reader and the command line.
 * It uses the `git` executable like the product does, and ignores the user's own Git configuration.
 */
class TestRepo(val dir: Path) {

    private val emptyConfig: Path = Files.createTempFile("gitlens-test-gitconfig", ".txt")

    init {
        git("init", "-q", "-b", "main")
    }

    /** The committer is the author unless [committer] says otherwise; a date counts for both unless [committerDate]. */
    private fun env(pb: ProcessBuilder, author: Person, date: String?, committer: Committer) {
        val e = pb.environment()
        e["GIT_CONFIG_NOSYSTEM"] = "1"
        e["GIT_CONFIG_GLOBAL"] = emptyConfig.toString()
        e["GIT_AUTHOR_NAME"] = author.name
        e["GIT_AUTHOR_EMAIL"] = author.email
        e["GIT_COMMITTER_NAME"] = committer.name ?: author.name
        e["GIT_COMMITTER_EMAIL"] = committer.email ?: author.email
        if (date != null) e["GIT_AUTHOR_DATE"] = date
        val committed = committer.date ?: date
        if (committed != null) e["GIT_COMMITTER_DATE"] = committed
    }

    private class Person(val name: String, val email: String)

    /** What differs from the author; a null field takes the author's value. */
    class Committer(val name: String? = null, val email: String? = null, val date: String? = null)

    fun git(
        vararg args: String,
        author: String = "Test Author",
        email: String = "test@example.test",
        date: String? = null,
        committer: Committer = Committer()
    ): String {
        val pb = ProcessBuilder(
            listOf("git", "-C", dir.toString(), "-c", "commit.gpgsign=false", "-c", "core.autocrlf=false", *args)
        )
        env(pb, Person(author, email), date, committer)
        val p = pb.start()
        val err = p.errorStream.readAllBytes()
        val out = String(p.inputStream.readAllBytes(), Charsets.UTF_8)
        check(p.waitFor() == 0) { "git ${args.joinToString(" ")} failed: ${String(err)}" }
        return out
    }

    fun write(path: String, content: String) {
        val file = dir.resolve(path)
        Files.createDirectories(file.parent)
        Files.writeString(file, content)
    }

    fun writeBytes(path: String, content: ByteArray) {
        val file = dir.resolve(path)
        Files.createDirectories(file.parent)
        Files.write(file, content)
    }

    /**
     * Commits what is staged (`git add -A` first) with the given identity and ISO date (for example
     * `2026-03-31T10:00:00Z`); [committer] gives the committer and the committer date when they differ from the author.
     */
    fun commitAll(
        message: String,
        author: String = "Test Author",
        email: String = "test@example.test",
        date: String,
        allowEmpty: Boolean = false,
        committer: Committer = Committer()
    ): String {
        git("add", "-A", author = author, email = email, date = date)
        val args = mutableListOf("commit", "-q", "-m", message)
        if (allowEmpty) args += "--allow-empty"
        git(*args.toTypedArray(), author = author, email = email, date = date, committer = committer)
        return head()
    }

    /** Writes [files] (path to content) and commits them. */
    fun commit(
        message: String,
        files: Map<String, String>,
        author: String = "Test Author",
        email: String = "test@example.test",
        date: String,
        committer: Committer = Committer()
    ): String {
        files.forEach { (path, content) -> write(path, content) }
        return commitAll(message, author, email, date, committer = committer)
    }

    /**
     * Puts a file into the index without a file in the working tree, for a path that the file system refuses (a quote
     * on Windows). Commit it with [commitStaged], never with [commitAll], which would stage its removal.
     */
    fun stage(path: String, content: String) {
        val blob = Files.createTempFile("gitlens-test-blob", ".txt")
        try {
            Files.writeString(blob, content)
            val sha = git("hash-object", "-w", blob.toString()).trim()
            git("-c", "core.protectNTFS=false", "update-index", "--add", "--cacheinfo", "100644,$sha,$path")
        } finally {
            Files.deleteIfExists(blob)
        }
    }

    /** Takes a path out of the index, like [stage] without a file in the working tree. */
    fun unstage(path: String) {
        git("-c", "core.protectNTFS=false", "update-index", "--force-remove", path)
    }

    /** Commits what is in the index as it is. */
    fun commitStaged(message: String, date: String): String {
        git("commit", "-q", "-m", message, date = date)
        return head()
    }

    fun head(): String = git("rev-parse", "HEAD").trim()

    companion object {
        /** Two commits: 2025-03-31 and 2026-03-31 (tip). */
        fun twoCommits(dir: Path): TestRepo {
            val repo = TestRepo(dir)
            repo.commit(
                "feat: add invoice service",
                mapOf("src/main/java/a/Invoice.java" to "package a;\nclass Invoice {}\n"),
                date = "2025-03-31T12:00:00Z"
            )
            repo.commit(
                "fix: handle empty invoice",
                mapOf("src/main/java/a/Invoice.java" to "package a;\nclass Invoice { int x; }\n"),
                author = "Other Author",
                email = "other@example.test",
                date = "2026-03-31T10:00:00Z"
            )
            return repo
        }
    }
}

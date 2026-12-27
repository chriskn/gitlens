package com.github.chriskn.gitlens.reader

import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/**
 * A temporary bare repository that borrows the objects of another one and has a commit-graph with the changed paths of
 * every commit. `git blame` then skips the commits that do not touch a file, which makes it two to four times as fast
 * with the same lines. The graph would help in the repository itself too, but nothing is ever written there.
 */
class BorrowedRepository private constructor(val dir: Path) : AutoCloseable {

    override fun close() = delete(dir)

    companion object {
        /**
         * The repository for the history of [sha] in [repo], or null when the blame has to run in [repo] itself: when
         * the clone replaces commits (the graph does not know them), fetches missing objects from a remote or has a
         * list of commits to ignore, or when the directory cannot be written.
         */
        fun of(repo: Path, sha: String): BorrowedRepository? = if (isSpecial(repo)) null else create(repo, sha)

        private fun create(repo: Path, sha: String): BorrowedRepository? {
            var dir: Path? = null
            return try {
                dir = Files.createTempDirectory("gitlens-blame")
                build(repo, sha, dir)
                BorrowedRepository(dir)
            } catch (ignored: IOException) {
                dir?.let(::delete)
                null
            } catch (ignored: GitException) {
                dir?.let(::delete)
                null
            }
        }

        private fun isSpecial(repo: Path): Boolean {
            val settings = GitCli.run(repo, "config", "--list", "--name-only").lowercase()
            return SPECIAL_SETTINGS.any { it in settings } ||
                GitCli.run(repo, "for-each-ref", "--count=1", "refs/replace").isNotBlank() ||
                Files.exists(gitPath(repo, "info/grafts"))
        }

        private val SPECIAL_SETTINGS = listOf(".promisor", "extensions.partialclone", "blame.ignorerevsfile")

        private fun gitPath(repo: Path, name: String): Path =
            repo.resolve(GitCli.run(repo, "rev-parse", "--git-path", name).trim())

        private fun build(repo: Path, sha: String, dir: Path) {
            GitCli.run(dir, "init", "--quiet", "--bare", "--template=")
            val objects = gitPath(repo, "objects").toAbsolutePath().normalize()
            val info = Files.createDirectories(dir.resolve("objects/info"))
            Files.writeString(info.resolve("alternates"), "$objects\n".replace('\\', '/'))
            val shallow = gitPath(repo, "shallow")
            if (Files.exists(shallow)) Files.copy(shallow, dir.resolve("shallow"))
            val graph = GitCli.start(dir, listOf("commit-graph", "write", "--stdin-commits", "--changed-paths"))
            graph.process.outputStream.use { it.write("$sha\n".toByteArray(StandardCharsets.US_ASCII)) }
            graph.process.inputStream.readAllBytes()
            graph.finish()
        }

        /** Git writes the graph as a read-only file, which Windows does not delete as it is. */
        private fun delete(dir: Path) {
            dir.toFile().walkBottomUp().forEach {
                it.setWritable(true)
                it.delete()
            }
        }
    }
}

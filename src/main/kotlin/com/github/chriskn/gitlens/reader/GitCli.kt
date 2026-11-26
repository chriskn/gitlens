package com.github.chriskn.gitlens.reader

import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.TimeUnit

/** `git` is missing, the path is not a repository, or a git call failed. Reported with exit code 1 (PLAN-PRD §5, D3). */
class GitException(message: String) : RuntimeException(message)

/**
 * The calls to the `git` executable. Phase 9 only needs the tip of a branch; the parallel `git log` reader of Phase 10
 * builds on [run]. Options that could change with a user's `~/.gitconfig` are set explicitly by the callers.
 */
object GitCli {

    private const val TIMEOUT_SECONDS = 60L

    /** Output of `git -C <repo> <args>`; the standard error is part of the message when the call fails. */
    fun run(repo: Path, vararg args: String): String {
        val cmd = listOf("git", "-C", repo.toString(), "-c", "core.quotepath=false", *args)
        val process = try {
            ProcessBuilder(cmd).redirectErrorStream(false).start()
        } catch (e: IOException) {
            throw GitException("Cannot run git (is it installed and on the PATH?): ${e.message}")
        }
        val errText = StringBuilder()
        val errThread = Thread { errText.append(String(process.errorStream.readAllBytes(), StandardCharsets.UTF_8)) }.apply { isDaemon = true; start() }
        val out = String(process.inputStream.readAllBytes(), StandardCharsets.UTF_8)
        if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            throw GitException("git ${args.joinToString(" ")} did not finish within $TIMEOUT_SECONDS seconds.")
        }
        errThread.join(2000)
        if (process.exitValue() != 0) {
            throw GitException("git ${args.joinToString(" ")} failed in $repo: ${errText.toString().trim().ifEmpty { "exit code ${process.exitValue()}" }}")
        }
        return out
    }

    /** The full commit id of [ref] (branch, tag or commit), or a [GitException] with git's own message. */
    fun resolveCommit(repo: Path, ref: String): String {
        if (ref.startsWith("-")) throw GitException("Not a valid branch, tag or commit: '$ref'.")
        return run(repo, "rev-parse", "--verify", "--end-of-options", "$ref^{commit}").trim()
    }

    /** The committer date of [sha] (D25: all time values use the committer date). */
    fun committerDate(repo: Path, sha: String): Instant =
        Instant.ofEpochSecond(run(repo, "log", "-1", "--format=%ct", sha).trim().toLong())
}

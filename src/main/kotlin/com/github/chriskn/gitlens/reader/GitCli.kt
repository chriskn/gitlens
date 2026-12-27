package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.Identity
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * `git` is missing or too old, the path is not a repository, or a git call failed. Reported with exit code 1.
 */
class GitException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

/**
 * The calls to the `git` executable. Options that a user's `~/.gitconfig` could change are set explicitly by the
 * callers, so the same repository gives the same numbers on every machine.
 */
// one function per git call
@Suppress("TooManyFunctions")
object GitCli {

    private const val TIMEOUT_SECONDS = 120L

    /**
     * The `diff.renameLimit` of every run. Git's own default is 1000; a commit that moves more files than that loses
     * its renames there, so GitLens chooses 7000 and pins it, so that a setting of the user changes nothing.
     */
    private const val RENAME_LIMIT = 7000

    /** The program to run. Only tests change it, to check the message when git is missing. */
    @Volatile
    var executable: String = "git"

    /** The oldest git this tool is tested with: `--diff-merges` and `--end-of-options` need it. */
    val MIN_VERSION = GitVersion(major = 2, minor = 31)

    data class GitVersion(val major: Int, val minor: Int) : Comparable<GitVersion> {
        override fun compareTo(other: GitVersion): Int = compareValuesBy(this, other, { it.major }, { it.minor })
        override fun toString(): String = "$major.$minor"
    }

    /** Parses the output of `git --version` (for example `git version 2.45.1.windows.1`). */
    fun parseVersion(text: String): GitVersion? {
        val m = Regex("""git version (\d+)\.(\d+)""").find(text) ?: return null
        return GitVersion(m.groupValues[1].toInt(), m.groupValues[2].toInt())
    }

    /** Fails with a clear message when `git` is missing or older than [MIN_VERSION]. */
    fun requireVersion() {
        val text = versionText()
        val version = parseVersion(text) ?: throw GitException(
            "Cannot read the git version from " +
                "'${text.trim().take(SHOWN_VERSION_LENGTH)}'."
        )
        if (version < MIN_VERSION) {
            throw GitException(
                "git $version is too old; GitLens needs git $MIN_VERSION or newer."
            )
        }
    }

    /** The line `git --version` prints, which the cache key holds because the rename detection differs by version. */
    fun versionLine(): String = versionText().trim()

    private fun versionText(): String = try {
        val p = inEnglish(ProcessBuilder(executable, "--version")).redirectErrorStream(true).start()
        val out = String(p.inputStream.readAllBytes(), StandardCharsets.UTF_8)
        p.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        out
    } catch (e: IOException) {
        throw GitException("Cannot run git (is it installed and on the PATH?): ${e.message}", e)
    }

    /** The arguments every call starts with: repository, fixed configuration, no pager. */
    private fun base(repo: Path, args: List<String>): List<String> =
        listOf(
            executable,
            "-C",
            repo.toString(),
            "-c",
            "core.quotepath=false",
            "-c",
            "log.showSignature=false",
            // The rename detection and the identities follow the repository, not the configuration of the user.
            "-c",
            "diff.renameLimit=$RENAME_LIMIT",
            "-c",
            "mailmap.file=",
            "-c",
            "core.attributesFile=",
            "-c",
            "core.commitGraph=true",
            "-c",
            "diff.algorithm=default",
            "-c",
            // A bare repository has no .mailmap in a working tree; the one of its HEAD counts.
            "mailmap.blob=" + if (isBare(repo)) BARE_MAILMAP else "",
            "--no-pager"
        ) + args

    /** Some warnings of git are recognised by their text, so it must not be translated. */
    private fun inEnglish(builder: ProcessBuilder): ProcessBuilder = builder.apply { environment()["LC_ALL"] = "C" }

    private val bare = ConcurrentHashMap<Path, Boolean>()

    /** Whether [repo] is a bare repository; false also when git cannot tell, then the next call reports why. */
    fun isBare(repo: Path): Boolean = bare.getOrPut(repo.toAbsolutePath().normalize()) {
        try {
            val p = inEnglish(ProcessBuilder(executable, "-C", repo.toString(), "rev-parse", "--is-bare-repository"))
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
            val out = String(p.inputStream.readAllBytes(), StandardCharsets.UTF_8)
            p.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            out.trim() == "true"
        } catch (e: IOException) {
            throw GitException("Cannot run git (is it installed and on the PATH?): ${e.message}", e)
        }
    }

    /** The blob id of the `.mailmap` that counts in a bare repository, or null if its HEAD has none. */
    fun bareMailmap(repo: Path): String? {
        // HEAD can name a branch that was never pushed; the analysed branch is another one then.
        if (!exists(repo, "HEAD")) return null
        val running = start(repo, listOf("ls-tree", "HEAD", "--", ".mailmap"))
        val out = String(running.process.inputStream.readAllBytes(), StandardCharsets.UTF_8)
        running.finish()
        return out.substringBefore('\t').substringAfterLast(' ').ifEmpty { null }
    }

    private val emptyConfig: Path by lazy {
        Files.createTempFile("gitlens-gitconfig", ".txt").apply { toFile().deleteOnExit() }
    }

    /**
     * The process of one git call. With [ownConfigOnly] git reads the configuration of the repository but not the
     * global one of the user. That file also lists the directories the user trusts, so this repository is named here;
     * the earlier calls of a run have passed git's own check. With [attributesOf] the `.gitattributes` files of that
     * commit count and not those of the working tree (git before 2.41 does not know this and takes the working tree).
     */
    fun builder(
        repo: Path,
        args: List<String>,
        ownConfigOnly: Boolean = false,
        attributesOf: String? = null
    ): ProcessBuilder = configured(repo, args, ownConfigOnly).apply {
        if (attributesOf != null) {
            environment()["GIT_ATTR_SOURCE"] = attributesOf
            environment()["GIT_ATTR_NOSYSTEM"] = "1"
        }
    }

    private fun configured(repo: Path, args: List<String>, ownConfigOnly: Boolean): ProcessBuilder {
        val command = base(repo, args)
        if (!ownConfigOnly) return inEnglish(ProcessBuilder(command))
        val trusted = repo.toAbsolutePath().normalize().toString().replace('\\', '/')
        val own = command.take(1) + listOf("-c", "safe.directory=$trusted") + command.drop(1)
        return inEnglish(ProcessBuilder(own)).apply { environment()["GIT_CONFIG_GLOBAL"] = emptyConfig.toString() }
    }

    /** A started process whose standard error is collected for the error message. */
    class Running(val process: Process, private val description: String) {
        private val err = StringBuilder()
        private val errThread = Thread {
            err.append(
                String(process.errorStream.readAllBytes(), StandardCharsets.UTF_8)
            )
        }
            .apply {
                isDaemon = true
                start()
            }

        /** What git wrote to standard error; complete after [finish]. */
        val stderr: String get() = err.toString()

        fun finish() {
            if (!process.waitFor(TIMEOUT_SECONDS * FINISH_TIMEOUT_FACTOR, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                throw GitException("git $description did not finish in time.")
            }
            errThread.join(ERR_JOIN_MILLIS)
            if (process.exitValue() != 0) {
                throw GitException(
                    "git $description failed: ${err.toString().trim().ifEmpty { "exit code ${process.exitValue()}" }}"
                )
            }
        }
    }

    fun start(
        repo: Path,
        args: List<String>,
        ownConfigOnly: Boolean = false,
        attributesOf: String? = null
    ): Running {
        val process = try {
            builder(repo, args, ownConfigOnly, attributesOf).redirectErrorStream(false).start()
        } catch (e: IOException) {
            throw GitException("Cannot run git (is it installed and on the PATH?): ${e.message}", e)
        }
        return Running(process, args.take(DESCRIBED_ARGUMENTS).joinToString(" "))
    }

    /** Output of `git -C <repo> <args>`; a failure carries git's own message. */
    fun run(repo: Path, vararg args: String): String = run(repo, args.toList())

    fun run(repo: Path, args: List<String>): String {
        val running = start(repo, args)
        val out = String(running.process.inputStream.readAllBytes(), StandardCharsets.UTF_8)
        running.finish()
        return out
    }

    /**
     * The top of the working tree [repo] lies in: paths of the history count from there. [repo] itself when it is the
     * top or a bare repository.
     */
    fun top(repo: Path): Path {
        val up = run(repo, "rev-parse", "--show-cdup").trim()
        return if (up.isEmpty()) repo else repo.toAbsolutePath().resolve(up).normalize()
    }

    /** Whether [ref] names a commit of the repository. */
    private fun exists(repo: Path, ref: String): Boolean {
        val found = start(repo, listOf("rev-parse", "--verify", "--quiet", "--end-of-options", "$ref^{commit}"))
        found.process.inputStream.readAllBytes()
        return found.process.waitFor() == 0
    }

    /** Fails for a repository with SHA-256 commit ids, which neither the blob reader nor the blame understands. */
    fun requireSha1(repo: Path) {
        val format = run(repo, "rev-parse", "--show-object-format").trim()
        if (format != "sha1") throw GitException("The repository uses $format commit ids; GitLens reads only SHA-1.")
    }

    /**
     * The full commit id of [ref] (branch, tag or commit), or a [GitException] with git's own message. A branch goes
     * before a tag of the same name; git would take the tag and only warn.
     */
    fun resolveCommit(repo: Path, ref: String): String {
        if (ref.startsWith("-")) throw GitException("Not a valid branch, tag or commit: '$ref'.")
        val name = if (exists(repo, "refs/heads/$ref")) "refs/heads/$ref" else ref
        return run(repo, "rev-parse", "--verify", "--end-of-options", "$name^{commit}").trim()
    }

    /** The committer date of [sha] (all time values use the committer date). */
    fun committerDate(repo: Path, sha: String): Instant =
        Instant.ofEpochSecond(epoch(run(repo, "log", "-1", "--format=%ct", sha).trim()) ?: 0)

    /** Seconds since 1970 as git prints them, or null when the commit holds no time there. */
    fun epoch(text: String): Long? = text.toLongOrNull()?.takeIf { it in 0..LAST_SECOND }

    /**
     * A point in time as git reads it back exactly: it takes a small bare number for something else than seconds since
     * 1970. No commit lies before 1970, so an earlier time counts as 1970.
     */
    fun date(time: Instant): String = "@${maxOf(time.epochSecond, 0)} +0000"

    /**
     * The last commit of the first-parent line of [tip] with a committer date of at most [until], or null if there is
     * none: what the branch of [tip] held then, without the branches that were still open.
     */
    fun lastCommitUntil(repo: Path, tip: String, until: Instant): String? =
        run(repo, "rev-list", "-1", "--first-parent", "--until=${date(until)}", tip).trim().ifEmpty { null }

    /**
     * The paths of the text files of the tree of [sha]: `git grep -I` skips binary files, `-e ''` matches every
     * non-empty file. An empty file has no lines and no blame, so it is not listed. Submodules are not searched.
     */
    fun textFiles(repo: Path, sha: String): List<String> {
        val args = listOf("grep", "--no-recurse-submodules", "-I", "-l", "-z", "--no-color", "-e", "", sha, "--")
        val running = start(repo, args, attributesOf = sha)
        val bytes = running.process.inputStream.readAllBytes()
        // exit code 1 means "no match", for example an empty tree
        if (!running.process.waitFor(
                LIST_TIMEOUT_SECONDS,
                TimeUnit.SECONDS
            )
        ) {
            running.process.destroyForcibly()
            throw GitException("git grep did not finish in time.")
        }
        if (running.process.exitValue() > 1) running.finish()
        val prefix = "$sha:"
        return String(
            bytes,
            StandardCharsets.UTF_8
        ).split('\u0000').filter { it.isNotEmpty() }.map { it.removePrefix(prefix) }.sorted()
    }

    /** The blob id of every file of the tree of [sha] by its path. */
    fun blobIds(repo: Path, sha: String): Map<String, String> =
        run(repo, "ls-tree", "-r", "-z", "--full-tree", sha).split('\u0000').filter { it.isNotEmpty() }.associate {
            it.substringAfter('\t') to it.substringBefore('\t').substringAfterLast(' ')
        }

    fun isShallow(repo: Path): Boolean = run(repo, "rev-parse", "--is-shallow-repository").trim() == "true"

    /**
     * The identities as `.mailmap` maps them (`git check-mailmap`), in one call. Unknown identities map to themselves.
     */
    fun checkMailmap(repo: Path, identities: Collection<Identity>): Map<Identity, Identity> {
        val distinct = identities.filter { it.email != null }.toSet().toList()
        if (distinct.isEmpty()) return emptyMap()
        val running = start(repo, listOf("check-mailmap", "--stdin"))
        val writer = Thread {
            running.process.outputStream.use { o ->
                o.write(
                    distinct.joinToString(
                        "\n"
                    ) { "${it.name} <${it.email}>" }.plus("\n").toByteArray(StandardCharsets.UTF_8)
                )
            }
        }.apply {
            isDaemon = true
            start()
        }
        val lines = String(
            running.process.inputStream.readAllBytes(),
            StandardCharsets.UTF_8
        ).lines().filter { it.isNotEmpty() }
        writer.join(WRITER_JOIN_MILLIS)
        running.finish()
        val parsed = Regex("""^(.*?)\s*<([^>]*)>$""")
        return if (lines.size != distinct.size) {
            emptyMap()
        } else {
            distinct.indices.associate { i ->
                val m = parsed.matchEntire(lines[i])
                distinct[i] to (if (m == null) distinct[i] else Identity(m.groupValues[1], m.groupValues[2]))
            }
        }
    }
}

/** The number of parallel `git log` processes: the setting, or the processors up to [MAX_READ_PROCESSES]. */
internal fun Settings.readProcessCount(): Int =
    analysis.readProcesses ?: minOf(Runtime.getRuntime().availableProcessors(), MAX_READ_PROCESSES)

private const val MAX_READ_PROCESSES = 8
internal const val WRITER_JOIN_MILLIS = 5000L
private const val SHOWN_VERSION_LENGTH = 80

/** The end of the year 9999999, far within what Java can hold. */
private const val LAST_SECOND = 315_507_600_000_000L
private const val BARE_MAILMAP = "HEAD:.mailmap"
private const val FINISH_TIMEOUT_FACTOR = 30
private const val ERR_JOIN_MILLIS = 2000L
private const val DESCRIBED_ARGUMENTS = 3
private const val LIST_TIMEOUT_SECONDS = 60L

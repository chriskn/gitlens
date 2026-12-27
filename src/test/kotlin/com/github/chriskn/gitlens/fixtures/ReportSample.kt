package com.github.chriskn.gitlens.fixtures

import com.github.chriskn.gitlens.GitlensCommand
import com.github.chriskn.gitlens.runCli
import java.nio.file.Files
import java.nio.file.Path
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlin.system.exitProcess

/**
 * The reports that the pages are developed and tested against: [ShopRepo] with a merged and a squashed pull request, a
 * bot, and names with markup and quotes in a file, a class, an author and an issue key. `full` has blame, issue types
 * and addresses; `plain` has no blame and a key pattern that finds nothing. `part` is a run with one insight only.
 * `odd` is another repository: a class name in two modules, a person with a semicolon in the name, a key with a space.
 * The same bytes on every machine.
 */
object ReportSample {

    private const val MARKUP = "<img src=x onerror=alert(1)>"
    private val clock = Clock.fixed(Instant.parse("2026-04-02T08:00:00Z"), ZoneOffset.UTC)

    private const val FULL = """
insights:
  issueKeyPatterns: ['SHOP-\d+', '#\d+', '\[\[(.+?)\]\]']
  issueTypes:
    file: 'TYPES'
links:
  commit: https://git.example.org/shop/commit/{sha}
  issueKeys:
    - pattern: '^SHOP-\d+${'$'}'
      url: https://tracker.example.org/browse/{key}
    - pattern: '^#\d+${'$'}'
      url: https://git.example.org/shop/issues/{number}
"""
    private const val PLAIN = "insights:\n  issueKeyPatterns: ['NOTHING-\\d+']\n"

    private const val ODD = """
changeCoupling:
  minCouplingDegree: 0.7
  minSharedCommits: 2
check:
  minTruckFactor: 1
  singleAuthorRatio: {warn: null}
  inactiveRatio: {warn: null, fail: 0.75}
insights:
  issueKeyPatterns: ['\[\[(.+?)\]\]']
links:
  issueKeys:
    - pattern: '(?i)^big'
      url: https://tracker.example.org/browse/{key}
"""

    /** Two modules with a class `org.acme.shop.Task`; `Doe; Jane` alone knows the first and Ann the second. */
    private fun buildOddRepo(dir: Path) {
        val repo = TestRepo(dir)
        fun task(module: String, lines: Int) = "$module/src/main/java/org/acme/shop/Task.java" to
            "package org.acme.shop;\n\nclass Task {\n" + "    int field;\n".repeat(lines) + "}\n"
        fun other(value: Int) = "one/src/main/java/org/acme/shop/web/Page.java" to
            "package org.acme.shop.web;\n\nclass Page { int v = $value; }\n"
        for (n in 1..3) {
            val message = if (n == 3) "[[BIG IMPORT]] fix the task" else "Work on the task"
            val files = mapOf(task("one", 10 * n), other(n))
            repo.commit(message, files, "Doe; Jane", "jane@example.test", "2026-02-0${n}T10:00:00Z")
        }
        repo.commit("Second module", mapOf(task("two", 5)), "Ann", "ann@example.test", "2026-02-04T10:00:00Z")
    }

    fun buildRepo(dir: Path) {
        ShopRepo.build(dir)
        val repo = TestRepo(dir)
        val fees = "src/main/java/shop/pay/Fees.java"
        fun fees(n: Int) = mapOf(fees to "package shop.pay;\n\nclass Fees {\n    int rate = $n;\n}\n")
        repo.git("checkout", "-q", "-b", "fees")
        repo.commit("SHOP-4 add the fees", fees(1), "Ann", "ann@example.test", "2026-04-01T09:00:00Z")
        repo.commit("fix the fees", fees(2), "Bob", "bob@example.test", "2026-04-01T10:00:00Z")
        repo.git("checkout", "-q", "main")
        repo.git(
            "merge", "-q", "--no-ff", "fees", "-m", "Merge pull request #12 from shop/fees",
            author = "Ann", email = "ann@example.test", date = "2026-04-01T11:00:00Z"
        )
        repo.commit(
            "Raise the fees (#13)",
            fees(3),
            "Eve </script> \"Q\" & Co",
            "eve@example.test",
            "2026-04-01T12:00:00Z"
        )
        repo.commit("bump a library", fees(4), "dependabot[bot]", "bot@example.test", "2026-04-01T13:00:00Z")
        repo.stage("src/main/java/shop/pay/$MARKUP.java", "package shop.pay;\nclass Odd {}\n")
        repo.commitStaged("[[$MARKUP]] odd names", "2026-04-01T14:00:00Z")
    }

    /** Writes the samples below [target]; the repository and the settings go to [work]. */
    fun write(work: Path, target: Path) {
        val repo = Files.createDirectories(work.resolve("shop"))
        buildRepo(repo)
        val types = Files.writeString(
            work.resolve("types.csv"),
            "Issue key,Issue Type\nSHOP-1,Bug\nSHOP-2,Task\nSHOP-9,Epic\n"
        )
        val full = Files.writeString(
            work.resolve("full.yml"),
            FULL.replace("TYPES", types.toAbsolutePath().toString().replace('\\', '/'))
        )
        val plain = Files.writeString(work.resolve("plain.yml"), PLAIN)
        analyse(repo, target.resolve("full"), full, "--blame")
        analyse(repo, target.resolve("plain"), plain)
        analyse(repo, target.resolve("part"), plain, "--insights", "commit_messages")
        val oddRepo = Files.createDirectories(work.resolve("odd"))
        buildOddRepo(oddRepo)
        analyse(oddRepo, target.resolve("odd"), Files.writeString(work.resolve("odd.yml"), ODD), "--blame")
    }

    private fun analyse(repo: Path, out: Path, config: Path, vararg args: String) {
        val common = listOf("-i", repo, "-o", out, "-c", config).map { it.toString() }
        val exit =
            runCli(GitlensCommand(clock), common + listOf("--anonymize", "off", "--no-cache", "-f", "html,json") + args)
        check(exit == 0) { "The sample $out ended with exit code $exit" }
    }
}

/** Usage: WORK_FOLDER TARGET_FOLDER, both empty. */
fun main(args: Array<String>) {
    ReportSample.write(Path.of(args[0]), Path.of(args[1]))
    exitProcess(0)
}

package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.ShopRepo
import kotlinx.serialization.json.JsonObject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/** The ticket decides what a fix is; without a known ticket the message does. Every number follows the one rule. */
class IssueTypesTest {

    @TempDir
    lateinit var tmp: Path
    private lateinit var repo: Path
    private lateinit var shas: List<String>

    @BeforeEach
    fun shop() {
        repo = Files.createDirectories(tmp.resolve("repo"))
        shas = ShopRepo.build(repo)
    }

    /** SHOP-1 (commits 2 and 3) is a bug, SHOP-2 (4 and 5) a task, SHOP-3 (6) is not in the file. */
    private val export = "Summary;Issue key;Issue Type;Reporter\n" +
        "Secret title;SHOP-1;Bug;Real Name\nOther title;SHOP-2;Task;Real Name\nOld;SHOP-99;Bug;Real Name\n"

    private fun config(csv: String): Path {
        val file = Files.writeString(tmp.resolve("types.csv"), csv)
        val path = file.toString().replace('\\', '/')
        return Files.writeString(tmp.resolve("types.yml"), "insights:\n  issueTypes:\n    file: '$path'\n")
    }

    private fun analyse(name: String, vararg args: String): Path =
        tmp.resolve(name).also { CliRun.analyse(tmp.resolve("home"), repo, it, *args) }

    private fun fixes(rows: List<JsonObject>, key: String) = rows.associate { it.text(key) to it.text("bugfixCommits") }

    @Test
    fun `the ticket decides, and the message only without a known ticket`() {
        val out = analyse("out", "-c", config(export).toString(), "-f", "json")

        val commits = CliRun.rows(out, "insight_commit_messages").associateBy { it.text("commitSha") }
        val sources = shas.map { commits.getValue(it).text("fixSource") }
        assertThat(sources)
            .containsExactly(null, "TICKET", "TICKET", null, null, "MESSAGE", null, null, null, null)
        assertThat(shas.map { commits.getValue(it).text("bugfix") }).isEqualTo(sources.map { "${it != null}" })
        assertThat(shas.map { commits.getValue(it).text("issueType") })
            .containsExactly(null, "Bug", "Bug", "Task", "Task", null, null, null, null, null)
        // Order: 2 and 3; Payment: 2, 3 and 6; Bank: 6
        assertThat(fixes(CliRun.rows(out, "classes"), "class")).isEqualTo(
            mapOf(
                "shop.order.Basket" to "0",
                "shop.order.Order" to "2",
                "shop.pay.Bank" to "1",
                "shop.pay.Payment" to "3"
            )
        )
        assertThat(fixes(CliRun.rows(out, "packages"), "package"))
            .isEqualTo(mapOf("shop.order" to "2", "shop.pay" to "3"))
        assertThat(CliRun.rows(out, "insight_bugfix_storms")).isEmpty()
        val features = CliRun.rows(out, "insight_features")
        assertThat(fixes(features, "issueKey")).isEqualTo(mapOf("SHOP-1" to "2", "SHOP-2" to "0", "SHOP-3" to "1"))
        assertThat(features.associate { it.text("issueKey") to it.text("issueType") })
            .isEqualTo(mapOf("SHOP-1" to "Bug", "SHOP-2" to "Task", "SHOP-3" to null))
    }

    @Test
    fun `the summary says how far the file reaches, and the hash changes with its content`() {
        val config = config(export).toString()
        val first = CliRun.summary(analyse("first", "-c", config, "-f", "json"))
        val again = CliRun.summary(analyse("again", "-c", config, "-f", "json"))
        config(export.replace("Task", "Bug"))
        val changed = CliRun.summary(analyse("changed", "-c", config, "-f", "json"))

        val keys = listOf(
            "commitsWithIssueType",
            "bugfixCommitsByTicket",
            "bugfixCommitsMatched",
            "issueTypesInFile",
            "issueTypesNotInHistory"
        )
        assertThat(keys.map { first.text(it) }).containsExactly("4", "2", "3", "3", "1")
        assertThat(keys.map { changed.text(it) }).containsExactly("4", "4", "5", "3", "1")
        assertThat(
            first.text("configHash")
        ).isEqualTo(again.text("configHash")).isNotEqualTo(changed.text("configHash"))
    }

    @Test
    fun `without a file the message decides and the values of the file are empty`() {
        val out = analyse("out", "-f", "json")

        val sources = CliRun.rows(out, "insight_commit_messages").mapNotNull { it.text("fixSource") }
        assertThat(sources).containsExactly("MESSAGE", "MESSAGE", "MESSAGE", "MESSAGE")
        val summary = CliRun.summary(out)
        assertThat(summary.text("issueTypesInFile")).isNull()
        assertThat(summary.text("bugfixCommitsByTicket")).isNull()
    }

    @Test
    fun `no title and no name of the export is in any file of the output`() {
        val out = analyse("out", "-c", config(export).toString(), "-f", "csv,json,html,xlsx")

        val texts = relativeFiles(out).filter { !it.endsWith(".xlsx") }.map { Files.readString(out.resolve(it)) }
        assertThat(
            texts
        ).noneMatch { "title" in it.lowercase().replace("<title>", "").replace("</title>", "") && "Secret" in it }
        assertThat(texts).noneMatch { "Real Name" in it }
        assertThat(relativeFiles(tmp.resolve("home"))).noneMatch { "types" in it }
    }

    @Test
    fun `a file without a key of the history is a warning, a bad file ends the run`() {
        val foreign = CliRun.analyse(
            tmp.resolve("home"),
            repo,
            tmp.resolve("foreign"),
            "-c",
            config("Issue key,Issue Type\nX-1,Bug\n").toString(),
            "-f",
            "json"
        )
        assertThat(foreign.err).contains("No commit of the run names a key of insights.issueTypes.file")

        fun fails(csv: String?): String {
            val config = config(csv.orEmpty())
            if (csv == null) Files.delete(tmp.resolve("types.csv"))
            val out = tmp.resolve("bad")
            val run = CliRun.run("-i", repo.toString(), "-o", out.toString(), "-c", config.toString(), "--no-cache")
            assertThat(run.exit).isEqualTo(1)
            assertThat(out).doesNotExist()
            return run.err
        }
        assertThat(fails(null)).contains("insights.issueTypes.file: cannot read")
        assertThat(fails("Key,Type\n")).contains("no column 'Issue key'")
        assertThat(fails("Issue key,Issue Type\nA-1,Bug\nA-1,Task\n")).contains("two types")
    }
}

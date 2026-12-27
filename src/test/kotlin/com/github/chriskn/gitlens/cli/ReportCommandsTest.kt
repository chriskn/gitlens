package com.github.chriskn.gitlens.cli

import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.CliRun.text
import com.github.chriskn.gitlens.fixtures.TestRepo
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

/** `check`, `diff` and `offboard` on the reports of real runs: modules with one class name, people with one name. */
class ReportCommandsTest {

    @TempDir
    lateinit var tmp: Path

    private val repo by lazy { TestRepo(Files.createDirectories(tmp.resolve("repo"))) }

    private fun java(name: String, value: Int = 1) = "package p;\nclass $name { int v = $value; }\n"

    private fun file(name: String, module: String = "a") = "$module/src/main/java/p/$name.java"

    private fun commit(
        message: String,
        files: Map<String, String>,
        author: String,
        date: String,
        mail: String = author
    ) = repo.commit(message, files, author, "${mail.lowercase()}@x.test", "${date}T10:00:00Z")

    private fun report(name: String, vararg args: String): Path = tmp.resolve(name).also {
        CliRun.analyse(tmp.resolve("home"), repo.dir, it, "-f", "json", *args)
    }

    private fun twoModules() = commit(
        "add",
        mapOf(file("Foo", "a") to java("Foo"), file("Foo", "b") to java("Foo"), file("Bar", "b") to java("Bar")),
        "Ann",
        "2025-01-01"
    )

    private fun changeModuleA() = (1..8).forEach {
        commit(
            "change $it",
            mapOf(file("Foo", "a") to java("Foo", 10 * it)),
            listOf("Ann", "Bob")[it % 2],
            "2025-02-0$it"
        )
    }

    // ------------------------------------------------------------------ diff

    @Test
    fun `diff counts every file of a class name and sees the one that became a risk`() {
        twoModules()
        val before = report("before", "--blame")
        changeModuleA()
        val after = report("after", "--blame")

        val diff = CliRun.run("diff", before.toString(), after.toString())

        assertThat(diff.out).contains("Classes:        3 -> 3 (0)", "REFACTOR:       0 -> 1 (+1)", "+ p.Foo")
    }

    @Test
    fun `a class is no churn gainer because its namesake was deleted`() {
        twoModules()
        changeModuleA()
        val before = report("before")
        Files.delete(repo.dir.resolve(file("Foo", "b")))
        repo.commitAll("delete the copy", "Ann", "ann@x.test", "2025-02-20T10:00:00Z")

        val diff = CliRun.run("diff", before.toString(), report("after").toString())

        assertThat(diff.out).doesNotContain("gainers")
    }

    @Test
    fun `a file without a class is a new risk and a resolved one like a class`() {
        commit("add", mapOf(file("Foo") to java("Foo"), "conf/app.yaml" to "a: 1\n"), "Ann", "2023-01-01")
        val first = report("first", "--blame")
        commit("later", mapOf(file("Bar") to java("Bar")), "Bob", "2025-01-01")
        val second = report("second", "--blame")
        commit("back", mapOf(file("Baz") to java("Baz")), "Ann", "2025-01-02")
        val third = report("third", "--blame")

        assertThat(CliRun.run("diff", first.toString(), second.toString()).out)
            .contains("New risk classes (2)", "+ conf/app.yaml", "+ p.Foo")
        assertThat(CliRun.run("diff", second.toString(), third.toString()).out)
            .contains("Resolved risk classes (2)", "- conf/app.yaml", "- p.Foo")
    }

    // ------------------------------------------------------------------ offboard

    @Test
    fun `offboard says so when two people of one name count as one`() {
        commit("a", mapOf(file("A") to java("A"), file("B") to java("B")), "John", "2025-01-01", mail = "one")
        commit("b", mapOf(file("C") to java("C"), file("D") to java("D")), "John", "2025-01-02", mail = "two")
        val out = report("out", "--blame")

        val result = CliRun.run("offboard", "-i", out.toString(), "--remove", "John")

        assertThat(result.out).contains("Truck Factor: 1 -> 0", "The Truck Factor of the report is 2.")
    }

    @Test
    fun `offboard says that a person of the report is the author of no file`() {
        for (day in 1..7) commit("c$day", mapOf(file("Foo") to java("Foo", day)), "Ann", "2025-01-0$day")
        commit("small", mapOf(file("Foo") to java("Foo", 9)), "Bob", "2025-01-09")
        val out = report("out", "--blame")

        val result = CliRun.run("offboard", "-i", out.toString(), "--remove", "Bob")

        assertThat(result.exit).isEqualTo(1)
        assertThat(result.err).contains("'Bob' is the author of no file")
        assertThat(CliRun.run("offboard", "-i", out.toString(), "--remove", "Eve").err).contains("Unknown author 'Eve'")
        assertThat(CliRun.run("offboard", "-i", out.toString(), "--remove", "Ann").out).doesNotContain("Note:")
    }

    @Test
    fun `offboard with an output that cannot be written is an error with a message`() {
        commit("a", mapOf(file("A") to java("A")), "Ann", "2025-01-01")
        val out = report("out", "--blame")
        val occupied = Files.writeString(tmp.resolve("file.txt"), "x")

        val result = CliRun.run("offboard", "-i", out.toString(), "--remove", "Ann", "-o", occupied.toString())

        assertThat(result.exit).isEqualTo(1)
        assertThat(result.err).startsWith("Error: Cannot write to").doesNotContain("\tat ")
    }

    // ------------------------------------------------------------------ check

    @Test
    fun `check shows shares and limits with one decimal and refuses a limit that is no share`() {
        val files = (1..100).associate { file("C$it") to java("C$it") }
        commit("add", files, "Ann", "2025-01-01")
        commit("change", (1..79).associate { file("C$it") to java("C$it", 2) }, "Bob", "2025-01-02")
        val out = report("out", "--blame").toString()
        fun check(limit: String) =
            CliRun.run("check", "-i", out, "--min-truck-factor", "1", "--warn-single-author-ratio", limit)

        assertThat(CliRun.rows(Path.of(out), "insight_ownership_doa").count { it.text("singleAuthorFile") == "true" })
            .isEqualTo(21)
        assertThat(check("0.205").out).contains("actual=21.0%, limit=<= 20.5%")
        assertThat(check("0.21").out).doesNotContain("single-author-file-ratio")
        for (limit in listOf("20", "NaN", "Infinity", "-1")) {
            assertThat(check(limit).exit).describedAs(limit).isEqualTo(2)
        }
    }
}

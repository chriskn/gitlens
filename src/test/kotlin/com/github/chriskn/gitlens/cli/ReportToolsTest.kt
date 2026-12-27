package com.github.chriskn.gitlens.cli

import com.github.chriskn.gitlens.GitlensCommand
import com.github.chriskn.gitlens.anonymizer.Pseudonymizer
import com.github.chriskn.gitlens.anonymizer.SaltStore
import com.github.chriskn.gitlens.export.table.JsonTableWriter
import com.github.chriskn.gitlens.export.table.Report
import com.github.chriskn.gitlens.export.table.ReportException
import com.github.chriskn.gitlens.export.table.SCHEMA_VERSION
import com.github.chriskn.gitlens.export.table.SummaryWriter
import com.github.chriskn.gitlens.export.table.Tables
import com.github.chriskn.gitlens.model.ClassRow
import com.github.chriskn.gitlens.model.FilteredByReason
import com.github.chriskn.gitlens.model.HistoryRiskClass
import com.github.chriskn.gitlens.model.HistoryRiskRow
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.OwnershipRow
import com.github.chriskn.gitlens.model.Summary
import com.github.chriskn.gitlens.model.TruckFactorRow
import com.github.chriskn.gitlens.runCli
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

/** `check`, `diff` and `offboard` on report directories written by the real table writers, with golden outputs. */
class ReportToolsTest {

    private class Result(val exit: Int, val out: String, val err: String)

    private fun run(vararg args: String): Result {
        val oldOut = System.out
        val oldErr = System.err
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        System.setOut(PrintStream(out, true, Charsets.UTF_8))
        System.setErr(PrintStream(err, true, Charsets.UTF_8))
        try {
            val exit = runCli(GitlensCommand(), args.toList())
            return Result(
                exit,
                out.toString(Charsets.UTF_8).replace("\r\n", "\n"),
                err.toString(Charsets.UTF_8).replace("\r\n", "\n")
            )
        } finally {
            System.setOut(oldOut)
            System.setErr(oldErr)
        }
    }

    // ------------------------------------------------------------------ fixtures

    private fun summary(
        sha: String,
        end: String,
        mode: String = "off",
        saltId: String? = null,
        start: String? = null
    ) = Summary(
        schemaVersion = SCHEMA_VERSION,
        toolVersion = "0.2.0",
        gitCommitSha = sha,
        branch = "main",
        analysisTimestamp = "2026-11-27T10:00:00Z",
        windowStartDate = start,
        windowEndDate = end,
        totalCommitsScanned = 10,
        commitsFilteredOut = 0,
        commitsFilteredOutByReason = FilteredByReason(0, 0),
        couplingCommitsExcluded = 0,
        bugfixPatternCount = 3,
        bugfixCommitsMatched = 1,
        commitsWithIssueKeyRatio = 0.5,
        commitsKeyedByMerge = 0,
        insightsRun = listOf("ownership_doa"),
        anonymizationMode = mode,
        saltId = saltId,
        configHash = "hash",
        config = JsonObject(
            mapOf("insights" to JsonObject(mapOf("truckFactor" to JsonObject(mapOf("coverage" to JsonPrimitive(0.5))))))
        ),
    )

    private fun cls(fqn: String, churned: Long) = ClassRow(
        fqn, "p",
        "src/${fqn.removePrefix(
            "p."
        )}.java",
        1, churned, 0, churned, 0, 0.0, 10, 1, 1, "Ann", 1.0, 1, 1.0, 0.0, 10
    )

    private fun owner(fqn: String, authors: String, inactive: Boolean = false, single: Boolean = false) =
        OwnershipRow(
            fqn, "p", "src/${fqn.removePrefix("p.")}.java",
            authors.substringBefore(';').ifEmpty {
                null
            },
            4.0, authors.split(';').count { it.isNotEmpty() }, authors, inactive, single, null, null
        )

    private fun risk(
        fqn: String,
        c: HistoryRiskClass
    ) = HistoryRiskRow(fqn, "p", 1.0, 0, 1, 0.0, false, if (c == HistoryRiskClass.REFACTOR) 9.0 else 1.0, c)

    private fun jsonDir(dir: Path): Path = Files.createDirectories(dir.resolve("json"))

    private fun write(
        dir: Path,
        summary: Summary,
        classes: List<ClassRow>,
        owners: List<OwnershipRow>?,
        tf: Int?,
        risks: List<HistoryRiskRow>?,
    ): Path {
        val json = Files.createDirectories(dir.resolve("json"))
        SummaryWriter.write(json, summary)
        JsonTableWriter.write(json, Tables.classes, classes)
        if (owners != null) JsonTableWriter.write(json, Tables.ownershipDoa, owners)
        if (tf != null) {
            JsonTableWriter.write(
                json,
                Tables.truckFactor,
                listOf(TruckFactorRow("PROJECT", "(project)", classes.size, tf, 2))
            )
        }
        if (risks != null) JsonTableWriter.write(json, Tables.historyRisk, risks)
        return dir
    }

    private fun reportA(dir: Path) = write(
        dir,
        summary("aaaaaaaa11112222", "2026-01-31"),
        listOf(cls("p.C1", 100), cls("p.C2", 50)),
        listOf(owner("p.C1", "Ann"), owner("p.C2", "Ann;Bob")),
        3,
        listOf(risk("p.C1", HistoryRiskClass.OK), risk("p.C2", HistoryRiskClass.REFACTOR)),
    )

    private fun reportB(dir: Path) = write(
        dir,
        summary("bbbbbbbb33334444", "2026-03-31"),
        listOf(cls("p.C1", 150), cls("p.C2", 50), cls("p.C3", 30)),
        listOf(
            owner("p.C1", "Ann", inactive = true, single = true),
            owner("p.C2", "Ann;Bob", single = true),
            owner("p.C3", "Cy")
        ),
        1,
        listOf(
            risk("p.C1", HistoryRiskClass.REFACTOR),
            risk("p.C2", HistoryRiskClass.OK),
            risk("p.C3", HistoryRiskClass.REFACTOR)
        ),
    )

    // ------------------------------------------------------------------ report reader

    @Test
    fun `a report is read back with its summary and tables`(@TempDir tmp: Path) {
        val report = Report.load(reportA(tmp.resolve("a")))
        assertThat(report.summaryValue("gitCommitSha")).isEqualTo("aaaaaaaa11112222")
        assertThat(report.summaryValue("config.insights.truckFactor.coverage")).isEqualTo("0.5")
        assertThat(report.table("classes")).hasSize(2)
        assertThat(report.table("insight_churn_size")).isNull()
    }

    @Test
    fun `a directory without a summary is not a report`(@TempDir tmp: Path) {
        assertThatThrownBy {
            Report.load(tmp)
        }.isInstanceOf(ReportException::class.java).hasMessageContaining("not a GitLens report")
        assertThatThrownBy {
            Report.load(tmp.resolve("missing"))
        }.isInstanceOf(ReportException::class.java).hasMessageContaining("does not exist")
    }

    @Test
    fun `a report of another schema version is refused`(@TempDir tmp: Path) {
        Files.writeString(jsonDir(tmp).resolve("gitlens_summary.json"), "{\"schemaVersion\": 99}")
        assertThatThrownBy {
            Report.load(tmp)
        }.isInstanceOf(ReportException::class.java).hasMessageContaining("schemaVersion 99")
    }

    @Test
    fun `a summary without a schema version is refused`(@TempDir tmp: Path) {
        Files.writeString(jsonDir(tmp).resolve("gitlens_summary.json"), "{\"gitCommitSha\": \"abc\"}")
        assertThatThrownBy {
            Report.load(tmp)
        }.isInstanceOf(ReportException::class.java).hasMessageContaining("schemaVersion null")
    }

    @Test
    fun `a table file without rows and a file that is no json are refused`(@TempDir tmp: Path) {
        reportA(tmp)
        Files.writeString(jsonDir(tmp).resolve("gitlens_other.json"), "{\"columns\": []}")
        assertThatThrownBy {
            Report.load(tmp)
        }.isInstanceOf(ReportException::class.java).hasMessageContaining("gitlens_other.json has no rows array")
        Files.writeString(jsonDir(tmp).resolve("gitlens_other.json"), "{\"rows\": [")
        assertThatThrownBy {
            Report.load(tmp)
        }.isInstanceOf(ReportException::class.java).hasMessageContaining("gitlens_other.json is not valid JSON")
    }

    @Test
    fun `a file that is valid json but not an object is refused with a message`(@TempDir tmp: Path) {
        Files.writeString(jsonDir(tmp).resolve("gitlens_summary.json"), "[1]")
        assertThatThrownBy {
            Report.load(tmp)
        }.isInstanceOf(ReportException::class.java).hasMessageContaining("gitlens_summary.json is not a JSON object")
        reportA(tmp)
        Files.writeString(jsonDir(tmp).resolve("gitlens_other.json"), "[]")
        assertThatThrownBy {
            Report.load(tmp)
        }.isInstanceOf(ReportException::class.java).hasMessageContaining("gitlens_other.json is not a JSON object")
        Files.writeString(jsonDir(tmp).resolve("gitlens_other.json"), "{\"rows\": [1]}")
        assertThatThrownBy {
            Report.load(tmp)
        }.isInstanceOf(ReportException::class.java).hasMessageContaining("gitlens_other.json has a row that is not")
    }

    @Test
    fun `check on a report with a broken file exits with 2`(@TempDir tmp: Path) {
        Files.writeString(jsonDir(tmp).resolve("gitlens_summary.json"), "[1]")
        val r = run("check", "-i", tmp.toString())
        assertThat(r.exit).isEqualTo(2)
        assertThat(r.err).contains("is not a JSON object")
    }

    @Test
    fun `a json file that is not a GitLens table is ignored`(@TempDir tmp: Path) {
        reportA(tmp)
        Files.writeString(jsonDir(tmp).resolve("notes.json"), "not json at all")
        assertThat(Report.load(tmp).table("classes")).hasSize(2)
    }

    @Test
    fun `a summary value is null for a missing key, a null and a path through a value`(@TempDir tmp: Path) {
        val dir = reportA(tmp)
        Files.writeString(
            dir.resolve("json/gitlens_summary.json"),
            "{\"schemaVersion\": 2, \"nothing\": null, \"gitCommitSha\": \"abc\"}"
        )
        val report = Report.load(dir)
        assertThat(report.summaryValue("missing")).isNull()
        assertThat(report.summaryValue("nothing")).isNull()
        assertThat(report.summaryValue("gitCommitSha.deeper")).isNull()
        assertThat(report.summaryValue("gitCommitSha")).isEqualTo("abc")
    }

    @Test
    fun `a report written without json cannot be read and says so`(@TempDir tmp: Path) {
        SummaryWriter.write(jsonDir(tmp), summary("aaaaaaaa11112222", "2026-01-31"))
        Files.writeString(Files.createDirectories(tmp.resolve("csv")).resolve("gitlens_classes.csv"), "class_fqn\n")
        assertThatThrownBy {
            Report.load(tmp)
        }.isInstanceOf(ReportException::class.java).hasMessageContaining("-f json")
    }

    @Test
    fun `a directory of the older flat layout is refused with a message that names the layout`(@TempDir tmp: Path) {
        SummaryWriter.write(tmp, summary("aaaaaaaa11112222", "2026-01-31"))
        assertThatThrownBy {
            Report.load(tmp)
        }.isInstanceOf(ReportException::class.java).hasMessageContaining("0.3.x").hasMessageContaining("json/")
        val r = run("check", "-i", tmp.toString())
        assertThat(r.exit).isEqualTo(2)
        assertThat(r.err).contains("0.3.x")
    }

    // ------------------------------------------------------------------ check

    @Test
    fun `check names the failures and warnings and exits with 1`(@TempDir tmp: Path) {
        val r = run("check", "-i", reportB(tmp.resolve("b")).toString())
        assertThat(r.exit).isEqualTo(1)
        assertThat(r.out).isEqualTo(
            """
            FAIL  [truck-factor-min]  Truck Factor is too low  (actual=1, limit=>= 2)
            FAIL  [inactive-main-author-ratio]  More than 30% of the files have a main author without recent commits  (actual=33%, limit=<= 30%)
            WARN  [single-author-file-ratio]  More than 20% of the files were changed by one author only  (actual=67%, limit=<= 20%)
            FAIL  [history-risk-refactor-ratio]  More than 40% of the classes have a history risk class REFACTOR  (actual=67%, limit=<= 40%)
            3 failure(s), 1 warning(s).

            """.trimIndent(),
        )
    }

    @Test
    fun `check exits with 0 when only warnings remain, with 1 under strict`(@TempDir tmp: Path) {
        val dir = write(
            tmp.resolve("c"),
            summary("cccccccc55556666", "2026-03-31"),
            listOf(cls("p.C1", 10), cls("p.C2", 10)),
            listOf(owner("p.C1", "Ann;Bob"), owner("p.C2", "Ann;Bob", single = true)),
            3,
            listOf(risk("p.C1", HistoryRiskClass.OK), risk("p.C2", HistoryRiskClass.OK)),
        )
        val lenient = run("check", "-i", dir.toString())
        assertThat(lenient.exit).isEqualTo(0)
        assertThat(lenient.out).contains("WARN  [single-author-file-ratio]", "0 failure(s), 1 warning(s).")
        assertThat(run("check", "-i", dir.toString(), "--strict").exit).isEqualTo(1)
    }

    @Test
    fun `check passes a calm report and the limits can be set`(@TempDir tmp: Path) {
        val dir = write(
            tmp.resolve("d"),
            summary("dddddddd77778888", "2026-03-31"),
            listOf(cls("p.C1", 10)),
            listOf(owner("p.C1", "Ann;Bob")),
            3,
            listOf(risk("p.C1", HistoryRiskClass.OK)),
        )
        assertThat(run("check", "-i", dir.toString()).out).isEqualTo("OK    All checked limits passed.\n")
        val strictTf = run("check", "-i", dir.toString(), "--min-truck-factor", "5")
        assertThat(strictTf.exit).isEqualTo(1)
        assertThat(strictTf.out).contains("[truck-factor-min]", "limit=>= 5")
    }

    @Test
    fun `check skips the rules that need blame and names them`(@TempDir tmp: Path) {
        val dir = write(
            tmp.resolve("e"),
            summary("eeeeeeee99990000", "2026-03-31"),
            listOf(cls("p.C1", 10)),
            null,
            null,
            null
        )
        val r = run("check", "-i", dir.toString())
        assertThat(r.exit).isEqualTo(0)
        assertThat(
            r.out
        ).contains(
            "SKIP  truck-factor-min (needs a run with --blame)",
            "SKIP  history-risk-refactor-ratio (needs a run with --blame)",
            "OK    All checked limits passed."
        )
    }

    @Test
    fun `check gives no verdict on a ratio when the ownership and risk tables have no rows`(@TempDir tmp: Path) {
        val dir = write(
            tmp.resolve("empty"),
            summary("eeeeeeee99990000", "2026-03-31"),
            listOf(cls("p.C1", 10)),
            emptyList(),
            3,
            emptyList()
        )
        val r = run("check", "-i", dir.toString())
        assertThat(r.exit).isEqualTo(0)
        assertThat(r.out).isEqualTo("OK    All checked limits passed.\n")
    }

    @Test
    fun `check on a directory that is no report exits with 2`(@TempDir tmp: Path) {
        val r = run("check", "-i", tmp.toString())
        assertThat(r.exit).isEqualTo(2)
        assertThat(r.err).contains("not a GitLens report")
    }

    // ------------------------------------------------------------------ diff

    @Test
    fun `diff shows new and resolved risk and the churn gainers`(@TempDir tmp: Path) {
        val r = run("diff", reportA(tmp.resolve("a")).toString(), reportB(tmp.resolve("b")).toString())
        assertThat(r.exit).isEqualTo(0)
        assertThat(r.out).isEqualTo(
            """
            gitlens diff
              A: aaaaaaaa (2026-01-31)
              B: bbbbbbbb (2026-03-31)

            Summary
              Classes:        2 -> 3 (+1)
              Truck Factor:   3 -> 1 (-2)
              REFACTOR:       1 -> 2 (+1)

            New risk classes (2)
              + p.C1
              + p.C3

            Resolved risk classes (1)
              - p.C2

            Biggest churn gainers (Lines Churned)
              p.C1  100 -> 150 (+50)
              p.C3  0 -> 30 (+30)

            """.trimIndent(),
        )
    }

    @Test
    fun `diff notes missing ownership and history risk`(@TempDir tmp: Path) {
        val bare = write(
            tmp.resolve("bare"),
            summary("ffffffff00001111", "2026-02-28"),
            listOf(cls("p.C1", 10)),
            null,
            null,
            null
        )
        val r = run("diff", bare.toString(), reportB(tmp.resolve("b")).toString())
        assertThat(r.exit).isEqualTo(0)
        assertThat(
            r.out
        ).contains(
            "Note: History risk is not in both reports",
            "Note: Ownership is not in both reports"
        ).doesNotContain("Truck Factor:")
    }

    @Test
    fun `diff lists at most 20 classes and counts the rest`(@TempDir tmp: Path) {
        val many = (1..25).map { "p.N%02d".format(it) }
        val a = write(
            tmp.resolve("a"),
            summary("aaaaaaaa11112222", "2026-01-31"),
            listOf(cls("p.C1", 1)),
            null,
            null,
            null
        )
        val b = write(
            tmp.resolve("b"),
            summary("bbbbbbbb33334444", "2026-03-31"),
            many.map {
                cls(it, 1)
            },
            null,
            null,
            many.map { risk(it, HistoryRiskClass.REFACTOR) }
        )
        // A has no history risk, so nothing is compared; give A the same classes as OK
        val a2 = write(
            tmp.resolve("a2"),
            summary("aaaaaaaa11112222", "2026-01-31"),
            many.map {
                cls(it, 1)
            },
            null,
            null,
            many.map { risk(it, HistoryRiskClass.OK) }
        )
        val r = run("diff", a2.toString(), b.toString())
        assertThat(r.out).contains("New risk classes (25)", "  + p.N20", "  ... and 5 more").doesNotContain("p.N21")
        assertThat(run("diff", a.toString(), b.toString()).exit).isEqualTo(0)
    }

    @Test
    fun `diff notes that the periods start on different days`(@TempDir tmp: Path) {
        val a = write(
            tmp.resolve("a"),
            summary("aaaaaaaa11112222", "2026-01-31", start = "2026-01-01"),
            listOf(cls("p.C1", 10)),
            null,
            null,
            null
        )
        val b = write(
            tmp.resolve("b"),
            summary("bbbbbbbb33334444", "2026-03-31", start = "2026-02-01"),
            listOf(cls("p.C1", 10)),
            null,
            null,
            null
        )
        val r = run("diff", a.toString(), b.toString())
        assertThat(r.exit).isEqualTo(0)
        assertThat(
            r.out
        ).contains("Note: The periods start on different days; churn values are not directly comparable.")
    }

    @Test
    fun `diff names a class whose main author is active again as resolved and one that went inactive as new`(
        @TempDir tmp: Path
    ) {
        val a = write(
            tmp.resolve("a"),
            summary("aaaaaaaa11112222", "2026-01-31"),
            listOf(cls("p.C1", 10), cls("p.C2", 10)),
            listOf(owner("p.C1", "Ann", inactive = true), owner("p.C2", "Bob")),
            null,
            null
        )
        val b = write(
            tmp.resolve("b"),
            summary("bbbbbbbb33334444", "2026-03-31"),
            listOf(cls("p.C1", 10), cls("p.C2", 10)),
            listOf(owner("p.C1", "Ann"), owner("p.C2", "Bob", inactive = true)),
            null,
            null
        )
        val r = run("diff", a.toString(), b.toString())
        assertThat(r.out).contains("New risk classes (1)\n  + p.C2", "Resolved risk classes (1)\n  - p.C1")
    }

    @Test
    fun `diff lists only the classes whose churn rose`(@TempDir tmp: Path) {
        val a = write(
            tmp.resolve("a"),
            summary("aaaaaaaa11112222", "2026-01-31"),
            listOf(cls("p.C1", 100), cls("p.C2", 10)),
            null,
            null,
            null
        )
        val b = write(
            tmp.resolve("b"),
            summary("bbbbbbbb33334444", "2026-03-31"),
            listOf(cls("p.C1", 80), cls("p.C2", 15)),
            null,
            null,
            null
        )
        val r = run("diff", a.toString(), b.toString())
        assertThat(r.out).contains("p.C2  10 -> 15 (+5)").doesNotContain("p.C1  100")
    }

    @Test
    fun `diff reads a report that has no classes table`(@TempDir tmp: Path) {
        val dir = tmp.resolve("tf")
        val json = Files.createDirectories(dir.resolve("json"))
        SummaryWriter.write(json, summary("cccccccc55556666", "2026-03-31"))
        JsonTableWriter.write(json, Tables.truckFactor, listOf(TruckFactorRow("PROJECT", "(project)", 3, 2, 2)))
        val r = run("diff", dir.toString(), dir.toString())
        assertThat(r.exit).isEqualTo(0)
        assertThat(r.out).contains("Classes:        0 -> 0 (0)", "Truck Factor:   2 -> 2 (0)")
    }

    @Test
    fun `diff with an unreadable report exits with 2`(@TempDir tmp: Path) {
        assertThat(run("diff", tmp.toString(), tmp.toString()).exit).isEqualTo(2)
    }

    // ------------------------------------------------------------------ offboard

    private fun ownershipReport(
        dir: Path,
        mode: String = "off",
        saltId: String? = null,
        authors: List<Pair<String, String>>
    ): Path = write(
        dir,
        summary("11112222aaaabbbb", "2026-03-31", mode, saltId),
        authors.map { cls(it.first, 10) },
        authors.map { owner(it.first, it.second) },
        2,
        null,
    )

    private val four = listOf("p.F1" to "Ann", "p.F2" to "Ann;Bob", "p.F3" to "Bob", "p.F4" to "Cy")

    @Test
    fun `offboard shows the files left without an author and the new Truck Factor`(@TempDir tmp: Path) {
        val r = run("offboard", "-i", ownershipReport(tmp.resolve("r"), authors = four).toString(), "--remove", "Ann")
        assertThat(r.exit).isEqualTo(0)
        assertThat(r.out).isEqualTo(
            """
            gitlens offboard
              Removed: Ann
              Files with an author in the removed set: 2 of 4
              Files left without an author:            1
              Truck Factor: 2 -> 1

            Files left without an author (first 20)
              p.F1  (src/F1.java)

            """.trimIndent(),
        )
    }

    @Test
    fun `offboard writes the affected files as a table`(@TempDir tmp: Path) {
        val out = tmp.resolve("out")
        val r = run(
            "offboard",
            "-i",
            ownershipReport(tmp.resolve("r"), authors = four).toString(),
            "--remove",
            "Ann,Bob",
            "-o",
            out.toString()
        )
        assertThat(r.exit).isEqualTo(0)
        assertThat(Files.readString(out.resolve("csv/gitlens_offboarding.csv")).replace("\r\n", "\n")).isEqualTo(
            """
            Class,File Path,Authors Before,Authors After,Left Without Author
            p.F1,src/F1.java,Ann,,true
            p.F2,src/F2.java,Ann;Bob,,true
            p.F3,src/F3.java,Bob,,true

            """.trimIndent(),
        )
    }

    @Test
    fun `offboard refuses an unknown author and a report without ownership`(@TempDir tmp: Path) {
        val report = ownershipReport(tmp.resolve("r"), authors = four)
        val unknown = run("offboard", "-i", report.toString(), "--remove", "Zed")
        assertThat(unknown.exit).isEqualTo(1)
        assertThat(unknown.err).contains("Unknown author 'Zed'")
        val bare = write(
            tmp.resolve("bare"),
            summary("ffffffff00001111", "2026-02-28"),
            listOf(cls("p.C1", 10)),
            null,
            null,
            null
        )
        val noBlame = run("offboard", "-i", bare.toString(), "--remove", "Ann")
        assertThat(noBlame.exit).isEqualTo(1)
        assertThat(noBlame.err).contains("--blame")
    }

    @Test
    fun `an e-mail address is turned into the pseudonym with the salt of the run`(@TempDir tmp: Path) {
        val saltDir = Files.createDirectories(tmp.resolve("salt"))
        val saltFile = saltDir.resolve("salt")
        Files.writeString(saltFile, "0123456789abcdef")
        val salt = "0123456789abcdef".toByteArray()
        val zora = Pseudonymizer("pseudonymize", salt).pseudonymFor(Identity("", "zora.zebra@example.test"))
        assertThat(zora).matches("author-[0-9a-f]{8}")
        val report = ownershipReport(
            tmp.resolve("r"),
            "pseudonymize",
            SaltStore.id(salt),
            listOf("p.F1" to zora, "p.F2" to "$zora;author-00000000", "p.F3" to "author-00000000")
        )
        val r = run(
            "offboard",
            "-i",
            report.toString(),
            "--remove",
            "zora.zebra@example.test",
            "--anon-salt",
            saltFile.toString()
        )
        assertThat(r.exit).isEqualTo(0)
        assertThat(r.out).contains("Removed: $zora").contains("Files left without an author:            1")
        assertThat(r.out).doesNotContain("zebra")
    }

    @Test
    fun `an e-mail address needs the matching salt`(@TempDir tmp: Path) {
        val saltDir = Files.createDirectories(tmp.resolve("salt"))
        val saltFile = saltDir.resolve("salt")
        Files.writeString(saltFile, "another-salt")
        val report = ownershipReport(
            tmp.resolve("r"),
            "pseudonymize",
            SaltStore.id("0123456789abcdef".toByteArray()),
            four
        )
        assertThat(run("offboard", "-i", report.toString(), "--remove", "x@example.test").err).contains("--anon-salt")
        val wrong = run(
            "offboard",
            "-i",
            report.toString(),
            "--remove",
            "x@example.test",
            "--anon-salt",
            saltFile.toString()
        )
        assertThat(wrong.exit).isEqualTo(1)
        assertThat(wrong.err).contains("salt id differs")
    }
}

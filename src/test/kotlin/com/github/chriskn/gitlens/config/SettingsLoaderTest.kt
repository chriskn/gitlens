package com.github.chriskn.gitlens.config

import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class SettingsLoaderTest {

    private fun load(user: String?) = SettingsLoader.load(user, "gitlens.yml")

    private fun errorsOf(user: String): List<String> =
        assertThrows<ConfigException> { load(user) }.errors

    @Test
    fun `the older duration units are an error that names the key`() {
        val errors = errorsOf("analysis:\n  since: 90t\n  activeAuthorPeriod: 1j")
        assertThat(errors).hasSize(2)
        assertThat(errors[0]).startsWith("analysis.since")
        assertThat(errors[1]).startsWith("analysis.activeAuthorPeriod")
    }

    @Test
    fun `the old limits of the history risk are turned, reported and equal to the new ones`() {
        val warnings = ArrayList<String>()
        val older = SettingsLoader.load(
            "insights:\n  historyRisk:\n    refactorBelow: 2.5\n    superviseBelow: 6.0",
            "x.yml",
            warnings::add
        )
        val newer = load("insights:\n  historyRisk:\n    refactorAbove: 7.5\n    superviseAbove: 4.0")
        assertThat(older.insights.historyRisk.refactorAbove).isEqualTo(7.5)
        assertThat(older.insights.historyRisk.superviseAbove).isEqualTo(4.0)
        assertThat(older.hash()).isEqualTo(newer.hash())
        assertThat(warnings).hasSize(2)
        assertThat(warnings[0]).contains("x.yml", "refactorBelow", "refactorAbove", "7.5")
    }

    @Test
    fun `the old and the new limit of the history risk together stop the run`() {
        val errors = errorsOf("insights:\n  historyRisk:\n    refactorBelow: 3.0\n    refactorAbove: 7.0")
        assertThat(errors.single()).contains("refactorBelow and refactorAbove")
    }

    // ------------------------------------------------------------------ defaults

    @Test
    fun `the bundled defaults decode and validate`() {
        val s = SettingsLoader.defaults()
        assertThat(s.analysis.branch).isEqualTo("HEAD")
        assertThat(s.analysis.since).isNull()
        assertThat(s.analysis.until).isNull()
        assertThat(s.analysis.activeAuthorPeriod).isEqualTo("2m")
        assertThat(s.analysis.readProcesses).isNull()
        assertThat(s.filters.maxFilesPerCommit).isEqualTo(30)
        assertThat(s.filters.bugfixPatterns.size).isEqualTo(3)
        assertThat(s.changeCoupling.minSharedCommits).isEqualTo(3)
        assertThat(s.changeCoupling.minCouplingDegree).isEqualTo(0.3)
        assertThat(s.insights.lateNightHours).isEqualTo("0-4")
        assertThat(s.insights.churnSize.halfLife).isEqualTo("180d")
        assertThat(s.insights.mainAuthorInactivePeriod).isEqualTo("12m")
        assertThat(s.anonymize.mode).isEqualTo("pseudonymize")
    }

    @Test
    fun `the default set of insights is the standard set of the plan`() {
        assertThat(
            SettingsLoader.defaults().insights.enabled
        ).isEqualTo(
            listOf(
                "churn_size",
                "repeat_offenders",
                "bugfix_storms",
                "commit_risk",
                "commit_messages",
                "features",
                "authors",
                "author_graphs"
            )
        )
    }

    @Test
    fun `the default exclude paths leave out test sources`() {
        assertThat(SettingsLoader.defaults().analysis.excludePaths.any { it.contains("[Tt]est") }).isTrue()
    }

    @Test
    fun `no user file and an empty user file give the defaults`() {
        assertThat(load(null)).isEqualTo(SettingsLoader.defaults())
        assertThat(load("")).isEqualTo(SettingsLoader.defaults())
        assertThat(load("# only a comment\n")).isEqualTo(SettingsLoader.defaults())
    }

    @Test
    fun `every pattern of the defaults is a valid regular expression`() {
        val s = SettingsLoader.defaults()
        (s.filters.bugfixPatterns + s.filters.ignoreCommitMessages + s.insights.issueKeyPatterns).forEach { Regex(it) }
    }

    // ------------------------------------------------------------------ merging

    @Test
    fun `a list in the user file replaces the default list completely`() {
        val s = load("filters:\n  bugfixPatterns:\n    - '(?i)defect'\n")
        assertThat(s.filters.bugfixPatterns).isEqualTo(listOf("(?i)defect"))
    }

    @Test
    fun `an empty list is allowed and means no pattern`() {
        val s = load("filters:\n  bugfixPatterns: []\n")
        assertThat(s.filters.bugfixPatterns).isEqualTo(emptyList<String>())
    }

    @Test
    fun `maps are merged key by key`() {
        val s = load("analysis:\n  activeAuthorPeriod: 4w\n")
        assertThat(s.analysis.activeAuthorPeriod).isEqualTo("4w")
        assertThat(s.analysis.branch).isEqualTo("HEAD")
        assertThat(s.analysis.excludePaths).isEqualTo(SettingsLoader.defaults().analysis.excludePaths)
        assertThat(s.filters).isEqualTo(SettingsLoader.defaults().filters)
    }

    @Test
    fun `nested maps are merged key by key`() {
        val s = load("insights:\n  commitRisk:\n    weights:\n      bigBang: 5.0\n")
        assertThat(s.insights.commitRisk.weights.bigBang).isEqualTo(5.0)
        assertThat(s.insights.commitRisk.weights.lateNight).isEqualTo(2.0)
    }

    @Test
    fun `since and until come from the file`() {
        val s = load("analysis:\n  since: 6m\n  until: 2026-01-31\n")
        assertThat(s.analysis.since).isEqualTo("6m")
        assertThat(s.analysis.until).isEqualTo("2026-01-31")
    }

    @Test
    fun `a date written without quotes is kept as text`() {
        assertThat(load("analysis:\n  since: 2025-01-01\n").analysis.since).isEqualTo("2025-01-01")
    }

    @Test
    fun `the removed key featureTags is an unknown key`() {
        val errors = errorsOf("insights:\n  featureTags:\n    billing: [invoice, payment]\n")
        assertThat(errors.single()).contains("featureTags")
    }

    // ------------------------------------------------------------------ errors are visible

    @Test
    fun `an unknown key is an error that names the key and the line`() {
        val e = errorsOf("analysis:\n  sinc: 6m\n").single()
        assertThat(e.contains("sinc")).describedAs("%s", e).isTrue()
        assertThat(e.contains("line 2")).describedAs("%s", e).isTrue()
        assertThat(e.startsWith("gitlens.yml:")).describedAs("%s", e).isTrue()
    }

    @Test
    fun `an unknown top level key is an error`() {
        assertThat(errorsOf("thresholds:\n  bigBangFiles: 20\n").single()).contains("thresholds")
    }

    @Test
    fun `a wrong type is an error`() {
        val e = errorsOf("filters:\n  maxFilesPerCommit: many\n").single()
        assertThat(e.contains("gitlens.yml")).describedAs("%s", e).isTrue()
    }

    @Test
    fun `an invalid regular expression names the key and the position in the list`() {
        val e = errorsOf("filters:\n  bugfixPatterns:\n    - 'ok'\n    - '(unclosed'\n").single()
        assertThat(e.startsWith("filters.bugfixPatterns[1]:")).describedAs("%s", e).isTrue()
        assertThat(e.contains("(unclosed")).describedAs("%s", e).isTrue()
    }

    @Test
    fun `there is no silent fallback to the defaults`() {
        assertThrows<ConfigException> { load("analysis: [not, a, map]") }
    }

    @Test
    fun `an invalid duration names the key`() {
        val e = errorsOf("analysis:\n  activeAuthorPeriod: 2 months\n").single()
        assertThat(e.startsWith("analysis.activeAuthorPeriod:")).describedAs("%s", e).isTrue()
    }

    @Test
    fun `since accepts durations and dates but nothing else`() {
        val e = errorsOf("analysis:\n  since: yesterday\n").single()
        assertThat(e.startsWith("analysis.since:")).describedAs("%s", e).isTrue()
    }

    @Test
    fun `an invalid late night window is an error`() {
        assertThat(errorsOf("insights:\n  lateNightHours: '5'\n").single()).startsWith("insights.lateNightHours:")
        assertThat(errorsOf("insights:\n  lateNightHours: 25-3\n").single()).startsWith("insights.lateNightHours:")
        assertThat(errorsOf("insights:\n  lateNightHours: 4-4\n").single()).startsWith("insights.lateNightHours:")
    }

    @Test
    fun `an unknown insight name is an error`() {
        val e = errorsOf("insights:\n  enabled: [churn_size, hotspots]\n").single()
        assertThat(e.startsWith("insights.enabled[1]:")).describedAs("%s", e).isTrue()
        assertThat(e.contains("hotspots")).describedAs("%s", e).isTrue()
    }

    @Test
    fun `an unknown anonymize mode is an error`() {
        assertThat(errorsOf("anonymize:\n  mode: maybe\n").single()).startsWith("anonymize.mode:")
    }

    @Test
    fun `numbers out of range are errors`() {
        assertThat(errorsOf("filters:\n  maxFilesPerCommit: 0\n").single()).startsWith("filters.maxFilesPerCommit:")
        assertThat(
            errorsOf("changeCoupling:\n  minCouplingDegree: 1.5\n").single()
        ).startsWith("changeCoupling.minCouplingDegree:")
        assertThat(
            errorsOf("insights:\n  ownership:\n    majorCutoff: 0\n").single()
        ).startsWith("insights.ownership.majorCutoff:")
        assertThat(
            errorsOf("insights:\n  commitRisk:\n    weights:\n      bigBang: -1.0\n").single()
        ).startsWith("insights.commitRisk.weights.bigBang:")
    }

    @Test
    fun `several problems are reported together`() {
        val errors = errorsOf("filters:\n  maxFilesPerCommit: 0\nanalysis:\n  activeAuthorPeriod: soon\n")
        assertThat(errors.size).isEqualTo(2)
    }

    @Test
    fun `a missing key in the defaults would fail loudly`() {
        val broken = SettingsLoader.defaultsText().replace("maxFilesPerCommit: 30", "")
        val e = assertThrows<Exception> {
            com.charleskorn.kaml.Yaml.default.decodeFromString(Settings.serializer(), broken)
        }
        assertThat(e.message!!.contains("maxFilesPerCommit")).describedAs("%s", e.message).isTrue()
    }

    // ------------------------------------------------------------------ files

    @Test
    fun `an explicit file that does not exist is an error`(@TempDir dir: Path) {
        assertThrows<ConfigException> { SettingsLoader.resolveUserFile(dir.resolve("nope.yml"), dir) }
    }

    @Test
    fun `gitlens yml in the input directory is picked up`(@TempDir dir: Path) {
        val file = Files.writeString(dir.resolve("gitlens.yml"), "analysis:\n  activeAuthorPeriod: 8w\n")
        assertThat(SettingsLoader.resolveUserFile(null, dir)).isEqualTo(file)
        assertThat(SettingsLoader.load(file).analysis.activeAuthorPeriod).isEqualTo("8w")
    }

    @Test
    fun `an explicit file wins over the one in the input directory`(@TempDir dir: Path) {
        Files.writeString(dir.resolve("gitlens.yml"), "analysis:\n  activeAuthorPeriod: 8w\n")
        val other = Files.writeString(dir.resolve("other.yml"), "analysis:\n  activeAuthorPeriod: 1y\n")
        assertThat(SettingsLoader.resolveUserFile(other, dir)).isEqualTo(other)
    }

    @Test
    fun `without any file the defaults apply`(@TempDir dir: Path) {
        assertThat(SettingsLoader.resolveUserFile(null, dir)).isNull()
    }

    // ------------------------------------------------------------------ late night window

    @Test
    fun `the window 0-4 covers midnight to before four`() {
        val w = LateNightWindow.parse("0-4")
        assertThat(w.contains(0)).isTrue()
        assertThat(w.contains(3)).isTrue()
        assertThat(w.contains(4)).isFalse()
        assertThat(w.contains(23)).isFalse()
    }

    @Test
    fun `a window across midnight wraps`() {
        val w = LateNightWindow.parse("22-6")
        assertThat(w.contains(22)).isTrue()
        assertThat(w.contains(23)).isTrue()
        assertThat(w.contains(0)).isTrue()
        assertThat(w.contains(5)).isTrue()
        assertThat(w.contains(6)).isFalse()
        assertThat(w.contains(12)).isFalse()
    }

    @Test
    fun `a window to 24 includes the last hour`() {
        val w = LateNightWindow.parse("20-24")
        assertThat(w.contains(23)).isTrue()
        assertThat(w.contains(19)).isFalse()
    }

    @Test
    fun `a configuration file with a byte order mark is read`(@TempDir dir: Path) {
        val file = dir.resolve("gitlens.yml")
        Files.writeString(file, "\uFEFFanalysis:\n  since: 5y\n")

        assertThat(SettingsLoader.load(file).analysis.since).isEqualTo("5y")
    }

    @Test
    fun `the old name of the weight of the DoA author count is read with a warning`() {
        val warnings = ArrayList<String>()
        val yaml = "insights:\n  historyRisk:\n    weights:\n      invTruckFactor: 0.7\n"

        val settings = SettingsLoader.load(yaml, "gitlens.yml") { warnings += it }

        assertThat(settings.insights.historyRisk.weights.invDoaAuthorCount).isEqualTo(0.7)
        assertThat(warnings.single()).contains("invTruckFactor", "invDoaAuthorCount")
    }

    @Test
    fun `the old and the new name of the weight together stop the run`() {
        val yaml = "insights:\n  historyRisk:\n    weights:\n      invTruckFactor: 0.7\n      invDoaAuthorCount: 0.2\n"

        assertThatThrownBy { SettingsLoader.load(yaml, "gitlens.yml") }
            .isInstanceOf(ConfigException::class.java)
            .hasMessageContaining("invTruckFactor")
            .hasMessageContaining("invDoaAuthorCount")
    }

    @Test
    fun `a turned limit is exactly ten minus the old one`() {
        val warnings = ArrayList<String>()
        val settings = SettingsLoader.load(
            "insights: {historyRisk: {superviseBelow: 6.1}}\n",
            "g.yml"
        ) { warnings += it }
        assertThat(settings.insights.historyRisk.superviseAbove).isEqualTo(3.9)
        assertThat(warnings.single()).endsWith("superviseAbove: 3.9.")
    }
}

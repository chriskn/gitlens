package com.github.chriskn.gitlens.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path

class SettingsLoaderTest {

    private fun load(user: String?) = SettingsLoader.load(user, "gitlens.yml")

    private fun errorsOf(user: String): List<String> =
        assertThrows<ConfigException> { load(user) }.errors

    // ------------------------------------------------------------------ defaults

    @Test
    fun `the bundled defaults decode and validate`() {
        val s = SettingsLoader.defaults()
        assertEquals("HEAD", s.analysis.branch)
        assertNull(s.analysis.since)
        assertNull(s.analysis.until)
        assertEquals("2m", s.analysis.activeAuthorPeriod)
        assertNull(s.analysis.readProcesses)
        assertEquals(30, s.filters.maxFilesPerCommit)
        assertEquals(3, s.filters.bugfixPatterns.size)
        assertEquals(3, s.changeCoupling.minSharedCommits)
        assertEquals(0.3, s.changeCoupling.minCouplingDegree)
        assertEquals("0-4", s.insights.lateNightHours)
        assertEquals("180t", s.insights.churnSize.halfLife)
        assertEquals("12m", s.insights.mainAuthorInactivePeriod)
        assertEquals("pseudonymize", s.anonymize.mode)
    }

    @Test
    fun `the default set of insights is the standard set of the plan`() {
        assertEquals(
            listOf("churn_size", "repeat_offenders", "bugfix_storms", "commit_risk", "commit_messages", "features", "authors", "author_graphs"),
            SettingsLoader.defaults().insights.enabled,
        )
    }

    @Test
    fun `the default exclude paths leave out test sources`() {
        assertTrue(SettingsLoader.defaults().analysis.excludePaths.any { it.contains("[Tt]est") })
    }

    @Test
    fun `no user file and an empty user file give the defaults`() {
        assertEquals(SettingsLoader.defaults(), load(null))
        assertEquals(SettingsLoader.defaults(), load(""))
        assertEquals(SettingsLoader.defaults(), load("# only a comment\n"))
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
        assertEquals(listOf("(?i)defect"), s.filters.bugfixPatterns)
    }

    @Test
    fun `an empty list is allowed and means no pattern`() {
        val s = load("filters:\n  bugfixPatterns: []\n")
        assertEquals(emptyList<String>(), s.filters.bugfixPatterns)
    }

    @Test
    fun `maps are merged key by key`() {
        val s = load("analysis:\n  activeAuthorPeriod: 4w\n")
        assertEquals("4w", s.analysis.activeAuthorPeriod)
        assertEquals("HEAD", s.analysis.branch)
        assertEquals(SettingsLoader.defaults().analysis.excludePaths, s.analysis.excludePaths)
        assertEquals(SettingsLoader.defaults().filters, s.filters)
    }

    @Test
    fun `nested maps are merged key by key`() {
        val s = load("insights:\n  commitRisk:\n    weights:\n      bigBang: 5.0\n")
        assertEquals(5.0, s.insights.commitRisk.weights.bigBang)
        assertEquals(2.0, s.insights.commitRisk.weights.lateNight)
    }

    @Test
    fun `since and until come from the file`() {
        val s = load("analysis:\n  since: 6m\n  until: 2026-01-31\n")
        assertEquals("6m", s.analysis.since)
        assertEquals("2026-01-31", s.analysis.until)
    }

    @Test
    fun `a date written without quotes is kept as text`() {
        assertEquals("2025-01-01", load("analysis:\n  since: 2025-01-01\n").analysis.since)
    }

    @Test
    fun `feature tags are read as a map of lists`() {
        val s = load("insights:\n  featureTags:\n    billing: [invoice, payment]\n")
        assertEquals(mapOf("billing" to listOf("invoice", "payment")), s.insights.featureTags)
    }

    // ------------------------------------------------------------------ errors are visible

    @Test
    fun `an unknown key is an error that names the key and the line`() {
        val e = errorsOf("analysis:\n  sinc: 6m\n").single()
        assertTrue(e.contains("sinc"), e)
        assertTrue(e.contains("line 2"), e)
        assertTrue(e.startsWith("gitlens.yml:"), e)
    }

    @Test
    fun `an unknown top level key is an error`() {
        assertTrue(errorsOf("thresholds:\n  bigBangFiles: 20\n").single().contains("thresholds"))
    }

    @Test
    fun `a wrong type is an error`() {
        val e = errorsOf("filters:\n  maxFilesPerCommit: many\n").single()
        assertTrue(e.contains("gitlens.yml"), e)
    }

    @Test
    fun `an invalid regular expression names the key and the position in the list`() {
        val e = errorsOf("filters:\n  bugfixPatterns:\n    - 'ok'\n    - '(unclosed'\n").single()
        assertTrue(e.startsWith("filters.bugfixPatterns[1]:"), e)
        assertTrue(e.contains("(unclosed"), e)
    }

    @Test
    fun `there is no silent fallback to the defaults`() {
        assertThrows<ConfigException> { load("analysis: [not, a, map]") }
    }

    @Test
    fun `an invalid duration names the key`() {
        val e = errorsOf("analysis:\n  activeAuthorPeriod: 2 months\n").single()
        assertTrue(e.startsWith("analysis.activeAuthorPeriod:"), e)
    }

    @Test
    fun `since accepts durations and dates but nothing else`() {
        val e = errorsOf("analysis:\n  since: yesterday\n").single()
        assertTrue(e.startsWith("analysis.since:"), e)
    }

    @Test
    fun `an invalid late night window is an error`() {
        assertTrue(errorsOf("insights:\n  lateNightHours: '5'\n").single().startsWith("insights.lateNightHours:"))
        assertTrue(errorsOf("insights:\n  lateNightHours: 25-3\n").single().startsWith("insights.lateNightHours:"))
        assertTrue(errorsOf("insights:\n  lateNightHours: 4-4\n").single().startsWith("insights.lateNightHours:"))
    }

    @Test
    fun `an unknown insight name is an error`() {
        val e = errorsOf("insights:\n  enabled: [churn_size, hotspots]\n").single()
        assertTrue(e.startsWith("insights.enabled[1]:"), e)
        assertTrue(e.contains("hotspots"), e)
    }

    @Test
    fun `an unknown anonymize mode is an error`() {
        assertTrue(errorsOf("anonymize:\n  mode: maybe\n").single().startsWith("anonymize.mode:"))
    }

    @Test
    fun `numbers out of range are errors`() {
        assertTrue(errorsOf("filters:\n  maxFilesPerCommit: 0\n").single().startsWith("filters.maxFilesPerCommit:"))
        assertTrue(errorsOf("changeCoupling:\n  minCouplingDegree: 1.5\n").single().startsWith("changeCoupling.minCouplingDegree:"))
        assertTrue(errorsOf("insights:\n  ownership:\n    majorCutoff: 0\n").single().startsWith("insights.ownership.majorCutoff:"))
        assertTrue(errorsOf("insights:\n  commitRisk:\n    weights:\n      bigBang: -1.0\n").single().startsWith("insights.commitRisk.weights.bigBang:"))
    }

    @Test
    fun `several problems are reported together`() {
        val errors = errorsOf("filters:\n  maxFilesPerCommit: 0\nanalysis:\n  activeAuthorPeriod: soon\n")
        assertEquals(2, errors.size)
    }

    @Test
    fun `a missing key in the defaults would fail loudly`() {
        val broken = SettingsLoader.defaultsText().replace("maxFilesPerCommit: 30", "")
        val e = assertThrows<Exception> {
            com.charleskorn.kaml.Yaml.default.decodeFromString(Settings.serializer(), broken)
        }
        assertTrue(e.message!!.contains("maxFilesPerCommit"), e.message)
    }

    // ------------------------------------------------------------------ files

    @Test
    fun `an explicit file that does not exist is an error`(@TempDir dir: Path) {
        assertThrows<ConfigException> { SettingsLoader.resolveUserFile(dir.resolve("nope.yml"), dir) }
    }

    @Test
    fun `gitlens yml in the input directory is picked up`(@TempDir dir: Path) {
        val file = Files.writeString(dir.resolve("gitlens.yml"), "analysis:\n  activeAuthorPeriod: 8w\n")
        assertEquals(file, SettingsLoader.resolveUserFile(null, dir))
        assertEquals("8w", SettingsLoader.load(file).analysis.activeAuthorPeriod)
    }

    @Test
    fun `an explicit file wins over the one in the input directory`(@TempDir dir: Path) {
        Files.writeString(dir.resolve("gitlens.yml"), "analysis:\n  activeAuthorPeriod: 8w\n")
        val other = Files.writeString(dir.resolve("other.yml"), "analysis:\n  activeAuthorPeriod: 1j\n")
        assertEquals(other, SettingsLoader.resolveUserFile(other, dir))
    }

    @Test
    fun `without any file the defaults apply`(@TempDir dir: Path) {
        assertNull(SettingsLoader.resolveUserFile(null, dir))
    }

    // ------------------------------------------------------------------ late night window

    @Test
    fun `the window 0-4 covers midnight to before four`() {
        val w = LateNightWindow.parse("0-4")
        assertTrue(w.contains(0))
        assertTrue(w.contains(3))
        assertFalse(w.contains(4))
        assertFalse(w.contains(23))
    }

    @Test
    fun `a window across midnight wraps`() {
        val w = LateNightWindow.parse("22-6")
        assertTrue(w.contains(22))
        assertTrue(w.contains(23))
        assertTrue(w.contains(0))
        assertTrue(w.contains(5))
        assertFalse(w.contains(6))
        assertFalse(w.contains(12))
    }

    @Test
    fun `a window to 24 includes the last hour`() {
        val w = LateNightWindow.parse("20-24")
        assertTrue(w.contains(23))
        assertFalse(w.contains(19))
    }
}

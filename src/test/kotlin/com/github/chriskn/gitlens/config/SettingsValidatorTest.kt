package com.github.chriskn.gitlens.config

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** One test per section of the file; each invalid value gives exactly one message that starts with its key. */
class SettingsValidatorTest {

    private val defaults = SettingsLoader.defaults()

    private fun errors(settings: Settings) = SettingsValidator(settings).validate()

    private fun analysis(change: (AnalysisSettings) -> AnalysisSettings) =
        errors(defaults.copy(analysis = change(defaults.analysis)))

    private fun filters(change: (FilterSettings) -> FilterSettings) =
        errors(defaults.copy(filters = change(defaults.filters)))

    private fun coupling(change: (ChangeCouplingSettings) -> ChangeCouplingSettings) =
        errors(defaults.copy(changeCoupling = change(defaults.changeCoupling)))

    private fun insights(change: (InsightSettings) -> InsightSettings) =
        errors(defaults.copy(insights = change(defaults.insights)))

    private fun anonymize(change: (AnonymizeSettings) -> AnonymizeSettings) =
        errors(defaults.copy(anonymize = change(defaults.anonymize)))

    @Test
    fun `the defaults have no problem`() {
        assertThat(errors(defaults)).isEmpty()
    }

    // ------------------------------------------------------------------ analysis

    @Test
    fun `an empty branch is an error`() {
        assertThat(analysis { it.copy(branch = " ") }.single()).startsWith("analysis.branch:")
    }

    @Test
    fun `since and until must be a duration or a date`() {
        assertThat(analysis { it.copy(since = "soon") }.single()).startsWith("analysis.since:")
        assertThat(analysis { it.copy(until = "2026-13-45") }.single()).startsWith("analysis.until:")
        assertThat(analysis { it.copy(since = "90d", until = "2026-03-31") }).isEmpty()
    }

    @Test
    fun `the active author period must be a duration`() {
        assertThat(analysis { it.copy(activeAuthorPeriod = "2x") }.single()).startsWith("analysis.activeAuthorPeriod:")
    }

    @Test
    fun `the number of read processes is at least 1 when it is set`() {
        assertThat(analysis { it.copy(readProcesses = 0) }.single()).startsWith("analysis.readProcesses:")
        assertThat(analysis { it.copy(readProcesses = 1) }).isEmpty()
        assertThat(analysis { it.copy(readProcesses = null) }).isEmpty()
    }

    // ------------------------------------------------------------------ filters and change coupling

    @Test
    fun `the filters are checked`() {
        assertThat(filters { it.copy(maxFilesPerCommit = 0) }.single()).startsWith("filters.maxFilesPerCommit:")
        assertThat(
            filters { it.copy(ignoreCommitMessages = listOf("(")) }.single()
        ).startsWith("filters.ignoreCommitMessages[0]:")
        assertThat(
            filters { it.copy(bugfixPatterns = listOf("fix", "[")) }.single()
        ).startsWith("filters.bugfixPatterns[1]:")
    }

    @Test
    fun `the change coupling limits are checked`() {
        assertThat(coupling { it.copy(minSharedCommits = 0) }.single()).startsWith("changeCoupling.minSharedCommits:")
        assertThat(
            coupling { it.copy(minCouplingDegree = -0.1) }.single()
        ).startsWith("changeCoupling.minCouplingDegree:")
        assertThat(
            coupling { it.copy(minCouplingDegree = Double.NaN) }.single()
        ).startsWith("changeCoupling.minCouplingDegree:")
        assertThat(coupling { it.copy(minCouplingDegree = 0.0) }).isEmpty()
        assertThat(coupling { it.copy(maxPairs = 0) }.single()).startsWith("changeCoupling.maxPairs:")
        assertThat(coupling { it.copy(maxPairs = 10) }).isEmpty()
    }

    // ------------------------------------------------------------------ insight lists

    @Test
    fun `an unknown insight and a bad pattern are errors`() {
        assertThat(
            insights { it.copy(enabled = listOf("churn_size", "magic")) }.single()
        ).startsWith("insights.enabled[1]:")
        assertThat(
            insights { it.copy(issueKeyPatterns = listOf("(")) }.single()
        ).startsWith("insights.issueKeyPatterns[0]:")
        assertThat(insights { it.copy(automationPatterns = listOf("(")) }.single())
            .startsWith("insights.automationPatterns[0]:")
    }

    @Test
    fun `the file of issue types and its names must not be empty`() {
        fun types(change: (IssueTypeSettings) -> IssueTypeSettings) = insights {
            it.copy(
                issueTypes = change(it.issueTypes)
            )
        }
        assertThat(types { it.copy(file = " ") }.single()).startsWith("insights.issueTypes.file:")
        assertThat(types { it.copy(keyColumn = "") }.single()).startsWith("insights.issueTypes.keyColumn:")
        assertThat(types { it.copy(typeColumn = "") }.single()).startsWith("insights.issueTypes.typeColumn:")
        assertThat(types { it.copy(bugTypes = emptyList()) }.single()).startsWith("insights.issueTypes.bugTypes:")
        assertThat(types { it.copy(file = "types.csv", bugTypes = listOf("Bug", "Defect")) }).isEmpty()
    }

    @Test
    fun `a conventional commit type must not be empty`() {
        assertThat(
            insights { it.copy(conventionalCommits = ConventionalCommitSettings(listOf("feat", ""))) }.single()
        ).startsWith("insights.conventionalCommits.types[1]:")
    }

    // ------------------------------------------------------------------ limits and periods

    @Test
    fun `the limits of the insights are checked`() {
        assertThat(
            insights { it.copy(bigBang = BigBangSettings(0, 10)) }.single()
        ).startsWith("insights.bigBang.maxFiles:")
        assertThat(
            insights { it.copy(bigBang = BigBangSettings(10, 0)) }.single()
        ).startsWith("insights.bigBang.maxLines:")
        assertThat(
            insights { it.copy(commitMessages = CommitMessageSettings(-1)) }.single()
        ).startsWith("insights.commitMessages.shortMessageLength:")
        assertThat(
            insights { it.copy(repeatOffenders = RepeatOffenderSettings(0)) }.single()
        ).startsWith("insights.repeatOffenders.minCommits:")
        assertThat(
            insights { it.copy(bugfixStorm = BugfixStormSettings(0, "30d")) }.single()
        ).startsWith("insights.bugfixStorm.minFixes:")
    }

    @Test
    fun `the shares are fractions and the lower end of a cutoff is open`() {
        assertThat(
            insights { it.copy(ownership = OwnershipSettings(0.0)) }.single()
        ).startsWith("insights.ownership.majorCutoff:")
        assertThat(
            insights { it.copy(ownership = OwnershipSettings(1.5)) }.single()
        ).startsWith("insights.ownership.majorCutoff:")
        assertThat(insights { it.copy(ownership = OwnershipSettings(1.0)) }).isEmpty()
        assertThat(
            insights { it.copy(truckFactor = TruckFactorSettings(Double.POSITIVE_INFINITY)) }.single()
        ).startsWith("insights.truckFactor.coverage:")
    }

    @Test
    fun `the periods and the hours of the insights are checked`() {
        assertThat(
            insights { it.copy(mainAuthorInactivePeriod = "1x") }.single()
        ).startsWith("insights.mainAuthorInactivePeriod:")
        assertThat(insights { it.copy(stableMeanPeriod = "") }.single()).startsWith("insights.stableMeanPeriod:")
        assertThat(
            insights { it.copy(churnSize = ChurnSizeSettings("0d")) }.single()
        ).startsWith("insights.churnSize.halfLife:")
        assertThat(
            insights { it.copy(bugfixStorm = BugfixStormSettings(3, "month")) }.single()
        ).startsWith("insights.bugfixStorm.window:")
        assertThat(insights { it.copy(lateNightHours = "25-3") }.single()).startsWith("insights.lateNightHours:")
    }

    // ------------------------------------------------------------------ weights and thresholds

    @Test
    fun `every weight of the commit risk must be at least 0`() {
        val w = defaults.insights.commitRisk.weights
        val changed = mapOf(
            "bigBang" to w.copy(bigBang = -1.0),
            "lateNight" to w.copy(lateNight = -1.0),
            "churnSizeTouch" to w.copy(churnSizeTouch = -1.0),
            "noIssueKey" to w.copy(noIssueKey = Double.NaN),
            "newToModule" to w.copy(newToModule = -0.5),
        )
        for ((name, weights) in changed) {
            val found = insights { it.copy(commitRisk = it.commitRisk.copy(weights = weights)) }.single()
            assertThat(found).startsWith("insights.commitRisk.weights.$name:")
        }
    }

    @Test
    fun `the share of commits with an issue key lies between 0 and 1`() {
        for (share in listOf(-0.1, 1.1, Double.NaN)) {
            val found = insights { it.copy(commitRisk = it.commitRisk.copy(minIssueKeyShare = share)) }.single()
            assertThat(found).startsWith("insights.commitRisk.minIssueKeyShare:")
        }
        for (share in listOf(0.0, 1.0)) {
            assertThat(insights { it.copy(commitRisk = it.commitRisk.copy(minIssueKeyShare = share)) }).isEmpty()
        }
    }

    @Test
    fun `every weight of the history risk must be at least 0`() {
        val w = defaults.insights.historyRisk.weights
        val changed = mapOf(
            "relChurn" to w.copy(relChurn = -1.0),
            "minorCount" to w.copy(minorCount = -1.0),
            "invDoaAuthorCount" to w.copy(invDoaAuthorCount = -1.0),
            "fractalValue" to w.copy(fractalValue = Double.NaN),
            "mainAuthorInactive" to w.copy(mainAuthorInactive = -0.5),
        )
        for ((name, weights) in changed) {
            val found = insights { it.copy(historyRisk = it.historyRisk.copy(weights = weights)) }.single()
            assertThat(found).startsWith("insights.historyRisk.weights.$name:")
        }
    }

    @Test
    fun `the limits of the history risk lie between 0 and 10 and refactor is above supervise`() {
        val invalid = listOf(3.0 to 3.0, 3.0 to 5.0, 3.0 to -1.0, 11.0 to 3.0, Double.NaN to 3.0)
        for ((refactor, supervise) in invalid) {
            val found = insights {
                it.copy(historyRisk = it.historyRisk.copy(refactorAbove = refactor, superviseAbove = supervise))
            }.single()
            assertThat(found).startsWith("insights.historyRisk: refactorAbove and superviseAbove")
        }
        assertThat(
            insights { it.copy(historyRisk = it.historyRisk.copy(refactorAbove = 10.0, superviseAbove = 0.0)) }
        ).isEmpty()
    }

    // ------------------------------------------------------------------ check

    private fun checks(change: (CheckSettings) -> CheckSettings) = errors(defaults.copy(check = change(defaults.check)))

    @Test
    fun `the smallest Truck Factor is at least 0`() {
        assertThat(checks { it.copy(minTruckFactor = -1) }.single()).startsWith("check.minTruckFactor:")
        assertThat(checks { it.copy(minTruckFactor = 0) }).isEmpty()
    }

    @Test
    fun `the shares of the check lie between 0 and 1`() {
        for (share in listOf(-0.1, 1.1, Double.NaN)) {
            val found = mapOf(
                "inactiveRatio.warn" to checks { it.copy(inactiveRatio = RatioLimits(share, null)) },
                "inactiveRatio.fail" to checks { it.copy(inactiveRatio = RatioLimits(null, share)) },
                "singleAuthorRatio.warn" to checks { it.copy(singleAuthorRatio = RatioWarning(share)) },
                "refactorRatio.warn" to checks { it.copy(refactorRatio = RatioLimits(share, null)) },
                "refactorRatio.fail" to checks { it.copy(refactorRatio = RatioLimits(null, share)) },
            )
            for ((key, errors) in found) assertThat(errors.single()).startsWith("check.$key:")
        }
        assertThat(checks { it.copy(singleAuthorRatio = RatioWarning(null)) }).isEmpty()
    }

    @Test
    fun `a share that warns is not above the one that fails`() {
        assertThat(checks { it.copy(inactiveRatio = RatioLimits(0.4, 0.3)) }.single())
            .startsWith("check.inactiveRatio: warn")
        assertThat(checks { it.copy(refactorRatio = RatioLimits(0.4, 0.3)) }.single())
            .startsWith("check.refactorRatio: warn")
        assertThat(checks { it.copy(inactiveRatio = RatioLimits(0.3, 0.3)) }).isEmpty()
    }

    // ------------------------------------------------------------------ anonymize

    @Test
    fun `the anonymize mode and the salt file are checked`() {
        assertThat(anonymize { it.copy(mode = "maybe") }.single()).startsWith("anonymize.mode:")
        assertThat(anonymize { it.copy(saltFile = " ") }.single()).startsWith("anonymize.saltFile:")
        assertThat(anonymize { it.copy(mode = "role-only") }).isEmpty()
    }

    @Test
    fun `several problems are all reported`() {
        val broken = defaults.copy(
            analysis = defaults.analysis.copy(branch = ""),
            filters = defaults.filters.copy(maxFilesPerCommit = 0),
            anonymize = defaults.anonymize.copy(mode = "x", saltFile = "")
        )
        assertThat(errors(broken)).hasSize(4)
    }

    // ------------------------------------------------------------------ links

    private fun links(commit: String? = null, vararg keys: IssueKeyLink) =
        SettingsLoader.validate(SettingsLoader.defaults().copy(links = LinkSettings(commit, keys.toList())))

    @Test
    fun `addresses with their placeholder are valid`() {
        assertThat(links()).isEmpty()
        assertThat(links("https://github.com/owner/repo/commit/{sha}")).isEmpty()
        assertThat(
            links(
                null,
                IssueKeyLink("^A-\\d+$", "http://tracker.example.org:8080/browse/{key}"),
                IssueKeyLink("#", "https://example.org/{number}?q={key}")
            )
        ).isEmpty()
    }

    @Test
    fun `an address of another scheme, without its placeholder or with a foreign one is an error`() {
        assertThat(links("javascript:alert('{sha}')").first()).startsWith("links.commit: must be an address")
        assertThat(links("ftp://example.org/{sha}").single()).startsWith("links.commit: must be an address")
        assertThat(links("https://example.org/\"{sha}").single()).startsWith("links.commit: must be an address")
        assertThat(links("https://{sha}").single()).startsWith("links.commit: must be an address")
        assertThat(links("https://example.org/").single()).startsWith("links.commit: must hold {sha}")
        assertThat(links("https://example.org/{sha}/{key}").single()).startsWith("links.commit: must hold {sha}")
        assertThat(links(null, IssueKeyLink("(", "https://example.org/{key}")).single())
            .startsWith("links.issueKeys[0].pattern:")
        assertThat(links(null, IssueKeyLink("A", "https://example.org/{sha}")).single())
            .startsWith("links.issueKeys[0].url: must hold {key} or {number}")
    }

    @Test
    fun `a query or a fragment right behind the host is an address`() {
        for (url in listOf("https://tracker.example.org?id={key}", "https://tracker.example.org#{key}")) {
            assertThat(links(null, IssueKeyLink("A", url))).describedAs(url).isEmpty()
        }
        assertThat(links("https://example.org{sha}").single()).startsWith("links.commit: must be an address")
    }

    @Test
    fun `a path that the system refuses is an error that names its key`() {
        val bad = "a\u0000b"
        val defaults = SettingsLoader.defaults()
        val types = defaults.insights.issueTypes.copy(file = bad)
        val settings = defaults.copy(
            insights = defaults.insights.copy(issueTypes = types),
            anonymize = defaults.anonymize.copy(saltFile = bad)
        )
        assertThat(SettingsLoader.validate(settings).map { it.substringBefore(':') })
            .containsExactly("insights.issueTypes.file", "anonymize.saltFile")
    }

    @Test
    fun `an empty entry of a list is named with its position`() {
        val yaml = "insights:\n  issueTypes:\n    bugTypes: [Bug, ' ']\n  conventionalCommits:\n    types: ['', fix]\n"
        val e = assertThrows<ConfigException> { SettingsLoader.load(yaml, "gitlens.yml") }
        assertThat(e.errors.map { it.substringBefore(':') })
            .containsExactly("insights.issueTypes.bugTypes[1]", "insights.conventionalCommits.types[0]")
    }
}

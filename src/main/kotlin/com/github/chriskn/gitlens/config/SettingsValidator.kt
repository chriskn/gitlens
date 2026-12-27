package com.github.chriskn.gitlens.config

import java.nio.file.InvalidPathException
import java.nio.file.Path
import java.util.regex.PatternSyntaxException

private const val SHOWN_PATTERN_LENGTH = 60
private const val MAX_RISK_SCORE = 10.0
private val ADDRESS = Regex("""https?://[^\s/?#"'<>{}]+([/?#][^\s"'<>]*)?""")
private val PLACEHOLDER = Regex("""\{[^}]*}""")

/** Collects the messages of the checks; each helper checks one kind of value and adds a message when it fails. */
internal class ErrorCollector {
    val errors = mutableListOf<String>()

    fun add(message: String) {
        errors += message
    }

    fun check(key: String, block: () -> Unit) {
        try {
            block()
        } catch (e: InvalidValueException) {
            add("$key: ${e.message}")
        }
    }

    fun duration(key: String, value: String) = check(key) { DurationParser.parseDuration(value) }

    fun patterns(key: String, values: List<String>) {
        values.forEachIndexed { i, p -> pattern("$key[$i]", p) }
    }

    fun notBlank(key: String, values: List<String>) {
        values.forEachIndexed { i, v -> if (v.isBlank()) add("$key[$i]: must not be empty.") }
    }

    fun pattern(key: String, value: String) {
        try {
            Regex(value)
        } catch (e: PatternSyntaxException) {
            add("$key: invalid regular expression '${value.take(SHOWN_PATTERN_LENGTH)}': ${e.description}")
        }
    }

    /** A path that the operating system refuses, for example one with a colon on Windows. */
    fun path(key: String, value: String) {
        if (value.isBlank()) return // reported by the check for an empty value
        try {
            Path.of(value)
        } catch (e: InvalidPathException) {
            add("$key: '${value.take(SHOWN_PATTERN_LENGTH)}' is not a valid path: ${e.reason}.")
        }
    }

    fun atLeast(key: String, value: Int, min: Int) {
        if (value < min) add("$key: must be at least $min, was $value.")
    }

    fun fraction(key: String, value: Double, lowerOpen: Boolean = false) {
        val ok = value.isFinite() && value <= 1.0 && (if (lowerOpen) value > 0.0 else value >= 0.0)
        if (!ok) {
            add("$key: must be ${if (lowerOpen) "greater than 0" else "at least 0"} and at most 1, was $value.")
        }
    }

    fun nonNegative(key: String, value: Double) {
        if (!value.isFinite() || value < 0.0) add("$key: must be a number of at least 0, was $value.")
    }
}

/** The semantic checks of [Settings], one function per section of the file. One message per problem. */
internal class SettingsValidator(private val s: Settings) {

    private val e = ErrorCollector()

    fun validate(): List<String> {
        analysis()
        filters()
        changeCoupling()
        insightLists()
        insightLimits()
        insightWeights()
        checkLimits(s.check, e)
        links()
        anonymize()
        return e.errors
    }

    private fun analysis() {
        val a = s.analysis
        if (a.branch.isBlank()) e.add("analysis.branch: must not be empty.")
        a.since?.let { v -> e.check("analysis.since") { DurationParser.parseSpec(v) } }
        a.until?.let { v -> e.check("analysis.until") { DurationParser.parseSpec(v) } }
        e.duration("analysis.activeAuthorPeriod", a.activeAuthorPeriod)
        a.readProcesses?.let { e.atLeast("analysis.readProcesses", it, 1) }
    }

    private fun filters() {
        val f = s.filters
        e.atLeast("filters.maxFilesPerCommit", f.maxFilesPerCommit, 1)
        e.patterns("filters.ignoreCommitMessages", f.ignoreCommitMessages)
        e.patterns("filters.bugfixPatterns", f.bugfixPatterns)
    }

    private fun changeCoupling() {
        val c = s.changeCoupling
        e.atLeast("changeCoupling.minSharedCommits", c.minSharedCommits, 1)
        e.fraction("changeCoupling.minCouplingDegree", c.minCouplingDegree)
        c.maxPairs?.let { e.atLeast("changeCoupling.maxPairs", it, 1) }
    }

    /** The insights that run, the patterns and the words that find them in a commit. */
    private fun insightLists() {
        val i = s.insights
        i.enabled.forEachIndexed { idx, name ->
            if (name !in KNOWN_INSIGHTS) {
                e.add("insights.enabled[$idx]: unknown insight '$name'. Known: ${KNOWN_INSIGHTS.joinToString(", ")}.")
            }
        }
        e.patterns("insights.issueKeyPatterns", i.issueKeyPatterns)
        e.patterns("insights.automationPatterns", i.automationPatterns)
        val t = i.issueTypes
        if (t.file?.isBlank() == true) e.add("insights.issueTypes.file: must not be empty; leave it out for no file.")
        t.file?.let { e.path("insights.issueTypes.file", it) }
        if (t.keyColumn.isBlank()) e.add("insights.issueTypes.keyColumn: must not be empty.")
        if (t.typeColumn.isBlank()) e.add("insights.issueTypes.typeColumn: must not be empty.")
        if (t.bugTypes.isEmpty()) e.add("insights.issueTypes.bugTypes: must name at least one type.")
        e.notBlank("insights.issueTypes.bugTypes", t.bugTypes)
        e.notBlank("insights.conventionalCommits.types", i.conventionalCommits.types)
    }

    /** The limits, shares and periods of the single insights. */
    private fun insightLimits() {
        val i = s.insights
        e.atLeast("insights.bigBang.maxFiles", i.bigBang.maxFiles, 1)
        e.atLeast("insights.bigBang.maxLines", i.bigBang.maxLines, 1)
        e.atLeast("insights.commitMessages.shortMessageLength", i.commitMessages.shortMessageLength, 0)
        e.fraction("insights.ownership.majorCutoff", i.ownership.majorCutoff, lowerOpen = true)
        e.fraction("insights.truckFactor.coverage", i.truckFactor.coverage, lowerOpen = true)
        e.duration("insights.mainAuthorInactivePeriod", i.mainAuthorInactivePeriod)
        e.duration("insights.stableMeanPeriod", i.stableMeanPeriod)
        e.duration("insights.churnSize.halfLife", i.churnSize.halfLife)
        e.check("insights.lateNightHours") { LateNightWindow.parse(i.lateNightHours) }
        e.atLeast("insights.repeatOffenders.minCommits", i.repeatOffenders.minCommits, 1)
        e.atLeast("insights.bugfixStorm.minFixes", i.bugfixStorm.minFixes, 1)
        e.duration("insights.bugfixStorm.window", i.bugfixStorm.window)
    }

    /** The weights of the two scores and the thresholds that turn the history risk into a class. */
    private fun insightWeights() {
        val i = s.insights
        e.fraction("insights.commitRisk.minIssueKeyShare", i.commitRisk.minIssueKeyShare)
        val cw = i.commitRisk.weights
        e.nonNegative("insights.commitRisk.weights.bigBang", cw.bigBang)
        e.nonNegative("insights.commitRisk.weights.lateNight", cw.lateNight)
        e.nonNegative("insights.commitRisk.weights.churnSizeTouch", cw.churnSizeTouch)
        e.nonNegative("insights.commitRisk.weights.noIssueKey", cw.noIssueKey)
        e.nonNegative("insights.commitRisk.weights.newToModule", cw.newToModule)
        val hw = i.historyRisk.weights
        e.nonNegative("insights.historyRisk.weights.relChurn", hw.relChurn)
        e.nonNegative("insights.historyRisk.weights.minorCount", hw.minorCount)
        e.nonNegative("insights.historyRisk.weights.invDoaAuthorCount", hw.invDoaAuthorCount)
        e.nonNegative("insights.historyRisk.weights.fractalValue", hw.fractalValue)
        e.nonNegative("insights.historyRisk.weights.mainAuthorInactive", hw.mainAuthorInactive)
        val h = i.historyRisk
        if (h.refactorAbove !in 0.0..MAX_RISK_SCORE || h.superviseAbove !in 0.0..MAX_RISK_SCORE ||
            h.refactorAbove <= h.superviseAbove
        ) {
            e.add(
                "insights.historyRisk: refactorAbove and superviseAbove must lie between 0 and 10 and " +
                    "refactorAbove must be larger (was ${h.refactorAbove} and ${h.superviseAbove})."
            )
        }
    }

    private fun links() {
        s.links.commit?.let { address("links.commit", it, "{sha}") }
        s.links.issueKeys.forEachIndexed { i, link ->
            e.pattern("links.issueKeys[$i].pattern", link.pattern)
            address("links.issueKeys[$i].url", link.url, "{key}", "{number}")
        }
    }

    /** An address is http or https with a host, and holds at least one of [placeholders] and no other. */
    private fun address(key: String, url: String, vararg placeholders: String) {
        if (!ADDRESS.matches(url)) {
            e.add(
                "$key: must be an address that starts with http:// or https://, was '${url.take(
                    SHOWN_PATTERN_LENGTH
                )}'."
            )
        }
        val used = PLACEHOLDER.findAll(url).map { it.value }.toSet()
        if (used.isEmpty() || !placeholders.toSet().containsAll(used)) {
            e.add("$key: must hold ${placeholders.joinToString(" or ")} and no other placeholder.")
        }
    }

    private fun anonymize() {
        if (s.anonymize.mode !in ANONYMIZE_MODES) {
            e.add("anonymize.mode: unknown mode '${s.anonymize.mode}'. Use ${ANONYMIZE_MODES.joinToString(", ")}.")
        }
        if (s.anonymize.saltFile.isBlank()) e.add("anonymize.saltFile: must not be empty.")
        e.path("anonymize.saltFile", s.anonymize.saltFile)
    }
}

private fun checkLimits(limits: CheckSettings, e: ErrorCollector) {
    e.atLeast("check.minTruckFactor", limits.minTruckFactor, 0)
    ratio("check.inactiveRatio", limits.inactiveRatio, e)
    limits.singleAuthorRatio.warn?.let { e.fraction("check.singleAuthorRatio.warn", it) }
    ratio("check.refactorRatio", limits.refactorRatio, e)
}

private fun ratio(key: String, limits: RatioLimits, e: ErrorCollector) {
    val (warn, fail) = limits
    warn?.let { e.fraction("$key.warn", it) }
    fail?.let { e.fraction("$key.fail", it) }
    if (warn != null && fail != null && warn > fail) e.add("$key: warn must not be above fail (was $warn and $fail).")
}

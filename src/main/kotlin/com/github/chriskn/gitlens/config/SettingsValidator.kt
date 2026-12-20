package com.github.chriskn.gitlens.config

import java.util.regex.PatternSyntaxException

private const val SHOWN_PATTERN_LENGTH = 60
private const val MAX_RISK_SCORE = 10.0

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
        values.forEachIndexed { i, p ->
            try {
                Regex(p)
            } catch (e: PatternSyntaxException) {
                add("$key[$i]: invalid regular expression '${p.take(SHOWN_PATTERN_LENGTH)}': ${e.description}")
            }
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
        anonymize()
        return e.errors
    }

    private fun analysis() {
        val a = s.analysis
        if (a.branch.isBlank()) e.add("analysis.branch: must not be empty.")
        a.since?.let { v -> e.check("analysis.since") { DurationParser.parseSpec(v) } }
        a.until?.let { v -> e.check("analysis.until") { DurationParser.parseSpec(v) } }
        (a.includePaths + a.excludePaths).forEach { p ->
            if (p.isBlank()) e.add("analysis.includePaths/excludePaths: a path pattern must not be empty.")
        }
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
        if (i.conventionalCommits.types.any { it.isBlank() }) {
            e.add("insights.conventionalCommits.types: a type must not be empty.")
        }
        i.featureTags.forEach { (tag, words) ->
            if (tag.isBlank()) e.add("insights.featureTags: a tag name must not be empty.")
            if (words.isEmpty() || words.any { it.isBlank() }) {
                e.add("insights.featureTags.$tag: needs at least one non-empty keyword.")
            }
        }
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
        val cw = i.commitRisk.weights
        e.nonNegative("insights.commitRisk.weights.bigBang", cw.bigBang)
        e.nonNegative("insights.commitRisk.weights.lateNight", cw.lateNight)
        e.nonNegative("insights.commitRisk.weights.churnSizeTouch", cw.churnSizeTouch)
        e.nonNegative("insights.commitRisk.weights.noIssueKey", cw.noIssueKey)
        e.nonNegative("insights.commitRisk.weights.newToModule", cw.newToModule)
        val hw = i.historyRisk.weights
        e.nonNegative("insights.historyRisk.weights.relChurn", hw.relChurn)
        e.nonNegative("insights.historyRisk.weights.minorCount", hw.minorCount)
        e.nonNegative("insights.historyRisk.weights.invTruckFactor", hw.invTruckFactor)
        e.nonNegative("insights.historyRisk.weights.fractalValue", hw.fractalValue)
        e.nonNegative("insights.historyRisk.weights.mainAuthorInactive", hw.mainAuthorInactive)
        val h = i.historyRisk
        if (h.refactorBelow !in 0.0..MAX_RISK_SCORE || h.superviseBelow !in 0.0..MAX_RISK_SCORE ||
            h.refactorBelow >= h.superviseBelow
        ) {
            e.add(
                "insights.historyRisk: refactorBelow and superviseBelow must lie between 0 and 10 and " +
                    "refactorBelow must be smaller (was ${h.refactorBelow} and ${h.superviseBelow})."
            )
        }
    }

    private fun anonymize() {
        if (s.anonymize.mode !in ANONYMIZE_MODES) {
            e.add("anonymize.mode: unknown mode '${s.anonymize.mode}'. Use ${ANONYMIZE_MODES.joinToString(", ")}.")
        }
        if (s.anonymize.saltFile.isBlank()) e.add("anonymize.saltFile: must not be empty.")
    }
}

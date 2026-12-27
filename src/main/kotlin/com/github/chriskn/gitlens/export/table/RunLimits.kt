package com.github.chriskn.gitlens.export.table

import com.github.chriskn.gitlens.model.Metric
import com.github.chriskn.gitlens.model.Summary
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The limits of a run that a reader needs to judge a value: the descriptions name none, so the report lists them
 * next to the summary, from the resolved configuration of the run. A limit appears only when an insight that shows its
 * value ran.
 */
object RunLimits {

    /** [insights] are those whose tables show the value; empty when every run shows it. */
    private class Limit(val metric: Metric, val insights: Set<String>, val template: String)

    private val LIMITS = listOf(
        Limit(
            Metric.ACTIVE_AUTHORS_RATIO,
            emptySet(),
            "An author is active after a commit within {analysis.activeAuthorPeriod} before the end of the " +
                "read period"
        ),
        Limit(
            Metric.SHARED_COMMITS,
            emptySet(),
            "Commits with more than {filters.maxFilesPerCommit} files are left out; a pair is listed from " +
                "{changeCoupling.minSharedCommits} shared commits and a coupling degree of " +
                "{changeCoupling.minCouplingDegree}"
        ),
        Limit(
            Metric.COUPLING_DEGREE,
            emptySet(),
            "Each table lists at most the {changeCoupling.maxPairs} pairs with the highest degree"
        ),
        Limit(Metric.STABLE, setOf("churn_size"), "A class is stable from a mean gap of {insights.stableMeanPeriod}"),
        Limit(Metric.CHURN_SIZE_SCORE, setOf("churn_size"), "Half-life of {insights.churnSize.halfLife}"),
        Limit(
            Metric.REPEAT_OFFENDER_RANK,
            setOf("repeat_offenders"),
            "Classes with at least {insights.repeatOffenders.minCommits} commits and one fix"
        ),
        Limit(
            Metric.STORM_COUNT,
            setOf("bugfix_storms"),
            "A storm is {insights.bugfixStorm.minFixes} fixes within {insights.bugfixStorm.window}"
        ),
        Limit(
            Metric.MAIN_AUTHOR_INACTIVE,
            setOf("ownership_doa", "history_risk_score"),
            "Inactive without a commit within {insights.mainAuthorInactivePeriod}"
        ),
        Limit(
            Metric.MINOR_CONTRIBUTORS_BLAME,
            setOf("ownership_doa", "history_risk_score"),
            "A minor contributor has less than {insights.ownership.majorCutoff} of the blamed lines"
        ),
        Limit(
            Metric.TRUCK_FACTOR,
            setOf("ownership_doa"),
            "Authors are removed until fewer than {insights.truckFactor.coverage} of the files have an author"
        ),
        Limit(
            Metric.HISTORY_RISK_CLASS,
            setOf("history_risk_score"),
            "REFACTOR above {insights.historyRisk.refactorAbove}, SUPERVISE above {insights.historyRisk.superviseAbove}"
        ),
        Limit(
            Metric.BIG_BANG,
            setOf("commit_risk", "commit_messages"),
            "More than {insights.bigBang.maxFiles} files or {insights.bigBang.maxLines} lines"
        ),
        Limit(
            Metric.NO_ISSUE_KEY,
            setOf("commit_risk"),
            "Counts only when at least {insights.commitRisk.minIssueKeyShare} of the commits have an issue key, of " +
                "their own or of their merge"
        ),
        Limit(
            Metric.LATE_NIGHT,
            setOf("commit_risk", "author_graphs"),
            "Hours {insights.lateNightHours} of the local time of the author"
        ),
        Limit(
            Metric.SHORT_MESSAGE,
            setOf("commit_messages"),
            "A subject shorter than {insights.commitMessages.shortMessageLength} characters"
        ),
    )

    private val PLACEHOLDER = Regex("""\{([A-Za-z.]+)}""")

    /** The label of a value and the limit that the run applied to it, for the values whose limit is set. */
    fun of(summary: Summary): List<Pair<String, String>> = LIMITS
        .filter { limit -> limit.insights.isEmpty() || limit.insights.any { it in summary.insightsRun } }
        .mapNotNull { limit -> fill(limit.template, summary.config)?.let { limit.metric.label to it } }

    private fun fill(template: String, config: JsonElement): String? {
        var missing = false
        val text = PLACEHOLDER.replace(template) { match ->
            val value = valueAt(config, match.groupValues[1])
            if (value == null) missing = true
            value.orEmpty()
        }
        return text.takeUnless { missing }
    }

    private fun valueAt(config: JsonElement, path: String): String? {
        var node: JsonElement = config
        for (part in path.split('.')) node = (node as? JsonObject)?.get(part) ?: return null
        return (node as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
    }
}

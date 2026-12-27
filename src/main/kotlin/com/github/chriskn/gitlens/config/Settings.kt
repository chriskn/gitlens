package com.github.chriskn.gitlens.config

import kotlinx.serialization.Serializable

/**
 * The configuration. Deliberately **without default values**: every value comes from the
 * bundled `default-gitlens.yml`, so no pattern, threshold or weight lives in code. A key missing
 * from the default file fails decoding, which the tests rely on.
 */
@Serializable
data class Settings(
    val analysis: AnalysisSettings,
    val filters: FilterSettings,
    val changeCoupling: ChangeCouplingSettings,
    val insights: InsightSettings,
    val check: CheckSettings,
    val links: LinkSettings,
    val anonymize: AnonymizeSettings,
) {
    /** The durations and the late-night window as typed values; not part of the file. */
    val typed: TypedSettings by lazy { TypedSettings(this) }
}

@Serializable
data class AnalysisSettings(
    val branch: String,
    val since: String?,
    val until: String?,
    val includePaths: List<String>,
    val excludePaths: List<String>,
    val activeAuthorPeriod: String,
    val readProcesses: Int?,
)

@Serializable
data class FilterSettings(
    val ignoreMergeCommits: Boolean,
    val maxFilesPerCommit: Int,
    val ignoreCommitMessages: List<String>,
    val bugfixPatterns: List<String>,
)

@Serializable
data class ChangeCouplingSettings(
    val minSharedCommits: Int,
    val minCouplingDegree: Double,
    val maxPairs: Int?,
)

@Serializable
data class InsightSettings(
    val enabled: List<String>,
    val issueKeyPatterns: List<String>,
    val automationPatterns: List<String>,
    val issueTypes: IssueTypeSettings,
    val conventionalCommits: ConventionalCommitSettings,
    val bigBang: BigBangSettings,
    val commitMessages: CommitMessageSettings,
    val ownership: OwnershipSettings,
    val truckFactor: TruckFactorSettings,
    val mainAuthorInactivePeriod: String,
    val stableMeanPeriod: String,
    val churnSize: ChurnSizeSettings,
    val lateNightHours: String,
    val repeatOffenders: RepeatOffenderSettings,
    val bugfixStorm: BugfixStormSettings,
    val commitRisk: CommitRiskSettings,
    val historyRisk: HistoryRiskSettings,
)

/** The CSV [file] with the types of the tickets, its two columns, and the types that make a commit a fix. */
@Serializable
data class IssueTypeSettings(
    val file: String?,
    val keyColumn: String,
    val typeColumn: String,
    val bugTypes: List<String>,
)

@Serializable data class ConventionalCommitSettings(val types: List<String>)

@Serializable data class BigBangSettings(val maxFiles: Int, val maxLines: Int)

@Serializable data class CommitMessageSettings(val shortMessageLength: Int)

@Serializable data class OwnershipSettings(val majorCutoff: Double)

@Serializable data class TruckFactorSettings(val coverage: Double)

@Serializable data class ChurnSizeSettings(val halfLife: String)

@Serializable data class RepeatOffenderSettings(val minCommits: Int)

@Serializable data class BugfixStormSettings(val minFixes: Int, val window: String)

/** A missing issue key is a flag only when at least the share [minIssueKeyShare] of the commits has a key. */
@Serializable
data class CommitRiskSettings(val minIssueKeyShare: Double, val weights: CommitRiskWeights)

@Serializable
data class CommitRiskWeights(
    val bigBang: Double,
    val lateNight: Double,
    val churnSizeTouch: Double,
    val noIssueKey: Double,
    val newToModule: Double,
)

@Serializable
data class HistoryRiskSettings(
    val weights: HistoryRiskWeights,
    val refactorAbove: Double,
    val superviseAbove: Double,
)

@Serializable
data class HistoryRiskWeights(
    val relChurn: Double,
    val minorCount: Double,
    val invDoaAuthorCount: Double,
    val fractalValue: Double,
    val mainAuthorInactive: Double,
)

/** The limits that `gitlens check` and the checks of the HTML report apply to the numbers of a run. */
@Serializable
data class CheckSettings(
    val minTruckFactor: Int,
    val inactiveRatio: RatioLimits,
    val singleAuthorRatio: RatioWarning,
    val refactorRatio: RatioLimits,
)

/** A share above [warn] is a warning, above [fail] a failure; null is no limit. */
@Serializable data class RatioLimits(val warn: Double?, val fail: Double?)

@Serializable data class RatioWarning(val warn: Double?)

/** The addresses that the report puts behind a commit and an issue key; nothing is taken from the repository. */
@Serializable
data class LinkSettings(val commit: String?, val issueKeys: List<IssueKeyLink>)

/** The address [url] of the keys that match [pattern]. */
@Serializable
data class IssueKeyLink(val pattern: String, val url: String)

@Serializable
data class AnonymizeSettings(
    val mode: String,
    val saltFile: String,
)

/** The names accepted in `insights.enabled`. */
val KNOWN_INSIGHTS: Set<String> = linkedSetOf(
    "churn_size", "ownership_doa", "repeat_offenders", "bugfix_storms", "commit_risk",
    "commit_messages", "features", "authors", "author_graphs", "history_risk_score",
)

val ANONYMIZE_MODES: Set<String> = linkedSetOf("pseudonymize", "role-only", "off")

/** Hours of the author's local time in which a commit counts as late night: `from` included, `to` excluded. */
data class LateNightWindow(val from: Int, val to: Int) {
    fun contains(hour: Int): Boolean = if (from < to) hour in from until to else hour >= from || hour < to

    companion object {
        private val SHAPE = Regex("""([0-9]{1,2})-([0-9]{1,2})""")

        fun parse(text: String): LateNightWindow {
            val m = SHAPE.matchEntire(text)
                ?: throw InvalidValueException(
                    "Invalid hour window '${text.take(SHOWN_TEXT_LENGTH)}'. Expected <from>-<to> in " +
                        "whole hours, for example 0-4 or 22-6."
                )
            val from = m.groupValues[1].toInt()
            val to = m.groupValues[2].toInt()
            requireUsable(text, from, to)
            return LateNightWindow(from, to)
        }

        private fun requireUsable(text: String, from: Int, to: Int) {
            if (from >= HOURS_PER_DAY || to > HOURS_PER_DAY || to < 1) {
                throw InvalidValueException(
                    "The hours in '$text' must be 0 to 23 for the start and 1 to 24 for the end."
                )
            }
            if (from == to || (from == 0 && to == HOURS_PER_DAY)) {
                throw InvalidValueException(
                    "The hour window '$text' is empty or covers the whole day; use different start and end hours."
                )
            }
        }
    }
}

private const val SHOWN_TEXT_LENGTH = 40
private const val HOURS_PER_DAY = 24

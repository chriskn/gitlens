package com.github.chriskn.gitlens.model

/** The limits of the check rules; their defaults are in the configuration. */
data class CheckThresholds(
    val minTruckFactor: Int,
    val inactive: ShareLimits,
    val singleAuthor: ShareLimits,
    val refactor: ShareLimits,
)

/** A share above [warn] is a warning, above [fail] a failure. Null is no limit; without both the rule is off. */
data class ShareLimits(val warn: Double?, val fail: Double?)

/** The rules that judge a report, in the order in which they are reported. */
enum class CheckRule(val id: String) {
    TRUCK_FACTOR("truck-factor-min"),
    INACTIVE_MAIN_AUTHOR("inactive-main-author-ratio"),
    SINGLE_AUTHOR_FILE("single-author-file-ratio"),
    HISTORY_RISK("history-risk-refactor-ratio"),
}

/** [SKIPPED]: the run lacks the insight that the rule needs. */
enum class CheckResult { PASSED, WARNING, FAILED, SKIPPED }

/**
 * What one rule found: the [value] it judged, null when there was nothing to judge, and the [limit] that decided, for a
 * rule that passed the first one it would have broken.
 */
data class CheckOutcome(val rule: CheckRule, val result: CheckResult, val value: Double?, val limit: Double)

/** What the rules read from the ownership of one file with a history. */
class OwnershipFlags(val mainAuthorInactive: Boolean, val singleAuthorFile: Boolean)

/** The input of the rules; null means that the run did not compute it. */
class CheckInput(
    val truckFactor: Int?,
    val ownership: List<OwnershipFlags>?,
    /** For every class whether its history risk class is REFACTOR. */
    val refactor: List<Boolean>?,
)

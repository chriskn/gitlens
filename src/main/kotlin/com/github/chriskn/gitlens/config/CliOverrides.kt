package com.github.chriskn.gitlens.config

/** The command line values that replace the configuration (PLAN-PRD §2.8). A null or empty value changes nothing. */
data class CliOverrides(
    val branch: String? = null,
    val since: String? = null,
    val until: String? = null,
    /** `--insights a,b` replaces the standard set; an empty list is `--insights none`. Null leaves it alone. */
    val insights: List<String>? = null,
    /** `--blame` adds `ownership_doa` and `history_risk_score` to the current set. */
    val blame: Boolean = false,
    val anonymize: String? = null,
    val anonSalt: String? = null,
    val bugfixPatterns: List<String> = emptyList(),
    val issueKeyPatterns: List<String> = emptyList(),
)

val BLAME_INSIGHTS: List<String> = listOf("ownership_doa", "history_risk_score")

fun Settings.withOverrides(o: CliOverrides): Settings {
    var enabled = o.insights ?: insights.enabled
    if (o.blame) enabled = enabled + BLAME_INSIGHTS.filter { it !in enabled }
    return copy(
        analysis = analysis.copy(
            branch = o.branch ?: analysis.branch,
            since = o.since?.let(DurationParser::canonical) ?: analysis.since,
            until = o.until?.let(DurationParser::canonical) ?: analysis.until,
        ),
        filters = filters.copy(bugfixPatterns = o.bugfixPatterns.ifEmpty { filters.bugfixPatterns }),
        insights = insights.copy(
            enabled = enabled,
            issueKeyPatterns = o.issueKeyPatterns.ifEmpty { insights.issueKeyPatterns },
        ),
        anonymize = anonymize.copy(mode = o.anonymize ?: anonymize.mode, saltFile = o.anonSalt ?: anonymize.saltFile),
    )
}

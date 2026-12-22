package com.github.chriskn.gitlens.model

/** A person as it appears in the history. [email] is null once the identity has been pseudonymized (PLAN-PRD §12). */
data class Identity(val name: String, val email: String?) {

    /**
     * What makes two identities one person: the lower-case e-mail address, or the lower-case name if there is none. The
     * pseudonyms follow it, and so does every table.
     */
    fun key(): String = (email?.takeIf { it.isNotBlank() } ?: name).trim().lowercase()
}

/**
 * What the patterns of `gitlens.yml` say about one commit message (PLAN-PRD §2.5). Derived before the raw text can be
 * dropped.
 */
data class MessageFeatures(
    /**
     * Matches `filters.ignoreCommitMessages`: the commit is dropped by the filter and counts neither as commit nor as
     * fix.
     */
    val ignored: Boolean,
    /** Matches `filters.bugfixPatterns`. Always false for an ignored commit. */
    val bugfix: Boolean,
    /** Ticket keys found by `insights.issueKeyPatterns`, upper case, in order of first appearance. */
    val issueKeys: List<String>,
    /** The Conventional Commit type (`fix`, `feat` …) if the subject has one that is configured, in lower case. */
    val conventionalType: String?,
    val coAuthors: List<Identity>,
    val subjectLength: Int,
    val hasBody: Boolean,
)

/**
 * One commit as read from Git, with the identities after `.mailmap` and, in an anonymized run, after pseudonymization.
 */
data class HistoryCommit(
    val sha: String,
    val author: Identity,
    /** The committer date (D25): it decides the period, the order of the walk, the ages and `window_end_date`. */
    val committed: GitTime,
    /** The author date and the author's UTC offset: the local time of day and the dates of the people. */
    val authored: GitTime,
    val isMerge: Boolean,
    /** The full message; null in an anonymized run, because free text cannot be cleaned reliably (§12.2, point 5). */
    val message: String?,
    val features: MessageFeatures,
    val changes: List<FileChange>,
    /** The keys of the merge that brought the commit in; empty when no merge with keys did (see `MergeGroups`). */
    val mergeKeys: List<String> = emptyList(),
) {
    /** The keys of the feature the commit belongs to: its own keys, or without them the keys of its merge. */
    val featureKeys: List<String> get() = features.issueKeys.ifEmpty { mergeKeys }
}

/**
 * One line of `gitlens_anon_mapping.csv`: the pseudonym and the person behind it. Written only with `--write-mapping`.
 */
data class MappingRow(val pseudonym: String, val name: String, val email: String)

package com.github.chriskn.gitlens.model

/** A person as it appears in the history. [email] is null once the identity has been pseudonymized. */
data class Identity(val name: String, val email: String?) {

    /**
     * What makes two identities one person: the lower-case e-mail address, or the lower-case name if there is none. The
     * pseudonyms follow it, and so does every table.
     */
    fun key(): String = (email?.takeIf { it.isNotBlank() } ?: name).trim().lowercase()
}

/**
 * What the patterns of `gitlens.yml` say about one commit message. Derived before the raw text can be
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

/** What a key of `insights.issueKeyPatterns` stands for. [UNKNOWN]: a number that can be an issue or a pull request. */
enum class IssueKeyKind { PULL_REQUEST, TICKET, UNKNOWN }

/** Where a commit has a key from: its own message or the merge that brought it in. */
enum class KeySource { MESSAGE, MERGE }

/** A key of a commit. */
data class CommitKey(val key: String, val kind: IssueKeyKind, val source: KeySource)

/** Why a commit is a fix: its ticket is a bug, or no ticket has a known type and the message matches a pattern. */
enum class FixSource { TICKET, MESSAGE }

/**
 * One commit as read from Git, with the identities after `.mailmap` and, in an anonymized run, after pseudonymization.
 */
data class HistoryCommit(
    val sha: String,
    val author: Identity,
    /** The committer date: it decides the period, the order of the walk, the ages and `window_end_date`. */
    val committed: GitTime,
    /** The author date and the author's UTC offset: the local time of day and the dates of the people. */
    val authored: GitTime,
    val isMerge: Boolean,
    /** The full message; null in an anonymized run, because free text cannot be cleaned reliably. */
    val message: String?,
    val features: MessageFeatures,
    val changes: List<FileChange>,
    /** The keys of the merge that brought the commit in; empty when no merge with keys did (see `MergeGroups`). */
    val mergeKeys: List<String> = emptyList(),
    /** Those of its own keys and of [mergeKeys] that are numbers of pull requests. */
    val pullRequests: Set<String> = emptySet(),
    /**
     * A pull request landed it, by its own message or by the merge that brought it in; other than [pullRequests] this
     * does not depend on the patterns of the issue keys.
     */
    val fromPullRequest: Boolean = false,
    /** The author is a bot; recognised by name and address before a pseudonym replaces them. */
    val automated: Boolean = false,
    /** The type of its ticket from the file of issue types; null without a file or without a known ticket. */
    val issueType: String? = null,
    /** Why the commit is a fix, null when it is none. Until the types are known the message decides. */
    val fixSource: FixSource? = if (features.bugfix) FixSource.MESSAGE else null,
)

/**
 * One line of `gitlens_anon_mapping.csv`: the pseudonym and the person behind it. Written only with `--write-mapping`.
 */
data class MappingRow(val pseudonym: String, val name: String, val email: String)

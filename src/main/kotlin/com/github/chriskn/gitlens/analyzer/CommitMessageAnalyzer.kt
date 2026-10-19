package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.AuthorId
import com.github.chriskn.gitlens.model.Commit
import com.github.chriskn.gitlens.model.RepositorySnapshot

// ──────── DTOs ────────

data class ConventionalCommit(
    val type: String,
    val scope: String?,
    val isBreaking: Boolean,
    val description: String,
)

data class CommitInsights(
    val sha: String,
    val conventionalCommit: ConventionalCommit?,
    val issueKeys: List<String>,
    val isBigBang: Boolean,
    val hygieneFlags: List<String>,  // "too-short", "wip", "no-message", "dot-only"
    val hasCoAuthors: Boolean,
)

data class CommitMessageResult(
    val commitInsights: Map<String, CommitInsights>,     // sha → insights
    val typeDistribution: Map<String, Int>,              // type → count
    val issueKeyDensity: Double,                         // ratio of commits with ≥1 key
    val bigBangCount: Int,
    val breakingChangeCount: Int,
    val hygieneScore: Double,                            // [0,1] ratio with no flags
    val coAuthoredCommitCount: Int,
    val pairProgrammingPairs: Map<Pair<AuthorId, AuthorId>, Int>,
) : AnalysisResult

// ──────── Analyzer ────────

class CommitMessageAnalyzer : Analyzer<CommitMessageResult> {

    // Conventional Commits regex: type(scope)!: description
    private val ccRegex = Regex(
        """^(?<type>[a-z]+)(?:\((?<scope>[^)]+)\))?(?<breaking>!)?:\s*(?<desc>.+)""",
        RegexOption.IGNORE_CASE
    )

    private val wipRegex = Regex("""^(wip|tmp|temp|fixup|squash|\.{1,3})\b""", RegexOption.IGNORE_CASE)

    override fun analyze(snapshot: RepositorySnapshot, config: GitlensConfig): CommitMessageResult {
        val issuePatterns = config.issueKeyPatterns.map { Regex(it) }
        val bigBangFilesThreshold = config.thresholds.bigBangFiles
        val bigBangLinesThreshold = config.thresholds.bigBangLines
        val shortMsgThreshold = config.thresholds.shortMessage
        val ccTypes = config.conventionalCommits.types.toSet()

        val insights = mutableMapOf<String, CommitInsights>()
        val typeCount = mutableMapOf<String, Int>()
        val pairCount = mutableMapOf<Pair<AuthorId, AuthorId>, Int>()
        var commitsWithIssueKey = 0
        var bigBangCount = 0
        var breakingCount = 0
        var cleanCount = 0
        var coAuthoredCount = 0

        for (commit in snapshot.commits) {
            val subject = commit.message.lines().firstOrNull()?.trim() ?: ""
            val cc = parseConventionalCommit(subject, ccTypes)
            val issueKeys = extractIssueKeys(commit.message, issuePatterns)
            val isBigBang = commit.changes.size > bigBangFilesThreshold ||
                commit.changes.sumOf { it.linesAdded + it.linesDeleted } > bigBangLinesThreshold

            val flags = mutableListOf<String>()
            if (subject.isEmpty()) flags += "no-message"
            else if (subject.length < shortMsgThreshold) flags += "too-short"
            if (wipRegex.containsMatchIn(subject)) flags += "wip"
            if (subject.matches(Regex("""^\.*${'$'}"""))) flags += "dot-only"

            if (cc != null) typeCount[cc.type] = (typeCount[cc.type] ?: 0) + 1
            if (issueKeys.isNotEmpty()) commitsWithIssueKey++
            if (isBigBang) bigBangCount++
            if (cc?.isBreaking == true) breakingCount++
            if (flags.isEmpty()) cleanCount++
            if (commit.coAuthors.isNotEmpty()) {
                coAuthoredCount++
                for (coAuthor in commit.coAuthors) {
                    val coId = AuthorId(coAuthor.email.lowercase().ifEmpty { coAuthor.name.lowercase() })
                    val pair = if (commit.authorId.canonical < coId.canonical)
                        Pair(commit.authorId, coId) else Pair(coId, commit.authorId)
                    pairCount[pair] = (pairCount[pair] ?: 0) + 1
                }
            }

            insights[commit.sha] = CommitInsights(
                sha = commit.sha,
                conventionalCommit = cc,
                issueKeys = issueKeys,
                isBigBang = isBigBang,
                hygieneFlags = flags,
                hasCoAuthors = commit.coAuthors.isNotEmpty(),
            )
        }

        val total = snapshot.commits.size.coerceAtLeast(1)
        return CommitMessageResult(
            commitInsights = insights,
            typeDistribution = typeCount,
            issueKeyDensity = commitsWithIssueKey.toDouble() / total,
            bigBangCount = bigBangCount,
            breakingChangeCount = breakingCount,
            hygieneScore = cleanCount.toDouble() / total,
            coAuthoredCommitCount = coAuthoredCount,
            pairProgrammingPairs = pairCount,
        )
    }

    private fun parseConventionalCommit(subject: String, allowedTypes: Set<String>): ConventionalCommit? {
        val match = ccRegex.matchEntire(subject) ?: return null
        val type = match.groups["type"]?.value?.lowercase() ?: return null
        if (type !in allowedTypes) return null
        val scope = match.groups["scope"]?.value
        val breaking = match.groups["breaking"]?.value == "!" ||
            subject.contains("BREAKING CHANGE:", ignoreCase = true)
        val desc = match.groups["desc"]?.value ?: ""
        return ConventionalCommit(type, scope, breaking, desc)
    }

    private fun extractIssueKeys(message: String, patterns: List<Regex>): List<String> =
        patterns.flatMap { it.findAll(message).map { m -> m.value } }.distinct()
}

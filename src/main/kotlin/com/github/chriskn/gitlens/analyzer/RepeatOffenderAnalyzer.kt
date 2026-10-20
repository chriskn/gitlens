package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.RepositorySnapshot

// ──────── DTOs ────────

data class RepeatOffender(
    val path: String,
    val fixCommits: Int,
    val totalCommits: Int,
    val fixRatio: Double,
)

data class RepeatOffenderResult(
    val offenders: List<RepeatOffender>,   // sorted desc by fixCommits
) : AnalysisResult

// ──────── Analyzer ────────

class RepeatOffenderAnalyzer {

    private val fixRegex = Regex("""^fix(\(.+?\))?[!:]""", RegexOption.IGNORE_CASE)
    private val fixKeyword = Regex("""\b(fix|bug|hotfix|patch)\b""", RegexOption.IGNORE_CASE)

    fun analyze(
        snapshot: RepositorySnapshot,
        commitMessages: CommitMessageResult,
        config: GitlensConfig,
    ): RepeatOffenderResult {
        // Identify "fix" commits: conventional fix: type OR subject contains fix keyword
        val fixShas = snapshot.commits
            .filter { commit ->
                val subject = commit.message.lines().firstOrNull()?.trim() ?: ""
                val ci = commitMessages.commitInsights[commit.sha]
                ci?.conventionalCommit?.type == "fix" ||
                    fixRegex.containsMatchIn(subject) ||
                    fixKeyword.containsMatchIn(subject)
            }
            .map { it.sha }
            .toSet()

        // Count per file
        val fixCountByFile = mutableMapOf<String, Int>()
        val totalCountByFile = mutableMapOf<String, Int>()

        for (commit in snapshot.commits) {
            val isFix = commit.sha in fixShas
            for (change in commit.changes) {
                totalCountByFile[change.path] = (totalCountByFile[change.path] ?: 0) + 1
                if (isFix) fixCountByFile[change.path] = (fixCountByFile[change.path] ?: 0) + 1
            }
        }

        val minTotalCommits = 3
        val offenders = totalCountByFile.entries
            .filter { (_, total) -> total >= minTotalCommits }
            .mapNotNull { (path, total) ->
                val fixes = fixCountByFile[path] ?: 0
                if (fixes == 0) null
                else RepeatOffender(
                    path = path,
                    fixCommits = fixes,
                    totalCommits = total,
                    fixRatio = fixes.toDouble() / total,
                )
            }
            .sortedByDescending { it.fixCommits }

        return RepeatOffenderResult(offenders)
    }
}

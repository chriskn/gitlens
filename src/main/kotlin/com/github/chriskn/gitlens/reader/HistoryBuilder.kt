package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MainBranch
import java.nio.file.Path

/**
 * `Message features → Mailmap` of the pipeline: turns what `git log` returned into the history
 * model. The author is already mapped by `git log` (`%aN`, `%aE`); the co-authors of the trailers are mapped here with
 * `git check-mailmap`, so both kinds of identity follow the same `.mailmap` rules. The raw text is still present at
 * this point; the pseudonymizer removes it afterwards.
 */
class HistoryBuilder(private val repo: Path, settings: Settings) {

    private val automation = settings.insights.automationPatterns.map { Regex(it) }

    private val extractor = MessageFeatureExtractor(settings)

    /** How the commits of the read period came onto the main branch. */
    fun mainBranch(raw: RawHistory): MainBranch {
        val merges = raw.merges.count { it.sha in raw.mainline }
        val squashes = raw.commits.count { !it.isMerge && it.sha in raw.mainline && extractor.isSquash(it.message) }
        return MainBranch(raw.mainline.size, merges, squashes)
    }

    /** Marks the commits of every person of whom one name or address matches: a person is a bot or none. */
    private fun withAutomation(commits: List<HistoryCommit>, raw: List<RawCommit>): List<HistoryCommit> {
        val bots = raw.map { Identity(it.authorName, it.authorEmail) }.toSet()
            .filter { id -> automation.any { it.containsMatchIn(id.name) || it.containsMatchIn(id.email.orEmpty()) } }
            .map { it.key() }.toSet()
        return if (bots.isEmpty()) commits else commits.map { it.copy(automated = it.author.key() in bots) }
    }

    /**
     * The commits that the merge of a pull request brought in, whatever `insights.issueKeyPatterns` finds in its
     * message. [byKey] is the answer already when the patterns find the numbers of all pull requests.
     */
    private fun mergedByPullRequest(
        structure: MergeStructure,
        merges: List<MergeKeys>,
        byKey: Map<String, List<String>>
    ): Set<String> {
        val numbers = structure.merges.associate { it.sha to extractor.pullRequestIn(it.message) }
        val merged = numbers.values.filterNotNull().toSet()
        val found = merges.all { merge -> numbers[merge.sha].let { it == null || it in merge.keys } }
        val brought = if (found) {
            byKey
        } else {
            val all = merges.map { MergeKeys(it.sha, it.keys + listOfNotNull(numbers[it.sha])) }
            MergeGroups.keysByCommit(structure.tip, structure.parents, all)
        }
        return brought.filterValues { keys -> keys.any { it in merged } }.keys
    }

    /**
     * [structure] says which merges brought which commits in (see [MergeGroups]); the keys of a merge come from its
     * message, whatever `filters.ignoreCommitMessages` says about it. Without [onePerPerson] every commit keeps the
     * name and address it came with.
     */
    fun build(
        raw: List<RawCommit>,
        structure: MergeStructure = MergeStructure.NONE,
        onePerPerson: Boolean = true
    ): List<HistoryCommit> {
        val merges = structure.merges.map { MergeKeys(it.sha, extractor.keysIn(it.message)) }
        val mergeKeys = MergeGroups.keysByCommit(structure.tip, structure.parents, merges)
        // a number is a pull request wherever it stands, once a commit or a merge of the read period landed it
        val pullRequests = (raw.map { it.message } + structure.merges.map { it.message })
            .flatMap { extractor.pullRequestKeysIn(it) }.toSet()
        val byPullRequest = mergedByPullRequest(structure, merges, mergeKeys)
        val withFeatures = raw.map { it to extractor.extract(it.message) }
        val coAuthors = withFeatures.flatMap { it.second.coAuthors }.distinct()
        val mapped = if (coAuthors.isEmpty()) emptyMap() else GitCli.checkMailmap(repo, coAuthors)
        val commits = withFeatures.map { (c, f) ->
            HistoryCommit(
                sha = c.sha,
                author = Identity(c.authorName, c.authorEmail),
                committed = c.committed,
                authored = c.authored,
                isMerge = c.isMerge,
                message = c.message,
                features = f.copy(coAuthors = f.coAuthors.map { mapped[it] ?: it }.distinct()),
                changes = c.changes,
                mergeKeys = mergeKeys[c.sha].orEmpty(),
                pullRequests = (f.issueKeys + mergeKeys[c.sha].orEmpty()).filter { it in pullRequests }.toSet(),
                fromPullRequest = extractor.pullRequestIn(c.message) != null || c.sha in byPullRequest,
            )
        }
        return withAutomation(if (onePerPerson) PersonKeys.unify(commits) else commits, raw)
    }
}

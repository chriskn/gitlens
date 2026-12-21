package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.Identity
import java.nio.file.Path

/**
 * `Message features → Mailmap` of the pipeline (PLAN-PRD §2.4, D28): turns what `git log` returned into the history
 * model. The author is already mapped by `git log` (`%aN`, `%aE`); the co-authors of the trailers are mapped here with
 * `git check-mailmap`, so both kinds of identity follow the same `.mailmap` rules. The raw text is still present at
 * this point; the pseudonymizer removes it afterwards.
 */
class HistoryBuilder(private val repo: Path, settings: Settings) {

    private val extractor = MessageFeatureExtractor(settings)

    fun build(raw: List<RawCommit>): List<HistoryCommit> {
        val withFeatures = raw.map { it to extractor.extract(it.message) }
        val coAuthors = withFeatures.flatMap { it.second.coAuthors }.distinct()
        val mapped = if (coAuthors.isEmpty()) emptyMap() else GitCli.checkMailmap(repo, coAuthors)
        return PersonKeys.unify(
            withFeatures.map { (c, f) ->
                HistoryCommit(
                    sha = c.sha,
                    author = Identity(c.authorName, c.authorEmail),
                    committed = c.committed,
                    authored = c.authored,
                    isMerge = c.isMerge,
                    message = c.message,
                    features = f.copy(coAuthors = f.coAuthors.map { mapped[it] ?: it }.distinct()),
                    changes = c.changes,
                )
            }
        )
    }
}

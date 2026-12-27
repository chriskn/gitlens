package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.Identity
import com.github.chriskn.gitlens.model.MessageFeatures

/**
 * Applies the configured patterns to a commit message. There is no keyword, ticket scheme or type in
 * this class: everything comes from [Settings]. Patterns are Java regular expressions used with `find()` on the whole
 * message (subject and body).
 */
class MessageFeatureExtractor(settings: Settings) {

    private val ignore = settings.filters.ignoreCommitMessages.map { Regex(it) }
    private val bugfix = settings.filters.bugfixPatterns.map { Regex(it) }
    private val issueKeys = settings.insights.issueKeyPatterns.map { Regex(it) }
    private val types = settings.insights.conventionalCommits.types.map { it.lowercase() }.toSet()

    fun extract(message: String): MessageFeatures {
        val ignored = ignore.any { it.containsMatchIn(message) }
        val lines = message.lines()
        val subject = lines.firstOrNull()?.trim().orEmpty()
        return MessageFeatures(
            ignored = ignored,
            bugfix = !ignored && bugfix.any { it.containsMatchIn(message) },
            issueKeys = keysIn(message),
            conventionalType = conventionalTypeOf(subject),
            coAuthors = coAuthorsOf(lines),
            subjectLength = subject.length,
            hasBody = lines.drop(1).any { it.isNotBlank() },
        )
    }

    /** The ticket keys of [message], upper case, in order of first appearance. */
    fun keysIn(message: String): List<String> {
        val found = LinkedHashSet<String>()
        for (pattern in issueKeys) {
            for (m in pattern.findAll(message)) {
                // A capture group names the key (a pattern with a group around PROJ-1 gives PROJ-1); without one the
                // whole match is the key.
                val raw = if (m.groups.size > 1) m.groups[1]?.value ?: m.value else m.value
                found += raw.uppercase()
            }
        }
        return found.toList()
    }

    /**
     * The number of the pull request that [message] is the commit of: `(#12)` at the end of the subject, as a squash
     * merge writes it, or `Merge pull request #12`. Another `#12` can be an issue as well.
     */
    fun pullRequestIn(message: String): String? {
        val subject = message.lineSequence().firstOrNull()?.trim().orEmpty()
        return (SQUASHED.find(subject) ?: MERGED.find(subject))?.let { "#${it.groupValues[1]}" }
    }

    /** Whether [message] is that of a squash merge: `(#12)` closes the subject. */
    fun isSquash(message: String): Boolean = SQUASHED.containsMatchIn(message.lineSequence().first().trim())

    private fun conventionalTypeOf(subject: String): String? {
        val m = CONVENTIONAL.find(subject) ?: return null
        val type = m.groupValues[1].lowercase()
        return type.takeIf { it in types }
    }

    private fun coAuthorsOf(lines: List<String>): List<Identity> {
        val found = LinkedHashSet<Identity>()
        for (line in lines) {
            val m = CO_AUTHOR.matchEntire(line.trim()) ?: continue
            found += Identity(m.groupValues[1].trim(), m.groupValues[2].trim())
        }
        return found.toList()
    }

    private companion object {
        val CONVENTIONAL = Regex("""^([A-Za-z]+)(\([^)]*\))?!?:\s""")
        val SQUASHED = Regex("""\(#(\d+)\)$""")
        val MERGED = Regex("""^Merge pull request #(\d+)""")
        val CO_AUTHOR = Regex("""(?i)co-authored-by:\s*(.+?)\s*<([^>]*)>""")
    }
}

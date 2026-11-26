package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.model.Identity
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MessageFeatureExtractorTest {

    private fun features(message: String, yaml: String? = null) =
        MessageFeatureExtractor(SettingsLoader.load(yaml, "gitlens.yml")).extract(message)

    // ------------------------------------------------------------------ bug fixes

    @Test
    fun `the default patterns find fix, bug and hotfix`() {
        assertTrue(features("fix: handle null").bugfix)
        assertTrue(features("Fixes the parser").bugfix)
        assertTrue(features("Hotfix for release").bugfix)
        assertTrue(features("Resolve bug in export").bugfix)
        assertTrue(features("Update\n\nThis fixed the crash").bugfix)
    }

    @Test
    fun `a message without a pattern is not a bug fix`() {
        assertFalse(features("feat: add export").bugfix)
        assertFalse(features("Prefix handling").bugfix)
        assertFalse(features("debug logging").bugfix)
    }

    @Test
    fun `an empty pattern list means no commit is a bug fix`() {
        assertFalse(features("fix: crash", "filters:\n  bugfixPatterns: []\n").bugfix)
    }

    @Test
    fun `a project pattern replaces the defaults`() {
        val yaml = "filters:\n  bugfixPatterns:\n    - 'JIRA-\\d+ \\[defect\\]'\n"
        assertTrue(features("JIRA-12 [defect] wrong total", yaml).bugfix)
        assertFalse(features("fix: crash", yaml).bugfix)
    }

    @Test
    fun `the match is case sensitive unless the pattern says otherwise`() {
        val yaml = "filters:\n  bugfixPatterns:\n    - 'Defect'\n"
        assertTrue(features("Defect in parser", yaml).bugfix)
        assertFalse(features("defect in parser", yaml).bugfix)
    }

    // ------------------------------------------------------------------ ignored commits

    @Test
    fun `release commits and pull request merges are ignored by default`() {
        assertTrue(features("[maven-release-plugin] prepare release 1.0").ignored)
        assertTrue(features("Merge pull request #12 from org/branch").ignored)
        assertFalse(features("fix: crash").ignored)
    }

    @Test
    fun `an ignored commit is never a bug fix`() {
        val f = features("Merge pull request #12 from org/fix-crash")
        assertTrue(f.ignored)
        assertFalse(f.bugfix)
    }

    // ------------------------------------------------------------------ ticket keys

    @Test
    fun `ticket keys are found, upper cased and listed once in order of appearance`() {
        assertEquals(listOf("PROJ-12", "PROJ-7"), features("PROJ-12: add PROJ-7 and proj-12 again", "insights:\n  issueKeyPatterns:\n    - '(?i)[a-z]+-\\d+'\n").issueKeys)
    }

    @Test
    fun `the default patterns find jira style keys, numbers and GH keys`() {
        assertEquals(listOf("ABC-123"), features("ABC-123 something").issueKeys)
        assertEquals(listOf("#45"), features("Closes #45").issueKeys)
        assertEquals(listOf("GH-9"), features("see GH-9").issueKeys)
    }

    @Test
    fun `a capture group names the key`() {
        val yaml = "insights:\n  issueKeyPatterns:\n    - '\\[(PROJ-\\d+)\\]'\n"
        assertEquals(listOf("PROJ-123"), features("[PROJ-123] add export", yaml).issueKeys)
    }

    @Test
    fun `several keys in one message are all reported`() {
        assertEquals(listOf("AB-1", "CD-2"), features("AB-1 and CD-2").issueKeys)
    }

    @Test
    fun `no key means an empty list`() {
        assertTrue(features("plain message").issueKeys.isEmpty())
    }

    @Test
    fun `an empty key pattern list finds no feature`() {
        assertTrue(features("PROJ-1 add", "insights:\n  issueKeyPatterns: []\n").issueKeys.isEmpty())
    }

    // ------------------------------------------------------------------ conventional commits

    @Test
    fun `the type of a conventional commit subject is found`() {
        assertEquals("feat", features("feat: add export").conventionalType)
        assertEquals("fix", features("fix(parser): handle null").conventionalType)
        assertEquals("refactor", features("Refactor!: rename api").conventionalType)
    }

    @Test
    fun `a type that is not configured or a free text subject has no type`() {
        assertNull(features("wip: stuff").conventionalType)
        assertNull(features("Add export").conventionalType)
        assertNull(features("feat add export").conventionalType)
    }

    @Test
    fun `the configured types decide`() {
        val yaml = "insights:\n  conventionalCommits:\n    types: [wip]\n"
        assertEquals("wip", features("wip: stuff", yaml).conventionalType)
        assertNull(features("feat: x", yaml).conventionalType)
    }

    // ------------------------------------------------------------------ co authors and shape

    @Test
    fun `co authors are read from trailers, once each`() {
        val msg = "feat: x\n\nCo-authored-by: Ann Example <ann@example.test>\nco-authored-by: Bob <bob@example.test>\nCo-authored-by: Ann Example <ann@example.test>\n"
        assertEquals(listOf(Identity("Ann Example", "ann@example.test"), Identity("Bob", "bob@example.test")), features(msg).coAuthors)
    }

    @Test
    fun `subject length and body are reported`() {
        val f = features("feat: x\n\nA body line.\n")
        assertEquals(7, f.subjectLength)
        assertTrue(f.hasBody)
        assertFalse(features("feat: x\n").hasBody)
        assertFalse(features("feat: x\n\n\n").hasBody)
    }

    @Test
    fun `an empty message does not fail`() {
        val f = features("")
        assertFalse(f.bugfix)
        assertEquals(0, f.subjectLength)
        assertTrue(f.issueKeys.isEmpty())
    }

    @Test
    fun `a configuration without any pattern gives a neutral extractor`() {
        val yaml = "filters:\n  bugfixPatterns: []\n  ignoreCommitMessages: []\ninsights:\n  issueKeyPatterns: []\n"
        val f = features("fix: bug PROJ-1 Merge pull request", yaml)
        assertFalse(f.bugfix)
        assertFalse(f.ignored)
        assertTrue(f.issueKeys.isEmpty())
    }
}

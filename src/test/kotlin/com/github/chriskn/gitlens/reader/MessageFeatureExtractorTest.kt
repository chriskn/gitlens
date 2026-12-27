package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.model.Identity
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class MessageFeatureExtractorTest {

    private fun features(message: String, yaml: String? = null) =
        MessageFeatureExtractor(SettingsLoader.load(yaml, "gitlens.yml")).extract(message)

    // ------------------------------------------------------------------ bug fixes

    @Test
    fun `the default patterns find fix, bug and hotfix`() {
        assertThat(features("fix: handle null").bugfix).isTrue()
        assertThat(features("Fixes the parser").bugfix).isTrue()
        assertThat(features("Hotfix for release").bugfix).isTrue()
        assertThat(features("Resolve bug in export").bugfix).isTrue()
        assertThat(features("Update\n\nThis fixed the crash").bugfix).isTrue()
    }

    @Test
    fun `a message without a pattern is not a bug fix`() {
        assertThat(features("feat: add export").bugfix).isFalse()
        assertThat(features("Prefix handling").bugfix).isFalse()
        assertThat(features("debug logging").bugfix).isFalse()
    }

    @Test
    fun `an empty pattern list means no commit is a bug fix`() {
        assertThat(features("fix: crash", "filters:\n  bugfixPatterns: []\n").bugfix).isFalse()
    }

    @Test
    fun `a project pattern replaces the defaults`() {
        val yaml = "filters:\n  bugfixPatterns:\n    - 'JIRA-\\d+ \\[defect\\]'\n"
        assertThat(features("JIRA-12 [defect] wrong total", yaml).bugfix).isTrue()
        assertThat(features("fix: crash", yaml).bugfix).isFalse()
    }

    @Test
    fun `the match is case sensitive unless the pattern says otherwise`() {
        val yaml = "filters:\n  bugfixPatterns:\n    - 'Defect'\n"
        assertThat(features("Defect in parser", yaml).bugfix).isTrue()
        assertThat(features("defect in parser", yaml).bugfix).isFalse()
    }

    // ------------------------------------------------------------------ ignored commits

    @Test
    fun `only release commits are ignored by default`() {
        assertThat(features("[maven-release-plugin] prepare release 1.0").ignored).isTrue()
        assertThat(features("fix: crash").ignored).isFalse()
    }

    @Test
    fun `a squash commit with the title of a merge is not ignored by default`() {
        val f = features("Merge pull request #12 from org/fix-crash")
        assertThat(f.ignored).isFalse()
        assertThat(f.bugfix).isTrue()
        assertThat(f.issueKeys).containsExactly("#12")
    }

    @Test
    fun `an ignored commit is never a bug fix`() {
        val f = features("[maven-release-plugin] fix the release")
        assertThat(f.ignored).isTrue()
        assertThat(f.bugfix).isFalse()
    }

    // ------------------------------------------------------------------ ticket keys

    @Test
    fun `ticket keys are found, upper cased and listed once in order of appearance`() {
        assertThat(
            features(
                "PROJ-12: add PROJ-7 and proj-12 again",
                "insights:\n  issueKeyPatterns:\n    - '(?i)[a-z]+-\\d+'\n"
            ).issueKeys
        ).isEqualTo(listOf("PROJ-12", "PROJ-7"))
    }

    @Test
    fun `the default patterns find jira style keys, numbers and GH keys`() {
        assertThat(features("ABC-123 something").issueKeys).isEqualTo(listOf("ABC-123"))
        assertThat(features("Closes #45").issueKeys).isEqualTo(listOf("#45"))
        assertThat(features("see GH-9").issueKeys).isEqualTo(listOf("GH-9"))
    }

    @Test
    fun `a capture group names the key`() {
        val yaml = "insights:\n  issueKeyPatterns:\n    - '\\[(PROJ-\\d+)\\]'\n"
        assertThat(features("[PROJ-123] add export", yaml).issueKeys).isEqualTo(listOf("PROJ-123"))
    }

    @Test
    fun `several keys in one message are all reported`() {
        assertThat(features("AB-1 and CD-2").issueKeys).isEqualTo(listOf("AB-1", "CD-2"))
    }

    @Test
    fun `no key means an empty list`() {
        assertThat(features("plain message").issueKeys).isEmpty()
    }

    @Test
    fun `an empty key pattern list finds no feature`() {
        assertThat(features("PROJ-1 add", "insights:\n  issueKeyPatterns: []\n").issueKeys).isEmpty()
    }

    // ------------------------------------------------------------------ conventional commits

    @Test
    fun `the type of a conventional commit subject is found`() {
        assertThat(features("feat: add export").conventionalType).isEqualTo("feat")
        assertThat(features("fix(parser): handle null").conventionalType).isEqualTo("fix")
        assertThat(features("Refactor!: rename api").conventionalType).isEqualTo("refactor")
    }

    @Test
    fun `a type that is not configured or a free text subject has no type`() {
        assertThat(features("wip: stuff").conventionalType).isNull()
        assertThat(features("Add export").conventionalType).isNull()
        assertThat(features("feat add export").conventionalType).isNull()
    }

    @Test
    fun `the configured types decide`() {
        val yaml = "insights:\n  conventionalCommits:\n    types: [wip]\n"
        assertThat(features("wip: stuff", yaml).conventionalType).isEqualTo("wip")
        assertThat(features("feat: x", yaml).conventionalType).isNull()
    }

    // ------------------------------------------------------------------ co authors and shape

    @Test
    fun `co authors are read from trailers, once each`() {
        val msg = "feat: x\n\nCo-authored-by: Ann Example <ann@example.test>\nco-authored-by: Bob " +
            "<bob@example.test>\nCo-authored-by: Ann Example <ann@example.test>\n"
        assertThat(
            features(msg).coAuthors
        ).isEqualTo(listOf(Identity("Ann Example", "ann@example.test"), Identity("Bob", "bob@example.test")))
    }

    @Test
    fun `subject length and body are reported`() {
        val f = features("feat: x\n\nA body line.\n")
        assertThat(f.subjectLength).isEqualTo(7)
        assertThat(f.hasBody).isTrue()
        assertThat(features("feat: x\n").hasBody).isFalse()
        assertThat(features("feat: x\n\n\n").hasBody).isFalse()
    }

    @Test
    fun `an empty message does not fail`() {
        val f = features("")
        assertThat(f.bugfix).isFalse()
        assertThat(f.subjectLength).isEqualTo(0)
        assertThat(f.issueKeys).isEmpty()
    }

    @Test
    fun `a configuration without any pattern gives a neutral extractor`() {
        val yaml = "filters:\n  bugfixPatterns: []\n  ignoreCommitMessages: []\ninsights:\n  issueKeyPatterns: []\n"
        val f = features("fix: bug PROJ-1 Merge pull request", yaml)
        assertThat(f.bugfix).isFalse()
        assertThat(f.ignored).isFalse()
        assertThat(f.issueKeys).isEmpty()
    }

    @Test
    fun `a number is a pull request where a squash or a merge writes it`() {
        val extractor = MessageFeatureExtractor(SettingsLoader.defaults())

        assertThat(extractor.pullRequestIn("Add login (#12)\n\nsee #3")).isEqualTo("#12")
        assertThat(extractor.pullRequestIn("Merge pull request #13 from org/login")).isEqualTo("#13")
        assertThat(extractor.pullRequestIn("Merge pull request #13 from org/x (#14)")).isEqualTo("#14")
        assertThat(extractor.pullRequestIn("Fix #12")).isNull()
        assertThat(extractor.pullRequestIn("Add (#12) login\n\n(#13)")).isNull()
        assertThat(extractor.pullRequestIn("")).isNull()
    }
}

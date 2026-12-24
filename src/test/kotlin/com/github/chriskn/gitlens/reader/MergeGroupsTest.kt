package com.github.chriskn.gitlens.reader

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Which commits a merge took, on hand-built parent graphs. The parents are listed first parent first. */
class MergeGroupsTest {

    private fun graph(vararg edges: Pair<String, List<String>>): Map<String, List<String>> = mapOf(*edges)

    private fun merge(sha: String, epoch: Long, vararg keys: String) = MergeKeys(sha, epoch, keys.toList())

    @Test
    fun `a branch takes the keys of the merge that brought it in`() {
        val parents = graph(
            "M" to listOf("m2", "f2"),
            "m2" to listOf("m1"),
            "m1" to listOf("m0"),
            "m0" to emptyList(),
            "f2" to listOf("f1"),
            "f1" to listOf("m1"),
        )

        val taken = MergeGroups.keysByCommit("M", parents, listOf(merge("M", 10, "PROJ-1")))

        assertThat(taken).containsOnlyKeys("f1", "f2").containsEntry("f1", listOf("PROJ-1"))
    }

    @Test
    fun `a merge without keys takes nothing`() {
        val parents = graph("M" to listOf("m2", "f1"), "m2" to listOf("m1"), "m1" to emptyList(), "f1" to listOf("m1"))

        assertThat(MergeGroups.keysByCommit("M", parents, listOf(merge("M", 10)))).isEmpty()
    }

    @Test
    fun `the inner merge keeps its commits and the outer merge takes the rest`() {
        val parents = graph(
            "O" to listOf("m2", "M2"),
            "m2" to listOf("m1"),
            "m1" to emptyList(),
            "M2" to listOf("g1", "h2"),
            "g1" to listOf("m1"),
            "h2" to listOf("h1"),
            "h1" to listOf("m1"),
        )
        val merges = listOf(merge("O", 20, "EPIC-1"), merge("M2", 10, "STORY-2"))

        val taken = MergeGroups.keysByCommit("O", parents, merges)

        assertThat(taken["h1"]).containsExactly("STORY-2")
        assertThat(taken["h2"]).containsExactly("STORY-2")
        assertThat(taken["g1"]).containsExactly("EPIC-1")
        assertThat(taken["M2"]).containsExactly("EPIC-1")
    }

    @Test
    fun `a merge of the mainline into a branch takes nothing and the branch goes to the later merge`() {
        val parents = graph(
            "M" to listOf("m2", "B"),
            "m2" to listOf("m1"),
            "m1" to emptyList(),
            "B" to listOf("f1", "m1"),
            "f1" to listOf("m0"),
            "m0" to emptyList(),
        )
        val merges = listOf(merge("M", 20, "PROJ-9"), merge("B", 10, "PROJ-8"))

        val taken = MergeGroups.keysByCommit("M", parents, merges)

        assertThat(taken["f1"]).containsExactly("PROJ-9")
        assertThat(taken).doesNotContainKeys("m1", "m2")
    }

    @Test
    fun `the walk stops at a commit that is not in the list`() {
        val parents = graph(
            "M" to listOf("m2", "f2"),
            "m2" to listOf("m1"),
            "m1" to emptyList(),
            "f2" to listOf("f1"),
            "f1" to listOf("older"),
        )

        val taken = MergeGroups.keysByCommit("M", parents, listOf(merge("M", 10, "PROJ-1")))

        assertThat(taken).containsOnlyKeys("f1", "f2")
    }

    @Test
    fun `an octopus merge takes the commits of every parent but the first`() {
        val parents = graph(
            "M" to listOf("m2", "a1", "b1"),
            "m2" to listOf("m1"),
            "m1" to emptyList(),
            "a1" to listOf("m1"),
            "b1" to listOf("m1"),
        )

        val taken = MergeGroups.keysByCommit("M", parents, listOf(merge("M", 10, "PROJ-1", "PROJ-2")))

        assertThat(taken).containsOnlyKeys("a1", "b1")
        assertThat(taken["a1"]).containsExactly("PROJ-1", "PROJ-2")
    }

    @Test
    fun `the mainline of a graph that does not hold the tip is empty and takes nothing`() {
        assertThat(MergeGroups.keysByCommit("X", emptyMap(), listOf(merge("M", 10, "PROJ-1")))).isEmpty()
    }
}

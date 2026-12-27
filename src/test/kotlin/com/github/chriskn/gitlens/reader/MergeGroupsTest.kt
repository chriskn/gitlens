package com.github.chriskn.gitlens.reader

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** Which commits a merge took, on hand-built parent graphs. The parents are listed first parent first. */
class MergeGroupsTest {

    private fun graph(vararg edges: Pair<String, List<String>>): Map<String, List<String>> = mapOf(*edges)

    private fun merge(sha: String, vararg keys: String) = MergeKeys(sha, keys.toList())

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

        val taken = MergeGroups.keysByCommit("M", parents, listOf(merge("M", "PROJ-1")))

        assertThat(taken).containsOnlyKeys("f1", "f2").containsEntry("f1", listOf("PROJ-1"))
    }

    @Test
    fun `a merge without keys takes nothing`() {
        val parents = graph("M" to listOf("m2", "f1"), "m2" to listOf("m1"), "m1" to emptyList(), "f1" to listOf("m1"))

        assertThat(MergeGroups.keysByCommit("M", parents, listOf(merge("M")))).isEmpty()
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
        val merges = listOf(merge("O", "EPIC-1"), merge("M2", "STORY-2"))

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
        val merges = listOf(merge("M", "PROJ-9"), merge("B", "PROJ-8"))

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

        val taken = MergeGroups.keysByCommit("M", parents, listOf(merge("M", "PROJ-1")))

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

        val taken = MergeGroups.keysByCommit("M", parents, listOf(merge("M", "PROJ-1", "PROJ-2")))

        assertThat(taken).containsOnlyKeys("a1", "b1")
        assertThat(taken["a1"]).containsExactly("PROJ-1", "PROJ-2")
    }

    @Test
    fun `the mainline of a graph that does not hold the tip is empty and takes nothing`() {
        assertThat(MergeGroups.keysByCommit("X", emptyMap(), listOf(merge("M", "PROJ-1")))).isEmpty()
    }

    @Test
    fun `a branch started from a branch leaves the commits it started with to the outer merge`() {
        // main: M merges o2 (outer); outer: o2 merges i1 (inner), which started from o1
        val parents = graph(
            "M" to listOf("m1", "o2"),
            "o2" to listOf("o1", "i1"),
            "i1" to listOf("o1"),
            "o1" to listOf("m1"),
            "m1" to emptyList(),
        )

        val taken = MergeGroups.keysByCommit("M", parents, listOf(merge("M", "OUTER-1"), merge("o2", "INNER-2")))

        assertThat(taken).isEqualTo(
            mapOf("i1" to listOf("INNER-2"), "o1" to listOf("OUTER-1"), "o2" to listOf("OUTER-1"))
        )
    }

    @Test
    fun `an outer merge reaches the commits below those that an inner merge took`() {
        // i1 came to outer by a merge with a key, and to another branch without one
        val parents = graph(
            "N" to listOf("M", "x1"),
            "M" to listOf("m1", "o2"),
            "x1" to listOf("i1"),
            "o2" to listOf("o1", "i1"),
            "i1" to listOf("o1"),
            "o1" to listOf("m1"),
            "m1" to emptyList(),
        )

        val taken = MergeGroups.keysByCommit("N", parents, listOf(merge("N", "LAST-3"), merge("o2", "INNER-2")))

        assertThat(taken).isEqualTo(
            mapOf("i1" to listOf("INNER-2"), "o1" to listOf("LAST-3"), "x1" to listOf("LAST-3"))
        )
    }

    @Test
    fun `the parents and not the order of the merges decide which merge is the inner one`() {
        val parents = graph(
            "M" to listOf("m1", "o2"),
            "o2" to listOf("o1", "i1"),
            "o1" to listOf("m1"),
            "i1" to listOf("m1"),
            "m1" to emptyList(),
        )
        val merges = listOf(merge("M", "OUTER-1"), merge("o2", "INNER-2"))

        val taken = MergeGroups.keysByCommit("M", parents, merges)

        assertThat(taken["i1"]).containsExactly("INNER-2")
        assertThat(MergeGroups.keysByCommit("M", parents, merges.reversed())).isEqualTo(taken)
    }
}

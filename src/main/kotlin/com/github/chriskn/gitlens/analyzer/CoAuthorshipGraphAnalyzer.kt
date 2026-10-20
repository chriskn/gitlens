package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.AuthorId
import com.github.chriskn.gitlens.model.RepositorySnapshot

// ──────── DTOs ────────

/** Undirected edge: (a, b) with a < b lexicographically. */
data class CoAuthorEdge(
    val authorA: AuthorId,
    val authorB: AuthorId,
    val sharedFiles: Int,   // files both touched (not necessarily same commit)
    val coCommits: Int,     // commits with both as author/co-author
)

data class CoAuthorGraphResult(
    val nodes: List<AuthorId>,
    val edges: List<CoAuthorEdge>,
    /** Cytoscape-compatible JSON string, written to coauthor-graph.json. */
    val cytoscapeJson: String,
) : AnalysisResult

// ──────── Analyzer ────────

class CoAuthorshipGraphAnalyzer {

    fun analyze(snapshot: RepositorySnapshot, config: GitlensConfig): CoAuthorGraphResult {
        // Map: file → set of authors who touched it
        val fileAuthors = mutableMapOf<String, MutableSet<AuthorId>>()
        // Map: (a, b) → co-commit count
        val coCommitCount = mutableMapOf<Pair<AuthorId, AuthorId>, Int>()

        for (commit in snapshot.commits) {
            val authors = buildSet {
                add(commit.authorId)
                commit.coAuthors.forEach { ca ->
                    add(AuthorId(ca.email.lowercase().ifEmpty { ca.name.lowercase() }))
                }
            }
            for (change in commit.changes) {
                fileAuthors.getOrPut(change.path) { mutableSetOf() }.addAll(authors)
            }
            // Co-commit pairs
            val authorList = authors.toList()
            for (i in authorList.indices) {
                for (j in i + 1 until authorList.size) {
                    val pair = orderedPair(authorList[i], authorList[j])
                    coCommitCount[pair] = (coCommitCount[pair] ?: 0) + 1
                }
            }
        }

        // Build shared-file counts per pair
        val sharedFileCount = mutableMapOf<Pair<AuthorId, AuthorId>, Int>()
        for ((_, authors) in fileAuthors) {
            val list = authors.toList()
            for (i in list.indices) {
                for (j in i + 1 until list.size) {
                    val pair = orderedPair(list[i], list[j])
                    sharedFileCount[pair] = (sharedFileCount[pair] ?: 0) + 1
                }
            }
        }

        val nodes = snapshot.authors.keys.toList()
        val edges = sharedFileCount.map { (pair, shared) ->
            CoAuthorEdge(pair.first, pair.second, shared, coCommitCount[pair] ?: 0)
        }.sortedByDescending { it.sharedFiles }

        val cytoscapeJson = buildCytoscapeJson(nodes, edges)
        return CoAuthorGraphResult(nodes, edges, cytoscapeJson)
    }

    private fun orderedPair(a: AuthorId, b: AuthorId) =
        if (a.canonical <= b.canonical) Pair(a, b) else Pair(b, a)

    private fun buildCytoscapeJson(nodes: List<AuthorId>, edges: List<CoAuthorEdge>): String {
        val sb = StringBuilder()
        sb.append("{\"elements\":{\"nodes\":[")
        nodes.forEachIndexed { i, n ->
            if (i > 0) sb.append(",")
            sb.append("{\"data\":{\"id\":${q(n.canonical)}}}")
        }
        sb.append("],\"edges\":[")
        edges.take(2000).forEachIndexed { i, e ->
            if (i > 0) sb.append(",")
            sb.append(
                "{\"data\":{\"source\":${q(e.authorA.canonical)}," +
                    "\"target\":${q(e.authorB.canonical)}," +
                    "\"sharedFiles\":${e.sharedFiles}," +
                    "\"coCommits\":${e.coCommits}}}"
            )
        }
        sb.append("]}}")
        return sb.toString()
    }

    private fun q(s: String) = "\"${s.replace("\"", "\\\"")}\""
}

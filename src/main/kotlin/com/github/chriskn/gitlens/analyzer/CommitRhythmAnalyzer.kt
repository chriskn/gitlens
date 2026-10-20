package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.config.GitlensConfig
import com.github.chriskn.gitlens.model.AuthorId
import com.github.chriskn.gitlens.model.RepositorySnapshot
import java.time.ZoneOffset

// ──────── DTOs ────────

data class RhythmBucket(val hour: Int, val dow: Int, val count: Int)  // dow: 1=Mon … 7=Sun

data class AuthorRhythm(
    val authorId: AuthorId,
    val totalCommits: Int,
    val nightCommits: Int,    // 22:00–05:59 UTC
    val weekendCommits: Int,  // Sat=6, Sun=7
    val peakHour: Int,
    val histogram: List<RhythmBucket>,
)

data class CommitRhythmResult(
    val repoHistogram: List<RhythmBucket>,   // aggregate 24×7
    val authorRhythms: List<AuthorRhythm>,
    val nightRatio: Double,
    val weekendRatio: Double,
) : AnalysisResult

// ──────── Analyzer ────────

class CommitRhythmAnalyzer : Analyzer<CommitRhythmResult> {

    override fun analyze(snapshot: RepositorySnapshot, config: GitlensConfig): CommitRhythmResult {
        // Accumulate per-author and repo-wide histogram
        // Timestamps are UTC; use UTC for rhythm (limitation noted: ignores author TZ)
        data class Cell(var count: Int = 0)

        val repoGrid = Array(7) { Array(24) { Cell() } }
        val authorGrids = mutableMapOf<AuthorId, Array<Array<Cell>>>()

        for (commit in snapshot.commits) {
            val zdt = commit.timestamp.atZone(ZoneOffset.UTC)
            val hour = zdt.hour
            val dow = zdt.dayOfWeek.value - 1  // 0=Mon … 6=Sun

            repoGrid[dow][hour].count++

            val grid = authorGrids.getOrPut(commit.authorId) { Array(7) { Array(24) { Cell() } } }
            grid[dow][hour].count++
        }

        val total = snapshot.commits.size.coerceAtLeast(1)

        fun gridToBuckets(grid: Array<Array<Cell>>): List<RhythmBucket> =
            (0..6).flatMap { d -> (0..23).map { h -> RhythmBucket(h, d + 1, grid[d][h].count) } }
                .filter { it.count > 0 }

        fun countNight(grid: Array<Array<Cell>>) =
            (0..6).sumOf { d -> (22..23).sumOf { h -> grid[d][h].count } + (0..5).sumOf { h -> grid[d][h].count } }

        fun countWeekend(grid: Array<Array<Cell>>) =
            (5..6).sumOf { d -> (0..23).sumOf { h -> grid[d][h].count } }

        fun peakHour(grid: Array<Array<Cell>>) =
            (0..23).maxByOrNull { h -> (0..6).sumOf { d -> grid[d][h].count } } ?: 0

        val authorRhythms = authorGrids.map { (id, grid) ->
            val authorTotal = (0..6).sumOf { d -> (0..23).sumOf { h -> grid[d][h].count } }
            AuthorRhythm(
                authorId = id,
                totalCommits = authorTotal,
                nightCommits = countNight(grid),
                weekendCommits = countWeekend(grid),
                peakHour = peakHour(grid),
                histogram = gridToBuckets(grid),
            )
        }.sortedByDescending { it.totalCommits }

        return CommitRhythmResult(
            repoHistogram = gridToBuckets(repoGrid),
            authorRhythms = authorRhythms,
            nightRatio = countNight(repoGrid).toDouble() / total,
            weekendRatio = countWeekend(repoGrid).toDouble() / total,
        )
    }
}

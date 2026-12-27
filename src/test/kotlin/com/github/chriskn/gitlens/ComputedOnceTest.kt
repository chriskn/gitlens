package com.github.chriskn.gitlens

import com.github.chriskn.gitlens.export.table.TableDef
import com.github.chriskn.gitlens.export.table.Tables
import com.github.chriskn.gitlens.fixtures.CliRun
import com.github.chriskn.gitlens.fixtures.ShopRepo
import com.github.chriskn.gitlens.model.Metric
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path

/**
 * A column that stands in several tables has the same value for the same class, commit or author in each of them. The
 * tables that describe the same object start with the same column, which is the key.
 */
class ComputedOnceTest {

    @Test
    fun `a column has one value in every table`(@TempDir dir: Path, @TempDir out: Path, @TempDir home: Path) {
        ShopRepo.build(dir)
        CliRun.analyse(home, dir, out, "--blame", "-f", "json")

        val compared = compare(out)

        assertThat(compared).contains(
            Metric.PACKAGE_NAME, Metric.REPO_PATH, Metric.COMMIT_COUNT_TOTAL, Metric.BUGFIX_COMMIT_COUNT,
            Metric.BUGFIX_RATIO, Metric.LOC, Metric.DAYS_SINCE_LAST_CHANGE, Metric.FRACTAL_VALUE,
            Metric.DOA_AUTHOR_COUNT, Metric.MAIN_AUTHOR_INACTIVE, Metric.MINOR_CONTRIBUTORS_BLAME, Metric.AUTHOR,
            Metric.COMMIT_DATE, Metric.BIG_BANG, Metric.AUTHOR_COMMIT_COUNT,
        )
    }

    @Test
    fun `a class without a commit in the period has one value in every table`(
        @TempDir dir: Path,
        @TempDir out: Path,
        @TempDir home: Path
    ) {
        ShopRepo.build(dir)
        CliRun.analyse(home, dir, out, "--blame", "--since", "2026-03-29", "-f", "json")

        assertThat(CliRun.rows(out, "classes").map { it.getValue("commits").toString() }).contains("0")
        compare(out)
    }

    /** Compares every column that at least two tables of one key have, and returns these columns. */
    private fun compare(out: Path): Set<Metric> {
        val compared = HashSet<Metric>()
        for ((key, tables) in Tables.all.groupBy { it.columns.first().metric }) {
            val columns = tables.flatMap { table -> table.columns.map { it.metric } }.groupingBy { it }.eachCount()
            for (metric in columns.filter { it.value > 1 && it.key != key }.keys) {
                val values = tables.filter { table -> table.columns.any { it.metric == metric } }
                    .flatMap { table -> values(out, table, key, metric) }.groupBy({ it.first }, { it.second })
                val different = values.filterValues { it.toSet().size > 1 }
                assertThat(different).describedAs("${metric.label} by ${key.label}").isEmpty()
                if (values.any { it.value.size > 1 }) compared += metric
            }
        }
        return compared
    }

    private fun values(out: Path, table: TableDef<*>, key: Metric, metric: Metric): List<Pair<JsonElement, String>> =
        CliRun.rows(out, table.fileBase.removePrefix("gitlens_"))
            .map { row: JsonObject -> row.getValue(key.key) to row.getValue(metric.key).toString() }
}

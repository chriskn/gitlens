package com.github.chriskn.gitlens.export.report

import com.github.chriskn.gitlens.export.table.ExcelWriter
import com.github.chriskn.gitlens.export.table.Tables
import java.nio.file.Files
import java.nio.file.Path

/**
 * The tables and reports of an earlier run in the output folder that this run did not write again would be read as its
 * own, by a person or by `check`, `diff` and `offboard`. They are deleted by their exact names, so a file of anyone
 * else stays. The files of `offboard` and the pseudonym mapping are not reports of a run.
 */
object StaleReports {

    fun remove(output: Path, written: Collection<Path>) {
        val kept = written.map { it.toAbsolutePath().normalize() }.toSet()
        val stale = candidates(output).filter { it.toAbsolutePath().normalize() !in kept }
        // the start page goes last: it says that the pages are GitLens' own, also to a run after one that failed here
        stale.sortedBy { it.endsWith("${ReportWriter.FOLDER}/${ReportWriter.START_PAGE}") }
            .forEach { Files.deleteIfExists(it) }
    }

    private fun candidates(output: Path): List<Path> {
        val tables = Tables.all.flatMap {
            listOf(output.resolve("csv/${it.fileBase}.csv"), output.resolve("json/${it.fileBase}.json"))
        }
        val pages = if (ReportWriter.isReport(output)) ReportWriter.files(output) else emptyList()
        // a Path is itself a list of its names, so a single path is added as a list
        return tables + pages + listOf(output.resolve(ExcelWriter.FILE_NAME))
    }
}

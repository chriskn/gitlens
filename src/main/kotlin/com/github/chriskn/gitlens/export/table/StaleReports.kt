package com.github.chriskn.gitlens.export.table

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
        candidates(output).filter { it.toAbsolutePath().normalize() !in kept }.forEach { Files.deleteIfExists(it) }
    }

    private fun candidates(output: Path): List<Path> {
        val tables = Tables.all.flatMap {
            listOf(output.resolve("csv/${it.fileBase}.csv"), output.resolve("json/${it.fileBase}.json"))
        }
        val html = output.resolve("html/${HtmlReportWriter.FILE_NAME}")
        // a Path is itself a list of its names, so single paths are added as lists
        return tables + listOf(output.resolve(ExcelWriter.FILE_NAME)) + listOfNotNull(html.takeIf { isReport(it) })
    }

    // index.html is a name others use too, so only a report of GitLens is deleted.
    private fun isReport(file: Path): Boolean = Files.isRegularFile(file) &&
        String(Files.readAllBytes(file), Charsets.UTF_8).contains("<title>${HtmlReportWriter.TITLE}</title>")
}

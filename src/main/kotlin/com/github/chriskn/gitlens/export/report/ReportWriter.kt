package com.github.chriskn.gitlens.export.report

import com.github.chriskn.gitlens.export.table.TableData
import com.github.chriskn.gitlens.export.table.Tables
import com.github.chriskn.gitlens.model.AnalysisResult
import com.github.chriskn.gitlens.model.ReportContext
import java.nio.file.Files
import java.nio.file.Path

/** The HTML report: a folder of pages that opens from the disk without a server and asks for nothing outside it. */
object ReportWriter {

    const val FOLDER = "html"
    const val START_PAGE = "index.html"

    fun write(
        output: Path,
        result: AnalysisResult.Success,
        tables: List<TableData<*>>,
        context: ReportContext
    ): List<Path> {
        val dir = Files.createDirectories(output.resolve(FOLDER))
        val classes = result.classes.sortedWith(Tables.classes.order).map { it.repoPath }
        // a Path is itself a list of its names, so a single path is added as a list
        return ReportAssets.copy(dir) + ReportDataWriter.write(dir, result.summary, tables, context, classes) +
            listOf(TraceWriter.write(dir, classes, result.insights, context.itemLinks))
    }

    /** Every file a report can have, as paths below the output folder. */
    fun files(output: Path): List<Path> {
        val dir = output.resolve(FOLDER)
        val data = ReportDataWriter.names.map { dir.resolve("${ScriptFile.FOLDER}/$it.js") }
        return ReportAssets.files.map { dir.resolve(it) } + data
    }

    /** Whether the start page in [output] is one of GitLens: `index.html` is a name that others use too. */
    fun isReport(output: Path): Boolean {
        val page = output.resolve("$FOLDER/$START_PAGE")
        if (!Files.isRegularFile(page)) return false
        val text = String(Files.readAllBytes(page), Charsets.UTF_8)
        return TITLES.any { "<title>$it</title>" in text }
    }

    /** The title of the start page, and that of the one-page report of version 0.4 and before. */
    private val TITLES = listOf("Summary - GitLens", "GitLens report")
}

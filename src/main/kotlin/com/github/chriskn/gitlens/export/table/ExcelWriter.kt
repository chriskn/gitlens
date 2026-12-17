package com.github.chriskn.gitlens.export.table

import com.github.chriskn.gitlens.model.ColumnType
import com.github.chriskn.gitlens.model.Summary
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.xssf.usermodel.XSSFCellStyle
import org.apache.poi.xssf.usermodel.XSSFSheet
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.nio.file.Files
import java.nio.file.Path

/** What the summary shows in the reports: the flat fields as key and text, in contract order. */
object SummaryText {
    fun pairs(summary: Summary): List<Pair<String, String>> = listOf(
        "schema_version" to summary.schemaVersion.toString(),
        "tool_version" to summary.toolVersion,
        "git_commit_sha" to summary.gitCommitSha,
        "branch" to summary.branch,
        "analysis_timestamp" to summary.analysisTimestamp,
        "window_start_date" to summary.windowStartDate.orEmpty(),
        "window_end_date" to summary.windowEndDate,
        "total_commits_scanned" to summary.totalCommitsScanned.toString(),
        "commits_filtered_out" to summary.commitsFilteredOut.toString(),
        "commits_filtered_out_merges" to summary.commitsFilteredOutByReason.merges.toString(),
        "commits_filtered_out_ignored_messages" to summary.commitsFilteredOutByReason.ignoredMessages.toString(),
        "coupling_commits_excluded" to summary.couplingCommitsExcluded.toString(),
        "bugfix_pattern_count" to summary.bugfixPatternCount.toString(),
        "bugfix_commits_matched" to summary.bugfixCommitsMatched.toString(),
        "commits_with_issue_key_ratio" to MetricText.cell(summary.commitsWithIssueKeyRatio),
        "insights_run" to summary.insightsRun.joinToString(", "),
        "anonymization_mode" to summary.anonymizationMode,
        "salt_id" to summary.saltId.orEmpty(),
        "config_hash" to summary.configHash,
    )
}

/**
 * One workbook with a sheet per table (`summary` first), from the same column definitions as CSV and JSON. Integers are
 * numbers, decimals are numbers rounded like the CSV text (three decimals), an empty value is an empty cell.
 */
object ExcelWriter {

    const val FILE_NAME = "gitlens_report.xlsx"

    init {
        // POI brings only log4j-api. Without a factory it prints "could not find a logging implementation" on every
        // run.
        if (System.getProperty("log4j2.loggerContextFactory") == null) {
            System.setProperty(
                "log4j2.loggerContextFactory",
                "org.apache.logging.log4j.simple.SimpleLoggerContextFactory"
            )
        }
    }

    fun write(dir: Path, summary: Summary, tables: List<Pair<TableDef<*>, List<*>>>): Path {
        val file = dir.resolve(FILE_NAME)
        XSSFWorkbook().use { wb ->
            val head = wb.createCellStyle().apply {
                fillForegroundColor = IndexedColors.GREY_25_PERCENT.index
                fillPattern = FillPatternType.SOLID_FOREGROUND
                setFont(wb.createFont().apply { bold = true })
            }
            val decimal = wb.createCellStyle().apply { dataFormat = wb.createDataFormat().getFormat("0.000") }

            val sheet = wb.createSheet("summary")
            val header = sheet.createRow(0)
            header.createCell(0).apply {
                setCellValue("key")
                cellStyle = head
            }
            header.createCell(1).apply {
                setCellValue("value")
                cellStyle = head
            }
            SummaryText.pairs(summary).forEachIndexed { i, (k, v) ->
                val row = sheet.createRow(i + 1)
                row.createCell(0).setCellValue(k)
                row.createCell(1).setCellValue(v)
            }
            sheet.setColumnWidth(0, KEY_COLUMN_CHARS * CHAR_WIDTH)
            sheet.setColumnWidth(1, VALUE_COLUMN_CHARS * CHAR_WIDTH)

            for ((table, rows) in tables) {
                @Suppress("UNCHECKED_CAST")
                sheet(wb, table as TableDef<Any?>, rows as List<Any?>, head, decimal)
            }
            Files.newOutputStream(file).use { wb.write(it) }
        }
        return file
    }

    private fun sheet(
        wb: XSSFWorkbook,
        table: TableDef<Any?>,
        rows: List<Any?>,
        head: XSSFCellStyle,
        decimal: XSSFCellStyle
    ) {
        val sheet: XSSFSheet = wb.createSheet(table.fileBase.removePrefix("gitlens_"))
        val header = sheet.createRow(0)
        table.columns.forEachIndexed { c, col ->
            header.createCell(c).apply {
                setCellValue(col.name)
                cellStyle = head
            }
            sheet.setColumnWidth(
                c,
                (maxOf(col.name.length, if (col.type == ColumnType.TEXT) TEXT_COLUMN_CHARS else OTHER_COLUMN_CHARS) + 2)
                    .coerceAtMost(MAX_COLUMN_CHARS) * CHAR_WIDTH
            )
        }
        rows.sortedWith(table.order).forEachIndexed { r, row ->
            val excel = sheet.createRow(r + 1)
            table.columns.forEachIndexed { c, col ->
                when (val v = col.value(row)) {
                    null -> {}
                    is Double -> excel.createCell(c).apply {
                        setCellValue(MetricText.rounded(v))
                        cellStyle = decimal
                    }
                    is Float -> excel.createCell(c).apply {
                        setCellValue(MetricText.rounded(v.toDouble()))
                        cellStyle = decimal
                    }
                    is Number -> excel.createCell(c).setCellValue(v.toDouble())
                    else -> excel.createCell(c).setCellValue(MetricText.cell(v))
                }
            }
        }
        sheet.createFreezePane(0, 1)
        if (table.columns.isNotEmpty()) {
            sheet.setAutoFilter(
                org.apache.poi.ss.util.CellRangeAddress(0, maxOf(rows.size, 1), 0, table.columns.size - 1)
            )
        }
    }
}

private const val CHAR_WIDTH = 256
private const val KEY_COLUMN_CHARS = 40
private const val VALUE_COLUMN_CHARS = 60
private const val TEXT_COLUMN_CHARS = 40
private const val OTHER_COLUMN_CHARS = 10
private const val MAX_COLUMN_CHARS = 80

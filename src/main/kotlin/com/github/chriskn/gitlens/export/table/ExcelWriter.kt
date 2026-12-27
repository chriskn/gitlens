package com.github.chriskn.gitlens.export.table

import com.github.chriskn.gitlens.model.ColumnType
import com.github.chriskn.gitlens.model.Metric
import com.github.chriskn.gitlens.model.Summary
import org.apache.poi.ss.SpreadsheetVersion
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.xssf.usermodel.XSSFCellStyle
import org.apache.poi.xssf.usermodel.XSSFRow
import org.apache.poi.xssf.usermodel.XSSFSheet
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.nio.file.Files
import java.nio.file.Path

/** What the workbook shows of the summary: the flat fields as key and value, in contract order. */
object SummaryText {
    fun pairs(summary: Summary): List<Pair<String, Any?>> = listOf(
        Metric.SCHEMA_VERSION.label to summary.schemaVersion,
        Metric.TOOL_VERSION.label to summary.toolVersion,
        Metric.GIT_COMMIT_SHA.label to summary.gitCommitSha,
        Metric.BRANCH.label to summary.branch,
        Metric.ANALYSIS_TIMESTAMP.label to summary.analysisTimestamp,
        Metric.WINDOW_START_DATE.label to summary.windowStartDate,
        Metric.WINDOW_END_DATE.label to summary.windowEndDate,
        Metric.TOTAL_COMMITS_SCANNED.label to summary.totalCommitsScanned,
        Metric.COMMITS_FILTERED_OUT.label to summary.commitsFilteredOut,
        Metric.MERGES.label to summary.commitsFilteredOutByReason.merges,
        Metric.IGNORED_MESSAGES.label to summary.commitsFilteredOutByReason.ignoredMessages,
        Metric.COUPLING_COMMITS_EXCLUDED.label to summary.couplingCommitsExcluded,
        Metric.BUGFIX_PATTERN_COUNT.label to summary.bugfixPatternCount,
        Metric.BUGFIX_COMMITS_MATCHED.label to summary.bugfixCommitsMatched,
        Metric.COMMITS_WITH_ISSUE_KEY_RATIO.label to summary.commitsWithIssueKeyRatio,
        Metric.COMMITS_KEYED_BY_MERGE.label to summary.commitsKeyedByMerge,
        Metric.COMMITS_WITH_TICKET.label to summary.commitsWithTicket,
        Metric.COMMITS_WITH_PULL_REQUEST.label to summary.commitsWithPullRequest,
        Metric.COMMITS_WITH_ANY_KEY.label to summary.commitsWithAnyKey,
        Metric.COMMITS_BY_AUTOMATED_AUTHORS.label to summary.commitsByAutomatedAuthors,
        Metric.MAIN_BRANCH_COMMITS.label to summary.mainBranchCommits,
        Metric.MAIN_BRANCH_MERGE_COMMITS.label to summary.mainBranchMergeCommits,
        Metric.MAIN_BRANCH_SQUASH_COMMITS.label to summary.mainBranchSquashCommits,
        Metric.MAIN_BRANCH_DIRECT_COMMITS.label to summary.mainBranchDirectCommits,
        Metric.COMMITS_WITH_ISSUE_TYPE.label to summary.commitsWithIssueType,
        Metric.BUGFIX_COMMITS_BY_TICKET.label to summary.bugfixCommitsByTicket,
        Metric.ISSUE_TYPES_IN_FILE.label to summary.issueTypesInFile,
        Metric.ISSUE_TYPES_NOT_IN_HISTORY.label to summary.issueTypesNotInHistory,
        Metric.INSIGHTS_RUN.label to summary.insightsRun.joinToString(", "),
        Metric.ANONYMIZATION_MODE.label to summary.anonymizationMode,
        Metric.SALT_ID.label to summary.saltId,
        Metric.CONFIG_HASH.label to summary.configHash,
    )
}

/**
 * One workbook with a sheet per table (`summary` first), from the same column definitions as CSV and JSON. Integers are
 * numbers, decimals are numbers rounded like the CSV text (three decimals), an empty value is an empty cell.
 */
object ExcelWriter {

    const val FILE_NAME = "gitlens_report.xlsx"

    /** The rows of a sheet below its header. */
    private val MAX_ROWS = SpreadsheetVersion.EXCEL2007.maxRows - 1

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

    fun write(dir: Path, summary: Summary, tables: List<TableData<*>>): Path {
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
                fill(row, 1, v, decimal)
            }
            addLimits(sheet, summary, head)
            sheet.setColumnWidth(0, KEY_COLUMN_CHARS * CHAR_WIDTH)
            sheet.setColumnWidth(1, VALUE_COLUMN_CHARS * CHAR_WIDTH)

            for (data in tables) sheet(wb, data.table, data.rows, head, decimal)
            Files.newOutputStream(file).use { wb.write(it) }
        }
        return file
    }

    /** The tables with more rows than a sheet can hold; their sheet ends at the limit, CSV and JSON have every row. */
    fun cutTables(tables: List<TableData<*>>): List<String> =
        tables.filter { it.rows.size > MAX_ROWS }.map { it.table.fileBase.removePrefix("gitlens_") }

    /** Puts [value] into column [column] of [row]; no value and an empty text are no cell. */
    private fun fill(row: XSSFRow, column: Int, value: Any?, decimal: XSSFCellStyle) {
        when (value) {
            null, "" -> {}
            is Double -> row.createCell(column).apply {
                setCellValue(MetricText.rounded(value))
                cellStyle = decimal
            }
            is Number -> row.createCell(column).setCellValue(value.toDouble())
            else -> row.createCell(column).setCellValue(fit(MetricText.cell(value)))
        }
    }

    /**
     * A cell holds no more text than this; CSV and JSON keep the whole value. Excel reads `_x0041_` as the character
     * with that number, so the underscore of a text that looks like it is written as a number itself.
     */
    private fun fit(text: String): String {
        val max = SpreadsheetVersion.EXCEL2007.maxTextLength
        val cut = if (text.length <= max) text else text.take(max - CUT_MARK.length) + CUT_MARK
        return cut.replace(ESCAPE, "_x005F_")
    }

    /** The limits of the run below the summary: the descriptions name none, so the sheet carries them. */
    private fun addLimits(sheet: XSSFSheet, summary: Summary, head: XSSFCellStyle) {
        val limits = RunLimits.of(summary)
        if (limits.isEmpty()) return
        val start = sheet.lastRowNum + 2
        sheet.createRow(start).apply {
            createCell(0).apply {
                setCellValue("Value")
                cellStyle = head
            }
            createCell(1).apply {
                setCellValue("Limit of this run")
                cellStyle = head
            }
        }
        limits.forEachIndexed { i, (label, text) ->
            sheet.createRow(start + 1 + i).apply {
                createCell(0).setCellValue(label)
                createCell(1).setCellValue(text)
            }
        }
    }

    private fun <R> sheet(
        wb: XSSFWorkbook,
        table: TableDef<R>,
        rows: List<R>,
        head: XSSFCellStyle,
        decimal: XSSFCellStyle
    ) {
        val sheet: XSSFSheet = wb.createSheet(table.fileBase.removePrefix("gitlens_"))
        val header = sheet.createRow(0)
        val drawing = sheet.createDrawingPatriarch()
        val helper = wb.creationHelper
        table.columns.forEachIndexed { c, col ->
            header.createCell(c).apply {
                setCellValue(col.label)
                cellStyle = head
                cellComment = drawing.createCellComment(
                    helper.createClientAnchor().apply {
                        setCol1(c)
                        setCol2(c + COMMENT_COLUMNS)
                        row1 = 0
                        row2 = COMMENT_ROWS
                    }
                ).apply {
                    string = helper.createRichTextString(col.metric.description)
                    author = COMMENT_AUTHOR
                }
            }
            val minimum = if (col.type == ColumnType.TEXT) TEXT_COLUMN_CHARS else OTHER_COLUMN_CHARS
            sheet.setColumnWidth(c, (maxOf(col.label.length, minimum) + 2).coerceAtMost(MAX_COLUMN_CHARS) * CHAR_WIDTH)
        }
        rows.sortedWith(table.order).take(MAX_ROWS).forEachIndexed { r, row ->
            val excel = sheet.createRow(r + 1)
            table.columns.forEachIndexed { c, col ->
                fill(excel, c, col.value(row), decimal)
            }
        }
        sheet.createFreezePane(0, 1)
        if (table.columns.isNotEmpty()) {
            sheet.setAutoFilter(
                org.apache.poi.ss.util.CellRangeAddress(0, rows.size.coerceIn(1, MAX_ROWS), 0, table.columns.size - 1)
            )
        }
    }
}

private const val CUT_MARK = "..."
private val ESCAPE = Regex("_(?=x[0-9A-Fa-f]{4}_)")
private const val CHAR_WIDTH = 256
private const val COMMENT_COLUMNS = 4
private const val COMMENT_ROWS = 6
private const val COMMENT_AUTHOR = "GitLens"
private const val KEY_COLUMN_CHARS = 40
private const val VALUE_COLUMN_CHARS = 60
private const val TEXT_COLUMN_CHARS = 40
private const val OTHER_COLUMN_CHARS = 10
private const val MAX_COLUMN_CHARS = 80

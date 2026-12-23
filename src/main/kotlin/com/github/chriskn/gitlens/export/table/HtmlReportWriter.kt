package com.github.chriskn.gitlens.export.table

import com.github.chriskn.gitlens.model.ColumnType
import com.github.chriskn.gitlens.model.Summary
import kotlinx.html.FlowContent
import kotlinx.html.TABLE
import kotlinx.html.body
import kotlinx.html.div
import kotlinx.html.h1
import kotlinx.html.h2
import kotlinx.html.head
import kotlinx.html.html
import kotlinx.html.id
import kotlinx.html.input
import kotlinx.html.lang
import kotlinx.html.meta
import kotlinx.html.p
import kotlinx.html.script
import kotlinx.html.section
import kotlinx.html.stream.createHTML
import kotlinx.html.style
import kotlinx.html.table
import kotlinx.html.tbody
import kotlinx.html.td
import kotlinx.html.th
import kotlinx.html.thead
import kotlinx.html.title
import kotlinx.html.tr
import kotlinx.html.unsafe
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/**
 * One self-contained HTML page: an overview with the summary and one section per table, from the same column
 * definitions as the other formats. Every value is escaped by the HTML builder. Tables can be filtered and sorted in
 * the browser. Light theme only, no external resources.
 */
object HtmlReportWriter {

    const val FILE_NAME = "index.html"
    const val TITLE = "GitLens report"

    fun render(summary: Summary, tables: List<TableData<*>>): String =
        "<!DOCTYPE html>\n" + createHTML(prettyPrint = false).html {
            lang = "en"
            head {
                meta(charset = "utf-8")
                meta(name = "viewport", content = "width=device-width, initial-scale=1")
                title(TITLE)
                style { unsafe { +CSS } }
            }
            body {
                h1 { +TITLE }
                p("meta") {
                    +(
                        "Commit ${summary.gitCommitSha.take(SHA_LENGTH)} on ${summary.branch}, read period " +
                            "${summary.windowStartDate ?: "start of history"} to ${summary.windowEndDate}."
                        )
                }
                section {
                    h2 { +"Overview" }
                    div("scroll") {
                        table("summary") {
                            tbody {
                                for ((k, v) in SummaryText.pairs(summary)) tr {
                                    th { +k }
                                    td { +v }
                                }
                            }
                        }
                    }
                    limitsTable(summary)
                    p("meta") {
                        +tables.joinToString(" · ") { data ->
                            "${data.table.fileBase.removePrefix("gitlens_")}: " +
                                "${data.rows.size} rows"
                        }
                    }
                }
                for (data in tables) tableSection(data.table, data.rows)
                script { unsafe { +JS } }
            }
        } + "\n"

    fun write(dir: Path, summary: Summary, tables: List<TableData<*>>): Path {
        val file = dir.resolve(FILE_NAME)
        Files.writeString(file, render(summary, tables), StandardCharsets.UTF_8)
        return file
    }

    private fun FlowContent.limitsTable(summary: Summary) {
        val limits = RunLimits.of(summary)
        if (limits.isEmpty()) return
        h2 { +"Limits of this run" }
        div("scroll") {
            table("summary") {
                tbody {
                    for ((label, text) in limits) tr {
                        th { +label }
                        td { +text }
                    }
                }
            }
        }
    }

    private fun <R> FlowContent.tableSection(table: TableDef<R>, rows: List<R>) {
        val name = table.fileBase.removePrefix("gitlens_")
        section {
            id = name
            h2 { +name }
            input(
                classes = "filter"
            ) {
                attributes["placeholder"] = "filter $name"
                attributes["data-target"] = "t-$name"
            }
            div("scroll") {
                table("data") {
                    id = "t-$name"
                    fillTable(table, rows)
                }
            }
        }
    }

    private fun <R> TABLE.fillTable(table: TableDef<R>, rows: List<R>) {
        thead {
            tr {
                for (c in table.columns) th {
                    val numeric = c.type == ColumnType.INTEGER || c.type == ColumnType.DECIMAL
                    attributes["data-type"] = if (numeric) "num" else "text"
                    attributes["title"] = "${c.label}: ${c.metric.description}"
                    +(c.metric.shortLabel.takeIf { numeric } ?: c.label)
                }
            }
        }
        tbody {
            for (row in rows.sortedWith(table.order)) {
                tr {
                    for (c in table.columns) {
                        td(
                            if (c.type == ColumnType.INTEGER || c.type == ColumnType.DECIMAL) "num" else null
                        ) { +MetricText.cell(c.value(row)) }
                    }
                }
            }
        }
    }

    private val CSS = """
        body { font: 14px/1.4 system-ui, sans-serif; margin: 0; padding: 1rem 1.5rem; background: #fff; color: #1f2933; }
        h1 { font-size: 1.5rem; margin: 0 0 .25rem; }
        h2 { font-size: 1.15rem; margin: 1.5rem 0 .5rem; }
        .meta { color: #52606d; margin: .25rem 0; }
        .scroll { overflow: auto; max-height: 70vh; border: 1px solid #d9e2ec; }
        table { border-collapse: collapse; width: 100%; }
        th, td { padding: .25rem .6rem; border-bottom: 1px solid #e4e7eb; text-align: left; white-space: nowrap; }
        th { background: #f0f4f8; position: sticky; top: 0; cursor: default; }
        table.data th { cursor: pointer; }
        td.num { text-align: right; font-variant-numeric: tabular-nums; }
        table.summary th { position: static; width: 22rem; }
        .filter { margin: 0 0 .5rem; padding: .3rem .5rem; width: 20rem; max-width: 100%; border: 1px solid #bcccdc; }
    """.trimIndent()

    private val JS = """
        document.querySelectorAll('input.filter').forEach(function (box) {
          box.addEventListener('input', function () {
            var t = document.getElementById(box.getAttribute('data-target')), q = box.value.toLowerCase();
            t.querySelectorAll('tbody tr').forEach(function (r) { r.hidden = q !== '' && r.textContent.toLowerCase().indexOf(q) < 0; });
          });
        });
        document.querySelectorAll('table.data').forEach(function (t) {
          t.querySelectorAll('th').forEach(function (th, i) {
            var asc = true;
            th.addEventListener('click', function () {
              var body = t.tBodies[0], rows = Array.prototype.slice.call(body.rows), num = th.getAttribute('data-type') === 'num';
              rows.sort(function (a, b) {
                var x = a.cells[i].textContent, y = b.cells[i].textContent;
                if (num) { x = x === '' ? -Infinity : parseFloat(x); y = y === '' ? -Infinity : parseFloat(y); return asc ? x - y : y - x; }
                return asc ? x.localeCompare(y) : y.localeCompare(x);
              });
              asc = !asc;
              rows.forEach(function (r) { body.appendChild(r); });
            });
          });
        });
    """.trimIndent()
}

private const val SHA_LENGTH = 10

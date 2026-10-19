package com.github.chriskn.gitlens.export

import com.github.chriskn.gitlens.analyzer.BasicMetricsResult
import com.github.chriskn.gitlens.analyzer.HealthClass
import com.github.chriskn.gitlens.analyzer.OwnershipResult
import com.github.chriskn.gitlens.model.RepositorySnapshot
import kotlinx.html.*
import kotlinx.html.stream.createHTML
import java.nio.file.Path
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText

class HtmlReportBuilder {

    fun build(
        snapshot: RepositorySnapshot,
        basicMetrics: BasicMetricsResult,
        ownershipResult: OwnershipResult,
        outputDir: Path,
        bundle3b: AnalysisBundle3b? = null,
    ) {
        outputDir.createDirectories()
        val html = buildHtml(snapshot, basicMetrics, ownershipResult, bundle3b)
        outputDir.resolve("report.html").writeText(html)
    }

    private fun buildHtml(
        snapshot: RepositorySnapshot,
        metrics: BasicMetricsResult,
        ownership: OwnershipResult,
        bundle3b: AnalysisBundle3b?,
    ): String = createHTML().html {
        head {
            meta(charset = "utf-8")
            meta(name = "viewport", content = "width=device-width, initial-scale=1")
            title("gitlens — ${snapshot.branch} @ ${snapshot.headSha.take(8)}")
            style { unsafe { raw(css()) } }
        }
        body {
            header {
                h1 { +"gitlens Report" }
                p {
                    +"Repository: ${snapshot.repoPath} · Branch: ${snapshot.branch} · "
                    +"HEAD: ${snapshot.headSha.take(12)}"
                }
            }
            main {
                section("kpi-grid") {
                    kpiCard("Commits", metrics.totalCommits.toString())
                    kpiCard("Authors", metrics.totalAuthors.toString())
                    kpiCard("Files analysed", metrics.fileMetrics.size.toString())
                    kpiCard("Minor contributors (repo)", ownership.minorContributorCountRepo.toString())
                    bundle3b?.truckFactor?.let { kpiCard("Truck Factor", it.projectTruckFactor.toString()) }
                    bundle3b?.truckFactor?.let { kpiCard("Orphan files", it.orphanFiles.size.toString()) }
                    bundle3b?.codeHealth?.let { ch ->
                        kpiCard("Refactor (β)", ch.refactorFiles.size.toString())
                        kpiCard("Supervise (β)", ch.superviseFiles.size.toString())
                    }
                    metrics.repoFirstCommit?.let { kpiCard("First commit", it.toDate()) }
                    metrics.repoLastCommit?.let { kpiCard("Last commit", it.toDate()) }
                }

                h2 { +"Files" }
                div("table-wrapper") {
                    table {
                        id = "files-table"
                        thead {
                            tr {
                                th { +"Path" }
                                th { +"Commits" }
                                th { +"Abs churn" }
                                th { +"Rel churn" }
                                th { +"MTBC (d)" }
                                th { +"Main author" }
                                th { +"DoA" }
                                th { +"Major" }
                                th { +"Minor" }
                                th { +"Frag." }
                                bundle3b?.codeHealth?.let { th { +"Health (β)" } }
                            }
                        }
                        tbody {
                            for (fm in metrics.fileMetrics.values.sortedByDescending { it.totalCommits }) {
                                val own = ownership.fileOwnership[fm.path]
                                val health = bundle3b?.codeHealth?.fileHealth?.get(fm.path)
                                val rowClass = when (health?.healthClass) {
                                    HealthClass.REFACTOR -> "health-refactor"
                                    HealthClass.SUPERVISE -> "health-supervise"
                                    else -> ""
                                }
                                tr(rowClass) {
                                    td("path") { +fm.path }
                                    td("num") { +fm.totalCommits.toString() }
                                    td("num") { +(fm.absChurnAdded + fm.absChurnDeleted).toString() }
                                    td("num") { +"%.2f".format(fm.relChurn) }
                                    td("num") { +(fm.mtbcDays?.let { "%.1f".format(it) } ?: "—") }
                                    td("path") { +(own?.mainAuthor?.canonical ?: "—") }
                                    td("num") { +"%.2f".format(own?.mainAuthorDoa ?: 0.0) }
                                    td("num") { +(own?.majorContributors?.size ?: 0).toString() }
                                    td("num") { +(own?.minorContributorCount ?: 0).toString() }
                                    td("num") { +"%.2f".format(own?.fragmentation ?: 0.0) }
                                    bundle3b?.codeHealth?.let {
                                        td("num") {
                                            +(health?.let { "%.1f".format(it.score) } ?: "—")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                h2 { +"Authors" }
                div("table-wrapper") {
                    table {
                        id = "authors-table"
                        thead {
                            tr {
                                th { +"Author ID" }
                                th { +"Commits" }
                                th { +"First seen" }
                                th { +"Last seen" }
                                th { +"Active span (d)" }
                            }
                        }
                        tbody {
                            for (author in snapshot.authors.values.sortedBy { it.id.canonical }) {
                                val am = metrics.authorMetrics[author.id]
                                tr {
                                    td { +author.id.canonical }
                                    td("num") { +(am?.totalCommits ?: 0).toString() }
                                    td { +(am?.firstSeen?.toDate() ?: "—") }
                                    td { +(am?.lastSeen?.toDate() ?: "—") }
                                    td("num") { +(am?.activeSpanDays?.toString() ?: "—") }
                                }
                            }
                        }
                    }
                }
                bundle3b?.commitMessages?.let { cm ->
                    h2 { +"Commit Message Insights" }
                    div("kpi-grid") {
                        kpiCard("Issue key density", "%.0f%%".format(cm.issueKeyDensity * 100))
                        kpiCard("Big-bang commits", cm.bigBangCount.toString())
                        kpiCard("Breaking changes", cm.breakingChangeCount.toString())
                        kpiCard("Hygiene score", "%.0f%%".format(cm.hygieneScore * 100))
                        kpiCard("Co-authored commits", cm.coAuthoredCommitCount.toString())
                    }
                    if (cm.typeDistribution.isNotEmpty()) {
                        p {
                            +"Types: "
                            cm.typeDistribution.entries.sortedByDescending { it.value }.forEach { (type, count) ->
                                +"$type=$count  "
                            }
                        }
                    }
                }

                bundle3b?.changeCoupling?.let { cc ->
                    if (cc.pairs.isNotEmpty()) {
                        h2 { +"Change Coupling (top 20 pairs)" }
                        div("table-wrapper") {
                            table {
                                thead { tr {
                                    th { +"File A" }; th { +"File B" }; th { +"Support" }
                                    th { +"Conf A→B" }; th { +"Conf B→A" }; th { +"Lift" }
                                } }
                                tbody {
                                    cc.pairs.take(20).forEach { pair ->
                                        tr {
                                            td("path") { +pair.fileA }
                                            td("path") { +pair.fileB }
                                            td("num") { +pair.support.toString() }
                                            td("num") { +"%.2f".format(pair.confidenceAB) }
                                            td("num") { +"%.2f".format(pair.confidenceBA) }
                                            td("num") { +"%.2f".format(pair.lift) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                bundle3b?.featureFootprint?.let { ff ->
                    if (ff.features.isNotEmpty()) {
                        h2 { +"Feature Footprint" }
                        div("table-wrapper") {
                            table {
                                thead { tr {
                                    th { +"Key" }; th { +"Kind" }; th { +"Commits" }
                                    th { +"Authors" }; th { +"Files" }; th { +"Modules" }
                                } }
                                tbody {
                                    ff.features.take(50).forEach { feat ->
                                        tr {
                                            td { +feat.key }; td { +feat.kind }
                                            td("num") { +feat.totalCommits.toString() }
                                            td("num") { +feat.authors.size.toString() }
                                            td("num") { +feat.files.size.toString() }
                                            td("num") { +feat.modules.size.toString() }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            footer {
                p { +"Generated by gitlens v0.1.0 at ${Instant.now().toDate()}" }
            }
            script { unsafe { raw(js()) } }
        }
    }

    private fun FlowContent.kpiCard(label: String, value: String) = div("kpi-card") {
        span("kpi-value") { +value }
        span("kpi-label") { +label }
    }

    private fun FlowContent.section(classes: String, block: SECTION.() -> Unit) =
        SECTION(attributesMapOf("class", classes), consumer).visit(block)

    private fun Instant.toDate(): String = DateTimeFormatter.ISO_LOCAL_DATE
        .withZone(ZoneOffset.UTC).format(this)
}

// ──────── inline CSS ────────
private fun css() = """
:root {
  --bg: #ffffff; --fg: #1a1a2e; --accent: #4a90d9; --card-bg: #f0f4f8;
  --border: #d1d5db; --muted: #6b7280; --path-color: #4338ca;
  font-size: 16px;
}
@media (prefers-color-scheme: dark) {
  :root { --bg: #0f172a; --fg: #e2e8f0; --accent: #60a5fa; --card-bg: #1e293b;
          --border: #334155; --muted: #94a3b8; --path-color: #818cf8; }
}
* { box-sizing: border-box; margin: 0; padding: 0; }
body { font-family: system-ui, sans-serif; background: var(--bg); color: var(--fg);
       line-height: 1.6; padding: 1rem; }
header { border-bottom: 2px solid var(--accent); padding-bottom: 1rem; margin-bottom: 1.5rem; }
h1 { font-size: 1.5rem; color: var(--accent); }
h2 { font-size: 1.1rem; margin: 1.5rem 0 0.5rem; }
.kpi-grid { display: flex; flex-wrap: wrap; gap: 0.75rem; margin-bottom: 1.5rem; }
.kpi-card { background: var(--card-bg); border: 1px solid var(--border); border-radius: 8px;
            padding: 0.75rem 1rem; min-width: 130px; display: flex; flex-direction: column; }
.kpi-value { font-size: 1.4rem; font-weight: 700; color: var(--accent); }
.kpi-label { font-size: 0.78rem; color: var(--muted); margin-top: 0.25rem; }
.table-wrapper { overflow-x: auto; margin-bottom: 1rem; }
table { border-collapse: collapse; width: 100%; font-size: 0.82rem; }
th { background: var(--card-bg); text-align: left; padding: 0.4rem 0.6rem;
     border-bottom: 2px solid var(--border); cursor: pointer; white-space: nowrap; }
th:hover { color: var(--accent); }
td { padding: 0.35rem 0.6rem; border-bottom: 1px solid var(--border); }
td.num { text-align: right; font-variant-numeric: tabular-nums; }
td.path { font-family: monospace; font-size: 0.78rem; color: var(--path-color);
          max-width: 360px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
tr:hover td { background: var(--card-bg); }
tr.health-refactor td { background: rgba(239,68,68,0.08); }
tr.health-supervise td { background: rgba(234,179,8,0.08); }
tr.health-refactor:hover td { background: rgba(239,68,68,0.15); }
tr.health-supervise:hover td { background: rgba(234,179,8,0.15); }
footer { margin-top: 2rem; border-top: 1px solid var(--border); padding-top: 0.5rem;
         font-size: 0.75rem; color: var(--muted); }
"""

// ──────── inline JS (sort tables) ────────
private fun js() = """
(function() {
  function sortTable(table, colIdx, asc) {
    const tbody = table.querySelector('tbody');
    const rows = Array.from(tbody.querySelectorAll('tr'));
    rows.sort((a, b) => {
      const ta = a.cells[colIdx].textContent.trim();
      const tb = b.cells[colIdx].textContent.trim();
      const na = parseFloat(ta), nb = parseFloat(tb);
      const cmp = isNaN(na) || isNaN(nb) ? ta.localeCompare(tb) : na - nb;
      return asc ? cmp : -cmp;
    });
    rows.forEach(r => tbody.appendChild(r));
  }
  document.querySelectorAll('table').forEach(table => {
    const ths = table.querySelectorAll('th');
    let lastCol = -1, asc = true;
    ths.forEach((th, i) => {
      th.addEventListener('click', () => {
        asc = lastCol === i ? !asc : true;
        lastCol = i;
        sortTable(table, i, asc);
        ths.forEach((t, j) => t.textContent = t.textContent.replace(/ [▲▼]${'$'}/, '') +
          (j === i ? (asc ? ' ▲' : ' ▼') : ''));
      });
    });
  });
})();
"""

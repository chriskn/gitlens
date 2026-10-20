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
import java.time.temporal.ChronoUnit
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class HtmlReportBuilder {

    fun build(
        snapshot: RepositorySnapshot,
        basicMetrics: BasicMetricsResult,
        ownershipResult: OwnershipResult,
        outputDir: Path,
        bundle3b: AnalysisBundle3b? = null,
        bundle5: AnalysisBundle5? = null,
    ) {
        outputDir.createDirectories()
        outputDir.resolve("report.html").writeText(buildHtml(snapshot, basicMetrics, ownershipResult, bundle3b, bundle5))
    }

    private fun buildHtml(
        snapshot: RepositorySnapshot,
        metrics: BasicMetricsResult,
        ownership: OwnershipResult,
        bundle3b: AnalysisBundle3b?,
        bundle5: AnalysisBundle5? = null,
    ): String = createHTML().html {
        lang = "en"
        head {
            meta(charset = "utf-8")
            meta(name = "viewport", content = "width=device-width, initial-scale=1")
            title("gitlens — ${snapshot.branch} @ ${snapshot.headSha.take(8)}")
            style { unsafe { raw(css()) } }
        }
        body {
            nav {
                div("nav-inner") {
                    span("nav-brand") { +"gitlens" }
                    div("nav-links") {
                        a { href = "#overview"; +"Overview" }
                        a { href = "#files"; +"Files" }
                        a { href = "#authors"; +"Authors" }
                        bundle3b?.commitMessages?.let { a { href = "#commit-insights"; +"Commits" } }
                        bundle3b?.changeCoupling?.let { if (it.pairs.isNotEmpty()) a { href = "#coupling"; +"Coupling" } }
                        bundle3b?.featureFootprint?.let { if (it.features.isNotEmpty()) a { href = "#features"; +"Features" } }
                        bundle5?.hotspots?.let { if (it.hotspots.isNotEmpty()) a { href = "#hotspots"; +"Hotspots" } }
                        bundle5?.bugFixStorms?.let { if (it.storms.isNotEmpty()) a { href = "#bugfix-storms"; +"Bug Storms" } }
                        bundle5?.repeatOffenders?.let { if (it.offenders.isNotEmpty()) a { href = "#repeat-offenders"; +"Repeat Offenders" } }
                        bundle5?.commitRhythm?.let { a { href = "#commit-rhythm"; +"Rhythm" } }
                    }
                }
            }

            main {
                // ── Overview ─────────────────────────────────────────────────
                section("section") {
                    id = "overview"
                    h2 { +"Overview" }
                    p("repo-meta") {
                        code { +"${snapshot.repoPath}" }
                        +" · branch "
                        code { +snapshot.branch }
                        +" · "
                        code { +snapshot.headSha.take(12) }
                    }
                    div("kpi-grid") {
                        kpiCard("Commits", metrics.totalCommits.toString())
                        kpiCard("Authors", metrics.totalAuthors.toString())
                        kpiCard("Files", metrics.fileMetrics.size.toString())
                        kpiCard("Minor contributors", ownership.minorContributorCountRepo.toString(), "< 5% blame lines")
                        bundle3b?.truckFactor?.let { tf ->
                            kpiCard("Truck Factor", tf.projectTruckFactor.toString(), "authors to lose 50% knowledge")
                            kpiCard("Orphan files", tf.orphanFiles.size.toString(), "main author inactive > 12 mo")
                            kpiCard("Knowledge islands", tf.knowledgeIslands.size.toString(), "only 1 lifetime author")
                        }
                        bundle3b?.codeHealth?.let { ch ->
                            kpiCard("Refactor (β)", ch.refactorFiles.size.toString(), "health < 3.0")
                            kpiCard("Supervise (β)", ch.superviseFiles.size.toString(), "health 3.0–6.0")
                        }
                        bundle5?.hotspots?.hotspots?.firstOrNull()?.let {
                            kpiCard("Top hotspot", it.path.substringAfterLast('/'), "score %.1f".format(it.score))
                        }
                        bundle5?.riskPerCommit?.let { rpc ->
                            kpiCard("High-risk commits", rpc.highRiskCount.toString(), "score ≥ 6/10")
                            kpiCard("Avg commit risk", "%.1f".format(rpc.avgRisk), "0–10 scale")
                        }
                        bundle5?.bugFixStorms?.storms?.let { storms ->
                            if (storms.isNotEmpty()) kpiCard("Bug-fix storms", storms.size.toString(), "≥3 fix commits in 30d")
                        }
                        bundle5?.commitRhythm?.let { cr ->
                            kpiCard("Night commits", "%.0f%%".format(cr.nightRatio * 100), "22:00–05:59 UTC")
                            kpiCard("Weekend commits", "%.0f%%".format(cr.weekendRatio * 100))
                        }
                        metrics.repoFirstCommit?.let { kpiCard("First commit", it.toDate()) }
                        metrics.repoLastCommit?.let { kpiCard("Last commit", it.toDate()) }
                    }

                    // Top-5 risk files
                    val riskFiles = metrics.fileMetrics.values
                        .mapNotNull { fm ->
                            val h = bundle3b?.codeHealth?.fileHealth?.get(fm.path)
                            val tf = bundle3b?.truckFactor?.fileFactors?.get(fm.path)
                            val isRisk = h?.healthClass == HealthClass.REFACTOR || tf?.isOrphan == true
                            if (isRisk) Triple(fm, h, tf) else null
                        }
                        .sortedWith(compareBy({ it.second?.score ?: 10.0 }, { -(it.first.totalCommits) }))
                        .take(5)

                    if (riskFiles.isNotEmpty()) {
                        h3 { +"Top Risk Files" }
                        div("risk-list") {
                            riskFiles.forEach { (fm, h, tf) ->
                                div("risk-item") {
                                    span("risk-path") { title = fm.path; +fm.path }
                                    div("risk-tags") {
                                        h?.let { span("badge badge-${it.healthClass.name.lowercase()}") { +it.healthClass.name } }
                                        if (tf?.isOrphan == true) span("badge badge-orphan") { +"ORPHAN" }
                                        if (tf?.isKnowledgeIsland == true) span("badge badge-island") { +"ISLAND" }
                                        if (tf?.hasExpertiseGap == true) span("badge badge-gap") { +"GAP" }
                                        span("risk-meta") { +"${fm.totalCommits} commits" }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Files ─────────────────────────────────────────────────────
                section("section") {
                    id = "files"
                    h2 { +"Files" }
                    div("filter-row") {
                        input(type = InputType.search) {
                            id = "file-search"
                            placeholder = "Filter by path…"
                        }
                        if (bundle3b?.codeHealth != null) {
                            select {
                                id = "health-filter"
                                option { value = ""; +"All health classes" }
                                option { value = "OK"; +"OK" }
                                option { value = "SUPERVISE"; +"Supervise" }
                                option { value = "REFACTOR"; +"Refactor" }
                            }
                        }
                        span("filter-count") { id = "filter-count" }
                    }
                    div("table-wrapper") {
                        table {
                            id = "files-table"
                            attributes["data-paginate"] = "50"
                            thead {
                                tr {
                                    th { +"Path" }
                                    th { +"Commits" }
                                    th { +"Churn" }
                                    th { +"Rel churn" }
                                    th { +"MTBC (d)" }
                                    th { +"Main author" }
                                    th { +"DoA" }
                                    th { +"Maj" }
                                    th { +"Min" }
                                    th { +"Frag" }
                                    bundle3b?.codeHealth?.let { th { +"Health (β)" } }
                                }
                            }
                            tbody {
                                for (fm in metrics.fileMetrics.values.sortedByDescending { it.totalCommits }) {
                                    val own = ownership.fileOwnership[fm.path]
                                    val health = bundle3b?.codeHealth?.fileHealth?.get(fm.path)
                                    val rowCls = when (health?.healthClass) {
                                        HealthClass.REFACTOR -> "health-refactor"
                                        HealthClass.SUPERVISE -> "health-supervise"
                                        else -> ""
                                    }
                                    tr(rowCls) {
                                        attributes["data-health"] = health?.healthClass?.name ?: "OK"
                                        td("path") { title = fm.path; +fm.path }
                                        td("num") { +fm.totalCommits.toString() }
                                        td("num") { +(fm.absChurnAdded + fm.absChurnDeleted).toString() }
                                        td("num") { +"%.2f".format(fm.relChurn) }
                                        td("num") { +(fm.mtbcDays?.let { "%.0f".format(it) } ?: "—") }
                                        td("path small") { +(own?.mainAuthor?.canonical ?: "—") }
                                        td("num") { +"%.2f".format(own?.mainAuthorDoa ?: 0.0) }
                                        td("num") { +(own?.majorContributors?.size ?: 0).toString() }
                                        td("num") { +(own?.minorContributorCount ?: 0).toString() }
                                        td("num") { +"%.2f".format(own?.fragmentation ?: 0.0) }
                                        bundle3b?.codeHealth?.let {
                                            td("num health-score-cell") {
                                                health?.let { h ->
                                                    span("hs-badge hs-${h.healthClass.name.lowercase()}") {
                                                        +"%.1f".format(h.score)
                                                    }
                                                } ?: +"—"
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    div("pagination") { id = "files-pagination" }
                }

                // ── Authors ───────────────────────────────────────────────────
                section("section") {
                    id = "authors"
                    h2 { +"Authors" }
                    val activeCutoff = (metrics.repoLastCommit ?: Instant.now()).minus(365, ChronoUnit.DAYS)
                    div("table-wrapper") {
                        table {
                            id = "authors-table"
                            thead {
                                tr {
                                    th { +"Author ID" }
                                    th { +"Status" }
                                    th { +"Commits" }
                                    th { +"First seen" }
                                    th { +"Last seen" }
                                    th { +"Span (d)" }
                                    bundle3b?.truckFactor?.let { th { +"Owned files" } }
                                    bundle3b?.changeCoupling?.let { th { +"Avg SOC" } }
                                }
                            }
                            tbody {
                                for (author in snapshot.authors.values
                                    .sortedByDescending { metrics.authorMetrics[it.id]?.totalCommits ?: 0 }) {
                                    val am = metrics.authorMetrics[author.id]
                                    val isActive = am?.lastSeen?.isAfter(activeCutoff) == true
                                    val ownedCount = bundle3b?.truckFactor?.fileFactors?.values
                                        ?.count { author.id in it.owners } ?: 0
                                    val avgSoc = bundle3b?.changeCoupling?.let { cc ->
                                        val socs = cc.socByFile.entries
                                            .filter { (path, _) ->
                                                bundle3b.truckFactor.fileFactors[path]?.owners?.contains(author.id) == true
                                            }
                                            .map { it.value }
                                        if (socs.isEmpty()) null else socs.average()
                                    }
                                    tr {
                                        td("mono") { +author.id.canonical }
                                        td {
                                            span("badge ${if (isActive) "badge-active" else "badge-inactive"}") {
                                                +(if (isActive) "active" else "inactive")
                                            }
                                        }
                                        td("num") { +(am?.totalCommits ?: 0).toString() }
                                        td("date") { +(am?.firstSeen?.toDate() ?: "—") }
                                        td("date") { +(am?.lastSeen?.toDate() ?: "—") }
                                        td("num") { +(am?.activeSpanDays?.toString() ?: "—") }
                                        bundle3b?.truckFactor?.let { td("num") { +ownedCount.toString() } }
                                        bundle3b?.changeCoupling?.let {
                                            td("num") { +(avgSoc?.let { "%.2f".format(it) } ?: "—") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Commit insights ───────────────────────────────────────────
                bundle3b?.commitMessages?.let { cm ->
                    section("section") {
                        id = "commit-insights"
                        h2 { +"Commit Message Insights" }
                        div("insights-layout") {
                            if (cm.typeDistribution.isNotEmpty()) {
                                div("donut-wrap") {
                                    unsafe { raw(generateDonut(cm.typeDistribution)) }
                                    div("donut-legend") {
                                        val colors = donutColors()
                                        cm.typeDistribution.entries
                                            .sortedByDescending { it.value }.take(8)
                                            .forEachIndexed { i, (type, count) ->
                                                div("legend-item") {
                                                    span("legend-dot") {
                                                        style = "background:${colors[i % colors.size]}"
                                                    }
                                                    +"$type ($count)"
                                                }
                                            }
                                    }
                                }
                            }
                            div("kpi-grid insights-kpis") {
                                kpiCard("Issue key density", "%.0f%%".format(cm.issueKeyDensity * 100))
                                kpiCard("Hygiene score", "%.0f%%".format(cm.hygieneScore * 100))
                                kpiCard("Big-bang commits", cm.bigBangCount.toString(), "> ${20} files or > ${1000} lines")
                                kpiCard("Breaking changes", cm.breakingChangeCount.toString())
                                kpiCard("Co-authored commits", cm.coAuthoredCommitCount.toString())
                            }
                        }
                    }
                }

                // ── Change coupling ───────────────────────────────────────────
                bundle3b?.changeCoupling?.let { cc ->
                    if (cc.pairs.isNotEmpty()) {
                        section("section") {
                            id = "coupling"
                            h2 { +"Change Coupling" }
                            p("section-sub") {
                                +"Files that frequently change together. Top 20 by max(confidence). "
                                +"${cc.pairs.size} pairs total."
                            }
                            div("table-wrapper") {
                                table {
                                    id = "coupling-table"
                                    thead {
                                        tr {
                                            th { +"File A" }
                                            th { +"File B" }
                                            th { +"Support" }
                                            th { +"Conf A→B" }
                                            th { +"Conf B→A" }
                                            th { +"Lift" }
                                        }
                                    }
                                    tbody {
                                        cc.pairs.take(20).forEach { pair ->
                                            tr {
                                                td("path small") { title = pair.fileA; +pair.fileA }
                                                td("path small") { title = pair.fileB; +pair.fileB }
                                                td("num") { +pair.support.toString() }
                                                td {
                                                    confBar(pair.confidenceAB, "bar-a")
                                                }
                                                td {
                                                    confBar(pair.confidenceBA, "bar-b")
                                                }
                                                td("num") { +"%.2f".format(pair.lift) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Features ──────────────────────────────────────────────────
                bundle3b?.featureFootprint?.let { ff ->
                    if (ff.features.isNotEmpty()) {
                        section("section") {
                            id = "features"
                            h2 { +"Feature Footprint" }
                            p("section-sub") { +"${ff.features.size} features/issue keys found across commits." }
                            div("features-list") {
                                ff.features.sortedByDescending { it.totalCommits }.take(50).forEach { feat ->
                                    details {
                                        summary {
                                            div("feat-row") {
                                                span("feat-key") { +feat.key }
                                                span("badge badge-feature") { +feat.kind }
                                                span("feat-stats") {
                                                    +"${feat.totalCommits} commits · ${feat.authors.size} authors · ${feat.files.size} files"
                                                }
                                                feat.firstTouched?.let { first ->
                                                    feat.lastTouched?.let { last ->
                                                        span("feat-range") { +"${first.toDate()} → ${last.toDate()}" }
                                                    }
                                                }
                                            }
                                        }
                                        div("feat-detail") {
                                            if (feat.modules.isNotEmpty()) {
                                                p { +"Modules: "; code { +feat.modules.joinToString(", ") } }
                                            }
                                            if (feat.files.isNotEmpty()) {
                                                p {
                                                    +"Files: "
                                                    feat.files.take(15).forEach { f ->
                                                        code("feat-file") { +f }
                                                        +" "
                                                    }
                                                    if (feat.files.size > 15) em { +"… +${feat.files.size - 15} more" }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Hotspots ──────────────────────────────────────────────────
                bundle5?.hotspots?.hotspots?.let { hs ->
                    if (hs.isNotEmpty()) {
                        section("section") {
                            id = "hotspots"
                            h2 { +"Hotspots" }
                            p("section-sub") {
                                +"Files ranked by revision frequency × size × recency (180-day decay). Top ${hs.size.coerceAtMost(30)} shown."
                            }
                            div("table-wrapper") {
                                table {
                                    thead { tr {
                                        th { +"File" }
                                        th { +"Score" }
                                        th { +"Revisions" }
                                        th { +"LOC" }
                                        th { +"Days since change" }
                                    }}
                                    tbody {
                                        hs.take(30).forEach { h ->
                                            tr {
                                                td("path") { title = h.path; +h.path }
                                                td("num") { +"%.2f".format(h.score) }
                                                td("num") { +h.revisions.toString() }
                                                td("num") { +h.loc.toString() }
                                                td("num") { +(h.daysSinceLastChange?.toString() ?: "—") }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Bug-fix storms ────────────────────────────────────────────
                bundle5?.bugFixStorms?.storms?.let { storms ->
                    if (storms.isNotEmpty()) {
                        section("section") {
                            id = "bugfix-storms"
                            h2 { +"Bug-Fix Storms" }
                            p("section-sub") {
                                +"Files hit by ≥3 fix-commits within a 30-day window. ${storms.size} files affected."
                            }
                            div("table-wrapper") {
                                table {
                                    thead { tr {
                                        th { +"File" }
                                        th { +"Storms" }
                                        th { +"Total fix commits" }
                                    }}
                                    tbody {
                                        storms.take(50).forEach { s ->
                                            tr {
                                                td("path") { title = s.path; +s.path }
                                                td("num") { +s.stormCount.toString() }
                                                td("num") { +s.totalFixCommits.toString() }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Repeat offenders ──────────────────────────────────────────
                bundle5?.repeatOffenders?.offenders?.let { offs ->
                    if (offs.isNotEmpty()) {
                        section("section") {
                            id = "repeat-offenders"
                            h2 { +"Repeat Offenders" }
                            p("section-sub") {
                                +"Files where a high share of commits are bug-fixes (min 3 total commits). Top ${offs.size.coerceAtMost(30)} shown."
                            }
                            div("table-wrapper") {
                                table {
                                    thead { tr {
                                        th { +"File" }
                                        th { +"Fix commits" }
                                        th { +"Total commits" }
                                        th { +"Fix ratio" }
                                    }}
                                    tbody {
                                        offs.take(30).forEach { o ->
                                            tr {
                                                td("path") { title = o.path; +o.path }
                                                td("num") { +o.fixCommits.toString() }
                                                td("num") { +o.totalCommits.toString() }
                                                td("num") {
                                                    span("badge ${if (o.fixRatio >= 0.5) "badge-refactor" else "badge-supervise"}") {
                                                        +"%.0f%%".format(o.fixRatio * 100)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // ── Commit rhythm ─────────────────────────────────────────────
                bundle5?.commitRhythm?.let { cr ->
                    section("section") {
                        id = "commit-rhythm"
                        h2 { +"Commit Rhythm" }
                        div("kpi-grid") {
                            kpiCard("Night commits", "%.0f%%".format(cr.nightRatio * 100), "22:00–05:59 UTC")
                            kpiCard("Weekend commits", "%.0f%%".format(cr.weekendRatio * 100), "Sat + Sun UTC")
                            kpiCard("Authors tracked", cr.authorRhythms.size.toString())
                        }
                        if (cr.authorRhythms.isNotEmpty()) {
                            h3 { +"Per-author rhythm (top 20 by commits)" }
                            div("table-wrapper") {
                                table {
                                    thead { tr {
                                        th { +"Author" }
                                        th { +"Commits" }
                                        th { +"Night" }
                                        th { +"Weekend" }
                                        th { +"Peak hour (UTC)" }
                                    }}
                                    tbody {
                                        cr.authorRhythms.take(20).forEach { ar ->
                                            val nightPct = if (ar.totalCommits > 0)
                                                ar.nightCommits * 100.0 / ar.totalCommits else 0.0
                                            val wePct = if (ar.totalCommits > 0)
                                                ar.weekendCommits * 100.0 / ar.totalCommits else 0.0
                                            tr {
                                                td("mono") { +ar.authorId.canonical }
                                                td("num") { +ar.totalCommits.toString() }
                                                td("num") { +"%.0f%%".format(nightPct) }
                                                td("num") { +"%.0f%%".format(wePct) }
                                                td("num") { +"%02d:00".format(ar.peakHour) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            footer {
                p { +"Generated by gitlens v0.1.0 · ${Instant.now().toDate()} · ${snapshot.repoPath}" }
            }
            script { unsafe { raw(js()) } }
        }
    }

    // ── Small DSL helpers ──────────────────────────────────────────────────────

    private fun FlowContent.kpiCard(label: String, value: String, sub: String? = null) = div("kpi-card") {
        span("kpi-value") { +value }
        span("kpi-label") { +label }
        sub?.let { span("kpi-sub") { +it } }
    }

    private fun FlowContent.confBar(conf: Double, cls: String) {
        div("bar-wrap") {
            div("bar-fill $cls") { style = "width:${"%.0f".format(conf * 100)}%" }
            span("bar-label") { +"${"%.0f".format(conf * 100)}%" }
        }
    }

    private fun FlowContent.section(classes: String, block: SECTION.() -> Unit) =
        SECTION(attributesMapOf("class", classes), consumer).visit(block)

    private fun Instant.toDate(): String =
        DateTimeFormatter.ISO_LOCAL_DATE.withZone(ZoneOffset.UTC).format(this)

    // ── Donut chart (server-side SVG) ─────────────────────────────────────────

    private fun donutColors() = listOf(
        "#4a90d9", "#43b27f", "#e8a838", "#e85555",
        "#9b59b6", "#1abc9c", "#e67e22", "#7f8c8d",
    )

    private fun generateDonut(types: Map<String, Int>): String {
        if (types.isEmpty()) return ""
        val total = types.values.sum().toDouble()
        val colors = donutColors()
        val sorted = types.entries.sortedByDescending { it.value }.take(8)
        val cx = 100.0; val cy = 100.0; val r = 78.0; val ri = 46.0
        var angle = -PI / 2
        val sb = StringBuilder()
        sb.append("""<svg class="donut-svg" viewBox="0 0 200 200" xmlns="http://www.w3.org/2000/svg" role="img">""")

        sorted.forEachIndexed { i, (_, count) ->
            val sweep = (2 * PI * count / total).coerceAtMost(2 * PI - 0.001)
            val end = angle + sweep
            val large = if (sweep > PI) 1 else 0
            val x1 = cx + r * cos(angle); val y1 = cy + r * sin(angle)
            val x2 = cx + r * cos(end);   val y2 = cy + r * sin(end)
            val x3 = cx + ri * cos(end);  val y3 = cy + ri * sin(end)
            val x4 = cx + ri * cos(angle); val y4 = cy + ri * sin(angle)
            sb.append("""<path d="M ${f(x1)} ${f(y1)} A $r $r 0 $large 1 ${f(x2)} ${f(y2)} L ${f(x3)} ${f(y3)} A $ri $ri 0 $large 0 ${f(x4)} ${f(y4)} Z" fill="${colors[i % colors.size]}"/>""")
            angle = end
        }

        val top = sorted.firstOrNull()
        val topPct = top?.let { (it.value / total * 100).toInt() } ?: 0
        sb.append("""<text x="${cx}" y="97" text-anchor="middle" font-size="13" font-weight="600" fill="currentColor">${top?.key ?: ""}</text>""")
        sb.append("""<text x="${cx}" y="113" text-anchor="middle" font-size="11" fill="#888">${topPct}%</text>""")
        sb.append("</svg>")
        return sb.toString()
    }

    private fun f(d: Double) = "%.2f".format(d)
}

// ──────────── CSS ─────────────────────────────────────────────────────────────

private fun css() = """
:root {
  --bg:#ffffff;--fg:#111827;--accent:#2563eb;--accent2:#059669;
  --card-bg:#f9fafb;--border:#e5e7eb;--muted:#6b7280;
  --path-color:#4338ca;
  --nav-bg:#ffffff;--nav-fg:#374151;--nav-border:#e5e7eb;
  --health-ok:#15803d;--health-sup:#b45309;--health-ref:#b91c1c;
  --thead-bg:#f3f4f6;
  font-size:16px;
}
@media(prefers-color-scheme:dark){
  :root:not([data-theme="light"]){
    --bg:#0f172a;--fg:#e2e8f0;--accent:#60a5fa;--accent2:#34d399;
    --card-bg:#1e293b;--border:#334155;--muted:#94a3b8;
    --path-color:#818cf8;--nav-bg:#1e293b;--nav-fg:#e2e8f0;--nav-border:#334155;
    --health-ok:#4ade80;--health-sup:#fbbf24;--health-ref:#f87171;--thead-bg:#1e293b;
  }
}
:root[data-theme="dark"]{
  --bg:#0f172a;--fg:#e2e8f0;--accent:#60a5fa;--accent2:#34d399;
  --card-bg:#1e293b;--border:#334155;--muted:#94a3b8;
  --path-color:#818cf8;--nav-bg:#1e293b;--nav-fg:#e2e8f0;--nav-border:#334155;
  --health-ok:#4ade80;--health-sup:#fbbf24;--health-ref:#f87171;--thead-bg:#1e293b;
}
*{box-sizing:border-box;margin:0;padding:0}
body{font-family:system-ui,sans-serif;background:var(--bg);color:var(--fg);line-height:1.6}
a{color:var(--accent);text-decoration:none}
code{font-family:monospace;font-size:.85em;background:var(--card-bg);padding:.1em .35em;
     border-radius:3px;border:1px solid var(--border)}

/* Nav — light with bottom border */
nav{background:var(--nav-bg);position:sticky;top:0;z-index:100;
    border-bottom:1px solid var(--nav-border);box-shadow:0 1px 4px rgba(0,0,0,.06)}
.nav-inner{max-width:1400px;margin:0 auto;padding:.55rem 1rem;
           display:flex;align-items:center;gap:1.5rem}
.nav-brand{font-weight:700;font-size:1.05rem;color:var(--accent);letter-spacing:.03em}
.nav-links{display:flex;gap:.25rem;flex-wrap:wrap}
.nav-links a{color:var(--nav-fg);font-size:.85rem;padding:.3rem .6rem;
             border-radius:5px;transition:.15s}
.nav-links a:hover{background:var(--card-bg);color:var(--accent)}

/* Sections */
main{max-width:1400px;margin:0 auto;padding:1.5rem 1rem}
.section{margin-bottom:2.5rem;scroll-margin-top:56px}
h2{font-size:1.15rem;font-weight:600;color:var(--fg);margin-bottom:.8rem;padding-bottom:.4rem;
   border-bottom:2px solid var(--border)}
h3{font-size:.95rem;font-weight:600;margin:.8rem 0 .4rem;color:var(--fg)}
.repo-meta{font-size:.83rem;color:var(--muted);margin-bottom:1rem}
.section-sub{font-size:.83rem;color:var(--muted);margin-bottom:.6rem}

/* KPI cards */
.kpi-grid{display:flex;flex-wrap:wrap;gap:.6rem;margin-bottom:1rem}
.kpi-card{background:var(--card-bg);border:1px solid var(--border);border-radius:8px;
          padding:.65rem .9rem;min-width:120px;display:flex;flex-direction:column}
.kpi-value{font-size:1.4rem;font-weight:700;color:var(--accent);line-height:1.2}
.kpi-label{font-size:.73rem;color:var(--muted);margin-top:.15rem}
.kpi-sub{font-size:.67rem;color:var(--muted);margin-top:.1rem;font-style:italic}

/* Risk list */
.risk-list{display:flex;flex-direction:column;gap:.4rem;margin-bottom:.5rem}
.risk-item{background:var(--card-bg);border:1px solid var(--border);
           border-left:3px solid var(--health-ref);border-radius:6px;
           padding:.5rem .8rem;display:flex;flex-direction:column;gap:.25rem}
.risk-path{font-family:monospace;font-size:.8rem;color:var(--path-color);
           overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.risk-tags{display:flex;gap:.4rem;align-items:center;flex-wrap:wrap}
.risk-meta{font-size:.75rem;color:var(--muted)}

/* Badges */
.badge{display:inline-block;padding:.15rem .5rem;border-radius:999px;
       font-size:.7rem;font-weight:600;letter-spacing:.02em;white-space:nowrap}
.badge-ok{background:#dcfce7;color:var(--health-ok);border:1px solid #bbf7d0}
.badge-supervise{background:#fef9c3;color:var(--health-sup);border:1px solid #fde047}
.badge-refactor{background:#fee2e2;color:var(--health-ref);border:1px solid #fca5a5}
.badge-active{background:#dcfce7;color:var(--health-ok);border:1px solid #bbf7d0}
.badge-inactive{background:#f3f4f6;color:var(--muted);border:1px solid var(--border)}
.badge-orphan{background:#fee2e2;color:var(--health-ref);border:1px solid #fca5a5}
.badge-island{background:#f3e8ff;color:#7c3aed;border:1px solid #d8b4fe}
.badge-gap{background:#fef9c3;color:var(--health-sup);border:1px solid #fde047}
.badge-feature{background:#eff6ff;color:var(--accent);border:1px solid #bfdbfe}

/* Health-score cell badges */
.hs-badge{display:inline-block;padding:.15rem .45rem;border-radius:4px;
          font-size:.78rem;font-weight:600;font-variant-numeric:tabular-nums}
.hs-ok{background:#dcfce7;color:var(--health-ok)}
.hs-supervise{background:#fef9c3;color:var(--health-sup)}
.hs-refactor{background:#fee2e2;color:var(--health-ref)}

/* Filter row */
.filter-row{display:flex;gap:.5rem;align-items:center;flex-wrap:wrap;margin-bottom:.6rem}
.filter-row input[type=search]{padding:.35rem .65rem;border:1px solid var(--border);
  border-radius:6px;background:var(--bg);color:var(--fg);font-size:.85rem;
  min-width:220px;outline-offset:1px}
.filter-row input[type=search]:focus{outline:2px solid var(--accent);border-color:var(--accent)}
.filter-row select{padding:.35rem .5rem;border:1px solid var(--border);
  border-radius:6px;background:var(--bg);color:var(--fg);font-size:.85rem}
.filter-count{font-size:.8rem;color:var(--muted)}

/* Tables — self-scrolling box so sticky thead at top:0 works correctly */
.table-wrapper{overflow:auto;max-height:min(72vh,680px);
               border:1px solid var(--border);border-radius:8px;margin-bottom:.5rem}
table{border-collapse:collapse;width:100%;font-size:.82rem}
thead{position:sticky;top:0;z-index:2}
th{background:var(--thead-bg);text-align:left;padding:.5rem .65rem;
   border-bottom:2px solid var(--border);cursor:pointer;white-space:nowrap;
   user-select:none;font-weight:600;font-size:.8rem;color:var(--muted)}
th:hover{color:var(--accent)}
td{padding:.35rem .65rem;border-bottom:1px solid var(--border)}
td:last-child,th:last-child{border-right:none}
td.num{text-align:right;font-variant-numeric:tabular-nums;font-size:.8rem}
td.path{font-family:monospace;font-size:.76rem;color:var(--path-color);
        max-width:320px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
td.small{font-size:.77rem}
td.mono{font-family:monospace;font-size:.82rem}
td.date{font-size:.79rem}
tr:last-child td{border-bottom:none}
tbody tr:hover td{background:var(--card-bg)}
tr.health-refactor td{background:#fff5f5}
tr.health-supervise td{background:#fffbeb}
tr.health-refactor:hover td{background:#fee2e2}
tr.health-supervise:hover td{background:#fef3c7}

/* Pagination */
.pagination{display:flex;align-items:center;gap:.5rem;margin-top:.5rem;flex-wrap:wrap}
.pg-btn{padding:.3rem .75rem;border:1px solid var(--border);border-radius:6px;
        background:var(--bg);color:var(--fg);cursor:pointer;font-size:.82rem}
.pg-btn:hover:not(:disabled){background:var(--accent);color:#fff;border-color:var(--accent)}
.pg-btn:disabled{opacity:.35;cursor:default}
.pg-info{font-size:.82rem;color:var(--muted)}

/* Commit insights */
.insights-layout{display:flex;gap:1.5rem;flex-wrap:wrap;align-items:flex-start}
.donut-wrap{display:flex;gap:1rem;align-items:center;flex-wrap:wrap}
.donut-svg{width:140px;height:140px;flex-shrink:0}
.donut-legend{display:flex;flex-direction:column;gap:.3rem;font-size:.8rem}
.legend-item{display:flex;align-items:center;gap:.4rem}
.legend-dot{width:10px;height:10px;border-radius:50%;flex-shrink:0}
.insights-kpis{align-self:center}

/* Confidence bars */
.bar-wrap{display:flex;align-items:center;gap:.4rem;min-width:90px}
.bar-fill{height:7px;border-radius:4px;background:var(--accent);min-width:2px}
.bar-fill.bar-b{background:var(--accent2)}
.bar-label{font-size:.75rem;color:var(--muted);white-space:nowrap;
           font-variant-numeric:tabular-nums}

/* Features */
.features-list{display:flex;flex-direction:column;gap:.3rem}
details{background:var(--bg);border:1px solid var(--border);border-radius:7px;overflow:hidden}
summary{padding:.55rem .9rem;cursor:pointer;list-style:none;display:block;
        background:var(--card-bg)}
summary::-webkit-details-marker{display:none}
summary::before{content:"▶";font-size:.65rem;margin-right:.5rem;display:inline-block;
                transition:transform .2s;color:var(--muted)}
details[open] summary::before{transform:rotate(90deg)}
summary:hover{background:var(--border)}
.feat-row{display:flex;gap:.6rem;align-items:center;flex-wrap:wrap}
.feat-key{font-weight:600;font-family:monospace;font-size:.88rem}
.feat-stats{font-size:.8rem;color:var(--muted)}
.feat-range{font-size:.78rem;color:var(--muted)}
.feat-detail{padding:.5rem .9rem .7rem 1.9rem;font-size:.83rem;
             border-top:1px solid var(--border);display:flex;flex-direction:column;gap:.3rem}
.feat-file{margin-right:.2rem}
em{color:var(--muted);font-size:.85em}

footer{border-top:1px solid var(--border);padding:.75rem 1rem;
       font-size:.75rem;color:var(--muted);margin-top:2rem;background:var(--card-bg)}
"""

// ──────────── JavaScript ──────────────────────────────────────────────────────

private fun js() = """
(function() {
  // ── Sort ─────────────────────────────────────────────────────────────────
  function cellVal(td) {
    var t = td.textContent.trim().replace(/[%,]/g,'');
    var n = parseFloat(t);
    return isNaN(n) ? t : n;
  }
  function sortTable(table, col, asc) {
    var tbody = table.querySelector('tbody');
    var rows = Array.from(tbody.querySelectorAll('tr'));
    rows.sort(function(a,b){
      var va=cellVal(a.cells[col]), vb=cellVal(b.cells[col]);
      var cmp=(typeof va==='number'&&typeof vb==='number') ? va-vb : String(va).localeCompare(String(vb));
      return asc?cmp:-cmp;
    });
    rows.forEach(function(r){tbody.appendChild(r);});
  }
  document.querySelectorAll('table').forEach(function(tbl) {
    var ths=tbl.querySelectorAll('th'), lastCol=-1, asc=true;
    ths.forEach(function(th,i){
      th.addEventListener('click',function(){
        asc = lastCol===i ? !asc : true; lastCol=i;
        sortTable(tbl,i,asc);
        ths.forEach(function(t,j){
          t.textContent=t.textContent.replace(/ [▲▼]${'$'}/,'')+(j===i?(asc?' ▲':' ▼'):'');
        });
        if(tbl.id==='files-table') renderPg();
      });
    });
  });

  // ── Files filter + pagination ─────────────────────────────────────────────
  var ftbl = document.getElementById('files-table');
  if (!ftbl) return;
  var PAGE = parseInt(ftbl.dataset.paginate||'50');
  var page = 0;
  var F_HIDDEN = 'f-hidden';

  function allRows() { return Array.from(ftbl.querySelectorAll('tbody tr')); }
  function visRows() { return allRows().filter(function(r){return !r.classList.contains(F_HIDDEN);}); }

  function applyFilter() {
    var q=(document.getElementById('file-search')||{}).value||'';
    q=q.toLowerCase();
    var hf=(document.getElementById('health-filter')||{}).value||'';
    var n=0;
    allRows().forEach(function(row){
      var pathOk = !q || row.cells[0].textContent.toLowerCase().includes(q);
      var healthOk = !hf || (row.dataset.health||'')=== hf;
      if(pathOk && healthOk){row.classList.remove(F_HIDDEN);n++;}
      else{row.classList.add(F_HIDDEN);row.style.display='none';}
    });
    var el=document.getElementById('filter-count');
    if(el) el.textContent=n+' file'+(n!==1?'s':'');
    page=0;
    renderPg();
  }

  function renderPg() {
    var rows=visRows();
    var total=rows.length;
    var pages=Math.max(1,Math.ceil(total/PAGE));
    if(page>=pages) page=pages-1;
    rows.forEach(function(r,i){
      r.style.display=(i>=page*PAGE && i<(page+1)*PAGE)?'':'none';
    });
    var pg=document.getElementById('files-pagination');
    if(!pg) return;
    pg.innerHTML='';
    if(pages<=1) return;
    var s=page*PAGE+1, e=Math.min((page+1)*PAGE,total);
    function btn(txt,dis,fn){
      var b=document.createElement('button');
      b.className='pg-btn';b.textContent=txt;b.disabled=dis;
      if(!dis) b.addEventListener('click',fn);
      return b;
    }
    var info=document.createElement('span');
    info.className='pg-info';
    info.textContent=s+'–'+e+' of '+total;
    pg.appendChild(btn('← Prev',page===0,function(){page--;renderPg();}));
    pg.appendChild(info);
    pg.appendChild(btn('Next →',page>=pages-1,function(){page++;renderPg();}));
  }

  var fs=document.getElementById('file-search');
  var hf=document.getElementById('health-filter');
  if(fs) fs.addEventListener('input',applyFilter);
  if(hf) hf.addEventListener('change',applyFilter);
  applyFilter();
})();
"""

package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.InsightResults
import com.github.chriskn.gitlens.model.WorkInsightResults
import com.github.chriskn.gitlens.pipeline.BlameStage
import com.github.chriskn.gitlens.pipeline.FilterStage
import com.github.chriskn.gitlens.pipeline.IndexStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.pipeline.WindowStage

/** A step given by its body; the insight steps are too small for a class each. */
private class InsightStep<T : Any>(
    override val name: String,
    override val produces: ResultKey<T>,
    override val needs: Set<ResultKey<*>>,
    private val body: (Results) -> T,
) : Step<T> {
    override fun run(results: Results): T = body(results)
}

/**
 * The steps of the insights that are enabled: one step per insight, the shared ones (ownership, work context, churn
 * base) once, and a last step that collects the rows in [InsightResults]. A disabled insight has no step, so its input
 * is not computed. The order of the list is the order in which the steps run; the needs of a step are checked by the
 * pipeline, so `history_risk_score` after `ownership_doa` follows from its inputs and not from a hand-made chain.
 */
// one factory function per insight; the list is the catalogue of the insights
@Suppress("TooManyFunctions")
object InsightSteps {

    private val WORK = setOf("commit_risk", "commit_messages", "features", "authors", "author_graphs")

    /** True when a step of the blame chain is needed: both ownership insights read the blame. */
    fun needsBlame(enabled: Set<String>): Boolean = "ownership_doa" in enabled || "history_risk_score" in enabled

    fun of(enabled: Set<String>): List<Step<*>> = buildList {
        if (needsBlame(enabled)) add(ownership())
        if ("history_risk_score" in enabled) add(historyRisk())
        if (enabled.any { it in WORK }) add(workContext())
        if ("churn_size" in enabled || "commit_risk" in enabled) add(churnBase())
        if ("commit_risk" in enabled) add(commitRisk())
        if ("churn_size" in enabled) add(churnSize("commit_risk" in enabled))
        if ("repeat_offenders" in enabled) add(repeatOffenders())
        if ("bugfix_storms" in enabled) add(bugfixStorms())
        if ("commit_messages" in enabled) add(commitMessages())
        if ("features" in enabled) add(features())
        if ("authors" in enabled) add(authors())
        if ("author_graphs" in enabled) add(authorGraphs())
        add(collect(enabled))
    }

    private fun ownership() = InsightStep(
        "Ownership",
        InsightStage.OWNERSHIP,
        setOf(
            RunInput.SETTINGS,
            FilterStage.FILTERED,
            WindowStage.WINDOW,
            IndexStage.SOURCES,
            MetricsStage.FACTS,
            BlameStage.TEXT_FILES,
            BlameStage.BLAME_BY_AUTHOR
        ),
    ) { r ->
        val files = r[IndexStage.SOURCES].files
        val sourcePaths = files.map { it.path }.toSet()
        val elements = files.map { OwnershipElement(it.classFqn, it.packageName, it.path) } +
            r[BlameStage.TEXT_FILES].filter { it !in sourcePaths }.map { OwnershipElement(it, "", it) }
        OwnershipInsight(r[RunInput.SETTINGS], r[FilterStage.FILTERED].commits, r[WindowStage.WINDOW].end)
            .analyze(elements, r[MetricsStage.FACTS], r[BlameStage.BLAME_BY_AUTHOR].lines)
    }

    private fun historyRisk() = InsightStep(
        "HistoryRisk",
        InsightStage.HISTORY_RISK,
        setOf(RunInput.SETTINGS, IndexStage.SOURCES, MetricsStage.FACTS, InsightStage.OWNERSHIP),
    ) { r ->
        HistoryRiskInsight(r[RunInput.SETTINGS])
            .analyze(
                r[IndexStage.SOURCES].files,
                r[MetricsStage.FACTS],
                r[InsightStage.OWNERSHIP].rows.associateBy { it.classFqn }
            )
    }

    private fun workContext() = InsightStep(
        "WorkContext",
        InsightStage.WORK_CONTEXT,
        setOf(RunInput.SETTINGS, FilterStage.FILTERED, IndexStage.SOURCES, MetricsStage.FACTS, WindowStage.WINDOW),
    ) { r ->
        WorkContext(
            r[RunInput.SETTINGS],
            r[FilterStage.FILTERED].commits,
            r[IndexStage.SOURCES].files,
            r[MetricsStage.FACTS],
            r[WindowStage.WINDOW].end
        )
    }

    private fun churnBase() = InsightStep(
        "ChurnBase",
        InsightStage.CHURN_BASE,
        setOf(RunInput.SETTINGS, WindowStage.WINDOW, IndexStage.SOURCES, MetricsStage.FACTS),
    ) { r ->
        ChurnSizeInsight(
            r[RunInput.SETTINGS],
            r[WindowStage.WINDOW].end
        ).analyze(r[IndexStage.SOURCES].files, r[MetricsStage.FACTS])
    }

    private fun commitRisk() = InsightStep(
        "CommitRisk",
        InsightStage.COMMIT_RISK,
        setOf(InsightStage.WORK_CONTEXT, InsightStage.CHURN_BASE),
    ) { r -> CommitRiskInsight(r[InsightStage.WORK_CONTEXT], r[InsightStage.CHURN_BASE]).analyze() }

    private fun churnSize(withRisk: Boolean) = InsightStep(
        "ChurnSize",
        InsightStage.CHURN_SIZE,
        if (withRisk) {
            setOf(
                InsightStage.WORK_CONTEXT,
                InsightStage.CHURN_BASE,
                InsightStage.COMMIT_RISK
            )
        } else {
            setOf(InsightStage.CHURN_BASE)
        },
    ) { r ->
        if (withRisk) {
            withRiskAggregates(
                r[InsightStage.WORK_CONTEXT],
                r[InsightStage.CHURN_BASE],
                r[InsightStage.COMMIT_RISK]
            )
        } else {
            r[InsightStage.CHURN_BASE]
        }
    }

    private fun repeatOffenders() = InsightStep(
        "RepeatOffenders",
        InsightStage.REPEAT_OFFENDERS,
        setOf(RunInput.SETTINGS, IndexStage.SOURCES, MetricsStage.FACTS),
    ) { r -> RepeatOffendersInsight(r[RunInput.SETTINGS]).analyze(r[IndexStage.SOURCES].files, r[MetricsStage.FACTS]) }

    private fun bugfixStorms() = InsightStep(
        "BugfixStorms",
        InsightStage.BUGFIX_STORMS,
        setOf(RunInput.SETTINGS, WindowStage.WINDOW, IndexStage.SOURCES, MetricsStage.FACTS),
    ) { r ->
        BugfixStormsInsight(
            r[RunInput.SETTINGS],
            r[WindowStage.WINDOW].end
        ).analyze(r[IndexStage.SOURCES].files, r[MetricsStage.FACTS])
    }

    private fun commitMessages() = InsightStep(
        "CommitMessages",
        InsightStage.COMMIT_MESSAGES,
        setOf(InsightStage.WORK_CONTEXT),
    ) { r -> CommitMessagesInsight(r[InsightStage.WORK_CONTEXT]).analyze() }

    private fun features() = InsightStep(
        "Features",
        InsightStage.FEATURES,
        setOf(InsightStage.WORK_CONTEXT),
    ) { r -> FeaturesInsight(r[InsightStage.WORK_CONTEXT]).analyze().let { FeatureRows(it.first, it.second) } }

    private fun authors() = InsightStep(
        "Authors",
        InsightStage.AUTHORS,
        setOf(InsightStage.WORK_CONTEXT),
    ) { r -> AuthorsInsight(r[InsightStage.WORK_CONTEXT]).analyze() }

    private fun authorGraphs() = InsightStep(
        "AuthorGraphs",
        InsightStage.AUTHOR_GRAPHS,
        setOf(InsightStage.WORK_CONTEXT),
    ) { r ->
        val graphs = AuthorGraphsInsight(r[InsightStage.WORK_CONTEXT], r[InsightStage.WORK_CONTEXT].facts.paths)
        AuthorGraphRows(graphs.edges(), graphs.crossOwner(), graphs.lateNight())
    }

    /** The insight names that [collect] gathers, with the stage that produces each, in the order of the contract. */
    private val COLLECTED: Map<String, ResultKey<*>> = linkedMapOf(
        "ownership_doa" to InsightStage.OWNERSHIP,
        "history_risk_score" to InsightStage.HISTORY_RISK,
        "churn_size" to InsightStage.CHURN_SIZE,
        "repeat_offenders" to InsightStage.REPEAT_OFFENDERS,
        "bugfix_storms" to InsightStage.BUGFIX_STORMS,
        "commit_risk" to InsightStage.COMMIT_RISK,
        "commit_messages" to InsightStage.COMMIT_MESSAGES,
        "features" to InsightStage.FEATURES,
        "authors" to InsightStage.AUTHORS,
        "author_graphs" to InsightStage.AUTHOR_GRAPHS,
    )

    /** Collects the rows of the enabled insights; the others stay null, which keeps them out of `insights_run`. */
    private fun collect(enabled: Set<String>): Step<InsightResults> {
        val needs = COLLECTED.filterKeys { it in enabled }.values.toSet()
        return InsightStep("CollectInsights", InsightStage.INSIGHTS, needs) { r ->
            fun <T : Any> pick(name: String, key: ResultKey<T>): T? = if (name in enabled) r[key] else null
            val features = pick("features", InsightStage.FEATURES)
            val graphs = pick("author_graphs", InsightStage.AUTHOR_GRAPHS)
            val ownership = pick("ownership_doa", InsightStage.OWNERSHIP)
            InsightResults(
                work = WorkInsightResults(
                    commitMessages = pick("commit_messages", InsightStage.COMMIT_MESSAGES),
                    commitRisk = pick("commit_risk", InsightStage.COMMIT_RISK),
                    features = features?.features,
                    featureClasses = features?.classes,
                    authors = pick("authors", InsightStage.AUTHORS),
                    authorEdges = graphs?.edges,
                    crossOwnerChanges = graphs?.crossOwner,
                    lateNight = graphs?.lateNight,
                ),
                ownershipDoa = ownership?.rows,
                truckFactor = ownership?.truckFactors,
                historyRisk = pick("history_risk_score", InsightStage.HISTORY_RISK),
                churnSize = pick("churn_size", InsightStage.CHURN_SIZE),
                repeatOffenders = pick("repeat_offenders", InsightStage.REPEAT_OFFENDERS),
                bugfixStorms = pick("bugfix_storms", InsightStage.BUGFIX_STORMS),
            )
        }
    }
}

package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.anonymizer.Pseudonymizer
import com.github.chriskn.gitlens.anonymizer.SaltStore
import com.github.chriskn.gitlens.model.CachedHistory
import com.github.chriskn.gitlens.model.LoadedHistory
import com.github.chriskn.gitlens.model.MappingRow
import com.github.chriskn.gitlens.pipeline.HistoryStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.pipeline.WindowStage

/**
 * `Read → Message features → Mailmap → Anonymize`, or the snapshot cache. It is one step because the cache holds the
 * history only after the anonymization (D26); splitting it would change the cache key.
 */
class LoadHistoryStep(private val toolVersion: String, private val schemaVersion: Int) : Step<LoadedHistory> {
    override val name = "LoadHistory"
    override val produces: ResultKey<LoadedHistory> = HistoryStage.LOADED
    override val needs: Set<ResultKey<*>> = setOf(
        RunInput.SETTINGS,
        RunInput.PARAMETERS,
        RunInput.WARNINGS,
        WindowStage.WINDOW
    )

    override fun run(results: Results): LoadedHistory {
        val settings = results[RunInput.SETTINGS]
        val options = results[RunInput.PARAMETERS]
        val warnings = results[RunInput.WARNINGS]
        val sha = results[WindowStage.WINDOW].sha
        val window = results[WindowStage.WINDOW].readWindow

        val mode = settings.anonymize.mode
        val salt = if (mode == "off") {
            null
        } else {
            SaltStore.load(
                settings.anonymize.saltFile,
                options.input,
                options.output
            )
        }
        val saltId = salt?.let { SaltStore.id(it) }
        if (options.writeMapping && mode == "off") warnings += "--write-mapping has no effect with --anonymize off."

        val key = CacheKey.of(
            toolVersion,
            schemaVersion,
            options.input,
            sha,
            window,
            settings,
            CacheKey.mailmapHash(options.input),
            saltId
        )
        val cache = SnapshotCache(options.cacheDir) { warnings += it }
        // The mapping holds real names, so a run that must write it reads fresh and never stores names in the cache.
        val cached = if (options.noCache || (options.writeMapping && mode != "off")) null else cache.load(key)
        var mapping: List<MappingRow> = emptyList()
        val history = cached ?: run {
            val processes = settings.analysis.readProcesses ?: minOf(Runtime.getRuntime().availableProcessors(), MAX_READ_PROCESSES)
            val raw = GitLogReader(options.input).read(sha, window, settings.filters.ignoreMergeCommits, processes)
            val commits = HistoryBuilder(options.input, settings).build(raw.commits)
            val anonymized = if (salt == null) null else Pseudonymizer(mode, salt).apply(commits)
            mapping = anonymized?.mapping.orEmpty()
            CachedHistory(anonymized?.commits ?: commits, raw.totalCommits, raw.mergeCommits, raw.shallow)
                .also { if (!options.noCache) cache.store(key, it) }
        }
        if (history.shallow) {
            warnings += "The repository is a shallow clone: the history before the clone depth is " +
                "missing."
        }
        return LoadedHistory(history, mapping, saltId)
    }
}

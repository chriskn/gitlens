package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.anonymizer.Anonymized
import com.github.chriskn.gitlens.anonymizer.Pseudonymizer
import com.github.chriskn.gitlens.anonymizer.SaltStore
import com.github.chriskn.gitlens.config.Settings
import com.github.chriskn.gitlens.model.CachedHistory
import com.github.chriskn.gitlens.model.HistoryCommit
import com.github.chriskn.gitlens.model.LoadedHistory
import com.github.chriskn.gitlens.model.MappingRow
import com.github.chriskn.gitlens.model.RunParameters
import com.github.chriskn.gitlens.model.Warnings
import com.github.chriskn.gitlens.pipeline.HistoryStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.pipeline.WindowStage

/**
 * `Read → Message features → Mailmap → Anonymize`, or the snapshot cache. It is one step because the cache holds the
 * history only after the anonymization; splitting it would change the cache key.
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
        val salt = loadSalt(settings, options, warnings)
        val saltId = salt?.let { SaltStore.id(it) }

        val key = CacheKey.of(
            ToolVersion(toolVersion, schemaVersion),
            HistorySource(options.input, sha, window),
            settings,
            ReaderEnvironment(
                CacheKey.mailmapHash(options.input),
                GitCli.versionLine(),
                CacheKey.shallowHash(options.input),
                CacheKey.localHash(options.input)
            ),
            saltId
        )
        val cache = SnapshotCache(options.cacheDir) { warnings += it }
        // The mapping holds real names, so a run that must write it reads fresh and never stores names in the cache.
        val cached = if (options.noCache || (options.writeMapping && mode != "off")) null else cache.load(key)
        var mapping: List<MappingRow> = emptyList()
        val history = cached ?: run {
            val processes = settings.readProcessCount()
            val raw = GitLogReader(options.input).read(sha, window, settings.filters.ignoreMergeCommits, processes)
            val builder = HistoryBuilder(options.input, settings)
            val commits = builder.build(raw.commits, MergeStructure(sha, raw.parents, raw.merges))
            val anonymized = anonymize(mode, salt, commits)
            mapping = anonymized?.mapping.orEmpty()
            CachedHistory(
                anonymized?.commits ?: commits, raw.totalCommits, raw.mergeCommits, raw.shallow, raw.timesNotReadable,
                raw.renameDetectionSkipped, builder.mainBranch(raw)
            )
                .also { if (!options.noCache) cache.store(key, it) }
        }
        if (history.shallow) {
            warnings += "The repository is a shallow clone: the history before the clone depth is " +
                "missing."
        }
        if (history.timesNotReadable > 0) {
            warnings += "${history.timesNotReadable} commits have a time zone offset beyond ±18:00 or no valid " +
                "date; their local time (late night, weekend) is taken as UTC, and a missing committer date as 1970."
        }
        if (history.renameDetectionSkipped) {
            warnings += "Git skipped the exhaustive rename detection for some commits (too many files changed at " +
                "once): files renamed there may show as deleted and added, with their history cut."
        }
        return LoadedHistory(history, mapping, saltId)
    }

    /** The pseudonyms of [commits], or null when the names stay. role-only numbers the people and needs no salt. */
    private fun anonymize(mode: String, salt: ByteArray?, commits: List<HistoryCommit>): Anonymized? =
        if (mode == "off") null else Pseudonymizer(mode, salt ?: ByteArray(0)).apply(commits)

    /** The salt of the pseudonyms, or null when there are none to compute with it. */
    private fun loadSalt(settings: Settings, options: RunParameters, warnings: Warnings): ByteArray? {
        val mode = settings.anonymize.mode
        if (options.writeMapping && mode == "off") warnings += "--write-mapping has no effect with --anonymize off."
        return if (mode == "pseudonymize") {
            SaltStore.load(settings.anonymize.saltFile, options.input, options.output)
        } else {
            null
        }
    }
}

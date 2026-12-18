package com.github.chriskn.gitlens.config

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.charleskorn.kaml.YamlException
import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlNull
import java.nio.file.Files
import java.nio.file.Path
import java.util.regex.PatternSyntaxException

/** The configuration is invalid: exit code 1 (PRD 5). [errors] has one line per problem, each naming the key. */
class ConfigException(val errors: List<String>, cause: Throwable? = null) : RuntimeException(
    if (errors.size == 1) errors.single() else "Invalid configuration:\n" + errors.joinToString("\n") { "  - $it" },
    cause
)

/**
 * Loads `default-gitlens.yml` (bundled), merges the user's `gitlens.yml` over it and validates the result
 * (PLAN-PRD §2.5, §2.8). Maps are merged key by key; a list or a scalar in the user's file **replaces** the default.
 * Unknown keys and wrong types are errors, never a silent fallback to the defaults.
 */
object SettingsLoader {

    const val DEFAULTS_RESOURCE = "default-gitlens.yml"

    private val yaml = Yaml(configuration = YamlConfiguration(strictMode = true))

    fun defaultsText(): String =
        SettingsLoader::class.java.classLoader.getResourceAsStream(DEFAULTS_RESOURCE)?.use {
            String(it.readAllBytes(), Charsets.UTF_8)
        }
            ?: throw ConfigException(listOf("Bundled $DEFAULTS_RESOURCE is missing from the jar."))

    /** The bundled defaults alone. */
    fun defaults(): Settings = load(null, null)

    /** Defaults, then [userFile] if given. A missing explicit file is the caller's decision (see [resolveUserFile]). */
    fun load(userFile: Path?): Settings {
        if (userFile == null) return load(null, null)
        val text = try {
            Files.readString(userFile, Charsets.UTF_8)
        } catch (e: java.io.IOException) {
            throw ConfigException(listOf("Cannot read configuration file $userFile: ${e.message}"), e)
        }
        return load(text, userFile.toString())
    }

    /** Testable core: [userYaml] is the content of `gitlens.yml` (null = none), [source] names it in messages. */
    // one throw per way the input can be invalid, each with its own message
    @Suppress("ThrowsCount")
    fun load(userYaml: String?, source: String?): Settings {
        val base = parse(defaultsText(), DEFAULTS_RESOURCE)
        val merged = if (userYaml == null || hasNoContent(userYaml)) {
            base
        } else {
            val user = parse(userYaml, source ?: "gitlens.yml")
            when (user) {
                is YamlNull -> base
                is YamlMap -> merge(base, user)
                else -> throw ConfigException(
                    listOf(
                        "${source ?: "gitlens.yml"}: the top level must be a map with the keys analysis, filters, " +
                            "changeCoupling, insights and anonymize."
                    )
                )
            }
        }
        val settings = try {
            yaml.decodeFromYamlNode(Settings.serializer(), merged)
        } catch (e: YamlException) {
            throw ConfigException(listOf("${source ?: DEFAULTS_RESOURCE}: ${describe(e)}"), e)
        } catch (e: kotlinx.serialization.SerializationException) {
            throw ConfigException(listOf("${source ?: DEFAULTS_RESOURCE}: ${e.message}"), e)
        }
        val errors = validate(settings)
        if (errors.isNotEmpty()) throw ConfigException(errors)
        return settings
    }

    /** `-c` wins, otherwise `<input>/gitlens.yml` if it exists. An explicit `-c` that does not exist is an error. */
    fun resolveUserFile(explicit: Path?, input: Path?): Path? {
        if (explicit != null) {
            if (!Files.isRegularFile(explicit)) throw ConfigException(listOf("Configuration file not found: $explicit"))
            return explicit
        }
        val local = input?.resolve("gitlens.yml")
        return local?.takeIf { Files.isRegularFile(it) }
    }

    /**
     * A file with only blank lines and comments (for example the template with everything commented out) changes
     * nothing.
     */
    private fun hasNoContent(text: String): Boolean =
        text.lineSequence().all { it.isBlank() || it.trimStart().startsWith("#") || it.trim() == "---" }

    private fun parse(text: String, source: String): YamlNode = try {
        yaml.parseToYamlNode(text)
    } catch (e: YamlException) {
        throw ConfigException(listOf("$source: ${describe(e)}"), e)
    }

    private fun describe(e: YamlException): String = "${e.message} (line ${e.line}, column ${e.column})"

    private fun merge(base: YamlNode, over: YamlNode): YamlNode {
        if (base !is YamlMap || over !is YamlMap) return over
        val entries = LinkedHashMap(base.entries)
        for ((key, value) in over.entries) {
            val existing = entries.keys.firstOrNull { it.content == key.content }
            if (existing == null) {
                entries[key] = value
            } else {
                val merged = merge(entries.getValue(existing), value)
                entries.remove(existing)
                entries[key] = merged
            }
        }
        return YamlMap(entries, over.path)
    }

    // ------------------------------------------------------------------ validation

    /** Semantic checks. One message per problem, starting with the key (`filters.bugfixPatterns[2]`). */
    // one check per setting; splitting the list would scatter the rules of the configuration
    @Suppress("CyclomaticComplexMethod", "LongMethod")
    fun validate(s: Settings): List<String> {
        val errors = mutableListOf<String>()

        fun check(key: String, block: () -> Unit) {
            try {
                block()
            } catch (e: InvalidValueException) {
                errors += "$key: ${e.message}"
            }
        }

        fun duration(key: String, value: String) = check(key) { DurationParser.parseDuration(value) }

        fun patterns(key: String, values: List<String>) {
            values.forEachIndexed { i, p ->
                try {
                    Regex(p)
                } catch (e: PatternSyntaxException) {
                    errors += "$key[$i]: invalid regular expression '${p.take(SHOWN_PATTERN_LENGTH)}': ${e.description}"
                }
            }
        }

        fun atLeast(key: String, value: Int, min: Int) {
            if (value < min) errors += "$key: must be at least $min, was $value."
        }

        fun fraction(key: String, value: Double, lowerOpen: Boolean = false) {
            val ok = value.isFinite() && value <= 1.0 && (if (lowerOpen) value > 0.0 else value >= 0.0)
            if (!ok) {
                errors += "$key: must be ${if (lowerOpen) "greater than 0" else "at least 0"} and at most 1, " +
                    "was $value."
            }
        }

        fun nonNegative(key: String, value: Double) {
            if (!value.isFinite() || value < 0.0) errors += "$key: must be a number of at least 0, was $value."
        }

        // analysis
        val a = s.analysis
        if (a.branch.isBlank()) errors += "analysis.branch: must not be empty."
        a.since?.let { v -> check("analysis.since") { DurationParser.parseSpec(v) } }
        a.until?.let { v -> check("analysis.until") { DurationParser.parseSpec(v) } }
        (a.includePaths + a.excludePaths).forEachIndexed { _, p ->
            if (p.isBlank()) errors += "analysis.includePaths/excludePaths: a path pattern must not be empty."
        }
        duration("analysis.activeAuthorPeriod", a.activeAuthorPeriod)
        a.readProcesses?.let { atLeast("analysis.readProcesses", it, 1) }

        // filters
        val f = s.filters
        atLeast("filters.maxFilesPerCommit", f.maxFilesPerCommit, 1)
        patterns("filters.ignoreCommitMessages", f.ignoreCommitMessages)
        patterns("filters.bugfixPatterns", f.bugfixPatterns)

        // change coupling
        val c = s.changeCoupling
        atLeast("changeCoupling.minSharedCommits", c.minSharedCommits, 1)
        fraction("changeCoupling.minCouplingDegree", c.minCouplingDegree)
        c.maxPairs?.let { atLeast("changeCoupling.maxPairs", it, 1) }

        // insights
        val i = s.insights
        i.enabled.forEachIndexed { idx, name ->
            if (name !in KNOWN_INSIGHTS) {
                errors += "insights.enabled[$idx]: unknown insight '$name'. Known: " +
                    "${KNOWN_INSIGHTS.joinToString(", ")}."
            }
        }
        patterns("insights.issueKeyPatterns", i.issueKeyPatterns)
        if (i.conventionalCommits.types.any {
                it.isBlank()
            }
        ) {
            errors += "insights.conventionalCommits.types: a type must not be empty."
        }
        i.featureTags.forEach { (tag, words) ->
            if (tag.isBlank()) errors += "insights.featureTags: a tag name must not be empty."
            if (words.isEmpty() || words.any {
                    it.isBlank()
                }
            ) {
                errors += "insights.featureTags.$tag: needs at least one non-empty keyword."
            }
        }
        atLeast("insights.bigBang.maxFiles", i.bigBang.maxFiles, 1)
        atLeast("insights.bigBang.maxLines", i.bigBang.maxLines, 1)
        atLeast("insights.commitMessages.shortMessageLength", i.commitMessages.shortMessageLength, 0)
        fraction("insights.ownership.majorCutoff", i.ownership.majorCutoff, lowerOpen = true)
        fraction("insights.truckFactor.coverage", i.truckFactor.coverage, lowerOpen = true)
        duration("insights.mainAuthorInactivePeriod", i.mainAuthorInactivePeriod)
        duration("insights.stableMeanPeriod", i.stableMeanPeriod)
        duration("insights.churnSize.halfLife", i.churnSize.halfLife)
        check("insights.lateNightHours") { LateNightWindow.parse(i.lateNightHours) }
        atLeast("insights.repeatOffenders.minCommits", i.repeatOffenders.minCommits, 1)
        atLeast("insights.bugfixStorm.minFixes", i.bugfixStorm.minFixes, 1)
        duration("insights.bugfixStorm.window", i.bugfixStorm.window)
        val cw = i.commitRisk.weights
        nonNegative("insights.commitRisk.weights.bigBang", cw.bigBang)
        nonNegative("insights.commitRisk.weights.lateNight", cw.lateNight)
        nonNegative("insights.commitRisk.weights.churnSizeTouch", cw.churnSizeTouch)
        nonNegative("insights.commitRisk.weights.noIssueKey", cw.noIssueKey)
        nonNegative("insights.commitRisk.weights.newToModule", cw.newToModule)
        val hw = i.historyRisk.weights
        nonNegative("insights.historyRisk.weights.relChurn", hw.relChurn)
        nonNegative("insights.historyRisk.weights.minorCount", hw.minorCount)
        nonNegative("insights.historyRisk.weights.invTruckFactor", hw.invTruckFactor)
        nonNegative("insights.historyRisk.weights.fractalValue", hw.fractalValue)
        nonNegative("insights.historyRisk.weights.mainAuthorInactive", hw.mainAuthorInactive)
        val h = i.historyRisk
        if (!(h.refactorBelow in 0.0..MAX_RISK_SCORE) || !(h.superviseBelow in 0.0..MAX_RISK_SCORE) ||
            h.refactorBelow >= h.superviseBelow
        ) {
            errors += "insights.historyRisk: refactorBelow and superviseBelow must lie between 0 and 10 and " +
                "refactorBelow must be smaller (was ${h.refactorBelow} and ${h.superviseBelow})."
        }

        // anonymize
        if (s.anonymize.mode !in ANONYMIZE_MODES) {
            errors += "anonymize.mode: unknown mode '${s.anonymize.mode}'. Use ${ANONYMIZE_MODES.joinToString(", ")}."
        }
        if (s.anonymize.saltFile.isBlank()) errors += "anonymize.saltFile: must not be empty."
        return errors
    }
}

private const val SHOWN_PATTERN_LENGTH = 60
private const val MAX_RISK_SCORE = 10.0

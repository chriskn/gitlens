package com.github.chriskn.gitlens.config

data class GitlensConfig(
    val excludePaths: List<String> = listOf("**/*.generated.*", "node_modules/**"),
    val includePaths: List<String> = emptyList(),
    val issueKeyPatterns: List<String> = listOf("[A-Z]{2,}-\\d+", "#\\d+", "GH-\\d+"),
    val featureTags: Map<String, List<String>> = emptyMap(),
    val conventionalCommits: ConventionalCommitsConfig = ConventionalCommitsConfig(),
    val thresholds: ThresholdsConfig = ThresholdsConfig(),
    val anonymize: AnonymizeConfig = AnonymizeConfig(),
    val codeHealth: CodeHealthConfig = CodeHealthConfig(),
    // Runtime-only overrides (CLI flags, not persisted in YAML)
    val since: String? = null,
    val until: String? = null,
    val extraExcludePaths: List<String> = emptyList(),
    val extraIncludePaths: List<String> = emptyList(),
    val noCache: Boolean = false,
    val skipBlame: Boolean = false,
)

data class ConventionalCommitsConfig(
    val types: List<String> = listOf(
        "feat", "fix", "docs", "style", "refactor", "test", "chore", "build", "ci", "perf", "revert"
    ),
)

data class ThresholdsConfig(
    val bigBangFiles: Int = 20,
    val bigBangLines: Int = 1000,
    val shortMessage: Int = 10,
    val ownershipMajorCutoff: Double = 0.05,
    val truckFactorCoverage: Double = 0.5,
    val coChangeMaxFilesPerCommit: Int = 20,
    val coChangeMinSupport: Int = 5,
    val orphanInactiveMonths: Int = 12,
    val mtbcStableDays: Int = 90,
    val healthRefactor: Double = 3.0,
    val healthSupervise: Double = 6.0,
)

data class AnonymizeConfig(
    val mode: AnonymizeMode = AnonymizeMode.OFF,
    val saltFile: String = ".gitlens-salt",
)

enum class AnonymizeMode { OFF, PSEUDONYMIZE, ROLE_ONLY }

data class CodeHealthConfig(
    val weights: CodeHealthWeights = CodeHealthWeights(),
)

data class CodeHealthWeights(
    val relChurn: Double = 0.3,
    val minorCount: Double = 0.3,
    val invTruckFactor: Double = 0.2,
    val fragmentation: Double = 0.1,
    val orphan: Double = 0.1,
)

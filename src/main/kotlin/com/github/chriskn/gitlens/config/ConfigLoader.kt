package com.github.chriskn.gitlens.config

import com.fasterxml.jackson.databind.DeserializationFeature
import com.fasterxml.jackson.databind.MapperFeature
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper
import com.fasterxml.jackson.module.kotlin.registerKotlinModule
import org.slf4j.LoggerFactory
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText

object ConfigLoader {

    private val log = LoggerFactory.getLogger(ConfigLoader::class.java)

    private val mapper = YAMLMapper.builder()
        .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
        .configure(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS, true)
        .build()
        .registerKotlinModule()

    fun load(configPath: Path?): GitlensConfig {
        val resolved = resolveConfigPath(configPath) ?: return GitlensConfig().also {
            log.debug("No gitlens.yml found — using defaults")
        }
        return try {
            val raw = mapper.readValue(resolved.readText(), YamlGitlensConfig::class.java)
            raw.toGitlensConfig().also {
                log.debug("Loaded config from {}", resolved)
            }
        } catch (e: Exception) {
            log.warn("Failed to parse config at {} — using defaults. Error: {}", resolved, e.message)
            GitlensConfig()
        }
    }

    private fun resolveConfigPath(explicit: Path?): Path? {
        if (explicit != null) return explicit.takeIf { it.exists() }
        val local = Path.of("gitlens.yml")
        return local.takeIf { it.exists() }
    }
}

// Intermediate POJO for YAML deserialization (snake-case ↔ camelCase bridging)
private data class YamlGitlensConfig(
    val excludePaths: List<String>? = null,
    val includePaths: List<String>? = null,
    val issueKeyPatterns: List<String>? = null,
    val featureTags: Map<String, List<String>>? = null,
    val conventionalCommits: YamlConventionalCommitsConfig? = null,
    val thresholds: YamlThresholdsConfig? = null,
    val anonymize: YamlAnonymizeConfig? = null,
    val codeHealth: YamlCodeHealthConfig? = null,
)

private data class YamlConventionalCommitsConfig(val types: List<String>? = null)

private data class YamlThresholdsConfig(
    val bigBangFiles: Int? = null,
    val bigBangLines: Int? = null,
    val shortMessage: Int? = null,
    val ownershipMajorCutoff: Double? = null,
    val truckFactorCoverage: Double? = null,
    val coChangeMaxFilesPerCommit: Int? = null,
    val coChangeMinSupport: Int? = null,
    val orphanInactiveMonths: Int? = null,
    val mtbcStableDays: Int? = null,
    val healthRefactor: Double? = null,
    val healthSupervise: Double? = null,
)

private data class YamlAnonymizeConfig(
    val mode: String? = null,
    val saltFile: String? = null,
)

private data class YamlCodeHealthConfig(val weights: YamlCodeHealthWeights? = null)

private data class YamlCodeHealthWeights(
    val relChurn: Double? = null,
    val minorCount: Double? = null,
    val invTruckFactor: Double? = null,
    val fragmentation: Double? = null,
    val orphan: Double? = null,
)

private fun YamlGitlensConfig.toGitlensConfig(): GitlensConfig {
    val defaults = GitlensConfig()
    val defT = defaults.thresholds
    val defA = defaults.anonymize
    val defW = defaults.codeHealth.weights
    val t = thresholds
    val a = anonymize
    val w = codeHealth?.weights
    return GitlensConfig(
        excludePaths = excludePaths ?: defaults.excludePaths,
        includePaths = includePaths ?: defaults.includePaths,
        issueKeyPatterns = issueKeyPatterns ?: defaults.issueKeyPatterns,
        featureTags = featureTags ?: defaults.featureTags,
        conventionalCommits = ConventionalCommitsConfig(
            types = conventionalCommits?.types ?: defaults.conventionalCommits.types,
        ),
        thresholds = ThresholdsConfig(
            bigBangFiles = t?.bigBangFiles ?: defT.bigBangFiles,
            bigBangLines = t?.bigBangLines ?: defT.bigBangLines,
            shortMessage = t?.shortMessage ?: defT.shortMessage,
            ownershipMajorCutoff = t?.ownershipMajorCutoff ?: defT.ownershipMajorCutoff,
            truckFactorCoverage = t?.truckFactorCoverage ?: defT.truckFactorCoverage,
            coChangeMaxFilesPerCommit = t?.coChangeMaxFilesPerCommit ?: defT.coChangeMaxFilesPerCommit,
            coChangeMinSupport = t?.coChangeMinSupport ?: defT.coChangeMinSupport,
            orphanInactiveMonths = t?.orphanInactiveMonths ?: defT.orphanInactiveMonths,
            mtbcStableDays = t?.mtbcStableDays ?: defT.mtbcStableDays,
            healthRefactor = t?.healthRefactor ?: defT.healthRefactor,
            healthSupervise = t?.healthSupervise ?: defT.healthSupervise,
        ),
        anonymize = AnonymizeConfig(
            mode = a?.mode?.let { AnonymizeMode.valueOf(it.uppercase().replace("-", "_")) } ?: defA.mode,
            saltFile = a?.saltFile ?: defA.saltFile,
        ),
        codeHealth = CodeHealthConfig(
            weights = CodeHealthWeights(
                relChurn = w?.relChurn ?: defW.relChurn,
                minorCount = w?.minorCount ?: defW.minorCount,
                invTruckFactor = w?.invTruckFactor ?: defW.invTruckFactor,
                fragmentation = w?.fragmentation ?: defW.fragmentation,
                orphan = w?.orphan ?: defW.orphan,
            ),
        ),
    )
}

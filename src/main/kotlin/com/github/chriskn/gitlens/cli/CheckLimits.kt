package com.github.chriskn.gitlens.cli

import com.github.chriskn.gitlens.config.CheckSettings
import com.github.chriskn.gitlens.config.RatioLimits
import com.github.chriskn.gitlens.config.SettingsLoader
import com.github.chriskn.gitlens.export.table.Report
import com.github.chriskn.gitlens.export.table.ReportException
import com.github.chriskn.gitlens.model.CheckThresholds
import com.github.chriskn.gitlens.model.ShareLimits
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private val json = Json { ignoreUnknownKeys = true }

/** The limits of the configuration in the form of the rules. */
internal fun CheckSettings.thresholds() = CheckThresholds(
    minTruckFactor = minTruckFactor,
    inactive = inactiveRatio.limits(),
    singleAuthor = ShareLimits(singleAuthorRatio.warn, null),
    refactor = refactorRatio.limits(),
)

private fun RatioLimits.limits() = ShareLimits(warn, fail)

/** The limits of the run that wrote [report]; a report from before they were in the configuration gets the defaults. */
internal fun limitsOf(report: Report): CheckThresholds {
    val section = (report.summary["config"] as? JsonObject)?.get("check")
        ?: return SettingsLoader.defaults().check.thresholds()
    return try {
        json.decodeFromJsonElement(CheckSettings.serializer(), section).thresholds()
    } catch (e: SerializationException) {
        throw ReportException("The summary of ${report.dir} has limits in config.check that cannot be read.", e)
    }
}

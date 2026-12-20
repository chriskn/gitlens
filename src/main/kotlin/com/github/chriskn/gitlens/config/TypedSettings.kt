package com.github.chriskn.gitlens.config

/**
 * The periods and the hour window of the settings as typed values, parsed once. The text stays in [Settings], because
 * the summary shows the configuration as the file wrote it. Only a validated [Settings] may be turned into this.
 */
class TypedSettings(settings: Settings) {
    val activeAuthorPeriod: GitDuration = DurationParser.parseDuration(settings.analysis.activeAuthorPeriod)
    val mainAuthorInactivePeriod: GitDuration =
        DurationParser.parseDuration(settings.insights.mainAuthorInactivePeriod)
    val stableMeanPeriod: GitDuration = DurationParser.parseDuration(settings.insights.stableMeanPeriod)
    val churnHalfLife: GitDuration = DurationParser.parseDuration(settings.insights.churnSize.halfLife)
    val bugfixStormWindow: GitDuration = DurationParser.parseDuration(settings.insights.bugfixStorm.window)
    val lateNightHours: LateNightWindow = LateNightWindow.parse(settings.insights.lateNightHours)
}

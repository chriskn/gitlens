package com.github.chriskn.gitlens.config

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

class TypedSettingsTest {

    private val typed = SettingsLoader.defaults().typed

    @Test
    fun `the periods of the default settings are typed`() {
        assertThat(typed.activeAuthorPeriod).isEqualTo(GitDuration(2, DurationUnit.MONTHS))
        assertThat(typed.mainAuthorInactivePeriod).isEqualTo(GitDuration(12, DurationUnit.MONTHS))
        assertThat(typed.stableMeanPeriod).isEqualTo(GitDuration(90, DurationUnit.DAYS))
        assertThat(typed.churnHalfLife).isEqualTo(GitDuration(180, DurationUnit.DAYS))
        assertThat(typed.bugfixStormWindow).isEqualTo(GitDuration(30, DurationUnit.DAYS))
    }

    @Test
    fun `the late-night window of the default settings is typed`() {
        assertThat(typed.lateNightHours).isEqualTo(LateNightWindow(0, 4))
    }

    @Test
    fun `the typed view is built once`() {
        val settings = SettingsLoader.defaults()
        assertThat(settings.typed).isSameAs(settings.typed)
    }
}

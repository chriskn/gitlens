package com.github.chriskn.gitlens.reader

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.Instant
import java.time.LocalDate

class ReadPeriodTest {

    private val tip = LocalDate.parse("2026-03-31")

    @Test
    fun `without since and until the period ends at the tip and reads everything`() {
        val period = ReadPeriod.resolve(tip, null, null)
        assertThat(period.start).isNull()
        assertThat(period.end).isEqualTo(tip)
        assertThat(period.window.since).isNull()
        assertThat(period.window.until).isNull()
    }

    @Test
    fun `a since duration counts back from the tip and starts at midnight UTC`() {
        val period = ReadPeriod.resolve(tip, "30t", null)
        assertThat(period.start).isEqualTo(LocalDate.parse("2026-03-01"))
        assertThat(period.window.since).isEqualTo(Instant.parse("2026-03-01T00:00:00Z"))
        assertThat(period.window.until).isNull()
    }

    @Test
    fun `an until date includes its whole UTC day`() {
        val period = ReadPeriod.resolve(tip, null, "2026-03-15")
        assertThat(period.end).isEqualTo(LocalDate.parse("2026-03-15"))
        assertThat(period.window.until).isEqualTo(Instant.parse("2026-03-15T23:59:59Z"))
    }

    @Test
    fun `an until date after the tip counts as the tip`() {
        val period = ReadPeriod.resolve(tip, null, "2027-01-01")
        assertThat(period.end).isEqualTo(tip)
        assertThat(period.window.until).isEqualTo(Instant.parse("2026-03-31T23:59:59Z"))
    }

    @Test
    fun `a since date after the end is an empty period`() {
        val e = assertThrows<EmptyReadPeriodException> { ReadPeriod.resolve(tip, "2026-03-20", "2026-03-10") }
        assertThat(e.message).isEqualTo(
            "The read period is empty: since (2026-03-20) is after the end of the period (2026-03-10)."
        )
    }
}

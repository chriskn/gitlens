package com.github.chriskn.gitlens.config

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate

class DurationParserTest {

    @Test
    fun `all four units are parsed`() {
        assertThat(DurationParser.parseDuration("90t")).isEqualTo(GitDuration(90, DurationUnit.DAYS))
        assertThat(DurationParser.parseDuration("20w")).isEqualTo(GitDuration(20, DurationUnit.WEEKS))
        assertThat(DurationParser.parseDuration("6m")).isEqualTo(GitDuration(6, DurationUnit.MONTHS))
        assertThat(DurationParser.parseDuration("2j")).isEqualTo(GitDuration(2, DurationUnit.YEARS))
    }

    @Test
    fun `the English units d and y are parsed`() {
        assertThat(DurationParser.parseDuration("90d")).isEqualTo(GitDuration(90, DurationUnit.DAYS))
        assertThat(DurationParser.parseDuration("2y")).isEqualTo(GitDuration(2, DurationUnit.YEARS))
    }

    @Test
    fun `the older units t and j give the same duration and print the English unit`() {
        assertThat(DurationParser.parseDuration("90t")).isEqualTo(DurationParser.parseDuration("90d"))
        assertThat(DurationParser.parseDuration("2j")).isEqualTo(DurationParser.parseDuration("2y"))
        assertThat(DurationParser.parseDuration("90t").toString()).isEqualTo("90d")
        assertThat(DurationParser.parseDuration("2j").toString()).isEqualTo("2y")
    }

    @Test
    fun `canonical rewrites older units and keeps dates and invalid text`() {
        assertThat(DurationParser.canonical("2j")).isEqualTo("2y")
        assertThat(DurationParser.canonical("6m")).isEqualTo("6m")
        assertThat(DurationParser.canonical("2025-01-01")).isEqualTo("2025-01-01")
        assertThat(DurationParser.canonical("soon")).isEqualTo("soon")
    }

    @Test
    fun `days and weeks count back exactly`() {
        val ref = LocalDate.of(2026, 3, 31)
        assertThat(DurationParser.parseDuration("30t").before(ref)).isEqualTo(LocalDate.of(2026, 3, 1))
        assertThat(DurationParser.parseDuration("2w").before(ref)).isEqualTo(LocalDate.of(2026, 3, 17))
    }

    @Test
    fun `month end uses the last day of the target month`() {
        assertThat(
            DurationParser.parseDuration("1m").before(LocalDate.of(2025, 3, 31))
        ).isEqualTo(LocalDate.of(2025, 2, 28))
        assertThat(
            DurationParser.parseDuration("1m").before(LocalDate.of(2024, 3, 31))
        ).isEqualTo(LocalDate.of(2024, 2, 29))
        assertThat(
            DurationParser.parseDuration("1m").before(LocalDate.of(2025, 12, 31))
        ).isEqualTo(LocalDate.of(2025, 11, 30))
    }

    @Test
    fun `leap day minus a year is the last day of February`() {
        assertThat(
            DurationParser.parseDuration("1j").before(LocalDate.of(2024, 2, 29))
        ).isEqualTo(LocalDate.of(2023, 2, 28))
        assertThat(
            DurationParser.parseDuration("4j").before(LocalDate.of(2024, 2, 29))
        ).isEqualTo(LocalDate.of(2020, 2, 29))
    }

    @Test
    fun `zero and negative durations are rejected`() {
        assertThrows<InvalidValueException> { DurationParser.parseDuration("0t") }
        assertThrows<InvalidValueException> { DurationParser.parseDuration("-5t") }
    }

    @Test
    fun `combinations, spaces and a missing number are rejected`() {
        assertThrows<InvalidValueException> { DurationParser.parseDuration("1m 2w") }
        assertThrows<InvalidValueException> { DurationParser.parseDuration("1m2w") }
        assertThrows<InvalidValueException> { DurationParser.parseDuration(" 6m") }
        assertThrows<InvalidValueException> { DurationParser.parseDuration("6 m") }
        assertThrows<InvalidValueException> { DurationParser.parseDuration("m") }
        assertThrows<InvalidValueException> { DurationParser.parseDuration("") }
    }

    @Test
    fun `upper case and unknown units are rejected`() {
        assertThrows<InvalidValueException> { DurationParser.parseDuration("6M") }
        assertThrows<InvalidValueException> { DurationParser.parseDuration("5x") }
    }

    @Test
    fun `a number beyond the integer range is rejected with a clear message`() {
        val e = assertThrows<InvalidValueException> { DurationParser.parseDuration("99999999999t") }
        assertThat(e.message!!.contains("too large")).isTrue()
    }

    @Test
    fun `the message names the offending value`() {
        val e = assertThrows<InvalidValueException> { DurationParser.parseDuration("6 m") }
        assertThat(e.message!!.contains("6 m")).isTrue()
    }

    @Test
    fun `an ISO date is accepted as a time spec`() {
        assertThat(DurationParser.parseSpec("2025-01-01")).isEqualTo(TimeSpec.Absolute(LocalDate.of(2025, 1, 1)))
        assertThat(
            DurationParser.parseSpec("2025-01-01").resolve(LocalDate.of(2030, 6, 1))
        ).isEqualTo(LocalDate.of(2025, 1, 1))
    }

    @Test
    fun `a duration is accepted as a time spec and counts back from the reference`() {
        val spec = DurationParser.parseSpec("6m")
        assertThat(spec).isEqualTo(TimeSpec.Relative(GitDuration(6, DurationUnit.MONTHS)))
        assertThat(spec.resolve(LocalDate.of(2026, 6, 15))).isEqualTo(LocalDate.of(2025, 12, 15))
    }

    @Test
    fun `an invalid date is rejected`() {
        assertThrows<InvalidValueException> { DurationParser.parseSpec("2025-13-01") }
        assertThrows<InvalidValueException> { DurationParser.parseSpec("2025-02-30") }
        assertThrows<InvalidValueException> { DurationParser.parseSpec("01.01.2025") }
    }

    @Test
    fun `toString round trips`() {
        assertThat(DurationParser.parseDuration("90d").toString()).isEqualTo("90d")
        assertThat(
            DurationParser.parseDuration(DurationParser.parseDuration("2j").toString())
        ).isEqualTo(DurationParser.parseDuration("2j"))
    }

    @Test
    fun `the days of a calendar duration count back from the reference`() {
        assertThat(DurationParser.parseDuration("1m").daysBefore(LocalDate.of(2026, 3, 31))).isEqualTo(31)
        assertThat(DurationParser.parseDuration("2w").daysBefore(LocalDate.of(2026, 3, 31))).isEqualTo(14)
    }

    @Test
    fun `a duration after a date is counted in calendar units, a missing day becomes the last of the month`() {
        assertThat(
            DurationParser.parseDuration("1m").after(LocalDate.of(2026, 1, 31))
        ).isEqualTo(LocalDate.of(2026, 2, 28))
        assertThat(
            DurationParser.parseDuration("2w").after(LocalDate.of(2026, 3, 1))
        ).isEqualTo(LocalDate.of(2026, 3, 15))
        assertThat(
            DurationParser.parseDuration("90t").after(LocalDate.of(2026, 1, 1))
        ).isEqualTo(LocalDate.of(2026, 4, 1))
        assertThat(
            DurationParser.parseDuration("1j").after(LocalDate.of(2024, 2, 29))
        ).isEqualTo(LocalDate.of(2025, 2, 28))
    }
}

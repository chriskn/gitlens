package com.github.chriskn.gitlens.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate

class DurationParserTest {

    @Test
    fun `all four units are parsed`() {
        assertEquals(GitDuration(90, DurationUnit.DAYS), DurationParser.parseDuration("90t"))
        assertEquals(GitDuration(20, DurationUnit.WEEKS), DurationParser.parseDuration("20w"))
        assertEquals(GitDuration(6, DurationUnit.MONTHS), DurationParser.parseDuration("6m"))
        assertEquals(GitDuration(2, DurationUnit.YEARS), DurationParser.parseDuration("2j"))
    }

    @Test
    fun `days and weeks count back exactly`() {
        val ref = LocalDate.of(2026, 3, 31)
        assertEquals(LocalDate.of(2026, 3, 1), DurationParser.parseDuration("30t").before(ref))
        assertEquals(LocalDate.of(2026, 3, 17), DurationParser.parseDuration("2w").before(ref))
    }

    @Test
    fun `month end uses the last day of the target month`() {
        assertEquals(LocalDate.of(2025, 2, 28), DurationParser.parseDuration("1m").before(LocalDate.of(2025, 3, 31)))
        assertEquals(LocalDate.of(2024, 2, 29), DurationParser.parseDuration("1m").before(LocalDate.of(2024, 3, 31)))
        assertEquals(LocalDate.of(2025, 11, 30), DurationParser.parseDuration("1m").before(LocalDate.of(2025, 12, 31)))
    }

    @Test
    fun `leap day minus a year is the last day of February`() {
        assertEquals(LocalDate.of(2023, 2, 28), DurationParser.parseDuration("1j").before(LocalDate.of(2024, 2, 29)))
        assertEquals(LocalDate.of(2020, 2, 29), DurationParser.parseDuration("4j").before(LocalDate.of(2024, 2, 29)))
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
    fun `upper case, english units and unknown units are rejected`() {
        assertThrows<InvalidValueException> { DurationParser.parseDuration("6M") }
        assertThrows<InvalidValueException> { DurationParser.parseDuration("90d") }
        assertThrows<InvalidValueException> { DurationParser.parseDuration("2y") }
        assertThrows<InvalidValueException> { DurationParser.parseDuration("5x") }
    }

    @Test
    fun `a number beyond the integer range is rejected with a clear message`() {
        val e = assertThrows<InvalidValueException> { DurationParser.parseDuration("99999999999t") }
        assertTrue(e.message!!.contains("too large"))
    }

    @Test
    fun `the message names the offending value`() {
        val e = assertThrows<InvalidValueException> { DurationParser.parseDuration("6 m") }
        assertTrue(e.message!!.contains("6 m"))
    }

    @Test
    fun `an ISO date is accepted as a time spec`() {
        assertEquals(TimeSpec.Absolute(LocalDate.of(2025, 1, 1)), DurationParser.parseSpec("2025-01-01"))
        assertEquals(LocalDate.of(2025, 1, 1), DurationParser.parseSpec("2025-01-01").resolve(LocalDate.of(2030, 6, 1)))
    }

    @Test
    fun `a duration is accepted as a time spec and counts back from the reference`() {
        val spec = DurationParser.parseSpec("6m")
        assertEquals(TimeSpec.Relative(GitDuration(6, DurationUnit.MONTHS)), spec)
        assertEquals(LocalDate.of(2025, 12, 15), spec.resolve(LocalDate.of(2026, 6, 15)))
    }

    @Test
    fun `an invalid date is rejected`() {
        assertThrows<InvalidValueException> { DurationParser.parseSpec("2025-13-01") }
        assertThrows<InvalidValueException> { DurationParser.parseSpec("2025-02-30") }
        assertThrows<InvalidValueException> { DurationParser.parseSpec("01.01.2025") }
    }

    @Test
    fun `toString round trips`() {
        assertEquals("90t", DurationParser.parseDuration("90t").toString())
        assertEquals(DurationParser.parseDuration("2j"), DurationParser.parseDuration(DurationParser.parseDuration("2j").toString()))
    }
}

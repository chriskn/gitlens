package com.github.chriskn.gitlens.config

import java.time.DateTimeException
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A value the user typed is not valid. Config callers report it with exit code 1, CLI callers with exit code 2. */
class InvalidValueException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)

enum class DurationUnit(val symbol: Char) {
    DAYS('d'),
    WEEKS('w'),
    MONTHS('m'),
    YEARS('y'),
}

/** `<n><unit>` such as `90d`, `20w`, `6m` or `2y`; `t` (days) and `j` (years) are accepted as older spellings. */
data class GitDuration(val amount: Int, val unit: DurationUnit) {

    /**
     * The date this duration before [reference]. Months and years are calendar units; a missing day becomes the last
     * day of the month.
     */
    fun before(reference: LocalDate): LocalDate = when (unit) {
        DurationUnit.DAYS -> reference.minusDays(amount.toLong())
        DurationUnit.WEEKS -> reference.minusWeeks(amount.toLong())
        DurationUnit.MONTHS -> reference.minusMonths(amount.toLong())
        DurationUnit.YEARS -> reference.minusYears(amount.toLong())
    }

    /** The date this duration after [reference]; a missing day of a month becomes the last day of that month. */
    fun after(reference: LocalDate): LocalDate = when (unit) {
        DurationUnit.DAYS -> reference.plusDays(amount.toLong())
        DurationUnit.WEEKS -> reference.plusWeeks(amount.toLong())
        DurationUnit.MONTHS -> reference.plusMonths(amount.toLong())
        DurationUnit.YEARS -> reference.plusYears(amount.toLong())
    }

    /** The days of this duration counted back from [reference] (months and years are calendar units). */
    fun daysBefore(reference: LocalDate): Long = ChronoUnit.DAYS.between(before(reference), reference)

    override fun toString(): String = "$amount${unit.symbol}"
}

/** `since` and `until` accept a duration or an ISO date. */
sealed interface TimeSpec {
    data class Relative(val duration: GitDuration) : TimeSpec
    data class Absolute(val date: LocalDate) : TimeSpec

    /** The calendar date this spec means, with [reference] as the date durations are counted back from. */
    fun resolve(reference: LocalDate): LocalDate = when (this) {
        is Relative -> duration.before(reference)
        is Absolute -> date
    }
}

object DurationParser {

    private val UNITS = DurationUnit.entries.associateBy {
        it.symbol
    } + mapOf('t' to DurationUnit.DAYS, 'j' to DurationUnit.YEARS)
    private val SHAPE = Regex("""[0-9]+[a-zA-Z]""")

    fun parseDuration(text: String): GitDuration {
        val shown = text.take(SHOWN_TEXT_LENGTH)
        requireShape(text, shown)
        val unit = unitOf(text, shown)
        return GitDuration(amountOf(text, shown), unit)
    }

    private fun requireShape(text: String, shown: String) {
        if (text.isEmpty()) {
            throw InvalidValueException(
                "Duration is empty. Expected a number and a unit, for example 90d, 20w, 6m or 2y."
            )
        }
        if (!SHAPE.matches(text)) {
            throw InvalidValueException(
                "Invalid duration '$shown'. Expected a whole number and one unit without spaces, " +
                    "for example 90d, 20w, 6m or 2y (d = days, w = weeks, m = months, y = years)."
            )
        }
    }

    private fun unitOf(text: String, shown: String): DurationUnit = UNITS[text.last()] ?: throw InvalidValueException(
        "Unknown unit '${text.last()}' in duration '$shown'. Use d (days), w (weeks), m (months) or " +
            "y (years), lower case."
    )

    private fun amountOf(text: String, shown: String): Int {
        val amount = text.dropLast(1).toIntOrNull()
            ?: throw InvalidValueException("The number in duration '$shown' is too large.")
        if (amount <= 0) throw InvalidValueException("The number in duration '$shown' must be greater than 0.")
        return amount
    }

    /** A duration or an ISO date (`2025-01-01`). */
    private fun looksLikeDate(text: String): Boolean =
        text.length >= MIN_DATE_LENGTH && text[0].isDigit() && text.contains('-')

    /** The text with an older unit written in the English one (`90t` is `90d`); text that is no duration is kept. */
    fun canonical(text: String): String = try {
        when (val spec = parseSpec(text)) {
            is TimeSpec.Relative -> spec.duration.toString()
            is TimeSpec.Absolute -> text
        }
    } catch (_: InvalidValueException) {
        text
    }

    fun parseSpec(text: String): TimeSpec {
        if (looksLikeDate(text)) {
            return try {
                TimeSpec.Absolute(LocalDate.parse(text))
            } catch (e: DateTimeException) {
                throw InvalidValueException(
                    "Invalid date '${text.take(
                        SHOWN_TEXT_LENGTH
                    )}'. Expected ISO format yyyy-mm-dd, for example 2025-01-01.",
                    e
                )
            }
        }
        return TimeSpec.Relative(parseDuration(text))
    }
}

private const val SHOWN_TEXT_LENGTH = 40
private const val MIN_DATE_LENGTH = 8

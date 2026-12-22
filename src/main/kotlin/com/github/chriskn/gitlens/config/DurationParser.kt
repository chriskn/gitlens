package com.github.chriskn.gitlens.config

import java.time.DateTimeException
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A value the user typed is not valid. Config callers report it with exit code 1, CLI callers with exit code 2. */
class InvalidValueException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)

private const val MAX_YEARS = 1_000
private const val MONTHS_OF_1000_YEARS = 12_000
private const val WEEKS_OF_1000_YEARS = 52_180
private const val DAYS_OF_1000_YEARS = 365_250

/** [maxAmount] is 1000 years in this unit: a longer duration leaves the calendar GitLens can work with. */
enum class DurationUnit(val symbol: Char, val maxAmount: Int) {
    DAYS('d', DAYS_OF_1000_YEARS),
    WEEKS('w', WEEKS_OF_1000_YEARS),
    MONTHS('m', MONTHS_OF_1000_YEARS),
    YEARS('y', MAX_YEARS),
}

/** `<n><unit>` such as `90d`, `20w`, `6m` or `2y`. */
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

    private val UNITS = DurationUnit.entries.associateBy { it.symbol }
    private val SHAPE = Regex("""[0-9]+[a-zA-Z]""")

    fun parseDuration(text: String): GitDuration {
        val shown = text.take(SHOWN_TEXT_LENGTH)
        requireShape(text, shown)
        val unit = unitOf(text, shown)
        val amount = amountOf(text, shown)
        if (amount > unit.maxAmount) throw tooLong(shown)
        return GitDuration(amount, unit)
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
            ?: throw tooLong(shown)
        if (amount <= 0) throw InvalidValueException("The number in duration '$shown' must be greater than 0.")
        return amount
    }

    private fun tooLong(shown: String) = InvalidValueException("The duration '$shown' is longer than 1000 years.")

    /** A duration or an ISO date (`2025-01-01`). */
    private fun looksLikeDate(text: String): Boolean =
        text.length >= MIN_DATE_LENGTH && text[0].isDigit() && text.contains('-')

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

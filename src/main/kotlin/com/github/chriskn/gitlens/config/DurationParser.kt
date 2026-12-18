package com.github.chriskn.gitlens.config

import java.time.DateTimeException
import java.time.LocalDate

/** A value the user typed is not valid. Config callers report it with exit code 1, CLI callers with exit code 2. */
class InvalidValueException(message: String, cause: Throwable? = null) : IllegalArgumentException(message, cause)

enum class DurationUnit(val symbol: Char) {
    DAYS('t'),
    WEEKS('w'),
    MONTHS('m'),
    YEARS('j'),
}

/** `<n><unit>` such as `90t`, `20w`, `6m` or `2j` (PLAN-PRD §2.6). */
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

    // one throw per way the input can be invalid, each with its own message
    @Suppress("ThrowsCount")
    fun parseDuration(text: String): GitDuration {
        val trimmedForMessage = text.take(SHOWN_TEXT_LENGTH)
        if (text.isEmpty()) {
            throw InvalidValueException(
                "Duration is empty. Expected a number and a unit, for example 90t, 20w, 6m or 2j."
            )
        }
        if (!SHAPE.matches(text)) {
            throw InvalidValueException(
                "Invalid duration '$trimmedForMessage'. Expected a whole number and one unit without spaces, " +
                    "for example 90t, 20w, 6m or 2j (t = days, w = weeks, m = months, j = years)."
            )
        }
        val unit = UNITS[text.last()] ?: throw InvalidValueException(
            "Unknown unit '${text.last()}' in duration '$trimmedForMessage'. Use t (days), w (weeks), m (months) or " +
                "j (years), lower case."
        )
        val amount = text.dropLast(1).toIntOrNull()
            ?: throw InvalidValueException("The number in duration '$trimmedForMessage' is too large.")
        if (amount <= 0) {
            throw InvalidValueException(
                "The number in duration '$trimmedForMessage' must be greater than 0."
            )
        }
        return GitDuration(amount, unit)
    }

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

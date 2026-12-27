package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.config.DurationParser
import com.github.chriskn.gitlens.model.ReadWindow
import com.github.chriskn.gitlens.model.utcStart
import java.time.LocalDate

/** The read period is empty: `since` lies after the end of the period. */
class EmptyReadPeriodException(message: String) : IllegalArgumentException(message)

/**
 * The read period of a run: [start] and [end] are the dates the summary names, [window] is what the reader asks Git
 * for. A `since` date counts from 00:00 UTC, an `until` date up to and including 23:59:59 UTC.
 */
data class ReadPeriod(val start: LocalDate?, val end: LocalDate, val window: ReadWindow) {

    companion object {
        /**
         * Resolves [since] and [until] (durations or dates) against the date of the [tip] commit. An `until` after the
         * tip ends the period at the tip, but still counts a commit whose clock was ahead of the tip. Throws
         * [EmptyReadPeriodException] when `since` is after the end.
         */
        fun resolve(tip: LocalDate, since: String?, until: String?): ReadPeriod {
            val start = since?.let { DurationParser.parseSpec(it).resolve(tip) }
            val untilDate = until?.let { DurationParser.parseSpec(it).resolve(tip) }
            val end = if (untilDate != null && untilDate.isBefore(tip)) untilDate else tip
            if (start != null && start.isAfter(end)) {
                throw EmptyReadPeriodException(
                    "The read period is empty: since ($start) is after the end of the period ($end)."
                )
            }
            val window = ReadWindow(
                since = start?.utcStart(),
                until = untilDate?.plusDays(1)?.utcStart()?.minusSeconds(1),
            )
            return ReadPeriod(start, end, window)
        }
    }
}

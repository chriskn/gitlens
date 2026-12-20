package com.github.chriskn.gitlens.model

import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset

/**
 * A point in time as Git records it: the [instant] and the UTC offset of the person who wrote it, in seconds. The
 * instant decides the order and the UTC date; the offset only gives the local time of day.
 */
data class GitTime(val instant: Instant, val offsetSeconds: Int) {

    /** The UTC calendar date; every date of the output and of the read period counts this way. */
    fun utcDate(): LocalDate = instant.utcDate()

    /** The local date and time of the person, for the hour of the day and the day of the week. */
    fun local(): OffsetDateTime = instant.atOffset(ZoneOffset.ofTotalSeconds(offsetSeconds))
}

/** The UTC calendar date of this instant. */
fun Instant.utcDate(): LocalDate = atOffset(ZoneOffset.UTC).toLocalDate()

/** The first instant of this date in UTC. */
fun LocalDate.utcStart(): Instant = atStartOfDay(ZoneOffset.UTC).toInstant()

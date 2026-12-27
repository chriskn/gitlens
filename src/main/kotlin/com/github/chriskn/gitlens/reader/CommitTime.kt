package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.model.GitTime
import java.time.Instant

/** A time of a commit, null when Git has none, and whether it is the one that the commit names. */
internal class CommitTime(val time: GitTime?, val exact: Boolean) {

    companion object {
        /** The time from the seconds since 1970 and the strict ISO date, as Git prints both. */
        fun of(epoch: String, iso: String): CommitTime {
            val seconds = GitCli.epoch(epoch) ?: return CommitTime(null, exact = false)
            val offset = offsetSeconds(iso)
            return CommitTime(GitTime(Instant.ofEpochSecond(seconds), offset ?: 0), exact = offset != null)
        }

        /**
         * The offset of a strict ISO date (`...+01:00`, or `Z` for UTC) in seconds, or null if Git wrote one beyond
         * ±18:00, which Git accepts and Java does not.
         */
        private fun offsetSeconds(iso: String): Int? {
            if (iso.endsWith('Z')) return 0
            val match = OFFSET.find(iso)
                ?: throw GitException("Unexpected git log output: ${iso.take(SHOWN_LENGTH)} is no date.")
            val (sign, hours, minutes) = match.destructured
            val seconds = hours.toInt() * SECONDS_PER_HOUR + minutes.toInt() * SECONDS_PER_MINUTE
            return when {
                seconds > MAX_OFFSET_SECONDS || minutes.toInt() >= MINUTES_PER_HOUR -> null
                sign == "-" -> -seconds
                else -> seconds
            }
        }
    }
}

private val OFFSET = Regex("""([+-])(\d{2}):(\d{2})$""")
private const val SECONDS_PER_HOUR = 3600
private const val SECONDS_PER_MINUTE = 60
private const val MINUTES_PER_HOUR = 60
private const val MAX_OFFSET_SECONDS = 18 * SECONDS_PER_HOUR
private const val SHOWN_LENGTH = 60

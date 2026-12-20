package com.github.chriskn.gitlens.model

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate

class GitTimeTest {

    private val instant = Instant.parse("2026-04-01T23:30:00Z")

    @Test
    fun `the UTC date ignores the offset`() {
        assertThat(GitTime(instant, 3 * 3600).utcDate()).isEqualTo(LocalDate.parse("2026-04-01"))
    }

    @Test
    fun `the local time is the instant moved by the offset`() {
        val local = GitTime(instant, 3 * 3600).local()
        assertThat(local.toLocalDate()).isEqualTo(LocalDate.parse("2026-04-02"))
        assertThat(local.hour).isEqualTo(2)
    }

    @Test
    fun `a date starts at midnight UTC`() {
        assertThat(LocalDate.parse("2026-04-01").utcStart()).isEqualTo(Instant.parse("2026-04-01T00:00:00Z"))
    }
}

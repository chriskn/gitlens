package com.github.chriskn.gitlens.config

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

/**
 * `gitlens.yml.example` in the repository root is the bundled default file with its own first line (PLAN-PRD 2.5, point
 * 7).
 */
class ExampleConfigTest {

    private val example: String = Files.readString(Path.of("gitlens.yml.example")).replace("\r\n", "\n")

    @Test
    fun `the example has every line of the default file after the first`() {
        val defaults = SettingsLoader.defaultsText().replace("\r\n", "\n")
        assertThat(example.lines().drop(1)).isEqualTo(defaults.lines().drop(1))
        assertThat(example.lines().first()).startsWith("# gitlens.yml.example")
    }

    @Test
    fun `the example is valid and gives the defaults`() {
        val loaded = SettingsLoader.load(example, "gitlens.yml.example")
        assertThat(loaded).isEqualTo(SettingsLoader.defaults())
        assertThat(SettingsLoader.validate(loaded)).isEmpty()
    }
}

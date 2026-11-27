package com.github.chriskn.gitlens.config

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.nio.file.Path

class ConfigLoaderTest {

    @Test
    fun `null path returns defaults`() {
        val config = ConfigLoader.load(null)
        assertThat(config.thresholds.ownershipMajorCutoff).isEqualTo(0.05)
        assertThat(config.anonymize.mode).isEqualTo(AnonymizeMode.OFF)
        assertThat(config.codeHealth.weights.relChurn).isEqualTo(0.3)
    }

    @Test
    fun `non-existent path returns defaults`() {
        val config = ConfigLoader.load(Path.of("does-not-exist.yml"))
        assertThat(config).isEqualTo(GitlensConfig())
    }
}

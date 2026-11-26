package com.github.chriskn.gitlens.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.nio.file.Path

class ConfigLoaderTest {

    @Test
    fun `null path returns defaults`() {
        val config = ConfigLoader.load(null)
        assertEquals(0.05, config.thresholds.ownershipMajorCutoff)
        assertEquals(AnonymizeMode.OFF, config.anonymize.mode)
        assertEquals(0.3, config.codeHealth.weights.relChurn)
    }

    @Test
    fun `non-existent path returns defaults`() {
        val config = ConfigLoader.load(Path.of("does-not-exist.yml"))
        assertEquals(GitlensConfig(), config)
    }
}

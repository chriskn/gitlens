package com.github.chriskn.gitlens.config

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.nio.file.Path

class ConfigLoaderTest {

    @Test
    fun `null path returns defaults`() {
        val config = ConfigLoader.load(null)
        config.thresholds.ownershipMajorCutoff shouldBe 0.05
        config.anonymize.mode shouldBe AnonymizeMode.OFF
        config.codeHealth.weights.relChurn shouldBe 0.3
    }

    @Test
    fun `non-existent path returns defaults`() {
        val config = ConfigLoader.load(Path.of("does-not-exist.yml"))
        config shouldBe GitlensConfig()
    }
}

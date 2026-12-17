package com.github.chriskn.gitlens.pipeline

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class PipelineTest {

    private val seed = ResultKey<Int>("seed")
    private val doubled = ResultKey<Int>("doubled")
    private val text = ResultKey<String>("text")

    private class TestStep<T : Any>(
        override val name: String,
        override val produces: ResultKey<T>,
        override val needs: Set<ResultKey<*>>,
        private val body: (Results) -> T,
    ) : Step<T> {
        override fun run(results: Results): T = body(results)
    }

    private fun input() = PipelineInput.Builder().with(seed, 21).build()

    private fun doubling() = TestStep("double", doubled, setOf(seed)) { it[seed] * 2 }

    @Test
    fun `steps run in order and later steps read earlier results`() {
        val describe = TestStep("describe", text, setOf(doubled)) { "value ${it[doubled]}" }
        val run = PipelineRunner().run(
            Pipeline(listOf(Stage("a", listOf(doubling())), Stage("b", listOf(describe))), input())
        )

        val results = (run as PipelineRun.Completed).results
        assertThat(results[doubled]).isEqualTo(42)
        assertThat(results[text]).isEqualTo("value 42")
    }

    @Test
    fun `a step that needs a result no earlier step produces is rejected before any step runs`() {
        var ran = false
        val early = TestStep("early", text, setOf(doubled)) {
            ran = true
            "x"
        }

        val error = assertThrows<IllegalArgumentException> {
            Pipeline(listOf(Stage("a", listOf(early, doubling()))), input())
        }
        assertThat(error.message).contains("'early' needs 'doubled'")
        assertThat(ran).isFalse()
    }

    @Test
    fun `a key produced twice is rejected`() {
        val again = TestStep("again", doubled, setOf(seed)) { 0 }

        val error =
            assertThrows<IllegalArgumentException> { Pipeline(listOf(Stage("a", listOf(doubling(), again))), input()) }
        assertThat(error.message).contains("'doubled', which is already produced")
    }

    @Test
    fun `a key that is also an input cannot be produced`() {
        val error = assertThrows<IllegalArgumentException> {
            Pipeline(listOf(Stage("a", listOf(TestStep("seed again", seed, emptySet()) { 1 }))), input())
        }
        assertThat(error.message).contains("'seed', which is already produced")
    }

    @Test
    fun `a step cannot read a result it did not declare`() {
        val sneaky = TestStep("sneaky", text, setOf(seed)) { "x${it[doubled]}" }

        assertThrows<IllegalStateException> {
            PipelineRunner().run(Pipeline(listOf(Stage("a", listOf(doubling(), sneaky))), input()))
        }
    }

    @Test
    fun `a step failure stops the run and names the step`() {
        var laterRan = false
        val failing = TestStep("failing", text, setOf(doubled)) { throw StepFailure("no text today") }
        val later = TestStep("later", ResultKey<Long>("later"), setOf(seed)) {
            laterRan = true
            1L
        }

        val run = PipelineRunner().run(Pipeline(listOf(Stage("a", listOf(doubling(), failing, later))), input()))

        assertThat(run).isEqualTo(PipelineRun.Failed("failing", "no text today"))
        assertThat(laterRan).isFalse()
    }

    @Test
    fun `any other exception propagates unchanged`() {
        val broken = TestStep("broken", text, setOf(seed)) { error("boom") }

        val thrown = assertThrows<IllegalStateException> {
            PipelineRunner().run(Pipeline(listOf(Stage("a", listOf(broken))), input()))
        }
        assertThat(thrown.message).isEqualTo("boom")
    }
}

package com.github.chriskn.gitlens.pipeline

/** The outcome of one run. */
sealed interface PipelineRun {
    /** Every step produced its result; [results] gives access to all of them. */
    class Completed(val results: Results) : PipelineRun

    /** [step] threw a [StepFailure]; later steps did not run. */
    data class Failed(val step: String, val message: String) : PipelineRun
}

/**
 * Runs the stages of a [Pipeline] in order and the steps of a stage one after another. A [StepFailure] stops the run
 * with its message; any other exception propagates unchanged.
 */
class PipelineRunner {

    fun run(pipeline: Pipeline): PipelineRun {
        val store = LinkedHashMap<ResultKey<*>, Any>(pipeline.input.values)
        for (stage in pipeline.stages) {
            for (step in stage.steps) {
                try {
                    store[step.produces] = step.run(StepResults(step, store))
                } catch (failure: StepFailure) {
                    return PipelineRun.Failed(step.name, failure.message)
                }
            }
        }
        return PipelineRun.Completed(AllResults(store))
    }

    /** What [step] may read: the results it declared, once produced. */
    private class StepResults(private val step: Step<*>, private val store: Map<ResultKey<*>, Any>) : Results {
        override fun <T : Any> get(key: ResultKey<T>): T {
            check(key in step.needs) { "Step '${step.name}' reads '$key' without declaring it" }
            return read(store, key)
        }
    }

    private class AllResults(private val store: Map<ResultKey<*>, Any>) : Results {
        override fun <T : Any> get(key: ResultKey<T>): T = read(store, key)
    }
}

@Suppress("UNCHECKED_CAST") // a value is stored only under the key of its own type
private fun <T : Any> read(store: Map<ResultKey<*>, Any>, key: ResultKey<T>): T =
    checkNotNull(store[key]) { "Result '$key' was not produced" } as T

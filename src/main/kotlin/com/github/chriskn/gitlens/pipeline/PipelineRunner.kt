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
        val store = ResultStore(pipeline.input.values)
        for (stage in pipeline.stages) {
            for (step in stage.steps) {
                try {
                    runStep(step, store)
                } catch (failure: StepFailure) {
                    return PipelineRun.Failed(step.name, failure.message)
                }
            }
        }
        return PipelineRun.Completed(AllResults(store))
    }

    private fun <T : Any> runStep(step: Step<T>, store: ResultStore) {
        store.put(step.produces, step.run(StepResults(step, store)))
    }

    /** What [step] may read: the results it declared, once produced. */
    private class StepResults(private val step: Step<*>, private val store: ResultStore) : Results {
        override fun <T : Any> get(key: ResultKey<T>): T {
            check(key in step.needs) { "Step '${step.name}' reads '$key' without declaring it" }
            return store[key]
        }
    }

    private class AllResults(private val store: ResultStore) : Results {
        override fun <T : Any> get(key: ResultKey<T>): T = store[key]
    }
}

/**
 * The results of one run under their keys. The map holds values of different types, so the types are kept by the
 * API: [put] takes a key and a value of the type of that key, and nothing else writes to the map. That is why [get]
 * may cast a value back to the type of its key; this is the only cast of the pipeline.
 */
private class ResultStore(initial: Map<ResultKey<*>, Any>) {

    private val values = LinkedHashMap<ResultKey<*>, Any>(initial)

    fun <T : Any> put(key: ResultKey<T>, value: T) {
        values[key] = value
    }

    @Suppress("UNCHECKED_CAST") // see the class: a value is stored only under the key of its own type
    operator fun <T : Any> get(key: ResultKey<T>): T =
        checkNotNull(values[key]) { "Result '$key' was not produced" } as T
}

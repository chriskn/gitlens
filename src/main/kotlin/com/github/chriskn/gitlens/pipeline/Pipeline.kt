package com.github.chriskn.gitlens.pipeline

/** A named group of steps, run one after another. */
class Stage(val name: String, val steps: List<Step<*>>)

/** The values a run starts from, such as the settings and the options. Steps read them like results. */
class PipelineInput private constructor(internal val values: Map<ResultKey<*>, Any>) {

    /** Collects the input values, each under its key. */
    class Builder {
        private val values = LinkedHashMap<ResultKey<*>, Any>()

        fun <T : Any> with(key: ResultKey<T>, value: T): Builder = apply {
            require(key !in values) { "Input '$key' is given twice" }
            values[key] = value
        }

        fun build(): PipelineInput = PipelineInput(values.toMap())
    }

    companion object {
        val NONE = PipelineInput(emptyMap())
    }
}

/**
 * An ordered list of stages and the input they start from. A pipeline lives for one run. It is checked when it is
 * built, before any step runs:
 * - every key is produced once, by the input or by one step;
 * - a step needs only keys of the input or of steps before it.
 */
class Pipeline(val stages: List<Stage>, val input: PipelineInput = PipelineInput.NONE) {

    init {
        val available = input.values.keys.toMutableSet()
        for (stage in stages) {
            for (step in stage.steps) {
                for (key in step.needs) {
                    require(
                        key in available
                    ) { "Step '${step.name}' needs '$key', which no earlier step or input produces" }
                }
                require(
                    available.add(step.produces)
                ) { "Step '${step.name}' produces '${step.produces}', which is already produced" }
            }
        }
    }
}

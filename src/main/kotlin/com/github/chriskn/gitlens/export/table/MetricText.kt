package com.github.chriskn.gitlens.export.table

import java.math.BigDecimal
import java.math.RoundingMode

/** One rounding and formatting rule for every format: a dot as decimal separator and three decimals (PRD 5). */
object MetricText {

    const val DECIMALS = 3

    /** `0.25` becomes `0.250`. Negative zero is written as `0.000`. Not a finite number is a bug and fails loudly. */
    fun decimal(value: Double): String {
        require(value.isFinite()) { "A metric must be a finite number, was $value." }
        val rounded = BigDecimal.valueOf(value).setScale(DECIMALS, RoundingMode.HALF_UP)
        return (if (rounded.signum() == 0) BigDecimal.ZERO.setScale(DECIMALS) else rounded).toPlainString()
    }

    /** The text of a cell as it appears in CSV; null is an empty cell. */
    fun cell(value: Any?): String = when (value) {
        null -> ""
        is Double -> decimal(value)
        is Float -> decimal(value.toDouble())
        is Enum<*> -> value.name
        else -> value.toString()
    }
}

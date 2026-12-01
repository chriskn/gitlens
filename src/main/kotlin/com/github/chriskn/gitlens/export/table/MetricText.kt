package com.github.chriskn.gitlens.export.table

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonUnquotedLiteral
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

    /** The number of [decimal] as a value, for a spreadsheet cell: the same rounding, so the cell shows what the CSV says. */
    fun rounded(value: Double): Double = BigDecimal(decimal(value)).toDouble()

    /** The JSON literal of a decimal number: it keeps all three decimals, which the generic encoder would drop (`0.5`). */
    @OptIn(ExperimentalSerializationApi::class)
    fun jsonDecimal(value: Double): JsonElement = JsonUnquotedLiteral(decimal(value))

    /** The text of a cell as it appears in CSV; null is an empty cell. */
    fun cell(value: Any?): String = when (value) {
        null -> ""
        is Double -> decimal(value)
        is Float -> decimal(value.toDouble())
        is Enum<*> -> value.name
        else -> value.toString()
    }
}

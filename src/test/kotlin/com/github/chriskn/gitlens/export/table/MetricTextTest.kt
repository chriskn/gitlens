package com.github.chriskn.gitlens.export.table

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** The one rounding and formatting rule of the output. */
class MetricTextTest {

    @Test
    fun `a decimal has three decimals and a dot`() {
        assertThat(MetricText.decimal(0.25)).isEqualTo("0.250")
        assertThat(MetricText.decimal(12.0)).isEqualTo("12.000")
        assertThat(MetricText.decimal(-1.5)).isEqualTo("-1.500")
    }

    @Test
    fun `the fourth decimal rounds half up`() {
        assertThat(MetricText.decimal(0.0005)).isEqualTo("0.001")
        assertThat(MetricText.decimal(0.0004)).isEqualTo("0.000")
        assertThat(MetricText.decimal(1.2345)).isEqualTo("1.235")
        assertThat(MetricText.decimal(-0.0005)).isEqualTo("-0.001")
    }

    @Test
    fun `negative zero and a tiny negative number are written as zero`() {
        assertThat(MetricText.decimal(-0.0)).isEqualTo("0.000")
        assertThat(MetricText.decimal(-0.0004)).isEqualTo("0.000")
    }

    @Test
    fun `a number that is not finite fails loudly`() {
        assertThrows<IllegalArgumentException> { MetricText.decimal(Double.NaN) }
        assertThrows<IllegalArgumentException> { MetricText.decimal(Double.POSITIVE_INFINITY) }
        assertThrows<IllegalArgumentException> { MetricText.rounded(Double.NEGATIVE_INFINITY) }
        assertThrows<IllegalArgumentException> { MetricText.jsonDecimal(Double.NaN) }
    }

    @Test
    fun `the number of a spreadsheet cell is the rounded value the csv shows`() {
        for (v in listOf(0.0, 0.25, 0.0005, 1.2345, -0.0004, 1234567.8915, 2.0 / 3.0)) {
            assertThat(MetricText.rounded(v)).describedAs("$v").isEqualTo(MetricText.decimal(v).toDouble())
        }
    }

    @Test
    fun `the json literal keeps all three decimals`() {
        assertThat(MetricText.jsonDecimal(0.5).toString()).isEqualTo("0.500")
        assertThat(MetricText.jsonDecimal(3.0).toString()).isEqualTo("3.000")
        assertThat(MetricText.jsonDecimal(2.0 / 3.0).toString()).isEqualTo("0.667")
    }

    @Test
    fun `a cell is empty for null, uses the decimal rule for numbers and the name for an enum`() {
        assertThat(MetricText.cell(null)).isEqualTo("")
        assertThat(MetricText.cell(0.1)).isEqualTo("0.100")
        assertThat(MetricText.cell(0.1f)).isEqualTo("0.100")
        assertThat(MetricText.cell(7)).isEqualTo("7")
        assertThat(MetricText.cell(7L)).isEqualTo("7")
        assertThat(MetricText.cell(true)).isEqualTo("true")
        assertThat(MetricText.cell(Thread.State.NEW)).isEqualTo("NEW")
        assertThat(MetricText.cell("a,b")).isEqualTo("a,b")
    }

    @Test
    fun `a share in a message is percent with one decimal`() {
        assertThat(MetricText.percent(0.30)).isEqualTo("30.0%")
        assertThat(MetricText.percent(1.0 / 3.0)).isEqualTo("33.3%")
        assertThat(MetricText.percent(2.0 / 3.0)).isEqualTo("66.7%")
        assertThat(MetricText.percent(0.0)).isEqualTo("0.0%")
        assertThat(MetricText.percent(1.0)).isEqualTo("100.0%")
        assertThrows<IllegalArgumentException> { MetricText.percent(Double.NaN) }
    }

    @Test
    fun `a date is written as ISO year, month and day`() {
        assertThat(MetricText.date(java.time.LocalDate.of(2026, 3, 5))).isEqualTo("2026-03-05")
    }
}

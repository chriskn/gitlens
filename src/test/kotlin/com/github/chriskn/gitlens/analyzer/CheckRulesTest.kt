package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.CheckInput
import com.github.chriskn.gitlens.model.CheckOutcome
import com.github.chriskn.gitlens.model.CheckResult
import com.github.chriskn.gitlens.model.CheckRule
import com.github.chriskn.gitlens.model.CheckThresholds
import com.github.chriskn.gitlens.model.OwnershipFlags
import com.github.chriskn.gitlens.model.ShareLimits
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test

/** The outcome of every rule at, above and below its limits. */
class CheckRulesTest {

    private val limits = CheckThresholds(
        minTruckFactor = 2,
        inactive = ShareLimits(0.15, 0.3),
        singleAuthor = ShareLimits(0.2, null),
        refactor = ShareLimits(0.2, 0.4)
    )
    private val rules = CheckRules(limits)

    /** [marked] true flags among ten. */
    private fun ten(marked: Int) = List(10) { it < marked }

    private fun outcomes(truckFactor: Int?, inactive: Int, single: Int, refactor: Int) = rules.check(
        CheckInput(
            truckFactor,
            ten(inactive).zip(ten(single)) { a, b -> OwnershipFlags(a, b) },
            ten(refactor)
        )
    )

    @Test
    fun `a value at its limit passes and names the limit`() {
        assertThat(outcomes(truckFactor = 2, inactive = 1, single = 2, refactor = 2)).containsExactly(
            CheckOutcome(CheckRule.TRUCK_FACTOR, CheckResult.PASSED, 2.0, 2.0),
            CheckOutcome(CheckRule.INACTIVE_MAIN_AUTHOR, CheckResult.PASSED, 0.1, 0.15),
            CheckOutcome(CheckRule.SINGLE_AUTHOR_FILE, CheckResult.PASSED, 0.2, 0.2),
            CheckOutcome(CheckRule.HISTORY_RISK, CheckResult.PASSED, 0.2, 0.2),
        )
    }

    @Test
    fun `a value between the limits warns`() {
        assertThat(outcomes(truckFactor = 1, inactive = 3, single = 10, refactor = 4)).containsExactly(
            CheckOutcome(CheckRule.TRUCK_FACTOR, CheckResult.FAILED, 1.0, 2.0),
            CheckOutcome(CheckRule.INACTIVE_MAIN_AUTHOR, CheckResult.WARNING, 0.3, 0.15),
            CheckOutcome(CheckRule.SINGLE_AUTHOR_FILE, CheckResult.WARNING, 1.0, 0.2),
            CheckOutcome(CheckRule.HISTORY_RISK, CheckResult.WARNING, 0.4, 0.2),
        )
    }

    @Test
    fun `a value above the second limit fails`() {
        val failed = outcomes(truckFactor = 5, inactive = 4, single = 0, refactor = 5)
            .filter { it.result == CheckResult.FAILED }
        assertThat(failed).containsExactly(
            CheckOutcome(CheckRule.INACTIVE_MAIN_AUTHOR, CheckResult.FAILED, 0.4, 0.3),
            CheckOutcome(CheckRule.HISTORY_RISK, CheckResult.FAILED, 0.5, 0.4),
        )
    }

    @Test
    fun `a rule with one limit judges by it and a rule without a limit has no outcome`() {
        val onlyFail = CheckRules(
            limits.copy(inactive = ShareLimits(null, 0.3), refactor = ShareLimits(null, null))
        )
        fun inactive(marked: Int) = onlyFail.check(
            CheckInput(2, ten(marked).map { OwnershipFlags(it, false) }, ten(10))
        )
        assertThat(inactive(3)).containsExactly(
            CheckOutcome(CheckRule.TRUCK_FACTOR, CheckResult.PASSED, 2.0, 2.0),
            CheckOutcome(CheckRule.INACTIVE_MAIN_AUTHOR, CheckResult.PASSED, 0.3, 0.3),
            CheckOutcome(CheckRule.SINGLE_AUTHOR_FILE, CheckResult.PASSED, 0.0, 0.2),
        )
        assertThat(inactive(4)[1]).isEqualTo(
            CheckOutcome(CheckRule.INACTIVE_MAIN_AUTHOR, CheckResult.FAILED, 0.4, 0.3)
        )
    }

    @Test
    fun `a rule without its insight is skipped and one without a file passes without a value`() {
        assertThat(rules.check(CheckInput(null, null, null)).map { it.result }).containsOnly(CheckResult.SKIPPED)
        val empty = rules.check(CheckInput(0, emptyList(), emptyList())).drop(1)
        assertThat(empty.map { it.result }).containsOnly(CheckResult.PASSED)
        assertThat(empty.map { it.value }).containsOnlyNulls()
    }
}

package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.CheckInput
import com.github.chriskn.gitlens.model.CheckOutcome
import com.github.chriskn.gitlens.model.CheckResult
import com.github.chriskn.gitlens.model.CheckRule
import com.github.chriskn.gitlens.model.CheckThresholds
import com.github.chriskn.gitlens.model.HistoryRiskClass
import com.github.chriskn.gitlens.model.InsightResults
import com.github.chriskn.gitlens.model.OwnershipFlags

/**
 * The rules that judge the numbers of a run against limits: one outcome per rule. The Truck Factor fails below its
 * minimum. A share warns above its first limit and fails above the second, if it has one.
 */
class CheckRules(private val limits: CheckThresholds) {

    fun check(input: CheckInput): List<CheckOutcome> = listOf(
        truckFactor(input.truckFactor),
        share(
            CheckRule.INACTIVE_MAIN_AUTHOR,
            input.ownership?.map { it.mainAuthorInactive },
            limits.warnInactiveRatio,
            limits.failInactiveRatio
        ),
        share(
            CheckRule.SINGLE_AUTHOR_FILE,
            input.ownership?.map { it.singleAuthorFile },
            limits.warnSingleAuthorRatio,
            null
        ),
        share(CheckRule.HISTORY_RISK, input.refactor, limits.warnRefactorRatio, limits.failRefactorRatio),
    )

    companion object {
        /** What the insights of a run give to the rules. */
        fun inputOf(insights: InsightResults) = CheckInput(
            truckFactor = insights.truckFactor?.firstOrNull { it.scope == "PROJECT" }?.truckFactor,
            ownership = insights.ownershipDoa?.filter { it.doaMainAuthor != null }
                ?.map { OwnershipFlags(it.mainAuthorInactive, it.singleAuthorFile) },
            refactor = insights.historyRisk?.map { it.historyRiskClass == HistoryRiskClass.REFACTOR },
        )
    }

    private fun truckFactor(value: Int?): CheckOutcome {
        val result = when {
            value == null -> CheckResult.SKIPPED
            value < limits.minTruckFactor -> CheckResult.FAILED
            else -> CheckResult.PASSED
        }
        return CheckOutcome(CheckRule.TRUCK_FACTOR, result, value?.toDouble(), limits.minTruckFactor.toDouble())
    }

    /** Judges the share of the true [flags]; without a flag there is no share and the rule passes. */
    private fun share(rule: CheckRule, flags: List<Boolean>?, warn: Double, fail: Double?): CheckOutcome {
        if (flags == null) return CheckOutcome(rule, CheckResult.SKIPPED, null, warn)
        val share = if (flags.isEmpty()) null else flags.count { it }.toDouble() / flags.size
        return when {
            share == null -> CheckOutcome(rule, CheckResult.PASSED, null, warn)
            fail != null && share > fail -> CheckOutcome(rule, CheckResult.FAILED, share, fail)
            share > warn -> CheckOutcome(rule, CheckResult.WARNING, share, warn)
            else -> CheckOutcome(rule, CheckResult.PASSED, share, warn)
        }
    }
}

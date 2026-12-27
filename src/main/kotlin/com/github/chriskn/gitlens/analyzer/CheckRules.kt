package com.github.chriskn.gitlens.analyzer

import com.github.chriskn.gitlens.model.CheckInput
import com.github.chriskn.gitlens.model.CheckOutcome
import com.github.chriskn.gitlens.model.CheckResult
import com.github.chriskn.gitlens.model.CheckRule
import com.github.chriskn.gitlens.model.CheckThresholds
import com.github.chriskn.gitlens.model.HistoryRiskClass
import com.github.chriskn.gitlens.model.InsightResults
import com.github.chriskn.gitlens.model.OwnershipFlags
import com.github.chriskn.gitlens.model.ShareLimits

/**
 * The rules that judge the numbers of a run against limits: one outcome per rule. The Truck Factor fails below its
 * minimum. A share warns above its first limit and fails above the second; a rule without a limit has no outcome.
 */
class CheckRules(private val limits: CheckThresholds) {

    fun check(input: CheckInput): List<CheckOutcome> = listOfNotNull(
        truckFactor(input.truckFactor),
        share(
            CheckRule.INACTIVE_MAIN_AUTHOR,
            input.ownership?.map { it.mainAuthorInactive },
            limits.inactive
        ),
        share(
            CheckRule.SINGLE_AUTHOR_FILE,
            input.ownership?.map { it.singleAuthorFile },
            limits.singleAuthor
        ),
        share(CheckRule.HISTORY_RISK, input.refactor, limits.refactor),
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
    private fun share(rule: CheckRule, flags: List<Boolean>?, limits: ShareLimits): CheckOutcome? {
        val (warn, fail) = limits
        val first = warn ?: fail ?: return null
        val share = if (flags.isNullOrEmpty()) null else flags.count { it }.toDouble() / flags.size
        return when {
            flags == null -> CheckOutcome(rule, CheckResult.SKIPPED, null, first)
            share == null -> CheckOutcome(rule, CheckResult.PASSED, null, first)
            fail != null && share > fail -> CheckOutcome(rule, CheckResult.FAILED, share, fail)
            warn != null && share > warn -> CheckOutcome(rule, CheckResult.WARNING, share, warn)
            else -> CheckOutcome(rule, CheckResult.PASSED, share, first)
        }
    }
}

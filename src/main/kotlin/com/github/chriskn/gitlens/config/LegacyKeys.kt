package com.github.chriskn.gitlens.config

import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlScalar
import java.math.BigDecimal

/**
 * Keys of an older version of the configuration file. They are read, converted and reported on stderr, so a file of
 * an older version keeps working; a file with the old and the new key of one value stops the run.
 */
internal object LegacyKeys {

    private val MAX_RISK_SCORE = BigDecimal.TEN
    private const val OLD_WEIGHT = "invTruckFactor"
    private const val NEW_WEIGHT = "invDoaAuthorCount"

    /** The old key, the new key and the section they live in: the history risk used to count from calm to critical. */
    private val HISTORY_RISK_LIMITS = listOf("refactorBelow" to "refactorAbove", "superviseBelow" to "superviseAbove")

    /** [user] with the old keys replaced; [warn] gets one line for every key that was converted. */
    fun convert(user: YamlMap, source: String, warn: (String) -> Unit): YamlMap {
        val insights = user.entry("insights") as? YamlMap
        val history = insights?.entry("historyRisk") as? YamlMap
        if (insights == null || history == null) return user
        val turned = HISTORY_RISK_LIMITS.fold(history) { map, (old, new) -> turn(map, old, new, source, warn) }
        val converted = renameWeight(turned, source, warn)
        return if (converted === history) {
            user
        } else {
            user.replace("insights", "insights", insights.replace("historyRisk", "historyRisk", converted))
        }
    }

    /** The weight was named after the Truck Factor, but it weighs the number of DoA authors of a file. */
    private fun renameWeight(history: YamlMap, source: String, warn: (String) -> Unit): YamlMap {
        val weights = history.entry("weights") as? YamlMap
        val value = weights?.entry(OLD_WEIGHT)
        if (weights == null || value == null) return history
        if (weights.entry(NEW_WEIGHT) != null) {
            throw ConfigException(
                listOf(
                    "$source: insights.historyRisk.weights has $OLD_WEIGHT and $NEW_WEIGHT; keep $NEW_WEIGHT, it " +
                        "replaces $OLD_WEIGHT."
                )
            )
        }
        warn("$source: insights.historyRisk.weights.$OLD_WEIGHT is now called $NEW_WEIGHT.")
        return history.replace("weights", "weights", weights.replace(OLD_WEIGHT, NEW_WEIGHT, value))
    }

    private fun turn(map: YamlMap, old: String, new: String, source: String, warn: (String) -> Unit): YamlMap {
        val scalar = map.entry(old) as? YamlScalar
        val value = scalar?.content?.toBigDecimalOrNull()
        if (scalar == null || value == null) return map
        if (map.entry(new) != null) {
            throw ConfigException(
                listOf("$source: insights.historyRisk has $old and $new; keep $new, it replaces $old.")
            )
        }
        // not as floating point numbers: 10.0 - 6.1 is 3.9000000000000004
        val turned = (MAX_RISK_SCORE - value).toDouble()
        warn(
            "$source: insights.historyRisk.$old is replaced by $new: the history risk now counts from 0 " +
                "(calm) to 10 (critical), so $old: ${scalar.content} is $new: $turned."
        )
        return map.replace(old, new, YamlScalar(turned.toString(), scalar.path))
    }

    private fun YamlMap.entry(key: String): YamlNode? = entries.entries.firstOrNull { it.key.content == key }?.value

    /** A copy in which [old] is called [new] and holds [value], at the place of [old]. */
    private fun YamlMap.replace(old: String, new: String, value: YamlNode): YamlMap {
        val copy = LinkedHashMap<YamlScalar, YamlNode>()
        for ((key, node) in entries) {
            if (key.content == old) copy[YamlScalar(new, key.path)] = value else copy[key] = node
        }
        return YamlMap(copy, path)
    }
}

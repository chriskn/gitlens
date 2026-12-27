package com.github.chriskn.gitlens.config

import com.charleskorn.kaml.YamlList
import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlScalar

/**
 * Keys of an older version of the configuration file that have no meaning any more. They are left out and reported on
 * stderr, so a file of an older version keeps working.
 */
internal object LegacyKeys {

    private const val SECTION = "historyRisk"
    private const val INSIGHT = "history_risk_score"

    /** [user] without the keys of the removed insight; [warn] gets one line for every place that was left out. */
    fun convert(user: YamlMap, source: String, warn: (String) -> Unit): YamlMap {
        val insights = user.entries.entries.firstOrNull { it.key.content == "insights" }?.value as? YamlMap
            ?: return user
        val kept = LinkedHashMap<YamlScalar, YamlNode>()
        for ((key, node) in insights.entries) {
            when {
                key.content == SECTION -> warn("$source: insights.$SECTION is ignored, $INSIGHT was removed.")
                key.content == "enabled" && node is YamlList -> kept[key] = withoutInsight(node, source, warn)
                else -> kept[key] = node
            }
        }
        val entries = user.entries.mapValues { (key, node) ->
            if (key.content == "insights") YamlMap(kept, insights.path) else node
        }
        return YamlMap(entries, user.path)
    }

    private fun withoutInsight(enabled: YamlList, source: String, warn: (String) -> Unit): YamlList {
        val left = enabled.items.filterNot { it is YamlScalar && it.content == INSIGHT }
        if (left.size == enabled.items.size) return enabled
        warn("$source: insights.enabled names $INSIGHT, which was removed; it is ignored.")
        return YamlList(left, enabled.path)
    }
}

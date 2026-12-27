package com.github.chriskn.gitlens.config

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

private val canonical = Json { encodeDefaults = true }

/** The effective configuration (defaults, `gitlens.yml` and command line merged) as a JSON tree for the summary. */
fun Settings.toJson(): JsonElement = canonical.encodeToJsonElement(Settings.serializer(), this)

/**
 * SHA-256 of the canonical JSON of the effective configuration, as hex. The same configuration gives the same hash;
 * [issueTypes] is the hash of the file of issue types, whose content decides like a setting.
 */
fun Settings.hash(issueTypes: String? = null): String =
    MessageDigest.getInstance("SHA-256")
        .digest(
            (canonical.encodeToString(Settings.serializer(), this) + issueTypes.orEmpty()).toByteArray(
                StandardCharsets.UTF_8
            )
        )
        .joinToString("") { "%02x".format(it) }

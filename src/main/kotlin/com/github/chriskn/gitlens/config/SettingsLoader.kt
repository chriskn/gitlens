package com.github.chriskn.gitlens.config

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.charleskorn.kaml.YamlException
import com.charleskorn.kaml.YamlMap
import com.charleskorn.kaml.YamlNode
import com.charleskorn.kaml.YamlNull
import java.nio.file.Files
import java.nio.file.Path

/** The configuration is invalid: exit code 1. [errors] has one line per problem, each naming the key. */
class ConfigException(val errors: List<String>, cause: Throwable? = null) : RuntimeException(
    if (errors.size == 1) errors.single() else "Invalid configuration:\n" + errors.joinToString("\n") { "  - $it" },
    cause
)

/**
 * Loads `default-gitlens.yml` (bundled), merges the user's `gitlens.yml` over it and validates the result
 *. Maps are merged key by key; a list or a scalar in the user's file **replaces** the default.
 * Unknown keys and wrong types are errors, never a silent fallback to the defaults.
 */
object SettingsLoader {

    const val DEFAULTS_RESOURCE = "default-gitlens.yml"

    private val yaml = Yaml(configuration = YamlConfiguration(strictMode = true))

    fun defaultsText(): String =
        SettingsLoader::class.java.classLoader.getResourceAsStream(DEFAULTS_RESOURCE)?.use {
            String(it.readAllBytes(), Charsets.UTF_8)
        }
            ?: throw ConfigException(listOf("Bundled $DEFAULTS_RESOURCE is missing from the jar."))

    /** The bundled defaults alone. */
    fun defaults(): Settings = load(null, null)

    /** Defaults, then [userFile] if given. A missing explicit file is the caller's decision (see [resolveUserFile]). */
    fun load(userFile: Path?, warn: (String) -> Unit = {}): Settings {
        if (userFile == null) return load(null, null)
        val text = try {
            // some Windows editors start a file with a byte order mark, which is no part of the YAML
            Files.readString(userFile, Charsets.UTF_8).removePrefix("\uFEFF")
        } catch (e: java.io.IOException) {
            throw ConfigException(listOf("Cannot read configuration file $userFile: ${e.message}"), e)
        }
        return load(text, userFile.toString(), warn)
    }

    /** Testable core: [userYaml] is the content of `gitlens.yml` (null = none), [source] names it in messages. */
    fun load(userYaml: String?, source: String?, warn: (String) -> Unit = {}): Settings {
        val base = parse(defaultsText(), DEFAULTS_RESOURCE)
        val merged = if (userYaml == null || hasNoContent(userYaml)) {
            base
        } else {
            withUserYaml(base, userYaml, source ?: "gitlens.yml", warn)
        }
        val settings = decode(merged, source ?: DEFAULTS_RESOURCE)
        val errors = validate(settings)
        if (errors.isNotEmpty()) throw ConfigException(errors)
        return settings
    }

    private fun withUserYaml(base: YamlNode, userYaml: String, name: String, warn: (String) -> Unit): YamlNode =
        when (val user = parse(userYaml, name)) {
            is YamlNull -> base
            is YamlMap -> merge(base, LegacyKeys.convert(user, name, warn))
            else -> throw ConfigException(
                listOf(
                    "$name: the top level must be a map with the keys analysis, filters, " +
                        "changeCoupling, insights, check, links and anonymize."
                )
            )
        }

    private fun decode(merged: YamlNode, name: String): Settings = try {
        yaml.decodeFromYamlNode(Settings.serializer(), merged)
    } catch (e: YamlException) {
        throw ConfigException(listOf("$name: ${describe(e)}"), e)
    } catch (e: kotlinx.serialization.SerializationException) {
        throw ConfigException(listOf("$name: ${e.message}"), e)
    }

    /** `-c` wins, otherwise `<input>/gitlens.yml` if it exists. An explicit `-c` that does not exist is an error. */
    fun resolveUserFile(explicit: Path?, input: Path?): Path? {
        if (explicit != null) {
            if (!Files.isRegularFile(explicit)) throw ConfigException(listOf("Configuration file not found: $explicit"))
            return explicit
        }
        val local = input?.resolve("gitlens.yml")
        return local?.takeIf { Files.isRegularFile(it) }
    }

    private fun parse(text: String, source: String): YamlNode = try {
        yaml.parseToYamlNode(text)
    } catch (e: YamlException) {
        throw ConfigException(listOf("$source: ${describe(e)}"), e)
    }

    private fun describe(e: YamlException): String = "${e.message} (line ${e.line}, column ${e.column})"

    // ------------------------------------------------------------------ validation

    /** Semantic checks. One message per problem, starting with the key (`filters.bugfixPatterns[2]`). */
    fun validate(s: Settings): List<String> = SettingsValidator(s).validate()
}

/**
 * A file with only blank lines and comments (for example the template with everything commented out) changes
 * nothing.
 */
private fun hasNoContent(text: String): Boolean =
    text.lineSequence().all { it.isBlank() || it.trimStart().startsWith("#") || it.trim() == "---" }

private fun merge(base: YamlNode, over: YamlNode): YamlNode {
    if (base !is YamlMap || over !is YamlMap) return over
    val entries = LinkedHashMap(base.entries)
    for ((key, value) in over.entries) {
        val existing = entries.keys.firstOrNull { it.content == key.content }
        if (existing == null) {
            entries[key] = value
        } else {
            val merged = merge(entries.getValue(existing), value)
            entries.remove(existing)
            entries[key] = merged
        }
    }
    return YamlMap(entries, over.path)
}

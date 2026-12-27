package com.github.chriskn.gitlens.export.report

import com.github.chriskn.gitlens.export.table.SCHEMA_VERSION
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path

/**
 * A data file of the report: a script that puts its content under its name into `window.GITLENS`. A page opened from
 * the disk may load a script but no JSON. Nothing in the content can end the script element or a line of the script.
 */
object ScriptFile {

    const val FOLDER = "data"

    /** The content of a data file: the version of the output contract, then [entries]. */
    fun document(vararg entries: Pair<String, JsonElement>): JsonObject =
        JsonObject(linkedMapOf<String, JsonElement>("schemaVersion" to JsonPrimitive(SCHEMA_VERSION)) + entries)

    fun write(dir: Path, name: String, content: JsonElement): Path = Files.writeString(
        Files.createDirectories(dir.resolve(FOLDER)).resolve("$name.js"),
        render(name, content),
        StandardCharsets.UTF_8
    )

    fun render(name: String, content: JsonElement): String {
        val json = Json.encodeToString(JsonElement.serializer(), content)
            .replace("</", "<\\/")
            .replace("<!--", "<\\u0021--")
            .replace("\u2028", "\\u2028")
            .replace("\u2029", "\\u2029")
        return "(window.GITLENS = window.GITLENS || {})[\"$name\"] = $json;\n"
    }
}

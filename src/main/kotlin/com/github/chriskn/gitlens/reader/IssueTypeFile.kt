package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.config.IssueTypeSettings
import com.github.chriskn.gitlens.model.IssueTypes
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.HexFormat

/** The file of issue types cannot be used; the message names the problem. */
class IssueTypeException(message: String) : RuntimeException(message)

/**
 * The CSV with the types of the tickets, as a tracker exports it: UTF-8 with or without a byte order mark, comma or
 * semicolon, fields in double quotes with line breaks. Only the column of the key and that of the type are read;
 * titles and names of the export are never kept.
 */
object IssueTypeFile {

    fun parse(bytes: ByteArray, settings: IssueTypeSettings): IssueTypes {
        val text = String(bytes, StandardCharsets.UTF_8).removePrefix("\uFEFF")
        val header = text.lineSequence().firstOrNull().orEmpty()
        val separator = if (header.count { it == ';' } > header.count { it == ',' }) ';' else ','
        val rows = CsvRows(text, separator).read()
        val columns = rows.firstOrNull().orEmpty().map { it.trim() }
        val key = columnOf(columns, settings.keyColumn)
        val type = columnOf(columns, settings.typeColumn)
        val types = LinkedHashMap<String, String>()
        for (row in rows.drop(1)) {
            val ticket = row.getOrElse(key) { "" }.trim().uppercase()
            val value = row.getOrElse(type) { "" }.trim()
            if (ticket.isEmpty() || value.isEmpty()) continue
            val known = types.putIfAbsent(ticket, value)
            if (known != null && known != value) throw IssueTypeException("the key $ticket has two types.")
        }
        val hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
        return IssueTypes(types, hash)
    }

    private fun columnOf(columns: List<String>, name: String): Int {
        val index = columns.indexOfFirst { it.equals(name.trim(), ignoreCase = true) }
        if (index < 0) throw IssueTypeException("the file has no column '$name'.")
        return index
    }
}

/** The rows of a CSV text; a quoted field may hold the separator, line breaks and doubled quotes. */
private class CsvRows(private val text: String, private val separator: Char) {
    private val rows = ArrayList<List<String>>()
    private var row = ArrayList<String>()
    private val field = StringBuilder()
    private var at = 0

    fun read(): List<List<String>> {
        while (at < text.length) {
            val c = text[at++]
            when {
                c == '"' && field.isEmpty() -> readQuoted()
                c == separator -> endField()
                c == '\n' -> endRow()
                c != '\r' -> field.append(c)
            }
        }
        if (field.isNotEmpty() || row.isNotEmpty()) endRow()
        return rows
    }

    private fun readQuoted() {
        while (true) {
            val end = text.indexOf('"', at)
            if (end < 0) throw IssueTypeException("a quoted field does not end.")
            field.append(text, at, end)
            at = end + 1
            if (at >= text.length || text[at] != '"') return
            field.append('"')
            at++
        }
    }

    private fun endField() {
        row.add(field.toString())
        field.setLength(0)
    }

    private fun endRow() {
        endField()
        rows.add(row)
        row = ArrayList()
    }
}

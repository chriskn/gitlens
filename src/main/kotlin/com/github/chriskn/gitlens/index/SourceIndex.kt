package com.github.chriskn.gitlens.index

import com.github.chriskn.gitlens.model.DEFAULT_PACKAGE
import com.github.chriskn.gitlens.model.SourceFile

/**
 * Finds the `package` of a Java or Kotlin file without a parser (PLAN-PRD §4: a header scanner is enough because
 * there is no method level). It skips whitespace, comments and file annotations, then reads the declaration.
 * Kotlin comments nest, Java comments do not.
 */
object HeaderScanner {

    /** The declared package, or null for the default package. */
    // a character scanner that reads the package header without a parser; each branch is one kind of character
    @Suppress("ReturnCount")
    fun packageOf(text: String, kotlin: Boolean): String? {
        var i = 0
        val n = text.length
        if (n > 0 && text[0] == '﻿') i = 1
        while (i < n) {
            i = skipBlanksAndComments(text, i, kotlin)
            if (i >= n) return null
            val c = text[i]
            if (c == '@') {
                i = skipAnnotation(text, i + 1)
                continue
            }
            if (!c.isJavaIdentifierStart()) return null
            val wordEnd = wordEnd(text, i)
            if (text.substring(i, wordEnd) != "package") return null
            return readName(text, wordEnd, kotlin)
        }
        return null
    }

    // a character scanner that reads the package header without a parser; each branch is one kind of character
    @Suppress("ComplexCondition", "CyclomaticComplexMethod", "NestedBlockDepth")
    private fun skipBlanksAndComments(t: String, start: Int, kotlin: Boolean): Int {
        var i = start
        val n = t.length
        while (i < n) {
            val c = t[i]
            when {
                c.isWhitespace() -> i++
                c == '/' && i + 1 < n && t[i + 1] == '/' -> { while (i < n && t[i] != '\n') i++ }
                c == '/' && i + 1 < n && t[i + 1] == '*' -> {
                    var depth = 1
                    i += 2
                    while (i < n && depth > 0) {
                        if (t[i] == '*' && i + 1 < n && t[i + 1] == '/') {
                            depth--
                            i += 2
                        } else if (kotlin && t[i] == '/' && i + 1 < n && t[i + 1] == '*') {
                            depth++
                            i += 2
                        } else {
                            i++
                        }
                    }
                }
                else -> return i
            }
        }
        return i
    }

    /** `@Name`, `@file:Name` and `@Name(arguments)` with balanced parentheses and simple strings. */
    // a character scanner that reads the package header without a parser; each branch is one kind of character
    @Suppress("ComplexCondition", "CyclomaticComplexMethod", "NestedBlockDepth", "ReturnCount")
    private fun skipAnnotation(t: String, start: Int): Int {
        var i = start
        val n = t.length
        while (i < n && (t[i].isJavaIdentifierPart() || t[i] == '.' || t[i] == ':')) i++
        val after = skipBlanksAndComments(t, i, true)
        if (after >= n || t[after] != '(') return i
        var depth = 0
        var j = after
        while (j < n) {
            val c = t[j]
            when {
                c == '"' -> {
                    j++
                    while (j < n && t[j] != '"') {
                        if (t[j] == '\\') j++
                        j++
                    }
                }
                c == '(' -> depth++
                c == ')' -> {
                    depth--
                    if (depth == 0) return j + 1
                }
            }
            j++
        }
        return n
    }

    private fun wordEnd(t: String, start: Int): Int {
        var i = start
        while (i < t.length && t[i].isJavaIdentifierPart()) i++
        return i
    }

    /** Where the name goes on after the blanks at [from], or null when it ends: after a dot or before a dot. */
    private fun nameContinuesAt(t: String, from: Int, kotlin: Boolean, last: Char?): Int? {
        val next = skipBlanksAndComments(t, from, kotlin)
        return next.takeIf { it < t.length && (t[it] == '.' || last == '.') }
    }

    private fun readName(t: String, start: Int, kotlin: Boolean): String? {
        val sb = StringBuilder()
        var i = skipBlanksAndComments(t, start, kotlin)
        while (i < t.length) {
            val c = t[i]
            val next = when {
                c == '`' -> i + 1
                c.isJavaIdentifierPart() || c == '.' -> {
                    sb.append(c)
                    i + 1
                }
                c.isWhitespace() -> nameContinuesAt(t, i, kotlin, sb.lastOrNull())
                else -> null
            }
            i = next ?: break
        }
        return sb.toString().trim('.').ifEmpty { null }
    }
}

/** Which files are source files and what the table calls them (PLAN-PRD §4, PRD 4.1). */
object SourceIndex {

    fun isSource(path: String): Boolean = path.endsWith(".java") || path.endsWith(".kt")

    /** The index entry of [path] with the text of the file at the analysed commit. */
    fun entry(path: String, text: String): SourceFile {
        val kotlin = path.endsWith(".kt")
        val pkg = HeaderScanner.packageOf(text, kotlin)
        val name = path.substringAfterLast('/').substringBeforeLast('.')
        return SourceFile(
            path = path,
            packageName = pkg ?: DEFAULT_PACKAGE,
            classFqn = if (pkg == null) name else "$pkg.$name",
            loc = lines(text),
        )
    }

    /** Lines as an editor counts them: a last line without a line break counts too. */
    fun lines(text: String): Int {
        if (text.isEmpty()) return 0
        val breaks = text.count { it == '\n' }
        return if (text.last() == '\n') breaks else breaks + 1
    }
}

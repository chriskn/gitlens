package com.github.chriskn.gitlens.filter

import com.github.chriskn.gitlens.config.InvalidValueException
import java.util.regex.PatternSyntaxException

/*
 * One path pattern of analysis.includePaths or analysis.excludePaths, matched against paths relative to the
 * repository root with a slash as separator. The rules follow .gitignore:
 *
 * - A star matches any characters except the slash, a question mark one character except the slash,
 *   [abc], [a-z] and [!x] are character classes, which never match the slash either.
 * - A double star followed by a slash matches zero or more directories, so "**" + "/src/test" matches both
 *   "src/test" and "a/b/src/test". A double star after a slash at the end matches everything below. A lone
 *   double star matches everything.
 * - A pattern that matches a directory also matches everything below it.
 * - A pattern without any wildcard is a path prefix: "src/main" covers "src/main/java/A.java".
 * - Matching is case sensitive. A backslash escapes the next character.
 * (Plain block comment on purpose: Kotlin nests block comments, so the text must not contain the sequences
 * that open or close one.)
 */
class GlobPattern(val pattern: String) {

    private val regex: Regex = try {
        Regex(translate(pattern))
    } catch (e: PatternSyntaxException) {
        throw InvalidValueException(
            "Invalid path pattern '${pattern.take(SHOWN_PATTERN_LENGTH)}': ${e.description}",
            e
        )
    }

    /** True when [path] or one of its parent directories matches. */
    fun matches(path: String): Boolean {
        var end = path.length
        while (true) {
            if (regex.matches(path.substring(0, end))) return true
            end = path.lastIndexOf('/', end - 1)
            if (end <= 0) return false
        }
    }

    companion object {
        private const val SPECIAL = "\\.[]{}()+-^$|"

        // a glob translated character by character; every case is one rule of the pattern language
        @Suppress("CyclomaticComplexMethod", "LongMethod")
        fun translate(pattern: String): String {
            if (pattern.isBlank()) throw InvalidValueException("A path pattern must not be empty.")
            val p = pattern.trimEnd('/').ifEmpty { "/" }
            val sb = StringBuilder()
            var i = 0
            while (i < p.length) {
                val c = p[i]
                when {
                    c == '\\' && i + 1 < p.length -> {
                        sb.append(Regex.escape(p[i + 1].toString()))
                        i += 2
                    }
                    c == '*' && p.startsWith("**", i) -> {
                        val atStart = i == 0 || p[i - 1] == '/'
                        val after = i + 2
                        when {
                            atStart && after < p.length && p[after] == '/' -> {
                                sb.append("(?:.*/)?")
                                i = after + 1
                            }
                            atStart && after == p.length -> {
                                sb.append(".*")
                                i = after
                            }
                            else -> {
                                sb.append("[^/]*")
                                i = after
                            }
                        }
                    }
                    c == '*' -> {
                        sb.append("[^/]*")
                        i++
                    }
                    c == '?' -> {
                        sb.append("[^/]")
                        i++
                    }
                    c == '[' -> {
                        val close = p.indexOf(']', i + 2)
                        if (close < 0) {
                            throw InvalidValueException(
                                "Unclosed '[' in path pattern '${pattern.take(SHOWN_PATTERN_LENGTH)}'."
                            )
                        }
                        var body = p.substring(i + 1, close)
                        val negate = body.startsWith("!") || body.startsWith("^")
                        if (negate) body = body.substring(1)
                        // no class matches a slash, neither a negated one nor a range
                        sb.append(
                            "(?!/)["
                        ).append(
                            if (negate) "^" else ""
                        ).append(body.replace("\\", "\\\\").replace("[", "\\[")).append(']')
                        i = close + 1
                    }
                    c in SPECIAL -> {
                        sb.append('\\').append(c)
                        i++
                    }
                    else -> {
                        sb.append(c)
                        i++
                    }
                }
            }
            return sb.toString()
        }
    }
}

/**
 * `includePaths` and `excludePaths` together: a path is read if the include list is empty or one include pattern
 * matches, and no exclude pattern matches. Excluding wins.
 */
class PathFilter(include: List<String>, exclude: List<String>) {
    private val includes = include.map { GlobPattern(it) }
    private val excludes = exclude.map { GlobPattern(it) }

    fun accepts(path: String): Boolean =
        (includes.isEmpty() || includes.any { it.matches(path) }) && excludes.none { it.matches(path) }
}

/** One message per pattern of the list under [key] that cannot be compiled, so a run can refuse it before it starts. */
fun patternErrors(key: String, patterns: List<String>): List<String> = patterns.mapIndexedNotNull { i, pattern ->
    try {
        GlobPattern(pattern)
        null
    } catch (e: InvalidValueException) {
        "$key[$i]: ${e.message}"
    }
}

private const val SHOWN_PATTERN_LENGTH = 60

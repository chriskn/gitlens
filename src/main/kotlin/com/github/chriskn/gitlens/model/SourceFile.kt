package com.github.chriskn.gitlens.model

/** The package shown for a source file without a `package` declaration. */
const val DEFAULT_PACKAGE = "(default)"

/**
 * A `.java` or `.kt` file at the analysed commit (PLAN-PRD §4). [classFqn] is the package plus the file name, the key
 * that joins to jarlens (PRD 4.1); [loc] is the number of lines of the file in the commit, read from the Git object.
 */
data class SourceFile(
    val path: String,
    val packageName: String,
    val classFqn: String,
    val loc: Int,
)

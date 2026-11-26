package com.github.chriskn.gitlens.cli

/** The version of the tool: the jar's `Implementation-Version`, or `dev` when run from class files. */
object ToolVersion {
    fun current(): String = ToolVersion::class.java.`package`?.implementationVersion ?: "dev"
}

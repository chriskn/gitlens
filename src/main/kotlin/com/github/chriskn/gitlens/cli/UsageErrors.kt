package com.github.chriskn.gitlens.cli

import com.github.ajalt.clikt.core.UsageError
import com.github.chriskn.gitlens.config.InvalidValueException

/** The usage error (exit code 2) for a value that a parser rejected; its text is the message of [e]. */
@Suppress("SwallowedException") // UsageError of Clikt has no cause parameter, the message carries the text
fun invalidValue(e: InvalidValueException): UsageError = UsageError(e.message ?: "Invalid value.")

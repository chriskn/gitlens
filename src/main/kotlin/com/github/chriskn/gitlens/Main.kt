package com.github.chriskn.gitlens

import com.github.ajalt.clikt.core.Abort
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.core.parse
import kotlin.system.exitProcess

/** Exit codes of the contract (PRD 5). */
object ExitCode {
    const val OK = 0
    const val ERROR = 1
    const val USAGE = 2
}

fun main(args: Array<String>) {
    exitProcess(runCli(GitlensCommand(), args.toList()))
}

/**
 * Runs [command] and returns the exit code of the contract: 0 success, 1 technical or configuration error,
 * 2 invalid command line arguments. Clikt reports its own parse errors with 1, so they are mapped here.
 */
fun runCli(command: CliktCommand, args: List<String>): Int = try {
    command.parse(args)
    ExitCode.OK
} catch (e: ProgramResult) {
    e.statusCode
} catch (e: UsageError) {
    command.echoFormattedHelp(e)
    ExitCode.USAGE
} catch (e: Abort) {
    command.echoFormattedHelp(e)
    ExitCode.ERROR
} catch (e: CliktError) {
    command.echoFormattedHelp(e)
    e.statusCode
}

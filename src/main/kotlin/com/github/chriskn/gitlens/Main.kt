package com.github.chriskn.gitlens

import com.github.ajalt.clikt.core.Abort
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.CliktError
import com.github.ajalt.clikt.core.ProgramResult
import com.github.ajalt.clikt.core.UsageError
import com.github.ajalt.clikt.core.parse
import com.github.ajalt.mordant.terminal.Terminal
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.PrintStream
import kotlin.system.exitProcess

fun main(args: Array<String>) {
    // A console shows its own code page. In a file or a pipe Java writes the code page of Windows, which has no place
    // for most names, and git reads a .mailmap as UTF-8.
    if (!Terminal().terminalInfo.outputInteractive) {
        System.setOut(PrintStream(FileOutputStream(FileDescriptor.out), true, Charsets.UTF_8))
    }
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

package com.github.chriskn.gitlens.fixtures

import com.github.chriskn.gitlens.GitlensCommand
import com.github.chriskn.gitlens.runCli
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.assertj.core.api.Assertions.assertThat
import java.io.ByteArrayOutputStream
import java.io.PrintStream
import java.nio.file.Files
import java.nio.file.Path

/** Runs the command line in the test process and reads the JSON files a run wrote. */
object CliRun {

    class Result(val exit: Int, val out: String, val err: String)

    fun run(vararg args: String): Result {
        val (oldOut, oldErr) = System.out to System.err
        val out = ByteArrayOutputStream()
        val err = ByteArrayOutputStream()
        System.setOut(PrintStream(out, true, Charsets.UTF_8))
        System.setErr(PrintStream(err, true, Charsets.UTF_8))
        try {
            val exit = runCli(GitlensCommand(), args.toList())
            return Result(exit, out.toString(Charsets.UTF_8), err.toString(Charsets.UTF_8))
        } finally {
            System.setOut(oldOut)
            System.setErr(oldErr)
        }
    }

    /** A run with names that has to succeed; the cache goes to [home]. */
    fun analyse(home: Path, repo: Path, out: Path, vararg args: String): Result {
        val old = System.getProperty("gitlens.home")
        System.setProperty("gitlens.home", home.toString())
        try {
            val result = run("-i", repo.toString(), "-o", out.toString(), "--anonymize", "off", *args)
            assertThat(result.exit).describedAs(result.err).isEqualTo(0)
            return result
        } finally {
            if (old != null) System.setProperty("gitlens.home", old) else System.clearProperty("gitlens.home")
        }
    }

    private fun json(file: Path): JsonObject = Json.parseToJsonElement(Files.readString(file)).jsonObject

    fun rows(out: Path, table: String): List<JsonObject> =
        (json(out.resolve("json/gitlens_$table.json"))["rows"] as JsonArray).map { it.jsonObject }

    fun summary(out: Path): JsonObject = json(out.resolve("json/gitlens_summary.json"))

    fun JsonObject.text(key: String): String? =
        getValue(key).let { if (it is JsonNull) null else it.jsonPrimitive.content }
}

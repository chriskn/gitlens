package com.github.chriskn.gitlens.export.report

import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/** The pages of the report with their scripts and styles, as the build put them into the jar below `report-ui/`. */
object ReportAssets {

    private const val ROOT = "report-ui"

    /** The paths of the files, from the list that the build wrote: a jar cannot be listed like a folder. */
    val files: List<String> by lazy {
        open("files.txt").use { String(it.readAllBytes(), StandardCharsets.UTF_8) }.lines().filter { it.isNotBlank() }
    }

    fun copy(dir: Path): List<Path> = files.map { name ->
        val target = dir.resolve(name)
        Files.createDirectories(target.parent)
        open(name).use { Files.copy(it, target, StandardCopyOption.REPLACE_EXISTING) }
        target
    }

    private fun open(name: String): InputStream = checkNotNull(
        ReportAssets::class.java.classLoader.getResourceAsStream("$ROOT/$name")
    ) { "The page $name of the report is missing in the jar." }
}

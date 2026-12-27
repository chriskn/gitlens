package com.github.chriskn.gitlens

import java.io.File
import java.nio.file.Files
import java.nio.file.Path

/** The regular files below [dir] as paths relative to it with `/`, sorted: the layout of an output directory. */
fun relativeFiles(dir: Path): List<String> {
    val files = Files.walk(dir).use { stream -> stream.filter { Files.isRegularFile(it) }.toList() }
    return files.map { dir.relativize(it).toString().replace(File.separatorChar, '/') }.sorted()
}

/**
 * Whether [file] of the output directory [dir] is a page or a script of the HTML report exactly as it is in the jar. It
 * is the same for every repository, so it holds nothing of the run, but words of libraries that look like names.
 */
fun isBundled(dir: Path, file: Path): Boolean {
    val name = dir.relativize(file).toString().replace(File.separatorChar, '/')
    if (!name.startsWith("html/")) return false
    val page = Thread.currentThread().contextClassLoader.getResource("report-ui/" + name.removePrefix("html/"))
    return page != null && page.readBytes().contentEquals(Files.readAllBytes(file))
}

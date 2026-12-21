package com.github.chriskn.gitlens

import java.io.File
import java.nio.file.Files
import java.nio.file.Path

/** The regular files below [dir] as paths relative to it with `/`, sorted: the layout of an output directory. */
fun relativeFiles(dir: Path): List<String> {
    val files = Files.walk(dir).use { stream -> stream.filter { Files.isRegularFile(it) }.toList() }
    return files.map { dir.relativize(it).toString().replace(File.separatorChar, '/') }.sorted()
}

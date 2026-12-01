package com.github.chriskn.gitlens.index

import com.github.chriskn.gitlens.filter.PathFilter
import com.github.chriskn.gitlens.pipeline.BlameStage
import com.github.chriskn.gitlens.pipeline.IndexStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.reader.GitCli

/** The text files of the analysed commit that the path filter accepts: the files the blame covers. */
class TextFilesStep : Step<List<String>> {
    override val name = "TextFiles"
    override val produces: ResultKey<List<String>> = BlameStage.TEXT_FILES
    override val needs: Set<ResultKey<*>> = setOf(RunInput.SETTINGS, RunInput.PARAMETERS, IndexStage.SOURCES)

    override fun run(results: Results): List<String> {
        val analysis = results[RunInput.SETTINGS].analysis
        val analysed = results[IndexStage.SOURCES].analysed ?: return emptyList()
        val paths = PathFilter(analysis.includePaths, analysis.excludePaths)
        return GitCli.textFiles(results[RunInput.PARAMETERS].input, analysed).filter { paths.accepts(it) }
    }
}

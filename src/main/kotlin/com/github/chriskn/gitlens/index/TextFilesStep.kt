package com.github.chriskn.gitlens.index

import com.github.chriskn.gitlens.filter.PathFilter
import com.github.chriskn.gitlens.pipeline.BlameStage
import com.github.chriskn.gitlens.pipeline.IndexStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.reader.GitCli

/**
 * The text files of the analysed commit that the path filter accepts, each with its blob id: the files the blame
 * covers.
 */
class TextFilesStep : Step<Map<String, String>> {
    override val name = "TextFiles"
    override val produces: ResultKey<Map<String, String>> = BlameStage.TEXT_FILES
    override val needs: Set<ResultKey<*>> = setOf(RunInput.SETTINGS, RunInput.PARAMETERS, IndexStage.SOURCES)

    override fun run(results: Results): Map<String, String> {
        val analysis = results[RunInput.SETTINGS].analysis
        val analysed = results[IndexStage.SOURCES].analysed ?: return emptyMap()
        val input = results[RunInput.PARAMETERS].input
        val paths = PathFilter(analysis.includePaths, analysis.excludePaths)
        val blobs = GitCli.blobIds(input, analysed)
        return GitCli.textFiles(input, analysed).filter { paths.accepts(it) }.associateWith { blobs.getValue(it) }
    }
}

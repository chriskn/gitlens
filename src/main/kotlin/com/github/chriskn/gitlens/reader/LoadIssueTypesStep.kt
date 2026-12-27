package com.github.chriskn.gitlens.reader

import com.github.chriskn.gitlens.anonymizer.GitlensHome
import com.github.chriskn.gitlens.model.LoadedIssueTypes
import com.github.chriskn.gitlens.pipeline.IssueTypeStage
import com.github.chriskn.gitlens.pipeline.ResultKey
import com.github.chriskn.gitlens.pipeline.Results
import com.github.chriskn.gitlens.pipeline.RunInput
import com.github.chriskn.gitlens.pipeline.Step
import com.github.chriskn.gitlens.pipeline.StepFailure
import java.io.IOException
import java.nio.file.Files

/** Reads the file of issue types, before the history, so that a bad file ends the run at once. */
class LoadIssueTypesStep : Step<LoadedIssueTypes> {
    override val name = "LoadIssueTypes"
    override val produces: ResultKey<LoadedIssueTypes> = IssueTypeStage.LOADED
    override val needs: Set<ResultKey<*>> = setOf(RunInput.SETTINGS)

    override fun run(results: Results): LoadedIssueTypes {
        val settings = results[RunInput.SETTINGS].insights.issueTypes
        val path = settings.file ?: return LoadedIssueTypes(null)
        return try {
            LoadedIssueTypes(IssueTypeFile.parse(Files.readAllBytes(GitlensHome.expand(path)), settings))
        } catch (e: IssueTypeException) {
            throw StepFailure("insights.issueTypes.file: $path: ${e.message}", e)
        } catch (e: IOException) {
            throw StepFailure("insights.issueTypes.file: cannot read $path (${e.javaClass.simpleName}).", e)
        }
    }
}

package com.github.chriskn.gitlens.model

/**
 * What the HTML report shows besides the tables and the summary: the name of the repository, which is that of its
 * folder and never a path, the package that holds most classes, the rules of `check` with their default limits, and for
 * an issue key the position of the setting in `links.issueKeys` that gives its address.
 */
class ReportContext(
    val repository: String,
    val rootPackage: String,
    val checks: List<CheckOutcome>,
    val itemLinks: Map<String, Int> = emptyMap(),
)
